package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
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
import com.example.ui.rememberClipboardCopier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.Switch
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import com.example.R
import com.example.domain.AuditChainStatus
import com.example.domain.BiometricGate
import com.example.domain.PiiMasker
import com.example.domain.TailscaleSecurity
import com.example.model.AuditEntry
import com.example.model.CommandMacro
import com.example.model.ServerLogEntry
import com.example.model.TerminalJob
import com.example.ui.components.BadgeTone
import com.example.ui.components.CommandCardSurface
import com.example.ui.components.StatusBadgePill
import com.example.ui.components.StepHeader
import com.example.ui.theme.CommandColors

private val ANSI_ESCAPE_REGEX = Regex("""\u001B\[[0-9;]*[A-Za-z]""")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun JobsAndApprovalSection(
    isLiveConnected: Boolean,
    commandDraft: String,
    commandMode: String,
    commandCwd: String,
    pendingJobs: List<TerminalJob>,
    localPreviewJobs: List<TerminalJob>,
    auditEntries: List<AuditEntry>,
    serverLogs: List<ServerLogEntry>,
    sessionIdDraft: String,
    sessionInputDraft: String,
    sessionStatus: String,
    sessionOutputBuffer: String,
    sessionStreaming: Boolean = false,
    sessionStreamTransport: String = "Idle",
    auditChainStatus: AuditChainStatus? = null,
    signingKeyFingerprint: String = "",
    onGetSigningPublicKeyPem: () -> String = { "" },
    onRegisterSigningKey: (() -> Unit)? = null,
    piiMaskEnabled: Boolean = true,
    macros: List<CommandMacro> = emptyList(),
    onAddMacro: (label: String, command: String, mode: String) -> Unit = { _, _, _ -> },
    onDeleteMacro: (String) -> Unit = {},
    onRunMacro: (CommandMacro) -> Unit = {},
    onOpenScriptLibrary: (() -> Unit)? = null,
    onOpenFleetFanOut: (() -> Unit)? = null,
    onNotify: (String) -> Unit = {},
    onCommandChange: (String) -> Unit,
    onModeChange: (String) -> Unit,
    onCwdChange: (String) -> Unit,
    onSubmitRequest: () -> Unit,
    onApproveJob: (TerminalJob) -> Unit,
    onRejectJob: (TerminalJob, String) -> Unit,
    onRevokeAll: () -> Unit,
    onSessionIdChange: (String) -> Unit,
    onSessionInputChange: (String) -> Unit,
    onSendSessionInput: () -> Unit,
    onRefreshSession: () -> Unit,
    onCloseSession: () -> Unit,
    onToggleSessionStreaming: (Boolean) -> Unit = {},
    onClearSessionBuffer: () -> Unit = {},
    onExplainSessionOutput: ((String) -> Unit)? = null,
    sessionBufferLineCount: Int = 0,
    approvalDialogRisk: com.example.model.CommandRiskAssessment? = null,
    approvalRiskLoading: Boolean = false,
    onPrepareApprovalRisk: (String) -> Unit = {},
    onClearApprovalRisk: () -> Unit = {},
    onRecordApprovalOutcome: (com.example.model.CommandRiskAssessment?, Boolean) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val c = CommandColors
    val context = LocalContext.current
    val copyToClipboard = rememberClipboardCopier()
    val biometricApprovalTitle = stringResource(R.string.biometric_approval_title)
    var jobToApprove by remember { mutableStateOf<TerminalJob?>(null) }
    var approvalPhraseInput by remember { mutableStateOf("") }
    var showRevokeAllDialog by remember { mutableStateOf(false) }
    var revokePhraseInput by remember { mutableStateOf("") }
    var showAddMacroDialog by remember { mutableStateOf(false) }
    var macroLabelDraft by remember { mutableStateOf("") }
    var logFilterQuery by remember { mutableStateOf("") }
    var logUseRegex by remember { mutableStateOf(false) }
    var sessionSearchQuery by remember { mutableStateOf("") }
    var sessionUseRegex by remember { mutableStateOf(false) }

    val voiceCmdLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()
    ) { res ->
        if (res.resultCode == android.app.Activity.RESULT_OK) {
            val spoken = res.data?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!spoken.isNullOrBlank()) {
                val merged = if (commandDraft.isBlank()) spoken else "$commandDraft $spoken"
                onCommandChange(merged)
            }
        }
    }
    val voiceMicPermissionLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            runCatching {
                val intent = android.content.Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, "Speak command or query")
                }
                voiceCmdLauncher.launch(intent)
            }.onFailure { onNotify("Speech recognizer unavailable on this device.") }
        } else {
            onNotify("Microphone permission denied.")
        }
    }

    val activeJobs = if (isLiveConnected) pendingJobs else localPreviewJobs
    val policyEval = remember(commandDraft) { com.example.domain.PolicyGuardrailEngine.evaluate(commandDraft) }
    val previewHighRisk = commandDraft.isNotBlank() &&
        (TailscaleSecurity.isHighRiskCommand(commandDraft) || policyEval.status == com.example.domain.PolicyStatus.RISK)
    val previewAutoSafe = commandDraft.isNotBlank() &&
        TailscaleSecurity.isAutomaticSafeCommand(commandDraft, commandMode) &&
        policyEval.status == com.example.domain.PolicyStatus.PASS
    val cardAccent = when {
        previewHighRisk -> c.risk
        previewAutoSafe -> c.safe
        commandDraft.isNotBlank() -> c.warn
        else -> null
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Quick visual risk legend so safety rules are instantly obvious
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            StatusBadgePill("SAFE = AUTO", BadgeTone.SAFE, modifier = Modifier.weight(1f))
            StatusBadgePill("STD = APPROVE", BadgeTone.WARN, modifier = Modifier.weight(1f))
            StatusBadgePill("RISK = PHRASE", BadgeTone.RISK, modifier = Modifier.weight(1f))
        }

        CommandCardSurface(accentColor = cardAccent, highlightBorder = cardAccent == null) {
            StepHeader(
                stepNumber = "1",
                title = "Queue or test command",
                subtitle = if (isLiveConnected) "Live approval gate active." else "Offline risk classifier simulator.",
                badge = {
                    StatusBadgePill(
                        text = when {
                            previewHighRisk -> "HIGH RISK"
                            previewAutoSafe -> "AUTO SAFE"
                            else -> "GATE"
                        },
                        tone = when {
                            previewHighRisk -> BadgeTone.RISK
                            previewAutoSafe -> BadgeTone.SAFE
                            else -> BadgeTone.WARN
                        }
                    )
                }
            )
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedTextField(
                value = commandDraft,
                onValueChange = onCommandChange,
                label = { Text("Command (e.g. git status --short --branch)") },
                trailingIcon = {
                    IconButton(
                        onClick = { voiceMicPermissionLauncher.launch(android.Manifest.permission.RECORD_AUDIO) },
                        modifier = Modifier.testTag("terminal_voice_command_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Mic,
                            contentDescription = "Voice to command",
                            tint = c.accent,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("terminal_command_input")
            )
            if (commandDraft.isNotBlank() && policyEval.findings.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (policyEval.status == com.example.domain.PolicyStatus.RISK) c.riskContainer else c.warnContainer)
                        .border(
                            1.dp,
                            if (policyEval.status == com.example.domain.PolicyStatus.RISK) c.risk else c.warn,
                            RoundedCornerShape(8.dp)
                        )
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = policyEval.summary,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (policyEval.status == com.example.domain.PolicyStatus.RISK) c.risk else c.warn,
                        modifier = Modifier.testTag("policy_guardrail_summary")
                    )
                    policyEval.findings.take(3).forEach { f ->
                        Text(
                            text = "• ${f.ruleId}: ${f.title} — ${f.remediation}",
                            style = MaterialTheme.typography.labelSmall,
                            color = c.textPrimary
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = commandMode == "isolated",
                    onClick = { onModeChange("isolated") },
                    label = { Text("isolated") }
                )
                FilterChip(
                    selected = commandMode == "persistent",
                    onClick = { onModeChange("persistent") },
                    label = { Text("persistent") }
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = commandCwd,
                onValueChange = onCwdChange,
                label = { Text("Working directory (optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(12.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onSubmitRequest,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (previewHighRisk) c.risk else c.accent,
                        contentColor = if (previewHighRisk) c.bg else c.onAccent
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("queue_terminal_request_button")
                ) {
                    Text(
                        text = if (isLiveConnected) "Queue request" else "Classify & queue",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                    )
                }
                OutlinedButton(
                    onClick = {
                        macroLabelDraft = ""
                        showAddMacroDialog = true
                    },
                    enabled = commandDraft.isNotBlank(),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, c.accent.copy(alpha = 0.7f)),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("save_macro_button")
                ) {
                    Icon(Icons.Outlined.BookmarkAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.size(4.dp))
                    Text("Save Macro", color = c.accent)
                }
                if (onOpenScriptLibrary != null) {
                    OutlinedButton(
                        onClick = onOpenScriptLibrary,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, c.warn),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("open_script_library_button")
                    ) {
                        Text("Scripts (42)", color = c.warn, fontWeight = FontWeight.Bold)
                    }
                }
                if (onOpenFleetFanOut != null) {
                    OutlinedButton(
                        onClick = onOpenFleetFanOut,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, c.accent),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("open_fleet_fanout_button")
                    ) {
                        Text("Fleet Fan-Out", color = c.accent, fontWeight = FontWeight.Bold)
                    }
                }
                OutlinedButton(
                    onClick = {
                        revokePhraseInput = ""
                        showRevokeAllDialog = true
                    },
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.5.dp, c.risk),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = c.risk),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("revoke_all_button")
                ) {
                    Text(
                        text = "Revoke all",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }
            if (macros.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Saved Command Macros",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = c.textSecondary
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    macros.forEach { macro ->
                        key(macro.id) {
                        FilterChip(
                            selected = commandDraft == macro.command,
                            onClick = { onRunMacro(macro) },
                            label = { Text(macro.label) },
                            trailingIcon = {
                                IconButton(
                                    onClick = { onDeleteMacro(macro.id) }
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Close,
                                        contentDescription = "Delete macro ${macro.label}",
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        )
                        }
                    }
                }
            }
        }

        CommandCardSurface {
            StepHeader(
                stepNumber = "2",
                title = "Approval queue (${activeJobs.size})",
                subtitle = if (signingKeyFingerprint.isNotBlank()) "Signed approvals · Key ${signingKeyFingerprint.take(14)}" else "Inspect every command before executing."
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(top = 6.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        val pem = onGetSigningPublicKeyPem()
                        if (pem.isNotBlank()) {
                            copyToClipboard(pem)
                            onNotify("Copied ECDSA P-256 public key (SPKI PEM) to clipboard.")
                        } else {
                            onNotify("Hardware Keystore ECDSA key unavailable on this environment.")
                        }
                    },
                    border = BorderStroke(1.dp, c.border),
                    modifier = Modifier.testTag("copy_signing_pubkey_button")
                ) {
                    Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.size(4.dp))
                    Text("Copy PubKey PEM", style = MaterialTheme.typography.labelSmall)
                }
                if (onRegisterSigningKey != null) {
                    OutlinedButton(
                        onClick = onRegisterSigningKey,
                        enabled = isLiveConnected,
                        border = BorderStroke(1.dp, if (isLiveConnected) c.accent else c.border),
                        modifier = Modifier.testTag("register_signing_key_button")
                    ) {
                        Icon(Icons.Outlined.VerifiedUser, contentDescription = null, modifier = Modifier.size(15.dp), tint = if (isLiveConnected) c.accent else c.textMuted)
                        Spacer(modifier = Modifier.size(4.dp))
                        Text(
                            "Trust Key on Host",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isLiveConnected) c.accent else c.textMuted
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            if (activeJobs.isEmpty()) {
                Text(
                    text = "No requests waiting. Queue a command above to test the approval gate.",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textMuted
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    activeJobs.forEach { job ->
                        key(job.id) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (job.highRisk) c.riskContainer else c.surfaceInset)
                                .border(
                                    width = if (job.highRisk) 1.5.dp else 1.dp,
                                    color = if (job.highRisk) c.risk else c.border,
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
                                    text = "${job.mode.uppercase()} · ${job.id.take(10)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = c.accent
                                )
                                StatusBadgePill(
                                    text = if (job.highRisk) "HIGH RISK" else job.status,
                                    tone = when {
                                        job.highRisk -> BadgeTone.RISK
                                        job.automatic -> BadgeTone.SAFE
                                        else -> BadgeTone.WARN
                                    }
                                )
                            }
                            Text(
                                text = job.command,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = c.textPrimary
                            )
                            Text(
                                text = "cwd: ${job.cwd}",
                                style = MaterialTheme.typography.labelSmall,
                                color = c.textMuted
                            )
                            if (job.status == "pending_approval") {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = {
                                            approvalPhraseInput = ""
                                            jobToApprove = job
                                        },
                                        shape = RoundedCornerShape(8.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (job.highRisk) c.risk else c.safe,
                                            contentColor = c.bg
                                        ),
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Text(
                                            text = "Approve",
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = { onRejectJob(job, "Rejected from Android Automation - AI Studio") },
                                        shape = RoundedCornerShape(8.dp),
                                        border = BorderStroke(1.dp, c.border),
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Text("Reject", color = c.textPrimary)
                                    }
                                }
                            }
                        }
                        }
                    }
                }
            }
        }

        CommandCardSurface {
            StepHeader(
                stepNumber = "3",
                title = "Persistent Bash session",
                subtitle = "Every session input still requires approval.",
                badge = {
                    StatusBadgePill(
                        text = sessionStatus,
                        tone = if (sessionStatus == "active") BadgeTone.SAFE else BadgeTone.NEUTRAL
                    )
                }
            )
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = sessionIdDraft,
                onValueChange = onSessionIdChange,
                label = { Text("Session ID") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("session_id_input")
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = sessionInputDraft,
                onValueChange = onSessionInputChange,
                label = { Text("Input command to queue") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("session_input_field")
            )
            Spacer(modifier = Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onSendSessionInput,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = c.accent,
                        contentColor = c.onAccent
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("session_send_button")
                ) {
                    Text("Queue input", fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onRefreshSession,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, c.border),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Read output", color = c.textPrimary)
                }
                OutlinedButton(
                    onClick = onCloseSession,
                    enabled = isLiveConnected && sessionIdDraft.isNotBlank(),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, c.risk.copy(alpha = 0.7f)),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Close", color = c.risk)
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Live Output Stream ($sessionStreamTransport)",
                    style = MaterialTheme.typography.labelMedium,
                    color = c.textPrimary
                )
                Switch(
                    checked = sessionStreaming,
                    onCheckedChange = onToggleSessionStreaming,
                    modifier = Modifier.testTag("session_live_stream_switch")
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf("ls -la", "git status -sb", "pwd && uptime").forEach { quickCmd ->
                    FilterChip(
                        selected = false,
                        onClick = { onSessionInputChange(quickCmd) },
                        label = { Text(quickCmd) }
                    )
                }
                if (sessionOutputBuffer.isNotBlank()) {
                    FilterChip(
                        selected = false,
                        onClick = onClearSessionBuffer,
                        label = { Text("Clear") }
                    )
                }
            }
            if (sessionOutputBuffer.isNotBlank()) {
                val cleanedLines = remember(sessionOutputBuffer) {
                    sessionOutputBuffer.replace(ANSI_ESCAPE_REGEX, "").lines()
                }
                val (visibleLines, sessionRegexInvalid) = remember(cleanedLines, sessionSearchQuery, sessionUseRegex) {
                    val q = sessionSearchQuery.trim()
                    if (q.isEmpty()) {
                        cleanedLines to false
                    } else if (sessionUseRegex) {
                        val rx = runCatching { Regex(q, RegexOption.IGNORE_CASE) }.getOrNull()
                        if (rx == null) emptyList<String>() to true else cleanedLines.filter { rx.containsMatchIn(it) } to false
                    } else {
                        cleanedLines.filter { it.contains(q, ignoreCase = true) } to false
                    }
                }
                val displayedOutput = remember(visibleLines) {
                    visibleLines.takeLast(120).joinToString("\n").takeLast(4500)
                }
                val totalLineBadge = if (sessionBufferLineCount > 0) sessionBufferLineCount else cleanedLines.size
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = buildString {
                            append(if (sessionStreaming) "Session buffer (LIVE)" else "Session buffer")
                            append(" · ")
                            if (sessionSearchQuery.isNotBlank()) {
                                append("${visibleLines.size}/$totalLineBadge lines")
                            } else {
                                append("$totalLineBadge lines")
                            }
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (sessionStreaming) c.safe else c.accent
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (onExplainSessionOutput != null) {
                            IconButton(
                                onClick = {
                                    val safeOut = if (piiMaskEnabled) PiiMasker.mask(displayedOutput).maskedText else displayedOutput
                                    onExplainSessionOutput(safeOut.takeLast(1800))
                                },
                                modifier = Modifier.testTag("explain_session_ai_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.AutoAwesome,
                                    contentDescription = "Explain terminal output with AI",
                                    tint = c.accent,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        IconButton(
                            onClick = {
                                val out = if (piiMaskEnabled) PiiMasker.mask(displayedOutput).maskedText else displayedOutput
                                copyToClipboard(out)
                                onNotify(if (sessionSearchQuery.isNotBlank()) "Copied filtered session output." else "Copied session buffer.")
                            },
                            modifier = Modifier.testTag("copy_session_output_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ContentCopy,
                                contentDescription = "Copy session output",
                                tint = c.accent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = sessionSearchQuery,
                        onValueChange = { sessionSearchQuery = it },
                        label = { Text(if (sessionUseRegex) "Regex search buffer" else "Search buffer lines") },
                        isError = sessionRegexInvalid,
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("session_output_search_input")
                    )
                    FilterChip(
                        selected = sessionUseRegex,
                        onClick = { sessionUseRegex = !sessionUseRegex },
                        label = { Text("Regex") },
                        modifier = Modifier.testTag("session_output_regex_chip")
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(c.surfaceInset)
                        .border(1.dp, c.border, RoundedCornerShape(8.dp))
                        .padding(10.dp)
                ) {
                    Text(
                        text = displayedOutput.ifBlank { if (sessionRegexInvalid) "Invalid regex pattern." else "No matching lines." },
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                        color = if (sessionRegexInvalid) c.risk else c.textPrimary
                    )
                }
            }
        }

        if (auditEntries.isNotEmpty() || serverLogs.isNotEmpty()) {
            val regex = remember(logFilterQuery, logUseRegex) {
                if (logUseRegex && logFilterQuery.isNotBlank()) {
                    runCatching { Regex(logFilterQuery, RegexOption.IGNORE_CASE) }.getOrNull()
                } else null
            }
            val regexInvalid = logUseRegex && logFilterQuery.isNotBlank() && regex == null
            val matchesFilter: (String) -> Boolean = { line ->
                val q = logFilterQuery.trim()
                when {
                    q.isEmpty() -> true
                    regex != null -> regex.containsMatchIn(line)
                    regexInvalid -> false
                    else -> line.contains(q, ignoreCase = true)
                }
            }
            val filteredAudit = auditEntries.filter { matchesFilter("${it.event} ${it.summary}") }
            val filteredLogs = serverLogs.filter { matchesFilter(it.message) }

            CommandCardSurface {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Audit & server logs (${filteredAudit.size}/${filteredLogs.size})",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = c.textPrimary
                            )
                            auditChainStatus?.let { chain ->
                                if (chain.entryCount > 0) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Outlined.VerifiedUser, contentDescription = null, tint = c.safe, modifier = Modifier.size(14.dp))
                                        Text(
                                            text = "SHA-256 Chain #${chain.headHashShort}",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                            color = c.safe
                                        )
                                    }
                                }
                            }
                        }
                        FilterChip(
                            selected = logUseRegex,
                            onClick = { logUseRegex = !logUseRegex },
                            label = { Text("Regex") }
                        )
                    }
                    OutlinedTextField(
                        value = logFilterQuery,
                        onValueChange = { logFilterQuery = it },
                        label = { Text(if (logUseRegex) "Regex pattern" else "Filter audit & logs") },
                        isError = regexInvalid,
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("audit_log_filter_input")
                    )
                    filteredAudit.take(12).forEachIndexed { idx, entry ->
                        key("${entry.time}_${entry.event}_$idx") {
                        Text(
                            text = "${entry.time.takeLast(9)} · ${entry.event} ${entry.summary}",
                            style = MaterialTheme.typography.labelSmall,
                            color = c.textSecondary,
                            modifier = Modifier.padding(vertical = 2.dp)
                        )
                        }
                    }
                    if (filteredLogs.isNotEmpty()) {
                        Text(
                            text = "Recent sanitized server logs",
                            style = MaterialTheme.typography.labelMedium,
                            color = c.accent
                        )
                        filteredLogs.take(12).forEachIndexed { idx, log ->
                            key("${log.time}_$idx") {
                            Text(
                                text = "${log.time.takeLast(9)} · ${log.message}",
                                style = MaterialTheme.typography.labelSmall,
                                color = c.textMuted,
                                modifier = Modifier.padding(vertical = 1.dp)
                            )
                            }
                        }
                    }
                }
            }
        }
    }

    jobToApprove?.let { job ->
        androidx.compose.runtime.LaunchedEffect(job.id, job.command) {
            onPrepareApprovalRisk(job.command)
        }
        val requiredPhrase = TailscaleSecurity.requiredApprovalPhrase(job.highRisk)
        AlertDialog(
            onDismissRequest = {
                onRecordApprovalOutcome(approvalDialogRisk, false)
                onClearApprovalRisk()
                jobToApprove = null
            },
            containerColor = c.surface,
            title = {
                Text(
                    text = if (job.highRisk) "High-risk approval" else "Approve command",
                    color = if (job.highRisk) c.risk else c.textPrimary,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = job.command,
                        style = MaterialTheme.typography.labelMedium,
                        color = c.textPrimary
                    )
                    CommandRiskGateCard(
                        assessment = approvalDialogRisk,
                        isLoading = approvalRiskLoading
                    )
                    Text(
                        text = "Type '$requiredPhrase' to confirm:",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textSecondary
                    )
                    OutlinedTextField(
                        value = approvalPhraseInput,
                        onValueChange = { approvalPhraseInput = it },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val finishApprove = {
                            onRecordApprovalOutcome(approvalDialogRisk, true)
                            onClearApprovalRisk()
                            onApproveJob(job)
                            jobToApprove = null
                        }
                        if (job.highRisk) {
                            BiometricGate.authenticateOrProceed(
                                context = context,
                                title = biometricApprovalTitle,
                                subtitle = job.command.take(80),
                                onSuccess = finishApprove,
                                onError = { onNotify("Biometric check cancelled: $it") }
                            )
                        } else {
                            finishApprove()
                        }
                    },
                    enabled = approvalPhraseInput.trim() == requiredPhrase,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (job.highRisk) c.risk else c.accent,
                        contentColor = if (job.highRisk) c.bg else c.onAccent
                    )
                ) {
                    Text("Confirm", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    onRecordApprovalOutcome(approvalDialogRisk, false)
                    onClearApprovalRisk()
                    jobToApprove = null
                }) {
                    Text("Cancel", color = c.textSecondary)
                }
            }
        )
    }

    if (showRevokeAllDialog) {
        AlertDialog(
            onDismissRequest = { showRevokeAllDialog = false },
            containerColor = c.surface,
            title = { Text("Revoke all active work", color = c.risk, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Terminate all active terminal jobs and sessions? Type REVOKE ALL:",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textSecondary
                    )
                    OutlinedTextField(
                        value = revokePhraseInput,
                        onValueChange = { revokePhraseInput = it },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        BiometricGate.authenticateOrProceed(
                            context = context,
                            title = "Revoke all active jobs",
                            subtitle = "Confirm emergency revocation",
                            onSuccess = {
                                onRevokeAll()
                                showRevokeAllDialog = false
                            },
                            onError = { onNotify("Biometric check cancelled: $it") }
                        )
                    },
                    enabled = revokePhraseInput.trim() == "REVOKE ALL",
                    colors = ButtonDefaults.buttonColors(containerColor = c.risk, contentColor = c.bg)
                ) {
                    Text("Revoke all", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showRevokeAllDialog = false }) {
                    Text("Cancel", color = c.textSecondary)
                }
            }
        )
    }

    if (showAddMacroDialog) {
        AlertDialog(
            onDismissRequest = { showAddMacroDialog = false },
            containerColor = c.surface,
            title = { Text("Save Command Macro", color = c.textPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = commandDraft,
                        style = MaterialTheme.typography.labelSmall,
                        color = c.accent
                    )
                    OutlinedTextField(
                        value = macroLabelDraft,
                        onValueChange = { macroLabelDraft = it.take(32) },
                        label = { Text("Macro label (e.g. Tailnet Check)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onAddMacro(macroLabelDraft, commandDraft, commandMode)
                        showAddMacroDialog = false
                    },
                    enabled = macroLabelDraft.isNotBlank() && commandDraft.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent)
                ) {
                    Text("Save", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddMacroDialog = false }) {
                    Text("Cancel", color = c.textSecondary)
                }
            }
        )
    }
}
