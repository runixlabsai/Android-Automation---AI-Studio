package com.example.domain

import android.content.Context
import android.os.Build
import android.security.NetworkSecurityPolicy
import androidx.work.WorkManager
import com.example.data.KeystoreCipher
import com.example.data.SignedAuditLogStore
import com.example.model.HardwareConnectionSnapshot
import com.example.model.McpComponent
import com.example.model.ServerConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URI

enum class PreflightStatus(val label: String) {
    PASS("PASS"),
    WARN("WARN"),
    FAIL("FAIL")
}

data class PreflightCheckItem(
    val id: String,
    val title: String,
    val status: PreflightStatus,
    val detail: String,
    val durationMs: Long
)

data class PreflightReport(
    val checks: List<PreflightCheckItem>,
    val totalDurationMs: Long,
    val generatedAtMs: Long = System.currentTimeMillis()
) {
    val passedCount: Int get() = checks.count { it.status == PreflightStatus.PASS }
    val warnCount: Int get() = checks.count { it.status == PreflightStatus.WARN }
    val failCount: Int get() = checks.count { it.status == PreflightStatus.FAIL }

    fun toPlainTextReport(): String = buildString {
        appendLine("Android Automation · Preflight Self-Check")
        appendLine("Summary: $passedCount PASS · $warnCount WARN · $failCount FAIL (${totalDurationMs}ms)")
        appendLine()
        checks.forEach { c ->
            appendLine("[${c.status.label}] ${c.title} (${c.durationMs}ms)")
            appendLine("  ${c.detail}")
        }
    }.trim()
}

/**
 * Executes real local cryptographic, security-policy, scheduler, radio, and endpoint reachability
 * probes with zero mock responses and zero sensitive secret values in the output report.
 */
object PreflightSelfCheckEngine {

    suspend fun runAllChecks(
        context: Context,
        serverConfig: ServerConfig,
        mcpComponents: List<McpComponent>,
        hardwareSnapshot: HardwareConnectionSnapshot,
        probeEndpoints: Boolean = true
    ): PreflightReport = withContext(Dispatchers.IO) {
        val started = System.currentTimeMillis()
        val checks = listOf(
            timed("keystore_aes") { checkKeystoreAesCipher() },
            timed("ecdsa_signing") { checkEcdsaSigning() },
            timed("signed_audit") { checkPersistedAuditChain(context) },
            timed("backup_integrity") { checkBackupSigningAndEncryption() },
            timed("network_policy") { checkNetworkSecurityPolicy(serverConfig) },
            timed("workmanager") { checkWorkManagerReady(context) },
            timed("radios") { checkBluetoothAndNfc(hardwareSnapshot) },
            timed("endpoints") {
                if (probeEndpoints) checkEndpointReachability(serverConfig, mcpComponents)
                else PreflightCheckItem("endpoints", "Endpoint Reachability", PreflightStatus.WARN, "Skipped probe (offline mode).", 0L)
            }
        )
        PreflightReport(
            checks = checks,
            totalDurationMs = (System.currentTimeMillis() - started).coerceAtLeast(0L)
        )
    }

    private fun timed(id: String, block: () -> PreflightCheckItem): PreflightCheckItem {
        val t0 = System.currentTimeMillis()
        return runCatching(block).getOrElse { err ->
            PreflightCheckItem(
                id = id,
                title = id.replace('_', ' ').replaceFirstChar { it.uppercase() },
                status = PreflightStatus.FAIL,
                detail = "Probe threw ${err.javaClass.simpleName}: ${err.message.orEmpty().take(120)}",
                durationMs = (System.currentTimeMillis() - t0).coerceAtLeast(0L)
            )
        }.let { item ->
            item.copy(durationMs = (System.currentTimeMillis() - t0).coerceAtLeast(0L))
        }
    }

