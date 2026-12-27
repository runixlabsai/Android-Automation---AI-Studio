package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.NetworkCheck
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.FleetDoctorSweepReport
import com.example.ui.components.CommandCardSurface
import com.example.ui.components.HighContrastBadge
import com.example.ui.theme.CommandColors

/**
 * Modular card displaying a fleet-wide Connection Doctor sweep across all saved server profiles,
 * surfacing DNS/TCP failures, TLS certificate expiration windows, and SPKI pin mismatches.
 */
@Composable
fun FleetConnectionDoctorCard(
    profileCount: Int,
    sweepReport: FleetDoctorSweepReport?,
    isBusy: Boolean,
    onRunSweep: () -> Unit
) {
    val c = CommandColors
    CommandCardSurface(
        accentColor = when {
            sweepReport == null -> c.accent
            sweepReport.failingCount > 0 -> c.risk
            sweepReport.warningCertCount > 0 -> c.warn
            else -> c.safe
        },
        modifier = Modifier.testTag("evo_fleet_doctor_card")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.NetworkCheck, contentDescription = null, tint = c.accent)
                    Column {
                        Text(
                            "Fleet Connection Doctor & Cert Sweep",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = c.textPrimary
                        )
                        Text(
                            "Checks DNS, TCP, TLS expiry & SPKI pins across $profileCount saved profile(s).",
                            style = MaterialTheme.typography.labelSmall,
                            color = c.textMuted
                        )
                    }
                }
                sweepReport?.let { r ->
                    HighContrastBadge(
                        r.summaryBadge,
                        c.surfaceElevated,
                        if (r.failingCount > 0) c.risk else if (r.warningCertCount > 0) c.warn else c.safe
                    )
                }
            }

            OutlinedButton(
                onClick = onRunSweep,
                enabled = !isBusy && profileCount > 0,
                border = BorderStroke(1.dp, c.accent),
                modifier = Modifier.testTag("evo_fleet_doctor_sweep_button")
            ) {
                Text("Sweep All Fleet Profiles", color = c.accent)
            }

            sweepReport?.let { r ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(c.bg)
                        .border(1.dp, if (r.failingCount > 0) c.risk else if (r.warningCertCount > 0) c.warn else c.safe, RoundedCornerShape(8.dp))
                        .padding(8.dp)
                        .testTag("evo_fleet_doctor_results"),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    r.results.forEach { nr ->
                        val certNote = nr.report.tlsCertInfo?.let { cert ->
                            when {
                                cert.expired -> " · CERT EXPIRED"
                                cert.pinMatchesConfigured == false -> " · PIN MISMATCH"
                                cert.needsRotation -> " · Rotate ${cert.daysRemaining}d"
                                else -> " · TLS ${cert.daysRemaining}d"
                            }
                        }.orEmpty()
                        Text(
                            "${if (nr.report.overallOk) "✓" else "✗"} ${nr.label} (${nr.host}:${nr.port}) — ${nr.report.headline}$certNote",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = when {
                                !nr.report.overallOk -> c.risk
                                nr.report.tlsCertInfo?.needsRotation == true -> c.warn
                                else -> c.textSecondary
                            }
                        )
                    }
                }
            }
        }
    }
}
