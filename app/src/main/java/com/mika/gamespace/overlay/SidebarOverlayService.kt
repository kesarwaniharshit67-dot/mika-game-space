package com.mika.gamespace.overlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.mika.gamespace.MainActivity
import com.mika.gamespace.capture.ScreenCaptureActivity
import com.mika.gamespace.capture.ScreenCaptureService
import com.mika.gamespace.data.AppLibraryLoader
import com.mika.gamespace.data.GameSpaceRepository
import com.mika.gamespace.data.GameTimersManager
import com.mika.gamespace.data.PermissionHelper
import com.mika.gamespace.data.UsageStatsHelper
import com.mika.gamespace.focus.MikaCallPromptOverlay
import com.mika.gamespace.guard.StabilityGuard
import com.mika.gamespace.mika.MikaBubbleOverlay
import com.mika.gamespace.mika.MikaFloating3dOverlay
import com.mika.gamespace.mika.MikaMemoryStore
import com.mika.gamespace.profile.CleanupHelper
import com.mika.gamespace.profile.ProfileStateManager
import com.mika.gamespace.stats.DeviceStatsMonitor
import com.mika.gamespace.ui.sidebar.SidebarOverlayPanelContent
import com.mika.gamespace.ui.state.HandleSide
import com.mika.gamespace.ui.state.Phase1UiState
import com.mika.gamespace.ui.state.SidebarTabId
import com.mika.gamespace.ui.state.ToolTileId
import com.mika.gamespace.ui.theme.MikaMotion
import com.mika.gamespace.ui.theme.MikaTheme
import com.mika.gamespace.ui.theme.palette
import com.mika.gamespace.ui.theme.accentColor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.min

/**
 * Android 14 compliant `specialUse` foreground service hosting:
 * - Edge handle & MIKA BOOST side bar (TYPE_APPLICATION_OVERLAY)
 * - Mistouch Lock / Dimmed Touch-Protection Clock overlay
 * - Movable Mini Stats Pill overlay
 * - Floating Mika Bubble (default) or Optional 15 FPS 3D Mika (43°C auto-pause)
 * - Call Prompt ("Call uthaun?") manual Accept/Reject/Ignore overlay
 * - Mode Profile application & crash/reboot-safe restore
 * - Stability Guard 8s monitoring + Session Log saving
 */
