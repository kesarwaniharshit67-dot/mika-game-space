package com.mika.gamespace.ultron

import android.content.Context
import com.mika.gamespace.data.GameSpaceRepository
import com.mika.gamespace.mika.MikaCommandRegistry
import com.mika.gamespace.mika.MikaMemoryStore
import com.mika.gamespace.mika.MikaSessionTracker
import com.mika.gamespace.stats.DeviceStatsMonitor
import kotlinx.coroutines.runBlocking
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.random.Random

/**
 * Wraps the existing unified [MikaCommandRegistry] (DND, Championship, modes, timers,
 * mistouch, stats pill, capture, cleanup, memory notes/facts, fun avatar moves) as a
 * [MikaBrain.Module]. Never calls TTS or Gemini directly — returns plain text for MikaBrain.
 */
class GameSpaceCommandsModule(private val appContext: Context) : MikaBrain.Module {

    @Volatile
    var lastAvatarMove: String? = null
        private set

    @Volatile
    var lastAvatarMood: String? = null
        private set

    private val jokes = listOf(
        "Teacher: homework kahan hai? Student: cloud par hai sir. Teacher: to baarish ka wait karun?",
        "Phone ne charger se kaha: tumhare bina meri zindagi low hai.",
        "Gamer se pucha neend kab aati hai? Bola: jab match ke beech ping 999 ho jaye."
    )

    override fun name(): String = "GameSpaceCmds"

