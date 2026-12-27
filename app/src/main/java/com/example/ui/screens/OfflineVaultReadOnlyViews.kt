package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.OfflinePin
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.OfflineVaultSnapshot
import com.example.ui.components.CommandCardSurface
import com.example.ui.components.HighContrastBadge
import com.example.ui.theme.CommandColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Read-only inline Vault Notes view backed by the Keystore-encrypted [OfflineVaultSnapshot]
 * when the operator is in Local Offline Mode (no active cloud session).
 */
@Composable
fun OfflineVaultNotesView(
    snapshot: OfflineVaultSnapshot?,
    onRequestSignIn: () -> Unit
) {
    val c = CommandColors
    var search by remember { mutableStateOf("") }
    val notes = snapshot?.notes.orEmpty()
    val filtered = remember(notes, search) {
        if (search.isBlank()) notes
        else notes.filter { n ->
            n.title.contains(search, ignoreCase = true) ||
                n.body.contains(search, ignoreCase = true) ||
                n.departmentCode.contains(search, ignoreCase = true) ||
                n.tags.any { it.contains(search, ignoreCase = true) }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.testTag("offline_vault_notes_view")) {
        OfflineVaultBanner(
            snapshot = snapshot,
            itemSummary = "${notes.size} cached note(s)",
            onRequestSignIn = onRequestSignIn
        )
        if (notes.isNotEmpty()) {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                label = { Text("Search cached notes") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("offline_vault_notes_search")
            )
            if (filtered.isEmpty()) {
                CommandCardSurface {
                    Text("No cached notes match '$search'.", style = MaterialTheme.typography.bodySmall, color = c.textMuted)
                }
            } else {
                filtered.forEach { note ->
                    CommandCardSurface(accentColor = c.border) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    note.title,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = c.textPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                HighContrastBadge(note.departmentCode, c.surfaceElevated, c.accent)
                            }
                            Text(note.body, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                            if (note.tags.isNotEmpty()) {
                                Text(
                                    note.tags.joinToString(" · ") { "#$it" },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = c.textMuted
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Read-only inline Knowledge Graph entity list backed by [OfflineVaultSnapshot] when offline.
 */
@Composable
fun OfflineVaultGraphView(
    snapshot: OfflineVaultSnapshot?,
    onRequestSignIn: () -> Unit
) {
    val c = CommandColors
    var typeFilter by remember { mutableStateOf("ALL") }
    val nodes = snapshot?.graphNodes.orEmpty()
    val entityTypes = remember(nodes) {
        listOf("ALL") + nodes.map { it.entityType.uppercase(Locale.US) }.distinct().sorted()
    }
    val filtered = remember(nodes, typeFilter) {
        if (typeFilter == "ALL") nodes
        else nodes.filter { it.entityType.equals(typeFilter, ignoreCase = true) }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.testTag("offline_vault_graph_view")) {
        OfflineVaultBanner(
            snapshot = snapshot,
            itemSummary = "${nodes.size} cached graph node(s)",
            onRequestSignIn = onRequestSignIn
        )
        if (nodes.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                entityTypes.forEach { t ->
                    FilterChip(
                        selected = typeFilter == t,
                        onClick = { typeFilter = t },
                        label = { Text(t, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }
            filtered.forEach { node ->
                CommandCardSurface(accentColor = c.accent) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                node.label,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = c.textPrimary
                            )
                            HighContrastBadge(node.entityType.uppercase(Locale.US), c.surfaceElevated, c.safe)
                        }
                        if (node.description.isNotBlank()) {
                            Text(node.description, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OfflineVaultBanner(
    snapshot: OfflineVaultSnapshot?,
    itemSummary: String,
    onRequestSignIn: () -> Unit
) {
    val c = CommandColors
    val cachedAtText = remember(snapshot?.cachedAtEpochMs) {
        val ms = snapshot?.cachedAtEpochMs ?: 0L
        if (ms <= 0L) "No snapshot saved yet"
        else {
            val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm 'UTC'", Locale.US)
            fmt.timeZone = TimeZone.getTimeZone("UTC")
            "Cached ${fmt.format(Date(ms))}"
        }
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(c.surfaceElevated)
            .border(1.dp, c.accent, RoundedCornerShape(12.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.OfflinePin, contentDescription = null, tint = c.accent)
                Column {
                    Text(
                        "Offline Read-Only Snapshot",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = c.textPrimary
                    )
                    Text("$itemSummary · $cachedAtText", style = MaterialTheme.typography.labelSmall, color = c.textMuted)
                }
            }
            HighContrastBadge("READ-ONLY", c.bg, if (snapshot?.encryptedAtRest == true) c.safe else c.warn)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Sign in with Google to edit or sync live Vault records.",
                style = MaterialTheme.typography.labelSmall,
                color = c.textSecondary,
                modifier = Modifier.weight(1f)
            )
            OutlinedButton(
                onClick = onRequestSignIn,
                border = BorderStroke(1.dp, c.accent),
                modifier = Modifier.testTag("offline_vault_signin_button")
            ) {
                Text("Sign In", color = c.accent, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}
