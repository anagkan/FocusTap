package com.focustap.app.utils

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import com.focustap.app.data.AppUsageStats
import java.util.Calendar

class UsageStatsHelper(private val context: Context) {

    private val usageStatsManager = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager

    fun getTodayUsageStats(packageName: String): AppUsageStats {
        val calendar = Calendar.getInstance()
        calendar.set(Calendar.HOUR_OF_DAY, 0)
        calendar.set(Calendar.MINUTE, 0)
        calendar.set(Calendar.SECOND, 0)
        calendar.set(Calendar.MILLISECOND, 0)
        val startTime = calendar.timeInMillis
        val endTime = System.currentTimeMillis()

        var timesOpened = 0
        var appScreenTime = 0L
        val appOpenTimes = mutableMapOf<String, Long>()

        val events = usageStatsManager.queryEvents(startTime, endTime)
        val event = UsageEvents.Event()

        while (events.hasNextEvent()) {
            events.getNextEvent(event)

            when (event.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> {
                    appOpenTimes[event.packageName] = event.timeStamp
                    if (event.packageName == packageName) {
                        timesOpened++
                    }
                }
                UsageEvents.Event.ACTIVITY_PAUSED -> {
                    val openTime = appOpenTimes[event.packageName]
                    if (openTime != null && event.packageName == packageName) {
                        appScreenTime += (event.timeStamp - openTime)
                    }
                }
            }
        }

        val totalScreenTime = getTotalScreenTime(startTime, endTime)

        return AppUsageStats(
            packageName = packageName,
            timesOpened = timesOpened,
            totalScreenTime = totalScreenTime,
            appScreenTime = appScreenTime
        )
    }

    private fun getTotalScreenTime(startTime: Long, endTime: Long): Long {
        var totalTime = 0L
        val appOpenTimes = mutableMapOf<String, Long>()

        val events = usageStatsManager.queryEvents(startTime, endTime)
        val event = UsageEvents.Event()

        while (events.hasNextEvent()) {
            events.getNextEvent(event)

            when (event.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> {
                    appOpenTimes[event.packageName] = event.timeStamp
                }
                UsageEvents.Event.ACTIVITY_PAUSED -> {
                    val openTime = appOpenTimes[event.packageName]
                    if (openTime != null) {
                        totalTime += (event.timeStamp - openTime)
                    }
                }
            }
        }

        return totalTime
    }

    fun formatTime(milliseconds: Long): String {
        val totalSeconds = milliseconds / 1000
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60

        return when {
            hours > 0 -> "${hours}h ${minutes}m"
            minutes > 0 -> "${minutes}m ${seconds}s"
            else -> "${seconds}s"
        }
    }
}
