package com.mika.gamespace.ui.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.mika.gamespace.ui.theme.MikaColors
import kotlin.math.cos
import kotlin.math.sin

/**
 * Original procedural neon glass cubes centerpiece (no OPPO/realme assets).
 * Renders translucent isometric cubes with glowing electric green and cyan-blue edges,
 * slow glint shimmer, tiny drifting diamond motes, and a one-shot ripple when switching games.
 * Automatically freezes motion when [animate] is false (e.g., Power saving, hot >= 42 C, or panel open).
 */
@Composable
fun NeonGlassCubesArt(
    animate: Boolean,
    accentGlow: Color = com.mika.gamespace.ui.theme.LocalThemePalette.current.primary,
    secondaryGlow: Color = com.mika.gamespace.ui.theme.LocalThemePalette.current.secondary,
    selectionPulseKey: String? = null,
    modifier: Modifier = Modifier
) {
    val floatOffset: Float
    val glowPulse: Float
    val driftAngle: Float
    val glintPhase: Float
    val ripple = remember { Animatable(0f) }

    LaunchedEffect(selectionPulseKey, animate) {
        if (animate && selectionPulseKey != null) {
            ripple.snapTo(1f)
            ripple.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing)
            )
        } else {
            ripple.snapTo(0f)
        }
    }

    if (animate) {
        val transition = rememberInfiniteTransition(label = "neonCubesFloat")
        floatOffset = transition.animateFloat(
            initialValue = -10f,
            targetValue = 10f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3600, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "cubeFloatY"
        ).value
        glowPulse = transition.animateFloat(
            initialValue = 0.72f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2700, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "cubeGlowPulse"
        ).value
        driftAngle = transition.animateFloat(
            initialValue = -0.05f,
            targetValue = 0.05f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 4800, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "cubeDriftAngle"
        ).value
        glintPhase = transition.animateFloat(
            initialValue = -0.4f,
            targetValue = 1.4f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 4200, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "cubeGlint"
        ).value
    } else {
        floatOffset = 0f
        glowPulse = 0.85f
        driftAngle = 0f
        glintPhase = -1f
    }

    val rippleVal = ripple.value

    Canvas(modifier = modifier.fillMaxSize()) {
        val minDim = size.minDimension
        val cx = size.width * 0.50f
        val cy = size.height * 0.53f

        // Ambient emerald wash behind the hero cubes (+ momentary kick on game switch)
        val bloomBoost = 1f + rippleVal * 0.45f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    accentGlow.copy(alpha = (0.28f * glowPulse * bloomBoost).coerceAtMost(0.48f)),
                    secondaryGlow.copy(alpha = 0.12f * glowPulse),
                    Color.Transparent
                ),
                center = Offset(cx, cy),
                radius = minDim * (0.58f + rippleVal * 0.08f)
            ),
            radius = minDim * (0.58f + rippleVal * 0.08f),
            center = Offset(cx, cy)
        )

        // Subtle expanding ring on game selection switch
        if (rippleVal > 0.02f) {
            val rProgress = 1f - rippleVal
            drawCircle(
                color = accentGlow.copy(alpha = rippleVal * 0.42f),
                radius = minDim * (0.20f + rProgress * 0.34f),
                center = Offset(cx, cy),
                style = Stroke(width = (2.2f * rippleVal).dp.toPx())
            )
        }

        // 4 tiny floating ambient diamond motes (zero blur, cheap on mobile GPUs)
        val motes = listOf(
            Triple(-0.34f, -0.18f, 1.0f),
            Triple(0.32f, -0.02f, -0.8f),
            Triple(-0.22f, 0.34f, 0.6f),
            Triple(0.24f, 0.28f, -1.1f)
        )
        motes.forEach { (ox, oy, speed) ->
            val mx = cx + minDim * ox
            val my = cy + minDim * oy + floatOffset * speed * 1.1f
            drawCircle(
                color = (if (speed > 0) accentGlow else secondaryGlow).copy(alpha = 0.46f * glowPulse),
                radius = 2.2.dp.toPx(),
                center = Offset(mx, my)
            )
        }

        // Upper secondary cube (smaller, higher-right)
        drawGlassCube(
            center = Offset(
                x = cx + minDim * 0.14f,
                y = cy - minDim * 0.24f - floatOffset * 0.75f * density / 2f
            ),
            radius = minDim * 0.21f,
            tiltRad = 0.24f + driftAngle * 0.6f - rippleVal * 0.10f,
            primaryEdge = accentGlow,
            secondaryEdge = secondaryGlow,
            glowAlpha = 0.78f * glowPulse,
            extendRays = true
        )

        // Primary foreground hero cube
        drawGlassCube(
            center = Offset(
                x = cx - minDim * 0.04f,
                y = cy + minDim * 0.07f + floatOffset * density / 2f
            ),
            radius = minDim * (0.29f + rippleVal * 0.018f),
            tiltRad = -0.26f + driftAngle + rippleVal * 0.14f,
            primaryEdge = secondaryGlow,
            secondaryEdge = accentGlow,
            glowAlpha = (1.0f * glowPulse * (1f + rippleVal * 0.2f)).coerceAtMost(1f),
            extendRays = true
        )

        // Subtle diagonal light-glint line gliding across center hero zone
        if (glintPhase in 0f..1f) {
            val gx = cx - minDim * 0.28f + minDim * 0.56f * glintPhase
            val gy = cy + minDim * 0.04f
            drawLine(
                brush = Brush.linearGradient(
                    colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.26f), Color.Transparent),
                    start = Offset(gx - 18.dp.toPx(), gy - 42.dp.toPx()),
                    end = Offset(gx + 18.dp.toPx(), gy + 42.dp.toPx())
                ),
                start = Offset(gx - 18.dp.toPx(), gy - 42.dp.toPx()),
                end = Offset(gx + 18.dp.toPx(), gy + 42.dp.toPx()),
                strokeWidth = 6.dp.toPx(),
                cap = StrokeCap.Round
            )
        }

        // Small floating prism shard bottom-left for depth
        drawGlassCube(
            center = Offset(
                x = cx - minDim * 0.26f,
                y = cy + minDim * 0.28f - floatOffset * 0.45f * density / 2f
            ),
            radius = minDim * 0.075f,
            tiltRad = 0.55f - driftAngle,
            primaryEdge = accentGlow,
            secondaryEdge = secondaryGlow,
            glowAlpha = 0.58f * glowPulse,
            extendRays = false
        )
    }
}

