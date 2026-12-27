package com.example.ui

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AiProviderKeyStore
import com.example.data.BackupAutomationStore
import com.example.data.ConnectivityMemoryStore
import com.example.data.DevWorkspaceStore
import com.example.data.McpClient
import com.example.data.McpRegistryStore
import com.example.data.ProjectStatusParser
import com.example.data.ServerCommanderClient
import com.example.data.ServerConfigStore
import com.example.data.SignedAuditLogStore
import com.example.domain.AdaptiveConnectivityEngine
import com.example.domain.AuditChainStatus
import com.example.domain.BackupAutomationWorker
import com.example.domain.BackupEncryptionHelper
import com.example.domain.CompressionEngine
import com.example.domain.CryptoSecurityHelper
import com.example.domain.DiscoveredKind
import com.example.domain.DiscoveredServiceEndpoint
import com.example.domain.ExactMatchPatcher
import com.example.domain.GovernanceMonitorWorker
import com.example.domain.HardwareConnectionMonitor
import com.example.domain.IncidentBundleHelper
import com.example.domain.NetworkAndUsbDetector
import com.example.domain.NfcAutomationHelper
import com.example.domain.OnboardingBundleParser
import com.example.domain.PiiMasker
import com.example.domain.PredictiveAutomationEngine
import com.example.domain.PreflightReport
import com.example.domain.PreflightSelfCheckEngine
import com.example.domain.ServiceDiscoveryHelper
import com.example.domain.ShortcutLaunchDirective
import com.example.domain.TailscaleSecurity
import com.example.domain.TerminalRingBuffer
import com.example.domain.TriggerRuleMatcher
import com.example.model.AllowlistedCommand
import com.example.model.AuditEntry
import com.example.model.AutomationTriggerAction
import com.example.model.AutomationTriggerKind
import com.example.model.AutomationTriggerRule
import com.example.model.BackupAutomationSettings
import com.example.model.BackupRunLog
import com.example.model.BackupTarget
import com.example.model.BackupTargetKind
import com.example.model.CommandCardItem
import com.example.model.CommandMacro
import com.example.model.CommandScriptPreset
import com.example.model.CommandTab
import com.example.model.ConnectionState
import com.example.model.ConnectivityFailureSignature
import com.example.model.ConnectivityMemorySnapshot
import com.example.model.DevSystemPreset
import com.example.model.DiagnosticBaseline
import com.example.model.DiagnosticOutput
import com.example.model.DiffLine
import com.example.model.FleetHostResult
import com.example.model.HardwareConnectionSnapshot
import com.example.model.NetworkServiceInfo
import com.example.model.RemediationAction
import com.example.model.McpAuthType
import com.example.model.McpBuiltIns
import com.example.model.McpComponent
import com.example.model.McpComponentType
import com.example.model.McpInvocationResult
import com.example.model.McpToolDescriptor
import com.example.model.NfcTagEvent
import com.example.model.PatchResult
import com.example.model.PredictiveRecommendation
import com.example.model.ProjectStatusSnapshot
import com.example.model.ReplacementPair
import com.example.model.ScenarioCommandScripts
import com.example.model.ScenarioPlaybooksCatalog
import com.example.model.ServerConfig
import com.example.model.ServerLogEntry
import com.example.model.ServerProfile
import com.example.model.SessionEvent
import com.example.model.TerminalJob
import com.example.model.WorkflowPlaybook
import com.example.model.ZlibInspectResult
import com.example.ui.theme.VisualVariation
import com.example.widget.CommandCenterWidgetProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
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
    val sessionBufferLineCount: Int = 0,
    val sessionStreaming: Boolean = false,
    val sessionStreamTransport: String = "Idle",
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
    // Service Auto-Discovery (Tailnet / LAN mDNS)
    val discoveredServices: List<DiscoveredServiceEndpoint> = emptyList(),
    val isDiscoveringServices: Boolean = false,
    // Cryptographic audit integrity & approval signing
    val auditChainStatus: AuditChainStatus = AuditChainStatus(0, "00000000", true),
    val signingKeyFingerprint: String = "local-device",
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
    val backupHistory: List<BackupRunLog> = emptyList(),
    val pendingRestorePassphraseUri: String? = null,
    // Tailscale Fleet Fan-Out state
    val fleetResults: List<FleetHostResult> = emptyList(),
    val isFleetRunning: Boolean = false,
    // Auto-Detection triggers, NFC directives & Predictive playbooks
    val triggerRules: List<AutomationTriggerRule> = emptyList(),
    val predictiveRecommendations: List<PredictiveRecommendation> = emptyList(),
    val triggerActivityLog: List<String> = emptyList(),
    val pendingAutoPlaybookId: String? = null,
    val pendingAutoSwarmGoal: String? = null,
    val pendingAutoVaultSubTab: com.example.model.VaultSubTab? = null,
    // Preflight Self-Check panel state
    val showPreflightDialog: Boolean = false,
    val isRunningPreflight: Boolean = false,
    val preflightReport: PreflightReport? = null,
    // Adaptive Connectivity Memory, staleness tracking & biometric signing preference
    val lastSyncedAtLabel: String = "",
    val biometricBoundSigningEnabled: Boolean = false,
    val connectivityMemory: ConnectivityMemorySnapshot = ConnectivityMemorySnapshot()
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
    private val signedAuditStore = SignedAuditLogStore(application)
    private val connectivityMemoryStore = ConnectivityMemoryStore(application)
    private val client = ServerCommanderClient()
    private val terminalRingBuffer = TerminalRingBuffer()
    private var nextReplacementId = 2
    private var pollingJob: Job? = null
    private var sessionStreamJob: Job? = null
    private var lastAutoUsbBackupAtMs = 0L
    private var lastHostReachable: Boolean? = null
    private var lastProbeLatencyMs: Long? = null
    private var lastAutoHealAttemptAtMs = 0L
    private val hardwareMonitor = HardwareConnectionMonitor(
        context = application,
        onNetworkChanged = {
            viewModelScope.launch {
                val hadVpn = _uiState.value.hardwareSnapshot.network.hasVpn
                val wasWifi = _uiState.value.hardwareSnapshot.network.activeTransports.contains("Wi-Fi")
                val wasConnected = _uiState.value.hardwareSnapshot.network.isConnected
                refreshHardwareSnapshotSuspend(silent = true)
                val net = _uiState.value.hardwareSnapshot.network
                val dropped = wasConnected && !net.isConnected
                connectivityMemoryStore.recordTransportSample(
                    signature = net.transportSignature,
                    succeeded = net.isConnected && !net.isCaptivePortal,
                    downKbps = net.downstreamKbps,
                    wasDrop = dropped,
                    wasCaptivePortal = net.isCaptivePortal
                )
                refreshConnectivityMemoryState()
                if (!hadVpn && net.hasVpn) {
                    evaluateAndFireAutoTriggers(AutomationTriggerKind.VPN_ACTIVE, net.tailscaleIp ?: "vpn")
                }
                if (!wasWifi && net.activeTransports.contains("Wi-Fi")) {
                    evaluateAndFireAutoTriggers(AutomationTriggerKind.WIFI_CONNECTED, net.primaryTransport)
                }
                val mem = _uiState.value.connectivityMemory
                val nowMs = System.currentTimeMillis()
                if (mem.autoHealEnabled &&
                    mem.currentPolicy.activeFailure != ConnectivityFailureSignature.NONE &&
                    nowMs - lastAutoHealAttemptAtMs > 15_000L
                ) {
                    lastAutoHealAttemptAtMs = nowMs
                    runSmartRemediation(silent = true)
                }
            }
        },
        onUsbAttached = {
            viewModelScope.launch {
                refreshHardwareSnapshotSuspend(silent = true)
                val usbLabel = _uiState.value.hardwareSnapshot.usbDevices.joinToString(", ") { it.displayLabel }.ifBlank { "usb" }
                evaluateAndFireAutoTriggers(AutomationTriggerKind.USB_ATTACH, usbLabel)
                val now = System.currentTimeMillis()
                val settings = _uiState.value.backupSettings
                if (settings.autoBackupOnUsbAttach && now - lastAutoUsbBackupAtMs > 10_000L) {
                    val net = _uiState.value.hardwareSnapshot.network
                    val networkAllowed = !settings.wifiOnly || !net.isMetered
                    val usbTargets = _uiState.value.backupTargets.filter { it.enabled && it.kind == BackupTargetKind.USB_EXTERNAL }
                    if (usbTargets.isNotEmpty() && networkAllowed) {
                        lastAutoUsbBackupAtMs = now
                        usbTargets.forEach { target ->
                            val workId = BackupAutomationWorker.enqueueImmediateBackup(getApplication(), target.id)
                            if (workId == null) {
                                runBackupTargetNow(target)
                            }
                        }
                        showBanner("USB drive attached — queued durable backup for ${usbTargets.size} target(s).")
                    } else if (usbTargets.isNotEmpty() && !networkAllowed) {
                        showBanner("USB drive attached — auto-backup skipped (Unmetered/Wi-Fi constraint active).")
                    }
                }
            }
        },
        onUsbDetached = {
            refreshHardwareSnapshot(silent = true)
        },
        onBluetoothChanged = { deviceLabel, connected ->
            viewModelScope.launch {
                refreshHardwareSnapshotSuspend(silent = true)
                if (connected) {
                    evaluateAndFireAutoTriggers(AutomationTriggerKind.BLUETOOTH_CONNECT, deviceLabel)
                }
            }
        },
        onNfcChanged = {
            refreshHardwareSnapshot(silent = true)
        }
    )

    private val _uiState = MutableStateFlow(loadInitialUiState())
    val uiState: StateFlow<CommandCenterUiState> = _uiState.asStateFlow()

    private fun loadInitialUiState(): CommandCenterUiState {
        val baseState = CommandCenterUiState(
            previewLoadedAt = formatNow(),
            mcpComponents = listOf(McpBuiltIns.createServerCommanderComponent()),
            triggerRules = BackupAutomationStore.starterTriggerRules()
        )
        return baseState.copy(predictiveRecommendations = recomputePredictive(baseState))
    }

    init {
        hardwareMonitor.start()
        recordEvent("Preview initialized (Android Automation)")
        hydrateStoresAsync()
        loadBundledSnapshot(silent = true)
        refreshHardwareSnapshot(silent = true)
        pushWidgetSummary()
    }

    private fun hydrateStoresAsync() {
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                val cfg = configStore.load()
                val profiles = configStore.loadProfiles()
                val activeProfileId = configStore.loadActiveProfileId()
                val rawMcp = mcpRegistryStore.loadComponents(cfg.baseUrl)
                val resolvedMcp = McpRegistryStore.resolveAllEndpoints(rawMcp, cfg.baseUrl, profiles, activeProfileId)
                val macrosList = providerKeyStore.loadMacros()
                providerKeyStore.finalizeLegacyMigration()
                object {
                    val serverConfig = cfg
                    val tailscaleIp = TailscaleSecurity.detectLocalTailscaleIPv4()
                    val variation = VisualVariation.fromId(configStore.loadVariation())
                    val pollInterval = configStore.loadPollIntervalSeconds()
                    val macros = macrosList
                    val mcpComponents = resolvedMcp
                    val devSystems = devWorkspaceStore.loadSystems()
                    val signingFingerprint = CryptoSecurityHelper.getPublicKeyFingerprint()
                    val serverProfiles = profiles
                    val activeProfile = activeProfileId
                    val baselines = configStore.loadBaselines()
                    val playbooks = configStore.loadPlaybooks()
                    val bgMonitor = configStore.isBackgroundMonitorEnabled()
                    val bioSigning = configStore.isBiometricBoundSigningEnabled()
                    val backupTargets = backupStore.loadTargets()
                    val backupSettings = backupStore.loadSettings()
                    val backupHistory = backupStore.loadHistory()
                    val triggerRules = backupStore.loadTriggerRules()
                    val persistedAudit = signedAuditStore.loadRecentAuditEntries(50)
                    val persistedAuditVerification = signedAuditStore.verifyChain()
                    val connMemory = AdaptiveConnectivityEngine.buildSnapshot(
                        memoryStore = connectivityMemoryStore,
                        network = NetworkServiceInfo(),
                        hostConfigured = cfg.isConfigured,
                        hostReachable = null,
                        lastLatencyMs = null
                    )
                }
            }
            _uiState.update { current ->
                val mergedAudit = current.auditEntries.ifEmpty { loaded.persistedAudit }
                val chainStatus = if (current.auditEntries.isEmpty() && loaded.persistedAudit.isNotEmpty()) {
                    AuditChainStatus(
                        entryCount = loaded.persistedAuditVerification.recordCount,
                        headHashShort = loaded.persistedAuditVerification.headHashShort,
                        verified = loaded.persistedAuditVerification.verified
                    )
                } else current.auditChainStatus
                val merged = current.copy(
                    serverConfig = loaded.serverConfig,
                    localTailscaleIp = current.localTailscaleIp ?: loaded.tailscaleIp,
                    visualVariation = loaded.variation,
                    pollIntervalSeconds = loaded.pollInterval,
                    macros = loaded.macros,
                    mcpComponents = loaded.mcpComponents,
                    devSystems = loaded.devSystems,
                    signingKeyFingerprint = loaded.signingFingerprint,
                    serverProfiles = loaded.serverProfiles,
                    activeProfileId = loaded.activeProfile,
                    baselines = loaded.baselines,
                    playbooks = loaded.playbooks,
                    backgroundMonitorEnabled = loaded.bgMonitor,
                    biometricBoundSigningEnabled = loaded.bioSigning,
                    backupTargets = loaded.backupTargets,
                    backupSettings = loaded.backupSettings,
                    backupHistory = loaded.backupHistory,
                    triggerRules = loaded.triggerRules,
                    auditEntries = mergedAudit,
                    auditChainStatus = chainStatus,
                    connectivityMemory = loaded.connMemory
                )
                merged.copy(predictiveRecommendations = recomputePredictive(merged))
            }
        }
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

    fun cardsForTab(state: CommandCenterUiState): List<CommandCardItem> =
        CommandCenterCardsBuilder.build(state)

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
        _uiState.update { cur ->
            val resolvedMcp = McpRegistryStore.resolveAllEndpoints(
                cur.mcpComponents,
                config.baseUrl,
                cur.serverProfiles,
                cur.activeProfileId
            )
            mcpRegistryStore.saveComponents(resolvedMcp)
            cur.copy(
                serverConfig = config,
                mcpComponents = resolvedMcp,
                connectionState = ConnectionState.Connecting,
                bannerFeedback = null
            )
        }
        viewModelScope.launch {
            val startedMs = System.currentTimeMillis()
            val result = client.fetchCapabilities(config)
            val elapsedMs = (System.currentTimeMillis() - startedMs).coerceAtLeast(1L)
            val sig = _uiState.value.hardwareSnapshot.network.transportSignature
            result.onSuccess { caps ->
                lastHostReachable = true
                lastProbeLatencyMs = elapsedMs
                connectivityMemoryStore.recordTransportSample(
                    signature = sig,
                    succeeded = true,
                    latencyMs = elapsedMs,
                    downKbps = _uiState.value.hardwareSnapshot.network.downstreamKbps
                )
                _uiState.update {
                    it.copy(
                        connectionState = ConnectionState.Connected(config.baseUrl, caps),
                        showSettingsDialog = false,
                        lastSyncedAtLabel = formatNow(),
                        bannerFeedback = "Connected to ${config.baseUrl} (${elapsedMs}ms)"
                    )
                }
                refreshConnectivityMemoryState()
                recordEvent("Connected to ${config.baseUrl}")
                refreshLiveData()
                restartPollingLoop()
            }.onFailure { err ->
                lastHostReachable = false
                connectivityMemoryStore.recordTransportSample(
                    signature = sig,
                    succeeded = false,
                    latencyMs = elapsedMs,
                    wasDrop = true
                )
                _uiState.update {
                    it.copy(
                        connectionState = ConnectionState.Error(err.message ?: "Connection failed"),
                        bannerFeedback = "Connection failed: ${err.message}"
                    )
                }
                refreshConnectivityMemoryState()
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
        sessionStreamJob?.cancel()
        hardwareMonitor.stop()
        super.onCleared()
    }

    fun disconnectServer() {
        pollingJob?.cancel()
        sessionStreamJob?.cancel()
        _uiState.update {
            it.copy(
                connectionState = ConnectionState.Preview,
                pendingJobs = emptyList(),
                auditEntries = emptyList(),
                auditChainStatus = AuditChainStatus(0, "00000000", true),
                serverLogs = emptyList(),
                sessionStatus = "none",
                sessionStreaming = false,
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
            val resolvedAudit = audit.getOrNull()
            val persistedVerification = if (!resolvedAudit.isNullOrEmpty()) {
                withContext(Dispatchers.IO) {
                    signedAuditStore.syncNewEntries(resolvedAudit)
                    signedAuditStore.verifyChain()
                }
            } else null
            _uiState.update { current ->
                val finalAudit = resolvedAudit ?: current.auditEntries
                val chainStatus = persistedVerification?.let {
                    AuditChainStatus(it.recordCount, it.headHashShort, it.verified)
                } ?: CryptoSecurityHelper.verifyAndSummarizeAuditChain(finalAudit)
                current.copy(
                    isBusy = false,
                    pendingJobs = pending.getOrElse { current.pendingJobs },
                    auditEntries = finalAudit,
                    auditChainStatus = chainStatus,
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

    suspend fun runDiagnosticAndWait(command: AllowlistedCommand): Result<DiagnosticOutput> {
        val state = _uiState.value
        if (!state.isLiveConnected) {
            return Result.failure(IllegalStateException("Not connected to Tailscale host."))
        }
        val result = client.runDiagnostic(state.serverConfig, command, state.lsRelativePath)
        result.onSuccess { output ->
            _uiState.update { it.copy(lastDiagnostic = output) }
            recordEvent("Ran diagnostic: ${command.wireName} (exit ${output.exitCode})")
        }
        return result
    }

    fun approveJob(job: TerminalJob) {
        val state = _uiState.value
        val signature = CryptoSecurityHelper.signApprovalPayload("${job.id}|${job.command}|${job.mode}|${System.currentTimeMillis()}")
        if (!state.isLiveConnected) {
            val synthAudit = AuditEntry(formatNow(), "approved_signed", "${job.command.take(40)} [${signature.keyFingerprint}]")
            viewModelScope.launch(Dispatchers.IO) {
                signedAuditStore.append(synthAudit)
                val verification = signedAuditStore.verifyChain()
                _uiState.update { current ->
                    current.copy(
                        auditChainStatus = AuditChainStatus(
                            entryCount = verification.recordCount,
                            headHashShort = verification.headHashShort,
                            verified = verification.verified
                        )
                    )
                }
            }
            _uiState.update { current ->
                val updatedAudit = (listOf(synthAudit) + current.auditEntries).take(50)
                current.copy(
                    localPreviewJobs = current.localPreviewJobs.map {
                        if (it.id == job.id) it.copy(status = "approved_preview") else it
                    },
                    auditEntries = updatedAudit,
                    auditChainStatus = CryptoSecurityHelper.verifyAndSummarizeAuditChain(updatedAudit),
                    signingKeyFingerprint = signature.keyFingerprint,
                    bannerFeedback = "Preview approval signed (${signature.algorithm}, key ${signature.keyFingerprint})."
                )
            }
            recordEvent("Signed preview approval ${job.id.take(8)} [${signature.keyFingerprint}]")
            return
        }
        _uiState.update { it.copy(isBusy = true, bannerFeedback = null) }
        viewModelScope.launch {
            val res = client.approveRequest(state.serverConfig, job.id, signature)
            res.onSuccess { updated ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        signingKeyFingerprint = signature.keyFingerprint,
                        bannerFeedback = "Approved ${updated.id.take(8)} (${updated.status}) · Signed [${signature.keyFingerprint}]"
                    )
                }
                recordEvent("Approved & signed ${updated.id.take(8)} [${signature.keyFingerprint}]")
                refreshLiveData()
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, bannerFeedback = "Approval failed: ${err.message}") }
            }
        }
    }

    fun getSigningPublicKeyPem(): String =
        CryptoSecurityHelper.getSigningKeyDescriptor().publicKeyPem

    fun registerDeviceSigningKey() {
        val state = _uiState.value
        val descriptor = CryptoSecurityHelper.getSigningKeyDescriptor()
        _uiState.update { it.copy(signingKeyFingerprint = descriptor.fingerprint) }
        if (!state.isLiveConnected) {
            showBanner("ECDSA signing key ready [${descriptor.fingerprint}]. Connect host to register remotely.")
            return
        }
        viewModelScope.launch {
            client.registerSigningPublicKey(state.serverConfig, descriptor)
                .onSuccess {
                    showBanner("Registered ECDSA public key [${descriptor.fingerprint}] on ${state.serverConfig.host}.")
                    recordEvent("Registered public key [${descriptor.fingerprint}]")
                }
                .onFailure { err ->
                    showBanner("Key registration failed: ${err.message}")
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
                terminalRingBuffer.append(info.output)
                val snap = terminalRingBuffer.snapshotText()
                val lines = terminalRingBuffer.lineCount()
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        sessionStatus = info.status,
                        sessionOutputBuffer = snap,
                        sessionBufferLineCount = lines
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
        sessionStreamJob?.cancel()
        if (sid.isEmpty() || !state.isLiveConnected) {
            _uiState.update { it.copy(sessionStreaming = false) }
            return
        }
        _uiState.update { it.copy(isBusy = true, sessionStreaming = false) }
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

    fun toggleSessionStreaming(enabled: Boolean) {
        sessionStreamJob?.cancel()
        val state = _uiState.value
        if (!enabled) {
            _uiState.update { it.copy(sessionStreaming = false, sessionStreamTransport = "Idle") }
            return
        }
        val sid = state.sessionIdDraft.trim()
        if (sid.isEmpty() || !state.isLiveConnected) {
            _uiState.update {
                it.copy(
                    sessionStreaming = false,
                    sessionStreamTransport = "Idle",
                    bannerFeedback = "Connect to server and enter a Session ID before enabling live stream."
                )
            }
            return
        }
        _uiState.update { it.copy(sessionStreaming = true, sessionStreamTransport = "WebSocket") }
        sessionStreamJob = viewModelScope.launch {
            var usePollingFallback = false
            runCatching {
                client.streamSessionWebSocket(_uiState.value.serverConfig, sid) { chunk, status ->
                    if (chunk.isNotEmpty() || status != null) {
                        if (chunk.isNotEmpty()) terminalRingBuffer.append(chunk)
                        val snap = terminalRingBuffer.snapshotText()
                        val lines = terminalRingBuffer.lineCount()
                        _uiState.update {
                            it.copy(
                                sessionStatus = status ?: it.sessionStatus,
                                sessionOutputBuffer = snap,
                                sessionBufferLineCount = lines
                            )
                        }
                    }
                }
            }.onFailure { err ->
                if (err is CancellationException) throw err
                usePollingFallback = true
            }

            if (usePollingFallback && isActive && _uiState.value.sessionStreaming) {
                _uiState.update { it.copy(sessionStreamTransport = "REST 1.2s") }
                while (isActive && _uiState.value.sessionStreaming && _uiState.value.isLiveConnected) {
                    val activeSid = _uiState.value.sessionIdDraft.trim()
                    if (activeSid.isEmpty()) break
                    client.readSessionOutput(_uiState.value.serverConfig, activeSid).onSuccess { info ->
                        if (info.output.isNotEmpty() || info.status != _uiState.value.sessionStatus) {
                            if (info.output.isNotEmpty()) terminalRingBuffer.append(info.output)
                            val snap = terminalRingBuffer.snapshotText()
                            val lines = terminalRingBuffer.lineCount()
                            _uiState.update {
                                it.copy(
                                    sessionStatus = info.status,
                                    sessionOutputBuffer = snap,
                                    sessionBufferLineCount = lines
                                )
                            }
                        }
                    }
                    delay(1200L)
                }
            }
            _uiState.update { it.copy(sessionStreaming = false, sessionStreamTransport = "Idle") }
        }
    }

    fun clearSessionBuffer() {
        terminalRingBuffer.clear()
        _uiState.update { it.copy(sessionOutputBuffer = "", sessionBufferLineCount = 0) }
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
        val cleanLabel = label.trim().take(36)
        val cleanCmd = command.trim().take(TailscaleSecurity.MAX_COMMAND_LENGTH)
        if (cleanLabel.isEmpty() || cleanCmd.isEmpty()) return
        val updated = (_uiState.value.macros + CommandMacro(UUID.randomUUID().toString(), cleanLabel, cleanCmd, mode)).take(80)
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

    fun loadCommandScriptToTerminal(script: CommandScriptPreset) {
        _uiState.update {
            it.copy(
                activeTab = CommandTab.JOBS,
                commandDraft = script.command.take(TailscaleSecurity.MAX_COMMAND_LENGTH),
                commandMode = script.mode,
                bannerFeedback = "Loaded '${script.title}' into Governance Terminal."
            )
        }
        recordEvent("Staged script: ${script.title}")
    }

    fun saveCommandScriptAsMacro(script: CommandScriptPreset) {
        val existing = _uiState.value.macros
        if (existing.any { it.id == script.id || it.command == script.command }) {
            showBanner("Script '${script.title}' is already saved in Macros.")
            return
        }
        val updated = (existing + CommandMacro(script.id, script.title.take(36), script.command, script.mode)).take(80)
        providerKeyStore.saveMacros(updated)
        _uiState.update { it.copy(macros = updated, bannerFeedback = "Saved '${script.title}' to Command Macros.") }
        recordEvent("Saved script macro: ${script.title}")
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
        val state = _uiState.value
        val resolved = McpRegistryStore.resolveComponentEndpoint(
            component,
            state.serverConfig.baseUrl,
            state.serverProfiles,
            state.activeProfileId
        )
        val current = state.mcpComponents
        val updated = if (current.any { it.id == resolved.id }) {
            current.map { if (it.id == resolved.id) resolved else it }
        } else {
            current + resolved
        }
        mcpRegistryStore.saveComponents(updated)
        _uiState.update { it.copy(mcpComponents = updated, bannerFeedback = "Saved MCP component '${resolved.name}'.") }
        recordEvent("Saved MCP component: ${resolved.name}")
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

    suspend fun invokeMcpToolSuspend(
        component: McpComponent,
        tool: McpToolDescriptor,
        argsJson: String
    ): McpInvocationResult {
        val secret = mcpRegistryStore.loadAuthSecret(component.id)
        val result = mcpClient.invokeTool(component, tool, argsJson, secret)
        _uiState.update { it.copy(lastMcpResult = result) }
        recordEvent("MCP tool ${tool.name} (${if (result.success) "OK" else "ERR"})")
        return result
    }

    fun invokeMcpTool(component: McpComponent, tool: McpToolDescriptor, argsJson: String) {
        _uiState.update { it.copy(mcpBusy = true) }
        viewModelScope.launch {
            val result = invokeMcpToolSuspend(component, tool, argsJson)
            _uiState.update {
                it.copy(
                    mcpBusy = false,
                    bannerFeedback = "${tool.name}: ${if (result.success) "OK" else "ERR"} (${result.latencyMs}ms)"
                )
            }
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

    fun installSecOpsTemplates(selectedIds: Set<String>? = null) {
        val (merged, addedCount) = mcpRegistryStore.mergeSecOpsTemplates(_uiState.value.mcpComponents, selectedIds)
        _uiState.update {
            it.copy(
                mcpComponents = merged,
                bannerFeedback = if (addedCount > 0) "Added $addedCount cybersecurity MCP toolset(s)."
                else "Selected cybersecurity MCP toolset(s) already installed."
            )
        }
        if (addedCount > 0) {
            recordEvent("Installed $addedCount SecOps MCP preset(s)")
        }
    }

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

    // --- Network & Tailnet Service Auto-Discovery ---

    fun discoverNetworkServices() {
        val state = _uiState.value
        if (state.isDiscoveringServices) return
        val candidates = buildList {
            state.serverConfig.host.takeIf { it.isNotBlank() }?.let { add(it) }
            state.localTailscaleIp?.let { add(it) }
            state.serverProfiles.forEach { add(it.host) }
        }
        _uiState.update { it.copy(isDiscoveringServices = true, bannerFeedback = "Scanning Tailnet hosts & LAN mDNS...") }
        viewModelScope.launch {
            val found = ServiceDiscoveryHelper.discoverEndpoints(getApplication(), candidates)
            _uiState.update {
                it.copy(
                    isDiscoveringServices = false,
                    discoveredServices = found,
                    bannerFeedback = if (found.isEmpty()) "No open IDE/MCP/SSH ports or mDNS services found." else "Discovered ${found.size} live endpoint(s)."
                )
            }
            recordEvent("Service discovery: ${found.size} endpoint(s)")
        }
    }

    fun importDiscoveredEndpointToDev(ep: DiscoveredServiceEndpoint) {
        val category = when (ep.kind) {
            DiscoveredKind.WEB_IDE -> com.example.model.DevSystemCategory.WEB_IDE
            DiscoveredKind.REMOTE_DESKTOP, DiscoveredKind.SSH_TERMINAL -> com.example.model.DevSystemCategory.REMOTE_DESKTOP_IDE
            else -> com.example.model.DevSystemCategory.CLI_AGENT
        }
        val preset = DevSystemPreset(
            id = "disc_${ep.host.replace(".", "_")}_${ep.port}",
            name = ep.serviceName.take(40),
            vendor = ep.source,
            category = category,
            description = "Auto-discovered on ${ep.host}:${ep.port}",
            launchUrl = if (ep.suggestedUrl.startsWith("http")) ep.suggestedUrl else "",
            commandTemplate = if (ep.kind == DiscoveredKind.SSH_TERMINAL) "ssh ${ep.host} -p ${ep.port} \"{prompt}\"" else "",
            uriScheme = if (ep.kind == DiscoveredKind.SSH_TERMINAL) "ssh://" else "",
            tags = listOf("discovered", ep.source.lowercase()),
            builtIn = false
        )
        saveDevSystem(preset)
        showBanner("Imported '${preset.name}' to Dev & IDE Hub.")
    }

    fun importDiscoveredEndpointToMcp(ep: DiscoveredServiceEndpoint) {
        val url = if (ep.suggestedUrl.startsWith("http")) ep.suggestedUrl else "http://${ep.host}:${ep.port}/mcp"
        val comp = McpComponent(
            id = "mcp_disc_${ep.host.replace(".", "_")}_${ep.port}",
            name = ep.serviceName.take(36),
            description = "Auto-discovered via ${ep.source} on ${ep.host}:${ep.port}",
            endpointUrl = url,
            componentType = if (ep.kind == DiscoveredKind.MCP_SERVER) McpComponentType.MCP_SERVER else McpComponentType.REST_CONNECTOR,
            authType = McpAuthType.NONE,
            capabilities = listOf("discovered"),
            tools = emptyList()
        )
        saveMcpComponent(comp, null)
        discoverMcpTools(comp)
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
        _uiState.update { cur ->
            val resolvedMcp = McpRegistryStore.resolveAllEndpoints(
                cur.mcpComponents,
                profile.toServerConfig().baseUrl,
                cur.serverProfiles,
                profile.id
            )
            mcpRegistryStore.saveComponents(resolvedMcp)
            cur.copy(activeProfileId = profile.id, mcpComponents = resolvedMcp)
        }
        saveAndConnect(profile.toServerConfig())
    }

    fun deleteServerProfile(profileId: String) {
        val updated = _uiState.value.serverProfiles.filterNot { it.id == profileId }
        configStore.saveProfiles(updated)
        _uiState.update { cur ->
            val nextActive = if (cur.activeProfileId == profileId) null else cur.activeProfileId
            val cleanedMcp = cur.mcpComponents.map { c ->
                if (c.boundProfileId == profileId) c.copy(boundProfileId = "") else c
            }
            mcpRegistryStore.saveComponents(cleanedMcp)
            cur.copy(
                serverProfiles = updated,
                activeProfileId = nextActive,
                mcpComponents = cleanedMcp
            )
        }
    }

    fun runFleetDiagnosticSweep(command: AllowlistedCommand = AllowlistedCommand.GIT_STATUS) {
        val state = _uiState.value
        val targets = if (state.serverProfiles.isNotEmpty()) {
            state.serverProfiles
        } else if (state.serverConfig.isConfigured) {
            listOf(
                ServerProfile(
                    id = "active_host",
                    label = "Active Host",
                    host = state.serverConfig.host,
                    port = state.serverConfig.port,
                    authToken = state.serverConfig.authToken,
                    approvalToken = state.serverConfig.approvalToken
                )
            )
        } else emptyList()

        if (targets.isEmpty() || state.isFleetRunning) {
            showBanner("Configure a Tailscale host or save server profiles first.")
            return
        }

        _uiState.update { it.copy(isFleetRunning = true, bannerFeedback = "Sweeping ${targets.size} Tailscale host(s) concurrently...") }
        viewModelScope.launch {
            val results = withContext(Dispatchers.IO) {
                coroutineScope {
                    targets.map { profile ->
                        async {
                            val start = System.currentTimeMillis()
                            val cfg = profile.toServerConfig()
                            val diagRes = client.runDiagnostic(cfg, command, null)
                            val pendingRes = client.fetchPendingRequests(cfg)
                            val elapsed = System.currentTimeMillis() - start
                            diagRes.fold(
                                onSuccess = { out ->
                                    FleetHostResult(
                                        profileId = profile.id,
                                        label = profile.label,
                                        host = profile.host,
                                        reachable = true,
                                        latencyMs = elapsed,
                                        command = command.wireName,
                                        exitCode = out.exitCode,
                                        pendingCount = pendingRes.getOrNull()?.size ?: 0,
                                        outputExcerpt = out.stdout.ifBlank { out.stderr }
                                    )
                                },
                                onFailure = { err ->
                                    FleetHostResult(
                                        profileId = profile.id,
                                        label = profile.label,
                                        host = profile.host,
                                        reachable = false,
                                        latencyMs = elapsed,
                                        command = command.wireName,
                                        error = err.message ?: "Unreachable"
                                    )
                                }
                            )
                        }
                    }.awaitAll()
                }
            }
            val okCount = results.count { it.reachable }
            _uiState.update {
                it.copy(
                    isFleetRunning = false,
                    fleetResults = results,
                    bannerFeedback = "Fleet sweep: $okCount/${results.size} host(s) reachable."
                )
            }
            recordEvent("Fleet sweep (${command.wireName}): $okCount/${results.size} OK")
        }
    }

    fun stageSarifFindingFix(filePath: String, findSnippet: String, remediationText: String) {
        val cleanPath = filePath.trim().removePrefix("./")
        if (cleanPath.isNotBlank() && TailscaleSecurity.validateRelativeWorkspacePath(cleanPath) == null) {
            updateWorkspacePath(cleanPath)
        }
        importPatchSuggestion(findSnippet, remediationText)
        selectTab(CommandTab.FILES)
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
        val current = _uiState.value.playbooks
        if (current.any { it.id == playbook.id }) {
            showBanner("Playbook '${playbook.name}' is already installed.")
            return
        }
        val updated = (current + playbook).take(60)
        configStore.savePlaybooks(updated)
        _uiState.update { it.copy(playbooks = updated, bannerFeedback = "Saved playbook '${playbook.name}'.") }
    }

    fun installScenarioPlaybooks(selectedIds: Set<String>? = null) {
        val current = _uiState.value.playbooks
        val existingIds = current.map { it.id }.toSet()
        val toAdd = ScenarioPlaybooksCatalog.allScenarios()
            .map { it.playbook }
            .filter { selectedIds == null || it.id in selectedIds }
            .filterNot { it.id in existingIds }
        val updated = (current + toAdd).take(60)
        if (toAdd.isNotEmpty()) {
            configStore.savePlaybooks(updated)
            recordEvent("Installed ${toAdd.size} scenario playbook(s)")
        }
        _uiState.update {
            it.copy(
                playbooks = updated,
                bannerFeedback = if (toAdd.isNotEmpty()) "Added ${toAdd.size} scenario playbook(s)." else "All selected playbooks are already installed."
            )
        }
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

    fun toggleBiometricBoundSigning(enabled: Boolean) {
        configStore.setBiometricBoundSigningEnabled(enabled)
        _uiState.update {
            it.copy(
                biometricBoundSigningEnabled = enabled,
                bannerFeedback = if (enabled) {
                    "Biometric gate enabled for approval signing."
                } else {
                    "Biometric-gated signing turned off."
                }
            )
        }
    }

    fun toggleAutoHealConnectivity(enabled: Boolean) {
        connectivityMemoryStore.setAutoHealEnabled(enabled)
        refreshConnectivityMemoryState()
        showBanner(if (enabled) "Adaptive auto-heal enabled." else "Adaptive auto-heal paused.")
    }

    fun resetConnectivityMemory() {
        connectivityMemoryStore.clearAll()
        refreshConnectivityMemoryState()
        showBanner("Cleared learned connectivity memory.")
    }

    fun runSmartRemediation(silent: Boolean = false) {
        viewModelScope.launch {
            val startedMs = System.currentTimeMillis()
            val snapshot = _uiState.value
            val net = snapshot.hardwareSnapshot.network
            val cfg = snapshot.serverConfig
            val policy = AdaptiveConnectivityEngine.evaluatePolicy(
                network = net,
                hostConfigured = cfg.isConfigured,
                hostReachable = lastHostReachable,
                lastLatencyMs = lastProbeLatencyMs,
                memoryStore = connectivityMemoryStore
            )
            val action = policy.recommendedAction
            var recovered = false
            var note = ""

            when (action) {
                RemediationAction.RESCAN_INTERFACES,
                RemediationAction.PREFER_FALLBACK_TRANSPORT -> {
                    refreshHardwareSnapshotSuspend(silent = true)
                    val refreshed = _uiState.value.hardwareSnapshot.network
                    recovered = refreshed.isConnected && refreshed.isValidatedInternet
                    note = "${refreshed.primaryTransport} (${refreshed.availableTransports.size} standby)"
                }
                RemediationAction.TCP_HOST_PROBE -> {
                    val lat = AdaptiveConnectivityEngine.probeTcpLatencyMs(cfg.host, cfg.port)
                    lastProbeLatencyMs = lat
                    lastHostReachable = lat != null
                    recovered = lat != null
                    note = if (lat != null) "TCP ${lat}ms" else "unreachable"
                }
                RemediationAction.RECONNECT_WITH_BACKOFF -> {
                    if (cfg.isConfigured) {
                        val res = client.fetchCapabilities(cfg)
                        recovered = res.isSuccess
                        lastHostReachable = recovered
                        res.onSuccess { caps ->
                            _uiState.update {
                                it.copy(
                                    connectionState = ConnectionState.Connected(cfg.baseUrl, caps),
                                    lastSyncedAtLabel = formatNow()
                                )
                            }
                            note = "reconnected"
                        }.onFailure { note = it.message?.take(48) ?: "retry failed" }
                    }
                }
                RemediationAction.THROTTLE_POLLING -> {
                    val targetPoll = policy.recommendedPollSeconds.takeIf { it > 0 } ?: 30
                    if (snapshot.pollIntervalSeconds in 1 until targetPoll) {
                        setPollInterval(30)
                    }
                    recovered = true
                    note = "poll throttled"
                }
                RemediationAction.BOOST_POLLING -> {
                    recovered = true
                    note = "link healthy"
                }
                RemediationAction.PROMPT_CAPTIVE_PORTAL -> {
                    recovered = false
                    note = "browser sign-in needed"
                }
                RemediationAction.PROMPT_VPN_TUNNEL -> {
                    recovered = net.hasVpn || net.tailscaleIp != null
                    note = if (recovered) "tunnel active" else "Tailscale/VPN offline"
                }
                RemediationAction.OFFLINE_STANDBY -> {
                    recovered = true
                    note = "using cached standby"
                }
            }

            val durationMs = (System.currentTimeMillis() - startedMs).coerceAtLeast(1L)
            connectivityMemoryStore.recordRemediationOutcome(
                transportSignature = net.transportSignature,
                failureSignature = policy.activeFailure,
                action = action,
                recovered = recovered,
                recoveryMs = durationMs,
                note = note
            )
            refreshConnectivityMemoryState()
            if (!silent) {
                showBanner("Remediation '${action.label}': ${if (recovered) "OK" else "Needs attention"}${if (note.isNotBlank()) " · $note" else ""}")
            }
        }
    }

    fun buildVerifiedIncidentBundleText(): String {
        val state = _uiState.value
        val verification = signedAuditStore.verifyChain()
        val auditSummary = "Verified: ${verification.verified} · Records: ${verification.recordCount} · Head: ${verification.headHashShort} · Signature failures: ${verification.signatureFailures}"
        val driftText = state.baselines.values.joinToString("\n") { "- ${it.commandWireName} saved ${it.savedAt}" }
        return IncidentBundleHelper.buildVerifiedIncidentBundle(
            hostLabel = state.serverConfig.host.ifBlank { "Local/Preview" },
            verifiedAuditSummary = auditSummary,
            preflightReport = state.preflightReport,
            connectivityMemory = state.connectivityMemory,
            driftSummary = driftText,
            diagnostic = state.lastDiagnostic,
            applyPiiMask = true
        )
    }

    fun exportVerifiedIncidentBundle() {
        val bundle = buildVerifiedIncidentBundleText()
        IncidentBundleHelper.shareTextFile(
            context = getApplication(),
            fileName = "verified-incident-bundle.md",
            content = bundle
        ).onSuccess {
            showBanner("Opened share sheet for verified incident bundle.")
        }.onFailure { err ->
            showBanner("Could not export bundle: ${err.message}")
        }
    }

    fun stageAiPatchReplacements(pairs: List<ReplacementPair>) {
        if (pairs.isEmpty()) return
        _uiState.update {
            it.copy(
                replacements = pairs,
                bannerFeedback = "Staged ${pairs.size} AI-proposed exact-match replacement(s) for review."
            )
        }
        selectTab(CommandTab.FILES)
    }

    private fun refreshConnectivityMemoryState() {
        val s = _uiState.value
        val mem = AdaptiveConnectivityEngine.buildSnapshot(
            memoryStore = connectivityMemoryStore,
            network = s.hardwareSnapshot.network,
            hostConfigured = s.serverConfig.isConfigured,
            hostReachable = lastHostReachable,
            lastLatencyMs = lastProbeLatencyMs
        )
        _uiState.update { it.copy(connectivityMemory = mem) }
    }

    fun pushWidgetSummary(activeProviderLabel: String = "Gemini") {
        val s = _uiState.value
        val hostPart = if (s.isLiveConnected) s.serverConfig.host else "Preview"
        val pending = if (s.isLiveConnected) s.pendingJobs.size else s.localPreviewJobs.count { it.status == "pending_approval" }
        CommandCenterWidgetProvider.updateStatusSummary(getApplication(), "$hostPart · $pending pending · $activeProviderLabel")
    }

    // --- Network Services, USB / External Drives & Automated Backups ---

    fun refreshHardwareSnapshot(silent: Boolean = false) {
        viewModelScope.launch {
            refreshHardwareSnapshotSuspend(silent)
        }
    }

    suspend fun refreshHardwareSnapshotSuspend(silent: Boolean = false) {
        val app = getApplication<Application>()
        val prevNfc = _uiState.value.hardwareSnapshot.nfc
        val prevBle = _uiState.value.hardwareSnapshot.bluetooth.bleDiscoveredDevices
        val snap = withContext(Dispatchers.IO) {
            NetworkAndUsbDetector.inspectAll(
                context = app,
                readerModeActive = prevNfc.readerModeActive,
                lastTag = prevNfc.lastTag,
                existingBleDevices = prevBle
            )
        }
        _uiState.update { current ->
            val updated = current.copy(
                hardwareSnapshot = snap,
                localTailscaleIp = snap.network.tailscaleIp ?: current.localTailscaleIp,
                bannerFeedback = if (silent) current.bannerFeedback else {
                    "Scanned: ${snap.network.primaryTransport} · ${snap.usbDevices.size} USB · ${snap.bluetooth.bondedDevices.size} BT · NFC ${if (snap.nfc.isEnabled) "ON" else "OFF"}"
                }
            )
            updated.copy(predictiveRecommendations = recomputePredictive(updated))
        }
        refreshConnectivityMemoryState()
        if (!silent && _uiState.value.backupSettings.autoBackupOnUsbAttach && snap.usbDevices.any { it.isStorage }) {
            val usbTargets = _uiState.value.backupTargets.filter { it.enabled && it.kind == BackupTargetKind.USB_EXTERNAL }
            if (usbTargets.isNotEmpty()) {
                showBanner("USB storage detected! Linked drive targets: ${usbTargets.size}.")
            }
        }
    }

    fun scanBluetoothLe() {
        val app = getApplication<Application>()
        if (!NetworkAndUsbDetector.hasBluetoothScanPermission(app)) {
            showBanner("Grant Bluetooth Scan permission first.")
            return
        }
        _uiState.update { cur ->
            val bt = cur.hardwareSnapshot.bluetooth.copy(isScanningBle = true)
            cur.copy(
                hardwareSnapshot = cur.hardwareSnapshot.copy(bluetooth = bt),
                bannerFeedback = "Scanning nearby Bluetooth Low Energy devices..."
            )
        }
        viewModelScope.launch {
            val bleList = NetworkAndUsbDetector.scanBleDevices(app)
            val prevNfc = _uiState.value.hardwareSnapshot.nfc
            val refreshed = withContext(Dispatchers.IO) {
                NetworkAndUsbDetector.inspectAll(
                    context = app,
                    readerModeActive = prevNfc.readerModeActive,
                    lastTag = prevNfc.lastTag,
                    existingBleDevices = bleList
                )
            }
            _uiState.update { cur ->
                val updated = cur.copy(
                    hardwareSnapshot = refreshed,
                    bannerFeedback = "BLE scan complete: ${bleList.size} device(s), ${refreshed.bluetooth.bondedDevices.size} bonded."
                )
                updated.copy(predictiveRecommendations = recomputePredictive(updated))
            }
            recordEvent("BLE scan found ${bleList.size} peripheral(s)")
        }
    }

    fun setNfcReaderModeActive(enabled: Boolean) {
        val app = getApplication<Application>()
        val nfc = NetworkAndUsbDetector.inspectNfc(
            context = app,
            readerModeActive = enabled,
            lastTag = _uiState.value.hardwareSnapshot.nfc.lastTag
        )
        _uiState.update { cur ->
            val updated = cur.copy(
                hardwareSnapshot = cur.hardwareSnapshot.copy(nfc = nfc),
                bannerFeedback = if (enabled) "NFC Reader Mode armed — tap any NDEF tag or smart card." else "NFC Reader Mode paused."
            )
            updated.copy(predictiveRecommendations = recomputePredictive(updated))
        }
    }

    fun openPreflightDialog() {
        _uiState.update { it.copy(showPreflightDialog = true) }
        if (!_uiState.value.isRunningPreflight) {
            runPreflightSelfCheck()
        }
    }

    fun dismissPreflightDialog() {
        _uiState.update { it.copy(showPreflightDialog = false) }
    }

    fun runPreflightSelfCheck(probeEndpoints: Boolean = true) {
        val snapshot = _uiState.value
        _uiState.update { it.copy(isRunningPreflight = true) }
        viewModelScope.launch {
            val report = PreflightSelfCheckEngine.runAllChecks(
                context = getApplication(),
                serverConfig = snapshot.serverConfig,
                mcpComponents = snapshot.mcpComponents,
                hardwareSnapshot = snapshot.hardwareSnapshot,
                probeEndpoints = probeEndpoints
            )
            _uiState.update { it.copy(isRunningPreflight = false, preflightReport = report) }
        }
    }

    fun handleShortcutDirective(directive: ShortcutLaunchDirective) {
        directive.tabWire?.let { wire ->
            if (wire.startsWith("VAULT_")) {
                selectTab(CommandTab.VAULT)
                val subName = wire.removePrefix("VAULT_")
                runCatching { com.example.model.VaultSubTab.valueOf(subName) }.getOrNull()?.let { sub ->
                    _uiState.update { it.copy(pendingAutoVaultSubTab = sub) }
                }
            } else {
                runCatching { CommandTab.valueOf(wire) }.getOrNull()?.let { selectTab(it) }
            }
        }
        directive.playbookId?.let { pbId ->
            _uiState.update { it.copy(pendingAutoPlaybookId = pbId) }
            showBanner("Shortcut queued playbook '$pbId'.")
        }
        if (directive.openPreflight) {
            openPreflightDialog()
        }
    }

    fun handleDeepLinkUri(rawUri: String) {
        val trimmed = rawUri.trim()
        when {
            trimmed.startsWith("server-commander://", ignoreCase = true) -> {
                OnboardingBundleParser.parse(trimmed)
                    .onSuccess { bundle ->
                        val cfg = ServerConfig(
                            host = bundle.host,
                            port = bundle.port,
                            authToken = bundle.authToken,
                            approvalToken = bundle.approvalToken
                        )
                        saveAndConnect(cfg)
                        showBanner("Connecting to deep-linked host '${bundle.label.ifBlank { bundle.host }}'.")
                    }
                    .onFailure { err ->
                        showBanner("Deep-link onboarding rejected: ${err.message}")
                    }
            }
            trimmed.startsWith("androidautomation://", ignoreCase = true) -> {
                val parsed = runCatching { Uri.parse(trimmed) }.getOrNull() ?: return
                when (parsed.host?.lowercase(Locale.US)) {
                    "playbook" -> {
                        val pbId = parsed.lastPathSegment?.takeIf { it.isNotBlank() } ?: return
                        _uiState.update { it.copy(pendingAutoPlaybookId = pbId) }
                        showBanner("Deep-link queued playbook '$pbId'.")
                    }
                    "preflight" -> openPreflightDialog()
                    "tab" -> {
                        val tabName = parsed.lastPathSegment?.uppercase(Locale.US) ?: return
                        runCatching { CommandTab.valueOf(tabName) }.getOrNull()?.let { selectTab(it) }
                    }
                    else -> showBanner("Opened deep-link: ${parsed.host.orEmpty()}")
                }
            }
        }
    }

    fun handleNfcTagEvent(event: NfcTagEvent) {
        _uiState.update { cur ->
            val nfc = cur.hardwareSnapshot.nfc.copy(lastTag = event)
            val updated = cur.copy(
                hardwareSnapshot = cur.hardwareSnapshot.copy(nfc = nfc),
                triggerActivityLog = (listOf("${formatNow()} · NFC tap ${event.tagUidHex}: ${event.parsedActionSummary}") + cur.triggerActivityLog).take(25),
                bannerFeedback = "NFC detected: ${event.parsedActionSummary}"
            )
            updated.copy(predictiveRecommendations = recomputePredictive(updated))
        }
        recordEvent("NFC tap (${event.tagUidHex})")

        val directive = event.ndefRecords.firstNotNullOfOrNull { NfcAutomationHelper.parseDirective(it) }
        val handledExplicitDirective = when (directive) {
            is NfcAutomationHelper.ParsedNfcDirective.OnboardingUri -> {
                OnboardingBundleParser.parse(directive.rawPayload)
                    .onSuccess { saveAndConnect(it.toServerConfig()) }
                    .onFailure { showBanner("Invalid NFC onboarding bundle: ${it.message}") }
                true
            }
            is NfcAutomationHelper.ParsedNfcDirective.RunPlaybook -> {
                if (findPlaybookById(directive.playbookId) != null) {
                    _uiState.update { it.copy(pendingAutoPlaybookId = directive.playbookId) }
                } else {
                    showBanner("NFC playbook '${directive.playbookId}' not found in catalog.")
                }
                true
            }
            is NfcAutomationHelper.ParsedNfcDirective.StageScript -> {
                val preset = ScenarioCommandScripts.allScripts().firstOrNull { it.id == directive.scriptIdOrCommand }
                if (preset != null) {
                    loadCommandScriptToTerminal(preset)
                } else {
                    queueSuggestedCommand(directive.scriptIdOrCommand)
                }
                true
            }
            is NfcAutomationHelper.ParsedNfcDirective.LaunchSwarm -> {
                _uiState.update { it.copy(pendingAutoSwarmGoal = directive.goal) }
                true
            }
            is NfcAutomationHelper.ParsedNfcDirective.TriggerBackups -> {
                runAllBackupsNow()
                true
            }
            is NfcAutomationHelper.ParsedNfcDirective.RawNote, null -> false
        }

        val needle = "${event.tagUidHex} ${event.ndefRecords.joinToString(" ")}"
        val matches = TriggerRuleMatcher.findMatches(_uiState.value.triggerRules, AutomationTriggerKind.NFC_TAG_TAP, needle)
        val filteredMatches = if (handledExplicitDirective) {
            // Preserve explicit NDEF action directives from being overwritten by catch-all (blank filter) NFC rules.
            matches.filter { it.matchFilter.isNotBlank() }
        } else {
            matches
        }
        filteredMatches.forEach { rule -> fireTriggerRule(rule, needle) }
    }

    fun simulateNfcTag(uidHex: String, payloadText: String) {
        val ev = NfcAutomationHelper.simulateTagPayload(uidHex, payloadText)
        handleNfcTagEvent(ev)
    }

    fun addTriggerRule(rule: AutomationTriggerRule) {
        val updated = (_uiState.value.triggerRules + rule).take(25)
        backupStore.saveTriggerRules(updated)
        _uiState.update { it.copy(triggerRules = updated, bannerFeedback = "Added auto-trigger '${rule.name}'.") }
        recordEvent("Added trigger rule: ${rule.name}")
    }

    fun toggleTriggerRule(ruleId: String, enabled: Boolean) {
        val updated = _uiState.value.triggerRules.map { if (it.id == ruleId) it.copy(enabled = enabled) else it }
        backupStore.saveTriggerRules(updated)
        _uiState.update { it.copy(triggerRules = updated) }
    }

    fun deleteTriggerRule(ruleId: String) {
        val updated = _uiState.value.triggerRules.filterNot { it.id == ruleId }
        backupStore.saveTriggerRules(updated)
        _uiState.update { it.copy(triggerRules = updated, bannerFeedback = "Removed auto-trigger rule.") }
    }

    fun testFireTriggerRule(rule: AutomationTriggerRule) {
        fireTriggerRule(rule, "manual test")
    }

    fun evaluateAndFireAutoTriggers(kind: AutomationTriggerKind, signalDetail: String) {
        val matches = TriggerRuleMatcher.findMatches(_uiState.value.triggerRules, kind, signalDetail)
        if (matches.isEmpty()) return
        matches.forEach { rule -> fireTriggerRule(rule, signalDetail) }
    }

    private fun fireTriggerRule(rule: AutomationTriggerRule, signalDetail: String) {
        val stamp = formatNow()
        val updatedRules = _uiState.value.triggerRules.map { r ->
            if (r.id == rule.id) r.copy(lastFiredAt = stamp, fireCount = r.fireCount + 1) else r
        }
        backupStore.saveTriggerRules(updatedRules)
        _uiState.update {
            it.copy(
                triggerRules = updatedRules,
                triggerActivityLog = (listOf("$stamp · Fired '${rule.name}' ($signalDetail)") + it.triggerActivityLog).take(25)
            )
        }
        recordEvent("Auto-trigger: ${rule.name}")

        when (rule.actionKind) {
            AutomationTriggerAction.RUN_PLAYBOOK -> {
                val targetId = rule.targetIdOrPayload.ifBlank { "sc_gov_preflight" }
                _uiState.update { it.copy(pendingAutoPlaybookId = targetId) }
            }
            AutomationTriggerAction.QUEUE_SCRIPT -> {
                val preset = ScenarioCommandScripts.allScripts().firstOrNull { it.id == rule.targetIdOrPayload }
                if (preset != null) {
                    if (rule.requireApprovalGate) {
                        loadCommandScriptToTerminal(preset)
                    } else {
                        queueSuggestedCommand(preset.command)
                    }
                } else if (rule.targetIdOrPayload.isNotBlank()) {
                    queueSuggestedCommand(rule.targetIdOrPayload)
                }
            }
            AutomationTriggerAction.RUN_BACKUPS -> {
                runAllBackupsNow()
            }
            AutomationTriggerAction.LAUNCH_SWARM -> {
                val goal = rule.targetIdOrPayload.ifBlank { "Security & hardware audit triggered by ${rule.triggerKind.label}" }
                _uiState.update { it.copy(pendingAutoSwarmGoal = goal) }
            }
            AutomationTriggerAction.IMPORT_ONBOARDING -> {
                OnboardingBundleParser.parse(rule.targetIdOrPayload)
                    .onSuccess { saveAndConnect(it.toServerConfig()) }
                    .onFailure { showBanner("Invalid trigger onboarding payload: ${it.message}") }
            }
        }
    }

    fun executePredictiveRecommendation(rec: PredictiveRecommendation) {
        recordEvent("Predictive trigger: ${rec.title}")
        when (rec.suggestedActionKind) {
            AutomationTriggerAction.RUN_PLAYBOOK -> {
                _uiState.update { it.copy(pendingAutoPlaybookId = rec.targetIdOrPayload) }
            }
            AutomationTriggerAction.QUEUE_SCRIPT -> {
                val preset = ScenarioCommandScripts.allScripts().firstOrNull { it.id == rec.targetIdOrPayload }
                if (preset != null) loadCommandScriptToTerminal(preset) else queueSuggestedCommand(rec.targetIdOrPayload)
            }
            AutomationTriggerAction.RUN_BACKUPS -> runAllBackupsNow()
            AutomationTriggerAction.LAUNCH_SWARM -> _uiState.update { it.copy(pendingAutoSwarmGoal = rec.targetIdOrPayload) }
            AutomationTriggerAction.IMPORT_ONBOARDING -> {
                OnboardingBundleParser.parse(rec.targetIdOrPayload).getOrNull()?.let { p ->
                    saveAndConnect(p.toServerConfig())
                }
            }
        }
    }

    fun findPlaybookById(id: String): WorkflowPlaybook? =
        _uiState.value.playbooks.firstOrNull { it.id == id }
            ?: ScenarioPlaybooksCatalog.allScenarios().map { it.playbook }.firstOrNull { it.id == id }

    fun clearPendingAutoPlaybook() {
        _uiState.update { it.copy(pendingAutoPlaybookId = null) }
    }

    fun clearPendingAutoSwarm() {
        _uiState.update { it.copy(pendingAutoSwarmGoal = null) }
    }

    fun clearPendingAutoVaultSubTab() {
        _uiState.update { it.copy(pendingAutoVaultSubTab = null) }
    }

    fun recordSignedAuditEvent(event: String, summary: String) {
        val signature = CryptoSecurityHelper.signApprovalPayload("$event|$summary|${System.currentTimeMillis()}")
        val entry = AuditEntry(formatNow(), event, "${summary.take(110)} [${signature.keyFingerprint}]")
        viewModelScope.launch(Dispatchers.IO) {
            signedAuditStore.append(entry)
            val verification = signedAuditStore.verifyChain()
            _uiState.update { current ->
                current.copy(
                    auditChainStatus = AuditChainStatus(
                        entryCount = verification.recordCount,
                        headHashShort = verification.headHashShort,
                        verified = verification.verified
                    )
                )
            }
        }
        _uiState.update { current ->
            current.copy(auditEntries = (listOf(entry) + current.auditEntries).take(50))
        }
    }

    private fun recomputePredictive(state: CommandCenterUiState): List<PredictiveRecommendation> {
        val pendingCount = if (state.isLiveConnected) {
            state.pendingJobs.size
        } else {
            state.localPreviewJobs.count { it.status == "pending_approval" }
        }
        val staleBackup = state.backupTargets.any { it.enabled } && state.backupHistory.isEmpty()
        val driftCount = if (state.lastDiagnostic != null &&
            state.baselines[state.lastDiagnostic.command] != null &&
            state.baselines[state.lastDiagnostic.command]?.stdoutSnapshot != state.lastDiagnostic.stdout
        ) 1 else 0

        return PredictiveAutomationEngine.computeRecommendations(
            snapshot = state.hardwareSnapshot,
            pendingApprovals = pendingCount,
            isLiveConnected = state.isLiveConnected,
            enabledBackupTargets = state.backupTargets.count { it.enabled },
            staleBackupDue = staleBackup,
            driftDetectedCount = driftCount
        )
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
        val merged = settings.copy(hasEncryptionPassphrase = backupStore.loadEncryptionPassphrase().isNotBlank())
        backupStore.saveSettings(merged)
        BackupAutomationWorker.applySchedule(getApplication(), merged)
        _uiState.update { it.copy(backupSettings = merged) }
    }

    fun saveBackupEncryptionPassphrase(passphrase: String) {
        backupStore.saveEncryptionPassphrase(passphrase)
        val hasPass = backupStore.loadEncryptionPassphrase().isNotBlank()
        val updated = _uiState.value.backupSettings.copy(
            hasEncryptionPassphrase = hasPass,
            encryptWithPassphrase = if (hasPass) true else false
        )
        backupStore.saveSettings(updated)
        BackupAutomationWorker.applySchedule(getApplication(), updated)
        _uiState.update {
            it.copy(
                backupSettings = updated,
                bannerFeedback = if (hasPass) "Saved AES-256-GCM backup passphrase." else "Cleared backup passphrase."
            )
        }
    }

    fun runBackupTargetNow(target: BackupTarget, extraVaultMarkdown: String = "", extraAuditSummary: String = "") {
        val settings = _uiState.value.backupSettings
        val retention = settings.retentionCount
        val passphrase = if (settings.encryptWithPassphrase) backupStore.loadEncryptionPassphrase() else ""
        _uiState.update { it.copy(isBusy = true, bannerFeedback = "Backing up to '${target.label}'...") }
        viewModelScope.launch {
            val log = withContext(Dispatchers.IO) {
                BackupAutomationStore.writeBackupToTarget(
                    context = getApplication(),
                    target = target,
                    extraVaultExport = extraVaultMarkdown,
                    extraAuditSummary = extraAuditSummary,
                    retentionCount = retention,
                    encryptionPassphrase = passphrase
                )
            }
            if (!log.success) {
                BackupAutomationWorker.enqueueImmediateBackup(getApplication(), target.id)
            }
            backupStore.appendHistory(log)
            val updatedTargets = _uiState.value.backupTargets.map {
                if (it.id == target.id) it.copy(
                    lastRunAt = log.timestamp,
                    lastStatus = if (log.success) "OK · ${NetworkAndUsbDetector.formatBytes(log.sizeBytes)}" else "RETRY QUEUED: ${log.message.take(32)}",
                    lastSizeBytes = log.sizeBytes
                ) else it
            }
            backupStore.saveTargets(updatedTargets)
            _uiState.update {
                it.copy(
                    isBusy = false,
                    backupTargets = updatedTargets,
                    backupHistory = backupStore.loadHistory(),
                    bannerFeedback = if (log.success) "Backup saved to '${target.label}' (${NetworkAndUsbDetector.formatBytes(log.sizeBytes)})." else "Backup error (queued durable retry): ${log.message}"
                )
            }
        }
    }

    suspend fun runAllBackupsSuspend(extraVaultMarkdown: String = "", extraAuditSummary: String = ""): Int {
        val enabledTargets = _uiState.value.backupTargets.filter { it.enabled }
        if (enabledTargets.isEmpty()) return 0
        val settings = _uiState.value.backupSettings
        val retention = settings.retentionCount
        val passphrase = if (settings.encryptWithPassphrase) backupStore.loadEncryptionPassphrase() else ""
        val logs = withContext(Dispatchers.IO) {
            enabledTargets.map { t ->
                val log = BackupAutomationStore.writeBackupToTarget(
                    context = getApplication(),
                    target = t,
                    extraVaultExport = extraVaultMarkdown,
                    extraAuditSummary = extraAuditSummary,
                    retentionCount = retention,
                    encryptionPassphrase = passphrase
                )
                backupStore.appendHistory(log)
                t.id to log
            }
        }
        val logMap = logs.toMap()
        if (logs.any { !it.second.success }) {
            BackupAutomationWorker.enqueueImmediateBackup(getApplication())
        }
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
                backupTargets = updatedTargets,
                backupHistory = backupStore.loadHistory()
            )
        }
        return okCount
    }

    fun runAllBackupsNow(extraVaultMarkdown: String = "", extraAuditSummary: String = "") {
        val enabledTargets = _uiState.value.backupTargets.filter { it.enabled }
        if (enabledTargets.isEmpty()) {
            showBanner("No enabled backup targets yet.")
            return
        }
        _uiState.update { it.copy(isBusy = true, bannerFeedback = "Running ${enabledTargets.size} backup(s)...") }
        viewModelScope.launch {
            val okCount = runAllBackupsSuspend(extraVaultMarkdown, extraAuditSummary)
            _uiState.update {
                it.copy(
                    isBusy = false,
                    bannerFeedback = if (okCount < enabledTargets.size) {
                        "Completed $okCount/${enabledTargets.size} backup(s) (queued durable retry for failures)."
                    } else {
                        "Completed $okCount/${enabledTargets.size} backup(s)."
                    }
                )
            }
        }
    }

    fun restoreBackupFromUri(uri: Uri, passphrase: String = "", onVaultMarkdown: ((String) -> Unit)? = null) {
        _uiState.update { it.copy(isBusy = true, pendingRestorePassphraseUri = null, bannerFeedback = "Restoring backup archive...") }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = getApplication<Application>().contentResolver.openInputStream(uri)?.use { stream ->
                        TailscaleSecurity.readBoundedBytes(stream, 4L * 1024L * 1024L)
                    } ?: error("Could not read selected backup file.")
                    BackupAutomationStore.restoreBackupBundle(getApplication(), bytes, passphrase).getOrThrow()
                }
            }
            result.onSuccess { summary ->
                val cfg = configStore.load()
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        mcpComponents = mcpRegistryStore.loadComponents(cfg.baseUrl),
                        devSystems = devWorkspaceStore.loadSystems(),
                        serverProfiles = configStore.loadProfiles(),
                        bannerFeedback = "Restored ${summary.mcpRestored} MCP, ${summary.devSystemsRestored} IDE/CLI, ${summary.profilesRestored} profile(s)."
                    )
                }
                if (summary.vaultMarkdown.isNotBlank()) {
                    onVaultMarkdown?.invoke(summary.vaultMarkdown)
                }
                recordEvent("Restored backup (${summary.createdAt.ifBlank { "archive" }})")
            }.onFailure { err ->
                val needsPass = err is BackupEncryptionHelper.PassphraseRequiredException
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        pendingRestorePassphraseUri = if (needsPass) uri.toString() else null,
                        bannerFeedback = "Restore failed: ${err.message}"
                    )
                }
            }
        }
    }

    fun dismissRestorePassphrasePrompt() {
        _uiState.update { it.copy(pendingRestorePassphraseUri = null) }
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
