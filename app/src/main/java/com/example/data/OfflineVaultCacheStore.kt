package com.example.data

import android.content.Context
import android.content.SharedPreferences
import com.example.domain.PiiMasker
import com.example.model.GraphNode
import com.example.model.SecurityClearance
import com.example.model.VaultNote
import com.example.model.WorkflowPlaybook
import org.json.JSONArray
import org.json.JSONObject

data class CachedVaultNote(
    val id: String,
    val title: String,
    val body: String,
    val tags: List<String>,
    val departmentCode: String,
    val clearance: SecurityClearance
)

data class CachedGraphNode(
    val id: String,
    val label: String,
    val entityType: String,
    val description: String
)

data class CachedPlaybook(
    val id: String,
    val name: String,
    val description: String,
    val stepLabels: List<String>
)

data class OfflineVaultSnapshot(
    val notes: List<CachedVaultNote> = emptyList(),
    val graphNodes: List<CachedGraphNode> = emptyList(),
    val playbooks: List<CachedPlaybook> = emptyList(),
    val cachedAtEpochMs: Long = 0L,
    val encryptedAtRest: Boolean = false
) {
    val totalItems: Int get() = notes.size + graphNodes.size + playbooks.size
}

/**
 * Local-first, Keystore-encrypted read-only cache of key Vault notes, knowledge graph nodes,
 * and workflow playbooks so operators can review diagnostics offline or when cloud auth is unavailable.
 * Also feeds [com.example.domain.VectorIndexSyncWorker] for background incremental indexing.
 */
