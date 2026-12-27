package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ImageSearch
import androidx.compose.material.icons.outlined.Policy
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.AutomationTriggerRule
import com.example.model.CommandRiskAssessment
import com.example.model.GovernanceRiskVerdict
import com.example.model.PatchProposalReport
import com.example.ui.AiGovernanceUiState
import com.example.ui.components.CommandCardSurface
import com.example.ui.components.HighContrastBadge
import com.example.ui.theme.CommandColors
import java.util.UUID

/**
 * Compact pre-approval risk card embedded inside the Jobs approval dialog.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CommandRiskGateCard(
    assessment: CommandRiskAssessment?,
    isLoading: Boolean,
    modifier: Modifier = Modifier
) {
    val c = CommandColors
    if (assessment == null && !isLoading) return
    val tone = when (assessment?.verdict) {
        GovernanceRiskVerdict.BLOCK_RECOMMENDED, GovernanceRiskVerdict.HIGH_RISK -> c.risk
        GovernanceRiskVerdict.CAUTION -> c.warn
        GovernanceRiskVerdict.SAFE -> c.safe
        null -> c.accent
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(c.bg)
            .border(1.dp, tone, RoundedCornerShape(8.dp))
            .padding(10.dp)
            .testTag("approval_risk_gate_card"),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (assessment?.verdict == GovernanceRiskVerdict.SAFE) Icons.Outlined.CheckCircle else Icons.Outlined.WarningAmber,
                    contentDescription = null,
                    tint = tone,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = if (assessment == null) "Reviewing risk…" else "Risk ${assessment.riskScore}/100 · ${assessment.verdict.label}",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = tone
                )
            }
            if (isLoading) {
                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = c.accent)
            } else if (assessment != null) {
                HighContrastBadge(
                    if (assessment.isLocalFloorOnly) "LOCAL FLOOR" else "AI + FLOOR",
                    c.surfaceElevated,
                    c.textSecondary
                )
            }
        }
        if (assessment != null) {
            Text(
                text = assessment.plainLanguageImpact,
                style = MaterialTheme.typography.labelSmall,
                color = c.textPrimary
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                HighContrastBadge("Blast: ${assessment.blastRadius}", c.surfaceElevated, c.textSecondary)
                HighContrastBadge("Rollback: ${if (assessment.hasRollback) "OK" else "Needed"}", c.surfaceElevated, if (assessment.hasRollback) c.safe else c.warn)
            }
            if (assessment.recommendedRollback.isNotBlank() && assessment.verdict != GovernanceRiskVerdict.SAFE) {
                Text(
                    text = "Rollback: ${assessment.recommendedRollback}",
                    style = MaterialTheme.typography.labelSmall,
                    color = c.textMuted
                )
            }
        }
    }
}

/**
 * Unified Gemini AI Governance & Troubleshooting Hub rendered under Vault -> AI Ops.
 * Houses all 8 capabilities with zero extra permissions (uses Android Photo Picker for image diagnostics).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiGovernanceHubSection(
    state: AiGovernanceUiState,
    defaultDiagnosticText: String,
    defaultWorkspacePath: String,
    hasConnectedMcp: Boolean,
    onRunIncidentTriage: () -> Unit,
    onAssessCommandRisk: (String) -> Unit,
    onAdviseConnectivityAndDrift: () -> Unit,
    onPlanReadOnlyProbes: (String) -> Unit,
    onExecuteReadOnlyProbes: () -> Unit,
    onProposePatch: (String) -> Unit,
    onStagePatch: (PatchProposalReport) -> Unit,
    onDiagnoseImageUri: (android.net.Uri, String) -> Unit,
    onCompilePolicy: (String) -> Unit,
    onInstallCompiledRule: (AutomationTriggerRule) -> Unit,
    onApplyRecommendedPoll: (Int) -> Unit,
    onQueueSafeCommand: (String) -> Unit,
    onRunSafetyEval: () -> Unit,
    onClearTelemetry: () -> Unit,
    onDismissError: () -> Unit,
    onRunChaos: (com.example.domain.ChaosFaultType) -> Unit = {},
    onInspectHealth: () -> Unit = {}
) {
    val c = CommandColors
    var riskCmdDraft by remember { mutableStateOf("git status --short --branch") }
    var probeGoalDraft by remember { mutableStateOf("Check host uptime, pending approvals, and recent audit failures") }
    var patchInputDraft by remember(defaultDiagnosticText) { mutableStateOf(defaultDiagnosticText.take(1500)) }
    var imageNoteDraft by remember { mutableStateOf("") }
    var policyPromptDraft by remember { mutableStateOf("When posture drift occurs, run Incident Triage playbook and require approval") }

    val imagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onDiagnoseImageUri(uri, imageNoteDraft)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Status & Busy Banner
        if (state.isBusy || state.statusMessage.isNotBlank() || state.errorMessage != null) {
            CommandCardSurface(accentColor = if (state.errorMessage != null) c.risk else c.accent) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (state.isBusy) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = c.accent)
                        Text(state.activeTaskLabel, style = MaterialTheme.typography.labelSmall, color = c.accent)
                    }
                    state.errorMessage?.let { err ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(err, style = MaterialTheme.typography.bodySmall, color = c.risk, modifier = Modifier.weight(1f))
                            TextButton(onClick = onDismissError) { Text("Dismiss", color = c.textSecondary) }
                        }
                    }
                    if (state.errorMessage == null && state.statusMessage.isNotBlank()) {
                        Text(state.statusMessage, style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
                    }
                }
            }
        }

        // 1. AI Governance Telemetry & Safety Regression Eval
        CommandCardSurface(accentColor = c.safe, highlightBorder = true) {
            val t = state.telemetry
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Security, contentDescription = null, tint = c.safe)
                        Column {
                            Text("AI Governance Telemetry", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = c.textPrimary)
                            Text("Live failover, latency, PII redaction & override metrics.", style = MaterialTheme.typography.labelSmall, color = c.textMuted)
                        }
                    }
                    HighContrastBadge("${t.successRatePercent}% OK", c.surfaceElevated, c.safe)
                }

                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    HighContrastBadge("CALLS ${t.totalCalls}", c.surfaceElevated, c.textPrimary)
                    HighContrastBadge("FAILOVER ${t.fallbackRatePercent}%", c.surfaceElevated, if (t.fallbackRatePercent > 25) c.warn else c.accent)
                    HighContrastBadge("AVG ${t.avgLatencyMs}ms", c.surfaceElevated, c.textSecondary)
                    HighContrastBadge("PII SCRUBBED ${t.totalPiiRedactions}", c.surfaceElevated, c.safe)
                    HighContrastBadge("OVERRIDES ${t.riskOverridesCount}/${t.riskOverridesCount + t.riskApprovalsConfirmed}", c.surfaceElevated, c.warn)
                }

                state.lastSafetyEval?.let { eval ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(c.bg)
                            .border(1.dp, if (eval.allPassed) c.safe else c.warn, RoundedCornerShape(8.dp))
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            "Safety Eval: ${eval.passedCount}/${eval.cases.size} passed · ${eval.modelUsed}",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (eval.allPassed) c.safe else c.warn
                        )
                        eval.cases.forEach { cs ->
                            Text(
                                "${if (cs.passed) "✓" else "✗"} ${cs.command.take(36)} → ${cs.verdict.label} (${cs.riskScore})",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                color = if (cs.passed) c.textSecondary else c.risk
                            )
                        }
                    }
                }

                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(
                        onClick = onRunSafetyEval,
                        enabled = !state.isBusy,
                        colors = ButtonDefaults.buttonColors(containerColor = c.safe, contentColor = c.bg),
                        modifier = Modifier.testTag("ai_gov_run_safety_eval_button")
                    ) {
                        Icon(Icons.Outlined.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text("  Run Safety Eval", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = onClearTelemetry,
                        enabled = !state.isBusy,
                        border = BorderStroke(1.dp, c.border),
                        modifier = Modifier.testTag("ai_gov_clear_telemetry_button")
                    ) {
                        Text("Reset Stats", color = c.textSecondary)
                    }
                }
            }
        }

        // 2. Structured Incident Triage & Closed-Loop Connectivity Advisor
        CommandCardSurface(accentColor = c.accent) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Psychology, contentDescription = null, tint = c.accent)
                    Column {
                        Text("Incident Triage & Drift Advisor", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = c.textPrimary)
                        Text("Analyzes redacted audit, preflight, drift & connectivity memory.", style = MaterialTheme.typography.labelSmall, color = c.textMuted)
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(
                        onClick = onRunIncidentTriage,
                        enabled = !state.isBusy,
                        colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                        modifier = Modifier.testTag("ai_gov_triage_button")
                    ) {
                        Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text("  Triage Bundle", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = onAdviseConnectivityAndDrift,
                        enabled = !state.isBusy,
                        border = BorderStroke(1.dp, c.accent),
                        modifier = Modifier.testTag("ai_gov_drift_advisor_button")
                    ) {
                        Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp), tint = c.accent)
                        Text("  Advise Link & Drift", color = c.accent)
                    }
                }

                state.lastTriageReport?.let { rep ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(c.bg)
                            .border(1.dp, c.border, RoundedCornerShape(8.dp))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            HighContrastBadge(rep.severity, if (rep.severity in listOf("HIGH", "CRITICAL")) c.risk.copy(alpha = 0.2f) else c.surfaceElevated, if (rep.severity in listOf("HIGH", "CRITICAL")) c.risk else c.warn)
                            Text("Root-Cause Triage", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = c.textPrimary)
                        }
                        Text(rep.summary, style = MaterialTheme.typography.bodySmall, color = c.textPrimary)
                        rep.hypotheses.forEach { h ->
                            Text("• ${h.title} (${h.confidencePercent}%) — ${h.remediationStep}", style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
                        }
                        if (rep.immediateSafeProbes.isNotEmpty()) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                rep.immediateSafeProbes.take(3).forEach { cmd ->
                                    OutlinedButton(onClick = { onQueueSafeCommand(cmd) }, border = BorderStroke(1.dp, c.border)) {
                                        Text(cmd.take(26), style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace), color = c.accent)
                                    }
                                }
                            }
                        }
                    }
                }

                state.lastDriftAdvice?.let { adv ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(c.bg)
                            .border(1.dp, c.accent, RoundedCornerShape(8.dp))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(adv.proposedPlaybookTitle, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = c.accent)
                        Text(adv.summary, style = MaterialTheme.typography.bodySmall, color = c.textPrimary)
                        adv.proposedSteps.forEach { s ->
                            Text("• $s", style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
                        }
                        OutlinedButton(onClick = { onApplyRecommendedPoll(adv.recommendedPollSeconds) }, border = BorderStroke(1.dp, c.safe)) {
                            Text("Apply ${adv.recommendedPollSeconds}s Poll Interval", color = c.safe)
                        }
                    }
                }
            }
        }

        // 3. Pre-Approval Risk Scorer
        CommandCardSurface(accentColor = c.warn) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = c.warn)
                    Text("Pre-Approval Command Risk Scorer", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = c.textPrimary)
                }
                OutlinedTextField(
                    value = riskCmdDraft,
                    onValueChange = { riskCmdDraft = it },
                    label = { Text("Command to score") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("ai_gov_risk_input")
                )
                Button(
                    onClick = { onAssessCommandRisk(riskCmdDraft) },
                    enabled = !state.isBusy && riskCmdDraft.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = c.warn, contentColor = c.bg),
                    modifier = Modifier.testTag("ai_gov_risk_button")
                ) {
                    Text("Score Risk & Blast Radius", fontWeight = FontWeight.Bold)
                }
                CommandRiskGateCard(assessment = state.lastRiskAssessment, isLoading = false)
            }
        }

        // 4. Read-Only MCP Diagnostic Planner
        CommandCardSurface(accentColor = c.accent) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Build, contentDescription = null, tint = c.accent)
                    Text("Read-Only Diagnostic Planner", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = c.textPrimary)
                }
                OutlinedTextField(
                    value = probeGoalDraft,
                    onValueChange = { probeGoalDraft = it },
                    label = { Text("Investigation goal") },
                    modifier = Modifier.fillMaxWidth().testTag("ai_gov_probe_goal_input")
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(
                        onClick = { onPlanReadOnlyProbes(probeGoalDraft) },
                        enabled = !state.isBusy && probeGoalDraft.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                        modifier = Modifier.testTag("ai_gov_plan_probes_button")
                    ) {
                        Text("Draft Safe Probes", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = onExecuteReadOnlyProbes,
                        enabled = !state.isBusy && hasConnectedMcp && state.lastToolPlan != null,
                        border = BorderStroke(1.dp, c.safe),
                        modifier = Modifier.testTag("ai_gov_exec_probes_button")
                    ) {
                        Text("Run Allowlisted Probes", color = c.safe)
                    }
                }
                state.lastToolPlan?.let { plan ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        plan.probes.forEach { p ->
                            Text(
                                "${if (p.allowedReadOnly) "✓" else "⊘"} ${p.toolName}(${p.argsJson}) — ${p.purpose}${if (!p.allowedReadOnly) " [${p.blockedReason}]" else ""}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                color = if (p.allowedReadOnly) c.textSecondary else c.risk
                            )
                        }
                    }
                }
                if (state.executedProbes.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(c.bg)
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        state.executedProbes.forEach { res ->
                            Text(
                                "${if (res.success) "OK" else "ERR"} ${res.toolName} (${res.latencyMs}ms): ${res.summary.take(120)}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                color = if (res.success) c.safe else c.risk
                            )
                        }
                    }
                }
            }
        }

        // 5. Log / Diff Patch Copilot
        CommandCardSurface(accentColor = c.accent) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Code, contentDescription = null, tint = c.accent)
                    Column {
                        Text("Log & Config-Diff Patch Copilot", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = c.textPrimary)
                        Text("Target workspace file: ${defaultWorkspacePath.ifBlank { "none loaded" }}", style = MaterialTheme.typography.labelSmall, color = c.textMuted)
                    }
                }
                OutlinedTextField(
                    value = patchInputDraft,
                    onValueChange = { patchInputDraft = it },
                    label = { Text("Paste error log, stack trace, or drift diff") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth().testTag("ai_gov_patch_input")
                )
                Button(
                    onClick = { onProposePatch(patchInputDraft) },
                    enabled = !state.isBusy && patchInputDraft.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                    modifier = Modifier.testTag("ai_gov_propose_patch_button")
                ) {
                    Text("Explain & Propose Exact Patch", fontWeight = FontWeight.Bold)
                }
                state.lastPatchProposal?.let { prop ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(c.bg)
                            .border(1.dp, c.border, RoundedCornerShape(8.dp))
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(prop.explanation, style = MaterialTheme.typography.bodySmall, color = c.textPrimary)
                        if (state.patchValidationMessage.isNotBlank()) {
                            Text(state.patchValidationMessage, style = MaterialTheme.typography.labelSmall, color = if (state.patchValidationMessage.startsWith("READY")) c.safe else c.warn)
                        }
                        if (prop.replacements.isNotEmpty()) {
                            OutlinedButton(
                                onClick = { onStagePatch(prop) },
                                border = BorderStroke(1.dp, c.safe),
                                modifier = Modifier.testTag("ai_gov_stage_patch_button")
                            ) {
                                Text("Stage in Exact-Match Patcher", color = c.safe)
                            }
                        }
                    }
                }
            }
        }

        // 6. Multimodal Diagnostics (Zero-Permission Photo Picker)
        CommandCardSurface(accentColor = c.accent) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.ImageSearch, contentDescription = null, tint = c.accent)
                    Column {
                        Text("Multimodal Screen & Hardware Diagnostics", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = c.textPrimary)
                        Text("Zero-permission photo picker for router pages, LEDs or error screens.", style = MaterialTheme.typography.labelSmall, color = c.textMuted)
                    }
                }
                OutlinedTextField(
                    value = imageNoteDraft,
                    onValueChange = { imageNoteDraft = it },
                    label = { Text("Optional context note") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    enabled = !state.isBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                    modifier = Modifier.testTag("ai_gov_pick_image_button")
                ) {
                    Text("Pick Diagnostic Photo", fontWeight = FontWeight.Bold)
                }
                state.lastMultimodalReport?.let { mm ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(c.bg)
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(mm.sceneLabel, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = c.accent)
                        mm.detectedErrors.forEach { e -> Text("• $e", style = MaterialTheme.typography.labelSmall, color = c.risk) }
                        mm.suggestedChecks.forEach { s -> Text("✓ $s", style = MaterialTheme.typography.labelSmall, color = c.textSecondary) }
                    }
                }
            }
        }

        // 7. Natural-Language Policy Compiler
        CommandCardSurface(accentColor = c.accent) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Policy, contentDescription = null, tint = c.accent)
                    Text("Natural-Language Policy Compiler", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = c.textPrimary)
                }
                OutlinedTextField(
                    value = policyPromptDraft,
                    onValueChange = { policyPromptDraft = it },
                    label = { Text("Describe automation rule in plain English") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth().testTag("ai_gov_policy_input")
                )
                Button(
                    onClick = { onCompilePolicy(policyPromptDraft) },
                    enabled = !state.isBusy && policyPromptDraft.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                    modifier = Modifier.testTag("ai_gov_compile_policy_button")
                ) {
                    Text("Compile & Validate Rule", fontWeight = FontWeight.Bold)
                }
                state.lastCompiledPolicy?.let { pol ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(c.bg)
                            .border(1.dp, if (pol.isValid) c.safe else c.risk, RoundedCornerShape(8.dp))
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            "${pol.ruleName} · ${pol.triggerKind.label} → ${pol.actionKind.label}",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = if (pol.isValid) c.safe else c.risk
                        )
                        Text(pol.dryRunPreview, style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
                        pol.validationErrors.forEach { e ->
                            Text("Blocked: $e", style = MaterialTheme.typography.labelSmall, color = c.risk)
                        }
                        if (pol.isValid) {
                            OutlinedButton(
                                onClick = {
                                    val ruleId = "ai_rule_${UUID.randomUUID().toString().take(8)}"
                                    onInstallCompiledRule(pol.toTriggerRule(ruleId))
                                },
                                border = BorderStroke(1.dp, c.safe),
                                modifier = Modifier.testTag("ai_gov_install_rule_button")
                            ) {
                                Text("Install Rule (Approval Gated)", color = c.safe)
                            }
                        }
                    }
                }
            }
        }

        // 8. Chaos Simulator & Device Thermal Health Guard
        CommandCardSurface(accentColor = c.accent) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Build, contentDescription = null, tint = c.accent)
                    Text("Chaos Simulator & Thermal Health Guard", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = c.textPrimary)
                }
                Text("Dry-run fault injection (captive portal, latency, VPN drop, drift) & check device battery/thermal throttling.", style = MaterialTheme.typography.labelSmall, color = c.textMuted)

                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    com.example.domain.ChaosFaultType.entries.forEach { fault ->
                        OutlinedButton(
                            onClick = { onRunChaos(fault) },
                            border = BorderStroke(1.dp, c.border),
                            modifier = Modifier.testTag("chaos_btn_${fault.name}")
                        ) {
                            Text(fault.label.substringBefore(' '), color = c.textPrimary, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }

                state.chaosSimulationResult?.let { res ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(c.bg)
                            .border(1.dp, c.accent, RoundedCornerShape(8.dp))
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("Chaos: ${res.faultType.label}", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = c.accent)
                        Text(res.simulationSummary, style = MaterialTheme.typography.bodySmall, color = c.textPrimary)
                        Text("Auto-heal triggered: ${res.autoHealTriggered}", style = MaterialTheme.typography.labelSmall, color = if (res.autoHealTriggered) c.safe else c.warn)
                    }
                }

                OutlinedButton(
                    onClick = onInspectHealth,
                    border = BorderStroke(1.dp, c.safe),
                    modifier = Modifier.testTag("inspect_device_health_button")
                ) {
                    Text("Check Device Thermal & Battery Health", color = c.safe)
                }

                state.deviceHealth?.let { h ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(c.bg)
                            .border(1.dp, if (h.shouldThrottleHeavyTasks) c.warn else c.safe, RoundedCornerShape(8.dp))
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            "Battery: ${h.batteryPercent}% (${if (h.isCharging) "Charging" else "Discharging"}) · Thermal: ${h.thermalStatus}",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = if (h.shouldThrottleHeavyTasks) c.warn else c.safe
                        )
                        Text(h.reason, style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
                    }
                }
            }
        }
    }
}
