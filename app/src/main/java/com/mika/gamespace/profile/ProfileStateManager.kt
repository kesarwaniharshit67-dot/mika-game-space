package com.mika.gamespace.profile

import android.app.NotificationManager
import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import com.mika.gamespace.data.GameSpaceRepository
import com.mika.gamespace.data.PermissionHelper
import com.mika.gamespace.ui.state.GamingMode

/**
 * Applies app-profile settings (DND, brightness cap/lock, call silencer runtime flag, keep-screen-on)
 * AFTER synchronously snapshotting previous system settings so they restore cleanly on game close,
 * app crash, phone reboot, or next launch after Force Stop.
 *
 * Never claims to change CPU/GPU speed.
 */
object ProfileStateManager {

    private const val SNAPSHOT_PREFS = "mika_profile_snapshot"
    private const val KEY_ACTIVE = "snapshot_active"
    private const val KEY_PREV_DND = "prev_dnd_filter"
    private const val KEY_PREV_B_MODE = "prev_brightness_mode"
    private const val KEY_PREV_B_VAL = "prev_brightness_val"
    private const val KEY_CALL_SILENCER_RT = "call_silencer_runtime"
    private const val KEY_KEEP_SCREEN_ON = "keep_screen_on"
    private const val KEY_MIKA_3D_ALLOWED = "mika_3d_allowed"
    private const val KEY_DND_APPLIED = "dnd_applied"
    private const val KEY_BRIGHTNESS_APPLIED = "brightness_applied"

    private const val POWER_SAVING_MAX_BRIGHTNESS = 128 // ~50%

    @Volatile
    private var brightnessObserver: ContentObserver? = null

    private fun sp(context: Context) =
        context.applicationContext.getSharedPreferences(SNAPSHOT_PREFS, Context.MODE_PRIVATE)

    fun hasActiveSnapshot(context: Context): Boolean =
        sp(context).getBoolean(KEY_ACTIVE, false)

    fun isCallSilencerRuntimeActive(context: Context): Boolean =
        sp(context).getBoolean(KEY_CALL_SILENCER_RT, false)

    fun shouldKeepScreenOn(context: Context): Boolean =
        sp(context).getBoolean(KEY_KEEP_SCREEN_ON, false)

    fun isMika3dAllowed(context: Context): Boolean =
        sp(context).getBoolean(KEY_MIKA_3D_ALLOWED, true)

