package com.example.data

import com.example.domain.TailscaleSecurity
import com.example.model.McpAuthType
import com.example.model.McpComponent
import com.example.model.McpComponentType
import com.example.model.McpInvocationResult
import com.example.model.McpToolDescriptor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * Pooled HTTP/HTTPS MCP JSON-RPC 2.0 & generic connector client backed by OkHttp.
 * Accepts HTTPS public endpoints OR Tailscale (100.64.0.0/10) / loopback HTTP endpoints.
 * Redirects are disabled and response reads are strictly size-bounded.
 */
class McpClient {

    suspend fun discoverTools(
        component: McpComponent,
        secret: String
    ): Result<Pair<List<McpToolDescriptor>, List<String>>> = withContext(Dispatchers.IO) {
        runSuspendCatching {
            val endpoint = validateEndpointUrl(component.endpointUrl)
            if (component.componentType == McpComponentType.MCP_SERVER ||
                component.componentType == McpComponentType.LOCAL_BRIDGE
            ) {
                // Step 1: JSON-RPC initialize (best effort to read capabilities)
                val caps = mutableListOf<String>()
                val initPayload = jsonRpcEnvelope(
                    method = "initialize",
                    params = JSONObject().apply {
                        put("protocolVersion", component.protocolVersion.ifBlank { "2025-03-26" })
                        put("capabilities", JSONObject())
                        put("clientInfo", JSONObject().put("name", "android-automation-ai-studio").put("version", "1.4.0"))
                    }
                )
                runSuspendCatching {
                    val initRaw = sendRequest(endpoint, "POST", initPayload, buildAuthHeaders(component, secret), allowRetry = true)
                    val initJson = JSONObject(initRaw)
                    val capObj = initJson.optJSONObject("result")?.optJSONObject("capabilities")
                    capObj?.keys()?.forEach { caps.add(it) }
                }

                // Step 2: JSON-RPC tools/list
                val listPayload = jsonRpcEnvelope(method = "tools/list", params = JSONObject())
                val listRaw = sendRequest(endpoint, "POST", listPayload, buildAuthHeaders(component, secret), allowRetry = true)
                val listJson = JSONObject(listRaw)
                if (listJson.has("error")) {
                    error(listJson.getJSONObject("error").optString("message", "tools/list rejected"))
                }
                val toolsArr = listJson.optJSONObject("result")?.optJSONArray("tools") ?: JSONArray()
                val discovered = buildList {
                    for (i in 0 until minOf(toolsArr.length(), 64)) {
                        val t = toolsArr.optJSONObject(i) ?: continue
                        val name = t.optString("name").trim()
                        if (name.isEmpty()) continue
                        add(
                            McpToolDescriptor(
                                name = name,
                                description = t.optString("description", "Discovered via MCP tools/list"),
                                inputSchemaJson = t.optJSONObject("inputSchema")?.toString() ?: "{}",
                                sourceComponentId = component.id,
                                sourceComponentName = component.name,
                                isReadOnly = t.optJSONObject("annotations")?.optBoolean("readOnlyHint", true) ?: true
                            )
                        )
                    }
                }
                discovered to caps.distinct()
            } else {
                // REST / Webhook health probe
                val raw = sendRequest(endpoint, "GET", null, buildAuthHeaders(component, secret))
                val okTool = component.tools.ifEmpty {
                    listOf(
                        McpToolDescriptor(
                            name = "invoke",
                            description = "Send JSON payload to ${component.name}",
                            inputSchemaJson = """{"type":"object"}""",
                            sourceComponentId = component.id,
                            sourceComponentName = component.name,
                            isReadOnly = false
                        )
                    )
                }
                okTool to listOf("http:${raw.length}b")
            }
        }
    }

