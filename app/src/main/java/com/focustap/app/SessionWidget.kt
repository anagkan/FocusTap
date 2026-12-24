package com.focustap.app

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import com.focustap.app.data.PreferencesManager

class SessionWidget : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        // Redraws every widget and schedules the next update
        WidgetUpdateService.updateWidgets(context)
    }

    override fun onDisabled(context: Context) {
        WidgetUpdateService.cancelScheduledUpdate(context)
    }

    companion object {
        fun updateAppWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int
        ) {
            val prefsManager = PreferencesManager(context)
            val session = prefsManager.getBlockSession()

            val views = RemoteViews(context.packageName, R.layout.widget_session)

            if (session != null && session.isActive && System.currentTimeMillis() < session.endTime) {
                // Active session
                val remaining = session.endTime - System.currentTimeMillis()
                val isHardMode = remaining > 24L * 60 * 60 * 1000

                if (session.isOnBreak(System.currentTimeMillis())) {
                    views.setTextViewText(R.id.widget_title, "☕ On Break")
                    views.showCountdown(session.breakEndTime - System.currentTimeMillis())
                } else if (isHardMode) {
                    views.setTextViewText(R.id.widget_title, "🔥 Hard Mode Active")
                    views.showText("∞")
                } else {
                    views.setTextViewText(R.id.widget_title, "✋ Session Active")
                    views.showCountdown(remaining)
                }
                views.setTextViewText(R.id.widget_apps, "${session.blockedApps.size} apps blocked")
            } else {
                // No active session
                views.setTextViewText(R.id.widget_title, "✋ FocusTap")
                views.showText("No active session")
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

        private fun RemoteViews.showText(text: String) {
            setTextViewText(R.id.widget_time, text)
            setViewVisibility(R.id.widget_time, View.VISIBLE)
            setViewVisibility(R.id.widget_countdown, View.GONE)
            setChronometer(R.id.widget_countdown, 0, null, false)
        }

        /** Android draws the ticking countdown itself, so it needs no further updates. */
        private fun RemoteViews.showCountdown(remainingMillis: Long) {
            setChronometerCountDown(R.id.widget_countdown, true)
            setChronometer(
                R.id.widget_countdown, SystemClock.elapsedRealtime() + remainingMillis, null, true
            )
            setViewVisibility(R.id.widget_countdown, View.VISIBLE)
            setViewVisibility(R.id.widget_time, View.GONE)
        }
    }
}
