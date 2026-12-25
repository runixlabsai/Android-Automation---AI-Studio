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
import com.example.domain.PiiMasker
import com.example.model.AgentPersona
import com.example.model.AiProvider
import com.example.model.BatchExtractionResult
import com.example.model.ChatMessage
import com.example.model.ExtractionRecord
import com.example.model.GraphEdge
import com.example.model.GraphNode
import com.example.model.SecurityClearance
import com.example.model.UserAbacProfile
import com.example.model.VaultNote
import com.example.model.VaultSubTab
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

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
    val graphTypeFilter: String = "ALL"
) {
    val activeAgent: AgentPersona?
        get() = agents.firstOrNull { it.id == selectedAgentId && it.active }
            ?: agents.firstOrNull { it.active }

    val activeModel: String
        get() = selectedModels[activeProvider] ?: activeProvider.defaultModel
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
    private val multiProviderClient: MultiProviderAiClient = MultiProviderAiClient()
) : ViewModel() {

    private val _uiState = MutableStateFlow(loadInitialState())
    val uiState: StateFlow<OmniChatUiState> = _uiState.asStateFlow()

    init {
        if (userId.isNotBlank()) {
            startObservers()
        }
    }

    private fun loadInitialState(): OmniChatUiState = OmniChatUiState(
        activeProvider = providerKeyStore.loadActiveProvider(),
        selectedModels = AiProvider.entries.associateWith { providerKeyStore.loadSelectedModel(it) },
        configuredProviders = providerKeyStore.configuredMap()
    )

    fun refreshProviderConfig() {
        _uiState.update {
            it.copy(
                activeProvider = providerKeyStore.loadActiveProvider(),
                selectedModels = AiProvider.entries.associateWith { p -> providerKeyStore.loadSelectedModel(p) },
                configuredProviders = providerKeyStore.configuredMap()
            )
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
            _uiState.update { it.copy(notes = list, syncError = null) }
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
        val agentId = agent?.id ?: "default"
        val agentDisplay = agent?.name ?: "OmniChat Copilot"
        val providerLabel = "$agentDisplay · ${provider.displayName}"
        val imageToSend = state.attachedImage
        val (ragContext, ragCitations) = if (state.useRagContext) {
            buildRagContextWithCitations(state, promptToSend)
        } else {
            "" to emptyList()
        }

        val userNote = if (imageToSend != null) "[Image attached] $promptToSend" else promptToSend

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
            repository.addChatMessage("user", userNote, agentId, agentDisplay, redactedCount)
                .onFailure { err ->
                    _uiState.update { it.copy(statusBanner = "Failed to save message: ${err.message}") }
                }

            try {
                val replyText: String
                val webCitations: List<String>

                if (provider == AiProvider.GEMINI) {
                    replyText = aiService.streamChatTurn(
                        userMessage = promptToSend,
                        historyMessages = state.chatMessages,
                        activeAgent = agent,
                        ragContext = ragContext,
                        attachedImage = imageToSend,
                        preferredModel = modelName,
                        onChunk = { accumulated ->
                            _uiState.update { it.copy(streamingReplyText = accumulated) }
                        }
                    )
                    webCitations = emptyList()
                } else {
                    val baseSystem = buildSystemPrompt(agent, ragContext)
                    val apiKey = providerKeyStore.loadApiKey(provider)
                    val res = multiProviderClient.sendChat(
                        provider = provider,
                        model = modelName,
                        apiKey = apiKey,
                        systemPrompt = baseSystem,
                        history = state.chatMessages,
                        userMessage = promptToSend,
                        attachedImage = imageToSend
                    ).getOrThrow()
                    replyText = res.text
                    webCitations = res.citations
                }

                if (replyText.isNotBlank()) {
                    val allCitations = (ragCitations + webCitations).distinct().take(12)
                    val citationKey = replyText.trim().take(48)
                    repository.addChatMessage("model", replyText, agentId, providerLabel, 0)
                        .onFailure { err ->
                            _uiState.update { it.copy(statusBanner = "Reply received, save failed: ${err.message}") }
                        }
                    _uiState.update { current ->
                        current.copy(
                            isAiStreaming = false,
                            streamingReplyText = "",
                            citationsByMessageKey = if (allCitations.isNotEmpty()) {
                                current.citationsByMessageKey + (citationKey to allCitations)
                            } else current.citationsByMessageKey
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            isAiStreaming = false,
                            streamingReplyText = "",
                            statusBanner = "${provider.displayName} returned an empty response."
                        )
                    }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(OMNI_VM_TAG, "Chat timed out after fallback", e)
                _uiState.update {
                    it.copy(
                        isAiStreaming = false,
                        streamingReplyText = "",
                        statusBanner = "${provider.displayName} request timed out. Please retry."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(OMNI_VM_TAG, "Chat request failed (${provider.displayName})", e)
                _uiState.update {
                    it.copy(
                        isAiStreaming = false,
                        streamingReplyText = "",
                        statusBanner = "${provider.displayName} error: ${e.localizedMessage ?: "Request failed."}"
                    )
                }
            }
        }
    }

    private fun buildSystemPrompt(activeAgent: AgentPersona?, ragContext: String): String {
        val basePersona = activeAgent?.let {
            "You are ${it.name} (${it.role}). Department: ${it.departmentCode}. Clearance: ${it.securityClearance}. " +
                "Toolset focus: ${it.toolset.joinToString(", ").ifBlank { "general" }}.\n${it.systemPrompt}"
        } ?: "You are OmniChat Copilot inside Android Automation - AI Studio, a stark high-contrast governance & orchestration command center. Give crisp, actionable answers."

        return if (ragContext.isNotBlank()) {
            "$basePersona\n\nRelevant Notes Vault & Knowledge Graph context (ground your answer in these when applicable):\n$ragContext"
        } else {
            basePersona
        }
    }

    fun clearChatHistory() {
        val ids = _uiState.value.chatMessages.map { it.id }.filter { it.isNotBlank() }
        if (ids.isEmpty()) return
        viewModelScope.launch {
            repository.clearChatHistory(ids)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            citationsByMessageKey = emptyMap(),
                            statusBanner = "Chat history cleared."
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
        val terms = query.lowercase().split(Regex("\\W+")).filter { it.length >= 3 }.toSet()
        val matchedNotes = state.notes.sortedByDescending { note ->
            val hay = "${note.title} ${note.body} ${note.tags.joinToString(" ")}".lowercase()
            terms.count { it in hay }
        }.take(3)
        val matchedNodes = state.graphNodes.sortedByDescending { node ->
            val hay = "${node.label} ${node.entityType} ${node.description}".lowercase()
            terms.count { it in hay }
        }.take(5)

        val citations = buildList {
            matchedNotes.forEach { add("Note: ${it.title}") }
            matchedNodes.forEach { add("Node: ${it.label} (${it.entityType})") }
        }

        val context = buildString {
            if (matchedNotes.isNotEmpty()) {
                appendLine("[Notes Vault]")
                matchedNotes.forEach { n ->
                    appendLine("- ${n.title} [${n.departmentCode}]: ${n.body.take(280).replace("\n", " ")}")
                }
            }
            if (matchedNodes.isNotEmpty()) {
                appendLine("[Knowledge Graph]")
                matchedNodes.forEach { g ->
                    appendLine("- ${g.label} (${g.entityType}): ${g.description.take(180)}")
                }
            }
        }.trim()
        return context to citations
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
            ) to listOf("graph", "vault", "compress")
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