    suspend fun invokeTool(
        component: McpComponent,
        tool: McpToolDescriptor,
        argumentsJson: String,
        secret: String
    ): McpInvocationResult = withContext(Dispatchers.IO) {
        val started = System.currentTimeMillis()
        val now = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
        runSuspendCatching {
            val base = validateEndpointUrl(component.endpointUrl)
            val parsedArgs = if (argumentsJson.isBlank()) JSONObject() else JSONObject(argumentsJson)
            val rawResponse = if (component.componentType == McpComponentType.MCP_SERVER ||
                component.componentType == McpComponentType.LOCAL_BRIDGE
            ) {
                val rpc = jsonRpcEnvelope(
                    method = "tools/call",
                    params = JSONObject().apply {
                        put("name", tool.name)
                        put("arguments", parsedArgs)
                    }
                )
                sendRequest(base, "POST", rpc, buildAuthHeaders(component, secret), allowRetry = tool.isReadOnly)
            } else {
                val method = tool.httpMethod.uppercase().ifBlank { "POST" }
                val targetUrl = resolveRestTargetUrl(base, tool.relativePath, method, parsedArgs)
                validateEndpointUrl(targetUrl)
                val body = if (method == "GET") null else parsedArgs.toString()
                sendRequest(targetUrl, method, body, buildAuthHeaders(component, secret), allowRetry = tool.isReadOnly)
            }
            val pretty = runCatching { JSONObject(rawResponse).toString(2) }.getOrDefault(rawResponse)
            McpInvocationResult(
                componentId = component.id,
                toolName = tool.name,
                success = true,
                outputJson = pretty.take(12_000),
                latencyMs = System.currentTimeMillis() - started,
                timestamp = now
            )
        }.getOrElse { err ->
            McpInvocationResult(
                componentId = component.id,
                toolName = tool.name,
                success = false,
                outputJson = err.message ?: "Invocation failed",
                latencyMs = System.currentTimeMillis() - started,
                timestamp = now
            )
        }
    }

    private fun buildAuthHeaders(component: McpComponent, secret: String): Map<String, String> =
        buildMap {
            put("Content-Type", "application/json")
            put("Accept", "application/json, text/event-stream")
            if (secret.isNotBlank()) {
                when (component.authType) {
                    McpAuthType.BEARER_KEYSTORE -> put("Authorization", "Bearer $secret")
                    McpAuthType.API_KEY_HEADER -> put(component.authHeaderName.ifBlank { "X-API-Key" }, secret)
                    McpAuthType.NONE -> Unit
                }
            }
        }

    private fun jsonRpcEnvelope(method: String, params: JSONObject): String =
        JSONObject().apply {
            put("jsonrpc", "2.0")
            put("id", UUID.randomUUID().toString().take(8))
            put("method", method)
            put("params", params)
        }.toString()

    private suspend fun sendRequest(
        urlStr: String,
        method: String,
        body: String?,
        headers: Map<String, String>,
        allowRetry: Boolean = false
    ): String {
        val upperMethod = method.uppercase()
        val requiresBody = upperMethod in setOf("POST", "PUT", "PATCH")
        val reqBody = when {
            body != null -> body.toRequestBody(JSON_MEDIA_TYPE)
            requiresBody -> "".toRequestBody(JSON_MEDIA_TYPE)
            else -> null
        }
        val req = Request.Builder()
            .url(urlStr)
            .method(upperMethod, reqBody)
            .apply { headers.forEach { (k, v) -> header(k, v) } }
            .build()

        return HttpClientPool.executeWithRetry(
            client = mcpHttpClient,
            request = req,
            allowRetryOnPost = allowRetry
        ) { resp ->
            val code = resp.code
            val contentType = resp.header("Content-Type").orEmpty()
            val raw = resp.body?.byteStream()?.use {
                TailscaleSecurity.readBoundedBytes(it, MAX_MCP_RESPONSE_BYTES).toString(Charsets.UTF_8)
            }.orEmpty()
            if (code !in 200..299) {
                error("HTTP $code: ${raw.take(240).ifBlank { "MCP request failed" }}")
            }
            extractSseOrJsonPayload(raw, contentType)
        }
    }

