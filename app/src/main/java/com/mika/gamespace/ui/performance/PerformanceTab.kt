package com.mika.gamespace.ui.performance

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.graphicsLayer
import com.mika.gamespace.ui.theme.neonSheenSweep
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mika.gamespace.data.DeviceStats
import com.mika.gamespace.ui.state.GamingMode
import com.mika.gamespace.ui.state.Phase1UiState
import com.mika.gamespace.ui.theme.MikaColors
import com.mika.gamespace.ui.theme.MikaMotion
import com.mika.gamespace.ui.theme.accentColor
import com.mika.gamespace.ui.theme.batteryStatusColor
import com.mika.gamespace.ui.theme.ramStatusColor
import com.mika.gamespace.ui.theme.tempStatusColor
import com.mika.gamespace.ui.theme.liquidGlassSurface
import com.mika.gamespace.ui.theme.tilePressScale
import java.util.Locale
import com.mika.gamespace.ui.theme.LocalThemePalette

@Composable
fun PerformanceTab(
    state: Phase1UiState,
    stats: DeviceStats,
    accent: Color,
    warnTempC: Int = 42,
    onSelectMode: (GamingMode) -> Unit
) {
    val isLandscape = androidx.compose.ui.platform.LocalConfiguration.current.orientation ==
        android.content.res.Configuration.ORIENTATION_LANDSCAPE
    val scrollState = rememberScrollState()
    val headroomStr = stats.thermalHeadroom?.let {
        String.format(Locale.US, "%.2f", it)
    } ?: "--"
    val thermalColor = when {
        (stats.thermalStatus ?: 0) >= 3 -> MikaColors.ArcHeatHigh
        (stats.thermalStatus ?: 0) >= 1 -> MikaColors.StatusWarnAmber
        else -> MikaColors.StatusGoodGreen
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = 20.dp, vertical = if (isLandscape) 6.dp else 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (isLandscape) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlassSurface(
                        shape = LocalThemePalette.current.shape(24),
                        baseColor = LocalThemePalette.current.cardSolid,
                        accent = accent,
                        reduceEffects = state.reduceEffects
                    )
                    .padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(0.95f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LiveTriangleAndArcsGauge(
                        stats = stats,
                        accent = accent,
                        warnTempC = warnTempC,
                        reduceEffects = state.reduceEffects
                    )
                    Text(
                        text = "Thermal: ${stats.thermalStatusLabel}  •  Headroom: $headroomStr",
                        style = MaterialTheme.typography.labelSmall.copy(color = thermalColor)
                    )
                }
                Column(
                    modifier = Modifier.weight(1.05f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GamingMode.entries.forEach { mode ->
                        ModeProfileCard(
                            mode = mode,
                            selected = state.selectedMode == mode,
                            reduceEffects = state.reduceEffects,
                            onClick = { onSelectMode(mode) }
                        )
                    }
                    Text(
                        text = "Previous settings automatically restore when the game closes, after a crash, or on restart.",
                        style = MaterialTheme.typography.labelSmall.copy(color = MikaColors.TextMuted),
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlassSurface(
                        shape = LocalThemePalette.current.shape(26),
                        baseColor = LocalThemePalette.current.cardSolid,
                        accent = accent,
                        reduceEffects = state.reduceEffects
                    )
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                LiveTriangleAndArcsGauge(
                    stats = stats,
                    accent = accent,
                    warnTempC = warnTempC,
                    reduceEffects = state.reduceEffects
                )
                Text(
                    text = "Thermal: ${stats.thermalStatusLabel}  •  Headroom: $headroomStr",
                    style = MaterialTheme.typography.labelSmall.copy(color = thermalColor),
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
                GamingMode.entries.forEach { mode ->
                    ModeProfileCard(
                        mode = mode,
                        selected = state.selectedMode == mode,
                        reduceEffects = state.reduceEffects,
                        onClick = { onSelectMode(mode) }
                    )
                }
                Text(
                    text = "Previous settings automatically restore when the game closes, after a crash, or on restart.",
                    style = MaterialTheme.typography.labelSmall.copy(color = MikaColors.TextMuted),
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
    }
}

@Composable
private fun LiveTriangleAndArcsGauge(
    stats: DeviceStats,
    accent: Color,
    warnTempC: Int,
    reduceEffects: Boolean
) {
    val enterReveal = remember { Animatable(if (reduceEffects) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (!reduceEffects) {
            enterReveal.animateTo(1f, spring(dampingRatio = 0.72f, stiffness = 220f))
        }
    }
    val reveal = enterReveal.value

    val batteryRatio = (stats.batteryPercent?.let { (it / 100f).coerceIn(0.1f, 1f) } ?: 0f) * reveal
    val coolingRatio = (stats.temperatureCelsius?.let { temp ->
        ((48f - temp) / (48f - 26f)).coerceIn(0.1f, 1f)
    } ?: 0f) * reveal
    val ramRatio = (if (stats.freeRamMb != null && stats.totalRamMb != null && stats.totalRamMb > 0L) {
        (stats.freeRamMb.toFloat() / stats.totalRamMb.toFloat()).coerceIn(0.1f, 1f)
    } else 0f) * reveal

    val heatArcFraction = (stats.temperatureCelsius?.let { temp ->
        ((temp - 26f) / (48f - 26f)).coerceIn(0.05f, 1f)
    } ?: 0f) * reveal
    val batteryArcFraction = (stats.batteryPercent?.let { (it / 100f).coerceIn(0.02f, 1f) } ?: 0f) * reveal

    val spec = MikaMotion.gaugeMorphSpring(reduceEffects)
    val animB by animateFloatAsState(batteryRatio, spec, label = "liveTriBattery")
    val animC by animateFloatAsState(coolingRatio, spec, label = "liveTriCooling")
    val animR by animateFloatAsState(ramRatio, spec, label = "liveTriRam")
    val animHeatArc by animateFloatAsState(heatArcFraction, spec, label = "liveHeatArc")
    val animBatArc by animateFloatAsState(batteryArcFraction, spec, label = "liveBatArc")

    val batteryText = stats.batteryPercent?.let { "$it%" } ?: "--"
    val tempText = stats.temperatureCelsius?.let { String.format(Locale.US, "%.1f°C", it) } ?: "--"
    val ramText = if (stats.freeRamMb != null && stats.totalRamMb != null) {
        String.format(Locale.US, "%d MB / %.1f GB", stats.freeRamMb, stats.totalRamMb / 1024f)
    } else "--"

    val batColor = batteryStatusColor(stats.batteryPercent)
    val tempColor = tempStatusColor(stats.temperatureCelsius, warnTempC)
    val ramColor = ramStatusColor(stats.freeRamMb, stats.totalRamMb, stats.isLowMemory)
    val heatArcColors = when {
        stats.temperatureCelsius == null -> listOf(MikaColors.TextMuted, MikaColors.TextMuted)
        stats.temperatureCelsius >= warnTempC -> listOf(MikaColors.ArcHeatHigh, MikaColors.ArcHeatMid)
        stats.temperatureCelsius >= 38f -> listOf(MikaColors.StatusWarnAmber, MikaColors.ArcHeatLow)
        else -> listOf(MikaColors.StatusGoodGreen, Color(0xFF4ADE80))
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Each reading shown strictly ONCE: Battery & Cooling (temperature) on top
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 30.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Battery", style = MaterialTheme.typography.labelMedium)
                Text(batteryText, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = batColor)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Cooling", style = MaterialTheme.typography.labelMedium)
                Text(tempText, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = tempColor)
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(152.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                val cy = size.height * 0.48f
                val triRadius = size.minDimension * 0.44f

                val vBattery = Offset(cx - triRadius * 1.05f, cy - triRadius * 0.68f)
                val vCooling = Offset(cx + triRadius * 1.05f, cy - triRadius * 0.68f)
                val vRam = Offset(cx, cy + triRadius * 0.96f)
                val center = Offset(cx, cy - triRadius * 0.14f)

                val outerPath = Path().apply {
                    moveTo(vBattery.x, vBattery.y)
                    lineTo(vCooling.x, vCooling.y)
                    lineTo(vRam.x, vRam.y)
                    close()
                }
                drawPath(outerPath, color = Color(0x33FFFFFF))
                drawPath(
                    outerPath,
                    color = Color(0x55FFFFFF),
                    style = Stroke(width = 1.5.dp.toPx(), join = StrokeJoin.Round)
                )

                if (animB > 0f || animC > 0f || animR > 0f) {
                    val pB = lerpOffset(center, vBattery, animB)
                    val pC = lerpOffset(center, vCooling, animC)
                    val pR = lerpOffset(center, vRam, animR)
                    val innerPath = Path().apply {
                        moveTo(pB.x, pB.y)
                        lineTo(pC.x, pC.y)
                        lineTo(pR.x, pR.y)
                        close()
                    }
                    drawPath(
                        innerPath,
                        brush = Brush.verticalGradient(
                            listOf(accent.copy(alpha = 0.72f), accent.copy(alpha = 0.34f))
                        )
                    )
                    drawPath(
                        innerPath,
                        color = accent,
                        style = Stroke(width = 2.dp.toPx(), join = StrokeJoin.Round)
                    )
                    // Glowing vertex nodes
                    listOf(pB to batColor, pC to tempColor, pR to ramColor).forEach { (pt, nodeColor) ->
                        drawCircle(nodeColor.copy(alpha = 0.36f), radius = 7.dp.toPx(), center = pt)
                        drawCircle(Color.White, radius = 2.8.dp.toPx(), center = pt)
                    }
                }

                val arcSize = Size(width = size.width * 0.72f, height = size.height * 0.92f)
                val arcTopLeft = Offset((size.width - arcSize.width) / 2f, (size.height - arcSize.height) / 2f)
                val arcStroke = 4.5.dp.toPx()

                drawArc(
                    color = MikaColors.ArcTrack,
                    startAngle = 144f,
                    sweepAngle = 72f,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(width = arcStroke, cap = StrokeCap.Round)
                )
                if (animHeatArc > 0f) {
                    val sweep = 72f * animHeatArc
                    drawArc(
                        brush = Brush.verticalGradient(heatArcColors),
                        startAngle = 144f,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = arcTopLeft,
                        size = arcSize,
                        style = Stroke(width = arcStroke, cap = StrokeCap.Round)
                    )
                    val tipRad = Math.toRadians((144f + sweep).toDouble())
                    val tip = Offset(
                        x = arcTopLeft.x + arcSize.width / 2f + (arcSize.width / 2f) * kotlin.math.cos(tipRad).toFloat(),
                        y = arcTopLeft.y + arcSize.height / 2f + (arcSize.height / 2f) * kotlin.math.sin(tipRad).toFloat()
                    )
                    drawCircle(tempColor.copy(alpha = 0.42f), radius = 7.dp.toPx(), center = tip)
                    drawCircle(Color.White, radius = 2.5.dp.toPx(), center = tip)
                }

                drawArc(
                    color = MikaColors.ArcTrack,
                    startAngle = -36f,
                    sweepAngle = 72f,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(width = arcStroke, cap = StrokeCap.Round)
                )
                if (animBatArc > 0f) {
                    val sweep = -72f * animBatArc
                    drawArc(
                        color = batColor,
                        startAngle = 36f,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = arcTopLeft,
                        size = arcSize,
                        style = Stroke(width = arcStroke, cap = StrokeCap.Round)
                    )
                    val tipRad = Math.toRadians((36f + sweep).toDouble())
                    val tip = Offset(
                        x = arcTopLeft.x + arcSize.width / 2f + (arcSize.width / 2f) * kotlin.math.cos(tipRad).toFloat(),
                        y = arcTopLeft.y + arcSize.height / 2f + (arcSize.height / 2f) * kotlin.math.sin(tipRad).toFloat()
                    )
                    drawCircle(batColor.copy(alpha = 0.42f), radius = 7.dp.toPx(), center = tip)
                    drawCircle(Color.White, radius = 2.5.dp.toPx(), center = tip)
                }
            }
        }

        // Bottom row: concise state badges only (NO duplicate temp/battery/cooling labels) + single Free RAM readout
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Text(
                text = when {
                    stats.temperatureCelsius == null -> "--"
                    stats.temperatureCelsius >= warnTempC -> "High heat"
                    stats.temperatureCelsius >= 38f -> "Warm"
                    else -> "Cool"
                },
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = tempColor
            )
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Free RAM", style = MaterialTheme.typography.labelMedium)
                Text(ramText, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = ramColor)
            }
            Text(
                text = if (stats.isCharging) "Charging" else "On battery",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = if (stats.isCharging) com.mika.gamespace.ui.theme.LocalThemePalette.current.secondary else MikaColors.TextSecondary
            )
        }
    }
}

@Composable
private fun ModeProfileCard(
    mode: GamingMode,
    selected: Boolean,
    reduceEffects: Boolean,
    onClick: () -> Unit
) {
    val accent = mode.accentColor()
    val borderColor by animateColorAsState(
        targetValue = if (selected) accent else Color(0x1FFFFFFF),
        animationSpec = MikaMotion.accentCrossfadeSpec(reduceEffects),
        label = "modeBorder"
    )
    val bgColor by animateColorAsState(
        targetValue = if (selected) accent.copy(alpha = 0.14f) else Color(0x553E454E),
        animationSpec = MikaMotion.accentCrossfadeSpec(reduceEffects),
        label = "modeBg"
    )
    val titleColor by animateColorAsState(
        targetValue = if (selected) accent else MikaColors.TextPrimary,
        animationSpec = MikaMotion.accentCrossfadeSpec(reduceEffects),
        label = "modeTitle"
    )

    val popScale = remember { Animatable(1f) }
    val sheen = remember { Animatable(1.2f) }
    LaunchedEffect(selected) {
        if (selected && !reduceEffects) {
            popScale.snapTo(0.97f)
            sheen.snapTo(0f)
            popScale.animateTo(1f, MikaMotion.cardSelectPopSpring(false))
            sheen.animateTo(1f, tween(durationMillis = 480, easing = FastOutSlowInEasing))
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = popScale.value
                scaleY = popScale.value
            }
            .tilePressScale(reduceEffects = reduceEffects, pressedScale = 0.98f)
            .shadow(
                elevation = if (selected && !reduceEffects) 12.dp else 0.dp,
                shape = LocalThemePalette.current.shape(18),
                ambientColor = accent.copy(alpha = 0.45f),
                spotColor = accent.copy(alpha = 0.55f)
            )
            .clip(LocalThemePalette.current.shape(18))
            .background(bgColor)
            .neonSheenSweep(progress = sheen.value, color = accent, alpha = 0.24f)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = borderColor,
                shape = LocalThemePalette.current.shape(18)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Text(
            text = "${mode.title} mode",
            style = MaterialTheme.typography.titleMedium.copy(
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            ),
            color = titleColor
        )
        Text(
            text = mode.shortSummary,
            style = MaterialTheme.typography.bodySmall.copy(
                color = if (selected) titleColor.copy(alpha = 0.92f) else MikaColors.TextPrimary.copy(alpha = 0.85f),
                fontWeight = FontWeight.Medium
            )
        )
        Text(
            text = mode.profileDetails.joinToString(" • "),
            style = MaterialTheme.typography.bodySmall.copy(
                color = if (selected) MikaColors.TextPrimary.copy(alpha = 0.85f) else MikaColors.TextSecondary
            )
        )
    }
}

private fun lerpOffset(start: Offset, end: Offset, fraction: Float): Offset = Offset(
    x = start.x + (end.x - start.x) * fraction,
    y = start.y + (end.y - start.y) * fraction
)
