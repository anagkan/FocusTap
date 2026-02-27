package com.focustap.app.data

data class BlockSession(
    val blockedApps: Set<String>,
    val endTime: Long,
    val isActive: Boolean = true
)
