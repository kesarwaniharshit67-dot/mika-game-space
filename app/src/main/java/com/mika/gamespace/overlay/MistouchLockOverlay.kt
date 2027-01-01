package com.mika.gamespace.overlay

import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.mika.gamespace.data.GameSpaceRepository
import com.mika.gamespace.data.GameTimersManager
import com.mika.gamespace.stats.DeviceStatsMonitor
import com.mika.gamespace.ui.theme.MikaColors
import com.mika.gamespace.ui.theme.MikaTheme
import com.mika.gamespace.ui.theme.batteryStatusColor
import com.mika.gamespace.ui.theme.brandAccent
import com.mika.gamespace.ui.theme.tempStatusColor
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.mika.gamespace.ui.theme.LocalThemePalette

/**
 * Full-screen touch-blocking overlay for Mistouch Lock + Dimmed Touch-Protection Clock
 * (inspired by Samsung Touch Protection & RedMagic Screen Hang-up).
 * Saves display light while keeping game audio running; unlocks on a 2-second hold.
 * Note: Android does not let normal apps block hardware buttons or system status shade.
 */
class MistouchLockOverlay(
    private val context: Context,
    private val windowManager: WindowManager,
    private val onUnlock: () -> Unit
) {
    private var lockView: ComposeView? = null
    private var owner: OverlayLifecycleOwner? = null

    fun show() {
        if (lockView != null) return
        val lifecycleOwner = OverlayLifecycleOwner().apply { performCreate(null) }
        val view = ComposeView(context).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setViewTreeLifecycleOwner(lifecycleOwner)
            setViewTreeSavedStateRegistryOwner(lifecycleOwner)
            setViewTreeViewModelStoreOwner(lifecycleOwner)
            setContent {
                val repoPrefs by com.mika.gamespace.data.GameSpaceRepository.get(context).state.collectAsState()
                MikaTheme(themeOption = repoPrefs.themeOption) {
                    MistouchLockContent(onUnlock = onUnlock)
                }
            }
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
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
            lifecycleOwner.performResume()
            owner = lifecycleOwner
            lockView = view
        }.onFailure {
            lifecycleOwner.performDestroy()
        }
    }

    fun hide() {
        val view = lockView ?: return
        lockView = null
        runCatching { windowManager.removeView(view) }
        owner?.performDestroy()
        owner = null
    }
}

@Composable
private fun MistouchLockContent(onUnlock: () -> Unit) {
    val ctx = LocalContext.current
    val repo = remember(ctx) { GameSpaceRepository.get(ctx) }
    val statsMonitor = remember(ctx) { DeviceStatsMonitor.get(ctx) }
    val prefs by repo.state.collectAsState()
    val stats by statsMonitor.stats.collectAsState()
    val timers by GameTimersManager.timers.collectAsState()

    var holding by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var clockStr by remember { mutableStateOf(SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())) }
    var dateStr by remember { mutableStateOf(SimpleDateFormat("EEE, d MMM", Locale.getDefault()).format(Date())) }
    var shiftStep by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        while (true) {
            val now = Date()
            clockStr = SimpleDateFormat("HH:mm", Locale.getDefault()).format(now)
            dateStr = SimpleDateFormat("EEE, d MMM", Locale.getDefault()).format(now)
            delay(30_000L)
            shiftStep = (shiftStep + 1) % 4
        }
    }

    LaunchedEffect(holding) {
        if (!holding) {
            progress = 0f
            return@LaunchedEffect
        }
        val stepMs = 40L
        val totalMs = 1800L
        var elapsed = 0L
        while (holding && elapsed < totalMs) {
            delay(stepMs)
            elapsed += stepMs
            progress = (elapsed.toFloat() / totalMs).coerceIn(0f, 1f)
        }
        if (holding && progress >= 1f) {
            onUnlock()
        }
    }

    val dimmed = prefs.dimmedClockMode
    val accent = prefs.themeOption.brandAccent()
    val shiftX = when (shiftStep) { 1 -> 6; 2 -> -6; 3 -> 4; else -> 0 }
    val shiftY = when (shiftStep) { 1 -> -8; 2 -> 6; 3 -> 4; else -> 0 }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(if (dimmed) Color(0xEC020305) else Color(0x6606080B))
            // Consume all taps outside the unlock pill
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    waitForUpOrCancellation()
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .offset { IntOffset(shiftX, shiftY) }
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            if (dimmed) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = clockStr,
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontSize = 62.sp,
                            fontWeight = FontWeight.Light,
                            letterSpacing = 2.sp,
                            color = Color.White.copy(alpha = 0.88f)
                        )
                    )
                    Text(
                        text = dateStr,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = MikaColors.TextSecondary.copy(alpha = 0.8f)
                        )
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(
                                imageVector = if (stats.isCharging) Icons.Rounded.BatteryChargingFull else Icons.Rounded.BatteryStd,
                                contentDescription = null,
                                tint = batteryStatusColor(stats.batteryPercent),
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = stats.batteryPercent?.let { "$it%" } ?: "--%",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = batteryStatusColor(stats.batteryPercent),
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.Thermostat,
                                contentDescription = null,
                                tint = tempStatusColor(stats.temperatureCelsius, prefs.warnTempC),
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = stats.temperatureCelsius?.let { String.format(Locale.US, "%.1f°C", it) } ?: "--°C",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = tempStatusColor(stats.temperatureCelsius, prefs.warnTempC),
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }
                    }
                    if (timers.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "${timers.size} active timer: ${timers.first().label} ${GameTimersManager.formatDuration(timers.first().remainingSec)}",
                            style = MaterialTheme.typography.labelSmall.copy(color = accent)
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .clip(LocalThemePalette.current.shape(24))
                    .background(LocalThemePalette.current.panelSurface.copy(alpha = 0.88f))
                    .border(1.dp, if (holding) accent else LocalThemePalette.current.cardBorder, LocalThemePalette.current.shape(24))
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            holding = true
                            try {
                                waitForUpOrCancellation()
                            } finally {
                                holding = false
                            }
                        }
                    }
                    .padding(horizontal = 28.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Box(modifier = Modifier.size(60.dp), contentAlignment = Alignment.Center) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawArc(
                            color = Color(0x33FFFFFF),
                            startAngle = 0f,
                            sweepAngle = 360f,
                            useCenter = false,
                            style = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round)
                        )
                        if (progress > 0f) {
                            drawArc(
                                color = accent,
                                startAngle = -90f,
                                sweepAngle = 360f * progress,
                                useCenter = false,
                                style = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round)
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = "Locked",
                        tint = if (holding) accent else MikaColors.TextPrimary,
                        modifier = Modifier.size(26.dp)
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = if (dimmed) "Touch Protection ON" else "Mistouch lock ON",
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold)
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = "Hold for 2 sec to unlock • Game audio active",
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
