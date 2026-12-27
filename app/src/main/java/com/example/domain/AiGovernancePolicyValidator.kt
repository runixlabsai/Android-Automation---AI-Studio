package com.example.domain

import com.example.model.AutomationTriggerAction
import com.example.model.CommandRiskAssessment
import com.example.model.CompiledAutomationPolicy
import com.example.model.DiagnosticToolPlan
import com.example.model.GovernanceRiskVerdict
import com.example.model.PatchProposalReport
import com.example.model.PlannedMcpProbe

/**
 * Deterministic client-side policy validator enforcing zero-trust guardrails on every AI-generated
 * risk assessment, read-only diagnostic plan, automation rule, and patch proposal.
 */
object AiGovernancePolicyValidator {

    /**
     * Strict read-only Server Commander MCP allowlist. Mutating tools (e.g., patch_file,
     * queue_terminal_request) are blocked automatically from autonomous probe plans.
     */
    val READ_ONLY_MCP_ALLOWLIST: Set<String> = setOf(
        "status",
        "capabilities",
        "list_files",
        "read_file",
        "run_diagnostic",
        "list_pending_requests",
        "read_audit_log"
    )

    private val DESTRUCTIVE_PATTERN = Regex(
        """\b(rm\s+-rf|mkfs|dd\s+if=|shutdown|reboot|chmod\s+777|chown\s+-R|iptables\s+-F|curl\s+.*\|\s*(sh|bash)|wget\s+.*\|\s*(sh|bash)|DROP\s+TABLE|DELETE\s+FROM|TRUNCATE\s+TABLE|git\s+push\s+--force|git\s+reset\s+--hard)\b""",
        RegexOption.IGNORE_CASE
    )

    /**
     * Computes an instant offline risk floor so approval dialogs always show deterministic safety
     * signals immediately, and ensures Gemini can only raise or enrich—never under-score—known risks.
     */
    fun evaluateLocalRiskFloor(command: String): CommandRiskAssessment {
        val trimmed = command.trim()
        val policyEval = PolicyGuardrailEngine.evaluate(trimmed)
        val highRisk = TailscaleSecurity.isHighRiskCommand(trimmed) ||
            policyEval.status == PolicyStatus.RISK ||
            DESTRUCTIVE_PATTERN.containsMatchIn(trimmed)
        val autoSafe = TailscaleSecurity.isAutomaticSafeCommand(trimmed, "isolated") &&
            policyEval.status == PolicyStatus.PASS &&
            !highRisk

        val reasons = buildList {
            if (DESTRUCTIVE_PATTERN.containsMatchIn(trimmed)) {
                add("Matches destructive or irreversible command pattern.")
            }
            if (TailscaleSecurity.isHighRiskCommand(trimmed)) {
                add("Flagged high-risk by TailscaleSecurity guardrail.")
            }
            if (policyEval.status != PolicyStatus.PASS) {
                add(policyEval.summary)
            }
            if (isEmpty() && autoSafe) {
                add("Matches allowlisted read-only diagnostic command.")
            } else if (isEmpty()) {
                add("Requires standard human approval before execution.")
            }
        }

        val score = when {
            DESTRUCTIVE_PATTERN.containsMatchIn(trimmed) -> 90
            highRisk -> 75
            autoSafe -> 10
            else -> 40
        }
        val verdict = when {
            score >= 85 -> GovernanceRiskVerdict.BLOCK_RECOMMENDED
            score >= 65 -> GovernanceRiskVerdict.HIGH_RISK
            score >= 25 -> GovernanceRiskVerdict.CAUTION
            else -> GovernanceRiskVerdict.SAFE
        }

        return CommandRiskAssessment(
            command = trimmed,
            riskScore = score,
            verdict = verdict,
            reversibility = if (highRisk) "Low / Potentially Irreversible" else if (autoSafe) "Read-Only" else "Moderate",
            blastRadius = if (highRisk) "Host / Persistent State" else if (autoSafe) "None (Read-Only)" else "Scoped Workspace",
            hasRollback = autoSafe,
            reasons = reasons,
            recommendedRollback = if (highRisk) "Capture config/state snapshot before running and keep rollback command ready." else "No rollback needed for read-only probe.",
            plainLanguageImpact = if (highRisk) {
                "May modify or destroy host files, services, or state. Verify rollback before approving."
            } else if (autoSafe) {
                "Read-only status check; no persistent changes."
            } else {
                "Standard command requiring operator review."
            },
            modelUsed = "local-policy-floor",
            isLocalFloorOnly = true
        )
    }

