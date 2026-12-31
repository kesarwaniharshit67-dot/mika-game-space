package com.mika.gamespace.data

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap
import com.mika.gamespace.ui.state.AppThemeOption
import com.mika.gamespace.ui.state.GamingMode
import com.mika.gamespace.ui.state.HandleSide
import com.mika.gamespace.ui.state.RefreshRateChoice
import com.mika.gamespace.ui.state.ToolTileId

@Immutable
data class GameEntry(
    val packageName: String,
    val label: String,
    val mode: GamingMode = GamingMode.BALANCED,
    val addedAtMs: Long = System.currentTimeMillis()
)

@Immutable
data class InstalledAppInfo(
    val packageName: String,
    val label: String,
    val isLikelyGame: Boolean,
    val icon: ImageBitmap? = null
)

@Immutable
data class DeviceStats(
    val batteryPercent: Int? = null,
    val isCharging: Boolean = false,
    val temperatureCelsius: Float? = null,
    val thermalStatus: Int? = null,
    val thermalHeadroom: Float? = null,
    val freeRamMb: Long? = null,
    val totalRamMb: Long? = null,
    val isLowMemory: Boolean = false,
    val screenHz: Int? = null,
    val networkType: String? = null,
    val pingMs: Int? = null,
    val pingHistory: List<Int> = emptyList()
) {
    val thermalStatusLabel: String
        get() = when (thermalStatus) {
            0 -> "Normal"
            1 -> "Light"
            2 -> "Moderate"
            3 -> "Severe"
            4 -> "Critical"
            5 -> "Emergency"
            6 -> "Shutdown"
            else -> "--"
        }
}

@Immutable
data class GameSpacePrefs(
    val games: List<GameEntry> = emptyList(),
    val selectedGamePackage: String? = null,
    val shortcutPackages: List<String?> = listOf(null, null, null),
    val defaultMode: GamingMode = GamingMode.BALANCED,
    val refreshRateChoice: RefreshRateChoice = RefreshRateChoice.HIGH,
    val themeOption: AppThemeOption = AppThemeOption.DARK,
    val mistouchLockEnabled: Boolean = false,
    val handleSide: HandleSide = HandleSide.LEFT,
    val handleSizeFraction: Float = 0.5f,
    val handleOpacity: Float = 0.72f,
    val autoOpenInGames: Boolean = true,
    val livePingEnabled: Boolean = true,
    val blockNotificationsEnabled: Boolean = false,
    val callSilencerEnabled: Boolean = false,
    val silenceAllIfNoContacts: Boolean = false,
    val championshipModeActive: Boolean = false,
    val brightnessLockEnabled: Boolean = false,
    val lockedBrightnessValue: Int = 160,
    val warnTempC: Int = 42,
    val strongWarnTempC: Int = 45,
    val toolTileOrder: List<ToolTileId> = ToolTileId.entries.toList(),
    val hiddenToolTiles: Set<ToolTileId> = emptySet(),
    // v2.0.0 additions
    val statsPillEnabled: Boolean = false,
    val dimmedClockMode: Boolean = true,
    val launchIntroEnabled: Boolean = true,
    val callPromptEnabled: Boolean = false,
    val callPromptVoiceEnabled: Boolean = true,
    // v2.1 / v3.0 Net Guard (local VPN firewall — strictly OFF by default)
    val netGuardEnabled: Boolean = false,
    // v3.1 first-launch Setup screen flag
    val setupCompleted: Boolean = false
)

@Immutable
data class PermissionsSnapshot(
    val hasOverlay: Boolean = false,
    val hasUsageStats: Boolean = false,
    val hasPostNotifications: Boolean = true,
    val hasDndAccess: Boolean = false,
    val hasWriteSettings: Boolean = false,
    val hasCallScreeningRole: Boolean = false,
    val hasReadContacts: Boolean = false,
    val hasAnswerCalls: Boolean = false,
    val hasReadPhoneState: Boolean = false
)

@Immutable
data class SessionSample(
    val timestampMs: Long,
    val tempC: Float?,
    val freeRamMb: Long?,
    val batteryPercent: Int?,
    val isCharging: Boolean,
    val thermalStatus: Int?
)

@Immutable
data class SessionLog(
    val id: String,
    val gamePackage: String,
    val gameLabel: String,
    val modeName: String,
    val startedAtMs: Long,
    val endedAtMs: Long,
    val warnings: List<String>,
    val samples: List<SessionSample>
) {
    val durationMinutes: Int
        get() = ((endedAtMs - startedAtMs).coerceAtLeast(0L) / 60_000L).toInt()
    val peakTempC: Float?
        get() = samples.mapNotNull { it.tempC }.maxOrNull()
    val minFreeRamMb: Long?
        get() = samples.mapNotNull { it.freeRamMb }.minOrNull()
    val batteryDeltaPercent: Int?
        get() {
            val first = samples.firstOrNull { it.batteryPercent != null }?.batteryPercent ?: return null
            val last = samples.lastOrNull { it.batteryPercent != null }?.batteryPercent ?: return null
            return last - first
        }
}
