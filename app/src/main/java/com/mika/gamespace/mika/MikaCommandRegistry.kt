package com.mika.gamespace.mika

import android.content.Context
import android.content.Intent
import android.provider.Settings
import com.mika.gamespace.capture.ScreenCaptureActivity
import com.mika.gamespace.capture.ScreenCaptureService
import com.mika.gamespace.data.DeviceStats
import com.mika.gamespace.data.GameSpaceRepository
import com.mika.gamespace.data.GameTimersManager
import com.mika.gamespace.data.PermissionHelper
import com.mika.gamespace.profile.CleanupHelper
import com.mika.gamespace.profile.ProfileStateManager
import com.mika.gamespace.ui.state.GamingMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

data class MikaCommandOutcome(
    val reply: String,
    val avatarCommand: String? = null,
    val mood: String? = null,
    val needsPermissionHint: String? = null,
    val awaitingConfirmation: Boolean = false
)

data class PendingCommand(
    val id: String,
    val label: String,
    val confirmQuestion: String,
    val rawText: String
)

data class MikaCommandSpec(
    val id: String,
    val label: String,
    val description: String,
    val risky: Boolean = false,
    val confirmQuestion: String = "",
    val matches: (String) -> Boolean,
    val execute: suspend (ctx: Context, rawText: String, stats: DeviceStats, activeGamePkg: String?) -> MikaCommandOutcome
)

/**
 * Single Unified Command Registry shared by voice commands, typed chat, quick chips,
 * AND Mika's AI provider (via [id] tags in the AI system prompt).
 * Risky actions always ask "Pakka?" first and wait for explicit Confirm / "haan".
 */
object MikaCommandRegistry {

    private val _pendingConfirmation = MutableStateFlow<PendingCommand?>(null)
    val pendingConfirmation: StateFlow<PendingCommand?> = _pendingConfirmation.asStateFlow()

    @Volatile
    private var pendingStats: DeviceStats = DeviceStats()
    @Volatile
    private var pendingGamePkg: String? = null

    private val headshotLines = listOf("Wah, kya headshot tha!", "Ekdum saaf nishana!", "Pro player ho aap!")
    private val winLines = listOf("Yay! Zabardast jeet!", "Kya khela! Maza aa gaya.")
    private val lossLines = listOf("Koi nahi, agla match aapka!", "Thoda saans lo, phir try karte hain.")

