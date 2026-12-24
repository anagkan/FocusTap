package com.focustap.app.utils

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.telecom.TelecomManager

/**
 * Apps that must never be blocked, because blocking them could lock users out of their own phone:
 * the dialer, launchers, Settings, the system emergency app, and FocusTap itself.
 */
object ProtectedApps {

    // TelephonyManager.ACTION_EMERGENCY_ASSISTANCE, which is not part of the public SDK
    private const val ACTION_EMERGENCY_ASSISTANCE = "android.telephony.action.EMERGENCY_ASSISTANCE"

    /** Resolved on each call, since the default dialer and installed launchers can change. */
    fun getPackages(context: Context): Set<String> = buildSet {
        add(context.packageName)

        val telecomManager = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
        telecomManager?.defaultDialerPackage?.let { add(it) }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            telecomManager?.systemDialerPackage?.let { add(it) }
        }

        val packageManager = context.packageManager
        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        addAll(packageManager.packagesHandling(homeIntent, PackageManager.MATCH_ALL))

        // System apps only, so a third-party app can't exempt itself by declaring these actions
        val systemOnly = PackageManager.MATCH_SYSTEM_ONLY
        addAll(packageManager.packagesHandling(Intent(Settings.ACTION_SETTINGS), systemOnly))
        addAll(packageManager.packagesHandling(Intent(ACTION_EMERGENCY_ASSISTANCE), systemOnly))
    }

    private fun PackageManager.packagesHandling(intent: Intent, flags: Int): List<String> =
        queryIntentActivities(intent, flags).map { it.activityInfo.packageName }
}
