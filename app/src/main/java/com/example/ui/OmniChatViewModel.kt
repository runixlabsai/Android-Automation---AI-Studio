package com.example.ui

import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AiProviderKeyStore
import com.example.data.MultiProviderAiClient
import com.example.data.OmniChatAiService
import com.example.data.OmniChatRepository
import com.example.domain.CompressionEngine
import com.example.domain.CryptoSecurityHelper
import com.example.domain.MultiAgentOrchestrator
import com.example.domain.PiiMasker
import com.example.domain.RagMatchResult
import com.example.domain.SemanticRagEngine
import com.example.domain.VaultConflictHint
import com.example.model.AgentPersona
import com.example.model.AgentSkillPreset
import com.example.model.AiProvider
import com.example.model.ArenaReply
import com.example.model.BatchExtractionResult
import com.example.model.ChatMessage
import com.example.model.SwarmRunState
import com.example.model.SwarmTaskSpec
import com.example.model.ChatThread
import com.example.model.ExtractionRecord
import com.example.model.GraphEdge
import com.example.model.GraphNode
import com.example.model.McpComponent
import com.example.model.McpInvocationResult
import com.example.model.McpToolDescriptor
import com.example.model.ParsedVaultArchive
import com.example.model.PendingMcpToolCall
import com.example.model.PromptTemplate
import com.example.model.ProviderUsageStats
import com.example.model.SecurityClearance
import com.example.model.UserAbacProfile
import com.example.model.VaultNote
import com.example.model.VaultSubTab
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val OMNI_VM_TAG = "OmniChatViewModel"

data class OmniChatUiState(
    val activeSubTab: VaultSubTab = VaultSubTab.NOTES,
    val notes: List<VaultNote> = emptyList(),
    val agents: List<AgentPersona> = emptyList(),
    val graphNodes: List<GraphNode> = emptyList(),
    val graphEdges: List<GraphEdge> = emptyList(),
    val chatMessages: List<ChatMessage> = emptyList(),
    val extractions: List<ExtractionRecord> = emptyList(),
    val abacProfile: UserAbacProfile? = null,
    // Multi-provider AI state
    val activeProvider: AiProvider = AiProvider.GEMINI,
    val selectedModels: Map<AiProvider, String> = AiProvider.entries.associateWith { it.defaultModel },
    val configuredProviders: Map<AiProvider, Boolean> = mapOf(AiProvider.GEMINI to true),
    val autoFallbackEnabled: Boolean = true,
    val providerUsage: Map<AiProvider, ProviderUsageStats> = emptyMap(),
    val lastKeyTestStatus: Map<AiProvider, String> = emptyMap(),
    // Arena compare mode
    val arenaMode: Boolean = false,
    val arenaProviders: Set<AiProvider> = setOf(AiProvider.GEMINI),
    val arenaReplies: List<ArenaReply> = emptyList(),
    val isArenaRunning: Boolean = false,
    // Chat threads, compaction & Prompt library
    val threads: List<ChatThread> = emptyList(),
    val activeThreadId: String = "thread_main",
    val threadSummaries: Map<String, String> = emptyMap(),
    val isCompacting: Boolean = false,
    val prompts: List<PromptTemplate> = emptyList(),
    // Autonomous MCP Tool Calling
    val mcpToolCallingEnabled: Boolean = true,
    val pendingMcpToolCalls: List<PendingMcpToolCall> = emptyList(),
    // Chat controls
    val selectedAgentId: String? = null,
    val chatInput: String = "",
    val attachedImage: Bitmap? = null,
    val attachedImageLabel: String? = null,
    val useRagContext: Boolean = true,
    val piiMaskEnabled: Boolean = true,
    val isAiStreaming: Boolean = false,
    val streamingReplyText: String = "",
    val citationsByMessageKey: Map<String, List<String>> = emptyMap(),
    // Batch Extraction Pipeline
    val extractionTitle: String = "",
    val extractionSourceText: String = "",
    val saveExtractionAsNote: Boolean = true,
    val isExtracting: Boolean = false,
    val lastExtraction: BatchExtractionResult? = null,
    val lastExtractionCompressionSummary: String = "",
    val lastExtractionPiiCount: Int = 0,
    // Status / error banner
    val statusBanner: String? = null,
    val syncError: String? = null,
    // Graph selection & filters
    val selectedNodeId: String? = null,
    val graphSearchQuery: String = "",
    val graphTypeFilter: String = "ALL",
    // Vault conflict hints
    val vaultConflicts: List<VaultConflictHint> = emptyList(),
    // Debounced off-main-thread previews
    val secretFindings: List<com.example.domain.SecretScanFinding> = emptyList(),
    val previewRagMatches: RagMatchResult = RagMatchResult(emptyList(), emptyList(), "", emptyList())
) {
    val activeAgent: AgentPersona?
        get() = agents.firstOrNull { it.id == selectedAgentId && it.active }
            ?: agents.firstOrNull { it.active }

    val activeModel: String
        get() = selectedModels[activeProvider] ?: activeProvider.defaultModel

    val visibleThreadMessages: List<ChatMessage>
        get() = chatMessages.filter { msg ->
            if (activeThreadId == "thread_main") {
                !msg.agentId.contains("::") || msg.agentId.startsWith("thread_main::")
            } else {
                msg.agentId.startsWith("${activeThreadId}::")
            }
        }

    val activeThreadSummary: String
        get() = threadSummaries[activeThreadId].orEmpty()

    val threadTokenEstimate: Int
        get() {
            val chars = visibleThreadMessages.sumOf { it.content.length } + activeThreadSummary.length
            return (chars / 4).coerceAtLeast(if (visibleThreadMessages.isNotEmpty()) 1 else 0)
        }

    val secretFindingsCount: Int
        get() = if (piiMaskEnabled) 0 else secretFindings.size
}

/**
 * Plain ViewModel scoped per signed-in user UID via viewModel(key = uid, factory = ...).
 * Coordinates real-time Firestore streams, multi-provider AI orchestration (Gemini keyless via
 * Firebase AI Logic + Grok, ChatGPT, Claude, Perplexity, DeepSeek via user-supplied Keystore keys),
 * RAG citations, multimodal image chat, batch extraction, Agent Studio, Notes Vault, and Graph.
 */
