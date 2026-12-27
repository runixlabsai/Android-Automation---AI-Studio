package com.example.model

enum class CommandTab(val label: String, val heading: String) {
    STATUS("Status", "Runtime status"),
    CHAT("OmniChat", "Unified chat"),
    VAULT("Vault", "Notes & graph"),
    JOBS("Jobs", "Governance terminal"),
    FILES("Files", "Workspace & patcher")
}

data class CommandCardItem(
    val id: String,
    val title: String,
    val status: String,
    val subtitle: String,
    val detail: String,
    val isActivityLog: Boolean = false
)

data class SessionEvent(
    val time: String,
    val name: String
)

data class ComponentStatus(
    val key: String,
    val displayName: String,
    val status: String,
    val nextAction: String,
    val extraNotes: String = ""
)

data class MilestoneEntry(
    val date: String,
    val event: String
)

data class ProjectStatusSnapshot(
    val project: String,
    val edition: String,
    val version: String,
    val updatedAt: String,
    val repository: String,
    val scope: String,
    val components: List<ComponentStatus>,
    val milestones: List<MilestoneEntry>,
    val nextSteps: List<String>,
    val sourceLabel: String
)

enum class AllowlistedCommand(
    val wireName: String,
    val description: String,
    val acceptsPath: Boolean = false
) {
    PWD("pwd", "Print workspace directory"),
    LS("ls", "List workspace files", acceptsPath = true),
    GIT_STATUS("git-status", "Short branch status"),
    GIT_DIFF("git-diff", "Working tree diff"),
    GIT_LOG("git-log", "Recent 8 commits"),
    GIT_BRANCH("git-branch", "Active git branch"),
    NODE_VERSION("node-version", "Node.js runtime version"),
    NPM_VERSION("npm-version", "npm version")
}

data class TerminalJob(
    val id: String,
    val command: String,
    val mode: String,
    val cwd: String,
    val status: String,
    val createdAt: String,
    val finishedAt: String? = null,
    val exitCode: Int? = null,
    val stdout: String = "",
    val stderr: String = "",
    val automatic: Boolean = false,
    val highRisk: Boolean = false,
    val sessionId: String? = null
)

data class AuditEntry(
    val time: String,
    val event: String,
    val id: String? = null,
    val summary: String = ""
)

data class ServerLogEntry(
    val time: String,
    val message: String
)

data class ServerConfig(
    val host: String = "",
    val port: Int = 3000,
    val authToken: String = "",
    val approvalToken: String = "",
    val useTls: Boolean = false,
    val customCaPem: String = "",
    val spkiPinsCsv: String = "",
    val clientCertAlias: String = ""
) {
    val parsedSpkiPins: List<String>
        get() = spkiPinsCsv.split(',', '\n', ';').map { it.trim() }.filter { it.isNotEmpty() }
    val hasTlsPinning: Boolean
        get() = customCaPem.isNotBlank() || parsedSpkiPins.isNotEmpty()
    val hasMtlsClientCert: Boolean
        get() = clientCertAlias.isNotBlank()
    val effectiveUseTls: Boolean
        get() = useTls || hasTlsPinning || hasMtlsClientCert || com.example.domain.TailscaleSecurity.isTailscaleMagicDns(host)
    val baseUrl: String
        get() = "${if (effectiveUseTls) "https" else "http"}://${host.trim()}:$port"
    val isConfigured: Boolean
        get() = host.isNotBlank() && authToken.length >= 32
    val hasApprovalToken: Boolean
        get() = approvalToken.length >= 32

    fun toTlsPinConfig(): com.example.data.TlsPinConfig? =
        if (!hasTlsPinning && !hasMtlsClientCert) null
        else com.example.data.TlsPinConfig(
            customCaPem = customCaPem.trim(),
            pinnedHost = host.trim(),
            spkiSha256Pins = parsedSpkiPins,
            clientCertAlias = clientCertAlias.trim()
        )
}

data class ServerCapabilities(
    val network: String,
    val workspace: String,
    val fileEditing: String,
    val authorization: String,
    val automaticCommands: List<String>,
    val terminalModes: List<String>,
    val deviceRoots: List<String>
)

sealed interface ConnectionState {
    data object Preview : ConnectionState
    data object Connecting : ConnectionState
    data class Connected(
        val serverUrl: String,
        val capabilities: ServerCapabilities
    ) : ConnectionState
    data class Error(val message: String) : ConnectionState
}

data class ReplacementPair(
    val id: Int,
    val originalText: String = "",
    val replacementText: String = ""
)

data class PatchProblem(
    val index: Int,
    val message: String,
    val contextLines: String = ""
)

data class PatchResult(
    val success: Boolean,
    val updatedContent: String,
    val problems: List<PatchProblem>,
    val appliedCount: Int
)

data class DiagnosticOutput(
    val command: String,
    val exitCode: Int?,
    val stdout: String,
    val stderr: String,
    val timestamp: String
)

data class PersistentSessionInfo(
    val id: String,
    val status: String,
    val cwd: String,
    val output: String,
    val exitCode: Int? = null
)

enum class DiffKind { CONTEXT, REMOVED, ADDED }

data class DiffLine(
    val kind: DiffKind,
    val text: String,
    val lineNumber: Int? = null
)

