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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.domain.IncidentBundleHelper
import com.example.domain.PiiMasker
import com.example.model.ParsedVaultArchive
import com.example.model.SecurityClearance
import com.example.model.ZlibInspectResult
import com.example.ui.theme.CommandColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AbacProfileDialog(
    departmentCode: String,
    clearance: SecurityClearance,
    piiMaskEnabled: Boolean,
    onSave: (departmentCode: String, clearance: SecurityClearance, piiMaskEnabled: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val c = CommandColors
    var deptDraft by remember(departmentCode) { mutableStateOf(departmentCode.ifBlank { "OPS" }) }
    var selectedClearance by remember(clearance) { mutableStateOf(clearance) }
    var maskDraft by remember(piiMaskEnabled) { mutableStateOf(piiMaskEnabled) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = c.surface,
            border = BorderStroke(1.5.dp, c.borderStrong),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "ABAC Security Policy",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = c.textPrimary
                )
                Text(
                    text = "Configure your department attribute, clearance level, and client-side PII redaction default.",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textSecondary
                )
                OutlinedTextField(
                    value = deptDraft,
                    onValueChange = { deptDraft = it.uppercase().filter { ch -> ch.isLetterOrDigit() || ch == '_' || ch == '-' }.take(16) },
                    label = { Text("Department code") },
                    placeholder = { Text("OPS, SEC, ENG") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("abac_department_input")
                )
                Text(
                    text = "Security Clearance",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = c.textSecondary
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SecurityClearance.entries.forEach { level ->
                        FilterChip(
                            selected = selectedClearance == level,
                            onClick = { selectedClearance = level },
                            label = { Text(level.label) }
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Default PII Masking",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = c.textPrimary
                        )
                        Text(
                            text = "Scrub emails, tokens, and IPv4s before AI sends or clipboard copies.",
                            style = MaterialTheme.typography.labelSmall,
                            color = c.textMuted
                        )
                    }
                    Switch(checked = maskDraft, onCheckedChange = { maskDraft = it })
                }
                Spacer(modifier = Modifier.height(4.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                        Text("Cancel", color = c.textSecondary)
                    }
                    Button(
                        onClick = {
                            onSave(deptDraft.ifBlank { "OPS" }, selectedClearance, maskDraft)
                            onDismiss()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("save_abac_button")
                    ) {
                        Text("Save Policy", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
fun ZlibInspectorDialog(
    result: ZlibInspectResult,
    piiMaskEnabled: Boolean,
    onLoadIntoExtractor: ((String, String) -> Unit)?,
    onRestoreVaultNotes: ((ParsedVaultArchive) -> Unit)? = null,
    onLoadIntoPatcher: (String) -> Unit,
    onNotify: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val c = CommandColors
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    val savingsPct = if (result.decompressedBytes > 0) {
        ((result.decompressedBytes - result.originalBytes).toDouble() / result.decompressedBytes.toDouble()) * 100.0
    } else 0.0

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = c.surface,
            border = BorderStroke(1.5.dp, c.borderStrong),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "ZLIB Archive Inspector",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = c.textPrimary
                )
                Text(
                    text = "${result.fileName} · ${result.originalBytes} B compressed → ${result.decompressedBytes} B (${"%.1f".format(savingsPct)}% ratio)",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = c.accent
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 120.dp, max = 260.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(c.surfaceInset)
                        .border(1.dp, c.border, RoundedCornerShape(10.dp))
                        .verticalScroll(rememberScrollState())
                        .padding(10.dp)
                ) {
                    Text(
                        text = result.textContent.take(12_000),
                        style = MaterialTheme.typography.labelSmall,
                        color = c.textPrimary
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val out = if (piiMaskEnabled) PiiMasker.mask(result.textContent).maskedText else result.textContent
                            clipboard.setText(AnnotatedString(out))
                            onNotify("Copied decompressed archive text.")
                        },
                        border = BorderStroke(1.dp, c.border),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Copy")
                    }
                    if (onLoadIntoExtractor != null) {
                        OutlinedButton(
                            onClick = {
                                onLoadIntoExtractor(result.fileName, result.textContent)
                                onDismiss()
                            },
                            border = BorderStroke(1.dp, c.accent),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Extract", color = c.accent)
                        }
                    } else {
                        OutlinedButton(
                            onClick = {
                                onLoadIntoPatcher(result.textContent)
                                onDismiss()
                            },
                            border = BorderStroke(1.dp, c.accent),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("To Patcher", color = c.accent)
                        }
                    }
                }
                if (onRestoreVaultNotes != null) {
                    val parsed = remember(result.textContent) {
                        IncidentBundleHelper.parseVaultArchiveText(result.textContent)
                    }
                    if (parsed.notes.isNotEmpty()) {
                        Button(
                            onClick = {
                                onRestoreVaultNotes(parsed)
                                onDismiss()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = c.safe, contentColor = c.bg),
                            modifier = Modifier.fillMaxWidth().testTag("zlib_restore_vault_button")
                        ) {
                            Text("Restore ${parsed.notes.size} Note(s) to Vault", fontWeight = FontWeight.Bold)
                        }
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) {
                        Text("Close", color = c.textSecondary)
                    }
                }
            }
        }
    }
}