    val commands: List<MikaCommandSpec> = listOf(
        // Focus & Modes
        MikaCommandSpec(
            id = "dnd_on",
            label = "DND ON",
            description = "Notifications block karo (Do Not Disturb ON)",
            matches = { Regex("""\b(dnd|do not disturb|notifications?)\b""").containsMatchIn(it) && !hasOffWord(it) },
            execute = { ctx, _, _, _ ->
                if (!PermissionHelper.hasDndAccess(ctx)) {
                    MikaCommandOutcome(
                        "DND on karne ke liye Focus tab mein DND access allow karo.",
                        needsPermissionHint = "dnd"
                    )
                } else {
                    GameSpaceRepository.get(ctx).setBlockNotifications(true)
                    ProfileStateManager.setDndEnabled(ctx, true)
                    MikaCommandOutcome("DND on kar diya!", mood = "happy")
                }
            }
        ),
        MikaCommandSpec(
            id = "dnd_off",
            label = "DND OFF",
            description = "Do Not Disturb band karo",
            matches = { Regex("""\b(dnd|do not disturb|notifications?)\b""").containsMatchIn(it) && hasOffWord(it) },
            execute = { ctx, _, _, _ ->
                GameSpaceRepository.get(ctx).setBlockNotifications(false)
                ProfileStateManager.setDndEnabled(ctx, false)
                MikaCommandOutcome("DND band kar diya, purani setting restore.", mood = "relaxed")
            }
        ),
        MikaCommandSpec(
            id = "championship_on",
            label = "Championship ON",
            description = "DND + Call silencer + Mistouch lock + Brightness lock ek sath ON",
            risky = true,
            confirmQuestion = "Pakka Championship mode ON karun? (DND, call silencer, mistouch aur brightness lock lagega.)",
            matches = { Regex("""\bchampionship\b|\besports mode\b""").containsMatchIn(it) && !hasOffWord(it) },
            execute = { ctx, _, _, _ ->
                val repo = GameSpaceRepository.get(ctx)
                val prefs = repo.state.value
                repo.setChampionshipMode(true)
                repo.setBlockNotifications(true)
                repo.setCallSilencer(true)
                repo.setMistouchLock(true)
                repo.setBrightnessLock(true, prefs.lockedBrightnessValue)
                ProfileStateManager.setDndEnabled(ctx, true)
                if (PermissionHelper.hasWriteSettings(ctx)) {
                    ProfileStateManager.applyBrightness(ctx, prefs.lockedBrightnessValue, lockManual = true)
                }
                MikaCommandOutcome("Championship mode ON! (Jo permissions allowed hain wo active.)", avatarCommand = "jump", mood = "happy")
            }
        ),
        MikaCommandSpec(
            id = "championship_off",
            label = "Championship OFF",
            description = "Championship mode band karke settings restore karo",
            matches = { Regex("""\bchampionship\b|\besports mode\b""").containsMatchIn(it) && hasOffWord(it) },
            execute = { ctx, _, _, _ ->
                val repo = GameSpaceRepository.get(ctx)
                repo.setChampionshipMode(false)
                repo.setBlockNotifications(false)
                repo.setCallSilencer(false)
                repo.setMistouchLock(false)
                repo.setBrightnessLock(false, repo.state.value.lockedBrightnessValue)
                ProfileStateManager.restorePreviousSettings(ctx)
                MikaCommandOutcome("Championship mode OFF — purani settings restore.", mood = "relaxed")
            }
        ),
        MikaCommandSpec(
            id = "mode_power",
            label = "Power saving",
            description = "Power saving app profile ON (CPU/GPU speed nahi badalta)",
            matches = { Regex("""power\s*sav|battery\s*sav""").containsMatchIn(it) },
            execute = { ctx, _, _, activePkg ->
                val repo = GameSpaceRepository.get(ctx)
                repo.setGameMode(activePkg ?: repo.state.value.selectedGamePackage, GamingMode.POWER_SAVING)
                ProfileStateManager.applyModeForSession(ctx, GamingMode.POWER_SAVING)
                MikaCommandOutcome("Power saving profile ON (CPU/GPU speed unchanged).", mood = "relaxed")
            }
        ),
        MikaCommandSpec(
            id = "mode_balanced",
            label = "Balanced",
            description = "Balanced app profile ON",
            matches = { Regex("""\bbalanced\b""").containsMatchIn(it) },
            execute = { ctx, _, _, activePkg ->
                val repo = GameSpaceRepository.get(ctx)
                repo.setGameMode(activePkg ?: repo.state.value.selectedGamePackage, GamingMode.BALANCED)
                ProfileStateManager.applyModeForSession(ctx, GamingMode.BALANCED)
                MikaCommandOutcome("Balanced profile ON.", mood = "happy")
            }
        ),
        MikaCommandSpec(
            id = "mode_pro",
            label = "Pro Gamer",
            description = "Pro Gamer app profile ON (CPU/GPU speed nahi badalta)",
            matches = { Regex("""pro\s*gamer|pro\s*mode""").containsMatchIn(it) },
            execute = { ctx, _, _, activePkg ->
                val repo = GameSpaceRepository.get(ctx)
                repo.setGameMode(activePkg ?: repo.state.value.selectedGamePackage, GamingMode.PRO_GAMER)
                ProfileStateManager.applyModeForSession(ctx, GamingMode.PRO_GAMER)
                MikaCommandOutcome("Pro Gamer profile ON (CPU/GPU speed unchanged).", avatarCommand = "jump", mood = "happy")
            }
        ),
        MikaCommandSpec(
            id = "mistouch_on",
            label = "Mistouch / Dimmed Clock ON",
            description = "Touch-protection clock overlay ON (2s hold se unlock)",
            matches = { Regex("""\b(mistouch|touch lock|touch protection|dimmed clock|screen lock)\b""").containsMatchIn(it) && !hasOffWord(it) && !it.contains("unlock") },
            execute = { ctx, _, _, _ ->
                GameSpaceRepository.get(ctx).setMistouchLock(true)
                MikaCommandOutcome("Touch protection clock ON (2 sec hold se unlock hoga).")
            }
        ),
        MikaCommandSpec(
            id = "mistouch_off",
            label = "Mistouch OFF",
            description = "Mistouch lock / dimmed clock band karo",
            matches = { Regex("""\b(mistouch|touch lock|touch protection|dimmed clock|screen lock)\b""").containsMatchIn(it) && (hasOffWord(it) || it.contains("unlock")) },
            execute = { ctx, _, _, _ ->
                GameSpaceRepository.get(ctx).setMistouchLock(false)
                MikaCommandOutcome("Mistouch lock OFF kar diya.")
            }
        ),
        // Mini stats pill & Timers
        MikaCommandSpec(
            id = "pill_on",
            label = "Stats pill ON",
            description = "Movable mini Temp/Battery/Ping pill dikhao",
            matches = { Regex("""\b(stats?\s*pill|mini\s*pill|floating\s*stats?)\b""").containsMatchIn(it) && !hasOffWord(it) },
            execute = { ctx, _, _, _ ->
                GameSpaceRepository.get(ctx).setStatsPillEnabled(true)
                MikaCommandOutcome("Mini stats pill ON! (Overlay permission allowed ho to dikhega.)")
            }
        ),
        MikaCommandSpec(
            id = "pill_off",
            label = "Stats pill OFF",
            description = "Mini stats pill chhupao",
            matches = { Regex("""\b(stats?\s*pill|mini\s*pill|floating\s*stats?)\b""").containsMatchIn(it) && hasOffWord(it) },
            execute = { ctx, _, _, _ ->
                GameSpaceRepository.get(ctx).setStatsPillEnabled(false)
                MikaCommandOutcome("Mini stats pill OFF.")
            }
        ),
        MikaCommandSpec(
            id = "timer_clear",
            label = "Timers band",
            description = "Saare active game timers cancel karo",
            risky = true,
            confirmQuestion = "Pakka saare active timers cancel kar dun?",
            matches = { Regex("""(timer|timers).*(clear|band|cancel|stop|delete|hatao)""").containsMatchIn(it) },
            execute = { _, _, _, _ ->
                MikaCommandOutcome(GameTimersManager.clearAll(), mood = "relaxed")
            }
        ),
        MikaCommandSpec(
            id = "timer_set",
            label = "Set game timer",
            description = "Respawn/buff/break timer start karo (e.g. '2 min timer')",
            matches = { Regex("""(\d+)\s*(?:sec|second|s|min|minute|m)\b.*\btimer\b|\btimer\b.*(\d+)\s*(?:sec|second|s|min|minute|m)""").containsMatchIn(it) },
            execute = { ctx, raw, _, _ ->
                val low = raw.lowercase(Locale.ROOT)
                val secMatch = Regex("""(\d+)\s*(sec|second|min|minute|s|m)\b""").find(low)
                val qty = secMatch?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 1
                val unit = secMatch?.groupValues?.getOrNull(2).orEmpty()
                val totalSec = if (unit.startsWith("s")) qty else qty * 60
                val label = when {
                    "respawn" in low -> "Respawn"
                    "buff" in low -> "Buff"
                    "zone" in low -> "Zone"
                    "break" in low || "paani" in low -> "Break"
                    else -> "Game timer"
                }
                MikaCommandOutcome(GameTimersManager.startTimer(ctx, label, totalSec), mood = "happy")
            }
        ),
        // Capture & Cleanup
        MikaCommandSpec(
            id = "screenshot",
            label = "Screenshot",
            description = "Android capture popup se screenshot lo",
            matches = { Regex("""\b(screenshot|screen shot|photo lo)\b""").containsMatchIn(it) },
            execute = { ctx, _, _, _ ->
                ScreenCaptureActivity.launch(ctx, ScreenCaptureActivity.MODE_SCREENSHOT)
                MikaCommandOutcome("Screenshot le rahi hoon — Android popup allow karo.")
            }
        ),
        MikaCommandSpec(
            id = "record_start",
            label = "Recording START",
            description = "Screen recording start karo (video only)",
            matches = { Regex("""\b(recording|record|screen record)\b""").containsMatchIn(it) && !hasOffWord(it) && !it.contains("save") },
            execute = { ctx, _, _, _ ->
                ScreenCaptureActivity.launch(ctx, ScreenCaptureActivity.MODE_RECORDING)
                MikaCommandOutcome("Recording shuru karne ke liye Android popup allow karo.")
            }
        ),
        MikaCommandSpec(
            id = "record_stop",
            label = "Recording STOP",
            description = "Chal rahi screen recording stop & save karo",
            matches = { Regex("""\b(recording|record|screen record)\b""").containsMatchIn(it) && (hasOffWord(it) || it.contains("save")) },
            execute = { ctx, _, _, _ ->
                val repo = GameSpaceRepository.get(ctx)
                if (repo.isScreenRecording.value) {
                    ScreenCaptureService.stopRecording(ctx)
                    MikaCommandOutcome("Recording stop karke save kar rahi hoon!")
                } else {
                    MikaCommandOutcome("Abhi koi screen recording nahi chal rahi hai.")
                }
            }
        ),
        MikaCommandSpec(
            id = "cleanup",
            label = "RAM Cleanup",
            description = "Android allowed background cleanup (real before/after MB)",
            risky = true,
            confirmQuestion = "Pakka RAM cleanup run karun? (Sirf Android-allowed background caches saaf honge.)",
            matches = { Regex("""\b(cleanup|clean up|ram saaf|clean ram|clear ram)\b""").containsMatchIn(it) },
            execute = { ctx, _, _, _ ->
                val res = CleanupHelper.runHonestCleanup(ctx)
                MikaCommandOutcome(res.summary, mood = "happy")
            }
        ),
        // Floating 3D Mika / Commentary / Bubble
        MikaCommandSpec(
            id = "float3d_off",
            label = "Floating 3D OFF",
            description = "Floating 3D Mika band karke halka bubble rakho",
            matches = { Regex("""floating\s*3d|3d\s*mika""").containsMatchIn(it) && hasOffWord(it) },
            execute = { ctx, _, _, _ ->
                val mem = MikaMemoryStore.get(ctx)
                mem.setFloating3dEnabled(false)
                MikaCommandOutcome("Floating 3D Mika band kar diya (bubble/battery friendly).")
            }
        ),
        MikaCommandSpec(
            id = "float3d_on",
            label = "Floating 3D ON",
            description = "Optional floating 3D Mika over games (15 FPS cap, heat pe auto-off)",
            matches = { Regex("""floating\s*3d|3d\s*mika""").containsMatchIn(it) && !hasOffWord(it) },
            execute = { ctx, _, stats, _ ->
                val mem = MikaMemoryStore.get(ctx)
                val temp = stats.temperatureCelsius ?: 0f
                if (temp >= 43f) {
                    MikaCommandOutcome("Abhi phone ${String.format(Locale.US, "%.1f°C", temp)} garam hai — 3D overlay pause rakha hai.")
                } else {
                    mem.setBubbleEnabled(false)
                    mem.setFloating3dEnabled(true)
                    MikaCommandOutcome("Floating 3D Mika ON (15 FPS cap, 43°C par auto bubble).")
                }
            }
        ),
        MikaCommandSpec(
            id = "commentary_off",
            label = "Commentary OFF",
            description = "Screen commentary band karo",
            matches = { Regex("""\bcommentary\b""").containsMatchIn(it) && hasOffWord(it) },
            execute = { ctx, _, _, _ ->
                MikaMemoryStore.get(ctx).setCommentaryEnabled(false)
                ScreenCaptureService.stopCommentary(ctx)
                MikaCommandOutcome("Live commentary band kar di.")
            }
        ),
        // Memory wipe (risky)
        MikaCommandSpec(
            id = "clear_memory",
            label = "Memory clear",
            description = "Mika ki saari saved facts aur notes delete karo",
            risky = true,
            confirmQuestion = "Pakka meri saari saved memory delete kar dun?",
            matches = { Regex("""sab bhool|forget all|memory (?:clear|saaf|mitao)""").containsMatchIn(it) },
            execute = { ctx, _, _, _ ->
                MikaMemoryStore.get(ctx).clearMemory()
                MikaAiClient.clearHistory()
                MikaCommandOutcome("Saari memory saaf kar di!", mood = "relaxed")
            }
        ),
        // System panels
        MikaCommandSpec(
            id = "wifi_panel",
            label = "Wi-Fi panel",
            description = "Android Wi-Fi quick panel kholo",
            matches = { Regex("""\bwi-?fi\b""").containsMatchIn(it) },
            execute = { ctx, _, _, _ ->
                runCatching {
                    val intent = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                        Intent(Settings.Panel.ACTION_WIFI)
                    } else {
                        Intent(Settings.ACTION_WIFI_SETTINGS)
                    }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    ctx.startActivity(intent)
                }.onFailure {
                    runCatching {
                        ctx.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                }
                MikaCommandOutcome("Wi-Fi settings khol diya.")
            }
        ),
        // Gaming session & reactions (manual triggers)
        MikaCommandSpec(
            id = "break_cancel",
            label = "Break reminder off",
            description = "Water/break reminder band karo",
            matches = { Regex("""(break|paani).*(band|cancel|stop|mat)""").containsMatchIn(it) },
            execute = { _, _, _, _ -> MikaCommandOutcome(MikaSessionTracker.cancelBreakReminder(), mood = "relaxed") }
        ),
        MikaCommandSpec(
            id = "break_set",
            label = "Break reminder",
            description = "Minutes ke baad paani/break reminder set karo",
            matches = { Regex("""(\d+)\s*(?:minute|min)\b.*(?:break|paani)""").containsMatchIn(it) },
            execute = { ctx, raw, _, _ ->
                val mins = Regex("""(\d+)""").find(raw)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 30
                MikaCommandOutcome(MikaSessionTracker.scheduleBreakReminder(ctx, mins), avatarCommand = "wave", mood = "happy")
            }
        ),
        MikaCommandSpec(
            id = "game_start",
            label = "Game shuru",
            description = "Session timer & scoreboard shuru karo",
            matches = { Regex("""game\s+(shuru|start)""").containsMatchIn(it) },
            execute = { _, _, _, _ -> MikaCommandOutcome(MikaSessionTracker.startSession(), avatarCommand = "jump", mood = "happy") }
        ),
        MikaCommandSpec(
            id = "session_time",
            label = "Kitni der hua",
            description = "Current gaming session time batao",
            matches = { Regex("""kitni der|kitna (time|der) (hua|khela)""").containsMatchIn(it) },
            execute = { _, _, _, _ ->
                val mins = MikaSessionTracker.elapsedMinutes()
                MikaCommandOutcome(if (mins != null) "$mins minute se khel rahe ho." else "Pehle bolo: game shuru.")
            }
        ),
        MikaCommandSpec(
            id = "react_headshot",
            label = "Headshot reaction",
            description = "Headshot par Mika celebrate kare",
            matches = { Regex("""\bheadshot\b""").containsMatchIn(it) },
            execute = { _, _, _, _ -> MikaCommandOutcome(headshotLines.random(), avatarCommand = "jump", mood = "surprised") }
        ),
        MikaCommandSpec(
            id = "react_win",
            label = "Jeet reaction",
            description = "Win record karo aur celebrate karo",
            matches = { Regex("""(jeet|jit)\s*(gaya|gayi|gaye)|\bjeeta\b|booyah|chicken dinner""").containsMatchIn(it) },
            execute = { _, _, _, _ ->
                val totalWins = MikaSessionTracker.recordWin()
                MikaCommandOutcome("${winLines.random()} (Jeet: $totalWins)", avatarCommand = "dance", mood = "happy")
            }
        ),
        MikaCommandSpec(
            id = "react_loss",
            label = "Haar reaction",
            description = "Loss record karo aur motivate karo",
            matches = { Regex("""haar\s*(gaya|gayi|gaye)|\bhaara\b""").containsMatchIn(it) },
            execute = { _, _, _, _ ->
                MikaSessionTracker.recordLoss()
                MikaCommandOutcome(lossLines.random(), avatarCommand = "bow", mood = "relaxed")
            }
        ),
        MikaCommandSpec(
            id = "session_score",
            label = "Score check",
            description = "Session win/loss score batao",
            matches = { Regex("""\bscore\b""").containsMatchIn(it) },
            execute = { _, _, _, _ ->
                MikaCommandOutcome("Is session mein ${MikaSessionTracker.wins} jeet aur ${MikaSessionTracker.losses} haar.")
            }
        ),
        // Real Hardware Telemetry
        MikaCommandSpec(
            id = "status_temp",
            label = "Temperature check",
            description = "Real battery temperature aur thermal status",
            matches = { Regex("""garam|heat|\btemp\b|temperature|taapman""").containsMatchIn(it) },
            execute = { ctx, _, stats, _ ->
                val prefs = GameSpaceRepository.get(ctx).state.value
                val temp = stats.temperatureCelsius
                if (temp != null) {
                    val f = String.format(Locale.US, "%.1f°C", temp)
                    val advice = when {
                        temp >= prefs.strongWarnTempC -> " Kaafi garam hai — break lo aur charger unplug karo!"
                        temp >= prefs.warnTempC -> " Thoda warm hai, graphics/FPS kam kar lo."
                        else -> " Sab normal lag raha hai."
                    }
                    MikaCommandOutcome("Battery temperature abhi $f hai (thermal: ${stats.thermalStatusLabel}).$advice")
                } else {
                    MikaCommandOutcome("Temperature reading abhi unavailable hai (--).")
                }
            }
        ),
        MikaCommandSpec(
            id = "status_battery",
            label = "Battery check",
            description = "Real battery % aur charging state",
            matches = { Regex("""\b(battery|charge|charging)\b""").containsMatchIn(it) },
            execute = { _, _, stats, _ ->
                val bat = stats.batteryPercent
                if (bat != null) {
                    MikaCommandOutcome("Battery abhi $bat% hai${if (stats.isCharging) " (charging)" else ""}.")
                } else {
                    MikaCommandOutcome("Battery reading unavailable hai (--).")
                }
            }
        ),
        MikaCommandSpec(
            id = "status_ram",
            label = "Free RAM check",
            description = "Real free RAM reading",
            matches = { Regex("""\bram\b|memory kitni|free memory""").containsMatchIn(it) },
            execute = { _, _, stats, _ ->
                val free = stats.freeRamMb
                val total = stats.totalRamMb
                if (free != null && total != null) {
                    MikaCommandOutcome("Free RAM abhi $free MB hai (total ${String.format(Locale.US, "%.1f", total / 1024f)} GB).")
                } else {
                    MikaCommandOutcome("RAM reading abhi unavailable hai (--).")
                }
            }
        ),
        MikaCommandSpec(
            id = "status_ping",
            label = "Ping check",
            description = "Real general network latency reading",
            matches = { Regex("""\b(ping|latency|network|net kaisa)\b""").containsMatchIn(it) },
            execute = { _, _, stats, _ ->
                val net = stats.networkType ?: "--"
                val ping = stats.pingMs?.let { "$it ms" } ?: "-- ms"
                MikaCommandOutcome("Network: $net, general ping: $ping (game server ping nahi hota).")
            }
        ),
        MikaCommandSpec(
            id = "status_hz",
            label = "Screen Hz check",
            description = "Real screen refresh rate reading",
            matches = { Regex("""\b(hz|refresh rate)\b""").containsMatchIn(it) },
            execute = { _, _, stats, _ ->
                MikaCommandOutcome("Screen refresh rate abhi ${stats.screenHz?.let { "$it Hz" } ?: "-- Hz"} hai.")
            }
        ),
        MikaCommandSpec(
            id = "auto_optimize",
            label = "Auto-optimize app",
            description = "Detect SoC, RAM & capabilities and tune Mika settings automatically",
            matches = { Regex("""(auto[\s-]?optimize|phone optimize|optimize karo|app optimize|device check)""").containsMatchIn(it) },
            execute = { ctx, _, _, _ ->
                val report = com.mika.gamespace.data.MikaAutoOptimizer.applyAutoOptimize(ctx)
                MikaCommandOutcome("Optimize kar diya! ${report.lastSummary}", mood = "happy")
            }
        )
    )

