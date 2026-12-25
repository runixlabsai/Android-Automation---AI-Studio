package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.ComponentStatus
import com.example.model.ProjectStatusSnapshot
import com.example.ui.theme.CommandColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProjectStatusSection(
    snapshot: ProjectStatusSnapshot?,
    statusMessage: String,
    onPickJsonClick: () -> Unit,
    onLoadBundledClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = CommandColors
    var showRoadmap by remember { mutableStateOf(false) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        CommandCardSurface {
            Text(
                text = stringResource(R.string.project_status_heading),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = c.textPrimary
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Load a local project-status.json snapshot or inspect the bundled edition.",
                style = MaterialTheme.typography.bodySmall,
                color = c.textSecondary
            )
            Spacer(modifier = Modifier.height(12.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onPickJsonClick,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = c.accent,
                        contentColor = c.onAccent
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("pick_status_json_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.UploadFile,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.select_status_json),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                    )
                }
                OutlinedButton(
                    onClick = onLoadBundledClick,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.5.dp, c.border),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = c.textPrimary),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("load_bundled_snapshot_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Description,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Bundled")
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = statusMessage,
                style = MaterialTheme.typography.labelSmall,
                color = c.textMuted
            )
        }

        if (snapshot != null) {
            snapshot.components.forEach { component ->
                ComponentSnapshotCard(component)
            }
            if (snapshot.milestones.isNotEmpty() || snapshot.nextSteps.isNotEmpty()) {
                CommandCardSurface {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable { showRoadmap = !showRoadmap },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Milestones & next steps",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = c.textPrimary
                        )
                        Icon(
                            imageVector = if (showRoadmap) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "Toggle milestones",
                            tint = c.accent
                        )
                    }
                    if (showRoadmap) {
                        Spacer(modifier = Modifier.height(8.dp))
                        snapshot.milestones.forEach { milestone ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 3.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = milestone.date,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = c.accent
                                )
                                Text(
                                    text = milestone.event,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = c.textSecondary,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        if (snapshot.nextSteps.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(10.dp))
                            snapshot.nextSteps.forEach { step ->
                                Text(
                                    text = "→ $step",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = c.textPrimary,
                                    modifier = Modifier.padding(vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ComponentSnapshotCard(component: ComponentStatus) {
    val c = CommandColors
    val tone = when (component.status.lowercase()) {
        "implemented", "tests_passing", "native_compose" -> BadgeTone.SAFE
        "preview", "scheduled", "planned" -> BadgeTone.WARN
        else -> BadgeTone.NEUTRAL
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(c.surfaceInset)
            .border(1.dp, c.border, RoundedCornerShape(12.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = component.displayName.replaceFirstChar { it.uppercase() },
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = c.textPrimary,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            StatusBadgePill(text = component.status, tone = tone)
        }
        if (component.nextAction.isNotBlank()) {
            Text(
                text = component.nextAction,
                style = MaterialTheme.typography.bodySmall,
                color = c.textSecondary
            )
        }
        if (component.extraNotes.isNotBlank()) {
            Text(
                text = component.extraNotes,
                style = MaterialTheme.typography.labelSmall,
                color = c.textMuted
            )
        }
    }
}