    override fun handle(input: String?, nowMs: Long): String? {
        val text = input?.trim().orEmpty()
        if (text.isEmpty()) return null
        val t = text.lowercase(Locale.ROOT)
        val mem = MikaMemoryStore.get(appContext)
        val repo = GameSpaceRepository.get(appContext)
        val stats = DeviceStatsMonitor.get(appContext).stats.value
        val activeGamePkg = repo.activeGamePackage.value

        // Pending risky-action confirmation ("haan / nahi")
        if (MikaCommandRegistry.pendingConfirmation.value != null) {
            if (Regex("""^(haan|han|ha|yes|ok|okay|pakka|kar do|karo|confirm)$""").matches(t)) {
                val out = runBlocking { MikaCommandRegistry.confirmPending(appContext) }
                if (out != null) {
                    lastAvatarMove = out.avatarCommand
                    lastAvatarMood = out.mood
                    return out.reply
                }
            }
            if (Regex("""^(na|nahi|nahin|no|cancel|rehne do|mat karo)$""").matches(t)) {
                val out = MikaCommandRegistry.cancelPending()
                lastAvatarMood = out.mood
                return out.reply
            }
        }

        // Local memory facts ("mera X Y hai" / "mera X kya hai")
        Regex("""^(?:mera|meri)\s+(?!.*\b(?:kya|kaun|naam)\b)(.+?)\s+(\S+)\s+(?:hai|h)$""").find(t)?.let { m ->
            val key = m.groupValues[1].trim()
            val value = m.groupValues[2].trim()
            mem.addFact(key, value)
            MikaRuntime.getBrain(appContext).elite.remember(key, value)
            lastAvatarMood = "happy"
            return "Achha, aapka $key $value hai. Yaad rahega!"
        }
        Regex("""^(?:mera|meri)\s+(.+?)\s+kya\s+(?:hai|h)""").find(t)?.let { m ->
            val key = m.groupValues[1].trim()
            val v = mem.state.value.facts[key] ?: MikaRuntime.getBrain(appContext).elite.recall(key)
            return if (v != null) "Aapka $key $v hai." else "Aapne abhi $key nahi bataya."
        }

        // Unified Game Space commands (skip keys handled directly by MikaBrain/Apex/Elite)
        val matched = MikaCommandRegistry.findMatch(t)
        if (matched != null && matched.id !in BRAIN_OWNED_IDS) {
            val out = runBlocking {
                MikaCommandRegistry.requestOrRun(appContext, matched, text, stats, activeGamePkg)
            }
            lastAvatarMove = out.avatarCommand
            lastAvatarMood = out.mood
            return out.reply
        }

        // Short offline moves & fun commands
        val moveMap = listOf(
            listOf("outfit", "kapde", "dress") to ("outfit" to "Outfit badal rahi hoon!"),
            listOf("style", "rang", "colour", "color") to ("style" to "Naya colour look check karo!"),
            listOf("dance", "nacho", "naach") to ("dance" to "Chalo nachhte hain!"),
            listOf("wave", "hello", "namaste") to ("wave" to "Hello ${mem.state.value.userName}!"),
            listOf("jump", "kood", "uchhlo") to ("jump" to "Ye lo jump!"),
            listOf("bow", "salaam", "jhuko") to ("bow" to "Namaste!"),
            listOf("stretch", "angdai") to ("stretch" to "Thoda stretch kar leti hoon."),
            listOf("spin", "ghumo") to ("spin" to "Gol ghum gayi!"),
            listOf("sit", "baith") to ("sit" to "Lo baith gayi."),
            listOf("stand", "khadi", "utho") to ("stand" to "Khadi ho gayi!"),
            listOf("sleep", "so jao") to ("sleep" to "Good night… Zzz")
        )
        for ((words, pair) in moveMap) {
            if (words.any { t.contains(it) } && t.split(" ").size <= 4) {
                lastAvatarMove = pair.first
                return pair.second
            }
        }
        if (Regex("""joke|chutkula|hasa""").containsMatchIn(t)) {
            lastAvatarMove = "cheer"
            lastAvatarMood = "happy"
            return jokes.random()
        }
        if (Regex("""\b(time|samay|baje)\b""").containsMatchIn(t)) {
            val time = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date())
            return "Abhi $time ho rahe hain."
        }
        if (Regex("""\b(date|tareekh|aaj kya din)\b""").containsMatchIn(t)) {
            val date = SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(Date())
            return "Aaj $date hai."
        }
        if (Regex("""toss|sikka""").containsMatchIn(t)) {
            return if (Random.nextBoolean()) "Heads!" else "Tails!"
        }
        if (Regex("""dice|pasa""").containsMatchIn(t)) {
            return "Aaya ${Random.nextInt(1, 7)}!"
        }
        if (Regex("""kaise ho|kaisi ho|how are you""").containsMatchIn(t)) {
            lastAvatarMood = "happy"
            return "Main bilkul mast hoon! Gaming kaisi chal rahi hai?"
        }
        if (Regex("""help|madad|kya kar sakti""").containsMatchIn(t)) {
            return "DND, Championship, Call silencer, Brightness %, 60/90Hz, Wi-Fi/Data panel, Net Guard, Theme/Language, Stats pill, Timers, Screenshot, Recording, Cleanup, Mika size/lock, Game launch, Math, Temp/Battery/Ping, aur Developer info ready hain!"
        }
        return null
    }

    override fun tick(frame: UltronEngine.ControlFrame?, nowMs: Long): String? = null

    fun consumePendingMove(): Pair<String?, String?> {
        val m = lastAvatarMove to lastAvatarMood
        lastAvatarMove = null
        lastAvatarMood = null
        return m
    }

    companion object {
        // Commands owned natively by MikaBrain / ApexUltron / EliteUltron
        private val BRAIN_OWNED_IDS = setOf(
            "session_time",
            "status_temp",
            "status_battery",
            "status_ping",
            "auto_optimize"
        )
    }
}

/**
 * Wraps [MikaSessionTracker] manual break reminder checks as a [MikaBrain.Module].
 * Never calls TTS or Notification directly — emits the reminder line back to MikaBrain.
 */
class SessionTrackerModule(private val appContext: Context) : MikaBrain.Module {
    override fun name(): String = "SessionBreak"

    override fun handle(input: String?, nowMs: Long): String? {
        val t = input?.lowercase(Locale.ROOT)?.trim().orEmpty()
        if (t.isEmpty()) return null
        if (Regex("""(break|paani).*(band|cancel|stop|mat)""").containsMatchIn(t)) {
            return MikaSessionTracker.cancelBreakReminder()
        }
        return null
    }

    override fun tick(frame: UltronEngine.ControlFrame?, nowMs: Long): String? {
        return MikaSessionTracker.pollDueBreakMessage()
    }
}

/**
 * Read-only hardware helper module exposing RAM/Hz/thermal status text when queried directly.
 */
