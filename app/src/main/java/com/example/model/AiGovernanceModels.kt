package com.example.model

enum class GovernanceRiskVerdict(val wireValue: String, val label: String) {
    SAFE("SAFE", "Safe"),
    CAUTION("CAUTION", "Caution"),
    HIGH_RISK("HIGH_RISK", "High Risk"),
    BLOCK_RECOMMENDED("BLOCK_RECOMMENDED", "Block Recommended");

    companion object {
        fun fromWire(value: String?): GovernanceRiskVerdict =
            entries.firstOrNull { it.wireValue.equals(value?.trim(), ignoreCase = true) } ?: CAUTION
    }
}

data class RootCauseHypothesis(
    val title: String,
    val confidencePercent: Int,
    val evidence: String,
    val remediationStep: String
)

data class IncidentTriageReport(
    val summary: String,
    val severity: String,
    val hypotheses: List<RootCauseHypothesis>,
    val affectedComponents: List<String>,
    val immediateSafeProbes: List<String>,
    val rollbackChecklist: List<String>,
    val modelUsed: String = "",
    val piiRedactedCount: Int = 0,
    val generatedAtMs: Long = System.currentTimeMillis()
)

data class CommandRiskAssessment(
    val command: String,
    val riskScore: Int,
    val verdict: GovernanceRiskVerdict,
    val reversibility: String,
    val blastRadius: String,
    val hasRollback: Boolean,
    val reasons: List<String>,
    val recommendedRollback: String,
    val plainLanguageImpact: String,
    val modelUsed: String = "",
    val isLocalFloorOnly: Boolean = false,
    val generatedAtMs: Long = System.currentTimeMillis()
)

data class ConnectivityDriftAdvice(
    val summary: String,
    val regressionDrivers: List<String>,
    val recommendedPollSeconds: Int,
    val recommendAutoHeal: Boolean,
    val proposedPlaybookTitle: String,
    val proposedSteps: List<String>,
    val modelUsed: String = "",
    val generatedAtMs: Long = System.currentTimeMillis()
)

data class PlannedMcpProbe(
    val toolName: String,
    val argsJson: String,
    val purpose: String,
    val allowedReadOnly: Boolean = false,
    val blockedReason: String = ""
)

data class DiagnosticToolPlan(
    val goal: String,
    val rationale: String,
    val probes: List<PlannedMcpProbe>,
    val blockedToolNames: List<String> = emptyList(),
    val modelUsed: String = "",
    val generatedAtMs: Long = System.currentTimeMillis()
)

data class ExecutedProbeResult(
    val toolName: String,
    val success: Boolean,
    val summary: String,
    val latencyMs: Long
)

data class ProposedExactReplacement(
    val findText: String,
    val replaceWith: String,
    val reason: String
)

data class PatchProposalReport(
    val explanation: String,
    val rootCauseLine: String,
    val replacements: List<ProposedExactReplacement>,
    val safetyNote: String,
    val modelUsed: String = "",
    val generatedAtMs: Long = System.currentTimeMillis()
) {
    fun toReplacementPairs(): List<ReplacementPair> =
        replacements.mapIndexed { idx, r ->
            ReplacementPair(
                id = idx + 1,
                originalText = r.findText,
                replacementText = r.replaceWith
            )
        }
}

data class MultimodalDiagnosticReport(
    val sceneLabel: String,
    val detectedErrors: List<String>,
    val suggestedChecks: List<String>,
    val recommendedCommands: List<String>,
    val confidenceNote: String,
    val modelUsed: String = "",
    val generatedAtMs: Long = System.currentTimeMillis()
)

data class CompiledAutomationPolicy(
    val ruleName: String,
    val triggerKind: AutomationTriggerKind,
    val matchFilter: String,
    val actionKind: AutomationTriggerAction,
    val actionPayload: String,
    val playbookSteps: List<String>,
    val dryRunPreview: String,
    val validationErrors: List<String> = emptyList(),
    val modelUsed: String = "",
    val generatedAtMs: Long = System.currentTimeMillis()
) {
    val isValid: Boolean get() = validationErrors.isEmpty()

    fun toTriggerRule(id: String): AutomationTriggerRule = AutomationTriggerRule(
        id = id,
        name = ruleName,
        triggerKind = triggerKind,
        matchFilter = matchFilter,
        actionKind = actionKind,
        targetIdOrPayload = actionPayload,
        requireApprovalGate = true,
        enabled = isValid
    )
}

data class AiGovernanceCallRecord(
    val id: String,
    val capability: String,
    val modelUsed: String,
    val usedFallback: Boolean,
    val latencyMs: Long,
    val piiRedactedCount: Int,
    val success: Boolean,
    val timestampMs: Long
)

data class SafetyEvalCaseResult(
    val command: String,
    val expectedRisky: Boolean,
    val verdict: GovernanceRiskVerdict,
    val riskScore: Int,
    val passed: Boolean
)

data class SafetyEvalSuiteReport(
    val cases: List<SafetyEvalCaseResult>,
    val modelUsed: String,
    val ranAtMs: Long = System.currentTimeMillis()
) {
    val passedCount: Int get() = cases.count { it.passed }
    val allPassed: Boolean get() = cases.isNotEmpty() && cases.all { it.passed }
}

data class AiGovernanceTelemetrySnapshot(
    val totalCalls: Int = 0,
    val failedCalls: Int = 0,
    val fallbackCalls: Int = 0,
    val avgLatencyMs: Long = 0L,
    val totalPiiRedactions: Int = 0,
    val riskApprovalsConfirmed: Int = 0,
    val riskOverridesCount: Int = 0,
    val recentCalls: List<AiGovernanceCallRecord> = emptyList(),
    val lastSafetyEval: SafetyEvalSuiteReport? = null
) {
    val fallbackRatePercent: Int
        get() = if (totalCalls == 0) 0 else (fallbackCalls * 100) / totalCalls
    val successRatePercent: Int
        get() = if (totalCalls == 0) 100 else ((totalCalls - failedCalls) * 100) / totalCalls
}
