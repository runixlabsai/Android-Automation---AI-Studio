package com.example.data

import com.example.domain.TailscaleSecurity
import com.example.model.McpAuthType
import com.example.model.McpComponent
import com.example.model.McpComponentType
import com.example.model.McpInvocationResult
import com.example.model.McpToolDescriptor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * Pure HTTP/HTTPS MCP JSON-RPC 2.0 & generic connector client (zero extra dependencies).
 * Accepts HTTPS public endpoints OR Tailscale (100.64.0.0/10) / loopback HTTP endpoints.
 * Redirects are disabled and response reads are strictly size-bounded.
 */
class McpClient {

    suspend fun discoverTools(
        component: McpComponent,
        secret: String
    ): Result<Pair<List<McpToolDescriptor>, List<String>>> = withContext(Dispatchers.IO) {
        runCatching {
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
                runCatching {
                    val initRaw = sendRequest(endpoint, "POST", initPayload, buildAuthHeaders(component, secret))
                    val initJson = JSONObject(initRaw)
                    val capObj = initJson.optJSONObject("result")?.optJSONObject("capabilities")
                    capObj?.keys()?.forEach { caps.add(it) }
                }

                // Step 2: JSON-RPC tools/list
                val listPayload = jsonRpcEnvelope(method = "tools/list", params = JSONObject())
                val listRaw = sendRequest(endpoint, "POST", listPayload, buildAuthHeaders(component, secret))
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
        runCatching {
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
                sendRequest(base, "POST", rpc, buildAuthHeaders(component, secret))
            } else {
                val targetUrl = if (tool.relativePath.isNotBlank()) {
                    "${base.trimEnd('/')}/${tool.relativePath.trimStart('/')}"
                } else base
                validateEndpointUrl(targetUrl)
                val method = tool.httpMethod.uppercase().ifBlank { "POST" }
                val body = if (method == "GET") null else parsedArgs.toString()
                sendRequest(targetUrl, method, body, buildAuthHeaders(component, secret))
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
            put("Accept", "application/json")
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

    private fun sendRequest(
        urlStr: String,
        method: String,
        body: String?,
        headers: Map<String, String>
    ): String {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            instanceFollowRedirects = false
            connectTimeout = 12_000
            readTimeout = 30_000
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
            if (body != null) doOutput = true
        }
        try {
            if (body != null) {
                conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val raw = stream?.use {
                TailscaleSecurity.readBoundedBytes(it, MAX_MCP_RESPONSE_BYTES).toString(Charsets.UTF_8)
            }.orEmpty()
            if (code !in 200..299) {
                error("HTTP $code: ${raw.take(240).ifBlank { "MCP request failed" }}")
            }
            return raw
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        private const val MAX_MCP_RESPONSE_BYTES = 1_048_576L

        /**
         * Validates that an MCP endpoint uses HTTPS, OR HTTP strictly to Tailscale/loopback hosts.
         */
        fun validateEndpointUrl(rawUrl: String): String {
            val trimmed = rawUrl.trim()
            require(trimmed.isNotEmpty()) { "Endpoint URL is not configured." }
            val uri = URI(trimmed)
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
    }
}
