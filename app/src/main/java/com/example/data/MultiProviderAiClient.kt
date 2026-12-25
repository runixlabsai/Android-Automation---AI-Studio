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
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Base64

/**
 * Pure HTTPS client (zero extra dependencies) for non-Gemini AI providers:
 * Grok (xAI), ChatGPT (OpenAI), Claude (Anthropic), Perplexity, and DeepSeek.
 *
 * Keys are supplied per-device from AiProviderKeyStore (Android Keystore AES-256-GCM).
 * Redirects are disabled and response bodies are size-bounded.
 */
class MultiProviderAiClient {

    suspend fun sendChat(
        provider: AiProvider,
        model: String,
        apiKey: String,
        systemPrompt: String,
        history: List<ChatMessage>,
        userMessage: String,
        attachedImage: Bitmap? = null
    ): Result<ProviderChatResult> = withContext(Dispatchers.IO) {
        runCatching {
            require(provider != AiProvider.GEMINI) { "Gemini routes through Firebase AI Logic." }
            require(apiKey.isNotBlank()) { "API key missing for ${provider.displayName}. Open AI Providers to add your key." }

            if (provider == AiProvider.CLAUDE) {
                callAnthropicClaude(model, apiKey, systemPrompt, history, userMessage, attachedImage)
            } else {
                callOpenAiCompatible(provider, model, apiKey, systemPrompt, history, userMessage, attachedImage)
            }
        }
    }

    private fun callOpenAiCompatible(
        provider: AiProvider,
        model: String,
        apiKey: String,
        systemPrompt: String,
        history: List<ChatMessage>,
        userMessage: String,
        attachedImage: Bitmap?
    ): ProviderChatResult {
        val messages = JSONArray().apply {
            put(JSONObject().put("role", "system").put("content", systemPrompt))
            history.takeLast(12).forEach { msg ->
                put(
                    JSONObject()
                        .put("role", if (msg.role == "model") "assistant" else "user")
                        .put("content", msg.content)
                )
            }
            if (attachedImage != null && provider.supportsVision) {
                val b64 = encodeJpegBase64(attachedImage)
                val parts = JSONArray().apply {
                    put(JSONObject().put("type", "text").put("text", userMessage))
                    put(
                        JSONObject()
                            .put("type", "image_url")
                            .put("image_url", JSONObject().put("url", "data:image/jpeg;base64,$b64"))
                    )
                }
                put(JSONObject().put("role", "user").put("content", parts))
            } else {
                put(JSONObject().put("role", "user").put("content", userMessage))
            }
        }

        val body = JSONObject().apply {
            put("model", model.ifBlank { provider.defaultModel })
            put("messages", messages)
            put("stream", false)
        }

        val responseJson = postJson(
            urlStr = provider.endpointUrl,
            headers = mapOf(
                "Authorization" to "Bearer $apiKey",
                "Content-Type" to "application/json"
            ),
            body = body.toString()
        )

        val root = JSONObject(responseJson)
        val choices = root.optJSONArray("choices")
        require(choices != null && choices.length() > 0) {
            "${provider.displayName} returned no choices."
        }
        val text = choices.getJSONObject(0)
            .optJSONObject("message")
            ?.optString("content", "")
            ?.trim()
            .orEmpty()
        require(text.isNotEmpty()) { "${provider.displayName} returned an empty response." }

        val citations = buildList {
            val citeArr = root.optJSONArray("citations")
            if (citeArr != null) {
                for (i in 0 until minOf(citeArr.length(), 10)) {
                    citeArr.optString(i).trim().takeIf { it.isNotEmpty() }?.let { add(it) }
                }
            }
        }

        return ProviderChatResult(
            text = text,
            modelUsed = root.optString("model", model),
            citations = citations
        )
    }

    private fun callAnthropicClaude(
        model: String,
        apiKey: String,
        systemPrompt: String,
        history: List<ChatMessage>,
        userMessage: String,
        attachedImage: Bitmap?
    ): ProviderChatResult {
        val messages = JSONArray().apply {
            history.takeLast(12).forEach { msg ->
                put(
                    JSONObject()
                        .put("role", if (msg.role == "model") "assistant" else "user")
                        .put("content", msg.content)
                )
            }
            if (attachedImage != null) {
                val b64 = encodeJpegBase64(attachedImage)
                val blocks = JSONArray().apply {
                    put(
                        JSONObject()
                            .put("type", "image")
                            .put(
                                "source",
                                JSONObject()
                                    .put("type", "base64")
                                    .put("media_type", "image/jpeg")
                                    .put("data", b64)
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
        }

        val responseJson = postJson(
            urlStr = AiProvider.CLAUDE.endpointUrl,
            headers = mapOf(
                "x-api-key" to apiKey,
                "anthropic-version" to "2023-06-01",
                "Content-Type" to "application/json"
            ),
            body = body.toString()
        )

        val root = JSONObject(responseJson)
        val contentArr = root.optJSONArray("content")
        val text = buildString {
            if (contentArr != null) {
                for (i in 0 until contentArr.length()) {
                    val block = contentArr.optJSONObject(i) ?: continue
                    if (block.optString("type") == "text") {
                        append(block.optString("text"))
                    }
                }
            }
        }.trim()
        require(text.isNotEmpty()) { "Claude returned an empty response." }

        return ProviderChatResult(
            text = text,
            modelUsed = root.optString("model", model),
            citations = emptyList()
        )
    }

    private fun postJson(
        urlStr: String,
        headers: Map<String, String>,
        body: String
    ): String {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            instanceFollowRedirects = false
            connectTimeout = 15_000
            readTimeout = 45_000
            doOutput = true
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        try {
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val raw = stream?.use {
                TailscaleSecurity.readBoundedBytes(it, MAX_RESPONSE_BYTES).toString(Charsets.UTF_8)
            }.orEmpty()
            if (code !in 200..299) {
                val parsedErr = runCatching {
                    val j = JSONObject(raw)
                    j.optJSONObject("error")?.optString("message")
                        ?: j.optString("error").takeIf { it.isNotBlank() }
                        ?: j.optString("message").takeIf { it.isNotBlank() }
                }.getOrNull()
                error("HTTP $code: ${parsedErr ?: raw.take(240).ifBlank { "Request failed" }}")
            }
            return raw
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
        private const val MAX_RESPONSE_BYTES = 1_048_576L // 1 MB safety ceiling
    }
}
