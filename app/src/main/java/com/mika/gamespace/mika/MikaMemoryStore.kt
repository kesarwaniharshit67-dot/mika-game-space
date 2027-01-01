package com.mika.gamespace.mika

import android.content.Context
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

enum class MikaAiProvider(val label: String, val defaultModel: String, val defaultBaseUrl: String) {
    OFFLINE("Offline (no key)", "", ""),
    OPENAI("OpenAI-compatible", "gpt-4o-mini", "https://api.openai.com/v1"),
    GEMINI("Gemini", "gemini-3.5-flash-lite", ""),
    ANTHROPIC("Anthropic (Claude)", "claude-3-5-sonnet-20241022", "")
}

enum class MikaVoiceProvider(
    val label: String,
    val defaultVoiceId: String,
    val defaultModel: String
) {
    DEVICE("Phone voice (offline)", "", ""),
    GEMINI("Gemini TTS", "Leda", "gemini-3.8-flash-lite-tts"),
    ELEVENLABS("ElevenLabs", "", "eleven_multilingual_v2")
}

internal fun isRetiredGeminiModel(raw: String): Boolean {
    val m = raw.trim().removePrefix("models/").lowercase()
    return m.startsWith("gemini-2.0-") || m.startsWith("gemini-1.5-") || m == "gemini-1.0-pro"
}

enum class MikaVoiceStyle(val label: String, val promptStyle: String) {
    CUTE("Cute", "cute, sweet, cheerful young adult anime companion"),
    ENERGETIC("Energetic", "excited, high energy, playful gaming buddy"),
    CALM("Calm", "soft, calm and warm")
}

@Immutable
data class MikaOutfit(val name: String, val file: String) {
    companion object {
        val ALL = listOf(
            MikaOutfit("Casual", "model.glb"),
            MikaOutfit("White dress", "whitedress.glb")
        )
    }
}

@Immutable
data class MikaState(
    val mikaName: String = "Mika",
    val userName: String = "Dost",
    val provider: MikaAiProvider = MikaAiProvider.OFFLINE,
    val modelName: String = "",
    val baseUrl: String = "",
    val voiceEnabled: Boolean = true,
    val voiceProvider: MikaVoiceProvider = MikaVoiceProvider.DEVICE,
    val voiceId: String = "Leda",
    val voiceModel: String = "",
    val voiceStyle: MikaVoiceStyle = MikaVoiceStyle.CUTE,
    val voiceSpeed: Float = 1.0f,
    val voicePitch: Float = 1.35f,
    val hasGeminiVoiceKey: Boolean = false,
    val hasElevenVoiceKey: Boolean = false,
    val bubbleEnabled: Boolean = false,
    val floating3dEnabled: Boolean = false,
    val floating3dSize: Int = 1,
    val commentaryEnabled: Boolean = false,
    val outfitIndex: Int = 0,
    val hasApiKey: Boolean = false,
    val facts: Map<String, String> = emptyMap(),
    val notes: List<String> = emptyList(),
    val lastReply: String = "Namaste! Main Mika hoon. Mic dabakar bolo ya neeche type karo.",
    // v2.1 / v3.0 MikaBrain persisted settings
    val personalityName: String = "CHEERFUL",
    val chattinessName: String = "NORMAL",
    val preferCloudVoice: Boolean = false,
    val studioFps: Int = 60,
    val mutedEventsCsv: String = "",
    val eliteMemory: Map<String, String> = emptyMap(),
    val bannerWords: Map<String, String> = emptyMap()
)

/**
 * Persists Mika's rename, outfits, AI provider config, voice settings (NO API keys — those live
 * strictly in MikaKeystore), MikaBrain state, and local memory facts/notes on-device.
 */
class MikaMemoryStore private constructor(private val appContext: Context) {

    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(load())
    val state: StateFlow<MikaState> = _state.asStateFlow()

    fun setMikaName(name: String) = update {
        it.copy(mikaName = name.trim().ifEmpty { "Mika" }.take(24))
    }

    fun setUserName(name: String) = update {
        it.copy(userName = name.trim().ifEmpty { "Dost" }.take(24))
    }

    fun setAiConfig(provider: MikaAiProvider, model: String, baseUrl: String) = update {
        it.copy(
            provider = provider,
            modelName = model.trim(),
            baseUrl = baseUrl.trim(),
            hasApiKey = MikaKeystore.hasApiKey(appContext)
        )
    }

