package com.example.data

import android.content.Context
import com.example.model.ServerConfig

/**
 * Private app-only preference store (allowBackup=false + explicit dataExtractionRules).
 * Encrypts API bearer and local approval tokens with Android Keystore AES-256-GCM
 * and keeps both tokens strictly separated.
 */
class ServerConfigStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): ServerConfig {
        val rawBearer = prefs.getString(KEY_AUTH_TOKEN, "") ?: ""
        val rawApproval = prefs.getString(KEY_APPROVAL_TOKEN, "") ?: ""
        val bearer = KeystoreCipher.decrypt(rawBearer)
        val approval = KeystoreCipher.decrypt(rawApproval)

        // Transparently upgrade any legacy plaintext token to encrypted storage
        if (rawBearer.isNotEmpty() && !KeystoreCipher.isEncrypted(rawBearer) && bearer.isNotEmpty()) {
            prefs.edit().putString(KEY_AUTH_TOKEN, KeystoreCipher.encrypt(bearer)).apply()
        }
        if (rawApproval.isNotEmpty() && !KeystoreCipher.isEncrypted(rawApproval) && approval.isNotEmpty()) {
            prefs.edit().putString(KEY_APPROVAL_TOKEN, KeystoreCipher.encrypt(approval)).apply()
        }

        return ServerConfig(
            host = prefs.getString(KEY_HOST, "") ?: "",
            port = prefs.getInt(KEY_PORT, 3000),
            authToken = bearer,
            approvalToken = approval
        )
    }

    fun save(config: ServerConfig) {
        prefs.edit()
            .putString(KEY_HOST, config.host.trim())
            .putInt(KEY_PORT, config.port)
            .putString(KEY_AUTH_TOKEN, KeystoreCipher.encrypt(config.authToken.trim()))
            .putString(KEY_APPROVAL_TOKEN, KeystoreCipher.encrypt(config.approvalToken.trim()))
            .apply()
    }

    fun clearTokens() {
        prefs.edit()
            .remove(KEY_AUTH_TOKEN)
            .remove(KEY_APPROVAL_TOKEN)
            .apply()
    }

    fun loadVariation(): String? = prefs.getString(KEY_VARIATION, null)

    fun saveVariation(variationId: String) {
        prefs.edit().putString(KEY_VARIATION, variationId).apply()
    }

    fun loadPollIntervalSeconds(): Int = prefs.getInt(KEY_POLL_SECONDS, 0)

    fun savePollIntervalSeconds(seconds: Int) {
        prefs.edit().putInt(KEY_POLL_SECONDS, seconds).apply()
    }

    companion object {
        private const val PREFS_NAME = "android_automation_ai_studio_cfg"
        private const val KEY_HOST = "host"
        private const val KEY_PORT = "port"
        private const val KEY_AUTH_TOKEN = "auth_token"
        private const val KEY_APPROVAL_TOKEN = "approval_token"
        private const val KEY_VARIATION = "visual_variation"
        private const val KEY_POLL_SECONDS = "poll_interval_seconds"
    }
}
