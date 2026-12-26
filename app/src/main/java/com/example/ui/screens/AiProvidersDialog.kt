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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Key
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.R
import com.example.domain.BiometricGate
import com.example.model.AiProvider
import com.example.model.ProviderUsageStats
import com.example.ui.components.BadgeTone
import com.example.ui.components.StatusBadgePill
import com.example.ui.theme.CommandColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiProvidersDialog(
    activeProvider: AiProvider,
    selectedModels: Map<AiProvider, String>,
    configuredProviders: Map<AiProvider, Boolean>,
    autoFallbackEnabled: Boolean = true,
    providerUsage: Map<AiProvider, ProviderUsageStats> = emptyMap(),
    lastKeyTestStatus: Map<AiProvider, String> = emptyMap(),
    loadApiKey: (AiProvider) -> String,
    onSelectProvider: (AiProvider) -> Unit,
    onSelectModel: (AiProvider, String) -> Unit,
    onSaveApiKey: (AiProvider, String) -> Unit,
    onClearApiKey: (AiProvider) -> Unit,
    onToggleAutoFallback: (Boolean) -> Unit = {},
    onTestApiKey: (AiProvider, String, String) -> Unit = { _, _, _ -> },
    onNotify: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val c = CommandColors
    val context = LocalContext.current
    var inspecting by remember { mutableStateOf(activeProvider) }
    var keyDraft by remember(inspecting) { mutableStateOf(loadApiKey(inspecting)) }
    var showKey by remember { mutableStateOf(false) }
    val tokenTitle = stringResource(R.string.biometric_token_title)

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
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "AI Providers Hub (6)",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = c.textPrimary
                )
                Text(
                    text = "Gemini runs keyless via Firebase AI Logic. Grok, ChatGPT, Claude, Perplexity, and DeepSeek use your own API key encrypted on-device in Android Keystore.",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textSecondary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Auto-fallback to next ready provider",
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        color = c.textPrimary
                    )
                Switch(
                    checked = autoFallbackEnabled,
                    onCheckedChange = onToggleAutoFallback,
                    modifier = Modifier.testTag("provider_autofallback_switch")
                )
            }

                val activeStats = AiProvider.entries.mapNotNull { prov ->
                    val s = providerUsage[prov]
                    if (s != null && s.calls > 0) prov to s else null
                }
                if (activeStats.isNotEmpty()) {
                    val maxLat = activeStats.maxOf { it.second.avgLatencyMs }.coerceAtLeast(1L)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(c.surfaceInset)
                            .border(1.dp, c.border, RoundedCornerShape(10.dp))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Provider Latency & Call Telemetry",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = c.accent
                        )
                        androidx.compose.foundation.Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                                .testTag("provider_telemetry_chart")
                        ) {
                            val count = activeStats.size
                            val slotW = size.width / count.coerceAtLeast(1)
                            val barW = (slotW * 0.56f).coerceAtLeast(12f)
                            activeStats.forEachIndexed { idx, (prov, st) ->
                                val ratio = (st.avgLatencyMs.toFloat() / maxLat.toFloat()).coerceIn(0.12f, 1f)
                                val h = size.height * ratio
                                val x = idx * slotW + (slotW - barW) / 2f
                                val barColor = if (prov == activeProvider) c.accent else if (st.errors > 0) c.warn else c.safe
                                drawRoundRect(
                                    color = barColor,
                                    topLeft = androidx.compose.ui.geometry.Offset(x, size.height - h),
                                    size = androidx.compose.ui.geometry.Size(barW, h),
                                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(6f, 6f)
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            activeStats.forEach { (prov, st) ->
                                Text(
                                    text = "${prov.displayName.take(6)} ${st.avgLatencyMs}ms (${st.calls})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (prov == activeProvider) c.accent else c.textMuted
                                )
                            }
                        }
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    AiProvider.entries.forEach { provider ->
                        val ready = configuredProviders[provider] == true
                        FilterChip(
                            selected = inspecting == provider,
                            onClick = {
                                inspecting = provider
                                showKey = false
                            },
                            label = {
                                Text(
                                    text = "${provider.displayName}${if (ready) " •" else ""}",
                                    fontWeight = if (provider == activeProvider) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            modifier = Modifier.testTag("provider_tab_${provider.id}")
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(c.surfaceElevated)
                        .border(1.dp, if (inspecting == activeProvider) c.accent else c.border, RoundedCornerShape(12.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${inspecting.displayName} · ${inspecting.vendor}",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = c.textPrimary
                            )
                            Text(
                                text = buildString {
                                    append(if (inspecting.requiresApiKey) "BYO Key (HTTPS)" else "Keyless Firebase AI Logic")
                                    if (inspecting.supportsVision) append(" · Vision")
                                    if (inspecting.supportsWebCitations) append(" · Web Citations")
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = c.accent
                            )
                        }
                        StatusBadgePill(
                            text = if (configuredProviders[inspecting] == true) "READY" else "KEY NEEDED",
                            tone = if (configuredProviders[inspecting] == true) BadgeTone.SAFE else BadgeTone.WARN
                        )
                    }
                    providerUsage[inspecting]?.let { stats ->
                        if (stats.calls > 0) {
                            Text(
                                text = "Telemetry: ${stats.calls} calls · ${stats.errors} err · avg ${stats.avgLatencyMs}ms · ~${stats.estimatedTokens} tok",
                                style = MaterialTheme.typography.labelSmall,
                                color = c.textMuted
                            )
                        }
                    }

                    Text(
                        text = "Model",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = c.textSecondary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        val currentModel = selectedModels[inspecting] ?: inspecting.defaultModel
                        inspecting.availableModels.forEach { model ->
                            FilterChip(
                                selected = currentModel == model,
                                onClick = { onSelectModel(inspecting, model) },
                                label = { Text(model) }
                            )
                        }
                    }

                    if (inspecting.requiresApiKey) {
                        OutlinedTextField(
                            value = keyDraft,
                            onValueChange = { keyDraft = it },
                            label = { Text("${inspecting.displayName} API key") },
                            placeholder = { Text("Paste key (stored encrypted on device)") },
                            singleLine = true,
                            leadingIcon = { Icon(Icons.Outlined.Key, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(
                                    onClick = {
                                        if (showKey) {
                                            showKey = false
                                        } else {
                                            BiometricGate.authenticateOrProceed(
                                                context = context,
                                                title = tokenTitle,
                                                subtitle = "Reveal ${inspecting.displayName} API key",
                                                onSuccess = { showKey = true },
                                                onError = { onNotify("Authentication cancelled: $it") }
                                            )
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = if (showKey) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                        contentDescription = "Toggle API key visibility",
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("provider_api_key_input")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    onSaveApiKey(inspecting, keyDraft)
                                    onSelectProvider(inspecting)
                                },
                                enabled = keyDraft.trim().length >= 12,
                                colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("save_provider_key_button")
                            ) {
                                Text("Save & Use", fontWeight = FontWeight.Bold)
                            }
                            if (configuredProviders[inspecting] == true) {
                                OutlinedButton(
                                    onClick = {
                                        BiometricGate.authenticateOrProceed(
                                            context = context,
                                            title = tokenTitle,
                                            subtitle = "Remove ${inspecting.displayName} API key",
                                            onSuccess = {
                                                onClearApiKey(inspecting)
                                                keyDraft = ""
                                                showKey = false
                                            },
                                            onError = { onNotify("Cancelled: $it") }
                                        )
                                    },
                                    border = BorderStroke(1.dp, c.risk)
                                ) {
                                    Text("Clear", color = c.risk)
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = {
                                    val chosenModel = selectedModels[inspecting] ?: inspecting.defaultModel
                                    onTestApiKey(inspecting, chosenModel, keyDraft)
                                },
                                enabled = keyDraft.trim().length >= 12,
                                border = BorderStroke(1.dp, c.accent),
                                modifier = Modifier.testTag("test_provider_key_button")
                            ) {
                                Text("Test Key", color = c.accent)
                            }
                            lastKeyTestStatus[inspecting]?.let { status ->
                                Text(
                                    text = status,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (status.startsWith("OK")) c.safe else if (status.startsWith("ERR")) c.risk else c.accent,
                                    modifier = Modifier.padding(start = 8.dp).weight(1f)
                                )
                            }
                        }
                    } else {
                        Text(
                            text = "No API key needed. Secured via Firebase App Check and automatic failover from gemini-4-hydrogen to gemini-3.5-flash-lite.",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.safe
                        )
                        Button(
                            onClick = { onSelectProvider(inspecting) },
                            colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(if (activeProvider == inspecting) "Active Provider" else "Use Gemini", fontWeight = FontWeight.Bold)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) {
                        Text("Done", color = c.accent, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
