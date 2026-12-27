package com.example.domain

import com.example.data.PersistedAuditRecord
import com.example.data.PersistedAuditVerification
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class MerkleProofStep(
    val siblingHash: String,
    val siblingIsLeft: Boolean
)

data class MerkleInclusionProof(
    val recordSeq: Long,
    val leafHash: String,
    val rootHash: String,
    val steps: List<MerkleProofStep>
)

data class MerkleAuditSummary(
    val dateBucketUtc: String,
    val leafCount: Int,
    val rootHash: String,
    val chainVerified: Boolean,
    val proofVerified: Boolean
)

/**
 * Domain-separated SHA-256 Merkle tree generator and inclusion-proof verifier over
 * tamper-evident [PersistedAuditRecord] chains for zero-trust compliance exports.
 */
object MerkleAuditProofEngine {

    private const val LEAF_PREFIX = "leaf:"
    private const val NODE_PREFIX = "node:"

    fun leafHash(record: PersistedAuditRecord): String =
        CryptoSecurityHelper.sha256Hex(
            "$LEAF_PREFIX${record.seq}|${record.entryHash}|${record.signatureB64}"
        )

    private fun parentHash(left: String, right: String): String =
        CryptoSecurityHelper.sha256Hex("$NODE_PREFIX$left|$right")

    fun computeRoot(records: List<PersistedAuditRecord>): String {
        if (records.isEmpty()) return CryptoSecurityHelper.sha256Hex("empty-merkle-tree")
        var level = records.map { leafHash(it) }
        while (level.size > 1) {
            level = buildNextLevel(level)
        }
        return level.single()
    }

    fun generateInclusionProof(
        records: List<PersistedAuditRecord>,
        targetSeq: Long
    ): MerkleInclusionProof? {
        val targetIndex = records.indexOfFirst { it.seq == targetSeq }
        if (targetIndex < 0) return null
        val leaves = records.map { leafHash(it) }
        var idx = targetIndex
        var level = leaves
        val steps = mutableListOf<MerkleProofStep>()
        while (level.size > 1) {
            val isRightChild = (idx % 2) == 1
            val siblingIdx = if (isRightChild) idx - 1 else minOf(idx + 1, level.lastIndex)
            steps.add(
                MerkleProofStep(
                    siblingHash = level[siblingIdx],
                    siblingIsLeft = isRightChild
                )
            )
            level = buildNextLevel(level)
            idx /= 2
        }
        return MerkleInclusionProof(
            recordSeq = targetSeq,
            leafHash = leaves[targetIndex],
            rootHash = level.single(),
            steps = steps
        )
    }

    fun verifyInclusionProof(proof: MerkleInclusionProof): Boolean {
        var current = proof.leafHash
        proof.steps.forEach { step ->
            current = if (step.siblingIsLeft) {
                parentHash(step.siblingHash, current)
            } else {
                parentHash(current, step.siblingHash)
            }
        }
        return current == proof.rootHash
    }

    fun summarize(
        records: List<PersistedAuditRecord>,
        verification: PersistedAuditVerification
    ): MerkleAuditSummary {
        val df = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val root = computeRoot(records)
        val latestProofOk = records.lastOrNull()?.let { latest ->
            generateInclusionProof(records, latest.seq)?.let { verifyInclusionProof(it) } ?: false
        } ?: true
        return MerkleAuditSummary(
            dateBucketUtc = df.format(Date()),
            leafCount = records.size,
            rootHash = root,
            chainVerified = verification.verified,
            proofVerified = latestProofOk
        )
    }

    fun exportProofBundleJson(
        records: List<PersistedAuditRecord>,
        verification: PersistedAuditVerification,
        sampleSeq: Long? = records.lastOrNull()?.seq
    ): String {
        val summary = summarize(records, verification)
        val sampleProof = sampleSeq?.let { generateInclusionProof(records, it) }
        return JSONObject().apply {
            put("schema", "android-automation.merkle-audit-proof.v1")
            put("dateBucketUtc", summary.dateBucketUtc)
            put("leafCount", summary.leafCount)
            put("merkleRoot", summary.rootHash)
            put("chainVerified", verification.verified)
            put("signatureFailures", verification.signatureFailures)
            put("headHashShort", verification.headHashShort)
            put("leaves", JSONArray().apply {
                records.forEach { r ->
                    put(JSONObject().apply {
                        put("seq", r.seq)
                        put("time", r.time)
                        put("event", r.event)
                        put("leafHash", leafHash(r))
                    })
                }
            })
            if (sampleProof != null) {
                put("sampleInclusionProof", JSONObject().apply {
                    put("recordSeq", sampleProof.recordSeq)
                    put("leafHash", sampleProof.leafHash)
                    put("rootHash", sampleProof.rootHash)
                    put("verified", verifyInclusionProof(sampleProof))
                    put("steps", JSONArray().apply {
                        sampleProof.steps.forEach { s ->
                            put(JSONObject().apply {
                                put("siblingHash", s.siblingHash)
                                put("siblingIsLeft", s.siblingIsLeft)
                            })
                        }
                    })
                })
            }
        }.toString(2)
    }

    private fun buildNextLevel(level: List<String>): List<String> = buildList {
        var i = 0
        while (i < level.size) {
            val left = level[i]
            val right = if (i + 1 < level.size) level[i + 1] else level[i]
            add(parentHash(left, right))
            i += 2
        }
    }
}
