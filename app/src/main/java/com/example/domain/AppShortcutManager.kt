package com.example.domain

import android.content.Context
import android.content.Intent
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.example.MainActivity
import com.example.R

data class ShortcutLaunchDirective(
    val playbookId: String? = null,
    val tabWire: String? = null,
    val openPreflight: Boolean = false
)

/**
 * Registers dynamic Android launcher App Shortcuts using the runtime package name
 * so long-pressing the app icon launches top-priority playbooks or Preflight Self-Check directly.
 */
object AppShortcutManager {
    const val EXTRA_SHORTCUT_PLAYBOOK_ID = "extra_shortcut_playbook_id"
    const val EXTRA_SHORTCUT_TAB = "extra_shortcut_tab"
    const val EXTRA_SHORTCUT_OPEN_PREFLIGHT = "extra_shortcut_open_preflight"

    private data class ShortcutSpec(
        val id: String,
        val shortLabel: String,
        val longLabel: String,
        val playbookId: String? = null,
        val tabWire: String? = null,
        val openPreflight: Boolean = false
    )

    private val DEFAULT_SHORTCUTS = listOf(
        ShortcutSpec(
            id = "sc_appsec_gate",
            shortLabel = "AppSec Gate",
            longLabel = "Run AppSec SAST & Secrets Gate",
            playbookId = "sc_appsec_sast_secrets_gate",
            tabWire = "JOBS"
        ),
        ShortcutSpec(
            id = "sc_bt_audit",
            shortLabel = "BT/BLE Audit",
            longLabel = "Run Bluetooth & BLE Security Audit",
            playbookId = "sc_bt_device_audit",
            tabWire = "CONNECTIONS"
        ),
        ShortcutSpec(
            id = "sc_preflight",
            shortLabel = "Self-Check",
            longLabel = "Open Preflight Self-Check",
            openPreflight = true
        ),
        ShortcutSpec(
            id = "sc_jobs_tab",
            shortLabel = "Approvals",
            longLabel = "Open Jobs & Approvals",
            tabWire = "JOBS"
        )
    )

    fun publishDefaultShortcuts(context: Context) {
        runCatching {
            val icon = IconCompat.createWithResource(context, R.drawable.ic_tile_command)
            val shortcuts = DEFAULT_SHORTCUTS.map { spec ->
                val intent = Intent(context, MainActivity::class.java).apply {
                    action = Intent.ACTION_VIEW
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    spec.playbookId?.let { putExtra(EXTRA_SHORTCUT_PLAYBOOK_ID, it) }
                    spec.tabWire?.let { putExtra(EXTRA_SHORTCUT_TAB, it) }
                    if (spec.openPreflight) putExtra(EXTRA_SHORTCUT_OPEN_PREFLIGHT, true)
                }
                ShortcutInfoCompat.Builder(context, spec.id)
                    .setShortLabel(spec.shortLabel)
                    .setLongLabel(spec.longLabel)
                    .setIcon(icon)
                    .setIntent(intent)
                    .build()
            }
            ShortcutManagerCompat.setDynamicShortcuts(context, shortcuts)
        }
    }

    fun parseLaunchDirective(intent: Intent?): ShortcutLaunchDirective? {
        if (intent == null) return null
        val playbookId = intent.getStringExtra(EXTRA_SHORTCUT_PLAYBOOK_ID)?.takeIf { it.isNotBlank() }
        val tabWire = intent.getStringExtra(EXTRA_SHORTCUT_TAB)?.takeIf { it.isNotBlank() }
        val openPreflight = intent.getBooleanExtra(EXTRA_SHORTCUT_OPEN_PREFLIGHT, false)
        if (playbookId == null && tabWire == null && !openPreflight) return null
        return ShortcutLaunchDirective(
            playbookId = playbookId,
            tabWire = tabWire,
            openPreflight = openPreflight
        )
    }
}
