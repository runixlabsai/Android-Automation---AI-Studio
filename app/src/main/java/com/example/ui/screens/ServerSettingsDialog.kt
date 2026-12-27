package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import com.example.ui.rememberClipboardCopier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.platform.LocalContext
import com.example.R
import com.example.domain.BiometricGate
import com.example.domain.TailscaleSecurity
import com.example.model.ConnectionState
import com.example.model.ServerConfig
import com.example.model.ServerProfile
import com.example.ui.theme.CommandColors

@Composable
fun ServerSettingsDialog(
    currentConfig: ServerConfig,
    localTailscaleIp: String?,
    pollIntervalSeconds: Int,
    connectionState: ConnectionState,
    profiles: List<ServerProfile> = emptyList(),
    activeProfileId: String? = null,
    backgroundMonitorEnabled: Boolean = false,
    biometricBoundSigningEnabled: Boolean = false,
    onSaveProfile: (String, ServerConfig) -> Unit = { _, _ -> },
    onSwitchProfile: (ServerProfile) -> Unit = {},
    onDeleteProfile: (String) -> Unit = {},
    onToggleBackgroundMonitor: (Boolean) -> Unit = {},
    onToggleBiometricBoundSigning: (Boolean) -> Unit = {},
    onDismiss: () -> Unit,
    onSaveAndConnect: (ServerConfig) -> Unit,
    onPollIntervalChange: (Int) -> Unit,
    onDisconnect: () -> Unit,
    onClearTokens: () -> Unit
) {
    val c = CommandColors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val tokenTitle = stringResource(R.string.biometric_token_title)
    val copyToClipboard = rememberClipboardCopier()
    var doctorRunning by remember { mutableStateOf(false) }
    var doctorReport by remember { mutableStateOf<com.example.domain.ConnectionDoctorReport?>(null) }
    var host by remember(currentConfig) { mutableStateOf(currentConfig.host.ifBlank { localTailscaleIp ?: "" }) }
    var portText by remember(currentConfig) { mutableStateOf(currentConfig.port.toString()) }
    var authToken by remember(currentConfig) { mutableStateOf(currentConfig.authToken) }
    var approvalToken by remember(currentConfig) { mutableStateOf(currentConfig.approvalToken) }
    var useTls by remember(currentConfig) { mutableStateOf(currentConfig.useTls) }
    var customCaPem by remember(currentConfig) { mutableStateOf(currentConfig.customCaPem) }
    var spkiPinsCsv by remember(currentConfig) { mutableStateOf(currentConfig.spkiPinsCsv) }
    var clientCertAlias by remember(currentConfig) { mutableStateOf(currentConfig.clientCertAlias) }
    var showTlsSection by remember { mutableStateOf(currentConfig.hasTlsPinning || currentConfig.hasMtlsClientCert || currentConfig.useTls) }
    var showBearer by remember { mutableStateOf(false) }
    var showApproval by remember { mutableStateOf(false) }
    var profileLabel by remember { mutableStateOf("") }

    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { _ ->
        onToggleBackgroundMonitor(true)
    }

    val portInt = portText.toIntOrNull() ?: 0
    val hostValid = host.isBlank() || TailscaleSecurity.isAllowedServerHost(host)
    val portValid = TailscaleSecurity.isValidPort(portInt)
    val bearerValid = authToken.length >= 32
    val tlsCandidate = ServerConfig(
        host = host.trim(),
        port = portInt,
        authToken = authToken.trim(),
        approvalToken = approvalToken.trim(),
        useTls = useTls,
        customCaPem = customCaPem.trim(),
        spkiPinsCsv = spkiPinsCsv.trim(),
        clientCertAlias = clientCertAlias.trim()
    )
    val tlsPinError = remember(customCaPem, spkiPinsCsv, host, clientCertAlias) {
        if (customCaPem.isBlank() && spkiPinsCsv.isBlank()) return@remember null
        val pinCfg = tlsCandidate.toTlsPinConfig() ?: return@remember null
        com.example.data.HttpClientPool.buildPinnedClient(pinCfg).exceptionOrNull()?.message
    }
    val canConnect = host.isNotBlank() && hostValid && portValid && bearerValid && tlsPinError == null

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = c.surface,
            border = BorderStroke(1.5.dp, c.borderStrong),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(R.string.server_settings_title),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = c.textPrimary
                )
                Text(
                    text = stringResource(R.string.tailscale_warning),
                    style = MaterialTheme.typography.bodySmall,
                    color = c.warn,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(c.warnContainer)
                        .border(1.dp, c.warn.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                        .padding(10.dp)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Device Tailscale IP: ${localTailscaleIp ?: "Not detected"}",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (localTailscaleIp != null) c.safe else c.textMuted
                    )
                    if (host.isNotBlank() && portValid) {
                        IconButton(
                            onClick = { copyToClipboard("${if (tlsCandidate.effectiveUseTls) "https" else "http"}://${host.trim()}:$portInt") },
                            modifier = Modifier.testTag("copy_server_url_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ContentCopy,
                                contentDescription = "Copy server URL",
                                tint = c.accent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Auto-refresh:",
                        style = MaterialTheme.typography.labelSmall,
                        color = c.textSecondary
                    )
                    listOf(0 to "Off", 15 to "15s", 30 to "30s").forEach { (sec, label) ->
                        FilterChip(
                            selected = pollIntervalSeconds == sec,
                            onClick = { onPollIntervalChange(sec) },
                            label = { Text(label) }
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Background Monitor (15m)", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold), color = c.textPrimary)
                        Text("Alert on pending approvals & update widget.", style = MaterialTheme.typography.labelSmall, color = c.textMuted)
                    }
                    Switch(
                        checked = backgroundMonitorEnabled,
                        onCheckedChange = { enabled ->
                            if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                onToggleBackgroundMonitor(enabled)
                            }
                        },
                        modifier = Modifier.testTag("settings_bg_monitor_switch")
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.biometric_signing_title), style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold), color = c.textPrimary)
                        Text(stringResource(R.string.biometric_signing_desc), style = MaterialTheme.typography.labelSmall, color = c.textMuted)
                    }
                    Switch(
                        checked = biometricBoundSigningEnabled,
                        onCheckedChange = onToggleBiometricBoundSigning,
                        modifier = Modifier.testTag("settings_bio_signing_switch")
                    )
                }
                if (profiles.isNotEmpty()) {
                    Text("Saved Host Profiles", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = c.textSecondary)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        profiles.forEach { prof ->
                            FilterChip(
                                selected = prof.id == activeProfileId,
                                onClick = { onSwitchProfile(prof) },
                                label = { Text("${prof.label} (${prof.host})") }
                            )
                            IconButton(onClick = { onDeleteProfile(prof.id) }) {
                                Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete profile ${prof.label}", tint = c.risk, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = profileLabel,
                        onValueChange = { profileLabel = it },
                        label = { Text("Save as profile (e.g. Home Lab)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(
                        onClick = {
                            onSaveProfile(profileLabel, tlsCandidate)
                            profileLabel = ""
                        },
                        enabled = profileLabel.isNotBlank() && host.isNotBlank(),
                        border = BorderStroke(1.dp, c.accent)
                    ) {
                        Text("Save", color = c.accent)
                    }
                }
                var showOnboardingImport by remember { mutableStateOf(false) }
                var onboardingDraft by remember { mutableStateOf("") }
                var onboardingError by remember { mutableStateOf<String?>(null) }
                OutlinedButton(
                    onClick = { showOnboardingImport = !showOnboardingImport },
                    border = BorderStroke(1.dp, c.border),
                    modifier = Modifier.fillMaxWidth().testTag("toggle_onboarding_import_button")
                ) {
                    Text(
                        if (showOnboardingImport) "Hide Onboarding Payload Import" else "Import Onboarding URI / JSON",
                        color = c.accent
                    )
                }
                if (showOnboardingImport) {
                    OutlinedTextField(
                        value = onboardingDraft,
                        onValueChange = {
                            onboardingDraft = it
                            onboardingError = null
                        },
                        label = { Text("Paste server-commander:// URI or onboarding JSON") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth().testTag("onboarding_payload_input")
                    )
                    onboardingError?.let { err ->
                        Text(err, style = MaterialTheme.typography.labelSmall, color = c.risk)
                    }
                    Button(
                        onClick = {
                            com.example.domain.OnboardingBundleParser.parse(onboardingDraft)
                                .onSuccess { bundle ->
                                    host = bundle.host
                                    portText = bundle.port.toString()
                                    authToken = bundle.authToken
                                    if (bundle.approvalToken.isNotBlank()) approvalToken = bundle.approvalToken
                                    profileLabel = bundle.label
                                    onSaveProfile(bundle.label, bundle.toServerConfig())
                                    onboardingDraft = ""
                                    showOnboardingImport = false
                                }
                                .onFailure { err -> onboardingError = err.message ?: "Invalid onboarding bundle" }
                        },
                        enabled = onboardingDraft.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                        modifier = Modifier.fillMaxWidth().testTag("apply_onboarding_payload_button")
                    ) {
                        Text("Parse & Save Host Profile", fontWeight = FontWeight.Bold)
                    }
                }
                OutlinedTextField(
                    value = host,
                    onValueChange = { raw ->
                        val (parsedHost, parsedPort) = TailscaleSecurity.normalizeHostInput(raw)
                        host = if (raw.contains("://") || parsedPort != null) parsedHost else raw
                        if (parsedPort != null && TailscaleSecurity.isValidPort(parsedPort)) {
                            portText = parsedPort.toString()
                        }
                    },
                    label = { Text("Tailscale IPv4, *.ts.net, or 127.0.0.1") },
                    isError = !hostValid,
                    supportingText = {
                        if (!hostValid) {
                            Text("Must be 100.64.0.0/10, *.ts.net, or loopback.", color = c.risk)
                        } else if (TailscaleSecurity.isTailscaleMagicDns(host)) {
                            Text("MagicDNS detected — HTTPS/TLS enforced automatically.", color = c.safe)
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_host_input")
                )
                OutlinedTextField(
                    value = portText,
                    onValueChange = { portText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Port (1024–65535)") },
                    isError = !portValid,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = authToken,
                    onValueChange = { authToken = it },
                    label = { Text("API bearer token (32+ chars)") },
                    singleLine = true,
                    visualTransformation = if (showBearer) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = {
                            if (showBearer) {
                                showBearer = false
                            } else {
                                BiometricGate.authenticateOrProceed(
                                    context = context,
                                    title = tokenTitle,
                                    subtitle = "Reveal API bearer token",
                                    onSuccess = { showBearer = true },
                                    onError = {}
                                )
                            }
                        }) {
                            Icon(
                                imageVector = if (showBearer) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription = "Toggle bearer token visibility",
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    },
                    supportingText = {
                        Text(
                            text = "${authToken.length}/32 chars min",
                            color = if (bearerValid) c.safe else c.warn
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_bearer_input")
                )
                OutlinedTextField(
                    value = approvalToken,
                    onValueChange = { approvalToken = it },
                    label = { Text("Local approval token (optional)") },
                    singleLine = true,
                    visualTransformation = if (showApproval) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = {
                            if (showApproval) {
                                showApproval = false
                            } else {
                                BiometricGate.authenticateOrProceed(
                                    context = context,
                                    title = tokenTitle,
                                    subtitle = "Reveal local approval token",
                                    onSuccess = { showApproval = true },
                                    onError = {}
                                )
                            }
                        }) {
                            Icon(
                                imageVector = if (showApproval) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription = "Toggle approval token visibility",
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    },
                    supportingText = {
                        Text("Separate X-SC-Approval-Token for local approvals only.")
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedButton(
                    onClick = { showTlsSection = !showTlsSection },
                    border = BorderStroke(1.dp, if (tlsPinError != null) c.risk else if (tlsCandidate.hasTlsPinning) c.safe else c.border),
                    modifier = Modifier.fillMaxWidth().testTag("toggle_tls_pinning_button")
                ) {
                    Text(
                        if (showTlsSection) stringResource(R.string.tls_section_hide)
                        else if (tlsCandidate.hasTlsPinning) stringResource(R.string.tls_section_active)
                        else stringResource(R.string.tls_section_show),
                        color = if (tlsPinError != null) c.risk else if (tlsCandidate.hasTlsPinning) c.safe else c.accent
                    )
                }
                if (showTlsSection) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.tls_require_https_title), style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold), color = c.textPrimary)
                            Text(stringResource(R.string.tls_require_https_desc), style = MaterialTheme.typography.labelSmall, color = c.textMuted)
                        }
                        Switch(
                            checked = useTls || tlsCandidate.hasTlsPinning,
                            enabled = !tlsCandidate.hasTlsPinning,
                            onCheckedChange = { useTls = it },
                            modifier = Modifier.testTag("settings_use_tls_switch")
                        )
                    }
                    OutlinedTextField(
                        value = spkiPinsCsv,
                        onValueChange = { spkiPinsCsv = it },
                        label = { Text(stringResource(R.string.tls_spki_label)) },
                        placeholder = { Text("sha256/base64...") },
                        minLines = 1,
                        maxLines = 3,
                        isError = tlsPinError != null && spkiPinsCsv.isNotBlank(),
                        modifier = Modifier.fillMaxWidth().testTag("settings_spki_pins_input")
                    )
                    OutlinedTextField(
                        value = customCaPem,
                        onValueChange = { customCaPem = it },
                        label = { Text(stringResource(R.string.tls_ca_pem_label)) },
                        placeholder = { Text("-----BEGIN CERTIFICATE-----") },
                        minLines = 2,
                        maxLines = 4,
                        isError = tlsPinError != null && customCaPem.isNotBlank(),
                        modifier = Modifier.fillMaxWidth().testTag("settings_ca_pem_input")
                    )
                    if (tlsPinError != null) {
                        Text(tlsPinError, style = MaterialTheme.typography.labelSmall, color = c.risk)
                    } else if (tlsCandidate.hasTlsPinning) {
                        Text(stringResource(R.string.tls_pin_valid_msg), style = MaterialTheme.typography.labelSmall, color = c.safe)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "mTLS Client Certificate (KeyChain)",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                color = c.textPrimary
                            )
                            Text(
                                if (clientCertAlias.isNotBlank()) "Bound alias: $clientCertAlias"
                                else "Optional hardware/PKCS#12 cert for mutual TLS proxies.",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (clientCertAlias.isNotBlank()) c.safe else c.textMuted
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (clientCertAlias.isNotBlank()) {
                                TextButton(
                                    onClick = {
                                        com.example.domain.ClientCertificateHelper.clearCache(clientCertAlias)
                                        clientCertAlias = ""
                                    },
                                    modifier = Modifier.testTag("settings_mtls_clear_button")
                                ) {
                                    Text("Clear", color = c.risk, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                            OutlinedButton(
                                onClick = {
                                    val activity = context as? android.app.Activity
                                    if (activity != null) {
                                        com.example.domain.ClientCertificateHelper.chooseClientCertificate(
                                            activity = activity,
                                            host = host.trim(),
                                            port = portInt,
                                            preselectedAlias = clientCertAlias
                                        ) { alias ->
                                            if (!alias.isNullOrBlank()) {
                                                clientCertAlias = alias
                                                useTls = true
                                            }
                                        }
                                    }
                                },
                                border = BorderStroke(1.dp, if (clientCertAlias.isNotBlank()) c.safe else c.border),
                                modifier = Modifier.testTag("settings_mtls_pick_button")
                            ) {
                                Text(
                                    if (clientCertAlias.isNotBlank()) "Change" else "Select",
                                    color = if (clientCertAlias.isNotBlank()) c.safe else c.accent,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                    }
                }

                if (connectionState is ConnectionState.Error) {
                    Text(
                        text = connectionState.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = c.risk
                    )
                }

                OutlinedButton(
                    onClick = {
                        doctorRunning = true
                        scope.launch {
                            doctorReport = com.example.domain.ConnectionDoctor.diagnose(
                                host = host.trim(),
                                port = portInt,
                                useTls = tlsCandidate.effectiveUseTls,
                                configuredPinsCsv = spkiPinsCsv
                            )
                            doctorRunning = false
                        }
                    },
                    enabled = !doctorRunning && host.isNotBlank() && portInt > 0,
                    border = BorderStroke(1.dp, c.accent),
                    modifier = Modifier.fillMaxWidth().testTag("settings_connection_doctor_button")
                ) {
                    Text(
                        if (doctorRunning) "Running Connection Doctor…" else "Run Connection Doctor (DNS · TCP · TLS)",
                        color = c.accent
                    )
                }
                doctorReport?.let { doc ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(c.bg)
                            .border(1.dp, if (doc.overallOk) c.safe else c.warn, RoundedCornerShape(8.dp))
                            .padding(10.dp)
                            .testTag("settings_doctor_report"),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            doc.headline,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = if (doc.overallOk) c.safe else c.warn
                        )
                        doc.steps.forEach { step ->
                            val latSuffix = step.latencyMs?.let { " (${it}ms)" } ?: ""
                            Text(
                                "${if (step.passed) "✓" else "✗"} ${step.stage}: ${step.detail}$latSuffix",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (step.passed) c.textSecondary else c.risk
                            )
                        }
                        doc.tlsCertInfo?.let { cert ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(c.surfaceElevated)
                                    .padding(8.dp)
                                    .testTag("settings_doctor_tls_cert_card"),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    when {
                                        cert.expired -> "TLS Cert: EXPIRED"
                                        cert.needsRotation -> "TLS Cert: Rotate in ${cert.daysRemaining} day(s)"
                                        else -> "TLS Cert: Valid (${cert.daysRemaining} day(s) remaining)"
                                    },
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = if (cert.expired || cert.pinMatchesConfigured == false) c.risk else if (cert.needsRotation) c.warn else c.safe
                                )
                                Text(cert.mtlsNote, style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
                                Text(
                                    "SPKI: ${cert.spkiPinSha256}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = c.textMuted
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TextButton(
                                        onClick = { copyToClipboard(cert.spkiPinSha256) },
                                        modifier = Modifier.testTag("settings_doctor_copy_pin_button")
                                    ) {
                                        Text("Copy Pin", color = c.accent, style = MaterialTheme.typography.labelSmall)
                                    }
                                    TextButton(
                                        onClick = {
                                            spkiPinsCsv = cert.spkiPinSha256
                                            showTlsSection = true
                                        },
                                        modifier = Modifier.testTag("settings_doctor_apply_pin_button")
                                    ) {
                                        Text("Use as SPKI Pin", color = c.safe, style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                        Text(doc.remediationTip, style = MaterialTheme.typography.labelSmall, color = c.textMuted)
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))
                Button(
                    onClick = { onSaveAndConnect(tlsCandidate) },
                    enabled = canConnect && connectionState !is ConnectionState.Connecting,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = c.accent,
                        contentColor = c.onAccent
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("settings_connect_button")
                ) {
                    Text(
                        text = if (connectionState is ConnectionState.Connecting) "Connecting…" else "Save & connect",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = {
                            BiometricGate.authenticateOrProceed(
                                context = context,
                                title = tokenTitle,
                                subtitle = "Clear saved Tailscale tokens",
                                onSuccess = onClearTokens,
                                onError = {}
                            )
                        }
                    ) {
                        Text("Clear tokens", color = c.risk)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (connectionState is ConnectionState.Connected) {
                            OutlinedButton(
                                onClick = onDisconnect,
                                border = BorderStroke(1.dp, c.border)
                            ) {
                                Text("Disconnect", color = c.textSecondary)
                            }
                        }
                        TextButton(onClick = onDismiss) {
                            Text("Close", color = c.textSecondary)
                        }
                    }
                }
            }
        }
    }
}
