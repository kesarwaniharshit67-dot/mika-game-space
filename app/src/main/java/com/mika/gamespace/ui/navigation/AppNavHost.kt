package com.mika.gamespace.ui.navigation

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.mika.gamespace.capture.ScreenCaptureActivity
import com.mika.gamespace.capture.ScreenCaptureService
import com.mika.gamespace.data.AppLibraryLoader
import com.mika.gamespace.data.CrashRecord
import com.mika.gamespace.data.CrashReportStore
import com.mika.gamespace.data.GameAutoDetector
import com.mika.gamespace.data.GameEntry
import com.mika.gamespace.data.GameSpaceRepository
import com.mika.gamespace.data.GameTimersManager
import com.mika.gamespace.data.PermissionHelper
import com.mika.gamespace.data.SessionLog
import com.mika.gamespace.data.UsageStatsHelper
import com.mika.gamespace.guard.SessionLogStore
import com.mika.gamespace.mika.MikaListenActivity
import com.mika.gamespace.mika.MikaMemoryStore
import com.mika.gamespace.overlay.SidebarOverlayService
import com.mika.gamespace.profile.CleanupHelper
import com.mika.gamespace.profile.ProfileStateManager
import com.mika.gamespace.stats.DeviceStatsMonitor
import com.mika.gamespace.ui.components.AllGamesSheetContent
import com.mika.gamespace.ui.components.AppPickerSheetContent
import com.mika.gamespace.ui.components.CrashRecoveryDialog
import com.mika.gamespace.ui.components.EsportsChecklistDialog
import com.mika.gamespace.ui.components.FeedbackSheetContent
import com.mika.gamespace.ui.components.GameNotesSheet
import com.mika.gamespace.ui.components.GraphicsGuideSheetContent
import com.mika.gamespace.ui.components.MyMomentsSheetContent
import com.mika.gamespace.ui.components.PermissionRationaleDialog
import com.mika.gamespace.ui.components.SessionLogsSheetContent
import com.mika.gamespace.ui.components.TimersSheetContent
import com.mika.gamespace.ui.home.HomeScreen
import com.mika.gamespace.ui.home.LaunchPulseOverlay
import com.mika.gamespace.ui.mika.MikaScreen
import com.mika.gamespace.ui.performance.PerformanceScreen
import com.mika.gamespace.ui.setup.SetupScreen
import com.mika.gamespace.ui.sidebar.SidebarPreviewOverlay
import com.mika.gamespace.ui.state.AppScreen
import com.mika.gamespace.ui.state.PerformanceTabId
import com.mika.gamespace.ui.state.Phase1UiState
import com.mika.gamespace.ui.state.SidebarTabId
import com.mika.gamespace.ui.state.ToolTileId
import com.mika.gamespace.ui.theme.MikaColors
import com.mika.gamespace.ui.theme.accentColor
import com.mika.gamespace.ui.theme.brandAccent
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.util.Locale
import com.mika.gamespace.ui.theme.LocalThemePalette

private enum class RationaleKind {
    OVERLAY,
    USAGE_ACCESS,
    DND_ACCESS,
    WRITE_SETTINGS,
    CALL_SCREENING,
    MICROPHONE,
    PHONE_CALLS
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MikaGameSpaceApp(
    pendingOverlayAction: StateFlow<String?>,
    onConsumeOverlayAction: () -> Unit,
    onConsoleLandscapeChanged: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val repo = remember(context) { GameSpaceRepository.get(context) }
    val statsMonitor = remember(context) { DeviceStatsMonitor.get(context) }
    val mikaStore = remember(context) { MikaMemoryStore.get(context) }
    val scope = rememberCoroutineScope()

    val prefs by repo.state.collectAsState()
    val stats by statsMonitor.stats.collectAsState()
    val overlayRunning by repo.overlayRunning.collectAsState()
    val overlayAction by pendingOverlayAction.collectAsState()
    val isRecording by repo.isScreenRecording.collectAsState()
    val captureNotice by repo.latestCaptureNotice.collectAsState()
    val logsVersion by repo.sessionLogsVersion.collectAsState()

    var currentScreen by remember {
        mutableStateOf(if (prefs.setupCompleted) AppScreen.HOME else AppScreen.SETUP)
    }
    var selectedTab by remember { mutableStateOf(PerformanceTabId.PERFORMANCE) }
    var isSidebarOpen by remember { mutableStateOf(false) }
    var sidebarTab by remember { mutableStateOf(SidebarTabId.PERFORMANCE) }
    var toolsExpanded by remember { mutableStateOf(false) }
    var customiseMode by remember { mutableStateOf(false) }
    var brightnessFrac by remember {
        mutableFloatStateOf(
            (ProfileStateManager.readCurrentBrightness(context) ?: prefs.lockedBrightnessValue) / 255f
        )
    }

    var permissions by remember { mutableStateOf(PermissionHelper.snapshot(context)) }
    var hasMicPerm by remember { mutableStateOf(PermissionHelper.hasRecordAudio(context)) }
    var playTimeMinutes by remember { mutableStateOf<Map<String, Int>?>(null) }
    var shortcutIcons by remember { mutableStateOf<List<ImageBitmap?>>(listOf(null, null, null)) }
    var sessionLogs by remember { mutableStateOf<List<SessionLog>>(emptyList()) }

    var showAddGameSheet by remember { mutableStateOf(false) }
    var showAllGamesSheet by remember { mutableStateOf(false) }
    var showSessionLogsSheet by remember { mutableStateOf(false) }
    var showTimersSheet by remember { mutableStateOf(false) }
    var showMomentsSheet by remember { mutableStateOf(false) }
    var showNotesSheet by remember { mutableStateOf(false) }
    var showEsportsDialog by remember { mutableStateOf(false) }
    var showFeedbackSheet by remember { mutableStateOf(false) }
    var feedbackCrashPrefill by remember { mutableStateOf<CrashRecord?>(null) }
    var unseenCrash by remember { mutableStateOf<CrashRecord?>(CrashReportStore.getLatestUnseen(context)) }
    var launchingGame by remember { mutableStateOf<GameEntry?>(null) }
    var guideGame by remember { mutableStateOf<GameEntry?>(null) }
    var scanningGames by remember { mutableStateOf(false) }
    var shortcutSlotPickerIndex by remember { mutableStateOf<Int?>(null) }
    var rationaleDialog by remember { mutableStateOf<RationaleKind?>(null) }
    var pendingPostNotifAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    val timerNotice by GameTimersManager.lastFinishedNotice.collectAsState()

    val snackbarHostState = remember { SnackbarHostState() }
    val showMessage: (String) -> Unit = remember {
        { msg ->
            scope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
            }
        }
    }

