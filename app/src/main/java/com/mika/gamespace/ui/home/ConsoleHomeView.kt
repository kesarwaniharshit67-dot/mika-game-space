package com.mika.gamespace.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.StayCurrentPortrait
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp as lerpFloat
import com.mika.gamespace.BuildConfig
import com.mika.gamespace.data.GameAutoDetector
import com.mika.gamespace.data.GameEntry
import com.mika.gamespace.data.HiResIconBundle
import com.mika.gamespace.data.SessionLog
import com.mika.gamespace.ui.state.Phase1UiState
import com.mika.gamespace.ui.theme.ChamferShape
import com.mika.gamespace.ui.theme.liquidGlassPill
import com.mika.gamespace.ui.theme.liquidPressGlow
import com.mika.gamespace.ui.theme.LocalThemePalette
import com.mika.gamespace.ui.theme.MikaColors
import com.mika.gamespace.ui.theme.OrbitronFamily
import com.mika.gamespace.ui.theme.OxaniumFamily
import com.mika.gamespace.ui.theme.accentColor
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.absoluteValue

/**
 * Approved Console X landscape experience ported into OG Mika Game Space:
 *  - Auto-detected games with crisp hi-res icons & extracted dominant accent aura
 *  - 3D parallax HorizontalPager swipe animation when >1 games exist
 *  - Futuristic Orbitron + Oxanium typography & chamfered cards
 *  - Glowing START GAME button shown ONLY on the active/centered card
 *  - Full access to OG Menu, Mika AI, Performance settings, Mode/More sheet,
 *    Graphics Guide + Sensitivity Notebook, and 1-tap toggle back to Classic Portrait Home
 */
