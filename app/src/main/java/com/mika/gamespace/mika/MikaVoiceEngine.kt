package com.mika.gamespace.mika

import android.content.Context
import android.os.SystemClock
import android.util.Base64
import android.util.Log
import com.mika.gamespace.ultron.MikaRuntime
import com.mika.gamespace.ultron.UltronEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

/**
 * Compatibility facade & cloud HTTP synthesizer (Gemini TTS / ElevenLabs) plugged into
 * [com.mika.gamespace.ultron.MikaVoiceManager].
 *
 * Strictly owns NO TextToSpeech and NO MediaPlayer instance — MikaVoiceManager is the
 * single voice in the entire app, and MikaBrain is the single speech decider.
 */
class MikaVoiceEngine private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lastPrewarmMs = ConcurrentHashMap<String, Long>()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private val _status = MutableStateFlow("Delegated to MikaVoiceManager")
    val status: StateFlow<String> = _status.asStateFlow()

    private val _talkEvent = MutableStateFlow<Pair<Long, Long>?>(null)
    val talkEvent: StateFlow<Pair<Long, Long>?> = _talkEvent.asStateFlow()

    init {
        scope.launch {
            MikaRuntime.getVoiceManager(appContext).diagnostics.collect { d ->
                _status.value = when {
                    d.isSpeaking -> "Speaking (${d.activeLocaleTag})"
                    d.ttsReady -> "Phone TTS ready (${d.activeLocaleTag})"
                    d.ttsInitializing -> "TTS initializing…"
                    else -> "TTS failed"
                }
                _lastError.value = d.lastCloudError ?: d.lastTtsError ?: if (d.mediaVolumeZero) {
                    "Media volume 0 (muted) hai! Volume button se badhao."
                } else null
            }
        }
    }

    fun clearError() {
        _lastError.value = null
    }

    fun prewarm(provider: MikaVoiceProvider) {
        val origin = when (provider) {
            MikaVoiceProvider.GEMINI -> "https://generativelanguage.googleapis.com"
            MikaVoiceProvider.ELEVENLABS -> "https://api.elevenlabs.io"
            MikaVoiceProvider.DEVICE -> return
        }
        val now = System.currentTimeMillis()
        val prev = lastPrewarmMs[origin] ?: 0L
        if (now - prev < PREWARM_COOLDOWN_MS) return
        lastPrewarmMs[origin] = now

        scope.launch {
            runCatching {
                val conn = (URL(origin).openConnection() as HttpURLConnection).apply {
                    requestMethod = "HEAD"
                    connectTimeout = 4_000
                    readTimeout = 4_000
                    instanceFollowRedirects = false
                    setRequestProperty("Connection", "keep-alive")
                }
                try {
                    runCatching { conn.responseCode }
                    runCatching { conn.inputStream?.close() }
                    runCatching { conn.errorStream?.close() }
                } finally {
                    conn.disconnect()
                }
                Log.d(TAG, "Prewarmed TTS host $origin")
            }
        }
    }

    fun stop() {
        MikaRuntime.getVoiceManager(appContext).stopImmediately()
    }

    /**
     * Routes all legacy speak() calls strictly through MikaBrain -> MikaVoiceManager.
     * For the Settings "Test voice" button (`forceSpeak = true`), runs MikaVoiceManager.runVoiceSelfTest().
     */
    fun speak(
        text: String,
        langOverride: String? = null,
        pitchOverride: Float? = null,
        rateOverride: Float? = null,
        forceSpeak: Boolean = false
    ) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        val vm = MikaRuntime.getVoiceManager(appContext)
        if (pitchOverride != null || rateOverride != null) {
            val mem = MikaMemoryStore.get(appContext).state.value
            vm.setVoiceTuning(rateOverride ?: mem.voiceSpeed, pitchOverride ?: mem.voicePitch)
        }
        if (forceSpeak) {
            vm.runVoiceSelfTest(clean)
            return
        }
        val brain = MikaRuntime.getBrain(appContext)
        brain.core.offer(UltronEngine.Event.CUSTOM, SystemClock.elapsedRealtime(), clean)
        MikaRuntime.flushPendingIfOrchestratorIdle(appContext)
    }

    companion object {
        private const val TAG = "MikaVoiceCloud"
        private const val CONNECT_TIMEOUT_MS = 8_000
        private const val READ_TIMEOUT_MS = 16_000
        private const val PREWARM_COOLDOWN_MS = 45_000L

        @Volatile
        private var instance: MikaVoiceEngine? = null

        fun get(context: Context): MikaVoiceEngine =
            instance ?: synchronized(this) {
                instance ?: MikaVoiceEngine(context).also { instance = it }
            }

        internal fun onSpeakingChanged(speaking: Boolean) {
            val inst = instance ?: return
            inst._talkEvent.value = (if (speaking) 4_000L else 0L) to System.currentTimeMillis()
        }

        /**
         * Stateless HTTP cloud synthesizer used exclusively by [com.mika.gamespace.ultron.MikaCloudVoiceProvider].
         */
        fun synthesizeCloudBytes(
            provider: MikaVoiceProvider,
            text: String,
            voiceId: String,
            model: String,
            stylePrompt: String,
            rate: Float,
            apiKey: String
        ): ByteArray = when (provider) {
            MikaVoiceProvider.ELEVENLABS -> {
                if (voiceId.isBlank()) throw IllegalArgumentException("ElevenLabs Voice ID bharo")
                val encId = URLEncoder.encode(voiceId, "UTF-8")
                val body = JSONObject().apply {
                    put("text", text)
                    put("model_id", model)
                    put("voice_settings", JSONObject().apply {
                        put("speed", rate.toDouble().coerceIn(0.7, 1.2))
                    })
                }
                val (code, rawBytes) = postBinary(
                    urlStr = "https://api.elevenlabs.io/v1/text-to-speech/$encId?output_format=mp3_22050_32",
                    headers = mapOf("xi-api-key" to apiKey),
                    bodyJson = body.toString()
                )
                if (code !in 200..299) {
                    val detail = MikaAiClient.extractServerError(String(rawBytes, Charsets.UTF_8))
                    throw IllegalStateException(if (detail.isNotBlank()) "HTTP $code: $detail" else "HTTP $code")
                }
                rawBytes
            }
            MikaVoiceProvider.GEMINI -> {
                val safeModel = URLEncoder.encode(model.trim().removePrefix("models/"), "UTF-8")
                val resolvedVoice = voiceId.ifBlank { "Leda" }
                val voiceConfig = JSONObject().apply {
                    if (resolvedVoice.startsWith("voice_")) {
                        put("voice", resolvedVoice)
                    } else {
                        put("prebuiltVoiceConfig", JSONObject().put("voiceName", resolvedVoice))
                    }
                }
                val body = JSONObject().apply {
                    put("contents", JSONArray().apply {
                        put(JSONObject().apply {
                            put("role", "user")
                            put("parts", JSONArray().apply {
                                put(JSONObject().apply {
                                    put("text", text)
                                    put("speech_metadata", JSONObject().put("style", stylePrompt))
                                })
                            })
                        })
                    })
                    put("generationConfig", JSONObject().apply {
                        put("responseModalities", JSONArray().put("AUDIO"))
                        put("speechConfig", JSONObject().put("voiceConfig", voiceConfig))
                    })
                }
                val (code, respBytes) = postBinary(
                    urlStr = "https://generativelanguage.googleapis.com/v1beta/models/$safeModel:generateContent",
                    headers = mapOf("x-goog-api-key" to apiKey),
                    bodyJson = body.toString()
                )
                if (code !in 200..299) {
                    val detail = MikaAiClient.extractServerError(String(respBytes, Charsets.UTF_8))
                    throw IllegalStateException(if (detail.isNotBlank()) "HTTP $code: $detail" else "HTTP $code")
                }
                val json = JSONObject(String(respBytes, Charsets.UTF_8))
                val parts = json.getJSONArray("candidates").getJSONObject(0)
                    .getJSONObject("content").getJSONArray("parts")
                var inlineObj: JSONObject? = null
                for (i in 0 until parts.length()) {
                    val p = parts.getJSONObject(i)
                    if (p.has("inlineData")) {
                        inlineObj = p.getJSONObject("inlineData")
                        break
                    }
                }
                if (inlineObj == null) throw IllegalStateException("No audio returned")
                val mime = inlineObj.optString("mimeType", "audio/wav")
                val decoded = Base64.decode(inlineObj.getString("data"), Base64.DEFAULT)
                if (!startsWithRiff(decoded) && (mime.contains("L16", ignoreCase = true) || mime.contains("pcm", ignoreCase = true))) {
                    val rateHz = Regex("""rate=(\d+)""").find(mime)?.groupValues?.get(1)?.toIntOrNull() ?: 24000
                    wrapPcm16MonoAsWav(decoded, rateHz)
                } else {
                    decoded
                }
            }
            MikaVoiceProvider.DEVICE -> throw IllegalStateException("Device provider does not fetch cloud audio")
        }

        private fun startsWithRiff(bytes: ByteArray): Boolean =
            bytes.size >= 4 &&
                bytes[0] == 'R'.code.toByte() &&
                bytes[1] == 'I'.code.toByte() &&
                bytes[2] == 'F'.code.toByte() &&
                bytes[3] == 'F'.code.toByte()

        private fun postBinary(
            urlStr: String,
            headers: Map<String, String>,
            bodyJson: String
        ): Pair<Int, ByteArray> {
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                setRequestProperty("Connection", "keep-alive")
                headers.forEach { (k, v) -> setRequestProperty(k, v) }
            }
            return try {
                val payload = bodyJson.toByteArray(Charsets.UTF_8)
                conn.setFixedLengthStreamingMode(payload.size)
                conn.outputStream.use { it.write(payload) }
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val bytes = stream?.use { it.readBytes() } ?: ByteArray(0)
                code to bytes
            } finally {
                conn.disconnect()
            }
        }

        private fun wrapPcm16MonoAsWav(pcm: ByteArray, sampleRate: Int): ByteArray {
            val byteRate = sampleRate * 2
            val totalLen = pcm.size + 36
            val out = ByteArrayOutputStream(pcm.size + 44)
            fun writeAscii(s: String) = out.write(s.toByteArray(Charsets.US_ASCII))
            fun writeLeInt(v: Int) {
                out.write(v and 0xFF); out.write((v shr 8) and 0xFF)
                out.write((v shr 16) and 0xFF); out.write((v shr 24) and 0xFF)
            }
            fun writeLeShort(v: Int) {
                out.write(v and 0xFF); out.write((v shr 8) and 0xFF)
            }
            writeAscii("RIFF"); writeLeInt(totalLen); writeAscii("WAVE")
            writeAscii("fmt "); writeLeInt(16); writeLeShort(1); writeLeShort(1)
            writeLeInt(sampleRate); writeLeInt(byteRate); writeLeShort(2); writeLeShort(16)
            writeAscii("data"); writeLeInt(pcm.size); out.write(pcm)
            return out.toByteArray()
        }
    }
}