    val runGameScan: (Boolean) -> Unit = { manual ->
        if (!scanningGames) {
            scanningGames = true
            scope.launch {
                val detected = GameAutoDetector.scanDetectedGames(context)
                val added = repo.addGamesAutoDetected(detected, ignoreDismissed = manual && prefs.games.isEmpty())
                scanningGames = false
                if (manual) {
                    showMessage(
                        when {
                            added > 0 -> "$added naye game auto-add ho gaye!"
                            detected.isNotEmpty() -> "Sab ${detected.size} detected games pehle se added hain."
                            else -> "Koi auto-detected game nahi mila — '+' se add karo."
                        }
                    )
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        runGameScan(false)
    }

    LaunchedEffect(currentScreen) {
        onConsoleLandscapeChanged(true)
    }

    LaunchedEffect(timerNotice) {
        val msg = timerNotice ?: return@LaunchedEffect
        GameTimersManager.consumeNotice()
        showMessage(msg)
    }

    val notificationPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        permissions = PermissionHelper.snapshot(context)
        pendingPostNotifAction?.invoke()
        pendingPostNotifAction = null
    }

    val micPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasMicPerm = granted
        if (granted) {
            MikaListenActivity.launch(context)
        } else {
            showMessage("Mic denied — aap text box se commands type kar sakte ho!")
        }
    }

    val contactsPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        permissions = PermissionHelper.snapshot(context)
        showMessage(
            if (granted) "Contacts allowed — sirf unknown callers silence hongi."
            else "Contacts denied — default safe mode active."
        )
    }