private fun DrawScope.drawGlassCube(
    center: Offset,
    radius: Float,
    tiltRad: Float,
    primaryEdge: Color,
    secondaryEdge: Color,
    glowAlpha: Float,
    extendRays: Boolean
) {
    // 3D rotated isometric cube corners projected orthogonally with slight perspective skew
    val baseCorners = arrayOf(
        floatArrayOf(-1f, -1f, -1f),
        floatArrayOf(1f, -1f, -1f),
        floatArrayOf(1f, 1f, -1f),
        floatArrayOf(-1f, 1f, -1f),
        floatArrayOf(-1f, -1f, 1f),
        floatArrayOf(1f, -1f, 1f),
        floatArrayOf(1f, 1f, 1f),
        floatArrayOf(-1f, 1f, 1f)
    )

    val rotY = 0.62f + tiltRad
    val rotX = 0.48f
    val cosY = cos(rotY)
    val sinY = sin(rotY)
    val cosX = cos(rotX)
    val sinX = sin(rotX)

    val scale = radius * 0.62f
    val pts = Array(8) { i ->
        val x0 = baseCorners[i][0]
        val y0 = baseCorners[i][1]
        val z0 = baseCorners[i][2]

        val x1 = x0 * cosY - z0 * sinY
        val z1 = x0 * sinY + z0 * cosY
        val y2 = y0 * cosX - z1 * sinX
        val z2 = y0 * sinX + z1 * cosX

        val persp = 1f + z2 * 0.08f
        Offset(
            x = center.x + x1 * scale * persp,
            y = center.y + y2 * scale * persp
        )
    }

    // Translucent glass faces
    val topFace = quadPath(pts[0], pts[1], pts[5], pts[4])
    val leftFace = quadPath(pts[0], pts[4], pts[7], pts[3])
    val frontFace = quadPath(pts[4], pts[5], pts[6], pts[7])

    drawPath(
        path = topFace,
        brush = Brush.linearGradient(
            colors = listOf(
                secondaryEdge.copy(alpha = 0.28f * glowAlpha),
                Color(0x220D1A18),
                primaryEdge.copy(alpha = 0.14f * glowAlpha)
            ),
            start = pts[0],
            end = pts[5]
        )
    )
    drawPath(
        path = leftFace,
        brush = Brush.linearGradient(
            colors = listOf(
                primaryEdge.copy(alpha = 0.22f * glowAlpha),
                Color(0x330A1318),
                secondaryEdge.copy(alpha = 0.12f * glowAlpha)
            ),
            start = pts[0],
            end = pts[7]
        )
    )
    drawPath(
        path = frontFace,
        brush = Brush.linearGradient(
            colors = listOf(
                Color(0x1E0D151A),
                secondaryEdge.copy(alpha = 0.34f * glowAlpha),
                Color(0x180B1915)
            ),
            start = pts[4],
            end = pts[6]
        )
    )

    // Back subtle wireframe edges for hollow-glass depth
    val backEdges = listOf(
        pts[1] to pts[2],
        pts[2] to pts[3],
        pts[2] to pts[6]
    )
    for ((a, b) in backEdges) {
        drawLine(
            color = secondaryEdge.copy(alpha = 0.22f * glowAlpha),
            start = a,
            end = b,
            strokeWidth = 1.dp.toPx(),
            cap = StrokeCap.Round
        )
    }

    // Hero front glowing edges (outer soft bloom + crisp bright neon core)
    val greenEdges = listOf(
        pts[0] to pts[1],
        pts[1] to pts[5],
        pts[6] to pts[7],
        pts[7] to pts[3],
        pts[3] to pts[0]
    )
    val cyanEdges = listOf(
        pts[0] to pts[4],
        pts[4] to pts[5],
        pts[5] to pts[6],
        pts[4] to pts[7]
    )

    for ((a, b) in greenEdges) {
        drawNeonEdge(a, b, secondaryEdge, glowAlpha, extendRays)
    }
    for ((a, b) in cyanEdges) {
        drawNeonEdge(a, b, primaryEdge, glowAlpha, false)
    }

    // Subtle crisp outline on front face
    drawPath(
        path = frontFace,
        color = primaryEdge.copy(alpha = 0.55f * glowAlpha),
        style = Stroke(width = 1.dp.toPx(), join = StrokeJoin.Round)
    )
}

