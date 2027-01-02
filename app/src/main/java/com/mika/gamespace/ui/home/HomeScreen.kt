package com.mika.gamespace.ui.home

import android.content.res.Configuration
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ViewSidebar
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.MilitaryTech
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Language
import com.mika.gamespace.BuildConfig
import com.mika.gamespace.data.AppLanguage
import com.mika.gamespace.data.AppLanguageStore
import com.mika.gamespace.data.GameEntry
import com.mika.gamespace.data.LocalAppLanguage
import com.mika.gamespace.data.LocalAppStrings
import com.mika.gamespace.data.PermissionsSnapshot
import com.mika.gamespace.data.SessionLog
import com.mika.gamespace.ui.components.LazyAppIcon
import com.mika.gamespace.ui.state.AppThemeOption
import com.mika.gamespace.ui.state.GamingMode
import com.mika.gamespace.ui.state.Phase1UiState
import com.mika.gamespace.ui.theme.LocalThemePalette
import com.mika.gamespace.ui.theme.MikaColors
import com.mika.gamespace.ui.theme.MikaMotion
import com.mika.gamespace.ui.theme.accentColor
import com.mika.gamespace.ui.theme.backgroundColors
import com.mika.gamespace.ui.theme.brandAccent
import com.mika.gamespace.ui.theme.liquidAmbientMesh
import com.mika.gamespace.ui.theme.liquidGlassPill
import com.mika.gamespace.ui.theme.liquidGlassPrimaryCta
import com.mika.gamespace.ui.theme.liquidGlassSurface
import com.mika.gamespace.ui.theme.liquidPressGlow
import com.mika.gamespace.ui.theme.neonSheenSweep
import com.mika.gamespace.ui.theme.palette
import com.mika.gamespace.ui.theme.tilePressScale
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    state: Phase1UiState,
    games: List<GameEntry>,
    selectedGame: GameEntry?,
    playTimeMinutes: Map<String, Int>?,
    permissions: PermissionsSnapshot,
    overlayRunning: Boolean,
    consoleModeEnabled: Boolean = true,
    scanningGames: Boolean = false,
    lastSession: SessionLog? = null,
    onSelectGame: (String) -> Unit,
    onOpenAllGames: () -> Unit,
    onOpenAddGame: () -> Unit,
    onRescanGames: () -> Unit = {},
    onOpenGuide: (GameEntry) -> Unit = {},
    onToggleConsoleMode: (Boolean) -> Unit = {},
    onLaunchGame: (GameEntry?) -> Unit,
    onRemoveGame: (GameEntry) -> Unit,
    onOpenPerformance: () -> Unit,
    onOpenSidebarPreview: () -> Unit,
    onStartSystemOverlay: () -> Unit,
    onOpenSessionLogs: () -> Unit,
    onOpenGallery: () -> Unit,
    onOpenTimers: () -> Unit,
    onOpenNotes: () -> Unit,
    onOpenEsportsChecklist: () -> Unit,
    onOpenMika: () -> Unit,
    onOpenSetup: () -> Unit = {},
    onOpenFeedback: () -> Unit = {},
    onRequestUsageAccess: () -> Unit,
    onSelectMode: (GamingMode) -> Unit,
    onSelectTheme: (AppThemeOption) -> Unit
) {
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val lifecycleOwner = LocalLifecycleOwner.current
    var isResumed by remember {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, _ ->
            isResumed = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var showMenuSheet by remember { mutableStateOf(false) }
    var showMoreSheet by remember { mutableStateOf(false) }

    val tp = LocalThemePalette.current
    val shouldAnimateArt = isResumed && !state.reduceEffects && !state.isSidebarOpen
    val playedMinutes = selectedGame?.let { playTimeMinutes?.get(it.packageName) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(tp.bgTop, tp.bgMid, tp.bgBottom)))
            .liquidAmbientMesh(primary = tp.primary, secondary = tp.secondary, enabled = !state.reduceEffects)
    ) {
        if (consoleModeEnabled) {
            ConsoleHomeView(
                state = state,
                games = games,
                selectedGame = selectedGame,
                playTimeMinutes = playTimeMinutes,
                hasUsageAccess = permissions.hasUsageStats,
                overlayRunning = overlayRunning,
                scanningGames = scanningGames,
                lastSession = lastSession,
                onSelectGame = onSelectGame,
                onLaunchGame = onLaunchGame,
                onRescanGames = onRescanGames,
                onOpenAddGame = onOpenAddGame,
                onOpenMenu = { showMenuSheet = true },
                onOpenMore = { showMoreSheet = true },
                onOpenGuide = onOpenGuide,
                onOpenPerformance = onOpenPerformance,
                onOpenSessionLogs = onOpenSessionLogs,
                onOpenMika = onOpenMika,
                onRequestUsageAccess = onRequestUsageAccess,
                onSwitchToClassic = { onToggleConsoleMode(false) }
            )
        } else {
            if (isLandscape) {
                HomeLandscapeLayout(
                    state = state,
                    games = games,
                    selectedGame = selectedGame,
                    playedMinutes = playedMinutes,
                    overlayRunning = overlayRunning,
                    animateArt = shouldAnimateArt,
                    lastSession = lastSession,
                    onSelectGame = onSelectGame,
                    onOpenAllGames = onOpenAllGames,
                    onOpenAddGame = onOpenAddGame,
                    onMenuClick = { showMenuSheet = true },
                    onMoreClick = { showMoreSheet = true },
                    onOpenPerformance = onOpenPerformance,
                    onOpenSessionLogs = onOpenSessionLogs,
                    onOpenGuide = {
                        val target = selectedGame
                        if (target != null) onOpenGuide(target) else onOpenAddGame()
                    },
                    onOpenMika = onOpenMika,
                    onSwitchToConsole = { onToggleConsoleMode(true) },
                    onLaunchClick = { onLaunchGame(selectedGame) }
                )
            } else {
                NeonGlassCubesArt(
                    animate = shouldAnimateArt,
                    accentGlow = tp.primary,
                    secondaryGlow = tp.secondary,
                    selectionPulseKey = selectedGame?.packageName,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = 100.dp, bottom = 72.dp)
                )
                HomePortraitLayout(
                    state = state,
                    games = games,
                    selectedGame = selectedGame,
                    playedMinutes = playedMinutes,
                    hasUsageAccess = permissions.hasUsageStats,
                    overlayRunning = overlayRunning,
                    animateSheen = shouldAnimateArt,
                    onSelectGame = onSelectGame,
                    onOpenAllGames = onOpenAllGames,
                    onOpenAddGame = onOpenAddGame,
                    onRequestUsageAccess = onRequestUsageAccess,
                    onMenuClick = { showMenuSheet = true },
                    onMoreClick = { showMoreSheet = true },
                    onOpenPerformance = onOpenPerformance,
                    onLaunchClick = { onLaunchGame(selectedGame) }
                )
            }
        }

        if (showMenuSheet) {
            ModalBottomSheet(
                onDismissRequest = { showMenuSheet = false },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                containerColor = tp.cardSolid,
                contentColor = MikaColors.TextPrimary
            ) {
                HomeMenuSheetContent(
                    state = state,
                    overlayRunning = overlayRunning,
                    hasOverlayPerm = permissions.hasOverlay,
                    hasUsagePerm = permissions.hasUsageStats,
                    consoleModeEnabled = consoleModeEnabled,
                    onToggleConsoleMode = {
                        showMenuSheet = false
                        onToggleConsoleMode(!consoleModeEnabled)
                    },
                    onOpenPerformance = {
                        showMenuSheet = false
                        onOpenPerformance()
                    },
                    onOpenSidebarPreview = {
                        showMenuSheet = false
                        onOpenSidebarPreview()
                    },
                    onStartSystemOverlay = {
                        showMenuSheet = false
                        onStartSystemOverlay()
                    },
                    onOpenSessionLogs = {
                        showMenuSheet = false
                        onOpenSessionLogs()
                    },
                    onOpenGallery = {
                        showMenuSheet = false
                        onOpenGallery()
                    },
                    onOpenTimers = {
                        showMenuSheet = false
                        onOpenTimers()
                    },
                    onOpenNotes = {
                        showMenuSheet = false
                        onOpenNotes()
                    },
                    onOpenEsportsChecklist = {
                        showMenuSheet = false
                        onOpenEsportsChecklist()
                    },
                    onOpenMika = {
                        showMenuSheet = false
                        onOpenMika()
                    },
                    onOpenSetup = {
                        showMenuSheet = false
                        onOpenSetup()
                    },
                    onOpenFeedback = {
                        showMenuSheet = false
                        onOpenFeedback()
                    },
                    onRequestUsageAccess = {
                        showMenuSheet = false
                        onRequestUsageAccess()
                    },
                    onSelectTheme = onSelectTheme,
                    onClose = { showMenuSheet = false }
                )
            }
        }

        if (showMoreSheet) {
            ModalBottomSheet(
                onDismissRequest = { showMoreSheet = false },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                containerColor = tp.cardSolid,
                contentColor = MikaColors.TextPrimary
            ) {
                PerGameMoreSheetContent(
                    game = selectedGame,
                    selectedMode = state.selectedMode,
                    onSelectMode = onSelectMode,
                    onRemoveClicked = {
                        showMoreSheet = false
                        if (selectedGame != null) onRemoveGame(selectedGame)
                    },
                    onClose = { showMoreSheet = false }
                )
            }
        }
    }
}

