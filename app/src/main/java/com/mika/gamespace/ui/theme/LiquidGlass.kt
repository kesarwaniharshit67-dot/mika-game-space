package com.mika.gamespace.ui.theme

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Optical Liquid Glass design tokens inspired by modern translucent mobile UIs
 * (iOS 26 Liquid Glass, Android 16/17 expressive translucency, ColorOS 16/17, HyperOS 3).
 *
 * Performance & compatibility rules:
 *  - Pure Compose brushes + specular rim lighting: works smoothly at 90/120 Hz on Android 8+.
 *  - Zero continuous shaders or background blur loops on low-end GPUs.
 *  - Falls back to high-contrast frosted fills when [reduceEffects] is true (heat / Power saving).
 */
object LiquidGlassTokens {
    const val PANEL_ALPHA_NORMAL = 0.56f
    const val PANEL_ALPHA_REDUCED = 0.90f
    const val PILL_ALPHA_NORMAL = 0.42f
    const val PILL_ALPHA_REDUCED = 0.88f
    const val SPECULAR_TOP_LEFT_ALPHA = 0.42f
    const val SPECULAR_BOTTOM_RIGHT_ALPHA = 0.22f
    const val INNER_GLOW_ALPHA = 0.16f
    const val HAIRLINE_DP = 0.9f
}

/**
 * Subtle static ambient color orbs behind dark translucent glass so glass panels refract rich color
 * instead of reading as muddy gray (Apple WWDC25 & AndroidLiquidGlass backdrop principle).
 * Zero ongoing animation cost.
 */
fun Modifier.liquidAmbientMesh(
    primary: Color,
    secondary: Color,
    enabled: Boolean = true
): Modifier = this.drawBehind {
    if (!enabled) return@drawBehind
    val w = size.width
    val h = size.height
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(primary.copy(alpha = 0.15f), Color.Transparent),
            center = Offset(w * 0.16f, h * 0.20f),
            radius = maxOf(w, h) * 0.52f
        ),
        radius = maxOf(w, h) * 0.52f,
        center = Offset(w * 0.16f, h * 0.20f)
    )
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(secondary.copy(alpha = 0.14f), Color.Transparent),
            center = Offset(w * 0.84f, h * 0.78f),
            radius = maxOf(w, h) * 0.56f
        ),
        radius = maxOf(w, h) * 0.56f,
        center = Offset(w * 0.84f, h * 0.78f)
    )
}

/**
 * Translucent dark Liquid Glass card/panel surface with:
 *  - Vertical optical density gradient (slight white meniscus at top -> deeper base at bottom)
 *  - 45° directional specular rim highlight (bright top-left -> ambient accent bottom-right)
 *  - Subtle top inner lens reflection line
 */
fun Modifier.liquidGlassSurface(
    shape: Shape,
    baseColor: Color,
    accent: Color = Color.White,
    alpha: Float = LiquidGlassTokens.PANEL_ALPHA_NORMAL,
    borderWidth: Dp = LiquidGlassTokens.HAIRLINE_DP.dp,
    reduceEffects: Boolean = false
): Modifier {
    val effectiveAlpha = if (reduceEffects) LiquidGlassTokens.PANEL_ALPHA_REDUCED else alpha.coerceIn(0.28f, 0.94f)
    val rimTop = if (reduceEffects) Color.White.copy(alpha = 0.18f) else Color.White.copy(alpha = LiquidGlassTokens.SPECULAR_TOP_LEFT_ALPHA)
    val rimBottom = if (reduceEffects) accent.copy(alpha = 0.18f) else accent.copy(alpha = LiquidGlassTokens.SPECULAR_BOTTOM_RIGHT_ALPHA)

    val fillBrush = Brush.verticalGradient(
        colors = listOf(
            Color.White.copy(alpha = if (reduceEffects) 0.03f else 0.11f),
            baseColor.copy(alpha = effectiveAlpha),
            baseColor.copy(alpha = (effectiveAlpha + 0.14f).coerceAtMost(0.95f))
        )
    )
    val borderBrush = Brush.linearGradient(
        colors = listOf(
            rimTop,
            accent.copy(alpha = if (reduceEffects) 0.12f else 0.24f),
            Color.White.copy(alpha = 0.07f),
            rimBottom
        )
    )

    return this
        .clip(shape)
        .background(fillBrush)
        .border(borderWidth, borderBrush, shape)
        .drawWithContent {
            drawContent()
            if (!reduceEffects) {
                val inset = borderWidth.toPx() * 2.2f
                drawRoundRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.White.copy(alpha = LiquidGlassTokens.INNER_GLOW_ALPHA),
                            Color.Transparent
                        )
                    ),
                    topLeft = Offset(size.width * 0.08f, inset),
                    size = Size(size.width * 0.84f, 1.5.dp.toPx()),
                    cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx())
                )
            }
        }
}

