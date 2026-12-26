package com.example.ui.screens

import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material.icons.outlined.RestartAlt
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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.DiscoveredServiceEndpoint
import com.example.model.DevSystemCategory
import com.example.model.DevSystemPreset
import com.example.ui.components.CommandCardSurface
import com.example.ui.components.HighContrastBadge
import com.example.ui.theme.CommandColors
import java.util.UUID

/**
 * Unified Dev & IDE Systems Hub for running CLI coding agents (Codex, Claude Code, Gemini CLI,
 * Aider, OpenCode), Web-based IDEs (Vercel v0, VS Code Web / code-server, Codespaces, StackBlitz,
 * Replit), Remote/Desktop IDEs (Zed, VS Code Remote SSH, JetBrains Gateway, noVNC), and Cloud
 * Deploy CLIs (Vercel, Wrangler, Docker Compose, Fly.io).
 *
 * Every CLI command routes safely through the Governance Terminal approval gate.
 * Every Web/Desktop IDE launches via zero-permission ACTION_VIEW intents with copy fallback.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DevWorkspaceSection(
    systems: List<DevSystemPreset>,
    onSaveSystem: (DevSystemPreset) -> Unit,
    onDeleteSystem: (String) -> Unit,
    onResetDefaults: () -> Unit,
    onQueueCliCommand: (command: String) -> Unit,
    onExposeAsMcp: (DevSystemPreset) -> Unit,
    onNotify: (String) -> Unit,
    discoveredServices: List<DiscoveredServiceEndpoint> = emptyList(),
    isDiscoveringServices: Boolean = false,
    onDiscoverServices: () -> Unit = {},
    onImportDiscoveredEndpoint: (DiscoveredServiceEndpoint) -> Unit = {}
) {
    val c = CommandColors
    val context = LocalContext.current
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current

    var selectedCategory by remember { mutableStateOf<DevSystemCategory?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var promptOrHost by remember { mutableStateOf("") }
    var editingSystem by remember { mutableStateOf<DevSystemPreset?>(null) }
    var showEditor by remember { mutableStateOf(false) }

    val openUriSafely: (String, String) -> Unit = { rawUri, label ->
        val trimmed = rawUri.trim()
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(trimmed)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.onFailure {
            clipboard.setText(AnnotatedString(trimmed))
            onNotify("No app handles '$label' on this device. Copied URI/URL to clipboard.")
        }
    }

    val filtered = systems.filter { s ->
        val catOk = selectedCategory == null || s.category == selectedCategory
        val q = searchQuery.trim().lowercase()
        val qOk = q.isEmpty() || "${s.name} ${s.vendor} ${s.description} ${s.tags.joinToString(" ")}".lowercase().contains(q)
        catOk && qOk
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        CommandCardSurface(accentColor = c.accent, highlightBorder = true) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "CLI, Web & Remote IDE Hub",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = c.textPrimary
                        )
                        Text(
                            "Codex · Claude Code · Zed · Vercel · code-server · noVNC",
                            style = MaterialTheme.typography.labelSmall,
                            color = c.textSecondary
                        )
                    }
                    HighContrastBadge("${systems.size}", c.accent, c.onAccent)
                }

                OutlinedTextField(
                    value = promptOrHost,
                    onValueChange = { promptOrHost = it },
                    label = { Text("Task prompt, deploy args, or SSH host") },
                    placeholder = { Text("e.g. fix failing test  or  user@100.x.y.z  or  --prod") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("dev_prompt_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = selectedCategory == null,
                        onClick = { selectedCategory = null },
                        label = { Text("All (${systems.size})") },
                        modifier = Modifier.testTag("dev_cat_all")
                    )
                    DevSystemCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            label = { Text(cat.label) },
                            modifier = Modifier.testTag("dev_cat_${cat.wireValue}")
                        )
                    }
                }

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    label = { Text("Filter systems") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("dev_search_input")
                )

                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(
                        onClick = { editingSystem = null; showEditor = true },
                        colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                        modifier = Modifier.testTag("dev_add_system_button")
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.size(4.dp))
                        Text("Add System", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = onDiscoverServices,
                        enabled = !isDiscoveringServices,
                        border = BorderStroke(1.dp, c.safe),
                        modifier = Modifier.testTag("dev_scan_network_button")
                    ) {
                        Icon(Icons.Outlined.Radar, contentDescription = null, modifier = Modifier.size(16.dp), tint = c.safe)
                        Spacer(modifier = Modifier.size(4.dp))
                        Text(if (isDiscoveringServices) "Scanning..." else "Scan Tailnet / LAN", color = c.safe)
                    }
                    OutlinedButton(
                        onClick = onResetDefaults,
                        border = BorderStroke(1.dp, c.border),
                        modifier = Modifier.testTag("dev_reset_defaults_button")
                    ) {
                        Icon(Icons.Outlined.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.size(4.dp))
                        Text("Reset Defaults")
                    }
                }
            }
        }

        if (discoveredServices.isNotEmpty()) {
            CommandCardSurface(accentColor = c.safe, highlightBorder = true) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Discovered Services (${discoveredServices.size})",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = c.safe
                    )
                    discoveredServices.forEach { ep ->
                        key("${ep.host}:${ep.port}:${ep.serviceName}") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(c.bg)
                                .border(1.dp, c.border, RoundedCornerShape(8.dp))
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(ep.serviceName, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold), color = c.textPrimary)
                                Text("${ep.kind.label} · ${ep.suggestedUrl} (${ep.source})", style = MaterialTheme.typography.labelSmall, color = c.textMuted)
                            }
                            OutlinedButton(onClick = { onImportDiscoveredEndpoint(ep) }, border = BorderStroke(1.dp, c.accent)) {
                                Text("Add IDE", color = c.accent)
                            }
                        }
                        }
                    }
                }
            }
        }

        filtered.forEach { sys ->
            key(sys.id) {
            val resolvedCmd = if (sys.commandTemplate.isNotBlank()) {
                val sub = promptOrHost.trim().ifBlank {
                    when (sys.category) {
                        DevSystemCategory.REMOTE_DESKTOP_IDE -> "user@tailnet-host"
                        DevSystemCategory.DEPLOY_CLOUD -> "status"
                        DevSystemCategory.SEC_AUDIT -> "."
                        else -> "review repository status"
                    }
                }
                sys.commandTemplate.replace("{prompt}", sub)
            } else ""

            CommandCardSurface(accentColor = c.border) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                sys.name,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = c.textPrimary
                            )
                            Text(
                                "${sys.vendor} · ${sys.category.label}",
                                style = MaterialTheme.typography.labelSmall,
                                color = c.accent
                            )
                        }
                        Row {
                            IconButton(
                                onClick = { editingSystem = sys; showEditor = true },
                                modifier = Modifier.testTag("dev_edit_${sys.id}")
                            ) {
                                Icon(Icons.Outlined.Edit, contentDescription = "Edit ${sys.name}", tint = c.textSecondary, modifier = Modifier.size(18.dp))
                            }
                            if (!sys.builtIn) {
                                IconButton(
                                    onClick = { onDeleteSystem(sys.id) },
                                    modifier = Modifier.testTag("dev_delete_${sys.id}")
                                ) {
                                    Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete ${sys.name}", tint = c.risk, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }

                    if (sys.description.isNotBlank()) {
                        Text(sys.description, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                    }

                    if (resolvedCmd.isNotBlank()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(c.bg)
                                .border(1.dp, c.border, RoundedCornerShape(8.dp))
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                resolvedCmd,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                color = c.textPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(resolvedCmd))
                                    onNotify("Copied command.")
                                }
                            ) {
                                Icon(Icons.Outlined.ContentCopy, contentDescription = "Copy command", tint = c.accent, modifier = Modifier.size(16.dp))
                            }
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (resolvedCmd.isNotBlank()) {
                            Button(
                                onClick = { onQueueCliCommand(resolvedCmd) },
                                colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                                modifier = Modifier.testTag("dev_queue_${sys.id}")
                            ) {
                                Icon(Icons.Outlined.Terminal, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.size(4.dp))
                                Text("Queue in Terminal", fontWeight = FontWeight.Bold)
                            }
                        }
                        if (sys.healthCheckCmd.isNotBlank()) {
                            OutlinedButton(
                                onClick = { onQueueCliCommand(sys.healthCheckCmd) },
                                border = BorderStroke(1.dp, c.border)
                            ) {
                                Text("Check CLI")
                            }
                        }
                        if (sys.launchUrl.isNotBlank()) {
                            OutlinedButton(
                                onClick = { openUriSafely(sys.launchUrl, sys.name) },
                                border = BorderStroke(1.dp, c.accent),
                                modifier = Modifier.testTag("dev_open_${sys.id}")
                            ) {
                                Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.size(4.dp))
                                Text("Open Web", color = c.accent)
                            }
                        }
                        if (sys.uriScheme.isNotBlank()) {
                            OutlinedButton(
                                onClick = {
                                    val host = promptOrHost.trim().ifBlank { "127.0.0.1" }
                                    openUriSafely("${sys.uriScheme}$host", sys.name)
                                },
                                border = BorderStroke(1.dp, c.border)
                            ) {
                                Text("Launch URI")
                            }
                        }
                        OutlinedButton(
                            onClick = { onExposeAsMcp(sys) },
                            border = BorderStroke(1.dp, c.border),
                            modifier = Modifier.testTag("dev_mcp_${sys.id}")
                        ) {
                            Icon(Icons.Outlined.Hub, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.size(4.dp))
                            Text("Expose as MCP")
                        }
                    }
                }
            }
            }
        }
    }

    if (showEditor) {
        DevSystemEditorDialog(
            existing = editingSystem,
            onSave = {
                onSaveSystem(it)
                showEditor = false
            },
            onDismiss = { showEditor = false }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DevSystemEditorDialog(
    existing: DevSystemPreset?,
    onSave: (DevSystemPreset) -> Unit,
    onDismiss: () -> Unit
) {
    val c = CommandColors
    var name by remember { mutableStateOf(existing?.name.orEmpty()) }
    var vendor by remember { mutableStateOf(existing?.vendor.orEmpty()) }
    var category by remember { mutableStateOf(existing?.category ?: DevSystemCategory.CLI_AGENT) }
    var description by remember { mutableStateOf(existing?.description.orEmpty()) }
    var launchUrl by remember { mutableStateOf(existing?.launchUrl.orEmpty()) }
    var commandTemplate by remember { mutableStateOf(existing?.commandTemplate.orEmpty()) }
    var uriScheme by remember { mutableStateOf(existing?.uriScheme.orEmpty()) }
    var healthCheckCmd by remember { mutableStateOf(existing?.healthCheckCmd.orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        title = {
            Text(
                if (existing == null) "Add Dev / IDE System" else "Edit ${existing.name}",
                color = c.textPrimary,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("System Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("dev_editor_name")
                )
                OutlinedTextField(
                    value = vendor,
                    onValueChange = { vendor = it },
                    label = { Text("Vendor / Host") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    DevSystemCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat.label) }
                        )
                    }
                }
                OutlinedTextField(
                    value = launchUrl,
                    onValueChange = { launchUrl = it },
                    label = { Text("Web IDE / Dashboard URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("dev_editor_url")
                )
                OutlinedTextField(
                    value = commandTemplate,
                    onValueChange = { commandTemplate = it },
                    label = { Text("CLI Template (use {prompt})") },
                    placeholder = { Text("codex \"{prompt}\"") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = uriScheme,
                    onValueChange = { uriScheme = it },
                    label = { Text("Remote URI Scheme (optional)") },
                    placeholder = { Text("zed:// or vscode://") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = healthCheckCmd,
                    onValueChange = { healthCheckCmd = it },
                    label = { Text("Version Check Command (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Notes / Description") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val saved = (existing ?: DevSystemPreset(
                        id = "dev_${UUID.randomUUID().toString().take(8)}",
                        name = name.trim(),
                        vendor = vendor.trim().ifBlank { "Custom" },
                        category = category,
                        description = ""
                    )).copy(
                        name = name.trim(),
                        vendor = vendor.trim().ifBlank { "Custom" },
                        category = category,
                        description = description.trim(),
                        launchUrl = launchUrl.trim(),
                        commandTemplate = commandTemplate.trim(),
                        uriScheme = uriScheme.trim(),
                        healthCheckCmd = healthCheckCmd.trim()
                    )
                    onSave(saved)
                },
                enabled = name.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                modifier = Modifier.testTag("dev_editor_save")
            ) { Text("Save", fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
