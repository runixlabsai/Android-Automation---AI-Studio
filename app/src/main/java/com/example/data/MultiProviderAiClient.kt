package com.example.data

import android.graphics.Bitmap
import com.example.domain.TailscaleSecurity
import com.example.model.AiProvider
import com.example.model.ChatMessage
import com.example.model.ProviderChatResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.roundToInt
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.io.InputStreamReader
import java.util.Base64

/**
 * Pooled HTTPS client backed by OkHttp for non-Gemini AI providers:
 * Grok (xAI), ChatGPT (OpenAI), Claude (Anthropic), Perplexity, and DeepSeek.
 *
 * Supports real SSE token streaming, non-streaming Arena calls, Perplexity citations,
 * vision attachments, bounded retries on rate-limits, and lightweight API key health checks.
 */
class MultiProviderAiClient {

    suspend fun streamChat(
        provider: AiProvider,
        model: String,
        apiKey: String,
        systemPrompt: String,
        history: List<ChatMessage>,
        userMessage: String,
        attachedImage: Bitmap? = null,
        onChunk: (String) -> Unit
    ): Result<ProviderChatResult> = withContext(Dispatchers.IO) {
        runSuspendCatching {
            require(provider != AiProvider.GEMINI) { "Gemini routes through Firebase AI Logic." }
            require(apiKey.isNotBlank()) { "API key missing for ${provider.displayName}. Open Providers to add your key." }
            if (provider == AiProvider.CLAUDE) {
                streamAnthropicClaude(model, apiKey, systemPrompt, history, userMessage, attachedImage, onChunk)
            } else {
                streamOpenAiCompatible(provider, model, apiKey, systemPrompt, history, userMessage, attachedImage, onChunk)
            }
        }
    }

    suspend fun sendChat(
        provider: AiProvider,
        model: String,
        apiKey: String,
        systemPrompt: String,
        history: List<ChatMessage>,
        userMessage: String,
        attachedImage: Bitmap? = null
    ): Result<ProviderChatResult> = streamChat(
        provider, model, apiKey, systemPrompt, history, userMessage, attachedImage, onChunk = {}
    )

    suspend fun testApiKey(
        provider: AiProvider,
        model: String,
        apiKey: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runSuspendCatching {
            require(provider != AiProvider.GEMINI) { "Gemini requires no API key." }
            require(apiKey.trim().length >= 12) { "Key looks too short." }
            val start = System.currentTimeMillis()
            val res = streamChat(
                provider = provider,
                model = model,
                apiKey = apiKey.trim(),
                systemPrompt = "Reply with OK only.",
                history = emptyList(),
                userMessage = "ping",
                onChunk = {}
            ).getOrThrow()
            val elapsed = System.currentTimeMillis() - start
            "OK · ${res.modelUsed} (${elapsed}ms)"
        }
    }

    private inline fun <T> runSuspendCatching(block: () -> T): Result<T> =
        try {
            Result.success(block())
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }

    private suspend fun streamOpenAiCompatible(
        provider: AiProvider,
        model: String,
        apiKey: String,
        systemPrompt: String,
        history: List<ChatMessage>,
        userMessage: String,
        attachedImage: Bitmap?,
        onChunk: (String) -> Unit
    ): ProviderChatResult {
        val messages = buildOpenAiMessages(provider, systemPrompt, history, userMessage, attachedImage)
        val body = JSONObject().apply {
            put("model", model.ifBlank { provider.defaultModel })
            put("messages", messages)
            put("stream", true)
        }
        val headers = mapOf(
            "Authorization" to "Bearer $apiKey",
            "Content-Type" to "application/json",
            "Accept" to "text/event-stream, application/json"
        )
        val buffer = StringBuilder()
        val citations = linkedSetOf<String>()
        var modelUsed = model.ifBlank { provider.defaultModel }

        executeSseOrJson(provider.endpointUrl, headers, body.toString()) { payload, isFullJson ->
            if (isFullJson) {
                val root = JSONObject(payload)
                modelUsed = root.optString("model", modelUsed)
                root.optJSONArray("citations")?.let { arr ->
                    for (i in 0 until minOf(arr.length(), 10)) {
                        arr.optString(i).trim().takeIf { it.isNotEmpty() }?.let { citations.add(it) }
                    }
                }
                val text = root.optJSONArray("choices")
                    ?.optJSONObject(0)
                    ?.optJSONObject("message")
                    ?.optString("content", "")
                    .orEmpty()
                if (text.isNotEmpty()) {
                    buffer.clear()
                    buffer.append(text)
                    onChunk(buffer.toString())
                }
            } else {
                runCatching {
                    val chunk = JSONObject(payload)
                    modelUsed = chunk.optString("model", modelUsed)
                    chunk.optJSONArray("citations")?.let { arr ->
                        for (i in 0 until minOf(arr.length(), 10)) {
                            arr.optString(i).trim().takeIf { it.isNotEmpty() }?.let { citations.add(it) }
                        }
                    }
                    val delta = chunk.optJSONArray("choices")
                        ?.optJSONObject(0)
                        ?.optJSONObject("delta")
                        ?.optString("content", "")
                        .orEmpty()
                    if (delta.isNotEmpty()) {
                        buffer.append(delta)
                        onChunk(buffer.toString())
                    }
                }
            }
        }

        val finalText = buffer.toString().trim()
        require(finalText.isNotEmpty()) { "${provider.displayName} returned an empty response." }
        return ProviderChatResult(finalText, modelUsed, citations.toList())
    }

