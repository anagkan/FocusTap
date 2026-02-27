package com.focustap.app

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import com.focustap.app.data.PreferencesManager

class AppBlockerService : AccessibilityService() {

    private lateinit var prefsManager: PreferencesManager
    private val handler = Handler(Looper.getMainLooper())
    private var lastBlockedPackage: String? = null
    private var lastBlockTime: Long = 0

    override fun onServiceConnected() {
        super.onServiceConnected()
        prefsManager = PreferencesManager(this)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            val packageName = event.packageName?.toString() ?: return

            // Don't block our own app or system UI
            if (packageName == "com.focustap.app" ||
                packageName == "com.android.systemui" ||
                packageName.startsWith("com.google.android.apps.nexuslauncher") ||
                packageName.startsWith("com.android.launcher")) {
                return
            }

            val session = prefsManager.getBlockSession()

            if (session == null) {
                return
            }

            // Check if session is still active
            if (System.currentTimeMillis() > session.endTime) {
                prefsManager.clearBlockSession()
                // Update widget to reflect session ended
                WidgetUpdateService.updateWidgets(this)
                return
            }

            // Check if this app should be blocked
            val shouldBlock = session.isActive && session.blockedApps.contains(packageName)

            if (shouldBlock) {
                // Prevent rapid repeated blocking of same app
                val currentTime = System.currentTimeMillis()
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
        }
    }

    override fun onInterrupt() {
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacksAndMessages(null)
    }
}
