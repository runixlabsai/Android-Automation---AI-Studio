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
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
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
    onExportMerkleBundle: () -> Unit
) {
    val c = CommandColors
    var selectedPolicy by remember { mutableStateOf(QuorumPolicy.MAJORITY) }
    var vectorQuery by remember { mutableStateOf("") }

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
            }
        }
    }
}
