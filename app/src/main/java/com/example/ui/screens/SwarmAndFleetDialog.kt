package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.window.Dialog
import com.example.model.AgentSkillPreset
import com.example.model.AiProvider
import com.example.model.AllowlistedCommand
import com.example.model.BuiltInAgentSkills
import com.example.model.FleetHostResult
import com.example.model.ServerProfile
import com.example.model.SwarmRunState
import com.example.model.SwarmTaskSpec
import com.example.model.SwarmTemplates
import com.example.model.SwarmWorkerStatus
import com.example.ui.components.BadgeTone
import com.example.ui.components.StatusBadgePill
import com.example.ui.theme.CommandColors
import java.util.UUID

enum class SwarmHubTab(val label: String) {
    SWARM("Parallel Swarm"),
    SKILLS("Skills Registry (6)")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MultiAgentSwarmDialog(
    swarmState: SwarmRunState,
    activeProvider: AiProvider,
    configuredProviders: Map<AiProvider, Boolean>,
    onLaunchSwarm: (goal: String, presetName: String, tasks: List<SwarmTaskSpec>, enableCritic: Boolean) -> Unit,
    onCancelWorker: (String) -> Unit,
    onStopAll: () -> Unit,
    onSaveSynthesisToVault: (String, String) -> Unit,
    onQueueSuggestedCommand: (String) -> Unit,
    onApplySkill: (AgentSkillPreset) -> Unit,
    onDismiss: () -> Unit
) {
    val c = CommandColors
    var activeTab by remember { mutableStateOf(SwarmHubTab.SWARM) }
    var goalInput by remember { mutableStateOf(swarmState.goal.ifBlank { "Audit workspace security, host drift & backup recovery" }) }
    var enableCritic by remember { mutableStateOf(true) }
    var taskQueue by remember(activeProvider) { mutableStateOf(SwarmTemplates.decomposeGoal(goalInput, activeProvider)) }
    var presetLabel by remember { mutableStateOf("Auto-Decomposed (3 Parallel)") }
    var customTaskTitle by remember { mutableStateOf("") }
    var customTaskPrompt by remember { mutableStateOf("") }

    val readyProviders = remember(configuredProviders) {
        AiProvider.entries.filter { configuredProviders[it] == true }.ifEmpty { listOf(AiProvider.GEMINI) }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = c.surface,
            border = BorderStroke(1.5.dp, c.borderStrong),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Multi-Agent Swarm Hub",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = c.textPrimary
                        )
                        Text(
                            text = "Execute parallel specialist tasks simultaneously, verify blast radius, and synthesize.",
                            style = MaterialTheme.typography.labelSmall,
                            color = c.textSecondary
                        )
                    }
                    StatusBadgePill(
                        text = if (swarmState.isRunning) "RUNNING" else "${taskQueue.size} TASKS",
                        tone = if (swarmState.isRunning) BadgeTone.ACCENT else BadgeTone.SAFE
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SwarmHubTab.entries.forEach { tab ->
                        FilterChip(
                            selected = activeTab == tab,
                            onClick = { activeTab = tab },
                            label = { Text(tab.label) },
                            modifier = Modifier.testTag("swarm_tab_${tab.name.lowercase()}")
                        )
                    }
                }

