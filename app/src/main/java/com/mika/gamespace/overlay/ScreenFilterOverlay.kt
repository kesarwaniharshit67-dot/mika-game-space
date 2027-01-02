package com.mika.gamespace.overlay

import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import com.mika.gamespace.data.ScreenFilterPreset
import kotlin.math.roundToInt

/**
 * Pure ARGB calculator for the non-root screen color tint & dimmer overlay.
 * Always capped so the user can never accidentally black out the screen.
 */
object ScreenFilterMath {
    const val MAX_FILTER_STRENGTH: Float = 0.40f
    const val MAX_DIM_LEVEL: Float = 0.40f

    fun clampStrength(value: Float): Float = value.coerceIn(0f, MAX_FILTER_STRENGTH)
    fun clampDim(value: Float): Float = value.coerceIn(0f, MAX_DIM_LEVEL)

    /**
     * Composites a translucent color tint over a pure black dimmer layer (Porter-Duff src-over).
     * Returns `0` when both effective layers are transparent.
     */
    fun computeArgb(preset: ScreenFilterPreset, strength: Float, dim: Float): Int {
        val s = if (preset == ScreenFilterPreset.OFF) 0f else clampStrength(strength)
        val d = clampDim(dim)
        if (s <= 0.001f && d <= 0.001f) return 0

        val outA = (s + d * (1f - s)).coerceIn(0f, 1f)
        if (outA <= 0.001f) return 0

        val base = preset.rgbHex
        val tintR = ((base shr 16) and 0xFF).toFloat()
        val tintG = ((base shr 8) and 0xFF).toFloat()
        val tintB = (base and 0xFF).toFloat()

        val r = ((tintR * s) / outA).roundToInt().coerceIn(0, 255)
        val g = ((tintG * s) / outA).roundToInt().coerceIn(0, 255)
        val b = ((tintB * s) / outA).roundToInt().coerceIn(0, 255)
        val a = (outA * 255f).roundToInt().coerceIn(0, 255)
        return (a shl 24) or (r shl 16) or (g shl 8) or b
    }
}

/**
 * Lightweight, zero-Compose, non-touchable full-screen overlay for color tint / eye-comfort / dimmer.
 * Uses zero polling, zero animations, and passes every touch event straight through to the game.
 * Only shown inside active game sessions; auto-removed when the game exits or the service stops.
 */
class ScreenFilterOverlay(
    private val context: Context,
    private val windowManager: WindowManager
) {
    private var filterView: View? = null

    fun apply(preset: ScreenFilterPreset, strength: Float, dim: Float) {
        val argb = ScreenFilterMath.computeArgb(preset, strength, dim)
        if (argb == 0) {
            hide()
            return
        }
        val existing = filterView
        if (existing != null) {
            existing.setBackgroundColor(argb)
            return
        }
        val view = View(context).apply {
            setBackgroundColor(argb)
            isClickable = false
            isFocusable = false
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        runCatching {
            windowManager.addView(view, params)
            filterView = view
        }
    }

    fun hide() {
        val view = filterView ?: return
        filterView = null
        runCatching { windowManager.removeViewImmediate(view) }
    }
}