/**
 * Compact raised Liquid Glass pill/capsule for HUD badges, buttons, and icon chips.
 */
fun Modifier.liquidGlassPill(
    shape: Shape,
    accent: Color = Color.White,
    tintFill: Color = Color(0xFF1A2230),
    highlighted: Boolean = false,
    reduceEffects: Boolean = false
): Modifier {
    val fillAlpha = when {
        reduceEffects -> LiquidGlassTokens.PILL_ALPHA_REDUCED
        highlighted -> 0.28f
        else -> LiquidGlassTokens.PILL_ALPHA_NORMAL
    }
    val base = if (highlighted) accent else tintFill
    val rimTop = if (highlighted) accent.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.44f)
    val rimBottom = if (highlighted) accent.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.14f)

    return this
        .clip(shape)
        .background(
            Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = if (reduceEffects) 0.04f else 0.16f),
                    base.copy(alpha = fillAlpha),
                    base.copy(alpha = (fillAlpha + 0.10f).coerceAtMost(0.92f))
                )
            )
        )
        .border(
            width = if (highlighted) 1.2.dp else 0.85.dp,
            brush = Brush.linearGradient(
                colors = listOf(rimTop, Color.White.copy(alpha = 0.12f), rimBottom)
            ),
            shape = shape
        )
}

/**
 * Luminous Liquid Glass primary action button (replaces flat harsh gradient pills).
 * Balances high text readability with specular top-left glass edge and soft sheen.
 */
fun Modifier.liquidGlassPrimaryCta(
    shape: Shape,
    primary: Color,
    secondary: Color,
    reduceEffects: Boolean = false
): Modifier {
    val fillBrush = Brush.linearGradient(
        colors = listOf(
            primary.copy(alpha = if (reduceEffects) 0.94f else 0.88f),
            primary.copy(alpha = if (reduceEffects) 0.90f else 0.78f),
            secondary.copy(alpha = if (reduceEffects) 0.88f else 0.76f)
        )
    )
    val rimBrush = Brush.linearGradient(
        colors = listOf(
            Color.White.copy(alpha = if (reduceEffects) 0.25f else 0.68f),
            Color.White.copy(alpha = 0.20f),
            secondary.copy(alpha = 0.55f)
        )
    )

    return this
        .clip(shape)
        .background(fillBrush)
        .border(1.1.dp, rimBrush, shape)
        .drawWithContent {
            drawContent()
            if (!reduceEffects) {
                // Upper curved glass meniscus sheen
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.28f),
                            Color.White.copy(alpha = 0.05f),
                            Color.Transparent
                        ),
                        startY = 0f,
                        endY = size.height * 0.52f
                    )
                )
            }
        }
}

/**
 * Subtle tactile glass press response (`0.96f` spring + brief translucent white flash).
 */
fun Modifier.liquidPressGlow(
    enabled: Boolean = true,
    pressedScale: Float = 0.96f,
    reduceEffects: Boolean = false
): Modifier = composed {
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled && !reduceEffects) pressedScale else 1f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = 520f),
        label = "liquidPressScale"
    )
    val flash by animateFloatAsState(
        targetValue = if (pressed && enabled && !reduceEffects) 0.14f else 0f,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 600f),
        label = "liquidPressFlash"
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .drawWithContent {
            drawContent()
            if (flash > 0.005f) {
                drawRect(Color.White.copy(alpha = flash))
            }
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
