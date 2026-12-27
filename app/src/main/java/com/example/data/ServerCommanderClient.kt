package com.example.data

import com.example.domain.ApprovalSignature
import com.example.domain.SigningKeyDescriptor
import com.example.domain.TailscaleSecurity
import com.example.model.AllowlistedCommand
import com.example.model.AuditEntry
import com.example.model.DiagnosticOutput
import com.example.model.PersistentSessionInfo
import com.example.model.ReplacementPair
import com.example.model.ServerCapabilities
import com.example.model.ServerConfig
import com.example.model.ServerLogEntry
import com.example.model.TerminalJob
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Real HTTP client targeting the Tailscale-bound Server Commander API routes
 * documented in serverModules/apiRoutes.js and serverModules/openapi.js.
 */
class ServerCommanderClient {

    private val json = Json { ignoreUnknownKeys = true }

    private inline fun <T> runSuspendCatching(block: () -> T): Result<T> =
        try {
            Result.success(block())
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }

    private fun validateConfig(config: ServerConfig) {
        if (!TailscaleSecurity.isAllowedServerHost(config.host)) {
            throw IllegalArgumentException("Host must be a Tailscale IPv4 (100.64.0.0/10) or loopback (127.0.0.1).")
        }
        if (!TailscaleSecurity.isValidPort(config.port)) {
            throw IllegalArgumentException("Port must be between 1024 and 65535.")
        }
        if (config.authToken.length < 32) {
            throw IllegalArgumentException("API bearer token must be at least 32 characters.")
        }
    }

    suspend fun fetchCapabilities(config: ServerConfig): Result<ServerCapabilities> =
        withContext(Dispatchers.IO) {
            runSuspendCatching {
                validateConfig(config)
                val body = requestJson(config, "GET", "/api/capabilities")
                val obj = json.parseToJsonElement(body).jsonObject
                val term = obj["terminal"] as? JsonObject
                ServerCapabilities(
                    network = obj.str("network") ?: "Tailscale interface only",
                    workspace = obj.str("workspace") ?: "Configured workspace",
                    fileEditing = obj.str("fileEditing") ?: "Exact unique-match replacements",
                    authorization = term?.str("authorization") ?: "hybrid",
                    automaticCommands = term?.strList("automaticCommands").orEmpty(),
                    terminalModes = term?.strList("terminalModes").orEmpty(),
                    deviceRoots = term?.strList("deviceRoots").orEmpty()
                )
            }
        }

    suspend fun fetchLogs(config: ServerConfig): Result<List<ServerLogEntry>> =
        withContext(Dispatchers.IO) {
            runSuspendCatching {
                validateConfig(config)
                val body = requestJson(config, "GET", "/api/logs")
                val root = json.parseToJsonElement(body)
                val arr = when (root) {
                    is JsonArray -> root
                    is JsonObject -> root["logs"] as? JsonArray ?: root["entries"] as? JsonArray ?: JsonArray(emptyList())
                    else -> JsonArray(emptyList())
                }
                arr.mapNotNull { el ->
                    val obj = el as? JsonObject ?: return@mapNotNull null
                    ServerLogEntry(
                        time = obj.str("time") ?: "",
                        message = obj.str("message") ?: ""
                    )
                }.reversed()
            }
        }

    suspend fun runDiagnostic(
        config: ServerConfig,
        command: AllowlistedCommand,
        relativePath: String? = null
    ): Result<DiagnosticOutput> = withContext(Dispatchers.IO) {
        runSuspendCatching {
            validateConfig(config)
            if (command.acceptsPath && !relativePath.isNullOrBlank()) {
                TailscaleSecurity.validateRelativeWorkspacePath(relativePath, allowCurrentDir = true)?.let {
                    throw IllegalArgumentException(it)
                }
            }
            val payload = buildJsonObject {
                put("command", command.wireName)
                if (command.acceptsPath && !relativePath.isNullOrBlank()) {
                    put("path", relativePath.trim())
                }
            }.toString()
            val (code, body) = requestRaw(config, "POST", "/api/runTerminalScript", payload)
            val obj = json.parseToJsonElement(body).jsonObject
            if (code !in setOf(200, 422)) {
                throw IllegalStateException(obj.str("error") ?: "HTTP $code")
            }
            DiagnosticOutput(
                command = obj.str("command") ?: command.wireName,
                exitCode = obj.int("exitCode"),
                stdout = obj.str("stdout") ?: "",
                stderr = obj.str("stderr") ?: "",
                timestamp = nowLabel()
            )
        }
    }