@Composable
private fun HomePortraitLayout(
    state: Phase1UiState,
    games: List<GameEntry>,
    selectedGame: GameEntry?,
    playedMinutes: Int?,
    hasUsageAccess: Boolean,
    overlayRunning: Boolean,
    animateSheen: Boolean,
    onSelectGame: (String) -> Unit,
    onOpenAllGames: () -> Unit,
    onOpenAddGame: () -> Unit,
    onRequestUsageAccess: () -> Unit,
    onMenuClick: () -> Unit,
    onMoreClick: () -> Unit,
    onOpenPerformance: () -> Unit,
    onLaunchClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .padding(horizontal = 20.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(
                onClick = onMenuClick,
                modifier = Modifier
                    .size(44.dp)
                    .tilePressScale(reduceEffects = state.reduceEffects)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Menu,
                    contentDescription = "Menu",
                    tint = MikaColors.TextPrimary,
                    modifier = Modifier.size(28.dp)
                )
            }

            val str = LocalAppStrings.current
            val tp = LocalThemePalette.current
            Box(
                modifier = Modifier
                    .clip(tp.shape(12))
                    .background(if (overlayRunning) tp.primary.copy(alpha = 0.16f) else tp.cardSurface.copy(alpha = 0.72f))
                    .border(
                        1.dp,
                        if (overlayRunning) tp.primary.copy(alpha = 0.65f) else tp.cardBorder,
                        tp.shape(12)
                    )
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    text = if (overlayRunning) str.overlayActive else "v${BuildConfig.VERSION_NAME} • Live",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (overlayRunning) tp.primary else MikaColors.TextSecondary
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        GameIconRow(
            games = games,
            selectedPackage = selectedGame?.packageName,
            reduceEffects = state.reduceEffects,
            onAllGamesClick = onOpenAllGames,
            onGameClick = onSelectGame,
            onAddClick = onOpenAddGame
        )

        Spacer(modifier = Modifier.height(22.dp))

        val homeStr = LocalAppStrings.current
        val homeTp = LocalThemePalette.current
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                AnimatedContent(
                    targetState = Triple(selectedGame?.label ?: homeStr.noGameAdded, playedMinutes, state.selectedMode.title),
                    transitionSpec = {
                        val dur = if (state.reduceEffects) 80 else 220
                        (slideInVertically(tween(dur)) { it / 3 } + fadeIn(tween(dur))) togetherWith
                            (slideOutVertically(tween(dur / 2)) { -it / 4 } + fadeOut(tween(dur / 2)))
                    },
                    label = "homeTitleSwitch"
                ) { (title, minutes, modeTitle) ->
                    Column {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.displaySmall.copy(fontSize = 32.sp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        val playedLabel = minutes?.toString() ?: "--"
                        Text(
                            text = homeStr.playedIn30Days(playedLabel),
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = MikaColors.TextPrimary.copy(alpha = 0.88f),
                                fontWeight = FontWeight.Medium
                            )
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        if (selectedGame != null && !hasUsageAccess) {
                            Text(
                                text = homeStr.allowUsageHint,
                                style = MaterialTheme.typography.bodySmall.copy(color = homeTp.primary),
                                modifier = Modifier.clickable(onClick = onRequestUsageAccess)
                            )
                        } else {
                            Text(
                                text = homeStr.modeLabel(modeTitle),
                                style = MaterialTheme.typography.bodySmall.copy(color = MikaColors.TextSecondary)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            RoundMoreButton(
                reduceEffects = state.reduceEffects,
                onClick = onMoreClick
            )
        }

        Spacer(modifier = Modifier.weight(1f))

        BottomActionBar(
            launchLabel = if (selectedGame != null) homeStr.launch else homeStr.addGame,
            reduceEffects = state.reduceEffects,
            animateSheen = animateSheen,
            onOpenPerformance = onOpenPerformance,
            onLaunchClick = onLaunchClick
        )
        Spacer(modifier = Modifier.height(8.dp))
    }
}

@Composable
private fun HomeLandscapeLayout(
    state: Phase1UiState,
    games: List<GameEntry>,
    selectedGame: GameEntry?,
    playedMinutes: Int?,
    overlayRunning: Boolean,
    animateArt: Boolean,
    lastSession: SessionLog? = null,
    onSelectGame: (String) -> Unit,
    onOpenAllGames: () -> Unit,
    onOpenAddGame: () -> Unit,
    onMenuClick: () -> Unit,
    onMoreClick: () -> Unit,
    onOpenPerformance: () -> Unit,
    onOpenSessionLogs: () -> Unit = {},
    onOpenGuide: () -> Unit,
    onOpenMika: () -> Unit,
    onSwitchToConsole: () -> Unit,
    onLaunchClick: () -> Unit
) {
    val tp = LocalThemePalette.current
    val modeAccent = (selectedGame?.mode ?: state.selectedMode).accentColor()
    val pillShape = if (tp.chamfered) tp.shape(10) else RoundedCornerShape(999.dp)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Floating Liquid Glass Top HUD Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .liquidGlassSurface(
                    shape = if (tp.chamfered) tp.shape(14) else RoundedCornerShape(999.dp),
                    baseColor = tp.cardSolid,
                    accent = tp.secondary,
                    alpha = 0.44f,
                    reduceEffects = state.reduceEffects
                )
                .padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .liquidPressGlow(reduceEffects = state.reduceEffects)
                        .liquidGlassPill(
                            shape = CircleShape,
                            accent = tp.primary,
                            tintFill = tp.cardSolid,
                            reduceEffects = state.reduceEffects
                        )
                        .clickable(onClick = onMenuClick),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Rounded.Menu,
                        contentDescription = "Menu",
                        tint = MikaColors.TextPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Row(
                    modifier = Modifier
                        .liquidGlassPill(
                            shape = pillShape,
                            accent = if (overlayRunning) MikaColors.StatusGoodGreen else tp.primary,
                            tintFill = tp.cardSolid,
                            highlighted = overlayRunning,
                            reduceEffects = state.reduceEffects
                        )
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(if (overlayRunning) MikaColors.StatusGoodGreen else tp.primary)
                    )
                    Text(
                        text = if (overlayRunning) "Boost live" else "v${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            color = MikaColors.TextPrimary
                        ),
                        maxLines = 1
                    )
                }
            }

            // Center live honest telemetry pills
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                GlassTelemetryPill("BAT", state.batteryPercent?.let { "$it%" } ?: "--", MikaColors.StatusGoodGreen, state.reduceEffects)
                val tempVal = state.temperatureCelsius
                GlassTelemetryPill(
                    "TEMP",
                    tempVal?.let { "${it}°C" } ?: "--",
                    when {
                        tempVal == null -> MikaColors.TextSecondary
                        tempVal >= 42 -> MikaColors.ArcHeatHigh
                        tempVal >= 38 -> MikaColors.StatusWarnAmber
                        else -> MikaColors.StatusGoodGreen
                    },
                    state.reduceEffects
                )
                GlassTelemetryPill(
                    "RAM",
                    state.freeRamMb?.let { String.format(Locale.US, "%.1fG", it / 1024f) } ?: "--",
                    MikaColors.TextPrimary,
                    state.reduceEffects
                )
                GlassTelemetryPill("HZ", state.screenHz?.let { "$it" } ?: "--", tp.secondary, state.reduceEffects)
            }

            // Right quick pills: Mika + Console X
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .liquidPressGlow(reduceEffects = state.reduceEffects)
                        .liquidGlassPill(
                            shape = pillShape,
                            accent = tp.secondary,
                            tintFill = tp.cardSolid,
                            reduceEffects = state.reduceEffects
                        )
                        .clickable(onClick = onOpenMika)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = "Mika", tint = tp.secondary, modifier = Modifier.size(14.dp))
                    Text("Mika", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold, color = MikaColors.TextPrimary))
                }
                Row(
                    modifier = Modifier
                        .liquidPressGlow(reduceEffects = state.reduceEffects)
                        .liquidGlassPill(
                            shape = pillShape,
                            accent = tp.primary,
                            tintFill = tp.cardSolid,
                            reduceEffects = state.reduceEffects
                        )
                        .clickable(onClick = onSwitchToConsole)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(Icons.Rounded.SportsEsports, contentDescription = "Console X", tint = tp.primary, modifier = Modifier.size(14.dp))
                    Text("Console", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold, color = MikaColors.TextPrimary))
                }
            }
        }

        // Main Split Stage: Left Liquid Glass Command Deck | Right Dedicated Cubes Showcase
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .weight(0.56f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically)
            ) {
                // Hero Liquid Glass Game Card (docked title + playtime + three-dot menu + icon dock)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .liquidGlassSurface(
                            shape = tp.shape(24),
                            baseColor = tp.cardSolid,
                            accent = modeAccent,
                            alpha = 0.56f,
                            reduceEffects = state.reduceEffects
                        )
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        AnimatedContent(
                            targetState = (selectedGame?.label ?: "No game added") to playedMinutes,
                            transitionSpec = {
                                val dur = if (state.reduceEffects) 80 else 200
                                (slideInVertically(tween(dur)) { it / 3 } + fadeIn(tween(dur))) togetherWith
                                    fadeOut(tween(dur / 2))
                            },
                            modifier = Modifier.weight(1f),
                            label = "homeLandscapeTitleSwitch"
                        ) { (title, minutes) ->
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .clip(pillShape)
                                            .background(modeAccent.copy(alpha = 0.20f))
                                            .border(0.8.dp, modeAccent.copy(alpha = 0.65f), pillShape)
                                            .padding(horizontal = 8.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = (selectedGame?.mode ?: state.selectedMode).title,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                color = modeAccent,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 10.sp
                                            )
                                        )
                                    }
                                    Text(
                                        text = "Played ${minutes ?: "--"} min (30d)",
                                        style = MaterialTheme.typography.labelSmall.copy(color = MikaColors.TextSecondary)
                                    )
                                }
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.headlineMedium.copy(fontSize = 23.sp),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        RoundMoreButton(reduceEffects = state.reduceEffects, onClick = onMoreClick)
                    }

                    // Recessed Liquid Glass Icon Dock
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(tp.shape(18))
                            .background(Color(0x3D090D14))
                            .border(0.75.dp, Color(0x1EFFFFFF), tp.shape(18))
                            .padding(horizontal = 10.dp, vertical = 10.dp)
                    ) {
                        GameIconRow(
                            games = games,
                            selectedPackage = selectedGame?.packageName,
                            reduceEffects = state.reduceEffects,
                            onAllGamesClick = onOpenAllGames,
                            onGameClick = onSelectGame,
                            onAddClick = onOpenAddGame
                        )
                    }

                    // Honest Last Match Quick Badge (hidden when no session log exists)
                    if (lastSession != null) {
                        val peakStr = lastSession.peakTempC?.let { String.format(Locale.US, "%.0f°C", it) } ?: "--"
                        val batStr = lastSession.batteryDeltaPercent?.let { "${if (it > 0) "+" else ""}$it%" } ?: "--"
                        val ramStr = lastSession.minFreeRamMb?.let { "${it}MB" } ?: "--"
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .liquidPressGlow(reduceEffects = state.reduceEffects)
                                .liquidGlassPill(
                                    shape = pillShape,
                                    accent = tp.secondary,
                                    tintFill = tp.cardSolid,
                                    reduceEffects = state.reduceEffects
                                )
                                .clickable(onClick = onOpenSessionLogs)
                                .padding(horizontal = 11.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Last match: ${lastSession.gameLabel}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = MikaColors.TextPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 10.sp
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "Peak $peakStr • Bat $batStr • Min $ramStr",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = tp.secondary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 9.5.sp
                                ),
                                maxLines = 1
                            )
                        }
                    }
                }

                // Bottom Liquid Glass Action Dock
                BottomActionBar(
                    launchLabel = if (selectedGame != null) "Launch" else "Add game",
                    reduceEffects = state.reduceEffects,
                    animateSheen = animateArt,
                    showGuideButton = true,
                    onOpenPerformance = onOpenPerformance,
                    onOpenGuide = onOpenGuide,
                    onLaunchClick = onLaunchClick
                )
            }

            // Right 44%: Dedicated Neon Glass Cubes Showcase (zero overlapping buttons!)
            Box(
                modifier = Modifier
                    .weight(0.44f)
                    .fillMaxHeight()
                    .padding(vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                NeonGlassCubesArt(
                    animate = animateArt,
                    accentGlow = tp.primary,
                    secondaryGlow = tp.secondary,
                    selectionPulseKey = selectedGame?.packageName,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}

@Composable
private fun GlassTelemetryPill(
    label: String,
    value: String,
    valueColor: Color,
    reduceEffects: Boolean
) {
    Row(
        modifier = Modifier
            .liquidGlassPill(
                shape = RoundedCornerShape(999.dp),
                accent = valueColor.copy(alpha = 0.65f),
                tintFill = Color(0xFF0E1522),
                reduceEffects = reduceEffects
            )
            .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, color = MikaColors.TextSecondary)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = valueColor)
        )
    }
}

