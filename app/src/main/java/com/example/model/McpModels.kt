package com.example.model

enum class McpComponentType(val wireValue: String, val label: String) {
    MCP_SERVER("mcp_server", "MCP Server"),
    REST_CONNECTOR("rest_connector", "REST API"),
    WEBHOOK("webhook", "Webhook"),
    LOCAL_BRIDGE("local_bridge", "Local Bridge"),
    AGENT_TOOL("agent_tool", "Agent Tool");

    companion object {
        fun fromWire(value: String?): McpComponentType =
            entries.firstOrNull { it.wireValue.equals(value, ignoreCase = true) } ?: MCP_SERVER
    }
}

enum class McpAuthType(val wireValue: String, val label: String) {
    NONE("none", "No Auth"),
    BEARER_KEYSTORE("bearer", "Bearer Token"),
    API_KEY_HEADER("api_key", "API Key Header");

    companion object {
        fun fromWire(value: String?): McpAuthType =
            entries.firstOrNull { it.wireValue.equals(value, ignoreCase = true) } ?: NONE
    }
}

data class McpToolDescriptor(
    val name: String,
    val description: String,
    val inputSchemaJson: String = "{}",
    val sourceComponentId: String,
    val sourceComponentName: String,
    val isReadOnly: Boolean = true,
    val httpMethod: String = "POST",
    val relativePath: String = ""
)

data class McpComponent(
    val id: String,
    val name: String,
    val description: String,
    val endpointUrl: String,
    val componentType: McpComponentType = McpComponentType.MCP_SERVER,
    val authType: McpAuthType = McpAuthType.NONE,
    val authHeaderName: String = "X-API-Key",
    val protocolVersion: String = "2025-03-26",
    val capabilities: List<String> = emptyList(),
    val enabled: Boolean = true,
    val builtIn: Boolean = false,
    val healthStatus: String = "unknown",
    val lastCheckedAt: String = "",
    val tools: List<McpToolDescriptor> = emptyList(),
    val boundProfileId: String = ""
)

data class McpInvocationResult(
    val componentId: String,
    val toolName: String,
    val success: Boolean,
    val outputJson: String,
    val latencyMs: Long,
    val timestamp: String
)

data class PendingMcpToolCall(
    val id: String,
    val componentId: String,
    val componentName: String,
    val toolName: String,
    val argsJson: String,
    val isReadOnly: Boolean,
    val requestedAtPrompt: String
)

/**
 * Canonical 9 built-in Server Commander MCP tools plus helper for registering any
 * future plug-in component via JSON manifest or UI form.
 */
object McpBuiltIns {
    const val SERVER_COMMANDER_ID = "builtin_server_commander"
    const val PROFILE_BIND_ACTIVE = "ACTIVE_PROFILE"

    fun createServerCommanderComponent(activeServerUrl: String = ""): McpComponent {
        val url = if (activeServerUrl.isNotBlank()) "${activeServerUrl.trimEnd('/')}/mcp" else ""
        return McpComponent(
            id = SERVER_COMMANDER_ID,
            name = "Server Commander MCP",
            description = "Core 9 read-only and request-queuing tools over /mcp HTTP JSON-RPC 2.0. Cannot approve terminal commands.",
            endpointUrl = url,
            componentType = McpComponentType.MCP_SERVER,
            authType = McpAuthType.BEARER_KEYSTORE,
            capabilities = listOf("tools", "diagnostics", "approvals-queue", "workspace"),
            enabled = true,
            builtIn = true,
            healthStatus = if (url.isNotBlank()) "configured" else "unconfigured",
            boundProfileId = PROFILE_BIND_ACTIVE,
            tools = listOf(
                McpToolDescriptor("status", "Check Server Commander uptime and runtime health.", """{"type":"object","properties":{}}""", SERVER_COMMANDER_ID, "Server Commander MCP", true),
                McpToolDescriptor("capabilities", "List enabled network, workspace, and terminal modes.", """{"type":"object","properties":{}}""", SERVER_COMMANDER_ID, "Server Commander MCP", true),
                McpToolDescriptor("list_files", "List workspace directory contents safely.", """{"type":"object","properties":{"path":{"type":"string","default":"."}}}""", SERVER_COMMANDER_ID, "Server Commander MCP", true),
                McpToolDescriptor("read_file", "Read a bounded text file from the workspace root.", """{"type":"object","required":["path"],"properties":{"path":{"type":"string"}}}""", SERVER_COMMANDER_ID, "Server Commander MCP", true),
                McpToolDescriptor("patch_file", "Apply exact-match atomic replacements to a file.", """{"type":"object","required":["path","replacements"],"properties":{"path":{"type":"string"},"replacements":{"type":"array"}}}""", SERVER_COMMANDER_ID, "Server Commander MCP", false),
                McpToolDescriptor("run_diagnostic", "Execute an allowlisted diagnostic check.", """{"type":"object","required":["command"],"properties":{"command":{"type":"string"}}}""", SERVER_COMMANDER_ID, "Server Commander MCP", true),
                McpToolDescriptor("queue_terminal_request", "Queue a terminal command awaiting local approval.", """{"type":"object","required":["command"],"properties":{"command":{"type":"string"},"mode":{"type":"string","default":"isolated"}}}""", SERVER_COMMANDER_ID, "Server Commander MCP", false),
                McpToolDescriptor("list_pending_requests", "Inspect terminal jobs awaiting approval.", """{"type":"object","properties":{}}""", SERVER_COMMANDER_ID, "Server Commander MCP", true),
                McpToolDescriptor("read_audit_log", "Read recent JSONL terminal audit entries.", """{"type":"object","properties":{"limit":{"type":"integer","default":20}}}""", SERVER_COMMANDER_ID, "Server Commander MCP", true)
            )
        )
    }
}
