package com.example.data

import android.content.Context
import com.example.model.DefaultPlaybooks
import com.example.model.DiagnosticBaseline
import com.example.model.ServerConfig
import com.example.model.ServerProfile
import com.example.model.WorkflowPlaybook
import com.example.model.WorkflowStep
import com.example.model.WorkflowStepKind
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Private app-only preference store (allowBackup=false + explicit dataExtractionRules).
 * Encrypts API bearer and local approval tokens with Android Keystore AES-256-GCM
 * and supports named multi-host Tailscale profiles, diagnostic baselines, and workflow playbooks.
 */
class ServerConfigStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): ServerConfig {
        val rawBearer = prefs.getString(KEY_AUTH_TOKEN, "") ?: ""
        val rawApproval = prefs.getString(KEY_APPROVAL_TOKEN, "") ?: ""
        val allowLegacy = !prefs.getBoolean(KEY_LEGACY_MIGRATED, false)
        val bearer = KeystoreCipher.decrypt(rawBearer, allowLegacyPlaintext = allowLegacy)
        val approval = KeystoreCipher.decrypt(rawApproval, allowLegacyPlaintext = allowLegacy)

        val editor = prefs.edit()
        var dirty = false
        if (allowLegacy && rawBearer.isNotEmpty() && !KeystoreCipher.isEncrypted(rawBearer) && bearer.isNotEmpty()) {
            editor.putString(KEY_AUTH_TOKEN, KeystoreCipher.encrypt(bearer))
            dirty = true
        }
        if (allowLegacy && rawApproval.isNotEmpty() && !KeystoreCipher.isEncrypted(rawApproval) && approval.isNotEmpty()) {
            editor.putString(KEY_APPROVAL_TOKEN, KeystoreCipher.encrypt(approval))
            dirty = true
        }
        if (allowLegacy) {
            editor.putBoolean(KEY_LEGACY_MIGRATED, true)
            dirty = true
        }
        if (dirty) editor.apply()

