package com.mika.gamespace.ui.state

import androidx.compose.runtime.Immutable

enum class AppScreen {
    SETUP,
    HOME,
    PERFORMANCE_SETTINGS,
    MIKA
}

enum class GamingMode(
    val title: String,
    val sidebarLabel: String,
    val shortSummary: String,
    val profileDetails: List<String>
) {
    POWER_SAVING(
        title = "Power saving",
        sidebarLabel = "Power save",
        shortSummary = "App profile only • Does not change CPU/GPU speed.",
        profileDetails = listOf(
            "Brightness cap",
            "Light animations",
            "Mika 3D off",
            "Earlier heat warning"
        )
    ),
    BALANCED(
        title = "Balanced",
        sidebarLabel = "Balanced",
        shortSummary = "App profile only • Does not change CPU/GPU speed.",
        profileDetails = listOf(
            "Your normal device settings",
            "Standard animations",
            "Normal thermal alerts"
        )
    ),
    PRO_GAMER(
        title = "Pro Gamer",
        sidebarLabel = "Pro Gamer",
        shortSummary = "App profile only • Does not change CPU/GPU speed.",
        profileDetails = listOf(
            "DND + Call silencer",
            "Brightness lock",
            "Screen stays on while playing"
        )
    )
}

enum class PerformanceTabId(val title: String) {
    PERFORMANCE("Performance"),
    DISPLAY("Display"),
    CONTROLS("Controls"),
    NETWORK("Network"),
    FOCUS("Focus")
}

enum class SidebarTabId(val title: String) {
    PERFORMANCE("Perform-\nance"),
    TOOLS("Tools"),
    ME("Me")
}

enum class HandleSide(val label: String) {
    LEFT("Left"),
    RIGHT("Right")
}

enum class RefreshRateChoice(val label: String, val subtitle: String) {
    STANDARD("Standard", "Save battery (60 Hz)"),
    HIGH("High", "Smoother display (max Hz)")
}

enum class AppThemeOption(val label: String) {
    DARK("Dark"),
    OLED("OLED Black"),
    SLATE("Slate"),
    HYPER_BLUE("HyperOS"),
    MOTORSPORT_GOLD("Motorsport"),
    MECHA_ORANGE("Mecha"),
    ROG_CRIMSON("Crimson"),
    PIXEL_MONO("Minimal")
}

enum class ToolTileId(val label: String) {
    ADD_GAME("Add game"),
    NETWORK("Network"),
    WIFI("Wi-Fi"),
    SYSTEM_STATUS("System status"),
    CLEANUP("Cleanup"),
    SCREENSHOT("Screenshot"),
    SCREEN_RECORDING("Screen recording"),
    MISTOUCH_LOCK("Mistouch lock"),
    DND("DND"),
    CHAMPIONSHIP_MODE("Championship mode"),
    STATS_PILL("Stats pill"),
    SCREEN_FILTER("Filter"),
    TIMERS("Timers"),
    GAME_NOTES("Notes & tally"),
    GALLERY("My Moments"),
    MIKA("Mika"),
    CUSTOMISE("Customise")
}

/**
 * Immutable UI state for Phase 1.
 * All telemetry/usage values are explicitly null ("--") so zero data is ever faked.
 */
@Immutable
data class Phase1UiState(
    val currentScreen: AppScreen = AppScreen.HOME,
    val selectedTab: PerformanceTabId = PerformanceTabId.PERFORMANCE,
    val selectedMode: GamingMode = GamingMode.BALANCED,
    val refreshRateChoice: RefreshRateChoice = RefreshRateChoice.HIGH,
    val themeOption: AppThemeOption = AppThemeOption.DARK,

    // Controls preferences (preview drives the Screen C edge handle immediately)
    val mistouchLockEnabled: Boolean = false,
    val handleSide: HandleSide = HandleSide.LEFT,
    val handleSizeFraction: Float = 0.5f,
    val handleOpacity: Float = 0.72f,
    val autoOpenInGames: Boolean = true,

    // Focus preferences
    val blockNotificationsEnabled: Boolean = false,
    val callSilencerEnabled: Boolean = false,

    // Side bar preview state
    val isSidebarOpen: Boolean = false,
    val sidebarTab: SidebarTabId = SidebarTabId.PERFORMANCE,
    val toolsExpanded: Boolean = false,
    val brightnessPreview: Float = 0.65f,
    val brightnessLocked: Boolean = false,
    val activeToolTiles: Set<ToolTileId> = emptySet(),
    val championshipModeActive: Boolean = false,
    val screenFilterLabel: String = "Off",
    val screenDimLevel: Float = 0f,

    // Honest Phase 1 unavailable metrics — rendered strictly as "--"
    val batteryPercent: Int? = null,
    val temperatureCelsius: Int? = null,
    val pingMs: Int? = null,
    val screenHz: Int? = null,
    val freeRamMb: Int? = null,
    val playTimeMinutesLast30Days: Int? = null,
    val networkType: String? = null
) {
    val reduceEffects: Boolean
        get() = selectedMode == GamingMode.POWER_SAVING || (temperatureCelsius ?: 0) >= 42
}
