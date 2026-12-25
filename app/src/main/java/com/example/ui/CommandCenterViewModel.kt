package com.example.ui

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AiProviderKeyStore
import com.example.data.BackupAutomationStore
import com.example.data.DevWorkspaceStore
import com.example.data.McpClient
import com.example.data.McpRegistryStore
import com.example.data.ProjectStatusParser
import com.example.data.ServerCommanderClient
import com.example.data.ServerConfigStore
import com.example.domain.BackupAutomationWorker
import com.example.domain.CompressionEngine
import com.example.domain.ExactMatchPatcher
import com.example.domain.GovernanceMonitorWorker
import com.example.domain.NetworkAndUsbDetector
import com.example.domain.PiiMasker
import com.example.domain.TailscaleSecurity
import com.example.model.AllowlistedCommand
import com.example.model.AuditEntry
import com.example.model.BackupAutomationSettings
import com.example.model.BackupRunLog
import com.example.model.BackupTarget
import com.example.model.CommandCardItem
import com.example.model.CommandMacro
import com.example.model.CommandTab
import com.example.model.ConnectionState
import com.example.model.DevSystemPreset
import com.example.model.DiagnosticBaseline
import com.example.model.DiagnosticOutput
import com.example.model.DiffLine
import com.example.model.HardwareConnectionSnapshot
import com.example.model.McpAuthType
import com.example.model.McpComponent
import com.example.model.McpComponentType
import com.example.model.McpInvocationResult
import com.example.model.McpToolDescriptor
import com.example.model.PatchResult
import com.example.model.ProjectStatusSnapshot
import com.example.model.ReplacementPair
import com.example.model.ServerConfig
import com.example.model.ServerLogEntry
import com.example.model.ServerProfile
import com.example.model.SessionEvent
import com.example.model.TerminalJob
import com.example.model.WorkflowPlaybook
import com.example.model.ZlibInspectResult
import com.example.ui.theme.VisualVariation
import com.example.widget.CommandCenterWidgetProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

data class CommandCenterUiState(
    val activeTab: CommandTab = CommandTab.STATUS,
    val filterQuery: String = "",
    val expandedCardIds: Set<String> = emptySet(),
    val detailText: String = "Select a card to inspect its preview. No device actions are performed.",
    val previewLoadedAt: String = "",
    val sessionEvents: List<SessionEvent> = emptyList(),
    val localTailscaleIp: String? = null,
    val statusSnapshot: ProjectStatusSnapshot? = null,
    val statusMessage: String = "No status file loaded.",
    val serverConfig: ServerConfig = ServerConfig(),
    val connectionState: ConnectionState = ConnectionState.Preview,
    val showSettingsDialog: Boolean = false,
    val showVariationPicker: Boolean = false,
    val visualVariation: VisualVariation = VisualVariation.CYBER_CYAN,
    val pollIntervalSeconds: Int = 0,
    val isBusy: Boolean = false,
    val bannerFeedback: String? = null,
    // Actions / Diagnostics
    val lsRelativePath: String = ".",
    val lastDiagnostic: DiagnosticOutput? = null,
    // Jobs / Approvals
    val commandDraft: String = "",
    val commandMode: String = "isolated",
    val commandCwd: String = "",
    val pendingJobs: List<TerminalJob> = emptyList(),
    val localPreviewJobs: List<TerminalJob> = emptyList(),
    val auditEntries: List<AuditEntry> = emptyList(),
    val serverLogs: List<ServerLogEntry> = emptyList(),
    // Persistent Bash session
    val sessionIdDraft: String = "",
    val sessionInputDraft: String = "",
    val sessionStatus: String = "none",
    val sessionOutputBuffer: String = "",
    // Files / Patcher
    val workspacePath: String = "notes.txt",
    val workspaceContent: String = "",
    val workspaceOriginalContent: String = "",
    val workspaceStatus: String = "Load a file from the connected server or pick a local text file to test exact-match patches.",
    val replacements: List<ReplacementPair> = listOf(ReplacementPair(id = 1)),
    val lastPatchResult: PatchResult? = null,
    val diffLines: List<DiffLine> = emptyList(),
    // Saved command macros & ZLIB archive inspector
    val macros: List<CommandMacro> = emptyList(),
    val zlibInspectResult: ZlibInspectResult? = null,
    // Extensible MCP framework
    val mcpComponents: List<McpComponent> = emptyList(),
    val lastMcpResult: McpInvocationResult? = null,
    val mcpBusy: Boolean = false,
    // CLI / Web / Remote Desktop IDE Hub
    val devSystems: List<DevSystemPreset> = emptyList(),
    // Multi-host Tailscale profiles, baselines, playbooks, monitor
    val serverProfiles: List<ServerProfile> = emptyList(),
    val activeProfileId: String? = null,
    val baselines: Map<String, DiagnosticBaseline> = emptyMap(),
    val playbooks: List<WorkflowPlaybook> = emptyList(),
    val playbookExecutionLog: List<String> = emptyList(),
    val backgroundMonitorEnabled: Boolean = false,
    // Network services, USB devices, external drives & automated backups
    val hardwareSnapshot: HardwareConnectionSnapshot = HardwareConnectionSnapshot(),
    val backupTargets: List<BackupTarget> = emptyList(),
    val backupSettings: BackupAutomationSettings = BackupAutomationSettings(),
    val backupHistory: List<BackupRunLog> = emptyList()
) {
    val isLiveConnected: Boolean get() = connectionState is ConnectionState.Connected
}

class CommandCenterViewModel(application: Application) : AndroidViewModel(application) {

    private val configStore = ServerConfigStore(application)
    val providerKeyStore = AiProviderKeyStore(application)
    private val mcpRegistryStore = McpRegistryStore(application)
    private val mcpClient = McpClient()
    private val devWorkspaceStore = DevWorkspaceStore(application)
    private val backupStore = BackupAutomationStore(application)
    private val client = ServerCommanderClient()
    private var nextReplacementId = 2
    private var pollingJob: Job? = null

    private val _uiState = MutableStateFlow(loadInitialUiState(application))
    val uiState: StateFlow<CommandCenterUiState> = _uiState.asStateFlow()

    private fun loadInitialUiState(app: Application): CommandCenterUiState {
        val cfg = configStore.load()
        return CommandCenterUiState(
            previewLoadedAt = formatNow(),
            serverConfig = cfg,
            localTailscaleIp = TailscaleSecurity.detectLocalTailscaleIPv4(),
            visualVariation = VisualVariation.fromId(configStore.loadVariation()),
            pollIntervalSeconds = configStore.loadPollIntervalSeconds(),
            macros = providerKeyStore.loadMacros(),
            mcpComponents = mcpRegistryStore.loadComponents(cfg.baseUrl),
            devSystems = devWorkspaceStore.loadSystems(),
            serverProfiles = configStore.loadProfiles(),
            activeProfileId = configStore.loadActiveProfileId(),
            baselines = configStore.loadBaselines(),
            playbooks = configStore.loadPlaybooks(),
            backgroundMonitorEnabled = configStore.isBackgroundMonitorEnabled(),
            hardwareSnapshot = NetworkAndUsbDetector.inspectAll(app),
            backupTargets = backupStore.loadTargets(),
            backupSettings = backupStore.loadSettings(),
            backupHistory = backupStore.loadHistory()
        )
    }

    init {
        recordEvent("Preview initialized (Android Automation - AI Studio)")
        loadBundledSnapshot(silent = true)
        pushWidgetSummary()
    }

