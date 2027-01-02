package com.mika.gamespace.ultron

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.TextUtils
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.compose.runtime.Immutable
import androidx.webkit.WebViewAssetLoader
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.abs

/**
 * FloatingMikaController — Module 4 (Body-Tight 3D Mika + Touch-Passthrough Lock + 1-Line Subtitle).
 *
 * Implements UltronOrchestrator.FloatingOverlayAdapter for Android 8.0+ devices:
 *  - Window size = strictly Mika's body bounding box (e.g. 112x188 dp in Medium), with the
 *    real-measured FPS + Temp pill docked right above her head — NEVER blocks the Free Fire minimap.
 *  - Drag to move anywhere on screen; Long-press (500ms) opens quick action callback (Lock/Menu/PTT).
 *  - "Touch-Passthrough Lock" switches WindowManager flags to FLAG_NOT_TOUCHABLE | FLAG_NOT_FOCUSABLE
 *    so 100% of game touches pass right through Mika.
 *  - Compact 1-line fading subtitle bar at bottom-center (FLAG_NOT_TOUCHABLE) that auto-hides
 *    after 4-5.5 seconds — zero big cards, chips, or raw HTTP errors in gameplay.
 *  - OOM / Heat Safe Unload: `hideAndDestroy3dWebView()` and `switchToSubtitleOnlyMode()` run
 *    `window.__mikaDispose()` + full WebView teardown so Chromium immediately frees ~180-250 MB RAM.
 */