@Composable
fun ConsoleHomeView(
    state: Phase1UiState,
    games: List<GameEntry>,
    selectedGame: GameEntry?,
    playTimeMinutes: Map<String, Int>?,
    hasUsageAccess: Boolean,
    overlayRunning: Boolean,
    scanningGames: Boolean,
    lastSession: SessionLog? = null,
    onSelectGame: (String) -> Unit,
    onLaunchGame: (GameEntry?) -> Unit,
    onRescanGames: () -> Unit,
    onOpenAddGame: () -> Unit,
    onOpenMenu: () -> Unit,
    onOpenMore: () -> Unit,
    onOpenGuide: (GameEntry) -> Unit,
    onOpenPerformance: () -> Unit,
    onOpenSessionLogs: () -> Unit = {},
    onOpenMika: () -> Unit,
    onRequestUsageAccess: () -> Unit,
    onSwitchToClassic: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val tp = LocalThemePalette.current

    // Lazily load crisp 192px icon + dominant color per game on Dispatchers.IO
    val iconBundles = remember { mutableStateMapOf<String, HiResIconBundle>() }
    LaunchedEffect(games) {
        games.forEach { game ->
            if (!iconBundles.containsKey(game.packageName)) {
                val cached = GameAutoDetector.getCachedHiRes(game.packageName)
                if (cached != null) {
                    iconBundles[game.packageName] = cached
                } else {
                    GameAutoDetector.loadHiResIconAndAccent(context, game.packageName)?.let {
                        iconBundles[game.packageName] = it
                    }
                }
            }
        }
    }

    val initialIdx = remember(games.size) {
        games.indexOfFirst { it.packageName == selectedGame?.packageName }.coerceAtLeast(0)
    }
    val pagerState = rememberPagerState(
        initialPage = initialIdx,
        pageCount = { games.size.coerceAtLeast(1) }
    )

    val lastPagerPkg = remember { androidx.compose.runtime.mutableStateOf<String?>(selectedGame?.packageName) }

    LaunchedEffect(pagerState.settledPage, games) {
        if (games.isNotEmpty()) {
            val safeIdx = pagerState.settledPage.coerceIn(0, games.lastIndex)
            val pkg = games[safeIdx].packageName
            lastPagerPkg.value = pkg
            if (pkg != selectedGame?.packageName) {
                onSelectGame(pkg)
            }
        }
    }

    // Keep pager synced ONLY when selectedGame changes externally (e.g. Add Game or All Games sheet)
    LaunchedEffect(selectedGame?.packageName) {
        val extPkg = selectedGame?.packageName ?: return@LaunchedEffect
        if (extPkg == lastPagerPkg.value || pagerState.isScrollInProgress || games.isEmpty()) return@LaunchedEffect
        val targetIdx = games.indexOfFirst { it.packageName == extPkg }
        if (targetIdx >= 0 && targetIdx != pagerState.currentPage) {
            lastPagerPkg.value = extPkg
            pagerState.animateScrollToPage(targetIdx)
        }
    }

    val activeGame = games.getOrNull(pagerState.currentPage.coerceIn(0, (games.size - 1).coerceAtLeast(0)))
    val targetAccent = activeGame?.let { iconBundles[it.packageName]?.accentHex?.let { hex -> Color(hex) } } ?: tp.primary
    val ambientAccent by animateColorAsState(
        targetValue = targetAccent,
        animationSpec = tween(if (state.reduceEffects) 100 else 380),
        label = "consoleAmbientAccent"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        tp.bgTop,
                        lerp(tp.bgMid, ambientAccent, 0.14f),
                        tp.bgBottom
                    )
                )
            )
    ) {
        // Subtle angled grid + ambient aura blended with the active game & brand theme
        Canvas(modifier = Modifier.fillMaxSize()) {
            val lineColor = ambientAccent.copy(alpha = if (state.reduceEffects) 0.03f else 0.055f)
            val step = 52.dp.toPx()
            var x = 0f
            while (x < size.width) {
                drawLine(lineColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
                x += step
            }
            var y = 0f
            while (y < size.height) {
                drawLine(lineColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                y += step
            }
            if (!state.reduceEffects) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(ambientAccent.copy(alpha = 0.22f), Color.Transparent),
                        center = Offset(size.width * 0.5f, size.height * 0.54f),
                        radius = size.minDimension * 0.72f
                    ),
                    radius = size.minDimension * 0.72f,
                    center = Offset(size.width * 0.5f, size.height * 0.54f)
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // TOP HUD BAR: Menu + Title | Live Honest Telemetry | Quick OG Actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Left: Menu + Brand Title
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(ChamferShape(8f))
                            .background(ambientAccent.copy(alpha = 0.16f))
                            .border(1.2.dp, ambientAccent, ChamferShape(8f))
                            .clickable(onClick = onOpenMenu),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Menu,
                            contentDescription = "Menu",
                            tint = ambientAccent,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "MIKA GAME SPACE",
                            fontFamily = OrbitronFamily,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 13.sp,
                            letterSpacing = 1.3.sp,
                            color = MikaColors.TextPrimary,
                            maxLines = 1
                        )
                        Text(
                            text = buildString {
                                append("${games.size} ${if (games.size == 1) "GAME" else "GAMES"}")
                                append(if (overlayRunning) " • BOOST LIVE" else " • AUTO-DETECT")
                            },
                            fontFamily = OxaniumFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 9.5.sp,
                            letterSpacing = 0.7.sp,
                            color = if (overlayRunning) MikaColors.StatusGoodGreen else ambientAccent,
                            maxLines = 1
                        )
                    }
                }

                // Center: Live honest telemetry chips (never fake!)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ConsoleTelemetryChip(
                        "BAT",
                        state.batteryPercent?.let { "$it%" } ?: "--",
                        MikaColors.StatusGoodGreen
                    )
                    val tempC = state.temperatureCelsius
                    ConsoleTelemetryChip(
                        "TEMP",
                        tempC?.let { "${it}°C" } ?: "--",
                        when {
                            tempC == null -> MikaColors.TextSecondary
                            tempC >= 42 -> MikaColors.ModeProGamer
                            tempC >= 38 -> MikaColors.StatusWarnAmber
                            else -> MikaColors.StatusGoodGreen
                        }
                    )
                    ConsoleTelemetryChip(
                        "RAM",
                        state.freeRamMb?.let { String.format(Locale.US, "%.1fG", it / 1024f) } ?: "--",
                        MikaColors.TextPrimary
                    )
                    ConsoleTelemetryChip(
                        "HZ",
                        state.screenHz?.let { "$it" } ?: "--",
                        ambientAccent
                    )
                }

                // Right: Compact Quick Actions (Scan, Add, Perf, Mika, Classic)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ConsoleHudButton(Icons.Rounded.Refresh, "Scan", ambientAccent, onClick = onRescanGames)
                    ConsoleHudButton(Icons.Rounded.Add, null, MikaColors.StatusGoodGreen, onClick = onOpenAddGame, desc = "Add game")
                    ConsoleHudButton(Icons.Rounded.Speed, null, tp.primary, onClick = onOpenPerformance, desc = "Performance settings")
                    ConsoleHudButton(Icons.Rounded.AutoAwesome, null, tp.secondary, onClick = onOpenMika, desc = "Mika AI")
                    ConsoleHudButton(Icons.Rounded.StayCurrentPortrait, null, MikaColors.TextSecondary, onClick = onSwitchToClassic, desc = "Classic portrait mode")
                }
            }

            // CENTER STAGE: Scanning | Empty | 1 Hero Card | >1 Games 3D Parallax Carousel
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                val cardMaxW = (maxWidth * 0.56f).coerceIn(290.dp, 460.dp)
                val sidePad = ((maxWidth - cardMaxW) / 2f).coerceAtLeast(36.dp)
                val cardH = (maxHeight * 0.86f).coerceIn(170.dp, 240.dp)

                when {
                    scanningGames && games.isEmpty() -> {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(color = ambientAccent, strokeWidth = 3.dp)
                            Text(
                                text = "SCANNING INSTALLED GAMES...",
                                fontFamily = OrbitronFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                letterSpacing = 1.4.sp,
                                color = MikaColors.TextSecondary
                            )
                        }
                    }

                    games.isEmpty() -> {
                        ConsoleEmptyCard(
                            accent = ambientAccent,
                            onRescan = onRescanGames,
                            onAdd = onOpenAddGame
                        )
                    }

                    games.size == 1 -> {
                        val game = games[0]
                        val bundle = iconBundles[game.packageName]
                        val cardAccent = bundle?.accentHex?.let { Color(it) } ?: tp.primary
                        ConsoleGameCard(
                            game = game,
                            bundle = bundle,
                            playedMinutes = playTimeMinutes?.get(game.packageName),
                            hasUsageAccess = hasUsageAccess,
                            isSelected = true,
                            accent = cardAccent,
                            reduceEffects = state.reduceEffects,
                            modifier = Modifier
                                .width(cardMaxW)
                                .height(cardH),
                            onStart = { onLaunchGame(game) },
                            onGuide = { onOpenGuide(game) },
                            onMore = onOpenMore,
                            onRequestUsageAccess = onRequestUsageAccess
                        )
                    }

                    else -> {
                        HorizontalPager(
                            state = pagerState,
                            contentPadding = PaddingValues(horizontal = sidePad),
                            pageSpacing = 14.dp,
                            flingBehavior = PagerDefaults.flingBehavior(
                                state = pagerState,
                                snapPositionalThreshold = 0.25f
                            ),
                            modifier = Modifier.fillMaxSize()
                        ) { page ->
                            val game = games[page]
                            val bundle = iconBundles[game.packageName]
                            val cardAccent = bundle?.accentHex?.let { Color(it) } ?: tp.primary
                            val pageOffset = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction)
                            val absOffset = pageOffset.absoluteValue.coerceIn(0f, 1.5f)
                            val clamped = absOffset.coerceIn(0f, 1f)
                            val scale = lerpFloat(1f, 0.78f, clamped)
                            val alpha = lerpFloat(1f, 0.44f, clamped)
                            val rotY = if (state.reduceEffects) 0f else (pageOffset * -18f).coerceIn(-24f, 24f)
                            val shiftY = if (state.reduceEffects) 0f else lerpFloat(0f, 16f, clamped)
                            val isSelected = absOffset < 0.35f

                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        scaleX = scale
                                        scaleY = scale
                                        this.alpha = alpha
                                        rotationY = rotY
                                        cameraDistance = 14f * density
                                        translationY = shiftY * density
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                ConsoleGameCard(
                                    game = game,
                                    bundle = bundle,
                                    playedMinutes = playTimeMinutes?.get(game.packageName),
                                    hasUsageAccess = hasUsageAccess,
                                    isSelected = isSelected,
                                    accent = cardAccent,
                                    reduceEffects = state.reduceEffects,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(cardH)
                                        .clickable(enabled = !isSelected) {
                                            scope.launch {
                                                pagerState.animateScrollToPage(
                                                    page,
                                                    animationSpec = spring(
                                                        dampingRatio = Spring.DampingRatioLowBouncy,
                                                        stiffness = Spring.StiffnessMediumLow
                                                    )
                                                )
                                            }
                                        },
                                    onStart = { onLaunchGame(game) },
                                    onGuide = { onOpenGuide(game) },
                                    onMore = onOpenMore,
                                    onRequestUsageAccess = onRequestUsageAccess
                                )
                            }
                        }

                        if (pagerState.currentPage > 0) {
                            ConsoleSwipeChevron(
                                icon = Icons.Rounded.ChevronLeft,
                                accent = ambientAccent,
                                modifier = Modifier.align(Alignment.CenterStart)
                            ) {
                                scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
                            }
                        }
                        if (pagerState.currentPage < games.lastIndex) {
                            ConsoleSwipeChevron(
                                icon = Icons.Rounded.ChevronRight,
                                accent = ambientAccent,
                                modifier = Modifier.align(Alignment.CenterEnd)
                            ) {
                                scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                            }
                        }
                    }
                }
            }

            // BOTTOM CONSOLE INDICATOR STRIP
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (lastSession != null) {
                    val peakStr = lastSession.peakTempC?.let { String.format(Locale.US, "%.0f°C", it) } ?: "--"
                    val batStr = lastSession.batteryDeltaPercent?.let { "${if (it > 0) "+" else ""}$it%" } ?: "--"
                    Text(
                        text = "LAST: ${lastSession.gameLabel.take(12).uppercase()} • $peakStr • $batStr",
                        fontFamily = OxaniumFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 9.5.sp,
                        letterSpacing = 0.6.sp,
                        color = ambientAccent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .liquidPressGlow(reduceEffects = state.reduceEffects)
                            .liquidGlassPill(
                                shape = RoundedCornerShape(999.dp),
                                accent = ambientAccent,
                                tintFill = tp.cardSolid,
                                reduceEffects = state.reduceEffects
                            )
                            .clickable(onClick = onOpenSessionLogs)
                            .padding(horizontal = 9.dp, vertical = 3.dp)
                    )
                } else {
                    Text(
                        text = if (games.size > 1) "SWIPE TO SWITCH • ${state.selectedMode.title.uppercase()} MODE" else "MODE: ${state.selectedMode.title.uppercase()}",
                        fontFamily = OxaniumFamily,
                        fontSize = 10.sp,
                        letterSpacing = 0.9.sp,
                        color = MikaColors.TextSecondary.copy(alpha = 0.8f)
                    )
                }

                if (games.size > 1) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val dotsToShow = games.size.coerceAtMost(10)
                        for (i in 0 until dotsToShow) {
                            val active = i == pagerState.currentPage.coerceAtMost(dotsToShow - 1)
                            Box(
                                modifier = Modifier
                                    .width(if (active) 22.dp else 7.dp)
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(if (active) ambientAccent else Color(0x44FFFFFF))
                            )
                        }
                    }
                }

                Text(
                    text = "V${BuildConfig.VERSION_NAME} • ${tp.option.label.uppercase()}",
                    fontFamily = OxaniumFamily,
                    fontSize = 10.sp,
                    letterSpacing = 0.8.sp,
                    color = MikaColors.TextSecondary.copy(alpha = 0.65f)
                )
            }
        }
    }
}

