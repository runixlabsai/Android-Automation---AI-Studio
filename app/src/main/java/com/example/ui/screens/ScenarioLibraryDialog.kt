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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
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
import com.example.ui.rememberClipboardCopier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.CommandScriptPreset
import com.example.model.ScenarioCommandScripts
import com.example.model.ScenarioDomain
import com.example.model.ScenarioPlaybooksCatalog
import com.example.model.ScenarioPriority
import com.example.model.WorkflowCondition
import com.example.model.WorkflowPlaybook
import com.example.ui.components.HighContrastBadge
import com.example.ui.theme.CommandColors

enum class ScenarioLibraryTab(val label: String) {
    PLAYBOOKS("Playbooks"),
    SCRIPTS("Command Scripts")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScenarioLibraryDialog(
    initialTab: ScenarioLibraryTab = ScenarioLibraryTab.PLAYBOOKS,
    installedPlaybookIds: Set<String>,
    savedMacroIds: Set<String>,
    onRunPlaybook: (WorkflowPlaybook) -> Unit,
    onInstallPlaybook: (WorkflowPlaybook) -> Unit,
    onInstallAllPlaybooks: () -> Unit,
    onLoadScriptToTerminal: (CommandScriptPreset) -> Unit,
    onSaveScriptAsMacro: (CommandScriptPreset) -> Unit,
    onNotify: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val c = CommandColors
    val copyToClipboard = rememberClipboardCopier()

    val allPlaybooks = remember { ScenarioPlaybooksCatalog.allScenarios() }
    val allScripts = remember { ScenarioCommandScripts.allScripts() }

    var activeTab by remember { mutableStateOf(initialTab) }
    var selectedDomain by remember { mutableStateOf<ScenarioDomain?>(null) }
    var selectedPriority by remember { mutableStateOf<ScenarioPriority?>(null) }
    var query by remember { mutableStateOf("") }

    val q = query.trim().lowercase()
    val filteredPlaybooks = remember(allPlaybooks, selectedDomain, selectedPriority, q) {
        allPlaybooks.filter { entry ->
            (selectedDomain == null || entry.domain == selectedDomain) &&
                (selectedPriority == null || entry.priority == selectedPriority) &&
                (q.isEmpty() || "${entry.playbook.name} ${entry.playbook.description} ${entry.toolset} ${entry.domain.label}".lowercase().contains(q))
        }
    }
    val filteredScripts = remember(allScripts, selectedDomain, selectedPriority, q) {
        allScripts.filter { script ->
            (selectedDomain == null || script.domain == selectedDomain) &&
                (selectedPriority == null || script.priority == selectedPriority) &&
                (q.isEmpty() || "${script.title} ${script.description} ${script.toolset} ${script.command} ${script.domain.label}".lowercase().contains(q))
        }
    }
    val missingPlaybookCount = remember(allPlaybooks, installedPlaybookIds) {
        allPlaybooks.count { it.playbook.id !in installedPlaybookIds }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        title = {
            Text(
                "Scenario Playbook & Script Library",
                color = c.textPrimary,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("scenario_library_list")
            ) {
                item(key = "header_summary") {
                    Text(
                        "${allPlaybooks.size} chained playbooks & ${allScripts.size} command scripts across all ${ScenarioDomain.entries.size} operational domains & toolsets.",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textSecondary
                    )
                }

                item(key = "header_tabs") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = activeTab == ScenarioLibraryTab.PLAYBOOKS,
                            onClick = { activeTab = ScenarioLibraryTab.PLAYBOOKS },
                            label = { Text("Playbooks (${filteredPlaybooks.size})") },
                            modifier = Modifier.testTag("scenario_tab_playbooks")
                        )
                        FilterChip(
                            selected = activeTab == ScenarioLibraryTab.SCRIPTS,
                            onClick = { activeTab = ScenarioLibraryTab.SCRIPTS },
                            label = { Text("Scripts (${filteredScripts.size})") },
                            modifier = Modifier.testTag("scenario_tab_scripts")
                        )
                    }
                }

                item(key = "header_search") {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        label = { Text("Search scenarios, tools, or commands") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("scenario_search_input")
                    )
                }

                item(key = "header_priority_chips") {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = selectedPriority == null,
                            onClick = { selectedPriority = null },
                            label = { Text("All Priorities") },
                            modifier = Modifier.testTag("scenario_prio_all")
                        )
                        ScenarioPriority.entries.forEach { prio ->
                            FilterChip(
                                selected = selectedPriority == prio,
                                onClick = { selectedPriority = prio },
                                label = { Text(prio.label) },
                                modifier = Modifier.testTag("scenario_prio_${prio.wireValue}")
                            )
                        }
                    }
                }

                item(key = "header_domain_chips") {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = selectedDomain == null,
                            onClick = { selectedDomain = null },
                            label = { Text("All Components") },
                            modifier = Modifier.testTag("scenario_domain_all")
                        )
                        ScenarioDomain.entries.forEach { dom ->
                            FilterChip(
                                selected = selectedDomain == dom,
                                onClick = { selectedDomain = dom },
                                label = { Text(dom.label) },
                                modifier = Modifier.testTag("scenario_domain_${dom.wireValue}")
                            )
                        }
                    }
                }

                if (activeTab == ScenarioLibraryTab.PLAYBOOKS) {
                        if (filteredPlaybooks.isEmpty()) {
                            item(key = "empty_playbooks") {
                                Text("No matching scenario playbooks.", style = MaterialTheme.typography.bodySmall, color = c.textMuted)
                            }
                        }
                        items(filteredPlaybooks, key = { it.playbook.id }) { entry ->
                            val pb = entry.playbook
                            val isInstalled = pb.id in installedPlaybookIds
                            val prioColor = when (entry.priority) {
                                ScenarioPriority.CRITICAL -> c.risk
                                ScenarioPriority.HIGH -> c.warn
                                ScenarioPriority.ROUTINE -> c.safe
                            }
                            Column(
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(c.bg)
                                    .border(1.dp, if (isInstalled) c.safe.copy(alpha = 0.5f) else c.border, RoundedCornerShape(10.dp))
                                    .padding(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    pb.name,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = c.textPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                HighContrastBadge(
                                    text = entry.priority.label,
                                    backgroundColor = prioColor.copy(alpha = 0.18f),
                                    contentColor = prioColor
                                )
                            }
                            Text(
                                "${entry.domain.label} · ${entry.toolset}",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = c.accent
                            )
                            Text(pb.description, style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
                            pb.steps.forEachIndexed { idx, step ->
                                val condSuffix = if (step.condition != WorkflowCondition.ALWAYS) " [${step.condition.label}]" else ""
                                Text(
                                    "${idx + 1}. ${step.kind.label}$condSuffix: ${step.label}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                    color = c.textMuted
                                )
                            }
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Button(
                                    onClick = { onRunPlaybook(pb) },
                                    colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                                    modifier = Modifier.testTag("scenario_run_${pb.id}")
                                ) {
                                    Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.size(4.dp))
                                    Text("Run Now", fontWeight = FontWeight.Bold)
                                }
                                if (!isInstalled) {
                                    OutlinedButton(
                                        onClick = { onInstallPlaybook(pb) },
                                        border = BorderStroke(1.dp, c.safe),
                                        modifier = Modifier.testTag("scenario_save_${pb.id}")
                                    ) {
                                        Text("Save Playbook", color = c.safe)
                                    }
                                } else {
                                    HighContrastBadge("SAVED", c.safe.copy(alpha = 0.2f), c.safe)
                                }
                            }
                        }
                    }
                    } else {
                        if (filteredScripts.isEmpty()) {
                            item(key = "empty_scripts") {
                                Text("No matching command scripts.", style = MaterialTheme.typography.bodySmall, color = c.textMuted)
                            }
                        }
                        items(filteredScripts, key = { it.id }) { script ->
                            val isSaved = script.id in savedMacroIds
                            val prioColor = when (script.priority) {
                                ScenarioPriority.CRITICAL -> c.risk
                                ScenarioPriority.HIGH -> c.warn
                                ScenarioPriority.ROUTINE -> c.safe
                            }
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
                                    modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    script.title,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = c.textPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                HighContrastBadge(
                                    text = script.priority.label,
                                    backgroundColor = prioColor.copy(alpha = 0.18f),
                                    contentColor = prioColor
                                )
                            }
                            Text(
                                "${script.domain.label} · ${script.toolset} · ${script.mode}",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = c.accent
                            )
                            Text(script.description, style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
                            if (script.precondition.isNotBlank()) {
                                Text("Requires: ${script.precondition}", style = MaterialTheme.typography.labelSmall, color = c.textMuted)
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(c.surfaceElevated)
                                    .padding(8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    script.command,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                    color = c.textPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = {
                                        copyToClipboard(script.command)
                                        onNotify("Copied script '${script.title}'.")
                                    }
                                ) {
                                    Icon(Icons.Outlined.ContentCopy, contentDescription = "Copy ${script.title}", tint = c.accent, modifier = Modifier.size(16.dp))
                                }
                            }
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Button(
                                    onClick = {
                                        onLoadScriptToTerminal(script)
                                        onDismiss()
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                                    modifier = Modifier.testTag("script_stage_${script.id}")
                                ) {
                                    Icon(Icons.Outlined.Terminal, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.size(4.dp))
                                    Text("Stage in Terminal", fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = { onSaveScriptAsMacro(script) },
                                    enabled = !isSaved,
                                    border = BorderStroke(1.dp, if (isSaved) c.border else c.safe),
                                    modifier = Modifier.testTag("script_macro_${script.id}")
                                ) {
                                    Icon(Icons.Outlined.BookmarkAdd, contentDescription = null, modifier = Modifier.size(16.dp), tint = if (isSaved) c.textMuted else c.safe)
                                    Spacer(modifier = Modifier.size(4.dp))
                                    Text(if (isSaved) "In Macros" else "Save Macro", color = if (isSaved) c.textMuted else c.safe)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (activeTab == ScenarioLibraryTab.PLAYBOOKS && missingPlaybookCount > 0) {
                Button(
                    onClick = onInstallAllPlaybooks,
                    colors = ButtonDefaults.buttonColors(containerColor = c.safe, contentColor = c.bg),
                    modifier = Modifier.testTag("scenario_install_all_button")
                ) {
                    Text("Save Missing ($missingPlaybookCount)", fontWeight = FontWeight.Bold)
                }
            } else {
                TextButton(onClick = onDismiss) { Text("Done", color = c.accent) }
            }
        },
        dismissButton = {
            if (activeTab == ScenarioLibraryTab.PLAYBOOKS && missingPlaybookCount > 0) {
                TextButton(onClick = onDismiss) { Text("Close") }
            }
        }
    )
}
