package com.example.domain

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.UnknownHostException
import java.security.MessageDigest
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.net.ssl.SNIHostName
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

data class ConnectionDoctorStep(
    val stage: String,
    val passed: Boolean,
    val detail: String,
    val latencyMs: Long? = null
)

data class TlsCertificateInfo(
    val subjectDn: String,
    val issuerDn: String,
    val notAfterEpochMs: Long,
    val daysRemaining: Long,
    val spkiPinSha256: String,
    val needsRotation: Boolean,
    val expired: Boolean,
    val pinMatchesConfigured: Boolean? = null,
    val mtlsNote: String
)

data class ConnectionDoctorReport(
    val host: String,
    val port: Int,
    val useTls: Boolean,
    val overallOk: Boolean,
    val steps: List<ConnectionDoctorStep>,
    val headline: String,
    val remediationTip: String,
    val tlsCertInfo: TlsCertificateInfo? = null
)

/**
 * Step-by-step host connectivity diagnostic (Policy -> DNS -> TCP -> TLS)
 * allowing operators to immediately isolate Tailscale/MagicDNS/port/certificate failures,
 * inspect X.509 certificate rotation windows, and verify SPKI pin alignment.
 */
object ConnectionDoctor {

    const val ROTATION_WARNING_DAYS = 30L

    fun evaluateCertificateRotation(
        notAfterEpochMs: Long,
        nowEpochMs: Long = System.currentTimeMillis(),
        warningDays: Long = ROTATION_WARNING_DAYS
    ): Triple<Long, Boolean, Boolean> {
        val diffMs = notAfterEpochMs - nowEpochMs
        val daysRemaining = TimeUnit.MILLISECONDS.toDays(diffMs)
        val expired = diffMs < 0L
        val needsRotation = !expired && daysRemaining <= warningDays
        return Triple(daysRemaining, needsRotation, expired)
    }

    fun computeSpkiPin(spkiEncodedBytes: ByteArray): String {
        val hash = MessageDigest.getInstance("SHA-256").digest(spkiEncodedBytes)
        return "sha256/" + Base64.encodeToString(hash, Base64.NO_WRAP)
    }

