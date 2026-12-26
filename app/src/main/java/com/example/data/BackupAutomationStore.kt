package com.example.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import com.example.domain.BackupEncryptionHelper
import com.example.domain.CompressionEngine
import com.example.domain.PiiMasker
import com.example.model.AutomationTriggerAction
import com.example.model.AutomationTriggerKind
import com.example.model.AutomationTriggerRule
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
    private val historyLock = Any()
    private val configLock = Any()

    fun loadTargets(): List<BackupTarget> = synchronized(configLock) {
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

    fun saveTargets(targets: List<BackupTarget>) = synchronized(configLock) {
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
        autoBackupOnUsbAttach = prefs.getBoolean(KEY_AUTO_USB, false),
        retentionCount = prefs.getInt(KEY_RETENTION, 5),
        requiresCharging = prefs.getBoolean(KEY_REQUIRES_CHARGING, false),
        encryptWithPassphrase = prefs.getBoolean(KEY_ENCRYPT_BACKUP, false),
        hasEncryptionPassphrase = loadEncryptionPassphrase().isNotBlank()
    )

    fun saveSettings(settings: BackupAutomationSettings) {
        prefs.edit()
            .putString(KEY_SCHEDULE, settings.schedule.wireValue)
            .putBoolean(KEY_WIFI_ONLY, settings.wifiOnly)
            .putBoolean(KEY_AUTO_USB, settings.autoBackupOnUsbAttach)
            .putInt(KEY_RETENTION, settings.retentionCount.coerceIn(0, 50))
            .putBoolean(KEY_REQUIRES_CHARGING, settings.requiresCharging)
            .putBoolean(KEY_ENCRYPT_BACKUP, settings.encryptWithPassphrase)
            .apply()
    }

    fun saveEncryptionPassphrase(passphrase: String) {
        val clean = passphrase.trim()
        if (clean.isEmpty()) {
            prefs.edit().remove(KEY_BACKUP_PASSPHRASE).putBoolean(KEY_ENCRYPT_BACKUP, false).apply()
        } else {
            prefs.edit().putString(KEY_BACKUP_PASSPHRASE, KeystoreCipher.encrypt(clean)).apply()
        }
    }

    fun loadEncryptionPassphrase(): String {
        val stored = prefs.getString(KEY_BACKUP_PASSPHRASE, null) ?: return ""
        return KeystoreCipher.decrypt(stored)
    }

    fun loadHistory(): List<BackupRunLog> = synchronized(historyLock) {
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
        synchronized(historyLock) {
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
    }

    fun loadTriggerRules(): List<AutomationTriggerRule> {
        val raw = prefs.getString(KEY_TRIGGER_RULES, null) ?: return starterTriggerRules()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("id").trim()
                    val name = o.optString("name").trim()
                    if (id.isNotEmpty() && name.isNotEmpty()) {
                        add(
                            AutomationTriggerRule(
                                id = id,
                                name = name,
                                triggerKind = AutomationTriggerKind.fromWire(o.optString("triggerKind")),
                                matchFilter = o.optString("matchFilter", ""),
                                actionKind = AutomationTriggerAction.fromWire(o.optString("actionKind")),
                                targetIdOrPayload = o.optString("targetIdOrPayload", ""),
                                requireApprovalGate = o.optBoolean("requireApprovalGate", true),
                                enabled = o.optBoolean("enabled", true),
                                lastFiredAt = o.optString("lastFiredAt", ""),
                                fireCount = o.optInt("fireCount", 0)
                            )
                        )
                    }
                }
            }
        }.getOrDefault(starterTriggerRules())
    }

    fun saveTriggerRules(rules: List<AutomationTriggerRule>) {
        val arr = JSONArray()
        rules.take(25).forEach { r ->
            arr.put(
                JSONObject().apply {
                    put("id", r.id)
                    put("name", r.name)
                    put("triggerKind", r.triggerKind.wireValue)
                    put("matchFilter", r.matchFilter)
                    put("actionKind", r.actionKind.wireValue)
                    put("targetIdOrPayload", r.targetIdOrPayload)
                    put("requireApprovalGate", r.requireApprovalGate)
                    put("enabled", r.enabled)
                    put("lastFiredAt", r.lastFiredAt)
                    put("fireCount", r.fireCount)
                }
            )
        }
        prefs.edit().putString(KEY_TRIGGER_RULES, arr.toString()).apply()
    }

    companion object {
        private const val PREFS_NAME = "android_automation_backup_engine"
        private const val KEY_TARGETS = "backup_targets"
        private const val KEY_SCHEDULE = "backup_schedule"
        private const val KEY_WIFI_ONLY = "backup_wifi_only"
        private const val KEY_AUTO_USB = "backup_auto_usb"
        private const val KEY_RETENTION = "backup_retention_count"
        private const val KEY_REQUIRES_CHARGING = "backup_requires_charging"
        private const val KEY_ENCRYPT_BACKUP = "backup_encrypt_enabled"
        private const val KEY_BACKUP_PASSPHRASE = "backup_enc_passphrase"
        private const val KEY_HISTORY = "backup_history"
        private const val KEY_TRIGGER_RULES = "auto_detection_trigger_rules"

        fun starterTriggerRules(): List<AutomationTriggerRule> = listOf(
            AutomationTriggerRule(
                id = "tr_usb_sync",
                name = "USB Drive Attach -> Encrypted Sync",
                triggerKind = AutomationTriggerKind.USB_ATTACH,
                matchFilter = "",
                actionKind = AutomationTriggerAction.RUN_PLAYBOOK,
                targetIdOrPayload = "sc_usb_encrypted_sync",
                requireApprovalGate = true,
                enabled = false
            ),
            AutomationTriggerRule(
                id = "tr_bt_audit",
                name = "Bluetooth Device Connect -> BT Audit",
                triggerKind = AutomationTriggerKind.BLUETOOTH_CONNECT,
                matchFilter = "",
                actionKind = AutomationTriggerAction.RUN_PLAYBOOK,
                targetIdOrPayload = "sc_bt_device_audit",
                requireApprovalGate = true,
                enabled = false
            ),
            AutomationTriggerRule(
                id = "tr_nfc_dispatch",
                name = "NFC Tag Tap -> Tag Verify & Dispatch",
                triggerKind = AutomationTriggerKind.NFC_TAG_TAP,
                matchFilter = "",
                actionKind = AutomationTriggerAction.RUN_PLAYBOOK,
                targetIdOrPayload = "sc_nfc_tag_dispatch",
                requireApprovalGate = true,
                enabled = true
            ),
            AutomationTriggerRule(
                id = "tr_vpn_zerotrust",
                name = "Tailscale / VPN Active -> ACL Audit",
                triggerKind = AutomationTriggerKind.VPN_ACTIVE,
                matchFilter = "",
                actionKind = AutomationTriggerAction.RUN_PLAYBOOK,
                targetIdOrPayload = "sc_ts_acl_audit",
                requireApprovalGate = true,
                enabled = false
            )
        )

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
                        val tagsArr = JSONArray().apply { s.tags.forEach { put(it) } }
                        devArr.put(
                            JSONObject()
                                .put("id", s.id)
                                .put("name", s.name)
                                .put("vendor", s.vendor)
                                .put("category", s.category.wireValue)
                                .put("description", s.description)
                                .put("launchUrl", s.launchUrl)
                                .put("commandTemplate", s.commandTemplate)
                                .put("uriScheme", s.uriScheme)
                                .put("healthCheckCmd", s.healthCheckCmd)
                                .put("tags", tagsArr)
                                .put("builtIn", s.builtIn)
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
            extraAuditSummary: String = "",
            retentionCount: Int = 5,
            encryptionPassphrase: String = ""
        ): BackupRunLog {
            val nowLabel = SimpleDateFormat("MMM d, HH:mm:ss", Locale.getDefault()).format(Date())
            val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
            val useEncryption = encryptionPassphrase.isNotBlank()
            val ext = when {
                useEncryption -> "enc.backup"
                target.compressZlib -> "zlib"
                else -> "json"
            }
            val mime = if (target.compressZlib || useEncryption) "application/octet-stream" else "application/json"
            val fileName = "android-auto-backup-$stamp.$ext"

            return runCatching {
                val treeUri = Uri.parse(target.treeUri)
                val parentDocId = DocumentsContract.getTreeDocumentId(treeUri)
                val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentDocId)
                val payloadText = buildBackupBundleJson(context, target, extraVaultExport, extraAuditSummary)
                val innerBytes = if (target.compressZlib) {
                    CompressionEngine.compressText(payloadText).compressedBytes
                } else {
                    payloadText.toByteArray(Charsets.UTF_8)
                }
                val signedBytes = BackupEncryptionHelper.signBackupEnvelope(innerBytes)
                val bytes = if (useEncryption) {
                    BackupEncryptionHelper.encryptWithPassphrase(signedBytes, encryptionPassphrase)
                } else {
                    signedBytes
                }
                val docUri = DocumentsContract.createDocument(context.contentResolver, parentUri, mime, fileName)
                    ?: error("Could not create backup file in selected folder. Re-grant folder access if moved.")
                val stream = context.contentResolver.openOutputStream(docUri)
                    ?: error("Could not open backup output stream.")
                stream.use { it.write(bytes) }
                val prunedCount = if (retentionCount > 0) {
                    pruneOldBackups(context, treeUri, parentDocId, retentionCount)
                } else 0
                val pruneNote = if (prunedCount > 0) " · pruned $prunedCount old" else ""
                val kindTag = when {
                    useEncryption && target.compressZlib -> "Signed AES-256-GCM + ZLIB"
                    useEncryption -> "Signed AES-256-GCM"
                    target.compressZlib -> "Signed ZLIB"
                    else -> "Signed JSON"
                }
                BackupRunLog(
                    timestamp = nowLabel,
                    targetLabel = target.label,
                    fileName = fileName,
                    sizeBytes = bytes.size.toLong(),
                    success = true,
                    message = "Saved $kindTag backup (${bytes.size} B)$pruneNote"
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

        private fun pruneOldBackups(
            context: Context,
            treeUri: Uri,
            parentDocId: String,
            keepCount: Int
        ): Int {
            if (keepCount <= 0) return 0
            return runCatching {
                val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
                val entries = mutableListOf<Triple<String, String, Long>>()
                context.contentResolver.query(
                    childrenUri,
                    arrayOf(
                        DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                        DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                        DocumentsContract.Document.COLUMN_LAST_MODIFIED
                    ),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    while (cursor.moveToNext()) {
                        val docId = cursor.getString(0) ?: continue
                        val name = cursor.getString(1) ?: continue
                        val modified = cursor.getLong(2)
                        if (name.startsWith("android-auto-backup-")) {
                            entries.add(Triple(docId, name, modified))
                        }
                    }
                }
                if (entries.size <= keepCount) return@runCatching 0
                val toDelete = entries
                    .sortedWith(compareByDescending<Triple<String, String, Long>> { it.third }.thenByDescending { it.second })
                    .drop(keepCount)
                var removed = 0
                toDelete.forEach { (docId, _, _) ->
                    val targetUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                    if (runCatching { DocumentsContract.deleteDocument(context.contentResolver, targetUri) }.getOrDefault(false)) {
                        removed++
                    }
                }
                removed
            }.getOrDefault(0)
        }

        /**
         * Restores a `.enc.backup`, `.zlib`, or `.json` android-automation backup bundle cleanly
         * without overwriting device-local Keystore secrets.
         */
        fun restoreBackupBundle(
            context: Context,
            rawBytes: ByteArray,
            passphrase: String = ""
        ): Result<com.example.model.RestoredBackupSummary> = runCatching {
            require(rawBytes.isNotEmpty()) { "Selected backup file is empty." }
            val decryptedBytes = if (BackupEncryptionHelper.isEncryptedEnvelope(rawBytes)) {
                val effectivePass = passphrase.ifBlank { BackupAutomationStore(context).loadEncryptionPassphrase() }
                BackupEncryptionHelper.decryptWithPassphrase(rawBytes, effectivePass).getOrThrow()
            } else {
                rawBytes
            }
            val unwrappedBytes = if (BackupEncryptionHelper.isSignedEnvelope(decryptedBytes)) {
                BackupEncryptionHelper.verifyAndUnwrapSignedEnvelope(decryptedBytes).getOrThrow()
            } else {
                decryptedBytes
            }
            val jsonText = if (unwrappedBytes.size >= 2 && unwrappedBytes[0] == 0x78.toByte()) {
                CompressionEngine.decompressToText(unwrappedBytes)
            } else {
                val utf8 = unwrappedBytes.toString(Charsets.UTF_8)
                if (utf8.trimStart().startsWith("{")) utf8 else CompressionEngine.decompressToText(unwrappedBytes)
            }
            val root = JSONObject(jsonText)
            val schema = root.optString("schema", "")
            require(schema == "android-automation.backup.v1") {
                "Unsupported backup schema '$schema'. Expected android-automation.backup.v1."
            }

            var mcpRestored = 0
            root.optJSONObject("mcpRegistry")?.let { mcpObj ->
                val mcpStore = McpRegistryStore(context)
                val parsed = mcpStore.importManifestJson(mcpObj.toString()).getOrDefault(emptyList())
                if (parsed.isNotEmpty()) {
                    val existing = mcpStore.loadComponents().associateBy { it.name.lowercase() }
                    val merged = existing.values.toMutableList()
                    parsed.forEach { incoming ->
                        val match = existing[incoming.name.lowercase()]
                        if (match != null) {
                            val idx = merged.indexOfFirst { it.id == match.id }
                            if (idx >= 0) {
                                merged[idx] = incoming.copy(id = match.id, builtIn = match.builtIn)
                            }
                        } else {
                            merged.add(incoming)
                        }
                        mcpRestored++
                    }
                    mcpStore.saveComponents(merged)
                }
            }

            var devRestored = 0
            root.optJSONArray("devWorkspaces")?.let { devArr ->
                val devStore = DevWorkspaceStore(context)
                val existing = devStore.loadSystems().associateBy { it.id }.toMutableMap()
                for (i in 0 until devArr.length()) {
                    val o = devArr.optJSONObject(i) ?: continue
                    val id = o.optString("id").trim()
                    val name = o.optString("name").trim()
                    if (id.isEmpty() || name.isEmpty()) continue
                    val tagsArr = o.optJSONArray("tags") ?: JSONArray()
                    val tags = buildList {
                        for (j in 0 until tagsArr.length()) {
                            tagsArr.optString(j).takeIf { it.isNotBlank() }?.let { add(it) }
                        }
                    }
                    val prev = existing[id]
                    existing[id] = com.example.model.DevSystemPreset(
                        id = id,
                        name = name,
                        vendor = o.optString("vendor", prev?.vendor ?: "Custom"),
                        category = com.example.model.DevSystemCategory.fromWire(o.optString("category")),
                        description = o.optString("description", prev?.description ?: ""),
                        launchUrl = o.optString("launchUrl", ""),
                        commandTemplate = o.optString("commandTemplate", ""),
                        uriScheme = o.optString("uriScheme", ""),
                        healthCheckCmd = o.optString("healthCheckCmd", prev?.healthCheckCmd ?: ""),
                        tags = tags.ifEmpty { prev?.tags.orEmpty() },
                        builtIn = o.optBoolean("builtIn", prev?.builtIn ?: false)
                    )
                    devRestored++
                }
                if (devRestored > 0) devStore.saveSystems(existing.values.toList())
            }

            var profilesRestored = 0
            root.optJSONArray("serverProfiles")?.let { profArr ->
                val cfgStore = ServerConfigStore(context)
                val existing = cfgStore.loadProfiles().associateBy { it.id }.toMutableMap()
                for (i in 0 until profArr.length()) {
                    val o = profArr.optJSONObject(i) ?: continue
                    val id = o.optString("id").trim()
                    val label = o.optString("label").trim()
                    val host = o.optString("host").trim()
                    if (id.isEmpty() || label.isEmpty() || host.isEmpty()) continue
                    val prev = existing[id]
                    existing[id] = com.example.model.ServerProfile(
                        id = id,
                        label = label,
                        host = host,
                        port = o.optInt("port", 3000),
                        authToken = prev?.authToken.orEmpty(),
                        approvalToken = prev?.approvalToken.orEmpty()
                    )
                    profilesRestored++
                }
                if (profilesRestored > 0) cfgStore.saveProfiles(existing.values.toList())
            }

            com.example.model.RestoredBackupSummary(
                mcpRestored = mcpRestored,
                devSystemsRestored = devRestored,
                profilesRestored = profilesRestored,
                vaultMarkdown = root.optString("vaultMarkdown", ""),
                createdAt = root.optString("createdAt", "")
            )
        }
    }
}
