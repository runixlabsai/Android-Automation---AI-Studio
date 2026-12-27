package com.example.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import okhttp3.CertificatePinner
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.ByteArrayInputStream
import java.io.IOException
import java.security.KeyStore
import java.security.MessageDigest
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.util.Base64
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager
import kotlin.random.Random

/**
 * Optional TLS hardening configuration for private homelab / Tailscale hosts:
 * - [customCaPem]: X.509 PEM certificate trusted in addition to system CAs (avoids global cleartext).
 * - [pinnedHost] + [spkiSha256Pins]: strict OkHttp SHA-256 SPKI pins (format `"sha256/<base64>"`).
 */
data class TlsPinConfig(
    val customCaPem: String = "",
    val pinnedHost: String = "",
    val spkiSha256Pins: List<String> = emptyList(),
    val clientCertAlias: String = ""
) {
    val isConfigured: Boolean
        get() = customCaPem.isNotBlank() ||
            (pinnedHost.isNotBlank() && spkiSha256Pins.isNotEmpty()) ||
            clientCertAlias.isNotBlank()
}

/**
 * Shared OkHttp client & socket/TLS ConnectionPool for HTTP/2 multiplexing and keep-alive reuse
 * across Server Commander, MCP, Fleet, and multi-provider AI calls, plus non-blocking coroutine
 * exponential backoff and optional custom CA / SPKI certificate pinning.
 */
object HttpClientPool {

    private val sharedPool = ConnectionPool(8, 5, TimeUnit.MINUTES)

    val baseClient: OkHttpClient = OkHttpClient.Builder()
        .connectionPool(sharedPool)
        .followRedirects(false)
        .followSslRedirects(false)
        .retryOnConnectionFailure(true)
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    fun clientWithTimeouts(
        connectMs: Long,
        readMs: Long,
        writeMs: Long = readMs,
        tlsPinConfig: TlsPinConfig? = null,
        clientKeyManager: javax.net.ssl.KeyManager? = null
    ): OkHttpClient {
        val builder = baseClient.newBuilder()
            .connectTimeout(connectMs, TimeUnit.MILLISECONDS)
            .readTimeout(readMs, TimeUnit.MILLISECONDS)
            .writeTimeout(writeMs, TimeUnit.MILLISECONDS)
        if ((tlsPinConfig != null && tlsPinConfig.isConfigured) || clientKeyManager != null) {
            applyTlsPinConfig(builder, tlsPinConfig ?: TlsPinConfig(), clientKeyManager)
        }
        return builder.build()
    }

    /**
     * Validates a custom PEM certificate, mTLS client KeyManager, and/or SPKI SHA-256 pin configuration
     * without mutating the global [baseClient]. Returns an [OkHttpClient] scoped strictly to the configured trust.
     */
    fun buildPinnedClient(
        tlsPinConfig: TlsPinConfig,
        connectMs: Long = 10_000L,
        readMs: Long = 20_000L,
        clientKeyManager: javax.net.ssl.KeyManager? = null
    ): Result<OkHttpClient> = runCatching {
        require(tlsPinConfig.isConfigured || clientKeyManager != null) {
            "Provide a PEM certificate, mTLS client cert, or a pinned host with SHA-256 SPKI pin."
        }
        clientWithTimeouts(connectMs, readMs, readMs, tlsPinConfig, clientKeyManager)
    }

