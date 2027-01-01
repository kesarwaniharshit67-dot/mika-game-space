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
import com.mika.gamespace.ui.theme.neonSheenSweep
import com.mika.gamespace.ui.theme.palette
import com.mika.gamespace.ui.theme.tilePressScale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    state: Phase1UiState,
    games: List<GameEntry>,
    selectedGame: GameEntry?,
    playTimeMinutes: Map<String, Int>?,
    permissions: PermissionsSnapshot,
    overlayRunning: Boolean,
    onSelectGame: (String) -> Unit,
    onOpenAllGames: () -> Unit,
    onOpenAddGame: () -> Unit,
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
    ) {
        NeonGlassCubesArt(
            animate = shouldAnimateArt,
            accentGlow = tp.primary,
            secondaryGlow = tp.secondary,
            selectionPulseKey = selectedGame?.packageName,
            modifier = Modifier
                .fillMaxSize()
                .padding(top = if (isLandscape) 0.dp else 100.dp, bottom = if (isLandscape) 24.dp else 72.dp)
        )

        if (isLandscape) {
            HomeLandscapeLayout(
                state = state,
                games = games,
                selectedGame = selectedGame,
                playedMinutes = playedMinutes,
                overlayRunning = overlayRunning,
                animateSheen = shouldAnimateArt,
                onSelectGame = onSelectGame,
                onOpenAllGames = onOpenAllGames,
                onOpenAddGame = onOpenAddGame,
                onMenuClick = { showMenuSheet = true },
                onMoreClick = { showMoreSheet = true },
                onOpenPerformance = onOpenPerformance,
                onLaunchClick = { onLaunchGame(selectedGame) }
            )
        } else {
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
    animateSheen: Boolean,
    onSelectGame: (String) -> Unit,
    onOpenAllGames: () -> Unit,
    onOpenAddGame: () -> Unit,
    onMenuClick: () -> Unit,
    onMoreClick: () -> Unit,
    onOpenPerformance: () -> Unit,
    onLaunchClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .padding(horizontal = 24.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(0.58f)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onMenuClick, modifier = Modifier.size(42.dp)) {
                    Icon(Icons.Rounded.Menu, contentDescription = "Menu", tint = MikaColors.TextPrimary)
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (overlayRunning) "Overlay active" else "v${BuildConfig.VERSION_NAME} • Live",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (overlayRunning) LocalThemePalette.current.primary else MikaColors.TextSecondary
                )
            }

            Column {
                GameIconRow(
                    games = games,
                    selectedPackage = selectedGame?.packageName,
                    reduceEffects = state.reduceEffects,
                    onAllGamesClick = onOpenAllGames,
                    onGameClick = onSelectGame,
                    onAddClick = onOpenAddGame
                )
                Spacer(modifier = Modifier.height(14.dp))
                Row(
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
                        Column {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.headlineMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Played ${minutes ?: "--"} min in last 30 days",
                                style = MaterialTheme.typography.bodySmall.copy(color = MikaColors.TextPrimary)
                            )
                        }
                    }
                    RoundMoreButton(reduceEffects = state.reduceEffects, onClick = onMoreClick)
                }
            }

            BottomActionBar(
                launchLabel = if (selectedGame != null) "Launch" else "Add game",
                reduceEffects = state.reduceEffects,
                animateSheen = animateSheen,
                onOpenPerformance = onOpenPerformance,
                onLaunchClick = onLaunchClick
            )
        }
        Spacer(modifier = Modifier.weight(0.42f))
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
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // All-games green controller tile
        Box(
            modifier = Modifier
                .size(46.dp)
                .tilePressScale(reduceEffects = reduceEffects)
                .clip(LocalThemePalette.current.shape(13))
                .background(Brush.linearGradient(listOf(Color(0xFF39D353), Color(0xFF1DB93C))))
                .clickable(onClick = onAllGamesClick),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.SportsEsports,
                contentDescription = "All games",
                tint = Color.White,
                modifier = Modifier.size(26.dp)
            )
        }

        val rowTp = LocalThemePalette.current
        if (games.isEmpty()) {
            // Clean empty slot placeholder when user hasn't added any game yet
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .graphicsLayer {
                        scaleX = 1.06f
                        scaleY = 1.06f
                    }
                    .shadow(
                        elevation = if (reduceEffects) 0.dp else 14.dp,
                        shape = rowTp.shape(15),
                        ambientColor = rowTp.primaryGlow,
                        spotColor = rowTp.primary
                    )
                    .clip(rowTp.shape(15))
                    .background(Brush.linearGradient(listOf(rowTp.cardSolid, rowTp.bgBottom)))
                    .border(2.dp, rowTp.primary, rowTp.shape(15))
                    .clickable(onClick = onAddClick),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.ViewInAr,
                    contentDescription = "Add your first game",
                    tint = rowTp.primary,
                    modifier = Modifier.size(28.dp)
                )
            }
        } else {
            games.forEach { game ->
                val selected = game.packageName == selectedPackage
                val borderColor by animateColorAsState(
                    targetValue = if (selected) rowTp.primary else rowTp.cardBorder,
                    animationSpec = MikaMotion.accentCrossfadeSpec(reduceEffects),
                    label = "gameBorder_${game.packageName}"
                )
                val scale by animateFloatAsState(
                    targetValue = if (selected) 1.08f else 1.0f,
                    animationSpec = MikaMotion.panelSpring(reduceEffects),
                    label = "gameScale_${game.packageName}"
                )

                Box(
                    modifier = Modifier
                        .size(if (selected) 54.dp else 48.dp)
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

        // "+" Add game tile
        Box(
            modifier = Modifier
                .size(46.dp)
                .tilePressScale(reduceEffects = reduceEffects)
                .clip(rowTp.shape(13))
                .background(rowTp.cardSurface)
                .border(1.dp, rowTp.cardBorder, rowTp.shape(13))
                .clickable(onClick = onAddClick),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = "Add game",
                tint = MikaColors.TextPrimary,
                modifier = Modifier.size(26.dp)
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
            .size(46.dp)
            .tilePressScale(reduceEffects = reduceEffects)
            .clip(CircleShape)
            .background(tp.cardSurface)
            .border(1.dp, tp.cardBorder, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Rounded.MoreVert,
            contentDescription = "Game options",
            tint = MikaColors.TextPrimary,
            modifier = Modifier.size(24.dp)
        )
    }
}

@Composable
private fun BottomActionBar(
    launchLabel: String,
    reduceEffects: Boolean,
    animateSheen: Boolean,
    onOpenPerformance: () -> Unit,
    onLaunchClick: () -> Unit
) {
    val tp = LocalThemePalette.current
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
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Column(
            modifier = Modifier
                .width(96.dp)
                .tilePressScale(reduceEffects = reduceEffects)
                .clip(tp.shape(16))
                .clickable(onClick = onOpenPerformance)
                .padding(vertical = 8.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Rounded.Speed,
                contentDescription = "Performance settings",
                tint = MikaColors.TextPrimary,
                modifier = Modifier.size(26.dp)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Performance\nsettings",
                style = MaterialTheme.typography.labelSmall.copy(
                    color = MikaColors.TextPrimary,
                    fontSize = 11.sp,
                    lineHeight = 13.sp,
                    fontWeight = FontWeight.Medium
                ),
                textAlign = TextAlign.Center,
                maxLines = 2
            )
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .height(54.dp)
                .tilePressScale(reduceEffects = reduceEffects, pressedScale = 0.96f)
                .shadow(
                    elevation = if (reduceEffects) 0.dp else 16.dp,
                    shape = tp.shape(),
                    ambientColor = tp.primaryGlow,
                    spotColor = tp.primary
                )
                .clip(tp.shape())
                .background(
                    Brush.horizontalGradient(
                        listOf(tp.primaryDark, tp.primary, tp.secondary)
                    )
                )
                .neonSheenSweep(progress = sheenProgress, color = Color.White, alpha = 0.30f)
                .clickable(onClick = onLaunchClick),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = launchLabel,
                style = MaterialTheme.typography.titleMedium.copy(
                    color = tp.onPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
            )
        }
    }
}

@Composable
private fun HomeMenuSheetContent(
    state: Phase1UiState,
    overlayRunning: Boolean,
    hasOverlayPerm: Boolean,
    hasUsagePerm: Boolean,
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
