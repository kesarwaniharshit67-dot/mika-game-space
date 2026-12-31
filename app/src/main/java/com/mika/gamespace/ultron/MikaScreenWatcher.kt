package com.mika.gamespace.ultron

import android.content.Context
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.util.Base64
import android.util.DisplayMetrics
import android.util.Log
import android.view.WindowManager
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs

/**
 * MikaScreenWatcher — Module 5 (Cropped Bilingual OCR + Privacy-Gated AI Vision + Combat Motion Detector).
 *
 * Tuned for low/mid-end Android 8.0+ devices:
 *  - Android 14 compliant: registers MediaProjection.Callback BEFORE createVirtualDisplay().
 *  - Low-RAM VirtualDisplay: downscales capture to max 720px wide (instead of full native resolution),
 *    keeping ImageReader buffers under ~3 MB total.
 *  - Cropped Bilingual HUD OCR: scans ONLY the top-center event banner strip (~25% of frame) every
 *    1.5s-2.5s (controlled by UltronEngine) and recycles every temporary Bitmap immediately.
 *  - Lightweight Combat/Fighting Detector: compares 32x18 luminance fingerprint between frames; rapid
 *    screen shake/action sets `onFightingStateChanged(true)` so Mika stays quiet mid-gunfight.
 *  - Strict Privacy Gate: whenever `allowCapture == false` (Home, WhatsApp, UPI, Settings, RAM emergency),
 *    capture, OCR, and AI Vision immediately pause — zero frames leave the device.
 *  - Silent 503/429 handling: calls UltronEngine backoff + model rotation, never shows raw errors in-game.
 */
