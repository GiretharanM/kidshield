package com.example.kidshieldapp.service

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build
import android.os.Process
import android.provider.Settings
import java.util.SortedMap
import java.util.TreeMap

/**
 * Fast, real-time foreground app detector using [UsageStatsManager].
 *
 * Utilizes [UsageEvents] for sub-second detection of app launch events,
 * with fallback to [UsageStatsManager.queryUsageStats].
 */
object ForegroundAppDetector {

    /**
     * Returns the package name of the app currently in the foreground.
     */
    fun getForegroundPackage(context: Context): String? {
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            ?: return null

        val now = System.currentTimeMillis()

        // 1. High-speed Event stream detection (captures instant app launch)
        try {
            val events = usm.queryEvents(now - 4_000, now)
            val event = UsageEvents.Event()
            var lastResumedPkg: String? = null
            var lastResumedTime = 0L

            while (events.hasNextEvent()) {
                events.getNextEvent(event)
                val isResumed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    event.eventType == UsageEvents.Event.ACTIVITY_RESUMED
                } else {
                    @Suppress("DEPRECATION")
                    event.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND
                }

                if (isResumed && event.timeStamp > lastResumedTime) {
                    lastResumedTime = event.timeStamp
                    lastResumedPkg = event.packageName
                }
            }

            if (lastResumedPkg != null) {
                return lastResumedPkg
            }
        } catch (e: Exception) {
            // Fallback to queryUsageStats
        }

        // 2. Query usage stats fallback
        val usageStats = usm.queryUsageStats(
            UsageStatsManager.INTERVAL_DAILY,
            now - 5_000,
            now
        )

        if (usageStats.isNullOrEmpty()) return null

        val sortedMap: SortedMap<Long, String> = TreeMap()
        for (stat in usageStats) {
            sortedMap[stat.lastTimeUsed] = stat.packageName
        }

        return if (sortedMap.isNotEmpty()) sortedMap[sortedMap.lastKey()] else null
    }

    /**
     * Checks whether the app has been granted the Usage Access permission.
     */
    fun hasUsageStatsPermission(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager
            ?: return false

        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        }

        return mode == AppOpsManager.MODE_ALLOWED
    }

    /**
     * Checks whether KidShield has the 'Display over other apps' (SYSTEM_ALERT_WINDOW)
     * permission, required for launching the camera auth activity over Instagram.
     */
    fun hasOverlayPermission(context: Context): Boolean {
        return Settings.canDrawOverlays(context)
    }
}