@Composable
private fun GameIconRow(
    games: List<GameEntry>,
    selectedPackage: String?,
    reduceEffects: Boolean,
    onAllGamesClick: () -> Unit,
    onGameClick: (String) -> Unit,
    onAddClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        val rowTp = LocalThemePalette.current
        // All-games glass controller tile
        Box(
            modifier = Modifier
                .size(46.dp)
                .liquidPressGlow(reduceEffects = reduceEffects)
                .liquidGlassPrimaryCta(
                    shape = rowTp.shape(14),
                    primary = Color(0xFF2EDB57),
                    secondary = Color(0xFF14B866),
                    reduceEffects = reduceEffects
                )
                .clickable(onClick = onAllGamesClick),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.SportsEsports,
                contentDescription = "All games",
                tint = Color.White,
                modifier = Modifier.size(24.dp)
            )
        }

        if (games.isEmpty()) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .liquidPressGlow(reduceEffects = reduceEffects)
                    .liquidGlassPill(
                        shape = rowTp.shape(15),
                        accent = rowTp.primary,
                        tintFill = rowTp.cardSolid,
                        highlighted = true,
                        reduceEffects = reduceEffects
                    )
                    .clickable(onClick = onAddClick),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.ViewInAr,
                    contentDescription = "Add your first game",
                    tint = rowTp.primary,
                    modifier = Modifier.size(26.dp)
                )
            }
        } else {
            games.forEach { game ->
                val selected = game.packageName == selectedPackage
                val borderColor by animateColorAsState(
                    targetValue = if (selected) rowTp.primary else Color.White.copy(alpha = 0.20f),
                    animationSpec = MikaMotion.accentCrossfadeSpec(reduceEffects),
                    label = "gameBorder_${game.packageName}"
                )
                val scale by animateFloatAsState(
                    targetValue = if (selected) 1.07f else 1.0f,
                    animationSpec = MikaMotion.panelSpring(reduceEffects),
                    label = "gameScale_${game.packageName}"
                )

                Box(
                    modifier = Modifier
                        .size(if (selected) 52.dp else 46.dp)
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                        }
                        .shadow(
                            elevation = if (selected && !reduceEffects) 14.dp else 0.dp,
                            shape = rowTp.shape(15),
                            ambientColor = rowTp.primaryGlow,
                            spotColor = rowTp.primary
                        )
                        .clip(rowTp.shape(15))
                        .background(rowTp.cardSolid)
                        .border(if (selected) 2.dp else 1.dp, borderColor, rowTp.shape(15))
                        .clickable { onGameClick(game.packageName) }
                        .padding(3.dp),
                    contentAlignment = Alignment.Center
                ) {
                    LazyAppIcon(
                        packageName = game.packageName,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }

        // "+" Add game glass tile
        Box(
            modifier = Modifier
                .size(46.dp)
                .liquidPressGlow(reduceEffects = reduceEffects)
                .liquidGlassPill(
                    shape = rowTp.shape(14),
                    accent = Color.White,
                    tintFill = rowTp.cardSolid,
                    reduceEffects = reduceEffects
                )
                .clickable(onClick = onAddClick),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = "Add game",
                tint = MikaColors.TextPrimary,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

@Composable
private fun RoundMoreButton(
    reduceEffects: Boolean,
    onClick: () -> Unit
) {
    val tp = LocalThemePalette.current
    Box(
        modifier = Modifier
            .size(42.dp)
            .liquidPressGlow(reduceEffects = reduceEffects)
            .liquidGlassPill(
                shape = CircleShape,
                accent = tp.secondary,
                tintFill = tp.cardSolid,
                reduceEffects = reduceEffects
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Rounded.MoreVert,
            contentDescription = "Game options",
            tint = MikaColors.TextPrimary,
            modifier = Modifier.size(21.dp)
        )
    }
}

@Composable
private fun BottomActionBar(
    launchLabel: String,
    reduceEffects: Boolean,
    animateSheen: Boolean,
    showGuideButton: Boolean = false,
    onOpenPerformance: () -> Unit,
    onOpenGuide: () -> Unit = {},
    onLaunchClick: () -> Unit
) {
    val tp = LocalThemePalette.current
    val pillShape = if (tp.chamfered) tp.shape(14) else RoundedCornerShape(999.dp)
    val sheenProgress = if (animateSheen) {
        val tr = rememberInfiniteTransition(label = "launchSheen")
        tr.animateFloat(
            initialValue = -0.3f,
            targetValue = 1.9f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3600, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "launchSheenX"
        ).value
    } else -1f

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier
                .height(50.dp)
                .liquidPressGlow(reduceEffects = reduceEffects)
                .liquidGlassPill(
                    shape = pillShape,
                    accent = tp.primary,
                    tintFill = tp.cardSolid,
                    reduceEffects = reduceEffects
                )
                .clickable(onClick = onOpenPerformance)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Speed,
                contentDescription = "Performance settings",
                tint = tp.primary,
                modifier = Modifier.size(19.dp)
            )
            Text(
                text = "Settings",
                style = MaterialTheme.typography.labelMedium.copy(
                    color = MikaColors.TextPrimary,
                    fontWeight = FontWeight.SemiBold
                ),
                maxLines = 1
            )
        }

        if (showGuideButton) {
            Row(
                modifier = Modifier
                    .height(50.dp)
                    .liquidPressGlow(reduceEffects = reduceEffects)
                    .liquidGlassPill(
                        shape = pillShape,
                        accent = tp.secondary,
                        tintFill = tp.cardSolid,
                        reduceEffects = reduceEffects
                    )
                    .clickable(onClick = onOpenGuide)
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Tune,
                    contentDescription = "Filter & Guide",
                    tint = tp.secondary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Filter",
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = MikaColors.TextPrimary,
                        fontWeight = FontWeight.SemiBold
                    ),
                    maxLines = 1
                )
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .height(50.dp)
                .liquidPressGlow(reduceEffects = reduceEffects, pressedScale = 0.96f)
                .shadow(
                    elevation = if (reduceEffects) 0.dp else 14.dp,
                    shape = pillShape,
                    ambientColor = tp.primaryGlow,
                    spotColor = tp.primary
                )
                .liquidGlassPrimaryCta(
                    shape = pillShape,
                    primary = tp.primary,
                    secondary = tp.secondary,
                    reduceEffects = reduceEffects
                )
                .neonSheenSweep(progress = sheenProgress, color = Color.White, alpha = 0.24f)
                .clickable(onClick = onLaunchClick),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = tp.onPrimary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = launchLabel,
                    style = MaterialTheme.typography.titleMedium.copy(
                        color = tp.onPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.4.sp
                    )
                )
            }
        }
    }
}

