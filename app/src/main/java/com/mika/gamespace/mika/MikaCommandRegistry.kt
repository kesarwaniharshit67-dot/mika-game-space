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
        // Identity (offline, instant — never hallucinate OEM brands)
        MikaCommandSpec(
            id = "developer_info",
            label = "Developer info",
            description = "Mika Game Space ke developer ka naam batao",
            matches = {
                Regex("""(developer|creator|founder|author|owner|malik|kisne banaya|banane wala|banaya hai|who made you|who built you|who created you|transsion|infinix|tecno|techna)""")
                    .containsMatchIn(it)
            },
            execute = { _, _, _, _ ->
                MikaCommandOutcome(
                    "Mujhe Harshit Kesarwani ne banaya hai! Main Mika Game Space ki AI companion hoon.",
                    avatarCommand = "wave",
                    mood = "happy"
                )
            }
        ),
        // Call silencer & call prompt
        MikaCommandSpec(
            id = "call_silencer_off",
            label = "Call silencer OFF",
            description = "Unknown call silencer band karo",
            matches = { Regex("""call\s*silenc|unknown\s*call""").containsMatchIn(it) && hasOffWord(it) },
            execute = { ctx, _, _, _ ->
                GameSpaceRepository.get(ctx).setCallSilencer(false)
                MikaCommandOutcome("Call silencer OFF kar diya.", mood = "relaxed")
            }
        ),
        MikaCommandSpec(
            id = "call_silencer_on",
            label = "Call silencer ON",
            description = "Unknown incoming calls silent karo (reject nahi)",
            matches = { Regex("""call\s*silenc|unknown\s*call""").containsMatchIn(it) && !hasOffWord(it) },
            execute = { ctx, _, _, _ ->
                if (!PermissionHelper.hasCallScreeningRole(ctx)) {
                    MikaCommandOutcome(
                        "Call silencer ke liye Focus tab mein Call Screening role allow karo.",
                        needsPermissionHint = "call_role"
                    )
                } else {
                    GameSpaceRepository.get(ctx).setCallSilencer(true)
                    MikaCommandOutcome("Call silencer ON — unknown calls silent rahenge (reject nahi).", mood = "happy")
                }
            }
        ),
        MikaCommandSpec(
            id = "call_prompt_off",
            label = "Call prompt OFF",
            description = "Call uthaun prompt band karo",
            matches = { Regex("""call\s*prompt|call\s*popup""").containsMatchIn(it) && hasOffWord(it) },
            execute = { ctx, _, _, _ ->
                GameSpaceRepository.get(ctx).setCallPromptEnabled(false)
                MikaCommandOutcome("Call uthaun prompt OFF kar diya.")
            }
        ),
        MikaCommandSpec(
            id = "call_prompt_on",
            label = "Call prompt ON",
            description = "Incoming call par Accept/Reject/Ignore prompt dikhao",
            matches = { Regex("""call\s*prompt|call\s*popup""").containsMatchIn(it) && !hasOffWord(it) },
            execute = { ctx, _, _, _ ->
                GameSpaceRepository.get(ctx).setCallPromptEnabled(true)
                MikaCommandOutcome("Call uthaun prompt ON! (Kabhi auto-answer nahi hota.)")
            }
        ),
        // Brightness & Display
        MikaCommandSpec(
            id = "brightness_lock_off",
            label = "Brightness unlock",
            description = "Brightness lock hatao",
            matches = { Regex("""brightness.*(unlock|lock\s*off|lock\s*band|lock\s*hatao)""").containsMatchIn(it) },
            execute = { ctx, _, _, _ ->
                val repo = GameSpaceRepository.get(ctx)
                repo.setBrightnessLock(false, repo.state.value.lockedBrightnessValue)
                ProfileStateManager.unregisterBrightnessLockObserver(ctx)
                MikaCommandOutcome("Brightness unlock kar diya.", mood = "relaxed")
            }
        ),
        MikaCommandSpec(
            id = "brightness_lock_on",
            label = "Brightness lock",
            description = "Current brightness lock karo",
            matches = { Regex("""brightness\s*lock""").containsMatchIn(it) && !hasOffWord(it) },
            execute = { ctx, _, _, _ ->
                if (!PermissionHelper.hasWriteSettings(ctx)) {
                    MikaCommandOutcome("Brightness control ke liye Modify System Settings allow karo.", needsPermissionHint = "write_settings")
                } else {
                    val cur = ProfileStateManager.readCurrentBrightness(ctx) ?: GameSpaceRepository.get(ctx).state.value.lockedBrightnessValue
                    GameSpaceRepository.get(ctx).setBrightnessLock(true, cur)
                    ProfileStateManager.applyBrightness(ctx, cur, lockManual = true)
                    MikaCommandOutcome("Brightness lock kar diya (${(cur * 100 / 255).coerceIn(1, 100)}%).", mood = "happy")
                }
            }
        ),
        MikaCommandSpec(
            id = "brightness_set",
            label = "Brightness adjust",
            description = "Brightness % set/badhao/kam karo (e.g. 'brightness 70')",
            matches = { Regex("""\bbrightness\b|\broshni\b""").containsMatchIn(it) && !it.contains("lock") && !it.contains("unlock") },
            execute = { ctx, raw, _, _ ->
                if (!PermissionHelper.hasWriteSettings(ctx)) {
                    MikaCommandOutcome("Brightness badalne ke liye Modify System Settings allow karo.", needsPermissionHint = "write_settings")
                } else {
                    val low = raw.lowercase(Locale.ROOT)
                    val cur = ProfileStateManager.readCurrentBrightness(ctx) ?: 140
                    val numMatch = Regex("""(\d{1,3})""").find(low)?.groupValues?.getOrNull(1)?.toIntOrNull()
                    val pct = when {
                        numMatch != null -> numMatch.coerceIn(5, 100)
                        low.contains("full") || low.contains("max") || low.contains("100") -> 100
                        low.contains("half") || low.contains("aadhi") || low.contains("medium") -> 50
                        low.contains("min") || low.contains("kam") || low.contains("low") || low.contains("dim") ->
                            ((cur * 100 / 255) - 20).coerceAtLeast(10)
                        low.contains("badha") || low.contains("zyada") || low.contains("up") || low.contains("high") ->
                            ((cur * 100 / 255) + 20).coerceAtMost(100)
                        else -> (cur * 100 / 255).coerceIn(5, 100)
                    }
                    val rawVal = (pct * 255 / 100).coerceIn(12, 255)
                    GameSpaceRepository.get(ctx).setBrightnessLock(true, rawVal)
                    ProfileStateManager.applyBrightness(ctx, rawVal, lockManual = true)
                    MikaCommandOutcome("Brightness $pct% set kar diya!", mood = "happy")
                }
            }
        ),
        MikaCommandSpec(
            id = "refresh_rate_set",
            label = "Refresh rate switch",
            description = "60 Hz / 90 Hz / high refresh rate set karo",
            matches = { Regex("""\b(60|90|120|144)\s*hz\b|(high|standard)\s*(refresh|hz)|refresh\s*rate\s*(badlo|change|high|standard|karo)""").containsMatchIn(it) },
            execute = { ctx, raw, _, _ ->
                val low = raw.lowercase(Locale.ROOT)
                val choice = if (low.contains("60") || low.contains("standard") || low.contains("low")) {
                    com.mika.gamespace.ui.state.RefreshRateChoice.STANDARD
                } else {
                    com.mika.gamespace.ui.state.RefreshRateChoice.HIGH
                }
                GameSpaceRepository.get(ctx).setRefreshChoice(choice)
                val res = com.mika.gamespace.profile.SystemControlHelper.applyRefreshRateSmart(
                    context = ctx,
                    choice = choice,
                    openSettingsIfBlocked = true
                )
                MikaCommandOutcome(res.message)
            }
        ),
        // Net Guard VPN firewall
        MikaCommandSpec(
            id = "netguard_off",
            label = "Net Guard OFF",
            description = "Background apps firewall band karo",
            matches = { Regex("""net\s*guard|firewall""").containsMatchIn(it) && hasOffWord(it) },
            execute = { ctx, _, _, _ ->
                GameSpaceRepository.get(ctx).setNetGuardEnabled(false)
                com.mika.gamespace.ultron.MikaRuntime.orchestrator?.userWantsNetGuard = false
                com.mika.gamespace.ultron.MikaNetGuardService.requestStop(ctx)
                MikaCommandOutcome("Net Guard OFF — sab apps ka internet normal.", mood = "relaxed")
            }
        ),
        MikaCommandSpec(
            id = "netguard_on",
            label = "Net Guard ON",
            description = "Local VPN firewall ON (baaki apps ka net rukega)",
            risky = true,
            confirmQuestion = "Pakka Net Guard ON karun? Game ke alawa baaki apps (YouTube/Instagram) ka net band ho jayega.",
            matches = { Regex("""net\s*guard|firewall""").containsMatchIn(it) && !hasOffWord(it) },
            execute = { ctx, _, _, _ ->
                GameSpaceRepository.get(ctx).setNetGuardEnabled(true)
                com.mika.gamespace.ultron.MikaRuntime.orchestrator?.userWantsNetGuard = true
                MikaCommandOutcome("Net Guard ON armed! Game chalte hi background apps block hongi (one-time VPN consent chahiye).", mood = "happy")
            }
        ),
        // System panels (inline floating sheets on Android 10+)
        MikaCommandSpec(
            id = "wifi_panel",
            label = "Wi-Fi panel",
            description = "Android Wi-Fi quick panel kholo",
            matches = { Regex("""\bwi-?fi\b""").containsMatchIn(it) },
            execute = { ctx, _, _, _ ->
                com.mika.gamespace.profile.SystemControlHelper.openWifiPanel(ctx)
                MikaCommandOutcome("Android Wi-Fi direct toggle allow nahi karta — inline quick panel khol diya!")
            }
        ),
        MikaCommandSpec(
            id = "internet_panel",
            label = "Internet / Mobile data panel",
            description = "Inline Mobile Data & Internet panel kholo",
            matches = { Regex("""mobile\s*data|internet\s*panel|net\s*panel|data\s*(on|off|kholo|panel)""").containsMatchIn(it) },
            execute = { ctx, _, _, _ ->
                com.mika.gamespace.profile.SystemControlHelper.openInternetPanel(ctx)
                MikaCommandOutcome("Android Mobile Data direct toggle allow nahi karta — inline Internet panel khol diya!")
            }
        ),
        MikaCommandSpec(
            id = "sim_settings",
            label = "SIM settings",
            description = "SIM / mobile network settings kholo",
            matches = { Regex("""\bsim\b.*setting|network\s*setting""").containsMatchIn(it) },
            execute = { ctx, _, _, _ ->
                com.mika.gamespace.profile.SystemControlHelper.openSimSettings(ctx)
                MikaCommandOutcome("SIM settings khol di.")
            }
        ),
        MikaCommandSpec(
            id = "bluetooth_settings",
            label = "Bluetooth settings",
            description = "Bluetooth earbuds settings kholo",
            matches = { Regex("""\bbluetooth\b|\bearbuds?\b|\btws\b""").containsMatchIn(it) },
            execute = { ctx, _, _, _ ->
                com.mika.gamespace.profile.SystemControlHelper.openBluetoothSettings(ctx)
                MikaCommandOutcome("Bluetooth settings khol di.")
            }
        ),
        // Floating Mika size, lock, bubble, sidebar
        MikaCommandSpec(
            id = "float3d_size",
            label = "3D Mika size",
            description = "Floating 3D Mika small/medium/large karo",
            matches = { Regex("""mika.*(chhot|small|badi|large|medium|normal)|size\s*(small|medium|large)""").containsMatchIn(it) },
            execute = { ctx, raw, _, _ ->
                val low = raw.lowercase(Locale.ROOT)
                val (idx, label) = when {
                    low.contains("chhot") || low.contains("small") -> 0 to "Small"
                    low.contains("badi") || low.contains("large") || low.contains("big") -> 2 to "Large"
                    else -> 1 to "Medium"
                }
                MikaMemoryStore.get(ctx).setFloating3dSize(idx)
                MikaCommandOutcome("3D Mika size $label kar diya!", mood = "happy")
            }
        ),
        MikaCommandSpec(
            id = "float3d_lock",
            label = "Lock Mika touch",
            description = "3D Mika touch-passthrough lock ON",
            matches = { Regex("""mika\s*(touch\s*)?lock""").containsMatchIn(it) && !it.contains("unlock") && !hasOffWord(it) },
            execute = { _, _, _, _ ->
                com.mika.gamespace.ultron.MikaRuntime.floatingMikaController?.setTouchLock(true)
                MikaCommandOutcome("Mika touch lock ON — saare touches seedha game ko jayenge.")
            }
        ),
        MikaCommandSpec(
            id = "float3d_unlock",
            label = "Unlock Mika touch",
            description = "3D Mika touch lock OFF",
            matches = { Regex("""mika\s*(touch\s*)?(unlock|lock\s*off|lock\s*hatao)""").containsMatchIn(it) },
            execute = { _, _, _, _ ->
                com.mika.gamespace.ultron.MikaRuntime.floatingMikaController?.setTouchLock(false)
                MikaCommandOutcome("Mika unlock ho gayi — ab drag kar sakte ho.")
            }
        ),
        MikaCommandSpec(
            id = "bubble_off",
            label = "Bubble OFF",
            description = "Floating Mika bubble chhupao",
            matches = { Regex("""\bbubble\b""").containsMatchIn(it) && hasOffWord(it) },
            execute = { ctx, _, _, _ ->
                MikaMemoryStore.get(ctx).setBubbleEnabled(false)
                MikaCommandOutcome("Mika bubble chhupa diya.")
            }
        ),
        MikaCommandSpec(
            id = "bubble_on",
            label = "Bubble ON",
            description = "Halka Mika bubble dikhao",
            matches = { Regex("""\bbubble\b""").containsMatchIn(it) && !hasOffWord(it) },
            execute = { ctx, _, _, _ ->
                val mem = MikaMemoryStore.get(ctx)
                mem.setFloating3dEnabled(false)
                mem.setBubbleEnabled(true)
                MikaCommandOutcome("Halka Mika bubble ON!")
            }
        ),
        MikaCommandSpec(
            id = "sidebar_close",
            label = "Close sidebar",
            description = "In-game side bar band karo",
            matches = { Regex("""(side\s*bar|panel|menu).*(band|close|hide|hatao)""").containsMatchIn(it) },
            execute = { _, _, _, _ ->
                com.mika.gamespace.ultron.MikaRuntime.panelOpenRequestListener?.invoke(false)
                MikaCommandOutcome("Side bar band kar diya.")
            }
        ),
        MikaCommandSpec(
            id = "sidebar_open",
            label = "Open sidebar",
            description = "In-game side bar kholo",
            matches = { Regex("""(side\s*bar|game\s*panel|boost\s*panel).*(khol|open|show|dikha)""").containsMatchIn(it) },
            execute = { _, _, _, _ ->
                com.mika.gamespace.ultron.MikaRuntime.panelOpenRequestListener?.invoke(true)
                MikaCommandOutcome("Side bar khol diya!")
            }
        ),
        // Themes & Language (live instant switch!)
        MikaCommandSpec(
            id = "theme_set",
            label = "Switch theme",
            description = "8 brand themes switch karo (dark/oled/slate/hyperos/motorsport/mecha/crimson/pixel)",
            matches = { Regex("""\b(dark|oled|slate|hyper\s*os|hyper|motorsport|gold|mecha|orange|rog|crimson|red|pixel|mono)\b.*\btheme\b|\btheme\b.*\b(dark|oled|slate|hyper\s*os|hyper|motorsport|gold|mecha|orange|rog|crimson|red|pixel|mono)\b""").containsMatchIn(it) },
            execute = { ctx, raw, _, _ ->
                val low = raw.lowercase(Locale.ROOT)
                val theme = when {
                    "oled" in low -> com.mika.gamespace.ui.state.AppThemeOption.OLED
                    "slate" in low -> com.mika.gamespace.ui.state.AppThemeOption.SLATE
                    "hyper" in low -> com.mika.gamespace.ui.state.AppThemeOption.HYPER_BLUE
                    "motor" in low || "gold" in low -> com.mika.gamespace.ui.state.AppThemeOption.MOTORSPORT_GOLD
                    "mecha" in low || "orange" in low -> com.mika.gamespace.ui.state.AppThemeOption.MECHA_ORANGE
                    "rog" in low || "crimson" in low || "red" in low -> com.mika.gamespace.ui.state.AppThemeOption.ROG_CRIMSON
                    "pixel" in low || "mono" in low -> com.mika.gamespace.ui.state.AppThemeOption.PIXEL_MONO
                    else -> com.mika.gamespace.ui.state.AppThemeOption.DARK
                }
                GameSpaceRepository.get(ctx).setTheme(theme)
                MikaCommandOutcome("${theme.label} theme lag gaya!", mood = "happy")
            }
        ),
        MikaCommandSpec(
            id = "language_set",
            label = "Switch language",
            description = "Hinglish / English / Hindi switch karo",
            matches = { Regex("""(hinglish|english|hindi)\s*(language|bhasha)|(?:language|bhasha)\s*(hinglish|english|hindi)""").containsMatchIn(it) },
            execute = { ctx, raw, _, _ ->
                val low = raw.lowercase(Locale.ROOT)
                val lang = when {
                    "hindi" in low -> com.mika.gamespace.data.AppLanguage.HINDI
                    "english" in low -> com.mika.gamespace.data.AppLanguage.ENGLISH
                    else -> com.mika.gamespace.data.AppLanguage.HINGLISH
                }
                com.mika.gamespace.data.AppLanguageStore.set(ctx, lang)
                MikaCommandOutcome("Language ${lang.displayName} set kar di!", mood = "happy")
            }
        ),
        // Voice mute/unmute
        MikaCommandSpec(
            id = "voice_mute",
            label = "Mute voice",
            description = "Mika ki awaaz mute karo",
            matches = { Regex("""(awaaz|voice|sound)\s*(band|mute|off)""").containsMatchIn(it) },
            execute = { ctx, _, _, _ ->
                MikaMemoryStore.get(ctx).setVoiceEnabled(false)
                com.mika.gamespace.ultron.MikaRuntime.syncVoiceSettings(ctx)
                MikaCommandOutcome("Awaaz mute kar di — subtitles chalte rahenge.")
            }
        ),
        MikaCommandSpec(
            id = "voice_unmute",
            label = "Unmute voice",
            description = "Mika ki awaaz ON karo",
            matches = { Regex("""(awaaz|voice|sound)\s*(on|chalu|unmute|khol)""").containsMatchIn(it) },
            execute = { ctx, _, _, _ ->
                MikaMemoryStore.get(ctx).setVoiceEnabled(true)
                com.mika.gamespace.ultron.MikaRuntime.syncVoiceSettings(ctx)
                MikaCommandOutcome("Awaaz ON! Ab main bolungi.", mood = "happy")
            }
        ),
        // Quick navigation into Game Space tools
        MikaCommandSpec(
            id = "open_notes",
            label = "Open notes",
            description = "Game notes kholo",
            matches = { Regex("""\bnotes?\b.*(khol|open|dikha)""").containsMatchIn(it) },
            execute = { _, _, _, _ ->
                com.mika.gamespace.ultron.MikaRuntime.openMainScreenListener?.invoke("extra_open_notes")
                MikaCommandOutcome("Game notes khol rahi hoon!")
            }
        ),
        MikaCommandSpec(
            id = "open_gallery",
            label = "Open gallery",
            description = "My Moments gallery kholo",
            matches = { Regex("""\b(gallery|moments|clips?)\b.*(khol|open|dikha)""").containsMatchIn(it) },
            execute = { _, _, _, _ ->
                com.mika.gamespace.ultron.MikaRuntime.openMainScreenListener?.invoke("extra_open_gallery")
                MikaCommandOutcome("My Moments gallery khol rahi hoon!")
            }
        ),
        MikaCommandSpec(
            id = "open_timers",
            label = "Open timers",
            description = "Game timers screen kholo",
            matches = { Regex("""\btimers?\b.*(khol|open|dikha)""").containsMatchIn(it) },
            execute = { _, _, _, _ ->
                com.mika.gamespace.ultron.MikaRuntime.openMainScreenListener?.invoke("extra_open_timers")
                MikaCommandOutcome("Game timers khol rahi hoon!")
            }
        ),
        MikaCommandSpec(
            id = "open_add_game",
            label = "Add game",
            description = "Game add picker kholo",
            matches = { Regex("""game\s*(add|jod)""").containsMatchIn(it) },
            execute = { _, _, _, _ ->
                com.mika.gamespace.ultron.MikaRuntime.openMainScreenListener?.invoke("extra_open_add_game")
                MikaCommandOutcome("Game picker khol rahi hoon!")
            }
        ),
        MikaCommandSpec(
            id = "status_all",
            label = "Full phone status",
            description = "Ek line mein Temp, Battery, RAM, Ping aur Hz batao",
            matches = { Regex("""(full\s*status|sab\s*status|phone\s*status|system\s*status)""").containsMatchIn(it) },
            execute = { _, _, stats, _ ->
                val t = stats.temperatureCelsius?.let { String.format(Locale.US, "%.1f°C", it) } ?: "--"
                val b = stats.batteryPercent?.let { "$it%" } ?: "--"
                val r = stats.freeRamMb?.let { "${it}MB" } ?: "--"
                val p = stats.pingMs?.let { "${it}ms" } ?: "--"
                val h = stats.screenHz?.let { "${it}Hz" } ?: "--"
                MikaCommandOutcome("Temp $t, Bat $b, RAM $r free, Ping $p, Display $h.")
            }
        ),
        MikaCommandSpec(
            id = "what_remembered",
            label = "Memory recall",
            description = "Yaad ki hui baatein sunao",
            matches = { Regex("""kya yaad|what do you remember""").containsMatchIn(it) },
            execute = { ctx, _, _, _ ->
                val m = MikaMemoryStore.get(ctx).state.value
                val parts = buildList {
                    m.facts.forEach { (k, v) -> add("$k: $v") }
                    addAll(m.notes.takeLast(5))
                }
                MikaCommandOutcome(
                    if (parts.isEmpty()) "Abhi aapne kuch yaad nahi karaya."
                    else parts.joinToString(", ")
                )
            }
        ),
        MikaCommandSpec(
            id = "mood_sad",
            label = "Comfort",
            description = "Sad/mood off hone par comfort",
            matches = { Regex("""\b(sad|udaas|bura lag|mood off)\b""").containsMatchIn(it) },
            execute = { _, _, _, _ ->
                MikaCommandOutcome("Arre, kya hua? Thoda paani piyo — main yahin hoon!", avatarCommand = "bow", mood = "relaxed")
            }
        ),
        MikaCommandSpec(
            id = "thanks",
            label = "Thanks",
            description = "Shukriya ka jawab",
            matches = { Regex("""\b(thank|thanks|thank you|shukriya|dhanyavaad)\b""").containsMatchIn(it) },
            execute = { _, _, _, _ ->
                MikaCommandOutcome("Aapka swagat hai! Full focus rakho.", avatarCommand = "wave", mood = "happy")
            }
        ),
        MikaCommandSpec(
            id = "launch_game",
            label = "Launch game",
            description = "Added game launch karo (e.g. 'BGMI kholo')",
            matches = { Regex("""\b(kholo|open|launch|chalao)\b""").containsMatchIn(it) && !it.contains("setting") && !it.contains("panel") },
            execute = { ctx, raw, _, _ ->
                val low = raw.lowercase(Locale.ROOT)
                val games = GameSpaceRepository.get(ctx).state.value.games
                val target = games.firstOrNull { g ->
                    val lbl = g.label.lowercase(Locale.ROOT)
                    low.contains(lbl) || lbl.split(" ").any { it.length >= 3 && low.contains(it) }
                }
                if (target != null) {
                    val launch = ctx.packageManager.getLaunchIntentForPackage(target.packageName)
                        ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    if (launch != null) {
                        com.mika.gamespace.ultron.MikaRuntime.sensorBridge?.notifyManualGameLaunch(target.packageName)
                        runCatching { ctx.startActivity(launch) }
                        MikaCommandOutcome("${target.label} launch kar rahi hoon! All the best!", avatarCommand = "jump", mood = "happy")
                    } else {
                        MikaCommandOutcome("${target.label} ka launch intent nahi mila.")
                    }
                } else {
                    MikaCommandOutcome("Ye game library mein nahi mila — pehle Add Game se add karo.")
                }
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
            id = "filter_off",
            label = "Screen filter OFF",
            description = "Screen color filter aur dimmer band karo",
            matches = { Regex("""\b(filter|screen filter|dimmer|night filter|warm filter)\b""").containsMatchIn(it) && hasOffWord(it) },
            execute = { ctx, _, _, activeGamePkg ->
                val repo = GameSpaceRepository.get(ctx)
                repo.setGameFilter(activeGamePkg, com.mika.gamespace.data.ScreenFilterPreset.OFF, 0.20f, 0f)
                MikaCommandOutcome("Screen filter aur dimmer band kar diya!", mood = "relaxed")
            }
        ),
        MikaCommandSpec(
            id = "filter_warm",
            label = "Warm / Eye-care filter",
            description = "Warm blue-light filter ON karo",
            matches = { Regex("""\b(warm filter|eye\s*care|blue\s*light|filter warm)\b""").containsMatchIn(it) && !hasOffWord(it) },
            execute = { ctx, _, _, activeGamePkg ->
                val repo = GameSpaceRepository.get(ctx)
                val cur = repo.effectiveFilterFor(activeGamePkg)
                repo.setGameFilter(activeGamePkg, com.mika.gamespace.data.ScreenFilterPreset.WARM, cur.strength.coerceAtLeast(0.22f), cur.dim)
                MikaCommandOutcome("Warm eye-care filter ON kar diya!", mood = "happy")
            }
        ),
        MikaCommandSpec(
            id = "filter_cool",
            label = "Cool filter",
            description = "Cool crisp tint filter ON karo",
            matches = { Regex("""\b(cool filter|filter cool)\b""").containsMatchIn(it) && !hasOffWord(it) },
            execute = { ctx, _, _, activeGamePkg ->
                val repo = GameSpaceRepository.get(ctx)
                val cur = repo.effectiveFilterFor(activeGamePkg)
                repo.setGameFilter(activeGamePkg, com.mika.gamespace.data.ScreenFilterPreset.COOL, cur.strength.coerceAtLeast(0.20f), cur.dim)
                MikaCommandOutcome("Cool screen filter ON kar diya!", mood = "happy")
            }
        ),
        MikaCommandSpec(
            id = "filter_vivid",
            label = "Vivid tint filter",
            description = "Subtle cyan-emerald overlay tint ON karo",
            matches = { Regex("""\b(vivid filter|vivid tint|filter vivid)\b""").containsMatchIn(it) && !hasOffWord(it) },
            execute = { ctx, _, _, activeGamePkg ->
                val repo = GameSpaceRepository.get(ctx)
                val cur = repo.effectiveFilterFor(activeGamePkg)
                repo.setGameFilter(activeGamePkg, com.mika.gamespace.data.ScreenFilterPreset.VIVID, cur.strength.coerceAtLeast(0.18f), cur.dim)
                MikaCommandOutcome("Vivid tint overlay ON kar diya! (Game files edit nahi hoti.)", mood = "happy")
            }
        ),
        MikaCommandSpec(
            id = "filter_night",
            label = "Amber night filter",
            description = "Amber night screen filter ON karo",
            matches = { Regex("""\b(night filter|amber filter|amber night|filter night)\b""").containsMatchIn(it) && !hasOffWord(it) },
            execute = { ctx, _, _, activeGamePkg ->
                val repo = GameSpaceRepository.get(ctx)
                val cur = repo.effectiveFilterFor(activeGamePkg)
                repo.setGameFilter(activeGamePkg, com.mika.gamespace.data.ScreenFilterPreset.NIGHT, cur.strength.coerceAtLeast(0.26f), cur.dim)
                MikaCommandOutcome("Amber night filter ON kar diya!", mood = "relaxed")
            }
        ),
        MikaCommandSpec(
            id = "filter_esports",
            label = "Crimson esports filter",
            description = "Crimson tint filter ON karo",
            matches = { Regex("""\b(crimson filter|esports filter|filter crimson)\b""").containsMatchIn(it) && !hasOffWord(it) },
            execute = { ctx, _, _, activeGamePkg ->
                val repo = GameSpaceRepository.get(ctx)
                val cur = repo.effectiveFilterFor(activeGamePkg)
                repo.setGameFilter(activeGamePkg, com.mika.gamespace.data.ScreenFilterPreset.ESPORTS, cur.strength.coerceAtLeast(0.18f), cur.dim)
                MikaCommandOutcome("Crimson esports tint ON kar diya!", mood = "happy")
            }
        ),
        MikaCommandSpec(
            id = "filter_dim",
            label = "Set screen dimmer",
            description = "Screen dimmer 0-40% set karo (e.g. 'dimmer 20')",
            matches = { Regex("""\b(dim|dimmer)\b.*\d+""").containsMatchIn(it) },
            execute = { ctx, rawText, _, activeGamePkg ->
                val pct = Regex("""(\d+)""").find(rawText)?.value?.toIntOrNull()?.coerceIn(0, 40) ?: 15
                val repo = GameSpaceRepository.get(ctx)
                val cur = repo.effectiveFilterFor(activeGamePkg)
                repo.setGameFilter(activeGamePkg, cur.preset, cur.strength, pct / 100f)
                MikaCommandOutcome("Screen dimmer $pct% set kar diya (max 40% safe limit).", mood = "happy")
            }
        ),
        MikaCommandSpec(
            id = "filter_status",
            label = "Screen filter status",
            description = "Active screen filter aur dimmer reading batao",
            matches = { Regex("""\b(filter status|kaunsi filter|filter kya hai)\b""").containsMatchIn(it) },
            execute = { ctx, _, _, activeGamePkg ->
                val cur = GameSpaceRepository.get(ctx).effectiveFilterFor(activeGamePkg)
                val sPct = (cur.strength * 100f).toInt()
                val dPct = (cur.dim * 100f).toInt()
                MikaCommandOutcome("Screen filter: ${cur.preset.label} ($sPct%), dimmer: $dPct%.")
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
