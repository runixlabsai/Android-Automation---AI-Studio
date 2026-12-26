package com.example

import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.HttpClientPool
import com.example.data.KeystoreCipher
import com.example.data.MultiProviderAiClient
import com.example.data.ServerCommanderClient
import com.example.data.TlsPinConfig
import com.example.domain.BackupAutomationWorker
import com.example.domain.CryptoSecurityHelper
import com.example.domain.GovernanceMonitorWorker
import com.example.model.AllowlistedCommand
import com.example.model.ServerConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.ServerSocket
import java.util.Base64
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NetworkWorkersAndHardeningTest {

    @Test
    fun keystoreCipher_cachesKeySupportsThreadSafetyAndFailClosedPlaintextPolicy() {
        KeystoreCipher.clearKeyCacheForTest()
        val first = KeystoreCipher.encrypt("secret-token-alpha")
        assertTrue(KeystoreCipher.isEncrypted(first))
        assertEquals("secret-token-alpha", KeystoreCipher.decrypt(first))

        // Legacy migration permitted by default
        assertEquals("legacy-plain", KeystoreCipher.decrypt("legacy-plain", allowLegacyPlaintext = true))
        // Fail-closed rejects unprefixed plaintext
        assertEquals("", KeystoreCipher.decrypt("legacy-plain", allowLegacyPlaintext = false))
        // Malformed encrypted prefix fails closed
        assertEquals("", KeystoreCipher.decrypt("enc:v1:only-one-part", allowLegacyPlaintext = true))

        // Concurrent encrypt/decrypt across 8 threads sharing the cached key
        runBlocking {
            val results = (0 until 8).map { idx ->
                async(Dispatchers.IO) {
                    val sample = "parallel-secret-$idx"
                    val enc = KeystoreCipher.encrypt(sample)
                    KeystoreCipher.decrypt(enc) == sample
                }
            }.awaitAll()
            assertTrue(results.all { it })
        }
    }

    @Test
    fun httpClientPool_validatesSpkiPinsAndRejectsInvalidTlsConfigs() {
        val rawBytes = ByteArray(32) { it.toByte() }
        val validB64 = Base64.getEncoder().encodeToString(rawBytes)

        assertEquals("sha256/$validB64", HttpClientPool.normalizeSpkiPin(validB64))
        assertEquals("sha256/$validB64", HttpClientPool.normalizeSpkiPin("  sha256/$validB64  "))

        val invalidPins = listOf("", "   ", "sha256/short", "not!!valid!!base64")
        invalidPins.forEach { bad ->
            assertTrue("Expected failure for pin '$bad'", runCatching { HttpClientPool.normalizeSpkiPin(bad) }.isFailure)
        }

        // Empty config rejected
        assertTrue(HttpClientPool.buildPinnedClient(TlsPinConfig()).isFailure)
        // Corrupt PEM rejected
        assertTrue(HttpClientPool.buildPinnedClient(TlsPinConfig(customCaPem = "NOT A PEM")).isFailure)
        // Valid SPKI pin builds isolated client without mutating baseClient
        val pinned = HttpClientPool.buildPinnedClient(
            TlsPinConfig(pinnedHost = "100.64.0.10", spkiSha256Pins = listOf(validB64))
        )
        assertTrue(pinned.isSuccess)
        assertTrue(pinned.getOrThrow().certificatePinner.pins.isNotEmpty())
        assertTrue(HttpClientPool.baseClient.certificatePinner.pins.isEmpty())
    }

    @Test
    fun httpClientPool_suspendRetryRecoversFrom503AndRespectsPostPolicyAndCancellation() = runBlocking {
        val hits = AtomicInteger(0)
        withLoopbackServer { reqLine ->
            val n = hits.incrementAndGet()
            if (reqLine.startsWith("GET /flaky") && n == 1) {
                503 to """{"error":"busy"}"""
            } else if (reqLine.startsWith("GET /flaky")) {
                200 to """{"ok":true}"""
            } else {
                503 to """{"error":"no-retry"}"""
            }
        }.use { server ->
            val client = HttpClientPool.clientWithTimeouts(2_000L, 2_000L)

            val okBody = HttpClientPool.executeWithRetry(
                client = client,
                request = Request.Builder().url("http://127.0.0.1:${server.port}/flaky").get().build(),
                maxRetries = 2
            ) { it.body?.string().orEmpty() }
            assertEquals("""{"ok":true}""", okBody)
            assertEquals(2, hits.get())

            // POST without allowRetryOnPost executes only once
            hits.set(0)
            val postCode = HttpClientPool.executeWithRetry(
                client = client,
                request = Request.Builder()
                    .url("http://127.0.0.1:${server.port}/mutate")
                    .post("{}".toRequestBody("application/json".toMediaType()))
                    .build(),
                maxRetries = 2,
                allowRetryOnPost = false
            ) { it.code }
            assertEquals(503, postCode)
            assertEquals(1, hits.get())

            // Cancelled coroutine throws CancellationException immediately
            var caughtCancel = false
            val job = launch {
                try {
                    HttpClientPool.executeWithRetry(
                        client = client,
                        request = Request.Builder().url("http://127.0.0.1:${server.port}/cancel").get().build(),
                        maxRetries = 3
                    ) { resp ->
                        throw CancellationException("caller cancelled")
                    }
                } catch (_: CancellationException) {
                    caughtCancel = true
                }
            }
            job.join()
            assertTrue(caughtCancel)
        }
    }

    @Test
    fun multiProviderAiClient_parsesOpenAiAndClaudeSseFrames() {
        val openAiFrame = """
            {"model":"gpt-4o-mini","citations":["https://example.com/a","https://example.com/b"],"choices":[{"delta":{"content":"Hello "}}]}
        """.trimIndent()
        val (oModel, oDelta, oCites) = MultiProviderAiClient.parseOpenAiSseFrame(openAiFrame)
        assertEquals("gpt-4o-mini", oModel)
        assertEquals("Hello ", oDelta)
        assertEquals(listOf("https://example.com/a", "https://example.com/b"), oCites)

        val (cStartModel, cStartText) = MultiProviderAiClient.parseClaudeSseFrame(
            """{"type":"message_start","message":{"model":"claude-3-5-sonnet"}}"""
        )
        assertEquals("claude-3-5-sonnet", cStartModel)
        assertEquals("", cStartText)

        val (cDeltaModel, cDeltaText) = MultiProviderAiClient.parseClaudeSseFrame(
            """{"type":"content_block_delta","delta":{"text":"World"}}"""
        )
        assertNull(cDeltaModel)
        assertEquals("World", cDeltaText)

        val (cIgnoredModel, cIgnoredText) = MultiProviderAiClient.parseClaudeSseFrame(
            """{"type":"ping"}"""
        )
        assertNull(cIgnoredModel)
        assertEquals("", cIgnoredText)
    }

    @Test
    fun serverCommanderClient_handlesSuccess401AuditAnd422AgainstLoopbackServer() = runBlocking {
        val client = ServerCommanderClient()
        val token = "a".repeat(36)

        withLoopbackServer { reqLine ->
            when {
                reqLine.startsWith("GET /api/terminal/requests/pending") ->
                    200 to """{"pending":[{"id":"job_1","command":"git status","mode":"isolated","status":"pending","createdAt":"12:00"}]}"""
                reqLine.startsWith("GET /api/terminal/audit") ->
                    200 to """{"entries":[{"time":"12:01","event":"approved","id":"job_1","command":"git status"}]}"""
                reqLine.startsWith("POST /api/runTerminalScript") ->
                    422 to """{"command":"git-status","exitCode":128,"stdout":"","stderr":"not a git repo"}"""
                else ->
                    401 to """{"error":"Unauthorized token"}"""
            }
        }.use { server ->
            val cfg = ServerConfig(host = "127.0.0.1", port = server.port, authToken = token)

            val pending = client.fetchPendingRequests(cfg)
            assertTrue(pending.isSuccess)
            assertEquals("job_1", pending.getOrThrow().single().id)

            val audit = client.fetchAudit(cfg, limit = 10)
            assertTrue(audit.isSuccess)
            assertEquals("approved", audit.getOrThrow().single().event)
            assertEquals("git status", audit.getOrThrow().single().summary)

            val diag = client.runDiagnostic(cfg, AllowlistedCommand.GIT_STATUS)
            assertTrue(diag.isSuccess)
            assertEquals(128, diag.getOrThrow().exitCode)
            assertEquals("not a git repo", diag.getOrThrow().stderr)

            val unauthorized = client.fetchCapabilities(cfg)
            assertTrue(unauthorized.isFailure)
            val err = unauthorized.exceptionOrNull()
            assertTrue(err is ServerCommanderClient.HttpStatusException)
            assertEquals(401, (err as ServerCommanderClient.HttpStatusException).statusCode)
        }
    }

    @Test
    fun cryptoSecurityHelper_reportsSecurityLevelLabelAndWorkersExposeSafeConstants() {
        val descriptor = CryptoSecurityHelper.getSigningKeyDescriptor()
        assertTrue(descriptor.securityLevelLabel.isNotBlank())
        assertEquals("JVM Ephemeral", descriptor.securityLevelLabel)
        assertFalse(descriptor.keystoreBacked)
        assertEquals("backup_target_id", BackupAutomationWorker.KEY_TARGET_ID)

        val context: Context = ApplicationProvider.getApplicationContext()
        GovernanceMonitorWorker.ensureChannel(context)
        val mgr = context.getSystemService(NotificationManager::class.java)
        assertNotNull(mgr)
    }

    private class LoopbackHttpServer(
        private val serverSocket: ServerSocket,
        private val executor: java.util.concurrent.ExecutorService
    ) : AutoCloseable {
        val port: Int get() = serverSocket.localPort
        override fun close() {
            runCatching { serverSocket.close() }
            executor.shutdownNow()
        }
    }

    private fun withLoopbackServer(handler: (requestLine: String) -> Pair<Int, String>): LoopbackHttpServer {
        val serverSocket = ServerSocket(0, 16, java.net.InetAddress.getByName("127.0.0.1"))
        val executor = Executors.newCachedThreadPool()
        executor.execute {
            while (!serverSocket.isClosed) {
                val socket = runCatching { serverSocket.accept() }.getOrNull() ?: break
                executor.execute {
                    socket.use { s ->
                        val reader = BufferedReader(InputStreamReader(s.getInputStream()))
                        val requestLine = reader.readLine().orEmpty()
                        var contentLength = 0
                        while (true) {
                            val line = reader.readLine() ?: break
                            if (line.isEmpty()) break
                            if (line.lowercase().startsWith("content-length:")) {
                                contentLength = line.substringAfter(':').trim().toIntOrNull() ?: 0
                            }
                        }
                        if (contentLength > 0) {
                            val buf = CharArray(contentLength)
                            var read = 0
                            while (read < contentLength) {
                                val r = reader.read(buf, read, contentLength - read)
                                if (r <= 0) break
                                read += r
                            }
                        }
                        val (code, body) = handler(requestLine)
                        val bodyBytes = body.toByteArray(Charsets.UTF_8)
                        val reason = when (code) {
                            200 -> "OK"
                            401 -> "Unauthorized"
                            422 -> "Unprocessable Entity"
                            503 -> "Service Unavailable"
                            else -> "Response"
                        }
                        val out = s.getOutputStream()
                        out.write(
                            (
                                "HTTP/1.1 $code $reason\r\n" +
                                    "Content-Type: application/json\r\n" +
                                    "Content-Length: ${bodyBytes.size}\r\n" +
                                    "Connection: close\r\n\r\n"
                                ).toByteArray(Charsets.UTF_8)
                        )
                        out.write(bodyBytes)
                        out.flush()
                    }
                }
            }
        }
        return LoopbackHttpServer(serverSocket, executor)
    }
}
