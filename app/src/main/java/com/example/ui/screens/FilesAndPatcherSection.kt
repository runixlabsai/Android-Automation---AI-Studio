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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.TailscaleSecurity
import com.example.model.DiffKind
import com.example.model.DiffLine
import com.example.model.PatchResult
import com.example.model.ReplacementPair
import com.example.ui.components.BadgeTone
import com.example.ui.components.CommandCardSurface
import com.example.ui.components.StatusBadgePill
import com.example.ui.components.StepHeader
import com.example.ui.theme.CommandColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FilesAndPatcherSection(
    isLiveConnected: Boolean,
    workspacePath: String,
    workspaceContent: String,
    workspaceStatus: String,
    hasUnsavedPreviewChanges: Boolean,
    replacements: List<ReplacementPair>,
    lastPatchResult: PatchResult?,
    diffLines: List<DiffLine>,
    onPathChange: (String) -> Unit,
    onLoadServerFile: () -> Unit,
    onPickLocalFile: () -> Unit,
    onExportFile: () -> Unit,
    onRevertPreview: () -> Unit,
    onAddReplacement: () -> Unit,
    onRemoveReplacement: (Int) -> Unit,
    onUpdateReplacement: (Int, String?, String?) -> Unit,
    onApplyPatch: () -> Unit,
    onStageFindingFix: ((String, String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val c = CommandColors
    val pathError = TailscaleSecurity.validateRelativeWorkspacePath(workspacePath)
    val parsedFindings = androidx.compose.runtime.remember(workspaceContent) {
        if (com.example.domain.SecurityFindingsParser.looksLikeSecurityOutput(workspaceContent)) {
            com.example.domain.SecurityFindingsParser.parseFindings(workspaceContent)
        } else emptyList()
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        CommandCardSurface(accentColor = if (pathError != null) c.risk else null, highlightBorder = pathError == null) {
            StepHeader(
                stepNumber = "1",
                title = "Select workspace file",
                subtitle = "Secrets, .git & traversal paths are blocked.",
                badge = {
                    StatusBadgePill(
                        text = if (pathError == null) "PATH SAFE" else "BLOCKED",
                        tone = if (pathError == null) BadgeTone.SAFE else BadgeTone.RISK
                    )
                }
            )
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedTextField(
                value = workspacePath,
                onValueChange = onPathChange,
                label = { Text("Relative file path") },
                isError = pathError != null,
                supportingText = {
                    if (pathError != null) Text(pathError, color = c.risk)
                },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("workspace_path_input")
            )
            Spacer(modifier = Modifier.height(6.dp))
            androidx.compose.foundation.lazy.LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val quickPaths = listOf("README.md", "package.json", "Dockerfile", "docker-compose.yml", "sarif.json", "sbom.cdx.json")
                items(quickPaths.size) { idx ->
                    val qp = quickPaths[idx]
                    androidx.compose.material3.FilterChip(
                        selected = workspacePath == qp,
                        onClick = { onPathChange(qp) },
                        label = { Text(qp) }
                    )
                }
            }
            if (parsedFindings.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(c.surfaceInset)
                        .border(1.dp, c.warn, RoundedCornerShape(8.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Parsed ${parsedFindings.size} SARIF / CVE / SBOM Finding(s)",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = c.warn,
                        modifier = Modifier.testTag("files_parsed_findings_header")
                    )
                    parsedFindings.take(6).forEach { f ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "[${f.severity.label}] ${f.ruleOrCve} · ${f.filePath}",
                                style = MaterialTheme.typography.labelSmall,
                                color = c.textPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            if (f.remediation.isNotBlank() && onStageFindingFix != null) {
                                androidx.compose.material3.TextButton(
                                    onClick = { onStageFindingFix(f.snippet.ifBlank { f.ruleOrCve }, f.remediation) }
                                ) {
                                    Text("Stage Fix", color = c.accent)
                                }
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onLoadServerFile,
                    enabled = pathError == null,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = c.accent,
                        contentColor = c.onAccent
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("read_server_file_button")
                ) {
                    Text(
                        text = if (isLiveConnected) "Read from server" else "Verify path",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                    )
                }
                OutlinedButton(
                    onClick = onPickLocalFile,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.5.dp, c.border),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = c.textPrimary),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("pick_local_text_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.FolderOpen,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Local file")
                }
                if (workspaceContent.isNotEmpty()) {
                    OutlinedButton(
                        onClick = onExportFile,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, c.accent),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = c.accent),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("export_file_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Save,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Export")
                    }
                }
                if (hasUnsavedPreviewChanges) {
                    OutlinedButton(
                        onClick = onRevertPreview,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.5.dp, c.warn),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = c.warn),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("revert_preview_button")
                    ) {
                        Text("Revert")
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = workspaceStatus,
                style = MaterialTheme.typography.labelSmall,
                color = c.textMuted
            )

            if (workspaceContent.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(c.surfaceInset)
                        .border(1.dp, c.border, RoundedCornerShape(8.dp))
                        .padding(10.dp)
                ) {
                    Text(
                        text = workspaceContent.take(1200) + if (workspaceContent.length > 1200) "\n…(truncated preview)" else "",
                        style = MaterialTheme.typography.labelMedium,
                        color = c.textPrimary
                    )
                }
            }
        }

        CommandCardSurface {
            StepHeader(
                stepNumber = "2",
                title = "Exact replacements (${replacements.size})",
                subtitle = "Every FIND block must match exactly once.",
                badge = {
                    OutlinedButton(
                        onClick = onAddReplacement,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, c.accent),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Add,
                            contentDescription = null,
                            tint = c.accent,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Add", color = c.accent)
                    }
                }
            )
            Spacer(modifier = Modifier.height(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                replacements.forEachIndexed { idx, pair ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(c.surfaceInset)
                            .border(1.dp, c.border, RoundedCornerShape(10.dp))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StatusBadgePill("RULE #${idx + 1}", BadgeTone.ACCENT)
                            IconButton(
                                onClick = { onRemoveReplacement(pair.id) }
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = "Remove rule ${idx + 1}",
                                    tint = c.textMuted,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        OutlinedTextField(
                            value = pair.originalText,
                            onValueChange = { onUpdateReplacement(pair.id, it, null) },
                            label = { Text("FIND (exact unique text)") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = pair.replacementText,
                            onValueChange = { onUpdateReplacement(pair.id, null, it) },
                            label = { Text("REPLACE WITH") },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            Button(
                onClick = onApplyPatch,
                enabled = pathError == null && workspaceContent.isNotEmpty(),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = c.accent,
                    contentColor = c.onAccent
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("apply_patch_button")
            ) {
                Text(
                    text = if (isLiveConnected) "3. Validate & apply to server" else "3. Validate & preview patch",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                )
            }

            if (diffLines.isNotEmpty()) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "Before / After diff",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = c.textPrimary
                )
                Spacer(modifier = Modifier.height(6.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(c.surfaceInset)
                        .border(1.dp, c.border, RoundedCornerShape(8.dp))
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    diffLines.forEach { line ->
                        val (prefix, bg, fg) = when (line.kind) {
                            DiffKind.REMOVED -> Triple("- ", c.riskContainer, c.risk)
                            DiffKind.ADDED -> Triple("+ ", c.safeContainer, c.safe)
                            DiffKind.CONTEXT -> Triple("  ", c.surfaceInset, c.textMuted)
                        }
                        Text(
                            text = "${line.lineNumber?.toString()?.padStart(3) ?: "   "} $prefix${line.text}",
                            style = MaterialTheme.typography.labelSmall,
                            color = fg,
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(bg)
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            if (lastPatchResult != null && !lastPatchResult.success) {
                Spacer(modifier = Modifier.height(10.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(c.riskContainer)
                        .border(1.5.dp, c.risk, RoundedCornerShape(8.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    lastPatchResult.problems.forEach { problem ->
                        Text(
                            text = "Rule #${problem.index + 1}: ${problem.message}",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                            color = c.risk
                        )
                        if (problem.contextLines.isNotBlank()) {
                            Text(
                                text = problem.contextLines,
                                style = MaterialTheme.typography.labelSmall,
                                color = c.textSecondary
                            )
                        }
                    }
                }
            }
        }
    }
}