    private val byId = commands.associateBy { it.id }

    fun findMatch(lowerText: String): MikaCommandSpec? = commands.firstOrNull { it.matches(lowerText) }

    fun aiPromptCommands(): String =
        commands.joinToString(", ") { "[${it.id}]" }

    suspend fun requestOrRun(
        ctx: Context,
        spec: MikaCommandSpec,
        rawText: String,
        stats: DeviceStats,
        activeGamePkg: String?,
        bypassConfirm: Boolean = false
    ): MikaCommandOutcome {
        if (spec.risky && !bypassConfirm) {
            pendingStats = stats
            pendingGamePkg = activeGamePkg
            _pendingConfirmation.value = PendingCommand(
                id = spec.id,
                label = spec.label,
                confirmQuestion = spec.confirmQuestion.ifBlank { "Pakka ${spec.label} karun?" },
                rawText = rawText
            )
            return MikaCommandOutcome(
                reply = spec.confirmQuestion.ifBlank { "Pakka ${spec.label} karun? Haan ya nahi bolo." },
                mood = "surprised",
                awaitingConfirmation = true
            )
        }
        return spec.execute(ctx, rawText, stats, activeGamePkg)
    }

    suspend fun executeByIdFromAi(
        ctx: Context,
        id: String,
        rawText: String,
        stats: DeviceStats,
        activeGamePkg: String?
    ): MikaCommandOutcome? {
        val spec = byId[id.lowercase(Locale.ROOT)] ?: return null
        return requestOrRun(ctx, spec, rawText, stats, activeGamePkg, bypassConfirm = false)
    }

    suspend fun confirmPending(ctx: Context): MikaCommandOutcome? {
        val pending = _pendingConfirmation.value ?: return null
        _pendingConfirmation.value = null
        val spec = byId[pending.id] ?: return null
        return spec.execute(ctx, pending.rawText, pendingStats, pendingGamePkg)
    }

    fun cancelPending(): MikaCommandOutcome {
        _pendingConfirmation.value = null
        return MikaCommandOutcome("Theek hai, cancel kar diya.", mood = "relaxed")
    }

    private fun hasOffWord(t: String): Boolean =
        Regex("""\b(off|band|hatao|disable|stop|roko|close|chhupao|hide)\b""").containsMatchIn(t)
}