        return ServerConfig(
            host = prefs.getString(KEY_HOST, "") ?: "",
            port = prefs.getInt(KEY_PORT, 3000),
            authToken = bearer,
            approvalToken = approval,
            useTls = prefs.getBoolean(KEY_USE_TLS, false),
            customCaPem = prefs.getString(KEY_CUSTOM_CA_PEM, "") ?: "",
            spkiPinsCsv = prefs.getString(KEY_SPKI_PINS_CSV, "") ?: "",
            clientCertAlias = prefs.getString(KEY_CLIENT_CERT_ALIAS, "") ?: ""
        )
    }

    fun save(config: ServerConfig) {
        prefs.edit()
            .putString(KEY_HOST, config.host.trim())
            .putInt(KEY_PORT, config.port)
            .putString(KEY_AUTH_TOKEN, KeystoreCipher.encrypt(config.authToken.trim()))
            .putString(KEY_APPROVAL_TOKEN, KeystoreCipher.encrypt(config.approvalToken.trim()))
            .putBoolean(KEY_USE_TLS, config.useTls)
            .putString(KEY_CUSTOM_CA_PEM, config.customCaPem.trim())
            .putString(KEY_SPKI_PINS_CSV, config.spkiPinsCsv.trim())
            .putString(KEY_CLIENT_CERT_ALIAS, config.clientCertAlias.trim())
            .putBoolean(KEY_LEGACY_MIGRATED, true)
            .apply()
    }

    fun clearTokens() {
        prefs.edit()
            .remove(KEY_AUTH_TOKEN)
            .remove(KEY_APPROVAL_TOKEN)
            .apply()
    }

    // --- Named Multi-Host Tailscale Profiles ---

    fun loadProfiles(): List<ServerProfile> {
        val raw = prefs.getString(KEY_PROFILES, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("id").trim()
                    val label = o.optString("label").trim()
                    val host = o.optString("host").trim()
                    if (id.isNotEmpty() && label.isNotEmpty() && host.isNotEmpty()) {
                        add(
                            ServerProfile(
                                id = id,
                                label = label,
                                host = host,
                                port = o.optInt("port", 3000),
                                authToken = KeystoreCipher.decrypt(o.optString("authTokenEnc", ""), allowLegacyPlaintext = !prefs.getBoolean(KEY_LEGACY_MIGRATED, false)),
                                approvalToken = KeystoreCipher.decrypt(o.optString("approvalTokenEnc", ""), allowLegacyPlaintext = !prefs.getBoolean(KEY_LEGACY_MIGRATED, false)),
                                useTls = o.optBoolean("useTls", false),
                                customCaPem = o.optString("customCaPem", ""),
                                spkiPinsCsv = o.optString("spkiPinsCsv", ""),
                                clientCertAlias = o.optString("clientCertAlias", "")
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveProfiles(profiles: List<ServerProfile>) {
        val arr = JSONArray()
        profiles.take(15).forEach { p ->
            arr.put(
                JSONObject().apply {
                    put("id", p.id)
                    put("label", p.label)
                    put("host", p.host)
                    put("port", p.port)
                    put("authTokenEnc", KeystoreCipher.encrypt(p.authToken))
                    put("approvalTokenEnc", KeystoreCipher.encrypt(p.approvalToken))
                    put("useTls", p.useTls)
                    put("customCaPem", p.customCaPem)
                    put("spkiPinsCsv", p.spkiPinsCsv)
                    put("clientCertAlias", p.clientCertAlias)
                }
            )
        }
        prefs.edit().putString(KEY_PROFILES, arr.toString()).apply()
    }

    fun loadActiveProfileId(): String? = prefs.getString(KEY_ACTIVE_PROFILE, null)

    fun saveActiveProfileId(id: String?) {
        prefs.edit().putString(KEY_ACTIVE_PROFILE, id).apply()
    }

    // --- Diagnostic Baselines ---

    fun loadBaselines(): Map<String, DiagnosticBaseline> {
        val raw = prefs.getString(KEY_BASELINES, null) ?: return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            buildMap {
                obj.keys().forEach { key ->
                    val entry = obj.optJSONObject(key) ?: return@forEach
                    put(
                        key,
                        DiagnosticBaseline(
                            commandWireName = key,
                            stdoutSnapshot = entry.optString("stdout", ""),
                            savedAt = entry.optString("savedAt", "")
                        )
                    )
                }
            }
        }.getOrDefault(emptyMap())
    }

    fun saveBaselines(baselines: Map<String, DiagnosticBaseline>) {
        val obj = JSONObject()
        baselines.forEach { (k, v) ->
            obj.put(
                k,
                JSONObject().apply {
                    put("stdout", v.stdoutSnapshot.take(8_000))
                    put("savedAt", v.savedAt)
                }
            )
        }
        prefs.edit().putString(KEY_BASELINES, obj.toString()).apply()
    }

    // --- Workflow Playbooks ---

    fun loadPlaybooks(): List<WorkflowPlaybook> {
        val raw = prefs.getString(KEY_PLAYBOOKS, null) ?: return DefaultPlaybooks.builtIns()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val name = o.optString("name").trim()
                    if (name.isEmpty()) continue
                    val stepsArr = o.optJSONArray("steps") ?: JSONArray()
                    val steps = buildList {
                        for (j in 0 until stepsArr.length()) {
                            val so = stepsArr.optJSONObject(j) ?: continue
                            add(
                                WorkflowStep(
                                    id = so.optString("id").ifBlank { UUID.randomUUID().toString() },
                                    kind = WorkflowStepKind.fromWire(so.optString("kind")),
                                    label = so.optString("label", "Step"),
                                    parameter = so.optString("parameter", ""),
                                    condition = com.example.model.WorkflowCondition.fromWire(so.optString("condition")),
                                    matchPattern = so.optString("matchPattern", "")
                                )
                            )
                        }
                    }
                    if (steps.isNotEmpty()) {
                        add(
                            WorkflowPlaybook(
                                id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
                                name = name,
                                description = o.optString("description", ""),
                                steps = steps
                            )
                        )
                    }
                }
            }.ifEmpty { DefaultPlaybooks.builtIns() }
        }.getOrDefault(DefaultPlaybooks.builtIns())
    }

    fun savePlaybooks(playbooks: List<WorkflowPlaybook>) {
        val arr = JSONArray()
        playbooks.take(60).forEach { pb ->
            val sa = JSONArray()
            pb.steps.forEach { s ->
                sa.put(
                    JSONObject().apply {
                        put("id", s.id)
                        put("kind", s.kind.wireValue)
                        put("label", s.label)
                        put("parameter", s.parameter)
                        put("condition", s.condition.wireValue)
                        put("matchPattern", s.matchPattern)
                    }
                )
            }
            arr.put(
                JSONObject().apply {
                    put("id", pb.id)
                    put("name", pb.name)
                    put("description", pb.description)
                    put("steps", sa)
                }
            )
        }
        prefs.edit().putString(KEY_PLAYBOOKS, arr.toString()).apply()
    }

    fun loadVariation(): String? = prefs.getString(KEY_VARIATION, null)

    fun saveVariation(variationId: String) {
        prefs.edit().putString(KEY_VARIATION, variationId).apply()
    }

    fun loadPollIntervalSeconds(): Int = prefs.getInt(KEY_POLL_SECONDS, 0)

    fun savePollIntervalSeconds(seconds: Int) {
        prefs.edit().putInt(KEY_POLL_SECONDS, seconds).apply()
    }

    fun isBackgroundMonitorEnabled(): Boolean = prefs.getBoolean(KEY_BG_MONITOR, false)

    fun setBackgroundMonitorEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BG_MONITOR, enabled).apply()
    }

    fun isBiometricBoundSigningEnabled(): Boolean = prefs.getBoolean(KEY_BIO_BOUND_SIGNING, false)

    fun setBiometricBoundSigningEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BIO_BOUND_SIGNING, enabled).apply()
    }

    companion object {
        const val PREFS_NAME = "android_automation_ai_studio_cfg"
        private const val KEY_HOST = "host"
        private const val KEY_PORT = "port"
        private const val KEY_AUTH_TOKEN = "auth_token"
        private const val KEY_APPROVAL_TOKEN = "approval_token"
        private const val KEY_USE_TLS = "use_tls"
        private const val KEY_CUSTOM_CA_PEM = "custom_ca_pem"
        private const val KEY_SPKI_PINS_CSV = "spki_pins_csv"
        private const val KEY_CLIENT_CERT_ALIAS = "client_cert_alias"
        private const val KEY_LEGACY_MIGRATED = "keystore_legacy_migrated_v1"
        private const val KEY_BIO_BOUND_SIGNING = "biometric_bound_signing_enabled"
        private const val KEY_VARIATION = "visual_variation"
        private const val KEY_POLL_SECONDS = "poll_interval_seconds"
        private const val KEY_PROFILES = "server_profiles"
        private const val KEY_ACTIVE_PROFILE = "active_profile_id"
        private const val KEY_BASELINES = "diagnostic_baselines"
        private const val KEY_PLAYBOOKS = "workflow_playbooks"
        private const val KEY_BG_MONITOR = "background_monitor_enabled"
    }
}
