package com.mika.gamespace.ui.mika

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color as AndroidColor
import android.view.View
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.annotation.Keep
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BubbleChart
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.mika.gamespace.data.DeviceStats
import com.mika.gamespace.mika.MikaAiClient
import com.mika.gamespace.mika.MikaAiProvider
import com.mika.gamespace.mika.MikaKeystore
import com.mika.gamespace.mika.MikaListenActivity
import com.mika.gamespace.mika.MikaMemoryStore
import com.mika.gamespace.mika.MikaOutfit
import com.mika.gamespace.mika.MikaVoiceEngine
import com.mika.gamespace.mika.MikaVoiceProvider
import com.mika.gamespace.mika.MikaVoiceStyle
import com.mika.gamespace.stats.DeviceStatsMonitor
import com.mika.gamespace.ui.state.GamingMode
import com.mika.gamespace.ui.theme.MikaColors
import com.mika.gamespace.ui.theme.liquidAmbientMesh
import com.mika.gamespace.ui.theme.liquidGlassPill
import com.mika.gamespace.ui.theme.liquidGlassSurface
import com.mika.gamespace.ui.theme.liquidPressGlow
import kotlinx.coroutines.launch
import java.util.Locale
import org.json.JSONObject
import java.io.ByteArrayInputStream
import com.mika.gamespace.ui.theme.LocalThemePalette