    fun selectTab(tab: CommandTab) {
        _uiState.update { current ->
            if (current.activeTab == tab) current
            else current.copy(
                activeTab = tab,
                filterQuery = "",
                detailText = if (current.isLiveConnected) {
                    "Connected to ${current.serverConfig.baseUrl}. Select a card to inspect details."
                } else {
                    "Select a card to inspect its preview. No device actions are performed."
                }
            )
        }
    }

    fun updateFilter(query: String) {
        _uiState.update { it.copy(filterQuery = query) }
    }

    fun toggleCard(item: CommandCardItem) {
        _uiState.update { current ->
            val wasExpanded = item.id in current.expandedCardIds
            val updated = if (wasExpanded) {
                current.expandedCardIds - item.id
            } else {
                current.expandedCardIds + item.id
            }
            val eventLabel = "${item.title} ${if (wasExpanded) "closed" else "opened"}"
            val events = prependEvent(current.sessionEvents, eventLabel)
            current.copy(
                expandedCardIds = updated,
                sessionEvents = events,
                detailText = if (item.isActivityLog) {
                    events.joinToString("\n") { "${it.time} — ${it.name}" }.ifEmpty { "No session activity yet." }
                } else {
                    item.detail
                }
            )
        }
    }

    fun cardsForTab(state: CommandCenterUiState): List<CommandCardItem> {
        val loaded = state.previewLoadedAt
        val isLive = state.isLiveConnected
        val tailnetLabel = state.localTailscaleIp ?: "Not detected"
        val items = when (state.activeTab) {
            CommandTab.STATUS -> listOf(
                CommandCardItem(
                    id = "status_edition",
                    title = "AI Studio edition",
                    status = "v1.3.0-ai-studio",
                    subtitle = "runixlabsai/android-automation",
                    detail = "Android Automation - AI Studio v1.3.0-ai-studio.\nNative Kotlin & Jetpack Compose rewrite preserving the Command Center, project-status loader, Tailscale security gate, terminal approval workflow, and safe exact-match file patching."
                ),
                CommandCardItem(
                    id = "status_tailscale",
                    title = "Tailscale interface",
                    status = if (state.localTailscaleIp != null) "Detected: $tailnetLabel" else "Not detected",
                    subtitle = "100.64.0.0/10 check · $loaded",
                    detail = if (state.localTailscaleIp != null) {
                        "Local device Tailscale IPv4 detected: $tailnetLabel. Ready to bind or connect to your tailnet Server Commander endpoint."
                    } else {
                        "No local 100.64.0.0/10 IPv4 interface was detected on this device. Connect Tailscale or use 127.0.0.1 for local-only testing."
                    }
                ),
                CommandCardItem(
                    id = "status_termux",
                    title = "Termux",
                    status = if (isLive) "Connected" else "Not checked",
                    subtitle = if (isLive) state.serverConfig.baseUrl else "preview loaded $loaded",
                    detail = if (isLive) {
                        "Termux Server Commander API reachable at ${state.serverConfig.baseUrl}."
                    } else {
                        "Termux — Not checked. Simulated status only. Connect via Server Settings to verify live runtime status."
                    }
                ),
                CommandCardItem(
                    id = "status_ubuntu",
                    title = "Ubuntu",
                    status = "Not checked",
                    subtitle = "preview loaded $loaded",
                    detail = "Ubuntu — Not checked. Simulated status only. No runtime check has been performed."
                ),
                CommandCardItem(
                    id = "status_mcp",
                    title = "MCP server",
                    status = state.statusSnapshot?.components?.firstOrNull { it.key == "mcp" }?.status ?: "Not checked",
                    subtitle = if (isLive) "/mcp bearer auth" else "preview loaded $loaded",
                    detail = "MCP server exposes 9 read-only & request-queuing tools over stdio and /mcp HTTP. No MCP tool can approve terminal commands."
                ),
                CommandCardItem(
                    id = "status_backups",
                    title = "Local backups",
                    status = state.statusSnapshot?.components?.firstOrNull { it.key == "backups" }?.status ?: "Not checked",
                    subtitle = "Phone ZIP & USB 1",
                    detail = "Local backups — Phone local ZIP and USB 1 destinations planned; cloud backups deferred."
                )
            )
            CommandTab.CHAT -> listOf(
                CommandCardItem(
                    id = "chat_engine",
                    title = "Gemini orchestration",
                    status = "Firebase AI Logic",
                    subtitle = "gemini-4-hydrogen + fallback",
                    detail = "Multi-turn streaming chat with optional Notes Vault & Knowledge Graph RAG context and client-side PII masking."
                ),
                CommandCardItem(
                    id = "chat_workspace",
                    title = "Google Workspace Hub",
                    status = "Native intents",
                    subtitle = "Drive · Calendar · Mail",
                    detail = "Opens Google Workspace apps directly via zero-permission Android intents with extracted summaries and action items."
                )
            )
            CommandTab.VAULT -> listOf(
                CommandCardItem(
                    id = "vault_notes",
                    title = "Notes Vault & Graph",
                    status = "Firestore ABAC",
                    subtitle = "Per-user isolated sync",
                    detail = "Notes, Agent Studio personas, Batch Extraction records, and Knowledge Graph nodes/edges are strictly isolated under your signed-in account."
                ),
                CommandCardItem(
                    id = "vault_compress",
                    title = "ZLIB DEFLATE Engine",
                    status = "Lossless ready",
                    subtitle = "java.util.zip",
                    detail = "Compresses exported logs, notes, and extraction bundles with real byte-savings metrics and safe bounded decompression."
                )
            )
            CommandTab.JOBS -> {
                val pendingCount = if (isLive) state.pendingJobs.size else state.localPreviewJobs.count { it.status == "pending_approval" }
                listOf(
                    CommandCardItem(
                        id = "jobs_running",
                        title = "Pending approvals",
                        status = if (isLive) "$pendingCount awaiting local approval" else "Sample: $pendingCount queued",
                        subtitle = "Hybrid terminal gate",
                        detail = if (isLive) {
                            "$pendingCount terminal request(s) awaiting explicit local approval via X-SC-Approval-Token."
                        } else {
                            "Offline approval simulator active. Queue a command below to verify safe vs high-risk detection rules."
                        }
                    ),
                    CommandCardItem(
                        id = "jobs_history",
                        title = "Job history",
                        status = if (isLive) "${state.auditEntries.size} audit entries" else "Sample: preview initialized",
                        subtitle = "terminal-audit.jsonl",
                        detail = "Append-only JSONL audit records track requested, started, approved, rejected, completed, timed_out, and revoked events."
                    ),
                    CommandCardItem(
                        id = "jobs_activity",
                        title = "Preview activity",
                        status = "This app session (${state.sessionEvents.size})",
                        subtitle = "Tap to inspect recent actions",
                        detail = state.sessionEvents.joinToString("\n") { "${it.time} — ${it.name}" },
                        isActivityLog = true
                    )
                )
            }
            CommandTab.FILES -> listOf(
                CommandCardItem(
                    id = "files_termux",
                    title = "Termux project",
                    status = if (isLive) "Connected" else "Local picker ready",
                    subtitle = "Bounded workspace root",
                    detail = "File access is strictly restricted to the configured workspace directory. Traversal, symlinks escaping root, .git, node_modules, state, and secret-like names are blocked."
                )
            )
        }
        val query = state.filterQuery.trim().lowercase()
        return if (query.isEmpty()) items else items.filter {
            ("${it.title} ${it.status} ${it.subtitle}").lowercase().contains(query)
        }
    }

