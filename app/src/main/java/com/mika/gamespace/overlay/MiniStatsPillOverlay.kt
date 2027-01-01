package com.mika.gamespace.overlay

import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.mika.gamespace.data.GameSpaceRepository
import com.mika.gamespace.stats.DeviceStatsMonitor
import com.mika.gamespace.ui.theme.MikaColors
import com.mika.gamespace.ui.theme.MikaTheme
import com.mika.gamespace.ui.theme.batteryStatusColor
import com.mika.gamespace.ui.theme.brandAccent
import com.mika.gamespace.ui.theme.pingStatusColor
import com.mika.gamespace.ui.theme.ramStatusColor
import com.mika.gamespace.ui.theme.tempStatusColor
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Movable mini telemetry pill inspired by ROG Game Toolbar & Samsung Stats Pill.
 * Shows ONLY REAL readings: Temp °C, Bat %, Free RAM MB, general Ping ms, Screen Hz.
 * Never fakes other games' FPS or CPU/GPU %.
 */
class MiniStatsPillOverlay(
    private val context: Context,
    private val windowManager: WindowManager,
    private val onDismissRequested: () -> Unit
) {
    private var view: ComposeView? = null
    private var owner: OverlayLifecycleOwner? = null
    private var params: WindowManager.LayoutParams? = null

    fun show() {
        if (view != null) return
        val lifecycleOwner = OverlayLifecycleOwner().apply { performCreate(null) }
        val density = context.resources.displayMetrics.density
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (16 * density).toInt()
            y = (42 * density).toInt()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        params = lp

        val composeView = ComposeView(context).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setViewTreeLifecycleOwner(lifecycleOwner)
            setViewTreeSavedStateRegistryOwner(lifecycleOwner)
            setViewTreeViewModelStoreOwner(lifecycleOwner)
            setContent {
                val repoPrefs by com.mika.gamespace.data.GameSpaceRepository.get(context).state.collectAsState()
                MikaTheme(themeOption = repoPrefs.themeOption) {
                    MiniStatsPillContent(
                        onDrag = { dx, dy ->
                            val p = params ?: return@MiniStatsPillContent
                            p.x = (p.x + dx.roundToInt()).coerceAtLeast(0)
                            p.y = (p.y + dy.roundToInt()).coerceAtLeast(0)
                            view?.let { runCatching { windowManager.updateViewLayout(it, p) } }
                        },
                        onClose = onDismissRequested
                    )
                }
            }
        }

        runCatching {
            windowManager.addView(composeView, lp)
            lifecycleOwner.performResume()
            owner = lifecycleOwner
            view = composeView
        }.onFailure {
            lifecycleOwner.performDestroy()
        }
    }

    fun hide() {
        val v = view ?: return
        view = null
        runCatching { windowManager.removeView(v) }
        owner?.performDestroy()
        owner = null
    }
}

@Composable
private fun MiniStatsPillContent(
    onDrag: (Float, Float) -> Unit,
    onClose: () -> Unit
) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val repo = remember(ctx) { GameSpaceRepository.get(ctx) }
    val statsMonitor = remember(ctx) { DeviceStatsMonitor.get(ctx) }
    val prefs by repo.state.collectAsState()
    val stats by statsMonitor.stats.collectAsState()
    var expanded by remember { mutableStateOf(false) }

    val tp = com.mika.gamespace.ui.theme.LocalThemePalette.current
    val borderAccent = tp.primary.copy(alpha = 0.65f)
    val pillShape = tp.shape(16)
    val tempText = stats.temperatureCelsius?.let { String.format(Locale.US, "%.0f°C", it) } ?: "--°C"
    val batText = stats.batteryPercent?.let { "$it%" } ?: "--%"
    val pingText = stats.pingMs?.let { "${it}ms" } ?: "--ms"
    val ramText = stats.freeRamMb?.let { "${it}MB" } ?: "--MB"
    val hzText = stats.screenHz?.let { "${it}Hz" } ?: "--Hz"

    Row(
        modifier = Modifier
            .clip(pillShape)
            .background(tp.panelSurface.copy(alpha = 0.88f))
            .border(1.dp, borderAccent, pillShape)
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    onDrag(dragAmount.x, dragAmount.y)
                }
            }
            .clickable { expanded = !expanded }
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        PillStat(tempText, tempStatusColor(stats.temperatureCelsius, prefs.warnTempC))
        PillStat(batText, batteryStatusColor(stats.batteryPercent))
        PillStat(pingText, pingStatusColor(stats.pingMs))
        if (expanded) {
            PillStat(ramText, ramStatusColor(stats.freeRamMb, stats.totalRamMb, stats.isLowMemory))
            PillStat(hzText, if ((stats.screenHz ?: 0) >= 90) MikaColors.StatusGoodGreen else MikaColors.TextPrimary)
        }
        Icon(
            imageVector = Icons.Rounded.Close,
            contentDescription = "Hide stats pill",
            tint = MikaColors.TextMuted,
            modifier = Modifier
                .size(13.dp)
                .clickable(onClick = onClose)
        )
    }
}

@Composable
private fun PillStat(text: String, color: Color) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall.copy(
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            color = color
        )
    )
}
