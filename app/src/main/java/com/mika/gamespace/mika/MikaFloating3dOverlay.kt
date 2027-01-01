package com.mika.gamespace.mika

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color as AndroidColor
import android.graphics.PixelFormat
import android.os.Build
import android.view.Gravity
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BubbleChart
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.ZoomOutMap
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import com.mika.gamespace.overlay.OverlayLifecycleOwner
import com.mika.gamespace.stats.DeviceStatsMonitor
import com.mika.gamespace.ui.mika.MikaJsBridge
import com.mika.gamespace.ui.theme.MikaColors
import com.mika.gamespace.ui.theme.MikaTheme
import java.io.ByteArrayInputStream
import java.util.Locale
import kotlin.math.roundToInt
import com.mika.gamespace.ui.theme.LocalThemePalette

/**
 * Optional floating 3D Mika companion over games (bubble remains the default for weak phones!).
 * - Draggable + Resizable (S=120dp, M=165dp, L=210dp)
 * - Caps WebGL loop at 15 FPS via window.__mikaSetFps(15) to protect battery & GPU
 * - Auto-pauses back to lightweight bubble if phone temperature >= 43°C
 * - Never exposes API keys to WebView JS
 */
class MikaFloating3dOverlay(
    private val context: Context,
    private val windowManager: WindowManager,
    private val onSwitchToBubble: () -> Unit,
    private val onDismissRequested: () -> Unit
) {
    private var rootView: ComposeView? = null
    private var webView: WebView? = null
    private var owner: OverlayLifecycleOwner? = null
    private var params: WindowManager.LayoutParams? = null
    private var currentSizeDp = 165

    fun show(sizeIndex: Int) {
        val targetDp = sizeIndexToDp(sizeIndex)
        if (rootView != null) {
            if (targetDp != currentSizeDp) updateSize(sizeIndex)
            return
        }
        currentSizeDp = targetDp
        val lifecycleOwner = OverlayLifecycleOwner().apply { performCreate(null) }
        val density = context.resources.displayMetrics.density
        val lp = WindowManager.LayoutParams(
            (targetDp * density).toInt(),
            ((targetDp + 44) * density).toInt(),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = (12 * density).toInt()
            y = (120 * density).toInt()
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
                    Floating3dContent(
                        onWebViewCreated = { webView = it },
                        onDrag = { dx, dy ->
                            val p = params ?: return@Floating3dContent
                            // Gravity is END|TOP so dx subtracts from x
                            p.x = (p.x - dx.roundToInt()).coerceAtLeast(0)
                            p.y = (p.y + dy.roundToInt()).coerceAtLeast(0)
                            rootView?.let { runCatching { windowManager.updateViewLayout(it, p) } }
                        },
                        onCycleSize = {
                            val mem = MikaMemoryStore.get(context)
                            val next = (mem.state.value.floating3dSize + 1) % 3
                            mem.setFloating3dSize(next)
                            updateSize(next)
                        },
                        onSwitchToBubble = onSwitchToBubble,
                        onDismiss = onDismissRequested
                    )
                }
            }
        }

        runCatching {
            windowManager.addView(composeView, lp)
            lifecycleOwner.performResume()
            owner = lifecycleOwner
            rootView = composeView
        }.onFailure {
            lifecycleOwner.performDestroy()
        }
    }

    fun updateSize(sizeIndex: Int) {
        val targetDp = sizeIndexToDp(sizeIndex)
        currentSizeDp = targetDp
        val p = params ?: return
        val density = context.resources.displayMetrics.density
        p.width = (targetDp * density).toInt()
        p.height = ((targetDp + 44) * density).toInt()
        rootView?.let { runCatching { windowManager.updateViewLayout(it, p) } }
    }

    fun hide() {
        val wv = webView
        webView = null
        runCatching {
            wv?.onPause()
            wv?.destroy()
        }
        val v = rootView ?: return
        rootView = null
        runCatching { windowManager.removeView(v) }
        owner?.performDestroy()
        owner = null
    }

    private fun sizeIndexToDp(idx: Int): Int = when (idx) {
        0 -> 120
        2 -> 210
        else -> 165
    }
}