    suspend fun diagnose(
        host: String,
        port: Int,
        useTls: Boolean,
        timeoutMs: Int = 2_000,
        configuredPinsCsv: String = ""
    ): ConnectionDoctorReport = withContext(Dispatchers.IO) {
        val cleanHost = host.trim()
        val effectiveTls = useTls || TailscaleSecurity.isTailscaleMagicDns(cleanHost)
        val steps = mutableListOf<ConnectionDoctorStep>()

        // 1. Policy Allowlist
        val hostAllowed = TailscaleSecurity.isAllowedServerHost(cleanHost)
        val portValid = TailscaleSecurity.isValidPort(port)
        if (!hostAllowed || !portValid) {
            steps.add(
                ConnectionDoctorStep(
                    stage = "POLICY",
                    passed = false,
                    detail = if (!hostAllowed) "Host '$cleanHost' is not a Tailscale IP, *.ts.net, or loopback." else "Port $port outside 1024–65535."
                )
            )
            return@withContext ConnectionDoctorReport(
                host = cleanHost,
                port = port,
                useTls = effectiveTls,
                overallOk = false,
                steps = steps,
                headline = "Blocked by host allowlist policy",
                remediationTip = "Use a 100.64.0.0/10 Tailscale IPv4, a *.ts.net MagicDNS hostname, or 127.0.0.1/localhost."
            )
        }
        steps.add(ConnectionDoctorStep("POLICY", true, if (TailscaleSecurity.isTailscaleMagicDns(cleanHost)) "MagicDNS allowed (HTTPS enforced)" else "Allowed host & port"))

        // 2. DNS Resolution
        val dnsStart = System.currentTimeMillis()
        val resolvedAddr = try {
            val addrs = InetAddress.getAllByName(cleanHost)
            val first = addrs.firstOrNull() ?: throw UnknownHostException(cleanHost)
            steps.add(
                ConnectionDoctorStep(
                    stage = "DNS",
                    passed = true,
                    detail = "Resolved to ${first.hostAddress ?: cleanHost}",
                    latencyMs = System.currentTimeMillis() - dnsStart
                )
            )
            first
        } catch (e: Exception) {
            steps.add(
                ConnectionDoctorStep(
                    stage = "DNS",
                    passed = false,
                    detail = "Could not resolve '$cleanHost' (${e.javaClass.simpleName})",
                    latencyMs = System.currentTimeMillis() - dnsStart
                )
            )
            val tip = if (TailscaleSecurity.isTailscaleMagicDns(cleanHost)) {
                "Enable Tailscale VPN and MagicDNS on this device, or switch to the node's 100.x.y.z IPv4."
            } else {
                "Verify Private DNS or network connectivity and re-run."
            }
            return@withContext ConnectionDoctorReport(
                host = cleanHost,
                port = port,
                useTls = effectiveTls,
                overallOk = false,
                steps = steps,
                headline = "DNS resolution failed",
                remediationTip = tip
            )
        }

        // 3. TCP Reachability
        val tcpStart = System.currentTimeMillis()
        try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(resolvedAddr, port), timeoutMs)
            }
            steps.add(
                ConnectionDoctorStep(
                    stage = "TCP",
                    passed = true,
                    detail = "Port $port reachable",
                    latencyMs = System.currentTimeMillis() - tcpStart
                )
            )
        } catch (e: Exception) {
            steps.add(
                ConnectionDoctorStep(
                    stage = "TCP",
                    passed = false,
                    detail = "Port $port unreachable (${e.javaClass.simpleName})",
                    latencyMs = System.currentTimeMillis() - tcpStart
                )
            )
            return@withContext ConnectionDoctorReport(
                host = cleanHost,
                port = port,
                useTls = effectiveTls,
                overallOk = false,
                steps = steps,
                headline = "TCP port $port refused or timed out",
                remediationTip = "Confirm Server Commander is running on port $port and Tailscale ACLs allow traffic from this device."
            )
        }

        // 4. Optional / Enforced TLS Handshake + Certificate Rotation & SPKI Pin Check
        var certInfo: TlsCertificateInfo? = null
        if (effectiveTls) {
            val tlsStart = System.currentTimeMillis()
            try {
                val baseFactory = SSLSocketFactory.getDefault() as SSLSocketFactory
                (baseFactory.createSocket() as SSLSocket).use { ssl ->
                    ssl.soTimeout = timeoutMs
                    if (!TailscaleSecurity.isTailscaleIPv4(cleanHost) && !cleanHost.equals("127.0.0.1")) {
                        runCatching {
                            val params = ssl.sslParameters
                            params.serverNames = listOf(SNIHostName(cleanHost))
                            ssl.sslParameters = params
                        }
                    }
                    ssl.connect(InetSocketAddress(resolvedAddr, port), timeoutMs)
                    ssl.startHandshake()
                    val proto = ssl.session?.protocol ?: "TLS"
                    val leaf = ssl.session?.peerCertificates?.firstOrNull() as? X509Certificate
                    if (leaf != null) {
                        val (daysRemaining, needsRotation, expired) = evaluateCertificateRotation(leaf.notAfter.time)
                        val pin = computeSpkiPin(leaf.publicKey.encoded)
                        val configuredPins = configuredPinsCsv
                            .split(",", ";", "\n")
                            .map { it.trim() }
                            .filter { it.isNotBlank() }
                        val pinMatch: Boolean? = if (configuredPins.isNotEmpty()) {
                            configuredPins.any { it.equals(pin, ignoreCase = false) }
                        } else null
                        val mtlsNote = when {
                            pinMatch == false -> "Configured SPKI pin mismatch — cert may have rotated."
                            pinMatch == true -> "SPKI pin matches active leaf cert."
                            TailscaleSecurity.isTailscaleMagicDns(cleanHost) -> "MagicDNS TLS active; pin this SPKI or enable tailscale serve auto-renewal."
                            else -> "Consider SPKI pinning + mTLS client cert on reverse proxy."
                        }
                        certInfo = TlsCertificateInfo(
                            subjectDn = leaf.subjectX500Principal?.name.orEmpty(),
                            issuerDn = leaf.issuerX500Principal?.name.orEmpty(),
                            notAfterEpochMs = leaf.notAfter.time,
                            daysRemaining = daysRemaining,
                            spkiPinSha256 = pin,
                            needsRotation = needsRotation,
                            expired = expired,
                            pinMatchesConfigured = pinMatch,
                            mtlsNote = mtlsNote
                        )
                        val certSuffix = when {
                            expired -> " · CERT EXPIRED"
                            needsRotation -> " · Rotate in ${daysRemaining}d"
                            else -> " · ${daysRemaining}d left"
                        }
                        steps.add(
                            ConnectionDoctorStep(
                                stage = "TLS",
                                passed = !expired && pinMatch != false,
                                detail = "Handshake OK ($proto)$certSuffix",
                                latencyMs = System.currentTimeMillis() - tlsStart
                            )
                        )
                        if (expired || needsRotation || pinMatch == false) {
                            val tip = when {
                                expired -> "Renew the server TLS certificate immediately (tailscale cert / reverse proxy)."
                                pinMatch == false -> "Update your configured SPKI pin to the rotated cert shown below after verifying host identity."
                                else -> "Certificate expires within $ROTATION_WARNING_DAYS days; renew and pre-stage the next SPKI pin."
                            }
                            return@withContext ConnectionDoctorReport(
                                host = cleanHost,
                                port = port,
                                useTls = true,
                                overallOk = !expired && pinMatch != false,
                                steps = steps,
                                headline = if (expired) "TLS certificate expired" else if (pinMatch == false) "SPKI pin mismatch detected" else "TLS OK · Certificate rotation due soon",
                                remediationTip = tip,
                                tlsCertInfo = certInfo
                            )
                        }
                    } else {
                        steps.add(
                            ConnectionDoctorStep(
                                stage = "TLS",
                                passed = true,
                                detail = "Handshake OK ($proto)",
                                latencyMs = System.currentTimeMillis() - tlsStart
                            )
                        )
                    }
                }
            } catch (e: Exception) {
                steps.add(
                    ConnectionDoctorStep(
                        stage = "TLS",
                        passed = false,
                        detail = "TLS handshake failed (${e.javaClass.simpleName})",
                        latencyMs = System.currentTimeMillis() - tlsStart
                    )
                )
                return@withContext ConnectionDoctorReport(
                    host = cleanHost,
                    port = port,
                    useTls = true,
                    overallOk = false,
                    steps = steps,
                    headline = "TLS / certificate validation failed",
                    remediationTip = "Check your HTTPS cert/tailscale serve setup, or add your custom CA PEM / SPKI pin below."
                )
            }
        } else {
            steps.add(ConnectionDoctorStep("TLS", true, "Skipped (loopback HTTP allowed)"))
        }

        ConnectionDoctorReport(
            host = cleanHost,
            port = port,
            useTls = effectiveTls,
            overallOk = true,
            steps = steps,
            headline = "All connection checks passed",
            remediationTip = "Host is reachable. If auth fails next, double-check your bearer token (32+ chars).",
            tlsCertInfo = certInfo
        )
    }
}
