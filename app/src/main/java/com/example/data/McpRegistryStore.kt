package com.example.data

import android.content.Context
import com.example.model.CyberSecMcpTemplates
import com.example.model.McpAuthType
import com.example.model.McpBuiltIns
import com.example.model.McpComponent
import com.example.model.McpComponentType
import com.example.model.McpToolDescriptor
import com.example.model.ServerProfile
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.util.UUID

/**
 * Extensible device-local registry for MCP servers, REST API connectors, webhooks,
 * local bridges, and custom agent tools. Per-component auth secrets are encrypted
 * in Android Keystore (AES-256-GCM) via KeystoreCipher.
 */
class McpRegistryStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadComponents(activeServerUrl: String = ""): List<McpComponent> {
        val raw = prefs.getString(KEY_COMPONENTS, null)
        val builtIn = McpBuiltIns.createServerCommanderComponent(activeServerUrl)
        if (raw.isNullOrBlank()) {
            return listOf(builtIn) + CyberSecMcpTemplates.allDefaultComponents()
        }

        val parsed = runCatching { deserializeComponents(raw) }.getOrDefault(emptyList())
        val hasBuiltIn = parsed.any { it.id == McpBuiltIns.SERVER_COMMANDER_ID }
        return if (hasBuiltIn) {
            parsed.map { comp ->
                if (comp.id == McpBuiltIns.SERVER_COMMANDER_ID && activeServerUrl.isNotBlank() && comp.endpointUrl.isBlank()) {
                    comp.copy(endpointUrl = "${activeServerUrl.trimEnd('/')}/mcp")
                } else comp
            }
        } else {
            listOf(builtIn) + parsed
        }
    }

    fun saveComponents(components: List<McpComponent>) {
        prefs.edit().putString(KEY_COMPONENTS, serializeComponents(components)).apply()
    }

    fun loadAuthSecret(componentId: String): String {
        val raw = prefs.getString("secret_$componentId", "") ?: ""
        return KeystoreCipher.decrypt(raw)
    }

    fun saveAuthSecret(componentId: String, secret: String) {
        val trimmed = secret.trim()
        if (trimmed.isEmpty()) {
            prefs.edit().remove("secret_$componentId").apply()
        } else {
            prefs.edit().putString("secret_$componentId", KeystoreCipher.encrypt(trimmed)).apply()
        }
    }

    fun clearAuthSecret(componentId: String) {
        prefs.edit().remove("secret_$componentId").apply()
    }

    /**
     * Merges missing cybersecurity MCP presets into [existing] without overwriting customized endpoints,
     * enabled flags, or Keystore secrets.
     */
    fun mergeSecOpsTemplates(
        existing: List<McpComponent>,
        selectedIds: Set<String>? = null
    ): Pair<List<McpComponent>, Int> {
        val existingIds = existing.map { it.id }.toSet()
        val toAdd = CyberSecMcpTemplates.allDefaultComponents()
            .filter { selectedIds == null || it.id in selectedIds }
            .filterNot { it.id in existingIds }
        val merged = existing + toAdd
        if (toAdd.isNotEmpty()) {
            saveComponents(merged)
        }
        return merged to toAdd.size
    }

    /**
     * Exports registry metadata & tool definitions (NO secrets!) as portable JSON manifest.
     */
    fun exportManifestJson(components: List<McpComponent>): String {
        val root = JSONObject().apply {
            put("schema", "android-automation.mcp-registry.v1")
            put("components", JSONArray(serializeComponents(components)))
        }
        return root.toString(2)
    }

    /**
     * Imports either a full registry manifest (`{"components":[...]}`), a single component JSON object,
     * or a JSON array of components. Returns parsed list ready to merge into registry.
     */
    fun importManifestJson(jsonText: String): Result<List<McpComponent>> = runCatching {
        val trimmed = jsonText.trim()
        require(trimmed.isNotEmpty()) { "Manifest JSON cannot be empty." }
        val array = when {
            trimmed.startsWith("[") -> JSONArray(trimmed)
            else -> {
                val obj = JSONObject(trimmed)
                obj.optJSONArray("components") ?: JSONArray().put(obj)
            }
        }
        val list = deserializeComponents(array.toString()).map { comp ->
            // Prevent imported manifests from overwriting the built-in entry destructively
            if (comp.id.isBlank() || comp.id == McpBuiltIns.SERVER_COMMANDER_ID) {
                comp.copy(id = "custom_${UUID.randomUUID().toString().take(8)}", builtIn = false)
            } else comp.copy(builtIn = false)
        }
        require(list.isNotEmpty()) { "No valid MCP components found in manifest." }
        list
    }

    companion object {
        private const val PREFS_NAME = "android_automation_mcp_registry"
        private const val KEY_COMPONENTS = "mcp_components_json"

        fun serializeComponents(components: List<McpComponent>): String {
            val arr = JSONArray()
            components.take(50).forEach { c ->
                val toolsArr = JSONArray()
                c.tools.take(64).forEach { t ->
                    toolsArr.put(
                        JSONObject().apply {
                            put("name", t.name)
                            put("description", t.description)
                            put("inputSchemaJson", t.inputSchemaJson)
                            put("sourceComponentId", t.sourceComponentId)
                            put("sourceComponentName", t.sourceComponentName)
                            put("isReadOnly", t.isReadOnly)
                            put("httpMethod", t.httpMethod)
                            put("relativePath", t.relativePath)
                        }
                    )
                }
                val capsArr = JSONArray()
                c.capabilities.take(20).forEach { capsArr.put(it) }
                arr.put(
                    JSONObject().apply {
                        put("id", c.id)
                        put("name", c.name)
                        put("description", c.description)
                        put("endpointUrl", c.endpointUrl)
                        put("componentType", c.componentType.wireValue)
                        put("authType", c.authType.wireValue)
                        put("authHeaderName", c.authHeaderName)
                        put("protocolVersion", c.protocolVersion)
                        put("capabilities", capsArr)
                        put("enabled", c.enabled)
                        put("builtIn", c.builtIn)
                        put("healthStatus", c.healthStatus)
                        put("lastCheckedAt", c.lastCheckedAt)
                        put("boundProfileId", c.boundProfileId)
                        put("tools", toolsArr)
                    }
                )
            }
            return arr.toString()
        }

        fun resolveComponentEndpoint(
            component: McpComponent,
            activeServerBaseUrl: String,
            profiles: List<ServerProfile>,
            activeProfileId: String?
        ): McpComponent {
            val binding = component.boundProfileId.trim()
            if (binding.isEmpty()) return component
            val targetBase = when (binding) {
                McpBuiltIns.PROFILE_BIND_ACTIVE -> {
                    profiles.firstOrNull { it.id == activeProfileId }?.toServerConfig()?.baseUrl?.takeIf { it.isNotBlank() }
                        ?: activeServerBaseUrl
                }
                else -> profiles.firstOrNull { it.id == binding }?.toServerConfig()?.baseUrl
            }.orEmpty().trimEnd('/')
            if (targetBase.isBlank()) return component

            val existingPath = runCatching {
                val raw = component.endpointUrl.trim()
                if (raw.isBlank()) null else URI(raw).rawPath?.takeIf { it.isNotBlank() }
            }.getOrNull()
            val suffix = existingPath ?: "/mcp"
            val resolvedUrl = "$targetBase$suffix"
            return if (resolvedUrl == component.endpointUrl) component else {
                component.copy(
                    endpointUrl = resolvedUrl,
                    healthStatus = if (component.healthStatus == "unconfigured") "configured" else component.healthStatus
                )
            }
        }

        fun resolveAllEndpoints(
            components: List<McpComponent>,
            activeServerBaseUrl: String,
            profiles: List<ServerProfile>,
            activeProfileId: String?
        ): List<McpComponent> = components.map {
            resolveComponentEndpoint(it, activeServerBaseUrl, profiles, activeProfileId)
        }

        fun deserializeComponents(jsonArrayStr: String): List<McpComponent> {
            val arr = JSONArray(jsonArrayStr)
            return buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id").ifBlank { "custom_${UUID.randomUUID().toString().take(8)}" }
                    val name = obj.optString("name").trim()
                    if (name.isEmpty()) continue
                    val caps = buildList {
                        val ca = obj.optJSONArray("capabilities")
                        if (ca != null) {
                            for (j in 0 until ca.length()) {
                                ca.optString(j).takeIf { it.isNotBlank() }?.let { add(it) }
                            }
                        }
                    }
                    val tools = buildList {
                        val ta = obj.optJSONArray("tools")
                        if (ta != null) {
                            for (j in 0 until ta.length()) {
                                val to = ta.optJSONObject(j) ?: continue
                                val tName = to.optString("name").trim()
                                if (tName.isEmpty()) continue
                                add(
                                    McpToolDescriptor(
                                        name = tName,
                                        description = to.optString("description", ""),
                                        inputSchemaJson = to.optString("inputSchemaJson", to.optJSONObject("inputSchema")?.toString() ?: "{}"),
                                        sourceComponentId = id,
                                        sourceComponentName = name,
                                        isReadOnly = to.optBoolean("isReadOnly", true),
                                        httpMethod = to.optString("httpMethod", "POST"),
                                        relativePath = to.optString("relativePath", "")
                                    )
                                )
                            }
                        }
                    }
                    add(
                        McpComponent(
                            id = id,
                            name = name,
                            description = obj.optString("description", ""),
                            endpointUrl = obj.optString("endpointUrl", ""),
                            componentType = McpComponentType.fromWire(obj.optString("componentType")),
                            authType = McpAuthType.fromWire(obj.optString("authType")),
                            authHeaderName = obj.optString("authHeaderName", "X-API-Key").ifBlank { "X-API-Key" },
                            protocolVersion = obj.optString("protocolVersion", "2025-03-26"),
                            capabilities = caps,
                            enabled = obj.optBoolean("enabled", true),
                            builtIn = obj.optBoolean("builtIn", false),
                            healthStatus = obj.optString("healthStatus", "unknown"),
                            lastCheckedAt = obj.optString("lastCheckedAt", ""),
                            tools = tools,
                            boundProfileId = obj.optString(
                                "boundProfileId",
                                if (id == McpBuiltIns.SERVER_COMMANDER_ID) McpBuiltIns.PROFILE_BIND_ACTIVE else ""
                            )
                        )
                    )
                }
            }
        }
    }
}
