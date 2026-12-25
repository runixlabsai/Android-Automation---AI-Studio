package com.example.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import com.example.domain.CompressionEngine
import com.example.domain.PiiMasker
import com.example.model.BackupAutomationSettings
import com.example.model.BackupRunLog
import com.example.model.BackupSchedule
import com.example.model.BackupTarget
import com.example.model.BackupTargetKind
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Persists automated backup targets (cloud folder / USB external drive / local SAF folder),
 * schedule preferences, and backup history. Writes real archives via Android SAF
 * DocumentsContract with zero broad storage permissions.
 */
class BackupAutomationStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadTargets(): List<BackupTarget> {
        val raw = prefs.getString(KEY_TARGETS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("id").trim()
                    val label = o.optString("label").trim()
                    val uri = o.optString("treeUri").trim()
                    if (id.isNotEmpty() && label.isNotEmpty() && uri.isNotEmpty()) {
                        add(
                            BackupTarget(
                                id = id,
                                label = label,
                                kind = BackupTargetKind.fromWire(o.optString("kind")),
                                treeUri = uri,
                                compressZlib = o.optBoolean("compressZlib", true),
                                maskPii = o.optBoolean("maskPii", true),
                                includeMcpRegistry = o.optBoolean("includeMcpRegistry", true),
                                includeDevWorkspaces = o.optBoolean("includeDevWorkspaces", true),
                                includeProfiles = o.optBoolean("includeProfiles", true),
                                enabled = o.optBoolean("enabled", true),
                                lastRunAt = o.optString("lastRunAt", ""),
                                lastStatus = o.optString("lastStatus", "Not run yet"),
                                lastSizeBytes = o.optLong("lastSizeBytes", 0L)
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveTargets(targets: List<BackupTarget>) {
        val arr = JSONArray()
        targets.take(15).forEach { t ->
            arr.put(
                JSONObject().apply {
                    put("id", t.id)
                    put("label", t.label)
                    put("kind", t.kind.wireValue)
                    put("treeUri", t.treeUri)
                    put("compressZlib", t.compressZlib)
                    put("maskPii", t.maskPii)
                    put("includeMcpRegistry", t.includeMcpRegistry)
                    put("includeDevWorkspaces", t.includeDevWorkspaces)
                    put("includeProfiles", t.includeProfiles)
                    put("enabled", t.enabled)
                    put("lastRunAt", t.lastRunAt)
                    put("lastStatus", t.lastStatus)
                    put("lastSizeBytes", t.lastSizeBytes)
                }
            )
        }
        prefs.edit().putString(KEY_TARGETS, arr.toString()).apply()
    }

    fun loadSettings(): BackupAutomationSettings = BackupAutomationSettings(
        schedule = BackupSchedule.fromWire(prefs.getString(KEY_SCHEDULE, BackupSchedule.MANUAL.wireValue)),
        wifiOnly = prefs.getBoolean(KEY_WIFI_ONLY, true),
        autoBackupOnUsbAttach = prefs.getBoolean(KEY_AUTO_USB, false)
    )

    fun saveSettings(settings: BackupAutomationSettings) {
        prefs.edit()
            .putString(KEY_SCHEDULE, settings.schedule.wireValue)
            .putBoolean(KEY_WIFI_ONLY, settings.wifiOnly)
            .putBoolean(KEY_AUTO_USB, settings.autoBackupOnUsbAttach)
            .apply()
    }

    fun loadHistory(): List<BackupRunLog> {
        val raw = prefs.getString(KEY_HISTORY, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        BackupRunLog(
                            timestamp = o.optString("timestamp", ""),
                            targetLabel = o.optString("targetLabel", ""),
                            fileName = o.optString("fileName", ""),
                            sizeBytes = o.optLong("sizeBytes", 0L),
                            success = o.optBoolean("success", false),
                            message = o.optString("message", "")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun appendHistory(entry: BackupRunLog) {
        val updated = (listOf(entry) + loadHistory()).take(30)
        val arr = JSONArray()
        updated.forEach { e ->
            arr.put(
                JSONObject().apply {
                    put("timestamp", e.timestamp)
                    put("targetLabel", e.targetLabel)
                    put("fileName", e.fileName)
                    put("sizeBytes", e.sizeBytes)
                    put("success", e.success)
                    put("message", e.message)
                }
            )
        }
        prefs.edit().putString(KEY_HISTORY, arr.toString()).apply()
    }

    companion object {
        private const val PREFS_NAME = "android_automation_backup_engine"
        private const val KEY_TARGETS = "backup_targets"
        private const val KEY_SCHEDULE = "backup_schedule"
        private const val KEY_WIFI_ONLY = "backup_wifi_only"
        private const val KEY_AUTO_USB = "backup_auto_usb"
        private const val KEY_HISTORY = "backup_history"

        fun takePersistablePermission(context: Context, treeUri: Uri) {
            runCatching {
                val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                context.contentResolver.takePersistableUriPermission(treeUri, flags)
            }
        }

        /**
         * Builds a safe JSON snapshot of device-local configuration (NO secret tokens!)
         * plus any optional extra text sections (e.g. Vault notes export or audit logs).
         */
        fun buildBackupBundleJson(
            context: Context,
            target: BackupTarget,
            extraVaultExport: String = "",
            extraAuditSummary: String = ""
        ): String {
            val stamp = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssZ", Locale.US).format(Date())
            val root = JSONObject().apply {
                put("schema", "android-automation.backup.v1")
                put("createdAt", stamp)
                put("targetLabel", target.label)
                put("targetKind", target.kind.wireValue)
                if (target.includeMcpRegistry) {
                    val mcpStore = McpRegistryStore(context)
                    put("mcpRegistry", JSONObject(mcpStore.exportManifestJson(mcpStore.loadComponents())))
                }
                if (target.includeDevWorkspaces) {
                    val devStore = DevWorkspaceStore(context)
                    val devArr = JSONArray()
                    devStore.loadSystems().forEach { s ->
                        devArr.put(
                            JSONObject()
                                .put("id", s.id)
                                .put("name", s.name)
                                .put("vendor", s.vendor)
                                .put("category", s.category.wireValue)
                                .put("launchUrl", s.launchUrl)
                                .put("commandTemplate", s.commandTemplate)
                                .put("uriScheme", s.uriScheme)
                        )
                    }
                    put("devWorkspaces", devArr)
                }
                if (target.includeProfiles) {
                    val cfgStore = ServerConfigStore(context)
                    val profArr = JSONArray()
                    cfgStore.loadProfiles().forEach { p ->
                        // Deliberately exclude encrypted auth/approval tokens from portable backups
                        profArr.put(JSONObject().put("id", p.id).put("label", p.label).put("host", p.host).put("port", p.port))
                    }
                    put("serverProfiles", profArr)
                }
                if (extraVaultExport.isNotBlank()) {
                    put("vaultMarkdown", extraVaultExport.take(200_000))
                }
                if (extraAuditSummary.isNotBlank()) {
                    put("auditSummary", extraAuditSummary.take(100_000))
                }
            }
            val raw = root.toString(2)
            return if (target.maskPii) PiiMasker.mask(raw).maskedText else raw
        }

        fun writeBackupToTarget(
            context: Context,
            target: BackupTarget,
            extraVaultExport: String = "",
            extraAuditSummary: String = ""
        ): BackupRunLog {
            val nowLabel = SimpleDateFormat("MMM d, HH:mm:ss", Locale.getDefault()).format(Date())
            val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
            val ext = if (target.compressZlib) "zlib" else "json"
            val mime = if (target.compressZlib) "application/octet-stream" else "application/json"
            val fileName = "android-auto-backup-$stamp.$ext"

            return runCatching {
                val treeUri = Uri.parse(target.treeUri)
                val parentDocId = DocumentsContract.getTreeDocumentId(treeUri)
                val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentDocId)
                val payloadText = buildBackupBundleJson(context, target, extraVaultExport, extraAuditSummary)
                val bytes = if (target.compressZlib) {
                    CompressionEngine.compressText(payloadText).compressedBytes
                } else {
                    payloadText.toByteArray(Charsets.UTF_8)
                }
                val docUri = DocumentsContract.createDocument(context.contentResolver, parentUri, mime, fileName)
                    ?: error("Could not create backup file in selected folder. Re-grant folder access if moved.")
                val stream = context.contentResolver.openOutputStream(docUri)
                    ?: error("Could not open backup output stream.")
                stream.use { it.write(bytes) }
                BackupRunLog(
                    timestamp = nowLabel,
                    targetLabel = target.label,
                    fileName = fileName,
                    sizeBytes = bytes.size.toLong(),
                    success = true,
                    message = if (target.compressZlib) "Saved compressed ZLIB backup (${bytes.size} bytes)" else "Saved JSON backup (${bytes.size} bytes)"
                )
            }.getOrElse { err ->
                BackupRunLog(
                    timestamp = nowLabel,
                    targetLabel = target.label,
                    fileName = fileName,
                    sizeBytes = 0L,
                    success = false,
                    message = err.message ?: "Backup write failed"
                )
            }
        }
    }
}
