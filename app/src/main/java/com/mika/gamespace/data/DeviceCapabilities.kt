package com.mika.gamespace.data

import android.app.ActivityManager
import android.content.Context
import android.os.Build

/**
 * Runtime hardware & Android API capability detector so the app adapts cleanly across
 * Android 8.0+ (API 26+) devices of varying RAM, screen sizes, and OEM ROMs.
 */
data class DeviceInfo(
    val model: String,
    val manufacturer: String,
    val androidVersion: String,
    val sdkInt: Int,
    val totalRamMb: Long,
    val isLowRamDevice: Boolean,
    val isLowEndDevice: Boolean
) {
    val displayLabel: String
        get() = listOf(manufacturer, model)
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString(" ")
            .ifBlank { "Android device" }

    val ramLabel: String
        get() = if (totalRamMb > 0L) {
            val gb = totalRamMb / 1024f
            if (gb >= 1f) String.format(java.util.Locale.US, "%.1f GB RAM", gb)
            else "$totalRamMb MB RAM"
        } else {
            "-- RAM"
        }

    val supportsEndCall: Boolean get() = sdkInt >= Build.VERSION_CODES.P            // API 28+
    val supportsDisplayCutout: Boolean get() = sdkInt >= Build.VERSION_CODES.P      // API 28+
    val supportsCallScreeningRole: Boolean get() = sdkInt >= Build.VERSION_CODES.Q  // API 29+
    val supportsThermalStatus: Boolean get() = sdkInt >= Build.VERSION_CODES.Q      // API 29+
    val supportsSettingsPanel: Boolean get() = sdkInt >= Build.VERSION_CODES.Q      // API 29+
    val supportsScopedMediaStore: Boolean get() = sdkInt >= Build.VERSION_CODES.Q   // API 29+
    val supportsThermalHeadroom: Boolean get() = sdkInt >= Build.VERSION_CODES.R    // API 30+
    val supportsBlur: Boolean get() = sdkInt >= Build.VERSION_CODES.S               // API 31+
    val supportsPostNotifications: Boolean get() = sdkInt >= Build.VERSION_CODES.TIRAMISU // API 33+
}

object DeviceCapabilities {
    private const val LOW_END_RAM_THRESHOLD_MB = 4200L

    @Volatile
    private var cached: DeviceInfo? = null

    fun get(context: Context): DeviceInfo {
        cached?.let { return it }
        val appContext = context.applicationContext
        val am = appContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        val hasMem = if (am != null) runCatching { am.getMemoryInfo(memInfo); true }.getOrDefault(false) else false
        val totalRamMb = if (hasMem) memInfo.totalMem / (1024L * 1024L) else 0L
        val isLowRam = if (am != null) runCatching { am.isLowRamDevice }.getOrDefault(false) else false
        val isLowEnd = isLowRam || (totalRamMb in 1L..LOW_END_RAM_THRESHOLD_MB)

        return DeviceInfo(
            model = Build.MODEL.orEmpty().trim(),
            manufacturer = Build.MANUFACTURER.orEmpty().trim().replaceFirstChar { it.uppercase() },
            androidVersion = Build.VERSION.RELEASE.orEmpty().ifBlank { "API ${Build.VERSION.SDK_INT}" },
            sdkInt = Build.VERSION.SDK_INT,
            totalRamMb = totalRamMb,
            isLowRamDevice = isLowRam,
            isLowEndDevice = isLowEnd
        ).also { cached = it }
    }
}
