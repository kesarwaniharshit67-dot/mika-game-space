package com.mika.gamespace.profile

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import com.mika.gamespace.data.GameSpaceRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

data class CleanupResult(
    val beforeFreeMb: Long?,
    val afterFreeMb: Long?,
    val summary: String
)

/**
 * Honest Android RAM cleanup utility.
 * Shows real free RAM before and after — zero percentage claims or fake "boosted" numbers.
 * Explicitly notes Android 14's restriction on killing other apps' background processes.
 */
object CleanupHelper {

    suspend fun runHonestCleanup(context: Context): CleanupResult = withContext(Dispatchers.IO) {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val beforeMb = readFreeRamMb(am)

        // Trim own JVM allocations cleanly
        runCatching { System.gc() }

        // Attempt standard killBackgroundProcesses on non-added launcher apps (Android 14 treats
        // other-app calls as a no-op for non-system apps, so this never cheats or crashes).
        if (am != null) {
            val protectedPkgs = GameSpaceRepository.get(context).state.value.games
                .map { it.packageName }
                .toSet() + context.packageName
            @Suppress("DEPRECATION")
            val running = runCatching { am.runningAppProcesses }.getOrNull().orEmpty()
            for (proc in running) {
                val pkg = proc.pkgList?.firstOrNull() ?: continue
                if (pkg in protectedPkgs) continue
                runCatching { am.killBackgroundProcesses(pkg) }
            }
        }

        delay(300L)
        val afterMb = readFreeRamMb(am)

        val summary = if (beforeMb != null && afterMb != null) {
            val delta = afterMb - beforeMb
            val sign = if (delta >= 0) "+$delta" else "$delta"
            val note = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                " (Android 14 dusre apps kill allow nahi karta)"
            } else ""
            "Free RAM: $beforeMb MB → $afterMb MB ($sign MB)$note"
        } else {
            "Free RAM unavailable (--)."
        }

        CleanupResult(
            beforeFreeMb = beforeMb,
            afterFreeMb = afterMb,
            summary = summary
        )
    }

    private fun readFreeRamMb(am: ActivityManager?): Long? {
        if (am == null) return null
        val info = ActivityManager.MemoryInfo()
        return runCatching {
            am.getMemoryInfo(info)
            info.availMem / (1024L * 1024L)
        }.getOrNull()
    }
}