@Composable
private fun ConsoleGameCard(
    game: GameEntry,
    bundle: HiResIconBundle?,
    playedMinutes: Int?,
    hasUsageAccess: Boolean,
    isSelected: Boolean,
    accent: Color,
    reduceEffects: Boolean,
    modifier: Modifier = Modifier,
    onStart: () -> Unit,
    onGuide: () -> Unit,
    onMore: () -> Unit,
    onRequestUsageAccess: () -> Unit
) {
    val tp = LocalThemePalette.current
    val cardShape = remember { ChamferShape(18f) }
    val btnShape = remember { ChamferShape(11f) }
    val borderColor by animateColorAsState(
        targetValue = if (isSelected) accent else Color(0x38FFFFFF),
        animationSpec = tween(220),
        label = "consoleCardBorder"
    )
    val modeColor = game.mode.accentColor()

    Box(
        modifier = modifier
            .shadow(
                elevation = if (isSelected && !reduceEffects) 18.dp else 2.dp,
                shape = cardShape,
                ambientColor = accent.copy(alpha = 0.55f),
                spotColor = accent.copy(alpha = 0.55f)
            )
            .clip(cardShape)
            .background(
                Brush.linearGradient(
                    listOf(
                        lerp(tp.cardSolid, accent, if (isSelected) 0.18f else 0.04f),
                        Color(0xEE0B121C)
                    )
                )
            )
            .border(if (isSelected) 2.dp else 1.dp, borderColor, cardShape)
            .padding(horizontal = 18.dp, vertical = 14.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Game Icon + Title + Badges
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(70.dp)
                        .clip(ChamferShape(13f))
                        .background(Color(0xAA070C14))
                        .border(1.4.dp, if (isSelected) accent else Color(0x33FFFFFF), ChamferShape(13f)),
                    contentAlignment = Alignment.Center
                ) {
                    if (bundle != null) {
                        Image(
                            bitmap = bundle.bitmap,
                            contentDescription = game.label,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.SportsEsports,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (game.autoDetected) "AUTO" else "ADDED",
                            fontFamily = OxaniumFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 8.5.sp,
                            letterSpacing = 0.7.sp,
                            color = accent,
                            modifier = Modifier
                                .clip(RoundedCornerShape(5.dp))
                                .background(accent.copy(alpha = 0.14f))
                                .border(0.8.dp, accent.copy(alpha = 0.5f), RoundedCornerShape(5.dp))
                                .padding(horizontal = 5.dp, vertical = 2.dp)
                        )
                        Text(
                            text = game.mode.title.uppercase(),
                            fontFamily = OxaniumFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 8.5.sp,
                            letterSpacing = 0.6.sp,
                            color = modeColor,
                            modifier = Modifier
                                .clip(RoundedCornerShape(5.dp))
                                .background(modeColor.copy(alpha = 0.14f))
                                .border(0.8.dp, modeColor.copy(alpha = 0.5f), RoundedCornerShape(5.dp))
                                .padding(horizontal = 5.dp, vertical = 2.dp)
                        )
                    }
                    Text(
                        text = game.label.uppercase(),
                        fontFamily = OrbitronFamily,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = if (isSelected) 17.sp else 14.sp,
                        letterSpacing = 0.8.sp,
                        color = MikaColors.TextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    val playLabel = when {
                        playedMinutes != null -> "Played $playedMinutes min (last 30d)"
                        hasUsageAccess -> "Played -- min (last 30d)"
                        else -> "Tap to allow Usage Access"
                    }
                    Text(
                        text = playLabel,
                        fontFamily = OxaniumFamily,
                        fontSize = 11.sp,
                        color = if (!hasUsageAccess && playedMinutes == null) accent else MikaColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = if (!hasUsageAccess && isSelected) {
                            Modifier.clickable(onClick = onRequestUsageAccess)
                        } else Modifier
                    )
                }
            }

            // Futuristic START GAME button + Guide/More shown ONLY on the selected card!
            AnimatedVisibility(
                visible = isSelected,
                enter = fadeIn(tween(170)) + scaleIn(tween(170), initialScale = 0.9f),
                exit = fadeOut(tween(110)) + scaleOut(tween(110), targetScale = 0.92f)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .shadow(if (reduceEffects) 0.dp else 12.dp, btnShape, ambientColor = accent, spotColor = accent)
                            .clip(btnShape)
                            .background(
                                Brush.horizontalGradient(
                                    listOf(accent, lerp(accent, MikaColors.StatusGoodGreen, 0.35f))
                                )
                            )
                            .clickable(onClick = onStart),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = Color(0xFF041016),
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = "START GAME",
                                fontFamily = OrbitronFamily,
                                fontWeight = FontWeight.Black,
                                fontSize = 13.5.sp,
                                letterSpacing = 1.9.sp,
                                color = Color(0xFF041016),
                                maxLines = 1
                            )
                        }
                    }

                    // Safe Graphics Guide + Sensitivity Notebook
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(btnShape)
                            .background(Color(0xAA132030))
                            .border(1.dp, accent.copy(alpha = 0.55f), btnShape)
                            .clickable(onClick = onGuide),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = "Graphics Guide & Sensitivity",
                            tint = MikaColors.TextPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    // OG Per-game Mode & Remove sheet
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(btnShape)
                            .background(Color(0x991C1822))
                            .border(1.dp, Color(0x38FFFFFF), btnShape)
                            .clickable(onClick = onMore),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "Game mode & remove",
                            tint = MikaColors.TextPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ConsoleEmptyCard(
    accent: Color,
    onRescan: () -> Unit,
    onAdd: () -> Unit
) {
    val tp = LocalThemePalette.current
    Column(
        modifier = Modifier
            .width(420.dp)
            .clip(ChamferShape(18f))
            .background(tp.cardSurface)
            .border(1.2.dp, accent.copy(alpha = 0.6f), ChamferShape(18f))
            .padding(22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = Icons.Rounded.SportsEsports,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(38.dp)
        )
        Text(
            text = "NO GAMES DETECTED",
            fontFamily = OrbitronFamily,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 16.sp,
            letterSpacing = 1.3.sp,
            color = MikaColors.TextPrimary
        )
        Text(
            text = "Auto-detect CATEGORY_GAME aur known game packages use karta hai (no QUERY_ALL_PACKAGES). Manual add bhi kar sakte ho.",
            fontFamily = OxaniumFamily,
            fontSize = 11.5.sp,
            color = MikaColors.TextSecondary,
            textAlign = TextAlign.Center
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                modifier = Modifier
                    .clip(ChamferShape(10f))
                    .background(accent)
                    .clickable(onClick = onRescan)
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Text("SCAN GAMES", fontFamily = OrbitronFamily, fontWeight = FontWeight.Bold, fontSize = 11.5.sp, color = Color(0xFF041016))
            }
            Box(
                modifier = Modifier
                    .clip(ChamferShape(10f))
                    .border(1.dp, accent, ChamferShape(10f))
                    .clickable(onClick = onAdd)
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Text("+ ADD GAME", fontFamily = OrbitronFamily, fontWeight = FontWeight.Bold, fontSize = 11.5.sp, color = accent)
            }
        }
    }
}

