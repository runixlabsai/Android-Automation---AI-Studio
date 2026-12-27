package com.example.ui.screens

import android.Manifest
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.Bluetooth
import androidx.compose.material.icons.automirrored.outlined.BluetoothSearching
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Nfc
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Usb
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.domain.NetworkAndUsbDetector
import com.example.model.AutomationTriggerAction
import com.example.model.AutomationTriggerKind
import com.example.model.AutomationTriggerRule
import com.example.model.BackupAutomationSettings
import com.example.model.BackupRunLog
import com.example.model.BackupSchedule
import com.example.model.BackupTarget
import com.example.model.BackupTargetKind
import com.example.model.HardwareConnectionSnapshot
import com.example.model.PredictiveRecommendation
import com.example.ui.components.CommandCardSurface
import com.example.ui.components.HighContrastBadge
import com.example.ui.theme.CommandColors
import java.util.UUID

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ConnectionsAndBackupSection(
    snapshot: HardwareConnectionSnapshot,
    backupTargets: List<BackupTarget>,
    backupSettings: BackupAutomationSettings,
    backupHistory: List<BackupRunLog>,
    isBusy: Boolean,
    pendingRestorePassphraseUri: String? = null,
    triggerRules: List<AutomationTriggerRule> = emptyList(),
    predictiveRecommendations: List<PredictiveRecommendation> = emptyList(),
    triggerActivityLog: List<String> = emptyList(),
    connectivityMemory: com.example.model.ConnectivityMemorySnapshot = com.example.model.ConnectivityMemorySnapshot(),
    lastSyncedLabel: String = "",
    onToggleAutoHeal: (Boolean) -> Unit = {},
    onRunSmartRemediation: () -> Unit = {},
    onExportVerifiedBundle: () -> Unit = {},
    onResetConnectivityMemory: () -> Unit = {},
    onRefreshHardware: () -> Unit,
    onScanBluetoothLe: () -> Unit = {},
    onToggleNfcReaderMode: (Boolean) -> Unit = {},
    onSimulateNfcTag: (uidHex: String, payloadText: String) -> Unit = { _, _ -> },
    onAddTriggerRule: (AutomationTriggerRule) -> Unit = {},
    onToggleTriggerRule: (ruleId: String, enabled: Boolean) -> Unit = { _, _ -> },
    onDeleteTriggerRule: (ruleId: String) -> Unit = {},
    onTestFireTriggerRule: (AutomationTriggerRule) -> Unit = {},
    onExecutePredictive: (PredictiveRecommendation) -> Unit = {},
    onAddBackupTarget: (target: BackupTarget) -> Unit,
    onToggleBackupTarget: (targetId: String, enabled: Boolean) -> Unit,
    onDeleteBackupTarget: (targetId: String) -> Unit,
    onRunBackupNow: (target: BackupTarget) -> Unit,
    onRunAllBackups: () -> Unit,
    onUpdateSettings: (BackupAutomationSettings) -> Unit,
    onSaveBackupPassphrase: (String) -> Unit = {},
    onRestoreBackupUri: (Uri, String) -> Unit = { _, _ -> },
    onDismissRestorePassphrase: () -> Unit = {},
    onNotify: (String) -> Unit
) {
    val c = CommandColors
    var pendingTreeUri by remember { mutableStateOf<String?>(null) }
    var showAddTargetDialog by remember { mutableStateOf(false) }
    var showPassphraseSetupDialog by remember { mutableStateOf(false) }
    var showAddTriggerDialog by remember { mutableStateOf(false) }
    var nfcSimUid by remember { mutableStateOf("04:A1:2B:9C") }
    var nfcSimPayload by remember { mutableStateOf("playbook:sc_nfc_tag_dispatch") }

    val btPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants.values.any { it }
        onRefreshHardware()
        if (granted) {
            onScanBluetoothLe()
        } else {
            onNotify("Bluetooth permissions denied; grant nearby Bluetooth devices access in system settings.")
        }
    }
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            pendingTreeUri = uri.toString()
            showAddTargetDialog = true
        }
    }
    val restorePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { onRestoreBackupUri(it, "") }
    }

    val net = snapshot.network
    val bt = snapshot.bluetooth
    val nfc = snapshot.nfc

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        CommandCardSurface(accentColor = if (net.isConnected) c.safe else c.warn, highlightBorder = true) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Wifi, contentDescription = null, tint = if (net.isConnected) c.safe else c.warn)
                        Column {
                            Text("Internet & Connection Services", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = c.textPrimary)
                            Text(
                                "${net.primaryTransport} · ${if (net.isValidatedInternet) "Validated" else if (net.isConnected) "Unvalidated" else "Offline"} · ${if (net.isMetered) "Metered" else "Unmetered"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = c.textSecondary
                            )
                        }
                    }
                    IconButton(onClick = onRefreshHardware, modifier = Modifier.testTag("io_refresh_button")) {
                        Icon(Icons.Outlined.Refresh, contentDescription = "Rescan networks and USB", tint = c.accent)
                    }
                }

                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (net.activeTransports.isEmpty()) {
                        HighContrastBadge("NO ACTIVE LINK", c.surfaceElevated, c.warn)
                    } else {
                        net.activeTransports.forEach { t ->
                            HighContrastBadge(t.uppercase(), c.surfaceElevated, c.accent)
                        }
                    }
                    if (net.hasVpn) {
                        HighContrastBadge("VPN / MESH", c.safe.copy(alpha = 0.2f), c.safe)
                    }
                    HighContrastBadge("LIVE MONITOR", c.surfaceElevated, c.safe)
                }

                val speedDown = if (net.downstreamKbps > 0) "${net.downstreamKbps / 1000} Mbps down" else "—"
                val speedUp = if (net.upstreamKbps > 0) "${net.upstreamKbps / 1000} Mbps up" else "—"
                Text(
                    "Link estimate: $speedDown / $speedUp  ·  Scanned ${net.scannedAt.ifBlank { "now" }}",
                    style = MaterialTheme.typography.labelSmall,
                    color = c.textMuted
                )
                if (net.linkDnsServers.isNotEmpty()) {
                    Text(
                        "DNS: ${net.linkDnsServers.joinToString(", ")}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = c.textSecondary
                    )
                }
                if (net.interfaceNames.isNotEmpty()) {
                    Text(
                        "Interfaces: ${net.interfaceNames.joinToString(", ")}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = c.textMuted
                    )
                }
            }
        }

        AdaptiveConnectivityCard(
            network = net,
            memory = connectivityMemory,
            lastSyncedLabel = lastSyncedLabel,
            onToggleAutoHeal = onToggleAutoHeal,
            onRunSmartRemediation = onRunSmartRemediation,
            onExportVerifiedBundle = onExportVerifiedBundle,
            onResetMemory = onResetConnectivityMemory
        )

        CommandCardSurface(accentColor = c.accent) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Usb, contentDescription = null, tint = c.accent)
                    Text("Physical USB & External Drives", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = c.textPrimary)
                }

                Text("Mounted Storage Volumes (${snapshot.storageVolumes.size})", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = c.textSecondary)
                snapshot.storageVolumes.forEach { vol ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(c.bg)
                            .border(1.dp, if (vol.isRemovable) c.accent else c.border, RoundedCornerShape(8.dp))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.Storage, contentDescription = null, tint = if (vol.isRemovable) c.accent else c.textMuted, modifier = Modifier.size(16.dp))
                                Text(vol.description, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold), color = c.textPrimary)
                            }
                            Text(
                                "State: ${vol.state} · Free: ${NetworkAndUsbDetector.formatBytes(vol.freeBytes)} / ${NetworkAndUsbDetector.formatBytes(vol.totalBytes)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = c.textMuted
                            )
                        }
                        HighContrastBadge(
                            if (vol.isRemovable) "EXTERNAL" else "INTERNAL",
                            if (vol.isRemovable) c.accent else c.surfaceElevated,
                            if (vol.isRemovable) c.onAccent else c.textSecondary
                        )
                    }
                }

                HorizontalDivider(color = c.border)
                Text("Attached USB Devices (${snapshot.usbDevices.size})", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = c.textSecondary)
                if (snapshot.usbDevices.isEmpty()) {
                    Text(
                        "No physical USB peripherals detected right now. Plug in a USB drive, hub, or OTG adapter and tap Refresh.",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textMuted
                    )
                } else {
                    snapshot.usbDevices.forEach { dev ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(c.bg)
                                .border(1.dp, if (dev.isStorage) c.safe else c.border, RoundedCornerShape(8.dp))
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(dev.displayLabel, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold), color = c.textPrimary)
                                Text(
                                    "${dev.deviceClassLabel} · VID:${dev.vendorIdHex} PID:${dev.productIdHex}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                    color = c.textMuted
                                )
                            }
                            if (dev.isStorage) {
                                HighContrastBadge("DRIVE", c.safe.copy(alpha = 0.2f), c.safe)
                            }
                        }
                    }
                }
            }
        }

        // Bluetooth Classic + BLE Radio Card
        CommandCardSurface(accentColor = if (bt.isEnabled) c.accent else c.warn) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Outlined.Bluetooth, contentDescription = null, tint = if (bt.isEnabled) c.accent else c.warn)
                        Column {
                            Text("Bluetooth & BLE Discovery", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = c.textPrimary)
                            Text(
                                text = when {
                                    !bt.isSupported -> "No Bluetooth radio detected"
                                    !bt.permissionGranted -> "Nearby BT permission needed (no location)"
                                    bt.isEnabled -> "Enabled · ${bt.bondedDevices.size} bonded · ${bt.bleDiscoveredDevices.size} BLE"
                                    else -> "Bluetooth adapter disabled"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = c.textSecondary
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !bt.permissionGranted) {
                                btPermissionLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.BLUETOOTH_CONNECT,
                                        Manifest.permission.BLUETOOTH_SCAN
                                    )
                                )
                            } else {
                                onScanBluetoothLe()
                            }
                        },
                        enabled = !bt.isScanningBle,
                        border = BorderStroke(1.dp, c.accent),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("bt_scan_ble_button")
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.BluetoothSearching, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.size(4.dp))
                        Text(if (bt.isScanningBle) "Scanning..." else if (!bt.permissionGranted) "Grant BT" else "Scan BLE", color = c.accent)
                    }
                }

                val combinedBt = bt.bondedDevices + bt.bleDiscoveredDevices
                if (combinedBt.isEmpty()) {
                    Text(
                        "Bonded headsets/workstations and BLE peripherals appear here. Tap Scan BLE to discover low-energy beacons without location permission.",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textMuted
                    )
                } else {
                    combinedBt.take(8).forEachIndexed { idx, dev ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(c.bg)
                                .border(1.dp, if (dev.isConnectedHint) c.safe else c.border, RoundedCornerShape(8.dp))
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(dev.name, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold), color = c.textPrimary)
                                    if (dev.isConnectedHint) {
                                        HighContrastBadge("CONNECTED", c.safe.copy(alpha = 0.2f), c.safe)
                                    } else {
                                        HighContrastBadge(dev.source.uppercase(), c.surfaceElevated, c.accent)
                                    }
                                }
                                Text(
                                    "${dev.deviceClassLabel} · ${dev.address}${dev.rssi?.let { " · $it dBm" } ?: ""}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                    color = c.textMuted
                                )
                            }
                            TextButton(
                                onClick = {
                                    onAddTriggerRule(
                                        AutomationTriggerRule(
                                            id = "tr_bt_${UUID.randomUUID().toString().take(6)}",
                                            name = "BT ${dev.name.take(18)} -> Audit",
                                            triggerKind = AutomationTriggerKind.BLUETOOTH_CONNECT,
                                            matchFilter = dev.name.ifBlank { dev.address },
                                            actionKind = AutomationTriggerAction.RUN_PLAYBOOK,
                                            targetIdOrPayload = "sc_bt_device_audit",
                                            requireApprovalGate = true,
                                            enabled = true
                                        )
                                    )
                                },
                                modifier = Modifier.testTag("bt_add_trigger_$idx")
                            ) {
                                Text("+ Trigger", color = c.accent)
                            }
                        }
                    }
                }
            }
        }

        // NFC Reader & Tag Automation Card
        CommandCardSurface(accentColor = if (nfc.readerModeActive) c.safe else c.accent) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Outlined.Nfc, contentDescription = null, tint = if (nfc.readerModeActive) c.safe else c.accent)
                        Column {
                            Text("NFC Tag & Reader Automation", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = c.textPrimary)
                            Text(
                                text = when {
                                    !nfc.isSupported -> "NFC hardware absent (tag simulator ready)"
                                    nfc.readerModeActive -> "Reader Mode ARMED · Tap NDEF tag"
                                    nfc.isEnabled -> "NFC Ready · Toggle Reader Mode to capture taps"
                                    else -> "NFC disabled in Android settings (simulator ready)"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (nfc.readerModeActive) c.safe else c.textSecondary
                            )
                        }
                    }
                    Switch(
                        checked = nfc.readerModeActive,
                        onCheckedChange = onToggleNfcReaderMode,
                        modifier = Modifier.testTag("nfc_reader_switch")
                    )
                }

                nfc.lastTag?.let { tag ->
                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(c.bg)
                            .border(1.dp, c.safe, RoundedCornerShape(8.dp))
                            .padding(10.dp)
                    ) {
                        Text(
                            "Last Tap (${tag.timestamp}) · UID ${tag.tagUidHex}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold),
                            color = c.safe
                        )
                        Text(tag.parsedActionSummary, style = MaterialTheme.typography.bodySmall, color = c.textPrimary)
                        if (tag.ndefRecords.isNotEmpty()) {
                            Text(
                                "Payload: ${tag.ndefRecords.joinToString(" | ")}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                color = c.textSecondary
                            )
                        }
                    }
                }

                Text(
                    "Test NFC Directive (supports playbook:<id>, script:<id>, swarm:<goal>, backup:, server-commander://)",
                    style = MaterialTheme.typography.labelSmall,
                    color = c.textMuted
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = nfcSimUid,
                        onValueChange = { nfcSimUid = it },
                        label = { Text("Tag UID") },
                        singleLine = true,
                        modifier = Modifier.weight(0.38f)
                    )
                    OutlinedTextField(
                        value = nfcSimPayload,
                        onValueChange = { nfcSimPayload = it },
                        label = { Text("NDEF Directive Payload") },
                        singleLine = true,
                        modifier = Modifier.weight(0.62f).testTag("nfc_sim_payload_input")
                    )
                }
                OutlinedButton(
                    onClick = { onSimulateNfcTag(nfcSimUid, nfcSimPayload) },
                    border = BorderStroke(1.dp, c.accent),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("nfc_test_simulate_button")
                ) {
                    Icon(Icons.Outlined.Nfc, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("Process / Simulate NFC Tag Tap", color = c.accent, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Predictive Playbooks & Auto-Response Recommendations
        CommandCardSurface(accentColor = c.warn, highlightBorder = true) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = c.warn)
                    Column {
                        Text("Predictive Playbooks & Next Actions", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = c.textPrimary)
                        Text("Ranked from USB, Bluetooth, NFC, pending jobs, drift & backup health", style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
                    }
                }
                predictiveRecommendations.take(4).forEach { rec ->
                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(c.bg)
                            .border(1.dp, c.warn.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                            .padding(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                rec.title,
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                color = c.textPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            HighContrastBadge("${rec.confidencePercent}% · ${rec.triggerSignal}", c.surfaceElevated, c.warn)
                        }
                        Text(rec.reason, style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
                        Button(
                            onClick = { onExecutePredictive(rec) },
                            colors = ButtonDefaults.buttonColors(containerColor = c.warn, contentColor = c.bg),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("predictive_exec_${rec.id}")
                        ) {
                            Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.size(4.dp))
                            Text("Execute ${rec.suggestedActionKind.label}", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Auto-Detection Trigger Rules Card
        CommandCardSurface(accentColor = c.accent) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Outlined.Bolt, contentDescription = null, tint = c.accent)
                        Column {
                            Text("Auto-Detection Trigger Rules (${triggerRules.size})", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = c.textPrimary)
                            Text("Automatically dispatch playbooks, scripts, or backups on hardware & net events", style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
                        }
                    }
                    OutlinedButton(
                        onClick = { showAddTriggerDialog = true },
                        border = BorderStroke(1.dp, c.accent),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("trigger_add_button")
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.size(4.dp))
                        Text("Rule", color = c.accent)
                    }
                }

                triggerRules.forEach { rule ->
                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(c.bg)
                            .border(1.dp, if (rule.enabled) c.accent else c.border, RoundedCornerShape(8.dp))
                            .padding(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(rule.name, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold), color = c.textPrimary)
                                Text(
                                    "${rule.triggerKind.label} -> ${rule.actionKind.label} (${rule.targetIdOrPayload.ifBlank { "default" }})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = c.textSecondary
                                )
                                Text(
                                    "Match: ${rule.matchFilter.ifBlank { "any" }} · Fired ${rule.fireCount}x${if (rule.lastFiredAt.isNotBlank()) " · ${rule.lastFiredAt}" else ""}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                    color = c.textMuted
                                )
                            }
                            Switch(
                                checked = rule.enabled,
                                onCheckedChange = { onToggleTriggerRule(rule.id, it) },
                                modifier = Modifier.testTag("trigger_switch_${rule.id}")
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedButton(
                                onClick = { onTestFireTriggerRule(rule) },
                                border = BorderStroke(1.dp, c.safe),
                                modifier = Modifier.heightIn(min = 48.dp).testTag("trigger_test_${rule.id}")
                            ) {
                                Text("Test Fire", color = c.safe)
                            }
                            IconButton(onClick = { onDeleteTriggerRule(rule.id) }) {
                                Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete trigger ${rule.name}", tint = c.risk)
                            }
                        }
                    }
                }

                if (triggerActivityLog.isNotEmpty()) {
                    HorizontalDivider(color = c.border)
                    Text("Recent Auto-Trigger Activity", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = c.textSecondary)
                    triggerActivityLog.take(4).forEach { entry ->
                        Text(
                            entry,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = c.accent
                        )
                    }
                }
            }
        }

        CommandCardSurface(accentColor = c.accent, highlightBorder = true) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.CloudUpload, contentDescription = null, tint = c.accent)
                        Column {
                            Text("Automated Cloud & USB Backups", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = c.textPrimary)
                            Text("Zero-permission SAF folders · ZLIB · PII masked · No secrets", style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
                        }
                    }
                }

                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(
                        onClick = { folderPicker.launch(null) },
                        colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                        modifier = Modifier.testTag("backup_add_target_button")
                    ) {
                        Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.size(4.dp))
                        Text("Link Drive / Cloud Folder", fontWeight = FontWeight.Bold)
                    }
                    if (backupTargets.isNotEmpty()) {
                        OutlinedButton(
                            onClick = onRunAllBackups,
                            enabled = !isBusy,
                            border = BorderStroke(1.dp, c.safe),
                            modifier = Modifier.testTag("backup_run_all_button")
                        ) {
                            Icon(Icons.Outlined.Backup, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.size(4.dp))
                            Text("Back Up All Now", color = c.safe)
                        }
                    }
                    OutlinedButton(
                        onClick = { restorePicker.launch(arrayOf("*/*")) },
                        enabled = !isBusy,
                        border = BorderStroke(1.dp, c.accent),
                        modifier = Modifier.testTag("backup_restore_button")
                    ) {
                        Icon(Icons.Outlined.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.size(4.dp))
                        Text("Restore Archive", color = c.accent)
                    }
                }

                Text("Automatic Schedule", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = c.textSecondary)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    BackupSchedule.entries.forEach { sched ->
                        FilterChip(
                            selected = backupSettings.schedule == sched,
                            onClick = {
                                onUpdateSettings(backupSettings.copy(schedule = sched))
                                onNotify("Backup schedule: ${sched.label}")
                            },
                            label = { Text(sched.label) },
                            modifier = Modifier.testTag("backup_sched_${sched.wireValue}")
                        )
                    }
                }
                Text("Archive Retention (auto-prune oldest per folder)", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = c.textSecondary)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(3 to "Keep 3", 5 to "Keep 5", 10 to "Keep 10", 0 to "Keep All").forEach { (count, label) ->
                        FilterChip(
                            selected = backupSettings.retentionCount == count,
                            onClick = {
                                onUpdateSettings(backupSettings.copy(retentionCount = count))
                                onNotify("Backup retention: $label")
                            },
                            label = { Text(label) },
                            modifier = Modifier.testTag("backup_retention_$count")
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Unmetered / Wi-Fi only", style = MaterialTheme.typography.bodySmall, color = c.textPrimary)
                    Switch(
                        checked = backupSettings.wifiOnly,
                        onCheckedChange = { onUpdateSettings(backupSettings.copy(wifiOnly = it)) },
                        modifier = Modifier.testTag("backup_wifi_only_switch")
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Require device charging (scheduled)", style = MaterialTheme.typography.bodySmall, color = c.textPrimary)
                    Switch(
                        checked = backupSettings.requiresCharging,
                        onCheckedChange = { onUpdateSettings(backupSettings.copy(requiresCharging = it)) },
                        modifier = Modifier.testTag("backup_charging_switch")
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Auto-run USB backups on attach", style = MaterialTheme.typography.bodySmall, color = c.textPrimary)
                    Switch(
                        checked = backupSettings.autoBackupOnUsbAttach,
                        onCheckedChange = { onUpdateSettings(backupSettings.copy(autoBackupOnUsbAttach = it)) },
                        modifier = Modifier.testTag("backup_auto_usb_switch")
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Encrypt backups (AES-256-GCM)", style = MaterialTheme.typography.bodySmall, color = c.textPrimary)
                        Text(
                            if (backupSettings.hasEncryptionPassphrase) "Passphrase saved in Keystore" else "Tap Set Key to configure passphrase",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (backupSettings.hasEncryptionPassphrase) c.safe else c.textMuted
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedButton(
                            onClick = { showPassphraseSetupDialog = true },
                            border = BorderStroke(1.dp, c.accent),
                            modifier = Modifier.testTag("backup_set_passphrase_button")
                        ) {
                            Text(if (backupSettings.hasEncryptionPassphrase) "Update Key" else "Set Key", color = c.accent)
                        }
                        Switch(
                            checked = backupSettings.encryptWithPassphrase,
                            onCheckedChange = { checked ->
                                if (checked && !backupSettings.hasEncryptionPassphrase) {
                                    showPassphraseSetupDialog = true
                                } else {
                                    onUpdateSettings(backupSettings.copy(encryptWithPassphrase = checked))
                                }
                            },
                            modifier = Modifier.testTag("backup_encrypt_switch")
                        )
                    }
                }

                if (backupTargets.isEmpty()) {
                    Text(
                        "No destinations linked yet. Tap 'Link Drive / Cloud Folder' to select Google Drive, Dropbox, an external USB hard drive, or SD card via Android's secure folder picker.",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textMuted
                    )
                } else {
                    backupTargets.forEach { target ->
                        Column(
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(c.bg)
                                .border(1.dp, if (target.enabled) c.accent else c.border, RoundedCornerShape(8.dp))
                                .padding(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text(target.label, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold), color = c.textPrimary)
                                        HighContrastBadge(target.kind.label.uppercase(), c.surfaceElevated, c.accent)
                                    }
                                    Text(
                                        "${target.lastStatus}${if (target.lastRunAt.isNotBlank()) " · ${target.lastRunAt}" else ""}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = c.textMuted
                                    )
                                }
                                Switch(
                                    checked = target.enabled,
                                    onCheckedChange = { onToggleBackupTarget(target.id, it) }
                                )
                            }
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                OutlinedButton(
                                    onClick = { onRunBackupNow(target) },
                                    enabled = !isBusy,
                                    border = BorderStroke(1.dp, c.accent),
                                    modifier = Modifier.testTag("backup_run_${target.id}")
                                ) {
                                    Text("Back Up Now", color = c.accent)
                                }
                                IconButton(onClick = { onDeleteBackupTarget(target.id) }) {
                                    Icon(Icons.Outlined.DeleteOutline, contentDescription = "Remove ${target.label}", tint = c.risk)
                                }
                            }
                        }
                    }
                }

                if (backupHistory.isNotEmpty()) {
                    HorizontalDivider(color = c.border)
                    Text("Recent Backup Runs", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = c.textSecondary)
                    backupHistory.take(5).forEach { entry ->
                        Text(
                            "${entry.timestamp} · ${if (entry.success) "OK" else "ERR"} · ${entry.targetLabel} — ${entry.message}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = if (entry.success) c.safe else c.risk
                        )
                    }
                }
            }
        }
    }

    if (showAddTargetDialog && pendingTreeUri != null) {
        var label by remember { mutableStateOf("") }
        var kind by remember { mutableStateOf(BackupTargetKind.CLOUD_FOLDER) }
        var compressZlib by remember { mutableStateOf(true) }
        var maskPii by remember { mutableStateOf(true) }

        AlertDialog(
            onDismissRequest = { showAddTargetDialog = false; pendingTreeUri = null },
            containerColor = c.surface,
            title = { Text("Configure Backup Target", color = c.textPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = label,
                        onValueChange = { label = it },
                        label = { Text("Destination Label (e.g. Google Drive / External SSD)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("backup_target_label_input")
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        BackupTargetKind.entries.forEach { k ->
                            FilterChip(
                                selected = kind == k,
                                onClick = { kind = k },
                                label = { Text(k.label) }
                            )
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Compress with ZLIB (.zlib)", style = MaterialTheme.typography.bodySmall, color = c.textPrimary)
                        Switch(checked = compressZlib, onCheckedChange = { compressZlib = it })
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Mask PII before writing", style = MaterialTheme.typography.bodySmall, color = c.textPrimary)
                        Switch(checked = maskPii, onCheckedChange = { maskPii = it })
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val uri = pendingTreeUri ?: return@Button
                        onAddBackupTarget(
                            BackupTarget(
                                id = "bk_${UUID.randomUUID().toString().take(8)}",
                                label = label.trim().ifBlank { kind.label },
                                kind = kind,
                                treeUri = uri,
                                compressZlib = compressZlib,
                                maskPii = maskPii
                            )
                        )
                        showAddTargetDialog = false
                        pendingTreeUri = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                    modifier = Modifier.testTag("backup_target_save_button")
                ) { Text("Save Target", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showAddTargetDialog = false; pendingTreeUri = null }) { Text("Cancel") }
            }
        )
    }

    if (showPassphraseSetupDialog) {
        var passDraft by remember { mutableStateOf("") }
        var confirmDraft by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showPassphraseSetupDialog = false },
            containerColor = c.surface,
            title = { Text("Portable Backup Passphrase", color = c.textPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Derives a 256-bit AES-GCM key via PBKDF2 so encrypted .enc.backup archives stay unreadable off-device without your passphrase.",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textSecondary
                    )
                    OutlinedTextField(
                        value = passDraft,
                        onValueChange = { passDraft = it },
                        label = { Text("Passphrase (min 6 chars)") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("backup_passphrase_input")
                    )
                    OutlinedTextField(
                        value = confirmDraft,
                        onValueChange = { confirmDraft = it },
                        label = { Text("Confirm passphrase") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSaveBackupPassphrase(passDraft.trim())
                        showPassphraseSetupDialog = false
                    },
                    enabled = passDraft.trim().length >= 6 && passDraft.trim() == confirmDraft.trim(),
                    colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                    modifier = Modifier.testTag("backup_passphrase_save_button")
                ) { Text("Save Key", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                Row {
                    if (backupSettings.hasEncryptionPassphrase) {
                        TextButton(onClick = {
                            onSaveBackupPassphrase("")
                            showPassphraseSetupDialog = false
                        }) { Text("Clear Key", color = c.risk) }
                    }
                    TextButton(onClick = { showPassphraseSetupDialog = false }) { Text("Cancel") }
                }
            }
        )
    }

    if (pendingRestorePassphraseUri != null) {
        var unlockInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = onDismissRestorePassphrase,
            containerColor = c.surface,
            title = { Text("Decrypt Backup Archive", color = c.textPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Enter the passphrase used when this encrypted backup was created:",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textSecondary
                    )
                    OutlinedTextField(
                        value = unlockInput,
                        onValueChange = { unlockInput = it },
                        label = { Text("Backup passphrase") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("restore_passphrase_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRestoreBackupUri(Uri.parse(pendingRestorePassphraseUri), unlockInput)
                    },
                    enabled = unlockInput.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                    modifier = Modifier.testTag("restore_passphrase_unlock_button")
                ) { Text("Decrypt & Restore", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = onDismissRestorePassphrase) { Text("Cancel") }
            }
        )
    }

    if (showAddTriggerDialog) {
        var ruleName by remember { mutableStateOf("") }
        var ruleKind by remember { mutableStateOf(AutomationTriggerKind.BLUETOOTH_CONNECT) }
        var matchFilter by remember { mutableStateOf("") }
        var actionKind by remember { mutableStateOf(AutomationTriggerAction.RUN_PLAYBOOK) }
        var targetPayload by remember { mutableStateOf("sc_bt_device_audit") }
        var requireGate by remember { mutableStateOf(true) }

        AlertDialog(
            onDismissRequest = { showAddTriggerDialog = false },
            containerColor = c.surface,
            title = { Text("New Auto-Detection Trigger", color = c.textPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = ruleName,
                        onValueChange = { ruleName = it },
                        label = { Text("Rule Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("trigger_dialog_name")
                    )
                    Text("When Event Fires", style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        AutomationTriggerKind.entries.forEach { k ->
                            FilterChip(
                                selected = ruleKind == k,
                                onClick = { ruleKind = k },
                                label = { Text(k.label) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = matchFilter,
                        onValueChange = { matchFilter = it },
                        label = { Text("Optional Match Filter (device name, UID, or blank)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("Dispatch Action", style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        AutomationTriggerAction.entries.forEach { a ->
                            FilterChip(
                                selected = actionKind == a,
                                onClick = { actionKind = a },
                                label = { Text(a.label) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = targetPayload,
                        onValueChange = { targetPayload = it },
                        label = { Text("Target Playbook ID / Script ID / Swarm Goal") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Require Approval Gate", style = MaterialTheme.typography.bodySmall, color = c.textPrimary)
                        Switch(checked = requireGate, onCheckedChange = { requireGate = it })
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onAddTriggerRule(
                            AutomationTriggerRule(
                                id = "tr_${UUID.randomUUID().toString().take(6)}",
                                name = ruleName.trim().ifBlank { "${ruleKind.label} -> ${actionKind.label}" },
                                triggerKind = ruleKind,
                                matchFilter = matchFilter.trim(),
                                actionKind = actionKind,
                                targetIdOrPayload = targetPayload.trim(),
                                requireApprovalGate = requireGate,
                                enabled = true
                            )
                        )
                        showAddTriggerDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                    modifier = Modifier.testTag("trigger_dialog_save")
                ) { Text("Save Rule", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showAddTriggerDialog = false }) { Text("Cancel") }
            }
        )
    }
}