    fun computeSpkiSha256Pin(certificate: X509Certificate): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(certificate.publicKey.encoded)
        return "sha256/${Base64.getEncoder().encodeToString(digest)}"
    }

    fun normalizeSpkiPin(raw: String): String {
        val trimmed = raw.trim()
        require(trimmed.isNotEmpty()) { "SPKI pin cannot be empty." }
        val normalized = if (trimmed.startsWith("sha256/")) trimmed else "sha256/$trimmed"
        val b64 = normalized.removePrefix("sha256/")
        val decoded = runCatching { Base64.getDecoder().decode(b64) }.getOrNull()
        require(decoded != null && decoded.size == 32) {
            "SPKI pin must be a valid base64-encoded 32-byte SHA-256 digest (e.g. sha256/...)."
        }
        return normalized
    }

    private fun applyTlsPinConfig(
        builder: OkHttpClient.Builder,
        cfg: TlsPinConfig,
        clientKeyManager: javax.net.ssl.KeyManager? = null
    ) {
        val needCustomSsl = cfg.customCaPem.isNotBlank() || clientKeyManager != null
        if (needCustomSsl) {
            val trustManager: X509TrustManager = if (cfg.customCaPem.isNotBlank()) {
                val cf = CertificateFactory.getInstance("X.509")
                val certs = ByteArrayInputStream(cfg.customCaPem.toByteArray(Charsets.UTF_8)).use { input ->
                    cf.generateCertificates(input).filterIsInstance<X509Certificate>()
                }
                require(certs.isNotEmpty()) { "No valid X.509 certificates found in PEM input." }
                val ks = KeyStore.getInstance(KeyStore.getDefaultType()).apply { load(null, null) }
                certs.forEachIndexed { idx, cert -> ks.setCertificateEntry("custom_ca_$idx", cert) }
                val tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply {
                    init(ks)
                }
                tmf.trustManagers.filterIsInstance<X509TrustManager>().firstOrNull()
                    ?: error("No X509TrustManager available for custom CA.")
            } else {
                val tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply {
                    init(null as KeyStore?)
                }
                tmf.trustManagers.filterIsInstance<X509TrustManager>().firstOrNull()
                    ?: error("No default X509TrustManager available for mTLS.")
            }
            val keyManagers = clientKeyManager?.let { arrayOf(it) }
            val sslContext = SSLContext.getInstance("TLS").apply {
                init(keyManagers, arrayOf(trustManager), null)
            }
            builder.sslSocketFactory(sslContext.socketFactory, trustManager)
        }
        if (cfg.pinnedHost.isNotBlank() && cfg.spkiSha256Pins.isNotEmpty()) {
            val pinner = CertificatePinner.Builder().apply {
                cfg.spkiSha256Pins.forEach { rawPin ->
                    add(cfg.pinnedHost.trim(), normalizeSpkiPin(rawPin))
                }
            }.build()
            builder.certificatePinner(pinner)
        }
    }

    /**
     * Executes [request] and retries transient 429/502/503/504 responses or transient IOExceptions
     * for idempotent requests using non-blocking coroutine [delay] with jittered exponential backoff.
     */
    suspend fun <T> executeWithRetry(
        client: OkHttpClient,
        request: Request,
        maxRetries: Int = 2,
        retryOnHttpStatuses: Set<Int> = RETRYABLE_STATUSES,
        allowRetryOnPost: Boolean = false,
        handler: (Response) -> T
    ): T {
        val canRetryMethod = request.method.equals("GET", ignoreCase = true) ||
            request.method.equals("HEAD", ignoreCase = true) ||
            allowRetryOnPost
        val attempts = if (canRetryMethod) (1 + maxRetries.coerceAtLeast(0)) else 1

        var lastError: Throwable? = null
        for (attempt in 0 until attempts) {
            try {
                val response = client.newCall(request).execute()
                if (attempt < attempts - 1 && response.code in retryOnHttpStatuses) {
                    val retryAfterSec = response.header("Retry-After")?.toLongOrNull()
                    response.close()
                    delay(backoffDelayMs(attempt, retryAfterSec))
                    continue
                }
                return response.use(handler)
            } catch (ce: CancellationException) {
                throw ce
            } catch (ioe: IOException) {
                lastError = ioe
                if (attempt >= attempts - 1) throw ioe
                delay(backoffDelayMs(attempt, null))
            }
        }
        throw lastError ?: IOException("HTTP request failed after retries")
    }

    private fun backoffDelayMs(attempt: Int, retryAfterSec: Long?): Long {
        if (retryAfterSec != null && retryAfterSec in 1L..5L) {
            return retryAfterSec * 1000L
        }
        val base = 300L shl attempt.coerceAtMost(3)
        val jitter = Random.nextLong(40L, 140L)
        return (base + jitter).coerceAtMost(3_500L)
    }

    private val RETRYABLE_STATUSES = setOf(429, 502, 503, 504)
}