@Composable
private fun ConsoleTelemetryChip(label: String, value: String, valueColor: Color) {
    val shape = RoundedCornerShape(999.dp)
    Row(
        modifier = Modifier
            .liquidGlassPill(
                shape = shape,
                accent = valueColor.copy(alpha = 0.7f),
                tintFill = Color(0xFF0E1624)
            )
            .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontFamily = OxaniumFamily, fontSize = 9.sp, color = MikaColors.TextSecondary)
        Text(value, fontFamily = OrbitronFamily, fontWeight = FontWeight.Bold, fontSize = 9.5.sp, color = valueColor)
    }
}

@Composable
private fun ConsoleHudButton(
    icon: ImageVector,
    label: String?,
    accent: Color,
    desc: String = label ?: "",
    onClick: () -> Unit
) {
    val shape = if (LocalThemePalette.current.chamfered) ChamferShape(8f) else RoundedCornerShape(999.dp)
    Row(
        modifier = Modifier
            .liquidPressGlow(pressedScale = 0.94f)
            .liquidGlassPill(
                shape = shape,
                accent = accent,
                tintFill = Color(0xFF131C2B)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = if (label != null) 9.dp else 7.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(imageVector = icon, contentDescription = desc, tint = accent, modifier = Modifier.size(16.dp))
        if (label != null) {
            Text(label, fontFamily = OxaniumFamily, fontWeight = FontWeight.SemiBold, fontSize = 10.5.sp, color = MikaColors.TextPrimary)
        }
    }
}

@Composable
private fun ConsoleSwipeChevron(
    icon: ImageVector,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .size(36.dp)
            .liquidPressGlow(pressedScale = 0.92f)
            .liquidGlassPill(
                shape = CircleShape,
                accent = accent,
                tintFill = Color(0xFF0E1624),
                highlighted = true
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = accent, modifier = Modifier.size(21.dp))
    }
}
