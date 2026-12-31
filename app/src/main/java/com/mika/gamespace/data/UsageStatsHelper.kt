package com.mika.gamespace.data

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build
import android.os.Process
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Reads 30-day foreground play time and detects the currently active app using UsageStatsManager.
 * Gracefully returns empty/null when Usage Access permission is denied.
 */
object UsageStatsHelper {

    private const val THIRTY_DAYS_MS = 30L * 24L * 60L * 60L * 1000L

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
     * Returns map of packageName -> total minutes in foreground over last 30 days.
     * Returns null when Usage Access is not granted (UI renders "--").
     */
    suspend fun loadLast30DaysMinutes(
        context: Context,
        packages: Set<String>
    ): Map<String, Int>? = withContext(Dispatchers.IO) {
        if (!hasUsageStatsPermission(context)) return@withContext null
        if (packages.isEmpty()) return@withContext emptyMap()

        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            ?: return@withContext null
        val end = System.currentTimeMillis()
        val start = end - THIRTY_DAYS_MS

        val stats = runCatching {
            usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, start, end)
        }.getOrNull() ?: return@withContext null

        val totalsMs = mutableMapOf<String, Long>()
        for (item in stats) {
            val pkg = item.packageName ?: continue
            if (pkg in packages) {
                totalsMs[pkg] = (totalsMs[pkg] ?: 0L) + item.totalTimeInForeground
            }
        }
        packages.associateWith { pkg ->
            val ms = totalsMs[pkg] ?: 0L
            (ms / 60_000L).toInt()
        }
    }

    /**
     * Checks recent UsageEvents to find the last app moved to foreground/resumed.
     */
    fun getForegroundPackage(context: Context, lookbackMs: Long = 10_000L): String? {
        if (!hasUsageStatsPermission(context)) return null
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            ?: return null
        val end = System.currentTimeMillis()
        val events = runCatching { usm.queryEvents(end - lookbackMs, end) }.getOrNull()
            ?: return null

        val event = UsageEvents.Event()
        var latestPkg: String? = null
        var latestTime = 0L
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            if (event.eventType == UsageEvents.Event.ACTIVITY_RESUMED &&
                event.timeStamp >= latestTime
            ) {
                latestTime = event.timeStamp
                latestPkg = event.packageName
            }
        }
        return latestPkg
    }
}
