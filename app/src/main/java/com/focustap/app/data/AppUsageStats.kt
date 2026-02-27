package com.focustap.app.data

data class AppUsageStats(
    val packageName: String,
    val timesOpened: Int,
    val totalScreenTime: Long,
    val appScreenTime: Long
)
