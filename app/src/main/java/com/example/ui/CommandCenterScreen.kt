package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.automirrored.outlined.Login
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.MonitorHeart
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.signOutUser
import com.example.model.CommandTab
import com.example.model.SecurityClearance
import com.example.model.VaultSubTab
import com.example.ui.components.CommandCardSurface
import com.example.ui.components.CommandHeroSummaryCard
import com.example.ui.components.ExpandableCommandCard
import com.example.ui.components.ProjectStatusSection
import com.example.ui.components.QuickCapabilityGrid
import com.example.ui.components.VariationQuickStrip
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Usb
import androidx.compose.material.icons.outlined.Wifi
import com.example.domain.IncidentBundleHelper
import com.example.domain.PiiMasker
import com.example.model.AllowlistedCommand
import com.example.model.WorkflowPlaybook
import com.example.model.WorkflowStepKind
import com.example.ui.screens.AbacProfileDialog
import com.example.ui.screens.ActionsAndDiagnosticsSection
import com.example.ui.screens.AgentStudioSection
import com.example.ui.screens.AiProvidersDialog
import com.example.ui.screens.BatchExtractionSection
import com.example.ui.screens.CommandPaletteDialog
import com.example.ui.screens.ConnectionsAndBackupSection
import com.example.ui.screens.DevWorkspaceSection
import com.example.ui.screens.FilesAndPatcherSection
import com.example.ui.screens.JobsAndApprovalSection
import com.example.ui.screens.KnowledgeGraphSection
import com.example.ui.screens.McpHubSection
import com.example.ui.screens.ServerSettingsDialog
import com.example.ui.screens.UnifiedChatSection
import com.example.ui.screens.VariationPickerDialog
import com.example.ui.screens.VaultNotesSection
import com.example.ui.screens.WorkflowsAndPlaybooksDialog
import com.example.ui.screens.ZlibInspectorDialog
import com.example.ui.theme.CommandColors

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CommandCenterScreen(
    viewModel: CommandCenterViewModel,
    omniViewModel: OmniChatViewModel?,
    signedInUserLabel: String,
    onRequestSignIn: () -> Unit = {}
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val omniState = omniViewModel?.uiState?.collectAsStateWithLifecycle()?.value
    val piiMaskEnabled = omniState?.piiMaskEnabled ?: true
    val c = CommandColors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var showInspector by remember { mutableStateOf(false) }
    var showCommandPalette by remember { mutableStateOf(false) }
    var showProvidersDialog by remember { mutableStateOf(false) }
    var showAbacDialog by remember { mutableStateOf(false) }
    var showPlaybooksDialog by remember { mutableStateOf(false) }
    var localVaultSubTab by remember { mutableStateOf(VaultSubTab.MCP) }
    var pendingZlibExportLabel by remember { mutableStateOf("archive") }
    var pendingZlibExportPayload by remember { mutableStateOf("") }

    val activeVaultSubTab = omniState?.activeSubTab ?: localVaultSubTab
    val selectVaultSubTab: (VaultSubTab) -> Unit = { sub ->
        localVaultSubTab = sub
        omniViewModel?.selectSubTab(sub)
    }

    val runPlaybook: (WorkflowPlaybook) -> Unit = { playbook ->
        viewModel.appendPlaybookLog("Started playbook: ${playbook.name} (${playbook.steps.size} steps)")
        playbook.steps.forEach { step ->
            when (step.kind) {
                WorkflowStepKind.DIAGNOSTIC -> {
                    val cmd = AllowlistedCommand.entries.firstOrNull { it.wireName.equals(step.parameter, ignoreCase = true) }
                        ?: AllowlistedCommand.GIT_STATUS
                    viewModel.runDiagnosticCommand(cmd)
                    viewModel.appendPlaybookLog("• Diagnostic queued: ${cmd.wireName}")
                }
                WorkflowStepKind.PII_SCRUB -> {
                    val src = state.lastDiagnostic?.stdout ?: state.workspaceContent
                    val res = PiiMasker.mask(src)
                    viewModel.appendPlaybookLog("• PII scrub complete (${res.redactionCount} redaction(s))")
                }
                WorkflowStepKind.AI_ANALYZE -> {
                    if (omniViewModel != null) {
                        val diag = state.lastDiagnostic?.stdout?.take(1200).orEmpty()
                        val prompt = buildString {
                            append(step.parameter.ifBlank { "Summarize key risks and next safe remediation steps." })
                            if (diag.isNotBlank()) append("\n\nLatest diagnostic output:\n```\n$diag\n```")
                        }
                        omniViewModel.sendChatMessage(prompt)
                        viewModel.appendPlaybookLog("• Dispatched AI analysis to ${omniState?.activeProvider?.displayName ?: "Gemini"}")
                    } else {
                        viewModel.appendPlaybookLog("• AI analysis skipped (sign in to unlock OmniChat AI)")
                    }
                }
                WorkflowStepKind.EXTRACT_GRAPH -> {
                    val src = state.lastDiagnostic?.stdout ?: state.workspaceContent
                    if (omniViewModel != null && src.isNotBlank()) {
                        omniViewModel.loadTextIntoExtractor(playbook.name, src)
                        viewModel.appendPlaybookLog("• Loaded ${src.length} chars into Batch Extractor")
                    } else {
                        viewModel.appendPlaybookLog("• Extract skipped (no signed-in vault or source text)")
                    }
                }
                WorkflowStepKind.QUEUE_APPROVAL -> {
                    val cmd = step.parameter.ifBlank { "git status --short --branch" }
                    viewModel.queueSuggestedCommand(cmd)
                    viewModel.appendPlaybookLog("• Queued command for Governance approval: $cmd")
                }
                WorkflowStepKind.MCP_TOOL -> {
                    val comp = state.mcpComponents.firstOrNull { it.enabled && it.tools.any { t -> t.name == step.parameter } }
                        ?: state.mcpComponents.firstOrNull { it.enabled }
                    val tool = comp?.tools?.firstOrNull { it.name == step.parameter }
                    if (comp != null && tool != null) {
                        viewModel.invokeMcpTool(comp, tool, "{}")
                        viewModel.appendPlaybookLog("• Invoked MCP tool ${comp.name}/${tool.name}")
                    } else {
                        viewModel.appendPlaybookLog("• MCP tool '${step.parameter}' not found on enabled components")
                    }
                }
            }
        }
        viewModel.showBanner("Executed playbook '${playbook.name}'.")
    }

    val shareIncidentBundle: () -> Unit = {
        val diffText = state.diffLines.joinToString("\n") { "${it.kind.name}: ${it.text}" }
        val latestAi = omniState?.chatMessages?.lastOrNull { it.role == "model" }?.content.orEmpty()
        val md = IncidentBundleHelper.buildSanitizedIncidentMarkdown(
            hostLabel = if (state.isLiveConnected) state.serverConfig.host else "Local/Preview",
            diagnostic = state.lastDiagnostic,
            auditEntries = state.auditEntries,
            diffSummary = diffText,
            latestAiSummary = latestAi,
            applyPiiMask = piiMaskEnabled
        )
        IncidentBundleHelper.shareTextFile(context, "incident-bundle.md", md, "text/markdown")
            .onSuccess { viewModel.showBanner("Opened share sheet for sanitized incident bundle.") }
            .onFailure { viewModel.showBanner("Share failed: ${it.message}") }
    }

    BackHandler(enabled = state.activeTab != CommandTab.STATUS) {
        viewModel.selectTab(CommandTab.STATUS)
    }

    val statusJsonPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { viewModel.loadStatusJsonFromUri(it) }
    }
    val localTextPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { viewModel.loadLocalWorkspaceText(it) }
    }
    val openZlibPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { viewModel.inspectZlibFromUri(it) }
    }
    val extractDocPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && omniViewModel != null) {
            viewModel.loadTextFromUriIntoCallback(uri) { name, content ->
                omniViewModel.loadTextIntoExtractor(name, content)
            }
        }
    }
    val exportFileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        uri?.let { viewModel.savePatchedFileToUri(it) }
    }
    val exportZlibLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        uri?.let {
            viewModel.exportCompressedTextToUri(
                uri = it,
                label = pendingZlibExportLabel,
                rawText = pendingZlibExportPayload,
                applyPiiMask = piiMaskEnabled
            )
        }
    }

    val triggerZlibExport: (String, String, String) -> Unit = { fileName, label, payload ->
        pendingZlibExportLabel = label
        pendingZlibExportPayload = payload
        exportZlibLauncher.launch(fileName)
    }

    val buildLogsPayload: () -> String = {
        buildString {
            appendLine("# Governance Terminal Export")
            appendLine("Audit Entries: ${state.auditEntries.size}")
            state.auditEntries.forEach { appendLine("${it.time} | ${it.event} | ${it.summary}") }
            if (state.serverLogs.isNotEmpty()) {
                appendLine("\n# Server Logs")
                state.serverLogs.forEach { appendLine("${it.time} | ${it.message}") }
            }
            if (state.sessionEvents.isNotEmpty()) {
                appendLine("\n# App Session Activity")
                state.sessionEvents.forEach { appendLine("${it.time} | ${it.name}") }
            }
        }
    }

    val pendingCount = if (state.isLiveConnected) {
        state.pendingJobs.size
    } else {
        state.localPreviewJobs.count { it.status == "pending_approval" }
    }

    val cards = remember(
        state.activeTab, state.filterQuery, state.previewLoadedAt,
        state.connectionState, state.localTailscaleIp, state.statusSnapshot,
        state.pendingJobs, state.localPreviewJobs, state.auditEntries, state.sessionEvents
    ) { viewModel.cardsForTab(state) }

    val paletteActions = remember(
        omniState?.notes, omniState?.agents, omniState?.graphNodes,
        omniState?.piiMaskEnabled, state.workspaceContent, omniViewModel != null
    ) {
        CommandPaletteHelper.buildActions(
            viewModel = viewModel,
            omniViewModel = omniViewModel,
            omniState = omniState,
            onOpenProviders = { showProvidersDialog = true },
            onOpenAbac = { showAbacDialog = true },
            onOpenZlibInspector = { openZlibPicker.launch(arrayOf("*/*")) },
            onExportLogsZlib = { triggerZlibExport("governance-logs.zlib", "logs", buildLogsPayload()) },
            onOpenPlaybooks = { showPlaybooksDialog = true },
            onSelectVaultSubTab = selectVaultSubTab,
            onRequestSignIn = onRequestSignIn
        )
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(c.bg)
            .onPreviewKeyEvent { event ->
                CommandPaletteHelper.handleShortcut(
                    event = event,
                    viewModel = viewModel,
                    omniViewModel = omniViewModel,
                    onOpenPalette = { showCommandPalette = true },
                    onExportLogsZlib = { triggerZlibExport("governance-logs.zlib", "logs", buildLogsPayload()) }
                )
            }
    ) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = c.bg,
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                Column(modifier = Modifier.background(c.bg)) {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = c.bg,
                            titleContentColor = c.textPrimary
                        ),
                        title = {
                            Column {
                                Text(
                                    text = stringResource(R.string.app_name),
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = c.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (state.isLiveConnected) {
                                        val pollSuffix = if (state.pollIntervalSeconds > 0) " · Poll ${state.pollIntervalSeconds}s" else ""
                                        "Live · ${state.serverConfig.host}$pollSuffix"
                                    } else {
                                        "$signedInUserLabel · ${state.visualVariation.displayName}"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (state.isLiveConnected) c.safe else c.accent,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        },
                        actions = {
                            IconButton(onClick = { showCommandPalette = true }, modifier = Modifier.testTag("open_command_palette_button")) {
                                Icon(Icons.Outlined.Search, contentDescription = stringResource(R.string.cd_command_palette), tint = c.accent, modifier = Modifier.size(22.dp))
                            }
                            if (omniViewModel != null) {
                                IconButton(onClick = { showProvidersDialog = true }, modifier = Modifier.testTag("topbar_providers_button")) {
                                    Icon(Icons.Outlined.Tune, contentDescription = stringResource(R.string.cd_ai_providers), tint = c.textPrimary, modifier = Modifier.size(21.dp))
                                }
                            }
                            IconButton(onClick = { viewModel.openVariationPicker(true) }, modifier = Modifier.testTag("open_variations_button")) {
                                Icon(Icons.Outlined.Palette, contentDescription = "Choose theme variation", tint = c.textPrimary, modifier = Modifier.size(21.dp))
                            }
                            IconButton(onClick = { viewModel.refreshLocalAndLive() }, modifier = Modifier.testTag("refresh_button")) {
                                Icon(Icons.Outlined.Refresh, contentDescription = stringResource(R.string.cd_refresh), tint = c.textPrimary, modifier = Modifier.size(21.dp))
                            }
                            IconButton(onClick = { viewModel.openSettingsDialog(true) }, modifier = Modifier.testTag("settings_button")) {
                                Icon(Icons.Outlined.Settings, contentDescription = stringResource(R.string.cd_settings), tint = if (state.isLiveConnected) c.safe else c.textPrimary, modifier = Modifier.size(21.dp))
                            }
                            IconButton(
                                onClick = {
                                    if (omniViewModel != null) signOutUser(credentialManager, scope)
                                    else onRequestSignIn()
                                },
                                modifier = Modifier.testTag("auth_action_button")
                            ) {
                                Icon(
                                    imageVector = if (omniViewModel != null) Icons.AutoMirrored.Outlined.Logout else Icons.AutoMirrored.Outlined.Login,
                                    contentDescription = if (omniViewModel != null) "Sign out" else "Sign in with Google",
                                    tint = if (omniViewModel != null) c.textMuted else c.accent,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    )
                    HorizontalDivider(color = c.border, thickness = 1.dp)
                }
            },
            bottomBar = {
                if (!useRail) {
                    Column {
                        HorizontalDivider(color = c.border, thickness = 1.dp)
                        NavigationBar(
                            containerColor = c.surface,
                            tonalElevation = 0.dp,
                            windowInsets = WindowInsets.navigationBars
                        ) {
                            CommandTab.entries.forEach { tab ->
                                val selected = state.activeTab == tab
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { viewModel.selectTab(tab) },
                                    icon = { Icon(tabIcon(tab, selected), contentDescription = tab.label) },
                                    label = { Text(tab.label, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium, maxLines = 1) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = c.onAccent,
                                        selectedTextColor = c.accent,
                                        indicatorColor = c.accent,
                                        unselectedIconColor = c.textMuted,
                                        unselectedTextColor = c.textMuted
                                    ),
                                    modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}")
                                )
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                if (useRail) {
                    NavigationRail(
                        containerColor = c.surface,
                        modifier = Modifier.fillMaxHeight().windowInsetsPadding(WindowInsets.navigationBars)
                    ) {
                        CommandTab.entries.forEach { tab ->
                            val selected = state.activeTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(tab) },
                                icon = { Icon(tabIcon(tab, selected), contentDescription = tab.label) },
                                label = { Text(tab.label, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium, maxLines = 1) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = c.onAccent,
                                    selectedTextColor = c.accent,
                                    indicatorColor = c.accent,
                                    unselectedIconColor = c.textMuted,
                                    unselectedTextColor = c.textMuted
                                ),
                                modifier = Modifier.testTag("rail_tab_${tab.name.lowercase()}")
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().widthIn(max = 760.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (state.isBusy) {
                            item("progress") {
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)), color = c.accent, trackColor = c.surface)
                            }
                        }

                        item("variation_strip") {
                            VariationQuickStrip(selected = state.visualVariation, onSelect = viewModel::selectVariation)
                        }

                        val activeBanner = omniState?.syncError ?: omniState?.statusBanner ?: state.bannerFeedback
                        activeBanner?.let { msg ->
                            item("feedback_banner") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (omniState?.syncError != null) c.risk.copy(alpha = 0.14f) else c.accentSoft)
                                        .border(1.5.dp, if (omniState?.syncError != null) c.risk else c.accent, RoundedCornerShape(10.dp))
                                        .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(msg, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold), color = c.textPrimary, modifier = Modifier.weight(1f))
                                    TextButton(onClick = { viewModel.dismissBanner(); omniViewModel?.dismissBanner() }) {
                                        Text("OK", color = c.accent, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }

                        when (state.activeTab) {
                            CommandTab.STATUS -> {
                                item("hero_summary") {
                                    CommandHeroSummaryCard(
                                        isLiveConnected = state.isLiveConnected,
                                        serverUrl = state.serverConfig.baseUrl,
                                        localTailscaleIp = state.localTailscaleIp,
                                        pendingCount = pendingCount,
                                        onPrimaryAction = {
                                            if (state.isLiveConnected) viewModel.refreshLocalAndLive()
                                            else viewModel.openSettingsDialog(true)
                                        }
                                    )
                                }
                                item("quick_grid") {
                                    QuickCapabilityGrid(
                                        pendingCount = pendingCount,
                                        onOpenDiagnostics = { viewModel.selectTab(CommandTab.JOBS) },
                                        onOpenApprovals = { viewModel.selectTab(CommandTab.JOBS) },
                                        onOpenFiles = { viewModel.selectTab(CommandTab.FILES) },
                                        onPickStatusJson = { statusJsonPicker.launch(arrayOf("application/json", "text/plain")) }
                                    )
                                }
                                item("network_usb_quick_strip") {
                                    val net = state.hardwareSnapshot.network
                                    val usbCount = state.hardwareSnapshot.usbDevices.size
                                    val extCount = state.hardwareSnapshot.storageVolumes.count { it.isRemovable }
                                    CommandCardSurface(
                                        accentColor = if (net.isValidatedInternet) c.safe else c.warn,
                                        highlightBorder = false
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 48.dp)
                                                .clickable {
                                                    selectVaultSubTab(VaultSubTab.IO)
                                                    viewModel.selectTab(CommandTab.VAULT)
                                                },
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Icon(
                                                    imageVector = if (usbCount > 0 || extCount > 0) Icons.Outlined.Usb else Icons.Outlined.Wifi,
                                                    contentDescription = "Connections and backups status",
                                                    tint = if (net.isValidatedInternet) c.safe else c.warn,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Column {
                                                    Text(
                                                        text = "${net.primaryTransport}${if (net.hasVpn) " · VPN" else ""}${if (net.isMetered) " · Metered" else ""}",
                                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                                        color = c.textPrimary
                                                    )
                                                    Text(
                                                        text = "USB: $usbCount · Ext Drives: $extCount · Backup Targets: ${state.backupTargets.size}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = c.textSecondary
                                                    )
                                                }
                                            }
                                            Text("I/O Hub →", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = c.accent)
                                        }
                                    }
                                }
                                item("omnichat_hub_metrics") {
                                    if (omniState != null && omniViewModel != null) {
                                        CommandCardSurface(accentColor = c.accent, highlightBorder = true) {
                                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                                    Text("OmniChat Hub Summary", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = c.textPrimary)
                                                    TextButton(onClick = { showProvidersDialog = true }) {
                                                        Text(omniState.activeProvider.displayName, color = c.accent, fontWeight = FontWeight.Bold)
                                                    }
                                                }
                                                Text(
                                                    "Notes: ${omniState.notes.size}  ·  Agents: ${omniState.agents.size}  ·  Graph: ${omniState.graphNodes.size}/${omniState.graphEdges.size}  ·  MCP: ${state.mcpComponents.size}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = c.textSecondary
                                                )
                                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                    OutlinedButton(onClick = { viewModel.selectTab(CommandTab.CHAT) }, border = BorderStroke(1.dp, c.accent)) { Text("Unified Chat", color = c.accent) }
                                                    OutlinedButton(onClick = { viewModel.selectTab(CommandTab.VAULT); selectVaultSubTab(VaultSubTab.MCP) }, border = BorderStroke(1.dp, c.border)) { Text("MCP Hub") }
                                                    OutlinedButton(onClick = { viewModel.selectTab(CommandTab.VAULT); selectVaultSubTab(VaultSubTab.DEV) }, border = BorderStroke(1.dp, c.border)) { Text("IDEs & CLI") }
                                                    OutlinedButton(onClick = { showAbacDialog = true }, border = BorderStroke(1.dp, c.border)) { Text("ABAC Policy") }
                                                }
                                            }
                                        }
                                    } else {
                                        LocalModeCloudCard(onRequestSignIn = onRequestSignIn)
                                    }
                                }
                                item("project_status_section") {
                                    ProjectStatusSection(
                                        snapshot = state.statusSnapshot,
                                        statusMessage = state.statusMessage,
                                        onPickJsonClick = { statusJsonPicker.launch(arrayOf("application/json", "text/plain")) },
                                        onLoadBundledClick = { viewModel.loadBundledSnapshot() }
                                    )
                                }
                            }

                            CommandTab.CHAT -> item("unified_chat_section") {
                                if (omniViewModel != null && omniState != null) {
                                    UnifiedChatSection(
                                        agents = omniState.agents,
                                        activeAgent = omniState.activeAgent,
                                        activeProvider = omniState.activeProvider,
                                        activeModel = omniState.activeModel,
                                        configuredProviders = omniState.configuredProviders,
                                        messages = omniState.chatMessages,
                                        citationsByMessageKey = omniState.citationsByMessageKey,
                                        chatInput = omniState.chatInput,
                                        attachedImage = omniState.attachedImage,
                                        attachedImageLabel = omniState.attachedImageLabel,
                                        useRagContext = omniState.useRagContext,
                                        piiMaskEnabled = omniState.piiMaskEnabled,
                                        isStreaming = omniState.isAiStreaming,
                                        streamingReply = omniState.streamingReplyText,
                                        noteCount = omniState.notes.size,
                                        nodeCount = omniState.graphNodes.size,
                                        onSelectProvider = omniViewModel::selectProvider,
                                        onOpenProvidersDialog = { showProvidersDialog = true },
                                        onSelectAgent = omniViewModel::selectAgent,
                                        onInputChange = omniViewModel::updateChatInput,
                                        onAttachImage = omniViewModel::attachImage,
                                        onClearImage = omniViewModel::clearAttachedImage,
                                        onToggleRag = omniViewModel::toggleRagContext,
                                        onTogglePii = omniViewModel::togglePiiMask,
                                        onSend = { omniViewModel.sendChatMessage() },
                                        onClearHistory = omniViewModel::clearChatHistory,
                                        onSaveToVault = { title, content ->
                                            omniViewModel.saveNote(
                                                existingId = null,
                                                title = title,
                                                body = content,
                                                tagsRaw = "chat, insight",
                                                departmentCode = omniState.abacProfile?.departmentCode ?: "OPS",
                                                clearance = SecurityClearance.fromWire(omniState.abacProfile?.securityClearance),
                                                source = "chat"
                                            )
                                        },
                                        onQueueSuggestedCommand = viewModel::queueSuggestedCommand,
                                        onSendToPatcher = viewModel::importPatchSuggestion,
                                        onOpenAgentStudio = {
                                            viewModel.selectTab(CommandTab.VAULT)
                                            selectVaultSubTab(VaultSubTab.AGENTS)
                                        },
                                        onNotify = viewModel::showBanner,
                                        arenaMode = omniState.arenaMode,
                                        arenaProviders = omniState.arenaProviders,
                                        arenaReplies = omniState.arenaReplies,
                                        isArenaRunning = omniState.isArenaRunning,
                                        threads = omniState.threads,
                                        activeThreadId = omniState.activeThreadId,
                                        prompts = omniState.prompts,
                                        previewRagCitations = omniState.previewRagMatches.citations,
                                        onToggleArenaMode = omniViewModel::toggleArenaMode,
                                        onToggleArenaProvider = omniViewModel::toggleArenaProvider,
                                        onSendArena = { omniViewModel.sendArenaPrompt() },
                                        onCreateThread = omniViewModel::createThread,
                                        onSelectThread = omniViewModel::selectThread,
                                        onDeleteThread = omniViewModel::deleteThread,
                                        onSelectPromptTemplate = { omniViewModel.updateChatInput(it) }
                                    )
                                } else {
                                    LocalModeCloudCard(onRequestSignIn = onRequestSignIn)
                                }
                            }

                            CommandTab.VAULT -> {
                                item("vault_subtabs") {
                                    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        VaultSubTab.entries.forEach { sub ->
                                            FilterChip(
                                                selected = activeVaultSubTab == sub,
                                                onClick = { selectVaultSubTab(sub) },
                                                label = { Text(sub.label) },
                                                modifier = Modifier.testTag("vault_subtab_${sub.name.lowercase()}")
                                            )
                                        }
                                    }
                                }
                                item("vault_body") {
                                    when (activeVaultSubTab) {
                                        VaultSubTab.MCP -> McpHubSection(
                                            components = state.mcpComponents,
                                            lastResult = state.lastMcpResult,
                                            isBusy = state.mcpBusy,
                                            onSaveComponent = viewModel::saveMcpComponent,
                                            onDeleteComponent = viewModel::deleteMcpComponent,
                                            onToggleComponent = viewModel::toggleMcpComponent,
                                            onDiscoverTools = viewModel::discoverMcpTools,
                                            onInvokeTool = viewModel::invokeMcpTool,
                                            onImportManifest = viewModel::importMcpManifest,
                                            onExportManifest = viewModel::exportMcpManifest,
                                            onLoadSecret = viewModel::loadMcpSecret,
                                            onAttachCatalogToChat = { summary ->
                                                if (omniViewModel != null) {
                                                    omniViewModel.updateChatInput(summary)
                                                    viewModel.selectTab(CommandTab.CHAT)
                                                } else {
                                                    viewModel.showBanner("Sign in to send MCP catalog to OmniChat AI.")
                                                }
                                            },
                                            onNotify = viewModel::showBanner
                                        )
                                        VaultSubTab.DEV -> DevWorkspaceSection(
                                            systems = state.devSystems,
                                            onSaveSystem = viewModel::saveDevSystem,
                                            onDeleteSystem = viewModel::deleteDevSystem,
                                            onResetDefaults = viewModel::resetDevSystems,
                                            onQueueCliCommand = viewModel::queueSuggestedCommand,
                                            onExposeAsMcp = viewModel::exposeDevSystemAsMcp,
                                            onNotify = viewModel::showBanner
                                        )
                                        VaultSubTab.IO -> ConnectionsAndBackupSection(
                                            snapshot = state.hardwareSnapshot,
                                            backupTargets = state.backupTargets,
                                            backupSettings = state.backupSettings,
                                            backupHistory = state.backupHistory,
                                            isBusy = state.isBusy,
                                            onRefreshHardware = viewModel::refreshHardwareSnapshot,
                                            onAddBackupTarget = viewModel::addBackupTarget,
                                            onToggleBackupTarget = viewModel::toggleBackupTarget,
                                            onDeleteBackupTarget = viewModel::deleteBackupTarget,
                                            onRunBackupNow = { target ->
                                                viewModel.runBackupTargetNow(
                                                    target = target,
                                                    extraVaultMarkdown = omniViewModel?.buildExportableVaultJson().orEmpty(),
                                                    extraAuditSummary = buildLogsPayload()
                                                )
                                            },
                                            onRunAllBackups = {
                                                viewModel.runAllBackupsNow(
                                                    extraVaultMarkdown = omniViewModel?.buildExportableVaultJson().orEmpty(),
                                                    extraAuditSummary = buildLogsPayload()
                                                )
                                            },
                                            onUpdateSettings = viewModel::updateBackupSettings,
                                            onNotify = viewModel::showBanner
                                        )
                                        VaultSubTab.NOTES -> if (omniViewModel != null && omniState != null) {
                                            val defaultDept = omniState.abacProfile?.departmentCode ?: "OPS"
                                            VaultNotesSection(
                                                notes = omniState.notes,
                                                defaultDepartment = defaultDept,
                                                piiMaskEnabled = omniState.piiMaskEnabled,
                                                vaultConflicts = omniState.vaultConflicts,
                                                onOpenWikiLink = { label ->
                                                    val node = omniState.graphNodes.firstOrNull { it.label.equals(label, ignoreCase = true) }
                                                    if (node != null) {
                                                        omniViewModel.selectGraphNode(node.id)
                                                        selectVaultSubTab(VaultSubTab.GRAPH)
                                                    } else {
                                                        omniViewModel.updateGraphSearch(label)
                                                        selectVaultSubTab(VaultSubTab.GRAPH)
                                                    }
                                                },
                                                onSaveNote = { id, t, b, tags, dept, cl -> omniViewModel.saveNote(id, t, b, tags, dept, cl) },
                                                onDeleteNote = omniViewModel::deleteNote,
                                                onSendToExtractor = omniViewModel::loadTextIntoExtractor,
                                                onExportVaultZlib = { triggerZlibExport("omnichat-vault.zlib", "vault", omniViewModel.buildExportableVaultJson()) },
                                                onOpenZlibInspector = { openZlibPicker.launch(arrayOf("*/*")) },
                                                onOpenAbacDialog = { showAbacDialog = true },
                                                onNotify = viewModel::showBanner
                                            )
                                        } else LocalModeCloudCard(onRequestSignIn = onRequestSignIn)
                                        VaultSubTab.EXTRACT -> if (omniViewModel != null && omniState != null) {
                                            BatchExtractionSection(
                                                title = omniState.extractionTitle,
                                                sourceText = omniState.extractionSourceText,
                                                saveAsNote = omniState.saveExtractionAsNote,
                                                piiMaskEnabled = omniState.piiMaskEnabled,
                                                isExtracting = omniState.isExtracting,
                                                lastResult = omniState.lastExtraction,
                                                compressionSummary = omniState.lastExtractionCompressionSummary,
                                                piiRedactedCount = omniState.lastExtractionPiiCount,
                                                history = omniState.extractions,
                                                onTitleChange = omniViewModel::updateExtractionTitle,
                                                onSourceChange = omniViewModel::updateExtractionSourceText,
                                                onToggleSaveAsNote = omniViewModel::toggleSaveExtractionAsNote,
                                                onPickDocument = { extractDocPicker.launch(arrayOf("text/*", "application/json", "*/*")) },
                                                onDeleteExtraction = omniViewModel::deleteExtraction,
                                                onRunExtraction = omniViewModel::runBatchExtraction
                                            )
                                        } else LocalModeCloudCard(onRequestSignIn = onRequestSignIn)
                                        VaultSubTab.AGENTS -> if (omniViewModel != null && omniState != null) {
                                            val defaultDept = omniState.abacProfile?.departmentCode ?: "OPS"
                                            AgentStudioSection(
                                                agents = omniState.agents,
                                                defaultDepartment = defaultDept,
                                                onSaveAgent = omniViewModel::saveAgent,
                                                onToggleActive = omniViewModel::toggleAgentActive,
                                                onDeleteAgent = omniViewModel::deleteAgent,
                                                onSeedStarters = omniViewModel::seedStarterAgents,
                                                onLaunchInChat = { id -> omniViewModel.selectAgent(id); viewModel.selectTab(CommandTab.CHAT) }
                                            )
                                        } else LocalModeCloudCard(onRequestSignIn = onRequestSignIn)
                                        VaultSubTab.GRAPH -> if (omniViewModel != null && omniState != null) {
                                            val defaultDept = omniState.abacProfile?.departmentCode ?: "OPS"
                                            KnowledgeGraphSection(
                                                nodes = omniState.graphNodes,
                                                edges = omniState.graphEdges,
                                                selectedNodeId = omniState.selectedNodeId,
                                                searchQuery = omniState.graphSearchQuery,
                                                typeFilter = omniState.graphTypeFilter,
                                                defaultDepartment = defaultDept,
                                                onSelectNode = omniViewModel::selectGraphNode,
                                                onSearchChange = omniViewModel::updateGraphSearch,
                                                onTypeFilterChange = omniViewModel::updateGraphTypeFilter,
                                                onSaveNode = omniViewModel::saveManualGraphNode,
                                                onSaveEdge = omniViewModel::saveManualGraphEdge,
                                                onDeleteNode = omniViewModel::deleteGraphNode,
                                                onOpenExtractor = { selectVaultSubTab(VaultSubTab.EXTRACT) },
                                                onNotify = viewModel::showBanner
                                            )
                                        } else LocalModeCloudCard(onRequestSignIn = onRequestSignIn)
                                    }
                                }
                            }

                            CommandTab.JOBS -> {
                                item("governance_tools_bar") {
                                    CommandCardSurface(accentColor = c.accent, highlightBorder = true) {
                                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            if (omniViewModel != null && omniState != null) {
                                                FilterChip(
                                                    selected = omniState.piiMaskEnabled,
                                                    onClick = { omniViewModel.togglePiiMask(!omniState.piiMaskEnabled) },
                                                    label = { Text(if (omniState.piiMaskEnabled) "PII Mask ON" else "PII Mask OFF") }
                                                )
                                                OutlinedButton(onClick = { showAbacDialog = true }, border = BorderStroke(1.dp, c.border)) {
                                                    Icon(Icons.Outlined.Shield, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(modifier = Modifier.size(4.dp))
                                                    Text("ABAC")
                                                }
                                            }
                                            OutlinedButton(
                                                onClick = { showPlaybooksDialog = true },
                                                border = BorderStroke(1.dp, c.accent),
                                                modifier = Modifier.testTag("open_playbooks_button")
                                            ) {
                                                Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.size(4.dp))
                                                Text("Playbooks", color = c.accent)
                                            }
                                            OutlinedButton(
                                                onClick = shareIncidentBundle,
                                                border = BorderStroke(1.dp, c.border),
                                                modifier = Modifier.testTag("share_incident_bundle_button")
                                            ) {
                                                Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.size(4.dp))
                                                Text("Share Bundle")
                                            }
                                            OutlinedButton(
                                                onClick = { triggerZlibExport("governance-logs.zlib", "logs", buildLogsPayload()) },
                                                border = BorderStroke(1.dp, c.border),
                                                modifier = Modifier.testTag("export_logs_zlib_button")
                                            ) {
                                                Icon(Icons.Outlined.Archive, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.size(6.dp))
                                                Text("Archive .zlib")
                                            }
                                            OutlinedButton(onClick = { openZlibPicker.launch(arrayOf("*/*")) }, border = BorderStroke(1.dp, c.border)) {
                                                Icon(Icons.Outlined.Unarchive, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.size(4.dp))
                                                Text("Open .zlib")
                                            }
                                        }
                                    }
                                }
                                item("diagnostics_in_governance") {
                                    ActionsAndDiagnosticsSection(
                                        isLiveConnected = state.isLiveConnected,
                                        lsRelativePath = state.lsRelativePath,
                                        piiMaskEnabled = piiMaskEnabled,
                                        baselines = state.baselines,
                                        onSaveBaseline = viewModel::saveDiagnosticBaseline,
                                        onComputeDiff = viewModel::computeBaselineDiff,
                                        onLsPathChange = viewModel::updateLsPath,
                                        lastDiagnostic = state.lastDiagnostic,
                                        onRunCommand = viewModel::runDiagnosticCommand,
                                        onOpenSettings = { viewModel.openSettingsDialog(true) }
                                    )
                                }
                                item("jobs_approval_section") {
                                    JobsAndApprovalSection(
                                        isLiveConnected = state.isLiveConnected,
                                        commandDraft = state.commandDraft,
                                        commandMode = state.commandMode,
                                        commandCwd = state.commandCwd,
                                        pendingJobs = state.pendingJobs,
                                        localPreviewJobs = state.localPreviewJobs,
                                        auditEntries = state.auditEntries,
                                        serverLogs = state.serverLogs,
                                        sessionIdDraft = state.sessionIdDraft,
                                        sessionInputDraft = state.sessionInputDraft,
                                        sessionStatus = state.sessionStatus,
                                        sessionOutputBuffer = state.sessionOutputBuffer,
                                        piiMaskEnabled = piiMaskEnabled,
                                        macros = state.macros,
                                        onAddMacro = viewModel::addMacro,
                                        onDeleteMacro = viewModel::deleteMacro,
                                        onRunMacro = viewModel::runMacro,
                                        onNotify = viewModel::showBanner,
                                        onCommandChange = viewModel::updateCommandDraft,
                                        onModeChange = viewModel::updateCommandMode,
                                        onCwdChange = viewModel::updateCommandCwd,
                                        onSubmitRequest = viewModel::submitTerminalRequest,
                                        onApproveJob = viewModel::approveJob,
                                        onRejectJob = viewModel::rejectJob,
                                        onRevokeAll = viewModel::revokeAllJobs,
                                        onSessionIdChange = viewModel::updateSessionIdDraft,
                                        onSessionInputChange = viewModel::updateSessionInputDraft,
                                        onSendSessionInput = viewModel::sendPersistentInput,
                                        onRefreshSession = viewModel::refreshPersistentSession,
                                        onCloseSession = viewModel::closePersistentSession
                                    )
                                }
                            }

                            CommandTab.FILES -> {
                                item("file_omnichat_bridge") {
                                    CommandCardSurface {
                                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            if (omniViewModel != null) {
                                                OutlinedButton(
                                                    onClick = {
                                                        omniViewModel.loadTextIntoExtractor(
                                                            title = state.workspacePath.ifBlank { "workspace-file" },
                                                            content = state.workspaceContent
                                                        )
                                                        viewModel.selectTab(CommandTab.VAULT)
                                                    },
                                                    enabled = state.workspaceContent.isNotBlank(),
                                                    border = BorderStroke(1.dp, c.accent),
                                                    modifier = Modifier.testTag("extract_file_to_graph_button")
                                                ) {
                                                    Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(modifier = Modifier.size(6.dp))
                                                    Text("Extract to Graph", color = c.accent)
                                                }
                                            }
                                            OutlinedButton(
                                                onClick = {
                                                    val base = state.workspacePath.substringAfterLast('/').ifBlank { "workspace" }
                                                    triggerZlibExport("$base.zlib", base, state.workspaceContent)
                                                },
                                                enabled = state.workspaceContent.isNotBlank(),
                                                border = BorderStroke(1.dp, c.border),
                                                modifier = Modifier.testTag("compress_workspace_file_button")
                                            ) {
                                                Icon(Icons.Outlined.Archive, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.size(6.dp))
                                                Text("Compress .zlib")
                                            }
                                            OutlinedButton(
                                                onClick = { openZlibPicker.launch(arrayOf("*/*")) },
                                                border = BorderStroke(1.dp, c.border),
                                                modifier = Modifier.testTag("files_open_zlib_button")
                                            ) {
                                                Icon(Icons.Outlined.Unarchive, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.size(6.dp))
                                                Text("Inspect .zlib")
                                            }
                                        }
                                    }
                                }
                                item("files_patcher_section") {
                                    FilesAndPatcherSection(
                                        isLiveConnected = state.isLiveConnected,
                                        workspacePath = state.workspacePath,
                                        workspaceContent = state.workspaceContent,
                                        workspaceStatus = state.workspaceStatus,
                                        hasUnsavedPreviewChanges = state.workspaceContent != state.workspaceOriginalContent,
                                        replacements = state.replacements,
                                        lastPatchResult = state.lastPatchResult,
                                        diffLines = state.diffLines,
                                        onPathChange = viewModel::updateWorkspacePath,
                                        onLoadServerFile = viewModel::loadWorkspaceFileFromServer,
                                        onPickLocalFile = { localTextPicker.launch(arrayOf("text/*", "application/json", "*/*")) },
                                        onExportFile = {
                                            val suggested = state.workspacePath.substringAfterLast('/').ifBlank { "patched.txt" }
                                            exportFileLauncher.launch(suggested)
                                        },
                                        onRevertPreview = viewModel::revertWorkspaceChanges,
                                        onAddReplacement = viewModel::addReplacementRow,
                                        onRemoveReplacement = viewModel::removeReplacementRow,
                                        onUpdateReplacement = viewModel::updateReplacement,
                                        onApplyPatch = viewModel::applyExactMatchPatch
                                    )
                                }
                            }
                        }

                        item("filter_and_heading") {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(state.activeTab.heading, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = c.textPrimary)
                                OutlinedTextField(
                                    value = state.filterQuery,
                                    onValueChange = { viewModel.updateFilter(it) },
                                    label = { Text(stringResource(R.string.filter_label)) },
                                    placeholder = { Text(stringResource(R.string.filter_placeholder)) },
                                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(20.dp)) },
                                    trailingIcon = {
                                        if (state.filterQuery.isNotEmpty()) {
                                            IconButton(onClick = { viewModel.updateFilter("") }) {
                                                Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.cd_clear_filter), modifier = Modifier.size(18.dp))
                                            }
                                        }
                                    },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().testTag("filter_cards_input")
                                )
                            }
                        }

                        if (cards.isEmpty()) {
                            item("empty_cards") {
                                CommandCardSurface {
                                    Text(stringResource(R.string.no_matching_cards), style = MaterialTheme.typography.bodyMedium, color = c.textMuted)
                                }
                            }
                        } else {
                            items(cards, key = { it.id }) { item ->
                                ExpandableCommandCard(item = item, expanded = item.id in state.expandedCardIds, onToggle = { viewModel.toggleCard(item) })
                            }
                        }

                        item("details_panel") {
                            CommandCardSurface {
                                Row(
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { showInspector = !showInspector },
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Inspector · ${state.sessionEvents.size} session events", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = c.textPrimary)
                                    Icon(if (showInspector) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown, contentDescription = "Toggle inspector details", tint = c.accent)
                                }
                                if (showInspector) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(state.detailText, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                                }
                            }
                        }

                        item("bottom_spacer") { Spacer(modifier = Modifier.height(16.dp)) }
                    }
                }
            }
        }
    }

    if (showCommandPalette) {
        CommandPaletteDialog(actions = paletteActions, onDismiss = { showCommandPalette = false })
    }
    if (showPlaybooksDialog) {
        WorkflowsAndPlaybooksDialog(
            playbooks = state.playbooks,
            executionLog = state.playbookExecutionLog,
            onRunPlaybook = runPlaybook,
            onAddPlaybook = viewModel::addPlaybook,
            onDeletePlaybook = viewModel::deletePlaybook,
            onDismiss = { showPlaybooksDialog = false }
        )
    }
    if (showProvidersDialog && omniViewModel != null && omniState != null) {
        AiProvidersDialog(
            activeProvider = omniState.activeProvider,
            selectedModels = omniState.selectedModels,
            configuredProviders = omniState.configuredProviders,
            autoFallbackEnabled = omniState.autoFallbackEnabled,
            providerUsage = omniState.providerUsage,
            lastKeyTestStatus = omniState.lastKeyTestStatus,
            loadApiKey = omniViewModel::loadProviderApiKey,
            onSelectProvider = omniViewModel::selectProvider,
            onSelectModel = omniViewModel::selectProviderModel,
            onSaveApiKey = omniViewModel::saveProviderApiKey,
            onClearApiKey = omniViewModel::clearProviderApiKey,
            onToggleAutoFallback = omniViewModel::toggleAutoFallback,
            onTestApiKey = omniViewModel::testProviderKey,
            onNotify = viewModel::showBanner,
            onDismiss = { showProvidersDialog = false }
        )
    }
    if (showAbacDialog && omniViewModel != null && omniState != null) {
        AbacProfileDialog(
            departmentCode = omniState.abacProfile?.departmentCode ?: "OPS",
            clearance = SecurityClearance.fromWire(omniState.abacProfile?.securityClearance),
            piiMaskEnabled = omniState.piiMaskEnabled,
            onSave = omniViewModel::saveAbacProfile,
            onDismiss = { showAbacDialog = false }
        )
    }
    state.zlibInspectResult?.let { inspected ->
        ZlibInspectorDialog(
            result = inspected,
            piiMaskEnabled = piiMaskEnabled,
            onLoadIntoExtractor = if (omniViewModel != null) { title, text ->
                omniViewModel.loadTextIntoExtractor(title, text)
                viewModel.selectTab(CommandTab.VAULT)
            } else null,
            onRestoreVaultNotes = omniViewModel?.let { vm -> vm::restoreVaultNotesFromArchive },
            onLoadIntoPatcher = { text -> viewModel.importPatchSuggestion("", text.take(4000)) },
            onNotify = viewModel::showBanner,
            onDismiss = viewModel::dismissZlibInspector
        )
    }
    if (state.showVariationPicker) {
        VariationPickerDialog(selected = state.visualVariation, onSelect = viewModel::selectVariation, onDismiss = { viewModel.openVariationPicker(false) })
    }
    if (state.showSettingsDialog) {
        ServerSettingsDialog(
            currentConfig = state.serverConfig,
            localTailscaleIp = state.localTailscaleIp,
            pollIntervalSeconds = state.pollIntervalSeconds,
            connectionState = state.connectionState,
            profiles = state.serverProfiles,
            activeProfileId = state.activeProfileId,
            backgroundMonitorEnabled = state.backgroundMonitorEnabled,
            onSaveProfile = viewModel::saveServerProfile,
            onSwitchProfile = viewModel::switchServerProfile,
            onDeleteProfile = viewModel::deleteServerProfile,
            onToggleBackgroundMonitor = viewModel::toggleBackgroundMonitor,
            onDismiss = { viewModel.openSettingsDialog(false) },
            onSaveAndConnect = viewModel::saveAndConnect,
            onPollIntervalChange = viewModel::setPollInterval,
            onDisconnect = viewModel::disconnectServer,
            onClearTokens = viewModel::clearSavedTokens
        )
    }
}

