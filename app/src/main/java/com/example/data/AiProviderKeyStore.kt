package com.example.data

import android.content.Context
import com.example.model.AiProvider
import com.example.model.CommandMacro
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Device-only Keystore AES-256-GCM encrypted store for optional third-party AI provider
 * API keys (Grok, ChatGPT, Claude, Perplexity, DeepSeek), active provider/model choices,
 * and saved Governance Terminal command macros.
 *
 * Gemini requires NO API key (handled securely via Firebase AI Logic + App Check).
 */
class AiProviderKeyStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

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
        val raw = prefs.getString("key_${provider.id}", "") ?: ""
        return KeystoreCipher.decrypt(raw)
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
        macros.take(30).forEach { m ->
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
        private const val KEY_MACROS = "saved_command_macros"
    }
}
