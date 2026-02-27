package com.focustap.app

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.focustap.app.data.PreferencesManager
import com.focustap.app.utils.UsageStatsHelper

class SessionWidget : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (appWidgetId in appWidgetIds) {
            updateAppWidget(context, appWidgetManager, appWidgetId)
        }
        // Ensure updates are running
        WidgetUpdateService.startUpdates(context)
    }

    override fun onEnabled(context: Context) {
        // Start periodic updates
        WidgetUpdateService.startUpdates(context)
    }

    override fun onDisabled(context: Context) {
        // Stop periodic updates
        WidgetUpdateService.stopUpdates(context)
    }

    companion object {
        fun updateAppWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int
        ) {
            android.util.Log.d("SessionWidget", "Updating widget $appWidgetId")
            val prefsManager = PreferencesManager(context)
            val usageStatsHelper = UsageStatsHelper(context)
            val session = prefsManager.getBlockSession()

            android.util.Log.d("SessionWidget", "Session: ${session != null}, Active: ${session?.isActive}, EndTime: ${session?.endTime}")

            val views = RemoteViews(context.packageName, R.layout.widget_session)

            if (session != null && session.isActive && System.currentTimeMillis() < session.endTime) {
                // Active session
                val remaining = session.endTime - System.currentTimeMillis()
                val isHardMode = remaining > 24L * 60 * 60 * 1000

                if (isHardMode) {
                    views.setTextViewText(R.id.widget_title, "🔥 Hard Mode Active")
                    views.setTextViewText(R.id.widget_time, "∞")
                } else {
                    views.setTextViewText(R.id.widget_title, "✋ Session Active")
                    views.setTextViewText(R.id.widget_time, usageStatsHelper.formatTime(remaining))
                }
                views.setTextViewText(R.id.widget_apps, "${session.blockedApps.size} apps blocked")
            } else {
                // No active session
                views.setTextViewText(R.id.widget_title, "✋ FocusTap")
                views.setTextViewText(R.id.widget_time, "No active session")
                views.setTextViewText(R.id.widget_apps, "Tap to start")
            }

            // Set up click intent to open the app
            val intent = Intent(context, MainActivity::class.java)
            val pendingIntent = PendingIntent.getActivity(
                context, 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_container, pendingIntent)

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}
