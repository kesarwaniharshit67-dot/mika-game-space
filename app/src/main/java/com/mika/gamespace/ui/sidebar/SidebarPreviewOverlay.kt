package com.mika.gamespace.ui.sidebar

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mika.gamespace.data.DeviceStats
import com.mika.gamespace.data.GameEntry
import com.mika.gamespace.ui.state.AppThemeOption
import com.mika.gamespace.ui.state.GamingMode
import com.mika.gamespace.ui.state.HandleSide
import com.mika.gamespace.ui.state.Phase1UiState
import com.mika.gamespace.ui.state.RefreshRateChoice
import com.mika.gamespace.ui.state.SidebarTabId
import com.mika.gamespace.ui.state.ToolTileId
import com.mika.gamespace.ui.theme.MikaColors
import com.mika.gamespace.ui.theme.MikaMotion
import com.mika.gamespace.ui.theme.accentColor
import com.mika.gamespace.ui.theme.isCrossWindowBlurSupported
import com.mika.gamespace.ui.theme.liquidGlassSurface
import com.mika.gamespace.ui.theme.neonSheenSweep
import kotlinx.coroutines.launch

/**
 * Shared MIKA BOOST panel rendered in both the in-app preview and the real TYPE_APPLICATION_OVERLAY.
 * Owns its own GPU-accelerated entrance/exit spring slide, scrim fade, slight scale settle, and
 * one-shot open sheen sweep so zero animations run while the panel is closed.
 */
