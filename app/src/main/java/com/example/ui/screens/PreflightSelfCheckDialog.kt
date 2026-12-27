package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.domain.PreflightReport
import com.example.domain.PreflightStatus
import com.example.ui.components.BadgeTone
import com.example.ui.components.StatusBadgePill
import com.example.ui.rememberClipboardCopier
import com.example.ui.theme.CommandColors

@Composable
fun PreflightSelfCheckDialog(
    report: PreflightReport?,
    isRunning: Boolean,
    onRunChecks: () -> Unit,
    onNotify: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val c = CommandColors
    val copyToClipboard = rememberClipboardCopier()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 24.dp),
            shape = RoundedCornerShape(14.dp),
            color = c.surface,
            border = BorderStroke(1.dp, c.border)
        ) {
            Column(
                modifier = Modifier
                    .padding(16.dp)
                    .heightIn(max = 640.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.VerifiedUser,
                            contentDescription = null,
                            tint = c.accent,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = stringResource(R.string.preflight_title),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = c.textPrimary
                        )
                    }
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("preflight_close_button")
                    ) {
                        Text("Close", color = c.textSecondary)
                    }
                }

                if (report != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        StatusBadgePill("${report.passedCount} PASS", BadgeTone.SAFE)
                        if (report.warnCount > 0) StatusBadgePill("${report.warnCount} WARN", BadgeTone.WARN)
                        if (report.failCount > 0) StatusBadgePill("${report.failCount} FAIL", BadgeTone.RISK)
                        StatusBadgePill("${report.totalDurationMs}ms", BadgeTone.NEUTRAL)
                    }
                }

                if (isRunning) {
                    val runningCd = stringResource(R.string.preflight_running_cd)
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics { contentDescription = runningCd },
                        color = c.accent,
                        trackColor = c.bg
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (report == null && !isRunning) {
                        Text(
                            text = "Run live checks for Keystore AES-256-GCM, ECDSA signing, persisted audit chain integrity, signed backups, TLS policy, WorkManager, Bluetooth/NFC radios, and endpoint reachability.",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textMuted
                        )
                    } else {
                        report?.checks?.forEach { check ->
                            val tone = when (check.status) {
                                PreflightStatus.PASS -> BadgeTone.SAFE
                                PreflightStatus.WARN -> BadgeTone.WARN
                                PreflightStatus.FAIL -> BadgeTone.RISK
                            }
                            val borderColor = when (check.status) {
                                PreflightStatus.PASS -> c.border
                                PreflightStatus.WARN -> c.warn.copy(alpha = 0.6f)
                                PreflightStatus.FAIL -> c.risk.copy(alpha = 0.8f)
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(c.surfaceElevated)
                                    .border(1.dp, borderColor, RoundedCornerShape(10.dp))
                                    .semantics(mergeDescendants = true) {}
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = check.title,
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = c.textPrimary,
                                        modifier = Modifier.weight(1f)
                                    )
                                    StatusBadgePill(check.status.label, tone)
                                }
                                Text(
                                    text = check.detail,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                    color = c.textSecondary
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            if (report != null) {
                                copyToClipboard(report.toPlainTextReport())
                                onNotify("Copied zero-PII Preflight report.")
                            }
                        },
                        enabled = report != null,
                        border = BorderStroke(1.dp, c.border),
                        modifier = Modifier.testTag("preflight_copy_button")
                    ) {
                        Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.size(6.dp))
                        Text("Copy")
                    }
                    Button(
                        onClick = onRunChecks,
                        enabled = !isRunning,
                        colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("preflight_run_button")
                    ) {
                        Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(if (isRunning) "Running Checks..." else "Re-run Checks", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
