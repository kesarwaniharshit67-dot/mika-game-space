package com.mika.gamespace.mika

import android.content.Context
import com.mika.gamespace.data.DeviceStats
import com.mika.gamespace.data.GameSpaceRepository
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.random.Random

/**
 * Routes voice/text prompts through ONE unified command list ([MikaCommandRegistry])
 * with explicit "haan / nahi" confirmation for risky actions, then local memory/fun moves,
 * and finally MikaAiClient (which can also invoke registered commands by [id]).
 */
object MikaCommandRouter {

    private val jokes = listOf(
        "Teacher: homework kahan hai? Student: cloud par hai sir. Teacher: to baarish ka wait karun?",
        "Phone ne charger se kaha: tumhare bina meri zindagi low hai.",
        "Gamer se pucha neend kab aati hai? Bola: jab match ke beech ping 999 ho jaye."
    )

    suspend fun handle(
        context: Context,
        rawText: String,
        stats: DeviceStats,
        activeGamePkg: String?
    ): MikaCommandOutcome {
        val text = rawText.trim()
        val t = text.lowercase(Locale.ROOT)
        val repo = GameSpaceRepository.get(context)
        val mem = MikaMemoryStore.get(context)
        val prefs = repo.state.value

        if (t.isEmpty()) return MikaCommandOutcome("Kuch bolo ya likho, main sun rahi hoon!")

        // 0. Pending risky-action confirmation ("haan / nahi")
        if (MikaCommandRegistry.pendingConfirmation.value != null) {
            if (Regex("""^(haan|han|ha|yes|ok|okay|pakka|kar do|karo|confirm)$""").matches(t)) {
                MikaCommandRegistry.confirmPending(context)?.let { return it }
            }
            if (Regex("""^(na|nahi|nahin|no|cancel|rehne do|mat karo)$""").matches(t)) {
                return MikaCommandRegistry.cancelPending()
            }
        }

        // 1. Memory commands (save / read)
        Regex("""^(?:yaad rakh(?:na|o)?|remember)\s*(?:ki|that)?\s+(.+)""").find(t)?.let { m ->
            val note = m.groupValues[1].trim()
            mem.addNote(note)
            return MikaCommandOutcome("Theek hai, yaad rakh liya: $note", mood = "happy")
        }
        Regex("""^(?:mera|meri)\s+(?!.*\b(?:kya|kaun)\b)(.+?)\s+(\S+)\s+(?:hai|h)$""").find(t)?.let { m ->
            val key = m.groupValues[1].trim()
            val value = m.groupValues[2].trim()
            mem.addFact(key, value)
            return MikaCommandOutcome("Achha, aapka $key $value hai. Yaad rahega!", mood = "happy")
        }
        Regex("""^(?:mera|meri)\s+(.+?)\s+kya\s+(?:hai|h)""").find(t)?.let { m ->
            val key = m.groupValues[1].trim()
            val v = mem.state.value.facts[key]
            return MikaCommandOutcome(
                if (v != null) "Aapka $key $v hai." else "Aapne abhi $key nahi bataya."
            )
        }
        if (Regex("""kya yaad|what do you remember""").containsMatchIn(t)) {
            val s = mem.state.value
            val items = s.facts.entries.map { "${it.key}: ${it.value}" } + s.notes
            return MikaCommandOutcome(
                if (items.isNotEmpty()) items.joinToString(", ")
                else "Abhi kuch yaad nahi karaya aapne."
            )
        }

        // 2. Single Unified Command Registry (all Game Space features, telemetry, reactions, timers)
        MikaCommandRegistry.findMatch(t)?.let { spec ->
            return MikaCommandRegistry.requestOrRun(context, spec, text, stats, activeGamePkg)
        }

        // 3. Avatar moves & offline fun
        val moveMap = listOf(
            listOf("outfit", "kapde", "dress") to ("outfit" to "Outfit badal rahi hoon!"),
            listOf("style", "rang", "colour", "color") to ("style" to "Naya colour look check karo!"),
            listOf("dance", "nacho", "naach") to ("dance" to "Chalo nachhte hain!"),
            listOf("wave", "hello", "namaste", "hi") to ("wave" to "Hello ${mem.state.value.userName}!"),
            listOf("jump", "kood", "uchhlo") to ("jump" to "Ye lo jump!"),
            listOf("bow", "salaam", "jhuko") to ("bow" to "Namaste!"),
            listOf("stretch", "angdai") to ("stretch" to "Thoda stretch kar leti hoon."),
            listOf("walk", "chalo", "ghoomo") to ("walk" to "Thoda walk!"),
            listOf("spin", "ghumo") to ("spin" to "Gol ghum gayi!"),
            listOf("sit", "baith") to ("sit" to "Lo baith gayi."),
            listOf("stand", "khadi", "utho") to ("stand" to "Khadi ho gayi!"),
            listOf("back", "peeche", "piche") to ("back" to "Peeche mud gayi."),
            listOf("front", "saamne", "samne") to ("front" to "Saamne aa gayi!"),
            listOf("sleep", "so jao") to ("sleep" to "Good night… Zzz"),
            listOf("mood") to ("mood" to "Mera mood dekh lo!")
        )
        for ((words, pair) in moveMap) {
            if (words.any { t.contains(it) } && t.split(" ").size <= 4) {
                return MikaCommandOutcome(pair.second, avatarCommand = pair.first)
            }
        }
        if (Regex("""joke|chutkula|hasa""").containsMatchIn(t)) {
            return MikaCommandOutcome(jokes.random(), avatarCommand = "joke", mood = "happy")
        }
        if (Regex("""\b(time|samay|baje)\b""").containsMatchIn(t)) {
            val time = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date())
            return MikaCommandOutcome("Abhi $time ho rahe hain.")
        }
        if (Regex("""\b(date|tareekh|aaj kya din)\b""").containsMatchIn(t)) {
            val date = SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(Date())
            return MikaCommandOutcome("Aaj $date hai.")
        }
        if (Regex("""toss|sikka""").containsMatchIn(t)) {
            return MikaCommandOutcome(if (Random.nextBoolean()) "Heads!" else "Tails!")
        }
        if (Regex("""dice|pasa""").containsMatchIn(t)) {
            return MikaCommandOutcome("Aaya ${Random.nextInt(1, 7)}!")
        }
        if (Regex("""kaise ho|kaisi ho|how are you""").containsMatchIn(t)) {
            return MikaCommandOutcome("Main bilkul mast hoon! Gaming kaisi chal rahi hai?", mood = "happy")
        }
        if (Regex("""help|madad|kya kar sakti""").containsMatchIn(t)) {
            return MikaCommandOutcome("Main DND, Championship, timers, stats pill, recording, screenshot, mistouch, cleanup, temp/battery/RAM/ping check, aur jokes kar sakti hoon!")
        }

        // 4. Online BYO AI Provider (uses the same unified command list tags!)
        val activeMode = repo.effectiveModeFor(activeGamePkg ?: prefs.selectedGamePackage).title
        val aiResult = MikaAiClient.ask(context, text, mem.state.value, stats, activeMode)
        if (aiResult.commandId != null) {
            val cmdOut = MikaCommandRegistry.executeByIdFromAi(
                ctx = context,
                id = aiResult.commandId,
                rawText = text,
                stats = stats,
                activeGamePkg = activeGamePkg
            )
            if (cmdOut != null) {
                return cmdOut.copy(
                    reply = if (cmdOut.awaitingConfirmation) cmdOut.reply else "${aiResult.text} (${cmdOut.reply})".trim(),
                    avatarCommand = cmdOut.avatarCommand ?: aiResult.avatarAction
                )
            }
        }
        return MikaCommandOutcome(aiResult.text, avatarCommand = aiResult.avatarAction)
    }
}