    private suspend fun streamAnthropicClaude(
        model: String,
        apiKey: String,
        systemPrompt: String,
        history: List<ChatMessage>,
        userMessage: String,
        attachedImage: Bitmap?,
        onChunk: (String) -> Unit
    ): ProviderChatResult {
        val messages = JSONArray().apply {
            history.takeLast(12).forEach { msg ->
                put(JSONObject().put("role", if (msg.role == "model") "assistant" else "user").put("content", msg.content))
            }
            if (attachedImage != null) {
                val b64 = encodeJpegBase64(attachedImage)
                val blocks = JSONArray().apply {
                    put(
                        JSONObject().put("type", "image").put(
                            "source",
                            JSONObject().put("type", "base64").put("media_type", "image/jpeg").put("data", b64)
                        )
                    )
                    put(JSONObject().put("type", "text").put("text", userMessage))
                }
                put(JSONObject().put("role", "user").put("content", blocks))
            } else {
                put(JSONObject().put("role", "user").put("content", userMessage))
            }
        }
        val body = JSONObject().apply {
            put("model", model.ifBlank { AiProvider.CLAUDE.defaultModel })
            put("max_tokens", 2048)
            put("system", systemPrompt)
            put("messages", messages)
            put("stream", true)
        }
        val headers = mapOf(
            "x-api-key" to apiKey,
            "anthropic-version" to "2023-06-01",
            "Content-Type" to "application/json",
            "Accept" to "text/event-stream, application/json"
        )
        val buffer = StringBuilder()
        var modelUsed = model.ifBlank { AiProvider.CLAUDE.defaultModel }

        executeSseOrJson(AiProvider.CLAUDE.endpointUrl, headers, body.toString()) { payload, isFullJson ->
            if (isFullJson) {
                val root = JSONObject(payload)
                modelUsed = root.optString("model", modelUsed)
                val arr = root.optJSONArray("content")
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val b = arr.optJSONObject(i) ?: continue
                        if (b.optString("type") == "text") buffer.append(b.optString("text"))
                    }
                    onChunk(buffer.toString())
                }
            } else {
                runCatching {
                    val ev = JSONObject(payload)
                    when (ev.optString("type")) {
                        "message_start" -> ev.optJSONObject("message")?.optString("model")?.takeIf { it.isNotBlank() }?.let { modelUsed = it }
                        "content_block_delta" -> {
                            val deltaText = ev.optJSONObject("delta")?.optString("text", "").orEmpty()
                            if (deltaText.isNotEmpty()) {
                                buffer.append(deltaText)
                                onChunk(buffer.toString())
                            }
                        }
                    }
                }
            }
        }

        val finalText = buffer.toString().trim()
        require(finalText.isNotEmpty()) { "Claude returned an empty response." }
        return ProviderChatResult(finalText, modelUsed, emptyList())
    }

    private fun buildOpenAiMessages(
        provider: AiProvider,
        systemPrompt: String,
        history: List<ChatMessage>,
        userMessage: String,
        attachedImage: Bitmap?
    ): JSONArray = JSONArray().apply {
        put(JSONObject().put("role", "system").put("content", systemPrompt))
        history.takeLast(12).forEach { msg ->
            put(JSONObject().put("role", if (msg.role == "model") "assistant" else "user").put("content", msg.content))
        }
        if (attachedImage != null && provider.supportsVision) {
            val b64 = encodeJpegBase64(attachedImage)
            val parts = JSONArray().apply {
                put(JSONObject().put("type", "text").put("text", userMessage))
                put(JSONObject().put("type", "image_url").put("image_url", JSONObject().put("url", "data:image/jpeg;base64,$b64")))
            }
            put(JSONObject().put("role", "user").put("content", parts))
        } else {
            put(JSONObject().put("role", "user").put("content", userMessage))
        }
    }

    private suspend fun executeSseOrJson(
        urlStr: String,
        headers: Map<String, String>,
        body: String,
        onEvent: (payload: String, isFullJson: Boolean) -> Unit
    ) {
        val req = Request.Builder()
            .url(urlStr)
            .post(body.toRequestBody(JSON_MEDIA_TYPE))
            .apply { headers.forEach { (k, v) -> header(k, v) } }
            .build()

        HttpClientPool.executeWithRetry(
            client = aiHttpClient,
            request = req,
            maxRetries = 2,
            allowRetryOnPost = true
        ) { resp ->
            val code = resp.code
            val respBody = resp.body
            if (code !in 200..299) {
                val raw = respBody?.byteStream()?.use {
                    TailscaleSecurity.readBoundedBytes(it, MAX_RESPONSE_BYTES).toString(Charsets.UTF_8)
                }.orEmpty()
                val parsedErr = runCatching {
                    val j = JSONObject(raw)
                    j.optJSONObject("error")?.optString("message")
                        ?: j.optString("error").takeIf { it.isNotBlank() }
                        ?: j.optString("message").takeIf { it.isNotBlank() }
                }.getOrNull()
                error("HTTP $code: ${parsedErr ?: raw.take(240).ifBlank { "Request failed" }}")
            }

            val contentType = resp.header("Content-Type").orEmpty().lowercase()
            val input = respBody?.byteStream() ?: return@executeWithRetry
            if (contentType.contains("text/event-stream")) {
                var totalBytes = 0L
                BufferedReader(InputStreamReader(input, Charsets.UTF_8)).use { reader ->
                    while (true) {
                        val line = reader.readLine() ?: break
                        totalBytes += line.toByteArray(Charsets.UTF_8).size + 1
                        require(totalBytes <= MAX_RESPONSE_BYTES) { "Stream exceeded 1 MB safety ceiling." }
                        if (line.startsWith("data:")) {
                            val data = line.removePrefix("data:").trim()
                            if (data == "[DONE]") break
                            if (data.isNotEmpty()) onEvent(data, false)
                        }
                    }
                }
            } else {
                val raw = input.use {
                    TailscaleSecurity.readBoundedBytes(it, MAX_RESPONSE_BYTES).toString(Charsets.UTF_8)
                }
                onEvent(raw, true)
            }
        }
    }

    private fun encodeJpegBase64(bitmap: Bitmap): String {
        val scaled = scaleBitmapIfNeeded(bitmap, MAX_VISION_DIMENSION)
        return try {
            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, 78, out)
            Base64.getEncoder().encodeToString(out.toByteArray())
        } finally {
            if (scaled !== bitmap) scaled.recycle()
        }
    }

    companion object {
        private const val MAX_RESPONSE_BYTES = 1_048_576L
        internal const val MAX_VISION_DIMENSION = 1536
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val aiHttpClient by lazy { HttpClientPool.clientWithTimeouts(15_000L, 60_000L) }

        internal fun parseOpenAiSseFrame(payload: String): Triple<String?, String, List<String>> {
            val chunk = JSONObject(payload)
            val model = chunk.optString("model").takeIf { it.isNotBlank() }
            val cites = buildList {
                chunk.optJSONArray("citations")?.let { arr ->
                    for (i in 0 until minOf(arr.length(), 10)) {
                        arr.optString(i).trim().takeIf { it.isNotEmpty() }?.let { add(it) }
                    }
                }
            }
            val delta = chunk.optJSONArray("choices")
                ?.optJSONObject(0)
                ?.optJSONObject("delta")
                ?.optString("content", "")
                .orEmpty()
            return Triple(model, delta, cites)
        }

        internal fun parseClaudeSseFrame(payload: String): Pair<String?, String> {
            val ev = JSONObject(payload)
            return when (ev.optString("type")) {
                "message_start" -> ev.optJSONObject("message")?.optString("model")?.takeIf { it.isNotBlank() } to ""
                "content_block_delta" -> null to ev.optJSONObject("delta")?.optString("text", "").orEmpty()
                else -> null to ""
            }
        }

        internal fun scaleBitmapIfNeeded(bitmap: Bitmap, maxDimension: Int = MAX_VISION_DIMENSION): Bitmap {
            val largest = max(bitmap.width, bitmap.height)
            if (largest <= maxDimension || largest <= 0) return bitmap
            val scale = maxDimension.toFloat() / largest.toFloat()
            val targetW = (bitmap.width * scale).roundToInt().coerceAtLeast(1)
            val targetH = (bitmap.height * scale).roundToInt().coerceAtLeast(1)
            return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
        }
    }
}