@Composable
private fun HomeMenuSheetContent(
    state: Phase1UiState,
    overlayRunning: Boolean,
    hasOverlayPerm: Boolean,
    hasUsagePerm: Boolean,
    consoleModeEnabled: Boolean,
    onToggleConsoleMode: () -> Unit,
    onOpenPerformance: () -> Unit,
    onOpenSidebarPreview: () -> Unit,
    onStartSystemOverlay: () -> Unit,
    onOpenSessionLogs: () -> Unit,
    onOpenGallery: () -> Unit,
    onOpenTimers: () -> Unit,
    onOpenNotes: () -> Unit,
    onOpenEsportsChecklist: () -> Unit,
    onOpenMika: () -> Unit,
    onOpenSetup: () -> Unit,
    onOpenFeedback: () -> Unit,
    onRequestUsageAccess: () -> Unit,
    onSelectTheme: (AppThemeOption) -> Unit,
    onClose: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val s = LocalAppStrings.current
    val currentLang = LocalAppLanguage.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(s.menuTitle, style = MaterialTheme.typography.titleLarge)
            IconButton(onClick = onClose) {
                Icon(Icons.Rounded.Close, contentDescription = "Close", tint = MikaColors.TextSecondary)
            }
        }

        MenuOptionRow(
            icon = Icons.Rounded.SportsEsports,
            title = if (consoleModeEnabled) "Console X Home: ON" else "Classic Home: ON",
            subtitle = if (consoleModeEnabled) {
                "Tap to switch to Classic landscape home layout"
            } else {
                "Tap for Console X 3D swipe carousel & START GAME button"
            },
            onClick = onToggleConsoleMode
        )

        MenuOptionRow(
            icon = Icons.Rounded.AutoAwesome,
            title = s.menuMikaTitle,
            subtitle = s.menuMikaSub,
            onClick = onOpenMika
        )
        MenuOptionRow(
            icon = Icons.Rounded.Tune,
            title = s.menuPerfTitle,
            subtitle = s.menuPerfSub,
            onClick = onOpenPerformance
        )
        MenuOptionRow(
            icon = Icons.Rounded.MilitaryTech,
            title = s.menuChecklistTitle,
            subtitle = s.menuChecklistSub,
            onClick = onOpenEsportsChecklist
        )
        MenuOptionRow(
            icon = Icons.Rounded.PhotoLibrary,
            title = s.menuMomentsTitle,
            subtitle = s.menuMomentsSub,
            onClick = onOpenGallery
        )
        MenuOptionRow(
            icon = Icons.Rounded.Timer,
            title = s.menuTimersTitle,
            subtitle = s.menuTimersSub,
            onClick = onOpenTimers
        )
        MenuOptionRow(
            icon = Icons.Rounded.EditNote,
            title = s.menuNotesTitle,
            subtitle = s.menuNotesSub,
            onClick = onOpenNotes
        )
        MenuOptionRow(
            icon = Icons.Rounded.PlayArrow,
            title = if (overlayRunning) s.menuOverlayShow else s.menuOverlayStart,
            subtitle = if (hasOverlayPerm) s.menuOverlayAllowed else s.menuOverlayNeeded,
            onClick = onStartSystemOverlay
        )
        MenuOptionRow(
            icon = Icons.Rounded.Speed,
            title = s.menuLogsTitle,
            subtitle = s.menuLogsSub,
            onClick = onOpenSessionLogs
        )
        MenuOptionRow(
            icon = Icons.AutoMirrored.Rounded.ViewSidebar,
            title = s.menuSidebarPreviewTitle,
            subtitle = s.menuSidebarPreviewSub,
            onClick = onOpenSidebarPreview
        )
        MenuOptionRow(
            icon = Icons.Rounded.CheckCircle,
            title = s.menuSetupTitle,
            subtitle = s.menuSetupSub,
            onClick = onOpenSetup
        )
        MenuOptionRow(
            icon = Icons.Rounded.BugReport,
            title = s.menuFeedbackTitle,
            subtitle = s.menuFeedbackSub,
            onClick = onOpenFeedback
        )
        if (!hasUsagePerm) {
            MenuOptionRow(
                icon = Icons.Rounded.SportsEsports,
                title = s.menuUsageTitle,
                subtitle = s.menuUsageSub,
                onClick = onRequestUsageAccess
            )
        }

        val menuTp = LocalThemePalette.current
        Spacer(modifier = Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Icons.Rounded.Language, contentDescription = null, tint = menuTp.primary, modifier = Modifier.size(16.dp))
            Text(s.languageLabel, style = MaterialTheme.typography.labelMedium, color = MikaColors.TextSecondary)
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AppLanguage.entries.forEach { lang ->
                val selected = lang == currentLang
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(menuTp.shape(12))
                        .background(if (selected) menuTp.primary.copy(alpha = 0.18f) else menuTp.cardSurface)
                        .border(
                            1.dp,
                            if (selected) menuTp.primary else menuTp.cardBorder,
                            menuTp.shape(12)
                        )
                        .clickable { AppLanguageStore.set(context, lang) }
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = lang.displayName,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (selected) menuTp.primary else MikaColors.TextPrimary
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))
        Text(s.themeSection, style = MaterialTheme.typography.labelMedium, color = MikaColors.TextSecondary)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            AppThemeOption.entries.forEach { option ->
                val selected = state.themeOption == option
                val optPal = option.palette()
                Column(
                    modifier = Modifier
                        .width(104.dp)
                        .shadow(
                            elevation = if (selected && !state.reduceEffects) 10.dp else 0.dp,
                            shape = optPal.shape(12),
                            ambientColor = optPal.primaryGlow,
                            spotColor = optPal.primary
                        )
                        .clip(optPal.shape(12))
                        .background(Brush.verticalGradient(listOf(optPal.bgTop, optPal.bgMid, optPal.bgBottom)))
                        .border(
                            width = if (selected) 2.dp else 1.dp,
                            color = if (selected) optPal.primary else optPal.cardBorder,
                            shape = optPal.shape(12)
                        )
                        .clickable { onSelectTheme(option) }
                        .padding(horizontal = 10.dp, vertical = 9.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Box(
                                modifier = Modifier
                                    .size(11.dp)
                                    .clip(CircleShape)
                                    .background(optPal.primary)
                            )
                            Box(
                                modifier = Modifier
                                    .size(11.dp)
                                    .clip(CircleShape)
                                    .background(optPal.secondary)
                            )
                        }
                        if (selected) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = "Selected",
                                tint = optPal.primary,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                    Text(
                        text = option.label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) optPal.primary else MikaColors.TextPrimary
                        )
                    )
                    // Mini bar preview matching button gradient & corner shape
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(optPal.pillShape())
                            .background(Brush.horizontalGradient(listOf(optPal.primaryDark, optPal.primary, optPal.secondary)))
                    )
                }
            }
        }
    }
}

