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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.CellTower
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.ConnectivityMemorySnapshot
import com.example.model.NetworkQualityTier
import com.example.model.NetworkServiceInfo
import com.example.ui.components.CommandCardSurface
import com.example.ui.components.HighContrastBadge
import com.example.ui.theme.CommandColors

/**
 * Displays cellular radio telemetry, standby multi-transport visibility, learned transport
 * health scores, empirical remediation rankings, and one-tap smart recovery / verified bundle export.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdaptiveConnectivityCard(
    network: NetworkServiceInfo,
    memory: ConnectivityMemorySnapshot,
    lastSyncedLabel: String,
    onToggleAutoHeal: (Boolean) -> Unit,
    onRunSmartRemediation: () -> Unit,
    onExportVerifiedBundle: () -> Unit,
    onResetMemory: () -> Unit
) {
    val c = CommandColors
    val policy = memory.currentPolicy
    val tierColor = when (policy.qualityTier) {
        NetworkQualityTier.OPTIMAL -> c.safe
        NetworkQualityTier.DEGRADED, NetworkQualityTier.ROAMING_CONSTRAINED, NetworkQualityTier.NO_VPN_TUNNEL -> c.warn
        NetworkQualityTier.CAPTIVE_PORTAL, NetworkQualityTier.OFFLINE -> c.risk
    }

    CommandCardSurface(accentColor = tierColor, highlightBorder = true) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Outlined.Psychology, contentDescription = null, tint = tierColor)
                    Column {
                        Text(
                            stringResource(R.string.adaptive_net_title),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = c.textPrimary
                        )
                        Text(
                            if (lastSyncedLabel.isNotBlank()) "Last host sync: $lastSyncedLabel" else stringResource(R.string.adaptive_net_subtitle),
                            style = MaterialTheme.typography.labelSmall,
                            color = c.textSecondary
                        )
                    }
                }
                HighContrastBadge(
                    policy.qualityTier.label.uppercase(),
                    tierColor.copy(alpha = 0.2f),
                    tierColor
                )
            }

            // Live Cellular & Link Quality Telemetry
            val cell = network.cellular
            if (cell != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(c.bg)
                        .border(1.dp, c.border, RoundedCornerShape(8.dp))
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Outlined.CellTower, contentDescription = null, tint = c.accent, modifier = Modifier.size(18.dp))
                        Column {
                            Text(
                                "${cell.carrierName.ifBlank { "Cellular Radio" }} · ${cell.generationLabel}",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                color = c.textPrimary
                            )
                            Text(
                                "SIM: ${cell.simStateLabel} · Data: ${cell.dataStateLabel} · ${cell.phoneTypeLabel}${if (cell.isRoaming) " · ROAMING" else ""}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (cell.isRoaming) c.warn else c.textMuted
                            )
                        }
                    }
                    network.signalStrengthDbm?.let { dbm ->
                        HighContrastBadge("$dbm dBm", c.surfaceElevated, c.accent)
                    }
                }
            }

            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (network.availableTransports.isNotEmpty()) {
                    HighContrastBadge("STANDBY: ${network.availableTransports.joinToString("/")}", c.surfaceElevated, c.textSecondary)
                }
                if (network.privateDnsActive) {
                    HighContrastBadge("PRIVATE DNS", c.safe.copy(alpha = 0.2f), c.safe)
                }
                if (network.linkMtu > 0) {
                    HighContrastBadge("MTU ${network.linkMtu}", c.surfaceElevated, c.textSecondary)
                }
                if (network.isCaptivePortal) {
                    HighContrastBadge("CAPTIVE PORTAL", c.risk.copy(alpha = 0.2f), c.risk)
                }
                if (network.isCongested) {
                    HighContrastBadge("CONGESTED", c.warn.copy(alpha = 0.2f), c.warn)
                }
                if (network.isSuspended) {
                    HighContrastBadge("SUSPENDED", c.risk.copy(alpha = 0.2f), c.risk)
                }
                memory.lastProbeLatencyMs?.let { ms ->
                    HighContrastBadge("TCP ${ms}ms", c.surfaceElevated, if (ms < 200) c.safe else c.warn)
                }
            }

            Text(
                policy.reason,
                style = MaterialTheme.typography.bodySmall,
                color = c.textSecondary
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.adaptive_net_auto_heal),
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        color = c.textPrimary
                    )
                    Text(
                        stringResource(R.string.adaptive_net_auto_heal_desc),
                        style = MaterialTheme.typography.labelSmall,
                        color = c.textMuted
                    )
                }
                Switch(
                    checked = memory.autoHealEnabled,
                    onCheckedChange = onToggleAutoHeal,
                    modifier = Modifier.testTag("adaptive_auto_heal_switch")
                )
            }

            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(
                    onClick = onRunSmartRemediation,
                    colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                    modifier = Modifier.testTag("adaptive_run_remediation_button")
                ) {
                    Icon(Icons.Outlined.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(stringResource(R.string.adaptive_net_run_remediation), fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onExportVerifiedBundle,
                    border = BorderStroke(1.dp, c.safe),
                    modifier = Modifier.testTag("adaptive_export_bundle_button")
                ) {
                    Icon(Icons.Outlined.FileDownload, contentDescription = null, tint = c.safe, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(stringResource(R.string.adaptive_net_export_bundle), color = c.safe)
                }
                if (memory.profiles.isNotEmpty() || memory.recentEvents.isNotEmpty()) {
                    OutlinedButton(
                        onClick = onResetMemory,
                        border = BorderStroke(1.dp, c.border),
                        modifier = Modifier.testTag("adaptive_reset_memory_button")
                    ) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = null, tint = c.textMuted, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.size(4.dp))
                        Text(stringResource(R.string.adaptive_net_reset_memory), color = c.textMuted)
                    }
                }
            }

            if (memory.profiles.isNotEmpty()) {
                HorizontalDivider(color = c.border)
                Text(
                    "Learned Transport Health (${memory.totalRecoveriesLearned}/${memory.totalRemediationsRun} self-heals succeeded)",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = c.textSecondary
                )
                memory.profiles.take(4).forEach { prof ->
                    val scoreColor = when {
                        prof.healthScore >= 80 -> c.safe
                        prof.healthScore >= 55 -> c.warn
                        else -> c.risk
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(prof.signature, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold), color = c.textPrimary)
                            Text(
                                "${prof.healthScore}/100 · ${prof.reliabilityPercent}% ok${if (prof.ewmaLatencyMs > 0) " · ${prof.ewmaLatencyMs.toInt()}ms" else ""}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                color = scoreColor
                            )
                        }
                        LinearProgressIndicator(
                            progress = { (prof.healthScore / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth(),
                            color = scoreColor,
                            trackColor = c.surfaceElevated
                        )
                    }
                }
            }

            if (memory.recentEvents.isNotEmpty()) {
                HorizontalDivider(color = c.border)
                Text("Recent Self-Remediation Log", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = c.textSecondary)
                memory.recentEvents.take(4).forEach { ev ->
                    Text(
                        "${ev.timestamp} · [${if (ev.recovered) "OK" else "RETRY"}] ${ev.failureSignature.label} → ${ev.actionTaken.label}${if (ev.note.isNotBlank()) " (${ev.note})" else ""}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = if (ev.recovered) c.safe else c.textMuted
                    )
                }
            }
        }
    }
}
