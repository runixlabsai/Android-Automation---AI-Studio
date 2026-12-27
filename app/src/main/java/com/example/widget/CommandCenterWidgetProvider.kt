package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.domain.GovernanceMonitorWorker

class CommandCenterWidgetProvider : AppWidgetProvider() {

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_WIDGET_REFRESH) {
            refreshAllWidgets(context)
        }
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (appWidgetId in appWidgetIds) {
            updateAppWidget(context, appWidgetManager, appWidgetId)
        }
    }

    companion object {
        const val ACTION_WIDGET_REFRESH = "com.example.widget.ACTION_REFRESH"

        fun resolveStatusColorHex(status: String): String {
            val s = status.lowercase()
            return when {
                s.contains("unreachable") || s.contains("offline") || s.contains("fail") || s.contains("captive") || s.contains("certalert") || s.contains("no quorum") -> "#FF5252"
                s.contains("drift") || s.contains("degraded") || s.contains("backupdue") || s.contains("certrotate") || s.contains("pending") && !s.contains("0 pending") -> "#FFB300"
                s.contains("connected") || s.contains("ok") || s.contains("0 pending") || s.contains("quorum ok") -> "#00C853"
                else -> "#E6EDF3"
            }
        }

        fun updateStatusSummary(context: Context, summary: String) {
            context.getSharedPreferences(GovernanceMonitorWorker.WIDGET_PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(GovernanceMonitorWorker.KEY_WIDGET_SUMMARY, summary)
                .apply()
            refreshAllWidgets(context)
        }

        fun refreshAllWidgets(context: Context) {
            val mgr = AppWidgetManager.getInstance(context) ?: return
            val ids = mgr.getAppWidgetIds(ComponentName(context, CommandCenterWidgetProvider::class.java))
            ids.forEach { updateAppWidget(context, mgr, it) }
        }

        private fun updateAppWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int
        ) {
            val prefs = context.getSharedPreferences(GovernanceMonitorWorker.WIDGET_PREFS, Context.MODE_PRIVATE)
            val status = prefs.getString(GovernanceMonitorWorker.KEY_WIDGET_SUMMARY, null)
                ?: "Preview · 0 pending · Gemini"
            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val openPi = PendingIntent.getActivity(
                context,
                0,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val refreshIntent = Intent(context, CommandCenterWidgetProvider::class.java).apply {
                action = ACTION_WIDGET_REFRESH
            }
            val refreshPi = PendingIntent.getBroadcast(
                context,
                1,
                refreshIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val views = RemoteViews(context.packageName, R.layout.widget_command_center).apply {
                setTextViewText(R.id.widget_status, status)
                setTextColor(R.id.widget_status, Color.parseColor(resolveStatusColorHex(status)))
                setOnClickPendingIntent(R.id.widget_root, openPi)
                setOnClickPendingIntent(R.id.widget_refresh_button, refreshPi)
            }
            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}