private const val MIKA_VIRTUAL_HOST = "mika.local"
private const val MIKA_STUDIO_BASE_URL = "https://$MIKA_VIRTUAL_HOST/assets/mika/mika_3d_overlay.html"
private const val MIKA_HOT_TEMP_C = 42f

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MikaScreen(
    stats: DeviceStats,
    activeMode: GamingMode,
    activeGamePkg: String?,
    hasMicPermission: Boolean,
    onRequestMicPermission: () -> Unit,
    onToggleBubble: (Boolean) -> Unit,
    onOpenFocusTab: () -> Unit,
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val mem = remember(context) { MikaMemoryStore.get(context) }
    val mikaState by mem.state.collectAsState()
    val heardPair by MikaListenActivity.lastTranscript.collectAsState()
    val speechErr by MikaListenActivity.lastError.collectAsState()
    val scope = rememberCoroutineScope()

    val voiceEngine = remember(context) { MikaVoiceEngine.get(context) }
    val voiceError by voiceEngine.lastError.collectAsState()
    val voiceStatus by voiceEngine.status.collectAsState()
    val isSpeaking by com.mika.gamespace.ultron.MikaRuntime.isSpeaking.collectAsState()
    val floatMeasuredFps by com.mika.gamespace.ultron.MikaRuntime.measuredFloat3dFps.collectAsState()

    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var webViewError by remember { mutableStateOf<String?>(null) }
    var studioMeasuredFps by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    var overrideLoad3d by remember { mutableStateOf(false) }
    var inputText by remember { mutableStateOf("") }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showBrainDialog by remember { mutableStateOf(false) }
    var showVoiceDialog by remember { mutableStateOf(false) }
    var showMemorySheet by remember { mutableStateOf(false) }
    var thinking by remember { mutableStateOf(false) }
    var showDndFocusHint by remember { mutableStateOf(false) }
    var showCommentaryConsent by remember { mutableStateOf(false) }
    var showBannerWordsDialog by remember { mutableStateOf(false) }
    var showHelpDialog by remember { mutableStateOf(false) }
    var showFpsInfoDialog by remember { mutableStateOf(false) }
    val pendingConfirm by com.mika.gamespace.mika.MikaCommandRegistry.pendingConfirmation.collectAsState()

    val isLowEndDevice = remember(context) {
        com.mika.gamespace.data.DeviceCapabilities.get(context).isLowEndDevice
    }
    val isHot = (stats.temperatureCelsius ?: 0f) >= MIKA_HOT_TEMP_C
    val allow3d = (activeMode != GamingMode.POWER_SAVING && !isHot && !isLowEndDevice) || overrideLoad3d

    LaunchedEffect(mikaState.provider, mikaState.baseUrl, mikaState.voiceProvider) {
        MikaAiClient.prewarm(mikaState.provider, mikaState.baseUrl)
        voiceEngine.prewarm(mikaState.voiceProvider)
    }

    LaunchedEffect(isSpeaking, webViewRef) {
        webViewRef?.post {
            webViewRef?.evaluateJavascript(
                "window.__mikaSetSpeaking && window.__mikaSetSpeaking($isSpeaking);",
                null
            )
        }
    }

    LaunchedEffect(mikaState.studioFps, webViewRef) {
        val target = mikaState.studioFps
        com.mika.gamespace.ultron.MikaRuntime.orchestrator?.userStudioFps = target
        (context as? android.app.Activity)?.let { act ->
            com.mika.gamespace.profile.SystemControlHelper.applyWindowRefreshRateHz(act, target)
        }
        webViewRef?.post {
            webViewRef?.evaluateJavascript(
                "window.__mikaSetFps && window.__mikaSetFps($target);",
                null
            )
        }
    }

    LaunchedEffect(mikaState.outfitIndex, webViewRef) {
        val idx = mikaState.outfitIndex
        webViewRef?.post {
            webViewRef?.evaluateJavascript(
                "window.__mikaSetOutfit && window.__mikaSetOutfit($idx);",
                null
            )
        }
    }

    val sendAvatarAction: (String?, String?) -> Unit = { action, mood ->
        val safeAction = action?.let { JSONObject.quote(it) } ?: "null"
        val safeMood = mood?.let { JSONObject.quote(it) } ?: "null"
        webViewRef?.post {
            webViewRef?.evaluateJavascript(
                "window.__mikaAction && window.__mikaAction($safeAction, $safeMood);",
                null
            )
        }
    }

    val sendAvatarReact: (String) -> Unit = { kind ->
        val safe = JSONObject.quote(kind)
        webViewRef?.post {
            webViewRef?.evaluateJavascript(
                "window.__mikaReact && window.__mikaReact($safe);",
                null
            )
        }
    }

    val voiceManager = remember(context) { com.mika.gamespace.ultron.MikaRuntime.getVoiceManager(context) }
    val brain = remember(context) { com.mika.gamespace.ultron.MikaRuntime.getBrain(context) }
    var diagSummary by remember { mutableStateOf(voiceManager.buildDiagnosticSummary()) }

    val displayOnly: (String) -> Unit = { reply ->
        mem.setLastReply(reply)
    }

    val speakAndDisplay: (String) -> Unit = { reply ->
        displayOnly(reply)
        brain.core.offer(
            com.mika.gamespace.ultron.UltronEngine.Event.CUSTOM,
            android.os.SystemClock.elapsedRealtime(),
            reply
        )
        com.mika.gamespace.ultron.MikaRuntime.flushPendingIfOrchestratorIdle(context)
    }

    val handleUserPrompt: (String) -> Unit = { raw ->
        if (raw.isNotBlank()) {
            thinking = true
            scope.launch {
                val now = android.os.SystemClock.elapsedRealtime()
                val reply = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                    brain.handle(raw, now)
                }
                when (reply.action) {
                    com.mika.gamespace.ultron.ApexUltron.Action.ANSWER_CALL -> {
                        com.mika.gamespace.focus.MikaCallPromptOverlay.acceptRingingCallSafely(context)
                        com.mika.gamespace.focus.MikaCallPromptOverlay.dismissCallPrompt()
                    }
                    com.mika.gamespace.ultron.ApexUltron.Action.REJECT_CALL -> {
                        com.mika.gamespace.focus.MikaCallPromptOverlay.endCallSafely(context)
                        com.mika.gamespace.focus.MikaCallPromptOverlay.dismissCallPrompt()
                    }
                    else -> Unit
                }
                val low = raw.lowercase(Locale.ROOT)
                if (reply.handled) {
                    thinking = false
                    when {
                        "headshot" in low -> sendAvatarReact("headshot")
                        "jeet" in low || "booyah" in low || "win" in low -> sendAvatarReact("victory")
                        "haar" in low || "loss" in low -> sendAvatarReact("sad")
                    }
                    reply.say?.let { displayOnly(it) }
                    com.mika.gamespace.ultron.MikaRuntime.flushPendingIfOrchestratorIdle(context)
                    com.mika.gamespace.ultron.MikaRuntime.persistBrainState(context)
                } else {
                    val activeModeTitle = com.mika.gamespace.data.GameSpaceRepository.get(context)
                        .effectiveModeFor(activeGamePkg).title
                    val aiResult = com.mika.gamespace.mika.MikaAiClient.ask(
                        context = context,
                        userMessage = raw,
                        mikaState = mem.state.value,
                        stats = stats,
                        activeModeTitle = activeModeTitle
                    )
                    thinking = false
                    if (aiResult.avatarAction != null) {
                        sendAvatarAction(aiResult.avatarAction, null)
                    }
                    val finalReply = if (aiResult.commandId != null && !aiResult.isError) {
                        val cmdOut = com.mika.gamespace.mika.MikaCommandRegistry.executeByIdFromAi(
                            ctx = context,
                            id = aiResult.commandId,
                            rawText = raw,
                            stats = stats,
                            activeGamePkg = activeGamePkg
                        )
                        if (cmdOut?.avatarCommand != null) {
                            sendAvatarAction(cmdOut.avatarCommand, cmdOut.mood)
                        }
                        if (cmdOut != null && (cmdOut.awaitingConfirmation || cmdOut.needsPermissionHint != null)) {
                            cmdOut.reply
                        } else if (cmdOut != null) {
                            "${aiResult.text} (${cmdOut.reply})".take(180)
                        } else {
                            aiResult.text
                        }
                    } else {
                        aiResult.text
                    }
                    displayOnly(finalReply)
                    brain.core.offer(
                        com.mika.gamespace.ultron.UltronEngine.Event.CUSTOM,
                        android.os.SystemClock.elapsedRealtime(),
                        finalReply
                    )
                    com.mika.gamespace.ultron.MikaRuntime.flushPendingIfOrchestratorIdle(context)
                    com.mika.gamespace.ultron.MikaRuntime.persistBrainState(context)
                }
            }
        }
    }

    LaunchedEffect(heardPair) {
        val text = heardPair?.first ?: return@LaunchedEffect
        MikaListenActivity.consumeTranscript()
        handleUserPrompt(text)
    }

    LaunchedEffect(speechErr) {
        val err = speechErr ?: return@LaunchedEffect
        MikaListenActivity.consumeError()
        onShowMessage(err)
    }

    DisposableEffect(lifecycleOwner) {
        // Ensure floating 3D WebView pauses immediately whenever Studio opens (never two 3D WebViews at once)
        com.mika.gamespace.ultron.MikaRuntime.orchestrator?.inMikaStudio = true
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    com.mika.gamespace.ultron.MikaRuntime.orchestrator?.inMikaStudio = false
                    webViewRef?.evaluateJavascript("window.__mikaSetPaused && window.__mikaSetPaused(true);", null)
                    webViewRef?.onPause()
                }
                Lifecycle.Event.ON_START -> {
                    com.mika.gamespace.ultron.MikaRuntime.orchestrator?.inMikaStudio = true
                    webViewRef?.onResume()
                    webViewRef?.evaluateJavascript("window.__mikaSetPaused && window.__mikaSetPaused(false);", null)
                }
                Lifecycle.Event.ON_PAUSE -> {
                    webViewRef?.evaluateJavascript("window.__mikaSetPaused && window.__mikaSetPaused(true);", null)
                }
                Lifecycle.Event.ON_RESUME -> {
                    webViewRef?.evaluateJavascript("window.__mikaSetPaused && window.__mikaSetPaused(false);", null)
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            com.mika.gamespace.ultron.MikaRuntime.orchestrator?.inMikaStudio = false
            (context as? android.app.Activity)?.let { act ->
                val savedChoice = com.mika.gamespace.data.GameSpaceRepository.get(context).state.value.refreshRateChoice
                com.mika.gamespace.profile.SystemControlHelper.applyWindowRefreshRate(act, savedChoice)
            }
            val wv = webViewRef
            webViewRef = null
            if (wv != null) {
                runCatching { wv.evaluateJavascript("window.__mikaDispose && window.__mikaDispose();", null) }
                runCatching { wv.stopLoading() }
                runCatching { wv.loadUrl("about:blank") }
                runCatching { wv.onPause() }
                runCatching { wv.removeJavascriptInterface("Android") }
                runCatching { wv.removeJavascriptInterface("Mika3dHost") }
                runCatching { wv.clearHistory() }
                runCatching { wv.removeAllViews() }
                runCatching { wv.destroy() }
            }
        }
    }

    val tp = com.mika.gamespace.ui.theme.LocalThemePalette.current
    val isLandscape = androidx.compose.ui.platform.LocalConfiguration.current.orientation ==
        android.content.res.Configuration.ORIENTATION_LANDSCAPE
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(tp.bgTop, tp.bgMid, tp.bgBottom)
                )
            )
            .liquidAmbientMesh(primary = tp.primary, secondary = tp.secondary, enabled = activeMode != GamingMode.POWER_SAVING && !isHot)
            .safeDrawingPadding()
    ) {
        // Top header bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = if (isLandscape) 4.dp else 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Box(
                    modifier = Modifier
                        .size(if (isLandscape) 36.dp else 40.dp)
                        .liquidPressGlow()
                        .liquidGlassPill(shape = CircleShape, accent = tp.secondary, tintFill = tp.cardSolid)
                        .clickable(onClick = onBack),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = MikaColors.TextPrimary)
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.clickable { showRenameDialog = true }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = mikaState.mikaName,
                            style = MaterialTheme.typography.titleMedium.copy(fontSize = if (isLandscape) 16.sp else 18.sp, fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(Icons.Rounded.Edit, contentDescription = "Rename", tint = LocalThemePalette.current.secondary, modifier = Modifier.size(14.dp))
                    }
                    Text(
                        text = "${mikaState.provider.label} • ${mikaState.voiceProvider.label.substringBefore(' ')} voice",
                        style = MaterialTheme.typography.labelSmall.copy(color = LocalThemePalette.current.secondary),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                IconButton(onClick = { showMemorySheet = true }) {
                    Icon(Icons.Rounded.Memory, contentDescription = "Memory", tint = MikaColors.TextPrimary)
                }
                IconButton(onClick = { showBrainDialog = true }) {
                    Icon(Icons.Rounded.Psychology, contentDescription = "AI Brain", tint = LocalThemePalette.current.secondary)
                }
                IconButton(onClick = { showVoiceDialog = true }) {
                    Icon(
                        Icons.Rounded.RecordVoiceOver,
                        contentDescription = "Voice settings",
                        tint = if (voiceError != null) MikaColors.ModeProGamer else LocalThemePalette.current.secondary
                    )
                }
                IconButton(onClick = {
                    val next = !mikaState.voiceEnabled
                    mem.setVoiceEnabled(next)
                    if (!next) voiceEngine.stop()
                }) {
                    Icon(
                        if (mikaState.voiceEnabled) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
                        contentDescription = "Voice",
                        tint = if (mikaState.voiceEnabled) LocalThemePalette.current.primary else MikaColors.TextMuted
                    )
                }
            }
        }

        val stageContent: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit = {
            when {
                webViewError != null -> {
                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(24.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .background(LocalThemePalette.current.cardSurface)
                            .border(1.dp, LocalThemePalette.current.cardBorder, RoundedCornerShape(22.dp))
                            .padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = LocalThemePalette.current.secondary, modifier = Modifier.size(36.dp))
                        Text("3D WebView unavailable", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            webViewError ?: "Android System WebView disabled hai. Voice aur text commands phir bhi chalenge.",
                            style = MaterialTheme.typography.bodySmall,
                            textAlign = TextAlign.Center
                        )
                    }
                }
                allow3d -> {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            createMikaWebView(
                                context = ctx,
                                initialFps = mikaState.studioFps,
                                initialOutfit = mikaState.outfitIndex,
                                onMeasuredFps = { fps -> studioMeasuredFps = fps },
                                onCreated = { webViewRef = it },
                                onError = { msg ->
                                    webViewError = msg
                                    com.mika.gamespace.data.MikaAutoOptimizer.recordRuntimeFallback(
                                        "webview_3d",
                                        msg.ifBlank { "3D WebView unavailable — voice/text mode active." }
                                    )
                                }
                            )
                        }
                    )
                }
                else -> {
                    val reasonTitle = when {
                        activeMode == GamingMode.POWER_SAVING -> "Mika 3D off (Power saving)"
                        isHot -> "Mika 3D paused (Phone warm)"
                        else -> "Mika 3D paused (Low-RAM mode)"
                    }
                    val reasonBody = when {
                        activeMode == GamingMode.POWER_SAVING ->
                            "Battery aur heat bachane ke liye Power saving mode mein 3D model band rehta hai. Voice & commands neeche se phir bhi chalenge."
                        isHot ->
                            "Phone 42°C ya usse garam hai, isliye GPU load bachane ko 3D pause kiya hai. Voice & commands neeche se phir bhi chalenge."
                        else ->
                            "Smooth gaming ke liye low-RAM device par 3D default OFF rakha hai. Chaaho to neeche se manually Load kar sakte ho."
                    }
                    val cardAccent = if (isHot) MikaColors.ModeProGamer else MikaColors.ModePowerSaving
                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(24.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .background(LocalThemePalette.current.cardSurface)
                            .border(1.dp, cardAccent.copy(alpha = 0.55f), RoundedCornerShape(22.dp))
                            .padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = cardAccent, modifier = Modifier.size(36.dp))
                        Text(reasonTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            reasonBody,
                            style = MaterialTheme.typography.bodySmall,
                            textAlign = TextAlign.Center
                        )
                        TextButton(onClick = { overrideLoad3d = true }) {
                            Text("Load 3D anyway", color = LocalThemePalette.current.secondary, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // Studio FPS selector (dynamic 30/60/90/120/144 based on real display Hz) + clear Target vs Live FPS pill
            if (allow3d && webViewError == null) {
                val devInfo = remember(context) { com.mika.gamespace.data.DeviceCapabilities.get(context) }
                val fpsChoices = remember(devInfo.maxDisplayHz) {
                    com.mika.gamespace.data.DeviceCapabilities.studioFpsOptions(devInfo.maxDisplayHz)
                }
                val isCappedOrLimited = studioMeasuredFps > 0 && studioMeasuredFps < (mikaState.studioFps * 0.78f)
                Column(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 10.dp, end = 12.dp),
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xDC0D1219))
                            .border(1.dp, LocalThemePalette.current.secondary.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 5.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        fpsChoices.forEach { target ->
                            val sel = mikaState.studioFps == target
                            Text(
                                text = "$target",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.sp,
                                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                                    color = if (sel) Color(0xFF061509) else MikaColors.TextSecondary
                                ),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (sel) LocalThemePalette.current.secondary else Color.Transparent)
                                    .clickable { mem.setStudioFps(target) }
                                    .padding(horizontal = 5.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xD80D1219))
                            .border(
                                1.dp,
                                (if (isCappedOrLimited) MikaColors.ArcHeatLow else LocalThemePalette.current.primary).copy(alpha = 0.5f),
                                RoundedCornerShape(8.dp)
                            )
                            .clickable { showFpsInfoDialog = true }
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Target ${mikaState.studioFps} • Live ${if (studioMeasuredFps > 0) "$studioMeasuredFps" else "--"} FPS",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 9.5.sp,
                                color = if (isCappedOrLimited) MikaColors.ArcHeatLow else LocalThemePalette.current.primary,
                                fontWeight = FontWeight.Bold
                            ),
                            maxLines = 1,
                            softWrap = false
                        )
                        Text(
                            text = "ⓘ",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, color = MikaColors.TextMuted)
                        )
                    }
                    if (isCappedOrLimited) {
                        Text(
                            text = "OS 60Hz cap / GPU limit • tap ⓘ",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp, color = MikaColors.TextMuted),
                            modifier = Modifier.clickable { showFpsInfoDialog = true }
                        )
                    }
                    if (floatMeasuredFps > 0) {
                        Text(
                            text = "Overlay: $floatMeasuredFps FPS",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, color = MikaColors.TextMuted)
                        )
                    }
                }
            }

            // Compact reply speech pill (kept concise at top-start/center so Mika's 3D face stays clear)
            if (mikaState.lastReply.isNotBlank() || thinking || showDndFocusHint) {
                Column(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(
                            top = 10.dp,
                            start = 12.dp,
                            end = if (allow3d && webViewError == null) 168.dp else 12.dp
                        )
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xCC0D1219))
                        .border(1.dp, LocalThemePalette.current.secondary.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    horizontalAlignment = Alignment.Start
                ) {
                    Text(
                        text = if (thinking) "Soch rahi hoon..." else mikaState.lastReply,
                        style = MaterialTheme.typography.bodySmall.copy(color = MikaColors.TextPrimary, fontSize = 11.5.sp),
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (showDndFocusHint) {
                        TextButton(onClick = {
                            showDndFocusHint = false
                            onOpenFocusTab()
                        }) {
                            Text("Open Focus tab (DND)", color = LocalThemePalette.current.primary, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // Real voice error / fallback banner (never stay silent!)
            if (voiceError != null) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xEC2B1218))
                        .border(1.dp, MikaColors.ModeProGamer.copy(alpha = 0.75f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = voiceError.orEmpty(),
                        style = MaterialTheme.typography.labelSmall.copy(color = Color(0xFFFFC5CE)),
                        modifier = Modifier.weight(1f),
                        maxLines = 3
                    )
                    Text(
                        text = "Voice",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = LocalThemePalette.current.secondary,
                            fontWeight = FontWeight.Bold
                        ),
                        modifier = Modifier
                            .clickable { showVoiceDialog = true }
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                    )
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = "Dismiss voice error",
                        tint = Color(0xFFFFC5CE),
                        modifier = Modifier
                            .size(16.dp)
                            .clickable { voiceEngine.clearError() }
                    )
                }
            }
        }

        val controlsContent: @Composable (Modifier) -> Unit = { trayMod ->
        Column(
            modifier = trayMod
                .liquidGlassSurface(
                    shape = if (isLandscape) RoundedCornerShape(topStart = 22.dp, bottomStart = 22.dp)
                    else RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                    baseColor = tp.cardSolid,
                    accent = tp.secondary,
                    alpha = 0.62f,
                    reduceEffects = activeMode == GamingMode.POWER_SAVING || isHot
                )
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            pendingConfirm?.let { pending ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0x33F59E0B))
                        .border(1.dp, MikaColors.StatusWarnAmber.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = pending.confirmQuestion,
                        style = MaterialTheme.typography.labelSmall.copy(color = Color(0xFFFFE4B5)),
                        maxLines = 2,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "Cancel",
                        style = MaterialTheme.typography.labelSmall.copy(color = MikaColors.TextSecondary, fontWeight = FontWeight.Bold),
                        modifier = Modifier
                            .clickable {
                                val out = com.mika.gamespace.mika.MikaCommandRegistry.cancelPending()
                                speakAndDisplay(out.reply)
                            }
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                    )
                    Text(
                        text = "Confirm",
                        style = MaterialTheme.typography.labelSmall.copy(color = LocalThemePalette.current.primary, fontWeight = FontWeight.Bold),
                        modifier = Modifier
                            .clickable {
                                scope.launch {
                                    com.mika.gamespace.mika.MikaCommandRegistry.confirmPending(context)?.let { out ->
                                        speakAndDisplay(out.reply)
                                    }
                                }
                            }
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                    )
                }
            }

            // In-game floating bubble toggle (DEFAULT — 3D unloaded!)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.BubbleChart, contentDescription = null, tint = LocalThemePalette.current.secondary, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Floating bubble (default, 3D off)", style = MaterialTheme.typography.labelMedium)
                }
                Switch(
                    checked = mikaState.bubbleEnabled,
                    onCheckedChange = { enabled ->
                        if (enabled) mem.setFloating3dEnabled(false)
                        mem.setBubbleEnabled(enabled)
                        onToggleBubble(enabled)
                    },
                    colors = SwitchDefaults.colors(checkedTrackColor = LocalThemePalette.current.secondary)
                )
            }

            // Optional Floating 3D Mika + S/M/L + Commentary chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ActionChip(
                    label = if (mikaState.floating3dEnabled) "3D Over Game: ON (≤20fps)" else "3D Over Game: OFF",
                    highlight = mikaState.floating3dEnabled
                ) {
                    val next = !mikaState.floating3dEnabled
                    if (next && !com.mika.gamespace.data.PermissionHelper.hasOverlayPermission(context)) {
                        onToggleBubble(true) // opens overlay permission rationale cleanly
                    } else if (next && (stats.temperatureCelsius ?: 0f) >= 43f) {
                        onShowMessage("Phone 43°C+ hai — heat bachane ko floating 3D pause rakha hai.")
                    } else {
                        if (next) mem.setBubbleEnabled(false)
                        mem.setFloating3dEnabled(next)
                        onShowMessage(if (next) "Floating 3D Mika ON (max 20 FPS, auto subtitle on heat/RAM pressure)." else "Floating 3D Mika OFF.")
                    }
                }
                if (mikaState.floating3dEnabled) {
                    listOf("S", "M", "L").forEachIndexed { idx, sz ->
                        ActionChip(sz, highlight = mikaState.floating3dSize == idx) {
                            mem.setFloating3dSize(idx)
                        }
                    }
                    ActionChip("Unlock touch") {
                        com.mika.gamespace.ultron.MikaRuntime.floatingMikaController?.setTouchLock(false)
                        onShowMessage("Floating 3D touch unlocked.")
                    }
                }
                ActionChip(
                    label = if (mikaState.commentaryEnabled) "Watcher: ON" else "Watcher: OFF",
                    highlight = mikaState.commentaryEnabled
                ) {
                    if (mikaState.commentaryEnabled) {
                        mem.setCommentaryEnabled(false)
                        com.mika.gamespace.capture.ScreenCaptureService.stopWatcher(context)
                        onShowMessage("Screen watcher OFF.")
                    } else {
                        showCommentaryConsent = true
                    }
                }
                ActionChip("Banner words") { showBannerWordsDialog = true }
                ActionChip("Help") { showHelpDialog = true }
            }

            // Outfit switcher + Style + Moves + v4 session/reaction/break chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val outfitName = MikaOutfit.ALL[mikaState.outfitIndex].name
                ActionChip("Outfit: $outfitName", highlight = true) {
                    val next = (mikaState.outfitIndex + 1) % MikaOutfit.ALL.size
                    mem.setOutfitIndex(next)
                    webViewRef?.post {
                        webViewRef?.evaluateJavascript(
                            "window.__mikaSetOutfit && window.__mikaSetOutfit($next);",
                            null
                        )
                    }
                }
                ActionChip("Style") { sendAvatarAction("style", null) }
                ActionChip("Game shuru") { handleUserPrompt("game shuru") }
                ActionChip("Headshot") { handleUserPrompt("headshot") }
                ActionChip("Jeet") { handleUserPrompt("jeet gaya") }
                ActionChip("Haar") { handleUserPrompt("haar gaya") }
                ActionChip("Score") { handleUserPrompt("score") }
                ActionChip("Kitni der?") { handleUserPrompt("kitni der hua") }
                ActionChip("Break 30m") { handleUserPrompt("30 minute break yaad dilana") }
                ActionChip("Break off") { handleUserPrompt("break band") }
                ActionChip("Wave") { handleUserPrompt("wave") }
                ActionChip("Dance") { handleUserPrompt("dance") }
                ActionChip("Jump") { handleUserPrompt("jump") }
                ActionChip("Sit") { handleUserPrompt("sit") }
                ActionChip("Spin") { handleUserPrompt("spin") }
                ActionChip("Joke") { handleUserPrompt("joke sunao") }
                ActionChip("Temp?") { handleUserPrompt("phone kitna garam hai?") }
            }

            // Push-to-talk Mic + Hinglish text input
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(LocalThemePalette.current.secondary.copy(alpha = 0.2f))
                        .border(1.5.dp, LocalThemePalette.current.secondary, CircleShape)
                        .clickable {
                            if (hasMicPermission) {
                                MikaListenActivity.launch(context)
                            } else {
                                onRequestMicPermission()
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Mic, contentDescription = "Push to talk", tint = LocalThemePalette.current.secondary)
                }

                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = { Text("DND on karo / Temp? / kuch bolo...", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = {
                        val cmd = inputText.trim()
                        inputText = ""
                        handleUserPrompt(cmd)
                    }),
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = LocalThemePalette.current.secondary,
                        unfocusedBorderColor = LocalThemePalette.current.cardBorder,
                        focusedTextColor = MikaColors.TextPrimary,
                        unfocusedTextColor = MikaColors.TextPrimary
                    )
                )

                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(LocalThemePalette.current.primary)
                        .clickable {
                            val cmd = inputText.trim()
                            inputText = ""
                            handleUserPrompt(cmd)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send", tint = LocalThemePalette.current.onPrimary)
                }
            }

            Text(
                text = "3D: three.js & @pixiv/three-vrm (MIT) • Sample avatars: pixiv Inc. (VRM & CC0 VRoid). Swipe to rotate 360°.",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, color = MikaColors.TextMuted),
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
        }

        if (isLandscape) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(0.95f)
                        .fillMaxHeight(),
                    content = stageContent
                )
                controlsContent(
                    Modifier
                        .weight(1.05f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState())
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                content = stageContent
            )
            controlsContent(Modifier.fillMaxWidth())
        }
    }

    if (showRenameDialog) {
        var newMikaName by remember { mutableStateOf(mikaState.mikaName) }
        var newUserName by remember { mutableStateOf(mikaState.userName) }
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            containerColor = LocalThemePalette.current.cardSolid,
            title = { Text("Rename Mika & You", color = MikaColors.TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = newMikaName,
                        onValueChange = { newMikaName = it },
                        label = { Text("Assistant name") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = newUserName,
                        onValueChange = { newUserName = it },
                        label = { Text("Your name") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    mem.setMikaName(newMikaName)
                    mem.setUserName(newUserName)
                    brain.core.configure(newUserName, null, null, mem.state.value.preferCloudVoice)
                    com.mika.gamespace.ultron.MikaRuntime.persistBrainState(context)
                    showRenameDialog = false
                }) { Text("Save", color = LocalThemePalette.current.primary, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) { Text("Cancel", color = MikaColors.TextSecondary) }
            }
        )
    }

    if (showBrainDialog) {
        var selProvider by remember { mutableStateOf(mikaState.provider) }
        var modelField by remember { mutableStateOf(mikaState.modelName) }
        var baseUrlField by remember { mutableStateOf(mikaState.baseUrl) }
        var keyField by remember { mutableStateOf("") }
        var testingAi by remember { mutableStateOf(false) }
        var testStatus by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
        var selPersonality by remember { mutableStateOf(mikaState.personalityName) }
        var selChattiness by remember { mutableStateOf(mikaState.chattinessName) }
        var preferCloud by remember { mutableStateOf(mikaState.preferCloudVoice) }
        val estLoad by com.mika.gamespace.ultron.MikaRuntime.eliteEstimatedLoadPct.collectAsState()

        AlertDialog(
            onDismissRequest = { showBrainDialog = false },
            containerColor = LocalThemePalette.current.cardSolid,
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Key, contentDescription = null, tint = LocalThemePalette.current.secondary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("AI Brain (Keystore Encrypted)", color = MikaColors.TextPrimary, fontSize = 17.sp)
                }
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "Key Android Keystore (AES-256 GCM) mein encrypt hoti hai. WebView JS ya file mein plain text kabhi nahi jaati.",
                        style = MaterialTheme.typography.labelSmall
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF141A22))
                            .border(1.dp, LocalThemePalette.current.secondary.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 7.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = brain.status(),
                                style = MaterialTheme.typography.labelSmall.copy(color = LocalThemePalette.current.secondary)
                            )
                            Text(
                                text = if (estLoad >= 0) "Estimated load: $estLoad% (thermal + battery proxy)" else "Estimated load: --",
                                style = MaterialTheme.typography.labelSmall.copy(color = MikaColors.TextSecondary)
                            )
                        }
                    }

                    Text("Personality", style = MaterialTheme.typography.labelMedium, color = MikaColors.TextPrimary, fontWeight = FontWeight.Bold)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("CHEERFUL" to "Cheerful", "COACH" to "Coach", "FUNNY" to "Funny").forEach { (id, lbl) ->
                            val sel = selPersonality == id
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (sel) LocalThemePalette.current.secondary.copy(alpha = 0.22f) else LocalThemePalette.current.tileSurface)
                                    .border(1.dp, if (sel) LocalThemePalette.current.secondary else LocalThemePalette.current.cardBorder, RoundedCornerShape(10.dp))
                                    .clickable {
                                        selPersonality = id
                                        val pEnum = runCatching { com.mika.gamespace.ultron.UltronEngine.Personality.valueOf(id) }
                                            .getOrDefault(com.mika.gamespace.ultron.UltronEngine.Personality.CHEERFUL)
                                        brain.core.configure(null, null, pEnum, preferCloud)
                                        mem.setPersonalityName(id)
                                        com.mika.gamespace.ultron.MikaRuntime.persistBrainState(context)
                                    }
                                    .padding(vertical = 7.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(lbl, style = MaterialTheme.typography.labelSmall, color = if (sel) LocalThemePalette.current.secondary else MikaColors.TextPrimary)
                            }
                        }
                    }

                    Text("Chattiness", style = MaterialTheme.typography.labelMedium, color = MikaColors.TextPrimary, fontWeight = FontWeight.Bold)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("QUIET" to "Quiet", "NORMAL" to "Normal", "CHATTY" to "Chatty").forEach { (id, lbl) ->
                            val sel = selChattiness == id
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (sel) LocalThemePalette.current.primary.copy(alpha = 0.2f) else LocalThemePalette.current.tileSurface)
                                    .border(1.dp, if (sel) LocalThemePalette.current.primary else LocalThemePalette.current.cardBorder, RoundedCornerShape(10.dp))
                                    .clickable {
                                        selChattiness = id
                                        val cEnum = runCatching { com.mika.gamespace.ultron.UltronEngine.Chattiness.valueOf(id) }
                                            .getOrDefault(com.mika.gamespace.ultron.UltronEngine.Chattiness.NORMAL)
                                        brain.core.configure(null, cEnum, null, preferCloud)
                                        mem.setChattinessName(id)
                                        com.mika.gamespace.ultron.MikaRuntime.persistBrainState(context)
                                    }
                                    .padding(vertical = 7.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(lbl, style = MaterialTheme.typography.labelSmall, color = if (sel) LocalThemePalette.current.primary else MikaColors.TextPrimary)
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Prefer cloud voice", style = MaterialTheme.typography.labelMedium, color = MikaColors.TextPrimary)
                            Text("Off = phone TTS offline (fast). On = Gemini/ElevenLabs when key saved.", style = MaterialTheme.typography.labelSmall, color = MikaColors.TextSecondary)
                        }
                        Switch(
                            checked = preferCloud,
                            onCheckedChange = { enabled ->
                                preferCloud = enabled
                                mem.setPreferCloudVoice(enabled)
                                brain.setPreferCloudVoice(enabled)
                            },
                            colors = SwitchDefaults.colors(checkedTrackColor = LocalThemePalette.current.secondary)
                        )
                    }
                    MikaAiProvider.entries.forEach { p ->
                        val sel = selProvider == p
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (sel) LocalThemePalette.current.secondary.copy(alpha = 0.2f) else LocalThemePalette.current.tileSurface)
                                .border(1.dp, if (sel) LocalThemePalette.current.secondary else LocalThemePalette.current.cardBorder, RoundedCornerShape(10.dp))
                                .clickable {
                                    if (selProvider != p) {
                                        selProvider = p
                                        modelField = p.defaultModel
                                        baseUrlField = p.defaultBaseUrl
                                        testStatus = null
                                    }
                                }
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Text(p.label, style = MaterialTheme.typography.labelMedium, color = if (sel) LocalThemePalette.current.secondary else MikaColors.TextPrimary)
                        }
                    }
                    if (selProvider != MikaAiProvider.OFFLINE) {
                        if (selProvider == MikaAiProvider.GEMINI) {
                            Text("Quick Gemini models (2.0-flash retired)", style = MaterialTheme.typography.labelSmall, color = MikaColors.TextSecondary)
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                ActionChip("gemini-3.5-flash-lite (Fast)", highlight = modelField.ifBlank { selProvider.defaultModel } == "gemini-3.5-flash-lite") {
                                    modelField = "gemini-3.5-flash-lite"
                                    testStatus = null
                                }
                                ActionChip("gemini-3.8-flash", highlight = modelField == "gemini-3.8-flash") {
                                    modelField = "gemini-3.8-flash"
                                    testStatus = null
                                }
                            }
                        }
                        OutlinedTextField(
                            value = modelField,
                            onValueChange = { modelField = it; testStatus = null },
                            label = { Text("Model name") },
                            placeholder = { Text(selProvider.defaultModel) },
                            singleLine = true
                        )
                        if (selProvider == MikaAiProvider.OPENAI) {
                            OutlinedTextField(
                                value = baseUrlField,
                                onValueChange = { baseUrlField = it; testStatus = null },
                                label = { Text("Base URL (OpenAI-compatible)") },
                                placeholder = { Text("https://api.openai.com/v1") },
                                singleLine = true
                            )
                        }
                        OutlinedTextField(
                            value = keyField,
                            onValueChange = { keyField = it; testStatus = null },
                            label = { Text(if (mikaState.hasApiKey) "New API key (encrypted key saved)" else "API key") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true
                        )
                        if (mikaState.hasApiKey) {
                            TextButton(onClick = {
                                MikaKeystore.clearApiKey(context)
                                mem.refreshKeyStatus()
                                testStatus = null
                                onShowMessage("Encrypted API key removed.")
                            }) {
                                Text("Remove saved key", color = MikaColors.ModeProGamer)
                            }
                        }
                        if (testingAi || testStatus != null) {
                            val ok = testStatus?.first == true
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (ok) Color(0x281B5E20) else Color(0xFF141A22))
                                    .border(
                                        1.dp,
                                        when {
                                            testingAi -> LocalThemePalette.current.secondary.copy(alpha = 0.5f)
                                            ok -> LocalThemePalette.current.primary.copy(alpha = 0.7f)
                                            else -> MikaColors.ModeProGamer.copy(alpha = 0.7f)
                                        },
                                        RoundedCornerShape(10.dp)
                                    )
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = if (testingAi) "Testing connection…" else testStatus?.second.orEmpty(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = when {
                                        testingAi -> LocalThemePalette.current.secondary
                                        ok -> LocalThemePalette.current.primary
                                        else -> Color(0xFFFFB4C0)
                                    }
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (selProvider != MikaAiProvider.OFFLINE) {
                        TextButton(
                            enabled = !testingAi,
                            onClick = {
                                testingAi = true
                                testStatus = null
                                scope.launch {
                                    val res = MikaAiClient.testConnection(
                                        context = context,
                                        provider = selProvider,
                                        modelInput = modelField,
                                        baseUrlInput = baseUrlField,
                                        apiKeyOverride = keyField
                                    )
                                    testingAi = false
                                    testStatus = res.ok to res.message
                                }
                            }
                        ) {
                            Text("Test AI", color = LocalThemePalette.current.secondary, fontWeight = FontWeight.Bold)
                        }
                    }
                    TextButton(onClick = {
                        val changedProvider = selProvider != mikaState.provider
                        if (keyField.isNotBlank()) {
                            MikaKeystore.saveApiKey(context, keyField)
                        }
                        if (changedProvider) {
                            MikaAiClient.clearHistory()
                        }
                        mem.setAiConfig(selProvider, modelField, baseUrlField)
                        MikaAiClient.prewarm(selProvider, baseUrlField)
                        showBrainDialog = false
                        onShowMessage("Mika AI brain settings saved.")
                    }) { Text("Save", color = LocalThemePalette.current.primary, fontWeight = FontWeight.Bold) }
                }
            },
            dismissButton = {
                TextButton(onClick = { showBrainDialog = false }) { Text("Close", color = MikaColors.TextSecondary) }
            }
        )
    }

    if (showVoiceDialog) {
        var selProvider by remember { mutableStateOf(mikaState.voiceProvider) }
        var selStyle by remember { mutableStateOf(mikaState.voiceStyle) }
        var voiceIdField by remember { mutableStateOf(mikaState.voiceId) }
        var modelField by remember { mutableStateOf(mikaState.voiceModel) }
        var speedField by remember { mutableFloatStateOf(mikaState.voiceSpeed) }
        var pitchField by remember { mutableFloatStateOf(mikaState.voicePitch) }
        var keyField by remember { mutableStateOf("") }

        val hasSavedKeyForSel = when (selProvider) {
            MikaVoiceProvider.GEMINI -> mikaState.hasGeminiVoiceKey
            MikaVoiceProvider.ELEVENLABS -> mikaState.hasElevenVoiceKey
            MikaVoiceProvider.DEVICE -> false
        }

        val persistVoiceConfig = {
            if (selProvider != MikaVoiceProvider.DEVICE && keyField.isNotBlank()) {
                MikaKeystore.saveVoiceKey(context, selProvider, keyField)
                keyField = ""
            }
            mem.setVoiceConfig(
                provider = selProvider,
                voiceId = voiceIdField,
                model = modelField,
                style = selStyle,
                speed = speedField,
                pitch = pitchField
            )
        }

        AlertDialog(
            onDismissRequest = { showVoiceDialog = false },
            containerColor = LocalThemePalette.current.cardSolid,
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.RecordVoiceOver, contentDescription = null, tint = LocalThemePalette.current.secondary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Mika ki Awaaz (Voice)", color = MikaColors.TextPrimary, fontSize = 17.sp)
                }
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "Cloud voice fail ya key missing hone par phone voice fallback chalta hai. Voice API key sirf Android Keystore (AES-256 GCM) mein save hoti hai.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MikaColors.TextSecondary
                    )

                    Text("Provider", style = MaterialTheme.typography.labelMedium, color = MikaColors.TextPrimary, fontWeight = FontWeight.Bold)
                    MikaVoiceProvider.entries.forEach { p ->
                        val sel = selProvider == p
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (sel) LocalThemePalette.current.secondary.copy(alpha = 0.2f) else LocalThemePalette.current.tileSurface)
                                .border(1.dp, if (sel) LocalThemePalette.current.secondary else LocalThemePalette.current.cardBorder, RoundedCornerShape(10.dp))
                                .clickable {
                                    if (selProvider != p) {
                                        selProvider = p
                                        voiceIdField = p.defaultVoiceId
                                        modelField = ""
                                        keyField = ""
                                    }
                                }
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = p.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (sel) LocalThemePalette.current.secondary else MikaColors.TextPrimary
                            )
                        }
                    }

                    Text("Style (Gemini TTS)", style = MaterialTheme.typography.labelMedium, color = MikaColors.TextPrimary, fontWeight = FontWeight.Bold)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        MikaVoiceStyle.entries.forEach { st ->
                            val sel = selStyle == st
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (sel) LocalThemePalette.current.secondary.copy(alpha = 0.22f) else LocalThemePalette.current.tileSurface)
                                    .border(1.dp, if (sel) LocalThemePalette.current.secondary else LocalThemePalette.current.cardBorder, RoundedCornerShape(10.dp))
                                    .clickable { selStyle = st }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = st.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                                    color = if (sel) LocalThemePalette.current.secondary else MikaColors.TextPrimary
                                )
                            }
                        }
                    }

                    if (selProvider != MikaVoiceProvider.DEVICE) {
                        if (selProvider == MikaVoiceProvider.GEMINI) {
                            Text("Quick Gemini voices", style = MaterialTheme.typography.labelSmall, color = MikaColors.TextSecondary)
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf("Leda", "Kore", "Aoede").forEach { v ->
                                    ActionChip(v, highlight = voiceIdField.ifBlank { "Leda" } == v) {
                                        voiceIdField = v
                                    }
                                }
                            }
                            Text("TTS speed vs quality", style = MaterialTheme.typography.labelSmall, color = MikaColors.TextSecondary)
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                ActionChip(
                                    "flash-lite-tts (Fast)",
                                    highlight = modelField.ifBlank { selProvider.defaultModel } == "gemini-3.8-flash-lite-tts"
                                ) { modelField = "gemini-3.8-flash-lite-tts" }
                                ActionChip(
                                    "flash-tts (HQ)",
                                    highlight = modelField == "gemini-3.8-flash-tts"
                                ) { modelField = "gemini-3.8-flash-tts" }
                            }
                        }
                        OutlinedTextField(
                            value = voiceIdField,
                            onValueChange = { voiceIdField = it },
                            label = {
                                Text(if (selProvider == MikaVoiceProvider.GEMINI) "Voice ID / name (e.g. Leda)" else "ElevenLabs Voice ID")
                            },
                            placeholder = { Text(selProvider.defaultVoiceId.ifBlank { "Voice ID" }) },
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = modelField,
                            onValueChange = { modelField = it },
                            label = { Text("Model (optional)") },
                            placeholder = { Text(selProvider.defaultModel) },
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = keyField,
                            onValueChange = { keyField = it },
                            label = {
                                Text(if (hasSavedKeyForSel) "New voice API key (Keystore key saved)" else "Voice API key")
                            },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true
                        )
                        if (hasSavedKeyForSel) {
                            TextButton(onClick = {
                                MikaKeystore.clearVoiceKey(context, selProvider)
                                mem.refreshKeyStatus()
                                onShowMessage("${selProvider.label} voice key removed.")
                            }) {
                                Text("Remove saved voice key", color = MikaColors.ModeProGamer)
                            }
                        }
                    }

                    Text(
                        text = String.format(Locale.US, "Speed: %.2fx", speedField),
                        style = MaterialTheme.typography.labelSmall,
                        color = MikaColors.TextPrimary
                    )
                    Slider(
                        value = speedField,
                        onValueChange = { speedField = it },
                        valueRange = 0.7f..1.4f,
                        colors = SliderDefaults.colors(
                            thumbColor = LocalThemePalette.current.secondary,
                            activeTrackColor = LocalThemePalette.current.secondary
                        )
                    )

                    Text(
                        text = String.format(Locale.US, "Pitch: %.2f (applies to phone voice)", pitchField),
                        style = MaterialTheme.typography.labelSmall,
                        color = MikaColors.TextPrimary
                    )
                    Slider(
                        value = pitchField,
                        onValueChange = { pitchField = it },
                        valueRange = 0.8f..1.8f,
                        colors = SliderDefaults.colors(
                            thumbColor = LocalThemePalette.current.primary,
                            activeTrackColor = LocalThemePalette.current.primary
                        )
                    )

                    val liveDiag by voiceManager.diagnostics.collectAsState()
                    val summaryText = remember(liveDiag, diagSummary) { voiceManager.buildDiagnosticSummary() }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF141A22))
                            .border(
                                1.dp,
                                if (!liveDiag.lastTtsError.isNullOrBlank() || !liveDiag.lastCloudError.isNullOrBlank()) {
                                    MikaColors.ModeProGamer.copy(alpha = 0.7f)
                                } else LocalThemePalette.current.cardBorder,
                                RoundedCornerShape(10.dp)
                            )
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = summaryText,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (liveDiag.ttsReady) LocalThemePalette.current.secondary else Color(0xFFFFB4C0)
                            )
                            Text(
                                text = "Status: $voiceStatus",
                                style = MaterialTheme.typography.labelSmall,
                                color = MikaColors.TextSecondary
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(onClick = {
                        persistVoiceConfig()
                        com.mika.gamespace.ultron.MikaRuntime.syncVoiceSettings(context)
                        voiceEngine.prewarm(selProvider)
                        voiceEngine.clearError()
                        voiceManager.runVoiceSelfTest(
                            "Namaste! Main ${mikaState.mikaName} hoon, meri awaaz bilkul clear aa rahi hai."
                        )
                        diagSummary = voiceManager.buildDiagnosticSummary()
                    }) {
                        Text("Test voice", color = LocalThemePalette.current.secondary, fontWeight = FontWeight.Bold)
                    }
                    TextButton(onClick = {
                        persistVoiceConfig()
                        com.mika.gamespace.ultron.MikaRuntime.syncVoiceSettings(context)
                        voiceEngine.prewarm(selProvider)
                        showVoiceDialog = false
                        onShowMessage("Mika voice settings saved.")
                    }) {
                        Text("Save", color = LocalThemePalette.current.primary, fontWeight = FontWeight.Bold)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showVoiceDialog = false }) { Text("Close", color = MikaColors.TextSecondary) }
            }
        )
    }

    if (showMemorySheet) {
        ModalBottomSheet(
            onDismissRequest = { showMemorySheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = LocalThemePalette.current.cardSolid,
            contentColor = MikaColors.TextPrimary
        ) {
            var newNote by remember { mutableStateOf("") }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("${mikaState.mikaName} memory", style = MaterialTheme.typography.titleLarge)
                    IconButton(onClick = { showMemorySheet = false }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close")
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = newNote,
                        onValueChange = { newNote = it },
                        placeholder = { Text("Add a memory note...") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = {
                        if (newNote.isNotBlank()) {
                            mem.addNote(newNote)
                            newNote = ""
                        }
                    }) { Text("Add", color = LocalThemePalette.current.primary, fontWeight = FontWeight.Bold) }
                }
                if (mikaState.facts.isEmpty() && mikaState.notes.isEmpty()) {
                    Text("Abhi koi memory save nahi hai. Example: \"Mera favourite game BGMI hai\"", style = MaterialTheme.typography.bodySmall)
                } else {
                    mikaState.facts.forEach { (k, v) ->
                        Text("• $k: $v", style = MaterialTheme.typography.bodySmall, color = MikaColors.TextPrimary)
                    }
                    mikaState.notes.forEach { n ->
                        Text("• $n", style = MaterialTheme.typography.bodySmall, color = MikaColors.TextSecondary)
                    }
                    TextButton(onClick = {
                        mem.clearMemory()
                        MikaAiClient.clearHistory()
                    }) {
                        Text("Clear all memory", color = MikaColors.ModeProGamer)
                    }
                }
            }
        }
    }

    if (showCommentaryConsent) {
        AlertDialog(
            onDismissRequest = { showCommentaryConsent = false },
            containerColor = LocalThemePalette.current.cardSolid,
            title = { Text("Enable Screen Watcher?", color = MikaColors.TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Ye feature OFF by default hai. Enable karne par Android screen capture consent (har session mein ek baar) aayega. Top-center HUD banner landscape mein ML Kit se on-device (English + Hindi) padha jayega.\n\nGemini key save ho to occasional 384px praise/tip bhi mil sakta hai (503/429/403 silent rehte hain). No enemy detection, aim help, ya auto-tap.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MikaColors.TextSecondary
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showCommentaryConsent = false
                    mem.setCommentaryEnabled(true)
                    com.mika.gamespace.capture.ScreenCaptureActivity.launch(
                        context,
                        com.mika.gamespace.capture.ScreenCaptureActivity.MODE_WATCHER
                    )
                }) {
                    Text("I Agree & Start", color = LocalThemePalette.current.primary, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCommentaryConsent = false }) {
                    Text("Cancel", color = MikaColors.TextSecondary)
                }
            }
        )
    }

    if (showBannerWordsDialog) {
        val currentMap = mikaState.bannerWords
        var killWords by remember { mutableStateOf(currentMap[com.mika.gamespace.ultron.UltronEngine.Event.KILL.name].orEmpty()) }
        var hsWords by remember { mutableStateOf(currentMap[com.mika.gamespace.ultron.UltronEngine.Event.HEADSHOT.name].orEmpty()) }
        var knockWords by remember { mutableStateOf(currentMap[com.mika.gamespace.ultron.UltronEngine.Event.KNOCKED_DOWN.name].orEmpty()) }
        var winWords by remember { mutableStateOf(currentMap[com.mika.gamespace.ultron.UltronEngine.Event.WIN.name].orEmpty()) }
        var lossWords by remember { mutableStateOf(currentMap[com.mika.gamespace.ultron.UltronEngine.Event.LOSS.name].orEmpty()) }

        AlertDialog(
            onDismissRequest = { showBannerWordsDialog = false },
            containerColor = LocalThemePalette.current.cardSolid,
            title = { Text("Banner words (OCR)", color = MikaColors.TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "Aapke game ke banner par jo words dikhte hain, comma se alag karke likho (min 3 letters each). Khali chhodne par default words chalenge.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MikaColors.TextSecondary
                    )
                    OutlinedTextField(value = killWords, onValueChange = { killWords = it }, label = { Text("Kill") }, placeholder = { Text("e.g. eliminated, finish") }, singleLine = true)
                    OutlinedTextField(value = hsWords, onValueChange = { hsWords = it }, label = { Text("Headshot") }, placeholder = { Text("e.g. headshot") }, singleLine = true)
                    OutlinedTextField(value = knockWords, onValueChange = { knockWords = it }, label = { Text("Knock") }, placeholder = { Text("e.g. knocked, downed") }, singleLine = true)
                    OutlinedTextField(value = winWords, onValueChange = { winWords = it }, label = { Text("Win") }, placeholder = { Text("e.g. booyah, victory") }, singleLine = true)
                    OutlinedTextField(value = lossWords, onValueChange = { lossWords = it }, label = { Text("Loss") }, placeholder = { Text("e.g. defeated, eliminated") }, singleLine = true)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val entries = listOf(
                        com.mika.gamespace.ultron.UltronEngine.Event.KILL to killWords,
                        com.mika.gamespace.ultron.UltronEngine.Event.HEADSHOT to hsWords,
                        com.mika.gamespace.ultron.UltronEngine.Event.KNOCKED_DOWN to knockWords,
                        com.mika.gamespace.ultron.UltronEngine.Event.WIN to winWords,
                        com.mika.gamespace.ultron.UltronEngine.Event.LOSS to lossWords
                    )
                    entries.forEach { (ev, rawCsv) ->
                        mem.setBannerWordsForEvent(ev.name, rawCsv)
                        val arr = rawCsv.split(",").map { it.trim() }.filter { it.length >= 3 }.toTypedArray()
                        brain.core.setBannerWords(ev, *arr)
                    }
                    showBannerWordsDialog = false
                    onShowMessage("Banner words saved & applied to MikaBrain!")
                }) { Text("Save", color = LocalThemePalette.current.primary, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showBannerWordsDialog = false }) { Text("Close", color = MikaColors.TextSecondary) }
            }
        )
    }

    if (showHelpDialog) {
        val commands = listOf(
            "haan / nahi" to "Call ring hone par uthana ya kaatna (never auto)",
            "chup" to "10 min shant (zaroori alert phir bhi aayenge)",
            "wapas bolo" to "Shanti mode khatam karke wapas bolna",
            "kill mat bolo / kill bolo" to "Kill alerts mute / unmute",
            "battery" to "Live battery % sunna",
            "temperature" to "Live phone temperature sunna",
            "ping" to "Live TCP ping sunna",
            "phone check" to "Match se pehle quick health check",
            "kitni der" to "Current game session minutes",
            "dobara bolo" to "Aakhiri baat repeat karna",
            "10 minute baad yaad dilana" to "1–180 min reminder set karna",
            "mera naam ___" to "Apna naam save karna",
            "coach / funny / cheerful mode" to "Mika personality badalna",
            "yaad rakh ___" to "Offline memory mein save karna",
            "stats" to "Current match kills/headshots/wins summary",
            "DND / Call silencer / Championship on/off" to "Focus modes voice se control",
            "brightness 70 / full / unlock" to "Brightness adjust & lock",
            "90 hz / 60 hz karo" to "App window + smart system Hz switch",
            "wifi / mobile data panel / sim" to "Inline Android quick panels",
            "net guard on/off" to "Background apps VPN firewall (confirm)",
            "rog crimson / oled / mecha theme lagao" to "Live 8-theme switch",
            "hindi / english / hinglish language" to "Instant app language switch",
            "mika badi / chhoti / lock / unlock" to "3D overlay size & touch lock",
            "BGMI / <game name> kholo" to "Library game voice launch",
            "12 * (3 + 4)" to "Safe offline math calculator",
            "developer kaun hai" to "Harshit Kesarwani (Mika Game Space)"
        )
        AlertDialog(
            onDismissRequest = { showHelpDialog = false },
            containerColor = LocalThemePalette.current.cardSolid,
            title = { Text("What Mika understands", color = MikaColors.TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Text(
                        "Voice (PTT) ya text se yeh exact commands bol/likh sakte ho:",
                        style = MaterialTheme.typography.labelSmall,
                        color = MikaColors.TextSecondary
                    )
                    commands.forEach { (cmd, desc) ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(LocalThemePalette.current.shape(10))
                                .background(LocalThemePalette.current.tileSurface)
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(cmd, style = MaterialTheme.typography.labelMedium.copy(color = LocalThemePalette.current.secondary, fontWeight = FontWeight.Bold))
                            Text(desc, style = MaterialTheme.typography.labelSmall.copy(color = MikaColors.TextSecondary))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showHelpDialog = false }) {
                    Text("Got it", color = LocalThemePalette.current.primary, fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    if (showFpsInfoDialog) {
        val dev = remember(context) { com.mika.gamespace.data.DeviceCapabilities.get(context) }
        val opt = remember(context) { com.mika.gamespace.data.MikaAutoOptimizer.profile(context) }
        val brand = remember(dev) { com.mika.gamespace.data.BrandCompatibilityGuide.forDevice(dev.manufacturer, socFamily = dev.socFamily) }
        val modesLabel = if (dev.supportedRefreshRates.isNotEmpty()) {
            dev.supportedRefreshRates.joinToString(" / ") { "$it Hz" }
        } else {
            dev.maxDisplayHz?.let { "$it Hz" } ?: "--"
        }
        AlertDialog(
            onDismissRequest = { showFpsInfoDialog = false },
            containerColor = LocalThemePalette.current.cardSolid,
            title = {
                Text("Mika Studio FPS (Target vs Live)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "• Display modes: $modesLabel\n" +
                            "• Selected Target: ${mikaState.studioFps} FPS (in-game overlay hamesha ≤20 FPS capped rehta hai)\n" +
                            "• Live WebGL: ${if (studioMeasuredFps > 0) "$studioMeasuredFps FPS" else "--"}\n" +
                            "• Auto-tuned Max DPR: ${opt.recommendedMaxDpr}x (${dev.socLabel})",
                        style = MaterialTheme.typography.bodySmall.copy(color = MikaColors.TextPrimary)
                    )
                    Text(
                        text = "Agar Target 90/120 par Live ~55–60 FPS dikhe, to 2 asli wajah hoti hain:\n" +
                            "1) ${brand.skinLabel} WebView ko 60 Hz par cap kar sakta hai.\n" +
                            "2) Entry/budget GPU (jaise Mali-G57 MC2) 3D VRM WebGL ko ~55–60 FPS tak render karta hai — 60 FPS target smooth lock aur kam heat deta hai.",
                        style = MaterialTheme.typography.labelSmall.copy(color = MikaColors.TextSecondary, lineHeight = 16.sp)
                    )
                    Text(
                        text = brand.refreshRateSteps,
                        style = MaterialTheme.typography.labelSmall.copy(color = LocalThemePalette.current.secondary, lineHeight = 15.sp)
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    mem.setStudioFps(60)
                    showFpsInfoDialog = false
                }) {
                    Text("Use 60 FPS", color = LocalThemePalette.current.primary, fontWeight = FontWeight.Bold)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showFpsInfoDialog = false
                    com.mika.gamespace.data.PermissionHelper.openDisplaySettings(context)
                }) {
                    Text("Display Settings", color = LocalThemePalette.current.secondary, fontWeight = FontWeight.Bold)
                }
            }
        )
    }
}

@Composable
private fun ActionChip(label: String, highlight: Boolean = false, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (highlight) LocalThemePalette.current.secondary.copy(alpha = 0.22f) else Color(0x552A3038))
            .border(
                1.dp,
                if (highlight) LocalThemePalette.current.secondary else LocalThemePalette.current.cardBorder,
                RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                color = if (highlight) LocalThemePalette.current.secondary else MikaColors.TextPrimary,
                fontWeight = if (highlight) FontWeight.Bold else FontWeight.Medium
            )
        )
    }
}