class FloatingMikaController(
    context: Context,
    private val onLongPressMenuRequested: () -> Unit = {},
    private val onMeasuredFpsChanged: ((Int) -> Unit)? = null
) : UltronOrchestrator.FloatingOverlayAdapter {

    companion object {
        private const val TAG = "FloatingMikaCtrl"
        private const val ASSET_HOST = "mika.local"
        private const val VIEWER_ASSET_URL = "https://$ASSET_HOST/assets/mika/mika_3d_overlay.html"
    }

    enum class OverlaySize(val widthDp: Int, val heightDp: Int) {
        SMALL(96, 160),
        MEDIUM(118, 196),
        LARGE(144, 240)
    }

    @Immutable
    data class Floating3dUiState(
        val is3dAttached: Boolean = false,
        val isSubtitleOnlyMode: Boolean = false,
        val isTouchLocked: Boolean = false,
        val size: OverlaySize = OverlaySize.MEDIUM,
        val outfitIndex: Int = 0,
        val outfitName: String = "Casual",
        val targetFps: Int = 0,
        val measuredFps: Int = 0,
        val tempC: Float = 34.0f,
        val activeSubtitle: String? = null
    )

    private val appContext = context.applicationContext
    private val windowManager = appContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private val assetLoader: WebViewAssetLoader = WebViewAssetLoader.Builder()
        .setDomain(ASSET_HOST)
        .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(appContext))
        .build()

    private val _state = MutableStateFlow(Floating3dUiState())
    val state: StateFlow<Floating3dUiState> = _state.asStateFlow()

    // Window 1: Body-tight 3D Mika container + docked real-FPS/temp pill
    private var avatarContainer: LinearLayout? = null
    private var avatarParams: WindowManager.LayoutParams? = null
    private var avatarWebView: WebView? = null
    private var badgeView: TextView? = null
    private var webViewReady: Boolean = false
    private var modelReady: Boolean = false

    // Window 2: Compact 1-line fading subtitle bar (always FLAG_NOT_TOUCHABLE)
    private var subtitleView: TextView? = null
    private var subtitleParams: WindowManager.LayoutParams? = null
    private var subtitleHideRunnable: Runnable? = null

    private var savedX = 24
    private var savedY = 260
    private var currentSize = OverlaySize.MEDIUM
    private var currentOutfitIndex = 0
    private var currentLookIndex = 0
    private var currentTargetFps = 20
    private var touchLocked = false
    private var lastSpeakingState = false
    private var lastBadgeTempInt = Int.MIN_VALUE
    private var lastBadgeText = ""
    private var subtitleScreenWidthPx = 0

    fun getOverlayAnchor(): Pair<Int, Int> = savedX to savedY

    // =========================================================================
    // 1. ULTRON ORCHESTRATOR ADAPTER IMPLEMENTATION
    // =========================================================================

    override fun hideAndDestroy3dWebView() {
        runOnMain {
            destroy3dWindowInternal()
            _state.update {
                it.copy(
                    is3dAttached = false,
                    isSubtitleOnlyMode = false,
                    targetFps = 0,
                    measuredFps = 0
                )
            }
        }
    }

    override fun switchToSubtitleOnlyMode() {
        runOnMain {
            destroy3dWindowInternal()
            _state.update {
                it.copy(
                    is3dAttached = false,
                    isSubtitleOnlyMode = true,
                    targetFps = 0,
                    measuredFps = 0
                )
            }
        }
    }

    override fun showFloating3d(targetFps: Int) {
        runOnMain {
            if (!canDrawOverlays()) {
                Log.w(TAG, "Cannot attach floating 3D: SYSTEM_ALERT_WINDOW not granted")
                return@runOnMain
            }
            val safeFps = targetFps.coerceIn(10, 20)
            currentTargetFps = safeFps

            if (avatarWebView == null) {
                attach3dWindowInternal(safeFps)
            } else {
                evalJsSafe("window.__mikaSetFps && window.__mikaSetFps($safeFps);")
            }

            _state.update {
                it.copy(
                    is3dAttached = (avatarWebView != null),
                    isSubtitleOnlyMode = false,
                    targetFps = safeFps
                )
            }
            updateBadgeText()
        }
    }

    override fun showCompactSubtitle(text: String, durationMs: Long) {
        if (text.isBlank()) return
        runOnMain {
            if (!canDrawOverlays()) return@runOnMain
            ensureSubtitleWindowAttached()
            val tv = subtitleView ?: return@runOnMain

            subtitleHideRunnable?.let { mainHandler.removeCallbacks(it) }
            tv.text = text.trim()
            tv.visibility = View.VISIBLE
            tv.animate().cancel()
            tv.alpha = 0f
            tv.animate().alpha(1f).setDuration(180L).start()

            _state.update { it.copy(activeSubtitle = text.trim()) }

            val hideTask = Runnable {
                tv.animate()
                    .alpha(0f)
                    .setDuration(260L)
                    .withEndAction {
                        tv.visibility = View.GONE
                        _state.update { it.copy(activeSubtitle = null) }
                    }
                    .start()
            }
            subtitleHideRunnable = hideTask
            mainHandler.postDelayed(hideTask, durationMs.coerceIn(2_500L, 7_000L))
        }
    }

    override fun triggerAvatarReaction(reaction: UltronEngine.AvatarReaction) {
        runOnMain {
            evalJsSafe("window.__mikaReact && window.__mikaReact('${reaction.name}');")
        }
    }

    // =========================================================================
    // 2. PUBLIC RUNTIME CONTROLS (LOCK, SIZE, OUTFIT, LIP-SYNC, TEMP BADGE)
    // =========================================================================

    fun setTouchLock(locked: Boolean) {
        runOnMain {
            touchLocked = locked
            val container = avatarContainer
            val params = avatarParams
            if (container != null && params != null) {
                params.flags = buildAvatarWindowFlags(locked)
                runCatching { windowManager.updateViewLayout(container, params) }
            }
            _state.update { it.copy(isTouchLocked = locked) }
            updateBadgeText()
        }
    }

    fun setOverlaySize(size: OverlaySize) {
        runOnMain {
            if (currentSize == size && _state.value.size == size) return@runOnMain
            currentSize = size
            val container = avatarContainer
            val params = avatarParams
            val wv = avatarWebView
            if (container != null && params != null && wv != null) {
                val wPx = dp(size.widthDp)
                val hPx = dp(size.heightDp)
                wv.layoutParams = LinearLayout.LayoutParams(wPx, hPx)
                params.width = wPx
                params.height = hPx + dp(26)
                runCatching { windowManager.updateViewLayout(container, params) }
            }
            _state.update { it.copy(size = size) }
        }
    }

    fun setOutfit(index: Int) {
        runOnMain {
            val next = index.coerceAtLeast(0)
            if (next == currentOutfitIndex && avatarWebView != null && webViewReady) return@runOnMain
            currentOutfitIndex = next
            _state.update { it.copy(outfitIndex = currentOutfitIndex) }
            evalJsSafe("window.__mikaSetOutfit && window.__mikaSetOutfit($currentOutfitIndex);")
        }
    }

    fun setCasualLook(lookIndex: Int) {
        runOnMain {
            currentLookIndex = lookIndex.coerceAtLeast(0)
            evalJsSafe("window.__mikaSetLook && window.__mikaSetLook($currentLookIndex);")
        }
    }

    fun setSpeakingLipSync(speaking: Boolean) {
        runOnMain {
            lastSpeakingState = speaking
            evalJsSafe("window.__mikaSetSpeaking && window.__mikaSetSpeaking($speaking);")
        }
    }

    override fun updateBadgeTemperature(tempC: Float) {
        val tempInt = tempC.toInt()
        if (tempInt == lastBadgeTempInt) return
        lastBadgeTempInt = tempInt
        runOnMain {
            _state.update { it.copy(tempC = tempC) }
            updateBadgeText()
        }
    }

    fun releaseAll() {
        runOnMain {
            destroy3dWindowInternal()
            destroySubtitleWindowInternal()
        }
    }

    // =========================================================================
    // 3. WINDOW 1: BODY-TIGHT 3D MIKA + DOCKED REAL FPS BADGE
    // =========================================================================

    @SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
    private fun attach3dWindowInternal(fps: Int) {
        destroy3dWindowInternal()

        val root = LinearLayout(appContext).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setBackgroundColor(Color.TRANSPARENT)
        }

        // Tiny pill docked directly above Mika's head (fixed window width stops relayout flicker)
        val pill = TextView(appContext).apply {
            textSize = 10f
            setTextColor(Color.parseColor("#CCF3FF"))
            setPadding(dp(7), dp(2), dp(7), dp(2))
            background = GradientDrawable().apply {
                cornerRadius = dp(99).toFloat()
                setColor(Color.argb(195, 14, 18, 26))
                setStroke(dp(1), Color.argb(145, 53, 224, 255))
            }
            maxLines = 1
            gravity = Gravity.CENTER
        }
        val pillLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(2) }
        root.addView(pill, pillLp)

        val webView = WebView(appContext).apply {
            setBackgroundColor(Color.TRANSPARENT)
            // Keep LAYER_TYPE_NONE so Chromium renders WebGL directly onto the hardware-accelerated
            // overlay window without a double-buffered offscreen HardwareLayer (fixes Mali/Android 13+ flicker)
            setLayerType(View.LAYER_TYPE_NONE, null)
            isVerticalScrollBarEnabled = false
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER

            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = false
                allowFileAccess = false
                allowContentAccess = false
                cacheMode = WebSettings.LOAD_DEFAULT
                mediaPlaybackRequiresUserGesture = true
            }

            addJavascriptInterface(Mika3dJsBridge(), "Mika3dHost")

            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(
                    view: WebView?,
                    request: WebResourceRequest?
                ): WebResourceResponse? {
                    val uri = request?.url ?: return null
                    if (uri.host == ASSET_HOST) {
                        return assetLoader.shouldInterceptRequest(uri)
                    }
                    // Block any external network calls from the 3D WebView for strict privacy
                    return WebResourceResponse("text/plain", "utf-8", null)
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    webViewReady = true
                    evalJsSafe("window.__mikaSetFps && window.__mikaSetFps($currentTargetFps);")
                    evalJsSafe("window.__mikaSetLook && window.__mikaSetLook($currentLookIndex);")
                    if (lastSpeakingState) {
                        evalJsSafe("window.__mikaSetSpeaking && window.__mikaSetSpeaking(true);")
                    }
                }

                override fun onRenderProcessGone(
                    view: WebView?,
                    detail: android.webkit.RenderProcessGoneDetail?
                ): Boolean {
                    Log.w(TAG, "3D WebView render process gone (didCrash=${detail?.didCrash()})")
                    com.mika.gamespace.data.MikaAutoOptimizer.recordRuntimeFallback(
                        "webview_3d",
                        "3D renderer low-RAM reset — paused briefly to protect game stability."
                    )
                    MikaRuntime.getBrain(appContext).core.notifyExternal3dPause(android.os.SystemClock.elapsedRealtime())
                    destroy3dWindowInternal()
                    _state.update {
                        it.copy(is3dAttached = false, isSubtitleOnlyMode = true, targetFps = 0, measuredFps = 0)
                    }
                    return true
                }
            }
        }

        val boxW = dp(currentSize.widthDp)
        val boxH = dp(currentSize.heightDp) + dp(26)
        val wvLp = LinearLayout.LayoutParams(boxW, dp(currentSize.heightDp))
        root.addView(webView, wvLp)

        val dm = appContext.resources.displayMetrics
        savedX = savedX.coerceIn(0, (dm.widthPixels - boxW).coerceAtLeast(0))
        savedY = savedY.coerceIn(dp(24), (dm.heightPixels - boxH).coerceAtLeast(dp(24)))

        val params = WindowManager.LayoutParams(
            boxW,
            boxH,
            overlayWindowType(),
            buildAvatarWindowFlags(touchLocked),
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = savedX
            y = savedY
        }

        // Smooth drag + 500ms long-press menu detector on Mika's tight body box
        attachDragAndLongPress(root, webView, params)

        runCatching {
            windowManager.addView(root, params)
            avatarContainer = root
            avatarParams = params
            avatarWebView = webView
            badgeView = pill
            webViewReady = false
            modelReady = false
            updateBadgeText()

            val caps = com.mika.gamespace.data.DeviceCapabilities.get(appContext)
            val entryGpu = com.mika.gamespace.data.DeviceCapabilities.isEntryGpuSoc(
                caps.socModel, caps.hardware, caps.socFamily
            )
            val maxDpr = when {
                caps.tier == com.mika.gamespace.data.DeviceTier.ULTRA_LOW -> "1.25"
                caps.tier == com.mika.gamespace.data.DeviceTier.ENTRY || entryGpu -> "1.5"
                else -> "1.75"
            }
            val url = Uri.parse(VIEWER_ASSET_URL).buildUpon()
                .appendQueryParameter("float3d", "1")
                .appendQueryParameter("fps", fps.toString())
                .appendQueryParameter("outfit", currentOutfitIndex.toString())
                .appendQueryParameter("look", currentLookIndex.toString())
                .appendQueryParameter("aa", if (entryGpu) "0" else "1")
                .appendQueryParameter("maxDpr", maxDpr)
                .build()
                .toString()
            webView.onResume()
            webView.resumeTimers()
            webView.loadUrl(url)
        }.onFailure { err ->
            Log.e(TAG, "Failed to attach floating 3D overlay: ${err.message}")
            destroy3dWindowInternal()
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachDragAndLongPress(
        container: View,
        touchTarget: View,
        params: WindowManager.LayoutParams
    ) {
        val touchSlop = ViewConfiguration.get(appContext).scaledTouchSlop
        var downRawX = 0f
        var downRawY = 0f
        var startX = 0
        var startY = 0
        var moved = false
        var longPressed = false

        val longPressRunnable = Runnable {
            if (!moved && !touchLocked) {
                longPressed = true
                onLongPressMenuRequested()
            }
        }

        touchTarget.setOnTouchListener { _, ev ->
            if (touchLocked) return@setOnTouchListener false
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = ev.rawX
                    downRawY = ev.rawY
                    startX = params.x
                    startY = params.y
                    moved = false
                    longPressed = false
                    mainHandler.postDelayed(longPressRunnable, 500L)
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (ev.rawX - downRawX).toInt()
                    val dy = (ev.rawY - downRawY).toInt()
                    if (!moved && (abs(dx) > touchSlop || abs(dy) > touchSlop)) {
                        moved = true
                        mainHandler.removeCallbacks(longPressRunnable)
                    }
                    if (moved) {
                        params.x = startX + dx
                        params.y = startY + dy
                        savedX = params.x
                        savedY = params.y
                        runCatching { windowManager.updateViewLayout(container, params) }
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    mainHandler.removeCallbacks(longPressRunnable)
                    if (!moved && !longPressed) {
                        // Quick tap -> friendly wave reaction
                        triggerAvatarReaction(UltronEngine.AvatarReaction.WAVE)
                    }
                    true
                }
                else -> false
            }
        }
    }

    private fun destroy3dWindowInternal() {
        val wv = avatarWebView
        val container = avatarContainer
        avatarWebView = null
        avatarContainer = null
        avatarParams = null
        badgeView = null
        webViewReady = false
        modelReady = false
        lastBadgeText = ""

        if (wv != null) {
            runCatching { wv.evaluateJavascript("window.__mikaDispose && window.__mikaDispose();", null) }
            runCatching { wv.stopLoading() }
            runCatching { wv.loadUrl("about:blank") }
            runCatching { wv.onPause() }
            runCatching { wv.removeJavascriptInterface("Mika3dHost") }
            runCatching { wv.clearHistory() }
            runCatching { wv.removeAllViews() }
        }
        if (container != null) {
            runCatching { windowManager.removeViewImmediate(container) }
        }
        if (wv != null) {
            runCatching { wv.destroy() }
        }
    }

    // =========================================================================
    // 4. WINDOW 2: COMPACT 1-LINE FADING SUBTITLE BAR (NEVER BLOCKS MINIMAP)
    // =========================================================================

    private fun ensureSubtitleWindowAttached() {
        val curWidthPx = appContext.resources.displayMetrics.widthPixels
        val existing = subtitleView
        val existingLp = subtitleParams
        if (existing != null && existingLp != null) {
            if (curWidthPx != subtitleScreenWidthPx) {
                subtitleScreenWidthPx = curWidthPx
                existingLp.width = (curWidthPx * 0.72f).toInt().coerceAtLeast(dp(220))
                runCatching { windowManager.updateViewLayout(existing, existingLp) }
            }
            return
        }

        val tv = TextView(appContext).apply {
            textSize = 13f
            setTextColor(Color.parseColor("#F1F5F9"))
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            gravity = Gravity.CENTER
            setPadding(dp(14), dp(7), dp(14), dp(7))
            background = GradientDrawable().apply {
                cornerRadius = dp(16).toFloat()
                setColor(Color.argb(228, 17, 19, 24))
                setStroke(dp(1), Color.argb(150, 53, 224, 255))
            }
            visibility = View.GONE
        }

        subtitleScreenWidthPx = curWidthPx
        val maxW = (curWidthPx * 0.72f).toInt().coerceAtLeast(dp(220))
        val params = WindowManager.LayoutParams(
            maxW,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            y = dp(46)
        }

        runCatching {
            windowManager.addView(tv, params)
            subtitleView = tv
            subtitleParams = params
        }.onFailure { err ->
            Log.e(TAG, "Failed to attach subtitle overlay: ${err.message}")
        }
    }

    private fun destroySubtitleWindowInternal() {
        subtitleHideRunnable?.let { mainHandler.removeCallbacks(it) }
        subtitleHideRunnable = null
        subtitleView?.let { tv ->
            runCatching { windowManager.removeViewImmediate(tv) }
        }
        subtitleView = null
        subtitleParams = null
        _state.update { it.copy(activeSubtitle = null) }
    }

    // =========================================================================
    // 5. JS BRIDGE & HELPERS
    // =========================================================================

    private inner class Mika3dJsBridge {
        @JavascriptInterface
        fun onMeasuredFps(fps: Int) {
            val safe = fps.coerceIn(0, 120)
            runOnMain {
                _state.update { it.copy(measuredFps = safe) }
                updateBadgeText()
                onMeasuredFpsChanged?.invoke(safe)
            }
        }

        @JavascriptInterface
        fun onOutfitLoaded(index: Int, name: String) {
            runOnMain {
                currentOutfitIndex = index
                modelReady = true
                _state.update { it.copy(outfitIndex = index, outfitName = name) }
                updateBadgeText()
            }
        }

        @JavascriptInterface
        fun onModelReady(name: String) {
            runOnMain {
                modelReady = true
                _state.update { it.copy(outfitName = name) }
                updateBadgeText()
            }
        }

        @JavascriptInterface
        fun on3dError(msg: String) {
            Log.w(TAG, "Mika 3D JS error: $msg")
        }
    }

    private fun updateBadgeText() {
        val pill = badgeView ?: return
        val s = _state.value
        val fpsText = when {
            !modelReady -> "3D…"
            s.measuredFps > 0 -> "${s.measuredFps}fps"
            else -> "${s.targetFps}fps"
        }
        val tempText = "${s.tempC.toInt()}°"
        val lockIcon = if (s.isTouchLocked) " 🔒" else ""
        val next = "$fpsText • $tempText$lockIcon"
        if (next != lastBadgeText) {
            lastBadgeText = next
            pill.text = next
        }
    }

    private fun buildAvatarWindowFlags(locked: Boolean): Int {
        var flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
        if (locked) {
            flags = flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        }
        return flags
    }

    private fun overlayWindowType(): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
    }

    private fun canDrawOverlays(): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(appContext)
    }

    private fun evalJsSafe(js: String) {
        val wv = avatarWebView ?: return
        if (!webViewReady) return
        runCatching { wv.evaluateJavascript(js, null) }
    }

    private fun dp(value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            appContext.resources.displayMetrics
        ).toInt()
    }

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }
}
