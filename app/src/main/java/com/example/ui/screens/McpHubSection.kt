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
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Share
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.model.McpAuthType
import com.example.model.McpComponent
import com.example.model.McpComponentType
import com.example.model.McpInvocationResult
import com.example.model.McpToolDescriptor
import com.example.ui.components.CommandCardSurface
import com.example.ui.components.HighContrastBadge
import com.example.ui.theme.CommandColors
import java.util.UUID

/**
 * Extensible Plug-In MCP Hub.
 * Supports built-in Server Commander MCP (9 canonical tools) plus registering, discovering,
 * invoking, toggling, importing, and exporting any future MCP Server, REST Connector, Webhook,
 * Local Bridge, or Agent Tool over HTTP/HTTPS JSON-RPC 2.0.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun McpHubSection(
    components: List<McpComponent>,
    lastResult: McpInvocationResult?,
    isBusy: Boolean,
    onSaveComponent: (component: McpComponent, authSecret: String?) -> Unit,
    onDeleteComponent: (componentId: String) -> Unit,
    onToggleComponent: (componentId: String, enabled: Boolean) -> Unit,
    onDiscoverTools: (component: McpComponent) -> Unit,
    onInvokeTool: (component: McpComponent, tool: McpToolDescriptor, argsJson: String) -> Unit,
    onImportManifest: (jsonText: String) -> Unit,
    onExportManifest: () -> String,
    onLoadSecret: (componentId: String) -> String,
    onAttachCatalogToChat: (summary: String) -> Unit,
    onNotify: (String) -> Unit
) {
    val c = CommandColors
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current

    var toolQuery by remember { mutableStateOf("") }
    var editingComponent by remember { mutableStateOf<McpComponent?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    var showImportDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf<String?>(null) }
    var invokingPair by remember { mutableStateOf<Pair<McpComponent, McpToolDescriptor>?>(null) }

    val totalTools = components.sumOf { it.tools.size }
    val enabledCount = components.count { it.enabled }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Hub Header
        CommandCardSurface(accentColor = c.accent, highlightBorder = true) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Extensible MCP Framework",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = c.textPrimary
                        )
                        Text(
                            "$enabledCount/${components.size} active · $totalTools tools · HTTP/HTTPS JSON-RPC 2.0",
                            style = MaterialTheme.typography.labelSmall,
                            color = c.textSecondary
                        )
                    }
                    HighContrastBadge("PLUG-IN", c.accent, c.onAccent)
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Button(
                        onClick = { editingComponent = null; showAddDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                        modifier = Modifier.testTag("mcp_add_component_button")
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.size(4.dp))
                        Text("Add Component", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = { showImportDialog = true },
                        border = BorderStroke(1.dp, c.accent),
                        modifier = Modifier.testTag("mcp_import_manifest_button")
                    ) {
                        Icon(Icons.Outlined.FileUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.size(4.dp))
                        Text("Import JSON", color = c.accent)
                    }
                    OutlinedButton(
                        onClick = { showExportDialog = onExportManifest() },
                        border = BorderStroke(1.dp, c.border),
                        modifier = Modifier.testTag("mcp_export_manifest_button")
                    ) {
                        Icon(Icons.Outlined.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.size(4.dp))
                        Text("Export")
                    }
                    OutlinedButton(
                        onClick = {
                            val summary = buildString {
                                appendLine("Registered MCP Components ($enabledCount active / $totalTools tools):")
                                components.filter { it.enabled }.forEach { comp ->
                                    appendLine("- ${comp.name} [${comp.componentType.label}]: ${comp.tools.joinToString(", ") { it.name }}")
                                }
                            }
                            onAttachCatalogToChat(summary)
                        },
                        border = BorderStroke(1.dp, c.border),
                        modifier = Modifier.testTag("mcp_attach_chat_button")
                    ) {
                        Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.size(4.dp))
                        Text("Use in Chat")
                    }
                }

                OutlinedTextField(
                    value = toolQuery,
                    onValueChange = { toolQuery = it },
                    label = { Text("Search components or tools") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("mcp_search_input")
                )
            }
        }

        // Last Invocation Result
        lastResult?.let { res ->
            CommandCardSurface(accentColor = if (res.success) c.safe else c.risk, highlightBorder = true) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "${res.toolName} · ${res.latencyMs}ms · ${res.timestamp}",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = c.textPrimary
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            HighContrastBadge(
                                text = if (res.success) "OK" else "ERR",
                                containerColor = if (res.success) c.safe else c.risk,
                                contentColor = c.bg
                            )
                            IconButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(res.outputJson))
                                    onNotify("Copied MCP response.")
                                }
                            ) {
                                Icon(Icons.Outlined.ContentCopy, contentDescription = "Copy MCP output", tint = c.accent, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                    Text(
                        text = res.outputJson.take(2400),
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = c.textSecondary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(c.bg)
                            .border(1.dp, c.border, RoundedCornerShape(8.dp))
                            .padding(10.dp)
                    )
                }
            }
        }

        // Registered Component Cards
        val q = toolQuery.trim().lowercase()
        val filteredComponents = if (q.isEmpty()) components else components.filter { comp ->
            comp.name.lowercase().contains(q) ||
                comp.description.lowercase().contains(q) ||
                comp.componentType.label.lowercase().contains(q) ||
                comp.tools.any { it.name.lowercase().contains(q) || it.description.lowercase().contains(q) }
        }

        filteredComponents.forEach { comp ->
            CommandCardSurface(accentColor = if (comp.enabled) c.accent else c.border) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    comp.name,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = c.textPrimary
                                )
                                HighContrastBadge(comp.componentType.label.uppercase(), c.surfaceElevated, c.accent)
                            }
                            Text(
                                comp.endpointUrl.ifBlank { "Endpoint not configured yet" },
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                color = if (comp.endpointUrl.isBlank()) c.warn else c.textMuted
                            )
                        }
                        Switch(
                            checked = comp.enabled,
                            onCheckedChange = { onToggleComponent(comp.id, it) },
                            modifier = Modifier.testTag("mcp_toggle_${comp.id}")
                        )
                    }

                    if (comp.description.isNotBlank()) {
                        Text(comp.description, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                    ) {
                        HighContrastBadge("AUTH: ${comp.authType.label}", c.surfaceElevated, c.textSecondary)
                        HighContrastBadge("STATUS: ${comp.healthStatus.uppercase()}", c.surfaceElevated, if (comp.healthStatus == "healthy") c.safe else c.textSecondary)
                        if (comp.lastCheckedAt.isNotBlank()) {
                            Text("Checked ${comp.lastCheckedAt}", style = MaterialTheme.typography.labelSmall, color = c.textMuted)
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onDiscoverTools(comp) },
                            enabled = !isBusy && comp.endpointUrl.isNotBlank(),
                            border = BorderStroke(1.dp, c.accent),
                            modifier = Modifier.testTag("mcp_discover_${comp.id}")
                        ) {
                            Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.size(4.dp))
                            Text("Discover Tools", color = c.accent)
                        }
                        OutlinedButton(
                            onClick = { editingComponent = comp; showAddDialog = true },
                            border = BorderStroke(1.dp, c.border),
                            modifier = Modifier.testTag("mcp_edit_${comp.id}")
                        ) {
                            Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.size(4.dp))
                            Text("Edit")
                        }
                        if (!comp.builtIn) {
                            IconButton(
                                onClick = { onDeleteComponent(comp.id) },
                                modifier = Modifier.testTag("mcp_delete_${comp.id}")
                            ) {
                                Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete ${comp.name}", tint = c.risk)
                            }
                        }
                    }

                    if (comp.tools.isNotEmpty()) {
                        HorizontalDivider(color = c.border)
                        Text(
                            "Tools (${comp.tools.size})",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = c.textSecondary
                        )
                        val matchingTools = if (q.isEmpty()) comp.tools else comp.tools.filter {
                            it.name.lowercase().contains(q) || it.description.lowercase().contains(q) || comp.name.lowercase().contains(q)
                        }
                        matchingTools.forEach { tool ->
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
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            tool.name,
                                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace),
                                            color = c.textPrimary
                                        )
                                        HighContrastBadge(
                                            text = if (tool.isReadOnly) "READ" else "QUEUE",
                                            containerColor = if (tool.isReadOnly) c.safe.copy(alpha = 0.2f) else c.warn.copy(alpha = 0.2f),
                                            contentColor = if (tool.isReadOnly) c.safe else c.warn
                                        )
                                    }
                                    if (tool.description.isNotBlank()) {
                                        Text(tool.description, style = MaterialTheme.typography.labelSmall, color = c.textMuted)
                                    }
                                }
                                IconButton(
                                    onClick = { invokingPair = comp to tool },
                                    enabled = comp.enabled && comp.endpointUrl.isNotBlank(),
                                    modifier = Modifier.testTag("mcp_invoke_${tool.name}")
                                ) {
                                    Icon(
                                        Icons.Outlined.PlayArrow,
                                        contentDescription = "Invoke ${tool.name}",
                                        tint = if (comp.enabled && comp.endpointUrl.isNotBlank()) c.accent else c.textMuted
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        McpComponentEditorDialog(
            existing = editingComponent,
            initialSecret = editingComponent?.let { onLoadSecret(it.id) }.orEmpty(),
            onSave = { comp, secret ->
                onSaveComponent(comp, secret)
                showAddDialog = false
            },
            onDismiss = { showAddDialog = false }
        )
    }

    invokingPair?.let { (comp, tool) ->
        McpInvokeToolDialog(
            component = comp,
            tool = tool,
            onRun = { args ->
                onInvokeTool(comp, tool, args)
                invokingPair = null
            },
            onDismiss = { invokingPair = null }
        )
    }

    if (showImportDialog) {
        var jsonInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            containerColor = c.surface,
            title = { Text("Import MCP Manifest JSON", color = c.textPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Paste a registry export, single component JSON, or array of future MCP servers / REST connectors / webhooks. No secrets are imported.",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textSecondary
                    )
                    OutlinedTextField(
                        value = jsonInput,
                        onValueChange = { jsonInput = it },
                        label = { Text("Manifest JSON") },
                        placeholder = { Text("""{"name":"My Tool","endpointUrl":"https://...","componentType":"mcp_server"}""") },
                        minLines = 5,
                        maxLines = 10,
                        modifier = Modifier.fillMaxWidth().testTag("mcp_import_json_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onImportManifest(jsonInput)
                        showImportDialog = false
                    },
                    enabled = jsonInput.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                    modifier = Modifier.testTag("mcp_import_confirm_button")
                ) {
                    Text("Import", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showImportDialog = false }) { Text("Cancel") }
            }
        )
    }

    showExportDialog?.let { exported ->
        AlertDialog(
            onDismissRequest = { showExportDialog = null },
            containerColor = c.surface,
            title = { Text("Export MCP Registry JSON", color = c.textPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text("Portable manifest without any encrypted tokens or secrets.", style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                    Text(
                        exported,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = c.textPrimary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(c.bg)
                            .border(1.dp, c.border, RoundedCornerShape(8.dp))
                            .padding(8.dp)
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        clipboard.setText(AnnotatedString(exported))
                        onNotify("Copied MCP registry JSON to clipboard.")
                        showExportDialog = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent)
                ) { Text("Copy JSON", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showExportDialog = null }) { Text("Close") }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun McpComponentEditorDialog(
    existing: McpComponent?,
    initialSecret: String,
    onSave: (McpComponent, String?) -> Unit,
    onDismiss: () -> Unit
) {
    val c = CommandColors
    var name by remember { mutableStateOf(existing?.name.orEmpty()) }
    var description by remember { mutableStateOf(existing?.description.orEmpty()) }
    var endpointUrl by remember { mutableStateOf(existing?.endpointUrl.orEmpty()) }
    var type by remember { mutableStateOf(existing?.componentType ?: McpComponentType.MCP_SERVER) }
    var authType by remember { mutableStateOf(existing?.authType ?: McpAuthType.NONE) }
    var authHeader by remember { mutableStateOf(existing?.authHeaderName ?: "X-API-Key") }
    var secret by remember { mutableStateOf(initialSecret) }
    var toolNamesCsv by remember { mutableStateOf(existing?.tools?.joinToString(", ") { it.name }.orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        title = {
            Text(
                if (existing == null) "Register MCP Component" else "Edit ${existing.name}",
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
                    label = { Text("Component Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("mcp_editor_name")
                )
                OutlinedTextField(
                    value = endpointUrl,
                    onValueChange = { endpointUrl = it },
                    label = { Text("Endpoint URL (https:// or Tailscale http://)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("mcp_editor_url")
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Component Type", style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    McpComponentType.entries.forEach { t ->
                        FilterChip(
                            selected = type == t,
                            onClick = { type = t },
                            label = { Text(t.label) }
                        )
                    }
                }
                Text("Authentication", style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    McpAuthType.entries.forEach { a ->
                        FilterChip(
                            selected = authType == a,
                            onClick = { authType = a },
                            label = { Text(a.label) }
                        )
                    }
                }
                if (authType == McpAuthType.API_KEY_HEADER) {
                    OutlinedTextField(
                        value = authHeader,
                        onValueChange = { authHeader = it },
                        label = { Text("Header Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (authType != McpAuthType.NONE) {
                    OutlinedTextField(
                        value = secret,
                        onValueChange = { secret = it },
                        label = { Text("Token / API Key (Keystore encrypted)") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("mcp_editor_secret")
                    )
                }
                OutlinedTextField(
                    value = toolNamesCsv,
                    onValueChange = { toolNamesCsv = it },
                    label = { Text("Seed Tool Names (comma-separated, optional)") },
                    placeholder = { Text("search_docs, deploy_preview") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val compId = existing?.id ?: "custom_${UUID.randomUUID().toString().take(8)}"
                    val cleanName = name.trim()
                    val existingToolsByName = existing?.tools?.associateBy { it.name }.orEmpty()
                    val tools = toolNamesCsv.split(",")
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }
                        .distinct()
                        .map { tName ->
                            existingToolsByName[tName] ?: McpToolDescriptor(
                                name = tName,
                                description = "Configured tool on $cleanName",
                                sourceComponentId = compId,
                                sourceComponentName = cleanName,
                                isReadOnly = true
                            )
                        }
                    val updated = (existing ?: McpComponent(id = compId, name = cleanName, description = "", endpointUrl = "")).copy(
                        name = cleanName,
                        description = description.trim(),
                        endpointUrl = endpointUrl.trim(),
                        componentType = type,
                        authType = authType,
                        authHeaderName = authHeader.trim().ifBlank { "X-API-Key" },
                        tools = if (tools.isNotEmpty()) tools else existing?.tools.orEmpty()
                    )
                    onSave(updated, if (authType != McpAuthType.NONE) secret else null)
                },
                enabled = name.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                modifier = Modifier.testTag("mcp_editor_save")
            ) {
                Text("Save", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun McpInvokeToolDialog(
    component: McpComponent,
    tool: McpToolDescriptor,
    onRun: (argsJson: String) -> Unit,
    onDismiss: () -> Unit
) {
    val c = CommandColors
    var argsJson by remember { mutableStateOf("{}") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        title = {
            Text("Invoke ${tool.name}", color = c.textPrimary, fontWeight = FontWeight.Bold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "${component.name} · ${if (tool.isReadOnly) "Read-only" else "Request/Action (cannot approve terminal jobs)"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = c.textSecondary
                )
                if (tool.inputSchemaJson.isNotBlank() && tool.inputSchemaJson != "{}") {
                    Text(
                        "Schema: ${tool.inputSchemaJson}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = c.textMuted
                    )
                }
                OutlinedTextField(
                    value = argsJson,
                    onValueChange = { argsJson = it },
                    label = { Text("Arguments JSON") },
                    minLines = 3,
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth().testTag("mcp_invoke_args_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onRun(argsJson.ifBlank { "{}" }) },
                colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                modifier = Modifier.heightIn(min = 48.dp).testTag("mcp_invoke_run_button")
            ) {
                Text("Execute", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
