package com.example.data

import android.content.Context
import com.example.domain.ApprovalSignature
import com.example.domain.CryptoSecurityHelper
import com.example.domain.MerkleAuditSummary
import org.json.JSONArray
import org.json.JSONObject

data class DailyMerkleCheckpoint(
    val dateBucketUtc: String,
    val leafCount: Int,
    val rootHash: String,
    val chainVerified: Boolean,
    val signatureB64: String,
    val keyFingerprint: String,
    val savedAtMs: Long
)

data class MerkleCheckpointHistoryStatus(
    val totalDays: Int,
    val validSignatures: Int,
    val latestCheckpoint: DailyMerkleCheckpoint?,
    val driftWarning: String? = null
)

/**
 * Append/upsert daily UTC signed Merkle root checkpoints so audit integrity
 * can be verified across multiple days.
 */
class MerkleCheckpointStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val lock = Any()

    fun recordCheckpoint(summary: MerkleAuditSummary): DailyMerkleCheckpoint = synchronized(lock) {
        val current = loadAllLocked().toMutableList()
        val payload = canonicalPayload(summary.dateBucketUtc, summary.leafCount, summary.rootHash, summary.chainVerified)
        val sig = CryptoSecurityHelper.signApprovalPayload(payload)
        val checkpoint = DailyMerkleCheckpoint(
            dateBucketUtc = summary.dateBucketUtc,
            leafCount = summary.leafCount,
            rootHash = summary.rootHash,
            chainVerified = summary.chainVerified,
            signatureB64 = sig.signatureB64,
            keyFingerprint = sig.keyFingerprint,
            savedAtMs = System.currentTimeMillis()
        )
        val existingIdx = current.indexOfFirst { it.dateBucketUtc == summary.dateBucketUtc }
        if (existingIdx >= 0) {
            current[existingIdx] = checkpoint
        } else {
            current.add(checkpoint)
        }
        val bounded = current.sortedBy { it.dateBucketUtc }.takeLast(MAX_CHECKPOINTS)
        saveAllLocked(bounded)
        checkpoint
    }

    fun loadAll(): List<DailyMerkleCheckpoint> = synchronized(lock) {
        loadAllLocked().sortedByDescending { it.dateBucketUtc }
    }

    fun verifyHistory(spkiEncodedPublicKey: ByteArray? = null): MerkleCheckpointHistoryStatus = synchronized(lock) {
        val list = loadAllLocked().sortedByDescending { it.dateBucketUtc }
        if (list.isEmpty()) {
            return MerkleCheckpointHistoryStatus(0, 0, null)
        }
        var validCount = 0
        var sigWarning: String? = null
        var shrinkageWarning: String? = null
        for (idx in list.indices) {
            val cp = list[idx]
            val payload = canonicalPayload(cp.dateBucketUtc, cp.leafCount, cp.rootHash, cp.chainVerified)
            val sigOk = CryptoSecurityHelper.verifySignature(
                payload = payload,
                signature = ApprovalSignature("ECDSA-P256-SHA256", cp.signatureB64, cp.keyFingerprint),
                spkiEncodedPublicKey = spkiEncodedPublicKey
            )
            if (sigOk) {
                validCount++
            } else if (sigWarning == null) {
                sigWarning = "Signature mismatch on checkpoint ${cp.dateBucketUtc}"
            }
            if (idx + 1 < list.size) {
                val older = list[idx + 1]
                if (cp.leafCount < older.leafCount && shrinkageWarning == null) {
                    shrinkageWarning = "Audit log shrank between ${older.dateBucketUtc} (${older.leafCount}) and ${cp.dateBucketUtc} (${cp.leafCount})"
                }
            }
        }
        val warning = sigWarning ?: shrinkageWarning
        MerkleCheckpointHistoryStatus(
            totalDays = list.size,
            validSignatures = validCount,
            latestCheckpoint = list.firstOrNull(),
            driftWarning = warning
        )
    }

    fun clearAll() = synchronized(lock) {
        prefs.edit().remove(KEY_CHECKPOINTS).apply()
    }

    private fun loadAllLocked(): List<DailyMerkleCheckpoint> {
        val raw = prefs.getString(KEY_CHECKPOINTS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        DailyMerkleCheckpoint(
                            dateBucketUtc = o.optString("dateBucketUtc"),
                            leafCount = o.optInt("leafCount", 0),
                            rootHash = o.optString("rootHash"),
                            chainVerified = o.optBoolean("chainVerified", false),
                            signatureB64 = o.optString("signatureB64"),
                            keyFingerprint = o.optString("keyFingerprint"),
                            savedAtMs = o.optLong("savedAtMs", 0L)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun saveAllLocked(items: List<DailyMerkleCheckpoint>) {
        val arr = JSONArray()
        items.forEach { cp ->
            arr.put(
                JSONObject().apply {
                    put("dateBucketUtc", cp.dateBucketUtc)
                    put("leafCount", cp.leafCount)
                    put("rootHash", cp.rootHash)
                    put("chainVerified", cp.chainVerified)
                    put("signatureB64", cp.signatureB64)
                    put("keyFingerprint", cp.keyFingerprint)
                    put("savedAtMs", cp.savedAtMs)
                }
            )
        }
        prefs.edit().putString(KEY_CHECKPOINTS, arr.toString()).apply()
    }

    companion object {
        const val PREFS_NAME = "android_automation_merkle_checkpoints"
        private const val KEY_CHECKPOINTS = "daily_checkpoints_v1"
        private const val MAX_CHECKPOINTS = 60

        fun canonicalPayload(dateBucketUtc: String, leafCount: Int, rootHash: String, chainVerified: Boolean): String =
            "merkle-cp|$dateBucketUtc|$leafCount|$rootHash|$chainVerified"
    }
}
