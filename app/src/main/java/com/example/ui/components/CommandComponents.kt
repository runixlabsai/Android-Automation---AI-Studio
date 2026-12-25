package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.CommandCardItem
import com.example.ui.theme.CommandColors
import com.example.ui.theme.VisualVariation
import com.example.ui.theme.paletteFor

enum class BadgeTone { NEUTRAL, WARN, SAFE, RISK, ACCENT }

@Composable
fun StatusBadgePill(
    text: String,
    tone: BadgeTone,
    modifier: Modifier = Modifier
) {
    val c = CommandColors
    val (bg, fg, border) = when (tone) {
        BadgeTone.WARN -> Triple(c.warnContainer, c.warn, c.warn.copy(alpha = 0.75f))
        BadgeTone.SAFE -> Triple(c.safeContainer, c.safe, c.safe.copy(alpha = 0.75f))
        BadgeTone.RISK -> Triple(c.riskContainer, c.risk, c.risk.copy(alpha = 0.85f))
        BadgeTone.ACCENT -> Triple(c.accentSoft, c.accent, c.accent)
        BadgeTone.NEUTRAL -> Triple(c.surfaceInset, c.textSecondary, c.border)
    }
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(fg)
        )
        Text(
            text = text.uppercase(),
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun HighContrastBadge(
    text: String,
    backgroundColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(backgroundColor)
            .border(1.dp, contentColor.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
            .padding(horizontal = 7.dp, vertical = 3.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun HighContrastBadge(
    text: String,
    backgroundColor: androidx.compose.ui.graphics.Color,
    contentColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(backgroundColor)
            .border(1.dp, contentColor.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
            .padding(horizontal = 7.dp, vertical = 3.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = contentColor,
            maxLines = 1
        )
    }
}

@Composable
fun CommandCardSurface(
    modifier: Modifier = Modifier,
    highlightBorder: Boolean = false,
    accentColor: Color? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val c = CommandColors
    val borderColor = accentColor ?: if (highlightBorder) c.borderStrong else c.border
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = c.surface,
        border = BorderStroke(if (highlightBorder || accentColor != null) 1.5.dp else 1.dp, borderColor)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            content = content
        )
    }
}

@Composable
fun StepHeader(
    stepNumber: String,
    title: String,
    subtitle: String? = null,
    badge: @Composable (() -> Unit)? = null
) {
    val c = CommandColors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(c.accent),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stepNumber,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = c.onAccent
                )
            }
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = c.textPrimary
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textMuted
                    )
                }
            }
        }
        badge?.invoke()
    }
}