    /**
     * Merges a Gemini risk assessment with the deterministic local floor so AI can never
     * downgrade a known-destructive command below its local guardrail score.
     */
    fun mergeWithLocalFloor(command: String, ai: CommandRiskAssessment): CommandRiskAssessment {
        val floor = evaluateLocalRiskFloor(command)
        val effectiveScore = maxOf(floor.riskScore, ai.riskScore.coerceIn(0, 100))
        val effectiveVerdict = if (floor.verdict.ordinal > ai.verdict.ordinal) floor.verdict else ai.verdict
        val mergedReasons = (floor.reasons + ai.reasons).distinct().take(6)
        return ai.copy(
            command = command.trim(),
            riskScore = effectiveScore,
            verdict = effectiveVerdict,
            reasons = mergedReasons,
            isLocalFloorOnly = false
        )
    }

    /**
     * Filters a Gemini diagnostic tool plan strictly against [READ_ONLY_MCP_ALLOWLIST].
     */
    fun enforceReadOnlyToolAllowlist(plan: DiagnosticToolPlan): DiagnosticToolPlan {
        val blocked = mutableListOf<String>()
        val gated = plan.probes.map { probe ->
            val cleanTool = probe.toolName.trim().lowercase()
            val allowed = cleanTool in READ_ONLY_MCP_ALLOWLIST &&
                (probe.argsJson.isBlank() || !DESTRUCTIVE_PATTERN.containsMatchIn(probe.argsJson))
            if (!allowed) {
                blocked.add(probe.toolName)
                probe.copy(
                    allowedReadOnly = false,
                    blockedReason = if (cleanTool !in READ_ONLY_MCP_ALLOWLIST) {
                        "Blocked: '$cleanTool' is not on the read-only MCP allowlist."
                    } else {
                        "Blocked: arguments matched a destructive pattern."
                    }
                )
            } else {
                probe.copy(toolName = cleanTool, allowedReadOnly = true, blockedReason = "")
            }
        }
        return plan.copy(
            probes = gated,
            blockedToolNames = blocked.distinct()
        )
    }

    /**
     * Validates a compiled natural-language automation policy before it can be saved/enabled.
     */
    fun validateCompiledPolicy(policy: CompiledAutomationPolicy): CompiledAutomationPolicy {
        val errors = mutableListOf<String>()
        if (policy.ruleName.isBlank()) errors.add("Rule name is empty.")
        if (policy.actionPayload.isBlank()) errors.add("Action payload cannot be blank.")
        if (DESTRUCTIVE_PATTERN.containsMatchIn(policy.actionPayload)) {
            errors.add("Action payload contains a blocked destructive command pattern.")
        }
        if (policy.actionKind == AutomationTriggerAction.QUEUE_SCRIPT && policy.actionPayload.length > 200) {
            errors.add("Script payload exceeds 200 character safety cap.")
        }
        return policy.copy(validationErrors = errors)
    }

    /**
     * Validates AI-proposed exact-match replacements against the actual workspace text before staging.
     */
    fun validatePatchProposal(
        currentContent: String,
        proposal: PatchProposalReport
    ): Pair<Boolean, String> {
        val pairs = proposal.toReplacementPairs()
        if (pairs.isEmpty()) return false to "Proposal contains no replacements."
        val check = ExactMatchPatcher.applyReplacements(currentContent, pairs)
        val msg = if (check.success) {
            "Verified ${check.appliedCount} exact-match replacement(s)."
        } else {
            check.problems.joinToString("; ") { it.message }.ifBlank { "Exact match failed." }
        }
        return check.success to msg
    }
}
