package com.example.model

data class ServerProfile(
    val id: String,
    val label: String,
    val host: String,
    val port: Int = 3000,
    val authToken: String = "",
    val approvalToken: String = "",
    val useTls: Boolean = false,
    val customCaPem: String = "",
    val spkiPinsCsv: String = "",
    val clientCertAlias: String = ""
) {
    fun toServerConfig(): ServerConfig = ServerConfig(
        host = host,
        port = port,
        authToken = authToken,
        approvalToken = approvalToken,
        useTls = useTls,
        customCaPem = customCaPem,
        spkiPinsCsv = spkiPinsCsv,
        clientCertAlias = clientCertAlias
    )
}

enum class WorkflowStepKind(val wireValue: String, val label: String) {
    DIAGNOSTIC("diagnostic", "Run Diagnostic"),
    PII_SCRUB("pii_scrub", "Scrub PII"),
    AI_ANALYZE("ai_analyze", "AI Analysis"),
    EXTRACT_GRAPH("extract_graph", "Extract to Graph"),
    QUEUE_APPROVAL("queue_approval", "Queue Command"),
    MCP_TOOL("mcp_tool", "Invoke MCP Tool"),
    RUN_BACKUP("run_backup", "Run Backups"),
    APPLY_PATCH_PREVIEW("patch_preview", "Stage to Patcher");

    companion object {
        fun fromWire(value: String?): WorkflowStepKind =
            entries.firstOrNull { it.wireValue.equals(value, ignoreCase = true) } ?: DIAGNOSTIC
    }
}

enum class WorkflowCondition(val wireValue: String, val label: String) {
    ALWAYS("always", "Always"),
    ON_NON_EMPTY("on_non_empty", "If prev output"),
    ON_ERROR_OR_NON_ZERO("on_error", "If error/non-zero"),
    ON_PATTERN_MATCH("on_match", "If text matches");

    companion object {
        fun fromWire(value: String?): WorkflowCondition =
            entries.firstOrNull { it.wireValue.equals(value, ignoreCase = true) } ?: ALWAYS
    }
}

data class WorkflowStep(
    val id: String,
    val kind: WorkflowStepKind,
    val label: String,
    val parameter: String = "",
    val condition: WorkflowCondition = WorkflowCondition.ALWAYS,
    val matchPattern: String = ""
)

data class WorkflowPlaybook(
    val id: String,
    val name: String,
    val description: String,
    val steps: List<WorkflowStep>
)

data class DiagnosticBaseline(
    val commandWireName: String,
    val stdoutSnapshot: String,
    val savedAt: String
)

enum class GraphLayoutMode(val label: String) {
    CIRCLE("Ring"),
    CLUSTERED("Cluster"),
    FORCE("Force")
}

data class RestoredVaultNote(
    val title: String,
    val departmentCode: String,
    val clearance: SecurityClearance,
    val body: String
)

data class ParsedVaultArchive(
    val notes: List<RestoredVaultNote>,
    val rawFallbackText: String
)

object DefaultPlaybooks {
    fun builtIns(): List<WorkflowPlaybook> = listOf(
        WorkflowPlaybook(
            id = "pb_triage",
            name = "Incident Triage",
            description = "Run git/host status, scrub PII, summarize risks with AI, and extract entities to Graph.",
            steps = listOf(
                WorkflowStep("s1", WorkflowStepKind.DIAGNOSTIC, "Git Status Check", "git-status"),
                WorkflowStep("s2", WorkflowStepKind.PII_SCRUB, "Scrub PII from Output"),
                WorkflowStep("s3", WorkflowStepKind.AI_ANALYZE, "Analyze Findings", "Identify risks and suggest next safe remediation steps."),
                WorkflowStep("s4", WorkflowStepKind.EXTRACT_GRAPH, "Extract to Knowledge Graph")
            )
        ),
        WorkflowPlaybook(
            id = "pb_mcp_audit",
            name = "MCP Health & Queue",
            description = "Check Server Commander MCP status and inspect pending approvals.",
            steps = listOf(
                WorkflowStep("s1", WorkflowStepKind.MCP_TOOL, "MCP Status", "status"),
                WorkflowStep("s2", WorkflowStepKind.MCP_TOOL, "List Pending Requests", "list_pending_requests"),
                WorkflowStep("s3", WorkflowStepKind.PII_SCRUB, "Scrub PII")
            )
        ),
        WorkflowPlaybook(
            id = "pb_git_review",
            name = "Pre-Release Check",
            description = "Capture git-diff, review changes with AI, and queue a test check for local approval.",
            steps = listOf(
                WorkflowStep("s1", WorkflowStepKind.DIAGNOSTIC, "Git Diff", "git-diff"),
                WorkflowStep("s2", WorkflowStepKind.PII_SCRUB, "Scrub PII"),
                WorkflowStep("s3", WorkflowStepKind.AI_ANALYZE, "Review Diff", "Highlight potential bugs or security issues in this diff."),
                WorkflowStep("s4", WorkflowStepKind.QUEUE_APPROVAL, "Queue Status Check", "git status --short --branch")
            )
        ),
        WorkflowPlaybook(
            id = "pb_appsec_audit",
            name = "AppSec PR & Secret Audit",
            description = "Run git-diff, scrub PII, scan diff for secrets via MCP, review CWE risks with AI, and map entities to Graph.",
            steps = listOf(
                WorkflowStep("s1", WorkflowStepKind.DIAGNOSTIC, "Capture Git Diff", "git-diff"),
                WorkflowStep("s2", WorkflowStepKind.PII_SCRUB, "Scrub PII"),
                WorkflowStep("s3", WorkflowStepKind.MCP_TOOL, "Gitleaks Diff Secret Scan", "scan_diff_secrets", WorkflowCondition.ON_NON_EMPTY),
                WorkflowStep("s4", WorkflowStepKind.AI_ANALYZE, "AppSec CWE Triage", "Identify OWASP/CWE risks, secret leaks, and suggest Exact-Match patches."),
                WorkflowStep("s5", WorkflowStepKind.EXTRACT_GRAPH, "Map Findings to Graph")
            )
        ),
        WorkflowPlaybook(
            id = "pb_secops_triage",
            name = "SecOps Host & Socket Audit",
            description = "Verify Server Commander status, queue listening sockets check, run Blue Team AI triage, and snapshot encrypted backup.",
            steps = listOf(
                WorkflowStep("s1", WorkflowStepKind.MCP_TOOL, "Host Runtime Status", "builtin_server_commander/status"),
                WorkflowStep("s2", WorkflowStepKind.QUEUE_APPROVAL, "Queue Listening Sockets Audit", "ss -tulpn"),
                WorkflowStep("s3", WorkflowStepKind.PII_SCRUB, "Scrub PII"),
                WorkflowStep("s4", WorkflowStepKind.AI_ANALYZE, "Blue Team Risk Review", "Flag unexpected listening ports or tailnet exposure and suggest safe hardening."),
                WorkflowStep("s5", WorkflowStepKind.RUN_BACKUP, "Snapshot Vault & Audit Log")
            )
        )
    )
}
