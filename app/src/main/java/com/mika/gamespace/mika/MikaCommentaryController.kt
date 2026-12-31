package com.mika.gamespace.mika

import android.content.Context
import android.graphics.Bitmap
import android.util.Base64
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

/**
 * Optional live screen commentary (OFF by default!).
 * Uses the user's own Android Keystore Gemini API key with gemini-3.5-flash-lite.
 * Sends 1 low-resolution (384px wide) JPEG frame every ~9 seconds ONLY after explicit consent.
 * Strictly for fun Hinglish praise/tips — NEVER detects enemies, aims, or taps.
 */
object MikaCommentaryController {

    private const val TAG = "MikaCommentary"
    private const val MODEL = "gemini-3.5-flash-lite"

    suspend fun commentOnFrame(context: Context, fullBitmap: Bitmap): String? = withContext(Dispatchers.IO) {
        val mem = MikaMemoryStore.get(context)
        if (!mem.state.value.commentaryEnabled) return@withContext null

        val key = (MikaKeystore.readApiKey(context) ?: MikaKeystore.readVoiceKey(context, MikaVoiceProvider.GEMINI))
            .orEmpty().trim()
        if (key.isBlank()) {
            Log.w(TAG, "No Gemini API key configured for commentary")
            mem.setLastReply("Commentary ke liye Mika AI ya Voice mein Gemini API key daalo.")
            return@withContext null
        }

        // Downscale aggressively to ~384px wide to minimize bandwidth, cost & latency
        val targetW = 384
        val scale = if (fullBitmap.width > targetW) targetW.toFloat() / fullBitmap.width else 1f
        val w = (fullBitmap.width * scale).toInt().coerceAtLeast(160)
        val h = (fullBitmap.height * scale).toInt().coerceAtLeast(90)
        val scaled = Bitmap.createScaledBitmap(fullBitmap, w, h, true)
        val jpegBytes = ByteArrayOutputStream().use { out ->
            scaled.compress(Bitmap.CompressFormat.JPEG, 55, out)
            out.toByteArray()
        }
        if (scaled !== fullBitmap) scaled.recycle()

        val b64 = Base64.encodeToString(jpegBytes, Base64.NO_WRAP)
        val prompt = "Tum Mika ho, friendly gaming buddy. Is game screen frame ko dekhkar 1 chhoti Hinglish line (max 14 words) cheer/praise ya general focus tip do. Kabhi enemy location, aim help, ya cheating tip mat dena. Agar screen blank/boring ho to reply karo: SKIP"

        val body = JSONObject()
            .put(
                "contents",
                JSONArray().put(
                    JSONObject().put(
                        "parts",
                        JSONArray()
                            .put(JSONObject().put("text", prompt))
                            .put(
                                JSONObject().put(
                                    "inlineData",
                                    JSONObject()
                                        .put("mimeType", "image/jpeg")
                                        .put("data", b64)
                                )
                            )
                    )
                )
            )
            .put(
                "generationConfig",
                JSONObject()
                    .put("maxOutputTokens", 48)
                    .put("temperature", 0.75)
            )

        val url = "https://generativelanguage.googleapis.com/v1beta/models/$MODEL:generateContent"
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 7_000
            readTimeout = 10_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("x-goog-api-key", key)
            setRequestProperty("Connection", "keep-alive")
        }

        return@withContext try {
            val payload = body.toString().toByteArray(Charsets.UTF_8)
            conn.setFixedLengthStreamingMode(payload.size)
            conn.outputStream.use { it.write(payload) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val raw = stream?.let { BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use(BufferedReader::readText) }.orEmpty()
            if (code !in 200..299) {
                val detail = MikaAiClient.extractServerError(raw)
                Log.w(TAG, "Commentary HTTP $code: $detail")
                return@withContext null
            }
            val resp = JSONObject(raw)
            val parts = resp.optJSONArray("candidates")?.optJSONObject(0)
                ?.optJSONObject("content")?.optJSONArray("parts") ?: return@withContext null
            val text = buildString {
                for (i in 0 until parts.length()) {
                    val p = parts.getJSONObject(i)
                    if (!p.optBoolean("thought", false)) append(p.optString("text"))
                }
            }.trim()
            if (text.isBlank() || text.equals("SKIP", ignoreCase = true) || text.length > 140) {
                null
            } else {
                // Only MikaBrain decides whether Mika speaks
                com.mika.gamespace.ultron.MikaRuntime.getBrain(context).core.offer(
                    com.mika.gamespace.ultron.UltronEngine.Event.TIP,
                    android.os.SystemClock.elapsedRealtime(),
                    text
                )
                text
            }
        } catch (e: Exception) {
            Log.w(TAG, "Commentary failed: ${e.message}")
            null
        } finally {
            conn.disconnect()
        }
    }
}
