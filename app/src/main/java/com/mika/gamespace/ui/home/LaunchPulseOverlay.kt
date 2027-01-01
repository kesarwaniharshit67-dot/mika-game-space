package com.mika.gamespace.ui.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mika.gamespace.ui.theme.MikaColors
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Original Mika Game Space launch intro (~520 ms cosmetic sweep inspired by HyperOS lens-flare
 * + ROG/RedMagic chamfered HUD). Automatically skipped in Power saving mode or when phone >= 42°C.
 * Does NOT fake FPS or CPU boost.
 */
@Composable
fun LaunchPulseOverlay(
    gameLabel: String,
    accent: Color,
    secondaryAccent: Color = com.mika.gamespace.ui.theme.LocalThemePalette.current.secondary,
    onLaunchNow: () -> Unit,
    onFinished: () -> Unit
) {
    val progress = remember { Animatable(0f) }

    LaunchedEffect(gameLabel) {
        progress.snapTo(0f)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing)
        )
        onLaunchNow()
        delay(60L)
        onFinished()
    }

    val p = progress.value
    val fadeInOut = when {
        p < 0.18f -> p / 0.18f
        p > 0.84f -> ((1f - p) / 0.16f).coerceIn(0f, 1f)
        else -> 1f
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = (0.96f * fadeInOut).coerceIn(0f, 0.97f) }
            .background(
                Brush.radialGradient(
                    colors = listOf(accent.copy(alpha = 0.18f), Color(0xFF0A0D12), Color(0xFF030406))
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val maxR = size.minDimension * 0.62f

            // Ambient radial glow
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        accent.copy(alpha = 0.30f * fadeInOut),
                        secondaryAccent.copy(alpha = 0.14f * fadeInOut),
                        Color.Transparent
                    ),
                    center = Offset(cx, cy),
                    radius = maxR * (0.45f + p * 0.85f)
                ),
                radius = maxR * (0.45f + p * 0.85f),
                center = Offset(cx, cy)
            )

            // HyperOS-style horizontal lens-flare streak sweeping across center
            val flareX = size.width * (-0.3f + p * 1.6f)
            drawLine(
                brush = Brush.horizontalGradient(
                    colors = listOf(Color.Transparent, secondaryAccent.copy(alpha = 0.85f * fadeInOut), Color.White.copy(alpha = 0.9f * fadeInOut), accent.copy(alpha = 0.85f * fadeInOut), Color.Transparent),
                    startX = flareX - size.width * 0.48f,
                    endX = flareX + size.width * 0.48f
                ),
                start = Offset(0f, cy),
                end = Offset(size.width, cy),
                strokeWidth = 3.dp.toPx() * (1.2f - p * 0.5f)
            )

            // Expanding chamfered corner brackets (mecha / ROG frame feel)
            val fw = size.width * (0.36f + p * 0.10f)
            val fh = 90.dp.toPx() + p * 16.dp.toPx()
            val tick = 22.dp.toPx()
            val bStroke = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Miter)
            val bCol = accent.copy(alpha = 0.82f * fadeInOut)
            val corners = listOf(
                Triple(-1f, -1f, Offset(cx - fw, cy - fh)),
                Triple(1f, -1f, Offset(cx + fw, cy - fh)),
                Triple(-1f, 1f, Offset(cx - fw, cy + fh)),
                Triple(1f, 1f, Offset(cx + fw, cy + fh))
            )
            corners.forEach { (sx, sy, pt) ->
                val bp = Path().apply {
                    moveTo(pt.x, pt.y - sy * tick)
                    lineTo(pt.x, pt.y)
                    lineTo(pt.x - sx * tick, pt.y)
                }
                drawPath(bp, bCol, style = bStroke)
            }

            // 3 expanding neon hexagons
            val rings = listOf(
                Triple(0.28f + p * 0.72f, accent, 2.4.dp.toPx()),
                Triple(0.18f + p * 0.56f, secondaryAccent, 1.8.dp.toPx()),
                Triple(0.10f + p * 0.42f, Color.White, 1.1.dp.toPx())
            )
            rings.forEachIndexed { idx, (scale, color, strokeW) ->
                val r = maxR * scale
                val rot = (if (idx % 2 == 0) 1f else -1f) * p * 0.38f
                val path = Path().apply {
                    for (i in 0..5) {
                        val angle = (PI / 3.0 * i + rot - PI / 6.0).toFloat()
                        val x = cx + cos(angle) * r
                        val y = cy + sin(angle) * r
                        if (i == 0) moveTo(x, y) else lineTo(x, y)
                    }
                    close()
                }
                drawPath(
                    path = path,
                    color = color.copy(alpha = (1f - p * 0.55f) * 0.72f),
                    style = Stroke(width = strokeW, join = StrokeJoin.Round)
                )
            }
        }

        Column(
            modifier = Modifier
                .padding(horizontal = 32.dp)
                .graphicsLayer {
                    val s = 0.88f + 0.16f * p
                    scaleX = s
                    scaleY = s
                },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Text(
                text = "MIKA READY",
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.ExtraBold,
                    fontStyle = FontStyle.Italic,
                    letterSpacing = 3.sp,
                    color = accent
                )
            )
            Text(
                text = gameLabel,
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 27.sp,
                    color = Color.White
                )
            )
            Spacer(modifier = Modifier.height(6.dp))
            Box(
                modifier = Modifier
                    .width((48 + p * 120).dp)
                    .height(2.dp)
                    .background(
                        Brush.horizontalGradient(listOf(accent, secondaryAccent))
                    )
            )
            Text(
                text = "Profile applied • Launching…",
                style = MaterialTheme.typography.labelSmall.copy(
                    color = MikaColors.TextSecondary
                )
            )
        }
    }
}
