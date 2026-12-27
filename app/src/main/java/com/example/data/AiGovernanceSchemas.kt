package com.example.data

import com.google.firebase.ai.type.Schema

/**
 * Strict Firebase AI Logic JSON schemas for all Gemini governance & troubleshooting capabilities.
 */
internal object AiGovernanceSchemas {

    val incidentTriage: Schema = Schema.obj(
        properties = mapOf(
            "summary" to Schema.string(description = "Concise 2-3 sentence root-cause executive summary."),
            "severity" to Schema.string(description = "One of: LOW, MEDIUM, HIGH, CRITICAL."),
            "hypotheses" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "title" to Schema.string(description = "Short hypothesis title."),
                        "confidencePercent" to Schema.integer(description = "Confidence 0 to 100."),
                        "evidence" to Schema.string(description = "Specific signal from the bundle supporting this."),
                        "remediationStep" to Schema.string(description = "Safe actionable remediation step.")
                    )
                ),
                description = "Up to 5 ranked root-cause hypotheses."
            ),
            "affectedComponents" to Schema.array(
                items = Schema.string(),
                description = "Up to 6 affected subsystems."
            ),
            "immediateSafeProbes" to Schema.array(
                items = Schema.string(),
                description = "Up to 5 safe read-only verification commands."
            ),
            "rollbackChecklist" to Schema.array(
                items = Schema.string(),
                description = "Up to 5 rollback or safety steps before making changes."
            )
        )
    )

    val commandRisk: Schema = Schema.obj(
        properties = mapOf(
            "riskScore" to Schema.integer(description = "Numeric risk score 0 (benign) to 100 (destructive)."),
            "verdict" to Schema.string(description = "One of: SAFE, CAUTION, HIGH_RISK, BLOCK_RECOMMENDED."),
            "reversibility" to Schema.string(description = "Short reversibility rating."),
            "blastRadius" to Schema.string(description = "Scope of potential impact."),
            "hasRollback" to Schema.boolean(description = "True if command is naturally reversible or read-only."),
            "reasons" to Schema.array(
                items = Schema.string(),
                description = "Up to 5 concise security or operational reasons."
            ),
            "recommendedRollback" to Schema.string(description = "Recommended backup or rollback step."),
            "plainLanguageImpact" to Schema.string(description = "Plain-English 1-2 sentence explanation of what will change.")
        )
    )

    val connectivityDriftAdvice: Schema = Schema.obj(
        properties = mapOf(
            "summary" to Schema.string(description = "2-3 sentence diagnosis of connectivity/drift trend."),
            "regressionDrivers" to Schema.array(
                items = Schema.string(),
                description = "Up to 5 observed causes of drops, latency, or posture drift."
            ),
            "recommendedPollSeconds" to Schema.integer(description = "Recommended polling interval: 15, 30, 60, or 120."),
            "recommendAutoHeal" to Schema.boolean(description = "Whether auto-heal should remain enabled."),
            "proposedPlaybookTitle" to Schema.string(description = "Short title for proposed remediation playbook."),
            "proposedSteps" to Schema.array(
                items = Schema.string(),
                description = "Up to 6 safe diagnostic/remediation steps."
            )
        )
    )

    val diagnosticToolPlan: Schema = Schema.obj(
        properties = mapOf(
            "goal" to Schema.string(description = "Clear diagnostic goal."),
            "rationale" to Schema.string(description = "Why these read-only probes gather the needed evidence."),
            "probes" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "toolName" to Schema.string(description = "MCP tool name from allowlist: status, capabilities, list_files, read_file, run_diagnostic, list_pending_requests, read_audit_log."),
                        "argsJson" to Schema.string(description = "Compact JSON object string of arguments."),
                        "purpose" to Schema.string(description = "What evidence this probe checks.")
                    )
                ),
                description = "Up to 5 ordered read-only MCP probes."
            )
        )
    )

    val patchProposal: Schema = Schema.obj(
        properties = mapOf(
            "explanation" to Schema.string(description = "Clear explanation of the failure or drift diff."),
            "rootCauseLine" to Schema.string(description = "Key offending line or setting snippet."),
            "replacements" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "findText" to Schema.string(description = "Exact text present in the current workspace file."),
                        "replaceWith" to Schema.string(description = "Exact replacement text."),
                        "reason" to Schema.string(description = "Short reason for this change.")
                    )
                ),
                description = "Up to 4 exact-match replacements."
            ),
            "safetyNote" to Schema.string(description = "Verification note before operator applies patch.")
        )
    )

    val multimodalDiagnostic: Schema = Schema.obj(
        properties = mapOf(
            "sceneLabel" to Schema.string(description = "What the image shows, e.g. Router Status Page or Terminal Error."),
            "detectedErrors" to Schema.array(
                items = Schema.string(),
                description = "Up to 6 visible errors, warnings, LEDs, or anomalies."
            ),
            "suggestedChecks" to Schema.array(
                items = Schema.string(),
                description = "Up to 6 verification checks."
            ),
            "recommendedCommands" to Schema.array(
                items = Schema.string(),
                description = "Up to 5 safe follow-up diagnostic commands."
            ),
            "confidenceNote" to Schema.string(description = "Short note on visual clarity or missing context.")
        )
    )

    val compiledPolicy: Schema = Schema.obj(
        properties = mapOf(
            "ruleName" to Schema.string(description = "Short descriptive name for the trigger rule."),
            "triggerKind" to Schema.string(description = "One of: usb_attach, bt_connect, nfc_tap, wifi_up, vpn_up, drift."),
            "matchFilter" to Schema.string(description = "Optional substring filter or empty string."),
            "actionKind" to Schema.string(description = "One of: playbook, script, backup, swarm, onboarding."),
            "actionPayload" to Schema.string(description = "Safe target playbook id, command script, or label."),
            "playbookSteps" to Schema.array(
                items = Schema.string(),
                description = "Up to 5 concise human-readable steps if a playbook is referenced."
            ),
            "dryRunPreview" to Schema.string(description = "Plain-language explanation of when and what will happen.")
        )
    )
}