    fun setVoiceConfig(
        provider: MikaVoiceProvider,
        voiceId: String,
        model: String,
        style: MikaVoiceStyle,
        speed: Float,
        pitch: Float
    ) = update {
        it.copy(
            voiceProvider = provider,
            voiceId = voiceId.trim(),
            voiceModel = model.trim(),
            voiceStyle = style,
            voiceSpeed = speed.coerceIn(0.7f, 1.4f),
            voicePitch = pitch.coerceIn(0.8f, 1.8f),
            hasGeminiVoiceKey = MikaKeystore.hasVoiceKey(appContext, MikaVoiceProvider.GEMINI),
            hasElevenVoiceKey = MikaKeystore.hasVoiceKey(appContext, MikaVoiceProvider.ELEVENLABS)
        )
    }

    fun refreshKeyStatus() = update {
        it.copy(
            hasApiKey = MikaKeystore.hasApiKey(appContext),
            hasGeminiVoiceKey = MikaKeystore.hasVoiceKey(appContext, MikaVoiceProvider.GEMINI),
            hasElevenVoiceKey = MikaKeystore.hasVoiceKey(appContext, MikaVoiceProvider.ELEVENLABS)
        )
    }

    fun setVoiceEnabled(enabled: Boolean) = update { it.copy(voiceEnabled = enabled) }
    fun setBubbleEnabled(enabled: Boolean) = update { it.copy(bubbleEnabled = enabled) }
    fun setFloating3dEnabled(enabled: Boolean) = update { it.copy(floating3dEnabled = enabled) }
    fun setFloating3dSize(sizeIdx: Int) = update { it.copy(floating3dSize = sizeIdx.coerceIn(0, 2)) }
    fun setCommentaryEnabled(enabled: Boolean) = update { it.copy(commentaryEnabled = enabled) }
    fun setOutfitIndex(index: Int) = update {
        it.copy(outfitIndex = index.mod(MikaOutfit.ALL.size))
    }
    fun setLastReply(reply: String) = update(persist = false) { it.copy(lastReply = reply) }
    fun setPersonalityName(name: String) = update { it.copy(personalityName = name) }
    fun setChattinessName(name: String) = update { it.copy(chattinessName = name) }
    fun setPreferCloudVoice(prefer: Boolean) = update { it.copy(preferCloudVoice = prefer) }
    fun setStudioFps(fps: Int) = update {
        val norm = when {
            fps >= 142 -> 144
            fps >= 118 -> 120
            fps >= 88 -> 90
            fps <= 30 -> 30
            else -> 60
        }
        it.copy(studioFps = norm)
    }
    fun setMutedEventsCsv(csv: String) = update { it.copy(mutedEventsCsv = csv) }
    fun setEliteMemory(map: Map<String, String>) = update { it.copy(eliteMemory = map.toMap()) }
    fun setBannerWordsForEvent(eventName: String, wordsCsv: String) = update { cur ->
        val next = cur.bannerWords.toMutableMap()
        next[eventName] = wordsCsv.trim()
        cur.copy(bannerWords = next)
    }

    fun addFact(key: String, value: String) = update { current ->
        val next = current.facts.toMutableMap()
        next[key.trim()] = value.trim()
        current.copy(facts = next)
    }

    fun addNote(note: String) = update { current ->
        val clean = note.trim()
        if (clean.isEmpty()) return@update current
        val next = (current.notes + clean).takeLast(50)
        current.copy(notes = next)
    }

    fun clearMemory() = update {
        it.copy(
            facts = emptyMap(),
            notes = emptyList(),
            eliteMemory = emptyMap(),
            lastReply = "Saari memory saaf kar di!"
        )
    }

    @Synchronized
    private fun update(persist: Boolean = true, transform: (MikaState) -> MikaState) {
        val next = transform(_state.value)
        if (next == _state.value) return
        _state.value = next
        if (persist) save(next)
    }

