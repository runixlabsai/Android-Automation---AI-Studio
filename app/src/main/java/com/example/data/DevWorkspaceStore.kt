package com.example.data

import android.content.Context
import com.example.model.DevSystemBuiltIns
import com.example.model.DevSystemCategory
import com.example.model.DevSystemPreset
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Persists customizable CLI coding agents, web IDEs, remote desktop IDEs, and deploy targets
 * so users can edit URLs (e.g., Tailscale code-server/noVNC hosts) or add any future system.
 */
class DevWorkspaceStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadSystems(): List<DevSystemPreset> {
        val raw = prefs.getString(KEY_SYSTEMS, null) ?: return DevSystemBuiltIns.defaults()
        return runCatching {
            val arr = JSONArray(raw)
            val loaded = buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val name = o.optString("name").trim()
                    if (name.isEmpty()) continue
                    val tagsArr = o.optJSONArray("tags") ?: JSONArray()
                    val tags = buildList {
                        for (j in 0 until tagsArr.length()) {
                            tagsArr.optString(j).takeIf { it.isNotBlank() }?.let { add(it) }
                        }
                    }
                    add(
                        DevSystemPreset(
                            id = o.optString("id").ifBlank { "dev_${UUID.randomUUID().toString().take(8)}" },
                            name = name,
                            vendor = o.optString("vendor", "Custom"),
                            category = DevSystemCategory.fromWire(o.optString("category")),
                            description = o.optString("description", ""),
                            launchUrl = o.optString("launchUrl", ""),
                            commandTemplate = o.optString("commandTemplate", ""),
                            uriScheme = o.optString("uriScheme", ""),
                            healthCheckCmd = o.optString("healthCheckCmd", ""),
                            tags = tags,
                            builtIn = o.optBoolean("builtIn", false)
                        )
                    )
                }
            }
            if (loaded.isEmpty()) DevSystemBuiltIns.defaults() else loaded
        }.getOrDefault(DevSystemBuiltIns.defaults())
    }

    fun saveSystems(systems: List<DevSystemPreset>) {
        val arr = JSONArray()
        systems.take(60).forEach { s ->
            val tagsArr = JSONArray()
            s.tags.take(8).forEach { tagsArr.put(it) }
            arr.put(
                JSONObject().apply {
                    put("id", s.id)
                    put("name", s.name)
                    put("vendor", s.vendor)
                    put("category", s.category.wireValue)
                    put("description", s.description)
                    put("launchUrl", s.launchUrl)
                    put("commandTemplate", s.commandTemplate)
                    put("uriScheme", s.uriScheme)
                    put("healthCheckCmd", s.healthCheckCmd)
                    put("tags", tagsArr)
                    put("builtIn", s.builtIn)
                }
            )
        }
        prefs.edit().putString(KEY_SYSTEMS, arr.toString()).apply()
    }

    fun resetToDefaults(): List<DevSystemPreset> {
        val defaults = DevSystemBuiltIns.defaults()
        saveSystems(defaults)
        return defaults
    }

    companion object {
        private const val PREFS_NAME = "android_automation_dev_workspaces"
        private const val KEY_SYSTEMS = "dev_systems_json"
    }
}
