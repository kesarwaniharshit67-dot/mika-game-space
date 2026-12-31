package com.mika.gamespace.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import com.mika.gamespace.data.GameSpaceRepository
import com.mika.gamespace.data.PermissionHelper
import com.mika.gamespace.data.UsageStatsHelper
import com.mika.gamespace.overlay.SidebarOverlayService
import com.mika.gamespace.profile.ProfileStateManager

/**
 * Restores previous device settings after reboot/update, and resumes auto-open monitoring
 * when enabled and permitted.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) {
            return
        }
        // Always restore any active pre-game profile snapshot across reboot/update
        runCatching { ProfileStateManager.restorePreviousSettings(context) }

        val repo = GameSpaceRepository.get(context)
        val prefs = repo.state.value
        if (!prefs.autoOpenInGames || prefs.games.isEmpty()) return
        if (!PermissionHelper.hasOverlayPermission(context)) return
        if (!UsageStatsHelper.hasUsageStatsPermission(context)) return

        runCatching {
            val svcIntent = Intent(context, SidebarOverlayService::class.java).apply {
                this.action = SidebarOverlayService.ACTION_START_WATCHER
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(svcIntent)
            } else {
                context.startService(svcIntent)
            }
        }
    }
}