    val phonePermsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        permissions = PermissionHelper.snapshot(context)
        showMessage(
            if (permissions.hasAnswerCalls) "Phone Calls permission granted — Accept/Reject ready!"
            else "Phone permission denied — dialer/Ignore fallback active."
        )
    }

    val vpnConsentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            repo.setNetGuardEnabled(true)
            showMessage("Net Guard ON (active game launch hone par baaki apps ka net block hoga).")
        } else {
            repo.setNetGuardEnabled(false)
            showMessage("VPN consent cancel hua — Net Guard OFF rakha hai.")
        }
    }

    val callRoleLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        permissions = PermissionHelper.snapshot(context)
        if (permissions.hasCallScreeningRole) {
            repo.setCallSilencer(true)
            showMessage("Call silencer ON (unknown callers silenced, never rejected).")
        } else {
            showMessage("Call screening role skipped — app normal kaam karega.")
        }
    }

    LaunchedEffect(captureNotice) {
        captureNotice?.takeIf { it.isNotBlank() }?.let { msg ->
            showMessage(msg)
            repo.setLatestCaptureNotice(null)
        }
    }

    LaunchedEffect(logsVersion, showSessionLogsSheet) {
        sessionLogs = SessionLogStore.loadAllSessions(context)
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    permissions = PermissionHelper.snapshot(context)
                    hasMicPerm = PermissionHelper.hasRecordAudio(context)
                    statsMonitor.acquire("main_ui", includePing = prefs.livePingEnabled)
                    statsMonitor.refreshNow()
                }
                Lifecycle.Event.ON_PAUSE -> {
                    statsMonitor.setPingFast(false)
                    statsMonitor.setPingActive(false)
                    statsMonitor.release("main_ui")
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            statsMonitor.release("main_ui")
        }
    }

    LaunchedEffect(currentScreen, selectedTab, isSidebarOpen, prefs.livePingEnabled) {
        val fastMode = isSidebarOpen ||
            (currentScreen == AppScreen.PERFORMANCE_SETTINGS && selectedTab == PerformanceTabId.NETWORK)
        statsMonitor.setPingFast(fastMode)
        statsMonitor.setPingActive(prefs.livePingEnabled)
    }

    LaunchedEffect(prefs.games, permissions.hasUsageStats) {
        playTimeMinutes = if (permissions.hasUsageStats) {
            UsageStatsHelper.loadLast30DaysMinutes(
                context,
                prefs.games.map { it.packageName }.toSet()
            )
        } else null
    }

    LaunchedEffect(prefs.shortcutPackages) {
        shortcutIcons = (0..2).map { idx ->
            val pkg = prefs.shortcutPackages.getOrNull(idx) ?: return@map null
            AppLibraryLoader.loadAppIcon(context, pkg)
        }
    }

    LaunchedEffect(overlayAction) {
        when (overlayAction) {
            SidebarOverlayService.EXTRA_OPEN_SETTINGS -> {
                currentScreen = AppScreen.PERFORMANCE_SETTINGS
                onConsumeOverlayAction()
            }
            SidebarOverlayService.EXTRA_OPEN_FOCUS -> {
                currentScreen = AppScreen.PERFORMANCE_SETTINGS
                selectedTab = PerformanceTabId.FOCUS
                onConsumeOverlayAction()
            }
            SidebarOverlayService.EXTRA_OPEN_MIKA -> {
                currentScreen = AppScreen.MIKA
                onConsumeOverlayAction()
            }
            SidebarOverlayService.EXTRA_OPEN_ADD_GAME -> {
                currentScreen = AppScreen.HOME
                showAddGameSheet = true
                onConsumeOverlayAction()
            }
            SidebarOverlayService.EXTRA_OPEN_SHORTCUT_PICKER -> {
                shortcutSlotPickerIndex = prefs.shortcutPackages.indexOfFirst { it == null }.takeIf { it >= 0 } ?: 0
                onConsumeOverlayAction()
            }
            SidebarOverlayService.EXTRA_OPEN_TIMERS -> {
                showTimersSheet = true
                onConsumeOverlayAction()
            }
            SidebarOverlayService.EXTRA_OPEN_NOTES -> {
                showNotesSheet = true
                onConsumeOverlayAction()
            }
            SidebarOverlayService.EXTRA_OPEN_GALLERY -> {
                showMomentsSheet = true
                onConsumeOverlayAction()
            }
        }
    }

    val runWithNotifPrompt: (() -> Unit) -> Unit = { action ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !PermissionHelper.hasPostNotificationsPermission(context)
        ) {
            pendingPostNotifAction = action
            notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            action()
        }
    }

    val requestStartSystemOverlay: () -> Unit = {
        if (!PermissionHelper.hasOverlayPermission(context)) {
            rationaleDialog = RationaleKind.OVERLAY
        } else {
            runWithNotifPrompt {
                SidebarOverlayService.showHandle(context)
                showMessage("MIKA BOOST edge handle active!")
            }
        }
    }

    val executeLaunch: (GameEntry) -> Unit = { game ->
        val ok = AppLibraryLoader.launchApp(context, game.packageName)
        if (!ok) {
            showMessage("${game.label} launch nahi ho paya.")
        } else {
            if (PermissionHelper.hasOverlayPermission(context)) {
                SidebarOverlayService.startForGame(context, game.packageName)
            } else {
                ProfileStateManager.applyModeForSession(context, game.mode)
                showMessage("Game launched! Side bar ke liye Overlay permission allow karein.")
            }
        }
    }

    val launchGame: (GameEntry?) -> Unit = { game ->
        if (game == null) {
            showAddGameSheet = true
        } else {
            val shouldPulse = prefs.launchIntroEnabled &&
                (game.mode.name != "POWER_SAVING") &&
                ((stats.temperatureCelsius ?: 0f) < 42f)
            val trigger = {
                if (shouldPulse) launchingGame = game else executeLaunch(game)
            }
            if (PermissionHelper.hasOverlayPermission(context)) {
                runWithNotifPrompt { trigger() }
            } else {
                trigger()
            }
        }
    }

    val selectedGame = remember(prefs.games, prefs.selectedGamePackage) {
        prefs.games.firstOrNull { it.packageName == prefs.selectedGamePackage }
            ?: prefs.games.firstOrNull()
    }
    val effectiveMode = selectedGame?.mode ?: prefs.defaultMode

    val activeFilter = repo.effectiveFilterFor(selectedGame?.packageName)

    val activeTiles = buildSet {
        if (isRecording) add(ToolTileId.SCREEN_RECORDING)
        if (prefs.mistouchLockEnabled) add(ToolTileId.MISTOUCH_LOCK)
        if (prefs.blockNotificationsEnabled) add(ToolTileId.DND)
        if (prefs.championshipModeActive) add(ToolTileId.CHAMPIONSHIP_MODE)
        if (prefs.statsPillEnabled) add(ToolTileId.STATS_PILL)
        if (activeFilter.preset != com.mika.gamespace.data.ScreenFilterPreset.OFF) add(ToolTileId.SCREEN_FILTER)
    }

    val mappedUiState = Phase1UiState(
        currentScreen = currentScreen,
        selectedTab = selectedTab,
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
        isSidebarOpen = isSidebarOpen,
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
        playTimeMinutesLast30Days = selectedGame?.let { playTimeMinutes?.get(it.packageName) },
        networkType = stats.networkType
    )

    BackHandler(enabled = isSidebarOpen || (currentScreen != AppScreen.HOME && currentScreen != AppScreen.SETUP)) {
        when {
            isSidebarOpen -> {
                customiseMode = false
                isSidebarOpen = false
            }
            else -> currentScreen = AppScreen.HOME
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = currentScreen,
            transitionSpec = {
                val dur = if (mappedUiState.reduceEffects) 90 else 220
                if (targetState != AppScreen.HOME) {
                    (slideInHorizontally(tween(dur)) { it / 4 } + fadeIn(tween(dur))) togetherWith
                        fadeOut(tween(dur / 2))
                } else {
                    fadeIn(tween(dur)) togetherWith
                        (slideOutHorizontally(tween(dur)) { it / 4 } + fadeOut(tween(dur / 2)))
                }
            },
            label = "screenNav"
        ) { screen ->
            when (screen) {
                AppScreen.SETUP -> SetupScreen(
                    themeOption = prefs.themeOption,
                    onFinish = {
                        repo.setSetupCompleted(true)
                        currentScreen = AppScreen.HOME
                    },
                    onShowMessage = showMessage
                )

                AppScreen.HOME -> HomeScreen(
                    state = mappedUiState,
                    games = prefs.games,
                    selectedGame = selectedGame,
                    playTimeMinutes = playTimeMinutes,
                    permissions = permissions,
                    overlayRunning = overlayRunning,
                    consoleModeEnabled = prefs.consoleModeEnabled,
                    scanningGames = scanningGames,
                    lastSession = sessionLogs.firstOrNull(),
                    onSelectGame = { pkg -> repo.selectGame(pkg) },
                    onOpenAllGames = { showAllGamesSheet = true },
                    onOpenAddGame = { showAddGameSheet = true },
                    onRescanGames = { runGameScan(true) },
                    onOpenGuide = { game -> guideGame = game },
                    onToggleConsoleMode = { enabled ->
                        repo.setConsoleModeEnabled(enabled)
                        showMessage(
                            if (enabled) "Console X Landscape Mode ON"
                            else "Classic Portrait Mode ON"
                        )
                    },
                    onLaunchGame = launchGame,
                    onRemoveGame = { game ->
                        repo.removeGame(game.packageName)
                        showMessage("${game.label} removed.")
                    },
                    onOpenPerformance = { currentScreen = AppScreen.PERFORMANCE_SETTINGS },
                    onOpenSidebarPreview = { isSidebarOpen = true },
                    onStartSystemOverlay = requestStartSystemOverlay,
                    onOpenSessionLogs = { showSessionLogsSheet = true },
                    onOpenGallery = { showMomentsSheet = true },
                    onOpenTimers = { showTimersSheet = true },
                    onOpenNotes = { showNotesSheet = true },
                    onOpenEsportsChecklist = { showEsportsDialog = true },
                    onOpenMika = { currentScreen = AppScreen.MIKA },
                    onOpenSetup = { currentScreen = AppScreen.SETUP },
                    onOpenFeedback = {
                        feedbackCrashPrefill = null
                        showFeedbackSheet = true
                    },
                    onRequestUsageAccess = { rationaleDialog = RationaleKind.USAGE_ACCESS },
                    onSelectMode = { mode -> repo.setGameMode(selectedGame?.packageName, mode) },
                    onSelectTheme = { theme -> repo.setTheme(theme) }
                )

                AppScreen.PERFORMANCE_SETTINGS -> PerformanceScreen(
                    state = mappedUiState,
                    stats = stats,
                    permissions = permissions,
                    overlayRunning = overlayRunning,
                    livePingEnabled = prefs.livePingEnabled,
                    silenceAllIfNoContacts = prefs.silenceAllIfNoContacts,
                    warnTempC = prefs.warnTempC,
                    strongWarnTempC = prefs.strongWarnTempC,
                    onBack = { currentScreen = AppScreen.HOME },
                    onSelectTab = { selectedTab = it },
                    onSelectMode = { mode -> repo.setGameMode(selectedGame?.packageName, mode) },
                    onSelectRefreshChoice = { repo.setRefreshChoice(it) },
                    onToggleMistouch = { repo.setMistouchLock(it) },
                    dimmedClockMode = prefs.dimmedClockMode,
                    statsPillEnabled = prefs.statsPillEnabled,
                    launchIntroEnabled = prefs.launchIntroEnabled,
                    callPromptEnabled = prefs.callPromptEnabled,
                    callPromptVoiceEnabled = prefs.callPromptVoiceEnabled,
                    onToggleDimmedClock = { repo.setDimmedClockMode(it) },
                    onToggleStatsPill = { enabled ->
                        repo.setStatsPillEnabled(enabled)
                        if (enabled && !permissions.hasOverlay) {
                            rationaleDialog = RationaleKind.OVERLAY
                        } else if (enabled) {
                            runWithNotifPrompt {
                                SidebarOverlayService.startWatcher(context)
                                showMessage("Mini stats pill ON!")
                            }
                        }
                    },
                    onToggleLaunchIntro = { repo.setLaunchIntroEnabled(it) },
                    onToggleCallPrompt = { enabled ->
                        repo.setCallPromptEnabled(enabled)
                        if (enabled && (!permissions.hasAnswerCalls || !permissions.hasReadPhoneState)) {
                            rationaleDialog = RationaleKind.PHONE_CALLS
                        }
                    },
                    onToggleCallPromptVoice = { repo.setCallPromptVoiceEnabled(it) },
                    onRequestPhonePermissions = { rationaleDialog = RationaleKind.PHONE_CALLS },
                    onSelectHandleSide = { repo.setHandleSide(it) },
                    onHandleSizeChange = { repo.setHandleSize(it) },
                    onHandleOpacityChange = { repo.setHandleOpacity(it) },
                    onToggleAutoOpen = { enabled ->
                        repo.setAutoOpenInGames(enabled)
                        if (enabled) {
                            when {
                                !permissions.hasOverlay -> rationaleDialog = RationaleKind.OVERLAY
                                !permissions.hasUsageStats -> rationaleDialog = RationaleKind.USAGE_ACCESS
                                else -> runWithNotifPrompt {
                                    SidebarOverlayService.startWatcher(context)
                                    showMessage("Auto-open game watcher ON!")
                                }
                            }
                        }
                    },
                    onTempThresholdsChange = { warn, strong -> repo.setTempThresholds(warn, strong) },
                    onOpenSessionLogs = { showSessionLogsSheet = true },
                    onStartOverlay = requestStartSystemOverlay,
                    onStopOverlay = {
                        SidebarOverlayService.stop(context)
                        showMessage("MIKA BOOST overlay service stopped.")
                    },
                    onRequestOverlayPermission = { rationaleDialog = RationaleKind.OVERLAY },
                    onRequestUsageAccess = { rationaleDialog = RationaleKind.USAGE_ACCESS },
                    onRequestDndAccess = { rationaleDialog = RationaleKind.DND_ACCESS },
                    onRequestCallScreeningRole = { rationaleDialog = RationaleKind.CALL_SCREENING },
                    onRequestContactsPermission = {
                        contactsPermLauncher.launch(Manifest.permission.READ_CONTACTS)
                    },
                    onToggleLivePing = { repo.setLivePingEnabled(it) },
                    netGuardEnabled = prefs.netGuardEnabled,
                    onToggleNetGuard = { enabled ->
                        if (!enabled) {
                            repo.setNetGuardEnabled(false)
                            com.mika.gamespace.ultron.MikaNetGuardService.requestStop(context)
                            showMessage("Net Guard OFF.")
                        } else {
                            val consentIntent = com.mika.gamespace.ultron.MikaNetGuardService.prepareConsentIntent(context)
                            if (consentIntent != null) {
                                vpnConsentLauncher.launch(consentIntent)
                            } else {
                                repo.setNetGuardEnabled(true)
                                showMessage("Net Guard ON (game launch par baaki apps ka net block hoga).")
                            }
                        }
                    },
                    onToggleBlockNotifications = { enabled ->
                        repo.setBlockNotifications(enabled)
                        if (PermissionHelper.hasDndAccess(context)) {
                            ProfileStateManager.setDndEnabled(context, enabled)
                        }
                    },
                    onToggleCallSilencer = { enabled -> repo.setCallSilencer(enabled) },
                    onToggleSilenceAllNoContacts = { repo.setSilenceAllIfNoContacts(it) },
                    onShowMessage = showMessage
                )

                AppScreen.MIKA -> MikaScreen(
                    stats = stats,
                    activeMode = effectiveMode,
                    activeGamePkg = selectedGame?.packageName,
                    hasMicPermission = hasMicPerm,
                    onRequestMicPermission = { rationaleDialog = RationaleKind.MICROPHONE },
                    onToggleBubble = { enabled ->
                        if (enabled && !PermissionHelper.hasOverlayPermission(context)) {
                            mikaStore.setBubbleEnabled(false)
                            rationaleDialog = RationaleKind.OVERLAY
                        } else if (enabled) {
                            runWithNotifPrompt {
                                SidebarOverlayService.startWatcher(context)
                                showMessage("Mika floating bubble ON (3D unloaded in games).")
                            }
                        } else {
                            showMessage("Mika floating bubble OFF.")
                        }
                    },
                    onOpenFocusTab = {
                        currentScreen = AppScreen.PERFORMANCE_SETTINGS
                        selectedTab = PerformanceTabId.FOCUS
                    },
                    onBack = { currentScreen = AppScreen.HOME },
                    onShowMessage = showMessage
                )
            }
        }

        // Hide the in-app edge handle while inside MikaScreen or SetupScreen so gestures never collide
        if (currentScreen != AppScreen.MIKA && currentScreen != AppScreen.SETUP) {
            SidebarPreviewOverlay(
                state = mappedUiState,
                stats = stats,
                games = prefs.games,
                playTimeMinutes = playTimeMinutes,
                shortcutPackages = prefs.shortcutPackages,
                shortcutIcons = shortcutIcons,
                tileOrder = prefs.toolTileOrder,
                hiddenTiles = prefs.hiddenToolTiles,
                customiseMode = customiseMode,
                onOpen = { isSidebarOpen = true },
                onClose = {
                    customiseMode = false
                    isSidebarOpen = false
                },
                onSelectTab = {
                    if (it != SidebarTabId.TOOLS) customiseMode = false
                    sidebarTab = it
                },
                onSelectMode = { mode -> repo.setGameMode(selectedGame?.packageName, mode) },
                onSelectRefreshChoice = { repo.setRefreshChoice(it) },
                onBrightnessChange = { value ->
                    brightnessFrac = value
                    if (PermissionHelper.hasWriteSettings(context)) {
                        ProfileStateManager.applyBrightness(
                            context,
                            (value * 255f).toInt().coerceIn(1, 255),
                            lockManual = prefs.brightnessLockEnabled
                        )
                    } else {
                        rationaleDialog = RationaleKind.WRITE_SETTINGS
                    }
                },
                onToggleBrightnessLock = {
                    val next = !prefs.brightnessLockEnabled
                    if (next && !PermissionHelper.hasWriteSettings(context)) {
                        rationaleDialog = RationaleKind.WRITE_SETTINGS
                    } else {
                        val raw = (brightnessFrac * 255f).toInt().coerceIn(1, 255)
                        repo.setBrightnessLock(next, raw)
                        if (next) ProfileStateManager.applyBrightness(context, raw, lockManual = true)
                        else ProfileStateManager.unregisterBrightnessLockObserver(context)
                    }
                },
                onScreenDimChange = { newDim ->
                    val pkg = selectedGame?.packageName
                    val cur = repo.effectiveFilterFor(pkg)
                    repo.setGameFilter(pkg, cur.preset, cur.strength, newDim)
                },
                onToggleMore = { toolsExpanded = !toolsExpanded },
                onMoveTile = { tile, dir -> repo.moveToolTile(tile, dir) },
                onToggleTileHidden = { tile -> repo.toggleToolTileHidden(tile) },
                onResetTileLayout = { repo.resetToolLayout() },
                onTileClick = { tile ->
                    when (tile) {
                        ToolTileId.ADD_GAME -> {
                            isSidebarOpen = false
                            showAddGameSheet = true
                        }
                        ToolTileId.NETWORK -> runCatching {
                            val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY)
                            } else {
                                Intent(Settings.ACTION_WIRELESS_SETTINGS)
                            }
                            context.startActivity(intent)
                        }.onFailure {
                            runCatching { context.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS)) }
                        }
                        ToolTileId.WIFI -> runCatching {
                            val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                Intent(Settings.Panel.ACTION_WIFI)
                            } else {
                                Intent(Settings.ACTION_WIFI_SETTINGS)
                            }
                            context.startActivity(intent)
                        }.onFailure {
                            runCatching { context.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS)) }
                        }
                        ToolTileId.SYSTEM_STATUS -> {
                            val temp = stats.temperatureCelsius?.let { String.format(Locale.US, "%.1f°C", it) } ?: "--"
                            val ram = stats.freeRamMb?.let { "$it MB" } ?: "--"
                            showMessage("Temp: $temp • Thermal: ${stats.thermalStatusLabel} • Free RAM: $ram • ${stats.screenHz ?: "--"} Hz")
                        }
                        ToolTileId.CLEANUP -> {
                            scope.launch {
                                val res = CleanupHelper.runHonestCleanup(context)
                                showMessage(res.summary)
                            }
                        }
                        ToolTileId.SCREENSHOT -> {
                            isSidebarOpen = false
                            ScreenCaptureActivity.launch(context, ScreenCaptureActivity.MODE_SCREENSHOT)
                        }
                        ToolTileId.SCREEN_RECORDING -> {
                            if (isRecording) {
                                ScreenCaptureService.stopRecording(context)
                            } else {
                                isSidebarOpen = false
                                ScreenCaptureActivity.launch(context, ScreenCaptureActivity.MODE_RECORDING)
                            }
                        }
                        ToolTileId.DND -> {
                            val next = !prefs.blockNotificationsEnabled
                            if (next && !PermissionHelper.hasDndAccess(context)) {
                                rationaleDialog = RationaleKind.DND_ACCESS
                            } else {
                                repo.setBlockNotifications(next)
                                ProfileStateManager.setDndEnabled(context, next)
                                showMessage(if (next) "DND ON" else "DND OFF")
                            }
                        }
                        ToolTileId.MISTOUCH_LOCK -> {
                            val next = !prefs.mistouchLockEnabled
                            repo.setMistouchLock(next)
                            showMessage("Mistouch lock ${if (next) "ON (active during floating overlay)" else "OFF"}.")
                        }
                        ToolTileId.SCREEN_FILTER -> {
                            val nextCfg = repo.cycleScreenFilter(selectedGame?.packageName)
                            showMessage(
                                if (nextCfg.preset == com.mika.gamespace.data.ScreenFilterPreset.OFF) "Screen filter OFF"
                                else "Filter: ${nextCfg.preset.label} (${(nextCfg.strength * 100f).toInt()}%)"
                            )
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
                                ProfileStateManager.setDndEnabled(context, true)
                                if (PermissionHelper.hasWriteSettings(context)) {
                                    ProfileStateManager.applyBrightness(context, raw, lockManual = true)
                                }
                                showMessage("Championship mode ON (DND + Call silencer + Mistouch + Brightness lock).")
                            } else {
                                ProfileStateManager.restorePreviousSettings(context)
                                showMessage("Championship mode OFF — previous settings restored.")
                            }
                        }
                        ToolTileId.STATS_PILL -> {
                            val next = !prefs.statsPillEnabled
                            repo.setStatsPillEnabled(next)
                            if (next && !permissions.hasOverlay) {
                                rationaleDialog = RationaleKind.OVERLAY
                            } else if (next) {
                                SidebarOverlayService.startWatcher(context)
                                showMessage("Mini stats pill ON (drag anywhere).")
                            } else {
                                showMessage("Mini stats pill OFF.")
                            }
                        }
                        ToolTileId.TIMERS -> {
                            isSidebarOpen = false
                            showTimersSheet = true
                        }
                        ToolTileId.GAME_NOTES -> {
                            isSidebarOpen = false
                            showNotesSheet = true
                        }
                        ToolTileId.GALLERY -> {
                            isSidebarOpen = false
                            showMomentsSheet = true
                        }
                        ToolTileId.CUSTOMISE -> customiseMode = !customiseMode
                        ToolTileId.MIKA -> {
                            isSidebarOpen = false
                            currentScreen = AppScreen.MIKA
                        }
                    }
                },
                onShortcutClick = { slotIndex ->
                    val pkg = prefs.shortcutPackages.getOrNull(slotIndex)
                    if (pkg != null) {
                        isSidebarOpen = false
                        AppLibraryLoader.launchApp(context, pkg)
                    } else {
                        shortcutSlotPickerIndex = slotIndex
                    }
                },
                onSelectTheme = { repo.setTheme(it) },
                onMoreSettingsClick = {
                    isSidebarOpen = false
                    currentScreen = AppScreen.PERFORMANCE_SETTINGS
                },
                onMikaClick = {
                    isSidebarOpen = false
                    currentScreen = AppScreen.MIKA
                },
                onShowMessage = showMessage
            )
        }

        if (showAddGameSheet) {
            ModalBottomSheet(
                onDismissRequest = { showAddGameSheet = false },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                sheetMaxWidth = 860.dp,
                containerColor = LocalThemePalette.current.cardSolid,
                contentColor = MikaColors.TextPrimary
            ) {
                AppPickerSheetContent(
                    title = "Add game",
                    subtitle = "Listed via <queries> (no QUERY_ALL_PACKAGES). Detected games appear first.",
                    addedPackages = prefs.games.map { it.packageName }.toSet(),
                    onPick = { app ->
                        if (prefs.games.any { it.packageName == app.packageName }) {
                            repo.selectGame(app.packageName)
                            showMessage("${app.label} already added.")
                        } else {
                            repo.addGame(app.packageName, app.label)
                            repo.selectGame(app.packageName)
                            showMessage("${app.label} added!")
                        }
                        showAddGameSheet = false
                    },
                    onClose = { showAddGameSheet = false }
                )
            }
        }

        if (showAllGamesSheet) {
            ModalBottomSheet(
                onDismissRequest = { showAllGamesSheet = false },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                sheetMaxWidth = 860.dp,
                containerColor = LocalThemePalette.current.cardSolid,
                contentColor = MikaColors.TextPrimary
            ) {
                AllGamesSheetContent(
                    games = prefs.games,
                    playTimeMinutes = playTimeMinutes,
                    onAddClick = {
                        showAllGamesSheet = false
                        showAddGameSheet = true
                    },
                    onSelect = { game ->
                        repo.selectGame(game.packageName)
                        showAllGamesSheet = false
                    },
                    onLaunch = { game ->
                        showAllGamesSheet = false
                        launchGame(game)
                    },
                    onRemove = { game -> repo.removeGame(game.packageName) },
                    onClose = { showAllGamesSheet = false }
                )
            }
        }

        if (showSessionLogsSheet) {
            ModalBottomSheet(
                onDismissRequest = { showSessionLogsSheet = false },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                sheetMaxWidth = 860.dp,
                containerColor = LocalThemePalette.current.cardSolid,
                contentColor = MikaColors.TextPrimary
            ) {
                val brain = remember(context) { com.mika.gamespace.ultron.MikaRuntime.getBrain(context) }
                val estimatedLoad by com.mika.gamespace.ultron.MikaRuntime.eliteEstimatedLoadPct.collectAsState()
                var reportVersion by remember { androidx.compose.runtime.mutableIntStateOf(0) }
                val ultronStats = remember(reportVersion, showSessionLogsSheet) { brain.core.sessionStats }
                SessionLogsSheetContent(
                    logs = sessionLogs,
                    ultronStats = ultronStats,
                    estimatedSocLoadPct = estimatedLoad,
                    onResetUltronStats = {
                        brain.core.resetSessionStats()
                        reportVersion++
                        showMessage("Post-match report stats reset.")
                    },
                    onClearAll = {
                        scope.launch {
                            SessionLogStore.deleteAllSessions(context)
                            sessionLogs = emptyList()
                            showMessage("Session logs cleared.")
                        }
                    },
                    onClose = { showSessionLogsSheet = false }
                )
            }
        }

        shortcutSlotPickerIndex?.let { slotIndex ->
            ModalBottomSheet(
                onDismissRequest = { shortcutSlotPickerIndex = null },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                sheetMaxWidth = 860.dp,
                containerColor = LocalThemePalette.current.cardSolid,
                contentColor = MikaColors.TextPrimary
            ) {
                val existing = prefs.shortcutPackages.getOrNull(slotIndex)
                AppPickerSheetContent(
                    title = "Rail shortcut #${slotIndex + 1}",
                    subtitle = "Side bar left rail par quick-launch app chuno.",
                    addedPackages = listOfNotNull(existing).toSet(),
                    allowClearLabel = if (existing != null) "Clear this slot" else null,
                    onClear = {
                        repo.setShortcut(slotIndex, null)
                        shortcutSlotPickerIndex = null
                    },
                    onPick = { app ->
                        repo.setShortcut(slotIndex, app.packageName)
                        shortcutSlotPickerIndex = null
                        showMessage("Shortcut #${slotIndex + 1}: ${app.label}")
                    },
                    onClose = { shortcutSlotPickerIndex = null }
                )
            }
        }

        if (showTimersSheet) {
            ModalBottomSheet(
                onDismissRequest = { showTimersSheet = false },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                sheetMaxWidth = 860.dp,
                containerColor = LocalThemePalette.current.cardSolid,
                contentColor = MikaColors.TextPrimary
            ) {
                TimersSheetContent(
                    accent = prefs.themeOption.brandAccent(),
                    onShowMessage = showMessage,
                    onClose = { showTimersSheet = false }
                )
            }
        }

        if (showMomentsSheet) {
            ModalBottomSheet(
                onDismissRequest = { showMomentsSheet = false },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                sheetMaxWidth = 860.dp,
                containerColor = LocalThemePalette.current.cardSolid,
                contentColor = MikaColors.TextPrimary
            ) {
                MyMomentsSheetContent(
                    accent = prefs.themeOption.brandAccent(),
                    onShowMessage = showMessage,
                    onClose = { showMomentsSheet = false }
                )
            }
        }

        if (showNotesSheet) {
            GameNotesSheet(
                games = prefs.games,
                initialGamePackage = selectedGame?.packageName,
                accent = prefs.themeOption.brandAccent(),
                onDismiss = { showNotesSheet = false }
            )
        }

        guideGame?.let { target ->
            val currentTarget = prefs.games.firstOrNull { it.packageName == target.packageName } ?: target
            val targetFilter = repo.effectiveFilterFor(currentTarget.packageName)
            val hasCustomFilter = currentTarget.packageName in prefs.perGameFilters
            ModalBottomSheet(
                onDismissRequest = { guideGame = null },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                sheetMaxWidth = 920.dp,
                containerColor = LocalThemePalette.current.cardSolid,
                contentColor = MikaColors.TextPrimary
            ) {
                GraphicsGuideSheetContent(
                    game = currentTarget,
                    accent = LocalThemePalette.current.primary,
                    filterPreset = targetFilter.preset,
                    filterStrength = targetFilter.strength,
                    dimLevel = targetFilter.dim,
                    hasOverlayPermission = permissions.hasOverlay,
                    hasCustomFilter = hasCustomFilter,
                    onSelectGameMode = { mode ->
                        repo.setGameMode(currentTarget.packageName, mode)
                        guideGame = currentTarget.copy(mode = mode)
                        showMessage("${currentTarget.label} profile: ${mode.title}")
                    },
                    onFilterChange = { preset, strength, dim ->
                        repo.setGameFilter(currentTarget.packageName, preset, strength, dim)
                    },
                    onResetFilterToGlobal = {
                        repo.clearGameFilter(currentTarget.packageName)
                        showMessage("${currentTarget.label} filter reset to default.")
                    },
                    onOpenDisplaySettings = {
                        runCatching {
                            context.startActivity(
                                Intent(Settings.ACTION_DISPLAY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }.onFailure { showMessage("Display settings open nahi ho paayi.") }
                    },
                    onLaunchGame = {
                        guideGame = null
                        executeLaunch(currentTarget)
                    },
                    onSaved = showMessage,
                    onClose = { guideGame = null }
                )
            }
        }

        if (showEsportsDialog) {
            EsportsChecklistDialog(
                prefs = prefs,
                perms = permissions,
                stats = stats,
                accent = prefs.themeOption.brandAccent(),
                onConfirmActivate = {
                    repo.setChampionshipMode(true)
                    repo.setBlockNotifications(true)
                    repo.setCallSilencer(true)
                    repo.setMistouchLock(true)
                    val raw = (brightnessFrac * 255f).toInt().coerceIn(1, 255)
                    repo.setBrightnessLock(true, raw)
                    if (PermissionHelper.hasDndAccess(context)) {
                        ProfileStateManager.setDndEnabled(context, true)
                    }
                    if (PermissionHelper.hasWriteSettings(context)) {
                        ProfileStateManager.applyBrightness(context, raw, lockManual = true)
                    }
                    showMessage("Esports / Championship mode ON (allowed controls applied).")
                },
                onTurnOff = {
                    repo.setChampionshipMode(false)
                    repo.setBlockNotifications(false)
                    repo.setCallSilencer(false)
                    repo.setMistouchLock(false)
                    repo.setBrightnessLock(false, prefs.lockedBrightnessValue)
                    ProfileStateManager.restorePreviousSettings(context)
                    showMessage("Esports mode OFF — previous settings restored.")
                },
                onOpenFocus = {
                    currentScreen = AppScreen.PERFORMANCE_SETTINGS
                    selectedTab = PerformanceTabId.FOCUS
                },
                onDismiss = { showEsportsDialog = false }
            )
        }

        rationaleDialog?.let { kind ->
            when (kind) {
                RationaleKind.OVERLAY -> PermissionRationaleDialog(
                    title = "Display over other apps",
                    reason = "Game ke upar MIKA BOOST side bar, mistouch lock, stats pill aur Mika bubble/3D dikhane ke liye ye permission chahiye.",
                    confirmLabel = "Open settings",
                    onConfirm = {
                        rationaleDialog = null
                        PermissionHelper.openOverlaySettings(context)
                    },
                    onDismiss = { rationaleDialog = null }
                )
                RationaleKind.USAGE_ACCESS -> PermissionRationaleDialog(
                    title = "Usage access",
                    reason = "30-day play time ('Played X min') aur game launch detect karke auto-open handle dikhane ke liye chahiye.",
                    confirmLabel = "Open settings",
                    onConfirm = {
                        rationaleDialog = null
                        PermissionHelper.openUsageAccessSettings(context)
                    },
                    onDismiss = { rationaleDialog = null }
                )
                RationaleKind.DND_ACCESS -> PermissionRationaleDialog(
                    title = "Do Not Disturb access",
                    reason = "Gaming ke dauran notifications block karne ke liye chahiye. Game band hote hi purani DND setting restore ho jayegi.",
                    confirmLabel = "Open settings",
                    onConfirm = {
                        rationaleDialog = null
                        PermissionHelper.openDndAccessSettings(context)
                    },
                    onDismiss = { rationaleDialog = null }
                )
                RationaleKind.WRITE_SETTINGS -> PermissionRationaleDialog(
                    title = "Modify system settings",
                    reason = "In-game brightness slider, brightness lock, aur Power saving brightness cap ke liye chahiye.",
                    confirmLabel = "Open settings",
                    onConfirm = {
                        rationaleDialog = null
                        PermissionHelper.openWriteSettings(context)
                    },
                    onDismiss = { rationaleDialog = null }
                )
                RationaleKind.CALL_SCREENING -> PermissionRationaleDialog(
                    title = "Call screening role",
                    reason = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        "Unknown incoming SIM calls ko sirf silence karne ke liye (reject kabhi nahi)."
                    } else {
                        "Call screening role Android 10+ (API 29+) par hi supported hai. Is phone par ye feature available nahi hai."
                    },
                    confirmLabel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) "Allow role" else "OK",
                    onConfirm = {
                        rationaleDialog = null
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            val roleIntent = PermissionHelper.createCallScreeningRoleIntent(context)
                            if (roleIntent != null) callRoleLauncher.launch(roleIntent)
                            else showMessage("Call screening role unavailable on this device.")
                        } else {
                            showMessage("Call screening role requires Android 10+.")
                        }
                    },
                    onDismiss = { rationaleDialog = null }
                )
                RationaleKind.MICROPHONE -> PermissionRationaleDialog(
                    title = "Microphone permission",
                    reason = "Mika se Hinglish voice commands bolne ke liye mic chahiye. Deny karne par bhi text box aur pura Game Space chalega.",
                    confirmLabel = "Allow mic",
                    onConfirm = {
                        rationaleDialog = null
                        micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    },
                    onDismiss = { rationaleDialog = null }
                )
                RationaleKind.PHONE_CALLS -> PermissionRationaleDialog(
                    title = "Phone Calls permission (optional)",
                    reason = "\"Call uthaun?\" banner ke Accept / Reject buttons ke liye. Kabhi auto-answer ya auto-reject nahi hota. Deny karne par bhi Ignore aur dialer fallback chalega.",
                    confirmLabel = "Allow",
                    onConfirm = {
                        rationaleDialog = null
                        phonePermsLauncher.launch(
                            arrayOf(
                                Manifest.permission.ANSWER_PHONE_CALLS,
                                Manifest.permission.READ_PHONE_STATE
                            )
                        )
                    },
                    onDismiss = { rationaleDialog = null }
                )
            }
        }

        launchingGame?.let { target ->
            LaunchPulseOverlay(
                gameLabel = target.label,
                accent = target.mode.accentColor(),
                secondaryAccent = LocalThemePalette.current.secondary,
                onLaunchNow = { executeLaunch(target) },
                onFinished = { launchingGame = null }
            )
        }

        if (showFeedbackSheet) {
            ModalBottomSheet(
                onDismissRequest = {
                    showFeedbackSheet = false
                    feedbackCrashPrefill = null
                },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                sheetMaxWidth = 860.dp,
                containerColor = LocalThemePalette.current.cardSolid,
                contentColor = MikaColors.TextPrimary
            ) {
                FeedbackSheetContent(
                    accent = prefs.themeOption.brandAccent(),
                    prefillCrash = feedbackCrashPrefill,
                    onShowMessage = showMessage,
                    onClose = {
                        showFeedbackSheet = false
                        feedbackCrashPrefill = null
                    }
                )
            }
        }

        unseenCrash?.let { record ->
            CrashRecoveryDialog(
                record = record,
                accent = prefs.themeOption.brandAccent(),
                onReport = {
                    CrashReportStore.markSeen(context, record.id)
                    unseenCrash = null
                    feedbackCrashPrefill = record
                    showFeedbackSheet = true
                },
                onCopy = {
                    CrashReportStore.copyToClipboard(context, "Mika Crash Log", record.log)
                    CrashReportStore.markSeen(context, record.id)
                    unseenCrash = null
                    showMessage("Crash log copied!")
                },
                onDismiss = {
                    CrashReportStore.markSeen(context, record.id)
                    unseenCrash = null
                }
            )
        }

        guideGame?.let { target ->
            val previewFilter = repo.effectiveFilterFor(target.packageName)
            val previewArgb = com.mika.gamespace.overlay.ScreenFilterMath.computeArgb(
                previewFilter.preset,
                previewFilter.strength,
                previewFilter.dim
            )
            if (previewArgb != 0) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(previewArgb))
                )
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .safeDrawingPadding()
                .padding(bottom = 88.dp, start = 16.dp, end = 16.dp)
        ) { data ->
            Snackbar(
                snackbarData = data,
                containerColor = LocalThemePalette.current.cardSolid.copy(alpha = 0.94f),
                contentColor = MikaColors.TextPrimary
            )
        }
    }
}