@Composable
private fun LocalModeCloudCard(onRequestSignIn: () -> Unit) {
    val c = CommandColors
    CommandCardSurface(accentColor = c.accent, highlightBorder = true) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Local Offline Mode Active", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = c.textPrimary)
            Text(stringResource(R.string.local_mode_cloud_notice), style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
            Button(
                onClick = onRequestSignIn,
                colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                modifier = Modifier.fillMaxWidth().testTag("inline_sign_in_button")
            ) {
                Icon(Icons.AutoMirrored.Outlined.Login, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.size(6.dp))
                Text("Sign in with Google", fontWeight = FontWeight.Bold)
            }
        }
    }
}

private fun tabIcon(tab: CommandTab, selected: Boolean): ImageVector = when (tab) {
    CommandTab.STATUS -> if (selected) Icons.Filled.MonitorHeart else Icons.Outlined.MonitorHeart
    CommandTab.CHAT -> if (selected) Icons.AutoMirrored.Filled.Chat else Icons.AutoMirrored.Outlined.Chat
    CommandTab.VAULT -> if (selected) Icons.Filled.Hub else Icons.Outlined.Hub
    CommandTab.JOBS -> if (selected) Icons.Filled.Terminal else Icons.Outlined.Terminal
    CommandTab.FILES -> if (selected) Icons.Filled.Folder else Icons.Outlined.Folder
}
