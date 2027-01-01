package com.mika.gamespace.profile

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.view.Display
import androidx.core.content.ContextCompat
import com.mika.gamespace.data.DeviceCapabilities
import com.mika.gamespace.ui.state.RefreshRateChoice

/**
 * Smart, honest system-control helpers for refresh rate, Wi-Fi, and Mobile Internet.
 *
 * Android 10–14 security model (no root, no Shizuku):
 * - Regular apps cannot silently toggle Wi-Fi or Mobile Data; we open the floating Quick Panel
 *   sheet (Settings.Panel) over the game instead of kicking the user into full Settings.
 * - Global system refresh rate (peak_refresh_rate / min_refresh_rate) requires WRITE_SECURE_SETTINGS.
 *   We always apply the requested rate to Mika Game Space's own window immediately, and if the user
 *   voluntarily granted WRITE_SECURE_SETTINGS via one-time ADB, we also update system refresh rate directly.
 */
object SystemControlHelper {

    const val ADB_SECURE_SETTINGS_CMD =
        "adb shell pm grant com.mika.gamespace android.permission.WRITE_SECURE_SETTINGS"

    data class RefreshApplyResult(
        val appliedSystemWide: Boolean,
        val appliedToAppWindow: Boolean,
        val openedSettings: Boolean,
        val message: String
    )

    fun hasWriteSecureSettings(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.WRITE_SECURE_SETTINGS
        ) == PackageManager.PERMISSION_GRANTED
    }

    /**
     * Immediately sets Mika Game Space's own Activity window preferred refresh rate (no permission needed).
     */
    fun applyWindowRefreshRate(activity: Activity, choice: RefreshRateChoice): Boolean {
        val targetHz = if (choice == RefreshRateChoice.HIGH) {
            DeviceCapabilities.get(activity).maxDisplayHz ?: 120
        } else {
            60
        }
        return applyWindowRefreshRateHz(activity, targetHz, preferMax = choice == RefreshRateChoice.HIGH)
    }

    fun applyWindowRefreshRateHz(activity: Activity, targetHz: Int, preferMax: Boolean = false): Boolean {
        return runCatching {
            val win = activity.window ?: return false
            val display = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                activity.display
            } else {
                @Suppress("DEPRECATION")
                activity.windowManager?.defaultDisplay
            } ?: return false

            val modes: Array<Display.Mode> = display.supportedModes ?: return false
            val curW = display.mode?.physicalWidth ?: 0
            val curH = display.mode?.physicalHeight ?: 0
            val matching = if (curW > 0 && curH > 0) {
                modes.filter { it.physicalWidth == curW && it.physicalHeight == curH }.ifEmpty { modes.toList() }
            } else {
                modes.toList()
            }

            val chosen = if (preferMax) {
                matching.maxByOrNull { it.refreshRate }
            } else {
                matching.minByOrNull { kotlin.math.abs(it.refreshRate - targetHz.toFloat()) }
            } ?: return false

            val lp = win.attributes
            lp.preferredDisplayModeId = chosen.modeId
            lp.preferredRefreshRate = chosen.refreshRate
            win.attributes = lp
            true
        }.getOrDefault(false)
    }

    /**
     * Attempts direct system-wide refresh rate update only when WRITE_SECURE_SETTINGS is already granted
     * (optional one-time ADB power-user grant). Otherwise applies to app window and opens Display Settings.
     */
    fun applyRefreshRateSmart(
        context: Context,
        choice: RefreshRateChoice,
        openSettingsIfBlocked: Boolean = true
    ): RefreshApplyResult {
        val windowApplied = (context as? Activity)?.let { applyWindowRefreshRate(it, choice) } ?: false
        val maxHz = (DeviceCapabilities.get(context).maxDisplayHz ?: 90).toFloat()
        val targetHz = if (choice == RefreshRateChoice.HIGH) maxHz else 60f

        if (hasWriteSecureSettings(context)) {
            val ok = runCatching {
                val cr = context.contentResolver
                Settings.System.putFloat(cr, "peak_refresh_rate", targetHz)
                if (choice == RefreshRateChoice.HIGH) {
                    Settings.System.putFloat(cr, "min_refresh_rate", targetHz)
                } else {
                    Settings.System.putFloat(cr, "min_refresh_rate", 60f)
                }
                true
            }.getOrDefault(false)

            if (ok) {
                return RefreshApplyResult(
                    appliedSystemWide = true,
                    appliedToAppWindow = windowApplied,
                    openedSettings = false,
                    message = "System refresh rate ${targetHz.toInt()} Hz set kar diya!"
                )
            }
        }

        val opened = if (openSettingsIfBlocked) {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_DISPLAY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
                true
            }.getOrDefault(false)
        } else {
            false
        }

        val appNote = if (windowApplied) "App window ${targetHz.toInt()} Hz par set hai. " else ""
        return RefreshApplyResult(
            appliedSystemWide = false,
            appliedToAppWindow = windowApplied,
            openedSettings = opened,
            message = "${appNote}Android global Hz lock rakhta hai — Display Settings kholi hai (optional ADB se direct toggle possible)."
        )
    }

    /** Opens Android 10+ inline floating Internet Connectivity Quick Panel over the game. */
    fun openInternetPanel(context: Context): Boolean {
        val primary = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY)
        } else {
            Intent(Settings.ACTION_WIRELESS_SETTINGS)
        }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (runCatching { context.startActivity(primary) }.isSuccess) return true
        return runCatching {
            context.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        }.getOrDefault(false)
    }

    /** Opens Android 10+ inline floating Wi-Fi Quick Panel over the game. */
    fun openWifiPanel(context: Context): Boolean {
        val primary = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            Intent(Settings.Panel.ACTION_WIFI)
        } else {
            Intent(Settings.ACTION_WIFI_SETTINGS)
        }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (runCatching { context.startActivity(primary) }.isSuccess) return true
        return runCatching {
            context.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        }.getOrDefault(false)
    }

    /** Opens SIM / Mobile Network settings directly. */
    fun openSimSettings(context: Context): Boolean {
        if (runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_NETWORK_OPERATOR_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }.isSuccess
        ) return true
        return runCatching {
            context.startActivity(Intent(Settings.ACTION_WIRELESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        }.getOrDefault(false)
    }

    /** Opens Bluetooth settings (useful for TWS earbuds latency check while gaming). */
    fun openBluetoothSettings(context: Context): Boolean {
        return runCatching {
            context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        }.getOrDefault(false)
    }
}