    private fun save(s: MikaState) {
        val factsObj = JSONObject().apply { s.facts.forEach { (k, v) -> put(k, v) } }
        val notesArr = JSONArray().apply { s.notes.forEach { put(it) } }
        val eliteObj = JSONObject().apply { s.eliteMemory.forEach { (k, v) -> put(k, v) } }
        val bannerObj = JSONObject().apply { s.bannerWords.forEach { (k, v) -> put(k, v) } }
        prefs.edit()
            .putString(KEY_MIKA_NAME, s.mikaName)
            .putString(KEY_USER_NAME, s.userName)
            .putString(KEY_PROVIDER, s.provider.name)
            .putString(KEY_MODEL, s.modelName)
            .putString(KEY_BASE_URL, s.baseUrl)
            .putBoolean(KEY_VOICE, s.voiceEnabled)
            .putString(KEY_VOICE_PROVIDER, s.voiceProvider.name)
            .putString(KEY_VOICE_ID, s.voiceId)
            .putString(KEY_VOICE_MODEL, s.voiceModel)
            .putString(KEY_VOICE_STYLE, s.voiceStyle.name)
            .putFloat(KEY_VOICE_SPEED, s.voiceSpeed)
            .putFloat(KEY_VOICE_PITCH, s.voicePitch)
            .putBoolean(KEY_BUBBLE, s.bubbleEnabled)
            .putBoolean(KEY_FLOATING_3D, s.floating3dEnabled)
            .putInt(KEY_FLOATING_3D_SIZE, s.floating3dSize)
            .putBoolean(KEY_COMMENTARY, s.commentaryEnabled)
            .putInt(KEY_OUTFIT, s.outfitIndex)
            .putString(KEY_FACTS, factsObj.toString())
            .putString(KEY_NOTES, notesArr.toString())
            .putString(KEY_PERSONALITY, s.personalityName)
            .putString(KEY_CHATTINESS, s.chattinessName)
            .putBoolean(KEY_PREFER_CLOUD, s.preferCloudVoice)
            .putInt(KEY_STUDIO_FPS, s.studioFps)
            .putString(KEY_MUTED_EVENTS, s.mutedEventsCsv)
            .putString(KEY_ELITE_MEMORY, eliteObj.toString())
            .putString(KEY_BANNER_WORDS, bannerObj.toString())
            .apply()
    }

    private fun load(): MikaState {
        val providerName = prefs.getString(KEY_PROVIDER, null)
        val provider = MikaAiProvider.entries.firstOrNull { it.name == providerName }
            ?: MikaAiProvider.OFFLINE
        val vProvName = prefs.getString(KEY_VOICE_PROVIDER, null)
        val vProv = MikaVoiceProvider.entries.firstOrNull { it.name == vProvName }
            ?: MikaVoiceProvider.DEVICE
        val vStyleName = prefs.getString(KEY_VOICE_STYLE, null)
        val vStyle = MikaVoiceStyle.entries.firstOrNull { it.name == vStyleName }
            ?: MikaVoiceStyle.CUTE

        val facts = runCatching {
            val raw = prefs.getString(KEY_FACTS, null) ?: return@runCatching emptyMap()
            val obj = JSONObject(raw)
            buildMap {
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    put(k, obj.optString(k))
                }
            }
        }.getOrDefault(emptyMap())

