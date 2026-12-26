package com.example.data

import android.content.Context
import com.example.domain.ApprovalSignature
import com.example.domain.CryptoSecurityHelper
import com.example.model.AuditEntry
import org.json.JSONArray
import org.json.JSONObject

data class PersistedAuditRecord(
    val seq: Long,
    val time: String,
    val event: String,
    val summary: String,
    val prevHash: String,
    val entryHash: String,
    val signatureB64: String,
    val keyFingerprint: String
) {
    fun toAuditEntry(): AuditEntry = AuditEntry(time = time, event = event, summary = summary)
}

data class PersistedAuditVerification(
    val recordCount: Int,
    val headHashShort: String,
    val verified: Boolean,
    val firstBrokenSeq: Long? = null,
    val signatureFailures: Int = 0
)

/**
 * Append-only persisted SHA-256 hash-chained and ECDSA-signed audit trail.
 * Survives app restarts so operators can detect retroactive local tampering.
 */
class SignedAuditLogStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val lock = Any()

    fun append(entry: AuditEntry): PersistedAuditRecord = synchronized(lock) {
        val current = loadAllLocked().toMutableList()
        val last = current.lastOrNull()
        val nextSeq = (last?.seq ?: 0L) + 1L
        val prevHash = last?.entryHash ?: GENESIS_HASH
        val canonicalPayload = canonicalString(nextSeq, prevHash, entry.time, entry.event, entry.summary)
        val entryHash = CryptoSecurityHelper.sha256Hex(canonicalPayload)
        val sig = CryptoSecurityHelper.signApprovalPayload(entryHash)

        val record = PersistedAuditRecord(
            seq = nextSeq,
            time = entry.time,
            event = entry.event,
            summary = entry.summary,
            prevHash = prevHash,
            entryHash = entryHash,
            signatureB64 = sig.signatureB64,
            keyFingerprint = sig.keyFingerprint
        )
        current.add(record)
        val bounded = if (current.size > MAX_RECORDS) current.takeLast(MAX_RECORDS) else current
        saveAllLocked(bounded)
        record
    }

    fun syncNewEntries(entriesNewestFirst: List<AuditEntry>) = synchronized(lock) {
        if (entriesNewestFirst.isEmpty()) return
        val existingKeys = loadAllLocked().map { "${it.time}|${it.event}|${it.summary}" }.toHashSet()
        entriesNewestFirst.asReversed().forEach { entry ->
            val key = "${entry.time}|${entry.event}|${entry.summary}"
            if (key !in existingKeys) {
                append(entry)
                existingKeys.add(key)
            }
        }
    }

    fun loadAll(): List<PersistedAuditRecord> = synchronized(lock) { loadAllLocked() }

    fun loadRecentAuditEntries(limit: Int = 50): List<AuditEntry> =
        loadAll().takeLast(limit).asReversed().map { it.toAuditEntry() }

    fun verifyChain(spkiEncodedPublicKey: ByteArray? = null): PersistedAuditVerification = synchronized(lock) {
        val records = loadAllLocked()
        if (records.isEmpty()) {
            return PersistedAuditVerification(0, "00000000", verified = true)
        }
        var expectedPrev = records.first().prevHash
        var firstBroken: Long? = null
        var sigFailures = 0

        records.forEachIndexed { idx, rec ->
            val linkValid = idx == 0 || rec.prevHash == expectedPrev
            val computedHash = CryptoSecurityHelper.sha256Hex(
                canonicalString(rec.seq, rec.prevHash, rec.time, rec.event, rec.summary)
            )
            val hashValid = computedHash == rec.entryHash
            val sigValid = if (rec.signatureB64.isNotBlank()) {
                CryptoSecurityHelper.verifySignature(
                    payload = rec.entryHash,
                    signature = ApprovalSignature(
                        algorithm = "ECDSA-P256-SHA256",
                        signatureB64 = rec.signatureB64,
                        keyFingerprint = rec.keyFingerprint
                    ),
                    spkiEncodedPublicKey = spkiEncodedPublicKey
                )
            } else true
            if (!sigValid) sigFailures++
            if ((!linkValid || !hashValid) && firstBroken == null) {
                firstBroken = rec.seq
            }
            expectedPrev = rec.entryHash
        }

        PersistedAuditVerification(
            recordCount = records.size,
            headHashShort = records.last().entryHash.take(12),
            verified = firstBroken == null && sigFailures == 0,
            firstBrokenSeq = firstBroken,
            signatureFailures = sigFailures
        )
    }

    fun exportVerifiedJson(): String = synchronized(lock) {
        val records = loadAllLocked()
        val status = verifyChain()
        JSONObject().apply {
            put("schema", "android-automation.signed-audit.v1")
            put("verified", status.verified)
            put("headHashShort", status.headHashShort)
            put("recordCount", status.recordCount)
            put("signatureFailures", status.signatureFailures)
            put("records", serializeRecords(records))
        }.toString(2)
    }

    fun clear() = synchronized(lock) {
        prefs.edit().remove(KEY_RECORDS).apply()
    }

    private fun loadAllLocked(): List<PersistedAuditRecord> {
        val raw = prefs.getString(KEY_RECORDS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        PersistedAuditRecord(
                            seq = o.optLong("seq", 0L),
                            time = o.optString("time", ""),
                            event = o.optString("event", ""),
                            summary = o.optString("summary", ""),
                            prevHash = o.optString("prevHash", GENESIS_HASH),
                            entryHash = o.optString("entryHash", ""),
                            signatureB64 = o.optString("signatureB64", ""),
                            keyFingerprint = o.optString("keyFingerprint", "")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun saveAllLocked(records: List<PersistedAuditRecord>) {
        prefs.edit().putString(KEY_RECORDS, serializeRecords(records).toString()).apply()
    }

    private fun serializeRecords(records: List<PersistedAuditRecord>): JSONArray {
        val arr = JSONArray()
        records.forEach { r ->
            arr.put(
                JSONObject().apply {
                    put("seq", r.seq)
                    put("time", r.time)
                    put("event", r.event)
                    put("summary", r.summary)
                    put("prevHash", r.prevHash)
                    put("entryHash", r.entryHash)
                    put("signatureB64", r.signatureB64)
                    put("keyFingerprint", r.keyFingerprint)
                }
            )
        }
        return arr
    }

    companion object {
        const val PREFS_NAME = "android_automation_signed_audit"
        const val KEY_RECORDS = "audit_chain_records_v1"
        private const val GENESIS_HASH = "GENESIS"
        private const val MAX_RECORDS = 250

        fun canonicalString(seq: Long, prevHash: String, time: String, event: String, summary: String): String =
            "$seq|$prevHash|$time|$event|$summary"
    }
}