                if (activeTab == SwarmHubTab.SKILLS) {
                    BuiltInAgentSkills.all().forEach { skill ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(c.surfaceInset)
                                .border(1.dp, c.border, RoundedCornerShape(10.dp))
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(skill.name, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = c.textPrimary)
                                StatusBadgePill(skill.category, BadgeTone.ACCENT)
                            }
                            Text(skill.summary, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                            Text(
                                "Tools: ${skill.recommendedTools.joinToString(", ")} · Clearance: ${skill.requiredClearance.label}",
                                style = MaterialTheme.typography.labelSmall,
                                color = c.textMuted
                            )
                            OutlinedButton(
                                onClick = {
                                    onApplySkill(skill)
                                    onDismiss()
                                },
                                border = BorderStroke(1.dp, c.accent),
                                modifier = Modifier.heightIn(min = 48.dp).testTag("apply_skill_${skill.id}")
                            ) {
                                Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(15.dp), tint = c.accent)
                                Spacer(modifier = Modifier.size(4.dp))
                                Text("Activate Skill in Chat", color = c.accent)
                            }
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = goalInput,
                        onValueChange = { goalInput = it },
                        label = { Text("Simultaneous Swarm Goal") },
                        minLines = 2,
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth().testTag("swarm_goal_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = presetLabel.startsWith("Auto"),
                            onClick = {
                                presetLabel = "Auto-Decomposed (3 Parallel)"
                                taskQueue = SwarmTemplates.decomposeGoal(goalInput, activeProvider)
                            },
                            label = { Text("Decompose Goal (3)") }
                        )
                        SwarmTemplates.presets(activeProvider).forEach { preset ->
                            FilterChip(
                                selected = presetLabel == preset.name,
                                onClick = {
                                    presetLabel = preset.name
                                    taskQueue = preset.tasks
                                    if (goalInput.isBlank()) goalInput = preset.description
                                },
                                label = { Text(preset.name) },
                                modifier = Modifier.testTag("swarm_preset_${preset.id}")
                            )
                        }
                    }

