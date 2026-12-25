package com.example.model

data class ServerProfile(
    val id: String,
    val label: String,
    val host: String,
    val port: Int = 3000,
    val authToken: String = "",
    val approvalToken: String = ""
) {
    fun toServerConfig(): ServerConfig = ServerConfig(host, port, authToken, approvalToken)
}

enum class WorkflowStepKind(val wireValue: String, val label: String) {
    DIAGNOSTIC("diagnostic", "Run Diagnostic"),
    PII_SCRUB("pii_scrub", "Scrub PII"),
    AI_ANALYZE("ai_analyze", "AI Analysis"),
    EXTRACT_GRAPH("extract_graph", "Extract to Graph"),
    QUEUE_APPROVAL("queue_approval", "Queue Command"),
    MCP_TOOL("mcp_tool", "Invoke MCP Tool");

    companion object {
        fun fromWire(value: String?): WorkflowStepKind =
            entries.firstOrNull { it.wireValue.equals(value, ignoreCase = true) } ?: DIAGNOSTIC
    }
}

data class WorkflowStep(
    val id: String,
    val kind: WorkflowStepKind,
    val label: String,
    val parameter: String = ""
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
        )
    )
}
