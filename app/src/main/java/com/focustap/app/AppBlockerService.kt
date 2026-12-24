package com.focustap.app

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import com.focustap.app.data.BlockSession
import com.focustap.app.data.PreferencesManager
import com.focustap.app.utils.ProtectedApps

class AppBlockerService : AccessibilityService() {

    private lateinit var prefsManager: PreferencesManager
    private val handler = Handler(Looper.getMainLooper())
    private var lastBlockedPackage: String? = null
    private var lastBlockTime: Long = 0

    // Starts true so that a break which ended while the service was off is noticed too
    private var wasOnBreak = true

    // Ends the session or its break on time even if no window changes at that moment
    private val sessionCheck = Runnable { onSessionCheck() }
    private val foregroundCheck = Runnable { blockForegroundApp() }

    private fun onSessionCheck() {
        val session = prefsManager.getBlockSession() ?: return
        if (System.currentTimeMillis() > session.endTime) {
            endExpiredSession()
            return
        }
        scheduleSessionCheck(session)
    }

    /** Blocks an app that was already open when a break ended. */
    private fun blockForegroundApp() {
        val session = prefsManager.getBlockSession() ?: return
        val packageName = rootInActiveWindow?.packageName?.toString()
        if (packageName == null || packageName == "com.android.systemui") {
            // The lock screen or notification shade may be covering a blocked app
            handler.removeCallbacks(foregroundCheck)
            handler.postDelayed(foregroundCheck, 2000)
        } else {
            blockIfNeeded(packageName, session)
        }
    }

    private fun scheduleSessionCheck(session: BlockSession) {
        handler.removeCallbacks(sessionCheck)
        val now = System.currentTimeMillis()
        val isOnBreak = session.isOnBreak(now)
        if (wasOnBreak && !isOnBreak) {
            // Detected here because the timer is delayed while the phone sleeps
            WidgetUpdateService.updateWidgets(this)
            handler.removeCallbacks(foregroundCheck)
            handler.post(foregroundCheck)
        }
        wasOnBreak = isOnBreak

        val nextChange = if (isOnBreak) {
            minOf(session.breakEndTime, session.endTime)
        } else {
            session.endTime
        }
        handler.postDelayed(sessionCheck, nextChange - now + 1)
    }

    private fun endExpiredSession() {
        prefsManager.clearBlockSession()
        // Update widget to reflect session ended
        WidgetUpdateService.updateWidgets(this)
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        prefsManager = PreferencesManager(this)
        prefsManager.getBlockSession()?.let { scheduleSessionCheck(it) }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            val packageName = event.packageName?.toString() ?: return

            // Checked for every app, so that returning to the home screen refreshes the widget
            val session = prefsManager.getBlockSession() ?: return
            if (System.currentTimeMillis() > session.endTime) {
                endExpiredSession()
                return
            }
            scheduleSessionCheck(session)

            // Don't block our own app or system UI
            if (packageName == "com.focustap.app" ||
                packageName == "com.android.systemui" ||
                packageName.startsWith("com.google.android.apps.nexuslauncher") ||
                packageName.startsWith("com.android.launcher")) {
                return
            }

            blockIfNeeded(packageName, session)
        }
    }

    private fun blockIfNeeded(packageName: String, session: BlockSession) {
        val currentTime = System.currentTimeMillis()

        // Protected apps can still be in sessions saved by older versions
        val shouldBlock = session.isActive &&
            !session.isOnBreak(currentTime) &&
            session.blockedApps.contains(packageName) &&
            packageName !in ProtectedApps.getPackages(this)
        if (!shouldBlock) return

        // Prevent rapid repeated blocking of same app
        if (packageName == lastBlockedPackage && (currentTime - lastBlockTime) < 1000) {
            return
        }

        lastBlockedPackage = packageName
        lastBlockTime = currentTime

        // Launch block screen with slight delay to ensure it appears on top
        handler.postDelayed({
            val intent = Intent(this, BlockScreenActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK)
                addFlags(Intent.FLAG_ACTIVITY_NO_HISTORY)
                putExtra("blocked_package", packageName)
            }
            startActivity(intent)
        }, 100)
    }

    override fun onInterrupt() {
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacksAndMessages(null)
    }
}