        val notes = runCatching {
            val raw = prefs.getString(KEY_NOTES, null) ?: return@runCatching emptyList()
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    arr.optString(i).takeIf { it.isNotBlank() }?.let { add(it) }
                }
            }
        }.getOrDefault(emptyList())

        val eliteMem = runCatching {
            val raw = prefs.getString(KEY_ELITE_MEMORY, null) ?: return@runCatching emptyMap()
            val obj = JSONObject(raw)
            buildMap {
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    put(k, obj.optString(k))
                }
            }
        }.getOrDefault(emptyMap())

        val bannerWords = runCatching {
            val raw = prefs.getString(KEY_BANNER_WORDS, null) ?: return@runCatching emptyMap()
            val obj = JSONObject(raw)
            buildMap {
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    put(k, obj.optString(k))
                }
            }
        }.getOrDefault(emptyMap())

        val rawModel = prefs.getString(KEY_MODEL, "") ?: ""
        val migratedModel = if (provider == MikaAiProvider.GEMINI && isRetiredGeminiModel(rawModel)) {
            prefs.edit().putString(KEY_MODEL, MikaAiProvider.GEMINI.defaultModel).apply()
            MikaAiProvider.GEMINI.defaultModel
        } else {
            rawModel
        }
        val rawVoiceId = prefs.getString(KEY_VOICE_ID, "Leda") ?: "Leda"
        val voiceId = if (vProv == MikaVoiceProvider.GEMINI && rawVoiceId.isBlank()) "Leda" else rawVoiceId

        val name = prefs.getString(KEY_MIKA_NAME, "Mika") ?: "Mika"
        return MikaState(
            mikaName = name,
            userName = prefs.getString(KEY_USER_NAME, "Dost") ?: "Dost",
            provider = provider,
            modelName = migratedModel,
            baseUrl = prefs.getString(KEY_BASE_URL, "") ?: "",
            voiceEnabled = prefs.getBoolean(KEY_VOICE, true),
            voiceProvider = vProv,
            voiceId = voiceId,
            voiceModel = prefs.getString(KEY_VOICE_MODEL, "") ?: "",
            voiceStyle = vStyle,
            voiceSpeed = prefs.getFloat(KEY_VOICE_SPEED, 1.0f).coerceIn(0.7f, 1.4f),
            voicePitch = prefs.getFloat(KEY_VOICE_PITCH, 1.35f).coerceIn(0.8f, 1.8f),
            hasGeminiVoiceKey = MikaKeystore.hasVoiceKey(appContext, MikaVoiceProvider.GEMINI),
            hasElevenVoiceKey = MikaKeystore.hasVoiceKey(appContext, MikaVoiceProvider.ELEVENLABS),
            bubbleEnabled = prefs.getBoolean(KEY_BUBBLE, false),
            floating3dEnabled = prefs.getBoolean(KEY_FLOATING_3D, false),
            floating3dSize = prefs.getInt(KEY_FLOATING_3D_SIZE, 1).coerceIn(0, 2),
            commentaryEnabled = prefs.getBoolean(KEY_COMMENTARY, false),
            outfitIndex = prefs.getInt(KEY_OUTFIT, 0).coerceIn(0, MikaOutfit.ALL.lastIndex),
            hasApiKey = MikaKeystore.hasApiKey(appContext),
            facts = facts,
            notes = notes,
            lastReply = "Namaste! Main $name hoon. Mic dabakar bolo ya neeche type karo.",
            personalityName = prefs.getString(KEY_PERSONALITY, "CHEERFUL") ?: "CHEERFUL",
            chattinessName = prefs.getString(KEY_CHATTINESS, "NORMAL") ?: "NORMAL",
            preferCloudVoice = prefs.getBoolean(KEY_PREFER_CLOUD, false),
            studioFps = when (val saved = prefs.getInt(KEY_STUDIO_FPS, 60)) {
                in 142..Int.MAX_VALUE -> 144
                in 118..141 -> 120
                in 88..117 -> 90
                in Int.MIN_VALUE..30 -> 30
                else -> 60
            },
            mutedEventsCsv = prefs.getString(KEY_MUTED_EVENTS, "") ?: "",
            eliteMemory = eliteMem,
            bannerWords = bannerWords
        )
    }

    companion object {
        private const val PREFS_NAME = "mika_assistant_prefs"
        private const val KEY_MIKA_NAME = "mika_name"
        private const val KEY_USER_NAME = "user_name"
        private const val KEY_PROVIDER = "ai_provider"
        private const val KEY_MODEL = "ai_model"
        private const val KEY_BASE_URL = "ai_base_url"
        private const val KEY_VOICE = "voice_enabled"
        private const val KEY_VOICE_PROVIDER = "voice_provider"
        private const val KEY_VOICE_ID = "voice_id"
        private const val KEY_VOICE_MODEL = "voice_model"
        private const val KEY_VOICE_STYLE = "voice_style"
        private const val KEY_VOICE_SPEED = "voice_speed"
        private const val KEY_VOICE_PITCH = "voice_pitch"
        private const val KEY_BUBBLE = "bubble_enabled"
        private const val KEY_FLOATING_3D = "floating_3d_enabled"
        private const val KEY_FLOATING_3D_SIZE = "floating_3d_size"
        private const val KEY_COMMENTARY = "commentary_enabled"
        private const val KEY_OUTFIT = "outfit_index"
        private const val KEY_FACTS = "facts_json"
        private const val KEY_NOTES = "notes_json"
        private const val KEY_PERSONALITY = "brain_personality"
        private const val KEY_CHATTINESS = "brain_chattiness"
        private const val KEY_PREFER_CLOUD = "brain_prefer_cloud_voice"
        private const val KEY_STUDIO_FPS = "studio_fps"
        private const val KEY_MUTED_EVENTS = "apex_muted_events"
        private const val KEY_ELITE_MEMORY = "elite_memory_json"
        private const val KEY_BANNER_WORDS = "ocr_banner_words_json"

        @Volatile
        private var instance: MikaMemoryStore? = null

        fun get(context: Context): MikaMemoryStore =
            instance ?: synchronized(this) {
                instance ?: MikaMemoryStore(context.applicationContext).also { instance = it }
            }
    }
}
