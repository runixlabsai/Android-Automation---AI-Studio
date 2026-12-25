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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.NoteAdd
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.PiiMasker
import com.example.model.BatchExtractionResult
import com.example.model.ExtractionRecord
import com.example.model.SecurityClearance
import com.example.model.VaultNote
import com.example.ui.components.BadgeTone
import com.example.ui.components.CommandCardSurface
import com.example.ui.components.StatusBadgePill
import com.example.ui.theme.CommandColors

import com.example.domain.SemanticRagEngine
import com.example.domain.VaultConflictHint

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VaultNotesSection(
    notes: List<VaultNote>,
    defaultDepartment: String,
    piiMaskEnabled: Boolean,
    vaultConflicts: List<VaultConflictHint> = emptyList(),
    onOpenWikiLink: (entityLabel: String) -> Unit = {},
    onSaveNote: (String?, String, String, String, String, SecurityClearance) -> Unit,
    onDeleteNote: (String) -> Unit,
    onSendToExtractor: (String, String) -> Unit,
    onExportVaultZlib: () -> Unit,
    onOpenZlibInspector: () -> Unit = {},
    onOpenAbacDialog: () -> Unit = {},
    onNotify: (String) -> Unit
) {
    val c = CommandColors
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current

    var editingId by remember { mutableStateOf<String?>(null) }
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var tags by remember { mutableStateOf("") }
    var dept by remember(defaultDepartment) { mutableStateOf(defaultDepartment) }
    var clearance by remember { mutableStateOf(SecurityClearance.STANDARD) }
    var search by remember { mutableStateOf("") }

    val filteredNotes = remember(notes, search) {
        val q = search.trim().lowercase()
        if (q.isEmpty()) notes
        else notes.filter {
            it.title.lowercase().contains(q) ||
                it.body.lowercase().contains(q) ||
                it.departmentCode.lowercase().contains(q) ||
                it.tags.any { t -> t.lowercase().contains(q) }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        CommandCardSurface(accentColor = c.accent, highlightBorder = true) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (editingId == null) "New Vault Note" else "Edit Vault Note",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = c.textPrimary
                    )
                    IconButton(onClick = onOpenAbacDialog, modifier = Modifier.testTag("open_abac_dialog_button")) {
                        Icon(Icons.Outlined.Shield, contentDescription = "Edit ABAC security policy", tint = c.accent)
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    OutlinedButton(
                        onClick = onExportVaultZlib,
                        enabled = notes.isNotEmpty(),
                        border = BorderStroke(1.dp, c.border),
                        modifier = Modifier.testTag("export_vault_zlib_button")
                    ) {
                        Icon(Icons.Outlined.Archive, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.size(6.dp))
                        Text("Export .zlib")
                    }
                    OutlinedButton(
                        onClick = onOpenZlibInspector,
                        border = BorderStroke(1.dp, c.accent),
                        modifier = Modifier.testTag("open_zlib_inspector_button")
                    ) {
                        Icon(Icons.Outlined.Unarchive, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.size(6.dp))
                        Text("Open .zlib", color = c.accent)
                    }
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Note title") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("vault_note_title_input")
                )
                OutlinedTextField(
                    value = body,
                    onValueChange = { body = it },
                    label = { Text("Session insights / runbook content") },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("vault_note_body_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = tags,
                        onValueChange = { tags = it },
                        label = { Text("Tags (comma)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = dept,
                        onValueChange = { dept = it.uppercase().take(12) },
                        label = { Text("Dept") },
                        singleLine = true,
                        modifier = Modifier.weight(0.55f)
                    )
                }

                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SecurityClearance.entries.forEach { level ->
                        FilterChip(
                            selected = clearance == level,
                            onClick = { clearance = level },
                            label = { Text(level.label) }
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            onSaveNote(editingId, title, body, tags, dept, clearance)
                            editingId = null
                            title = ""
                            body = ""
                            tags = ""
                            clearance = SecurityClearance.STANDARD
                        },
                        enabled = title.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("vault_save_note_button")
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.NoteAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(if (editingId == null) "Save Note" else "Update Note", fontWeight = FontWeight.Bold)
                    }
                    if (editingId != null) {
                        OutlinedButton(
                            onClick = {
                                editingId = null
                                title = ""
                                body = ""
                                tags = ""
                            }
                        ) {
                            Text("Cancel")
                        }
                    }
                }
            }
        }

        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            label = { Text("Search Vault notes") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        if (vaultConflicts.isNotEmpty()) {
            CommandCardSurface(accentColor = c.warn, highlightBorder = true) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Conflict Hints (${vaultConflicts.size})",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = c.warn
                    )
                    vaultConflicts.take(3).forEach { hint ->
                        Text(
                            text = "• '${hint.noteATitle}' vs '${hint.noteBTitle}' (${hint.topic}): ${hint.reason}",
                            style = MaterialTheme.typography.labelSmall,
                            color = c.textSecondary
                        )
                    }
                }
            }
        }

        if (filteredNotes.isEmpty()) {
            CommandCardSurface {
                Text(
                    text = "No notes stored yet. Save operational notes or run Batch Extraction to auto-index summaries.",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textMuted
                )
            }
        } else {
            filteredNotes.forEach { note ->
                CommandCardSurface {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = note.title,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = c.textPrimary
                                )
                                Text(
                                    text = "${note.departmentCode} · ${note.securityClearance} · ${note.source}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = c.accent
                                )
                            }
                            Row {
                                IconButton(
                                    onClick = {
                                        val out = if (piiMaskEnabled) PiiMasker.mask(note.body).maskedText else note.body
                                        clipboard.setText(AnnotatedString("${note.title}\n\n$out"))
                                        onNotify("Copied note to clipboard.")
                                    }
                                ) {
                                    Icon(Icons.Outlined.ContentCopy, contentDescription = "Copy note", tint = c.textMuted)
                                }
                                IconButton(
                                    onClick = {
                                        editingId = note.id
                                        title = note.title
                                        body = note.body
                                        tags = note.tags.joinToString(", ")
                                        dept = note.departmentCode
                                        clearance = SecurityClearance.fromWire(note.securityClearance)
                                    }
                                ) {
                                    Icon(Icons.Outlined.Edit, contentDescription = "Edit note", tint = c.accent)
                                }
                                IconButton(onClick = { onDeleteNote(note.id) }) {
                                    Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete note", tint = c.risk)
                                }
                            }
                        }
                        if (note.body.isNotBlank()) {
                            Text(
                                text = note.body,
                                style = MaterialTheme.typography.bodySmall,
                                color = c.textSecondary,
                                maxLines = 4
                            )
                            val wikiLinks = remember(note.body) { SemanticRagEngine.extractWikiLinks(note.body) }
                            if (wikiLinks.isNotEmpty()) {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    wikiLinks.take(6).forEach { entity ->
                                        FilterChip(
                                            selected = false,
                                            onClick = { onOpenWikiLink(entity) },
                                            label = { Text("[[$entity]]") }
                                        )
                                    }
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                note.tags.take(4).forEach { tag ->
                                    StatusBadgePill(text = "#$tag", tone = BadgeTone.NEUTRAL)
                                }
                            }
                            OutlinedButton(
                                onClick = { onSendToExtractor(note.title, note.body) },
                                border = BorderStroke(1.dp, c.border)
                            ) {
                                Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.size(4.dp))
                                Text("Extract")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun BatchExtractionSection(
    title: String,
    sourceText: String,
    saveAsNote: Boolean,
    piiMaskEnabled: Boolean,
    isExtracting: Boolean,
    lastResult: BatchExtractionResult?,
    compressionSummary: String,
    piiRedactedCount: Int,
    history: List<ExtractionRecord>,
    onTitleChange: (String) -> Unit,
    onSourceChange: (String) -> Unit,
    onToggleSaveAsNote: (Boolean) -> Unit,
    onPickDocument: () -> Unit = {},
    onDeleteExtraction: (String) -> Unit = {},
    onRunExtraction: () -> Unit
) {
    val c = CommandColors

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        CommandCardSurface(accentColor = c.accent, highlightBorder = true) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Batch Extraction Pipeline",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = c.textPrimary
                    )
                    StatusBadgePill(
                        text = if (piiMaskEnabled) "PII SCRUB ON" else "RAW INPUT",
                        tone = if (piiMaskEnabled) BadgeTone.SAFE else BadgeTone.WARN
                    )
                }
                Text(
                    text = "Distills logs, diffs, or notes into structured summaries, action items, risk flags, and Knowledge Graph entities via Gemini JSON schema + ZLIB DEFLATE metrics.",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textMuted
                )

                OutlinedButton(
                    onClick = onPickDocument,
                    border = BorderStroke(1.dp, c.accent),
                    modifier = Modifier.testTag("pick_extraction_doc_button")
                ) {
                    Icon(Icons.Outlined.FileOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("Pick Text/Log/JSON File", color = c.accent)
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = onTitleChange,
                    label = { Text("Source title") },
                    placeholder = { Text("e.g. Termux audit log Dec 25") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = sourceText,
                    onValueChange = onSourceChange,
                    label = { Text("Paste text, logs, or architecture notes") },
                    minLines = 4,
                    maxLines = 8,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("extract_source_input")
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = saveAsNote,
                        onCheckedChange = onToggleSaveAsNote
                    )
                    Text(
                        text = "Also save summary into Notes Vault",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textPrimary
                    )
                }

                if (isExtracting) {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = c.accent,
                        trackColor = c.bg
                    )
                }

                Button(
                    onClick = onRunExtraction,
                    enabled = sourceText.isNotBlank() && !isExtracting,
                    colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("run_extraction_button")
                ) {
                    Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(
                        text = if (isExtracting) "Extracting to Graph..." else "Run Structured Extraction",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        lastResult?.let { res ->
            CommandCardSurface(accentColor = c.safe, highlightBorder = true) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Latest Extraction Result",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = c.safe
                    )
                    if (compressionSummary.isNotBlank()) {
                        Text(
                            text = "ZLIB: $compressionSummary · $piiRedactedCount PII masked",
                            style = MaterialTheme.typography.labelSmall,
                            color = c.accent
                        )
                    }
                    Text(
                        text = res.summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textPrimary
                    )
                    if (res.actionItems.isNotEmpty()) {
                        Text(
                            text = "Action Items (${res.actionItems.size}):\n" + res.actionItems.joinToString("\n") { "• $it" },
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textSecondary
                        )
                    }
                    if (res.riskFlags.isNotEmpty()) {
                        Text(
                            text = "Risk Flags (${res.riskFlags.size}):\n" + res.riskFlags.joinToString("\n") { "⚠ $it" },
                            style = MaterialTheme.typography.bodySmall,
                            color = c.risk
                        )
                    }
                    Text(
                        text = "Synced ${res.entities.size} entities & ${res.relations.size} edges to Knowledge Graph.",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = c.accent
                    )
                }
            }
        }

        if (history.isNotEmpty()) {
            CommandCardSurface {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Extraction History (${history.size})",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = c.textPrimary
                    )
                    history.take(8).forEach { rec ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(c.surfaceElevated)
                                .border(1.dp, c.border, RoundedCornerShape(8.dp))
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = rec.sourceTitle,
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                    color = c.textPrimary
                                )
                                Text(
                                    text = "${rec.entityCount} entities · ${rec.edgeCount} edges · ${rec.originalBytes}→${rec.compressedBytes} B · ${rec.piiRedactedCount} PII masked",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = c.accent
                                )
                                Text(
                                    text = rec.summary,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = c.textSecondary,
                                    maxLines = 2
                                )
                            }
                            IconButton(onClick = { onDeleteExtraction(rec.id) }) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = "Delete extraction ${rec.sourceTitle}",
                                    tint = c.risk
                                )
                            }
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(2.dp))
    }
}