    private fun checkKeystoreAesCipher(): PreflightCheckItem {
        val probe = "preflight-probe-${System.nanoTime()}"
        val encrypted = KeystoreCipher.encrypt(probe)
        val decrypted = KeystoreCipher.decrypt(encrypted)
        val ok = KeystoreCipher.isEncrypted(encrypted) && decrypted == probe && !encrypted.contains(probe)
        return PreflightCheckItem(
            id = "keystore_aes",
            title = "AES-256-GCM Secret Cipher",
            status = if (ok) PreflightStatus.PASS else PreflightStatus.FAIL,
            detail = if (ok) "Round-trip encryption/decryption verified without plaintext leakage."
            else "Cipher round-trip verification failed.",
            durationMs = 0L
        )
    }

    private fun checkEcdsaSigning(): PreflightCheckItem {
        val payload = "preflight-sig-${System.nanoTime()}"
        val sig = CryptoSecurityHelper.signApprovalPayload(payload)
        val valid = CryptoSecurityHelper.verifySignature(payload, sig)
        val tamperedRejected = !CryptoSecurityHelper.verifySignature("$payload-tampered", sig)
        val descriptor = CryptoSecurityHelper.getSigningKeyDescriptor()
        val ok = valid && tamperedRejected
        val status = when {
            !ok -> PreflightStatus.FAIL
            descriptor.keystoreBacked -> PreflightStatus.PASS
            else -> PreflightStatus.WARN
        }
        val detail = when {
            !ok -> "ECDSA-P256 signature verification failed."
            descriptor.keystoreBacked -> "Keystore-backed ${sig.algorithm} (${descriptor.securityLevelLabel}) [${descriptor.fingerprint}]."
            else -> "${sig.algorithm} verified using ${descriptor.securityLevelLabel} key [${descriptor.fingerprint}]."
        }
        return PreflightCheckItem("ecdsa_signing", "ECDSA-P256 Approval Signing", status, detail, 0L)
    }

    private fun checkPersistedAuditChain(context: Context): PreflightCheckItem {
        val store = SignedAuditLogStore(context)
        val verification = store.verifyChain()
        val status = if (verification.verified) PreflightStatus.PASS else PreflightStatus.FAIL
        val detail = if (verification.verified) {
            "Verified ${verification.recordCount} persisted record(s) · head #${verification.headHashShort}."
        } else {
            "Tampering or broken link detected (firstBrokenSeq=${verification.firstBrokenSeq}, sigFailures=${verification.signatureFailures})."
        }
        return PreflightCheckItem("signed_audit", "Persisted Signed Audit Chain", status, detail, 0L)
    }

    private fun checkBackupSigningAndEncryption(): PreflightCheckItem {
        val sample = """{"probe":"backup-self-check"}""".toByteArray(Charsets.UTF_8)
        val signed = BackupEncryptionHelper.signBackupEnvelope(sample)
        val enc = BackupEncryptionHelper.encryptWithPassphrase(signed, "preflight-pass")
        val dec = BackupEncryptionHelper.decryptWithPassphrase(enc, "preflight-pass").getOrNull()
        val verified = dec != null && BackupEncryptionHelper.verifyAndUnwrapSignedEnvelope(dec).getOrNull()?.contentEquals(sample) == true
        val wrongPassRejected = BackupEncryptionHelper.decryptWithPassphrase(enc, "wrong-pass").isFailure
        val ok = verified && wrongPassRejected
        return PreflightCheckItem(
            id = "backup_integrity",
            title = "Signed & Encrypted Backups",
            status = if (ok) PreflightStatus.PASS else PreflightStatus.FAIL,
            detail = if (ok) "PBKDF2 AES-256-GCM + ECDSA signed envelope round-trip verified."
            else "Backup encryption or signature check failed.",
            durationMs = 0L
        )
    }