    suspend fun fetchPendingRequests(config: ServerConfig): Result<List<TerminalJob>> =
        withContext(Dispatchers.IO) {
            runSuspendCatching {
                validateConfig(config)
                val body = requestJson(config, "GET", "/api/terminal/requests/pending")
                val obj = json.parseToJsonElement(body).jsonObject
                val arr = obj["pending"]?.jsonArray ?: JsonArray(emptyList())
                arr.map { parseJob(it.jsonObject) }
            }
        }

    suspend fun createTerminalRequest(
        config: ServerConfig,
        command: String,
        mode: String = "isolated",
        cwd: String? = null
    ): Result<TerminalJob> = withContext(Dispatchers.IO) {
        runSuspendCatching {
            validateConfig(config)
            val payload = buildJsonObject {
                put("command", command)
                put("mode", mode)
                if (!cwd.isNullOrBlank()) put("cwd", cwd.trim())
            }.toString()
            val body = requestJson(config, "POST", "/api/terminal/requests", payload)
            parseJob(json.parseToJsonElement(body).jsonObject)
        }
    }

    suspend fun approveRequest(
        config: ServerConfig,
        id: String,
        signature: ApprovalSignature? = null
    ): Result<TerminalJob> =
        withContext(Dispatchers.IO) {
            runSuspendCatching {
                validateConfig(config)
                if (!config.hasApprovalToken) {
                    throw IllegalArgumentException("Separate 32+ character local approval token required.")
                }
                val payload = buildJsonObject {
                    put("id", id)
                    if (signature != null) {
                        put("signature", signature.signatureB64)
                        put("signatureAlgorithm", signature.algorithm)
                        put("keyFingerprint", signature.keyFingerprint)
                    }
                }.toString()
                val extraHeaders = if (signature != null) {
                    mapOf(
                        "X-SC-Approval-Signature" to signature.signatureB64,
                        "X-SC-Signature-Alg" to signature.algorithm,
                        "X-SC-Key-Fingerprint" to signature.keyFingerprint
                    )
                } else emptyMap()
                val body = requestJson(
                    config = config,
                    method = "POST",
                    path = "/api/terminal/approve",
                    body = payload,
                    includeApprovalToken = true,
                    extraHeaders = extraHeaders
                )
                parseJob(json.parseToJsonElement(body).jsonObject)
            }
        }

    suspend fun registerSigningPublicKey(
        config: ServerConfig,
        descriptor: SigningKeyDescriptor
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        runSuspendCatching {
            validateConfig(config)
            if (!config.hasApprovalToken) {
                throw IllegalArgumentException("Separate 32+ character local approval token required.")
            }
            require(descriptor.publicKeyPem.isNotBlank()) {
                "AndroidKeyStore ECDSA public key is unavailable on this device."
            }
            val payload = buildJsonObject {
                put("algorithm", descriptor.algorithm)
                put("fingerprint", descriptor.fingerprint)
                put("publicKeyPem", descriptor.publicKeyPem)
            }.toString()
            requestJson(
                config = config,
                method = "POST",
                path = "/api/terminal/signing-key",
                body = payload,
                includeApprovalToken = true
            )
            true
        }
    }

    suspend fun rejectRequest(config: ServerConfig, id: String, reason: String): Result<TerminalJob> =
        withContext(Dispatchers.IO) {
            runSuspendCatching {
                validateConfig(config)
                if (!config.hasApprovalToken) {
                    throw IllegalArgumentException("Separate 32+ character local approval token required.")
                }
                val payload = buildJsonObject {
                    put("id", id)
                    put("reason", reason.ifBlank { "Rejected locally" })
                }.toString()
                val body = requestJson(
                    config = config,
                    method = "POST",
                    path = "/api/terminal/reject",
                    body = payload,
                    includeApprovalToken = true
                )
                parseJob(json.parseToJsonElement(body).jsonObject)
            }
        }

    suspend fun revokeRequest(config: ServerConfig, id: String): Result<TerminalJob> =
        withContext(Dispatchers.IO) {
            runSuspendCatching {
                validateConfig(config)
                val body = requestJson(config, "POST", "/api/terminal/requests/${encode(id)}/revoke", "{}")
                parseJob(json.parseToJsonElement(body).jsonObject)
            }
        }

    suspend fun revokeAll(config: ServerConfig): Result<Boolean> =
        withContext(Dispatchers.IO) {
            runSuspendCatching {
                validateConfig(config)
                requestJson(config, "POST", "/api/terminal/revoke-all", "{}")
                true
            }
        }

    suspend fun sendSessionInput(
        config: ServerConfig,
        sessionId: String,
        input: String
    ): Result<TerminalJob> = withContext(Dispatchers.IO) {
        runSuspendCatching {
            validateConfig(config)
            val payload = buildJsonObject { put("input", input) }.toString()
            val body = requestJson(
                config,
                "POST",
                "/api/terminal/sessions/${encode(sessionId.trim())}/input",
                payload
            )
            parseJob(json.parseToJsonElement(body).jsonObject)
        }
    }

