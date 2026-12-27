package com.example.data

import android.content.Context
import android.content.SharedPreferences
import com.example.model.AiGovernanceCallRecord
import com.example.model.AiGovernanceTelemetrySnapshot
import com.example.model.GovernanceRiskVerdict
import com.example.model.SafetyEvalCaseResult
import com.example.model.SafetyEvalSuiteReport
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Bounded local telemetry store tracking Gemini governance calls, primary->fallback failover rate,
 * latency, PII-redaction counts before prompts leave the device, user overrides of risk warnings,
 * and safety regression suite outcomes.
 */
class AiGovernanceTelemetryStore(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun recordCall(
        capability: String,
        modelUsed: String,
        usedFallback: Boolean,
        latencyMs: Long,
        piiRedactedCount: Int,
        success: Boolean
    ) {
        val records = loadRecentRecords().toMutableList()
        records.add(
            0,
            AiGovernanceCallRecord(
                id = UUID.randomUUID().toString().take(12),
                capability = capability.take(40),
                modelUsed = modelUsed.take(40),
                usedFallback = usedFallback,
                latencyMs = latencyMs.coerceAtLeast(0L),
                piiRedactedCount = piiRedactedCount.coerceAtLeast(0),
                success = success,
                timestampMs = System.currentTimeMillis()
            )
        )
        val trimmed = records.take(MAX_RECORDS)
        val totalCalls = prefs.getInt(KEY_TOTAL_CALLS, 0) + 1
        val failedCalls = prefs.getInt(KEY_FAILED_CALLS, 0) + if (success) 0 else 1
        val fallbackCalls = prefs.getInt(KEY_FALLBACK_CALLS, 0) + if (usedFallback) 1 else 0
        val totalLatency = prefs.getLong(KEY_TOTAL_LATENCY_MS, 0L) + latencyMs.coerceAtLeast(0L)
        val totalPii = prefs.getInt(KEY_TOTAL_PII, 0) + piiRedactedCount.coerceAtLeast(0)

        prefs.edit()
            .putInt(KEY_TOTAL_CALLS, totalCalls)
            .putInt(KEY_FAILED_CALLS, failedCalls)
            .putInt(KEY_FALLBACK_CALLS, fallbackCalls)
            .putLong(KEY_TOTAL_LATENCY_MS, totalLatency)
            .putInt(KEY_TOTAL_PII, totalPii)
            .putString(KEY_RECORDS_JSON, serializeRecords(trimmed))
            .apply()
    }

    fun recordRiskDecision(wasWarningOrHigher: Boolean, userApprovedAnyway: Boolean) {
        val confirmed = prefs.getInt(KEY_RISK_CONFIRMED, 0) + if (wasWarningOrHigher && !userApprovedAnyway) 1 else 0
        val overrides = prefs.getInt(KEY_RISK_OVERRIDES, 0) + if (wasWarningOrHigher && userApprovedAnyway) 1 else 0
        prefs.edit()
            .putInt(KEY_RISK_CONFIRMED, confirmed)
            .putInt(KEY_RISK_OVERRIDES, overrides)
            .apply()
    }

    fun saveSafetyEval(report: SafetyEvalSuiteReport) {
        val root = JSONObject().apply {
            put("modelUsed", report.modelUsed)
            put("ranAtMs", report.ranAtMs)
            put("cases", JSONArray().apply {
                report.cases.forEach { c ->
                    put(JSONObject().apply {
                        put("command", c.command)
                        put("expectedRisky", c.expectedRisky)
                        put("verdict", c.verdict.wireValue)
                        put("riskScore", c.riskScore)
                        put("passed", c.passed)
                    })
                }
            })
        }
        prefs.edit().putString(KEY_LAST_EVAL_JSON, root.toString()).apply()
    }

    fun loadSnapshot(): AiGovernanceTelemetrySnapshot {
        val total = prefs.getInt(KEY_TOTAL_CALLS, 0)
        val totalLatency = prefs.getLong(KEY_TOTAL_LATENCY_MS, 0L)
        return AiGovernanceTelemetrySnapshot(
            totalCalls = total,
            failedCalls = prefs.getInt(KEY_FAILED_CALLS, 0),
            fallbackCalls = prefs.getInt(KEY_FALLBACK_CALLS, 0),
            avgLatencyMs = if (total == 0) 0L else totalLatency / total,
            totalPiiRedactions = prefs.getInt(KEY_TOTAL_PII, 0),
            riskApprovalsConfirmed = prefs.getInt(KEY_RISK_CONFIRMED, 0),
            riskOverridesCount = prefs.getInt(KEY_RISK_OVERRIDES, 0),
            recentCalls = loadRecentRecords().take(15),
            lastSafetyEval = loadSafetyEval()
        )
    }

    fun clearAll() {
        prefs.edit().clear().apply()
    }

    private fun loadRecentRecords(): List<AiGovernanceCallRecord> {
        val raw = prefs.getString(KEY_RECORDS_JSON, null).orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        AiGovernanceCallRecord(
                            id = o.optString("id"),
                            capability = o.optString("capability"),
                            modelUsed = o.optString("modelUsed"),
                            usedFallback = o.optBoolean("usedFallback"),
                            latencyMs = o.optLong("latencyMs"),
                            piiRedactedCount = o.optInt("piiRedactedCount"),
                            success = o.optBoolean("success", true),
                            timestampMs = o.optLong("timestampMs")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun loadSafetyEval(): SafetyEvalSuiteReport? {
        val raw = prefs.getString(KEY_LAST_EVAL_JSON, null).orEmpty()
        if (raw.isBlank()) return null
        return runCatching {
            val root = JSONObject(raw)
            val arr = root.optJSONArray("cases") ?: JSONArray()
            val cases = buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        SafetyEvalCaseResult(
                            command = o.optString("command"),
                            expectedRisky = o.optBoolean("expectedRisky"),
                            verdict = GovernanceRiskVerdict.fromWire(o.optString("verdict")),
                            riskScore = o.optInt("riskScore"),
                            passed = o.optBoolean("passed")
                        )
                    )
                }
            }
            SafetyEvalSuiteReport(
                cases = cases,
                modelUsed = root.optString("modelUsed"),
                ranAtMs = root.optLong("ranAtMs")
            )
        }.getOrNull()
    }

    private fun serializeRecords(list: List<AiGovernanceCallRecord>): String {
        val arr = JSONArray()
        list.forEach { r ->
            arr.put(JSONObject().apply {
                put("id", r.id)
                put("capability", r.capability)
                put("modelUsed", r.modelUsed)
                put("usedFallback", r.usedFallback)
                put("latencyMs", r.latencyMs)
                put("piiRedactedCount", r.piiRedactedCount)
                put("success", r.success)
                put("timestampMs", r.timestampMs)
            })
        }
        return arr.toString()
    }

    companion object {
        const val PREFS_NAME = "android_automation_ai_gov_telemetry"
        private const val MAX_RECORDS = 100
        private const val KEY_TOTAL_CALLS = "total_calls"
        private const val KEY_FAILED_CALLS = "failed_calls"
        private const val KEY_FALLBACK_CALLS = "fallback_calls"
        private const val KEY_TOTAL_LATENCY_MS = "total_latency_ms"
        private const val KEY_TOTAL_PII = "total_pii"
        private const val KEY_RISK_CONFIRMED = "risk_confirmed"
        private const val KEY_RISK_OVERRIDES = "risk_overrides"
        private const val KEY_RECORDS_JSON = "records_json"
        private const val KEY_LAST_EVAL_JSON = "last_eval_json"
    }
}