    private fun checkNetworkSecurityPolicy(serverConfig: ServerConfig): PreflightCheckItem {
        val cleartextAllowedGlobal = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                NetworkSecurityPolicy.getInstance().isCleartextTrafficPermitted
            } else true
        }.getOrDefault(false)

        val base = serverConfig.baseUrl.trim()
        val isHttp = base.startsWith("http://", ignoreCase = true)
        val isLoopback = runCatching {
            val host = URI(base).host?.lowercase().orEmpty()
            host == "localhost" || host == "127.0.0.1" || host == "10.0.2.2"
        }.getOrDefault(false)

        return when {
            cleartextAllowedGlobal -> PreflightCheckItem(
                "network_policy",
                "Network Security Policy",
                PreflightStatus.WARN,
                "Global cleartext HTTP appears permitted by runtime policy.",
                0L
            )
            base.isNotBlank() && isHttp && !isLoopback -> PreflightCheckItem(
                "network_policy",
                "Network Security Policy",
                PreflightStatus.WARN,
                "Strict TLS enforced globally. Active server uses HTTP ($base) — switch to HTTPS via Tailscale Serve.",
                0L
            )
            else -> PreflightCheckItem(
                "network_policy",
                "Network Security Policy",
                PreflightStatus.PASS,
                "Global cleartext blocked; loopback-only dev HTTP permitted.",
                0L
            )
        }
    }

    private fun checkWorkManagerReady(context: Context): PreflightCheckItem {
        return runCatching {
            WorkManager.getInstance(context)
            PreflightCheckItem(
                "workmanager",
                "WorkManager Background Scheduler",
                PreflightStatus.PASS,
                "Durable job scheduler initialized and ready for backups & monitors.",
                0L
            )
        }.getOrElse { err ->
            PreflightCheckItem(
                "workmanager",
                "WorkManager Background Scheduler",
                PreflightStatus.WARN,
                "WorkManager unavailable in current context (${err.javaClass.simpleName}).",
                0L
            )
        }
    }

    private fun checkBluetoothAndNfc(snapshot: HardwareConnectionSnapshot): PreflightCheckItem {
        val bt = snapshot.bluetooth
        val nfc = snapshot.nfc
        val btDesc = when {
            !bt.isSupported -> "BT: unsupported"
            !bt.isEnabled -> "BT: off"
            !bt.permissionGranted -> "BT: permission needed"
            else -> "BT: ready (${bt.bondedDevices.size} bonded)"
        }
        val nfcDesc = when {
            !nfc.isSupported -> "NFC: unsupported"
            !nfc.isEnabled -> "NFC: off"
            nfc.readerModeActive -> "NFC: reader active"
            else -> "NFC: ready"
        }
        val status = if ((bt.isSupported && bt.isEnabled && bt.permissionGranted) || (nfc.isSupported && nfc.isEnabled)) {
            PreflightStatus.PASS
        } else {
            PreflightStatus.WARN
        }
        return PreflightCheckItem("radios", "Bluetooth & NFC Readiness", status, "$btDesc · $nfcDesc", 0L)
    }

    private fun checkEndpointReachability(
        serverConfig: ServerConfig,
        mcpComponents: List<McpComponent>
    ): PreflightCheckItem {
        val enabledMcp = mcpComponents.filter { it.enabled && it.endpointUrl.isNotBlank() }
        val host = serverConfig.host.trim()
        val serverReachable = if (host.isNotBlank()) {
            ServiceDiscoveryHelper.isTcpReachable(host, serverConfig.port, timeoutMs = 400)
        } else false

        val mcpReachableCount = enabledMcp.take(4).count { comp ->
            runCatching {
                val uri = URI(comp.endpointUrl.trim())
                val h = uri.host ?: return@runCatching false
                val p = if (uri.port > 0) uri.port else if (uri.scheme.equals("https", true)) 443 else 80
                ServiceDiscoveryHelper.isTcpReachable(h, p, timeoutMs = 350)
            }.getOrDefault(false)
        }

        val status = if (serverReachable || mcpReachableCount > 0) PreflightStatus.PASS else PreflightStatus.WARN
        val serverSummary = if (host.isBlank()) "Server host unset"
        else if (serverReachable) "$host:${serverConfig.port} reachable"
        else "$host:${serverConfig.port} unreachable"
        return PreflightCheckItem(
            id = "endpoints",
            title = "Endpoint Reachability",
            status = status,
            detail = "$serverSummary · MCP reachable: $mcpReachableCount/${enabledMcp.take(4).size} probed.",
            durationMs = 0L
        )
    }
}