    fun refreshLocalAndLive() {
        val detected = TailscaleSecurity.detectLocalTailscaleIPv4()
        _uiState.update { it.copy(localTailscaleIp = detected) }
        recordEvent("Refreshed tailnet check (${detected ?: "none"})")
        if (_uiState.value.isLiveConnected) {
            refreshLiveData()
        }
    }

    fun loadBundledSnapshot(silent: Boolean = false) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val raw = getApplication<Application>().assets.open("project-status.json")
                        .bufferedReader(Charsets.UTF_8).use { it.readText() }
                    ProjectStatusParser.parse(
                        rawText = raw,
                        sizeBytes = raw.toByteArray(Charsets.UTF_8).size.toLong(),
                        sourceLabel = "Bundled v1.3.0-ai-studio snapshot"
                    ).getOrThrow()
                }
            }
            result.onSuccess { snapshot ->
                _uiState.update {
                    it.copy(
                        statusSnapshot = snapshot,
                        statusMessage = "Snapshot: ${snapshot.updatedAt} (${snapshot.sourceLabel})"
                    )
                }
                if (!silent) recordEvent("Loaded bundled project-status.json snapshot")
            }.onFailure { err ->
                _uiState.update {
                    it.copy(statusMessage = "Unable to load status: ${err.message}")
                }
            }
        }
    }

    fun loadStatusJsonFromUri(uri: Uri) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val resolver = getApplication<Application>().contentResolver
                    val displayName = resolveDisplayName(uri) ?: "project-status.json"
                    val bytes = resolver.openInputStream(uri)?.use { stream ->
                        TailscaleSecurity.readBoundedBytes(stream, TailscaleSecurity.MAX_STATUS_FILE_BYTES)
                    } ?: throw IllegalArgumentException("Could not open selected file.")
                    val text = bytes.toString(Charsets.UTF_8)
                    ProjectStatusParser.parse(text, bytes.size.toLong(), displayName).getOrThrow()
                }
            }
            result.onSuccess { snapshot ->
                _uiState.update {
                    it.copy(
                        statusSnapshot = snapshot,
                        statusMessage = "Snapshot: ${snapshot.updatedAt} (${snapshot.sourceLabel})"
                    )
                }
                recordEvent("Loaded status JSON: ${snapshot.sourceLabel}")
            }.onFailure { err ->
                _uiState.update {
                    it.copy(statusMessage = "Unable to load status: ${err.message}")
                }
                recordEvent("Status JSON load failed")
            }
        }
    }

    fun openSettingsDialog(show: Boolean) {
        _uiState.update {
            it.copy(
                showSettingsDialog = show,
                localTailscaleIp = if (show) TailscaleSecurity.detectLocalTailscaleIPv4() else it.localTailscaleIp
            )
        }
    }

    fun openVariationPicker(show: Boolean) {
        _uiState.update { it.copy(showVariationPicker = show) }
    }

    fun selectVariation(variation: VisualVariation) {
        configStore.saveVariation(variation.id)
        _uiState.update {
            it.copy(
                visualVariation = variation,
                bannerFeedback = "Theme switched to ${variation.displayName}."
            )
        }
        recordEvent("Switched visual style: ${variation.displayName}")
    }

    fun saveAndConnect(config: ServerConfig) {
        configStore.save(config)
        _uiState.update {
            it.copy(
                serverConfig = config,
                connectionState = ConnectionState.Connecting,
                bannerFeedback = null
            )
        }
        viewModelScope.launch {
            val result = client.fetchCapabilities(config)
            result.onSuccess { caps ->
                _uiState.update {
                    it.copy(
                        connectionState = ConnectionState.Connected(config.baseUrl, caps),
                        showSettingsDialog = false,
                        bannerFeedback = "Connected to ${config.baseUrl}"
                    )
                }
                recordEvent("Connected to ${config.baseUrl}")
                refreshLiveData()
                restartPollingLoop()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        connectionState = ConnectionState.Error(err.message ?: "Connection failed"),
                        bannerFeedback = "Connection failed: ${err.message}"
                    )
                }
                recordEvent("Connection failed: ${err.message}")
            }
        }
    }

    fun setPollInterval(seconds: Int) {
        val sanitized = if (seconds in setOf(0, 15, 30)) seconds else 0
        configStore.savePollIntervalSeconds(sanitized)
        _uiState.update {
            it.copy(
                pollIntervalSeconds = sanitized,
                bannerFeedback = if (sanitized == 0) "Auto-refresh turned off." else "Auto-refresh set to every ${sanitized}s."
            )
        }
        restartPollingLoop()
    }

    private fun restartPollingLoop() {
        pollingJob?.cancel()
        val interval = _uiState.value.pollIntervalSeconds
        if (interval <= 0 || !_uiState.value.isLiveConnected) return
        pollingJob = viewModelScope.launch {
            while (isActive && _uiState.value.isLiveConnected && _uiState.value.pollIntervalSeconds > 0) {
                delay(_uiState.value.pollIntervalSeconds * 1000L)
                if (_uiState.value.isLiveConnected && !_uiState.value.isBusy) {
                    refreshLiveData()
                }
            }
        }
    }

    override fun onCleared() {
        pollingJob?.cancel()
        super.onCleared()
    }

    fun disconnectServer() {
        pollingJob?.cancel()
        _uiState.update {
            it.copy(
                connectionState = ConnectionState.Preview,
                pendingJobs = emptyList(),
                auditEntries = emptyList(),
                serverLogs = emptyList(),
                sessionStatus = "none",
                showSettingsDialog = false,
                bannerFeedback = "Returned to Preview mode."
            )
        }
        recordEvent("Disconnected — Preview mode")
    }

    fun clearSavedTokens() {
        configStore.clearTokens()
        _uiState.update {
            it.copy(
                serverConfig = it.serverConfig.copy(authToken = "", approvalToken = ""),
                connectionState = ConnectionState.Preview,
                bannerFeedback = "Saved tokens cleared from device storage."
            )
        }
        recordEvent("Cleared saved tokens")
    }

    fun dismissBanner() {
        _uiState.update { it.copy(bannerFeedback = null) }
    }

    fun refreshLiveData() {
        val cfg = _uiState.value.serverConfig
        if (!_uiState.value.isLiveConnected) return
        _uiState.update { it.copy(isBusy = true) }
        viewModelScope.launch {
            val pending = client.fetchPendingRequests(cfg)
            val audit = client.fetchAudit(cfg)
            val logs = client.fetchLogs(cfg)
            val firstError = listOfNotNull(
                pending.exceptionOrNull(),
                audit.exceptionOrNull(),
                logs.exceptionOrNull()
            ).firstOrNull()
            val authFailed = firstError is ServerCommanderClient.HttpStatusException &&
                firstError.statusCode in setOf(401, 403)
            _uiState.update { current ->
                current.copy(
                    isBusy = false,
                    pendingJobs = pending.getOrElse { current.pendingJobs },
                    auditEntries = audit.getOrElse { current.auditEntries },
                    serverLogs = logs.getOrElse { current.serverLogs },
                    connectionState = if (authFailed) {
                        ConnectionState.Error("Authentication rejected (${firstError?.message}). Check bearer token.")
                    } else current.connectionState,
                    bannerFeedback = if (firstError != null) {
                        "Refresh warning: ${firstError.message}"
                    } else current.bannerFeedback
                )
            }
            if (firstError != null) {
                recordEvent("Refresh error: ${firstError.message}")
            }
        }
    }

    fun updateLsPath(path: String) {
        _uiState.update { it.copy(lsRelativePath = path) }
    }

    fun runDiagnosticCommand(command: AllowlistedCommand) {
        val state = _uiState.value
        if (!state.isLiveConnected) {
            _uiState.update {
                it.copy(bannerFeedback = "Connect to your Tailscale server in Settings to execute '${command.wireName}'.")
            }
            return
        }
        _uiState.update { it.copy(isBusy = true, bannerFeedback = null) }
        viewModelScope.launch {
            val result = client.runDiagnostic(state.serverConfig, command, state.lsRelativePath)
            result.onSuccess { output ->
                _uiState.update { it.copy(isBusy = false, lastDiagnostic = output) }
                recordEvent("Ran diagnostic: ${command.wireName} (exit ${output.exitCode})")
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, bannerFeedback = "Diagnostic error: ${err.message}") }
            }
        }
    }

    fun updateCommandDraft(value: String) {
        _uiState.update { it.copy(commandDraft = value) }
    }

    fun updateCommandMode(mode: String) {
        _uiState.update { it.copy(commandMode = mode) }
    }

    fun updateCommandCwd(cwd: String) {
        _uiState.update { it.copy(commandCwd = cwd) }
    }

    fun submitTerminalRequest() {
        val state = _uiState.value
        val cmd = state.commandDraft.trim()
        if (cmd.isEmpty()) {
            _uiState.update { it.copy(bannerFeedback = "Enter a command first.") }
            return
        }
        if (cmd.length > TailscaleSecurity.MAX_COMMAND_LENGTH) {
            _uiState.update { it.copy(bannerFeedback = "Command exceeds 8000 characters.") }
            return
        }
        if (!state.isLiveConnected) {
            val auto = TailscaleSecurity.isAutomaticSafeCommand(cmd, state.commandMode)
            val highRisk = TailscaleSecurity.isHighRiskCommand(cmd)
            val simJob = TerminalJob(
                id = "preview-${UUID.randomUUID().toString().take(8)}",
                command = cmd,
                mode = state.commandMode,
                cwd = state.commandCwd.ifBlank { "\$HOME/workspace" },
                status = if (auto) "auto_safe_preview" else "pending_approval",
                createdAt = formatNow(),
                automatic = auto,
                highRisk = highRisk
            )
            _uiState.update {
                it.copy(
                    commandDraft = "",
                    localPreviewJobs = listOf(simJob) + it.localPreviewJobs,
                    bannerFeedback = if (auto) {
                        "Preview check: exact SAFE command (would auto-run when connected)."
                    } else if (highRisk) {
                        "Preview check: HIGH RISK pattern flagged — requires 'APPROVE HIGH RISK'."
                    } else {
                        "Preview check: queued locally — requires 'APPROVE'."
                    }
                )
            }
            recordEvent("Preview terminal check: ${if (highRisk) "HIGH RISK" else if (auto) "SAFE" else "STANDARD"}")
            return
        }

        _uiState.update { it.copy(isBusy = true, bannerFeedback = null) }
        viewModelScope.launch {
            val res = client.createTerminalRequest(
                state.serverConfig,
                cmd,
                state.commandMode,
                state.commandCwd.ifBlank { null }
            )
            res.onSuccess { job ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        commandDraft = "",
                        bannerFeedback = "Request ${job.id.take(8)} status: ${job.status}"
                    )
                }
                recordEvent("Queued terminal request ${job.id.take(8)}")
                refreshLiveData()
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, bannerFeedback = "Request failed: ${err.message}") }
            }
        }
    }

    fun approveJob(job: TerminalJob) {
        val state = _uiState.value
        if (!state.isLiveConnected) {
            _uiState.update { current ->
                current.copy(
                    localPreviewJobs = current.localPreviewJobs.map {
                        if (it.id == job.id) it.copy(status = "approved_preview") else it
                    },
                    bannerFeedback = "Preview approval recorded (no command executed)."
                )
            }
            recordEvent("Preview approved ${job.id}")
            return
        }
        _uiState.update { it.copy(isBusy = true, bannerFeedback = null) }
        viewModelScope.launch {
            val res = client.approveRequest(state.serverConfig, job.id)
            res.onSuccess { updated ->
                _uiState.update { it.copy(isBusy = false, bannerFeedback = "Approved ${updated.id.take(8)}: ${updated.status}") }
                recordEvent("Approved request ${updated.id.take(8)}")
                refreshLiveData()
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, bannerFeedback = "Approval failed: ${err.message}") }
            }
        }
    }

    fun rejectJob(job: TerminalJob, reason: String) {
        val state = _uiState.value
        if (!state.isLiveConnected) {
            _uiState.update { current ->
                current.copy(
                    localPreviewJobs = current.localPreviewJobs.map {
                        if (it.id == job.id) it.copy(status = "rejected", stderr = reason) else it
                    },
                    bannerFeedback = "Preview request rejected."
                )
            }
            recordEvent("Preview rejected ${job.id}")
            return
        }
        _uiState.update { it.copy(isBusy = true, bannerFeedback = null) }
        viewModelScope.launch {
            val res = client.rejectRequest(state.serverConfig, job.id, reason)
            res.onSuccess {
                _uiState.update { it.copy(isBusy = false, bannerFeedback = "Rejected ${job.id.take(8)}") }
                recordEvent("Rejected request ${job.id.take(8)}")
                refreshLiveData()
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, bannerFeedback = "Reject failed: ${err.message}") }
            }
        }
    }

    fun revokeAllJobs() {
        val state = _uiState.value
        if (!state.isLiveConnected) {
            _uiState.update { current ->
                current.copy(
                    localPreviewJobs = current.localPreviewJobs.map {
                        if (it.status == "pending_approval") it.copy(status = "revoked") else it
                    },
                    bannerFeedback = "All preview queued requests revoked."
                )
            }
            recordEvent("Revoked all preview jobs")
            return
        }
        _uiState.update { it.copy(isBusy = true, bannerFeedback = null) }
        viewModelScope.launch {
            client.revokeAll(state.serverConfig).onSuccess {
                _uiState.update { it.copy(isBusy = false, bannerFeedback = "All active terminal jobs and sessions revoked.") }
                recordEvent("REVOKE ALL executed")
                refreshLiveData()
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, bannerFeedback = "Revoke all failed: ${err.message}") }
            }
        }
    }

    // Persistent Bash session controls
    fun updateSessionIdDraft(value: String) {
        _uiState.update { it.copy(sessionIdDraft = value) }
    }

    fun updateSessionInputDraft(value: String) {
        _uiState.update { it.copy(sessionInputDraft = value) }
    }

    fun sendPersistentInput() {
        val state = _uiState.value
        val sid = state.sessionIdDraft.trim()
        val input = state.sessionInputDraft.trim()
        if (sid.isEmpty() || input.isEmpty()) {
            _uiState.update { it.copy(bannerFeedback = "Enter both a session ID and input command.") }
            return
        }
        if (!state.isLiveConnected) {
            val highRisk = TailscaleSecurity.isHighRiskCommand(input)
            val simJob = TerminalJob(
                id = "sess-${UUID.randomUUID().toString().take(8)}",
                command = input,
                mode = "session-input",
                cwd = "session:$sid",
                status = "pending_approval",
                createdAt = formatNow(),
                highRisk = highRisk,
                sessionId = sid
            )
            _uiState.update {
                it.copy(
                    sessionInputDraft = "",
                    localPreviewJobs = listOf(simJob) + it.localPreviewJobs,
                    bannerFeedback = "Preview: session input queued for approval (${if (highRisk) "HIGH RISK" else "standard"})."
                )
            }
            return
        }
        _uiState.update { it.copy(isBusy = true, bannerFeedback = null) }
        viewModelScope.launch {
            client.sendSessionInput(state.serverConfig, sid, input).onSuccess { job ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        sessionInputDraft = "",
                        bannerFeedback = "Session input ${job.id.take(8)} awaiting local approval."
                    )
                }
                recordEvent("Queued session input ${job.id.take(8)}")
                refreshLiveData()
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, bannerFeedback = "Session input failed: ${err.message}") }
            }
        }
    }

    fun refreshPersistentSession() {
        val state = _uiState.value
        val sid = state.sessionIdDraft.trim()
        if (sid.isEmpty()) {
            _uiState.update { it.copy(bannerFeedback = "Enter a session ID first.") }
            return
        }
        if (!state.isLiveConnected) {
            _uiState.update { it.copy(bannerFeedback = "Connect to your Tailscale server to read live session output.") }
            return
        }
        _uiState.update { it.copy(isBusy = true) }
        viewModelScope.launch {
            client.readSessionOutput(state.serverConfig, sid).onSuccess { info ->
                _uiState.update {
                    val combined = (it.sessionOutputBuffer + info.output).takeLast(12_000)
                    it.copy(
                        isBusy = false,
                        sessionStatus = info.status,
                        sessionOutputBuffer = combined
                    )
                }
                recordEvent("Read session $sid (${info.status})")
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, bannerFeedback = "Session read failed: ${err.message}") }
            }
        }
    }

    fun closePersistentSession() {
        val state = _uiState.value
        val sid = state.sessionIdDraft.trim()
        if (sid.isEmpty() || !state.isLiveConnected) return
        _uiState.update { it.copy(isBusy = true) }
        viewModelScope.launch {
            client.closeSession(state.serverConfig, sid).onSuccess { closed ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        sessionStatus = if (closed) "closed" else it.sessionStatus,
                        bannerFeedback = if (closed) "Session $sid closed." else "Session $sid was not active."
                    )
                }
                recordEvent("Closed session $sid")
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, bannerFeedback = "Close session failed: ${err.message}") }
            }
        }
    }

    // Files / Exact-Match Patcher
    fun updateWorkspacePath(path: String) {
        _uiState.update { it.copy(workspacePath = path) }
    }

    fun loadWorkspaceFileFromServer() {
        val state = _uiState.value
        val pathErr = TailscaleSecurity.validateRelativeWorkspacePath(state.workspacePath)
        if (pathErr != null) {
            _uiState.update { it.copy(workspaceStatus = "Blocked: $pathErr") }
            return
        }
        if (!state.isLiveConnected) {
            _uiState.update {
                it.copy(workspaceStatus = "Not connected. Connect your Tailscale server in Settings, or pick a local text file below.")
            }
            return
        }
        _uiState.update { it.copy(isBusy = true) }
        viewModelScope.launch {
            client.readWorkspaceFile(state.serverConfig, state.workspacePath).onSuccess { content ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        workspaceContent = content,
                        workspaceOriginalContent = content,
                        workspaceStatus = "Loaded '${state.workspacePath.trim()}' (${content.length} chars) from server.",
                        lastPatchResult = null
                    )
                }
                recordEvent("Read workspace file: ${state.workspacePath.trim()}")
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isBusy = false, workspaceStatus = "Read failed: ${err.message}")
                }
            }
        }
    }

    fun loadLocalWorkspaceText(uri: Uri) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val resolver = getApplication<Application>().contentResolver
                    val name = resolveDisplayName(uri) ?: "local-file.txt"
                    val bytes = resolver.openInputStream(uri)?.use { stream ->
                        TailscaleSecurity.readBoundedBytes(stream, TailscaleSecurity.MAX_WORKSPACE_FILE_BYTES.toLong())
                    } ?: throw IllegalArgumentException("Could not open selected file.")
                    name to bytes.toString(Charsets.UTF_8)
                }
            }
            result.onSuccess { (name, content) ->
                _uiState.update {
                    it.copy(
                        workspacePath = name,
                        workspaceContent = content,
                        workspaceOriginalContent = content,
                        workspaceStatus = "Loaded local file '$name' (${content.length} chars) for exact-match patch preview.",
                        lastPatchResult = null
                    )
                }
                recordEvent("Loaded local file: $name")
            }.onFailure { err ->
                _uiState.update { it.copy(workspaceStatus = "Load failed: ${err.message}") }
            }
        }
    }

    fun revertWorkspaceChanges() {
        _uiState.update { current ->
            if (current.workspaceOriginalContent.isEmpty() && current.workspaceContent.isEmpty()) current
            else current.copy(
                workspaceContent = current.workspaceOriginalContent,
                lastPatchResult = null,
                diffLines = emptyList(),
                workspaceStatus = "Reverted to loaded original content."
            )
        }
        recordEvent("Reverted local workspace preview")
    }

    fun savePatchedFileToUri(uri: Uri) {
        val content = _uiState.value.workspaceContent
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val out = getApplication<Application>().contentResolver.openOutputStream(uri)
                        ?: throw IllegalStateException("Could not open destination file for writing.")
                    out.use { it.write(content.toByteArray(Charsets.UTF_8)) }
                }
            }
            result.onSuccess {
                _uiState.update {
                    it.copy(
                        workspaceStatus = "Saved file (${content.length} chars) to selected location.",
                        bannerFeedback = "Exported patched file."
                    )
                }
                recordEvent("Exported workspace file")
            }.onFailure { err ->
                _uiState.update {
                    it.copy(workspaceStatus = "Save failed: ${err.message}")
                }
            }
        }
    }

    fun addReplacementRow() {
        _uiState.update {
            if (it.replacements.size >= 50) it
            else it.copy(replacements = it.replacements + ReplacementPair(id = nextReplacementId++))
        }
    }

    fun removeReplacementRow(id: Int) {
        _uiState.update {
            val kept = it.replacements.filterNot { row -> row.id == id }
            it.copy(replacements = if (kept.isEmpty()) listOf(ReplacementPair(id = nextReplacementId++)) else kept)
        }
    }

    fun updateReplacement(id: Int, original: String? = null, replacement: String? = null) {
        _uiState.update { current ->
            current.copy(
                replacements = current.replacements.map { row ->
                    if (row.id == id) {
                        row.copy(
                            originalText = original ?: row.originalText,
                            replacementText = replacement ?: row.replacementText
                        )
                    } else row
                }
            )
        }
    }

    fun applyExactMatchPatch() {
        val state = _uiState.value
        val pathErr = TailscaleSecurity.validateRelativeWorkspacePath(state.workspacePath)
        if (pathErr != null) {
            _uiState.update { it.copy(workspaceStatus = "Blocked: $pathErr") }
            return
        }
        val localCheck = ExactMatchPatcher.applyReplacements(state.workspaceContent, state.replacements)
        if (!localCheck.success) {
            _uiState.update {
                it.copy(
                    lastPatchResult = localCheck,
                    workspaceStatus = "No changes written: ${localCheck.problems.size} replacement problem(s) found."
                )
            }
            recordEvent("Patch rejected (ambiguous/missing match)")
            return
        }

        if (!state.isLiveConnected) {
            val diff = ExactMatchPatcher.computeLineDiff(state.workspaceOriginalContent, localCheck.updatedContent)
            _uiState.update {
                it.copy(
                    workspaceContent = localCheck.updatedContent,
                    lastPatchResult = localCheck,
                    diffLines = diff,
                    workspaceStatus = "Local preview patch applied (${localCheck.appliedCount} replacement(s)). Export or connect server to save."
                )
            }
            recordEvent("Local preview patch applied")
            return
        }

        _uiState.update { it.copy(isBusy = true) }
        viewModelScope.launch {
            client.patchWorkspaceFile(state.serverConfig, state.workspacePath, state.replacements)
                .onSuccess { updated ->
                    val diff = ExactMatchPatcher.computeLineDiff(state.workspaceOriginalContent, updated)
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            workspaceContent = updated,
                            workspaceOriginalContent = updated,
                            lastPatchResult = localCheck,
                            diffLines = diff,
                            workspaceStatus = "Remote file '${state.workspacePath.trim()}' updated atomically."
                        )
                    }
                    recordEvent("Patched remote file: ${state.workspacePath.trim()}")
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            workspaceStatus = "Remote patch failed (no changes written): ${err.message}"
                        )
                    }
                }
        }
    }

    fun showBanner(message: String) {
        _uiState.update { it.copy(bannerFeedback = message) }
    }

    fun exportCompressedTextToUri(uri: Uri, label: String, rawText: String, applyPiiMask: Boolean) {
        if (rawText.isBlank()) {
            showBanner("Nothing to compress for $label.")
            return
        }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val prepared = if (applyPiiMask) PiiMasker.mask(rawText) else null
                    val finalText = prepared?.maskedText ?: rawText
                    val stats = CompressionEngine.compressText(finalText)
                    val out = getApplication<Application>().contentResolver.openOutputStream(uri)
                        ?: error("Could not open destination file.")
                    out.use { it.write(stats.compressedBytes) }
                    stats to (prepared?.redactionCount ?: 0)
                }
            }
            result.onSuccess { (stats, maskedCount) ->
                val piiNote = if (applyPiiMask) " · $maskedCount PII masked" else ""
                showBanner("Saved ZLIB $label: ${stats.summaryLabel()}$piiNote")
                recordEvent("Exported ZLIB $label (${stats.summaryLabel()})")
            }.onFailure { err ->
                showBanner("ZLIB export failed: ${err.message}")
            }
        }
    }

    fun inspectZlibFromUri(uri: Uri) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val resolver = getApplication<Application>().contentResolver
                    val name = resolveDisplayName(uri) ?: "archive.zlib"
                    val compressed = resolver.openInputStream(uri)?.use { stream ->
                        TailscaleSecurity.readBoundedBytes(stream, 2L * 1024L * 1024L)
                    } ?: error("Could not open selected archive.")
                    val text = CompressionEngine.decompressToText(compressed)
                    ZlibInspectResult(
                        fileName = name,
                        originalBytes = compressed.size,
                        decompressedBytes = text.toByteArray(Charsets.UTF_8).size,
                        textContent = text
                    )
                }
            }
            result.onSuccess { inspected ->
                _uiState.update { it.copy(zlibInspectResult = inspected) }
                recordEvent("Inspected ZLIB archive: ${inspected.fileName}")
            }.onFailure { err ->
                showBanner("Invalid or corrupt .zlib archive: ${err.message}")
            }
        }
    }

    fun dismissZlibInspector() {
        _uiState.update { it.copy(zlibInspectResult = null) }
    }

    // --- Saved Command Macros ---

    fun addMacro(label: String, command: String, mode: String) {
        val cleanLabel = label.trim().take(32)
        val cleanCmd = command.trim().take(TailscaleSecurity.MAX_COMMAND_LENGTH)
        if (cleanLabel.isEmpty() || cleanCmd.isEmpty()) return
        val updated = (_uiState.value.macros + CommandMacro(UUID.randomUUID().toString(), cleanLabel, cleanCmd, mode)).take(30)
        providerKeyStore.saveMacros(updated)
        _uiState.update { it.copy(macros = updated, bannerFeedback = "Saved macro '$cleanLabel'.") }
        recordEvent("Saved macro: $cleanLabel")
    }

    fun deleteMacro(macroId: String) {
        val updated = _uiState.value.macros.filterNot { it.id == macroId }
        providerKeyStore.saveMacros(updated)
        _uiState.update { it.copy(macros = updated, bannerFeedback = "Removed macro.") }
    }

    fun runMacro(macro: CommandMacro) {
        _uiState.update {
            it.copy(
                commandDraft = macro.command,
                commandMode = macro.mode,
                bannerFeedback = "Loaded macro '${macro.label}' into Governance Terminal."
            )
        }
    }

    // --- AI-to-Action Bridge ---

    fun queueSuggestedCommand(command: String) {
        val clean = command.trim().take(TailscaleSecurity.MAX_COMMAND_LENGTH)
        if (clean.isEmpty()) return
        _uiState.update {
            it.copy(
                activeTab = CommandTab.JOBS,
                commandDraft = clean,
                bannerFeedback = "Loaded AI-suggested command into Governance Terminal."
            )
        }
        recordEvent("Bridged AI command to Governance Terminal")
    }

    fun importPatchSuggestion(original: String, replacement: String) {
        _uiState.update { current ->
            val updatedRow = ReplacementPair(
                id = nextReplacementId++,
                originalText = original,
                replacementText = replacement
            )
            current.copy(
                activeTab = CommandTab.FILES,
                replacements = listOf(updatedRow) + current.replacements.filter { it.originalText.isNotBlank() || it.replacementText.isNotBlank() },
                bannerFeedback = "Imported AI suggestion into Exact-Match Patcher."
            )
        }
        recordEvent("Bridged AI snippet to Patcher")
    }

    fun loadTextFromUriIntoCallback(uri: Uri, onLoaded: (title: String, content: String) -> Unit) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val resolver = getApplication<Application>().contentResolver
                    val name = resolveDisplayName(uri) ?: "extracted-document.txt"
                    val bytes = resolver.openInputStream(uri)?.use { stream ->
                        TailscaleSecurity.readBoundedBytes(stream, 240_000L)
                    } ?: error("Could not read selected file.")
                    name to bytes.toString(Charsets.UTF_8)
                }
            }
            result.onSuccess { (name, text) ->
                onLoaded(name, text)
                recordEvent("Loaded doc for extraction: $name")
            }.onFailure { err ->
                showBanner("Document load failed: ${err.message}")
            }
        }
    }

    // --- Extensible MCP Framework ---

    fun loadMcpSecret(componentId: String): String = mcpRegistryStore.loadAuthSecret(componentId)

    fun saveMcpComponent(component: McpComponent, authSecret: String?) {
        if (authSecret != null) {
            mcpRegistryStore.saveAuthSecret(component.id, authSecret)
        }
        val current = _uiState.value.mcpComponents
        val updated = if (current.any { it.id == component.id }) {
            current.map { if (it.id == component.id) component else it }
        } else {
            current + component
        }
        mcpRegistryStore.saveComponents(updated)
        _uiState.update { it.copy(mcpComponents = updated, bannerFeedback = "Saved MCP component '${component.name}'.") }
        recordEvent("Saved MCP component: ${component.name}")
    }

    fun deleteMcpComponent(componentId: String) {
        mcpRegistryStore.clearAuthSecret(componentId)
        val updated = _uiState.value.mcpComponents.filterNot { it.id == componentId }
        mcpRegistryStore.saveComponents(updated)
        _uiState.update { it.copy(mcpComponents = updated, bannerFeedback = "Removed MCP component.") }
    }

    fun toggleMcpComponent(componentId: String, enabled: Boolean) {
        val updated = _uiState.value.mcpComponents.map { if (it.id == componentId) it.copy(enabled = enabled) else it }
        mcpRegistryStore.saveComponents(updated)
        _uiState.update { it.copy(mcpComponents = updated) }
    }

    fun discoverMcpTools(component: McpComponent) {
        _uiState.update { it.copy(mcpBusy = true, bannerFeedback = "Discovering tools on '${component.name}'...") }
        viewModelScope.launch {
            val secret = mcpRegistryStore.loadAuthSecret(component.id)
            val res = mcpClient.discoverTools(component, secret)
            res.onSuccess { (tools, caps) ->
                val updated = _uiState.value.mcpComponents.map {
                    if (it.id == component.id) it.copy(
                        tools = tools.ifEmpty { it.tools },
                        capabilities = caps.ifEmpty { it.capabilities },
                        healthStatus = "healthy",
                        lastCheckedAt = formatNow()
                    ) else it
                }
                mcpRegistryStore.saveComponents(updated)
                _uiState.update {
                    it.copy(
                        mcpBusy = false,
                        mcpComponents = updated,
                        bannerFeedback = "Discovered ${tools.size} tool(s) on '${component.name}'."
                    )
                }
                recordEvent("MCP discovered ${tools.size} tools on ${component.name}")
            }.onFailure { err ->
                val updated = _uiState.value.mcpComponents.map {
                    if (it.id == component.id) it.copy(healthStatus = "error", lastCheckedAt = formatNow()) else it
                }
                mcpRegistryStore.saveComponents(updated)
                _uiState.update {
                    it.copy(mcpBusy = false, mcpComponents = updated, bannerFeedback = "MCP discover failed: ${err.message}")
                }
            }
        }
    }

    fun invokeMcpTool(component: McpComponent, tool: McpToolDescriptor, argsJson: String) {
        _uiState.update { it.copy(mcpBusy = true) }
        viewModelScope.launch {
            val secret = mcpRegistryStore.loadAuthSecret(component.id)
            val result = mcpClient.invokeTool(component, tool, argsJson, secret)
            _uiState.update {
                it.copy(
                    mcpBusy = false,
                    lastMcpResult = result,
                    bannerFeedback = "${tool.name}: ${if (result.success) "OK" else "ERR"} (${result.latencyMs}ms)"
                )
            }
            recordEvent("Invoked MCP tool ${tool.name} (${if (result.success) "OK" else "ERR"})")
        }
    }

    fun importMcpManifest(jsonText: String) {
        mcpRegistryStore.importManifestJson(jsonText).onSuccess { imported ->
            val merged = _uiState.value.mcpComponents + imported
            mcpRegistryStore.saveComponents(merged)
            _uiState.update {
                it.copy(mcpComponents = merged, bannerFeedback = "Imported ${imported.size} MCP component(s).")
            }
            recordEvent("Imported ${imported.size} MCP component(s)")
        }.onFailure { err ->
            showBanner("MCP import failed: ${err.message}")
        }
    }

    fun exportMcpManifest(): String = mcpRegistryStore.exportManifestJson(_uiState.value.mcpComponents)

    // --- CLI / Web / Remote IDE Hub ---

    fun saveDevSystem(preset: DevSystemPreset) {
        val current = _uiState.value.devSystems
        val updated = if (current.any { it.id == preset.id }) {
            current.map { if (it.id == preset.id) preset else it }
        } else {
            current + preset
        }
        devWorkspaceStore.saveSystems(updated)
        _uiState.update { it.copy(devSystems = updated, bannerFeedback = "Saved dev system '${preset.name}'.") }
    }

    fun deleteDevSystem(id: String) {
        val updated = _uiState.value.devSystems.filterNot { it.id == id }
        devWorkspaceStore.saveSystems(updated)
        _uiState.update { it.copy(devSystems = updated, bannerFeedback = "Removed custom dev system.") }
    }

    fun resetDevSystems() {
        val defaults = devWorkspaceStore.resetToDefaults()
        _uiState.update { it.copy(devSystems = defaults, bannerFeedback = "Reset dev/IDE presets to defaults.") }
    }

    fun exposeDevSystemAsMcp(preset: DevSystemPreset) {
        val compId = "dev_mcp_${preset.id}"
        val toolList = buildList {
            if (preset.commandTemplate.isNotBlank()) {
                add(McpToolDescriptor("run_${preset.id}", "Queue ${preset.name} command via approval gate.", """{"type":"object","properties":{"prompt":{"type":"string"}}}""", compId, preset.name, false))
            }
            if (preset.healthCheckCmd.isNotBlank()) {
                add(McpToolDescriptor("check_${preset.id}", "Check ${preset.name} CLI version.", """{"type":"object","properties":{}}""", compId, preset.name, true))
            }
        }.ifEmpty {
            listOf(McpToolDescriptor("open_${preset.id}", "Reference ${preset.name} (${preset.launchUrl})", """{"type":"object"}""", compId, preset.name, true))
        }
        val comp = McpComponent(
            id = compId,
            name = "${preset.name} Bridge",
            description = "Auto-registered from Dev & IDE Hub (${preset.vendor}).",
            endpointUrl = _uiState.value.serverConfig.baseUrl.takeIf { it.isNotBlank() }?.let { "${it.trimEnd('/')}/mcp" }.orEmpty(),
            componentType = McpComponentType.AGENT_TOOL,
            authType = McpAuthType.BEARER_KEYSTORE,
            capabilities = preset.tags,
            tools = toolList
        )
        saveMcpComponent(comp, null)
        showBanner("Registered '${preset.name}' as an MCP bridge component.")
    }

    // --- Multi-Host Tailscale Profiles ---

    fun saveServerProfile(label: String, config: ServerConfig) {
        val clean = label.trim().take(28)
        if (clean.isEmpty() || config.host.isBlank()) return
        val profile = ServerProfile(
            id = "prof_${UUID.randomUUID().toString().take(8)}",
            label = clean,
            host = config.host.trim(),
            port = config.port,
            authToken = config.authToken,
            approvalToken = config.approvalToken
        )
        val updated = (_uiState.value.serverProfiles + profile).take(15)
        configStore.saveProfiles(updated)
        configStore.saveActiveProfileId(profile.id)
        _uiState.update { it.copy(serverProfiles = updated, activeProfileId = profile.id, bannerFeedback = "Saved host profile '$clean'.") }
    }

    fun switchServerProfile(profile: ServerProfile) {
        configStore.saveActiveProfileId(profile.id)
        _uiState.update { it.copy(activeProfileId = profile.id) }
        saveAndConnect(profile.toServerConfig())
    }

    fun deleteServerProfile(profileId: String) {
        val updated = _uiState.value.serverProfiles.filterNot { it.id == profileId }
        configStore.saveProfiles(updated)
        _uiState.update {
            it.copy(
                serverProfiles = updated,
                activeProfileId = if (it.activeProfileId == profileId) null else it.activeProfileId
            )
        }
    }

    // --- Diagnostic Baselines & Playbooks ---

    fun saveDiagnosticBaseline(output: DiagnosticOutput) {
        val baseline = DiagnosticBaseline(output.command, output.stdout, formatNow())
        val updated = _uiState.value.baselines + (output.command to baseline)
        configStore.saveBaselines(updated)
        _uiState.update { it.copy(baselines = updated, bannerFeedback = "Saved baseline for '${output.command}'.") }
    }

    fun computeBaselineDiff(output: DiagnosticOutput): List<DiffLine> {
        val base = _uiState.value.baselines[output.command] ?: return emptyList()
        return ExactMatchPatcher.computeLineDiff(base.stdoutSnapshot, output.stdout)
    }

    fun addPlaybook(playbook: WorkflowPlaybook) {
        val updated = (_uiState.value.playbooks + playbook).take(25)
        configStore.savePlaybooks(updated)
        _uiState.update { it.copy(playbooks = updated, bannerFeedback = "Saved playbook '${playbook.name}'.") }
    }

    fun deletePlaybook(id: String) {
        val updated = _uiState.value.playbooks.filterNot { it.id == id }
        configStore.savePlaybooks(updated)
        _uiState.update { it.copy(playbooks = updated) }
    }

    fun appendPlaybookLog(line: String) {
        _uiState.update { it.copy(playbookExecutionLog = (it.playbookExecutionLog + line).takeLast(30)) }
    }

    fun clearPlaybookLog() {
        _uiState.update { it.copy(playbookExecutionLog = emptyList()) }
    }

    // --- Background Monitor & Widget ---

    fun toggleBackgroundMonitor(enabled: Boolean) {
        configStore.setBackgroundMonitorEnabled(enabled)
        GovernanceMonitorWorker.setScheduled(getApplication(), enabled)
        _uiState.update {
            it.copy(
                backgroundMonitorEnabled = enabled,
                bannerFeedback = if (enabled) "15-min background Tailscale monitor enabled." else "Background monitor paused."
            )
        }
        pushWidgetSummary()
    }

    fun pushWidgetSummary(activeProviderLabel: String = "Gemini") {
        val s = _uiState.value
        val hostPart = if (s.isLiveConnected) s.serverConfig.host else "Preview"
        val pending = if (s.isLiveConnected) s.pendingJobs.size else s.localPreviewJobs.count { it.status == "pending_approval" }
        CommandCenterWidgetProvider.updateStatusSummary(getApplication(), "$hostPart · $pending pending · $activeProviderLabel")
    }

    // --- Network Services, USB / External Drives & Automated Backups ---

    fun refreshHardwareSnapshot() {
        val app = getApplication<Application>()
        val snap = NetworkAndUsbDetector.inspectAll(app)
        _uiState.update {
            it.copy(
                hardwareSnapshot = snap,
                localTailscaleIp = snap.network.tailscaleIp ?: it.localTailscaleIp,
                bannerFeedback = "Scanned: ${snap.network.primaryTransport} · ${snap.usbDevices.size} USB · ${snap.storageVolumes.count { v -> v.isRemovable }} external drive(s)."
            )
        }
        if (_uiState.value.backupSettings.autoBackupOnUsbAttach && snap.usbDevices.any { it.isStorage }) {
            val usbTargets = _uiState.value.backupTargets.filter { it.enabled && it.kind == com.example.model.BackupTargetKind.USB_EXTERNAL }
            if (usbTargets.isNotEmpty()) {
                showBanner("USB storage detected! Ready to back up to ${usbTargets.size} linked drive target(s).")
            }
        }
    }

    fun addBackupTarget(target: BackupTarget) {
        val app = getApplication<Application>()
        BackupAutomationStore.takePersistablePermission(app, android.net.Uri.parse(target.treeUri))
        val updated = (_uiState.value.backupTargets + target).take(15)
        backupStore.saveTargets(updated)
        _uiState.update { it.copy(backupTargets = updated, bannerFeedback = "Linked backup target '${target.label}'.") }
        recordEvent("Linked backup target: ${target.label}")
    }

    fun toggleBackupTarget(targetId: String, enabled: Boolean) {
        val updated = _uiState.value.backupTargets.map { if (it.id == targetId) it.copy(enabled = enabled) else it }
        backupStore.saveTargets(updated)
        _uiState.update { it.copy(backupTargets = updated) }
    }

    fun deleteBackupTarget(targetId: String) {
        val updated = _uiState.value.backupTargets.filterNot { it.id == targetId }
        backupStore.saveTargets(updated)
        _uiState.update { it.copy(backupTargets = updated, bannerFeedback = "Removed backup target.") }
    }

    fun updateBackupSettings(settings: BackupAutomationSettings) {
        backupStore.saveSettings(settings)
        BackupAutomationWorker.applySchedule(getApplication(), settings)
        _uiState.update { it.copy(backupSettings = settings) }
    }

    fun runBackupTargetNow(target: BackupTarget, extraVaultMarkdown: String = "", extraAuditSummary: String = "") {
        _uiState.update { it.copy(isBusy = true, bannerFeedback = "Backing up to '${target.label}'...") }
        viewModelScope.launch {
            val log = withContext(Dispatchers.IO) {
                BackupAutomationStore.writeBackupToTarget(getApplication(), target, extraVaultMarkdown, extraAuditSummary)
            }
            backupStore.appendHistory(log)
            val updatedTargets = _uiState.value.backupTargets.map {
                if (it.id == target.id) it.copy(
                    lastRunAt = log.timestamp,
                    lastStatus = if (log.success) "OK · ${NetworkAndUsbDetector.formatBytes(log.sizeBytes)}" else "ERR: ${log.message.take(40)}",
                    lastSizeBytes = log.sizeBytes
                ) else it
            }
            backupStore.saveTargets(updatedTargets)
            _uiState.update {
                it.copy(
                    isBusy = false,
                    backupTargets = updatedTargets,
                    backupHistory = backupStore.loadHistory(),
                    bannerFeedback = if (log.success) "Backup saved to '${target.label}' (${NetworkAndUsbDetector.formatBytes(log.sizeBytes)})." else "Backup error: ${log.message}"
                )
            }
        }
    }

    fun runAllBackupsNow(extraVaultMarkdown: String = "", extraAuditSummary: String = "") {
        val enabledTargets = _uiState.value.backupTargets.filter { it.enabled }
        if (enabledTargets.isEmpty()) {
            showBanner("No enabled backup targets yet.")
            return
        }
        _uiState.update { it.copy(isBusy = true, bannerFeedback = "Running ${enabledTargets.size} backup(s)...") }
        viewModelScope.launch {
            val logs = withContext(Dispatchers.IO) {
                enabledTargets.map { t ->
                    val log = BackupAutomationStore.writeBackupToTarget(getApplication(), t, extraVaultMarkdown, extraAuditSummary)
                    backupStore.appendHistory(log)
                    t.id to log
                }
            }
            val logMap = logs.toMap()
            val updatedTargets = _uiState.value.backupTargets.map { t ->
                val l = logMap[t.id]
                if (l != null) t.copy(
                    lastRunAt = l.timestamp,
                    lastStatus = if (l.success) "OK · ${NetworkAndUsbDetector.formatBytes(l.sizeBytes)}" else "ERR: ${l.message.take(40)}",
                    lastSizeBytes = l.sizeBytes
                ) else t
            }
            backupStore.saveTargets(updatedTargets)
            val okCount = logs.count { it.second.success }
            _uiState.update {
                it.copy(
                    isBusy = false,
                    backupTargets = updatedTargets,
                    backupHistory = backupStore.loadHistory(),
                    bannerFeedback = "Completed $okCount/${enabledTargets.size} backup(s)."
                )
            }
        }
    }

    private fun recordEvent(name: String) {
        _uiState.update { current ->
            current.copy(sessionEvents = prependEvent(current.sessionEvents, name))
        }
    }

    private fun prependEvent(existing: List<SessionEvent>, name: String): List<SessionEvent> {
        return (listOf(SessionEvent(formatNow(), name)) + existing).take(20)
    }

    private fun resolveDisplayName(uri: Uri): String? {
        return runCatching {
            getApplication<Application>().contentResolver
                .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
        }.getOrNull()
    }

    private fun formatNow(): String =
        SimpleDateFormat("MMM d, HH:mm:ss", Locale.getDefault()).format(Date())
}
