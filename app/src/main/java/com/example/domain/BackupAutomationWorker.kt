package com.example.domain

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.data.BackupAutomationStore
import com.example.model.BackupAutomationSettings
import com.example.model.BackupSchedule
import java.util.concurrent.TimeUnit

/**
 * Periodic WorkManager job executing automated encrypted-free (zero-secret) backups
 * to every enabled Cloud / Drive, USB / External Drive, or Local SAF backup target.
 */
class BackupAutomationWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val store = BackupAutomationStore(applicationContext)
        val targets = store.loadTargets().filter { it.enabled }
        if (targets.isEmpty()) return Result.success()

        val updatedTargets = store.loadTargets().toMutableList()
        targets.forEach { target ->
            val log = BackupAutomationStore.writeBackupToTarget(applicationContext, target)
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
        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "automated_cloud_usb_backup"

        fun applySchedule(context: Context, settings: BackupAutomationSettings) {
            val wm = WorkManager.getInstance(context)
            if (settings.schedule == BackupSchedule.MANUAL || settings.schedule.intervalHours <= 0L) {
                wm.cancelUniqueWork(WORK_NAME)
                return
            }
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(if (settings.wifiOnly) NetworkType.UNMETERED else NetworkType.NOT_REQUIRED)
                .build()
            val req = PeriodicWorkRequestBuilder<BackupAutomationWorker>(
                settings.schedule.intervalHours,
                TimeUnit.HOURS
            )
                .setConstraints(constraints)
                .build()
            wm.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, req)
        }
    }
}