class OmniChatViewModel(
    private val userId: String,
    private val displayNameFallback: String,
    private val repository: OmniChatRepository,
    private val providerKeyStore: AiProviderKeyStore,
    private val aiService: OmniChatAiService = OmniChatAiService(),
    private val multiProviderClient: MultiProviderAiClient = MultiProviderAiClient(),
    private val encryptedVectorSearch: ((String) -> List<com.example.data.VectorSearchHit>)? = null
) : ViewModel() {

    private var mcpComponentsProvider: () -> List<McpComponent> = { emptyList() }
    private var mcpToolExecutor: (suspend (McpComponent, McpToolDescriptor, String) -> McpInvocationResult)? = null

    private val swarmOrchestrator = MultiAgentOrchestrator()
    val swarmState: StateFlow<SwarmRunState> = swarmOrchestrator.state

    private val _streamingReplyFlow = MutableStateFlow("")
    val streamingReplyFlow: StateFlow<String> = _streamingReplyFlow.asStateFlow()

    private val _uiState = MutableStateFlow(OmniChatUiState())
    val uiState: StateFlow<OmniChatUiState> = _uiState.asStateFlow()

    init {
        hydrateStoresAsync()
        observeDebouncedChatPreviews()
        if (userId.isNotBlank()) {
            startObservers()
        }
    }

    private fun hydrateStoresAsync() {
        viewModelScope.launch(Dispatchers.IO) {
            val loadedThreads = providerKeyStore.loadThreads()
            val activeProv = providerKeyStore.loadActiveProvider()
            val models = AiProvider.entries.associateWith { providerKeyStore.loadSelectedModel(it) }
            val configured = providerKeyStore.configuredMap()
            val autoFallback = providerKeyStore.isAutoFallbackEnabled()
            val usage = providerKeyStore.loadUsageStats()
            val summaries = providerKeyStore.loadThreadSummaries()
            val prompts = providerKeyStore.loadPrompts()
            _uiState.update {
                it.copy(
                    activeProvider = activeProv,
                    selectedModels = models,
                    configuredProviders = configured,
                    autoFallbackEnabled = autoFallback,
                    providerUsage = usage,
                    threads = loadedThreads,
                    activeThreadId = loadedThreads.firstOrNull()?.id ?: "thread_main",
                    threadSummaries = summaries,
                    prompts = prompts
                )
            }
        }
    }

    @OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
    private fun observeDebouncedChatPreviews() {
        viewModelScope.launch {
            _uiState
                .map { Triple(it.chatInput, it.useRagContext, it.piiMaskEnabled) to (it.notes to it.graphNodes) }
                .distinctUntilChanged()
                .debounce(180L)
                .mapLatest { (flags, corpus) ->
                    val (input, ragOn, maskOn) = flags
                    val (notes, nodes) = corpus
                    val findings = if (!maskOn && input.isNotBlank()) {
                        CryptoSecurityHelper.scanForSecrets(input)
                    } else emptyList()
                    val rag = if (ragOn && input.trim().length >= 3) {
                        SemanticRagEngine.retrieve(input, notes, nodes, topNotes = 2, topNodes = 3)
                    } else RagMatchResult(emptyList(), emptyList(), "", emptyList())
                    findings to rag
                }
                .flowOn(Dispatchers.Default)
                .collect { (findings, rag) ->
                    _uiState.update { it.copy(secretFindings = findings, previewRagMatches = rag) }
                }
        }
    }

    override fun onCleared() {
        swarmOrchestrator.cancelAll()
        super.onCleared()
    }

    fun bindMcpBridge(
        componentsProvider: () -> List<McpComponent>,
        executor: suspend (McpComponent, McpToolDescriptor, String) -> McpInvocationResult
    ) {
        mcpComponentsProvider = componentsProvider
        mcpToolExecutor = executor
    }

    fun refreshProviderConfig() {
        _uiState.update {
            it.copy(
                activeProvider = providerKeyStore.loadActiveProvider(),
                selectedModels = AiProvider.entries.associateWith { p -> providerKeyStore.loadSelectedModel(p) },
                configuredProviders = providerKeyStore.configuredMap(),
                autoFallbackEnabled = providerKeyStore.isAutoFallbackEnabled(),
                providerUsage = providerKeyStore.loadUsageStats()
            )
        }
    }

    fun toggleAutoFallback(enabled: Boolean) {
        providerKeyStore.setAutoFallbackEnabled(enabled)
        _uiState.update { it.copy(autoFallbackEnabled = enabled) }
    }

    fun testProviderKey(provider: AiProvider, model: String, rawKey: String) {
        _uiState.update {
            it.copy(lastKeyTestStatus = it.lastKeyTestStatus + (provider to "Testing..."))
        }
        viewModelScope.launch {
            val res = multiProviderClient.testApiKey(provider, model, rawKey)
            val msg = res.getOrElse { "ERR: ${it.message?.take(60) ?: "Failed"}" }
            _uiState.update {
                it.copy(
                    lastKeyTestStatus = it.lastKeyTestStatus + (provider to msg),
                    statusBanner = "${provider.displayName} key check: $msg"
                )
            }
        }
    }

    // --- Arena Compare Mode ---

    fun toggleArenaMode(enabled: Boolean) {
        _uiState.update {
            val configured = it.configuredProviders.filterValues { ok -> ok }.keys
            it.copy(
                arenaMode = enabled,
                arenaProviders = if (it.arenaProviders.size >= 2) it.arenaProviders else configured.take(2).toSet().ifEmpty { setOf(AiProvider.GEMINI) }
            )
        }
    }

    fun toggleArenaProvider(provider: AiProvider) {
        _uiState.update { current ->
            val next = if (provider in current.arenaProviders) {
                current.arenaProviders - provider
            } else {
                current.arenaProviders + provider
            }
            current.copy(arenaProviders = next.ifEmpty { setOf(provider) })
        }
    }

    fun sendArenaPrompt(overridePrompt: String? = null) {
        val state = _uiState.value
        val raw = (overridePrompt ?: state.chatInput).trim()
        if (raw.isEmpty() || state.isArenaRunning) return
        val targets = state.arenaProviders.filter { state.configuredProviders[it] == true }.ifEmpty { listOf(AiProvider.GEMINI) }
        val masked = if (state.piiMaskEnabled) PiiMasker.mask(raw).maskedText else raw
        val rag = if (state.useRagContext) SemanticRagEngine.retrieve(masked, state.notes, state.graphNodes) else null
        val sysPrompt = buildSystemPrompt(state.activeAgent, rag?.contextText.orEmpty())

        _uiState.update {
            it.copy(
                chatInput = if (overridePrompt == null) "" else it.chatInput,
                isArenaRunning = true,
                arenaReplies = emptyList(),
                statusBanner = "Comparing ${targets.size} provider(s)..."
            )
        }

        viewModelScope.launch {
            val replies = targets.map { provider ->
                async {
                    val start = System.currentTimeMillis()
                    val modelName = state.selectedModels[provider] ?: provider.defaultModel
                    runCatching {
                        if (provider == AiProvider.GEMINI) {
                            val text = aiService.streamChatTurn(
                                userMessage = masked,
                                historyMessages = emptyList(),
                                activeAgent = state.activeAgent,
                                ragContext = rag?.contextText.orEmpty(),
                                attachedImage = null,
                                preferredModel = modelName,
                                onChunk = {}
                            )
                            val elapsed = System.currentTimeMillis() - start
                            providerKeyStore.recordUsage(provider, elapsed, (masked.length + text.length) / 4L, false)
                            ArenaReply(provider, modelName, text, elapsed, rag?.citations.orEmpty())
                        } else {
                            val key = providerKeyStore.loadApiKey(provider)
                            val res = multiProviderClient.sendChat(provider, modelName, key, sysPrompt, emptyList(), masked).getOrThrow()
                            val elapsed = System.currentTimeMillis() - start
                            providerKeyStore.recordUsage(provider, elapsed, (masked.length + res.text.length) / 4L, false)
                            ArenaReply(provider, res.modelUsed, res.text, elapsed, (rag?.citations.orEmpty() + res.citations).distinct())
                        }
                    }.getOrElse { err ->
                        if (err is CancellationException && err !is TimeoutCancellationException) throw err
                        val elapsed = System.currentTimeMillis() - start
                        providerKeyStore.recordUsage(provider, elapsed, 0L, true)
                        ArenaReply(provider, modelName, "", elapsed, emptyList(), err.message ?: "Request failed")
                    }
                }
            }.awaitAll()

            _uiState.update {
                it.copy(
                    isArenaRunning = false,
                    arenaReplies = replies,
                    providerUsage = providerKeyStore.loadUsageStats(),
                    statusBanner = "Arena comparison finished (${replies.size} replies)."
                )
            }
        }
    }

    // --- Multi-Agent Simultaneous Swarm & Structured Skills ---

    fun launchSwarm(
        goal: String,
        presetName: String,
        tasks: List<SwarmTaskSpec>,
        enableCritic: Boolean
    ) {
        val state = _uiState.value
        if (swarmState.value.isRunning || tasks.isEmpty()) return
        val ragContext = if (state.useRagContext) {
            buildRagContextWithCitations(state, goal).first
        } else ""
        val components = mcpComponentsProvider()
        val allowFallback = state.autoFallbackEnabled

        _uiState.update { it.copy(statusBanner = "Launching ${tasks.size} parallel agent workers...") }
        viewModelScope.launch {
            val result = swarmOrchestrator.runSwarm(
                goal = goal,
                presetName = presetName,
                tasks = tasks,
                enableCriticPass = enableCritic,
                ragContext = ragContext,
                mcpComponents = components,
                applyPiiMask = state.piiMaskEnabled,
                aiExecutor = MultiAgentOrchestrator.AiTaskExecutor { preferred, sysPrompt, userPrompt ->
                    val start = System.currentTimeMillis()
                    var used = preferred
                    val model = state.selectedModels[preferred] ?: preferred.defaultModel
                    val reply = runCatching {
                        val out = runProviderWithOptionalFallback(
                            primary = preferred,
                            primaryModel = model,
                            agent = null,
                            ragContext = "",
                            history = emptyList(),
                            prompt = userPrompt,
                            image = null,
                            allowFallback = allowFallback,
                            extraSystemAppendix = sysPrompt,
                            onUsedProvider = { used = it },
                            streamToUi = false
                        )
                        out.first
                    }.onSuccess { text ->
                        providerKeyStore.recordUsage(used, System.currentTimeMillis() - start, (userPrompt.length + text.length) / 4L, false)
                    }.onFailure { err ->
                        if (err is CancellationException && err !is TimeoutCancellationException) throw err
                        providerKeyStore.recordUsage(used, System.currentTimeMillis() - start, 0L, true)
                    }.getOrThrow()
                    used to reply
                },
                mcpInvoker = mcpToolExecutor?.let { exec ->
                    MultiAgentOrchestrator.ReadOnlyMcpInvoker { comp, tool, argsJson ->
                        exec(comp, tool, argsJson)
                    }
                }
            )
            _uiState.update {
                it.copy(
                    providerUsage = providerKeyStore.loadUsageStats(),
                    statusBanner = "Swarm finished (${result.workers.count { w -> w.status == com.example.model.SwarmWorkerStatus.DONE }}/${result.workers.size} ok in ${result.totalElapsedMs}ms)."
                )
            }
        }
    }

    fun cancelSwarmWorker(taskId: String) {
        swarmOrchestrator.cancelWorker(taskId)
    }

    fun cancelAllSwarm() {
        swarmOrchestrator.cancelAll()
        _uiState.update { it.copy(statusBanner = "Stopped parallel agent swarm.") }
    }

    fun applySkillPreset(skill: AgentSkillPreset) {
        val state = _uiState.value
        val matchedAgent = state.agents.firstOrNull { a ->
            a.active && (a.toolset.any { t -> t in skill.recommendedTools } ||
                a.name.contains(skill.category, ignoreCase = true))
        }
        _uiState.update {
            it.copy(
                selectedAgentId = matchedAgent?.id ?: it.selectedAgentId,
                chatInput = "[Skill: ${skill.name}]\n${skill.suggestedPrompt}",
                statusBanner = "Loaded skill '${skill.name}'."
            )
        }
    }

    // --- Chat Threads & Prompt Library ---

    fun createThread(title: String) {
        val clean = title.trim().take(32).ifBlank { "Ops Thread ${(_uiState.value.threads.size + 1)}" }
        val thread = ChatThread("thread_${UUID.randomUUID().toString().take(8)}", clean, _uiState.value.selectedAgentId)
        val updated = listOf(thread) + _uiState.value.threads
        providerKeyStore.saveThreads(updated)
        _uiState.update { it.copy(threads = updated, activeThreadId = thread.id, statusBanner = "Created thread '$clean'.") }
    }

    fun selectThread(threadId: String) {
        val thread = _uiState.value.threads.firstOrNull { it.id == threadId } ?: return
        _uiState.update { it.copy(activeThreadId = threadId, selectedAgentId = thread.agentId ?: it.selectedAgentId) }
    }

    fun deleteThread(threadId: String) {
        val kept = _uiState.value.threads.filterNot { it.id == threadId }
        if (kept.isEmpty()) return
        providerKeyStore.saveThreads(kept)
        _uiState.update {
            it.copy(
                threads = kept,
                activeThreadId = if (it.activeThreadId == threadId) kept.first().id else it.activeThreadId
            )
        }
    }

    fun addPromptTemplate(label: String, prompt: String) {
        val cleanLabel = label.trim().take(28)
        val cleanPrompt = prompt.trim().take(1500)
        if (cleanLabel.isEmpty() || cleanPrompt.isEmpty()) return
        val updated = (_uiState.value.prompts + PromptTemplate("pmt_${UUID.randomUUID().toString().take(8)}", cleanLabel, cleanPrompt)).take(30)
        providerKeyStore.savePrompts(updated)
        _uiState.update { it.copy(prompts = updated, statusBanner = "Saved prompt '$cleanLabel'.") }
    }

    fun deletePromptTemplate(id: String) {
        val updated = _uiState.value.prompts.filterNot { it.id == id }
        providerKeyStore.savePrompts(updated)
        _uiState.update { it.copy(prompts = updated) }
    }

    fun restoreVaultNotesFromArchive(parsed: ParsedVaultArchive) {
        if (parsed.notes.isEmpty()) {
            _uiState.update { it.copy(statusBanner = "No structured notes found in archive.") }
            return
        }
        viewModelScope.launch {
            var restored = 0
            parsed.notes.take(40).forEach { n ->
                repository.saveNote(null, n.title, n.body, listOf("restored"), n.departmentCode, n.clearance, "restore")
                    .onSuccess { restored++ }
            }
            _uiState.update {
                it.copy(statusBanner = "Restored $restored note(s) from .zlib archive to Vault.")
            }
        }
    }

    fun restoreMarkdownVaultBackup(markdown: String) {
        if (markdown.isBlank()) return
        val sections = Regex("""^##\s+(.+?)\s+\[([A-Z0-9_-]+)/([a-zA-Z]+)]\s*\n(.*?)(?=^##\s+|\z)""", setOf(RegexOption.MULTILINE, RegexOption.DOT_MATCHES_ALL))
            .findAll(markdown)
            .toList()
        if (sections.isEmpty()) return
        viewModelScope.launch {
            val existingTitles = _uiState.value.notes.map { it.title.lowercase() }.toSet()
            var imported = 0
            sections.take(30).forEach { match ->
                val title = match.groupValues[1].trim()
                val dept = match.groupValues[2].trim().ifBlank { "OPS" }
                val clearance = SecurityClearance.fromWire(match.groupValues[3].trim())
                val body = match.groupValues[4].trim()
                if (title.isNotEmpty() && title.lowercase() !in existingTitles && body.isNotEmpty()) {
                    repository.saveNote(null, title, body, listOf("backup-restore"), dept, clearance, "backup")
                        .onSuccess { imported++ }
                }
            }
            if (imported > 0) {
                _uiState.update { it.copy(statusBanner = "Merged $imported restored note(s) into Notes Vault.") }
            }
        }
    }

    fun toggleMcpToolCalling(enabled: Boolean) {
        _uiState.update {
            it.copy(
                mcpToolCallingEnabled = enabled,
                statusBanner = if (enabled) "Autonomous MCP tool loop enabled (read-only auto, mutating gated)." else "Autonomous MCP tool loop paused."
            )
        }
    }

    fun dismissPendingMcpTool(callId: String) {
        _uiState.update { it.copy(pendingMcpToolCalls = it.pendingMcpToolCalls.filterNot { c -> c.id == callId }) }
    }

    fun approvePendingMcpTool(callId: String) {
        val state = _uiState.value
        val call = state.pendingMcpToolCalls.firstOrNull { it.id == callId } ?: return
        val executor = mcpToolExecutor ?: return
        val comp = mcpComponentsProvider().firstOrNull { it.id == call.componentId }
        val tool = comp?.tools?.firstOrNull { it.name == call.toolName }
        _uiState.update { it.copy(pendingMcpToolCalls = it.pendingMcpToolCalls.filterNot { c -> c.id == callId }) }
        if (comp == null || tool == null) {
            _uiState.update { it.copy(statusBanner = "MCP tool '${call.toolName}' is no longer registered.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isAiStreaming = true, streamingReplyText = "Executing approved MCP tool ${comp.name}/${tool.name}...") }
            val result = executor(comp, tool, call.argsJson)
            val obsText = "[Approved MCP Tool: ${comp.name}/${tool.name} (${if (result.success) "OK" else "ERR"})]\n```json\n${result.outputJson.take(1800)}\n```"
            val encodedAgentId = encodeThreadAgentId(state.activeThreadId, state.activeAgent?.id ?: "default")
            val label = "${state.activeAgent?.name ?: "OmniChat Copilot"} · MCP"
            repository.addChatMessage("model", obsText, encodedAgentId, label, 0)
            _uiState.update {
                it.copy(
                    isAiStreaming = false,
                    streamingReplyText = "",
                    statusBanner = "Executed approved MCP tool '${tool.name}' (${result.latencyMs}ms)."
                )
            }
        }
    }

    fun compactActiveThread() {
        val state = _uiState.value
        val threadMsgs = state.visibleThreadMessages
        if (threadMsgs.size < 4 || state.isCompacting) {
            _uiState.update { it.copy(statusBanner = "Need at least 4 messages in this thread to compact.") }
            return
        }
        val toCompact = threadMsgs.dropLast(4)
        val threadId = state.activeThreadId
        _uiState.update { it.copy(isCompacting = true, statusBanner = "Compacting ${toCompact.size} older turn(s)...") }

        viewModelScope.launch {
            val transcript = buildString {
                val prior = state.threadSummaries[threadId].orEmpty()
                if (prior.isNotBlank()) {
                    appendLine("PRIOR SUMMARY:\n$prior\n")
                }
                toCompact.forEach { m ->
                    appendLine("${m.role.uppercase()}: ${m.content.take(500)}")
                }
            }
            val summaryText = runCatching {
                runProviderWithOptionalFallback(
                    primary = state.activeProvider,
                    primaryModel = state.activeModel,
                    agent = null,
                    ragContext = "",
                    history = emptyList(),
                    prompt = "Condense the following conversation transcript into a dense, factual <= 1200 char engineering memory summary preserving decisions, file paths, commands, and open risks:\n\n$transcript",
                    image = null,
                    allowFallback = state.autoFallbackEnabled,
                    extraSystemAppendix = "",
                    onUsedProvider = {}
                ).first
            }.getOrElse { err ->
                if (err is CancellationException && err !is TimeoutCancellationException) throw err
                toCompact.takeLast(6).joinToString(" | ") { "${it.role}: ${it.content.take(110)}" }.take(1200)
            }

            providerKeyStore.saveThreadSummary(threadId, summaryText)
            val idsToDelete = toCompact.map { it.id }.filter { it.isNotBlank() }
            if (idsToDelete.isNotEmpty()) {
                repository.clearChatHistory(idsToDelete)
            }
            _uiState.update {
                it.copy(
                    isCompacting = false,
                    threadSummaries = providerKeyStore.loadThreadSummaries(),
                    statusBanner = "Compacted ${toCompact.size} turns into persistent thread memory."
                )
            }
        }
    }

    fun selectProvider(provider: AiProvider) {
        providerKeyStore.saveActiveProvider(provider)
        val configured = providerKeyStore.configuredMap()
        _uiState.update {
            it.copy(
                activeProvider = provider,
                configuredProviders = configured,
                statusBanner = if (configured[provider] == true) {
                    "Switched AI provider to ${provider.displayName} (${it.selectedModels[provider] ?: provider.defaultModel})."
                } else {
                    "${provider.displayName} needs an API key. Tap Providers to add one on-device."
                }
            )
        }
    }

    fun selectProviderModel(provider: AiProvider, model: String) {
        providerKeyStore.saveSelectedModel(provider, model)
        _uiState.update {
            it.copy(
                selectedModels = it.selectedModels + (provider to model),
                statusBanner = "${provider.displayName} model set to $model."
            )
        }
    }

    fun saveProviderApiKey(provider: AiProvider, apiKey: String) {
        providerKeyStore.saveApiKey(provider, apiKey)
        _uiState.update {
            it.copy(
                configuredProviders = providerKeyStore.configuredMap(),
                statusBanner = "${provider.displayName} key encrypted on-device."
            )
        }
    }

    fun clearProviderApiKey(provider: AiProvider) {
        providerKeyStore.clearApiKey(provider)
        _uiState.update {
            it.copy(
                configuredProviders = providerKeyStore.configuredMap(),
                statusBanner = "Removed ${provider.displayName} key from this device."
            )
        }
    }

    fun loadProviderApiKey(provider: AiProvider): String =
        providerKeyStore.loadApiKey(provider)

    private fun startObservers() {
        observeStream("notes", repository.observeNotes()) { list ->
            val conflicts = SemanticRagEngine.detectPotentialConflicts(list)
            _uiState.update { it.copy(notes = list, vaultConflicts = conflicts, syncError = null) }
        }
        observeStream("agents", repository.observeAgents()) { list ->
            _uiState.update { current ->
                val selected = current.selectedAgentId
                    ?.takeIf { id -> list.any { it.id == id } }
                    ?: list.firstOrNull { it.active }?.id
                current.copy(agents = list, selectedAgentId = selected, syncError = null)
            }
        }
        observeStream("graphNodes", repository.observeGraphNodes()) { list ->
            _uiState.update { current ->
                val keepSelected = current.selectedNodeId?.takeIf { id -> list.any { it.id == id } }
                current.copy(graphNodes = list, selectedNodeId = keepSelected)
            }
        }
        observeStream("graphEdges", repository.observeGraphEdges()) { list ->
            _uiState.update { it.copy(graphEdges = list) }
        }
        observeStream("chatMessages", repository.observeChatMessages()) { list ->
            _uiState.update { it.copy(chatMessages = list) }
        }
        observeStream("extractions", repository.observeExtractions()) { list ->
            _uiState.update { it.copy(extractions = list) }
        }
        viewModelScope.launch {
            repository.observeProfile()
                .catch { error ->
                    handleStreamError("profile", error)
                }
                .collect { profile ->
                    _uiState.update { current ->
                        current.copy(
                            abacProfile = profile,
                            piiMaskEnabled = profile?.piiMaskEnabled ?: current.piiMaskEnabled
                        )
                    }
                }
        }
    }

    private fun <T> observeStream(
        label: String,
        flow: kotlinx.coroutines.flow.Flow<T>,
        onValue: (T) -> Unit
    ) {
        viewModelScope.launch {
            flow.catch { error -> handleStreamError(label, error) }
                .collect { value -> onValue(value) }
        }
    }

    private fun handleStreamError(label: String, error: Throwable) {
        val fsError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (fsError == null && error is CancellationException) throw error
        val root = fsError ?: error
        Log.e(OMNI_VM_TAG, "Stream failure ($label)", root)
        _uiState.update { it.copy(syncError = root.localizedMessage ?: "Failed to sync $label.") }
    }

    fun selectSubTab(tab: VaultSubTab) {
        _uiState.update { it.copy(activeSubTab = tab) }
    }

    fun dismissBanner() {
        _uiState.update { it.copy(statusBanner = null, syncError = null) }
    }

    fun toggleRagContext(enabled: Boolean) {
        _uiState.update { it.copy(useRagContext = enabled) }
    }

    fun togglePiiMask(enabled: Boolean) {
        _uiState.update { it.copy(piiMaskEnabled = enabled) }
        val profile = _uiState.value.abacProfile
        viewModelScope.launch {
            repository.saveAbacProfile(
                displayName = profile?.displayName ?: displayNameFallback,
                departmentCode = profile?.departmentCode ?: "OPS",
                clearance = SecurityClearance.fromWire(profile?.securityClearance),
                piiMaskEnabled = enabled,
                exists = profile != null
            ).onFailure { err ->
                _uiState.update { it.copy(statusBanner = "Could not sync privacy preference: ${err.message}") }
            }
        }
    }

    fun saveAbacProfile(departmentCode: String, clearance: SecurityClearance, piiMaskEnabled: Boolean? = null) {
        val profile = _uiState.value.abacProfile
        val effectiveMask = piiMaskEnabled ?: _uiState.value.piiMaskEnabled
        _uiState.update { it.copy(piiMaskEnabled = effectiveMask) }
        viewModelScope.launch {
            repository.saveAbacProfile(
                displayName = profile?.displayName ?: displayNameFallback,
                departmentCode = departmentCode,
                clearance = clearance,
                piiMaskEnabled = effectiveMask,
                exists = profile != null
            ).onSuccess {
                _uiState.update {
                    it.copy(
                        statusBanner = "ABAC policy updated ($departmentCode · ${clearance.label} · PII ${if (effectiveMask) "ON" else "OFF"})."
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(statusBanner = "ABAC update failed: ${err.message}") }
            }
        }
    }

    // --- Unified Chat ---

    fun updateChatInput(value: String) {
        _uiState.update { it.copy(chatInput = value) }
    }

    fun selectAgent(agentId: String?) {
        _uiState.update { it.copy(selectedAgentId = agentId) }
    }

    fun attachImage(bitmap: Bitmap?, label: String?) {
        _uiState.update { it.copy(attachedImage = bitmap, attachedImageLabel = label) }
    }

    fun clearAttachedImage() {
        _uiState.update { it.copy(attachedImage = null, attachedImageLabel = null) }
    }

    fun sendChatMessage(overridePrompt: String? = null) {
        val state = _uiState.value
        val raw = (overridePrompt ?: state.chatInput).trim()
        if (raw.isEmpty() || state.isAiStreaming) return

        val provider = state.activeProvider
        val modelName = state.activeModel
        if (provider.requiresApiKey && providerKeyStore.loadApiKey(provider).isBlank()) {
            _uiState.update {
                it.copy(statusBanner = "${provider.displayName} API key is missing. Open Providers to configure it.")
            }
            return
        }

        val masked = if (state.piiMaskEnabled) PiiMasker.mask(raw) else null
        val promptToSend = masked?.maskedText ?: raw
        val redactedCount = masked?.redactionCount ?: 0
        val agent = state.activeAgent
        val rawAgentId = agent?.id ?: "default"
        val encodedAgentId = encodeThreadAgentId(state.activeThreadId, rawAgentId)
        val agentDisplay = agent?.name ?: "OmniChat Copilot"
        val providerLabel = "$agentDisplay · ${provider.displayName}"
        val imageToSend = state.attachedImage
        val (ragContext, ragCitations) = if (state.useRagContext) {
            buildRagContextWithCitations(state, promptToSend)
        } else {
            "" to emptyList()
        }
        val threadHistory = state.visibleThreadMessages
        val mcpCatalogAppendix = buildSystemAppendix(state)

        val userNote = if (imageToSend != null) "[Image attached] $promptToSend" else promptToSend

        _streamingReplyFlow.value = ""
        _uiState.update {
            it.copy(
                chatInput = if (overridePrompt == null) "" else it.chatInput,
                attachedImage = null,
                attachedImageLabel = null,
                isAiStreaming = true,
                streamingReplyText = "",
                statusBanner = if (redactedCount > 0) "Masked $redactedCount PII item(s) before sending." else null
            )
        }

        viewModelScope.launch {
            repository.addChatMessage("user", userNote, encodedAgentId, agentDisplay, redactedCount)
                .onFailure { err ->
                    _uiState.update { it.copy(statusBanner = "Failed to save message: ${err.message}") }
                }

            val startedMs = System.currentTimeMillis()
            var usedProvider = provider
            try {
                var currentPrompt = promptToSend
                var currentImage: Bitmap? = imageToSend
                var hop = 0
                val maxHops = if (state.mcpToolCallingEnabled && mcpToolExecutor != null) 3 else 0
                val accumulatedToolNotes = mutableListOf<String>()
                val seenToolCalls = mutableSetOf<String>()
                var webCitationsAccum = emptyList<String>()
                var finalReplyText = ""

                while (true) {
                    val (hopReply, hopCitations) = runProviderWithOptionalFallback(
                        primary = provider,
                        primaryModel = modelName,
                        agent = agent,
                        ragContext = ragContext,
                        history = threadHistory,
                        prompt = currentPrompt,
                        image = currentImage,
                        allowFallback = state.autoFallbackEnabled,
                        extraSystemAppendix = mcpCatalogAppendix,
                        onUsedProvider = { usedProvider = it }
                    )
                    webCitationsAccum = (webCitationsAccum + hopCitations).distinct()
                    val directives = if (state.mcpToolCallingEnabled) parseMcpDirectives(hopReply) else emptyList()

                    if (directives.isEmpty() || hop >= maxHops || mcpToolExecutor == null) {
                        finalReplyText = cleanMcpDirectives(hopReply)
                        break
                    }

                    val enabledComponents = mcpComponentsProvider().filter { it.enabled && it.endpointUrl.isNotBlank() }
                    val executor = mcpToolExecutor
                    val newPendingMutating = mutableListOf<PendingMcpToolCall>()
                    val readTasks = mutableListOf<Triple<McpComponent, McpToolDescriptor, String>>()

                    directives.forEach { d ->
                        val comp = enabledComponents.firstOrNull {
                            it.id.equals(d.componentId, ignoreCase = true) ||
                                it.name.equals(d.componentId, ignoreCase = true)
                        } ?: enabledComponents.firstOrNull { c -> c.tools.any { it.name == d.toolName } }
                        val tool = comp?.tools?.firstOrNull { it.name == d.toolName }

                        if (comp != null && tool != null && executor != null) {
                            val sig = "${comp.id}/${tool.name}:${d.argsJson.trim()}"
                            if (tool.isReadOnly) {
                                if (seenToolCalls.add(sig)) {
                                    readTasks.add(Triple(comp, tool, d.argsJson))
                                }
                            } else {
                                newPendingMutating.add(
                                    PendingMcpToolCall(
                                        id = "mcpcall_${UUID.randomUUID().toString().take(8)}",
                                        componentId = comp.id,
                                        componentName = comp.name,
                                        toolName = tool.name,
                                        argsJson = d.argsJson,
                                        isReadOnly = false,
                                        requestedAtPrompt = promptToSend.take(120)
                                    )
                                )
                            }
                        }
                    }

                    if (newPendingMutating.isNotEmpty()) {
                        _uiState.update {
                            it.copy(pendingMcpToolCalls = (it.pendingMcpToolCalls + newPendingMutating).take(8))
                        }
                    }

                    if (readTasks.isEmpty()) {
                        finalReplyText = cleanMcpDirectives(hopReply)
                        break
                    }

                    _streamingReplyFlow.value = "Running ${readTasks.size} read-only MCP tool(s)..."
                    val readResults = coroutineScope {
                        readTasks.map { (comp, tool, argsJson) ->
                            async {
                                val res = executor!!.invoke(comp, tool, argsJson)
                                Triple(comp, tool, res)
                            }
                        }.awaitAll()
                    }
                    val readOutputs = mutableListOf<String>()
                    readResults.forEach { (comp, tool, res) ->
                        accumulatedToolNotes.add("• ${comp.name}/${tool.name} (${if (res.success) "OK" else "ERR"}, ${res.latencyMs}ms)")
                        readOutputs.add("Tool `${comp.name}/${tool.name}` (${if (res.success) "OK" else "ERR"}):\n${res.outputJson.take(1800)}")
                    }

                    hop++
                    currentImage = null
                    currentPrompt = buildString {
                        appendLine("User request: $promptToSend")
                        appendLine("\nLive MCP Tool Observations (hop $hop):")
                        readOutputs.forEach { appendLine(it) }
                        appendLine("\nUse these live tool results to answer accurately. Do NOT repeat identical [[MCP_CALL:...]] invocations.")
                    }
                }

                if (accumulatedToolNotes.isNotEmpty() && finalReplyText.isNotBlank()) {
                    finalReplyText = "$finalReplyText\n\n---\nMCP Tools Used:\n${accumulatedToolNotes.joinToString("\n")}"
                }

                val elapsed = System.currentTimeMillis() - startedMs
                val estTokens = (promptToSend.length + finalReplyText.length) / 4L
                providerKeyStore.recordUsage(usedProvider, elapsed, estTokens, finalReplyText.isBlank())

                _streamingReplyFlow.value = ""
                if (finalReplyText.isNotBlank()) {
                    val allCitations = (ragCitations + webCitationsAccum).distinct().take(12)
                    val citationKey = finalReplyText.trim().take(48)
                    val effectiveLabel = if (usedProvider != provider) {
                        "$agentDisplay · ${usedProvider.displayName} (fallback)"
                    } else providerLabel
                    repository.addChatMessage("model", finalReplyText, encodedAgentId, effectiveLabel, 0)
                        .onFailure { err ->
                            _uiState.update { it.copy(statusBanner = "Reply received, save failed: ${err.message}") }
                        }
                    _uiState.update { current ->
                        current.copy(
                            isAiStreaming = false,
                            streamingReplyText = "",
                            providerUsage = providerKeyStore.loadUsageStats(),
                            citationsByMessageKey = if (allCitations.isNotEmpty()) {
                                current.citationsByMessageKey + (citationKey to allCitations)
                            } else current.citationsByMessageKey,
                            statusBanner = if (usedProvider != provider) {
                                "${provider.displayName} failed; auto-switched to ${usedProvider.displayName}."
                            } else current.statusBanner
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            isAiStreaming = false,
                            streamingReplyText = "",
                            providerUsage = providerKeyStore.loadUsageStats(),
                            statusBanner = "${usedProvider.displayName} returned an empty response."
                        )
                    }
                }
            } catch (e: TimeoutCancellationException) {
                _streamingReplyFlow.value = ""
                providerKeyStore.recordUsage(usedProvider, System.currentTimeMillis() - startedMs, 0L, true)
                Log.e(OMNI_VM_TAG, "Chat timed out after fallback", e)
                _uiState.update {
                    it.copy(
                        isAiStreaming = false,
                        streamingReplyText = "",
                        providerUsage = providerKeyStore.loadUsageStats(),
                        statusBanner = "${usedProvider.displayName} request timed out. Please retry."
                    )
                }
            } catch (e: CancellationException) {
                _streamingReplyFlow.value = ""
                throw e
            } catch (e: Exception) {
                _streamingReplyFlow.value = ""
                providerKeyStore.recordUsage(usedProvider, System.currentTimeMillis() - startedMs, 0L, true)
                Log.e(OMNI_VM_TAG, "Chat request failed (${usedProvider.displayName})", e)
                _uiState.update {
                    it.copy(
                        isAiStreaming = false,
                        streamingReplyText = "",
                        providerUsage = providerKeyStore.loadUsageStats(),
                        statusBanner = "${usedProvider.displayName} error: ${e.localizedMessage ?: "Request failed."}"
                    )
                }
            }
        }
    }

    private suspend fun runProviderWithOptionalFallback(
        primary: AiProvider,
        primaryModel: String,
        agent: AgentPersona?,
        ragContext: String,
        history: List<ChatMessage>,
        prompt: String,
        image: Bitmap?,
        allowFallback: Boolean,
        extraSystemAppendix: String = "",
        onUsedProvider: (AiProvider) -> Unit,
        streamToUi: Boolean = true
    ): Pair<String, List<String>> {
        val candidates = if (allowFallback) {
            listOf(primary) + AiProvider.entries.filter {
                it != primary && (!it.requiresApiKey || providerKeyStore.loadApiKey(it).length >= 12)
            }
        } else listOf(primary)

        var lastError: Throwable? = null
        for (candidate in candidates) {
            onUsedProvider(candidate)
            val model = if (candidate == primary) primaryModel else providerKeyStore.loadSelectedModel(candidate)
            var lastEmitMs = 0L
            val throttledChunkEmit: (String) -> Unit = { accumulated ->
                if (streamToUi) {
                    val now = System.currentTimeMillis()
                    if (now - lastEmitMs >= 55L) {
                        lastEmitMs = now
                        _streamingReplyFlow.value = accumulated
                    }
                }
            }
            try {
                if (candidate == AiProvider.GEMINI) {
                    val text = aiService.streamChatTurn(
                        userMessage = prompt,
                        historyMessages = history,
                        activeAgent = agent,
                        ragContext = ragContext,
                        attachedImage = image,
                        preferredModel = model,
                        extraSystemAppendix = extraSystemAppendix,
                        onChunk = throttledChunkEmit
                    )
                    if (streamToUi) _streamingReplyFlow.value = text
                    return text to emptyList()
                } else {
                    val baseSystem = buildSystemPrompt(agent, ragContext, extraSystemAppendix)
                    val apiKey = providerKeyStore.loadApiKey(candidate)
                    val res = multiProviderClient.streamChat(
                        provider = candidate,
                        model = model,
                        apiKey = apiKey,
                        systemPrompt = baseSystem,
                        history = history,
                        userMessage = prompt,
                        attachedImage = image,
                        onChunk = throttledChunkEmit
                    ).getOrThrow()
                    if (streamToUi) _streamingReplyFlow.value = res.text
                    return res.text to res.citations
                }
            } catch (ce: CancellationException) {
                if (ce is TimeoutCancellationException) {
                    lastError = ce
                    continue
                }
                throw ce
            } catch (t: Throwable) {
                lastError = t
            }
        }
        throw lastError ?: IllegalStateException("No AI provider responded.")
    }

    private fun buildSystemPrompt(
        activeAgent: AgentPersona?,
        ragContext: String,
        extraAppendix: String = ""
    ): String {
        val basePersona = activeAgent?.let {
            "You are ${it.name} (${it.role}). Department: ${it.departmentCode}. Clearance: ${it.securityClearance}. " +
                "Toolset focus: ${it.toolset.joinToString(", ").ifBlank { "general" }}.\n${it.systemPrompt}"
        } ?: "You are OmniChat Copilot inside Android Automation - AI Studio, a stark high-contrast governance & orchestration command center. Give crisp, actionable answers."

        return buildString {
            append(basePersona)
            if (ragContext.isNotBlank()) {
                append("\n\nRelevant Notes Vault & Knowledge Graph context (ground your answer in these when applicable):\n")
                append(ragContext)
            }
            if (extraAppendix.isNotBlank()) {
                append("\n\n")
                append(extraAppendix)
            }
        }
    }

    private fun buildSystemAppendix(state: OmniChatUiState): String = buildString {
        val summary = state.threadSummaries[state.activeThreadId].orEmpty()
        if (summary.isNotBlank()) {
            appendLine("Compacted Thread Memory:")
            appendLine(summary)
        }
        if (state.mcpToolCallingEnabled) {
            val enabledComps = mcpComponentsProvider().filter { it.enabled && it.endpointUrl.isNotBlank() && it.tools.isNotEmpty() }
            if (enabledComps.isNotEmpty()) {
                appendLine("\nAvailable Live MCP Tools (to call one, output on its own line `[[MCP_CALL: componentId/toolName | {\"key\":\"val\"}]]`):")
                enabledComps.take(6).forEach { comp ->
                    comp.tools.take(12).forEach { t ->
                        val access = if (t.isReadOnly) "READ-ONLY auto" else "REQUIRES-APPROVAL"
                        appendLine("- ${comp.id}/${t.name} [$access]: ${t.description.take(100)}")
                    }
                }
            }
        }
    }.trim()

    private data class ParsedMcpDirective(val componentId: String, val toolName: String, val argsJson: String)

    private fun parseMcpDirectives(text: String): List<ParsedMcpDirective> =
        MCP_CALL_REGEX.findAll(text).map { m ->
            ParsedMcpDirective(
                componentId = m.groupValues[1].trim(),
                toolName = m.groupValues[2].trim(),
                argsJson = m.groupValues[3].trim().ifBlank { "{}" }
            )
        }.take(4).toList()

    private fun cleanMcpDirectives(text: String): String =
        text.replace(MCP_CALL_REGEX, "").trim()

    private fun encodeThreadAgentId(threadId: String, rawAgentId: String): String =
        if (threadId == "thread_main" || threadId.isBlank()) rawAgentId.take(128)
        else "${threadId}::${rawAgentId}".take(128)

    fun clearChatHistory() {
        val ids = _uiState.value.visibleThreadMessages.map { it.id }.filter { it.isNotBlank() }
        if (ids.isEmpty()) return
        viewModelScope.launch {
            repository.clearChatHistory(ids)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            citationsByMessageKey = emptyMap(),
                            statusBanner = "Cleared active thread history."
                        )
                    }
                }
                .onFailure { err -> _uiState.update { it.copy(statusBanner = "Clear failed: ${err.message}") } }
        }
    }

    private fun buildRagContextWithCitations(
        state: OmniChatUiState,
        query: String
    ): Pair<String, List<String>> {
        val result = SemanticRagEngine.retrieve(query, state.notes, state.graphNodes)
        val existingTitlesLower = result.citations.map { it.lowercase() }.toSet()
        val vectorHits = runCatching {
            encryptedVectorSearch?.invoke(query).orEmpty()
        }.getOrDefault(emptyList())
            .filter { hit ->
                hit.score >= 0.12 &&
                    existingTitlesLower.none { existing -> existing.contains(hit.title.lowercase()) }
            }
            .take(3)
        if (vectorHits.isEmpty()) {
            return result.contextText to result.citations
        }
        val vecContext = vectorHits.joinToString("\n") { hit ->
            "[VEC:${hit.sourceType}] ${hit.title}: ${hit.preview}"
        }
        val combinedContext = if (result.contextText.isBlank()) {
            vecContext
        } else {
            "${result.contextText}\n$vecContext"
        }
        val vecCitations = vectorHits.map { hit -> "[VEC:${hit.sourceType}] ${hit.title}" }
        return combinedContext to (result.citations + vecCitations)
    }

    companion object {
        private val MCP_CALL_REGEX = Regex("""\[\[MCP_CALL:\s*([^/\s|]+)/([^\s|]+)\s*\|\s*(\{.*?\})\s*]]""", RegexOption.DOT_MATCHES_ALL)
    }

    // --- Notes Vault ---

    fun saveNote(
        existingId: String?,
        title: String,
        body: String,
        tagsRaw: String,
        departmentCode: String,
        clearance: SecurityClearance,
        source: String = "manual"
    ) {
        val tags = tagsRaw.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        viewModelScope.launch {
            repository.saveNote(existingId, title, body, tags, departmentCode, clearance, source)
                .onSuccess {
                    _uiState.update { it.copy(statusBanner = if (existingId == null) "Note saved to Vault." else "Note updated.") }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(statusBanner = "Save failed: ${err.message}") }
                }
        }
    }

    fun deleteNote(noteId: String) {
        viewModelScope.launch {
            repository.deleteNote(noteId)
                .onSuccess { _uiState.update { it.copy(statusBanner = "Note removed from Vault.") } }
                .onFailure { err -> _uiState.update { it.copy(statusBanner = "Delete failed: ${err.message}") } }
        }
    }

    fun loadTextIntoExtractor(title: String, content: String) {
        _uiState.update {
            it.copy(
                activeSubTab = VaultSubTab.EXTRACT,
                extractionTitle = title.take(160),
                extractionSourceText = content.take(24_000),
                statusBanner = "Loaded '$title' into Batch Extraction Pipeline."
            )
        }
    }

    // --- Agent Studio ---

    fun saveAgent(
        existingId: String?,
        name: String,
        role: String,
        systemPrompt: String,
        departmentCode: String,
        clearance: SecurityClearance,
        toolsetRaw: String
    ) {
        val tools = toolsetRaw.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        viewModelScope.launch {
            repository.saveAgent(existingId, name, role, systemPrompt, departmentCode, clearance, tools, true)
                .onSuccess { id ->
                    _uiState.update {
                        it.copy(
                            selectedAgentId = id,
                            statusBanner = "Agent '$name' saved to Agent Studio."
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(statusBanner = "Agent save failed: ${err.message}") }
                }
        }
    }

    fun toggleAgentActive(agent: AgentPersona) {
        viewModelScope.launch {
            repository.toggleAgentActive(agent.id, !agent.active)
                .onFailure { err -> _uiState.update { it.copy(statusBanner = "Toggle failed: ${err.message}") } }
        }
    }

    fun deleteAgent(agentId: String) {
        viewModelScope.launch {
            repository.deleteAgent(agentId)
                .onSuccess { _uiState.update { it.copy(statusBanner = "Agent deleted.") } }
                .onFailure { err -> _uiState.update { it.copy(statusBanner = "Delete failed: ${err.message}") } }
        }
    }

    fun seedStarterAgents() {
        val starters = listOf(
            Triple(
                "Governance Analyst",
                "Security & Approval Review",
                "Evaluate terminal commands, patch diffs, and audit logs for safety. Highlight risk flags before execution."
            ) to listOf("audit", "diff", "pii-mask"),
            Triple(
                "Incident Triage",
                "Diagnostics & Root Cause",
                "Diagnose Android/Termux/Tailscale errors concisely. Propose numbered remediation steps grounded in Vault notes."
            ) to listOf("logs", "diagnostics", "extract"),
            Triple(
                "Architect Synthesizer",
                "Knowledge Graph & Runbooks",
                "Distill technical specs into structured entities, relationships, and crisp operational runbook summaries."
            ) to listOf("graph", "vault", "compress"),
            Triple(
                "AppSec SAST Reviewer",
                "SAST, Secrets & Supply-Chain CVE Triage",
                "Triage Semgrep SARIF, Gitleaks findings, and OSV CVEs by exploitability. Propose minimal exact-match patches without auto-approving writes."
            ) to listOf("semgrep", "gitleaks", "osv", "diff"),
            Triple(
                "Blue Team SOC Analyst",
                "Host Telemetry, SIEM & IOC Enrichment",
                "Correlate OSQuery sockets, Wazuh alerts, Sigma rules, and Tailscale ACLs. Use read-only tools first and require human confirmation for containment."
            ) to listOf("osquery", "wazuh", "sigma", "threat-intel")
        )
        viewModelScope.launch {
            var created = 0
            starters.forEach { (meta, tools) ->
                val (name, role, prompt) = meta
                if (_uiState.value.agents.none { it.name.equals(name, ignoreCase = true) }) {
                    repository.saveAgent(null, name, role, prompt, "OPS", SecurityClearance.STANDARD, tools, true)
                        .onSuccess { created++ }
                }
            }
            _uiState.update {
                it.copy(
                    statusBanner = if (created > 0) "Added $created starter agent persona(s)."
                    else "Starter agents already exist."
                )
            }
        }
    }

    // --- Batch Extraction Pipeline ---

    fun updateExtractionTitle(value: String) {
        _uiState.update { it.copy(extractionTitle = value) }
    }

    fun updateExtractionSourceText(value: String) {
        _uiState.update { it.copy(extractionSourceText = value) }
    }

    fun toggleSaveExtractionAsNote(enabled: Boolean) {
        _uiState.update { it.copy(saveExtractionAsNote = enabled) }
    }

    fun deleteExtraction(extractionId: String) {
        viewModelScope.launch {
            repository.deleteExtraction(extractionId)
                .onSuccess { _uiState.update { it.copy(statusBanner = "Extraction record removed.") } }
                .onFailure { err -> _uiState.update { it.copy(statusBanner = "Delete failed: ${err.message}") } }
        }
    }

    fun runBatchExtraction() {
        val state = _uiState.value
        val source = state.extractionSourceText.trim()
        val title = state.extractionTitle.trim().ifBlank { "Operational Extraction" }
        if (source.isEmpty() || state.isExtracting) return

        val masked = if (state.piiMaskEnabled) PiiMasker.mask(source) else null
        val preparedText = masked?.maskedText ?: source
        val piiCount = masked?.redactionCount ?: 0
        val compression = CompressionEngine.compressText(preparedText)
        val dept = state.abacProfile?.departmentCode ?: "OPS"

        _uiState.update {
            it.copy(
                isExtracting = true,
                statusBanner = "Running structured extraction (${compression.summaryLabel()})..."
            )
        }

        viewModelScope.launch {
            try {
                val result = aiService.runBatchExtraction(title, preparedText)
                repository.commitExtractionBundle(
                    sourceTitle = title,
                    extraction = result,
                    departmentCode = dept,
                    originalBytes = compression.originalSize,
                    compressedBytes = compression.compressedSize,
                    piiRedactedCount = piiCount,
                    saveSummaryNote = state.saveExtractionAsNote,
                    existingNodes = state.graphNodes
                ).onSuccess {
                    _uiState.update {
                        it.copy(
                            isExtracting = false,
                            lastExtraction = result,
                            lastExtractionCompressionSummary = compression.summaryLabel(),
                            lastExtractionPiiCount = piiCount,
                            statusBanner = "Synced ${result.entities.size} entities (deduplicated) & ${result.relations.size} edges · ${compression.summaryLabel()}"
                        )
                    }
                }.onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isExtracting = false,
                            lastExtraction = result,
                            lastExtractionCompressionSummary = compression.summaryLabel(),
                            lastExtractionPiiCount = piiCount,
                            statusBanner = "Extracted, but Firestore sync failed: ${err.message}"
                        )
                    }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(OMNI_VM_TAG, "Batch extraction timed out", e)
                _uiState.update {
                    it.copy(isExtracting = false, statusBanner = "Extraction timed out. Try a shorter snippet.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(OMNI_VM_TAG, "Batch extraction failed", e)
                _uiState.update {
                    it.copy(
                        isExtracting = false,
                        statusBanner = "Extraction error: ${e.localizedMessage ?: "Failed to parse output."}"
                    )
                }
            }
        }
    }

    // --- Knowledge Graph v2 ---

    fun selectGraphNode(nodeId: String?) {
        _uiState.update { it.copy(selectedNodeId = nodeId) }
    }

    fun updateGraphSearch(query: String) {
        _uiState.update { it.copy(graphSearchQuery = query) }
    }

    fun updateGraphTypeFilter(type: String) {
        _uiState.update { it.copy(graphTypeFilter = type) }
    }

    fun saveManualGraphNode(
        existingId: String?,
        label: String,
        entityType: String,
        description: String,
        departmentCode: String
    ) {
        viewModelScope.launch {
            repository.saveManualGraphNode(existingId, label, entityType, description, departmentCode)
                .onSuccess { id ->
                    _uiState.update {
                        it.copy(
                            selectedNodeId = id,
                            statusBanner = if (existingId == null) "Added graph node '$label'." else "Updated node '$label'."
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(statusBanner = "Node save failed: ${err.message}") }
                }
        }
    }

    fun saveManualGraphEdge(fromNodeId: String, toNodeId: String, relationLabel: String) {
        viewModelScope.launch {
            repository.saveManualGraphEdge(fromNodeId, toNodeId, relationLabel)
                .onSuccess {
                    _uiState.update { it.copy(statusBanner = "Linked edge '$relationLabel'.") }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(statusBanner = "Edge link failed: ${err.message}") }
                }
        }
    }

    fun deleteGraphNode(nodeId: String) {
        val edgeIds = _uiState.value.graphEdges
            .filter { it.fromNodeId == nodeId || it.toNodeId == nodeId }
            .map { it.id }
        viewModelScope.launch {
            repository.deleteGraphNode(nodeId, edgeIds)
                .onSuccess {
                    _uiState.update {
                        it.copy(selectedNodeId = null, statusBanner = "Removed node and ${edgeIds.size} linked edge(s).")
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(statusBanner = "Graph delete failed: ${err.message}") }
                }
        }
    }

    fun buildExportableVaultJson(): String {
        val s = _uiState.value
        val sb = StringBuilder()
        sb.appendLine("# OmniChat Hub Export")
        sb.appendLine("Notes: ${s.notes.size} | Agents: ${s.agents.size} | Nodes: ${s.graphNodes.size} | Edges: ${s.graphEdges.size}")
        s.notes.forEach { n ->
            sb.appendLine("\n## ${n.title} [${n.departmentCode}/${n.securityClearance}]")
            sb.appendLine(n.body)
        }
        return sb.toString()
    }
}