@Composable
fun VariationQuickStrip(
    selected: VisualVariation,
    onSelect: (VisualVariation) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = CommandColors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "STYLE",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = c.textMuted,
            modifier = Modifier.padding(end = 2.dp)
        )
        VisualVariation.entries.forEach { variation ->
            val swatch = paletteFor(variation)
            val isSelected = variation == selected
            Row(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (isSelected) swatch.accent else c.surface)
                    .border(
                        width = if (isSelected) 1.5.dp else 1.dp,
                        color = if (isSelected) swatch.accent else c.border,
                        shape = RoundedCornerShape(10.dp)
                    )
                    .clickable { onSelect(variation) }
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .testTag("quick_style_${variation.id}"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(if (isSelected) swatch.onAccent else swatch.accent)
                )
                Text(
                    text = variation.displayName.substringAfterLast(' '),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = if (isSelected) swatch.onAccent else c.textPrimary,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
fun CommandHeroSummaryCard(
    isLiveConnected: Boolean,
    serverUrl: String?,
    localTailscaleIp: String?,
    pendingCount: Int,
    onPrimaryAction: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = CommandColors
    CommandCardSurface(
        modifier = modifier,
        highlightBorder = true
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            StatusBadgePill(
                text = if (isLiveConnected) "LIVE SERVER" else "PREVIEW MODE",
                tone = if (isLiveConnected) BadgeTone.SAFE else BadgeTone.WARN
            )
            StatusBadgePill(
                text = "v1.3.0-ai-studio",
                tone = BadgeTone.ACCENT
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = if (isLiveConnected) "Connected to Termux" else "Ready to connect or preview",
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
            color = c.textPrimary
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = if (isLiveConnected && !serverUrl.isNullOrBlank()) {
                "Active endpoint: $serverUrl"
            } else {
                "Explore all tools safely offline. Connect your Tailscale server anytime to run live commands."
            },
            style = MaterialTheme.typography.bodySmall,
            color = c.textSecondary
        )
        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MiniKpiTile(
                label = "MODE",
                value = if (isLiveConnected) "LIVE" else "SIM",
                valueColor = if (isLiveConnected) c.safe else c.warn,
                modifier = Modifier.weight(1f)
            )
            MiniKpiTile(
                label = "TAILNET",
                value = if (localTailscaleIp != null) "ON" else "OFF",
                valueColor = if (localTailscaleIp != null) c.safe else c.textMuted,
                modifier = Modifier.weight(1f)
            )
            MiniKpiTile(
                label = "QUEUE",
                value = pendingCount.toString(),
                valueColor = if (pendingCount > 0) c.warn else c.accent,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(14.dp))
        Button(
            onClick = onPrimaryAction,
            shape = RoundedCornerShape(10.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = c.accent,
                contentColor = c.onAccent
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("hero_primary_cta")
        ) {
            Icon(
                imageVector = if (isLiveConnected) Icons.Rounded.Refresh else Icons.Rounded.PowerSettingsNew,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (isLiveConnected) "Refresh server status" else "Connect Tailscale server",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
            )
        }
    }
}

@Composable
private fun MiniKpiTile(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    val c = CommandColors
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(c.surfaceInset)
            .border(1.dp, c.border, RoundedCornerShape(10.dp))
            .padding(vertical = 10.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = c.textMuted,
            maxLines = 1
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = valueColor,
            maxLines = 1
        )
    }
}

@Composable
fun QuickCapabilityGrid(
    pendingCount: Int,
    onOpenDiagnostics: () -> Unit,
    onOpenApprovals: () -> Unit,
    onOpenFiles: () -> Unit,
    onPickStatusJson: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            QuickTile(
                icon = Icons.Outlined.PlayArrow,
                title = "Diagnostics",
                subtitle = "8 safe checks",
                onClick = onOpenDiagnostics,
                modifier = Modifier.weight(1f),
                testTag = "quick_tile_diagnostics"
            )
            QuickTile(
                icon = Icons.Outlined.Shield,
                title = "Approvals",
                subtitle = if (pendingCount > 0) "$pendingCount pending" else "Risk gate",
                highlight = pendingCount > 0,
                onClick = onOpenApprovals,
                modifier = Modifier.weight(1f),
                testTag = "quick_tile_approvals"
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            QuickTile(
                icon = Icons.Outlined.Folder,
                title = "File Patcher",
                subtitle = "Exact edits",
                onClick = onOpenFiles,
                modifier = Modifier.weight(1f),
                testTag = "quick_tile_files"
            )
            QuickTile(
                icon = Icons.Outlined.Description,
                title = "Status JSON",
                subtitle = "Load snapshot",
                onClick = onPickStatusJson,
                modifier = Modifier.weight(1f),
                testTag = "quick_tile_status_json"
            )
        }
    }
}

@Composable
private fun QuickTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
    highlight: Boolean = false
) {
    val c = CommandColors
    Row(
        modifier = modifier
            .heightIn(min = 68.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (highlight) c.warnContainer else c.surface)
            .border(
                width = if (highlight) 1.5.dp else 1.dp,
                color = if (highlight) c.warn else c.border,
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(if (highlight) c.warn else c.accentSoft),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (highlight) c.bg else c.accent,
                modifier = Modifier.size(20.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = c.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = if (highlight) c.warn else c.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun ExpandableCommandCard(
    item: CommandCardItem,
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = CommandColors
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "chevron_rotation"
    )
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = c.surface,
        border = BorderStroke(
            width = if (expanded) 1.5.dp else 1.dp,
            color = if (expanded) c.accent else c.border
        )
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .clickable(onClick = onToggle)
                    .padding(horizontal = 14.dp, vertical = 12.dp)
                    .testTag("card_toggle_${item.id}"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = c.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = item.status,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (expanded) c.accent else c.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = "Toggle details for ${item.title}",
                    tint = if (expanded) c.accent else c.textSecondary,
                    modifier = Modifier
                        .size(22.dp)
                        .rotate(rotation)
                )
            }
            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(spring(stiffness = Spring.StiffnessMediumLow)) + fadeIn(),
                exit = shrinkVertically(spring(stiffness = Spring.StiffnessMediumLow)) + fadeOut()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 12.dp, bottom = 12.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(c.surfaceInset)
                        .border(1.dp, c.border, RoundedCornerShape(8.dp))
                        .padding(12.dp)
                ) {
                    Text(
                        text = item.detail.ifBlank { "No entries recorded yet." },
                        style = if (item.isActivityLog) {
                            MaterialTheme.typography.labelMedium
                        } else {
                            MaterialTheme.typography.bodySmall
                        },
                        color = c.textSecondary
                    )
                }
            }
        }
    }
}