    companion object {
        private const val MAX_MCP_RESPONSE_BYTES = 1_048_576L
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val mcpHttpClient by lazy { HttpClientPool.clientWithTimeouts(12_000L, 30_000L) }

        /**
         * Extracts the JSON-RPC frame from MCP Streamable HTTP (`text/event-stream`) responses
         * or returns trimmed plain JSON unchanged.
         */
        fun extractSseOrJsonPayload(rawBody: String, contentType: String = ""): String {
            val trimmed = rawBody.trim()
            val looksSse = contentType.contains("text/event-stream", ignoreCase = true) ||
                trimmed.startsWith("event:") ||
                trimmed.startsWith("data:")
            if (!looksSse) return trimmed

            val candidates = mutableListOf<String>()
            val currentData = StringBuilder()
            trimmed.lineSequence().forEach { line ->
                when {
                    line.startsWith("data:") -> {
                        val part = line.removePrefix("data:").trim()
                        if (part != "[DONE]") {
                            if (currentData.isNotEmpty()) currentData.append('\n')
                            currentData.append(part)
                        }
                    }
                    line.isBlank() -> {
                        if (currentData.isNotEmpty()) {
                            candidates.add(currentData.toString())
                            currentData.clear()
                        }
                    }
                }
            }
            if (currentData.isNotEmpty()) {
                candidates.add(currentData.toString())
            }
            return candidates.lastOrNull { it.trimStart().startsWith("{") }
                ?: candidates.lastOrNull()
                ?: trimmed
        }

        private inline fun <T> runSuspendCatching(block: () -> T): Result<T> =
            try {
                Result.success(block())
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                Result.failure(t)
            }

        private fun effectivePort(uri: URI): Int =
            if (uri.port != -1) uri.port else when (uri.scheme?.lowercase()) {
                "https" -> 443
                "http" -> 80
                else -> -1
            }

        /**
         * Validates that an MCP endpoint uses HTTPS, OR HTTP strictly to Tailscale/loopback hosts.
         */
        fun validateEndpointUrl(rawUrl: String): String {
            val trimmed = rawUrl.trim()
            require(trimmed.isNotEmpty()) { "Endpoint URL is not configured." }
            val uri = URI(trimmed)
            require(uri.rawUserInfo == null) { "Endpoint URL must not embed credentials." }
            val scheme = uri.scheme?.lowercase()
            val host = uri.host?.lowercase().orEmpty()
            require(host.isNotEmpty()) { "Invalid endpoint URL host." }
            when (scheme) {
                "https" -> return trimmed
                "http" -> {
                    require(TailscaleSecurity.isAllowedServerHost(host)) {
                        "HTTP MCP endpoints are only allowed on Tailscale (100.64.0.0/10) or loopback. Use HTTPS for public services."
                    }
                    return trimmed
                }
                else -> error("Endpoint URL must start with https:// (or http:// for Tailscale/loopback).")
            }
        }

        /**
         * Resolves REST connector URLs, substituting `{param}` path variables from JSON arguments
         * (URL-encoded) and appending unused scalar arguments as query parameters for GET calls.
         * Enforces strict same-origin and non-traversal constraints relative to [baseUrl].
         */
        fun resolveRestTargetUrl(
            baseUrl: String,
            relativePath: String,
            httpMethod: String,
            args: JSONObject
        ): String {
            val validatedBase = validateEndpointUrl(baseUrl)
            if (relativePath.isBlank()) return validatedBase
            val trimmedRel = relativePath.trim()
            require(!trimmedRel.contains("://") && !trimmedRel.startsWith("//") && !trimmedRel.contains('@')) {
                "Relative path cannot specify a different scheme or authority."
            }
            require(!trimmedRel.split('/', '\\', '?').any { it == ".." || it.equals("%2e%2e", ignoreCase = true) }) {
                "Relative path cannot contain parent directory traversal."
            }
            val consumedKeys = mutableSetOf<String>()
            val placeholderRegex = Regex("\\{([a-zA-Z0-9_]+)\\}")
            val resolvedPath = placeholderRegex.replace(trimmedRel) { match ->
                val key = match.groupValues[1]
                consumedKeys.add(key)
                val raw = args.optString(key, "").trim()
                val fallback = if (key == "tailnet" && raw.isEmpty()) "-" else raw
                require(fallback != ".." && fallback != ".") {
                    "Invalid path parameter '$key'."
                }
                URLEncoder.encode(fallback, "UTF-8").replace("+", "%20")
            }
            val joined = "${validatedBase.trimEnd('/')}/${resolvedPath.trimStart('/')}"
            val baseUri = URI(validatedBase).normalize()
            val joinedUri = URI(joined).normalize()
            require(joinedUri.scheme.equals(baseUri.scheme, ignoreCase = true)) { "Target URL scheme mismatch." }
            require(joinedUri.host != null && joinedUri.host.equals(baseUri.host, ignoreCase = true)) {
                "Target URL host escapes configured endpoint."
            }
            require(effectivePort(joinedUri) == effectivePort(baseUri)) {
                "Target URL port escapes configured endpoint."
            }
            require(joinedUri.rawUserInfo == null) { "Target URL must not contain userInfo." }
            val basePath = baseUri.path.orEmpty().trimEnd('/')
            val targetPath = joinedUri.path.orEmpty()
            if (basePath.isNotEmpty()) {
                require(targetPath == basePath || targetPath.startsWith("$basePath/")) {
                    "Target URL escapes configured base path."
                }
            }

            if (!httpMethod.equals("GET", ignoreCase = true)) return joined

            val remaining = buildList {
                val keys = args.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    if (k in consumedKeys) continue
                    val v = args.opt(k)
                    if (v != null && v !is JSONObject && v !is JSONArray && v != JSONObject.NULL) {
                        val encK = URLEncoder.encode(k, "UTF-8")
                        val encV = URLEncoder.encode(v.toString(), "UTF-8")
                        add("$encK=$encV")
                    }
                }
            }
            if (remaining.isEmpty()) return joined
            val sep = if ("?" in joined) "&" else "?"
            return "$joined$sep${remaining.joinToString("&")}"
        }
    }
}
