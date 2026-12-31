package com.mika.gamespace.mika

import android.content.Context

/**
 * Compatibility wrapper delegating to the singleton [MikaVoiceEngine] so no callers hold
 * duplicate TextToSpeech instances or drop speech while TTS is warming up.
 */
class MikaTts(context: Context) {
    private val engine = MikaVoiceEngine.get(context)

    fun speak(text: String, pitch: Float? = null, rate: Float? = null, forceSpeak: Boolean = false) {
        engine.speak(text = text, pitchOverride = pitch, rateOverride = rate, forceSpeak = forceSpeak)
    }

    fun stop() {
        engine.stop()
    }

    fun shutdown() {
        // Singleton engine stays warm across screen/bubble transitions; stop current utterance only.
        engine.stop()
    }
}
