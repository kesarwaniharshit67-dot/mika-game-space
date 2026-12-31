package com.mika.gamespace.capture

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import android.util.DisplayMetrics
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.mika.gamespace.MainActivity
import com.mika.gamespace.data.GameSpaceRepository
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Android 14 compliant `mediaProjection` foreground service for real single-frame screenshots
 * (Pictures/MikaGameSpace) and MP4 screen recording (Movies/MikaGameSpace, video-only to avoid
 * forcing mic permission). FLAG_SECURE apps render black as enforced by Android.
 */
class ScreenCaptureService : Service() {

    private lateinit var repo: GameSpaceRepository
    private val mainHandler = Handler(Looper.getMainLooper())

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var mediaRecorder: MediaRecorder? = null
    private var outputUri: Uri? = null
    private var outputPfd: ParcelFileDescriptor? = null
    private var legacyVideoFile: java.io.File? = null
    private var isRecordingActive = false
    private var isCommentaryActive = false
    private var isWatcherActive = false
    private var screenWatcher: com.mika.gamespace.ultron.MikaScreenWatcher? = null
    private var screenshotCaptured = false
    private val serviceScope = kotlinx.coroutines.CoroutineScope(
        kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main.immediate
    )
    private var commentaryJob: kotlinx.coroutines.Job? = null

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            if (isRecordingActive) {
                stopRecordingAndSave("Screen recording saved in Movies/MikaGameSpace.")
            } else {
                isCommentaryActive = false
                commentaryJob?.cancel()
                stopWatcherInternal()
                com.mika.gamespace.mika.MikaMemoryStore.get(this@ScreenCaptureService).setCommentaryEnabled(false)
                cleanupAndStop()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        repo = GameSpaceRepository.get(this)
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP_RECORDING -> {
                stopRecordingAndSave("Recording saved in Movies/MikaGameSpace!")
                return START_NOT_STICKY
            }
            ACTION_STOP_WATCHER -> {
                stopWatcherInternal()
                com.mika.gamespace.mika.MikaMemoryStore.get(this).setCommentaryEnabled(false)
                repo.setLatestCaptureNotice("Screen watcher stopped.")
                cleanupAndStop()
                return START_NOT_STICKY
            }
            ACTION_START_WATCHER -> {
                startForegroundMedia("Mika screen watcher active (OCR + tips)", isRecording = false, isCommentary = true, isWatcher = true)
                val code = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                val data = getParcelableIntent(intent)
                if (code == Activity.RESULT_OK && data != null) {
                    startScreenWatcher(code, data)
                } else {
                    com.mika.gamespace.mika.MikaMemoryStore.get(this).setCommentaryEnabled(false)
                    repo.setLatestCaptureNotice("Screen watcher permission missing.")
                    cleanupAndStop()
                }
            }
            ACTION_STOP_COMMENTARY -> {
                isCommentaryActive = false
                commentaryJob?.cancel()
                commentaryJob = null
                stopWatcherInternal()
                com.mika.gamespace.mika.MikaMemoryStore.get(this).setCommentaryEnabled(false)
                repo.setLatestCaptureNotice("Live commentary stopped.")
                cleanupAndStop()
                return START_NOT_STICKY
            }
            ACTION_START_COMMENTARY -> {
                if (isWatcherActive) return START_NOT_STICKY
                startForegroundMedia("Mika commentary active (1 frame / 9s)", isRecording = false, isCommentary = true)
                val code = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                val data = getParcelableIntent(intent)
                if (code == Activity.RESULT_OK && data != null) {
                    // Route commentary through MikaScreenWatcher (ML Kit OCR + silent 503/429/403 backoff)
                    startScreenWatcher(code, data)
                } else {
                    com.mika.gamespace.mika.MikaMemoryStore.get(this).setCommentaryEnabled(false)
                    repo.setLatestCaptureNotice("Commentary capture permission missing.")
                    cleanupAndStop()
                }
            }
            ACTION_SCREENSHOT -> {
                startForegroundMedia("Taking screenshot...", isRecording = false)
                val code = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                val data = getParcelableIntent(intent)
                if (code == Activity.RESULT_OK && data != null) {
                    takeScreenshot(code, data)
                } else {
                    repo.setLatestCaptureNotice("Screenshot permission missing.")
                    cleanupAndStop()
                }
            }
            ACTION_START_RECORDING -> {
                startForegroundMedia("Recording screen...", isRecording = true)
                val code = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                val data = getParcelableIntent(intent)
                if (code == Activity.RESULT_OK && data != null) {
                    startRecording(code, data)
                } else {
                    repo.setLatestCaptureNotice("Recording permission missing.")
                    cleanupAndStop()
                }
            }
            else -> stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        commentaryJob?.cancel()
        commentaryJob = null
        isCommentaryActive = false
        stopWatcherInternal()
        if (isRecordingActive) {
            stopRecordingAndSave("Recording stopped and saved.")
        } else {
            releaseResources()
        }
        repo.setScreenRecording(false)
        serviceScope.coroutineContext[kotlinx.coroutines.Job]?.cancel()
        super.onDestroy()
    }

