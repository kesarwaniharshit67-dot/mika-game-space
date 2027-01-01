package com.mika.gamespace.mika

import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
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
import com.mika.gamespace.overlay.OverlayLifecycleOwner
import com.mika.gamespace.stats.DeviceStatsMonitor
import com.mika.gamespace.ui.theme.MikaColors
import com.mika.gamespace.ui.theme.MikaTheme
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import com.mika.gamespace.ui.theme.LocalThemePalette

/**
 * Small draggable floating Mika bubble for use DURING games.
 * Keeps the 3D WebView completely UNLOADED to save RAM and GPU on low-end devices.
 * Shares the singleton MikaVoiceEngine so TTS is pre-warmed, supports Gemini/ElevenLabs
 * with phone TTS fallback, and displays real voice errors without staying silent.
 */
class MikaBubbleOverlay(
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
        val voiceEngine = MikaVoiceEngine.get(context)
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
            y = (140 * density).toInt()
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
                    MikaBubbleContent(
                        voiceEngine = voiceEngine,
                        onDrag = { dx, dy ->
                            val p = params ?: return@MikaBubbleContent
                            p.x = (p.x + dx.roundToInt()).coerceAtLeast(0)
                            p.y = (p.y + dy.roundToInt()).coerceAtLeast(0)
                            view?.let { runCatching { windowManager.updateViewLayout(it, p) } }
                        },
                        onDismiss = onDismissRequested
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
private fun MikaBubbleContent(
    voiceEngine: MikaVoiceEngine,
    onDrag: (Float, Float) -> Unit,
    onDismiss: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val repo = remember(context) { GameSpaceRepository.get(context) }
    val mem = remember(context) { MikaMemoryStore.get(context) }
    val statsMonitor = remember(context) { DeviceStatsMonitor.get(context) }
    val scope = rememberCoroutineScope()

    val mikaState by mem.state.collectAsState()
    val stats by statsMonitor.stats.collectAsState()
    val activeGame by repo.activeGamePackage.collectAsState()
    val heardPair by MikaListenActivity.lastTranscript.collectAsState()
    val voiceError by voiceEngine.lastError.collectAsState()
    val voiceStatus by voiceEngine.status.collectAsState()

    var expanded by remember { mutableStateOf(false) }

    val dispatchBubblePrompt: (String) -> Unit = { rawText ->
        scope.launch {
            val now = android.os.SystemClock.elapsedRealtime()
            val brain = com.mika.gamespace.ultron.MikaRuntime.getBrain(context)
            val reply = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                brain.handle(rawText, now)
            }
            if (reply.handled) {
                if (reply.say != null) {
                    mem.setLastReply(reply.say)
                    com.mika.gamespace.ultron.MikaRuntime.flushPendingIfOrchestratorIdle(context)
                }
                com.mika.gamespace.ultron.MikaRuntime.persistBrainState(context)
                return@launch
            }
            val activePkg = activeGame ?: repo.state.value.selectedGamePackage
            val modeTitle = repo.effectiveModeFor(activePkg).title
            val aiResult = MikaAiClient.ask(
                context = context,
                userMessage = rawText,
                mikaState = mem.state.value,
                stats = stats,
                activeModeTitle = modeTitle
            )
            if (aiResult.isError) {
                if (aiResult.httpCode > 0) {
                    brain.core.reportAiFailure(aiResult.httpCode, android.os.SystemClock.elapsedRealtime())
                }
            } else if (aiResult.text.isNotBlank()) {
                mem.setLastReply(aiResult.text)
                brain.core.offer(
                    com.mika.gamespace.ultron.UltronEngine.Event.CUSTOM,
                    android.os.SystemClock.elapsedRealtime(),
                    aiResult.text
                )
                com.mika.gamespace.ultron.MikaRuntime.flushPendingIfOrchestratorIdle(context)
            }
        }
    }

    LaunchedEffect(heardPair) {
        val text = heardPair?.first ?: return@LaunchedEffect
        MikaListenActivity.consumeTranscript()
        dispatchBubblePrompt(text)
    }

    val runQuick: (String) -> Unit = { cmd ->
        dispatchBubblePrompt(cmd)
    }

    if (!expanded) {
        Box(
            modifier = Modifier
                .size(50.dp)
                .shadow(10.dp, CircleShape, ambientColor = LocalThemePalette.current.secondary, spotColor = LocalThemePalette.current.primary)
                .clip(CircleShape)
                .background(LocalThemePalette.current.panelSurface.copy(alpha = 0.92f))
                .border(
                    1.5.dp,
                    if (voiceError != null) MikaColors.ModeProGamer else LocalThemePalette.current.secondary,
                    CircleShape
                )
                .pointerInput(Unit) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        onDrag(dragAmount.x, dragAmount.y)
                    }
                }
                .clickable { expanded = true },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = mikaState.mikaName,
                tint = if (voiceError != null) MikaColors.ModeProGamer else LocalThemePalette.current.secondary,
                modifier = Modifier.size(24.dp)
            )
        }
    } else {
        Column(
            modifier = Modifier
                .width(260.dp)
                .clip(LocalThemePalette.current.shape(18))
                .background(LocalThemePalette.current.panelSurface.copy(alpha = 0.94f))
                .border(1.dp, LocalThemePalette.current.secondary.copy(alpha = 0.65f), LocalThemePalette.current.shape(18))
                .pointerInput(Unit) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        onDrag(dragAmount.x, dragAmount.y)
                    }
                }
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${mikaState.mikaName} (3D off)",
                    style = MaterialTheme.typography.labelMedium.copy(color = LocalThemePalette.current.secondary, fontWeight = FontWeight.Bold)
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Stop,
                        contentDescription = "Stop speech",
                        tint = MikaColors.TextSecondary,
                        modifier = Modifier.size(16.dp).clickable { voiceEngine.stop() }
                    )
                    Icon(
                        imageVector = if (mikaState.voiceEnabled) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
                        contentDescription = "Mute voice",
                        tint = if (mikaState.voiceEnabled) LocalThemePalette.current.primary else MikaColors.TextMuted,
                        modifier = Modifier.size(16.dp).clickable {
                            val next = !mikaState.voiceEnabled
                            mem.setVoiceEnabled(next)
                            if (!next) voiceEngine.stop()
                        }
                    )
                    Text(
                        text = "Hide",
                        style = MaterialTheme.typography.labelSmall.copy(color = MikaColors.TextSecondary),
                        modifier = Modifier.clickable { expanded = false }.padding(horizontal = 2.dp)
                    )
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = "Close bubble",
                        tint = MikaColors.TextSecondary,
                        modifier = Modifier.size(16.dp).clickable(onClick = onDismiss)
                    )
                }
            }

            Text(
                text = mikaState.lastReply,
                style = MaterialTheme.typography.bodySmall.copy(color = MikaColors.TextPrimary, fontSize = 11.5.sp),
                maxLines = 3
            )

            if (voiceError != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0x44FF3B5C))
                        .border(1.dp, MikaColors.ModeProGamer.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
                        .clickable { voiceEngine.clearError() }
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = voiceError.orEmpty(),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, color = Color(0xFFFFB4C0)),
                        maxLines = 2,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = "Dismiss error",
                        tint = Color(0xFFFFB4C0),
                        modifier = Modifier.size(12.dp)
                    )
                }
            } else {
                Text(
                    text = if (mikaState.voiceEnabled) voiceStatus else "Voice muted",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp, color = MikaColors.TextMuted),
                    maxLines = 1
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                QuickChip("Start") { runQuick("game shuru") }
                QuickChip("Headshot") { runQuick("headshot") }
                QuickChip("Win") { runQuick("jeet gaya") }
                QuickChip("Loss") { runQuick("haar gaya") }
                QuickChip("Score") { runQuick("score") }
                QuickChip("Time?") { runQuick("kitni der hua") }
                QuickChip("Temp?") { runQuick("phone kitna garam hai?") }
                QuickChip("DND") { runQuick("dnd on karo") }
                QuickChip("Rec") { runQuick("recording start karo") }
                QuickChip("Clean") { runQuick("cleanup karo") }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(LocalThemePalette.current.shape(12))
                    .background(LocalThemePalette.current.secondary.copy(alpha = 0.22f))
                    .border(1.dp, LocalThemePalette.current.secondary, LocalThemePalette.current.shape(12))
                    .clickable { MikaListenActivity.launch(context) }
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(Icons.Rounded.Mic, contentDescription = "Speak", tint = LocalThemePalette.current.secondary, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Push to talk", style = MaterialTheme.typography.labelMedium.copy(color = MikaColors.TextPrimary, fontWeight = FontWeight.Bold))
            }
            Spacer(modifier = Modifier.height(0.dp))
        }
    }
}

@Composable
private fun QuickChip(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .wrapContentWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0x552A3038))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp, color = MikaColors.TextPrimary),
            maxLines = 1,
            softWrap = false
        )
    }
}