@Composable
fun SidebarOverlayPanelContent(
    state: Phase1UiState,
    stats: DeviceStats,
    accent: Color,
    games: List<GameEntry> = emptyList(),
    playTimeMinutes: Map<String, Int>? = null,
    shortcutPackages: List<String?> = listOf(null, null, null),
    shortcutIcons: List<ImageBitmap?> = listOf(null, null, null),
    tileOrder: List<ToolTileId> = ToolTileId.entries.toList(),
    hiddenTiles: Set<ToolTileId> = emptySet(),
    customiseMode: Boolean = false,
    inlineNotice: String? = null,
    showHideOverlayButton: Boolean = false,
    onClose: () -> Unit,
    onHideOverlay: () -> Unit = {},
    onSelectTab: (SidebarTabId) -> Unit,
    onSelectMode: (GamingMode) -> Unit,
    onSelectRefreshChoice: (RefreshRateChoice) -> Unit,
    onBrightnessChange: (Float) -> Unit,
    onToggleBrightnessLock: () -> Unit,
    onScreenDimChange: (Float) -> Unit = {},
    onToggleMore: () -> Unit,
    onMoveTile: (ToolTileId, Int) -> Unit = { _, _ -> },
    onToggleTileHidden: (ToolTileId) -> Unit = {},
    onResetTileLayout: () -> Unit = {},
    onTileClick: (ToolTileId) -> Unit,
    onShortcutClick: (Int) -> Unit,
    onSelectTheme: (AppThemeOption) -> Unit,
    onMoreSettingsClick: () -> Unit,
    onMikaClick: () -> Unit = {},
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val blurSupported = remember(context) { isCrossWindowBlurSupported(context) }
    val panelAlpha = if (blurSupported && !state.reduceEffects) 0.84f else 0.94f
    val isLeft = state.handleSide == HandleSide.LEFT
    val edgeAlignment = if (isLeft) Alignment.CenterStart else Alignment.CenterEnd

    val enterProgress = remember { Animatable(0f) }
    val openSheen = remember { Animatable(0f) }
    var isClosing by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        launch {
            enterProgress.animateTo(1f, MikaMotion.panelOpenSpring(state.reduceEffects))
        }
        if (!state.reduceEffects) {
            openSheen.snapTo(0f)
            openSheen.animateTo(1f, tween(durationMillis = 520, easing = FastOutSlowInEasing))
        }
    }

    val requestClose: () -> Unit = {
        if (!isClosing) {
            isClosing = true
            scope.launch {
                enterProgress.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = if (state.reduceEffects) 80 else 150, easing = FastOutSlowInEasing)
                )
                onClose()
            }
        }
    }

    val p = enterProgress.value
    val travelPx = with(density) { 290.dp.toPx() }
    val dir = if (isLeft) -1f else 1f

    Box(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = p.coerceIn(0f, 1f) }
                .background(Color(0x66000000))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = requestClose
                )
        )

        val rail: @Composable () -> Unit = {
            SidebarRail(
                selectedTab = state.sidebarTab,
                accent = accent,
                reduceEffects = state.reduceEffects,
                shortcutPackages = shortcutPackages,
                shortcutIcons = shortcutIcons,
                onSelectTab = onSelectTab,
                onShortcutClick = onShortcutClick
            )
        }

        val panelTp = com.mika.gamespace.ui.theme.LocalThemePalette.current
        val panel: @Composable () -> Unit = {
            Column(
                modifier = Modifier
                    .widthIn(min = 248.dp, max = 278.dp)
                    .shadow(
                        elevation = if (state.reduceEffects) 0.dp else 18.dp,
                        shape = panelTp.shape(24),
                        ambientColor = accent.copy(alpha = 0.28f),
                        spotColor = accent.copy(alpha = 0.35f)
                    )
                    .liquidGlassSurface(
                        shape = panelTp.shape(24),
                        baseColor = panelTp.panelSurface,
                        accent = accent,
                        alpha = panelAlpha.coerceIn(0.62f, 0.94f),
                        borderWidth = 1.dp,
                        reduceEffects = state.reduceEffects
                    )
                    .neonSheenSweep(progress = openSheen.value, color = accent, alpha = 0.20f)
                    .verticalScroll(rememberScrollState())
                    .pointerInput(isLeft) {
                        var drag = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { drag = 0f },
                            onHorizontalDrag = { _, delta ->
                                drag += delta
                                if (if (isLeft) drag < -36f else drag > 36f) requestClose()
                            }
                        )
                    }
            ) {
                AnimatedContent(
                    targetState = state.sidebarTab,
                    transitionSpec = {
                        val dur = if (state.reduceEffects) 60 else 180
                        val forward = targetState.ordinal >= initialState.ordinal
                        val vDir = if (forward) 1 else -1
                        (slideInVertically(tween(dur)) { vDir * it / 8 } + fadeIn(tween(dur))) togetherWith
                            (slideOutVertically(tween(dur / 2)) { -vDir * it / 10 } + fadeOut(tween(dur / 2)))
                    },
                    label = "sidebarTabContent"
                ) { tab ->
                    when (tab) {
                        SidebarTabId.PERFORMANCE -> SidebarPerformanceTab(
                            state = state.copy(
                                batteryPercent = stats.batteryPercent,
                                temperatureCelsius = stats.temperatureCelsius?.toInt(),
                                pingMs = stats.pingMs,
                                screenHz = stats.screenHz
                            ),
                            accent = accent,
                            onSelectMode = onSelectMode,
                            onSelectRefreshChoice = onSelectRefreshChoice,
                            onMoreSettingsClick = onMoreSettingsClick,
                            onShowMessage = onShowMessage
                        )
                        SidebarTabId.TOOLS -> SidebarToolsTab(
                            state = state.copy(
                                batteryPercent = stats.batteryPercent,
                                temperatureCelsius = stats.temperatureCelsius?.toInt(),
                                pingMs = stats.pingMs,
                                screenHz = stats.screenHz
                            ),
                            accent = accent,
                            tileOrder = tileOrder,
                            hiddenTiles = hiddenTiles,
                            customiseMode = customiseMode,
                            onBrightnessChange = onBrightnessChange,
                            onToggleBrightnessLock = onToggleBrightnessLock,
                            onScreenDimChange = onScreenDimChange,
                            onToggleMore = onToggleMore,
                            onMoveTile = onMoveTile,
                            onToggleTileHidden = onToggleTileHidden,
                            onResetTileLayout = onResetTileLayout,
                            onTileClick = onTileClick
                        )
                        SidebarTabId.ME -> SidebarMeTab(
                            state = state,
                            accent = accent,
                            games = games,
                            playTimeMinutes = playTimeMinutes,
                            showHideOverlayButton = showHideOverlayButton,
                            onHideOverlay = onHideOverlay,
                            onSelectTheme = onSelectTheme,
                            onMikaClick = onMikaClick
                        )
                    }
                }

                if (!inlineNotice.isNullOrBlank()) {
                    Text(
                        text = inlineNotice,
                        style = MaterialTheme.typography.labelSmall.copy(color = accent),
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0x55181C22))
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .align(edgeAlignment)
                .padding(horizontal = 10.dp, vertical = 12.dp)
                .graphicsLayer {
                    translationX = dir * (1f - p) * travelPx
                    val s = 0.94f + 0.06f * p
                    scaleX = s
                    scaleY = 0.96f + 0.04f * p
                    alpha = p.coerceIn(0f, 1f)
                },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (isLeft) {
                rail()
                panel()
            } else {
                panel()
                rail()
            }
        }
    }
}