    suspend fun readSessionOutput(
        config: ServerConfig,
        sessionId: String
    ): Result<PersistentSessionInfo> = withContext(Dispatchers.IO) {
        runSuspendCatching {
            validateConfig(config)
            val body = requestJson(
                config,
                "GET",
                "/api/terminal/sessions/${encode(sessionId.trim())}"
            )
            val obj = json.parseToJsonElement(body).jsonObject
            PersistentSessionInfo(
                id = obj.str("id") ?: sessionId,
                status = obj.str("status") ?: "unknown",
                cwd = obj.str("cwd") ?: "",
                output = obj.str("output") ?: "",
                exitCode = obj.int("exitCode")
            )
        }
    }

    suspend fun streamSessionWebSocket(
        config: ServerConfig,
        sessionId: String,
        onChunk: (output: String, status: String?) -> Unit
    ) {
        validateConfig(config)
        val path = "/api/terminal/sessions/${encode(sessionId.trim())}/stream"
        val useTls = config.baseUrl.startsWith("https://", ignoreCase = true)
        TailscaleWebSocketClient.streamSession(config, path, useTls) { frame ->
            val trimmed = frame.trim()
            if (trimmed.startsWith("{")) {
                val obj = runCatching { json.parseToJsonElement(trimmed).jsonObject }.getOrNull()
                if (obj != null) {
                    onChunk(obj.str("output") ?: obj.str("chunk") ?: "", obj.str("status"))
                    return@streamSession
                }
            }
            onChunk(frame, null)
        }
    }

    suspend fun closeSession(
        config: ServerConfig,
        sessionId: String
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        runSuspendCatching {
            validateConfig(config)
            val body = requestJson(
                config,
                "DELETE",
                "/api/terminal/sessions/${encode(sessionId.trim())}"
            )
            val closed = (json.parseToJsonElement(body).jsonObject["closed"] as? JsonPrimitive)?.contentOrNull
            closed == "true"
        }
    }

    suspend fun fetchAudit(config: ServerConfig, limit: Int = 50): Result<List<AuditEntry>> =
        withContext(Dispatchers.IO) {
            runSuspendCatching {
                validateConfig(config)
                val body = requestJson(config, "GET", "/api/terminal/audit?limit=$limit")
                val arr = json.parseToJsonElement(body).jsonObject["entries"]?.jsonArray ?: JsonArray(emptyList())
                arr.mapNotNull { el ->
                    val obj = el as? JsonObject ?: return@mapNotNull null
                    val detail = obj.str("command") ?: obj.str("reason") ?: obj.str("error") ?: ""
                    AuditEntry(
                        time = obj.str("time") ?: "",
                        event = obj.str("event") ?: "event",
                        id = obj.str("id"),
                        summary = detail
                    )
                }.reversed()
            }
        }

    suspend fun readWorkspaceFile(config: ServerConfig, relativePath: String): Result<String> =
        withContext(Dispatchers.IO) {
            runSuspendCatching {
                validateConfig(config)
                TailscaleSecurity.validateRelativeWorkspacePath(relativePath)?.let {
                    throw IllegalArgumentException(it)
                }
                val (code, body) = requestRaw(
                    config,
                    "GET",
                    "/api/read-or-edit-file?filePath=${encode(relativePath.trim())}"
                )
                if (code !in 200..299) {
                    val msg = runCatching { json.parseToJsonElement(body).jsonObject.str("error") }.getOrNull()
                    throw IllegalStateException(msg ?: "HTTP $code")
                }
                body
            }
        }

    suspend fun patchWorkspaceFile(
        config: ServerConfig,
        relativePath: String,
        replacements: List<ReplacementPair>
    ): Result<String> = withContext(Dispatchers.IO) {
        runSuspendCatching {
            validateConfig(config)
            TailscaleSecurity.validateRelativeWorkspacePath(relativePath)?.let {
                throw IllegalArgumentException(it)
            }
            val payload = buildJsonObject {
                put("filePath", relativePath.trim())
                put("replacements", buildJsonArray {
                    replacements.forEach { pair ->
                        add(buildJsonObject {
                            put("originalText", pair.originalText)
                            put("replacementText", pair.replacementText)
                        })
                    }
                })
            }.toString()
            val body = requestJson(config, "POST", "/api/read-or-edit-file", payload)
            val obj = json.parseToJsonElement(body).jsonObject
            obj.str("content") ?: ""
        }
    }

