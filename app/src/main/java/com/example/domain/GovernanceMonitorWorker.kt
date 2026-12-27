package com.example.domain

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.MainActivity
import com.example.R
import com.example.data.ServerCommanderClient
import com.example.data.ServerConfigStore
import com.example.widget.CommandCenterWidgetProvider
import java.util.concurrent.TimeUnit

/**
 * Periodic WorkManager monitor (15-min minimum) checking the active Tailscale Server Commander
 * host for pending approvals or reachability drops, updating the home widget and posting a
 * notification when POST_NOTIFICATIONS permission is granted.
 */
class GovernanceMonitorWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val store = ServerConfigStore(applicationContext)
        val cfg = store.load()
        if (!cfg.isConfigured) {
            return Result.success()
        }

        val health = DeviceThermalGuard.inspectHealth(applicationContext)
        val client = ServerCommanderClient()
        val pendingResult = client.fetchPendingRequests(cfg)
        val pendingCount = pendingResult.getOrNull()?.size
        val hostLabel = cfg.host.ifBlank { "Tailscale" }

        // Check backup staleness & saved baseline drift on active host (skip drift probe when throttled)
        val backupStore = com.example.data.BackupAutomationStore(applicationContext)
        val enabledTargets = backupStore.loadTargets().filter { it.enabled }
        val staleBackup = enabledTargets.isNotEmpty() && (
            backupStore.loadHistory().firstOrNull()?.let { latest -> !latest.success } ?: true
        )

        var driftCount = 0
        if (!health.shouldThrottleHeavyTasks) {
            val baselines = store.loadBaselines()
            baselines["git-status"]?.let { base ->
                val currentDiag = client.runDiagnostic(cfg, com.example.model.AllowlistedCommand.GIT_STATUS).getOrNull()
                if (currentDiag != null && currentDiag.stdout != base.stdoutSnapshot) {
                    driftCount++
                }
            }
        }

        // Persist daily signed Merkle audit checkpoint (lightweight SHA-256)
        runCatching {
            val auditStore = com.example.data.SignedAuditLogStore(applicationContext)
            val records = auditStore.loadAll()
            val verification = auditStore.verifyChain()
            val merkleSummary = MerkleAuditProofEngine.summarize(records, verification)
            com.example.data.MerkleCheckpointStore(applicationContext).recordCheckpoint(merkleSummary)
        }

        // Fleet TLS cert expiry & pin drift sweep (skipped when thermal/battery throttled)
        var certAlertMessage: String? = null
        var certWidgetSuffix = ""
        if (!health.shouldThrottleHeavyTasks) {
            val tlsProfiles = store.loadProfiles().filter {
                it.useTls || it.spkiPinsCsv.isNotBlank() || it.customCaPem.isNotBlank() || TailscaleSecurity.isTailscaleMagicDns(it.host)
            }
            val activeAsProfile = if (tlsProfiles.isEmpty() && cfg.effectiveUseTls) {
                listOf(
                    com.example.model.ServerProfile(
                        id = "active",
                        label = hostLabel,
                        host = cfg.host,
                        port = cfg.port,
                        useTls = cfg.useTls,
                        customCaPem = cfg.customCaPem,
                        spkiPinsCsv = cfg.spkiPinsCsv,
                        clientCertAlias = cfg.clientCertAlias
                    )
                )
            } else tlsProfiles

            if (activeAsProfile.isNotEmpty()) {
                val sweep = runCatching { FleetConnectionDoctor.diagnoseAll(activeAsProfile, timeoutMs = 1_500) }.getOrNull()
                if (sweep != null) {
                    certWidgetSuffix = sweep.widgetCertSuffix
                    val urgent = sweep.results.firstOrNull {
                        it.report.tlsCertInfo?.expired == true || it.report.tlsCertInfo?.pinMatchesConfigured == false
                    }
                    val rotating = sweep.results.firstOrNull { it.report.tlsCertInfo?.needsRotation == true }
                    certAlertMessage = when {
                        urgent != null -> "${urgent.label}: ${urgent.report.headline}"
                        rotating != null -> "${rotating.label}: TLS cert rotates in ${rotating.report.tlsCertInfo?.daysRemaining}d"
                        else -> null
                    }
                }
            }
        }

        // Save lightweight widget summary
        val prefs = applicationContext.getSharedPreferences(WIDGET_PREFS, Context.MODE_PRIVATE)
        val statusSuffix = buildList {
            if (driftCount > 0) add("Drift:$driftCount")
            if (staleBackup) add("BackupDue")
            if (certWidgetSuffix.isNotBlank()) add(certWidgetSuffix)
            if (health.shouldThrottleHeavyTasks) add("Throttled")
        }.joinToString(" · ")
        val baseSummary = if (pendingCount != null) "$hostLabel · $pendingCount pending" else "$hostLabel · Unreachable"
        val summary = if (statusSuffix.isNotBlank()) "$baseSummary · $statusSuffix" else baseSummary
        prefs.edit().putString(KEY_WIDGET_SUMMARY, summary).apply()
        CommandCenterWidgetProvider.refreshAllWidgets(applicationContext)

        if (pendingCount != null && pendingCount > 0) {
            postAlert(
                title = "Approval Required ($pendingCount)",
                body = "$hostLabel has $pendingCount terminal request(s) waiting for local review."
            )
        } else if (certAlertMessage != null) {
            postAlert(
                title = "TLS Certificate Attention",
                body = certAlertMessage
            )
        } else if (driftCount > 0) {
            postAlert(
                title = "Posture Drift Detected",
                body = "$hostLabel `status` output drifted from saved baseline."
            )
        } else if (pendingResult.isFailure) {
            postAlert(
                title = "Tailscale Host Unreachable",
                body = "Could not reach $hostLabel during scheduled governance check."
            )
        }
        return Result.success()
    }

    private fun postAlert(title: String, body: String) {
        ensureChannel(applicationContext)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val intent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            applicationContext,
            101,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notif = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_tile_command)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        NotificationManagerCompat.from(applicationContext).notify(NOTIF_ID, notif)
    }

    companion object {
        const val CHANNEL_ID = "governance_alerts"
        const val WIDGET_PREFS = "android_automation_widget_state"
        const val KEY_WIDGET_SUMMARY = "summary_text"
        private const val WORK_NAME = "governance_tailscale_monitor"
        private const val NOTIF_ID = 4201

        fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val mgr = context.getSystemService(NotificationManager::class.java) ?: return
                val ch = NotificationChannel(
                    CHANNEL_ID,
                    context.getString(R.string.notif_channel_governance),
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = context.getString(R.string.notif_channel_governance_desc)
                }
                mgr.createNotificationChannel(ch)
            }
        }

        fun setScheduled(context: Context, enabled: Boolean) {
            val wm = WorkManager.getInstance(context)
            if (!enabled) {
                wm.cancelUniqueWork(WORK_NAME)
                return
            }
            ensureChannel(context)
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val req = PeriodicWorkRequestBuilder<GovernanceMonitorWorker>(15, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .build()
            wm.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, req)
        }
    }
}
