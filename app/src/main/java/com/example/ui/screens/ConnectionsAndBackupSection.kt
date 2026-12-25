package com.example.ui.screens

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Refresh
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
import androidx.compose.ui.unit.dp
import com.example.domain.NetworkAndUsbDetector
import com.example.model.BackupAutomationSettings
import com.example.model.BackupRunLog
import com.example.model.BackupSchedule
import com.example.model.BackupTarget
import com.example.model.BackupTargetKind
import com.example.model.HardwareConnectionSnapshot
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
    onRefreshHardware: () -> Unit,
    onAddBackupTarget: (target: BackupTarget) -> Unit,
    onToggleBackupTarget: (targetId: String, enabled: Boolean) -> Unit,
    onDeleteBackupTarget: (targetId: String) -> Unit,
    onRunBackupNow: (target: BackupTarget) -> Unit,
    onRunAllBackups: () -> Unit,
    onUpdateSettings: (BackupAutomationSettings) -> Unit,
    onNotify: (String) -> Unit
) {
    val c = CommandColors
    var pendingTreeUri by remember { mutableStateOf<String?>(null) }
    var showAddTargetDialog by remember { mutableStateOf(false) }

    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            pendingTreeUri = uri.toString()
            showAddTargetDialog = true
        }
    }

    val net = snapshot.network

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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Unmetered / Wi-Fi only", style = MaterialTheme.typography.bodySmall, color = c.textPrimary)
                    Switch(
                        checked = backupSettings.wifiOnly,
                        onCheckedChange = { onUpdateSettings(backupSettings.copy(wifiOnly = it)) }
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Auto-backup prompt on USB drive scan", style = MaterialTheme.typography.bodySmall, color = c.textPrimary)
                    Switch(
                        checked = backupSettings.autoBackupOnUsbAttach,
                        onCheckedChange = { onUpdateSettings(backupSettings.copy(autoBackupOnUsbAttach = it)) }
                    )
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
}
