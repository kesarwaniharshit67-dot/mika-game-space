package com.mika.gamespace.ultron

import android.content.Context
import com.mika.gamespace.mika.MikaKeystore
import com.mika.gamespace.mika.MikaMemoryStore
import com.mika.gamespace.mika.MikaVoiceEngine
import com.mika.gamespace.mika.MikaVoiceProvider

/**
 * Bridges existing Gemini TTS / ElevenLabs HTTP synthesis in [MikaVoiceEngine] into
 * [MikaVoiceManager.CloudVoiceProvider] while keeping API keys strictly in Android Keystore.
 * Zero TextToSpeech or MediaPlayer usage lives here — MikaVoiceManager is the only voice.
 */
class MikaCloudVoiceProvider(context: Context) : MikaVoiceManager.CloudVoiceProvider {

    private val appContext = context.applicationContext

    override fun isConfigured(): Boolean {
        val mem = MikaMemoryStore.get(appContext).state.value
        val provider = mem.voiceProvider
        if (provider == MikaVoiceProvider.DEVICE) return false
        return !MikaKeystore.readVoiceKey(appContext, provider).isNullOrBlank()
    }

    override suspend fun synthesize(
        text: String,
        personality: UltronEngine.Personality
    ): MikaVoiceManager.CloudSynthResult {
        val mem = MikaMemoryStore.get(appContext).state.value
        val provider = mem.voiceProvider
        if (provider == MikaVoiceProvider.DEVICE) {
            return MikaVoiceManager.CloudSynthResult.Failure(0, "Device TTS selected")
        }
        val key = MikaKeystore.readVoiceKey(appContext, provider)?.trim()?.trim('"', '\'')
        if (key.isNullOrBlank()) {
            return MikaVoiceManager.CloudSynthResult.Failure(0, "${provider.label} API key missing")
        }
        val voiceId = mem.voiceId.trim().ifBlank { provider.defaultVoiceId }
        val model = mem.voiceModel.trim().removePrefix("models/").ifBlank { provider.defaultModel }
        val stylePrompt = when (personality) {
            UltronEngine.Personality.COACH -> "focused, calm, encouraging esports coach"
            UltronEngine.Personality.FUNNY -> "playful, witty, cheerful gaming buddy"
            UltronEngine.Personality.CHEERFUL -> mem.voiceStyle.promptStyle
        }
        val ext = if (provider == MikaVoiceProvider.ELEVENLABS) "mp3" else "wav"

        return runCatching {
            val bytes = MikaVoiceEngine.synthesizeCloudBytes(
                provider = provider,
                text = text,
                voiceId = voiceId,
                model = model,
                stylePrompt = stylePrompt,
                rate = mem.voiceSpeed,
                apiKey = key
            )
            MikaVoiceManager.CloudSynthResult.Success(audioBytes = bytes, extension = ext)
        }.getOrElse { err ->
            val msg = err.message ?: err.javaClass.simpleName
            val code = HTTP_CODE_REGEX.find(msg)?.groupValues?.get(1)?.toIntOrNull() ?: -1
            MikaVoiceManager.CloudSynthResult.Failure(httpCode = code, reason = msg)
        }
    }

    private companion object {
        val HTTP_CODE_REGEX = Regex("""HTTP\s+(\d{3})""")
    }
}
