package com.example.data

import android.content.Context
import com.example.model.ConnectivityFailureSignature
import com.example.model.ConnectivityLearningEvent
import com.example.model.RemediationAction
import com.example.model.RemediationStats
import com.example.model.TransportProfileMemory
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.ln
import kotlin.math.sqrt

/**
 * Persistent, bounded, self-improving connectivity memory store.
 * Tracks per-transport EWMA latency, throughput, drop rates, and captive-portal frequency,
 * plus empirical remediation outcome scores so recovery selection improves over time.
 */
class ConnectivityMemoryStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val lock = Any()

    fun isAutoHealEnabled(): Boolean = prefs.getBoolean(KEY_AUTO_HEAL, true)

    fun setAutoHealEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_HEAL, enabled).apply()
    }

    fun loadProfiles(): List<TransportProfileMemory> = synchronized(lock) {
        val raw = prefs.getString(KEY_PROFILES, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val sig = o.optString("sig").trim()
                    if (sig.isEmpty()) continue
                    add(
                        TransportProfileMemory(
                            signature = sig,
                            successCount = o.optInt("ok", 0),
                            failureCount = o.optInt("fail", 0),
                            droppedCount = o.optInt("drops", 0),
                            captivePortalCount = o.optInt("portal", 0),
                            ewmaLatencyMs = o.optDouble("ewmaLat", 0.0),
                            ewmaDownKbps = o.optDouble("ewmaDown", 0.0),
                            lastLatencyMs = o.optLong("lastLat", 0L),
                            lastSeenAt = o.optString("seen", ""),
                            lastOutcomeOk = o.optBoolean("lastOk", true)
                        )
                    )
                }
            }.sortedByDescending { it.healthScore }
        }.getOrDefault(emptyList())
    }

    fun recordTransportSample(
        signature: String,
        succeeded: Boolean,
        latencyMs: Long = 0L,
        downKbps: Int = 0,
        wasDrop: Boolean = false,
        wasCaptivePortal: Boolean = false
    ): TransportProfileMemory = synchronized(lock) {
        val cleanSig = signature.trim().ifBlank { "Unknown" }
        val all = loadProfiles().associateBy { it.signature }.toMutableMap()
        val prev = all[cleanSig] ?: TransportProfileMemory(signature = cleanSig)
        val alpha = 0.25
        val newLat = if (latencyMs > 0L) {
            if (prev.ewmaLatencyMs <= 0.0) latencyMs.toDouble()
            else (1.0 - alpha) * prev.ewmaLatencyMs + alpha * latencyMs.toDouble()
        } else prev.ewmaLatencyMs
        val newDown = if (downKbps > 0) {
            if (prev.ewmaDownKbps <= 0.0) downKbps.toDouble()
            else (1.0 - alpha) * prev.ewmaDownKbps + alpha * downKbps.toDouble()
        } else prev.ewmaDownKbps

        val updated = prev.copy(
            successCount = prev.successCount + if (succeeded) 1 else 0,
            failureCount = prev.failureCount + if (!succeeded) 1 else 0,
            droppedCount = prev.droppedCount + if (wasDrop) 1 else 0,
            captivePortalCount = prev.captivePortalCount + if (wasCaptivePortal) 1 else 0,
            ewmaLatencyMs = newLat,
            ewmaDownKbps = newDown,
            lastLatencyMs = if (latencyMs > 0L) latencyMs else prev.lastLatencyMs,
            lastSeenAt = nowLabel(),
            lastOutcomeOk = succeeded
        )
        all[cleanSig] = updated
        persistProfiles(all.values.toList())
        updated
    }

    fun loadRemediationStats(): List<RemediationStats> = synchronized(lock) {
        val raw = prefs.getString(KEY_REMEDIATION_STATS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val failure = ConnectivityFailureSignature.fromWire(o.optString("failure"))
                    val action = RemediationAction.fromWire(o.optString("action"))
                    add(
                        RemediationStats(
                            failureSignature = failure,
                            action = action,
                            attempts = o.optInt("attempts", 0),
                            recoveries = o.optInt("recoveries", 0),
                            ewmaRecoveryMs = o.optDouble("ewmaMs", 0.0),
                            lastUsedAt = o.optString("usedAt", "")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    /**
     * Records the empirical outcome of a remediation action so future picks favor strategies
     * that actually restored connectivity quickly on this device.
     */
    fun recordRemediationOutcome(
        transportSignature: String,
        failureSignature: ConnectivityFailureSignature,
        action: RemediationAction,
        recovered: Boolean,
        recoveryMs: Long = 0L,
        note: String = ""
    ) = synchronized(lock) {
        val statsMap = loadRemediationStats()
            .associateBy { "${it.failureSignature.wireValue}:${it.action.wireValue}" }
            .toMutableMap()
        val key = "${failureSignature.wireValue}:${action.wireValue}"
        val prev = statsMap[key] ?: RemediationStats(failureSignature, action)
        val newEwmaMs = if (recovered && recoveryMs > 0L) {
            if (prev.ewmaRecoveryMs <= 0.0) recoveryMs.toDouble()
            else 0.7 * prev.ewmaRecoveryMs + 0.3 * recoveryMs.toDouble()
        } else prev.ewmaRecoveryMs
        statsMap[key] = prev.copy(
            attempts = prev.attempts + 1,
            recoveries = prev.recoveries + if (recovered) 1 else 0,
            ewmaRecoveryMs = newEwmaMs,
            lastUsedAt = nowLabel()
        )
        persistRemediationStats(statsMap.values.toList())

        val events = loadRecentEvents().toMutableList()
        events.add(
            0,
            ConnectivityLearningEvent(
                timestamp = nowLabel(),
                transportSignature = transportSignature.ifBlank { "Unknown" },
                failureSignature = failureSignature,
                actionTaken = action,
                recovered = recovered,
                latencyMs = recoveryMs,
                note = note.take(180)
            )
        )
        persistEvents(events.take(MAX_EVENTS))
    }

    /**
     * Selects the highest-value safe remediation action using UCB1-lite scoring:
     * proven fast recoveries win exploitation, while untried candidates get bounded exploration
     * so the engine adapts when conditions change.
     */
    fun selectBestRemediation(
        failureSignature: ConnectivityFailureSignature,
        candidates: List<RemediationAction>
    ): RemediationAction {
        if (candidates.isEmpty()) return RemediationAction.RESCAN_INTERFACES
        if (candidates.size == 1) return candidates.first()

        val statsForFailure = loadRemediationStats()
            .filter { it.failureSignature == failureSignature }
            .associateBy { it.action }
        val totalAttempts = statsForFailure.values.sumOf { it.attempts }.coerceAtLeast(1)

        return candidates.maxByOrNull { candidate ->
            val s = statsForFailure[candidate]
            if (s == null || s.attempts == 0) {
                // High exploration prior for untried safe candidate (ordered slightly by caller preference)
                1.05 - (candidates.indexOf(candidate) * 0.02)
            } else {
                val empirical = (s.recoveries + 0.5) / (s.attempts + 1.0)
                val explore = 0.25 * sqrt(ln(totalAttempts + 1.0) / s.attempts.toDouble())
                val speedBonus = if (s.ewmaRecoveryMs in 1.0..1500.0) 0.06 else 0.0
                empirical + explore + speedBonus
            }
        } ?: candidates.first()
    }

    fun loadRecentEvents(): List<ConnectivityLearningEvent> = synchronized(lock) {
        val raw = prefs.getString(KEY_EVENTS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        ConnectivityLearningEvent(
                            timestamp = o.optString("ts", ""),
                            transportSignature = o.optString("sig", "Unknown"),
                            failureSignature = ConnectivityFailureSignature.fromWire(o.optString("failure")),
                            actionTaken = RemediationAction.fromWire(o.optString("action")),
                            recovered = o.optBoolean("ok", false),
                            latencyMs = o.optLong("lat", 0L),
                            note = o.optString("note", "")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun clearAll() = synchronized(lock) {
        prefs.edit()
            .remove(KEY_PROFILES)
            .remove(KEY_REMEDIATION_STATS)
            .remove(KEY_EVENTS)
            .apply()
    }

    private fun persistProfiles(profiles: List<TransportProfileMemory>) {
        val arr = JSONArray()
        profiles.take(MAX_PROFILES).forEach { p ->
            arr.put(
                JSONObject().apply {
                    put("sig", p.signature)
                    put("ok", p.successCount)
                    put("fail", p.failureCount)
                    put("drops", p.droppedCount)
                    put("portal", p.captivePortalCount)
                    put("ewmaLat", p.ewmaLatencyMs)
                    put("ewmaDown", p.ewmaDownKbps)
                    put("lastLat", p.lastLatencyMs)
                    put("seen", p.lastSeenAt)
                    put("lastOk", p.lastOutcomeOk)
                }
            )
        }
        prefs.edit().putString(KEY_PROFILES, arr.toString()).apply()
    }

    private fun persistRemediationStats(stats: List<RemediationStats>) {
        val arr = JSONArray()
        stats.take(MAX_STATS).forEach { s ->
            arr.put(
                JSONObject().apply {
                    put("failure", s.failureSignature.wireValue)
                    put("action", s.action.wireValue)
                    put("attempts", s.attempts)
                    put("recoveries", s.recoveries)
                    put("ewmaMs", s.ewmaRecoveryMs)
                    put("usedAt", s.lastUsedAt)
                }
            )
        }
        prefs.edit().putString(KEY_REMEDIATION_STATS, arr.toString()).apply()
    }

    private fun persistEvents(events: List<ConnectivityLearningEvent>) {
        val arr = JSONArray()
        events.take(MAX_EVENTS).forEach { e ->
            arr.put(
                JSONObject().apply {
                    put("ts", e.timestamp)
                    put("sig", e.transportSignature)
                    put("failure", e.failureSignature.wireValue)
                    put("action", e.actionTaken.wireValue)
                    put("ok", e.recovered)
                    put("lat", e.latencyMs)
                    put("note", e.note)
                }
            )
        }
        prefs.edit().putString(KEY_EVENTS, arr.toString()).apply()
    }

    private fun nowLabel(): String =
        SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())

    companion object {
        const val PREFS_NAME = "android_automation_connectivity_memory"
        private const val KEY_AUTO_HEAL = "auto_heal_enabled"
        private const val KEY_PROFILES = "transport_profiles"
        private const val KEY_REMEDIATION_STATS = "remediation_stats"
        private const val KEY_EVENTS = "learning_events"
        private const val MAX_PROFILES = 40
        private const val MAX_STATS = 64
        private const val MAX_EVENTS = 120
    }
}
