package com.mika.gamespace.data

import android.content.Context
import androidx.compose.runtime.Immutable
import com.mika.gamespace.mika.MikaMemoryStore
import com.mika.gamespace.mika.MikaVoiceProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.Locale

enum class FeatureStatus {
    OK,
    OPTIMIZED,
    FALLBACK
}

@Immutable
data class FeatureCheck(
    val key: String,
    val label: String,
    val status: FeatureStatus,
    val detail: String
)

@Immutable
data class OptimizationProfile(
    val tier: DeviceTier,
    val recommendedStudioFps: Int,
    val default3dEnabled: Boolean,
    val ocrMaxLongEdge: Int,
    val ocrMinIntervalMs: Long,
    val enableDualOcr: Boolean,
    val recordMaxLongEdge: Int,
    val recordBitrateBps: Int,
    val recordFps: Int,
    val recommendedWarnTempC: Int,
    val recommendedStrongWarnTempC: Int,
    val preferLightEffects: Boolean,
    val oemKillRiskHint: String?
)

@Immutable
data class AutoOptimizeReport(
    val device: DeviceInfo,
    val profile: OptimizationProfile,
    val checks: List<FeatureCheck>,
    val runtimeFallbacks: Map<String, String>,
    val lastSummary: String
)

/**
 * Mika AI Device Auto-Optimizer.
 * - Detects SoC family, RAM tier, display max Hz, and real Android API / hardware availability.
 * - Never removes any feature: when a capability is missing or fails at runtime, records a real
 *   fallback and tunes Mika's OWN settings (3D FPS, OCR size/interval, recording bitrate/res,
 *   heat alert thresholds, voice/UI fallbacks) so every phone stays smooth & crash-free.
 * - Never claims to boost/overclock CPU/GPU speed.
 */
object MikaAutoOptimizer {

    private const val PREFS_NAME = "mika_auto_optimizer_prefs"
    private const val KEY_INITIAL_RUN = "initial_auto_opt_done"

    private val _runtimeFallbacks = MutableStateFlow<Map<String, String>>(emptyMap())
    val runtimeFallbacks: StateFlow<Map<String, String>> = _runtimeFallbacks.asStateFlow()

    private val _lastSummary = MutableStateFlow<String?>(null)
    val lastSummary: StateFlow<String?> = _lastSummary.asStateFlow()

    @Volatile
    private var cachedProfile: OptimizationProfile? = null