private fun DrawScope.drawNeonEdge(
    start: Offset,
    end: Offset,
    color: Color,
    glowAlpha: Float,
    extendRay: Boolean
) {
    drawLine(
        color = color.copy(alpha = 0.16f * glowAlpha),
        start = start,
        end = end,
        strokeWidth = 10.dp.toPx(),
        cap = StrokeCap.Round
    )
    drawLine(
        color = color.copy(alpha = 0.42f * glowAlpha),
        start = start,
        end = end,
        strokeWidth = 4.dp.toPx(),
        cap = StrokeCap.Round
    )
    drawLine(
        color = Color.White.copy(alpha = 0.72f * glowAlpha),
        start = start,
        end = end,
        strokeWidth = 1.25.dp.toPx(),
        cap = StrokeCap.Round
    )

    if (extendRay) {
        val dx = end.x - start.x
        val dy = end.y - start.y
        val rayEnd = Offset(end.x + dx * 0.42f, end.y + dy * 0.42f)
        drawLine(
            brush = Brush.linearGradient(
                colors = listOf(color.copy(alpha = 0.35f * glowAlpha), Color.Transparent),
                start = end,
                end = rayEnd
            ),
            start = end,
            end = rayEnd,
            strokeWidth = 1.2.dp.toPx(),
            cap = StrokeCap.Round
        )
    }
}

private fun quadPath(a: Offset, b: Offset, c: Offset, d: Offset): Path = Path().apply {
    moveTo(a.x, a.y)
    lineTo(b.x, b.y)
    lineTo(c.x, c.y)
    lineTo(d.x, d.y)
    close()
}
