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
    val addedAtMs: Long = System.currentTimeMillis(),
    val autoDetected: Boolean = false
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
enum class ScreenFilterPreset(val label: String, val rgbHex: Int) {
    OFF("Off", 0x000000),
    WARM("Warm", 0xFF9A3C),
    COOL("Cool", 0x38BDF8),
    VIVID("Vivid Tint", 0x22E5B8),
    NIGHT("Amber Night", 0xFF6D1F),
    ESPORTS("Crimson", 0xFF3864);

    fun next(): ScreenFilterPreset {
        val list = entries
        return list[(ordinal + 1) % list.size]
    }
}

@Immutable
data class ScreenFilterConfig(
    val preset: ScreenFilterPreset = ScreenFilterPreset.OFF,
    val strength: Float = 0.20f,
    val dim: Float = 0.0f
) {
    val isActive: Boolean
        get() = (preset != ScreenFilterPreset.OFF && strength > 0.001f) || dim > 0.001f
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
    val setupCompleted: Boolean = false,
    // v3.7.0 Console X landscape swipe carousel & auto-detect dismiss list
    val consoleModeEnabled: Boolean = true,
    val dismissedGamePackages: Set<String> = emptySet(),
    // v3.7.3 real non-touchable screen color filter & dimmer overlay (games-only)
    val screenFilterPreset: ScreenFilterPreset = ScreenFilterPreset.OFF,
    val screenFilterStrength: Float = 0.20f,
    val screenDimLevel: Float = 0.0f,
    // v3.7.5 per-game auto-filter overrides
    val perGameFilters: Map<String, ScreenFilterConfig> = emptyMap()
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
