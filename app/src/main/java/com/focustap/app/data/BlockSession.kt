package com.focustap.app.data

data class BlockSession(
    val blockedApps: Set<String>,
    val endTime: Long,
    val isActive: Boolean = true,
    /** When the session's one break ends, or 0 if it hasn't been used. Kept after the break ends. */
    val breakEndTime: Long = 0
) {
    val isBreakUsed: Boolean
        get() = breakEndTime > 0

    /** The upper limit stops a break from being extended by setting the clock back. */
    fun isOnBreak(now: Long): Boolean = breakEndTime - now in 1..BREAK_DURATION_MS

    companion object {
        const val BREAK_MINUTES = 15
        const val BREAK_DURATION_MS = BREAK_MINUTES * 60L * 1000
    }
}
