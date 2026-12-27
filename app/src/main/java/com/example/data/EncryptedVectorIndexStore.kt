package com.example.data

import android.content.Context
import android.content.SharedPreferences
import com.example.domain.PiiMasker
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.sqrt

data class VectorSearchHit(
    val id: String,
    val sourceType: String,
    val title: String,
    val preview: String,
    val score: Double
)

data class EncryptedVectorIndexStats(
    val indexedCount: Int,
    val dimensions: Int,
    val encryptedAtRest: Boolean,
    val lastIndexedAtMs: Long,
    val updatedCount: Int = 0,
    val skippedUnchangedCount: Int = 0
)

/**
 * Local-first encrypted vector embedding store enabling fast offline cosine-similarity RAG
 * over terminal audit logs, playbooks, vault notes, and knowledge graph nodes.
 * Embeddings are L2-normalized 128-dim dense hashed token + char-trigram + synonym vectors
 * encrypted at rest via [KeystoreCipher].
 */
class EncryptedVectorIndexStore(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private data class StoredVectorDoc(
        val id: String,
        val sourceType: String,
        val title: String,
        val preview: String,
        val contentHash: String,
        val vector: FloatArray
    )

    fun upsertDocuments(items: List<Triple<String, String, Pair<String, String>>>): EncryptedVectorIndexStats {
        // Triple(id, sourceType, Pair(title, body))
        val existing = loadDecryptedLocked().associateBy { it.id }.toMutableMap()
        var updatedCount = 0
        var skippedCount = 0
        items.forEach { (id, sourceType, titleAndBody) ->
            val sanitizedBody = PiiMasker.mask(titleAndBody.second).maskedText.take(600)
            val title = PiiMasker.mask(titleAndBody.first).maskedText.take(100)
            val contentHash = com.example.domain.CryptoSecurityHelper.sha256Hex("$sourceType|$title|$sanitizedBody").take(16)
            val prev = existing[id]
            if (prev != null && prev.contentHash == contentHash && prev.vector.size == DIMENSIONS) {
                skippedCount++
            } else {
                val vec = embed("$title $sanitizedBody")
                existing[id] = StoredVectorDoc(
                    id = id.take(80),
                    sourceType = sourceType.take(24),
                    title = title,
                    preview = sanitizedBody.take(180).replace("\n", " "),
                    contentHash = contentHash,
                    vector = vec
                )
                updatedCount++
            }
        }
        val bounded = existing.values.toList().takeLast(MAX_DOCS)
        val encrypted = saveEncryptedLocked(bounded)
        val now = System.currentTimeMillis()
        prefs.edit().putLong(KEY_LAST_INDEXED_MS, now).apply()
        return EncryptedVectorIndexStats(
            indexedCount = bounded.size,
            dimensions = DIMENSIONS,
            encryptedAtRest = encrypted,
            lastIndexedAtMs = now,
            updatedCount = updatedCount,
            skippedUnchangedCount = skippedCount
        )
    }

    fun search(query: String, topK: Int = 5, minScore: Double = 0.08): List<VectorSearchHit> {
        if (query.isBlank()) return emptyList()
        val qVec = embed(query)
        val docs = loadDecryptedLocked()
        return docs.map { doc ->
            VectorSearchHit(
                id = doc.id,
                sourceType = doc.sourceType,
                title = doc.title,
                preview = doc.preview,
                score = cosineSimilarity(qVec, doc.vector)
            )
        }
            .filter { it.score >= minScore }
            .sortedByDescending { it.score }
            .take(topK)
    }

    fun stats(): EncryptedVectorIndexStats {
        val blob = prefs.getString(KEY_PAYLOAD_ENC, null).orEmpty()
        val count = loadDecryptedLocked().size
        return EncryptedVectorIndexStats(
            indexedCount = count,
            dimensions = DIMENSIONS,
            encryptedAtRest = blob.isNotBlank() && KeystoreCipher.isEncrypted(blob),
            lastIndexedAtMs = prefs.getLong(KEY_LAST_INDEXED_MS, 0L)
        )
    }

    fun clearAll() {
        prefs.edit().clear().apply()
    }

    private fun saveEncryptedLocked(docs: List<StoredVectorDoc>): Boolean {
        val arr = JSONArray()
        docs.forEach { d ->
            arr.put(JSONObject().apply {
                put("id", d.id)
                put("sourceType", d.sourceType)
                put("title", d.title)
                put("preview", d.preview)
                put("ch", d.contentHash)
                put("v", JSONArray().apply { d.vector.forEach { put(it.toDouble()) } })
            })
        }
        val cipherText = KeystoreCipher.encrypt(arr.toString())
        val isEncrypted = KeystoreCipher.isEncrypted(cipherText)
        prefs.edit().putString(KEY_PAYLOAD_ENC, cipherText).apply()
        return isEncrypted
    }

    private fun loadDecryptedLocked(): List<StoredVectorDoc> {
        val cipherText = prefs.getString(KEY_PAYLOAD_ENC, null).orEmpty()
        if (cipherText.isBlank()) return emptyList()
        val plain = KeystoreCipher.decrypt(cipherText, allowLegacyPlaintext = false)
        if (plain.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(plain)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val vArr = o.optJSONArray("v") ?: continue
                    if (vArr.length() != DIMENSIONS) continue
                    val vec = FloatArray(DIMENSIONS) { idx -> vArr.optDouble(idx, 0.0).toFloat() }
                    add(
                        StoredVectorDoc(
                            id = o.optString("id"),
                            sourceType = o.optString("sourceType"),
                            title = o.optString("title"),
                            preview = o.optString("preview"),
                            contentHash = o.optString("ch", ""),
                            vector = vec
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    companion object {
        const val PREFS_NAME = "android_automation_encrypted_vectors"
        const val DIMENSIONS = 128
        private const val MAX_DOCS = 160
        private const val KEY_PAYLOAD_ENC = "vectors_enc_v1"
        private const val KEY_LAST_INDEXED_MS = "last_indexed_ms"

        private val TOKEN_RX = Regex("""[a-z0-9_]{2,}""")
        private val SYNONYM_MAP: Map<String, String> = mapOf(
            "rtt" to "latency", "ping" to "latency", "slow" to "latency",
            "apikey" to "secret", "token" to "secret", "credential" to "secret",
            "vpn" to "tailscale", "tailnet" to "tailscale", "wireguard" to "tailscale",
            "k8s" to "kubernetes", "pod" to "kubernetes", "docker" to "container",
            "cve" to "vulnerability", "sarif" to "vulnerability", "audit" to "security",
            "backup" to "snapshot", "restore" to "snapshot",
            "ble" to "bluetooth", "ndef" to "nfc", "rfid" to "nfc"
        )

        private val CANONICAL_TERMS: Set<String> = SYNONYM_MAP.values.toSet()

        /**
         * Produces a deterministic L2-normalized dense vector combining canonical word tokens,
         * DevOps synonym buckets, and character trigrams (capturing typos and partial IDs).
         */
        fun embed(text: String): FloatArray {
            val vec = FloatArray(DIMENSIONS)
            val low = text.lowercase()
            val tokens = TOKEN_RX.findAll(low).map { it.value }.toList()
            tokens.forEach { tok ->
                addSignedHash(vec, "w:$tok", 1.0f)
                val canonical = SYNONYM_MAP[tok] ?: tok.takeIf { it in CANONICAL_TERMS }
                if (canonical != null) {
                    addSignedHash(vec, "s:$canonical", 1.4f)
                    if (canonical != tok) {
                        addSignedHash(vec, "w:$canonical", 0.9f)
                    }
                }
                if (tok.length >= 4) {
                    for (i in 0..tok.length - 3) {
                        addSignedHash(vec, "t:${tok.substring(i, i + 3)}", 0.35f)
                    }
                }
            }
            var normSq = 0.0
            for (v in vec) normSq += v * v
            val norm = sqrt(normSq).toFloat()
            if (norm > 1e-6f) {
                for (i in vec.indices) vec[i] /= norm
            }
            return vec
        }

        fun cosineSimilarity(a: FloatArray, b: FloatArray): Double {
            if (a.size != b.size || a.isEmpty()) return 0.0
            var dot = 0.0
            var na = 0.0
            var nb = 0.0
            for (i in a.indices) {
                dot += a[i] * b[i]
                na += a[i] * a[i]
                nb += b[i] * b[i]
            }
            return if (na <= 1e-12 || nb <= 1e-12) 0.0 else (dot / (sqrt(na) * sqrt(nb))).coerceIn(-1.0, 1.0)
        }

        private fun addSignedHash(vec: FloatArray, feature: String, weight: Float) {
            val h = feature.hashCode()
            val bucket = abs(h) % DIMENSIONS
            val sign = if ((h and 1) == 0) 1.0f else -1.0f
            vec[bucket] += sign * weight
        }
    }
}