class OfflineVaultCacheStore(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val lock = Any()

    fun saveSnapshot(
        notes: List<VaultNote>,
        graphNodes: List<GraphNode>,
        playbooks: List<WorkflowPlaybook>
    ): OfflineVaultSnapshot = synchronized(lock) {
        val now = System.currentTimeMillis()
        val boundedNotes = notes.take(MAX_NOTES).map { n ->
            CachedVaultNote(
                id = n.id,
                title = PiiMasker.mask(n.title).maskedText.take(120),
                body = PiiMasker.mask(n.body).maskedText.take(800),
                tags = n.tags.take(8),
                departmentCode = n.departmentCode,
                clearance = SecurityClearance.fromWire(n.securityClearance)
            )
        }
        val boundedNodes = graphNodes.take(MAX_NODES).map { g ->
            CachedGraphNode(
                id = g.id,
                label = PiiMasker.mask(g.label).maskedText.take(100),
                entityType = g.entityType,
                description = PiiMasker.mask(g.description).maskedText.take(400)
            )
        }
        val boundedPlaybooks = playbooks.take(MAX_PLAYBOOKS).map { p ->
            CachedPlaybook(
                id = p.id,
                name = p.name.take(100),
                description = p.description.take(300),
                stepLabels = p.steps.take(12).map { it.label.take(120) }
            )
        }

        val root = JSONObject().apply {
            put("cachedAtEpochMs", now)
            put("notes", JSONArray().apply {
                boundedNotes.forEach { n ->
                    put(JSONObject().apply {
                        put("id", n.id)
                        put("title", n.title)
                        put("body", n.body)
                        put("tags", JSONArray().apply { n.tags.forEach { put(it) } })
                        put("dept", n.departmentCode)
                        put("clearance", n.clearance.name)
                    })
                }
            })
            put("graphNodes", JSONArray().apply {
                boundedNodes.forEach { g ->
                    put(JSONObject().apply {
                        put("id", g.id)
                        put("label", g.label)
                        put("entityType", g.entityType)
                        put("description", g.description)
                    })
                }
            })
            put("playbooks", JSONArray().apply {
                boundedPlaybooks.forEach { p ->
                    put(JSONObject().apply {
                        put("id", p.id)
                        put("name", p.name)
                        put("description", p.description)
                        put("steps", JSONArray().apply { p.stepLabels.forEach { put(it) } })
                    })
                }
            })
        }

        val cipherText = KeystoreCipher.encrypt(root.toString())
        val isEncrypted = KeystoreCipher.isEncrypted(cipherText)
        prefs.edit()
            .putString(KEY_SNAPSHOT_ENC, cipherText)
            .putLong(KEY_CACHED_AT_MS, now)
            .apply()

        OfflineVaultSnapshot(
            notes = boundedNotes,
            graphNodes = boundedNodes,
            playbooks = boundedPlaybooks,
            cachedAtEpochMs = now,
            encryptedAtRest = isEncrypted
        )
    }

    fun loadSnapshot(): OfflineVaultSnapshot = synchronized(lock) {
        val cipherText = prefs.getString(KEY_SNAPSHOT_ENC, null).orEmpty()
        if (cipherText.isBlank()) return OfflineVaultSnapshot()
        val encryptedAtRest = KeystoreCipher.isEncrypted(cipherText)
        val plain = KeystoreCipher.decrypt(cipherText, allowLegacyPlaintext = false)
        if (plain.isBlank()) return OfflineVaultSnapshot()
        return runCatching {
            val root = JSONObject(plain)
            val notesArr = root.optJSONArray("notes") ?: JSONArray()
            val notes = buildList {
                for (i in 0 until notesArr.length()) {
                    val o = notesArr.optJSONObject(i) ?: continue
                    val tagsArr = o.optJSONArray("tags") ?: JSONArray()
                    val tags = buildList {
                        for (t in 0 until tagsArr.length()) {
                            tagsArr.optString(t).takeIf { it.isNotBlank() }?.let(::add)
                        }
                    }
                    val clearance = SecurityClearance.fromWire(o.optString("clearance", SecurityClearance.STANDARD.wireValue))
                    add(
                        CachedVaultNote(
                            id = o.optString("id"),
                            title = o.optString("title"),
                            body = o.optString("body"),
                            tags = tags,
                            departmentCode = o.optString("dept", "OPS"),
                            clearance = clearance
                        )
                    )
                }
            }
            val nodesArr = root.optJSONArray("graphNodes") ?: JSONArray()
            val graphNodes = buildList {
                for (i in 0 until nodesArr.length()) {
                    val o = nodesArr.optJSONObject(i) ?: continue
                    add(
                        CachedGraphNode(
                            id = o.optString("id"),
                            label = o.optString("label"),
                            entityType = o.optString("entityType", "ENTITY"),
                            description = o.optString("description")
                        )
                    )
                }
            }
            val pbArr = root.optJSONArray("playbooks") ?: JSONArray()
            val playbooks = buildList {
                for (i in 0 until pbArr.length()) {
                    val o = pbArr.optJSONObject(i) ?: continue
                    val stepsArr = o.optJSONArray("steps") ?: JSONArray()
                    val steps = buildList {
                        for (s in 0 until stepsArr.length()) {
                            stepsArr.optString(s).takeIf { it.isNotBlank() }?.let(::add)
                        }
                    }
                    add(
                        CachedPlaybook(
                            id = o.optString("id"),
                            name = o.optString("name"),
                            description = o.optString("description"),
                            stepLabels = steps
                        )
                    )
                }
            }
            OfflineVaultSnapshot(
                notes = notes,
                graphNodes = graphNodes,
                playbooks = playbooks,
                cachedAtEpochMs = root.optLong("cachedAtEpochMs", prefs.getLong(KEY_CACHED_AT_MS, 0L)),
                encryptedAtRest = encryptedAtRest
            )
        }.getOrDefault(OfflineVaultSnapshot())
    }

    fun clearAll() = synchronized(lock) {
        prefs.edit().clear().apply()
    }

    companion object {
        const val PREFS_NAME = "android_automation_offline_vault_cache"
        private const val KEY_SNAPSHOT_ENC = "vault_snapshot_enc_v1"
        private const val KEY_CACHED_AT_MS = "cached_at_ms"
        private const val MAX_NOTES = 60
        private const val MAX_NODES = 80
        private const val MAX_PLAYBOOKS = 30
    }
}
