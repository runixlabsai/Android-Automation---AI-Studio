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
import com.example.model.WorkflowPlaybook
import com.example.model.WorkflowStep
import com.example.model.WorkflowStepKind
import com.example.ui.theme.CommandColors
import java.util.UUID

@Composable
fun WorkflowsAndPlaybooksDialog(
    playbooks: List<WorkflowPlaybook>,
    executionLog: List<String>,
    onRunPlaybook: (WorkflowPlaybook) -> Unit,
    onAddPlaybook: (WorkflowPlaybook) -> Unit,
    onDeletePlaybook: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val c = CommandColors
    var showBuilder by remember { mutableStateOf(false) }

    var newName by remember { mutableStateOf("") }
    var newDesc by remember { mutableStateOf("") }
    var stepKind by remember { mutableStateOf(WorkflowStepKind.DIAGNOSTIC) }
    var stepParam by remember { mutableStateOf("git-status") }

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
                    "Chain diagnostics, PII scrubbing, AI analysis, Knowledge Graph extraction, MCP tools, and safe command queuing.",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textSecondary
                )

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
                            Text(
                                "${idx + 1}. ${step.kind.label}: ${step.label}${if (step.parameter.isNotBlank()) " (${step.parameter})" else ""}",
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
                    Text(if (showBuilder) "Hide Builder" else "Create Custom Playbook", color = c.accent)
                }

                if (showBuilder) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text("Playbook Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newDesc,
                        onValueChange = { newDesc = it },
                        label = { Text("Description") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(WorkflowStepKind.DIAGNOSTIC, WorkflowStepKind.MCP_TOOL, WorkflowStepKind.QUEUE_APPROVAL).forEach { k ->
                            FilterChip(
                                selected = stepKind == k,
                                onClick = { stepKind = k },
                                label = { Text(k.label) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = stepParam,
                        onValueChange = { stepParam = it },
                        label = { Text("Primary Step Param (e.g. git-status, status, cmd)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            val pb = WorkflowPlaybook(
                                id = "pb_${UUID.randomUUID().toString().take(8)}",
                                name = newName.trim(),
                                description = newDesc.trim(),
                                steps = listOf(
                                    WorkflowStep("s1", stepKind, stepKind.label, stepParam.trim()),
                                    WorkflowStep("s2", WorkflowStepKind.PII_SCRUB, "Scrub PII"),
                                    WorkflowStep("s3", WorkflowStepKind.AI_ANALYZE, "AI Summary", "Summarize results and highlight risks.")
                                )
                            )
                            onAddPlaybook(pb)
                            newName = ""
                            newDesc = ""
                            showBuilder = false
                        },
                        enabled = newName.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = c.safe, contentColor = c.bg),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Save Playbook", fontWeight = FontWeight.Bold) }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close", color = c.accent) }
        }
    )
}