class DeviceTelemetryModule(private val appContext: Context) : MikaBrain.Module {
    override fun name(): String = "Telemetry"

    override fun handle(input: String?, nowMs: Long): String? {
        val t = input?.lowercase(Locale.ROOT)?.trim().orEmpty()
        if (t.isEmpty()) return null
        val stats = DeviceStatsMonitor.get(appContext).stats.value
        if (Regex("""\b(ram|free memory)\b""").containsMatchIn(t)) {
            val free = stats.freeRamMb ?: return "RAM reading abhi unavailable hai (--)."
            val total = stats.totalRamMb
            return if (total != null) {
                "Free RAM abhi $free MB hai (total ${String.format(Locale.US, "%.1f", total / 1024f)} GB)."
            } else {
                "Free RAM abhi $free MB hai."
            }
        }
        if (Regex("""\b(hz|refresh rate)\b""").containsMatchIn(t)) {
            return "Screen refresh rate abhi ${stats.screenHz?.let { "$it Hz" } ?: "-- Hz"} hai."
        }
        return null
    }

    override fun tick(frame: UltronEngine.ControlFrame?, nowMs: Long): String? = null
}

/**
 * Connects [com.mika.gamespace.data.MikaAutoOptimizer] directly into MikaBrain & EliteUltron:
 * - Handles SoC/device check & auto-optimize commands inside MikaBrain.
 * - Watches runtime fallback events and announces each new fallback ONCE via MikaBrain.
 * - Stores detected SoC/RAM/tier and active fallback notes inside EliteUltron memory.
 */
class AutoOptimizerModule(private val appContext: Context) : MikaBrain.Module {
    private val announcedFallbacks = mutableSetOf<String>()

    override fun name(): String = "AutoOptimizer"

    override fun handle(input: String?, nowMs: Long): String? {
        val t = input?.lowercase(Locale.ROOT)?.trim().orEmpty()
        if (t.isEmpty()) return null
        if (Regex("""(auto[\s-]?optimize|phone optimize|optimize karo|app optimize|device check)""").containsMatchIn(t)) {
            val report = com.mika.gamespace.data.MikaAutoOptimizer.applyAutoOptimize(appContext)
            syncDeviceMemory(report)
            return "Optimize kar diya! ${report.lastSummary}"
        }
        if (Regex("""\b(soc|chipset|processor|fallback)\b""").containsMatchIn(t)) {
            val report = com.mika.gamespace.data.MikaAutoOptimizer.buildReport(appContext)
            syncDeviceMemory(report)
            val fb = if (report.runtimeFallbacks.isEmpty()) {
                "Koi runtime fallback active nahi hai."
            } else {
                "Active fallbacks: ${report.runtimeFallbacks.entries.joinToString { "${it.key}: ${it.value}" }}"
            }
            return "${report.device.socLabel} (${report.profile.tier.label}, ${report.device.ramLabel}). $fb"
        }
        return null
    }

    override fun tick(frame: UltronEngine.ControlFrame?, nowMs: Long): String? {
        val current = com.mika.gamespace.data.MikaAutoOptimizer.runtimeFallbacks.value
        for ((key, reason) in current) {
            if (announcedFallbacks.add(key)) {
                MikaRuntime.getBrain(appContext).elite.remember("fallback_$key", reason)
                return when (key) {
                    "video_encoder" -> "Recording encoder adjust kar diya: safe fallback active."
                    "ocr" -> "OCR memory-safe fallback mode par shift ho gaya."
                    "webview_3d" -> "3D WebView unavailable hai — voice aur text mode active hai."
                    "tts" -> "Phone TTS missing hai — cloud voice ya subtitles use karungi."
                    "speech_mic" -> "Mic speech service missing hai — text box se baat karo."
                    else -> null
                }
            }
        }
        return null
    }

    private fun syncDeviceMemory(report: com.mika.gamespace.data.AutoOptimizeReport) {
        val elite = MikaRuntime.getBrain(appContext).elite
        elite.remember("device_soc", report.device.socLabel)
        elite.remember("device_tier", report.profile.tier.label)
        elite.remember("device_ram", report.device.ramLabel)
    }
}