    fun readCurrentBrightness(context: Context): Int? {
        return runCatching {
            Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS)
        }.getOrNull()?.coerceIn(1, 255)
    }

    fun applyBrightness(context: Context, value0to255: Int, lockManual: Boolean): Boolean {
        if (!PermissionHelper.hasWriteSettings(context)) return false
        ensureSnapshotExists(context)
        val clamped = value0to255.coerceIn(1, 255)
        return runCatching {
            val cr = context.contentResolver
            if (lockManual) {
                Settings.System.putInt(
                    cr,
                    Settings.System.SCREEN_BRIGHTNESS_MODE,
                    Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
                )
            }
            Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS, clamped)
            val prefs = sp(context)
            // Avoid synchronous disk fsync on every brightness slider drag pixel
            if (!prefs.getBoolean(KEY_BRIGHTNESS_APPLIED, false)) {
                prefs.edit().putBoolean(KEY_BRIGHTNESS_APPLIED, true).apply()
            }
            if (lockManual) {
                registerBrightnessLockObserver(context, clamped)
            }
            true
        }.getOrDefault(false)
    }

    fun setDndEnabled(context: Context, enabled: Boolean): Boolean {
        if (!PermissionHelper.hasDndAccess(context)) return false
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return false
        return runCatching {
            val prefs = sp(context)
            if (enabled) {
                ensureSnapshotExists(context)
                nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
                if (!prefs.getBoolean(KEY_DND_APPLIED, false)) {
                    prefs.edit().putBoolean(KEY_DND_APPLIED, true).apply()
                }
            } else {
                val prev = prefs.getInt(KEY_PREV_DND, NotificationManager.INTERRUPTION_FILTER_ALL)
                nm.setInterruptionFilter(prev)
                if (prefs.getBoolean(KEY_DND_APPLIED, false)) {
                    prefs.edit().putBoolean(KEY_DND_APPLIED, false).apply()
                }
            }
            true
        }.getOrDefault(false)
    }

    /**
     * Applies the chosen gaming mode profile + focus preferences for an active game session.
     */
    fun applyModeForSession(context: Context, mode: GamingMode) {
        val repo = GameSpaceRepository.get(context)
        val prefs = repo.state.value
        ensureSnapshotExists(context)

        val editor = sp(context).edit()
        when (mode) {
            GamingMode.POWER_SAVING -> {
                editor.putBoolean(KEY_KEEP_SCREEN_ON, false)
                editor.putBoolean(KEY_MIKA_3D_ALLOWED, false)
                editor.putBoolean(KEY_CALL_SILENCER_RT, prefs.callSilencerEnabled || prefs.championshipModeActive)
                editor.commit()
                unregisterBrightnessLockObserver(context)
                if (PermissionHelper.hasWriteSettings(context)) {
                    val current = readCurrentBrightness(context) ?: 200
                    if (current > POWER_SAVING_MAX_BRIGHTNESS) {
                        applyBrightness(context, POWER_SAVING_MAX_BRIGHTNESS, lockManual = false)
                    }
                }
                if (prefs.blockNotificationsEnabled || prefs.championshipModeActive) {
                    setDndEnabled(context, true)
                } else if (sp(context).getBoolean(KEY_DND_APPLIED, false)) {
                    setDndEnabled(context, false)
                }
            }
            GamingMode.BALANCED -> {
                editor.putBoolean(KEY_KEEP_SCREEN_ON, false)
                editor.putBoolean(KEY_MIKA_3D_ALLOWED, true)
                editor.putBoolean(KEY_CALL_SILENCER_RT, prefs.callSilencerEnabled || prefs.championshipModeActive)
                editor.commit()
                unregisterBrightnessLockObserver(context)
                if (prefs.brightnessLockEnabled) {
                    applyBrightness(context, prefs.lockedBrightnessValue, lockManual = true)
                } else if (sp(context).getBoolean(KEY_BRIGHTNESS_APPLIED, false)) {
                    restoreBrightnessOnly(context)
                }
                if (prefs.blockNotificationsEnabled || prefs.championshipModeActive) {
                    setDndEnabled(context, true)
                } else if (sp(context).getBoolean(KEY_DND_APPLIED, false)) {
                    setDndEnabled(context, false)
                }
            }
            GamingMode.PRO_GAMER -> {
                editor.putBoolean(KEY_KEEP_SCREEN_ON, true)
                editor.putBoolean(KEY_MIKA_3D_ALLOWED, true)
                editor.putBoolean(KEY_CALL_SILENCER_RT, true)
                editor.commit()
                // Pro Gamer enables DND + brightness lock cleanly if permissions exist
                setDndEnabled(context, true)
                if (PermissionHelper.hasWriteSettings(context)) {
                    val lockTarget = if (prefs.brightnessLockEnabled) {
                        prefs.lockedBrightnessValue
                    } else {
                        readCurrentBrightness(context) ?: prefs.lockedBrightnessValue
                    }
                    applyBrightness(context, lockTarget, lockManual = true)
                }
            }
        }
    }

    /**
     * Synchronously restores all previous settings captured before the game session started.
     * Safe to invoke from uncaught exception handlers, BootReceiver, and Application.onCreate.
     */
    fun restorePreviousSettings(context: Context) {
        val prefs = sp(context)
        if (!prefs.getBoolean(KEY_ACTIVE, false)) return

        unregisterBrightnessLockObserver(context)

        if (prefs.getBoolean(KEY_DND_APPLIED, false) && PermissionHelper.hasDndAccess(context)) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            val prevDnd = prefs.getInt(KEY_PREV_DND, NotificationManager.INTERRUPTION_FILTER_ALL)
            runCatching { nm?.setInterruptionFilter(prevDnd) }
        }

        if (prefs.getBoolean(KEY_BRIGHTNESS_APPLIED, false) && PermissionHelper.hasWriteSettings(context)) {
            restoreBrightnessOnly(context)
        }

        prefs.edit()
            .putBoolean(KEY_ACTIVE, false)
            .putBoolean(KEY_DND_APPLIED, false)
            .putBoolean(KEY_BRIGHTNESS_APPLIED, false)
            .putBoolean(KEY_CALL_SILENCER_RT, false)
            .putBoolean(KEY_KEEP_SCREEN_ON, false)
            .putBoolean(KEY_MIKA_3D_ALLOWED, true)
            .commit()
    }

    private fun restoreBrightnessOnly(context: Context) {
        val prefs = sp(context)
        val cr = context.contentResolver
        val prevMode = prefs.getInt(KEY_PREV_B_MODE, -1)
        val prevVal = prefs.getInt(KEY_PREV_B_VAL, -1)
        runCatching {
            if (prevVal in 1..255) {
                Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS, prevVal)
            }
            if (prevMode == Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC ||
                prevMode == Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
            ) {
                Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, prevMode)
            }
        }
        prefs.edit().putBoolean(KEY_BRIGHTNESS_APPLIED, false).commit()
    }

    private fun ensureSnapshotExists(context: Context) {
        val prefs = sp(context)
        if (prefs.getBoolean(KEY_ACTIVE, false)) return

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        val prevDnd = runCatching { nm?.currentInterruptionFilter }
            .getOrNull() ?: NotificationManager.INTERRUPTION_FILTER_ALL

        val prevBMode = runCatching {
            Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE)
        }.getOrDefault(-1)

        val prevBVal = readCurrentBrightness(context) ?: -1

        // Use commit() so snapshot reaches disk synchronously before applying changes
        prefs.edit()
            .putBoolean(KEY_ACTIVE, true)
            .putInt(KEY_PREV_DND, prevDnd)
            .putInt(KEY_PREV_B_MODE, prevBMode)
            .putInt(KEY_PREV_B_VAL, prevBVal)
            .putBoolean(KEY_DND_APPLIED, false)
            .putBoolean(KEY_BRIGHTNESS_APPLIED, false)
            .commit()
    }

    fun registerBrightnessLockObserver(context: Context, lockedValue: Int) {
        unregisterBrightnessLockObserver(context)
        if (!PermissionHelper.hasWriteSettings(context)) return
        val appCtx = context.applicationContext
        val uri = Settings.System.getUriFor(Settings.System.SCREEN_BRIGHTNESS)
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                if (!hasActiveSnapshot(appCtx) || !PermissionHelper.hasWriteSettings(appCtx)) return
                val current = readCurrentBrightness(appCtx) ?: return
                if (kotlin.math.abs(current - lockedValue) > 3) {
                    runCatching {
                        Settings.System.putInt(
                            appCtx.contentResolver,
                            Settings.System.SCREEN_BRIGHTNESS,
                            lockedValue
                        )
                    }
                }
            }
        }
        runCatching {
            appCtx.contentResolver.registerContentObserver(uri, false, observer)
            brightnessObserver = observer
        }
    }

    fun unregisterBrightnessLockObserver(context: Context) {
        val obs = brightnessObserver ?: return
        brightnessObserver = null
        runCatching { context.applicationContext.contentResolver.unregisterContentObserver(obs) }
    }
}
