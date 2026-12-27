package com.example.domain

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.data.EncryptedVectorIndexStats
import com.example.data.EncryptedVectorIndexStore
import com.example.data.OfflineVaultCacheStore
import com.example.data.SignedAuditLogStore
import java.util.concurrent.TimeUnit

data class VectorSyncOutcome(
    val deferredForHealth: Boolean,
    val deferralReason: String? = null,
    val stats: EncryptedVectorIndexStats? = null
)

/**
 * Battery- and thermal-aware periodic WorkManager task that incrementally updates
 * [EncryptedVectorIndexStore] from the encrypted [OfflineVaultCacheStore] snapshot
 * and recent [SignedAuditLogStore] entries.
 */
class VectorIndexSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val outcome = runSync(applicationContext)
        return if (outcome.deferredForHealth) Result.retry() else Result.success()
    }

    companion object {
        const val PREFS_NAME = "android_automation_vector_sync_prefs"
        const val KEY_ENABLED = "auto_sync_enabled"
        const val KEY_LAST_STATUS = "last_sync_status"
        const val KEY_LAST_SYNC_MS = "last_sync_ms"
        const val WORK_NAME = "encrypted_vector_auto_sync"
        private const val ONE_TIME_WORK_NAME = "encrypted_vector_sync_now"

        fun isAutoSyncEnabled(context: Context): Boolean =
            context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY_ENABLED, false)

        fun lastSyncStatus(context: Context): String =
            context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_LAST_STATUS, "").orEmpty()

        fun runSync(context: Context, forceIgnoreThrottle: Boolean = false): VectorSyncOutcome {
            val appCtx = context.applicationContext
            val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val health = DeviceThermalGuard.inspectHealth(appCtx)
            if (!forceIgnoreThrottle && health.shouldThrottleHeavyTasks) {
                val msg = "Deferred vector sync: ${health.reason}"
                prefs.edit().putString(KEY_LAST_STATUS, msg).apply()
                return VectorSyncOutcome(deferredForHealth = true, deferralReason = health.reason)
            }

            val snapshot = OfflineVaultCacheStore(appCtx).loadSnapshot()
            val audits = SignedAuditLogStore(appCtx).loadRecentAuditEntries(60)
            val items = buildList {
                snapshot.notes.forEach { n ->
                    add(Triple("note_${n.id}", "Note", n.title to n.body))
                }
                snapshot.graphNodes.forEach { g ->
                    add(Triple("node_${g.id}", "Graph", g.label to g.description))
                }
                snapshot.playbooks.forEach { p ->
                    val stepText = p.stepLabels.joinToString("; ")
                    add(Triple("pb_${p.id}", "Playbook", p.name to "${p.description} $stepText"))
                }
                audits.forEachIndexed { idx, a ->
                    add(Triple("audit_${a.time}_$idx", "Audit", a.event to a.summary))
                }
            }
            val stats = EncryptedVectorIndexStore(appCtx).upsertDocuments(items)
            val msg = "Synced ${stats.indexedCount} doc(s): ${stats.updatedCount} updated, ${stats.skippedUnchangedCount} skipped."
            prefs.edit()
                .putString(KEY_LAST_STATUS, msg)
                .putLong(KEY_LAST_SYNC_MS, stats.lastIndexedAtMs)
                .apply()
            return VectorSyncOutcome(deferredForHealth = false, stats = stats)
        }

        fun setScheduled(context: Context, enabled: Boolean) {
            val appCtx = context.applicationContext
            appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit().putBoolean(KEY_ENABLED, enabled).apply()
            val wm = WorkManager.getInstance(appCtx)
            if (!enabled) {
                wm.cancelUniqueWork(WORK_NAME)
                return
            }
            val constraints = Constraints.Builder()
                .setRequiresBatteryNotLow(true)
                .build()
            val request = PeriodicWorkRequestBuilder<VectorIndexSyncWorker>(6, TimeUnit.HOURS)
                .setConstraints(constraints)
                .build()
            wm.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
        }

        fun enqueueSyncNow(context: Context) {
            val request = OneTimeWorkRequestBuilder<VectorIndexSyncWorker>().build()
            WorkManager.getInstance(context.applicationContext)
                .enqueueUniqueWork(ONE_TIME_WORK_NAME, androidx.work.ExistingWorkPolicy.REPLACE, request)
        }
    }
}