    fun computeProfile(
        tier: DeviceTier,
        totalRamMb: Long,
        maxDisplayHz: Int?,
        supportsWebView3d: Boolean,
        supportsBlur: Boolean,
        manufacturer: String,
        socFamily: SocFamily
    ): OptimizationProfile {
        val displayCap = when {
            maxDisplayHz != null && maxDisplayHz >= 90 -> 90
            maxDisplayHz != null && maxDisplayHz >= 60 -> 60
            else -> 60
        }
        val mfrLow = manufacturer.lowercase(Locale.ROOT)
        val oemHint = when {
            mfrLow.contains("xiaomi") || mfrLow.contains("redmi") || mfrLow.contains("poco") ->
                "MIUI/HyperOS aggressive battery kill kar sakta hai — App battery saver > No restrictions choose karo."
            mfrLow.contains("oppo") || mfrLow.contains("realme") || mfrLow.contains("oneplus") ->
                "ColorOS/RealmeUI/OxygenOS mein Auto-launch aur Background activity Allow rakho."
            mfrLow.contains("vivo") || mfrLow.contains("iqoo") ->
                "Funtouch/OriginOS mein High background power usage allow rakho taaki side bar na ruke."
            mfrLow.contains("samsung") ->
                "OneUI mein Battery > Unrestricted set karo aur app ko Deep sleeping list se hatao."
            mfrLow.contains("infinix") || mfrLow.contains("tecno") || mfrLow.contains("itel") ->
                "HiOS/XOS Phone Master mein auto-start allow rakho taaki overlay service active rahe."
            mfrLow.contains("huawei") || mfrLow.contains("honor") ->
                "EMUI/MagicOS App launch > Manage manually enable karke background run ON rakho."
            socFamily == SocFamily.MEDIATEK_DIMENSITY || socFamily == SocFamily.MEDIATEK_HELIO || socFamily == SocFamily.MEDIATEK_GENERIC ->
                "Kuch MediaTek phones par DuraSpeed background service pause kar sakta hai — Battery Unrestricted rakho."
            else -> null
        }

        val allowDualOcr = totalRamMb <= 0L || totalRamMb >= 1900L

        return when (tier) {
            DeviceTier.ULTRA_LOW -> OptimizationProfile(
                tier = tier,
                recommendedStudioFps = 30,
                default3dEnabled = false,
                ocrMaxLongEdge = 640,
                ocrMinIntervalMs = 2_400L,
                enableDualOcr = allowDualOcr,
                recordMaxLongEdge = 960,
                recordBitrateBps = 3_000_000,
                recordFps = 24,
                recommendedWarnTempC = 40,
                recommendedStrongWarnTempC = 43,
                preferLightEffects = true,
                oemKillRiskHint = oemHint
            )
            DeviceTier.ENTRY -> OptimizationProfile(
                tier = tier,
                recommendedStudioFps = 30,
                default3dEnabled = false,
                ocrMaxLongEdge = 720,
                ocrMinIntervalMs = 1_800L,
                enableDualOcr = allowDualOcr,
                recordMaxLongEdge = 1_024,
                recordBitrateBps = 4_000_000,
                recordFps = 30,
                recommendedWarnTempC = 41,
                recommendedStrongWarnTempC = 44,
                preferLightEffects = true,
                oemKillRiskHint = oemHint
            )
            DeviceTier.MID -> OptimizationProfile(
                tier = tier,
                recommendedStudioFps = if (supportsWebView3d) minOf(60, displayCap) else 30,
                default3dEnabled = supportsWebView3d,
                ocrMaxLongEdge = 960,
                ocrMinIntervalMs = 1_400L,
                enableDualOcr = true,
                recordMaxLongEdge = 1_280,
                recordBitrateBps = 5_000_000,
                recordFps = 30,
                recommendedWarnTempC = 42,
                recommendedStrongWarnTempC = 45,
                preferLightEffects = !supportsBlur,
                oemKillRiskHint = oemHint
            )
            DeviceTier.HIGH -> OptimizationProfile(
                tier = tier,
                recommendedStudioFps = if (supportsWebView3d) displayCap else 30,
                default3dEnabled = supportsWebView3d,
                ocrMaxLongEdge = 1_280,
                ocrMinIntervalMs = 1_200L,
                enableDualOcr = true,
                recordMaxLongEdge = 1_280,
                recordBitrateBps = 6_500_000,
                recordFps = 30,
                recommendedWarnTempC = 43,
                recommendedStrongWarnTempC = 46,
                preferLightEffects = false,
                oemKillRiskHint = oemHint
            )
        }
    }

    fun profile(context: Context): OptimizationProfile {
        cachedProfile?.let { return it }
        val info = DeviceCapabilities.get(context)
        return computeProfile(
            tier = info.tier,
            totalRamMb = info.totalRamMb,
            maxDisplayHz = info.maxDisplayHz,
            supportsWebView3d = info.supportsWebView3d,
            supportsBlur = info.isCrossWindowBlurAvailable,
            manufacturer = info.manufacturer,
            socFamily = info.socFamily
        ).also { cachedProfile = it }
    }

    /** Records a real runtime failure so Mika adapts & surfaces it transparently. */
    fun recordRuntimeFallback(featureKey: String, reason: String) {
        _runtimeFallbacks.update { cur ->
            cur + (featureKey to reason.take(120))
        }
    }

    fun clearRuntimeFallbacks() {
        _runtimeFallbacks.value = emptyMap()
    }

