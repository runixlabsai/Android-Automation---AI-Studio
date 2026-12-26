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
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Shield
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
import androidx.compose.runtime.key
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
import com.example.domain.DiscoveredServiceEndpoint
import com.example.model.CyberSecCategory
import com.example.model.CyberSecMcpTemplates
import com.example.model.McpAuthType
import com.example.model.McpBuiltIns
import com.example.model.McpComponent
import com.example.model.McpComponentType
import com.example.model.McpInvocationResult
import com.example.model.McpToolDescriptor
import com.example.model.ServerProfile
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
    onNotify: (String) -> Unit,
    discoveredServices: List<DiscoveredServiceEndpoint> = emptyList(),
    isDiscoveringServices: Boolean = false,
    onDiscoverServices: () -> Unit = {},
    onImportDiscoveredMcp: (DiscoveredServiceEndpoint) -> Unit = {},
    onInstallSecOpsTemplates: (Set<String>?) -> Unit = {},
    onStageFixInPatcher: ((filePath: String, snippet: String, remediation: String) -> Unit)? = null,
    piiMaskEnabled: Boolean = true,
    serverProfiles: List<ServerProfile> = emptyList()
) {
    val c = CommandColors
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current

    var toolQuery by remember { mutableStateOf("") }
    var editingComponent by remember { mutableStateOf<McpComponent?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    var showImportDialog by remember { mutableStateOf(false) }
    var showSecOpsDialog by remember { mutableStateOf(false) }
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
                        onClick = onDiscoverServices,
                        enabled = !isDiscoveringServices,
                        border = BorderStroke(1.dp, c.safe),
                        modifier = Modifier.testTag("mcp_scan_services_button")
                    ) {
                        Icon(Icons.Outlined.Radar, contentDescription = null, modifier = Modifier.size(16.dp), tint = c.safe)
                        Spacer(modifier = Modifier.size(4.dp))
                        Text(if (isDiscoveringServices) "Scanning..." else "Scan Host", color = c.safe)
                    }
                    OutlinedButton(
                        onClick = { showSecOpsDialog = true },
                        border = BorderStroke(1.dp, c.warn),
                        modifier = Modifier.testTag("mcp_secops_pack_button")
                    ) {
                        Icon(Icons.Outlined.Shield, contentDescription = null, modifier = Modifier.size(16.dp), tint = c.warn)
                        Spacer(modifier = Modifier.size(4.dp))
                        Text("SecOps Pack (${CyberSecMcpTemplates.allSpecs().size})", color = c.warn)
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

        if (discoveredServices.isNotEmpty()) {
            CommandCardSurface(accentColor = c.safe, highlightBorder = true) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "Discovered Live Endpoints (${discoveredServices.size})",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = c.safe
                    )
                    discoveredServices.filter { it.suggestedUrl.startsWith("http") }.forEach { ep ->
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
                                Text(ep.suggestedUrl, style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace), color = c.textMuted)
                            }
                            OutlinedButton(onClick = { onImportDiscoveredMcp(ep) }, border = BorderStroke(1.dp, c.accent)) {
                                Text("Add MCP", color = c.accent)
                            }
                        }
                    }
                }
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
                                backgroundColor = if (res.success) c.safe else c.risk,
                                contentColor = c.bg
                            )
                            IconButton(
                                onClick = {
                                    val safeOut = if (piiMaskEnabled) com.example.domain.PiiMasker.mask(res.outputJson).maskedText else res.outputJson
                                    clipboard.setText(AnnotatedString(safeOut))
                                    onNotify(if (piiMaskEnabled) "Copied PII-masked MCP response." else "Copied MCP response.")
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
                    val findings = remember(res.outputJson) {
                        if (com.example.domain.SecurityFindingsParser.looksLikeSecurityOutput(res.outputJson)) {
                            com.example.domain.SecurityFindingsParser.parseFindings(res.outputJson)
                        } else emptyList()
                    }
                    if (findings.isNotEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(c.surfaceInset)
                                .border(1.dp, c.warn, RoundedCornerShape(8.dp))
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "SARIF / CVE Triage (${findings.size} finding(s))",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = c.warn,
                                modifier = Modifier.testTag("mcp_sarif_triage_header")
                            )
                            findings.take(8).forEach { f ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${if (f.kevFlag) "[KEV] " else ""}[${f.severity.label}] ${f.ruleOrCve}",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = if (f.severity.rank >= 3 || f.kevFlag) c.risk else c.accent
                                        )
                                        Text(
                                            text = "${f.filePath}${f.startLine?.let { ":$it" } ?: ""} · ${f.message.take(100)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = c.textPrimary
                                        )
                                    }
                                    if (f.remediation.isNotBlank() && onStageFixInPatcher != null) {
                                        OutlinedButton(
                                            onClick = {
                                                onStageFixInPatcher(
                                                    f.filePath,
                                                    f.snippet.ifBlank { f.ruleOrCve },
                                                    f.remediation
                                                )
                                            },
                                            border = BorderStroke(1.dp, c.accent),
                                            modifier = Modifier.testTag("mcp_stage_fix_${f.id}")
                                        ) {
                                            Text("Stage Fix", color = c.accent, style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                }
                            }
                        }
                    }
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
            key(comp.id) {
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
                        if (comp.boundProfileId.isNotBlank()) {
                            val bindLabel = if (comp.boundProfileId == McpBuiltIns.PROFILE_BIND_ACTIVE) {
                                "HOST: ACTIVE"
                            } else {
                                "HOST: ${serverProfiles.firstOrNull { it.id == comp.boundProfileId }?.label ?: comp.boundProfileId.take(10)}"
                            }
                            HighContrastBadge(bindLabel.uppercase(), c.accentSoft, c.accent)
                        }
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
                            key(tool.name) {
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
                                            backgroundColor = if (tool.isReadOnly) c.safe.copy(alpha = 0.2f) else c.warn.copy(alpha = 0.2f),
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
        }
    }

    if (showAddDialog) {
        McpComponentEditorDialog(
            existing = editingComponent,
            initialSecret = editingComponent?.let { onLoadSecret(it.id) }.orEmpty(),
            serverProfiles = serverProfiles,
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

    if (showSecOpsDialog) {
        SecOpsToolkitDialog(
            installedIds = components.map { it.id }.toSet(),
            onInstallSelected = { ids ->
                onInstallSecOpsTemplates(ids)
                if (ids == null) showSecOpsDialog = false
            },
            onDismiss = { showSecOpsDialog = false }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SecOpsToolkitDialog(
    installedIds: Set<String>,
    onInstallSelected: (Set<String>?) -> Unit,
    onDismiss: () -> Unit
) {
    val c = CommandColors
    val specs = remember { CyberSecMcpTemplates.allSpecs() }
    var selectedCategory by remember { mutableStateOf<CyberSecCategory?>(null) }
    val visibleSpecs = if (selectedCategory == null) specs else specs.filter { it.category == selectedCategory }
    val missingCount = specs.count { it.component.id !in installedIds }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        title = {
            Text(
                "Defensive SecOps MCP Toolkit",
                color = c.textPrimary,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                Text(
                    "Authorized Blue-Team, AppSec, and Cloud posture connectors. Read-only scans run directly; containment & ACL changes require approval.",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textSecondary
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = selectedCategory == null,
                        onClick = { selectedCategory = null },
                        label = { Text("All (${specs.size})") },
                        modifier = Modifier.testTag("secops_cat_all")
                    )
                    CyberSecCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            label = { Text(cat.label) },
                            modifier = Modifier.testTag("secops_cat_${cat.wireValue}")
                        )
                    }
                }
                visibleSpecs.forEach { spec ->
                    val comp = spec.component
                    val isInstalled = comp.id in installedIds
                    val readCount = comp.tools.count { it.isReadOnly }
                    val gatedCount = comp.tools.count { !it.isReadOnly }
                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(c.bg)
                            .border(1.dp, if (isInstalled) c.safe.copy(alpha = 0.5f) else c.border, RoundedCornerShape(8.dp))
                            .padding(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                comp.name,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = c.textPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            HighContrastBadge(
                                text = if (isInstalled) "ADDED" else comp.componentType.label.uppercase(),
                                backgroundColor = if (isInstalled) c.safe.copy(alpha = 0.2f) else c.surfaceElevated,
                                contentColor = if (isInstalled) c.safe else c.accent
                            )
                        }
                        Text(comp.description, style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
                        Text(
                            "${spec.category.label} · $readCount READ / $gatedCount QUEUE · ${spec.setupHint}",
                            style = MaterialTheme.typography.labelSmall,
                            color = c.textMuted
                        )
                        if (!isInstalled) {
                            OutlinedButton(
                                onClick = { onInstallSelected(setOf(comp.id)) },
                                border = BorderStroke(1.dp, c.accent),
                                modifier = Modifier.testTag("secops_install_${comp.id}")
                            ) {
                                Text("Install Preset", color = c.accent)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onInstallSelected(null) },
                enabled = missingCount > 0,
                colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                modifier = Modifier.testTag("secops_install_all_button")
            ) {
                Text(
                    if (missingCount > 0) "Install Missing ($missingCount)" else "All 12 Installed",
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun McpComponentEditorDialog(
    existing: McpComponent?,
    initialSecret: String,
    serverProfiles: List<ServerProfile> = emptyList(),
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
    var boundProfileId by remember { mutableStateOf(existing?.boundProfileId.orEmpty()) }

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
                Text("Host Profile Binding", style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    FilterChip(
                        selected = boundProfileId.isBlank(),
                        onClick = { boundProfileId = "" },
                        label = { Text("Standalone") }
                    )
                    FilterChip(
                        selected = boundProfileId == McpBuiltIns.PROFILE_BIND_ACTIVE,
                        onClick = { boundProfileId = McpBuiltIns.PROFILE_BIND_ACTIVE },
                        label = { Text("Active Profile") },
                        modifier = Modifier.testTag("mcp_bind_active_profile")
                    )
                    serverProfiles.forEach { profile ->
                        FilterChip(
                            selected = boundProfileId == profile.id,
                            onClick = { boundProfileId = profile.id },
                            label = { Text(profile.label) }
                        )
                    }
                }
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
                        tools = if (tools.isNotEmpty()) tools else existing?.tools.orEmpty(),
                        boundProfileId = boundProfileId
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

private data class SchemaFieldSpec(
    val name: String,
    val type: String,
    val required: Boolean,
    val defaultValue: String,
    val enumValues: List<String> = emptyList()
)

private fun parseSchemaFields(schemaJson: String): List<SchemaFieldSpec> = runCatching {
    val obj = org.json.JSONObject(schemaJson.ifBlank { "{}" })
    val props = obj.optJSONObject("properties") ?: return emptyList()
    val reqSet = mutableSetOf<String>()
    val reqArr = obj.optJSONArray("required")
    if (reqArr != null) {
        for (i in 0 until reqArr.length()) reqSet.add(reqArr.optString(i))
    }
    val out = mutableListOf<SchemaFieldSpec>()
    val keys = props.keys()
    while (keys.hasNext()) {
        val k = keys.next()
        val p = props.optJSONObject(k) ?: continue
        val type = p.optString("type", "string")
        val def = if (p.has("default")) p.opt("default")?.toString().orEmpty() else ""
        val enums = buildList {
            val eArr = p.optJSONArray("enum")
            if (eArr != null) {
                for (i in 0 until eArr.length()) add(eArr.optString(i))
            }
        }
        out.add(SchemaFieldSpec(k, type, k in reqSet, def, enums))
    }
    out
}.getOrDefault(emptyList())

private fun buildJsonFromSchemaValues(
    fields: List<SchemaFieldSpec>,
    stringValues: Map<String, String>,
    boolValues: Map<String, Boolean>
): String {
    val obj = org.json.JSONObject()
    fields.forEach { f ->
        when (f.type.lowercase()) {
            "boolean" -> obj.put(f.name, boolValues[f.name] ?: f.defaultValue.toBooleanStrictOrNull() ?: false)
            "integer" -> {
                val raw = stringValues[f.name].orEmpty().trim()
                if (raw.isNotEmpty()) raw.toLongOrNull()?.let { obj.put(f.name, it) }
            }
            "number" -> {
                val raw = stringValues[f.name].orEmpty().trim()
                if (raw.isNotEmpty()) raw.toDoubleOrNull()?.let { obj.put(f.name, it) }
            }
            "array" -> {
                val raw = stringValues[f.name].orEmpty().trim()
                if (raw.startsWith("[")) runCatching { org.json.JSONArray(raw) }.getOrNull()?.let { obj.put(f.name, it) }
            }
            "object" -> {
                val raw = stringValues[f.name].orEmpty().trim()
                if (raw.startsWith("{")) runCatching { org.json.JSONObject(raw) }.getOrNull()?.let { obj.put(f.name, it) }
            }
            else -> {
                val raw = stringValues[f.name].orEmpty()
                if (raw.isNotEmpty() || f.required) obj.put(f.name, raw)
            }
        }
    }
    return obj.toString(2)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun McpInvokeToolDialog(
    component: McpComponent,
    tool: McpToolDescriptor,
    onRun: (argsJson: String) -> Unit,
    onDismiss: () -> Unit
) {
    val c = CommandColors
    val schemaFields = remember(tool.inputSchemaJson) { parseSchemaFields(tool.inputSchemaJson) }
    var useFormMode by remember(schemaFields) { mutableStateOf(schemaFields.isNotEmpty()) }
    var stringValues by remember(tool.inputSchemaJson) {
        mutableStateOf(
            schemaFields.associate { it.name to it.defaultValue }
        )
    }
    var boolValues by remember(tool.inputSchemaJson) {
        mutableStateOf(
            schemaFields.filter { it.type.equals("boolean", ignoreCase = true) }
                .associate { it.name to (it.defaultValue.toBooleanStrictOrNull() ?: false) }
        )
    }
    var argsJson by remember(tool.inputSchemaJson) {
        mutableStateOf(
            if (schemaFields.isNotEmpty()) buildJsonFromSchemaValues(schemaFields, stringValues, boolValues) else "{}"
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        title = {
            Text("Invoke ${tool.name}", color = c.textPrimary, fontWeight = FontWeight.Bold)
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                Text(
                    "${component.name} · ${if (tool.isReadOnly) "Read-only" else "Request/Action (cannot approve terminal jobs)"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = c.textSecondary
                )
                if (schemaFields.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = useFormMode,
                            onClick = { useFormMode = true },
                            label = { Text("Schema Form (${schemaFields.size})") },
                            modifier = Modifier.testTag("mcp_invoke_mode_form")
                        )
                        FilterChip(
                            selected = !useFormMode,
                            onClick = { useFormMode = false },
                            label = { Text("Raw JSON") },
                            modifier = Modifier.testTag("mcp_invoke_mode_raw")
                        )
                    }
                }
                if (useFormMode && schemaFields.isNotEmpty()) {
                    schemaFields.forEach { field ->
                        if (field.type.equals("boolean", ignoreCase = true)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${field.name}${if (field.required) " *" else ""}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = c.textPrimary
                                )
                                Switch(
                                    checked = boolValues[field.name] ?: false,
                                    onCheckedChange = { checked ->
                                        val nextBools = boolValues + (field.name to checked)
                                        boolValues = nextBools
                                        argsJson = buildJsonFromSchemaValues(schemaFields, stringValues, nextBools)
                                    },
                                    modifier = Modifier.testTag("mcp_schema_bool_${field.name}")
                                )
                            }
                        } else if (field.enumValues.isNotEmpty()) {
                            Text(
                                text = "${field.name}${if (field.required) " *" else ""}",
                                style = MaterialTheme.typography.labelSmall,
                                color = c.textSecondary
                            )
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                field.enumValues.forEach { opt ->
                                    FilterChip(
                                        selected = stringValues[field.name] == opt,
                                        onClick = {
                                            val nextStrings = stringValues + (field.name to opt)
                                            stringValues = nextStrings
                                            argsJson = buildJsonFromSchemaValues(schemaFields, nextStrings, boolValues)
                                        },
                                        label = { Text(opt) }
                                    )
                                }
                            }
                        } else {
                            OutlinedTextField(
                                value = stringValues[field.name].orEmpty(),
                                onValueChange = { nextVal ->
                                    val nextStrings = stringValues + (field.name to nextVal)
                                    stringValues = nextStrings
                                    argsJson = buildJsonFromSchemaValues(schemaFields, nextStrings, boolValues)
                                },
                                label = {
                                    Text("${field.name} (${field.type})${if (field.required) " *" else ""}")
                                },
                                singleLine = field.type != "array" && field.type != "object",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("mcp_schema_field_${field.name}")
                            )
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = argsJson,
                        onValueChange = { argsJson = it },
                        label = { Text("Arguments JSON") },
                        minLines = 3,
                        maxLines = 8,
                        modifier = Modifier.fillMaxWidth().testTag("mcp_invoke_args_input")
                    )
                }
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
