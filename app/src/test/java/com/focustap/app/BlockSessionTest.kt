package com.focustap.app

import com.focustap.app.data.BlockSession
import com.google.gson.Gson
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BlockSessionTest {
    private val start = 1_000_000_000L
    private val session = BlockSession(setOf("app"), endTime = start + 100 * BlockSession.BREAK_DURATION_MS)
    private val withBreak = session.copy(breakEndTime = start + BlockSession.BREAK_DURATION_MS)

    @Test
    fun newSessionHasUnusedBreak() {
        assertFalse(session.isBreakUsed)
        assertFalse(session.isOnBreak(start))
    }

    @Test
    fun breakLastsFifteenMinutesAndStaysUsed() {
        assertTrue(withBreak.isOnBreak(start))
        assertTrue(withBreak.isOnBreak(withBreak.breakEndTime - 1))
        assertFalse(withBreak.isOnBreak(withBreak.breakEndTime))
        assertTrue(withBreak.isBreakUsed)
    }

    @Test
    fun settingTheClockBackEndsTheBreak() {
        assertFalse(withBreak.isOnBreak(start - 1))
    }

    @Test
    fun sessionSavedByOlderVersionHasUnusedBreak() {
        val json = """{"blockedApps":["app"],"endTime":${session.endTime},"isActive":true}"""
        val restored = Gson().fromJson(json, BlockSession::class.java)
        assertFalse(restored.isBreakUsed)
        assertTrue(restored.isActive)
    }
}
