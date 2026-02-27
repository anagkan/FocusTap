package com.focustap.app

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.util.Log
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
        Log.d("AppBlockerService", "Service connected")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            val packageName = event.packageName?.toString() ?: return

            Log.d("AppBlockerService", "========== Window changed to: $packageName ==========")

            // Don't block our own app or system UI
            if (packageName == "com.focustap.app" ||
                packageName == "com.android.systemui" ||
                packageName.startsWith("com.google.android.apps.nexuslauncher") ||
                packageName.startsWith("com.android.launcher")) {
                return
            }

            val session = prefsManager.getBlockSession()

            if (session == null) {
                Log.d("AppBlockerService", "No active session")
                return
            }

            Log.d("AppBlockerService", "Session active: ${session.isActive}, Apps: ${session.blockedApps.size}, EndTime: ${session.endTime}")
            Log.d("AppBlockerService", "Current time: ${System.currentTimeMillis()}")

            // Check if session is still active
            if (System.currentTimeMillis() > session.endTime) {
                Log.d("AppBlockerService", "Session expired")
                prefsManager.clearBlockSession()
                // Update widget to reflect session ended
                WidgetUpdateService.updateWidgets(this)
                return
            }

            // Check if this app should be blocked
            Log.d("AppBlockerService", "Checking if $packageName is in blocked list...")
            Log.d("AppBlockerService", "Blocked apps list: ${session.blockedApps.joinToString(", ")}")
            val shouldBlock = session.isActive && session.blockedApps.contains(packageName)
            Log.d("AppBlockerService", "Should block $packageName? $shouldBlock (isActive=${session.isActive}, contains=${session.blockedApps.contains(packageName)})")

            if (shouldBlock) {
                // Prevent rapid repeated blocking of same app
                val currentTime = System.currentTimeMillis()
                if (packageName == lastBlockedPackage && (currentTime - lastBlockTime) < 1000) {
                    Log.d("AppBlockerService", "Skipping duplicate block (within 1 second)")
                    return
                }

                lastBlockedPackage = packageName
                lastBlockTime = currentTime

                Log.d("AppBlockerService", "✓✓✓ BLOCKING APP: $packageName ✓✓✓")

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
        Log.d("AppBlockerService", "Service interrupted")
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacksAndMessages(null)
    }
}