    /** Fast, non-blocking startup pass: applies safe one-time defaults without overwriting user tweaks. */
    fun ensureInitialDefaults(context: Context) {
        val appContext = context.applicationContext
        val info = DeviceCapabilities.get(appContext)
        val prof = profile(appContext)
        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(KEY_INITIAL_RUN, false)) {
            prefs.edit().putBoolean(KEY_INITIAL_RUN, true).apply()
            val mem = MikaMemoryStore.get(appContext)
            mem.setStudioFps(prof.recommendedStudioFps)
            if (!prof.default3dEnabled) {
                mem.setFloating3dEnabled(false)
            }
            if (!info.hasTtsEngine && mem.state.value.voiceProvider == MikaVoiceProvider.DEVICE) {
                recordRuntimeFallback("tts", "Device TTS engine not installed — cloud TTS or text replies active.")
            }
            if (!info.supportsWebView3d) {
                recordRuntimeFallback("webview_3d", "WebView / GLES 2.0 missing — voice & text mode active.")
            }
            if (!info.hasSpeechRecognizer) {
                recordRuntimeFallback("speech_mic", "Speech service missing — text command box active.")
            }
            val repo = GameSpaceRepository.get(appContext)
            repo.setTempThresholds(prof.recommendedWarnTempC, prof.recommendedStrongWarnTempC)
            _lastSummary.value = buildSummaryText(info, prof, _runtimeFallbacks.value)
        }
    }

    /**
     * Explicit "Mika Auto-Optimize" action (button or voice command).
     * Never removes any feature; only adjusts safe app settings to match the detected SoC/RAM/API.
     */
    fun applyAutoOptimize(context: Context): AutoOptimizeReport {
        val appContext = context.applicationContext
        val info = DeviceCapabilities.get(appContext)
        val prof = profile(appContext)
        val repo = GameSpaceRepository.get(appContext)
        val mem = MikaMemoryStore.get(appContext)

        mem.setStudioFps(prof.recommendedStudioFps)
        if (!prof.default3dEnabled) {
            mem.setFloating3dEnabled(false)
        }
        repo.setTempThresholds(prof.recommendedWarnTempC, prof.recommendedStrongWarnTempC)

        val fallbacks = _runtimeFallbacks.value
        val summary = buildSummaryText(info, prof, fallbacks)
        _lastSummary.value = summary
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_INITIAL_RUN, true).apply()

        return buildReport(appContext)
    }

    fun buildReport(context: Context): AutoOptimizeReport {
        val info = DeviceCapabilities.get(context)
        val prof = profile(context)
        val fallbacks = _runtimeFallbacks.value
        val checks = buildList {
            add(
                FeatureCheck(
                    key = "webview_3d",
                    label = "3D Mika (WebView + GLES ${info.glEsVersion})",
                    status = when {
                        !info.supportsWebView3d || fallbacks.containsKey("webview_3d") -> FeatureStatus.FALLBACK
                        !prof.default3dEnabled -> FeatureStatus.OPTIMIZED
                        else -> FeatureStatus.OK
                    },
                    detail = when {
                        fallbacks.containsKey("webview_3d") -> fallbacks["webview_3d"] ?: "Fallback active"
                        !info.supportsWebView3d -> "WebView unavailable — voice/text fallback active"
                        !prof.default3dEnabled -> "Paused by default for smooth gaming (${prof.recommendedStudioFps} FPS cap on manual load)"
                        else -> "Ready (${prof.recommendedStudioFps} FPS Studio, ≤20 FPS in-game)"
                    }
                )
            )
            add(
                FeatureCheck(
                    key = "ocr",
                    label = "Screen Watcher OCR",
                    status = when {
                        fallbacks.containsKey("ocr") -> FeatureStatus.FALLBACK
                        !prof.enableDualOcr -> FeatureStatus.OPTIMIZED
                        else -> FeatureStatus.OK
                    },
                    detail = when {
                        fallbacks.containsKey("ocr") -> fallbacks["ocr"] ?: "OCR fallback active"
                        !prof.enableDualOcr -> "Latin-only mode (${prof.ocrMaxLongEdge}px / ${prof.ocrMinIntervalMs}ms) to avoid OOM"
                        else -> "Bilingual ${prof.ocrMaxLongEdge}px • ${prof.ocrMinIntervalMs}ms interval"
                    }
                )
            )
            add(
                FeatureCheck(
                    key = "video_encoder",
                    label = "Screen Recording Encoder",
                    status = if (fallbacks.containsKey("video_encoder")) FeatureStatus.FALLBACK else FeatureStatus.OPTIMIZED,
                    detail = fallbacks["video_encoder"]
                        ?: "Auto-tuned ${prof.recordMaxLongEdge}px • ${prof.recordFps} FPS • ${prof.recordBitrateBps / 1_000_000f} Mbps"
                )
            )
            add(
                FeatureCheck(
                    key = "tts",
                    label = "Voice Output (TTS)",
                    status = if (info.hasTtsEngine && !fallbacks.containsKey("tts")) FeatureStatus.OK else FeatureStatus.FALLBACK,
                    detail = fallbacks["tts"] ?: if (info.hasTtsEngine) "Phone TTS ready (+ optional cloud TTS)" else "No local TTS engine — use cloud TTS or subtitles"
                )
            )
            add(
                FeatureCheck(
                    key = "speech_mic",
                    label = "Voice Input (Mic)",
                    status = if (info.hasSpeechRecognizer) FeatureStatus.OK else FeatureStatus.FALLBACK,
                    detail = if (info.hasSpeechRecognizer) "SpeechRecognizer available" else "Unavailable — text command input still works"
                )
            )
            add(
                FeatureCheck(
                    key = "thermal",
                    label = "Thermal Sensors",
                    status = if (info.supportsThermalStatus) FeatureStatus.OK else FeatureStatus.OPTIMIZED,
                    detail = when {
                        info.supportsThermalHeadroom -> "Status + headroom API active"
                        info.supportsThermalStatus -> "Thermal status active (headroom needs Android 11+)"
                        else -> "Battery temp sensor active (thermal status needs Android 10+)"
                    }
                )
            )
            add(
                FeatureCheck(
                    key = "calls",
                    label = "Call Silencer / Reject",
                    status = when {
                        info.supportsCallScreeningRole && info.isCallScreeningAvailable -> FeatureStatus.OK
                        info.supportsEndCall -> FeatureStatus.OPTIMIZED
                        else -> FeatureStatus.FALLBACK
                    },
                    detail = when {
                        info.supportsCallScreeningRole && info.isCallScreeningAvailable -> "Screening role + direct Accept/Reject supported"
                        info.supportsEndCall -> "Direct Accept/Reject supported (screening role N/A)"
                        else -> "Accept supported; Reject opens dialer (needs Android 9+)"
                    }
                )
            )
            add(
                FeatureCheck(
                    key = "blur",
                    label = "UI Effects / Blur",
                    status = if (info.isCrossWindowBlurAvailable && !prof.preferLightEffects) FeatureStatus.OK else FeatureStatus.OPTIMIZED,
                    detail = if (info.isCrossWindowBlurAvailable && !prof.preferLightEffects) {
                        "Hardware blur enabled"
                    } else {
                        "Crisp translucent fallback (0 GPU blur cost)"
                    }
                )
            )
        }
        val summary = _lastSummary.value ?: buildSummaryText(info, prof, fallbacks)
        return AutoOptimizeReport(info, prof, checks, fallbacks, summary)
    }

    private fun buildSummaryText(
        info: DeviceInfo,
        prof: OptimizationProfile,
        fallbacks: Map<String, String>
    ): String {
        val fbCount = fallbacks.size
        val fbPart = if (fbCount > 0) " • $fbCount fallback active" else " • sab core checks ready"
        return "${info.socLabel} (${prof.tier.label}, ${info.ramLabel}): " +
            "3D ${if (prof.default3dEnabled) "${prof.recommendedStudioFps}fps" else "default OFF"}, " +
            "OCR ${prof.ocrMaxLongEdge}px/${prof.ocrMinIntervalMs}ms, " +
            "Rec ${prof.recordMaxLongEdge}px@${prof.recordFps}fps, " +
            "Heat ${prof.recommendedWarnTempC}°/${prof.recommendedStrongWarnTempC}°C$fbPart."
    }
}
