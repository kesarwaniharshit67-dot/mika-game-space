package com.mika.gamespace.ui.theme

import android.content.Context
import android.os.Build
import android.view.WindowManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import kotlin.math.roundToInt

/**
 * Shared 90 Hz animation constants and reduced-motion utilities.
 * Animations automatically soften or snap when Power saving mode is selected or device is >= 42 C.
 */
object MikaMotion {
    fun <T> panelSpring(reduceEffects: Boolean) = if (reduceEffects) {
        tween<T>(durationMillis = 110, easing = FastOutSlowInEasing)
    } else {
        spring<T>(
            dampingRatio = 0.78f,
            stiffness = 420f
        )
    }

    fun panelOpenSpring(reduceEffects: Boolean) = if (reduceEffects) {
        tween<Float>(durationMillis = 100, easing = FastOutSlowInEasing)
    } else {
        spring<Float>(
            dampingRatio = 0.74f,
            stiffness = 380f
        )
    }

    fun gaugeMorphSpring(reduceEffects: Boolean) = if (reduceEffects) {
        tween<Float>(durationMillis = 100, easing = FastOutSlowInEasing)
    } else {
        spring<Float>(
            dampingRatio = 0.72f,
            stiffness = 240f
        )
    }

    fun cardSelectPopSpring(reduceEffects: Boolean) = if (reduceEffects) {
        tween<Float>(durationMillis = 90, easing = FastOutSlowInEasing)
    } else {
        spring<Float>(
            dampingRatio = 0.60f,
            stiffness = 480f
        )
    }

    fun accentCrossfadeSpec(reduceEffects: Boolean) = tween<Color>(
        durationMillis = if (reduceEffects) 100 else 300,
        easing = FastOutSlowInEasing
    )

    fun tabSlideSpec(reduceEffects: Boolean) = if (reduceEffects) {
        tween<Float>(durationMillis = 90)
    } else {
        spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 520f)
    }
}

/**
 * Checks if Android 12+ cross-window blur is enabled and supported on the current device.
 * Budget GPUs/ROMs often disable it, so callers fall back
 * to crisp dark translucent fills.
 */
fun isCrossWindowBlurSupported(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
        runCatching { wm?.isCrossWindowBlurEnabled == true }.getOrDefault(false)
    } else {
        false
    }
}

/**
 * Lightweight GPU-friendly diagonal light-sheen sweep drawn over a button or card.
 * Pass [progress] in `0f..1f` (outside that range nothing is drawn -> zero overdraw).
 */
fun Modifier.neonSheenSweep(
    progress: Float,
    color: Color = Color.White,
    alpha: Float = 0.28f
): Modifier = this.drawWithContent {
    drawContent()
    if (progress <= 0f || progress >= 1f) return@drawWithContent
    val w = size.width
    val h = size.height
    val band = w * 0.34f
    val startX = -band + (w + band * 2f) * progress
    drawRect(
        brush = Brush.linearGradient(
            colors = listOf(Color.Transparent, color.copy(alpha = alpha), Color.Transparent),
            start = Offset(startX, 0f),
            end = Offset(startX + band, h * 0.85f)
        )
    )
}

/**
 * Lightweight press-scale feedback modifier for tiles, cards, and action pills.
 * Observes pointer events in Initial pass without consuming them so clickable() always fires.
 */
fun Modifier.tilePressScale(
    enabled: Boolean = true,
    pressedScale: Float = 0.94f,
    reduceEffects: Boolean = false
): Modifier = composed {
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled && !reduceEffects) pressedScale else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 600f),
        label = "tilePressScale"
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .pointerInput(enabled) {
            if (!enabled) return@pointerInput
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                pressed = true
                try {
                    waitForUpOrCancellation(pass = PointerEventPass.Initial)
                } finally {
                    pressed = false
                }
            }
        }
}

/**
 * Smooth number count-up component for real telemetry.
 * When [value] is null, displays "--" without faking numbers.
 */
@Composable
fun NumberCountUpText(
    value: Int?,
    suffix: String = "",
    style: TextStyle,
    color: Color,
    reduceEffects: Boolean = false,
    modifier: Modifier = Modifier
) {
    if (value == null) {
        Text(
            text = if (suffix.isNotEmpty()) "--$suffix" else "--",
            style = style,
            color = color,
            modifier = modifier
        )
        return
    }

    val anim = remember { Animatable(value.toFloat()) }
    LaunchedEffect(value, reduceEffects) {
        if (reduceEffects) {
            anim.snapTo(value.toFloat())
        } else {
            anim.animateTo(
                targetValue = value.toFloat(),
                animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing)
            )
        }
    }
    Text(
        text = "${anim.value.roundToInt()}$suffix",
        style = style,
        color = color,
        modifier = modifier
    )
}