@Keep
internal class MikaJsBridge(private val appContext: Context) {
    @JavascriptInterface
    fun speak(text: String?, lang: String?, pitch: Float, rate: Float) {
        val clean = text?.trim().orEmpty()
        if (clean.isEmpty()) return
        // Respects user's saved Voice Settings (provider, style, voiceId, speed, pitch, mute toggle).
        MikaVoiceEngine.get(appContext).speak(
            text = clean,
            langOverride = lang?.takeIf { it.isNotBlank() }
        )
    }

    @JavascriptInterface
    fun battery(): Int = DeviceStatsMonitor.get(appContext).stats.value.batteryPercent ?: -1

    @JavascriptInterface
    fun listen() {
        MikaListenActivity.launch(appContext)
    }

    @JavascriptInterface
    fun startFloat() {}

    @JavascriptInterface
    fun stopFloat() {}

    @JavascriptInterface
    fun phone(text: String): String = ""
}

@Keep
internal class StudioJsBridge(
    private val onMeasuredFps: (Int) -> Unit,
    private val onError: (String) -> Unit
) {
    private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())

    @JavascriptInterface
    fun onMeasuredFps(fps: Int) {
        val safe = fps.coerceIn(0, 144)
        mainHandler.post { onMeasuredFps.invoke(safe) }
    }

    @JavascriptInterface
    fun onOutfitLoaded(index: Int, name: String) {
        // Exact outfit index already owned by MikaMemoryStore
    }

    @JavascriptInterface
    fun on3dError(msg: String) {
        mainHandler.post { onError.invoke("3D: $msg") }
    }
}

