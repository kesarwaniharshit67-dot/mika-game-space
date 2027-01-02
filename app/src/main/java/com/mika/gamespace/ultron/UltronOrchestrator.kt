package com.mika.gamespace.ultron

import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicBoolean

/**
 * UltronOrchestrator — Poori Mika Game Space app ka central execution bridge.
 *
 * Flow:
 *   DeviceSensorBridge -> MikaBrain.tick(PhoneState) -> ControlFrame -> Subsystems (speech gated by MikaBrain.shouldSpeak)
 *
 * Features:
 *  - Adaptive loop: 0 wakeups when screen is off, 5s idle, 1s in-game/Studio (zero-allocation steady state).
 *  - Edge-triggered system profile apply/restore (DND, Call Silencer, Brightness Lock, Keep Screen On).
 *  - Strict low-end RAM 3D WebView lifecycle: SUBTITLE_ONLY / targetFps==0 par WebView poora destroy.
 *  - Strict Privacy Gate: added game ke bahar aate hi OCR, capture, aur NetGuard VPN band.
 *  - Atomic Compose MVI UiState (`StateFlow<UltronUiState>`) for zero-jank glass UI & HUD badges.
 */
class UltronOrchestrator(
    context: Context,
    private val scope: CoroutineScope,
    val brain: MikaBrain,
    val sensorBridge: DeviceSensorBridge,
    private val systemAdapter: SystemProfileAdapter,
    private val netGuardAdapter: NetGuardAdapter,
    private val overlayAdapter: FloatingOverlayAdapter,
    private val watcherAdapter: ScreenWatcherAdapter,
    private val voiceAdapter: VoiceAdapter
) {
    val engine: UltronEngine
        get() = brain.core
    // =========================================================================
    // SUBSYSTEM INTERFACES (Wire your existing Mika Game Space controllers here)
    // =========================================================================

    interface SystemProfileAdapter {
        fun applyGameProfile(
            dnd: Boolean,
            callSilencer: Boolean,
            brightnessLock: Boolean,
            keepScreenOn: Boolean
        )
        fun restorePreviousSettings()
    }

    interface NetGuardAdapter {
        fun startAllowingGameOnly(gamePackage: String)
        fun stopNetGuard()
    }

    interface FloatingOverlayAdapter {
        fun hideAndDestroy3dWebView()
        fun switchToSubtitleOnlyMode()
        fun showFloating3d(targetFps: Int)
        fun updateBadgeTemperature(tempC: Float)
        fun showCompactSubtitle(text: String, durationMs: Long)
        fun triggerAvatarReaction(reaction: UltronEngine.AvatarReaction)
    }

    interface ScreenWatcherAdapter {
        fun updateCapturePolicy(
            allowCapture: Boolean,
            ocrIntervalMs: Long,
            allowAiVisionNow: Boolean,
            activeAiModel: String
        )
    }

    interface VoiceAdapter {
        fun isSpeakingNow(): Boolean
        fun stopImmediately()
        fun speak(
            command: UltronEngine.SpeechCommand,
            personality: UltronEngine.Personality
        )
    }

    // =========================================================================
    // IMMUTABLE MVI STATE FOR COMPOSE UI (collectAsStateWithLifecycle())
    // =========================================================================

    @Immutable
    data class UltronUiState(
        val isRunning: Boolean = false,
        val inGame: Boolean = false,
        val activeGamePackage: String? = null,
        val renderMode: UltronEngine.RenderMode = UltronEngine.RenderMode.OFF,
        val targetFps: Int = 0,
        val useGpuBlur: Boolean = true,
        val allowScreenCapture: Boolean = false,
        val netGuardVpnActive: Boolean = false,
        val activeAiModel: String = "gemini-3.5-flash-lite",
        val ramEmergency: Boolean = false,
        val heatEmergency: Boolean = false,
        val tempC: Float = 34.0f,
        val freeRamMb: Long = 1000L,
        val batteryPct: Int = 100,
        val pingMs: Int = -1,
        val screenHz: Int = 90,
        val lastSubtitle: String? = null
    )

    private val appContext = context.applicationContext
    private val _uiState = MutableStateFlow(UltronUiState())
    val uiState: StateFlow<UltronUiState> = _uiState.asStateFlow()

    // Live user/app runtime flags
    @Volatile var inMikaStudio: Boolean = false
    @Volatile var fightingNow: Boolean = false
    @Volatile var userWants3d: Boolean = false
    @Volatile var userWantsNetGuard: Boolean = false
    @Volatile var userStudioFps: Int = 60
    @Volatile var gameMode: UltronEngine.GameMode = UltronEngine.GameMode.BALANCED

    private val running = AtomicBoolean(false)
    private var loopJob: Job? = null
    private var wakeObserverJob: Job? = null
    private val wakeChannel = Channel<Unit>(Channel.CONFLATED)

    // Diff caches to avoid redundant Android Binder/WindowManager calls
    private var lastRenderMode: UltronEngine.RenderMode? = null
    private var lastTargetFps: Int = -1
    private var lastNetGuardActive: Boolean = false
    private var lastNetGuardPkg: String? = null
    private var lastCaptureAllowed: Boolean? = null
    private var lastOcrInterval: Long = -1L
    private var lastBadgeTempC: Float = Float.NaN

    fun requestTickNow() {
        wakeChannel.trySend(Unit)
    }

    fun start() {
        if (!running.compareAndSet(false, true)) return
        sensorBridge.start()
        _uiState.update { it.copy(isRunning = true) }

        wakeObserverJob = scope.launch(Dispatchers.Default) {
            sensorBridge.telemetry
                .map { it.inAddedGame }
                .distinctUntilChanged()
                .collect { wakeChannel.trySend(Unit) }
        }

        loopJob = scope.launch(Dispatchers.Default) {
            while (isActive) {
                if (!sensorBridge.screenOnFlow.value && !inMikaStudio) {
                    // Run one shutdown frame so 3D WebView/NetGuard/capture stop cleanly, then sleep until screen ON.
                    executeSingleTick()
                    sensorBridge.screenOnFlow.first { it }
                    continue
                }
                executeSingleTick()
                val active = sensorBridge.telemetry.value.inAddedGame || inMikaStudio
                withTimeoutOrNull(if (active) 1_000L else 5_000L) {
                    wakeChannel.receive()
                }
            }
        }
    }

    fun stop() {
        if (!running.compareAndSet(true, false)) return
        wakeObserverJob?.cancel()
        wakeObserverJob = null
        loopJob?.cancel()
        loopJob = null
        sensorBridge.stop()

        val cleanup = {
            if (lastNetGuardActive) {
                runCatching { netGuardAdapter.stopNetGuard() }
                lastNetGuardActive = false
            }
            runCatching { watcherAdapter.updateCapturePolicy(false, 0L, false, engine.activeModel) }
            runCatching { overlayAdapter.hideAndDestroy3dWebView() }
            runCatching { systemAdapter.restorePreviousSettings() }
            resetDiffCaches()
            _uiState.update { it.copy(isRunning = false, renderMode = UltronEngine.RenderMode.OFF) }
        }
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
            cleanup()
        } else {
            scope.launch(Dispatchers.Main.immediate) { cleanup() }
        }
    }

    // --- External Event Hooks (CallService, OCR, AI Vision, User Actions) ---

    fun onIncomingCall(callerDisplayName: String?) {
        brain.apex.onRinging(callerDisplayName, SystemClock.elapsedRealtime())
    }

    fun onOcrBannerText(croppedBannerText: String): UltronEngine.Event? {
        return engine.ingestOcrText(croppedBannerText, SystemClock.elapsedRealtime())
    }

    fun onManualEvent(event: UltronEngine.Event, payload: String? = null) {
        engine.offer(event, SystemClock.elapsedRealtime(), payload)
    }

    fun onAiVisionDispatched() {
        engine.markAiVisionDispatched(SystemClock.elapsedRealtime())
    }

    fun onAiVisionSuccess(shortHinglishTip: String?) {
        val now = SystemClock.elapsedRealtime()
        engine.reportAiSuccess(now)
        if (!shortHinglishTip.isNullOrBlank() && !shortHinglishTip.equals("SKIP", ignoreCase = true)) {
            engine.offer(UltronEngine.Event.TIP, now, shortHinglishTip.trim())
        }
    }

    /** Silent failure handler: never dumps raw HTTP 503/429 errors onto the game HUD. */
    fun onAiVisionFailure(httpCode: Int): Long {
        return engine.reportAiFailure(httpCode, SystemClock.elapsedRealtime())
    }

    // --- Core 500ms Tick Execution ---

    private suspend fun executeSingleTick() {
        if (!running.get()) return
        val state = sensorBridge.buildPhoneState(
            inMikaStudio = inMikaStudio,
            speaking = voiceAdapter.isSpeakingNow(),
            fighting = fightingNow,
            userWants3d = userWants3d,
            userWantsNetGuard = userWantsNetGuard,
            userStudioFps = userStudioFps,
            gameMode = gameMode
        )

        val frame = brain.tick(state)
        val snap = sensorBridge.telemetry.value
        if (lastBadgeTempC.isNaN() || kotlin.math.abs(snap.tempC - lastBadgeTempC) >= 0.5f) {
            lastBadgeTempC = snap.tempC
            overlayAdapter.updateBadgeTemperature(snap.tempC)
        }

        // Apply Android UI / Service side-effects safely on Main dispatcher only when needed
        val needsRenderUpdate = (frame.renderMode != lastRenderMode) || (frame.targetFps != lastTargetFps)
        val desiredNetGuard = frame.netGuardVpnActive && !state.activeGamePackage.isNullOrBlank()
        val needsNetGuardUpdate = (desiredNetGuard != lastNetGuardActive) ||
            (desiredNetGuard && state.activeGamePackage != lastNetGuardPkg)
        val needsWatcherUpdate = (frame.allowScreenCapture != lastCaptureAllowed) ||
            (frame.ocrIntervalMs != lastOcrInterval) ||
            frame.allowAiVisionNow

        if (frame.enterGameProfile || frame.restoreSystemState || needsRenderUpdate ||
            needsNetGuardUpdate || needsWatcherUpdate || frame.speech != null
        ) {
            withContext(Dispatchers.Main.immediate) {
                applyControlFrameOnMain(
                    frame = frame,
                    activeGamePkg = state.activeGamePackage,
                    needsRenderUpdate = needsRenderUpdate,
                    desiredNetGuard = desiredNetGuard,
                    needsNetGuardUpdate = needsNetGuardUpdate,
                    needsWatcherUpdate = needsWatcherUpdate
                )
            }
        }

        // Atomic MVI state update for Compose screens & stats pills
        _uiState.update { cur ->
            cur.copy(
                inGame = state.inGame,
                activeGamePackage = state.activeGamePackage,
                renderMode = frame.renderMode,
                targetFps = frame.targetFps,
                useGpuBlur = frame.useGpuBlur,
                allowScreenCapture = frame.allowScreenCapture,
                netGuardVpnActive = desiredNetGuard,
                activeAiModel = frame.activeAiModel,
                ramEmergency = frame.ramEmergency,
                heatEmergency = frame.heatEmergency,
                tempC = snap.tempC,
                freeRamMb = snap.freeRamMb,
                batteryPct = snap.batteryPct,
                pingMs = snap.pingMs,
                screenHz = snap.screenHz,
                lastSubtitle = frame.speech?.spokenText ?: cur.lastSubtitle
            )
        }
    }

    private fun applyControlFrameOnMain(
        frame: UltronEngine.ControlFrame,
        activeGamePkg: String?,
        needsRenderUpdate: Boolean,
        desiredNetGuard: Boolean,
        needsNetGuardUpdate: Boolean,
        needsWatcherUpdate: Boolean
    ) {
        if (!running.get()) return
        // 1. System Game Profile Auto-Apply / Auto-Restore
        if (frame.enterGameProfile) {
            runCatching {
                systemAdapter.applyGameProfile(
                    dnd = frame.dndActive,
                    callSilencer = frame.callSilencerActive,
                    brightnessLock = frame.brightnessLockActive,
                    keepScreenOn = frame.keepScreenOn
                )
            }
        } else if (frame.restoreSystemState) {
            runCatching { systemAdapter.restorePreviousSettings() }
        }

        // 2. Local VpnService Net Guard (zero-root background traffic blocker)
        if (needsNetGuardUpdate) {
            lastNetGuardActive = desiredNetGuard
            lastNetGuardPkg = if (desiredNetGuard) activeGamePkg else null
            runCatching {
                if (desiredNetGuard && !activeGamePkg.isNullOrBlank()) {
                    netGuardAdapter.startAllowingGameOnly(activeGamePkg)
                } else {
                    netGuardAdapter.stopNetGuard()
                }
            }
        }

        // 3. 3D Mika WebView Lifecycle (0 FPS / SUBTITLE_ONLY -> destroy WebView for low-RAM safety)
        if (needsRenderUpdate) {
            lastRenderMode = frame.renderMode
            lastTargetFps = frame.targetFps
            runCatching {
                when (frame.renderMode) {
                    UltronEngine.RenderMode.OFF,
                    UltronEngine.RenderMode.PAUSED_IN_STUDIO -> overlayAdapter.hideAndDestroy3dWebView()
                    UltronEngine.RenderMode.SUBTITLE_ONLY -> overlayAdapter.switchToSubtitleOnlyMode()
                    UltronEngine.RenderMode.GAME_3D_15FPS,
                    UltronEngine.RenderMode.GAME_3D_20FPS -> overlayAdapter.showFloating3d(frame.targetFps)
                    UltronEngine.RenderMode.STUDIO_3D_FULL -> Unit
                }
            }
        }

        // 4. Privacy-Gated Screen Watcher, Cropped OCR & AI Vision Budget
        if (needsWatcherUpdate) {
            lastCaptureAllowed = frame.allowScreenCapture
            lastOcrInterval = frame.ocrIntervalMs
            runCatching {
                watcherAdapter.updateCapturePolicy(
                    allowCapture = frame.allowScreenCapture,
                    ocrIntervalMs = frame.ocrIntervalMs,
                    allowAiVisionNow = frame.allowAiVisionNow,
                    activeAiModel = frame.activeAiModel
                )
            }
        }

        // 5. Speech, Compact Subtitle, 3D Reaction & Haptics (STRICTLY gated by MikaBrain)
        frame.speech?.let { cmd ->
            if (brain.shouldSpeak(cmd, SystemClock.elapsedRealtime())) {
                if (cmd.interrupt) {
                    runCatching { voiceAdapter.stopImmediately() }
                }
                runCatching { overlayAdapter.triggerAvatarReaction(cmd.reaction) }
                runCatching { overlayAdapter.showCompactSubtitle(cmd.spokenText, cmd.subtitleDurationMs) }
                playHaptic(cmd.haptic)
                runCatching { voiceAdapter.speak(cmd, engine.personality) }
            }
        }
    }

    private fun playHaptic(pattern: UltronEngine.HapticPattern) {
        if (pattern == UltronEngine.HapticPattern.NONE) return
        runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val mgr = appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                mgr.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                appContext.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            if (!vibrator.hasVibrator()) return

            val effect = when (pattern) {
                UltronEngine.HapticPattern.LIGHT ->
                    VibrationEffect.createOneShot(25L, 90)
                UltronEngine.HapticPattern.DOUBLE_TAP ->
                    VibrationEffect.createWaveform(longArrayOf(0L, 30L, 50L, 40L), intArrayOf(0, 140, 0, 180), -1)
                UltronEngine.HapticPattern.WARNING ->
                    VibrationEffect.createWaveform(longArrayOf(0L, 60L, 70L, 60L), intArrayOf(0, 210, 0, 210), -1)
                UltronEngine.HapticPattern.NONE -> return
            }
            vibrator.vibrate(effect)
        }
    }

    private fun resetDiffCaches() {
        lastRenderMode = null
        lastTargetFps = -1
        lastNetGuardActive = false
        lastNetGuardPkg = null
        lastCaptureAllowed = null
        lastOcrInterval = -1L
        lastBadgeTempC = Float.NaN
    }
}
