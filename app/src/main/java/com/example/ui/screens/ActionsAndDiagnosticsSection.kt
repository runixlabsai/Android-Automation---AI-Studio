package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.PiiMasker
import com.example.model.AllowlistedCommand
import com.example.model.DiagnosticOutput
import com.example.ui.components.BadgeTone
import com.example.ui.components.CommandCardSurface
import com.example.ui.components.StatusBadgePill
import com.example.ui.components.StepHeader
import com.example.ui.theme.CommandColors

@Composable
fun ActionsAndDiagnosticsSection(
    isLiveConnected: Boolean,
    lsRelativePath: String,
    piiMaskEnabled: Boolean = true,
    onLsPathChange: (String) -> Unit,
    lastDiagnostic: DiagnosticOutput?,
    onRunCommand: (AllowlistedCommand) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = CommandColors
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    val commandPairs = AllowlistedCommand.entries.chunked(2)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        CommandCardSurface(highlightBorder = true) {
            StepHeader(
                stepNumber = "1",
                title = "Run safe diagnostics",
                subtitle = "Fixed allowlist only — no shell parsing.",
                badge = {
                    StatusBadgePill(
                        text = if (isLiveConnected) "LIVE" else "CONNECT",
                        tone = if (isLiveConnected) BadgeTone.SAFE else BadgeTone.WARN
                    )
                }
            )
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedTextField(
                value = lsRelativePath,
                onValueChange = onLsPathChange,
                label = { Text("Folder path (for 'ls' only)") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ls_path_input")
            )
            Spacer(modifier = Modifier.height(14.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                commandPairs.forEach { rowCommands ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowCommands.forEach { cmd ->
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 58.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(c.surfaceElevated)
                                    .border(
                                        1.5.dp,
                                        if (isLiveConnected) c.accent.copy(alpha = 0.65f) else c.border,
                                        RoundedCornerShape(10.dp)
                                    )
                                    .clickable {
                                        if (isLiveConnected) onRunCommand(cmd) else onOpenSettings()
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                                    .testTag("diag_${cmd.wireName}"),
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = cmd.wireName,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = if (isLiveConnected) c.accent else c.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = cmd.description,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = c.textMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        CommandCardSurface(accentColor = if (lastDiagnostic != null) c.accent else null) {
            StepHeader(
                stepNumber = "2",
                title = "Diagnostic output",
                subtitle = if (lastDiagnostic != null) {
                    "${lastDiagnostic.command} · exit ${lastDiagnostic.exitCode ?: "?"}"
                } else {
                    "Select any check above to inspect results."
                },
                badge = if (lastDiagnostic != null) {
                    {
                        IconButton(
                            onClick = {
                                val text = buildString {
                                    if (lastDiagnostic.stdout.isNotBlank()) append(lastDiagnostic.stdout)
                                    if (lastDiagnostic.stderr.isNotBlank()) {
                                        if (isNotEmpty()) append("\n")
                                        append(lastDiagnostic.stderr)
                                    }
                                }
                                val finalCopy = if (piiMaskEnabled) PiiMasker.mask(text).maskedText else text
                                clipboard.setText(AnnotatedString(finalCopy))
                            },
                            modifier = Modifier.testTag("copy_diag_output_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ContentCopy,
                                contentDescription = "Copy diagnostic output",
                                tint = c.accent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                } else null
            )
            Spacer(modifier = Modifier.height(10.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(c.surfaceInset)
                    .border(1.dp, c.border, RoundedCornerShape(10.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (lastDiagnostic == null) {
                    Text(
                        text = if (isLiveConnected) {
                            "$ ready — tap any diagnostic button above."
                        } else {
                            "$ preview mode — connect your Tailscale server to execute live checks."
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = c.textMuted
                    )
                } else {
                    if (lastDiagnostic.stdout.isNotBlank()) {
                        Text(
                            text = lastDiagnostic.stdout.trimEnd(),
                            style = MaterialTheme.typography.labelMedium,
                            color = c.textPrimary
                        )
                    }
                    if (lastDiagnostic.stderr.isNotBlank()) {
                        Text(
                            text = lastDiagnostic.stderr.trimEnd(),
                            style = MaterialTheme.typography.labelMedium,
                            color = c.risk
                        )
                    }
                    if (lastDiagnostic.stdout.isBlank() && lastDiagnostic.stderr.isBlank()) {
                        Text(
                            text = "(no output)",
                            style = MaterialTheme.typography.labelSmall,
                            color = c.textMuted
                        )
                    }
                }
            }
        }
    }
}