                    // Queue of parallel subtasks (up to 5 concurrent workers)
                    Text(
                        text = "Parallel Worker Queue (${taskQueue.size}/5)",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = c.accent
                    )
                    taskQueue.forEach { spec ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(c.surfaceInset)
                                .border(1.dp, c.border, RoundedCornerShape(8.dp))
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${spec.title} · ${spec.agentName}", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = c.textPrimary)
                                Text(spec.subtaskPrompt.take(90), style = MaterialTheme.typography.labelSmall, color = c.textMuted)
                            }
                            if (readyProviders.size > 1) {
                                FilterChip(
                                    selected = true,
                                    onClick = {
                                        val nextIdx = (readyProviders.indexOf(spec.preferredProvider) + 1) % readyProviders.size
                                        val nextProv = readyProviders[nextIdx]
                                        taskQueue = taskQueue.map { if (it.id == spec.id) it.copy(preferredProvider = nextProv) else it }
                                    },
                                    label = { Text(spec.preferredProvider.displayName) }
                                )
                            } else {
                                StatusBadgePill(spec.preferredProvider.displayName, BadgeTone.NEUTRAL)
                            }
                        }
                    }

                    if (taskQueue.size < 5) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = customTaskTitle,
                                onValueChange = { customTaskTitle = it },
                                label = { Text("Add subtask (optional)") },
                                singleLine = true,
                                modifier = Modifier.weight(1f).testTag("swarm_custom_task_input")
                            )
                            OutlinedButton(
                                onClick = {
                                    val clean = customTaskTitle.trim()
                                    if (clean.isNotEmpty() && taskQueue.size < 5) {
                                        taskQueue = taskQueue + SwarmTaskSpec(
                                            id = "w_custom_${UUID.randomUUID().toString().take(5)}",
                                            title = clean,
                                            agentName = "Custom Worker",
                                            subtaskPrompt = customTaskPrompt.ifBlank { clean },
                                            systemInstruction = "Execute subtask accurately and concisely.",
                                            preferredProvider = activeProvider
                                        )
                                        customTaskTitle = ""
                                        customTaskPrompt = ""
                                    }
                                },
                                enabled = customTaskTitle.isNotBlank(),
                                border = BorderStroke(1.dp, c.accent),
                                modifier = Modifier.heightIn(min = 48.dp).testTag("swarm_add_task_button")
                            ) {
                                Icon(Icons.Outlined.Add, contentDescription = "Add parallel subtask", modifier = Modifier.size(16.dp), tint = c.accent)
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Outlined.Security, contentDescription = null, tint = c.accent, modifier = Modifier.size(16.dp))
                            Text("Run Plan-Act-Critic Blast-Radius Check", style = MaterialTheme.typography.bodySmall, color = c.textPrimary)
                        }
                        Switch(
                            checked = enableCritic,
                            onCheckedChange = { enableCritic = it },
                            modifier = Modifier.testTag("swarm_critic_switch")
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = { onLaunchSwarm(goalInput, presetLabel, taskQueue, enableCritic) },
                            enabled = !swarmState.isRunning && taskQueue.isNotEmpty() && goalInput.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("launch_swarm_button")
                        ) {
                            Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.size(4.dp))
                            Text(if (swarmState.isRunning) "Swarm Running..." else "Launch Simultaneously", fontWeight = FontWeight.Bold)
                        }
                        if (swarmState.isRunning) {
                            OutlinedButton(
                                onClick = onStopAll,
                                border = BorderStroke(1.5.dp, c.risk),
                                modifier = Modifier.heightIn(min = 48.dp).testTag("stop_swarm_button")
                            ) {
                                Text("Stop All", color = c.risk, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    if (swarmState.isRunning) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = c.accent, trackColor = c.bg)
                    }

                    if (swarmState.workers.isNotEmpty()) {
                        HorizontalDivider(color = c.border)
                        Text(
                            text = "Live Parallel Workers${if (swarmState.totalElapsedMs > 0) " · Total ${swarmState.totalElapsedMs}ms" else ""}",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = c.textPrimary
                        )
                        swarmState.workers.forEach { w ->
                            val tone = when (w.status) {
                                SwarmWorkerStatus.DONE -> BadgeTone.SAFE
                                SwarmWorkerStatus.RUNNING, SwarmWorkerStatus.QUEUED -> BadgeTone.ACCENT
                                SwarmWorkerStatus.FAILED -> BadgeTone.RISK
                                SwarmWorkerStatus.CANCELLED -> BadgeTone.WARN
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(c.surfaceElevated)
                                    .border(1.dp, c.border, RoundedCornerShape(10.dp))
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "${w.title} (${w.providerUsed.displayName}${if (w.latencyMs > 0) " · ${w.latencyMs}ms" else ""})",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = c.textPrimary,
                                        modifier = Modifier.weight(1f)
                                    )
                                    StatusBadgePill(w.status.label, tone)
                                }
                                if (w.toolsUsed.isNotEmpty()) {
                                    Text("MCP Tools: ${w.toolsUsed.joinToString(", ")}", style = MaterialTheme.typography.labelSmall, color = c.accent)
                                }
                                if (w.outputText.isNotBlank()) {
                                    Text(w.outputText.take(650), style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                                }
                                w.errorMessage?.let { err ->
                                    Text(err, style = MaterialTheme.typography.labelSmall, color = c.risk)
                                }
                                if (w.status == SwarmWorkerStatus.RUNNING || w.status == SwarmWorkerStatus.QUEUED) {
                                    OutlinedButton(
                                        onClick = { onCancelWorker(w.taskId) },
                                        border = BorderStroke(1.dp, c.warn),
                                        modifier = Modifier.heightIn(min = 48.dp).testTag("cancel_worker_${w.taskId}")
                                    ) {
                                        Icon(Icons.Outlined.Cancel, contentDescription = null, modifier = Modifier.size(14.dp), tint = c.warn)
                                        Spacer(modifier = Modifier.size(4.dp))
                                        Text("Cancel Worker", color = c.warn, style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    }

                    if (swarmState.blastRadiusWarnings.isNotEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(c.riskContainer)
                                .border(1.5.dp, c.risk, RoundedCornerShape(10.dp))
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text("PolicyGuardrail Blast-Radius Warnings", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = c.risk)
                            swarmState.blastRadiusWarnings.forEach { warn ->
                                Text("• $warn", style = MaterialTheme.typography.labelSmall, color = c.textPrimary)
                            }
                        }
                    }

                    if (swarmState.coordinatorSynthesis.isNotBlank()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(c.surfaceInset)
                                .border(1.dp, c.accent, RoundedCornerShape(10.dp))
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("Coordinator Synthesis", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = c.accent, modifier = Modifier.testTag("swarm_coordinator_synthesis"))
                            Text(swarmState.coordinatorSynthesis, style = MaterialTheme.typography.bodySmall, color = c.textPrimary)
                            if (swarmState.criticVerdict.isNotBlank()) {
                                HorizontalDivider(color = c.border)
                                Text("Critic Verdict", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = c.warn)
                                Text(swarmState.criticVerdict, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                            }
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        onSaveSynthesisToVault(
                                            "Swarm: ${swarmState.goal.take(40)}",
                                            buildString {
                                                appendLine(swarmState.coordinatorSynthesis)
                                                if (swarmState.criticVerdict.isNotBlank()) {
                                                    appendLine("\n## Critic Verdict\n${swarmState.criticVerdict}")
                                                }
                                            }
                                        )
                                    },
                                    border = BorderStroke(1.dp, c.accent)
                                ) {
                                    Text("Save to Vault", color = c.accent)
                                }
                                val cmdMatch = Regex("""```(?:bash|sh|shell)?\s*\n([^`]+)```""", RegexOption.IGNORE_CASE)
                                    .find(swarmState.coordinatorSynthesis)
                                    ?.groupValues?.getOrNull(1)?.trim()
                                if (!cmdMatch.isNullOrBlank()) {
                                    OutlinedButton(
                                        onClick = { onQueueSuggestedCommand(cmdMatch) },
                                        border = BorderStroke(1.dp, c.warn)
                                    ) {
                                        Text("Queue Top Command", color = c.warn)
                                    }
                                }
                            }
                        }
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) {
                        Text("Close", color = c.accent, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FleetFanOutDialog(
    profiles: List<ServerProfile>,
    activeHost: String,
    isRunning: Boolean,
    results: List<FleetHostResult>,
    onRunSweep: (AllowlistedCommand) -> Unit,
    onDismiss: () -> Unit
) {
    val c = CommandColors
    var selectedCmd by remember { mutableStateOf(AllowlistedCommand.GIT_STATUS) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = c.surface,
            border = BorderStroke(1.5.dp, c.borderStrong),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Tailscale Fleet Fan-Out",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = c.textPrimary
                )
                Text(
                    text = "Concurrently run an allowlisted read-only diagnostic & pending-approval check across ${profiles.size.coerceAtLeast(if (activeHost.isNotBlank()) 1 else 0)} configured host(s).",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textSecondary
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    AllowlistedCommand.entries.forEach { cmd ->
                        FilterChip(
                            selected = selectedCmd == cmd,
                            onClick = { selectedCmd = cmd },
                            label = { Text(cmd.wireName) }
                        )
                    }
                }
                Button(
                    onClick = { onRunSweep(selectedCmd) },
                    enabled = !isRunning && (profiles.isNotEmpty() || activeHost.isNotBlank()),
                    colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("fleet_sweep_button")
                ) {
                    Text(if (isRunning) "Sweeping Fleet..." else "Sweep Fleet Simultaneously", fontWeight = FontWeight.Bold)
                }
                if (isRunning) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = c.accent, trackColor = c.bg)
                }
                results.forEach { item ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(c.surfaceInset)
                            .border(1.dp, if (item.reachable) c.safe else c.risk, RoundedCornerShape(10.dp))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("${item.label} (${item.host})", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = c.textPrimary)
                            StatusBadgePill(
                                text = if (item.reachable) "OK ${item.latencyMs}ms" else "UNREACHABLE",
                                tone = if (item.reachable) BadgeTone.SAFE else BadgeTone.RISK
                            )
                        }
                        if (item.reachable) {
                            Text(
                                "Pending approvals: ${item.pendingCount} · Exit: ${item.exitCode ?: 0}",
                                style = MaterialTheme.typography.labelSmall,
                                color = c.accent
                            )
                            if (item.outputExcerpt.isNotBlank()) {
                                Text(
                                    item.outputExcerpt.take(360),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                    color = c.textSecondary
                                )
                            }
                        } else if (item.error.isNotBlank()) {
                            Text(item.error, style = MaterialTheme.typography.labelSmall, color = c.risk)
                        }
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("Close", color = c.accent, fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
}
