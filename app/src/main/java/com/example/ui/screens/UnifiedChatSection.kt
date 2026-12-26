package com.example.ui.screens

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.CalendarContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudQueue
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.CryptoSecurityHelper
import com.example.domain.PiiMasker
import com.example.model.AgentPersona
import com.example.model.AiProvider
import com.example.model.ChatMessage
import android.Manifest
import android.app.Activity
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import androidx.compose.material.icons.automirrored.outlined.CompareArrows
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Compress
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Security
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.font.FontFamily
import com.example.domain.SecretScanFinding
import com.example.model.ArenaReply
import com.example.model.ChatThread
import com.example.model.PendingMcpToolCall
import com.example.model.PromptTemplate
import com.example.ui.components.BadgeTone
import com.example.ui.components.CommandCardSurface
import com.example.ui.components.StatusBadgePill
import com.example.ui.theme.CommandColors
import java.util.Locale

private val SHELL_BLOCK_REGEX = Regex("""```(?:bash|sh|shell|zsh)?\s*\n([^`]+)```""", RegexOption.IGNORE_CASE)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UnifiedChatSection(
    agents: List<AgentPersona>,
    activeAgent: AgentPersona?,
    activeProvider: AiProvider,
    activeModel: String,
    configuredProviders: Map<AiProvider, Boolean>,
    messages: List<ChatMessage>,
    citationsByMessageKey: Map<String, List<String>>,
    chatInput: String,
    attachedImage: Bitmap?,
    attachedImageLabel: String?,
    useRagContext: Boolean,
    piiMaskEnabled: Boolean,
    isStreaming: Boolean,
    streamingReply: String,
    noteCount: Int,
    nodeCount: Int,
    onSelectProvider: (AiProvider) -> Unit,
    onOpenProvidersDialog: () -> Unit,
    onSelectAgent: (String?) -> Unit,
    onInputChange: (String) -> Unit,
    onAttachImage: (Bitmap?, String?) -> Unit,
    onClearImage: () -> Unit,
    onToggleRag: (Boolean) -> Unit,
    onTogglePii: (Boolean) -> Unit,
    onSend: () -> Unit,
    onClearHistory: () -> Unit,
    onSaveToVault: (String, String) -> Unit,
    onQueueSuggestedCommand: (String) -> Unit,
    onSendToPatcher: (String, String) -> Unit,
    onOpenAgentStudio: () -> Unit,
    onNotify: (String) -> Unit,
    arenaMode: Boolean = false,
    arenaProviders: Set<AiProvider> = setOf(AiProvider.GEMINI),
    arenaReplies: List<ArenaReply> = emptyList(),
    isArenaRunning: Boolean = false,
    threads: List<ChatThread> = emptyList(),
    activeThreadId: String = "thread_main",
    prompts: List<PromptTemplate> = emptyList(),
    previewRagCitations: List<String> = emptyList(),
    onToggleArenaMode: (Boolean) -> Unit = {},
    onToggleArenaProvider: (AiProvider) -> Unit = {},
    onSendArena: () -> Unit = {},
    onCreateThread: (String) -> Unit = {},
    onSelectThread: (String) -> Unit = {},
    onDeleteThread: (String) -> Unit = {},
    onSelectPromptTemplate: (String) -> Unit = {},
    activeThreadSummary: String = "",
    threadTokenEstimate: Int = 0,
    isCompacting: Boolean = false,
    onCompactThread: () -> Unit = {},
    mcpToolCallingEnabled: Boolean = true,
    pendingMcpToolCalls: List<PendingMcpToolCall> = emptyList(),
    onToggleMcpToolCalling: (Boolean) -> Unit = {},
    onApprovePendingMcpTool: (String) -> Unit = {},
    onDismissPendingMcpTool: (String) -> Unit = {},
    onOpenSwarmHub: (() -> Unit)? = null,
    secretFindings: List<SecretScanFinding>? = null,
    modifier: Modifier = Modifier
) {
    val c = CommandColors
    val context = LocalContext.current
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current

    var ttsReady by remember { mutableStateOf(false) }
    val tts = remember(context) {
        TextToSpeech(context) { status -> ttsReady = (status == TextToSpeech.SUCCESS) }.also { engine ->
            engine.language = Locale.getDefault()
        }
    }
    DisposableEffect(tts) {
        onDispose { tts.stop(); tts.shutdown() }
    }

    val voiceResultLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            val spoken = res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!spoken.isNullOrBlank()) {
                val merged = if (chatInput.isBlank()) spoken else "$chatInput $spoken"
                onInputChange(merged)
            }
        }
    }
    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            runCatching {
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak prompt")
                }
                voiceResultLauncher.launch(intent)
            }.onFailure { onNotify("Speech recognizer unavailable on this device.") }
        } else {
            onNotify("Microphone permission denied.")
        }
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream)
                }?.let { bmp ->
                    val scaled = scaleBitmapDown(bmp, 1024)
                    onAttachImage(scaled, uri.lastPathSegment ?: "image")
                }
            }.onFailure {
                onNotify("Could not load selected image: ${it.message}")
            }
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Multi-provider & Agent Orchestration Bar
        CommandCardSurface(accentColor = c.accent, highlightBorder = true) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Unified Chat · ${activeProvider.displayName}",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = c.textPrimary
                        )
                        Text(
                            text = activeAgent?.let { "${it.name} · $activeModel" }
                                ?: "OmniChat Copilot · $activeModel",
                            style = MaterialTheme.typography.labelSmall,
                            color = c.accent
                        )
                    }
                    StatusBadgePill(
                        text = if (piiMaskEnabled) "PII MASK ON" else "PII MASK OFF",
                        tone = if (piiMaskEnabled) BadgeTone.SAFE else BadgeTone.WARN
                    )
                }

                // 6-Provider switcher bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AiProvider.entries.forEach { provider ->
                        val ready = configuredProviders[provider] == true
                        FilterChip(
                            selected = activeProvider == provider,
                            onClick = { onSelectProvider(provider) },
                            label = { Text("${provider.displayName}${if (ready) " •" else ""}") },
                            modifier = Modifier.testTag("chat_provider_${provider.id}")
                        )
                    }
                    OutlinedButton(
                        onClick = onOpenProvidersDialog,
                        border = BorderStroke(1.dp, c.accent),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.testTag("open_providers_button")
                    ) {
                        Icon(Icons.Outlined.Tune, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.size(4.dp))
                        Text("Providers", color = c.accent)
                    }
                }

                // Persona switcher chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = activeAgent == null,
                        onClick = { onSelectAgent(null) },
                        label = { Text("Copilot") }
                    )
                    agents.filter { it.active }.forEach { agent ->
                        FilterChip(
                            selected = activeAgent?.id == agent.id,
                            onClick = { onSelectAgent(agent.id) },
                            label = { Text(agent.name) }
                        )
                    }
                    OutlinedButton(
                        onClick = onOpenAgentStudio,
                        border = BorderStroke(1.dp, c.border),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("Agent Studio", color = c.textPrimary)
                    }
                }

                if (threads.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        threads.forEach { t ->
                            FilterChip(
                                selected = activeThreadId == t.id,
                                onClick = { onSelectThread(t.id) },
                                label = { Text(t.title) },
                                trailingIcon = if (threads.size > 1 && t.id != "thread_main") {
                                    {
                                        IconButton(onClick = { onDeleteThread(t.id) }) {
                                            Icon(Icons.Outlined.Close, contentDescription = "Delete thread ${t.title}", modifier = Modifier.size(14.dp))
                                        }
                                    }
                                } else null
                            )
                        }
                        IconButton(onClick = { onCreateThread("Thread ${threads.size + 1}") }) {
                            Icon(Icons.Outlined.Add, contentDescription = "New chat thread", tint = c.accent)
                        }
                    }
                }

                // Per-thread Context Budget & Auto-Compaction Meter
                val budgetProgress = (threadTokenEstimate / 6000f).coerceIn(0f, 1f)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Thread Context: ~$threadTokenEstimate / 6,000 tok${if (activeThreadSummary.isNotBlank()) " · Memory active" else ""}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (budgetProgress > 0.75f) c.warn else c.textSecondary
                        )
                        if (messages.size >= 4) {
                            OutlinedButton(
                                onClick = onCompactThread,
                                enabled = !isCompacting && !isStreaming,
                                border = BorderStroke(1.dp, c.accent),
                                modifier = Modifier.testTag("chat_compact_thread_button")
                            ) {
                                Icon(Icons.Outlined.Compress, contentDescription = null, modifier = Modifier.size(14.dp), tint = c.accent)
                                Spacer(modifier = Modifier.size(4.dp))
                                Text(if (isCompacting) "Compacting..." else "Compact", color = c.accent, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                    LinearProgressIndicator(
                        progress = { budgetProgress },
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)),
                        color = if (budgetProgress > 0.75f) c.warn else c.accent,
                        trackColor = c.bg
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    FilterChip(
                        selected = useRagContext,
                        onClick = { onToggleRag(!useRagContext) },
                        label = { Text("RAG ($noteCount notes · $nodeCount nodes)") }
                    )
                    FilterChip(
                        selected = mcpToolCallingEnabled,
                        onClick = { onToggleMcpToolCalling(!mcpToolCallingEnabled) },
                        leadingIcon = { Icon(Icons.Outlined.Hub, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("MCP Tools") },
                        modifier = Modifier.testTag("chat_mcp_tools_toggle")
                    )
                    FilterChip(
                        selected = piiMaskEnabled,
                        onClick = { onTogglePii(!piiMaskEnabled) },
                        label = { Text("Mask PII") }
                    )
                    FilterChip(
                        selected = arenaMode,
                        onClick = { onToggleArenaMode(!arenaMode) },
                        leadingIcon = { Icon(Icons.AutoMirrored.Outlined.CompareArrows, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("Arena Compare") },
                        modifier = Modifier.testTag("chat_arena_toggle")
                    )
                    if (onOpenSwarmHub != null) {
                        OutlinedButton(
                            onClick = onOpenSwarmHub,
                            border = BorderStroke(1.dp, c.accent),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.testTag("chat_open_swarm_button")
                        ) {
                            Icon(Icons.Outlined.Hub, contentDescription = null, modifier = Modifier.size(15.dp), tint = c.accent)
                            Spacer(modifier = Modifier.size(4.dp))
                            Text("Parallel Swarm", color = c.accent)
                        }
                    }
                    if (messages.isNotEmpty()) {
                        IconButton(onClick = onClearHistory) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteSweep,
                                contentDescription = "Clear thread history",
                                tint = c.textMuted
                            )
                        }
                    }
                }

                if (arenaMode) {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AiProvider.entries.filter { configuredProviders[it] == true }.forEach { prov ->
                            FilterChip(
                                selected = prov in arenaProviders,
                                onClick = { onToggleArenaProvider(prov) },
                                label = { Text(prov.displayName) }
                            )
                        }
                    }
                }
            }
        }

        // Composer
        CommandCardSurface {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                attachedImage?.let { bmp ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(c.surfaceElevated)
                            .border(1.dp, c.accent, RoundedCornerShape(8.dp))
                            .padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Attached photo preview",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(6.dp))
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = attachedImageLabel ?: "Attached image",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = c.textPrimary
                            )
                            Text(
                                text = if (activeProvider.supportsVision) "Will send with prompt (${activeProvider.displayName})"
                                else "${activeProvider.displayName} is text-only; switch to Gemini/ChatGPT/Claude/Grok for vision.",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (activeProvider.supportsVision) c.safe else c.warn
                            )
                        }
                        IconButton(onClick = onClearImage) {
                            Icon(Icons.Outlined.Close, contentDescription = "Remove attached image", tint = c.textMuted)
                        }
                    }
                }

                if (prompts.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        prompts.forEach { tmpl ->
                            FilterChip(
                                selected = false,
                                onClick = { onSelectPromptTemplate(tmpl.prompt) },
                                label = { Text(tmpl.label) }
                            )
                        }
                    }
                }

                if (previewRagCitations.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        previewRagCitations.take(4).forEach { cite ->
                            StatusBadgePill(text = "RAG: ${cite.take(26)}", tone = BadgeTone.ACCENT)
                        }
                    }
                }

                val resolvedSecretFindings = secretFindings ?: remember(chatInput, piiMaskEnabled) {
                    if (!piiMaskEnabled && chatInput.isNotBlank()) CryptoSecurityHelper.scanForSecrets(chatInput) else emptyList()
                }
                if (resolvedSecretFindings.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(c.riskContainer)
                            .border(1.dp, c.risk, RoundedCornerShape(8.dp))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Outlined.Security, contentDescription = null, tint = c.risk, modifier = Modifier.size(16.dp))
                            Text(
                                "Detected ${resolvedSecretFindings.size} secret/token (${resolvedSecretFindings.first().label}) while PII Mask is OFF!",
                                style = MaterialTheme.typography.labelSmall,
                                color = c.textPrimary
                            )
                        }
                        TextButton(onClick = { onTogglePii(true) }, modifier = Modifier.testTag("secret_hygiene_enable_mask")) {
                            Text("Enable Mask", color = c.safe, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                OutlinedTextField(
                    value = chatInput,
                    onValueChange = onInputChange,
                    label = { Text(if (arenaMode) "Compare across ${arenaProviders.size} providers" else "Ask ${activeProvider.displayName} or orchestrate tasks") },
                    placeholder = { Text("Summarize Vault risks, inspect a screenshot, draft a command...") },
                    minLines = 2,
                    maxLines = 5,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("omnichat_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                        modifier = Modifier.testTag("voice_input_button")
                    ) {
                        Icon(Icons.Outlined.Mic, contentDescription = "Voice input", tint = c.accent)
                    }
                    OutlinedButton(
                        onClick = {
                            photoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        border = BorderStroke(1.dp, c.border),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.testTag("attach_image_button")
                    ) {
                        Icon(Icons.Outlined.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.size(4.dp))
                        Text("Photo")
                    }
                    Button(
                        onClick = if (arenaMode) onSendArena else onSend,
                        enabled = chatInput.isNotBlank() && !isStreaming && !isArenaRunning,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = c.accent,
                            contentColor = c.onAccent
                        ),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("omnichat_send_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(
                            text = when {
                                isArenaRunning -> "Comparing..."
                                isStreaming -> "Streaming..."
                                arenaMode -> "Compare (${arenaProviders.size})"
                                else -> "Send (${activeProvider.displayName})"
                            },
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        if (isArenaRunning) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = c.accent, trackColor = c.bg)
        }
        if (arenaReplies.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Arena Comparison (${arenaReplies.size})", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = c.accent)
                arenaReplies.forEach { reply ->
                    key(reply.provider.id) {
                    CommandCardSurface(accentColor = if (reply.error == null) c.safe else c.risk) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "${reply.provider.displayName} · ${reply.modelUsed} · ${reply.latencyMs}ms",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = if (reply.error == null) c.accent else c.risk
                                )
                                if (reply.error == null) {
                                    OutlinedButton(
                                        onClick = { onSaveToVault("Arena Winner · ${reply.provider.displayName}", reply.text) },
                                        border = BorderStroke(1.dp, c.safe)
                                    ) { Text("Save Winner", color = c.safe) }
                                }
                            }
                            Text(
                                text = reply.error ?: reply.text,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (reply.error == null) c.textPrimary else c.risk
                            )
                        }
                    }
                    }
                }
            }
        }

        if (pendingMcpToolCalls.isNotEmpty()) {
            pendingMcpToolCalls.forEach { call ->
                key(call.id) {
                CommandCardSurface(accentColor = c.warn, highlightBorder = true) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Approve Mutating MCP Tool Call",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = c.warn
                            )
                            StatusBadgePill("APPROVAL REQUIRED", BadgeTone.WARN)
                        }
                        Text(
                            "${call.componentName} → ${call.toolName}",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace),
                            color = c.textPrimary
                        )
                        Text(
                            "Args: ${call.argsJson}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = c.textSecondary
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { onApprovePendingMcpTool(call.id) },
                                colors = ButtonDefaults.buttonColors(containerColor = c.safe, contentColor = c.bg),
                                modifier = Modifier.testTag("mcp_pending_approve_${call.id}")
                            ) {
                                Text("Approve & Execute", fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = { onDismissPendingMcpTool(call.id) },
                                border = BorderStroke(1.dp, c.border)
                            ) {
                                Text("Dismiss", color = c.textSecondary)
                            }
                        }
                    }
                }
                }
            }
        }

        if (activeThreadSummary.isNotBlank()) {
            CommandCardSurface(accentColor = c.border) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        "Compacted Thread Memory",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = c.accent
                    )
                    Text(
                        activeThreadSummary,
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textSecondary
                    )
                }
            }
        }

        if (isStreaming) {
            CommandCardSurface(accentColor = c.accent, highlightBorder = true) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = c.accent,
                        trackColor = c.bg
                    )
                    Text(
                        text = streamingReply.ifBlank { "Thinking with ${activeProvider.displayName}..." },
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textPrimary
                    )
                }
            }
        }

        // Conversation feed
        if (messages.isEmpty() && !isStreaming) {
            CommandCardSurface {
                Text(
                    text = "No conversation turns yet. Choose any of the 6 providers above, attach an image if needed, or ask grounded in your Notes Vault and Knowledge Graph.",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textMuted
                )
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                messages.takeLast(24).reversed().forEachIndexed { idx, msg ->
                    key(msg.id.ifBlank { "${msg.role}_${idx}_${msg.content.hashCode()}" }) {
                    val isModel = msg.role == "model"
                    val citations = if (isModel) citationsByMessageKey[msg.content.trim().take(48)].orEmpty() else emptyList()
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isModel) c.surfaceElevated else c.accentSoft)
                            .border(
                                width = 1.dp,
                                color = if (isModel) c.border else c.accent,
                                shape = RoundedCornerShape(10.dp)
                            )
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isModel) msg.agentName.ifBlank { "OmniChat Copilot" } else "You",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = if (isModel) c.accent else c.textPrimary
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (msg.piiRedactedCount > 0L) {
                                    Text(
                                        text = "${msg.piiRedactedCount} masked",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = c.safe,
                                        modifier = Modifier.padding(end = 4.dp)
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        val out = if (piiMaskEnabled) PiiMasker.mask(msg.content).maskedText else msg.content
                                        clipboard.setText(AnnotatedString(out))
                                        onNotify("Copied message to clipboard.")
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.ContentCopy,
                                        contentDescription = "Copy message",
                                        tint = c.textMuted,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                if (isModel) {
                                    IconButton(
                                        onClick = {
                                            if (ttsReady) {
                                                tts.speak(msg.content.take(1200), TextToSpeech.QUEUE_FLUSH, null, msg.id.ifBlank { "reply" })
                                            } else {
                                                onNotify("Text-to-speech is initializing.")
                                            }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Outlined.VolumeUp,
                                            contentDescription = "Read reply aloud",
                                            tint = c.textMuted,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            onSaveToVault(
                                                "Chat Insight · ${msg.agentName.ifBlank { "Copilot" }}",
                                                msg.content
                                            )
                                        }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.BookmarkAdd,
                                            contentDescription = "Save reply to Notes Vault",
                                            tint = c.accent,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }

                        Text(
                            text = msg.content,
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textPrimary
                        )

                        // RAG & Perplexity Web Citation Chips
                        if (citations.isNotEmpty()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                citations.take(8).forEach { cite ->
                                    val isUrl = cite.startsWith("http://") || cite.startsWith("https://")
                                    val label = if (isUrl) {
                                        cite.removePrefix("https://").removePrefix("http://").take(28)
                                    } else {
                                        cite.take(32)
                                    }
                                    StatusBadgePill(
                                        text = if (isUrl) "↗ $label" else label,
                                        tone = if (isUrl) BadgeTone.ACCENT else BadgeTone.NEUTRAL,
                                        modifier = if (isUrl) {
                                            Modifier
                                                .minimumInteractiveComponentSize()
                                                .clickable {
                                                    runCatching {
                                                        val viewIntent = Intent(Intent.ACTION_VIEW, Uri.parse(cite)).apply {
                                                            if (context !is android.app.Activity) {
                                                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                            }
                                                        }
                                                        context.startActivity(viewIntent)
                                                    }.onFailure { onNotify("No browser available for citation link.") }
                                                }
                                        } else Modifier
                                    )
                                }
                            }
                        }

                        // AI-to-Action Bridge on model replies
                        if (isModel) {
                            val suggestedCmd = rememberSuggestedCommand(msg.content)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (suggestedCmd != null) {
                                    OutlinedButton(
                                        onClick = { onQueueSuggestedCommand(suggestedCmd) },
                                        border = BorderStroke(1.dp, c.safe.copy(alpha = 0.7f)),
                                        modifier = Modifier.testTag("bridge_queue_cmd_button")
                                    ) {
                                        Icon(Icons.Outlined.Terminal, contentDescription = null, modifier = Modifier.size(14.dp), tint = c.safe)
                                        Spacer(modifier = Modifier.size(4.dp))
                                        Text("Queue Cmd", color = c.safe, style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                                OutlinedButton(
                                    onClick = { onSendToPatcher("", msg.content.take(2000)) },
                                    border = BorderStroke(1.dp, c.border)
                                ) {
                                    Icon(Icons.Outlined.EditNote, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.size(4.dp))
                                    Text("To Patcher", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                    }
                }
            }
        }

        // Google Workspace Hub (zero-permission native Android intents)
        val latestReply = messages.lastOrNull { it.role == "model" }?.content.orEmpty()
        CommandCardSurface {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Google Workspace Hub",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = c.textPrimary
                )
                Text(
                    text = "Quick handoff to Drive, Calendar, and Gmail using native Android intents (no restricted permissions required).",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textMuted
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            runCatching {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://drive.google.com")).apply {
                                    if (context !is android.app.Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                context.startActivity(intent)
                            }.onFailure { onNotify("No browser/Drive app available.") }
                        },
                        border = BorderStroke(1.dp, c.border)
                    ) {
                        Icon(Icons.Outlined.CloudQueue, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.size(6.dp))
                        Text("Drive")
                    }
                    OutlinedButton(
                        onClick = {
                            runCatching {
                                val intent = Intent(Intent.ACTION_INSERT).apply {
                                    data = CalendarContract.Events.CONTENT_URI
                                    putExtra(CalendarContract.Events.TITLE, "OmniChat Hub Review")
                                    putExtra(
                                        CalendarContract.Events.DESCRIPTION,
                                        latestReply.take(500).ifBlank { "Scheduled from Android Automation" }
                                    )
                                    if (context !is android.app.Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                context.startActivity(intent)
                            }.onFailure { onNotify("No calendar app available.") }
                        },
                        border = BorderStroke(1.dp, c.border)
                    ) {
                        Icon(Icons.Outlined.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.size(6.dp))
                        Text("Calendar")
                    }
                    OutlinedButton(
                        onClick = {
                            runCatching {
                                val body = if (piiMaskEnabled) PiiMasker.mask(latestReply).maskedText else latestReply
                                val intent = Intent(Intent.ACTION_SENDTO).apply {
                                    data = Uri.parse("mailto:")
                                    putExtra(Intent.EXTRA_SUBJECT, "OmniChat Hub Brief")
                                    putExtra(Intent.EXTRA_TEXT, body.take(1500))
                                    if (context !is android.app.Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                context.startActivity(intent)
                            }.onFailure { onNotify("No email client available.") }
                        },
                        border = BorderStroke(1.dp, c.border)
                    ) {
                        Icon(Icons.Outlined.Email, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.size(6.dp))
                        Text("Mail")
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(2.dp))
    }
}

private fun rememberSuggestedCommand(content: String): String? {
    val block = SHELL_BLOCK_REGEX.find(content)?.groupValues?.getOrNull(1)?.trim()
    return block?.lines()?.firstOrNull { it.isNotBlank() && !it.trim().startsWith("#") }?.trim()
}

private fun scaleBitmapDown(bitmap: Bitmap, maxDim: Int): Bitmap {
    val w = bitmap.width
    val h = bitmap.height
    if (w <= maxDim && h <= maxDim) return bitmap
    val ratio = maxDim.toFloat() / maxOf(w, h).toFloat()
    return Bitmap.createScaledBitmap(bitmap, (w * ratio).toInt().coerceAtLeast(1), (h * ratio).toInt().coerceAtLeast(1), true)
}
