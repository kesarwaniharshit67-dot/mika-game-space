package com.mika.gamespace.data

import android.content.Context
import android.content.SharedPreferences
import com.mika.gamespace.ui.state.AppThemeOption
import com.mika.gamespace.ui.state.GamingMode
import com.mika.gamespace.ui.state.HandleSide
import com.mika.gamespace.ui.state.RefreshRateChoice
import com.mika.gamespace.ui.state.ToolTileId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * Lightweight SharedPreferences + JSON store shared across Activity, OverlayService,
 * ScreenCaptureService, CallScreeningService, and BootReceiver.
 */
class GameSpaceRepository private constructor(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(loadPrefs())
    val state: StateFlow<GameSpacePrefs> = _state.asStateFlow()

    private val _activeGamePackage = MutableStateFlow<String?>(null)
    val activeGamePackage: StateFlow<String?> = _activeGamePackage.asStateFlow()

    private val _overlayRunning = MutableStateFlow(false)
    val overlayRunning: StateFlow<Boolean> = _overlayRunning.asStateFlow()

    private val _isScreenRecording = MutableStateFlow(false)
    val isScreenRecording: StateFlow<Boolean> = _isScreenRecording.asStateFlow()

    private val _recordingStartedMs = MutableStateFlow<Long?>(null)
    val recordingStartedMs: StateFlow<Long?> = _recordingStartedMs.asStateFlow()

    private val _latestWarning = MutableStateFlow<String?>(null)
    val latestWarning: StateFlow<String?> = _latestWarning.asStateFlow()

    private val _latestCaptureNotice = MutableStateFlow<String?>(null)
    val latestCaptureNotice: StateFlow<String?> = _latestCaptureNotice.asStateFlow()

    private val _sessionLogsVersion = MutableStateFlow(0)
    val sessionLogsVersion: StateFlow<Int> = _sessionLogsVersion.asStateFlow()

    fun setActiveGamePackage(pkg: String?) { _activeGamePackage.value = pkg }
    fun setOverlayRunning(running: Boolean) { _overlayRunning.value = running }
    fun setScreenRecording(active: Boolean) {
        _isScreenRecording.value = active
        _recordingStartedMs.value = if (active) System.currentTimeMillis() else null
    }
    fun setLatestWarning(warning: String?) { _latestWarning.value = warning }
    fun setLatestCaptureNotice(msg: String?) { _latestCaptureNotice.value = msg }
    fun notifySessionLogsUpdated() { _sessionLogsVersion.value = _sessionLogsVersion.value + 1 }

    fun addGame(packageName: String, label: String) {
        update { current ->
            val nextDismissed = current.dismissedGamePackages - packageName
            if (current.games.any { it.packageName == packageName }) {
                return@update current.copy(dismissedGamePackages = nextDismissed)
            }
            val entry = GameEntry(
                packageName = packageName,
                label = label,
                mode = current.defaultMode,
                autoDetected = false
            )
            current.copy(
                games = current.games + entry,
                selectedGamePackage = current.selectedGamePackage ?: packageName,
                dismissedGamePackages = nextDismissed
            )
        }
    }

    /** Adds newly auto-detected games while honoring games the user explicitly removed. Returns added count. */
    fun addGamesAutoDetected(detected: List<DetectedGame>, ignoreDismissed: Boolean = false): Int {
        var addedCount = 0
        update { current ->
            val existing = current.games.map { it.packageName }.toSet()
            val blocked = if (ignoreDismissed) emptySet() else current.dismissedGamePackages
            val toAdd = detected.filter { it.packageName !in existing && it.packageName !in blocked }
            if (toAdd.isEmpty()) return@update current
            addedCount = toAdd.size
            val newEntries = toAdd.map { d ->
                GameEntry(
                    packageName = d.packageName,
                    label = d.label,
                    mode = current.defaultMode,
                    autoDetected = true
                )
            }
            val nextGames = current.games + newEntries
            current.copy(
                games = nextGames,
                selectedGamePackage = current.selectedGamePackage ?: nextGames.firstOrNull()?.packageName,
                dismissedGamePackages = if (ignoreDismissed) emptySet() else current.dismissedGamePackages
            )
        }
        return addedCount
    }

    fun removeGame(packageName: String) {
        update { current ->
            val nextGames = current.games.filterNot { it.packageName == packageName }
            val nextSelected = if (current.selectedGamePackage == packageName) {
                nextGames.firstOrNull()?.packageName
            } else {
                current.selectedGamePackage
            }
            current.copy(
                games = nextGames,
                selectedGamePackage = nextSelected,
                dismissedGamePackages = current.dismissedGamePackages + packageName
            )
        }
    }

    fun setConsoleModeEnabled(enabled: Boolean) = update { it.copy(consoleModeEnabled = enabled) }

    fun setScreenFilter(preset: ScreenFilterPreset, strength: Float, dim: Float) {
        val safeStrength = strength.coerceIn(0f, com.mika.gamespace.overlay.ScreenFilterMath.MAX_FILTER_STRENGTH)
        val safeDim = dim.coerceIn(0f, com.mika.gamespace.overlay.ScreenFilterMath.MAX_DIM_LEVEL)
        update {
            it.copy(
                screenFilterPreset = preset,
                screenFilterStrength = safeStrength,
                screenDimLevel = safeDim
            )
        }
    }

    fun effectiveFilterFor(packageName: String?): ScreenFilterConfig {
        val cur = _state.value
        val perGame = packageName?.let { cur.perGameFilters[it] }
        return perGame ?: ScreenFilterConfig(
            preset = cur.screenFilterPreset,
            strength = cur.screenFilterStrength,
            dim = cur.screenDimLevel
        )
    }

    fun setGameFilter(
        packageName: String?,
        preset: ScreenFilterPreset,
        strength: Float,
        dim: Float
    ) {
        val cfg = ScreenFilterConfig(
            preset = preset,
            strength = strength.coerceIn(0f, com.mika.gamespace.overlay.ScreenFilterMath.MAX_FILTER_STRENGTH),
            dim = dim.coerceIn(0f, com.mika.gamespace.overlay.ScreenFilterMath.MAX_DIM_LEVEL)
        )
        if (packageName.isNullOrBlank()) {
            setScreenFilter(cfg.preset, cfg.strength, cfg.dim)
        } else {
            update { cur ->
                cur.copy(perGameFilters = cur.perGameFilters + (packageName to cfg))
            }
        }
    }

    fun clearGameFilter(packageName: String) {
        update { cur ->
            if (packageName !in cur.perGameFilters) cur
            else cur.copy(perGameFilters = cur.perGameFilters - packageName)
        }
    }

    fun cycleScreenFilter(packageName: String?): ScreenFilterConfig {
        val current = effectiveFilterFor(packageName)
        val nextPreset = current.preset.next()
        val nextStrength = if (nextPreset == ScreenFilterPreset.OFF) current.strength else current.strength.coerceAtLeast(0.20f)
        val nextDim = if (nextPreset == ScreenFilterPreset.OFF) 0f else current.dim
        setGameFilter(packageName, nextPreset, nextStrength, nextDim)
        return ScreenFilterConfig(nextPreset, nextStrength, nextDim)
    }

    fun selectGame(packageName: String) = update { it.copy(selectedGamePackage = packageName) }

    fun setGameMode(packageName: String?, mode: GamingMode) {
        update { current ->
            val updatedGames = if (packageName != null) {
                current.games.map { if (it.packageName == packageName) it.copy(mode = mode) else it }
            } else {
                current.games
            }
            current.copy(games = updatedGames, defaultMode = mode)
        }
    }

    fun setShortcut(slotIndex: Int, packageName: String?) {
        if (slotIndex !in 0..2) return
        update { current ->
            val next = current.shortcutPackages.toMutableList()
            while (next.size < 3) next.add(null)
            next[slotIndex] = packageName
            current.copy(shortcutPackages = next)
        }
    }

    fun setTheme(theme: AppThemeOption) = update { it.copy(themeOption = theme) }
    fun setRefreshChoice(choice: RefreshRateChoice) = update { it.copy(refreshRateChoice = choice) }
    fun setMistouchLock(enabled: Boolean) = update { it.copy(mistouchLockEnabled = enabled) }
    fun setHandleSide(side: HandleSide) = update { it.copy(handleSide = side) }
    fun setHandleSize(fraction: Float) = update { it.copy(handleSizeFraction = fraction.coerceIn(0f, 1f)) }
    fun setHandleOpacity(opacity: Float) = update { it.copy(handleOpacity = opacity.coerceIn(0.25f, 1f)) }
    fun setAutoOpenInGames(enabled: Boolean) = update { it.copy(autoOpenInGames = enabled) }
    fun setLivePingEnabled(enabled: Boolean) = update { it.copy(livePingEnabled = enabled) }
    fun setBlockNotifications(enabled: Boolean) = update { it.copy(blockNotificationsEnabled = enabled) }
    fun setCallSilencer(enabled: Boolean) = update { it.copy(callSilencerEnabled = enabled) }
    fun setSilenceAllIfNoContacts(enabled: Boolean) = update { it.copy(silenceAllIfNoContacts = enabled) }
    fun setChampionshipMode(enabled: Boolean) = update { it.copy(championshipModeActive = enabled) }
    fun setBrightnessLock(enabled: Boolean, value: Int? = null) = update {
        it.copy(
            brightnessLockEnabled = enabled,
            lockedBrightnessValue = (value ?: it.lockedBrightnessValue).coerceIn(1, 255)
        )
    }

    fun setTempThresholds(warnC: Int, strongWarnC: Int) = update {
        val w = warnC.coerceIn(34, 48)
        val s = strongWarnC.coerceIn(w + 1, 55)
        it.copy(warnTempC = w, strongWarnTempC = s)
    }

    fun setStatsPillEnabled(enabled: Boolean) = update { it.copy(statsPillEnabled = enabled) }
    fun setDimmedClockMode(enabled: Boolean) = update { it.copy(dimmedClockMode = enabled) }
    fun setLaunchIntroEnabled(enabled: Boolean) = update { it.copy(launchIntroEnabled = enabled) }
    fun setCallPromptEnabled(enabled: Boolean) = update { it.copy(callPromptEnabled = enabled) }
    fun setCallPromptVoiceEnabled(enabled: Boolean) = update { it.copy(callPromptVoiceEnabled = enabled) }
    fun setNetGuardEnabled(enabled: Boolean) = update { it.copy(netGuardEnabled = enabled) }
    fun setSetupCompleted(completed: Boolean) = update { it.copy(setupCompleted = completed) }

    fun moveToolTile(tile: ToolTileId, direction: Int) = update { current ->
        val list = current.toolTileOrder.toMutableList()
        val idx = list.indexOf(tile)
        if (idx < 0) return@update current
        val target = (idx + direction).coerceIn(0, list.lastIndex)
        if (idx == target) return@update current
        list.removeAt(idx)
        list.add(target, tile)
        current.copy(toolTileOrder = list)
    }

    fun toggleToolTileHidden(tile: ToolTileId) = update { current ->
        // Never allow hiding Customise itself so user can always unhide tiles!
        if (tile == ToolTileId.CUSTOMISE) return@update current
        val next = if (tile in current.hiddenToolTiles) {
            current.hiddenToolTiles - tile
        } else {
            current.hiddenToolTiles + tile
        }
        current.copy(hiddenToolTiles = next)
    }

    fun resetToolLayout() = update {
        it.copy(toolTileOrder = ToolTileId.entries.toList(), hiddenToolTiles = emptySet())
    }

    fun effectiveModeFor(pkg: String?): GamingMode {
        val current = _state.value
        if (pkg != null) {
            current.games.firstOrNull { it.packageName == pkg }?.let { return it.mode }
        }
        return current.defaultMode
    }

    @Synchronized
    private fun update(transform: (GameSpacePrefs) -> GameSpacePrefs) {
        val next = transform(_state.value)
        if (next == _state.value) return
        _state.value = next
        savePrefs(next)
    }

    private fun savePrefs(data: GameSpacePrefs) {
        val gamesJson = JSONArray().apply {
            data.games.forEach { g ->
                put(
                    JSONObject().apply {
                        put("pkg", g.packageName)
                        put("label", g.label)
                        put("mode", g.mode.name)
                        put("addedAt", g.addedAtMs)
                        put("autoDetected", g.autoDetected)
                    }
                )
            }
        }
        val shortcutsJson = JSONArray().apply {
            (0..2).forEach { i -> put(data.shortcutPackages.getOrNull(i) ?: JSONObject.NULL) }
        }
        val orderJson = JSONArray().apply { data.toolTileOrder.forEach { put(it.name) } }
        val hiddenJson = JSONArray().apply { data.hiddenToolTiles.forEach { put(it.name) } }
        val dismissedJson = JSONArray().apply { data.dismissedGamePackages.forEach { put(it) } }

        val perGameFiltersJson = JSONObject().apply {
            data.perGameFilters.forEach { (pkg, cfg) ->
                put(
                    pkg,
                    JSONObject().apply {
                        put("preset", cfg.preset.name)
                        put("strength", cfg.strength.toDouble())
                        put("dim", cfg.dim.toDouble())
                    }
                )
            }
        }

        prefs.edit()
            .putString(KEY_GAMES, gamesJson.toString())
            .putString(KEY_SELECTED_GAME, data.selectedGamePackage)
            .putString(KEY_SHORTCUTS, shortcutsJson.toString())
            .putString(KEY_DEFAULT_MODE, data.defaultMode.name)
            .putString(KEY_REFRESH_CHOICE, data.refreshRateChoice.name)
            .putString(KEY_THEME, data.themeOption.name)
            .putBoolean(KEY_MISTOUCH, data.mistouchLockEnabled)
            .putString(KEY_HANDLE_SIDE, data.handleSide.name)
            .putFloat(KEY_HANDLE_SIZE, data.handleSizeFraction)
            .putFloat(KEY_HANDLE_OPACITY, data.handleOpacity)
            .putBoolean(KEY_AUTO_OPEN, data.autoOpenInGames)
            .putBoolean(KEY_LIVE_PING, data.livePingEnabled)
            .putBoolean(KEY_DND, data.blockNotificationsEnabled)
            .putBoolean(KEY_CALL_SILENCER, data.callSilencerEnabled)
            .putBoolean(KEY_SILENCE_NO_CONTACTS, data.silenceAllIfNoContacts)
            .putBoolean(KEY_CHAMPIONSHIP, data.championshipModeActive)
            .putBoolean(KEY_BRIGHTNESS_LOCK, data.brightnessLockEnabled)
            .putInt(KEY_LOCKED_BRIGHTNESS, data.lockedBrightnessValue)
            .putInt(KEY_WARN_TEMP, data.warnTempC)
            .putInt(KEY_STRONG_WARN_TEMP, data.strongWarnTempC)
            .putString(KEY_TILE_ORDER, orderJson.toString())
            .putString(KEY_HIDDEN_TILES, hiddenJson.toString())
            .putBoolean(KEY_STATS_PILL, data.statsPillEnabled)
            .putBoolean(KEY_DIMMED_CLOCK, data.dimmedClockMode)
            .putBoolean(KEY_LAUNCH_INTRO, data.launchIntroEnabled)
            .putBoolean(KEY_CALL_PROMPT, data.callPromptEnabled)
            .putBoolean(KEY_CALL_PROMPT_VOICE, data.callPromptVoiceEnabled)
            .putBoolean(KEY_NET_GUARD, data.netGuardEnabled)
            .putBoolean(KEY_SETUP_COMPLETED, data.setupCompleted)
            .putBoolean(KEY_CONSOLE_MODE, data.consoleModeEnabled)
            .putString(KEY_DISMISSED_GAMES, dismissedJson.toString())
            .putString(KEY_FILTER_PRESET, data.screenFilterPreset.name)
            .putFloat(KEY_FILTER_STRENGTH, data.screenFilterStrength)
            .putFloat(KEY_FILTER_DIM, data.screenDimLevel)
            .putString(KEY_PER_GAME_FILTERS, perGameFiltersJson.toString())
            .apply()
    }

    private fun loadPrefs(): GameSpacePrefs {
        val games = runCatching {
            val raw = prefs.getString(KEY_GAMES, null) ?: return@runCatching emptyList()
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val pkg = obj.optString("pkg")
                    if (pkg.isBlank()) continue
                    add(
                        GameEntry(
                            packageName = pkg,
                            label = obj.optString("label", pkg),
                            mode = parseEnum(obj.optString("mode"), GamingMode.BALANCED),
                            addedAtMs = obj.optLong("addedAt", System.currentTimeMillis()),
                            autoDetected = obj.optBoolean("autoDetected", false)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())

        val shortcuts = runCatching {
            val raw = prefs.getString(KEY_SHORTCUTS, null) ?: return@runCatching listOf(null, null, null)
            val arr = JSONArray(raw)
            (0..2).map { i ->
                if (i < arr.length() && !arr.isNull(i)) arr.optString(i).takeIf { it.isNotBlank() } else null
            }
        }.getOrDefault(listOf(null, null, null))

        val tileOrder = runCatching {
            val raw = prefs.getString(KEY_TILE_ORDER, null) ?: return@runCatching ToolTileId.entries.toList()
            val arr = JSONArray(raw)
            val parsed = buildList {
                for (i in 0 until arr.length()) {
                    val name = arr.optString(i)
                    ToolTileId.entries.firstOrNull { it.name == name }?.let { add(it) }
                }
            }
            val missing = ToolTileId.entries.filterNot { it in parsed }
            (parsed + missing).distinct()
        }.getOrDefault(ToolTileId.entries.toList())

        val hiddenTiles = runCatching {
            val raw = prefs.getString(KEY_HIDDEN_TILES, null) ?: return@runCatching emptySet()
            val arr = JSONArray(raw)
            buildSet {
                for (i in 0 until arr.length()) {
                    val name = arr.optString(i)
                    ToolTileId.entries.firstOrNull { it.name == name && it != ToolTileId.CUSTOMISE }
                        ?.let { add(it) }
                }
            }
        }.getOrDefault(emptySet())

        val dismissedGames = runCatching {
            val raw = prefs.getString(KEY_DISMISSED_GAMES, null) ?: return@runCatching emptySet()
            val arr = JSONArray(raw)
            buildSet {
                for (i in 0 until arr.length()) {
                    arr.optString(i).takeIf { it.isNotBlank() }?.let { add(it) }
                }
            }
        }.getOrDefault(emptySet())

        val perGameFilters = runCatching {
            val raw = prefs.getString(KEY_PER_GAME_FILTERS, null) ?: return@runCatching emptyMap()
            val obj = JSONObject(raw)
            buildMap {
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val pkg = keys.next()
                    if (pkg.isBlank()) continue
                    val entry = obj.optJSONObject(pkg) ?: continue
                    val preset = parseEnum(entry.optString("preset"), ScreenFilterPreset.OFF)
                    val strength = entry.optDouble("strength", 0.20).toFloat()
                        .coerceIn(0f, com.mika.gamespace.overlay.ScreenFilterMath.MAX_FILTER_STRENGTH)
                    val dim = entry.optDouble("dim", 0.0).toFloat()
                        .coerceIn(0f, com.mika.gamespace.overlay.ScreenFilterMath.MAX_DIM_LEVEL)
                    put(pkg, ScreenFilterConfig(preset = preset, strength = strength, dim = dim))
                }
            }
        }.getOrDefault(emptyMap())

        return GameSpacePrefs(
            games = games,
            selectedGamePackage = prefs.getString(KEY_SELECTED_GAME, null)
                ?: games.firstOrNull()?.packageName,
            shortcutPackages = shortcuts,
            defaultMode = parseEnum(prefs.getString(KEY_DEFAULT_MODE, null), GamingMode.BALANCED),
            refreshRateChoice = parseEnum(prefs.getString(KEY_REFRESH_CHOICE, null), RefreshRateChoice.HIGH),
            themeOption = parseEnum(prefs.getString(KEY_THEME, null), AppThemeOption.DARK),
            mistouchLockEnabled = prefs.getBoolean(KEY_MISTOUCH, false),
            handleSide = parseEnum(prefs.getString(KEY_HANDLE_SIDE, null), HandleSide.LEFT),
            handleSizeFraction = prefs.getFloat(KEY_HANDLE_SIZE, 0.5f).coerceIn(0f, 1f),
            handleOpacity = prefs.getFloat(KEY_HANDLE_OPACITY, 0.72f).coerceIn(0.25f, 1f),
            autoOpenInGames = prefs.getBoolean(KEY_AUTO_OPEN, true),
            livePingEnabled = prefs.getBoolean(KEY_LIVE_PING, true),
            blockNotificationsEnabled = prefs.getBoolean(KEY_DND, false),
            callSilencerEnabled = prefs.getBoolean(KEY_CALL_SILENCER, false),
            silenceAllIfNoContacts = prefs.getBoolean(KEY_SILENCE_NO_CONTACTS, false),
            championshipModeActive = prefs.getBoolean(KEY_CHAMPIONSHIP, false),
            brightnessLockEnabled = prefs.getBoolean(KEY_BRIGHTNESS_LOCK, false),
            lockedBrightnessValue = prefs.getInt(KEY_LOCKED_BRIGHTNESS, 160).coerceIn(1, 255),
            warnTempC = prefs.getInt(KEY_WARN_TEMP, 42).coerceIn(34, 48),
            strongWarnTempC = prefs.getInt(KEY_STRONG_WARN_TEMP, 45).coerceIn(35, 55),
            toolTileOrder = tileOrder,
            hiddenToolTiles = hiddenTiles,
            statsPillEnabled = prefs.getBoolean(KEY_STATS_PILL, false),
            dimmedClockMode = prefs.getBoolean(KEY_DIMMED_CLOCK, true),
            launchIntroEnabled = prefs.getBoolean(KEY_LAUNCH_INTRO, true),
            callPromptEnabled = prefs.getBoolean(KEY_CALL_PROMPT, false),
            callPromptVoiceEnabled = prefs.getBoolean(KEY_CALL_PROMPT_VOICE, true),
            netGuardEnabled = prefs.getBoolean(KEY_NET_GUARD, false),
            setupCompleted = prefs.getBoolean(KEY_SETUP_COMPLETED, false),
            consoleModeEnabled = prefs.getBoolean(KEY_CONSOLE_MODE, true),
            dismissedGamePackages = dismissedGames,
            screenFilterPreset = parseEnum(prefs.getString(KEY_FILTER_PRESET, null), ScreenFilterPreset.OFF),
            screenFilterStrength = prefs.getFloat(KEY_FILTER_STRENGTH, 0.20f)
                .coerceIn(0f, com.mika.gamespace.overlay.ScreenFilterMath.MAX_FILTER_STRENGTH),
            screenDimLevel = prefs.getFloat(KEY_FILTER_DIM, 0.0f)
                .coerceIn(0f, com.mika.gamespace.overlay.ScreenFilterMath.MAX_DIM_LEVEL),
            perGameFilters = perGameFilters
        )
    }

    private fun <T : Enum<T>> parseEnum(raw: String?, fallback: T): T {
        if (raw == null) return fallback
        return fallback.declaringJavaClass.enumConstants?.firstOrNull { it.name == raw } ?: fallback
    }

    companion object {
        private const val PREFS_NAME = "mika_game_space_prefs"
        private const val KEY_GAMES = "games_json"
        private const val KEY_SELECTED_GAME = "selected_game_pkg"
        private const val KEY_SHORTCUTS = "shortcuts_json"
        private const val KEY_DEFAULT_MODE = "default_mode"
        private const val KEY_REFRESH_CHOICE = "refresh_choice"
        private const val KEY_THEME = "theme_option"
        private const val KEY_MISTOUCH = "mistouch_lock"
        private const val KEY_HANDLE_SIDE = "handle_side"
        private const val KEY_HANDLE_SIZE = "handle_size"
        private const val KEY_HANDLE_OPACITY = "handle_opacity"
        private const val KEY_AUTO_OPEN = "auto_open"
        private const val KEY_LIVE_PING = "live_ping"
        private const val KEY_DND = "block_notifications"
        private const val KEY_CALL_SILENCER = "call_silencer"
        private const val KEY_SILENCE_NO_CONTACTS = "silence_no_contacts"
        private const val KEY_CHAMPIONSHIP = "championship_mode"
        private const val KEY_BRIGHTNESS_LOCK = "brightness_lock"
        private const val KEY_LOCKED_BRIGHTNESS = "locked_brightness"
        private const val KEY_WARN_TEMP = "warn_temp_c"
        private const val KEY_STRONG_WARN_TEMP = "strong_warn_temp_c"
        private const val KEY_TILE_ORDER = "tool_tile_order"
        private const val KEY_HIDDEN_TILES = "hidden_tool_tiles"
        private const val KEY_STATS_PILL = "stats_pill_enabled"
        private const val KEY_DIMMED_CLOCK = "dimmed_clock_mode"
        private const val KEY_LAUNCH_INTRO = "launch_intro_enabled"
        private const val KEY_CALL_PROMPT = "call_prompt_enabled"
        private const val KEY_CALL_PROMPT_VOICE = "call_prompt_voice_enabled"
        private const val KEY_NET_GUARD = "net_guard_enabled"
        private const val KEY_SETUP_COMPLETED = "setup_completed"
        private const val KEY_CONSOLE_MODE = "console_mode_enabled"
        private const val KEY_DISMISSED_GAMES = "dismissed_games_json"
        private const val KEY_FILTER_PRESET = "screen_filter_preset"
        private const val KEY_FILTER_STRENGTH = "screen_filter_strength"
        private const val KEY_FILTER_DIM = "screen_filter_dim"
        private const val KEY_PER_GAME_FILTERS = "per_game_filters_json"

        @Volatile
        private var instance: GameSpaceRepository? = null

        fun get(context: Context): GameSpaceRepository {
            return instance ?: synchronized(this) {
                instance ?: GameSpaceRepository(context).also { instance = it }
            }
        }
    }
}
