package com.example.domain

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.data.BackupAutomationStore
import com.example.model.BackupAutomationSettings
import com.example.model.BackupSchedule
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * Periodic & expedited WorkManager job executing automated encrypted-free (zero-secret) backups
 * to enabled Cloud / Drive, USB / External Drive, or Local SAF backup targets with retry backoff.
 */
class BackupAutomationWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val store = BackupAutomationStore(applicationContext)
        val settings = store.loadSettings()
        val targetFilter = inputData.getString(KEY_TARGET_ID)?.trim().orEmpty()
        val health = DeviceThermalGuard.inspectHealth(applicationContext)
        if (targetFilter.isEmpty() && health.shouldThrottleHeavyTasks && runAttemptCount < 2) {
            return Result.retry()
        }
        val allTargets = store.loadTargets()
        val targets = allTargets.filter { it.enabled && (targetFilter.isEmpty() || it.id == targetFilter) }
        if (targets.isEmpty()) return Result.success()

        val updatedTargets = allTargets.toMutableList()
        val passphrase = if (settings.encryptWithPassphrase) store.loadEncryptionPassphrase() else ""
        var anyFailed = false
        targets.forEach { target ->
            val log = BackupAutomationStore.writeBackupToTarget(
                context = applicationContext,
                target = target,
                retentionCount = settings.retentionCount,
                encryptionPassphrase = passphrase
            )
            if (!log.success) anyFailed = true
            store.appendHistory(log)
            val idx = updatedTargets.indexOfFirst { it.id == target.id }
            if (idx >= 0) {
                updatedTargets[idx] = updatedTargets[idx].copy(
                    lastRunAt = log.timestamp,
                    lastStatus = if (log.success) "OK · ${NetworkAndUsbDetector.formatBytes(log.sizeBytes)}" else "ERR: ${log.message.take(40)}",
                    lastSizeBytes = log.sizeBytes
                )
            }
        }
        store.saveTargets(updatedTargets)
        return if (anyFailed && runAttemptCount < 2) Result.retry() else Result.success()
    }

    companion object {
        private const val WORK_NAME = "automated_cloud_usb_backup"
        private const val IMMEDIATE_WORK_PREFIX = "immediate_backup_"
        const val KEY_TARGET_ID = "backup_target_id"

        fun applySchedule(context: Context, settings: BackupAutomationSettings) {
            val wm = runCatching { WorkManager.getInstance(context) }.getOrNull() ?: return
            if (settings.schedule == BackupSchedule.MANUAL || settings.schedule.intervalHours <= 0L) {
                wm.cancelUniqueWork(WORK_NAME)
                return
            }
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(if (settings.wifiOnly) NetworkType.UNMETERED else NetworkType.NOT_REQUIRED)
                .setRequiresCharging(settings.requiresCharging)
                .build()
            val req = PeriodicWorkRequestBuilder<BackupAutomationWorker>(
                settings.schedule.intervalHours,
                TimeUnit.HOURS
            )
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15L, TimeUnit.SECONDS)
                .build()
            wm.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, req)
        }

        fun enqueueImmediateBackup(context: Context, targetIdFilter: String? = null): UUID? {
            return runCatching {
                val wm = WorkManager.getInstance(context)
                val suffix = targetIdFilter?.takeIf { it.isNotBlank() } ?: "all"
                val req = OneTimeWorkRequestBuilder<BackupAutomationWorker>()
                    .setInputData(workDataOf(KEY_TARGET_ID to targetIdFilter.orEmpty()))
                    .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15L, TimeUnit.SECONDS)
                    .build()
                wm.enqueueUniqueWork("$IMMEDIATE_WORK_PREFIX$suffix", ExistingWorkPolicy.REPLACE, req)
                req.id
            }.getOrNull()
        }
    }
}
