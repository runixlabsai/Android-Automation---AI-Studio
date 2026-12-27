package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.OfflinePin
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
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
import com.example.domain.ChaosFaultType
import com.example.domain.QuorumPolicy
import com.example.ui.AiGovernanceUiState
import com.example.ui.components.CommandCardSurface
import com.example.ui.components.HighContrastBadge
import com.example.ui.theme.CommandColors
import java.util.Locale

/**
 * Modular Evolution Ops section housing the 5 enterprise-grade enhancements:
 * 1. Distributed Fleet Mesh & Quorum Playbooks
 * 2. Local-First Encrypted Vector Embeddings & Semantic RAG
 * 3. Chaos Engineering & Playbook Dry-Run Simulator
 * 4. Thermal & Battery-Aware Adaptive Throttling Guard
 * 5. Verifiable Merkle Tree Audit Export
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EvolutionOpsSection(
    state: AiGovernanceUiState,
    fleetNodeCount: Int,
    onProbeFleetQuorum: (QuorumPolicy) -> Unit,
    onRebuildVectorIndex: () -> Unit,
    onSearchVectorIndex: (String) -> Unit,
    onRunChaos: (ChaosFaultType) -> Unit,
    onInspectHealth: () -> Unit,
    onVerifyMerkleRoot: () -> Unit,
    onExportMerkleBundle: () -> Unit,
    playbookName: String? = null,
    onRunQuorumPlaybook: (() -> Unit)? = null,
    onToggleVectorAutoSync: (Boolean) -> Unit = {},
    onRunVectorSyncNow: () -> Unit = {},
    onRefreshOfflineVault: () -> Unit = {},
    onGenerateRecoveryKit: (String) -> Unit = {},
    onVerifyRecoveryKit: (String, String) -> Unit = { _, _ -> },
    onShareRecoveryKit: () -> Unit = {},
    onImportRecoveryKit: () -> Unit = {},
    onRunFleetDoctorSweep: () -> Unit = {}
) {
    val c = CommandColors
    var selectedPolicy by remember { mutableStateOf(QuorumPolicy.MAJORITY) }
    var vectorQuery by remember { mutableStateOf("") }
    var showQuorumConfirmDialog by remember { mutableStateOf(false) }
    var showOfflineVaultPreview by remember { mutableStateOf(false) }
    var showEscrowDialog by remember { mutableStateOf(false) }
    var escrowPassphrase by remember { mutableStateOf("") }
    var verifyPassphrase by remember { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // 1. Distributed Fleet Mesh & Quorum Playbooks
        CommandCardSurface(accentColor = c.accent) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Hub, contentDescription = null, tint = c.accent)
                        Column {
                            Text("Fleet Mesh & Quorum Playbooks", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = c.textPrimary)
                            Text("Parallel TCP health quorum across $fleetNodeCount configured profile(s).", style = MaterialTheme.typography.labelSmall, color = c.textMuted)
                        }
                    }
                    state.fleetQuorumReport?.let { q ->
                        HighContrastBadge(
                            if (q.quorumReached) "QUORUM OK" else "NO QUORUM",
                            c.surfaceElevated,
                            if (q.quorumReached) c.safe else c.risk
                        )
                    }
                }

                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    QuorumPolicy.entries.forEach { pol ->
                        FilterChip(
                            selected = selectedPolicy == pol,
                            onClick = { selectedPolicy = pol },
                            label = { Text(pol.label, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }

                Button(
                    onClick = { onProbeFleetQuorum(selectedPolicy) },
                    enabled = !state.isBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                    modifier = Modifier.testTag("evo_probe_quorum_button")
                ) {
                    Text("Run Fleet Quorum Probe", fontWeight = FontWeight.Bold)
                }

                state.fleetQuorumReport?.let { q ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(c.bg)
                            .border(1.dp, if (q.quorumReached) c.safe else c.warn, RoundedCornerShape(8.dp))
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            "Votes: ${q.healthyNodes}/${q.totalNodes} (need ${q.requiredVotes})${q.avgLatencyMs?.let { " · avg ${it}ms" } ?: ""}",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = if (q.quorumReached) c.safe else c.warn
                        )
                        Text(q.recommendedRemediation, style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
                        q.nodes.take(6).forEach { n ->
                            Text(
                                "${if (n.reachable) "✓" else "✗"} ${n.label} (${n.host}:${n.port}) — ${n.detail}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                color = if (n.reachable) c.textSecondary else c.risk
                            )
                        }
                        if (onRunQuorumPlaybook != null && playbookName != null) {
                            OutlinedButton(
                                onClick = { showQuorumConfirmDialog = true },
                                enabled = q.quorumReached && !state.isBusy,
                                border = BorderStroke(1.dp, if (q.quorumReached) c.safe else c.border),
                                modifier = Modifier
                                    .padding(top = 4.dp)
                                    .testTag("evo_run_quorum_playbook_button")
                            ) {
                                Text(
                                    if (q.quorumReached) "Queue Playbook on Healthy Quorum" else "Playbook Locked (No Quorum)",
                                    color = if (q.quorumReached) c.safe else c.textMuted,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. Local-First Encrypted Vector Embeddings & Semantic RAG
        CommandCardSurface(accentColor = c.safe) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Lock, contentDescription = null, tint = c.safe)
                        Column {
                            Text("Encrypted Local Vector RAG", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = c.textPrimary)
                            Text("Offline Keystore-encrypted embeddings over notes, audit logs & playbooks.", style = MaterialTheme.typography.labelSmall, color = c.textMuted)
                        }
                    }
                    state.vectorStats?.let { s ->
                        HighContrastBadge(
                            "${s.indexedCount} DOCS · ${s.dimensions}D",
                            c.surfaceElevated,
                            if (s.encryptedAtRest) c.safe else c.accent
                        )
                    }
                }

                state.vectorStats?.let { s ->
                    if (s.lastIndexedAtMs > 0L) {
                        val utcTime = remember(s.lastIndexedAtMs) {
                            val fmt = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm 'UTC'", Locale.US)
                            fmt.timeZone = java.util.TimeZone.getTimeZone("UTC")
                            fmt.format(java.util.Date(s.lastIndexedAtMs))
                        }
                        Text(
                            "Last indexed: $utcTime · ${s.updatedCount} updated · ${s.skippedUnchangedCount} skipped unchanged",
                            style = MaterialTheme.typography.labelSmall,
                            color = c.textMuted,
                            modifier = Modifier.testTag("evo_vector_stats_line")
                        )
                    }
                }

                OutlinedTextField(
                    value = vectorQuery,
                    onValueChange = { vectorQuery = it },
                    label = { Text("Semantic search query (e.g. tailnet latency, backup)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("evo_vector_query_input")
                )

                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(
                        onClick = onRebuildVectorIndex,
                        enabled = !state.isBusy,
                        colors = ButtonDefaults.buttonColors(containerColor = c.safe, contentColor = c.bg),
                        modifier = Modifier.testTag("evo_rebuild_vectors_button")
                    ) {
                        Text("Index Encrypted Vectors", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = { onSearchVectorIndex(vectorQuery) },
                        enabled = vectorQuery.isNotBlank(),
                        border = BorderStroke(1.dp, c.accent),
                        modifier = Modifier.testTag("evo_search_vectors_button")
                    ) {
                        Icon(Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(16.dp), tint = c.accent)
                        Text("  Search", color = c.accent)
                    }
                    OutlinedButton(
                        onClick = onRunVectorSyncNow,
                        enabled = !state.isBusy,
                        border = BorderStroke(1.dp, c.border),
                        modifier = Modifier.testTag("evo_vector_sync_now_button")
                    ) {
                        Text("Sync Now", color = c.textPrimary)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Background Auto-Sync (6h)", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold), color = c.textPrimary)
                        Text(
                            state.vectorAutoSyncStatus.ifBlank { "Thermal- & battery-aware incremental indexing." },
                            style = MaterialTheme.typography.labelSmall,
                            color = c.textMuted
                        )
                    }
                    Switch(
                        checked = state.vectorAutoSyncEnabled,
                        onCheckedChange = onToggleVectorAutoSync,
                        modifier = Modifier.testTag("evo_vector_autosync_switch")
                    )
                }

                if (state.vectorHits.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(c.bg)
                            .border(1.dp, c.border, RoundedCornerShape(8.dp))
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        state.vectorHits.forEach { hit ->
                            Text(
                                "[${hit.sourceType}] ${hit.title} (${String.format(Locale.US, "%.2f", hit.score)}) — ${hit.preview}",
                                style = MaterialTheme.typography.labelSmall,
                                color = c.textSecondary
                            )
                        }
                    }
                }
            }
        }

        // 3. Chaos Engineering & Playbook Dry-Run Simulator
        CommandCardSurface(accentColor = c.warn) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Bolt, contentDescription = null, tint = c.warn)
                    Column {
                        Text("Chaos & Playbook Dry-Run Simulator", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = c.textPrimary)
                        Text("Inject synthetic faults against connectivity policy & trigger rules safely.", style = MaterialTheme.typography.labelSmall, color = c.textMuted)
                    }
                }

                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ChaosFaultType.entries.forEach { fault ->
                        OutlinedButton(
                            onClick = { onRunChaos(fault) },
                            border = BorderStroke(1.dp, c.border),
                            modifier = Modifier.testTag("chaos_btn_${fault.name}")
                        ) {
                            Text(fault.label.substringBefore(' '), color = c.textPrimary, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }

                state.chaosSimulationResult?.let { res ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(c.bg)
                            .border(1.dp, c.warn, RoundedCornerShape(8.dp))
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("Chaos: ${res.faultType.label}", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = c.warn)
                        Text(res.simulationSummary, style = MaterialTheme.typography.bodySmall, color = c.textPrimary)
                        res.dryRunPlaybookSteps.forEach { step ->
                            Text("• $step", style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
                        }
                    }
                }
            }
        }

        // 4. Thermal & Battery Health Guard
        CommandCardSurface(accentColor = if (state.deviceHealth?.shouldThrottleHeavyTasks == true) c.warn else c.safe) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Outlined.BatteryChargingFull,
                        contentDescription = null,
                        tint = if (state.deviceHealth?.shouldThrottleHeavyTasks == true) c.warn else c.safe
                    )
                    Column {
                        Text("Thermal & Battery Adaptive Guard", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = c.textPrimary)
                        Text("Automatically defers heavy background workers when hot or low battery.", style = MaterialTheme.typography.labelSmall, color = c.textMuted)
                    }
                }

                OutlinedButton(
                    onClick = onInspectHealth,
                    border = BorderStroke(1.dp, c.safe),
                    modifier = Modifier.testTag("inspect_device_health_button")
                ) {
                    Text("Check Thermal & Battery Health", color = c.safe)
                }

                state.deviceHealth?.let { h ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(c.bg)
                            .border(1.dp, if (h.shouldThrottleHeavyTasks) c.warn else c.safe, RoundedCornerShape(8.dp))
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            "Battery: ${h.batteryPercent}% (${if (h.isCharging) "Charging" else "Discharging"}) · Thermal: ${h.thermalLabel}${if (h.isPowerSaveMode) " · Power Save" else ""}",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = if (h.shouldThrottleHeavyTasks) c.warn else c.safe
                        )
                        Text(h.reason, style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
                    }
                }
            }
        }

        // 5. Verifiable Merkle Tree Audit Export
        CommandCardSurface(accentColor = c.safe) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.VerifiedUser, contentDescription = null, tint = c.safe)
                        Column {
                            Text("Merkle Tree Audit Proof Export", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = c.textPrimary)
                            Text("Domain-separated SHA-256 Merkle root & inclusion proofs.", style = MaterialTheme.typography.labelSmall, color = c.textMuted)
                        }
                    }
                    state.merkleSummary?.let { m ->
                        HighContrastBadge(
                            if (m.chainVerified && m.proofVerified) "VERIFIED" else "CHECK",
                            c.surfaceElevated,
                            if (m.chainVerified && m.proofVerified) c.safe else c.risk
                        )
                    }
                }

                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(
                        onClick = onVerifyMerkleRoot,
                        enabled = !state.isBusy,
                        colors = ButtonDefaults.buttonColors(containerColor = c.safe, contentColor = c.bg),
                        modifier = Modifier.testTag("evo_verify_merkle_button")
                    ) {
                        Text("Compute Merkle Root", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = onExportMerkleBundle,
                        enabled = !state.isBusy,
                        border = BorderStroke(1.dp, c.accent),
                        modifier = Modifier.testTag("evo_export_merkle_button")
                    ) {
                        Text("Export Proof JSON", color = c.accent)
                    }
                }

                state.merkleSummary?.let { m ->
                    Text(
                        "UTC ${m.dateBucketUtc} · Leaves: ${m.leafCount} · Root: ${m.rootHash.take(20)}…",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = c.textSecondary
                    )
                }

                state.merkleCheckpointHistory?.let { cp ->
                    if (cp.totalDays > 0) {
                        Text(
                            "${cp.totalDays} day(s) checkpointed · ${cp.validSignatures}/${cp.totalDays} sigs valid",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (cp.validSignatures == cp.totalDays && cp.driftWarning == null) c.safe else c.warn,
                            modifier = Modifier.testTag("evo_merkle_history_line")
                        )
                    }
                    cp.driftWarning?.let { warning ->
                        Text(
                            "⚠ $warning",
                            style = MaterialTheme.typography.labelSmall,
                            color = c.risk,
                            modifier = Modifier.testTag("evo_merkle_drift_warning")
                        )
                    }
                }
            }
        }

        // 6. Offline Read-Only Vault Cache
        CommandCardSurface(accentColor = c.accent, modifier = Modifier.testTag("evo_offline_vault_card")) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.OfflinePin, contentDescription = null, tint = c.accent)
                        Column {
                            Text("Offline Read-Only Vault Cache", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = c.textPrimary)
                            Text("Encrypted local snapshot for field diagnostics without cloud auth.", style = MaterialTheme.typography.labelSmall, color = c.textMuted)
                        }
                    }
                    state.offlineVaultSnapshot?.let { snap ->
                        HighContrastBadge(
                            "${snap.totalItems} CACHED",
                            c.surfaceElevated,
                            if (snap.encryptedAtRest) c.safe else c.accent
                        )
                    }
                }
                val snap = state.offlineVaultSnapshot
                if (snap != null && snap.cachedAtEpochMs > 0L) {
                    val utcTime = remember(snap.cachedAtEpochMs) {
                        val fmt = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm 'UTC'", Locale.US)
                        fmt.timeZone = java.util.TimeZone.getTimeZone("UTC")
                        fmt.format(java.util.Date(snap.cachedAtEpochMs))
                    }
                    Text(
                        "${snap.notes.size} note(s) · ${snap.graphNodes.size} node(s) · ${snap.playbooks.size} playbook(s) · $utcTime",
                        style = MaterialTheme.typography.labelSmall,
                        color = c.textSecondary
                    )
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = {
                            onRefreshOfflineVault()
                            showOfflineVaultPreview = !showOfflineVaultPreview
                        },
                        border = BorderStroke(1.dp, c.accent),
                        modifier = Modifier.testTag("evo_toggle_offline_vault_button")
                    ) {
                        Text(if (showOfflineVaultPreview) "Hide Snapshot" else "Inspect Snapshot", color = c.accent)
                    }
                }
                if (showOfflineVaultPreview && snap != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(c.bg)
                            .border(1.dp, c.border, RoundedCornerShape(8.dp))
                            .padding(8.dp)
                            .testTag("evo_offline_vault_preview"),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (snap.totalItems == 0) {
                            Text("No cached items yet. Sign in or add playbooks to populate the encrypted snapshot.", style = MaterialTheme.typography.labelSmall, color = c.textMuted)
                        } else {
                            snap.notes.take(4).forEach { n ->
                                Text("• [NOTE] ${n.title} (${n.departmentCode})", style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
                            }
                            snap.playbooks.take(4).forEach { p ->
                                Text("• [PLAYBOOK] ${p.name} (${p.stepLabels.size} steps)", style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
                            }
                            snap.graphNodes.take(4).forEach { g ->
                                Text("• [${g.entityType}] ${g.label}", style = MaterialTheme.typography.labelSmall, color = c.textMuted)
                            }
                        }
                    }
                }
            }
        }

        // 7. Fleet-Wide Connection Doctor & TLS Cert Rotation Sweep
        FleetConnectionDoctorCard(
            profileCount = fleetNodeCount,
            sweepReport = state.fleetDoctorSweep,
            isBusy = state.isBusy,
            onRunSweep = onRunFleetDoctorSweep
        )

        // 8. Multi-Device Encrypted Backup Key Escrow
        CommandCardSurface(accentColor = c.safe, modifier = Modifier.testTag("evo_key_escrow_card")) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Security, contentDescription = null, tint = c.safe)
                        Column {
                            Text("Multi-Device Backup Key Escrow", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = c.textPrimary)
                            Text("Generate a passphrase-protected AES-256-GCM recovery kit with checksum.", style = MaterialTheme.typography.labelSmall, color = c.textMuted)
                        }
                    }
                    state.lastRecoveryKit?.let { kit ->
                        HighContrastBadge(kit.checksumCode, c.surfaceElevated, c.safe)
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(
                        onClick = { showEscrowDialog = true },
                        enabled = !state.isBusy,
                        colors = ButtonDefaults.buttonColors(containerColor = c.safe, contentColor = c.bg),
                        modifier = Modifier.testTag("evo_escrow_generate_button")
                    ) {
                        Text("Create Recovery Kit", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = onImportRecoveryKit,
                        border = BorderStroke(1.dp, c.accent),
                        modifier = Modifier.testTag("evo_escrow_import_button")
                    ) {
                        Text("Import Kit", color = c.accent)
                    }
                    if (state.lastRecoveryKit != null) {
                        OutlinedButton(
                            onClick = onShareRecoveryKit,
                            border = BorderStroke(1.dp, c.border),
                            modifier = Modifier.testTag("evo_escrow_share_button")
                        ) {
                            Text("Share Kit JSON", color = c.textPrimary)
                        }
                    }
                }
                if (state.escrowVerificationMessage.isNotBlank()) {
                    Text(
                        state.escrowVerificationMessage,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (state.escrowVerificationMessage.startsWith("✗")) c.risk else c.safe,
                        modifier = Modifier.testTag("evo_escrow_status_line")
                    )
                }
                state.lastRecoveryKit?.let { kit ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = verifyPassphrase,
                            onValueChange = { verifyPassphrase = it },
                            label = { Text("Test recovery passphrase") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("evo_escrow_verify_input")
                        )
                        OutlinedButton(
                            onClick = { onVerifyRecoveryKit(kit.envelopeJson, verifyPassphrase) },
                            enabled = verifyPassphrase.isNotBlank(),
                            border = BorderStroke(1.dp, c.safe),
                            modifier = Modifier.testTag("evo_escrow_verify_button")
                        ) {
                            Text("Verify", color = c.safe)
                        }
                    }
                }
            }
        }
    }

    if (showEscrowDialog) {
        AlertDialog(
            onDismissRequest = { showEscrowDialog = false },
            containerColor = c.surfaceElevated,
            title = { Text("Create Encrypted Recovery Kit", color = c.textPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Enter a strong recovery passphrase (8+ characters) to wrap a new 32-char backup master secret with PBKDF2-AES-256-GCM.",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textSecondary
                    )
                    OutlinedTextField(
                        value = escrowPassphrase,
                        onValueChange = { escrowPassphrase = it },
                        label = { Text("Recovery passphrase (8+ chars)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("evo_escrow_passphrase_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val pass = escrowPassphrase
                        escrowPassphrase = ""
                        showEscrowDialog = false
                        onGenerateRecoveryKit(pass)
                    },
                    enabled = escrowPassphrase.length >= 8,
                    colors = ButtonDefaults.buttonColors(containerColor = c.safe, contentColor = c.bg),
                    modifier = Modifier.testTag("evo_escrow_confirm_button")
                ) {
                    Text("Encrypt Kit", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showEscrowDialog = false }) {
                    Text("Cancel", color = c.textSecondary)
                }
            }
        )
    }

    if (showQuorumConfirmDialog && onRunQuorumPlaybook != null && playbookName != null) {
        val q = state.fleetQuorumReport
        val healthyCount = q?.healthyNodes ?: 0
        val totalCount = q?.totalNodes ?: fleetNodeCount
        val isolated = q?.nodes?.filterNot { it.reachable }.orEmpty()
        AlertDialog(
            onDismissRequest = { showQuorumConfirmDialog = false },
            containerColor = c.surfaceElevated,
            title = {
                Text("Confirm Quorum-Gated Playbook", color = c.textPrimary, fontWeight = FontWeight.Bold)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "Execute '$playbookName' with a signed audit entry?",
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.textPrimary
                    )
                    Text(
                        "Healthy quorum nodes: $healthyCount/$totalCount",
                        style = MaterialTheme.typography.labelMedium,
                        color = c.safe
                    )
                    if (isolated.isNotEmpty()) {
                        Text(
                            "Isolated unreachable node(s): ${isolated.joinToString { it.label }}",
                            style = MaterialTheme.typography.labelSmall,
                            color = c.warn
                        )
                    } else {
                        Text(
                            "All probed fleet nodes are healthy.",
                            style = MaterialTheme.typography.labelSmall,
                            color = c.textSecondary
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showQuorumConfirmDialog = false
                        onRunQuorumPlaybook()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = c.safe, contentColor = c.bg),
                    modifier = Modifier.testTag("evo_quorum_confirm_execute_button")
                ) {
                    Text("Sign & Execute", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showQuorumConfirmDialog = false },
                    modifier = Modifier.testTag("evo_quorum_confirm_cancel_button")
                ) {
                    Text("Cancel", color = c.textSecondary)
                }
            }
        )
    }
}
