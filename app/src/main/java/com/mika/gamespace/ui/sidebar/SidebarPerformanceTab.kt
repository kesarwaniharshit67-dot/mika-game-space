package com.mika.gamespace.ui.sidebar

import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mika.gamespace.ui.state.GamingMode
import com.mika.gamespace.ui.state.Phase1UiState
import com.mika.gamespace.ui.state.RefreshRateChoice
import com.mika.gamespace.ui.theme.MikaColors
import com.mika.gamespace.ui.theme.NumberCountUpText
import com.mika.gamespace.ui.theme.tilePressScale

/**
 * Screen C Performance tab with original "MIKA BOOST" header,
 * big center Temperature readout framed by animated 4 slash accents,
 * sliding glowing mode pill switcher, refresh rate row, and "More settings".
 */
@Composable
fun SidebarPerformanceTab(
    state: Phase1UiState,
    accent: Color,
    onSelectMode: (GamingMode) -> Unit,
    onSelectRefreshChoice: (RefreshRateChoice) -> Unit,
    onMoreSettingsClick: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val density = LocalDensity.current

    // One-shot slash/bracket lock-in when panel opens or mode changes
    val slashAnim = remember { Animatable(if (state.reduceEffects) 1f else 0f) }
    LaunchedEffect(state.selectedMode) {
        if (state.reduceEffects) {
            slashAnim.snapTo(1f)
        } else {
            slashAnim.snapTo(0.25f)
            slashAnim.animateTo(1f, spring(dampingRatio = 0.65f, stiffness = 360f))
        }
    }
    val slashLock = slashAnim.value

    // Subtle halo breath ONLY while this panel tab is composed & not reduced-motion
    val haloPulse = if (!state.reduceEffects) {
        val tr = rememberInfiniteTransition(label = "sidebarHeroHalo")
        tr.animateFloat(
            initialValue = 0.78f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2200, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "haloAlpha"
        ).value
    } else 0.85f

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header: italic "MIKA BOOST" (original branding)
        Text(
            text = "MIKA BOOST",
            style = MaterialTheme.typography.titleMedium.copy(
                fontSize = 15.sp,
                fontWeight = FontWeight.ExtraBold,
                fontStyle = FontStyle.Italic,
                letterSpacing = 1.4.sp,
                color = MikaColors.TextPrimary.copy(alpha = 0.92f)
            ),
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )

        // Hero cluster: Battery | Temperature (big center w/ 4 slashes) | Ping
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(92.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                val cy = size.height / 2f

                // Subtle radial accent glow behind center Temperature
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(accent.copy(alpha = 0.28f * haloPulse), Color.Transparent),
                        center = Offset(cx, cy),
                        radius = size.height * (0.70f + 0.08f * haloPulse)
                    ),
                    radius = size.height * (0.70f + 0.08f * haloPulse),
                    center = Offset(cx, cy)
                )

                // Outer subtle angled chevron brackets sliding slightly inward on lock
                val inset = (1f - slashLock) * 8.dp.toPx()
                val leftTip = Offset(10.dp.toPx() - inset, cy)
                val rightTip = Offset(size.width - 10.dp.toPx() + inset, cy)
                val bracketPathL = Path().apply {
                    moveTo(leftTip.x + 22.dp.toPx(), cy - 30.dp.toPx())
                    lineTo(leftTip.x, cy)
                    lineTo(leftTip.x + 22.dp.toPx(), cy + 30.dp.toPx())
                }
                val bracketPathR = Path().apply {
                    moveTo(rightTip.x - 22.dp.toPx(), cy - 30.dp.toPx())
                    lineTo(rightTip.x, cy)
                    lineTo(rightTip.x - 22.dp.toPx(), cy + 30.dp.toPx())
                }
                drawPath(bracketPathL, accent.copy(alpha = 0.50f * slashLock), style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round))
                drawPath(bracketPathR, accent.copy(alpha = 0.50f * slashLock), style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round))

                // 4 signature diagonal slash accents framing center Temperature
                val slashColor = accent.copy(alpha = 0.92f * slashLock)
                val sw = 2.6.dp.toPx()
                val spread = (1f - slashLock) * 7.dp.toPx()
                val dx = 38.dp.toPx() + spread
                val dy = 24.dp.toPx() + spread * 0.6f
                val len = 10.dp.toPx()
                drawLine(slashColor, Offset(cx - dx - len, cy - dy - len), Offset(cx - dx, cy - dy), sw, StrokeCap.Round)
                drawLine(slashColor, Offset(cx + dx, cy - dy), Offset(cx + dx + len, cy - dy - len), sw, StrokeCap.Round)
                drawLine(slashColor, Offset(cx - dx - len, cy + dy + len), Offset(cx - dx, cy + dy), sw, StrokeCap.Round)
                drawLine(slashColor, Offset(cx + dx, cy + dy), Offset(cx + dx + len, cy + dy + len), sw, StrokeCap.Round)
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val batCol = com.mika.gamespace.ui.theme.batteryStatusColor(state.batteryPercent)
                val tempCol = com.mika.gamespace.ui.theme.tempStatusColor(state.temperatureCelsius?.toFloat())
                val pingCol = com.mika.gamespace.ui.theme.pingStatusColor(state.pingMs)

                // Left: Battery %
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(64.dp)) {
                    Text("Battery", style = MaterialTheme.typography.labelSmall, color = MikaColors.TextSecondary)
                    NumberCountUpText(
                        value = state.batteryPercent,
                        suffix = if (state.batteryPercent != null) "%" else "",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold, fontSize = 20.sp),
                        color = if (state.batteryPercent != null) batCol else MikaColors.TextPrimary,
                        reduceEffects = state.reduceEffects
                    )
                    Icon(
                        imageVector = Icons.Rounded.BatteryStd,
                        contentDescription = null,
                        tint = batCol,
                        modifier = Modifier.size(14.dp)
                    )
                }

                // Center BIG: Temperature (replaces FPS!)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Temperature", style = MaterialTheme.typography.labelSmall, color = MikaColors.TextPrimary.copy(alpha = 0.85f))
                    NumberCountUpText(
                        value = state.temperatureCelsius,
                        style = MaterialTheme.typography.displaySmall.copy(fontSize = 30.sp, fontWeight = FontWeight.ExtraBold),
                        color = if (state.temperatureCelsius != null) tempCol else MikaColors.TextPrimary,
                        reduceEffects = state.reduceEffects
                    )
                    Text(
                        text = "°C",
                        style = MaterialTheme.typography.labelMedium.copy(color = tempCol, fontWeight = FontWeight.Bold)
                    )
                }

                // Right: Ping
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(64.dp)) {
                    Text("Ping", style = MaterialTheme.typography.labelSmall, color = MikaColors.TextSecondary)
                    NumberCountUpText(
                        value = state.pingMs,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold, fontSize = 20.sp),
                        color = if (state.pingMs != null) pingCol else MikaColors.TextPrimary,
                        reduceEffects = state.reduceEffects
                    )
                    Text("ms", style = MaterialTheme.typography.labelSmall, color = pingCol)
                }
            }
        }

        // Mode switcher with real sliding glowing pill indicator (GPU translationX)
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0x55272D35))
                .border(0.8.dp, Color.White.copy(alpha = if (state.reduceEffects) 0.12f else 0.22f), RoundedCornerShape(12.dp))
                .padding(3.dp)
        ) {
            val slotCount = GamingMode.entries.size
            val slotWidthDp = maxWidth / slotCount
            val slotWidthPx = with(density) { slotWidthDp.toPx() }
            val selectedIndex = state.selectedMode.ordinal
            val pillX by animateFloatAsState(
                targetValue = selectedIndex * slotWidthPx,
                animationSpec = if (state.reduceEffects) tween(90) else spring(dampingRatio = 0.72f, stiffness = 440f),
                label = "modePillSlideX"
            )

            Box(
                modifier = Modifier
                    .graphicsLayer { translationX = pillX }
                    .width(slotWidthDp)
                    .height(32.dp)
                    .shadow(
                        elevation = if (state.reduceEffects) 0.dp else 8.dp,
                        shape = RoundedCornerShape(10.dp),
                        ambientColor = accent.copy(alpha = 0.45f),
                        spotColor = accent.copy(alpha = 0.55f)
                    )
                    .clip(RoundedCornerShape(10.dp))
                    .background(accent)
            )

            Row(modifier = Modifier.fillMaxWidth()) {
                GamingMode.entries.forEach { mode ->
                    val selected = state.selectedMode == mode
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(32.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onSelectMode(mode) }
                            .padding(horizontal = 2.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = mode.sidebarLabel,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 11.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) Color.White else MikaColors.TextPrimary.copy(alpha = 0.86f)
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Refresh rate row
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Screen refresh rate (${state.screenHz?.let { "$it Hz" } ?: "-- Hz"})",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
            )
            Text(
                text = "App profiles only — does not change CPU/GPU speed.",
                style = MaterialTheme.typography.labelSmall.copy(color = MikaColors.TextSecondary)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RefreshRateChoice.entries.forEach { choice ->
                    val selected = state.refreshRateChoice == choice
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .tilePressScale(reduceEffects = state.reduceEffects)
                            .clip(com.mika.gamespace.ui.theme.LocalThemePalette.current.shape(10))
                            .background(if (selected) accent.copy(alpha = 0.18f) else com.mika.gamespace.ui.theme.LocalThemePalette.current.tileSurface)
                            .border(
                                width = if (selected) 1.dp else 0.8.dp,
                                color = if (selected) accent else Color.White.copy(alpha = if (state.reduceEffects) 0.14f else 0.24f),
                                shape = com.mika.gamespace.ui.theme.LocalThemePalette.current.shape(10)
                            )
                            .clickable {
                                onSelectRefreshChoice(choice)
                                val res = com.mika.gamespace.profile.SystemControlHelper.applyRefreshRateSmart(
                                    context = context,
                                    choice = choice,
                                    openSettingsIfBlocked = true
                                )
                                onShowMessage(res.message)
                            }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = choice.label,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) accent else MikaColors.TextPrimary
                            )
                        )
                    }
                }
            }
        }

        // Bottom "More settings" link -> Screen B
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onMoreSettingsClick)
                .padding(vertical = 6.dp)
        ) {
            Text(
                text = "More settings",
                style = MaterialTheme.typography.labelMedium.copy(
                    color = MikaColors.TextSecondary,
                    fontWeight = FontWeight.Medium
                )
            )
        }
    }
}
