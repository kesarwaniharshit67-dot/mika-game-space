package com.mika.gamespace.ultron

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Build
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

/**
 * MikaVoiceManager — Module 1 (Zero-Failure Voice Engine for Android 8.0+).
 *
 * Implements UltronOrchestrator.VoiceAdapter with a 3-layer fallback chain:
 *   1. Offline Voice Pack (`assets/voice_pack/<clipKey>[_n].ogg`) — 0ms delay, 0 internet, UFS 2.2 direct stream.
 *   2. Cloud Voice (Gemini TTS / ElevenLabs via pluggable CloudVoiceProvider) — dynamic Hinglish lines.
 *   3. Singleton Phone TTS (Android 14 `<queries> TTS_SERVICE` + auto-retry + Google TTS engine fallback).
 *
 * IMPORTANT: Add this inside <manifest> in AndroidManifest.xml to fix Android 14 status=-1:
 *   <queries>
 *       <intent>
 *           <action android:name="android.intent.action.TTS_SERVICE" />
 *       </intent>
 *   </queries>
 */
class MikaVoiceManager(
    context: Context,
    private val scope: CoroutineScope,
    private val cloudProvider: CloudVoiceProvider? = null,
    private val onSpeakingStateChanged: ((Boolean) -> Unit)? = null
) : UltronOrchestrator.VoiceAdapter {

    companion object {
        private const val TAG = "MikaVoiceManager"
        private const val VOICE_PACK_DIR = "voice_pack"
        private const val GOOGLE_TTS_PKG = "com.google.android.tts"
        private const val MAX_TTS_RETRIES = 3
    }

    /**
     * Plug your existing Gemini TTS / ElevenLabs synthesizer here.
     * Return audio bytes (WAV/MP3/OGG) on success, or clear error reason on failure.
     */
    interface CloudVoiceProvider {
        fun isConfigured(): Boolean
        suspend fun synthesize(text: String, personality: UltronEngine.Personality): CloudSynthResult
    }

    sealed class CloudSynthResult {
        data class Success(val audioBytes: ByteArray, val extension: String = "mp3") : CloudSynthResult()
        data class Failure(val httpCode: Int, val reason: String) : CloudSynthResult()
    }

    @Immutable
    data class VoiceDiagnosticState(
        val ttsReady: Boolean = false,
        val ttsInitializing: Boolean = true,
        val ttsEnginePackage: String = "checking...",
        val activeLocaleTag: String = "unknown",
        val lastTtsError: String? = null,
        val lastCloudError: String? = null,
        val offlineClipCount: Int = 0,
        val isSpeaking: Boolean = false,
        val isMuted: Boolean = false,
        val mediaVolumeZero: Boolean = false,
        val speechRate: Float = 1.05f,
        val speechPitch: Float = 1.08f
    )

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private val _diagnostics = MutableStateFlow(VoiceDiagnosticState())
    val diagnostics: StateFlow<VoiceDiagnosticState> = _diagnostics.asStateFlow()

    // Cached list of bundled offline .ogg/.mp3 files in assets/voice_pack/
    private var offlineClips: Map<String, List<String>> = emptyMap()
    private val clipRoundRobin = HashMap<String, Int>()

    @Volatile
    private var tts: TextToSpeech? = null
    private var ttsRetryCount = 0
    private var ttsInitJob: Job? = null

    private val playerLock = Any()
    private var mediaPlayer: MediaPlayer? = null
    private var activeSpeakJob: Job? = null
    @Volatile
    private var pendingQueuedText: String? = null
    private val cacheFileToggle = java.util.concurrent.atomic.AtomicInteger(0)

    private val speakingFlag = AtomicBoolean(false)
    private val released = AtomicBoolean(false)
    @Volatile private var muted: Boolean = false
    @Volatile private var speechRate: Float = 1.05f
    @Volatile private var speechPitch: Float = 1.08f

    private val audioAttributes: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANT)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

    private val audioFocusRequest: AudioFocusRequest? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(audioAttributes)
                .setAcceptsDelayedFocusGain(false)
                .setOnAudioFocusChangeListener { /* Ducking handled by OS */ }
                .build()
        } else {
            null
        }

    init {
        scanOfflineVoicePack()
        initPhoneTts(preferredEngine = null)
    }

    // =========================================================================
    // PUBLIC SETTINGS & DIAGNOSTICS
    // =========================================================================

    fun setMuted(isMuted: Boolean) {
        if (muted == isMuted) return
        muted = isMuted
        _diagnostics.update { it.copy(isMuted = isMuted) }
        if (isMuted) stopImmediately()
    }

    fun setVoiceTuning(rate: Float, pitch: Float) {
        val nextRate = rate.coerceIn(0.6f, 1.8f)
        val nextPitch = pitch.coerceIn(0.6f, 1.6f)
        if (kotlin.math.abs(nextRate - speechRate) < 0.005f &&
            kotlin.math.abs(nextPitch - speechPitch) < 0.005f
        ) {
            return
        }
        speechRate = nextRate
        speechPitch = nextPitch
        runCatching {
            tts?.setSpeechRate(speechRate)
            tts?.setPitch(speechPitch)
        }
        _diagnostics.update { it.copy(speechRate = speechRate, speechPitch = speechPitch) }
    }

    fun refreshOfflinePack() {
        scanOfflineVoicePack()
    }

    /**
     * "Test Voice" button ke liye — engine status, locale, volume aur live sample test karta hai.
     */
    fun runVoiceSelfTest(sampleText: String = "Namaste! Main Mika hoon, meri awaaz bilkul clear aa rahi hai.") {
        refreshMediaVolumeWarning()
        if (muted) {
            setMuted(false)
        }
        stopImmediately()
        // Retry TTS init if it had failed previously
        if (!_diagnostics.value.ttsReady && !_diagnostics.value.ttsInitializing) {
            ttsRetryCount = 0
            initPhoneTts(preferredEngine = null)
        }

        val testRoute = if (cloudProvider?.isConfigured() == true) {
            UltronEngine.VoiceRoute.CLOUD_FIRST
        } else if (offlineClips.isNotEmpty()) {
            UltronEngine.VoiceRoute.OFFLINE_CLIP_FIRST
        } else {
            UltronEngine.VoiceRoute.PHONE_TTS_ONLY
        }

        activeSpeakJob = scope.launch(Dispatchers.IO) {
            val played = when (testRoute) {
                UltronEngine.VoiceRoute.CLOUD_FIRST -> {
                    playViaCloud(sampleText, UltronEngine.Personality.CHEERFUL)
                        || playOfflineClip("match_start", UltronEngine.Personality.CHEERFUL)
                        || speakViaPhoneTts(sampleText)
                }
                UltronEngine.VoiceRoute.OFFLINE_CLIP_FIRST -> {
                    playOfflineClip("match_start", UltronEngine.Personality.CHEERFUL)
                        || speakViaPhoneTts(sampleText)
                }
                UltronEngine.VoiceRoute.PHONE_TTS_ONLY -> {
                    speakViaPhoneTts(sampleText)
                }
            }
            if (!played) {
                Log.w(TAG, "Voice self-test could not play audio. Diagnostics: ${_diagnostics.value}")
            }
        }
    }

    fun buildDiagnosticSummary(): String {
        val d = _diagnostics.value
        return buildString {
            append("TTS: ").append(if (d.ttsReady) "READY" else "FAILED")
            append(" | Engine: ").append(d.ttsEnginePackage)
            append(" | Locale: ").append(d.activeLocaleTag)
            append(" | Offline clips: ").append(d.offlineClipCount)
            if (d.mediaVolumeZero) append(" | WARNING: Media volume 0")
            if (!d.lastTtsError.isNullOrBlank()) append("\nTTS Error: ").append(d.lastTtsError)
            if (!d.lastCloudError.isNullOrBlank()) append("\nCloud Error: ").append(d.lastCloudError)
        }
    }

    // =========================================================================
    // ULTRON ORCHESTRATOR ADAPTER IMPLEMENTATION
    // =========================================================================

    override fun isSpeakingNow(): Boolean = speakingFlag.get()

    override fun stopImmediately() {
        activeSpeakJob?.cancel()
        activeSpeakJob = null
        pendingQueuedText = null

        synchronized(playerLock) {
            releasePlayerLocked()
        }

        runCatching { tts?.stop() }
        markSpeaking(false)
        abandonAudioFocus()
    }

    override fun speak(
        command: UltronEngine.SpeechCommand,
        personality: UltronEngine.Personality
    ) {
        if (released.get() || muted) return
        refreshMediaVolumeWarning()

        if (command.interrupt) {
            stopImmediately()
        }

        activeSpeakJob?.cancel()
        activeSpeakJob = scope.launch(Dispatchers.IO) {
            val clipKey = command.clipKey
            val text = command.spokenText

            val success = when (command.voiceRoute) {
                UltronEngine.VoiceRoute.OFFLINE_CLIP_FIRST -> {
                    playOfflineClip(clipKey, personality)
                        || (cloudProvider?.isConfigured() == true && playViaCloud(text, personality))
                        || speakViaPhoneTts(text)
                }
                UltronEngine.VoiceRoute.CLOUD_FIRST -> {
                    (cloudProvider?.isConfigured() == true && playViaCloud(text, personality))
                        || playOfflineClip(clipKey, personality)
                        || speakViaPhoneTts(text)
                }
                UltronEngine.VoiceRoute.PHONE_TTS_ONLY -> {
                    speakViaPhoneTts(text) || playOfflineClip(clipKey, personality)
                }
            }

            if (!success) {
                Log.w(TAG, "All voice layers failed for event=${command.event}")
            }
        }
    }

    fun reinitPhoneTts() {
        if (released.get() || _diagnostics.value.ttsInitializing) return
        ttsRetryCount = 0
        runCatching { initPhoneTts(null) }
    }

    fun release() {
        if (!released.compareAndSet(false, true)) return
        ttsInitJob?.cancel()
        stopImmediately()
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
    }

    // =========================================================================
    // LAYER 1: OFFLINE VOICE PACK (.ogg / .mp3 IN assets/voice_pack/)
    // =========================================================================

    private fun scanOfflineVoicePack() {
        val grouped = HashMap<String, MutableList<String>>()
        var total = 0
        runCatching {
            val files = appContext.assets.list(VOICE_PACK_DIR) ?: emptyArray()
            for (name in files) {
                val lower = name.lowercase(Locale.ROOT)
                if (!lower.endsWith(".ogg") && !lower.endsWith(".mp3") && !lower.endsWith(".wav")) {
                    continue
                }
                val stem = lower.substringBeforeLast('.')
                // Strip trailing variant index (e.g. "headshot_1" -> "headshot")
                val baseKey = stem.replace(Regex("_\\d+$"), "")
                grouped.getOrPut(baseKey) { mutableListOf() }.add("$VOICE_PACK_DIR/$name")
                total++
            }
            grouped.values.forEach { it.sort() }
        }
        offlineClips = grouped
        _diagnostics.update { it.copy(offlineClipCount = total) }
    }

    private fun pickOfflineAssetPath(clipKey: String, personality: UltronEngine.Personality): String? {
        val personalityPrefix = "${personality.name.lowercase(Locale.ROOT)}_$clipKey"
        val candidates = offlineClips[personalityPrefix] ?: offlineClips[clipKey] ?: return null
        if (candidates.isEmpty()) return null
        val key = if (offlineClips.containsKey(personalityPrefix)) personalityPrefix else clipKey
        val idx = synchronized(clipRoundRobin) {
            val cur = clipRoundRobin[key] ?: 0
            clipRoundRobin[key] = (cur + 1) % candidates.size
            cur
        }
        return candidates[idx]
    }

    private fun playOfflineClip(clipKey: String, personality: UltronEngine.Personality): Boolean {
        if (released.get() || muted) return false
        val assetPath = pickOfflineAssetPath(clipKey, personality) ?: return false
        var localMp: MediaPlayer? = null
        return runCatching {
            appContext.assets.openFd(assetPath).use { afd ->
                if (released.get() || muted) return false
                requestAudioFocus()
                synchronized(playerLock) {
                    if (released.get() || muted) {
                        abandonAudioFocus()
                        return false
                    }
                    releasePlayerLocked()
                    val mp = MediaPlayer()
                    localMp = mp
                    mp.setAudioAttributes(audioAttributes)
                    mp.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                    mp.setOnCompletionListener { finished ->
                        synchronized(playerLock) {
                            if (mediaPlayer === finished) releasePlayerLocked()
                        }
                        markSpeaking(false)
                        abandonAudioFocus()
                    }
                    mp.setOnErrorListener { failed, what, extra ->
                        Log.w(TAG, "Offline clip error asset=$assetPath what=$what extra=$extra")
                        synchronized(playerLock) {
                            if (mediaPlayer === failed) releasePlayerLocked()
                        }
                        markSpeaking(false)
                        abandonAudioFocus()
                        true
                    }
                    mp.prepare()
                    mp.start()
                    mediaPlayer = mp
                    localMp = null
                    markSpeaking(true)
                }
            }
            true
        }.onFailure { err ->
            runCatching { localMp?.release() }
            Log.w(TAG, "Failed to play offline clip $assetPath: ${err.message}")
            markSpeaking(false)
            abandonAudioFocus()
        }.getOrDefault(false)
    }

    // =========================================================================
    // LAYER 2: CLOUD VOICE (GEMINI TTS / ELEVENLABS WITH ERROR REPORTING)
    // =========================================================================

    private suspend fun playViaCloud(
        text: String,
        personality: UltronEngine.Personality
    ): Boolean {
        val provider = cloudProvider ?: return false
        val result = runCatching { provider.synthesize(text, personality) }
            .getOrElse { CloudSynthResult.Failure(-1, it.message ?: "Network error") }

        if (released.get() || muted) return true // Stop cleanly without triggering fallback speech

        return when (result) {
            is CloudSynthResult.Failure -> {
                val msg = if (result.httpCode > 0) {
                    "HTTP ${result.httpCode}: ${result.reason}"
                } else {
                    result.reason
                }
                _diagnostics.update { it.copy(lastCloudError = msg) }
                Log.w(TAG, "Cloud voice failed ($msg) — falling back")
                false
            }
            is CloudSynthResult.Success -> {
                _diagnostics.update { it.copy(lastCloudError = null) }
                playAudioBytes(result.audioBytes, result.extension)
            }
        }
    }

    private suspend fun playAudioBytes(bytes: ByteArray, ext: String): Boolean = withContext(Dispatchers.IO) {
        if (bytes.isEmpty() || released.get() || muted) return@withContext false
        var localMp: MediaPlayer? = null
        runCatching {
            val slot = cacheFileToggle.getAndIncrement() and 1
            val cacheFile = File(appContext.cacheDir, "mika_tts_live_$slot.$ext")
            FileOutputStream(cacheFile).use { it.write(bytes) }
            if (released.get() || muted || coroutineContext[Job]?.isActive == false) {
                return@withContext false
            }
            requestAudioFocus()
            synchronized(playerLock) {
                if (released.get() || muted) {
                    abandonAudioFocus()
                    return@withContext false
                }
                releasePlayerLocked()
                val mp = MediaPlayer()
                localMp = mp
                mp.setAudioAttributes(audioAttributes)
                mp.setDataSource(cacheFile.absolutePath)
                mp.setOnCompletionListener { finished ->
                    synchronized(playerLock) {
                        if (mediaPlayer === finished) releasePlayerLocked()
                    }
                    markSpeaking(false)
                    abandonAudioFocus()
                }
                mp.setOnErrorListener { failed, what, extra ->
                    _diagnostics.update { it.copy(lastCloudError = "MediaPlayer decode error ($what/$extra)") }
                    synchronized(playerLock) {
                        if (mediaPlayer === failed) releasePlayerLocked()
                    }
                    markSpeaking(false)
                    abandonAudioFocus()
                    true
                }
                mp.prepare()
                mp.start()
                mediaPlayer = mp
                localMp = null
                markSpeaking(true)
            }
            true
        }.onFailure { err ->
            runCatching { localMp?.release() }
            _diagnostics.update { it.copy(lastCloudError = "Playback error: ${err.message}") }
            markSpeaking(false)
            abandonAudioFocus()
        }.getOrDefault(false)
    }

    // =========================================================================
    // LAYER 3: ANDROID 14 SINGLETON PHONE TTS (FIXES status=-1)
    // =========================================================================

    private fun initPhoneTts(preferredEngine: String?) {
        if (released.get()) return
        ttsInitJob?.cancel()
        ttsInitJob = null
        _diagnostics.update { it.copy(ttsInitializing = true) }

        // Destroy stale instance before retrying
        val oldTts = tts
        tts = null
        runCatching {
            oldTts?.stop()
            oldTts?.shutdown()
        }

        val holder = arrayOfNulls<TextToSpeech>(1)
        val listener = TextToSpeech.OnInitListener { status ->
            if (released.get()) return@OnInitListener
            val engineRef = holder[0] ?: tts
            // Ignore stale callbacks from superseded TextToSpeech instances
            if (tts != null && engineRef !== tts) return@OnInitListener
            val enginePkg = runCatching { engineRef?.defaultEngine }.getOrNull()
                ?: preferredEngine
                ?: "system-default"

            if (status == TextToSpeech.SUCCESS && engineRef != null) {
                ttsRetryCount = 0
                val localeTag = configureBestHinglishLocale(engineRef)
                engineRef.setAudioAttributes(audioAttributes)
                engineRef.setSpeechRate(speechRate)
                engineRef.setPitch(speechPitch)
                attachTtsProgressListener(engineRef)

                _diagnostics.update {
                    it.copy(
                        ttsReady = true,
                        ttsInitializing = false,
                        ttsEnginePackage = enginePkg,
                        activeLocaleTag = localeTag,
                        lastTtsError = null
                    )
                }
                Log.i(TAG, "Phone TTS ready: engine=$enginePkg locale=$localeTag")

                // Speak queued line if one arrived during warm-up
                val queued = pendingQueuedText
                pendingQueuedText = null
                if (!queued.isNullOrBlank()) {
                    speakViaPhoneTts(queued)
                }
            } else {
                val errMsg = "Phone TTS init failed (status=$status, engine=$enginePkg). " +
                    "Manifest <queries> TTS_SERVICE aur Google Speech Services check karo."
                Log.e(TAG, errMsg)
                _diagnostics.update {
                    it.copy(
                        ttsReady = false,
                        ttsInitializing = false,
                        ttsEnginePackage = enginePkg,
                        lastTtsError = errMsg
                    )
                }
                scheduleTtsRetry(triedExplicitGoogle = (preferredEngine == GOOGLE_TTS_PKG))
            }
        }

        runCatching {
            val created = if (preferredEngine != null) {
                TextToSpeech(appContext, listener, preferredEngine)
            } else {
                TextToSpeech(appContext, listener)
            }
            holder[0] = created
            tts = created
        }.onFailure { ex ->
            _diagnostics.update {
                it.copy(
                    ttsReady = false,
                    ttsInitializing = false,
                    lastTtsError = "TTS constructor error: ${ex.message}"
                )
            }
            scheduleTtsRetry(triedExplicitGoogle = (preferredEngine == GOOGLE_TTS_PKG))
        }
    }

    private fun scheduleTtsRetry(triedExplicitGoogle: Boolean) {
        if (released.get() || ttsRetryCount >= MAX_TTS_RETRIES) return
        ttsRetryCount++
        val delayMs = when (ttsRetryCount) {
            1 -> 1_200L
            2 -> 2_500L
            else -> 5_000L
        }
        // First retry explicitly binds Google Speech/TTS engine if system default returned -1
        val nextEngine = if (!triedExplicitGoogle) GOOGLE_TTS_PKG else null
        ttsInitJob?.cancel()
        ttsInitJob = scope.launch(Dispatchers.Main) {
            delay(delayMs)
            initPhoneTts(preferredEngine = nextEngine)
        }
    }

    private fun configureBestHinglishLocale(engine: TextToSpeech): String {
        val candidates = listOf(
            Locale("hi", "IN"),
            Locale("en", "IN"),
            Locale.US,
            Locale.getDefault()
        )
        for (loc in candidates) {
            val res = runCatching { engine.setLanguage(loc) }.getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
            if (res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED) {
                return loc.toLanguageTag()
            }
        }
        return Locale.getDefault().toLanguageTag()
    }

    private fun attachTtsProgressListener(engine: TextToSpeech) {
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                markSpeaking(true)
            }

            override fun onDone(utteranceId: String?) {
                markSpeaking(false)
                abandonAudioFocus()
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                markSpeaking(false)
                abandonAudioFocus()
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                _diagnostics.update { it.copy(lastTtsError = "TTS playback error code=$errorCode") }
                markSpeaking(false)
                abandonAudioFocus()
            }
        })
    }

    private fun speakViaPhoneTts(text: String): Boolean {
        val engine = tts
        if (!_diagnostics.value.ttsReady || engine == null) {
            if (_diagnostics.value.ttsInitializing) {
                pendingQueuedText = text
                return true
            }
            return false
        }

        requestAudioFocus()
        val id = "mika_${UUID.randomUUID()}"
        val params = Bundle().apply {
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1.0f)
        }
        val res = runCatching {
            engine.speak(text, TextToSpeech.QUEUE_FLUSH, params, id)
        }.getOrDefault(TextToSpeech.ERROR)

        if (res != TextToSpeech.SUCCESS) {
            _diagnostics.update { it.copy(lastTtsError = "TTS speak() returned error ($res)") }
            markSpeaking(false)
            abandonAudioFocus()
            return false
        }
        markSpeaking(true)
        return true
    }

    // =========================================================================
    // AUDIO FOCUS & HELPERS
    // =========================================================================

    private fun requestAudioFocus() {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && audioFocusRequest != null) {
                audioManager.requestAudioFocus(audioFocusRequest)
            } else {
                @Suppress("DEPRECATION")
                audioManager.requestAudioFocus(
                    null,
                    AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
                )
            }
        }
    }

    private fun abandonAudioFocus() {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && audioFocusRequest != null) {
                audioManager.abandonAudioFocusRequest(audioFocusRequest)
            } else {
                @Suppress("DEPRECATION")
                audioManager.abandonAudioFocus(null)
            }
        }
    }

    private fun refreshMediaVolumeWarning() {
        val vol = runCatching { audioManager.getStreamVolume(AudioManager.STREAM_MUSIC) }.getOrDefault(1)
        _diagnostics.update { it.copy(mediaVolumeZero = (vol == 0)) }
    }

    private fun releasePlayerLocked() {
        runCatching {
            mediaPlayer?.let { mp ->
                if (mp.isPlaying) mp.stop()
                mp.reset()
                mp.release()
            }
        }
        mediaPlayer = null
    }

    private fun markSpeaking(active: Boolean) {
        speakingFlag.set(active)
        _diagnostics.update { it.copy(isSpeaking = active) }
        onSpeakingStateChanged?.invoke(active)
    }
}
