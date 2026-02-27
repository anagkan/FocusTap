package com.focustap.app

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock

class WidgetUpdateService : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_UPDATE_WIDGET) {
            android.util.Log.d("WidgetUpdateService", "Updating widgets...")
            val appWidgetManager = AppWidgetManager.getInstance(context)
            val componentName = ComponentName(context, SessionWidget::class.java)
            val appWidgetIds = appWidgetManager.getAppWidgetIds(componentName)

            android.util.Log.d("WidgetUpdateService", "Found ${appWidgetIds.size} widget(s)")

            if (appWidgetIds.isNotEmpty()) {
                for (appWidgetId in appWidgetIds) {
                    SessionWidget.updateAppWidget(context, appWidgetManager, appWidgetId)
                }
                // Reschedule next update
                scheduleNextUpdate(context)
            } else {
                android.util.Log.d("WidgetUpdateService", "No widgets found, stopping updates")
                stopUpdates(context)
            }
        }
    }

    companion object {
        private const val ACTION_UPDATE_WIDGET = "com.focustap.app.UPDATE_WIDGET"

        private fun scheduleNextUpdate(context: Context) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val intent = Intent(context, WidgetUpdateService::class.java).apply {
                action = ACTION_UPDATE_WIDGET
            }
            val pendingIntent = PendingIntent.getBroadcast(
                context, 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            // Use set (not setRepeating) and reschedule after each update for more reliable updates
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    alarmManager.setExactAndAllowWhileIdle(
                        AlarmManager.ELAPSED_REALTIME_WAKEUP,
                        SystemClock.elapsedRealtime() + 5000,  // Update in 5 seconds
                        pendingIntent
                    )
                } else {
                    alarmManager.set(
                        AlarmManager.ELAPSED_REALTIME_WAKEUP,
                        SystemClock.elapsedRealtime() + 5000,
                        pendingIntent
                    )
                }
                android.util.Log.d("WidgetUpdateService", "Scheduled next update in 5 seconds")
            } catch (e: Exception) {
                android.util.Log.e("WidgetUpdateService", "Failed to schedule alarm: ${e.message}", e)
                // Fallback to regular set
                try {
                    alarmManager.set(
                        AlarmManager.ELAPSED_REALTIME_WAKEUP,
                        SystemClock.elapsedRealtime() + 5000,
                        pendingIntent
                    )
                } catch (e2: Exception) {
                    android.util.Log.e("WidgetUpdateService", "Fallback also failed", e2)
                }
            }
        }

        fun startUpdates(context: Context) {
            android.util.Log.d("WidgetUpdateService", "Starting widget updates")
            // Trigger immediate update first
            updateWidgets(context)
            // Then schedule future updates
            scheduleNextUpdate(context)
        }

        fun stopUpdates(context: Context) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val intent = Intent(context, WidgetUpdateService::class.java).apply {
                action = ACTION_UPDATE_WIDGET
            }
            val pendingIntent = PendingIntent.getBroadcast(
                context, 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            alarmManager.cancel(pendingIntent)
        }

        fun updateWidgets(context: Context) {
            val intent = Intent(context, WidgetUpdateService::class.java).apply {
                action = ACTION_UPDATE_WIDGET
            }
            context.sendBroadcast(intent)
        }
    }
}