@Composable
private fun MenuOptionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    val tp = LocalThemePalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(tp.shape(16))
            .background(tp.cardSurface)
            .border(1.dp, tp.cardBorder, tp.shape(16))
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = tp.primary, modifier = Modifier.size(24.dp))
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp))
            Text(subtitle, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun PerGameMoreSheetContent(
    game: GameEntry?,
    selectedMode: GamingMode,
    onSelectMode: (GamingMode) -> Unit,
    onRemoveClicked: () -> Unit,
    onClose: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(game?.label ?: "Mode options", style = MaterialTheme.typography.titleLarge)
            IconButton(onClick = onClose) {
                Icon(Icons.Rounded.Close, contentDescription = "Close", tint = MikaColors.TextSecondary)
            }
        }
        Text(
            text = "Per-game app profile (does not change CPU/GPU speed)",
            style = MaterialTheme.typography.bodySmall
        )
        GamingMode.entries.forEach { mode ->
            val selected = mode == selectedMode
            val accent = mode.accentColor()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(LocalThemePalette.current.shape(14))
                    .background(if (selected) accent.copy(alpha = 0.14f) else LocalThemePalette.current.tileSurface)
                    .border(1.dp, if (selected) accent else LocalThemePalette.current.cardBorder, LocalThemePalette.current.shape(14))
                    .clickable { onSelectMode(mode) }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        mode.title,
                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp),
                        color = if (selected) accent else MikaColors.TextPrimary
                    )
                    Text(mode.profileDetails.joinToString(" • "), style = MaterialTheme.typography.bodySmall)
                }
                if (selected) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = "Selected", tint = accent)
                }
            }
        }
        if (game != null) {
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(LocalThemePalette.current.shape(14))
                    .background(LocalThemePalette.current.tileSurface)
                    .clickable(onClick = onRemoveClicked)
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = MikaColors.ModeProGamer)
                Spacer(modifier = Modifier.width(10.dp))
                Text("Remove from Mika Game Space", style = MaterialTheme.typography.bodyMedium, color = MikaColors.ModeProGamer)
            }
        }
    }
}
