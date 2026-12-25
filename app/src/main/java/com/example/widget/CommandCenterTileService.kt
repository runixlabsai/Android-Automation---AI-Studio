package com.example.widget

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.example.MainActivity
import com.example.domain.GovernanceMonitorWorker

class CommandCenterTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        val prefs = getSharedPreferences(GovernanceMonitorWorker.WIDGET_PREFS, MODE_PRIVATE)
        val summary = prefs.getString(GovernanceMonitorWorker.KEY_WIDGET_SUMMARY, "Ready")
        qsTile?.apply {
            state = Tile.STATE_ACTIVE
            label = "AI Command"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                subtitle = summary?.take(24) ?: "Ready"
            }
            updateTile()
        }
    }

    override fun onClick() {
        super.onClick()
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pi = PendingIntent.getActivity(
                this,
                202,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            startActivityAndCollapse(pi)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }
}