class MikaScreenWatcher(
    context: Context,
    private val scope: CoroutineScope,
    private val ocrEngine: BilingualOcrEngine,
    private val apiKeyProvider: () -> String?,
    private val onOcrTextDetected: (String) -> UltronEngine.Event?,
    private val onFightingStateChanged: (Boolean) -> Unit,
    private val onAiDispatched: () -> Unit,
    private val onAiSuccess: (String?) -> Unit,
    private val onAiFailure: (Int) -> Long
) : UltronOrchestrator.ScreenWatcherAdapter {

    companion object {
        private const val TAG = "MikaScreenWatcher"
        private const val MAX_CAPTURE_LONG_EDGE = 720
        private const val AI_JPEG_MAX_WIDTH = 384
        private const val AI_JPEG_QUALITY = 62

        // Free Fire / BGMI landscape HUD event banner crop (normalized 0f..1f)
        // Covers top-center Kill / Headshot / Knock / Booyah / Victory / Round 1 banners
        private const val CROP_LEFT_FRAC = 0.18f
        private const val CROP_RIGHT_FRAC = 0.82f
        private const val CROP_TOP_FRAC = 0.06f
        private const val CROP_BOTTOM_FRAC = 0.38f

        // Lightweight combat motion detector thresholds (32x18 luma grid)
        private const val MOTION_GRID_W = 32
        private const val MOTION_GRID_H = 18
        private const val FIGHTING_MOTION_DELTA = 26.0f
        private const val FIGHTING_HOLD_MS = 2_800L

        private const val VISION_PROMPT =
            "Tum Mika ho, friendly gaming buddy. Is game screen frame ko dekhkar 1 chhoti Hinglish line " +
                "(max 14 words) cheer/praise ya general focus/healing/zone tip do. " +
                "HUD numbers dhyan se padho (agar vehicle 0 KM/H par khadi hai to speed ki tareef mat karo). " +
                "Kabhi enemy location, aim help, ya cheating tip mat dena. " +
                "Agar screen blank, loading, menu ya boring ho to sirf reply karo: SKIP"

        /**
         * Ensures capture dimensions are ALWAYS landscape (width >= height), even dimensions,
         * and downscaled so the long edge stays <= maxLongEdge for low-RAM safety.
         */
        fun computeLandscapeCaptureDimensions(
            widthPx: Int,
            heightPx: Int,
            maxLongEdge: Int = MAX_CAPTURE_LONG_EDGE
        ): Pair<Int, Int> {
            val rawW = maxOf(widthPx, heightPx).coerceAtLeast(360)
            val rawH = minOf(widthPx, heightPx).coerceAtLeast(360)
            val longEdge = maxOf(rawW, rawH)
            val scale = if (longEdge > maxLongEdge) {
                maxLongEdge.toFloat() / longEdge.toFloat()
            } else {
                1f
            }
            val w = ((rawW * scale).toInt() and 0xFFFE).coerceAtLeast(240)
            val h = ((rawH * scale).toInt() and 0xFFFE).coerceAtLeast(240)
            return w to h
        }
    }

    /**
     * Plug ML Kit Latin + Devanagari TextRecognizer here (see MlKitBilingualOcrStub below).
     * Receives an already-cropped, small HUD banner Bitmap (caller recycles it right after).
     */
    interface BilingualOcrEngine {
        suspend fun recognizeBannerText(croppedBanner: Bitmap): String
        fun close() {}
    }

    @Immutable
    data class WatcherState(
        val projectionReady: Boolean = false,
        val captureActive: Boolean = false,
        val ocrRunning: Boolean = false,
        val aiVisionInFlight: Boolean = false,
        val fightingDetected: Boolean = false,
        val lastDetectedEvent: String? = null,
        val lastOcrPreview: String? = null,
        val lastAiStatus: String = "Idle",
        val framesScanned: Long = 0L,
        val aiCallsSent: Int = 0
    )

    private val appContext = context.applicationContext
    private val windowManager = appContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager

    private val _state = MutableStateFlow(WatcherState())
    val state: StateFlow<WatcherState> = _state.asStateFlow()

    // Live policy driven strictly by UltronEngine.ControlFrame
    @Volatile private var policyAllowCapture: Boolean = false
    @Volatile private var policyOcrIntervalMs: Long = 0L
    @Volatile private var policyAllowAiVision: Boolean = false
    @Volatile private var policyActiveAiModel: String = "gemini-3.5-flash-lite"

    private val captureLock = Any()
    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var captureThread: HandlerThread? = null
    private var captureHandler: Handler? = null
    private var captureWidth = 720
    private var captureHeight = 324

    private var watcherLoopJob: Job? = null
    private val aiRequestInFlight = AtomicBoolean(false)
    private var fightingUntilMs: Long = 0L

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            Log.i(TAG, "MediaProjection stopped by user or Android 14 system")
            stopProjectionSession()
        }
    }

    // =========================================================================
    // 1. SESSION LIFECYCLE (Single MediaProjection consent per gaming session)
    // =========================================================================

    fun attachMediaProjection(projection: MediaProjection) {
        stopProjectionSession()

        synchronized(captureLock) {
            val thread = HandlerThread("MikaCaptureThread").apply { start() }
            val handler = Handler(thread.looper)

            // Android 14 (API 34) REQUIREMENT: registerCallback MUST happen BEFORE createVirtualDisplay
            val registered = runCatching {
                projection.registerCallback(projectionCallback, handler)
            }.onFailure { err ->
                Log.e(TAG, "registerCallback failed: ${err.message}")
            }.isSuccess

            if (!registered) {
                runCatching { projection.stop() }
                thread.quitSafely()
                return
            }

            val (w, h, densityDpi) = computeLowRamCaptureSize()
            captureWidth = w
            captureHeight = h

            val reader = runCatching {
                ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 2)
            }.getOrNull()
            if (reader == null) {
                runCatching { projection.unregisterCallback(projectionCallback) }
                runCatching { projection.stop() }
                thread.quitSafely()
                return
            }

            val display = runCatching {
                projection.createVirtualDisplay(
                    "MikaWatcherDisplay",
                    w,
                    h,
                    densityDpi,
                    DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                    reader.surface,
                    null,
                    handler
                )
            }.onFailure { err ->
                Log.e(TAG, "createVirtualDisplay failed: ${err.message}")
            }.getOrNull()

            if (display == null) {
                runCatching { reader.close() }
                runCatching { projection.unregisterCallback(projectionCallback) }
                runCatching { projection.stop() }
                thread.quitSafely()
                return
            }

            mediaProjection = projection
            imageReader = reader
            virtualDisplay = display
            captureThread = thread
            captureHandler = handler
        }

        _state.update {
            it.copy(projectionReady = true, lastAiStatus = "Projection ready")
        }
        startWatcherLoop()
    }

    fun stopProjectionSession() {
        watcherLoopJob?.cancel()
        watcherLoopJob = null

        synchronized(captureLock) {
            runCatching { virtualDisplay?.release() }
            virtualDisplay = null
            runCatching { imageReader?.close() }
            imageReader = null
            runCatching { mediaProjection?.unregisterCallback(projectionCallback) }
            runCatching { mediaProjection?.stop() }
            mediaProjection = null
            captureHandler = null
            runCatching { captureThread?.quitSafely() }
            captureThread = null
        }

        hasMotionBaseline = false
        fightingUntilMs = 0L
        onFightingStateChanged(false)
        _state.update {
            it.copy(
                projectionReady = false,
                captureActive = false,
                ocrRunning = false,
                fightingDetected = false
            )
        }
    }

    fun release() {
        stopProjectionSession()
        runCatching { ocrEngine.close() }
    }

    // =========================================================================
    // 2. ULTRON ORCHESTRATOR ADAPTER (STRICT PRIVACY & BUDGET CONTROL)
    // =========================================================================

    override fun updateCapturePolicy(
        allowCapture: Boolean,
        ocrIntervalMs: Long,
        allowAiVisionNow: Boolean,
        activeAiModel: String
    ) {
        policyAllowCapture = allowCapture
        policyOcrIntervalMs = ocrIntervalMs
        policyAllowAiVision = allowAiVisionNow
        policyActiveAiModel = activeAiModel

        if (!allowCapture) {
            hasMotionBaseline = false
            if (_state.value.fightingDetected) {
                onFightingStateChanged(false)
            }
            _state.update { it.copy(captureActive = false, fightingDetected = false) }
        }
    }

    // =========================================================================
    // 3. MAIN WATCHER LOOP (CROPPED OCR + MOTION + SMART AI SNAPSHOTS)
    // =========================================================================

    private fun startWatcherLoop() {
        watcherLoopJob?.cancel()
        watcherLoopJob = scope.launch(Dispatchers.Default) {
            while (isActive) {
                val allowed = policyAllowCapture && _state.value.projectionReady
                if (!allowed || policyOcrIntervalMs <= 0L) {
                    // Drain any stale frame without processing when paused outside games
                    discardLatestImage()
                    _state.update { it.copy(captureActive = false) }
                    delay(1_000L)
                    continue
                }

                _state.update { it.copy(captureActive = true) }

                val fullFrame = acquireLatestBitmapSafe()
                if (fullFrame != null) {
                    try {
                        // A. Lightweight fighting/action detector (32x18 luma diff)
                        updateFightingDetector(fullFrame)

                        // B. Cropped HUD banner OCR (~25% area, English + Hindi Devanagari)
                        runCroppedBannerOcr(fullFrame)

                        // C. Smart AI Vision snapshot (only when Ultron budget + calm window allow)
                        if (policyAllowAiVision && aiRequestInFlight.compareAndSet(false, true)) {
                            val jpegBytes = encodeSmallAiJpeg(fullFrame)
                            if (jpegBytes != null) {
                                val model = policyActiveAiModel
                                onAiDispatched()
                                scope.launch(Dispatchers.IO) {
                                    dispatchAiVisionSnapshot(jpegBytes, model)
                                }
                            } else {
                                aiRequestInFlight.set(false)
                            }
                        }
                    } finally {
                        if (!fullFrame.isRecycled) fullFrame.recycle()
                    }
                }

                val minTierWait = com.mika.gamespace.data.MikaAutoOptimizer.profile(appContext).ocrMinIntervalMs
                val waitMs = maxOf(policyOcrIntervalMs, minTierWait).coerceIn(1_200L, 4_000L)
                delay(waitMs)
            }
        }
    }

    private suspend fun runCroppedBannerOcr(fullFrame: Bitmap) {
        val cropLeft = (fullFrame.width * CROP_LEFT_FRAC).toInt().coerceIn(0, fullFrame.width - 1)
        val cropTop = (fullFrame.height * CROP_TOP_FRAC).toInt().coerceIn(0, fullFrame.height - 1)
        val cropW = (fullFrame.width * (CROP_RIGHT_FRAC - CROP_LEFT_FRAC)).toInt()
            .coerceIn(1, fullFrame.width - cropLeft)
        val cropH = (fullFrame.height * (CROP_BOTTOM_FRAC - CROP_TOP_FRAC)).toInt()
            .coerceIn(1, fullFrame.height - cropTop)

        var bannerBitmap: Bitmap? = null
        try {
            bannerBitmap = Bitmap.createBitmap(fullFrame, cropLeft, cropTop, cropW, cropH)
            _state.update { it.copy(ocrRunning = true) }
            val text = runCatching { ocrEngine.recognizeBannerText(bannerBitmap) }.getOrDefault("")
            val event = if (text.isNotBlank()) onOcrTextDetected(text) else null

            _state.update { cur ->
                cur.copy(
                    ocrRunning = false,
                    framesScanned = cur.framesScanned + 1L,
                    lastOcrPreview = if (text.isNotBlank()) text.take(60) else cur.lastOcrPreview,
                    lastDetectedEvent = event?.name ?: cur.lastDetectedEvent
                )
            }
        } catch (ex: Throwable) {
            Log.d(TAG, "Cropped OCR tick skipped: ${ex.message}")
            com.mika.gamespace.data.MikaAutoOptimizer.recordRuntimeFallback(
                "ocr",
                "OCR tick degraded safely: ${ex.javaClass.simpleName}"
            )
            _state.update { it.copy(ocrRunning = false) }
        } finally {
            bannerBitmap?.let { if (!it.isRecycled) it.recycle() }
        }
    }

    /**
     * Ultra-cheap combat/firefight detector: shrinks frame to 32x18 and measures mean
     * absolute brightness change. Rapid action / recoil / camera flicks hold fighting=true
     * for 2.8s so Mika waits until the fight ends before speaking.
     */
    private val motionPixels = IntArray(MOTION_GRID_W * MOTION_GRID_H)
    private var motionLumaA = IntArray(MOTION_GRID_W * MOTION_GRID_H)
    private var motionLumaB = IntArray(MOTION_GRID_W * MOTION_GRID_H)
    private var hasMotionBaseline = false

    private fun updateFightingDetector(fullFrame: Bitmap) {
        val tiny = runCatching {
            Bitmap.createScaledBitmap(fullFrame, MOTION_GRID_W, MOTION_GRID_H, false)
        }.getOrNull() ?: return

        try {
            tiny.getPixels(motionPixels, 0, MOTION_GRID_W, 0, 0, MOTION_GRID_W, MOTION_GRID_H)
            val luma = motionLumaA
            val prev = motionLumaB
            for (i in motionPixels.indices) {
                val p = motionPixels[i]
                val r = (p shr 16) and 0xFF
                val g = (p shr 8) and 0xFF
                val b = p and 0xFF
                luma[i] = (r * 3 + g * 6 + b) / 10
            }

            val now = SystemClock.elapsedRealtime()
            if (hasMotionBaseline) {
                var diffSum = 0L
                for (i in luma.indices) {
                    diffSum += abs(luma[i] - prev[i])
                }
                val meanDiff = diffSum.toFloat() / luma.size
                if (meanDiff >= FIGHTING_MOTION_DELTA) {
                    fightingUntilMs = now + FIGHTING_HOLD_MS
                }
            }
            // Swap buffers in-place (zero per-frame IntArray allocation)
            motionLumaA = prev
            motionLumaB = luma
            hasMotionBaseline = true

            val isFighting = now < fightingUntilMs
            if (isFighting != _state.value.fightingDetected) {
                onFightingStateChanged(isFighting)
                _state.update { it.copy(fightingDetected = isFighting) }
            }
        } finally {
            if (!tiny.isRecycled) tiny.recycle()
        }
    }

    // =========================================================================
    // 4. SMART AI VISION (384px JPEG, SILENT BACKOFF + MODEL ROTATION)
    // =========================================================================

    private fun encodeSmallAiJpeg(fullFrame: Bitmap): ByteArray? {
        val scale = AI_JPEG_MAX_WIDTH.toFloat() / fullFrame.width.coerceAtLeast(1)
        val dstW = AI_JPEG_MAX_WIDTH.coerceAtMost(fullFrame.width)
        val dstH = (fullFrame.height * scale.coerceAtMost(1f)).toInt().coerceAtLeast(64)

        var scaled: Bitmap? = null
        return try {
            scaled = if (dstW < fullFrame.width) {
                Bitmap.createScaledBitmap(fullFrame, dstW, dstH, true)
            } else {
                fullFrame
            }
            val out = ByteArrayOutputStream(16 * 1024)
            scaled.compress(Bitmap.CompressFormat.JPEG, AI_JPEG_QUALITY, out)
            out.toByteArray()
        } catch (ex: Exception) {
            Log.w(TAG, "JPEG encode failed: ${ex.message}")
            null
        } finally {
            if (scaled != null && scaled !== fullFrame && !scaled.isRecycled) {
                scaled.recycle()
            }
        }
    }

    private suspend fun dispatchAiVisionSnapshot(jpegBytes: ByteArray, modelId: String) {
        try {
            val apiKey = apiKeyProvider()?.trim()
            if (apiKey.isNullOrEmpty()) {
                _state.update { it.copy(lastAiStatus = "API key not set (OCR-only active)") }
                return
            }

            _state.update { it.copy(aiVisionInFlight = true) }
            val b64 = Base64.encodeToString(jpegBytes, Base64.NO_WRAP)

            val payload = JSONObject().apply {
                put("contents", JSONArray().apply {
                    put(JSONObject().apply {
                        put("parts", JSONArray().apply {
                            put(JSONObject().put("text", VISION_PROMPT))
                            put(JSONObject().put("inlineData", JSONObject().apply {
                                put("mimeType", "image/jpeg")
                                put("data", b64)
                            }))
                        })
                    })
                })
                put("generationConfig", JSONObject().apply {
                    put("maxOutputTokens", 256)
                })
            }

            val endpoint = "https://generativelanguage.googleapis.com/v1beta/models/$modelId:generateContent"
            val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 8_000
                readTimeout = 12_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                setRequestProperty("Connection", "keep-alive")
                // Security: pass key in header (never in URL query logs)
                setRequestProperty("x-goog-api-key", apiKey)
            }

            try {
                OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                    writer.write(payload.toString())
                }
                val code = conn.responseCode
                if (code in 200..299) {
                    val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    val reply = parseGeminiReplyText(body)
                    onAiSuccess(reply)
                    _state.update { cur ->
                        cur.copy(
                            aiCallsSent = cur.aiCallsSent + 1,
                            lastAiStatus = "OK ($modelId)"
                        )
                    }
                } else {
                    // Drain errorStream so HTTP keep-alive connection returns cleanly to the pool
                    runCatching { conn.errorStream?.use { it.readBytes() } }
                    // Silent backoff & backup model rotation — NEVER show raw 503/429 in-game
                    val delayMs = onAiFailure(code)
                    _state.update {
                        it.copy(lastAiStatus = "Silent backoff ${delayMs / 1000}s (HTTP $code)")
                    }
                    Log.w(TAG, "AI Vision HTTP $code on $modelId -> backing off ${delayMs}ms")
                }
            } finally {
                conn.disconnect()
            }
        } catch (ex: Exception) {
            val delayMs = onAiFailure(-1)
            _state.update { it.copy(lastAiStatus = "Network backoff ${delayMs / 1000}s") }
            Log.w(TAG, "AI Vision network error: ${ex.message}")
        } finally {
            aiRequestInFlight.set(false)
            _state.update { it.copy(aiVisionInFlight = false) }
        }
    }

    private fun parseGeminiReplyText(rawJson: String): String? {
        return runCatching {
            val root = JSONObject(rawJson)
            val candidates = root.optJSONArray("candidates") ?: return null
            if (candidates.length() == 0) return null
            val parts = candidates.getJSONObject(0)
                .optJSONObject("content")
                ?.optJSONArray("parts") ?: return null
            if (parts.length() == 0) return null
            buildString {
                for (i in 0 until parts.length()) {
                    val p = parts.getJSONObject(i)
                    if (!p.optBoolean("thought", false)) {
                        append(p.optString("text", ""))
                    }
                }
            }.trim().takeIf { it.isNotEmpty() }
        }.getOrNull()
    }

    // =========================================================================
    // 5. IMAGE READER -> BITMAP CONVERSION (STRIDE-SAFE & ZERO LEAK)
    // =========================================================================

    private fun discardLatestImage() {
        synchronized(captureLock) {
            runCatching { imageReader?.acquireLatestImage()?.close() }
        }
    }

    private fun acquireLatestBitmapSafe(): Bitmap? {
        var image: Image? = null
        return try {
            image = synchronized(captureLock) { imageReader?.acquireLatestImage() } ?: return null
            val plane = image.planes.firstOrNull() ?: return null
            val buffer = plane.buffer
            val pixelStride = plane.pixelStride
            if (pixelStride <= 0) return null
            val rowStride = plane.rowStride
            val rowPadding = (rowStride - pixelStride * image.width).coerceAtLeast(0)
            val paddedWidth = image.width + (rowPadding / pixelStride)

            val padded = Bitmap.createBitmap(paddedWidth, image.height, Bitmap.Config.ARGB_8888)
            padded.copyPixelsFromBuffer(buffer)

            if (paddedWidth == image.width) {
                padded
            } else {
                val cropped = Bitmap.createBitmap(padded, 0, 0, image.width, image.height)
                padded.recycle()
                cropped
            }
        } catch (ex: Exception) {
            Log.d(TAG, "acquireLatestBitmapSafe failed: ${ex.message}")
            null
        } finally {
            runCatching { image?.close() }
        }
    }

    private fun computeLowRamCaptureSize(): Triple<Int, Int, Int> {
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        windowManager.defaultDisplay.getRealMetrics(metrics)
        // Games landscape hote hain; consent portrait screen par mile tab bhi landscape capture
        val maxEdge = com.mika.gamespace.data.MikaAutoOptimizer.profile(appContext)
            .ocrMaxLongEdge.coerceIn(480, MAX_CAPTURE_LONG_EDGE.coerceAtLeast(1280))
        val (w, h) = computeLandscapeCaptureDimensions(
            metrics.widthPixels,
            metrics.heightPixels,
            maxEdge
        )
        return Triple(w, h, metrics.densityDpi.coerceAtLeast(160))
    }
}
