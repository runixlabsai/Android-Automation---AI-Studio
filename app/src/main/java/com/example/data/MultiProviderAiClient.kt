package com.example.data

import android.graphics.Bitmap
import com.example.domain.TailscaleSecurity
import com.example.model.AiProvider
import com.example.model.ChatMessage
import com.example.model.ProviderChatResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.Base64

/**
 * Pure HTTPS client (zero extra dependencies) for non-Gemini AI providers:
 * Grok (xAI), ChatGPT (OpenAI), Claude (Anthropic), Perplexity, and DeepSeek.
 *
 * Supports real SSE token streaming, non-streaming Arena calls, Perplexity citations,
 * vision attachments, and lightweight API key health checks.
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
        runCatching {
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
        runCatching {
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

    private fun streamOpenAiCompatible(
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

    private fun streamAnthropicClaude(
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

    private fun executeSseOrJson(
        urlStr: String,
        headers: Map<String, String>,
        body: String,
        onEvent: (payload: String, isFullJson: Boolean) -> Unit
    ) {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            instanceFollowRedirects = false
            connectTimeout = 15_000
            readTimeout = 60_000
            doOutput = true
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        try {
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            if (code !in 200..299) {
                val raw = conn.errorStream?.use {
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

            val contentType = conn.contentType.orEmpty().lowercase()
            if (contentType.contains("text/event-stream")) {
                var totalBytes = 0L
                BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { reader ->
                    while (true) {
                        val line = reader.readLine() ?: break
                        totalBytes += line.length
                        require(totalBytes <= MAX_RESPONSE_BYTES) { "Stream exceeded 1 MB safety ceiling." }
                        if (line.startsWith("data:")) {
                            val data = line.removePrefix("data:").trim()
                            if (data == "[DONE]") break
                            if (data.isNotEmpty()) onEvent(data, false)
                        }
                    }
                }
            } else {
                val raw = conn.inputStream.use {
                    TailscaleSecurity.readBoundedBytes(it, MAX_RESPONSE_BYTES).toString(Charsets.UTF_8)
                }
                onEvent(raw, true)
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun encodeJpegBase64(bitmap: Bitmap): String {
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 78, out)
        return Base64.getEncoder().encodeToString(out.toByteArray())
    }

    companion object {
        private const val MAX_RESPONSE_BYTES = 1_048_576L
    }
}