    private fun parseJob(obj: JsonObject): TerminalJob = TerminalJob(
        id = obj.str("id") ?: "",
        command = obj.str("command") ?: "",
        mode = obj.str("mode") ?: "isolated",
        cwd = obj.str("cwd") ?: "",
        status = obj.str("status") ?: "unknown",
        createdAt = obj.str("createdAt") ?: "",
        finishedAt = obj.str("finishedAt"),
        exitCode = obj.int("exitCode"),
        stdout = obj.str("stdout") ?: "",
        stderr = obj.str("stderr") ?: "",
        automatic = (obj["automatic"] as? JsonPrimitive)?.contentOrNull == "true",
        highRisk = (obj["highRisk"] as? JsonPrimitive)?.contentOrNull == "true",
        sessionId = obj.str("sessionId")
    )

    private suspend fun requestJson(
        config: ServerConfig,
        method: String,
        path: String,
        body: String? = null,
        includeApprovalToken: Boolean = false,
        extraHeaders: Map<String, String> = emptyMap()
    ): String {
        val (code, responseText) = requestRaw(config, method, path, body, includeApprovalToken, extraHeaders)
        if (code !in 200..299) {
            val errorMsg = runCatching {
                json.parseToJsonElement(responseText).jsonObject.str("error")
            }.getOrNull() ?: responseText.trim().take(160).ifEmpty { null }
            throw HttpStatusException(code, errorMsg ?: "HTTP $code")
        }
        return responseText
    }

    private suspend fun requestRaw(
        config: ServerConfig,
        method: String,
        path: String,
        body: String? = null,
        includeApprovalToken: Boolean = false,
        extraHeaders: Map<String, String> = emptyMap()
    ): Pair<Int, String> {
        val maxResponseBytes = TailscaleSecurity.MAX_WORKSPACE_FILE_BYTES + 65_536L
        val upperMethod = method.uppercase()
        val reqBody = when {
            body != null -> body.toRequestBody(JSON_MEDIA_TYPE)
            upperMethod in setOf("POST", "PUT", "PATCH") -> "".toRequestBody(JSON_MEDIA_TYPE)
            else -> null
        }
        val req = Request.Builder()
            .url(config.baseUrl + path)
            .method(upperMethod, reqBody)
            .header("Authorization", "Bearer ${config.authToken}")
            .header("Accept", "application/json, text/plain")
            .apply {
                if (includeApprovalToken && config.approvalToken.isNotBlank()) {
                    header("X-SC-Approval-Token", config.approvalToken)
                }
                extraHeaders.forEach { (k, v) -> header(k, v) }
            }
            .build()

        val client = resolveClient(config)
        return HttpClientPool.executeWithRetry(
            client = client,
            request = req,
            allowRetryOnPost = false
        ) { resp ->
            val text = resp.body?.byteStream()?.use { input ->
                TailscaleSecurity.readBoundedBytes(input, maxResponseBytes).toString(Charsets.UTF_8)
            } ?: ""
            resp.code to text
        }
    }

    private fun resolveClient(config: ServerConfig): okhttp3.OkHttpClient {
        val pinCfg = config.toTlsPinConfig() ?: return commanderHttpClient
        val cacheKey = "${config.host.trim()}|${config.customCaPem.hashCode()}|${config.spkiPinsCsv.trim()}|${config.clientCertAlias.trim()}"
        pinnedClients[cacheKey]?.let { return it }
        val keyManager = if (config.hasMtlsClientCert) {
            val ctx = appContextRef
            if (ctx != null) {
                com.example.domain.ClientCertificateHelper.loadKeyManager(ctx, config.clientCertAlias).getOrNull()
            } else null
        } else null
        val built = HttpClientPool.buildPinnedClient(
            tlsPinConfig = pinCfg,
            connectMs = 5_000L,
            readMs = 10_000L,
            clientKeyManager = keyManager
        ).getOrThrow()
        pinnedClients[cacheKey] = built
        return built
    }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val commanderHttpClient by lazy { HttpClientPool.clientWithTimeouts(5_000L, 10_000L) }
        private val pinnedClients = java.util.concurrent.ConcurrentHashMap<String, okhttp3.OkHttpClient>()
        @Volatile
        private var appContextRef: android.content.Context? = null

        fun bindContext(context: android.content.Context) {
            appContextRef = context.applicationContext
        }
    }

    class HttpStatusException(val statusCode: Int, message: String) : IllegalStateException(message)

    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")

    private fun JsonObject.str(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull

    private fun JsonObject.int(key: String): Int? =
        (this[key] as? JsonPrimitive)?.intOrNull

    private fun JsonObject.strList(key: String): List<String> =
        (this[key] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.orEmpty()

    private fun nowLabel(): String =
        SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
}
