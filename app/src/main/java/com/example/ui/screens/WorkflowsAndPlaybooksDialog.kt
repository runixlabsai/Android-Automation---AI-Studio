package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.foundation.layout.heightIn
import com.example.model.PredictiveRecommendation
import com.example.model.WorkflowCondition
import com.example.model.WorkflowPlaybook
import com.example.model.WorkflowStep
import com.example.model.WorkflowStepKind
import com.example.ui.components.HighContrastBadge
import com.example.ui.theme.CommandColors
import java.util.UUID

@Composable
fun WorkflowsAndPlaybooksDialog(
    playbooks: List<WorkflowPlaybook>,
    executionLog: List<String>,
    predictiveRecommendations: List<PredictiveRecommendation> = emptyList(),
    onExecutePredictive: (PredictiveRecommendation) -> Unit = {},
    onRunPlaybook: (WorkflowPlaybook) -> Unit,
    onAddPlaybook: (WorkflowPlaybook) -> Unit,
    onDeletePlaybook: (String) -> Unit,
    onOpenScenarioLibrary: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val c = CommandColors
    var showBuilder by remember { mutableStateOf(false) }

    var newName by remember { mutableStateOf("") }
    var newDesc by remember { mutableStateOf("") }
    var stepKind by remember { mutableStateOf(WorkflowStepKind.DIAGNOSTIC) }
    var stepParam by remember { mutableStateOf("git-status") }
    var stepCondition by remember { mutableStateOf(WorkflowCondition.ALWAYS) }
    var stepMatchPattern by remember { mutableStateOf("") }
    var draftSteps by remember { mutableStateOf<List<WorkflowStep>>(emptyList()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        title = {
            Text(
                "Workflow Playbooks",
                color = c.textPrimary,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                Text(
                    "Chain steps sequentially with {{prev_output}} interpolation, conditional branches, MCP tools, backups, and AI triage.",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textSecondary
                )
                if (onOpenScenarioLibrary != null) {
                    OutlinedButton(
                        onClick = onOpenScenarioLibrary,
                        border = BorderStroke(1.dp, c.warn),
                        modifier = Modifier.fillMaxWidth().testTag("playbooks_open_scenario_library")
                    ) {
                        Text("Browse 24-Scenario Playbook & 52-Script Library", color = c.warn, fontWeight = FontWeight.Bold)
                    }
                }

                if (predictiveRecommendations.isNotEmpty()) {
                    Text("Predictive Next Playbooks", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = c.warn)
                    predictiveRecommendations.take(2).forEach { rec ->
                        Column(
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(c.bg)
                                .border(1.dp, c.warn, RoundedCornerShape(10.dp))
                                .padding(10.dp)
                        ) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text(rec.title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = c.textPrimary, modifier = Modifier.weight(1f))
                                HighContrastBadge("${rec.confidencePercent}%", c.surfaceElevated, c.warn)
                            }
                            Text(rec.reason, style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
                            OutlinedButton(
                                onClick = { onExecutePredictive(rec) },
                                border = BorderStroke(1.dp, c.warn),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            ) {
                                Text("Run Suggested (${rec.triggerSignal})", color = c.warn, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                playbooks.forEach { pb ->
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(c.bg)
                            .border(1.dp, c.border, RoundedCornerShape(10.dp))
                            .padding(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(pb.name, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = c.textPrimary)
                                if (pb.description.isNotBlank()) {
                                    Text(pb.description, style = MaterialTheme.typography.labelSmall, color = c.textMuted)
                                }
                            }
                            IconButton(onClick = { onDeletePlaybook(pb.id) }) {
                                Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete ${pb.name}", tint = c.risk, modifier = Modifier.size(18.dp))
                            }
                        }
                        pb.steps.forEachIndexed { idx, step ->
                            val condLabel = if (step.condition != WorkflowCondition.ALWAYS) " [${step.condition.label}]" else ""
                            Text(
                                "${idx + 1}. ${step.kind.label}$condLabel: ${step.label}${if (step.parameter.isNotBlank()) " (${step.parameter})" else ""}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                color = c.textSecondary
                            )
                        }
                        Button(
                            onClick = { onRunPlaybook(pb) },
                            colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                            modifier = Modifier.fillMaxWidth().testTag("run_playbook_${pb.id}")
                        ) {
                            Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.size(4.dp))
                            Text("Run Playbook", fontWeight = FontWeight.Bold)
                        }
                    }
                }

                if (executionLog.isNotEmpty()) {
                    HorizontalDivider(color = c.border)
                    Text("Latest Execution Trace", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = c.accent)
                    executionLog.forEach { line ->
                        Text(
                            line,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = c.textSecondary
                        )
                    }
                }

                HorizontalDivider(color = c.border)
                OutlinedButton(
                    onClick = { showBuilder = !showBuilder },
                    border = BorderStroke(1.dp, c.accent),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.size(4.dp))
                    Text(if (showBuilder) "Hide Builder" else "Create Custom Chained Playbook", color = c.accent)
                }

                if (showBuilder) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text("Playbook Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("playbook_builder_name")
                    )
                    OutlinedTextField(
                        value = newDesc,
                        onValueChange = { newDesc = it },
                        label = { Text("Description") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (draftSteps.isNotEmpty()) {
                        Text("Queued Steps (${draftSteps.size})", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = c.accent)
                        draftSteps.forEachIndexed { idx, s ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(c.bg)
                                    .border(1.dp, c.border, RoundedCornerShape(8.dp))
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "${idx + 1}. ${s.kind.label} [${s.condition.label}] ${s.parameter.take(36)}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                    color = c.textPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(onClick = { draftSteps = draftSteps.filterNot { it.id == s.id } }) {
                                    Icon(Icons.Outlined.DeleteOutline, contentDescription = "Remove step", tint = c.risk, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }

                    Text("Add Step", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = c.textSecondary)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        WorkflowStepKind.entries.forEach { k ->
                            FilterChip(
                                selected = stepKind == k,
                                onClick = { stepKind = k },
                                label = { Text(k.label) }
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        WorkflowCondition.entries.forEach { cond ->
                            FilterChip(
                                selected = stepCondition == cond,
                                onClick = { stepCondition = cond },
                                label = { Text(cond.label) }
                            )
                        }
                    }
                    if (stepCondition == WorkflowCondition.ON_PATTERN_MATCH) {
                        OutlinedTextField(
                            value = stepMatchPattern,
                            onValueChange = { stepMatchPattern = it },
                            label = { Text("Required substring / regex pattern") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    OutlinedTextField(
                        value = stepParam,
                        onValueChange = { stepParam = it },
                        label = { Text("Step Param (supports {{prev_output}})") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                stepParam = if (stepParam.isBlank()) "{{prev_output}}" else "$stepParam {{prev_output}}"
                            },
                            border = BorderStroke(1.dp, c.border)
                        ) { Text("+ {{prev_output}}") }
                        OutlinedButton(
                            onClick = {
                                val nextStep = WorkflowStep(
                                    id = "s_${UUID.randomUUID().toString().take(6)}",
                                    kind = stepKind,
                                    label = stepKind.label,
                                    parameter = stepParam.trim(),
                                    condition = stepCondition,
                                    matchPattern = stepMatchPattern.trim()
                                )
                                draftSteps = (draftSteps + nextStep).take(10)
                                stepParam = ""
                                stepMatchPattern = ""
                            },
                            border = BorderStroke(1.dp, c.accent),
                            modifier = Modifier.testTag("playbook_add_step_button")
                        ) { Text("+ Add Step", color = c.accent) }
                    }

                    Button(
                        onClick = {
                            val finalSteps = draftSteps.ifEmpty {
                                listOf(
                                    WorkflowStep("s1", stepKind, stepKind.label, stepParam.trim(), stepCondition, stepMatchPattern.trim()),
                                    WorkflowStep("s2", WorkflowStepKind.PII_SCRUB, "Scrub PII", "", WorkflowCondition.ON_NON_EMPTY),
                                    WorkflowStep("s3", WorkflowStepKind.AI_ANALYZE, "AI Summary", "Summarize findings: {{prev_output}}", WorkflowCondition.ON_NON_EMPTY)
                                )
                            }
                            val pb = WorkflowPlaybook(
                                id = "pb_${UUID.randomUUID().toString().take(8)}",
                                name = newName.trim(),
                                description = newDesc.trim().ifBlank { "${finalSteps.size}-step automated chain" },
                                steps = finalSteps
                            )
                            onAddPlaybook(pb)
                            newName = ""
                            newDesc = ""
                            draftSteps = emptyList()
                            showBuilder = false
                        },
                        enabled = newName.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = c.safe, contentColor = c.bg),
                        modifier = Modifier.fillMaxWidth().testTag("playbook_save_button")
                    ) { Text("Save Playbook (${draftSteps.size.coerceAtLeast(1)} steps)", fontWeight = FontWeight.Bold) }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close", color = c.accent) }
        }
    )
}