class SidebarOverlayService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var repo: GameSpaceRepository
    private lateinit var statsMonitor: DeviceStatsMonitor
    private lateinit var stabilityGuard: StabilityGuard
    private lateinit var brain: com.mika.gamespace.ultron.MikaBrain
    private lateinit var voiceManager: com.mika.gamespace.ultron.MikaVoiceManager
    private lateinit var sensorBridge: com.mika.gamespace.ultron.DeviceSensorBridge
    private lateinit var orchestrator: com.mika.gamespace.ultron.UltronOrchestrator
    private lateinit var floatingMikaController: com.mika.gamespace.ultron.FloatingMikaController
    private var quickMenuView: android.widget.LinearLayout? = null
    private var callButtonsView: android.widget.LinearLayout? = null
    private var pttRecognizer: android.speech.SpeechRecognizer? = null
    private var mistouchOverlay: MistouchLockOverlay? = null
    private var screenFilterOverlay: ScreenFilterOverlay? = null
    private var mikaBubbleOverlay: MikaBubbleOverlay? = null
    private var mikaFloating3dOverlay: MikaFloating3dOverlay? = null
    private var miniStatsPillOverlay: MiniStatsPillOverlay? = null
    private var callPromptOverlay: MikaCallPromptOverlay? = null

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val persistScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var overlayView: ComposeView? = null
    private var lifecycleOwner: OverlayLifecycleOwner? = null
    private var watcherJob: Job? = null
    private var guardJob: Job? = null
    private var eliteLoopJob: Job? = null
    private var lastPreMatchPkg: String? = null
    private var lastPreMatchMs: Long = 0L

    private val isHandleVisible = MutableStateFlow(false)
    private val isPanelOpen = MutableStateFlow(false)
    private val shortcutIcons = MutableStateFlow<List<ImageBitmap?>>(listOf(null, null, null))
    private val playTimeMinutes = MutableStateFlow<Map<String, Int>?>(null)

    @Volatile private var manualGameLaunchPkg: String? = null
    @Volatile private var manualGraceUntilMs: Long = 0L

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        repo = GameSpaceRepository.get(this)
        statsMonitor = DeviceStatsMonitor.get(this)
        stabilityGuard = StabilityGuard(this)

        // Phase 1 & 2: single MikaBrain, single MikaVoiceManager, DeviceSensorBridge, FloatingMikaController, UltronOrchestrator
        brain = com.mika.gamespace.ultron.MikaRuntime.getBrain(this)
        voiceManager = com.mika.gamespace.ultron.MikaRuntime.getVoiceManager(this)
        sensorBridge = com.mika.gamespace.ultron.DeviceSensorBridge(this, serviceScope).apply {
            // Reuse DeviceStatsMonitor's live ping reading when panel is open (eliminates double TCP sockets)
            externalPingProvider = { statsMonitor.stats.value.pingMs }
        }
        com.mika.gamespace.ultron.MikaRuntime.sensorBridge = sensorBridge

        floatingMikaController = com.mika.gamespace.ultron.FloatingMikaController(
            context = this,
            onLongPressMenuRequested = { showMikaQuickMenu() },
            onMeasuredFpsChanged = { fps -> com.mika.gamespace.ultron.MikaRuntime.updateMeasuredFloat3dFps(fps) }
        )
        com.mika.gamespace.ultron.MikaRuntime.floatingMikaController = floatingMikaController
        com.mika.gamespace.ultron.MikaRuntime.speakingListener = { speaking ->
            floatingMikaController.setSpeakingLipSync(speaking)
        }
        com.mika.gamespace.ultron.MikaRuntime.panelOpenRequestListener = { open ->
            serviceScope.launch(Dispatchers.Main.immediate) {
                isPanelOpen.value = open
            }
        }
        com.mika.gamespace.ultron.MikaRuntime.openMainScreenListener = { extraKey ->
            serviceScope.launch(Dispatchers.Main.immediate) {
                isPanelOpen.value = false
                openMainActivity(extraKey)
            }
        }

        val initialMika = MikaMemoryStore.get(this).state.value
        floatingMikaController.setOutfit(initialMika.outfitIndex)
        floatingMikaController.setOverlaySize(overlaySizeForIndex(initialMika.floating3dSize))

        val systemAdapter = object : com.mika.gamespace.ultron.UltronOrchestrator.SystemProfileAdapter {
            override fun applyGameProfile(
                dnd: Boolean,
                callSilencer: Boolean,
                brightnessLock: Boolean,
                keepScreenOn: Boolean
            ) {
                val activePkg = repo.activeGamePackage.value ?: repo.state.value.selectedGamePackage
                val mode = repo.effectiveModeFor(activePkg)
                ProfileStateManager.applyModeForSession(this@SidebarOverlayService, mode)
            }

            override fun restorePreviousSettings() {
                ProfileStateManager.restorePreviousSettings(this@SidebarOverlayService)
            }
        }
        val netGuardAdapter = com.mika.gamespace.ultron.MikaNetGuardAdapter(this)
        val overlayAdapter = object : com.mika.gamespace.ultron.UltronOrchestrator.FloatingOverlayAdapter {
            override fun hideAndDestroy3dWebView() {
                dismissMikaQuickMenu()
                floatingMikaController.hideAndDestroy3dWebView()
            }
            override fun switchToSubtitleOnlyMode() {
                dismissMikaQuickMenu()
                floatingMikaController.switchToSubtitleOnlyMode()
            }
            override fun showFloating3d(targetFps: Int) {
                floatingMikaController.showFloating3d(targetFps)
            }
            override fun updateBadgeTemperature(tempC: Float) {
                floatingMikaController.updateBadgeTemperature(tempC)
            }
            override fun showCompactSubtitle(text: String, durationMs: Long) {
                com.mika.gamespace.ultron.MikaRuntime.setLastSubtitle(text)
                MikaMemoryStore.get(this@SidebarOverlayService).setLastReply(text)
                floatingMikaController.showCompactSubtitle(text, durationMs)
            }
            override fun triggerAvatarReaction(reaction: com.mika.gamespace.ultron.UltronEngine.AvatarReaction) {
                floatingMikaController.triggerAvatarReaction(reaction)
            }
        }
        val watcherAdapter = object : com.mika.gamespace.ultron.UltronOrchestrator.ScreenWatcherAdapter {
            override fun updateCapturePolicy(
                allowCapture: Boolean,
                ocrIntervalMs: Long,
                allowAiVisionNow: Boolean,
                activeAiModel: String
            ) {
                com.mika.gamespace.ultron.MikaRuntime.dispatchCapturePolicy(
                    allowCapture = allowCapture,
                    ocrIntervalMs = ocrIntervalMs,
                    allowAiVisionNow = allowAiVisionNow,
                    activeAiModel = activeAiModel
                )
            }
        }

        orchestrator = com.mika.gamespace.ultron.UltronOrchestrator(
            context = this,
            scope = serviceScope,
            brain = brain,
            sensorBridge = sensorBridge,
            systemAdapter = systemAdapter,
            netGuardAdapter = netGuardAdapter,
            overlayAdapter = overlayAdapter,
            watcherAdapter = watcherAdapter,
            voiceAdapter = voiceManager
        )
        orchestrator.userWants3d = initialMika.floating3dEnabled
        orchestrator.userWantsNetGuard = repo.state.value.netGuardEnabled
        orchestrator.userStudioFps = initialMika.studioFps
        com.mika.gamespace.ultron.MikaRuntime.orchestrator = orchestrator
        sensorBridge.setAutoOpenEnabled(repo.state.value.autoOpenInGames)
        sensorBridge.setAddedGamePackages(repo.state.value.games.map { it.packageName }.toSet())
        orchestrator.start()
        startEliteSupervisorLoop()

        mistouchOverlay = MistouchLockOverlay(this, windowManager) {
            repo.setMistouchLock(false)
            if (repo.state.value.championshipModeActive) {
                repo.setChampionshipMode(false)
            }
            updateMistouchOverlay()
        }
        screenFilterOverlay = ScreenFilterOverlay(this, windowManager)
        // Retired from active gameplay overlay (kept for zero-deletion policy):
        mikaBubbleOverlay = MikaBubbleOverlay(this, windowManager) {
            MikaMemoryStore.get(this).setBubbleEnabled(false)
            mikaBubbleOverlay?.hide()
        }
        mikaFloating3dOverlay = MikaFloating3dOverlay(
            context = this,
            windowManager = windowManager,
            onSwitchToBubble = {
                MikaMemoryStore.get(this).setFloating3dEnabled(false)
                mikaFloating3dOverlay?.hide()
            },
            onDismissRequested = {
                MikaMemoryStore.get(this).setFloating3dEnabled(false)
                mikaFloating3dOverlay?.hide()
            }
        )
        miniStatsPillOverlay = MiniStatsPillOverlay(this, windowManager) {
            repo.setStatsPillEnabled(false)
            miniStatsPillOverlay?.hide()
        }
        callPromptOverlay = MikaCallPromptOverlay(this, windowManager).apply {
            startObserving()
        }

        createNotificationChannel()
        repo.setOverlayRunning(true)

        serviceScope.launch {
            MikaMemoryStore.get(this@SidebarOverlayService).state
                .map { Triple(it.voiceEnabled, it.voiceSpeed, it.voicePitch) to it.preferCloudVoice }
                .distinctUntilChanged()
                .collect {
                    com.mika.gamespace.ultron.MikaRuntime.syncVoiceSettings(this@SidebarOverlayService)
                }
        }
        serviceScope.launch {
            MikaMemoryStore.get(this@SidebarOverlayService).state
                .map {
                    listOf(
                        it.bubbleEnabled,
                        it.floating3dEnabled,
                        it.floating3dSize,
                        it.outfitIndex,
                        it.studioFps
                    )
                }
                .distinctUntilChanged()
                .collect {
                    val mikaState = MikaMemoryStore.get(this@SidebarOverlayService).state.value
                    orchestrator.userWants3d = mikaState.floating3dEnabled
                    orchestrator.userStudioFps = mikaState.studioFps
                    floatingMikaController.setOutfit(mikaState.outfitIndex)
                    floatingMikaController.setOverlaySize(overlaySizeForIndex(mikaState.floating3dSize))
                    syncMikaOverlays(mikaState.bubbleEnabled, mikaState.floating3dEnabled, mikaState.floating3dSize)
                }
        }
        serviceScope.launch {
            com.mika.gamespace.ultron.MikaRuntime.activeGameCallRinging.collect { ringing ->
                val now = android.os.SystemClock.elapsedRealtime()
                if (ringing && brain.apex.isRinging(now) && PermissionHelper.hasOverlayPermission(this@SidebarOverlayService)) {
                    showCompactCallButtons()
                } else {
                    dismissCompactCallButtons()
                }
            }
        }
        serviceScope.launch {
            repo.state
                .map { it.games.map { g -> g.packageName }.toSet() }
                .distinctUntilChanged()
                .collect { gamePkgs -> sensorBridge.setAddedGamePackages(gamePkgs) }
        }
        serviceScope.launch {
            repo.state
                .map { it.netGuardEnabled }
                .distinctUntilChanged()
                .collect { enabled -> orchestrator.userWantsNetGuard = enabled }
        }
        serviceScope.launch {
            repo.state
                .map { it.autoOpenInGames }
                .distinctUntilChanged()
                .collect { enabled -> sensorBridge.setAutoOpenEnabled(enabled) }
        }
        serviceScope.launch {
            repo.state
                .map { Triple(it.handleSide, it.handleSizeFraction, it.handleOpacity) }
                .distinctUntilChanged()
                .collect { updateOverlayLayout() }
        }
        serviceScope.launch {
            repo.state
                .map { it.mistouchLockEnabled }
                .distinctUntilChanged()
                .collect { updateMistouchOverlay() }
        }
        serviceScope.launch {
            repo.state
                .map { it.statsPillEnabled }
                .distinctUntilChanged()
                .collect { updateStatsPillOverlay() }
        }
        serviceScope.launch {
            repo.state
                .map { Triple(it.screenFilterPreset, it.screenFilterStrength, it.screenDimLevel) to it.perGameFilters }
                .distinctUntilChanged()
                .collect { updateScreenFilterOverlay() }
        }
        serviceScope.launch {
            repo.activeGamePackage
                .collect { updateScreenFilterOverlay() }
        }
        serviceScope.launch {
            repo.state
                .map { it.shortcutPackages }
                .distinctUntilChanged()
                .collect { pkgs -> refreshShortcutIcons(pkgs) }
        }
        serviceScope.launch {
            isHandleVisible.collect { visible ->
                if (visible && PermissionHelper.hasOverlayPermission(this@SidebarOverlayService)) {
                    ensureOverlayAttached()
                    updateOverlayLayout()
                    updateScreenFilterOverlay()
                    updateMistouchOverlay()
                    updateStatsPillOverlay()
                } else {
                    isPanelOpen.value = false
                    mistouchOverlay?.hide()
                    screenFilterOverlay?.hide()
                    detachOverlay()
                }
            }
        }
        serviceScope.launch {
            isPanelOpen.collect { open ->
                updateOverlayLayout()
                sensorBridge.setPingPolicy(
                    enabled = repo.state.value.livePingEnabled,
                    forceWhilePanelOpen = open
                )
                if (open) {
                    statsMonitor.acquire(STATS_PANEL_CLIENT_ID, includePing = true)
                    statsMonitor.setPingFast(true)
                    statsMonitor.setPingActive(true)
                    statsMonitor.refreshNow()
                    refreshPlayTime()
                } else {
                    statsMonitor.setPingFast(false)
                    statsMonitor.setPingActive(false)
                    statsMonitor.release(STATS_PANEL_CLIENT_ID)
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForegroundSafely("Ready for your games")

        when (intent?.action) {
            ACTION_STOP -> {
                stopSessionAndRestore()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_HIDE_HANDLE -> {
                stopSessionAndRestore()
                manualGameLaunchPkg = null
                isPanelOpen.value = false
                isHandleVisible.value = false
            }
            ACTION_LAUNCH_GAME -> {
                val pkg = intent.getStringExtra(EXTRA_GAME_PACKAGE)
                if (!pkg.isNullOrBlank()) {
                    manualGameLaunchPkg = pkg
                    manualGraceUntilMs = System.currentTimeMillis() + 6_000L
                    sensorBridge.notifyManualGameLaunch(pkg)
                    orchestrator.requestTickNow()
                    beginGameSession(pkg)
                    if (PermissionHelper.hasOverlayPermission(this)) {
                        isHandleVisible.value = true
                        startForegroundSafely("MIKA BOOST active")
                    }
                    ensureWatcherRunning()
                }
            }
            ACTION_SHOW_HANDLE -> {
                if (PermissionHelper.hasOverlayPermission(this)) {
                    manualGameLaunchPkg = null
                    isHandleVisible.value = true
                    val selected = repo.state.value.selectedGamePackage ?: packageName
                    val mode = repo.effectiveModeFor(selected)
                    ProfileStateManager.applyModeForSession(this, mode)
                    startForegroundSafely("MIKA BOOST overlay active")
                }
            }
            ACTION_START_WATCHER -> ensureWatcherRunning()
            else -> ensureWatcherRunning()
        }

        return START_STICKY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        updateOverlayLayout()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        watcherJob?.cancel()
        eliteLoopJob?.cancel()
        eliteLoopJob = null
        com.mika.gamespace.ultron.MikaRuntime.persistBrainState(this)
        orchestrator.stop()
        if (com.mika.gamespace.ultron.MikaRuntime.orchestrator === orchestrator) {
            com.mika.gamespace.ultron.MikaRuntime.orchestrator = null
        }
        if (com.mika.gamespace.ultron.MikaRuntime.sensorBridge === sensorBridge) {
            com.mika.gamespace.ultron.MikaRuntime.sensorBridge = null
        }
        stopSessionAndRestore()
        dismissMikaQuickMenu()
        dismissCompactCallButtons()
        destroyPttRecognizer()
        floatingMikaController.releaseAll()
        if (com.mika.gamespace.ultron.MikaRuntime.floatingMikaController === floatingMikaController) {
            com.mika.gamespace.ultron.MikaRuntime.floatingMikaController = null
        }
        com.mika.gamespace.ultron.MikaRuntime.speakingListener = null
        com.mika.gamespace.ultron.MikaRuntime.panelOpenRequestListener = null
        com.mika.gamespace.ultron.MikaRuntime.openMainScreenListener = null
        mistouchOverlay?.hide()
        screenFilterOverlay?.hide()
        mikaBubbleOverlay?.hide()
        mikaFloating3dOverlay?.hide()
        miniStatsPillOverlay?.hide()
        callPromptOverlay?.stopObserving()
        statsMonitor.release(STATS_PANEL_CLIENT_ID)
        statsMonitor.release(STATS_GUARD_CLIENT_ID)
        statsMonitor.release(STATS_PILL_CLIENT_ID)
        detachOverlay()
        repo.setOverlayRunning(false)
        repo.setActiveGamePackage(null)
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun overlaySizeForIndex(sizeIdx: Int): com.mika.gamespace.ultron.FloatingMikaController.OverlaySize =
        when (sizeIdx.coerceIn(0, 2)) {
            0 -> com.mika.gamespace.ultron.FloatingMikaController.OverlaySize.SMALL
            2 -> com.mika.gamespace.ultron.FloatingMikaController.OverlaySize.LARGE
            else -> com.mika.gamespace.ultron.FloatingMikaController.OverlaySize.MEDIUM
        }

    private fun syncMikaOverlays(bubbleOn: Boolean, float3dOn: Boolean, float3dSize: Int) {
        // Legacy big card bubble & old 3D overlay stay hidden during gameplay (Rule: body-size 3D Mika + subtitle only).
        mikaBubbleOverlay?.hide()
        mikaFloating3dOverlay?.hide()
        val hasOverlay = PermissionHelper.hasOverlayPermission(this)
        if (!hasOverlay) {
            dismissMikaQuickMenu()
            floatingMikaController.hideAndDestroy3dWebView()
            return
        }
        floatingMikaController.setOverlaySize(overlaySizeForIndex(float3dSize))
        if (!float3dOn) {
            dismissMikaQuickMenu()
            if (bubbleOn) {
                floatingMikaController.switchToSubtitleOnlyMode()
            } else {
                floatingMikaController.hideAndDestroy3dWebView()
            }
        }
    }

    private fun updateStatsPillOverlay() {
        val shouldShow = repo.state.value.statsPillEnabled && PermissionHelper.hasOverlayPermission(this)
        if (shouldShow) {
            statsMonitor.acquire(STATS_PILL_CLIENT_ID, includePing = true)
            miniStatsPillOverlay?.show()
        } else {
            miniStatsPillOverlay?.hide()
            statsMonitor.release(STATS_PILL_CLIENT_ID)
        }
    }

    private fun beginGameSession(pkg: String) {
        repo.setActiveGamePackage(pkg)
        val game = repo.state.value.games.firstOrNull { it.packageName == pkg }
        val mode = game?.mode ?: repo.state.value.defaultMode
        val label = game?.label ?: pkg

        ProfileStateManager.applyModeForSession(this, mode)
        stabilityGuard.startSession(pkg, label, mode)
        statsMonitor.acquire(STATS_GUARD_CLIENT_ID, includePing = false)
        ensureGuardLoopRunning()

        // Speak ApexUltron.preMatchCheck once per launch through MikaBrain
        val now = android.os.SystemClock.elapsedRealtime()
        if (lastPreMatchPkg != pkg || (now - lastPreMatchMs) > 60_000L) {
            lastPreMatchPkg = pkg
            lastPreMatchMs = now
            val snap = sensorBridge.telemetry.value
            val line = com.mika.gamespace.ultron.ApexUltron.preMatchCheck(
                snap.tempC,
                snap.freeRamMb,
                snap.batteryPct,
                snap.charging,
                snap.pingMs
            )
            brain.core.offer(com.mika.gamespace.ultron.UltronEngine.Event.CUSTOM, now, line)
        }

        updateOverlayLayout()
        updateMistouchOverlay()
    }

    private fun startEliteSupervisorLoop() {
        eliteLoopJob?.cancel()
        val batteryMgr = getSystemService(Context.BATTERY_SERVICE) as? android.os.BatteryManager
        val memInfo = android.os.Debug.MemoryInfo()
        var lastPssSampleMs = 0L
        var cachedOwnPssMb = 0L
        eliteLoopJob = serviceScope.launch(Dispatchers.Default) {
            while (isActive) {
                if (!sensorBridge.screenOnFlow.value) {
                    // Event-driven sleep: 0 wakeups while screen is off
                    sensorBridge.screenOnFlow.first { it }
                    continue
                }
                val activePkg = repo.activeGamePackage.value
                if (activePkg == null) {
                    // Event-driven sleep: 0 wakeups outside active games
                    repo.activeGamePackage.first { it != null }
                    continue
                }
                val now = android.os.SystemClock.elapsedRealtime()
                val snap = sensorBridge.telemetry.value
                val st = statsMonitor.stats.value
                val rawCurrentUa = runCatching {
                    batteryMgr?.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CURRENT_NOW) ?: Int.MIN_VALUE
                }.getOrDefault(Int.MIN_VALUE)
                val currentMa = if (rawCurrentUa != Int.MIN_VALUE) {
                    kotlin.math.abs(rawCurrentUa) / 1000
                } else -1
                // Debug.getMemoryInfo reads /proc/pid/smaps_rollup (15-50ms): sample every 20s in-game
                if (lastPssSampleMs == 0L || (now - lastPssSampleMs) >= 20_000L) {
                    lastPssSampleMs = now
                    android.os.Debug.getMemoryInfo(memInfo)
                    cachedOwnPssMb = (memInfo.totalPss / 1024L).coerceAtLeast(0L)
                }
                val input = com.mika.gamespace.ultron.EliteUltron.EliteTelemetryInput(
                    now,
                    snap.tempC,
                    st.thermalHeadroom ?: -1f,
                    currentMa,
                    snap.freeRamMb,
                    cachedOwnPssMb,
                    snap.pingMs,
                    snap.screenHz,
                    com.mika.gamespace.ultron.MikaRuntime.measuredFloat3dFps.value,
                    -1,
                    false, // Strict Rule 3: no Shizuku
                    true,
                    activePkg
                )
                val directive = brain.elite.supervise(input)
                com.mika.gamespace.ultron.MikaRuntime.updateEliteEstimatedLoad(directive.estimatedSocLoadPct)
                if (directive.recoveryActions.isNotEmpty()) {
                    launch(Dispatchers.Main.immediate) {
                        directive.recoveryActions.forEach { act ->
                            executeEliteRecoveryAction(act, activePkg, now)
                        }
                    }
                }
                delay(4_000L)
            }
        }
    }

    private fun executeEliteRecoveryAction(
        action: com.mika.gamespace.ultron.EliteUltron.RecoveryAction,
        activePkg: String?,
        nowMs: Long
    ) {
        when (action) {
            com.mika.gamespace.ultron.EliteUltron.RecoveryAction.REINIT_TTS_ENGINE -> {
                voiceManager.stopImmediately()
                voiceManager.reinitPhoneTts()
            }
            com.mika.gamespace.ultron.EliteUltron.RecoveryAction.UNLOAD_3D_WEBVIEW_NOW -> {
                floatingMikaController.switchToSubtitleOnlyMode()
            }
            com.mika.gamespace.ultron.EliteUltron.RecoveryAction.RESTART_NET_GUARD -> {
                if (repo.state.value.netGuardEnabled && !activePkg.isNullOrBlank()) {
                    com.mika.gamespace.ultron.MikaNetGuardService.requestRestart(this, activePkg)
                }
            }
            com.mika.gamespace.ultron.EliteUltron.RecoveryAction.THROTTLE_OCR_AND_TRIM_CACHE -> {
                val cached = com.mika.gamespace.ultron.MikaRuntime.lastCapturePolicy
                com.mika.gamespace.ultron.MikaRuntime.dispatchCapturePolicy(
                    allowCapture = cached.allowCapture,
                    ocrIntervalMs = maxOf(cached.ocrIntervalMs, 3_500L),
                    allowAiVisionNow = false,
                    activeAiModel = cached.activeAiModel
                )
            }
            com.mika.gamespace.ultron.EliteUltron.RecoveryAction.ROTATE_AI_MODEL_SILENTLY -> {
                brain.core.reportAiFailure(503, nowMs)
            }
            com.mika.gamespace.ultron.EliteUltron.RecoveryAction.FORCE_GC_AND_TRIM_OWN_MEMORY -> {
                AppLibraryLoader.trimCache(evictAll = false)
                System.gc()
            }
            com.mika.gamespace.ultron.EliteUltron.RecoveryAction.NONE -> Unit
        }
    }

    private fun stopSessionAndRestore() {
        guardJob?.cancel()
        guardJob = null
        statsMonitor.release(STATS_GUARD_CLIENT_ID)
        mistouchOverlay?.hide()
        screenFilterOverlay?.hide()
        repo.setMistouchLock(false)
        repo.setChampionshipMode(false)
        repo.setActiveGamePackage(null)
        runCatching { ProfileStateManager.restorePreviousSettings(this) }

        if (stabilityGuard.isSessionActive()) {
            persistScope.launch {
                stabilityGuard.finishSession()
            }
        }
    }

    private fun ensureGuardLoopRunning() {
        if (guardJob?.isActive == true) return
        guardJob = serviceScope.launch(Dispatchers.IO) {
            while (isActive && stabilityGuard.isSessionActive()) {
                statsMonitor.refreshNow()
                delay(800L)
                val currentStats = statsMonitor.stats.value
                val mode = repo.effectiveModeFor(stabilityGuard.activePackage())
                stabilityGuard.recordAndEvaluate(currentStats, mode)
                delay(GUARD_INTERVAL_MS - 800L)
            }
        }
    }

    private fun updateScreenFilterOverlay() {
        val active = isHandleVisible.value &&
            PermissionHelper.hasOverlayPermission(this)
        if (active) {
            val cfg = repo.effectiveFilterFor(repo.activeGamePackage.value)
            screenFilterOverlay?.apply(
                preset = cfg.preset,
                strength = cfg.strength,
                dim = cfg.dim
            )
        } else {
            screenFilterOverlay?.hide()
        }
    }

    private fun updateMistouchOverlay() {
        val shouldLock = isHandleVisible.value &&
            !isPanelOpen.value &&
            repo.state.value.mistouchLockEnabled &&
            PermissionHelper.hasOverlayPermission(this)
        if (shouldLock) {
            mistouchOverlay?.show()
        } else {
            mistouchOverlay?.hide()
        }
    }

    private fun startForegroundSafely(contentText: String) {
        val notification = buildNotification(contentText)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceCompat.startForeground(
                    this,
                    NOTIF_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(NOTIF_ID, notification)
            }
        }.onFailure { err ->
            com.mika.gamespace.data.MikaAutoOptimizer.recordRuntimeFallback(
                "overlay_fgs",
                "Background service blocked (${err.javaClass.simpleName}) — open app before launching game."
            )
        }
    }

    private fun ensureWatcherRunning() {
        if (watcherJob?.isActive == true) return
        watcherJob = serviceScope.launch(Dispatchers.Main.immediate) {
            sensorBridge.telemetry
                .map { it.activePackage to it.inAddedGame }
                .distinctUntilChanged()
                .collect { (fg, inAddedGame) ->
                    val prefs = repo.state.value
                    val gamePkgs = prefs.games.map { it.packageName }.toSet()
                    val now = System.currentTimeMillis()
                    if (inAddedGame && fg != null && fg in gamePkgs) {
                        manualGameLaunchPkg = null
                        if (!stabilityGuard.isSessionActive() || stabilityGuard.activePackage() != fg) {
                            beginGameSession(fg)
                            if (prefs.autoOpenInGames && !isHandleVisible.value) {
                                isHandleVisible.value = true
                                startForegroundSafely("MIKA BOOST active")
                            }
                        }
                    } else if (!inAddedGame && fg != null && fg != packageName) {
                        val inGrace = manualGameLaunchPkg != null && now < manualGraceUntilMs
                        if (!inGrace && (isHandleVisible.value || stabilityGuard.isSessionActive()) && !isPanelOpen.value) {
                            manualGameLaunchPkg = null
                            stopSessionAndRestore()
                            isHandleVisible.value = false
                            startForegroundSafely("Watching for added games")
                        }
                    }
                }
        }
    }

    private fun refreshPlayTime() {
        serviceScope.launch(Dispatchers.IO) {
            val pkgs = repo.state.value.games.map { it.packageName }.toSet()
            playTimeMinutes.value = UsageStatsHelper.loadLast30DaysMinutes(this@SidebarOverlayService, pkgs)
        }
    }

    private fun refreshShortcutIcons(packages: List<String?>) {
        serviceScope.launch(Dispatchers.IO) {
            val loaded = (0..2).map { i ->
                val pkg = packages.getOrNull(i) ?: return@map null
                AppLibraryLoader.loadAppIcon(this@SidebarOverlayService, pkg)
            }
            shortcutIcons.value = loaded
        }
    }

    private fun ensureOverlayAttached() {
        if (overlayView != null) return
        if (!Settings.canDrawOverlays(this)) return

        val owner = OverlayLifecycleOwner().apply { performCreate(null) }
        val composeView = ComposeView(this).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setViewTreeLifecycleOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
            setContent {
                val svcPrefs by repo.state.collectAsState()
                MikaTheme(themeOption = svcPrefs.themeOption) {
                    OverlayRootContent()
                }
            }
        }

        val params = buildLayoutParams(open = false)
        runCatching {
            windowManager.addView(composeView, params)
            owner.performResume()
            lifecycleOwner = owner
            overlayView = composeView
            applyGestureExclusion(composeView)
        }.onFailure {
            owner.performDestroy()
        }
    }

    private fun detachOverlay() {
        val view = overlayView ?: return
        overlayView = null
        runCatching { windowManager.removeView(view) }
        lifecycleOwner?.performDestroy()
        lifecycleOwner = null
    }

    private fun updateOverlayLayout() {
        val view = overlayView ?: return
        if (!view.isAttachedToWindow) return
        val params = buildLayoutParams(open = isPanelOpen.value)
        runCatching {
            windowManager.updateViewLayout(view, params)
            applyGestureExclusion(view)
        }
    }

    private fun applyGestureExclusion(view: View) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        view.post {
            if (!view.isAttachedToWindow) return@post
            if (isPanelOpen.value) {
                view.systemGestureExclusionRects = emptyList()
            } else {
                val maxExclPx = dpToPx(190f)
                val h = min(view.height.takeIf { it > 0 } ?: maxExclPx, maxExclPx)
                val w = view.width.takeIf { it > 0 } ?: dpToPx(24f)
                view.systemGestureExclusionRects = listOf(Rect(0, 0, w, h))
            }
        }
    }

    private fun buildLayoutParams(open: Boolean): WindowManager.LayoutParams {
        val prefs = repo.state.value
        val isLeft = prefs.handleSide == HandleSide.LEFT
        val handleHeightPx = dpToPx(48f + prefs.handleSizeFraction * 72f + 28f)
        val handleWidthPx = dpToPx(22f)

        var flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN

        if (ProfileStateManager.shouldKeepScreenOn(this)) {
            flags = flags or WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        }

        return WindowManager.LayoutParams(
            if (open) WindowManager.LayoutParams.MATCH_PARENT else handleWidthPx,
            if (open) WindowManager.LayoutParams.MATCH_PARENT else handleHeightPx,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            flags,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = if (open) {
                Gravity.TOP or Gravity.START
            } else {
                (if (isLeft) Gravity.START else Gravity.END) or Gravity.CENTER_VERTICAL
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
    }

    @Composable
    private fun OverlayRootContent() {
        val prefs by repo.state.collectAsState()
        val stats by statsMonitor.stats.collectAsState()
        val open by isPanelOpen.collectAsState()
        val icons by shortcutIcons.collectAsState()
        val playTime by playTimeMinutes.collectAsState()
        val activeGame by repo.activeGamePackage.collectAsState()
        val isRecording by repo.isScreenRecording.collectAsState()
        val captureNotice by repo.latestCaptureNotice.collectAsState()
        val guardWarning by repo.latestWarning.collectAsState()
        val uiScope = rememberCoroutineScope()

        var sidebarTab by remember { mutableStateOf(SidebarTabId.PERFORMANCE) }
        var toolsExpanded by remember { mutableStateOf(false) }
        var customiseMode by remember { mutableStateOf(false) }
        var brightnessFrac by remember {
            mutableFloatStateOf(
                (ProfileStateManager.readCurrentBrightness(this@SidebarOverlayService)
                    ?: prefs.lockedBrightnessValue) / 255f
            )
        }
        var hintMessage by remember { mutableStateOf<String?>(null) }

        LaunchedEffect(open) {
            if (open) {
                ProfileStateManager.readCurrentBrightness(this@SidebarOverlayService)?.let { raw ->
                    brightnessFrac = raw / 255f
                }
            }
        }

        LaunchedEffect(captureNotice) {
            if (!captureNotice.isNullOrBlank()) {
                hintMessage = captureNotice
                repo.setLatestCaptureNotice(null)
            }
        }

        val effectiveMode = repo.effectiveModeFor(activeGame ?: prefs.selectedGamePackage)
        val isLeft = prefs.handleSide == HandleSide.LEFT
        val reduceEffects = effectiveMode.name == "POWER_SAVING" || (stats.temperatureCelsius ?: 0f) >= 42f
        val accent by animateColorAsState(
            targetValue = effectiveMode.accentColor(),
            animationSpec = MikaMotion.accentCrossfadeSpec(reduceEffects),
            label = "overlayAccent"
        )

        val activePkgForFilter = activeGame ?: prefs.selectedGamePackage
        val activeFilter = repo.effectiveFilterFor(activePkgForFilter)
        val activeTiles = buildSet {
            if (isRecording) add(ToolTileId.SCREEN_RECORDING)
            if (prefs.mistouchLockEnabled) add(ToolTileId.MISTOUCH_LOCK)
            if (prefs.blockNotificationsEnabled) add(ToolTileId.DND)
            if (prefs.championshipModeActive) add(ToolTileId.CHAMPIONSHIP_MODE)
            if (prefs.statsPillEnabled) add(ToolTileId.STATS_PILL)
            if (activeFilter.preset != com.mika.gamespace.data.ScreenFilterPreset.OFF) add(ToolTileId.SCREEN_FILTER)
        }

        val mappedState = Phase1UiState(
            selectedMode = effectiveMode,
            refreshRateChoice = prefs.refreshRateChoice,
            themeOption = prefs.themeOption,
            mistouchLockEnabled = prefs.mistouchLockEnabled,
            handleSide = prefs.handleSide,
            handleSizeFraction = prefs.handleSizeFraction,
            handleOpacity = prefs.handleOpacity,
            autoOpenInGames = prefs.autoOpenInGames,
            blockNotificationsEnabled = prefs.blockNotificationsEnabled,
            callSilencerEnabled = prefs.callSilencerEnabled,
            isSidebarOpen = open,
            sidebarTab = sidebarTab,
            toolsExpanded = toolsExpanded,
            brightnessPreview = brightnessFrac,
            brightnessLocked = prefs.brightnessLockEnabled,
            screenFilterLabel = activeFilter.preset.label,
            screenDimLevel = activeFilter.dim,
            activeToolTiles = activeTiles,
            championshipModeActive = prefs.championshipModeActive,
            batteryPercent = stats.batteryPercent,
            temperatureCelsius = stats.temperatureCelsius?.toInt(),
            pingMs = stats.pingMs,
            screenHz = stats.screenHz,
            freeRamMb = stats.freeRamMb?.toInt(),
            networkType = stats.networkType
        )

        if (!open) {
            val handleHeight = (48f + prefs.handleSizeFraction * 72f).dp
            var dragPull by remember { mutableFloatStateOf(0f) }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(isLeft) {
                        var totalDrag = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { totalDrag = 0f; dragPull = 0f },
                            onDragEnd = { dragPull = 0f },
                            onDragCancel = { dragPull = 0f },
                            onHorizontalDrag = { _, delta ->
                                totalDrag += delta
                                val inward = if (isLeft) totalDrag else -totalDrag
                                dragPull = (inward / 18f).coerceIn(0f, 1f)
                                if (inward > 18f) {
                                    dragPull = 0f
                                    isPanelOpen.value = true
                                    updateMistouchOverlay()
                                }
                            }
                        )
                    }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {
                            isPanelOpen.value = true
                            updateMistouchOverlay()
                        }
                    ),
                contentAlignment = if (isLeft) Alignment.CenterStart else Alignment.CenterEnd
            ) {
                Box(
                    modifier = Modifier
                        .padding(horizontal = 2.dp)
                        .graphicsLayer {
                            translationX = (if (isLeft) 1f else -1f) * dragPull * 5.dp.toPx()
                            scaleX = 1f + dragPull * 0.65f
                            scaleY = 1f + dragPull * 0.14f
                        }
                        .width(5.dp)
                        .height(handleHeight)
                        .alpha((prefs.handleOpacity + dragPull * 0.28f).coerceAtMost(1f))
                        .clip(RoundedCornerShape(4.dp))
                        .background(accent)
                        .border(0.5.dp, Color.White.copy(alpha = 0.55f), RoundedCornerShape(4.dp))
                )
            }
        } else {
            SidebarOverlayPanelContent(
                state = mappedState,
                stats = stats,
                accent = accent,
                games = prefs.games,
                playTimeMinutes = playTime,
                shortcutIcons = icons,
                shortcutPackages = prefs.shortcutPackages,
                tileOrder = prefs.toolTileOrder,
                hiddenTiles = prefs.hiddenToolTiles,
                customiseMode = customiseMode,
                inlineNotice = hintMessage ?: guardWarning,
                showHideOverlayButton = true,
                onClose = {
                    hintMessage = null
                    customiseMode = false
                    isPanelOpen.value = false
                    updateMistouchOverlay()
                },
                onHideOverlay = {
                    stopSessionAndRestore()
                    isPanelOpen.value = false
                    isHandleVisible.value = false
                },
                onSelectTab = {
                    hintMessage = null
                    if (it != SidebarTabId.TOOLS) customiseMode = false
                    sidebarTab = it
                },
                onSelectMode = { mode ->
                    repo.setGameMode(activeGame ?: prefs.selectedGamePackage, mode)
                    ProfileStateManager.applyModeForSession(this@SidebarOverlayService, mode)
                    updateOverlayLayout()
                    hintMessage = "${mode.title} profile applied (CPU/GPU speed unchanged)."
                },
                onSelectRefreshChoice = { repo.setRefreshChoice(it) },
                onBrightnessChange = { value ->
                    brightnessFrac = value
                    val raw = (value * 255f).toInt().coerceIn(1, 255)
                    if (PermissionHelper.hasWriteSettings(this@SidebarOverlayService)) {
                        ProfileStateManager.applyBrightness(
                            this@SidebarOverlayService,
                            raw,
                            lockManual = prefs.brightnessLockEnabled
                        )
                    } else {
                        hintMessage = "Modify system settings allow karein brightness control ke liye."
                    }
                },
                onToggleBrightnessLock = {
                    val next = !prefs.brightnessLockEnabled
                    val raw = (brightnessFrac * 255f).toInt().coerceIn(1, 255)
                    if (next && !PermissionHelper.hasWriteSettings(this@SidebarOverlayService)) {
                        hintMessage = "Brightness lock ke liye Modify system settings permission allow karein."
                        openMainActivity(EXTRA_OPEN_SETTINGS)
                    } else {
                        repo.setBrightnessLock(next, raw)
                        if (next) {
                            ProfileStateManager.applyBrightness(this@SidebarOverlayService, raw, lockManual = true)
                            hintMessage = "Brightness locked."
                        } else {
                            ProfileStateManager.unregisterBrightnessLockObserver(this@SidebarOverlayService)
                            hintMessage = "Brightness unlocked."
                        }
                    }
                },
                onScreenDimChange = { newDim ->
                    val pkg = activeGame ?: prefs.selectedGamePackage
                    val cur = repo.effectiveFilterFor(pkg)
                    repo.setGameFilter(pkg, cur.preset, cur.strength, newDim)
                },
                onToggleMore = { toolsExpanded = !toolsExpanded },
                onMoveTile = { tile, dir -> repo.moveToolTile(tile, dir) },
                onToggleTileHidden = { tile -> repo.toggleToolTileHidden(tile) },
                onResetTileLayout = { repo.resetToolLayout() },
                onTileClick = { tile ->
                    when (tile) {
                        ToolTileId.ADD_GAME -> openMainActivity(EXTRA_OPEN_ADD_GAME)
                        ToolTileId.NETWORK -> {
                            isPanelOpen.value = false
                            com.mika.gamespace.profile.SystemControlHelper.openInternetPanel(this@SidebarOverlayService)
                        }
                        ToolTileId.WIFI -> {
                            isPanelOpen.value = false
                            com.mika.gamespace.profile.SystemControlHelper.openWifiPanel(this@SidebarOverlayService)
                        }
                        ToolTileId.SYSTEM_STATUS -> {
                            val temp = stats.temperatureCelsius?.let { String.format(Locale.US, "%.1f°C", it) } ?: "--"
                            val ram = stats.freeRamMb?.let { "$it MB" } ?: "--"
                            val hr = stats.thermalHeadroom?.let { String.format(Locale.US, "%.2f", it) } ?: "--"
                            hintMessage = "Temp: $temp • Thermal: ${stats.thermalStatusLabel} ($hr) • Free RAM: $ram • ${stats.screenHz ?: "--"} Hz"
                        }
                        ToolTileId.CLEANUP -> {
                            hintMessage = "Checking RAM..."
                            uiScope.launch {
                                val res = CleanupHelper.runHonestCleanup(this@SidebarOverlayService)
                                hintMessage = res.summary
                            }
                        }
                        ToolTileId.SCREENSHOT -> {
                            isPanelOpen.value = false
                            ScreenCaptureActivity.launch(
                                this@SidebarOverlayService,
                                ScreenCaptureActivity.MODE_SCREENSHOT
                            )
                        }
                        ToolTileId.SCREEN_RECORDING -> {
                            if (repo.isScreenRecording.value) {
                                ScreenCaptureService.stopRecording(this@SidebarOverlayService)
                                hintMessage = "Saving recording..."
                            } else {
                                isPanelOpen.value = false
                                ScreenCaptureActivity.launch(
                                    this@SidebarOverlayService,
                                    ScreenCaptureActivity.MODE_RECORDING
                                )
                            }
                        }
                        ToolTileId.MISTOUCH_LOCK -> {
                            val next = !prefs.mistouchLockEnabled
                            repo.setMistouchLock(next)
                            if (next) {
                                isPanelOpen.value = false
                            }
                            updateMistouchOverlay()
                        }
                        ToolTileId.SCREEN_FILTER -> {
                            val pkg = activeGame ?: prefs.selectedGamePackage
                            val nextCfg = repo.cycleScreenFilter(pkg)
                            hintMessage = if (nextCfg.preset == com.mika.gamespace.data.ScreenFilterPreset.OFF) {
                                "Screen filter OFF"
                            } else {
                                "Filter: ${nextCfg.preset.label} (${(nextCfg.strength * 100f).toInt()}%)"
                            }
                        }
                        ToolTileId.DND -> {
                            val next = !prefs.blockNotificationsEnabled
                            if (next && !PermissionHelper.hasDndAccess(this@SidebarOverlayService)) {
                                hintMessage = "DND access allow karein Focus tab mein."
                                openMainActivity(EXTRA_OPEN_FOCUS)
                            } else {
                                repo.setBlockNotifications(next)
                                ProfileStateManager.setDndEnabled(this@SidebarOverlayService, next)
                                hintMessage = if (next) "DND ON" else "DND OFF (restored)"
                            }
                        }
                        ToolTileId.CHAMPIONSHIP_MODE -> {
                            val next = !prefs.championshipModeActive
                            repo.setChampionshipMode(next)
                            repo.setBlockNotifications(next)
                            repo.setCallSilencer(next)
                            repo.setMistouchLock(next)
                            val raw = (brightnessFrac * 255f).toInt().coerceIn(1, 255)
                            repo.setBrightnessLock(next, raw)
                            if (next) {
                                ProfileStateManager.setDndEnabled(this@SidebarOverlayService, true)
                                if (PermissionHelper.hasWriteSettings(this@SidebarOverlayService)) {
                                    ProfileStateManager.applyBrightness(this@SidebarOverlayService, raw, lockManual = true)
                                }
                                isPanelOpen.value = false
                                updateMistouchOverlay()
                                hintMessage = "Championship mode ON."
                            } else {
                                ProfileStateManager.restorePreviousSettings(this@SidebarOverlayService)
                                updateMistouchOverlay()
                                hintMessage = "Championship mode OFF (restored)."
                            }
                        }
                        ToolTileId.STATS_PILL -> {
                            val next = !prefs.statsPillEnabled
                            repo.setStatsPillEnabled(next)
                            updateStatsPillOverlay()
                            hintMessage = if (next) "Mini stats pill ON (drag anywhere)." else "Mini stats pill OFF."
                        }
                        ToolTileId.TIMERS -> openMainActivity(EXTRA_OPEN_TIMERS)
                        ToolTileId.GAME_NOTES -> openMainActivity(EXTRA_OPEN_NOTES)
                        ToolTileId.GALLERY -> openMainActivity(EXTRA_OPEN_GALLERY)
                        ToolTileId.CUSTOMISE -> customiseMode = !customiseMode
                        ToolTileId.MIKA -> {
                            val mem = MikaMemoryStore.get(this@SidebarOverlayService)
                            if (floatingMikaController.state.value.isTouchLocked) {
                                floatingMikaController.setTouchLock(false)
                                hintMessage = "Mika touch UNLOCKED."
                            } else {
                                val next = !mem.state.value.floating3dEnabled
                                mem.setFloating3dEnabled(next)
                                mem.setBubbleEnabled(!next)
                                if (next) {
                                    isPanelOpen.value = false
                                } else {
                                    hintMessage = "Mika 3D OFF (subtitle-only mode)."
                                }
                            }
                        }
                    }
                },
                onShortcutClick = { slotIndex ->
                    val pkg = prefs.shortcutPackages.getOrNull(slotIndex)
                    if (pkg != null) {
                        isPanelOpen.value = false
                        AppLibraryLoader.launchApp(this@SidebarOverlayService, pkg)
                    } else {
                        openMainActivity(EXTRA_OPEN_SHORTCUT_PICKER)
                    }
                },
                onSelectTheme = { repo.setTheme(it) },
                onMoreSettingsClick = { openMainActivity(EXTRA_OPEN_SETTINGS) },
                onMikaClick = { openMainActivity(EXTRA_OPEN_MIKA) },
                onShowMessage = { hintMessage = it }
            )
        }
    }

    private fun showMikaQuickMenu() {
        if (!PermissionHelper.hasOverlayPermission(this)) return
        dismissMikaQuickMenu()

        val density = resources.displayMetrics.density
        fun px(dp: Int) = (dp * density).toInt()
        val pal = repo.state.value.themeOption.palette()
        val primaryArgb = android.graphics.Color.argb(
            255, (pal.primary.red * 255).toInt(), (pal.primary.green * 255).toInt(), (pal.primary.blue * 255).toInt()
        )
        val secondaryArgb = android.graphics.Color.argb(
            255, (pal.secondary.red * 255).toInt(), (pal.secondary.green * 255).toInt(), (pal.secondary.blue * 255).toInt()
        )
        val panelArgb = android.graphics.Color.argb(
            236, (pal.panelSurface.red * 255).toInt(), (pal.panelSurface.green * 255).toInt(), (pal.panelSurface.blue * 255).toInt()
        )
        val tileArgb = android.graphics.Color.argb(
            210, (pal.tileSurface.red * 255).toInt(), (pal.tileSurface.green * 255).toInt(), (pal.tileSurface.blue * 255).toInt()
        )
        val borderArgb = android.graphics.Color.argb(
            155, (pal.secondary.red * 255).toInt(), (pal.secondary.green * 255).toInt(), (pal.secondary.blue * 255).toInt()
        )
        val btnRadius = if (pal.chamfered) px(4).toFloat() else px(10).toFloat()
        val barRadius = if (pal.chamfered) px(6).toFloat() else px(14).toFloat()

        fun makeBtnColor(label: String, textColor: Int, onTap: () -> Unit): android.widget.TextView {
            return android.widget.TextView(this).apply {
                text = label
                textSize = 11f
                setTextColor(textColor)
                setPadding(px(9), px(6), px(9), px(6))
                maxLines = 1
                background = android.graphics.drawable.GradientDrawable().apply {
                    cornerRadius = btnRadius
                    setColor(tileArgb)
                    setStroke(px(1), android.graphics.Color.argb(95, (pal.secondary.red * 255).toInt(), (pal.secondary.green * 255).toInt(), (pal.secondary.blue * 255).toInt()))
                }
                setOnClickListener { onTap() }
            }
        }
        fun makeBtn(label: String, accentHex: String = "#E6EDF3", onTap: () -> Unit): android.widget.TextView =
            makeBtnColor(label, android.graphics.Color.parseColor(accentHex), onTap)

        val row = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(px(6), px(6), px(6), px(6))
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = barRadius
                setColor(panelArgb)
                setStroke(px(1), borderArgb)
            }
        }
        val gap = { android.widget.LinearLayout.LayoutParams(
            android.widget.LinearLayout.LayoutParams.WRAP_CONTENT,
            android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { marginEnd = px(5) } }

        val locked = floatingMikaController.state.value.isTouchLocked
        val pttBtn = makeBtnColor("🎙 PTT", primaryArgb) {}
        pttBtn.setOnTouchListener { view, ev ->
            when (ev.actionMasked) {
                android.view.MotionEvent.ACTION_DOWN -> {
                    if (!PermissionHelper.hasRecordAudio(this)) {
                        floatingMikaController.showCompactSubtitle("Mic permission chahiye — Mika screen mein allow karein", 3500L)
                        false
                    } else {
                        (view as? android.widget.TextView)?.text = "● Sun rahi…"
                        startPttListening()
                        true
                    }
                }
                android.view.MotionEvent.ACTION_UP,
                android.view.MotionEvent.ACTION_CANCEL -> {
                    (view as? android.widget.TextView)?.text = "🎙 PTT"
                    runCatching { pttRecognizer?.stopListening() }
                    if (ev.actionMasked == android.view.MotionEvent.ACTION_UP) {
                        view.performClick()
                    }
                    true
                }
                else -> false
            }
        }
        row.addView(pttBtn, gap())

        row.addView(makeBtnColor(if (locked) "Unlock" else "Lock", secondaryArgb) {
            val next = !floatingMikaController.state.value.isTouchLocked
            floatingMikaController.setTouchLock(next)
            if (next) {
                floatingMikaController.showCompactSubtitle("Touch locked — sidebar se unlock karein", 3500L)
            }
            dismissMikaQuickMenu()
        }, gap())

        listOf("S" to 0, "M" to 1, "L" to 2).forEach { (lbl, idx) ->
            val selected = MikaMemoryStore.get(this).state.value.floating3dSize == idx
            row.addView(makeBtnColor(lbl, if (selected) primaryArgb else android.graphics.Color.parseColor("#C8D1DC")) {
                MikaMemoryStore.get(this).setFloating3dSize(idx)
                dismissMikaQuickMenu()
            }, gap())
        }

        row.addView(makeBtn("Hide", "#F59E0B") {
            val mem = MikaMemoryStore.get(this)
            mem.setFloating3dEnabled(false)
            mem.setBubbleEnabled(true)
            dismissMikaQuickMenu()
        }, gap())

        row.addView(makeBtn("✕", "#9AA5B1") { dismissMikaQuickMenu() })

        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            },
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER_HORIZONTAL or Gravity.BOTTOM
            y = px(96)
        }

        runCatching {
            windowManager.addView(row, lp)
            quickMenuView = row
        }
    }

    private fun dismissMikaQuickMenu() {
        destroyPttRecognizer()
        val v = quickMenuView ?: return
        quickMenuView = null
        runCatching { windowManager.removeViewImmediate(v) }
    }

    private fun startPttListening() {
        if (!android.speech.SpeechRecognizer.isRecognitionAvailable(this)) {
            floatingMikaController.showCompactSubtitle("Speech recognizer phone mein unavailable hai", 3000L)
            return
        }
        destroyPttRecognizer()
        val rec = runCatching { android.speech.SpeechRecognizer.createSpeechRecognizer(this) }.getOrNull() ?: return
        pttRecognizer = rec
        rec.setRecognitionListener(object : android.speech.RecognitionListener {
            override fun onReadyForSpeech(params: android.os.Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onError(error: Int) {
                destroyPttRecognizer()
            }
            override fun onResults(results: android.os.Bundle?) {
                val spoken = results
                    ?.getStringArrayList(android.speech.SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.trim()
                destroyPttRecognizer()
                if (!spoken.isNullOrEmpty()) {
                    handleBrainTranscript(spoken)
                }
            }
            override fun onPartialResults(partialResults: android.os.Bundle?) {}
            override fun onEvent(eventType: Int, params: android.os.Bundle?) {}
        })
        val intent = Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
            putExtra(android.speech.RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        runCatching { rec.startListening(intent) }.onFailure { destroyPttRecognizer() }
    }

    private fun destroyPttRecognizer() {
        val rec = pttRecognizer ?: return
        pttRecognizer = null
        runCatching { rec.cancel() }
        runCatching { rec.destroy() }
    }

    private fun handleBrainTranscript(raw: String) {
        serviceScope.launch(Dispatchers.Default) {
            val now = android.os.SystemClock.elapsedRealtime()
            val reply = brain.handle(raw, now)
            if (reply.action == com.mika.gamespace.ultron.ApexUltron.Action.ANSWER_CALL ||
                reply.action == com.mika.gamespace.ultron.ApexUltron.Action.REJECT_CALL
            ) {
                launch(Dispatchers.Main.immediate) {
                    if (reply.action == com.mika.gamespace.ultron.ApexUltron.Action.ANSWER_CALL) {
                        MikaCallPromptOverlay.acceptRingingCallSafely(this@SidebarOverlayService)
                    } else {
                        MikaCallPromptOverlay.endCallSafely(this@SidebarOverlayService)
                    }
                    MikaCallPromptOverlay.dismissCallPrompt()
                }
            }
            if (reply.handled) {
                // Do NOT call TTS here — MikaBrain speaks its own reply via orchestrator!
                com.mika.gamespace.ultron.MikaRuntime.persistBrainState(this@SidebarOverlayService)
                return@launch
            }
            // Only call Gemini when brain.handle returns handled == false
            val activePkg = repo.activeGamePackage.value ?: repo.state.value.selectedGamePackage
            val modeTitle = repo.effectiveModeFor(activePkg).title
            val memState = MikaMemoryStore.get(this@SidebarOverlayService).state.value
            val aiResult = com.mika.gamespace.mika.MikaAiClient.ask(
                context = this@SidebarOverlayService,
                userMessage = raw,
                mikaState = memState,
                stats = statsMonitor.stats.value,
                activeModeTitle = modeTitle
            )
            if (aiResult.isError) {
                // Strictly silent errors in-game (503/429/403 rotate silently without popups/TTS)
                if (aiResult.httpCode > 0) {
                    brain.core.reportAiFailure(aiResult.httpCode, android.os.SystemClock.elapsedRealtime())
                }
            } else {
                var spokenLine = aiResult.text
                if (aiResult.commandId != null) {
                    val cmdOut = com.mika.gamespace.mika.MikaCommandRegistry.executeByIdFromAi(
                        ctx = this@SidebarOverlayService,
                        id = aiResult.commandId,
                        rawText = raw,
                        stats = statsMonitor.stats.value,
                        activeGamePkg = activePkg
                    )
                    if (cmdOut != null) {
                        spokenLine = if (cmdOut.awaitingConfirmation || cmdOut.needsPermissionHint != null) {
                            cmdOut.reply
                        } else {
                            "${aiResult.text} (${cmdOut.reply})".take(160)
                        }
                    }
                    com.mika.gamespace.ultron.MikaRuntime.persistBrainState(this@SidebarOverlayService)
                }
                if (spokenLine.isNotBlank()) {
                    brain.core.offer(
                        com.mika.gamespace.ultron.UltronEngine.Event.CUSTOM,
                        android.os.SystemClock.elapsedRealtime(),
                        spokenLine
                    )
                }
            }
        }
    }

    private fun showCompactCallButtons() {
        if (!PermissionHelper.hasOverlayPermission(this)) return
        dismissCompactCallButtons()

        val density = resources.displayMetrics.density
        fun px(dp: Int) = (dp * density).toInt()
        fun callBtn(label: String, bgColor: Int, textColor: Int, onTap: () -> Unit): android.widget.TextView {
            return android.widget.TextView(this).apply {
                text = label
                textSize = 12f
                typeface = android.graphics.Typeface.DEFAULT_BOLD
                setTextColor(textColor)
                setPadding(px(12), px(7), px(12), px(7))
                maxLines = 1
                background = android.graphics.drawable.GradientDrawable().apply {
                    cornerRadius = px(99).toFloat()
                    setColor(bgColor)
                }
                setOnClickListener { onTap() }
            }
        }

        val container = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(px(6), px(6), px(6), px(6))
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = px(99).toFloat()
                setColor(android.graphics.Color.argb(232, 13, 18, 26))
                setStroke(px(1), android.graphics.Color.argb(180, 53, 224, 255))
            }
        }
        val gap = android.widget.LinearLayout.LayoutParams(
            android.widget.LinearLayout.LayoutParams.WRAP_CONTENT,
            android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { marginEnd = px(6) }

        container.addView(
            callBtn("Uthao", android.graphics.Color.parseColor("#22C55E"), android.graphics.Color.parseColor("#041A0B")) {
                val r = brain.handle("haan", android.os.SystemClock.elapsedRealtime())
                if (r.action == com.mika.gamespace.ultron.ApexUltron.Action.ANSWER_CALL) {
                    MikaCallPromptOverlay.acceptRingingCallSafely(this)
                }
                MikaCallPromptOverlay.dismissCallPrompt()
                dismissCompactCallButtons()
            },
            gap
        )
        container.addView(
            callBtn("Kaato", android.graphics.Color.parseColor("#EF4444"), android.graphics.Color.WHITE) {
                val r = brain.handle("nahi", android.os.SystemClock.elapsedRealtime())
                if (r.action == com.mika.gamespace.ultron.ApexUltron.Action.REJECT_CALL) {
                    MikaCallPromptOverlay.endCallSafely(this)
                }
                MikaCallPromptOverlay.dismissCallPrompt()
                dismissCompactCallButtons()
            }
        )

        val (anchorX, anchorY) = floatingMikaController.getOverlayAnchor()
        val screenW = resources.displayMetrics.widthPixels
        val screenH = resources.displayMetrics.heightPixels
        val targetX = if (anchorX + px(280) < screenW) anchorX + px(118) else (anchorX - px(160)).coerceAtLeast(px(12))
        val targetY = anchorY.coerceIn(px(40), (screenH - px(96)).coerceAtLeast(px(40)))

        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            },
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = targetX
            y = targetY
        }

        runCatching {
            windowManager.addView(container, lp)
            callButtonsView = container
        }
    }

    private fun dismissCompactCallButtons() {
        val v = callButtonsView ?: return
        callButtonsView = null
        runCatching { windowManager.removeViewImmediate(v) }
    }

    private fun openMainActivity(extraFlag: String? = null) {
        isPanelOpen.value = false
        updateMistouchOverlay()
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            if (extraFlag != null) putExtra(extraFlag, true)
        }
        runCatching { startActivity(intent) }
    }

    private fun dpToPx(dp: Float): Int =
        (dp * resources.displayMetrics.density).toInt()

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID,
                "MIKA BOOST Side Bar",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Keeps the in-game MIKA BOOST edge handle available."
                setShowBadge(false)
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(text: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, SidebarOverlayService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle("Mika Game Space")
            .setContentText(text)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openIntent)
            .addAction(0, "Stop", stopIntent)
            .build()
    }

    companion object {
        const val ACTION_START_WATCHER = "com.mika.gamespace.action.START_WATCHER"
        const val ACTION_LAUNCH_GAME = "com.mika.gamespace.action.LAUNCH_GAME"
        const val ACTION_SHOW_HANDLE = "com.mika.gamespace.action.SHOW_HANDLE"
        const val ACTION_HIDE_HANDLE = "com.mika.gamespace.action.HIDE_HANDLE"
        const val ACTION_STOP = "com.mika.gamespace.action.STOP"

        const val EXTRA_GAME_PACKAGE = "extra_game_package"
        const val EXTRA_OPEN_SETTINGS = "extra_open_settings"
        const val EXTRA_OPEN_FOCUS = "extra_open_focus"
        const val EXTRA_OPEN_MIKA = "extra_open_mika"
        const val EXTRA_OPEN_ADD_GAME = "extra_open_add_game"
        const val EXTRA_OPEN_SHORTCUT_PICKER = "extra_open_shortcut_picker"
        const val EXTRA_OPEN_TIMERS = "extra_open_timers"
        const val EXTRA_OPEN_NOTES = "extra_open_notes"
        const val EXTRA_OPEN_GALLERY = "extra_open_gallery"

        private const val CHANNEL_ID = "mika_overlay_channel"
        private const val NOTIF_ID = 2001
        private const val STATS_PANEL_CLIENT_ID = "sidebar_panel"
        private const val STATS_GUARD_CLIENT_ID = "stability_guard"
        private const val STATS_PILL_CLIENT_ID = "mini_stats_pill"
        private const val GUARD_INTERVAL_MS = 8_000L

        fun startForGame(context: Context, packageName: String) {
            val intent = Intent(context, SidebarOverlayService::class.java).apply {
                action = ACTION_LAUNCH_GAME
                putExtra(EXTRA_GAME_PACKAGE, packageName)
            }
            startCompat(context, intent)
        }

        fun startWatcher(context: Context) {
            startCompat(
                context,
                Intent(context, SidebarOverlayService::class.java).apply { action = ACTION_START_WATCHER }
            )
        }

        fun showHandle(context: Context) {
            startCompat(
                context,
                Intent(context, SidebarOverlayService::class.java).apply { action = ACTION_SHOW_HANDLE }
            )
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, SidebarOverlayService::class.java))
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
