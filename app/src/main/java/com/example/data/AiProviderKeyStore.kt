package com.example.data

import android.content.Context
import com.example.model.AiProvider
import com.example.model.ChatThread
import com.example.model.CommandMacro
import com.example.model.PromptTemplate
import com.example.model.ProviderUsageStats
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Device-only Keystore AES-256-GCM encrypted store for optional third-party AI provider
 * API keys (Grok, ChatGPT, Claude, Perplexity, DeepSeek), active provider/model choices,
 * usage telemetry, fallback routing toggle, chat threads, prompt library, and saved macros.
 *
 * Gemini requires NO API key (handled securely via Firebase AI Logic + App Check).
 */
class AiProviderKeyStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val usageLock = Any()
    private val summaryLock = Any()

    fun loadActiveProvider(): AiProvider =
        AiProvider.fromId(prefs.getString(KEY_ACTIVE_PROVIDER, AiProvider.GEMINI.id))

    fun saveActiveProvider(provider: AiProvider) {
        prefs.edit().putString(KEY_ACTIVE_PROVIDER, provider.id).apply()
    }

    fun loadSelectedModel(provider: AiProvider): String {
        val saved = prefs.getString("model_${provider.id}", null)
        return if (!saved.isNullOrBlank()) saved else provider.defaultModel
    }

    fun saveSelectedModel(provider: AiProvider, model: String) {
        prefs.edit().putString("model_${provider.id}", model.trim()).apply()
    }

    fun loadApiKey(provider: AiProvider): String {
        if (!provider.requiresApiKey) return ""
        val keyName = "key_${provider.id}"
        val raw = prefs.getString(keyName, "") ?: ""
        val allowLegacy = !prefs.getBoolean(KEY_LEGACY_MIGRATED, false)
        val decrypted = KeystoreCipher.decrypt(raw, allowLegacyPlaintext = allowLegacy)
        if (allowLegacy && raw.isNotEmpty() && !KeystoreCipher.isEncrypted(raw) && decrypted.isNotEmpty()) {
            prefs.edit().putString(keyName, KeystoreCipher.encrypt(decrypted)).apply()
        }
        return decrypted
    }

    fun finalizeLegacyMigration() {
        if (prefs.getBoolean(KEY_LEGACY_MIGRATED, false)) return
        AiProvider.entries.filter { it.requiresApiKey }.forEach { loadApiKey(it) }
        prefs.edit().putBoolean(KEY_LEGACY_MIGRATED, true).apply()
    }

    fun saveApiKey(provider: AiProvider, apiKey: String) {
        if (!provider.requiresApiKey) return
        val trimmed = apiKey.trim()
        if (trimmed.isEmpty()) {
            prefs.edit().remove("key_${provider.id}").apply()
        } else {
            prefs.edit().putString("key_${provider.id}", KeystoreCipher.encrypt(trimmed)).apply()
        }
    }

    fun clearApiKey(provider: AiProvider) {
        prefs.edit().remove("key_${provider.id}").apply()
    }

    fun configuredMap(): Map<AiProvider, Boolean> =
        AiProvider.entries.associateWith { provider ->
            !provider.requiresApiKey || loadApiKey(provider).length >= 12
        }

    fun isAutoFallbackEnabled(): Boolean = prefs.getBoolean(KEY_AUTO_FALLBACK, true)

    fun setAutoFallbackEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_FALLBACK, enabled).apply()
    }

    // --- Usage Telemetry ---

    fun recordUsage(provider: AiProvider, latencyMs: Long, estimatedTokens: Long, isError: Boolean) {
        synchronized(usageLock) {
            val cur = loadUsageStats()[provider] ?: ProviderUsageStats()
            val updated = cur.copy(
                calls = cur.calls + 1,
                errors = cur.errors + if (isError) 1 else 0,
                totalLatencyMs = cur.totalLatencyMs + latencyMs.coerceAtLeast(0L),
                estimatedTokens = cur.estimatedTokens + estimatedTokens.coerceAtLeast(0L)
            )
            val json = JSONObject().apply {
                put("calls", updated.calls)
                put("errors", updated.errors)
                put("totalLatencyMs", updated.totalLatencyMs)
                put("estimatedTokens", updated.estimatedTokens)
            }
            prefs.edit().putString("usage_${provider.id}", json.toString()).apply()
        }
    }

    fun loadUsageStats(): Map<AiProvider, ProviderUsageStats> = synchronized(usageLock) {
        AiProvider.entries.associateWith { p ->
            val raw = prefs.getString("usage_${p.id}", null)
            if (raw.isNullOrBlank()) ProviderUsageStats()
            else runCatching {
                val j = JSONObject(raw)
                ProviderUsageStats(
                    calls = j.optInt("calls", 0),
                    errors = j.optInt("errors", 0),
                    totalLatencyMs = j.optLong("totalLatencyMs", 0L),
                    estimatedTokens = j.optLong("estimatedTokens", 0L)
                )
            }.getOrDefault(ProviderUsageStats())
        }
    }

    // --- Chat Threads ---

    fun loadThreads(): List<ChatThread> {
        val raw = prefs.getString(KEY_THREADS, null) ?: return listOf(defaultThread())
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("id").trim()
                    val title = o.optString("title").trim()
                    if (id.isNotEmpty() && title.isNotEmpty()) {
                        add(ChatThread(id, title, o.optString("agentId").takeIf { it.isNotBlank() }, o.optString("createdAt")))
                    }
                }
            }.ifEmpty { listOf(defaultThread()) }
        }.getOrDefault(listOf(defaultThread()))
    }

    fun saveThreads(threads: List<ChatThread>) {
        val arr = JSONArray()
        threads.take(20).forEach { t ->
            arr.put(
                JSONObject().apply {
                    put("id", t.id)
                    put("title", t.title)
                    put("agentId", t.agentId.orEmpty())
                    put("createdAt", t.createdAt)
                }
            )
        }
        prefs.edit().putString(KEY_THREADS, arr.toString()).apply()
    }

    private fun defaultThread() = ChatThread("thread_main", "Main Ops", null, "default")

    fun loadThreadSummaries(): Map<String, String> = synchronized(summaryLock) {
        val raw = prefs.getString(KEY_THREAD_SUMMARIES, null) ?: return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            buildMap {
                obj.keys().forEach { key ->
                    val valStr = obj.optString(key, "").trim()
                    if (key.isNotBlank() && valStr.isNotBlank()) put(key, valStr)
                }
            }
        }.getOrDefault(emptyMap())
    }

    fun saveThreadSummary(threadId: String, summary: String) {
        val cleanId = threadId.trim()
        if (cleanId.isEmpty()) return
        synchronized(summaryLock) {
            val current = loadThreadSummaries().toMutableMap()
            val trimmed = summary.trim()
            if (trimmed.isEmpty()) current.remove(cleanId) else current[cleanId] = trimmed.take(4000)
            val obj = JSONObject()
            current.forEach { (k, v) -> obj.put(k, v) }
            prefs.edit().putString(KEY_THREAD_SUMMARIES, obj.toString()).apply()
        }
    }

    // --- Prompt Library ---

    fun loadPrompts(): List<PromptTemplate> {
        val raw = prefs.getString(KEY_PROMPTS, null) ?: return defaultPrompts()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val label = o.optString("label").trim()
                    val prompt = o.optString("prompt").trim()
                    if (label.isNotEmpty() && prompt.isNotEmpty()) {
                        add(PromptTemplate(o.optString("id").ifBlank { UUID.randomUUID().toString() }, label, prompt))
                    }
                }
            }.ifEmpty { defaultPrompts() }
        }.getOrDefault(defaultPrompts())
    }

    fun savePrompts(prompts: List<PromptTemplate>) {
        val arr = JSONArray()
        prompts.take(30).forEach { p ->
            arr.put(
                JSONObject().apply {
                    put("id", p.id)
                    put("label", p.label)
                    put("prompt", p.prompt)
                }
            )
        }
        prefs.edit().putString(KEY_PROMPTS, arr.toString()).apply()
    }

    private fun defaultPrompts(): List<PromptTemplate> = listOf(
        PromptTemplate("pmt_risk", "Risk Audit", "Review my Notes Vault and Knowledge Graph for top 3 operational or security risks, with concrete mitigation steps."),
        PromptTemplate("pmt_triage", "Shell Triage", "Give me a safe read-only bash diagnostic command block to inspect Tailscale connectivity, disk space, and Node processes."),
        PromptTemplate("pmt_runbook", "Runbook Draft", "Turn our recent notes into a crisp 5-step incident response checklist suitable for a Vault note.")
    )

    // --- Saved Command Macros ---

    fun loadMacros(): List<CommandMacro> {
        val raw = prefs.getString(KEY_MACROS, null) ?: return defaultMacros()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val label = obj.optString("label").trim()
                    val cmd = obj.optString("command").trim()
                    if (label.isNotEmpty() && cmd.isNotEmpty()) {
                        add(
                            CommandMacro(
                                id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                                label = label,
                                command = cmd,
                                mode = obj.optString("mode", "isolated")
                            )
                        )
                    }
                }
            }.ifEmpty { defaultMacros() }
        }.getOrDefault(defaultMacros())
    }

    fun saveMacros(macros: List<CommandMacro>) {
        val arr = JSONArray()
        macros.take(80).forEach { m ->
            arr.put(
                JSONObject().apply {
                    put("id", m.id)
                    put("label", m.label)
                    put("command", m.command)
                    put("mode", m.mode)
                }
            )
        }
        prefs.edit().putString(KEY_MACROS, arr.toString()).apply()
    }

    private fun defaultMacros(): List<CommandMacro> = listOf(
        CommandMacro("macro_git", "Git Health", "git status --short --branch && git log -n 5 --oneline", "isolated"),
        CommandMacro("macro_disk", "Storage Check", "df -h . && du -sh .", "isolated"),
        CommandMacro("macro_net", "Tailscale Status", "tailscale status", "isolated"),
        CommandMacro("macro_procs", "Node Processes", "ps aux | grep -i node", "isolated")
    )

    companion object {
        private const val PREFS_NAME = "android_automation_ai_providers"
        private const val KEY_ACTIVE_PROVIDER = "active_provider"
        private const val KEY_AUTO_FALLBACK = "auto_fallback_enabled"
        private const val KEY_MACROS = "saved_command_macros"
        private const val KEY_THREADS = "chat_threads"
        private const val KEY_THREAD_SUMMARIES = "chat_thread_summaries"
        private const val KEY_PROMPTS = "prompt_library"
        private const val KEY_LEGACY_MIGRATED = "keystore_legacy_migrated_v1"
    }
}