@Composable
fun SidebarPreviewOverlay(
    state: Phase1UiState,
    stats: DeviceStats,
    games: List<GameEntry>,
    playTimeMinutes: Map<String, Int>?,
    shortcutPackages: List<String?>,
    shortcutIcons: List<ImageBitmap?>,
    tileOrder: List<ToolTileId>,
    hiddenTiles: Set<ToolTileId>,
    customiseMode: Boolean,
    onOpen: () -> Unit,
    onClose: () -> Unit,
    onSelectTab: (SidebarTabId) -> Unit,
    onSelectMode: (GamingMode) -> Unit,
    onSelectRefreshChoice: (RefreshRateChoice) -> Unit,
    onBrightnessChange: (Float) -> Unit,
    onToggleBrightnessLock: () -> Unit,
    onScreenDimChange: (Float) -> Unit = {},
    onToggleMore: () -> Unit,
    onMoveTile: (ToolTileId, Int) -> Unit,
    onToggleTileHidden: (ToolTileId) -> Unit,
    onResetTileLayout: () -> Unit,
    onTileClick: (ToolTileId) -> Unit,
    onShortcutClick: (Int) -> Unit,
    onSelectTheme: (AppThemeOption) -> Unit,
    onMoreSettingsClick: () -> Unit,
    onMikaClick: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val accent by animateColorAsState(
        targetValue = state.selectedMode.accentColor(),
        animationSpec = MikaMotion.accentCrossfadeSpec(state.reduceEffects),
        label = "sidebarAccent"
    )
    val isLeft = state.handleSide == HandleSide.LEFT
    val edgeAlignment = if (isLeft) Alignment.CenterStart else Alignment.CenterEnd
    val handleHeight = (48f + state.handleSizeFraction * 72f).dp

    Box(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
    ) {
        if (!state.isSidebarOpen) {
            var dragPull by remember { mutableFloatStateOf(0f) }
            Box(
                modifier = Modifier
                    .align(edgeAlignment)
                    .padding(vertical = 12.dp)
                    .width(26.dp)
                    .height(handleHeight + 24.dp)
                    .pointerInput(isLeft) {
                        var totalDrag = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { totalDrag = 0f; dragPull = 0f },
                            onDragEnd = { dragPull = 0f },
                            onDragCancel = { dragPull = 0f },
                            onHorizontalDrag = { _, dragAmount ->
                                totalDrag += dragAmount
                                val inward = if (isLeft) totalDrag else -totalDrag
                                dragPull = (inward / 22f).coerceIn(0f, 1f)
                                if (inward > 22f) {
                                    dragPull = 0f
                                    onOpen()
                                }
                            }
                        )
                    }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onOpen
                    ),
                contentAlignment = if (isLeft) Alignment.CenterStart else Alignment.CenterEnd
            ) {
                Box(
                    modifier = Modifier
                        .padding(horizontal = 2.dp)
                        .graphicsLayer {
                            translationX = (if (isLeft) 1f else -1f) * dragPull * 6.dp.toPx()
                            scaleX = 1f + dragPull * 0.65f
                            scaleY = 1f + dragPull * 0.14f
                        }
                        .width(5.dp)
                        .height(handleHeight)
                        .alpha((state.handleOpacity + dragPull * 0.28f).coerceAtMost(1f))
                        .clip(RoundedCornerShape(4.dp))
                        .background(accent)
                        .border(0.5.dp, Color.White.copy(alpha = 0.55f), RoundedCornerShape(4.dp))
                )
            }
        } else {
            SidebarOverlayPanelContent(
                state = state,
                stats = stats,
                accent = accent,
                games = games,
                playTimeMinutes = playTimeMinutes,
                shortcutPackages = shortcutPackages,
                shortcutIcons = shortcutIcons,
                tileOrder = tileOrder,
                hiddenTiles = hiddenTiles,
                customiseMode = customiseMode,
                onClose = onClose,
                onSelectTab = onSelectTab,
                onSelectMode = onSelectMode,
                onSelectRefreshChoice = onSelectRefreshChoice,
                onBrightnessChange = onBrightnessChange,
                onToggleBrightnessLock = onToggleBrightnessLock,
                onScreenDimChange = onScreenDimChange,
                onToggleMore = onToggleMore,
                onMoveTile = onMoveTile,
                onToggleTileHidden = onToggleTileHidden,
                onResetTileLayout = onResetTileLayout,
                onTileClick = onTileClick,
                onShortcutClick = onShortcutClick,
                onSelectTheme = onSelectTheme,
                onMoreSettingsClick = onMoreSettingsClick,
                onMikaClick = onMikaClick,
                onShowMessage = onShowMessage
            )
        }
    }
}