@SuppressLint("SetJavaScriptEnabled")
private fun createMikaWebView(
    context: Context,
    initialFps: Int,
    initialOutfit: Int,
    onMeasuredFps: (Int) -> Unit,
    onCreated: (WebView) -> Unit,
    onError: (String) -> Unit
): View {
    val appCtx = context.applicationContext
    val assetLoader = androidx.webkit.WebViewAssetLoader.Builder()
        .setDomain(MIKA_VIRTUAL_HOST)
        .addPathHandler("/assets/", androidx.webkit.WebViewAssetLoader.AssetsPathHandler(appCtx))
        .build()

    val created = runCatching {
        WebView(context).apply {
            setBackgroundColor(AndroidColor.TRANSPARENT)
            setLayerType(View.LAYER_TYPE_HARDWARE, null)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = false
            settings.mediaPlaybackRequiresUserGesture = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.cacheMode = android.webkit.WebSettings.LOAD_NO_CACHE

            // Minimal safe bridges: NO API keys or secrets exposed to WebView!
            addJavascriptInterface(MikaJsBridge(appCtx), "Android")
            addJavascriptInterface(StudioJsBridge(onMeasuredFps, onError), "Mika3dHost")

            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                    val url = request?.url ?: return null
                    if (url.host == MIKA_VIRTUAL_HOST) {
                        return assetLoader.shouldInterceptRequest(url)
                    }
                    // Strictly block external network requests from 3D WebView
                    return WebResourceResponse("text/plain", "UTF-8", 403, "Forbidden", emptyMap(), ByteArrayInputStream(ByteArray(0)))
                }

                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                    val target = request?.url?.toString().orEmpty()
                    return !target.startsWith("https://$MIKA_VIRTUAL_HOST/")
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    view?.evaluateJavascript("window.__mikaSetFps && window.__mikaSetFps($initialFps);", null)
                }
            }

            val optDpr = com.mika.gamespace.data.MikaAutoOptimizer.profile(appCtx).recommendedMaxDpr
            val maxDpr = String.format(Locale.US, "%.2f", optDpr)
            val studioUrl = android.net.Uri.parse(MIKA_STUDIO_BASE_URL).buildUpon()
                .appendQueryParameter("studio", "1")
                .appendQueryParameter("fps", initialFps.toString())
                .appendQueryParameter("outfit", initialOutfit.toString())
                .appendQueryParameter("aa", "1")
                .appendQueryParameter("maxDpr", maxDpr)
                .build()
                .toString()
            loadUrl(studioUrl)
        }
    }
    return created.getOrElse { err ->
        onError("WebView load failed: ${err.javaClass.simpleName}. Voice & text commands phir bhi chalenge.")
        View(context)
    }.also { view ->
        if (view is WebView) onCreated(view)
    }
}