    private fun startForegroundMedia(
        text: String,
        isRecording: Boolean,
        isCommentary: Boolean = false,
        isWatcher: Boolean = false
    ) {
        val notif = buildNotification(text, isRecording, isCommentary, isWatcher)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceCompat.startForeground(
                    this,
                    NOTIF_ID,
                    notif,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
                )
            } else {
                startForeground(NOTIF_ID, notif)
            }
        }
    }

    private fun startScreenWatcher(resultCode: Int, data: Intent) {
        val mpm = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val projection = runCatching { mpm.getMediaProjection(resultCode, data) }.getOrNull()
        if (projection == null) {
            com.mika.gamespace.mika.MikaMemoryStore.get(this).setCommentaryEnabled(false)
            repo.setLatestCaptureNotice("Could not start screen watcher.")
            cleanupAndStop()
            return
        }
        stopWatcherInternal()
        val optProfile = com.mika.gamespace.data.MikaAutoOptimizer.profile(this)
        val watcher = com.mika.gamespace.ultron.MikaScreenWatcher(
            context = this,
            scope = serviceScope,
            ocrEngine = com.mika.gamespace.ultron.MlKitBilingualOcrEngine(
                enableDevanagari = optProfile.enableDualOcr
            ),
            apiKeyProvider = {
                com.mika.gamespace.mika.MikaKeystore.readApiKey(this)
                    ?: com.mika.gamespace.mika.MikaKeystore.readVoiceKey(
                        this,
                        com.mika.gamespace.mika.MikaVoiceProvider.GEMINI
                    )
            },
            onOcrTextDetected = { text ->
                com.mika.gamespace.ultron.MikaRuntime.orchestrator?.onOcrBannerText(text)
            },
            onFightingStateChanged = { fighting ->
                com.mika.gamespace.ultron.MikaRuntime.orchestrator?.fightingNow = fighting
            },
            onAiDispatched = {
                com.mika.gamespace.ultron.MikaRuntime.orchestrator?.onAiVisionDispatched()
            },
            onAiSuccess = { tip ->
                com.mika.gamespace.ultron.MikaRuntime.orchestrator?.onAiVisionSuccess(tip)
            },
            onAiFailure = { httpCode ->
                // Strictly silent backoff in-game (503/429/403 never surface as popups/toasts)
                com.mika.gamespace.ultron.MikaRuntime.orchestrator?.onAiVisionFailure(httpCode) ?: 60_000L
            }
        )
        screenWatcher = watcher
        isWatcherActive = true
        com.mika.gamespace.ultron.MikaRuntime.activeScreenWatcher = watcher
        val cached = com.mika.gamespace.ultron.MikaRuntime.lastCapturePolicy
        watcher.updateCapturePolicy(
            allowCapture = cached.allowCapture,
            ocrIntervalMs = cached.ocrIntervalMs,
            allowAiVisionNow = cached.allowAiVisionNow,
            activeAiModel = cached.activeAiModel
        )
        watcher.attachMediaProjection(projection)
        repo.setLatestCaptureNotice("Screen watcher ON (landscape OCR, silent errors).")
    }

    private fun stopWatcherInternal() {
        isWatcherActive = false
        val w = screenWatcher
        screenWatcher = null
        if (com.mika.gamespace.ultron.MikaRuntime.activeScreenWatcher === w) {
            com.mika.gamespace.ultron.MikaRuntime.activeScreenWatcher = null
        }
        w?.release()
    }

    private fun startCommentaryLoop(resultCode: Int, data: Intent) {
        if (isWatcherActive) return
        val mpm = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val projection = runCatching { mpm.getMediaProjection(resultCode, data) }.getOrNull()
        if (projection == null) {
            com.mika.gamespace.mika.MikaMemoryStore.get(this).setCommentaryEnabled(false)
            repo.setLatestCaptureNotice("Could not start commentary capture.")
            cleanupAndStop()
            return
        }
        mediaProjection = projection
        projection.registerCallback(projectionCallback, mainHandler)

        val (rawW, rawH, dpi) = currentMetrics()
        val scale = if (rawW > 480) 480f / rawW else 1f
        val width = ((rawW * scale).toInt() and 1.inv()).coerceAtLeast(240)
        val height = ((rawH * scale).toInt() and 1.inv()).coerceAtLeast(240)
        val reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
        imageReader = reader
        virtualDisplay = projection.createVirtualDisplay(
            "MikaCommentary",
            width,
            height,
            dpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            reader.surface,
            null,
            mainHandler
        )
        isCommentaryActive = true
        repo.setLatestCaptureNotice("Live commentary ON (1 low-res frame every 9s).")

        commentaryJob?.cancel()
        commentaryJob = serviceScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            kotlinx.coroutines.delay(3_000L)
            while (isCommentaryActive && com.mika.gamespace.mika.MikaMemoryStore.get(this@ScreenCaptureService).state.value.commentaryEnabled) {
                val image = runCatching { reader.acquireLatestImage() }.getOrNull()
                if (image != null) {
                    val bmp = runCatching {
                        val plane = image.planes[0]
                        val pixelStride = plane.pixelStride
                        val rowStride = plane.rowStride
                        val rowPadding = rowStride - pixelStride * width
                        val padded = Bitmap.createBitmap(
                            width + rowPadding / pixelStride,
                            height,
                            Bitmap.Config.ARGB_8888
                        )
                        padded.copyPixelsFromBuffer(plane.buffer)
                        val cropped = Bitmap.createBitmap(padded, 0, 0, width, height)
                        if (padded !== cropped) padded.recycle()
                        cropped
                    }.getOrNull()
                    image.close()
                    if (bmp != null) {
                        runCatching {
                            com.mika.gamespace.mika.MikaCommentaryController.commentOnFrame(this@ScreenCaptureService, bmp)
                        }
                        bmp.recycle()
                    }
                }
                kotlinx.coroutines.delay(9_000L)
            }
            mainHandler.post { cleanupAndStop() }
        }
    }

    private fun takeScreenshot(resultCode: Int, data: Intent) {
        stopWatcherInternal()
        releaseResources()
        val mpm = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val projection = runCatching { mpm.getMediaProjection(resultCode, data) }.getOrNull()
        if (projection == null) {
            repo.setLatestCaptureNotice("Could not start screen capture.")
            cleanupAndStop()
            return
        }
        mediaProjection = projection
        projection.registerCallback(projectionCallback, mainHandler)

        val (width, height, dpi) = currentMetrics()
        val reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
        imageReader = reader
        screenshotCaptured = false

        virtualDisplay = projection.createVirtualDisplay(
            "MikaScreenshot",
            width,
            height,
            dpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            reader.surface,
            null,
            mainHandler
        )

        // Wait briefly so Android's permission popup finishes fading out
        mainHandler.postDelayed({
            if (screenshotCaptured) return@postDelayed
            screenshotCaptured = true
            val image = runCatching { reader.acquireLatestImage() }.getOrNull()
            if (image == null) {
                repo.setLatestCaptureNotice("Screenshot frame unavailable (try again).")
                cleanupAndStop()
                return@postDelayed
            }
            val bitmap = runCatching {
                val plane = image.planes[0]
                val buffer = plane.buffer
                val pixelStride = plane.pixelStride
                if (pixelStride <= 0) return@runCatching null
                val rowStride = plane.rowStride
                val rowPadding = (rowStride - pixelStride * width).coerceAtLeast(0)
                val padded = Bitmap.createBitmap(
                    width + rowPadding / pixelStride,
                    height,
                    Bitmap.Config.ARGB_8888
                )
                padded.copyPixelsFromBuffer(buffer)
                val cropped = Bitmap.createBitmap(padded, 0, 0, width, height)
                if (padded !== cropped) padded.recycle()
                cropped
            }.getOrNull()
            image.close()

            // Move heavy PNG compression + MediaStore write off the Main thread
            serviceScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                val saved = if (bitmap != null) {
                    val ok = saveBitmapToMediaStore(bitmap)
                    bitmap.recycle()
                    ok
                } else false

                repo.setLatestCaptureNotice(
                    if (saved) "Screenshot saved in Pictures/MikaGameSpace!"
                    else "Screenshot save failed."
                )
                postDoneNotification(
                    if (saved) "Screenshot saved (Pictures/MikaGameSpace)"
                    else "Screenshot save failed"
                )
                mainHandler.post { cleanupAndStop() }
            }
        }, 550L)
    }

    private fun startRecording(resultCode: Int, data: Intent) {
        stopWatcherInternal()
        releaseResources()
        val mpm = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val projection = runCatching { mpm.getMediaProjection(resultCode, data) }.getOrNull()
        if (projection == null) {
            repo.setLatestCaptureNotice("Could not start recording.")
            cleanupAndStop()
            return
        }
        mediaProjection = projection
        projection.registerCallback(projectionCallback, mainHandler)

        val (rawW, rawH, dpi) = currentMetrics()
        val optProfile = com.mika.gamespace.data.MikaAutoOptimizer.profile(this)

        val uriAndPfd = createVideoOutput()
        if (uriAndPfd == null) {
            repo.setLatestCaptureNotice("Could not create video file.")
            cleanupAndStop()
            return
        }
        outputUri = uriAndPfd.first
        outputPfd = uriAndPfd.second

        fun tryStartEncoder(maxLong: Int, fps: Int, bitrateBps: Int): Boolean {
            val scale = if (maxOf(rawW, rawH) > maxLong) maxLong.toFloat() / maxOf(rawW, rawH) else 1f
            val width = ((rawW * scale).toInt() and 1.inv()).coerceAtLeast(360)
            val height = ((rawH * scale).toInt() and 1.inv()).coerceAtLeast(360)
            val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(this)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            val started = runCatching {
                recorder.setVideoSource(MediaRecorder.VideoSource.SURFACE)
                recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                recorder.setVideoEncoder(MediaRecorder.VideoEncoder.H264)
                recorder.setVideoSize(width, height)
                recorder.setVideoFrameRate(fps)
                recorder.setVideoEncodingBitRate(bitrateBps)
                val fd = outputPfd?.fileDescriptor
                    ?: error("Recording output file descriptor unavailable")
                recorder.setOutputFile(fd)
                recorder.prepare()

                virtualDisplay = projection.createVirtualDisplay(
                    "MikaRecording",
                    width,
                    height,
                    dpi,
                    DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                    recorder.surface,
                    null,
                    mainHandler
                )
                recorder.start()
                mediaRecorder = recorder
                true
            }.getOrDefault(false)
            if (!started) {
                runCatching { virtualDisplay?.release() }
                virtualDisplay = null
                runCatching { recorder.reset() }
                runCatching { recorder.release() }
            }
            return started
        }

        var ok = tryStartEncoder(
            maxLong = optProfile.recordMaxLongEdge,
            fps = optProfile.recordFps,
            bitrateBps = optProfile.recordBitrateBps
        )
        var usedFallback = false
        if (!ok) {
            // Auto-optimize fallback for older/picky SoC H.264 encoders: 720px max edge, 24fps, 2.5Mbps
            ok = tryStartEncoder(maxLong = 720, fps = 24, bitrateBps = 2_500_000)
            usedFallback = ok
            if (ok) {
                com.mika.gamespace.data.MikaAutoOptimizer.recordRuntimeFallback(
                    "video_encoder",
                    "Auto-switched to safe 720p/24fps encoder profile for this SoC."
                )
            } else {
                com.mika.gamespace.data.MikaAutoOptimizer.recordRuntimeFallback(
                    "video_encoder",
                    "Hardware H.264 recording unsupported on this device."
                )
            }
        }

        if (ok) {
            isRecordingActive = true
            repo.setScreenRecording(true)
            repo.setLatestCaptureNotice(
                if (usedFallback) "Recording started (auto-tuned safe 720p/24fps mode)."
                else "Recording started (video only)."
            )
        } else {
            cleanupPendingVideo()
            repo.setLatestCaptureNotice("Screen recording failed to start on this device.")
            cleanupAndStop()
        }
    }

    private fun stopRecordingAndSave(message: String) {
        if (!isRecordingActive) {
            cleanupAndStop()
            return
        }
        isRecordingActive = false
        repo.setScreenRecording(false)

        val stoppedCleanly = runCatching {
            mediaRecorder?.stop()
            true
        }.getOrDefault(false)
        runCatching { mediaRecorder?.reset() }
        runCatching { mediaRecorder?.release() }
        mediaRecorder = null

        runCatching { outputPfd?.close() }
        outputPfd = null

        val uri = outputUri
        outputUri = null
        val legacyFile = legacyVideoFile
        legacyVideoFile = null
        if (uri != null) {
            if (stoppedCleanly) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }
                    runCatching { contentResolver.update(uri, values, null, null) }
                } else if (legacyFile != null) {
                    android.media.MediaScannerConnection.scanFile(
                        this,
                        arrayOf(legacyFile.absolutePath),
                        arrayOf("video/mp4"),
                        null
                    )
                }
                repo.setLatestCaptureNotice(message)
                postDoneNotification(message)
            } else {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    runCatching { contentResolver.delete(uri, null, null) }
                } else {
                    runCatching { legacyFile?.delete() }
                }
                repo.setLatestCaptureNotice("Recording too short or failed.")
            }
        }
        cleanupAndStop()
    }

    private fun saveBitmapToMediaStore(bitmap: Bitmap): Boolean {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, "Mika_$stamp.png")
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/MikaGameSpace")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: return false
            val ok = runCatching {
                contentResolver.openOutputStream(uri)?.use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                } ?: false
            }.getOrDefault(false)
            if (ok) {
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                runCatching { contentResolver.update(uri, values, null, null) }
            } else {
                runCatching { contentResolver.delete(uri, null, null) }
            }
            return ok
        } else {
            if (androidx.core.content.ContextCompat.checkSelfPermission(
                    this,
                    android.Manifest.permission.WRITE_EXTERNAL_STORAGE
                ) != android.content.pm.PackageManager.PERMISSION_GRANTED
            ) {
                repo.setLatestCaptureNotice("Storage permission required on Android 8/9 to save screenshots.")
                return false
            }
            @Suppress("DEPRECATION")
            val dir = java.io.File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                "MikaGameSpace"
            )
            if (!dir.exists() && !dir.mkdirs()) return false
            val outFile = java.io.File(dir, "Mika_$stamp.png")
            val ok = runCatching {
                java.io.FileOutputStream(outFile).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
            }.getOrDefault(false)
            if (ok) {
                android.media.MediaScannerConnection.scanFile(
                    this,
                    arrayOf(outFile.absolutePath),
                    arrayOf("image/png"),
                    null
                )
            } else {
                runCatching { outFile.delete() }
            }
            return ok
        }
    }

    private fun createVideoOutput(): Pair<Uri, ParcelFileDescriptor>? {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, "Mika_$stamp.mp4")
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/MikaGameSpace")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val uri = contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: return null
            val pfd = runCatching { contentResolver.openFileDescriptor(uri, "w") }.getOrNull()
            if (pfd == null) {
                runCatching { contentResolver.delete(uri, null, null) }
                return null
            }
            return uri to pfd
        } else {
            if (androidx.core.content.ContextCompat.checkSelfPermission(
                    this,
                    android.Manifest.permission.WRITE_EXTERNAL_STORAGE
                ) != android.content.pm.PackageManager.PERMISSION_GRANTED
            ) {
                repo.setLatestCaptureNotice("Storage permission required on Android 8/9 to record video.")
                return null
            }
            @Suppress("DEPRECATION")
            val dir = java.io.File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES),
                "MikaGameSpace"
            )
            if (!dir.exists() && !dir.mkdirs()) return null
            val outFile = java.io.File(dir, "Mika_$stamp.mp4")
            val pfd = runCatching {
                ParcelFileDescriptor.open(
                    outFile,
                    ParcelFileDescriptor.MODE_CREATE or ParcelFileDescriptor.MODE_READ_WRITE
                )
            }.getOrNull() ?: return null
            legacyVideoFile = outFile
            return Uri.fromFile(outFile) to pfd
        }
    }

    private fun cleanupPendingVideo() {
        runCatching { outputPfd?.close() }
        outputPfd = null
        val legacy = legacyVideoFile
        legacyVideoFile = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            outputUri?.let { runCatching { contentResolver.delete(it, null, null) } }
        } else {
            runCatching { legacy?.delete() }
        }
        outputUri = null
    }

    private fun releaseResources() {
        mainHandler.removeCallbacksAndMessages(null)
        runCatching { virtualDisplay?.release() }
        virtualDisplay = null
        runCatching { imageReader?.close() }
        imageReader = null
        runCatching { mediaRecorder?.release() }
        mediaRecorder = null
        runCatching { outputPfd?.close() }
        outputPfd = null
        mediaProjection?.let {
            runCatching { it.unregisterCallback(projectionCallback) }
            runCatching { it.stop() }
        }
        mediaProjection = null
    }

    private fun cleanupAndStop() {
        releaseResources()
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        stopSelf()
    }

    private fun currentMetrics(): Triple<Int, Int, Int> {
        val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val dm = DisplayMetrics()
        @Suppress("DEPRECATION")
        wm.defaultDisplay.getRealMetrics(dm)
        return Triple(dm.widthPixels.coerceAtLeast(360), dm.heightPixels.coerceAtLeast(360), dm.densityDpi)
    }

    private fun getParcelableIntent(intent: Intent): Intent? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(EXTRA_DATA, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(EXTRA_DATA)
        }
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val ch = NotificationChannel(
                CHANNEL_ID,
                "Screen Capture & Recording",
                NotificationManager.IMPORTANCE_LOW
            ).apply { setShowBadge(false) }
            nm.createNotificationChannel(ch)
        }
    }

    private fun buildNotification(
        text: String,
        isRecording: Boolean,
        isCommentary: Boolean = false,
        isWatcher: Boolean = false
    ): Notification {
        val openApp = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .setContentTitle("Mika Game Space")
            .setContentText(text)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(openApp)

        if (isRecording) {
            val stopIntent = PendingIntent.getService(
                this,
                1,
                Intent(this, ScreenCaptureService::class.java).apply { action = ACTION_STOP_RECORDING },
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            builder.addAction(0, "Stop Recording", stopIntent)
        } else if (isWatcher) {
            val stopIntent = PendingIntent.getService(
                this,
                3,
                Intent(this, ScreenCaptureService::class.java).apply { action = ACTION_STOP_WATCHER },
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            builder.addAction(0, "Stop Watcher", stopIntent)
        } else if (isCommentary) {
            val stopIntent = PendingIntent.getService(
                this,
                2,
                Intent(this, ScreenCaptureService::class.java).apply { action = ACTION_STOP_COMMENTARY },
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            builder.addAction(0, "Stop Commentary", stopIntent)
        }
        return builder.build()
    }

    private fun postDoneNotification(text: String) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val notif = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_gallery)
            .setContentTitle("Mika Game Space")
            .setContentText(text)
            .setAutoCancel(true)
            .build()
        runCatching { nm.notify(DONE_NOTIF_ID, notif) }
    }

    companion object {
        const val ACTION_SCREENSHOT = "com.mika.gamespace.capture.SCREENSHOT"
        const val ACTION_START_RECORDING = "com.mika.gamespace.capture.START_RECORDING"
        const val ACTION_STOP_RECORDING = "com.mika.gamespace.capture.STOP_RECORDING"
        const val ACTION_START_COMMENTARY = "com.mika.gamespace.capture.START_COMMENTARY"
        const val ACTION_STOP_COMMENTARY = "com.mika.gamespace.capture.STOP_COMMENTARY"
        const val ACTION_START_WATCHER = "com.mika.gamespace.capture.START_WATCHER"
        const val ACTION_STOP_WATCHER = "com.mika.gamespace.capture.STOP_WATCHER"

        const val EXTRA_RESULT_CODE = "extra_result_code"
        const val EXTRA_DATA = "extra_data"

        private const val CHANNEL_ID = "mika_capture_channel"
        private const val NOTIF_ID = 3001
        private const val DONE_NOTIF_ID = 3002

        fun startScreenshot(context: Context, resultCode: Int, data: Intent) {
            val intent = Intent(context, ScreenCaptureService::class.java).apply {
                action = ACTION_SCREENSHOT
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_DATA, data)
            }
            startCompat(context, intent)
        }

        fun startRecording(context: Context, resultCode: Int, data: Intent) {
            val intent = Intent(context, ScreenCaptureService::class.java).apply {
                action = ACTION_START_RECORDING
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_DATA, data)
            }
            startCompat(context, intent)
        }

        fun stopRecording(context: Context) {
            val intent = Intent(context, ScreenCaptureService::class.java).apply {
                action = ACTION_STOP_RECORDING
            }
            runCatching { context.startService(intent) }
        }

        fun startWatcher(context: Context, resultCode: Int, data: Intent) {
            val intent = Intent(context, ScreenCaptureService::class.java).apply {
                action = ACTION_START_WATCHER
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_DATA, data)
            }
            startCompat(context, intent)
        }

        fun stopWatcher(context: Context) {
            val intent = Intent(context, ScreenCaptureService::class.java).apply {
                action = ACTION_STOP_WATCHER
            }
            runCatching { context.startService(intent) }
        }

        fun startCommentary(context: Context, resultCode: Int, data: Intent) {
            val intent = Intent(context, ScreenCaptureService::class.java).apply {
                action = ACTION_START_COMMENTARY
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_DATA, data)
            }
            startCompat(context, intent)
        }

        fun stopCommentary(context: Context) {
            val intent = Intent(context, ScreenCaptureService::class.java).apply {
                action = ACTION_STOP_COMMENTARY
            }
            runCatching { context.startService(intent) }
        }

        private fun startCompat(context: Context, intent: Intent) {
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            }
        }
    }
}