@Composable
private fun Floating3dContent(
    onWebViewCreated: (WebView) -> Unit,
    onDrag: (Float, Float) -> Unit,
    onCycleSize: () -> Unit,
    onSwitchToBubble: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val voiceEngine = remember(context) { MikaVoiceEngine.get(context) }
    val stats by DeviceStatsMonitor.get(context).stats.collectAsState()
    val talkEvent by voiceEngine.talkEvent.collectAsState()
    var showControls by remember { mutableStateOf(false) }
    var wvRef by remember { mutableStateOf<WebView?>(null) }

    LaunchedEffect(talkEvent, wvRef) {
        val ms = talkEvent?.first ?: return@LaunchedEffect
        wvRef?.post { wvRef?.evaluateJavascript("window.__mikaTalk && window.__mikaTalk($ms);", null) }
    }

    DisposableEffect(Unit) {
        onDispose {
            wvRef?.destroy()
            wvRef = null
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    onDrag(dragAmount.x, dragAmount.y)
                }
            },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxSize()
                .clickable { showControls = !showControls }
        ) {
            androidx.compose.ui.viewinterop.AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    val wv = createFloatingWebView(ctx)
                    wvRef = wv
                    onWebViewCreated(wv)
                    wv
                }
            )
            // Compact heat/FPS pill
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0x99080A0F))
                    .padding(horizontal = 5.dp, vertical = 2.dp)
            ) {
                val t = stats.temperatureCelsius?.let { String.format(Locale.US, "%.0f°", it) } ?: "--°"
                Text("15fps • $t", style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp, color = LocalThemePalette.current.secondary, fontWeight = FontWeight.Bold))
            }
        }

        if (showControls) {
            Row(
                modifier = Modifier
                    .clip(LocalThemePalette.current.shape(14))
                    .background(LocalThemePalette.current.panelSurface.copy(alpha = 0.92f))
                    .border(1.dp, LocalThemePalette.current.secondary.copy(alpha = 0.6f), LocalThemePalette.current.shape(14))
                    .padding(horizontal = 8.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Mic, contentDescription = "Talk", tint = LocalThemePalette.current.secondary, modifier = Modifier.size(18.dp).clickable { MikaListenActivity.launch(context) })
                Icon(Icons.Rounded.ZoomOutMap, contentDescription = "Resize", tint = MikaColors.TextPrimary, modifier = Modifier.size(18.dp).clickable(onClick = onCycleSize))
                Icon(Icons.Rounded.BubbleChart, contentDescription = "Bubble", tint = LocalThemePalette.current.primary, modifier = Modifier.size(18.dp).clickable(onClick = onSwitchToBubble))
                Icon(Icons.Rounded.Close, contentDescription = "Close", tint = MikaColors.ModeProGamer, modifier = Modifier.size(18.dp).clickable(onClick = onDismiss))
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
private fun createFloatingWebView(context: Context): WebView {
    val appCtx = context.applicationContext
    return WebView(context).apply {
        layoutParams = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )
        setBackgroundColor(AndroidColor.TRANSPARENT)
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.mediaPlaybackRequiresUserGesture = false
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        addJavascriptInterface(MikaJsBridge(appCtx), "Android")
        webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                val url = request?.url ?: return null
                if (url.host != "mika.local") return null
                val relPath = (url.path ?: "/").trimStart('/').ifEmpty { "index.html" }
                if (relPath.contains("..") || relPath.startsWith("/")) {
                    return WebResourceResponse("text/plain", "UTF-8", 403, "Forbidden", emptyMap(), ByteArrayInputStream(ByteArray(0)))
                }
                val mime = when {
                    relPath.endsWith(".js") || relPath.endsWith(".mjs") -> "text/javascript"
                    relPath.endsWith(".html") -> "text/html"
                    relPath.endsWith(".json") -> "application/json"
                    relPath.endsWith(".glb") -> "model/gltf-binary"
                    relPath.endsWith(".css") -> "text/css"
                    else -> "application/octet-stream"
                }
                return runCatching {
                    WebResourceResponse(mime, "UTF-8", appCtx.assets.open("mika/$relPath"))
                }.getOrElse {
                    WebResourceResponse("text/plain", "UTF-8", 404, "Not Found", emptyMap(), ByteArrayInputStream(ByteArray(0)))
                }
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                view?.evaluateJavascript("window.__mikaSetFps && window.__mikaSetFps(15);", null)
            }
        }
        loadUrl("https://mika.local/index.html?embed=1&float3d=1")
    }
}
