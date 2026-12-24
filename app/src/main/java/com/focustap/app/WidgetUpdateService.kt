package com.focustap.app

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import com.focustap.app.data.PreferencesManager

/**
 * Redraws the home screen widget when the session changes. The widget's countdown ticks by itself,
 * so the only scheduled update is for the moment the session's state next changes.
 */
class WidgetUpdateService : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_UPDATE_WIDGET) return

        val appWidgetManager = AppWidgetManager.getInstance(context)
        val appWidgetIds = appWidgetManager.getAppWidgetIds(
            ComponentName(context, SessionWidget::class.java)
        )
        for (appWidgetId in appWidgetIds) {
            SessionWidget.updateAppWidget(context, appWidgetManager, appWidgetId)
        }

        if (appWidgetIds.isNotEmpty()) scheduleNextUpdate(context) else cancelScheduledUpdate(context)
    }

    companion object {
        private const val ACTION_UPDATE_WIDGET = "com.focustap.app.UPDATE_WIDGET"
        private const val HARD_MODE_THRESHOLD_MS = 24L * 60 * 60 * 1000
        private const val UPDATE_WINDOW_MS = 10L * 60 * 1000 // Shortest window Android 12+ allows

        fun updateWidgets(context: Context) {
            context.sendBroadcast(updateIntent(context))
        }

        fun cancelScheduledUpdate(context: Context) {
            alarmManager(context).cancel(updatePendingIntent(context))
        }

        private fun scheduleNextUpdate(context: Context) {
            val now = System.currentTimeMillis()
            val session = PreferencesManager(context).getBlockSession()
            if (session == null || !session.isActive || now >= session.endTime) {
                cancelScheduledUpdate(context)
                return
            }

            // Hard Mode shows no countdown until less than 24 hours remain
            val countdownStart = session.endTime - HARD_MODE_THRESHOLD_MS
            val nextChange = when {
                session.isOnBreak(now) -> minOf(session.breakEndTime, session.endTime)
                now < countdownStart -> countdownStart
                else -> session.endTime
            }

            // Inexact and non-waking: needs no permission, and nobody sees the widget during sleep.
            // AppBlockerService handles the end of a session more promptly while it is running.
            alarmManager(context).setWindow(
                AlarmManager.RTC, nextChange, UPDATE_WINDOW_MS, updatePendingIntent(context)
            )
        }

        private fun alarmManager(context: Context) =
            context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

        private fun updateIntent(context: Context) =
            Intent(context, WidgetUpdateService::class.java).setAction(ACTION_UPDATE_WIDGET)

        private fun updatePendingIntent(context: Context) = PendingIntent.getBroadcast(
            context, 0, updateIntent(context),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
