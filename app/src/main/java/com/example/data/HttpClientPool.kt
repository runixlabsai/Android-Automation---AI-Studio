package com.example.data

import kotlinx.coroutines.CancellationException
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.random.Random

/**
 * Shared OkHttp client & socket/TLS ConnectionPool for HTTP/2 multiplexing and keep-alive reuse
 * across Server Commander, MCP, Fleet, and multi-provider AI calls, plus bounded exponential backoff.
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
        writeMs: Long = readMs
    ): OkHttpClient = baseClient.newBuilder()
        .connectTimeout(connectMs, TimeUnit.MILLISECONDS)
        .readTimeout(readMs, TimeUnit.MILLISECONDS)
        .writeTimeout(writeMs, TimeUnit.MILLISECONDS)
        .build()

    /**
     * Executes [request] and retries transient 429/502/503/504 responses or transient IOExceptions
     * for idempotent requests with bounded jittered exponential backoff.
     */
    fun <T> executeWithRetry(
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
                    val delayMs = backoffDelayMs(attempt, retryAfterSec)
                    sleepInterruptibly(delayMs)
                    continue
                }
                return response.use(handler)
            } catch (ce: CancellationException) {
                throw ce
            } catch (ioe: IOException) {
                lastError = ioe
                if (attempt >= attempts - 1) throw ioe
                sleepInterruptibly(backoffDelayMs(attempt, null))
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

    private fun sleepInterruptibly(delayMs: Long) {
        try {
            Thread.sleep(delayMs)
        } catch (ie: InterruptedException) {
            Thread.currentThread().interrupt()
            throw CancellationException("HTTP retry interrupted", ie)
        }
    }

    private val RETRYABLE_STATUSES = setOf(429, 502, 503, 504)
}
