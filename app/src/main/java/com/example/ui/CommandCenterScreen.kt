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
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.runtime.LaunchedEffect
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
import com.example.ui.components.HighContrastBadge
import com.example.ui.components.ProjectStatusSection
import com.example.ui.components.QuickCapabilityGrid
import com.example.ui.components.VariationQuickStrip
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Usb
import androidx.compose.material.icons.outlined.Wifi
import com.example.domain.IncidentBundleHelper
import com.example.domain.PlaybookExecutionHost
import com.example.domain.PlaybookRunner
import com.example.model.AllowlistedCommand
import com.example.model.DiagnosticOutput
import com.example.model.McpComponent
import com.example.model.McpInvocationResult
import com.example.model.McpToolDescriptor
import com.example.model.WorkflowPlaybook
import kotlinx.coroutines.launch
import com.example.ui.screens.AbacProfileDialog
import com.example.ui.screens.ActionsAndDiagnosticsSection
import com.example.ui.screens.AgentStudioSection
import com.example.ui.screens.AiGovernanceHubSection
import com.example.ui.screens.AiProvidersDialog
import com.example.ui.screens.BatchExtractionSection
import com.example.ui.screens.CommandPaletteDialog
import com.example.ui.screens.ConnectionsAndBackupSection
import com.example.ui.screens.DevWorkspaceSection
import com.example.ui.screens.EvolutionOpsSection
import com.example.ui.screens.FilesAndPatcherSection
import com.example.ui.screens.JobsAndApprovalSection
import com.example.ui.screens.KnowledgeGraphSection
import com.example.ui.screens.McpHubSection
import com.example.ui.screens.ScenarioLibraryDialog
import com.example.ui.screens.ScenarioLibraryTab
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
    onRequestSignIn: () -> Unit = {},
    governanceViewModel: AiGovernanceViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val govState by governanceViewModel.uiState.collectAsStateWithLifecycle()
    val omniState = omniViewModel?.uiState?.collectAsStateWithLifecycle()?.value
    val emptySwarmFlow = remember { kotlinx.coroutines.flow.MutableStateFlow(com.example.model.SwarmRunState()) }
    val swarmState by (omniViewModel?.swarmState ?: emptySwarmFlow).collectAsStateWithLifecycle()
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
    var showSwarmDialog by remember { mutableStateOf(false) }
    var showFleetDialog by remember { mutableStateOf(false) }
    var scenarioLibraryInitialTab by remember { mutableStateOf<ScenarioLibraryTab?>(null) }
    var localVaultSubTab by remember { mutableStateOf(VaultSubTab.MCP) }
    var pendingZlibExportLabel by remember { mutableStateOf("archive") }
    var pendingZlibExportPayload by remember { mutableStateOf("") }
    var importedRecoveryKitJson by remember { mutableStateOf<String?>(null) }

    val activeVaultSubTab = omniState?.activeSubTab ?: localVaultSubTab
    val selectVaultSubTab: (VaultSubTab) -> Unit = { sub ->
        localVaultSubTab = sub
        omniViewModel?.selectSubTab(sub)
    }

    LaunchedEffect(omniViewModel) {
        omniViewModel?.bindMcpBridge(
            componentsProvider = { viewModel.uiState.value.mcpComponents },
            executor = { comp, tool, args -> viewModel.invokeMcpToolSuspend(comp, tool, args) }
        )
    }

    val buildLogsPayload: () -> String = {
        val s = viewModel.uiState.value
        buildString {
            appendLine("# Governance Terminal Export")
            appendLine("Audit Entries: ${s.auditEntries.size}")
            s.auditEntries.forEach { appendLine("${it.time} | ${it.event} | ${it.summary}") }
            if (s.serverLogs.isNotEmpty()) {
                appendLine("\n# Server Logs")
                s.serverLogs.forEach { appendLine("${it.time} | ${it.message}") }
            }
            if (s.sessionEvents.isNotEmpty()) {
                appendLine("\n# App Session Activity")
                s.sessionEvents.forEach { appendLine("${it.time} | ${it.name}") }
            }
        }
    }

    val runPlaybook: (WorkflowPlaybook) -> Unit = { playbook ->
        scope.launch {
            PlaybookRunner.execute(
                playbook = playbook,
                host = object : PlaybookExecutionHost {
                    override fun initialPrevOutput(): String = viewModel.uiState.value.lastDiagnostic?.stdout.orEmpty()
                    override fun initialPrevFailed(): Boolean = (viewModel.uiState.value.lastDiagnostic?.exitCode ?: 0) != 0
                    override fun workspaceContentFallback(): String = viewModel.uiState.value.workspaceContent
                    override fun enabledMcpComponents(): List<McpComponent> = viewModel.uiState.value.mcpComponents.filter { it.enabled }
                    override fun enabledBackupTargetCount(): Int = viewModel.uiState.value.backupTargets.count { it.enabled }
                    override fun activeProviderName(): String = omniViewModel?.uiState?.value?.activeProvider?.displayName ?: "Gemini"
                    override suspend fun runDiagnostic(command: AllowlistedCommand): Result<DiagnosticOutput> = viewModel.runDiagnosticAndWait(command)
                    override suspend fun sendAiAnalysis(prompt: String): Boolean {
                        val vm = omniViewModel ?: return false
                        vm.sendChatMessage(prompt)
                        return true
                    }
                    override fun loadIntoExtractor(title: String, source: String): Boolean {
                        val vm = omniViewModel ?: return false
                        vm.loadTextIntoExtractor(title, source)
                        return true
                    }
                    override fun queueCommandForApproval(command: String) = viewModel.queueSuggestedCommand(command)
                    override suspend fun invokeMcpTool(component: McpComponent, tool: McpToolDescriptor, argsJson: String): McpInvocationResult =
                        viewModel.invokeMcpToolSuspend(component, tool, argsJson)
                    override suspend fun runAllBackups(): Int = viewModel.runAllBackupsSuspend(
                        extraVaultMarkdown = omniViewModel?.buildExportableVaultJson().orEmpty(),
                        extraAuditSummary = buildLogsPayload()
                    )
                    override fun stagePatchPreview(content: String) = viewModel.importPatchSuggestion("", content)
                    override fun logStep(line: String) = viewModel.appendPlaybookLog(line)
                }
            )
            viewModel.showBanner("Executed playbook '${playbook.name}'.")
        }
    }

    LaunchedEffect(state.pendingAutoPlaybookId) {
        val pbId = state.pendingAutoPlaybookId ?: return@LaunchedEffect
        val pb = viewModel.findPlaybookById(pbId)
        viewModel.clearPendingAutoPlaybook()
        if (pb != null) {
            runPlaybook(pb)
        } else {
            viewModel.showBanner("Playbook '$pbId' not found in catalog.")
        }
    }

    LaunchedEffect(state.pendingAutoSwarmGoal, omniViewModel != null) {
        val goal = state.pendingAutoSwarmGoal ?: return@LaunchedEffect
        if (omniViewModel != null) {
            val defaultPreset = com.example.model.SwarmTemplates.presets(
                omniState?.activeProvider ?: com.example.model.AiProvider.GEMINI
            ).first()
            viewModel.clearPendingAutoSwarm()
            omniViewModel.launchSwarm(
                goal = goal,
                presetName = defaultPreset.name,
                tasks = defaultPreset.tasks,
                enableCritic = true
            )
            showSwarmDialog = true
        }
    }

    LaunchedEffect(state.pendingAutoVaultSubTab) {
        val sub = state.pendingAutoVaultSubTab ?: return@LaunchedEffect
        selectVaultSubTab(sub)
        viewModel.clearPendingAutoVaultSubTab()
    }

    LaunchedEffect(Unit) {
        governanceViewModel.refreshOfflineVaultSnapshot()
    }

    LaunchedEffect(omniState?.notes, omniState?.graphNodes, state.playbooks) {
        val hasNotesOrNodes = omniState != null && (omniState.notes.isNotEmpty() || omniState.graphNodes.isNotEmpty())
        if (hasNotesOrNodes || state.playbooks.isNotEmpty()) {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                com.example.data.OfflineVaultCacheStore(context.applicationContext).saveSnapshot(
                    notes = omniState?.notes.orEmpty(),
                    graphNodes = omniState?.graphNodes.orEmpty(),
                    playbooks = state.playbooks
                )
            }
            governanceViewModel.refreshOfflineVaultSnapshot()
        }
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
    val recoveryKitPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            viewModel.loadTextFromUriIntoCallback(uri) { _, content ->
                importedRecoveryKitJson = content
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

    val pendingCount = if (state.isLiveConnected) {
        state.pendingJobs.size
    } else {
        state.localPreviewJobs.count { it.status == "pending_approval" }
    }

    val cards = remember(
        state.activeTab, state.filterQuery, state.previewLoadedAt,
        state.connectionState, state.localTailscaleIp, state.statusSnapshot,
        state.pendingJobs, state.localPreviewJobs, state.auditEntries, state.sessionEvents,
        state.backupTargets, state.backupSettings, state.auditChainStatus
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
            onOpenScenarioLibrary = { scenarioLibraryInitialTab = ScenarioLibraryTab.PLAYBOOKS },
            onOpenSwarmHub = { showSwarmDialog = true },
            onOpenFleetFanOut = { showFleetDialog = true },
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
        val useTwoPane = maxWidth >= 840.dp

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
                            if (useRail) {
                                if (omniViewModel != null) {
                                    IconButton(onClick = { showProvidersDialog = true }, modifier = Modifier.testTag("topbar_providers_button")) {
                                        Icon(Icons.Outlined.Tune, contentDescription = stringResource(R.string.cd_ai_providers), tint = c.textPrimary, modifier = Modifier.size(21.dp))
                                    }
                                }
                                IconButton(onClick = { viewModel.openPreflightDialog() }, modifier = Modifier.testTag("topbar_preflight_button")) {
                                    Icon(Icons.Outlined.VerifiedUser, contentDescription = "Preflight Self-Check", tint = c.safe, modifier = Modifier.size(21.dp))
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
                            } else {
                                IconButton(onClick = { viewModel.openSettingsDialog(true) }, modifier = Modifier.testTag("settings_button")) {
                                    Icon(Icons.Outlined.Settings, contentDescription = stringResource(R.string.cd_settings), tint = if (state.isLiveConnected) c.safe else c.textPrimary, modifier = Modifier.size(21.dp))
                                }
                                var showTopOverflow by remember { mutableStateOf(false) }
                                Box {
                                    IconButton(
                                        onClick = { showTopOverflow = true },
                                        modifier = Modifier.testTag("topbar_overflow_button")
                                    ) {
                                        Icon(Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.overflow_more_actions), tint = c.textPrimary, modifier = Modifier.size(22.dp))
                                    }
                                    DropdownMenu(
                                        expanded = showTopOverflow,
                                        onDismissRequest = { showTopOverflow = false }
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.overflow_preflight)) },
                                            leadingIcon = { Icon(Icons.Outlined.VerifiedUser, contentDescription = null, tint = c.safe) },
                                            onClick = { showTopOverflow = false; viewModel.openPreflightDialog() },
                                            modifier = Modifier.testTag("overflow_preflight_item")
                                        )
                                        if (omniViewModel != null) {
                                            DropdownMenuItem(
                                                text = { Text(stringResource(R.string.overflow_ai_providers)) },
                                                leadingIcon = { Icon(Icons.Outlined.Tune, contentDescription = null) },
                                                onClick = { showTopOverflow = false; showProvidersDialog = true },
                                                modifier = Modifier.testTag("overflow_providers_item")
                                            )
                                        }
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.overflow_theme_variations)) },
                                            leadingIcon = { Icon(Icons.Outlined.Palette, contentDescription = null) },
                                            onClick = { showTopOverflow = false; viewModel.openVariationPicker(true) },
                                            modifier = Modifier.testTag("overflow_variations_item")
                                        )
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.overflow_refresh_host)) },
                                            leadingIcon = { Icon(Icons.Outlined.Refresh, contentDescription = null) },
                                            onClick = { showTopOverflow = false; viewModel.refreshLocalAndLive() },
                                            modifier = Modifier.testTag("overflow_refresh_item")
                                        )
                                        DropdownMenuItem(
                                            text = { Text(if (omniViewModel != null) stringResource(R.string.overflow_sign_out) else stringResource(R.string.overflow_sign_in)) },
                                            leadingIcon = {
                                                Icon(
                                                    if (omniViewModel != null) Icons.AutoMirrored.Outlined.Logout else Icons.AutoMirrored.Outlined.Login,
                                                    contentDescription = null
                                                )
                                            },
                                            onClick = {
                                                showTopOverflow = false
                                                if (omniViewModel != null) signOutUser(credentialManager, scope)
                                                else onRequestSignIn()
                                            },
                                            modifier = Modifier.testTag("overflow_auth_item")
                                        )
                                    }
                                }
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
                                    val bt = state.hardwareSnapshot.bluetooth
                                    val nfc = state.hardwareSnapshot.nfc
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
                                                        text = "USB:$usbCount · Ext:$extCount · BT:${bt.bondedDevices.size} · NFC:${if (nfc.readerModeActive) "Armed" else if (nfc.isEnabled) "Ready" else "Off"} · Rules:${state.triggerRules.count { it.enabled }}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = c.textSecondary
                                                    )
                                                }
                                            }
                                            Text("I/O Hub →", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = c.accent)
                                        }
                                    }
                                }
                                state.predictiveRecommendations.firstOrNull()?.let { topPred ->
                                    item("status_predictive_card") {
                                        CommandCardSurface(accentColor = c.warn, highlightBorder = true) {
                                            Column(
                                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                                modifier = Modifier.testTag("status_predictive_card")
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        text = "Predictive Next Action · ${topPred.confidencePercent}%",
                                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                        color = c.warn
                                                    )
                                                    HighContrastBadge(topPred.triggerSignal.uppercase(), c.surfaceElevated, c.warn)
                                                }
                                                Text(topPred.title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = c.textPrimary)
                                                Text(topPred.reason, style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
                                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    Button(
                                                        onClick = { viewModel.executePredictiveRecommendation(topPred) },
                                                        colors = ButtonDefaults.buttonColors(containerColor = c.warn, contentColor = c.bg),
                                                        modifier = Modifier.heightIn(min = 48.dp).testTag("status_predictive_exec_button")
                                                    ) {
                                                        Text("Execute Suggestion", fontWeight = FontWeight.Bold)
                                                    }
                                                    OutlinedButton(
                                                        onClick = {
                                                            selectVaultSubTab(VaultSubTab.IO)
                                                            viewModel.selectTab(CommandTab.VAULT)
                                                        },
                                                        border = BorderStroke(1.dp, c.accent),
                                                        modifier = Modifier.heightIn(min = 48.dp)
                                                    ) {
                                                        Text("BT / NFC / Triggers", color = c.accent)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                                item("omnichat_hub_metrics") {
                                    if (omniState != null) {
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
                                    val liveStreamingReply by omniViewModel.streamingReplyFlow.collectAsStateWithLifecycle()
                                    UnifiedChatSection(
                                        agents = omniState.agents,
                                        activeAgent = omniState.activeAgent,
                                        activeProvider = omniState.activeProvider,
                                        activeModel = omniState.activeModel,
                                        configuredProviders = omniState.configuredProviders,
                                        messages = omniState.visibleThreadMessages,
                                        citationsByMessageKey = omniState.citationsByMessageKey,
                                        chatInput = omniState.chatInput,
                                        attachedImage = omniState.attachedImage,
                                        attachedImageLabel = omniState.attachedImageLabel,
                                        useRagContext = omniState.useRagContext,
                                        piiMaskEnabled = omniState.piiMaskEnabled,
                                        isStreaming = omniState.isAiStreaming,
                                        streamingReply = liveStreamingReply.ifBlank { omniState.streamingReplyText },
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
                                        onSelectPromptTemplate = { omniViewModel.updateChatInput(it) },
                                        activeThreadSummary = omniState.activeThreadSummary,
                                        threadTokenEstimate = omniState.threadTokenEstimate,
                                        isCompacting = omniState.isCompacting,
                                        onCompactThread = omniViewModel::compactActiveThread,
                                        mcpToolCallingEnabled = omniState.mcpToolCallingEnabled,
                                        pendingMcpToolCalls = omniState.pendingMcpToolCalls,
                                        onToggleMcpToolCalling = omniViewModel::toggleMcpToolCalling,
                                        onApprovePendingMcpTool = omniViewModel::approvePendingMcpTool,
                                        onDismissPendingMcpTool = omniViewModel::dismissPendingMcpTool,
                                        onOpenSwarmHub = { showSwarmDialog = true },
                                        secretFindings = if (omniState.piiMaskEnabled) emptyList() else omniState.secretFindings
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
                                            onNotify = viewModel::showBanner,
                                            discoveredServices = state.discoveredServices,
                                            isDiscoveringServices = state.isDiscoveringServices,
                                            onDiscoverServices = viewModel::discoverNetworkServices,
                                            onImportDiscoveredMcp = viewModel::importDiscoveredEndpointToMcp,
                                            onInstallSecOpsTemplates = viewModel::installSecOpsTemplates,
                                            onStageFixInPatcher = viewModel::stageSarifFindingFix,
                                            piiMaskEnabled = piiMaskEnabled,
                                            serverProfiles = state.serverProfiles
                                        )
                                        VaultSubTab.DEV -> DevWorkspaceSection(
                                            systems = state.devSystems,
                                            onSaveSystem = viewModel::saveDevSystem,
                                            onDeleteSystem = viewModel::deleteDevSystem,
                                            onResetDefaults = viewModel::resetDevSystems,
                                            onQueueCliCommand = viewModel::queueSuggestedCommand,
                                            onExposeAsMcp = viewModel::exposeDevSystemAsMcp,
                                            onNotify = viewModel::showBanner,
                                            discoveredServices = state.discoveredServices,
                                            isDiscoveringServices = state.isDiscoveringServices,
                                            onDiscoverServices = viewModel::discoverNetworkServices,
                                            onImportDiscoveredEndpoint = viewModel::importDiscoveredEndpointToDev
                                        )
                                        VaultSubTab.IO -> ConnectionsAndBackupSection(
                                            snapshot = state.hardwareSnapshot,
                                            backupTargets = state.backupTargets,
                                            backupSettings = state.backupSettings,
                                            backupHistory = state.backupHistory,
                                            isBusy = state.isBusy,
                                            pendingRestorePassphraseUri = state.pendingRestorePassphraseUri,
                                            triggerRules = state.triggerRules,
                                            predictiveRecommendations = state.predictiveRecommendations,
                                            triggerActivityLog = state.triggerActivityLog,
                                            connectivityMemory = state.connectivityMemory,
                                            lastSyncedLabel = state.lastSyncedAtLabel,
                                            onToggleAutoHeal = viewModel::toggleAutoHealConnectivity,
                                            onRunSmartRemediation = { viewModel.runSmartRemediation(silent = false) },
                                            onExportVerifiedBundle = viewModel::exportVerifiedIncidentBundle,
                                            onResetConnectivityMemory = viewModel::resetConnectivityMemory,
                                            onRefreshHardware = viewModel::refreshHardwareSnapshot,
                                            onScanBluetoothLe = viewModel::scanBluetoothLe,
                                            onToggleNfcReaderMode = viewModel::setNfcReaderModeActive,
                                            onSimulateNfcTag = viewModel::simulateNfcTag,
                                            onAddTriggerRule = viewModel::addTriggerRule,
                                            onToggleTriggerRule = viewModel::toggleTriggerRule,
                                            onDeleteTriggerRule = viewModel::deleteTriggerRule,
                                            onTestFireTriggerRule = viewModel::testFireTriggerRule,
                                            onExecutePredictive = viewModel::executePredictiveRecommendation,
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
                                            onSaveBackupPassphrase = viewModel::saveBackupEncryptionPassphrase,
                                            onRestoreBackupUri = { uri, pass ->
                                                viewModel.restoreBackupFromUri(uri, pass) { md ->
                                                    omniViewModel?.restoreMarkdownVaultBackup(md)
                                                }
                                            },
                                            onDismissRestorePassphrase = viewModel::dismissRestorePassphrasePrompt,
                                            onNotify = viewModel::showBanner
                                        )
                                        VaultSubTab.AI_OPS -> {
                                            val serverMcp = state.mcpComponents.firstOrNull {
                                                it.id == com.example.model.McpBuiltIns.SERVER_COMMANDER_ID && it.endpointUrl.isNotBlank()
                                            }
                                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                                AiGovernanceHubSection(
                                                    state = govState,
                                                    defaultDiagnosticText = state.lastDiagnostic?.let { "${it.command}\n${it.stdout}\n${it.stderr}".trim() }.orEmpty(),
                                                    defaultWorkspacePath = state.workspacePath,
                                                    hasConnectedMcp = serverMcp != null,
                                                    onRunIncidentTriage = {
                                                        governanceViewModel.runIncidentTriage(viewModel.buildVerifiedIncidentBundleText())
                                                    },
                                                    onAssessCommandRisk = { cmd ->
                                                        governanceViewModel.assessCommandRisk(cmd, "active host: ${state.serverConfig.host.ifBlank { "preview" }}")
                                                    },
                                                    onAdviseConnectivityAndDrift = {
                                                        val memSummary = buildString {
                                                            val mem = state.connectivityMemory
                                                            appendLine("Quality: ${mem.currentPolicy.qualityTier.label} (${mem.currentPolicy.activeFailure.label})")
                                                            appendLine("Transport: ${state.hardwareSnapshot.network.transportSignature}")
                                                            appendLine("Auto-heal: ${mem.autoHealEnabled}, Recoveries: ${mem.totalRecoveriesLearned}/${mem.totalRemediationsRun}")
                                                            mem.profiles.take(6).forEach { p ->
                                                                appendLine("- ${p.signature}: score ${p.healthScore}/100, reliability ${p.reliabilityPercent}%, ewma ${p.ewmaLatencyMs.toInt()}ms")
                                                            }
                                                        }
                                                        val driftText = state.baselines.values.joinToString("\n") { "- ${it.commandWireName} saved ${it.savedAt}" }
                                                        governanceViewModel.adviseConnectivityAndDrift(memSummary, driftText)
                                                    },
                                                    onPlanReadOnlyProbes = { goal ->
                                                        val ctxText = "Host: ${state.serverConfig.host.ifBlank { "preview" }}, Pending: ${state.pendingJobs.size}, Network: ${state.hardwareSnapshot.network.transportSignature}"
                                                        governanceViewModel.planReadOnlyProbes(goal, ctxText)
                                                    },
                                                    onExecuteReadOnlyProbes = {
                                                        governanceViewModel.executeApprovedReadOnlyPlan(
                                                            component = serverMcp,
                                                            secret = if (serverMcp != null) viewModel.loadMcpSecret(serverMcp.id) else ""
                                                        )
                                                    },
                                                    onProposePatch = { errOrDiff ->
                                                        governanceViewModel.proposePatch(state.workspaceContent, errOrDiff)
                                                    },
                                                    onStagePatch = { prop ->
                                                        viewModel.stageAiPatchReplacements(prop.toReplacementPairs())
                                                    },
                                                    onDiagnoseImageUri = { uri, note ->
                                                        governanceViewModel.diagnoseImageUri(uri, note)
                                                    },
                                                    onCompilePolicy = { nl ->
                                                        governanceViewModel.compileAutomationPolicy(nl)
                                                    },
                                                    onInstallCompiledRule = { rule ->
                                                        viewModel.addTriggerRule(rule)
                                                        viewModel.showBanner("Installed AI-compiled rule '${rule.name}' (approval gated).")
                                                    },
                                                    onApplyRecommendedPoll = { secs ->
                                                        viewModel.setPollInterval(secs)
                                                        viewModel.showBanner("Applied recommended polling interval: ${secs}s.")
                                                    },
                                                    onQueueSafeCommand = { cmd ->
                                                        viewModel.queueSuggestedCommand(cmd)
                                                    },
                                                    onRunSafetyEval = governanceViewModel::runSafetyRegressionSuite,
                                                    onClearTelemetry = governanceViewModel::clearTelemetry,
                                                    onDismissError = governanceViewModel::dismissError
                                                )
                                                EvolutionOpsSection(
                                                    state = govState,
                                                    fleetNodeCount = state.serverProfiles.size,
                                                    onProbeFleetQuorum = { policy ->
                                                        governanceViewModel.probeFleetQuorum(state.serverProfiles, policy)
                                                    },
                                                    onRebuildVectorIndex = {
                                                        governanceViewModel.rebuildEncryptedVectorIndex(
                                                            notes = omniState?.notes.orEmpty(),
                                                            nodes = omniState?.graphNodes.orEmpty(),
                                                            playbooks = state.playbooks
                                                        )
                                                    },
                                                    onSearchVectorIndex = governanceViewModel::searchEncryptedVectorIndex,
                                                    onRunChaos = { fault ->
                                                        governanceViewModel.runChaosSimulation(
                                                            fault = fault,
                                                            playbook = state.playbooks.firstOrNull(),
                                                            triggerRules = state.triggerRules
                                                        )
                                                    },
                                                    onInspectHealth = governanceViewModel::inspectDeviceHealth,
                                                    onVerifyMerkleRoot = governanceViewModel::verifyMerkleAuditRoot,
                                                    onExportMerkleBundle = governanceViewModel::exportMerkleProofBundle,
                                                    playbookName = state.playbooks.firstOrNull()?.name,
                                                    onRunQuorumPlaybook = state.playbooks.firstOrNull()?.let { pb ->
                                                        {
                                                            val q = govState.fleetQuorumReport
                                                            val healthy = q?.healthyNodes ?: 0
                                                            val total = q?.totalNodes ?: state.serverProfiles.size
                                                            viewModel.recordSignedAuditEvent(
                                                                event = "quorum_playbook",
                                                                summary = "${pb.name} ($healthy/$total healthy)"
                                                            )
                                                            runPlaybook(pb)
                                                        }
                                                    },
                                                    onToggleVectorAutoSync = governanceViewModel::setVectorAutoSyncEnabled,
                                                    onRunVectorSyncNow = governanceViewModel::runVectorAutoSyncNow,
                                                    onRefreshOfflineVault = governanceViewModel::refreshOfflineVaultSnapshot,
                                                    onGenerateRecoveryKit = { pass ->
                                                        governanceViewModel.generateBackupRecoveryKit(
                                                            escrowPassphrase = pass,
                                                            verificationAnchor = state.serverConfig.host
                                                        )
                                                    },
                                                    onVerifyRecoveryKit = governanceViewModel::verifyRecoveryKitPassphrase,
                                                    onShareRecoveryKit = governanceViewModel::shareRecoveryKit,
                                                    onImportRecoveryKit = { recoveryKitPicker.launch(arrayOf("application/json", "text/*", "*/*")) },
                                                    onRunFleetDoctorSweep = {
                                                        governanceViewModel.runFleetConnectionDoctorSweep(state.serverProfiles)
                                                    }
                                                )
                                            }
                                        }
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
                                        } else com.example.ui.screens.OfflineVaultNotesView(
                                            snapshot = govState.offlineVaultSnapshot,
                                            onRequestSignIn = onRequestSignIn
                                        )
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
                                        } else com.example.ui.screens.OfflineVaultGraphView(
                                            snapshot = govState.offlineVaultSnapshot,
                                            onRequestSignIn = onRequestSignIn
                                        )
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
                                                onClick = { scenarioLibraryInitialTab = ScenarioLibraryTab.PLAYBOOKS },
                                                border = BorderStroke(1.dp, c.warn),
                                                modifier = Modifier.testTag("open_scenario_library_button")
                                            ) {
                                                Text("Scenario Library", color = c.warn)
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
                                                onClick = {
                                                    val mcpFindings = state.lastMcpResult?.outputJson
                                                        ?.let { com.example.domain.SecurityFindingsParser.parseFindings(it) }
                                                        .orEmpty()
                                                    val stix = IncidentBundleHelper.exportStixBundleJson(
                                                        hostLabel = if (state.isLiveConnected) state.serverConfig.host else "Local",
                                                        nodes = omniState?.graphNodes.orEmpty(),
                                                        edges = omniState?.graphEdges.orEmpty(),
                                                        findings = mcpFindings,
                                                        applyPiiMask = piiMaskEnabled
                                                    )
                                                    IncidentBundleHelper.shareTextFile(context, "stix-2.1-bundle.json", stix, "application/json")
                                                        .onSuccess { viewModel.showBanner("Exported STIX 2.1 threat/vulnerability bundle.") }
                                                        .onFailure { viewModel.showBanner("STIX export failed: ${it.message}") }
                                                },
                                                border = BorderStroke(1.dp, c.accent),
                                                modifier = Modifier.testTag("export_stix_bundle_button")
                                            ) {
                                                Text("STIX 2.1", color = c.accent)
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
                                        sessionBufferLineCount = state.sessionBufferLineCount,
                                        sessionStreaming = state.sessionStreaming,
                                        sessionStreamTransport = state.sessionStreamTransport,
                                        auditChainStatus = state.auditChainStatus,
                                        signingKeyFingerprint = state.signingKeyFingerprint,
                                        onGetSigningPublicKeyPem = viewModel::getSigningPublicKeyPem,
                                        onRegisterSigningKey = viewModel::registerDeviceSigningKey,
                                        piiMaskEnabled = piiMaskEnabled,
                                        macros = state.macros,
                                        onAddMacro = viewModel::addMacro,
                                        onDeleteMacro = viewModel::deleteMacro,
                                        onRunMacro = viewModel::runMacro,
                                        onOpenScriptLibrary = { scenarioLibraryInitialTab = ScenarioLibraryTab.SCRIPTS },
                                        onOpenFleetFanOut = { showFleetDialog = true },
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
                                        onCloseSession = viewModel::closePersistentSession,
                                        onToggleSessionStreaming = viewModel::toggleSessionStreaming,
                                        onClearSessionBuffer = viewModel::clearSessionBuffer,
                                        onExplainSessionOutput = if (omniViewModel != null) { output ->
                                            omniViewModel.sendChatMessage(
                                                "Explain any errors or anomalous output in this terminal session and propose safe remediation steps:\n```\n$output\n```"
                                            )
                                            viewModel.selectTab(CommandTab.CHAT)
                                        } else null,
                                        approvalDialogRisk = govState.approvalDialogRisk,
                                        approvalRiskLoading = govState.approvalRiskLoading,
                                        onPrepareApprovalRisk = governanceViewModel::prepareApprovalDialogRisk,
                                        onClearApprovalRisk = governanceViewModel::clearApprovalDialogRisk,
                                        onRecordApprovalOutcome = governanceViewModel::recordApprovalOutcome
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
                                        onApplyPatch = viewModel::applyExactMatchPatch,
                                        onStageFindingFix = { snippet, rem -> viewModel.importPatchSuggestion(snippet, rem) }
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

                if (useTwoPane) {
                    Column(
                        modifier = Modifier
                            .widthIn(min = 270.dp, max = 320.dp)
                            .fillMaxHeight()
                            .background(c.surface)
                            .border(1.dp, c.border)
                            .padding(14.dp)
                            .testTag("tablet_two_pane_sidebar"),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Live Command Sidebar",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = c.accent
                        )
                        CommandCardSurface(accentColor = if (pendingCount > 0) c.warn else c.safe) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = if (state.isLiveConnected) "Host: ${state.serverConfig.host}" else "Preview Mode",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = c.textPrimary
                                )
                                Text(
                                    text = "Pending approvals: $pendingCount · MCP: ${state.mcpComponents.count { it.enabled }} enabled",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = c.textSecondary
                                )
                                Text(
                                    text = "Transport: ${state.hardwareSnapshot.network.primaryTransport} · USB: ${state.hardwareSnapshot.usbDevices.size}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = c.textMuted
                                )
                            }
                        }
                        if (omniViewModel != null) {
                            OutlinedButton(
                                onClick = { showSwarmDialog = true },
                                border = BorderStroke(1.dp, c.accent),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = if (swarmState.isRunning) "Swarm Active (${swarmState.workers.size})" else "Parallel Agent Swarm",
                                    color = c.accent
                                )
                            }
                        }
                        OutlinedButton(
                            onClick = { showFleetDialog = true },
                            border = BorderStroke(1.dp, c.border),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Fleet Fan-Out (${state.serverProfiles.size.coerceAtLeast(1)} hosts)")
                        }
                        Text(
                            text = "Recent Session Events",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = c.textSecondary
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            state.sessionEvents.take(6).forEach { ev ->
                                Text("• ${ev.time}: ${ev.name}", style = MaterialTheme.typography.labelSmall, color = c.textMuted)
                            }
                        }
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
            predictiveRecommendations = state.predictiveRecommendations,
            onExecutePredictive = { rec ->
                showPlaybooksDialog = false
                viewModel.executePredictiveRecommendation(rec)
            },
            onRunPlaybook = runPlaybook,
            onAddPlaybook = viewModel::addPlaybook,
            onDeletePlaybook = viewModel::deletePlaybook,
            onOpenScenarioLibrary = {
                showPlaybooksDialog = false
                scenarioLibraryInitialTab = ScenarioLibraryTab.PLAYBOOKS
            },
            onDismiss = { showPlaybooksDialog = false }
        )
    }
    scenarioLibraryInitialTab?.let { startTab ->
        ScenarioLibraryDialog(
            initialTab = startTab,
            installedPlaybookIds = state.playbooks.map { it.id }.toSet(),
            savedMacroIds = state.macros.map { it.id }.toSet(),
            onRunPlaybook = { pb ->
                scenarioLibraryInitialTab = null
                runPlaybook(pb)
                showPlaybooksDialog = true
            },
            onInstallPlaybook = viewModel::addPlaybook,
            onInstallAllPlaybooks = { viewModel.installScenarioPlaybooks(null) },
            onLoadScriptToTerminal = viewModel::loadCommandScriptToTerminal,
            onSaveScriptAsMacro = viewModel::saveCommandScriptAsMacro,
            onNotify = viewModel::showBanner,
            onDismiss = { scenarioLibraryInitialTab = null }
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
            biometricBoundSigningEnabled = state.biometricBoundSigningEnabled,
            onSaveProfile = viewModel::saveServerProfile,
            onSwitchProfile = viewModel::switchServerProfile,
            onDeleteProfile = viewModel::deleteServerProfile,
            onToggleBackgroundMonitor = viewModel::toggleBackgroundMonitor,
            onToggleBiometricBoundSigning = viewModel::toggleBiometricBoundSigning,
            onDismiss = { viewModel.openSettingsDialog(false) },
            onSaveAndConnect = viewModel::saveAndConnect,
            onPollIntervalChange = viewModel::setPollInterval,
            onDisconnect = viewModel::disconnectServer,
            onClearTokens = viewModel::clearSavedTokens
        )
    }
    if (showSwarmDialog && omniViewModel != null && omniState != null) {
        com.example.ui.screens.MultiAgentSwarmDialog(
            swarmState = swarmState,
            activeProvider = omniState.activeProvider,
            configuredProviders = omniState.configuredProviders,
            onLaunchSwarm = omniViewModel::launchSwarm,
            onCancelWorker = omniViewModel::cancelSwarmWorker,
            onStopAll = omniViewModel::cancelAllSwarm,
            onSaveSynthesisToVault = { title, body ->
                omniViewModel.saveNote(
                    existingId = null,
                    title = title,
                    body = body,
                    tagsRaw = "swarm, synthesis",
                    departmentCode = omniState.abacProfile?.departmentCode ?: "OPS",
                    clearance = SecurityClearance.fromWire(omniState.abacProfile?.securityClearance),
                    source = "swarm"
                )
            },
            onQueueSuggestedCommand = viewModel::queueSuggestedCommand,
            onApplySkill = { skill ->
                omniViewModel.applySkillPreset(skill)
                viewModel.selectTab(CommandTab.CHAT)
            },
            onDismiss = { showSwarmDialog = false }
        )
    }
    if (showFleetDialog) {
        com.example.ui.screens.FleetFanOutDialog(
            profiles = state.serverProfiles,
            activeHost = state.serverConfig.host,
            isRunning = state.isFleetRunning,
            results = state.fleetResults,
            onRunSweep = viewModel::runFleetDiagnosticSweep,
            onDismiss = { showFleetDialog = false }
        )
    }
    if (state.showPreflightDialog) {
        com.example.ui.screens.PreflightSelfCheckDialog(
            report = state.preflightReport,
            isRunning = state.isRunningPreflight,
            onRunChecks = { viewModel.runPreflightSelfCheck() },
            onNotify = viewModel::showBanner,
            onDismiss = viewModel::dismissPreflightDialog
        )
    }
    importedRecoveryKitJson?.let { kitJson ->
        com.example.ui.screens.RecoveryKitImportDialog(
            kitJson = kitJson,
            onDismiss = { importedRecoveryKitJson = null },
            onApplyRecoveredSecret = { recovered ->
                viewModel.saveBackupEncryptionPassphrase(recovered.backupSecret)
                viewModel.showBanner("Recovered backup secret applied (checksum ${recovered.checksumCode}).")
            }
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
