package com.mika.gamespace.data

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.view.Display
import android.view.WindowManager
import androidx.webkit.WebViewCompat
import java.util.Locale
import kotlin.math.roundToInt

enum class SocFamily(val label: String) {
    QUALCOMM_SNAPDRAGON("Snapdragon"),
    MEDIATEK_DIMENSITY("Dimensity"),
    MEDIATEK_HELIO("Helio"),
    MEDIATEK_GENERIC("MediaTek"),
    SAMSUNG_EXYNOS("Exynos"),
    GOOGLE_TENSOR("Tensor"),
    UNISOC("Unisoc"),
    HISILICON_KIRIN("Kirin"),
    X86("x86 / Emulator"),
    GENERIC_ARM("ARM SoC")
}

enum class DeviceTier(val label: String) {
    ULTRA_LOW("Ultra-Low"),
    ENTRY("Entry"),
    MID("Mid-Range"),
    HIGH("High-End")
}

/**
 * Runtime hardware, SoC & Android API capability detector so the app adapts cleanly across
 * Android 8.0+ (API 26+) devices of varying SoCs, RAM, screen refresh rates, and OEM ROMs.
 */
data class DeviceInfo(
    val model: String,
    val manufacturer: String,
    val socManufacturer: String,
    val socModel: String,
    val hardware: String,
    val board: String,
    val primaryAbi: String,
    val cpuCores: Int,
    val socFamily: SocFamily,
    val tier: DeviceTier,
    val androidVersion: String,
    val sdkInt: Int,
    val totalRamMb: Long,
    val maxDisplayHz: Int?,
    val supportedRefreshRates: List<Int> = emptyList(),
    val glEsVersion: String,
    val glEsMajor: Int,
    val isLowRamDevice: Boolean,
    val isLowEndDevice: Boolean,
    val hasWebViewPackage: Boolean,
    val hasTtsEngine: Boolean,
    val hasSpeechRecognizer: Boolean,
    val hasVibrator: Boolean,
    val isCallScreeningAvailable: Boolean,
    val isCrossWindowBlurAvailable: Boolean
) {
    val displayLabel: String
        get() = listOf(manufacturer, model)
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString(" ")
            .ifBlank { "Android device" }

    val socLabel: String
        get() = when {
            socModel.isNotBlank() -> {
                val mfr = if (socManufacturer.isNotBlank() &&
                    !socModel.contains(socManufacturer, ignoreCase = true)
                ) "$socManufacturer " else ""
                "$mfr$socModel".trim()
            }
            socFamily != SocFamily.GENERIC_ARM -> socFamily.label
            hardware.isNotBlank() -> hardware
            else -> socFamily.label
        }

    val ramLabel: String
        get() = if (totalRamMb > 0L) {
            val gb = totalRamMb / 1024f
            if (gb >= 1f) String.format(Locale.US, "%.1f GB RAM", gb)
            else "$totalRamMb MB RAM"
        } else {
            "-- RAM"
        }

    val supportsEndCall: Boolean get() = sdkInt >= Build.VERSION_CODES.P            // API 28+
    val supportsDisplayCutout: Boolean get() = sdkInt >= Build.VERSION_CODES.P      // API 28+
    val supportsCallScreeningRole: Boolean get() = sdkInt >= Build.VERSION_CODES.Q  // API 29+
    val supportsThermalStatus: Boolean get() = sdkInt >= Build.VERSION_CODES.Q      // API 29+
    val supportsSettingsPanel: Boolean get() = sdkInt >= Build.VERSION_CODES.Q      // API 29+
    val supportsScopedMediaStore: Boolean get() = sdkInt >= Build.VERSION_CODES.Q   // API 29+
    val supportsThermalHeadroom: Boolean get() = sdkInt >= Build.VERSION_CODES.R    // API 30+
    val supportsBlur: Boolean get() = sdkInt >= Build.VERSION_CODES.S               // API 31+
    val supportsPostNotifications: Boolean get() = sdkInt >= Build.VERSION_CODES.TIRAMISU // API 33+
    val supportsRestrictedSettings: Boolean get() = sdkInt >= Build.VERSION_CODES.TIRAMISU // API 33+
    val supportsWebView3d: Boolean get() = hasWebViewPackage && glEsMajor >= 2
}

object DeviceCapabilities {
    private const val LOW_END_RAM_THRESHOLD_MB = 4400L

    @Volatile
    private var cached: DeviceInfo? = null

    fun get(context: Context): DeviceInfo {
        cached?.let { return it }
        val appContext = context.applicationContext
        val am = appContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        val hasMem = if (am != null) runCatching { am.getMemoryInfo(memInfo); true }.getOrDefault(false) else false
        val totalRamMb = if (hasMem) memInfo.totalMem / (1024L * 1024L) else 0L
        val isLowRam = if (am != null) runCatching { am.isLowRamDevice }.getOrDefault(false) else false

        val socMfr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { Build.SOC_MANUFACTURER.orEmpty().trim() }.getOrDefault("")
        } else ""
        val socMod = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { Build.SOC_MODEL.orEmpty().trim() }.getOrDefault("")
        } else ""
        val hardware = Build.HARDWARE.orEmpty().trim()
        val board = Build.BOARD.orEmpty().trim()
        val primaryAbi = Build.SUPPORTED_ABIS?.firstOrNull().orEmpty()
        val cpuCores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)

        val socFamily = classifySocFamily(socMfr, socMod, hardware, board, primaryAbi)
        val tier = classifyDeviceTier(totalRamMb, cpuCores, isLowRam, primaryAbi, socFamily, socMod)
        val isLowEnd = isLowRam || tier == DeviceTier.ULTRA_LOW || tier == DeviceTier.ENTRY ||
            (totalRamMb in 1L..LOW_END_RAM_THRESHOLD_MB)

        val cfgInfo = am?.let { runCatching { it.deviceConfigurationInfo }.getOrNull() }
        val glEsMajor = cfgInfo?.reqGlEsVersion?.let { it shr 16 } ?: 2
        val glEsVersion = cfgInfo?.glEsVersion?.takeIf { it.isNotBlank() } ?: "$glEsMajor.0"

        val supportedRates = readSupportedRefreshRates(appContext)
        val maxDisplayHz = supportedRates.maxOrNull() ?: readMaxDisplayHz(appContext)
        val hasWebView = runCatching { WebViewCompat.getCurrentWebViewPackage(appContext) != null }.getOrDefault(true)
        val hasTts = queryTtsAvailable(appContext)
        val hasSpeech = runCatching { SpeechRecognizer.isRecognitionAvailable(appContext) }.getOrDefault(false)
        val hasVibrator = checkHasVibrator(appContext)
        val callRoleAvailable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                val rm = appContext.getSystemService(Context.ROLE_SERVICE) as? android.app.role.RoleManager
                rm?.isRoleAvailable(android.app.role.RoleManager.ROLE_CALL_SCREENING) == true
            }.getOrDefault(false)
        } else false
        val blurEnabled = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                val wm = appContext.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
                wm?.isCrossWindowBlurEnabled == true
            }.getOrDefault(false)
        } else false

        return DeviceInfo(
            model = Build.MODEL.orEmpty().trim(),
            manufacturer = Build.MANUFACTURER.orEmpty().trim().replaceFirstChar { it.uppercase() },
            socManufacturer = socMfr,
            socModel = socMod,
            hardware = hardware,
            board = board,
            primaryAbi = primaryAbi,
            cpuCores = cpuCores,
            socFamily = socFamily,
            tier = tier,
            androidVersion = Build.VERSION.RELEASE.orEmpty().ifBlank { "API ${Build.VERSION.SDK_INT}" },
            sdkInt = Build.VERSION.SDK_INT,
            totalRamMb = totalRamMb,
            maxDisplayHz = maxDisplayHz,
            supportedRefreshRates = supportedRates,
            glEsVersion = glEsVersion,
            glEsMajor = glEsMajor,
            isLowRamDevice = isLowRam,
            isLowEndDevice = isLowEnd,
            hasWebViewPackage = hasWebView,
            hasTtsEngine = hasTts,
            hasSpeechRecognizer = hasSpeech,
            hasVibrator = hasVibrator,
            isCallScreeningAvailable = callRoleAvailable,
            isCrossWindowBlurAvailable = blurEnabled
        ).also { cached = it }
    }

    /** Pure JVM-testable SoC family classifier covering major Android chip vendors. */
    fun classifySocFamily(
        socManufacturer: String,
        socModel: String,
        hardware: String,
        board: String,
        primaryAbi: String
    ): SocFamily {
        val blob = listOf(socManufacturer, socModel, hardware, board).joinToString(" ").lowercase(Locale.ROOT)
        val abi = primaryAbi.lowercase(Locale.ROOT)
        return when {
            "x86" in abi || "ranchu" in blob || "goldfish" in blob || "cuttlefish" in blob -> SocFamily.X86
            "tensor" in blob || "gs101" in blob || "gs201" in blob || "zuma" in blob || "tokay" in blob -> SocFamily.GOOGLE_TENSOR
            "qualcomm" in blob || "qcom" in blob || "qti" in blob || "snapdragon" in blob ||
                Regex("""\b(sm|sdm|msm|apq)\d{3,4}\b""").containsMatchIn(blob) -> SocFamily.QUALCOMM_SNAPDRAGON
            "dimensity" in blob || Regex("""\bmt68\d{2}\b|\bmt69\d{2}\b""").containsMatchIn(blob) -> SocFamily.MEDIATEK_DIMENSITY
            "helio" in blob || Regex("""\bmt67\d{2}\b|\bmt65\d{2}\b""").containsMatchIn(blob) -> SocFamily.MEDIATEK_HELIO
            "mediatek" in blob || Regex("""\bmt\d{4}\b""").containsMatchIn(blob) -> SocFamily.MEDIATEK_GENERIC
            "exynos" in blob || "s5e" in blob || "universal" in blob && "samsung" in blob -> SocFamily.SAMSUNG_EXYNOS
            "unisoc" in blob || "spreadtrum" in blob || "ums" in blob || Regex("""\bt\d{3}\b|\bsc98\d{2}\b""").containsMatchIn(blob) -> SocFamily.UNISOC
            "kirin" in blob || "hisilicon" in blob || "hi36" in blob || "hi62" in blob -> SocFamily.HISILICON_KIRIN
            else -> SocFamily.GENERIC_ARM
        }
    }

    /** Pure JVM-testable device tier classifier using RAM, CPU cores, ABI, and SoC cues. */
    fun classifyDeviceTier(
        totalRamMb: Long,
        cpuCores: Int,
        isLowRamDevice: Boolean,
        primaryAbi: String,
        socFamily: SocFamily,
        socModel: String
    ): DeviceTier {
        if (isLowRamDevice || (totalRamMb in 1L..3200L) || cpuCores <= 4) {
            return DeviceTier.ULTRA_LOW
        }
        val is32BitOnly = primaryAbi.isNotBlank() && !primaryAbi.contains("64")
        if (is32BitOnly || (totalRamMb in 3201L..4400L)) {
            return DeviceTier.ENTRY
        }
        val modelLow = socModel.lowercase(Locale.ROOT)
        val clearlyFlagship = Regex("""(sm8[3-9]\d{2}|mt69\d{2}|dimensity\s*9\d{3}|tensor\s*g[2-9]|exynos\s*2[2-9]\d{2})""")
            .containsMatchIn(modelLow)
        if ((totalRamMb >= 7000L && cpuCores >= 8) || (clearlyFlagship && totalRamMb >= 5500L)) {
            return DeviceTier.HIGH
        }
        if (socFamily == SocFamily.UNISOC && totalRamMb < 5500L) {
            return DeviceTier.ENTRY
        }
        return DeviceTier.MID
    }

    /**
     * Identifies budget/entry GPUs (e.g., Mali-G57 MC2 in Dimensity 6300 / MT6835, Dimensity 700 / MT6833,
     * Helio G85-G99, Snapdragon 4 Gen 2 / 680 / 695, Unisoc) that often pair with 6–8 GB RAM yet cannot
     * sustain 90–120 FPS WebGL VRM rendering at 2.5x DPR.
     */
    fun isEntryGpuSoc(socModel: String, hardware: String = "", socFamily: SocFamily = SocFamily.GENERIC_ARM): Boolean {
        val blob = "$socModel $hardware".lowercase(Locale.ROOT)
        if (socFamily == SocFamily.UNISOC || socFamily == SocFamily.MEDIATEK_HELIO) return true
        return Regex(
            """\b(mt6833|mt6835|mt6853|mt6855|mt6768|mt6769|mt6789|""" +
                """dimensity\s*(6020|6080|6100|6300|700|7020|7025|810)|""" +
                """helio\s*(g|p|a)\d+|""" +
                """sm4250|sm4350|sm4450|sm6115|sm6225|sm6375|snapdragon\s*(4\s*gen|680|685|695)|""" +
                """ums\d+|t[367]\d{2}|sc98\d{2})\b"""
        ).containsMatchIn(blob)
    }

    /** Computes honest Studio FPS selector options based on the phone's real display max Hz. */
    fun studioFpsOptions(maxDisplayHz: Int?): List<Int> {
        val hz = maxDisplayHz ?: 90
        return buildList {
            add(30)
            add(60)
            if (hz >= 88) add(90)
            if (hz >= 118) add(120)
            if (hz >= 142) add(144)
        }
    }

    private fun readSupportedRefreshRates(context: Context): List<Int> {
        return runCatching {
            val wm = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return emptyList()
            @Suppress("DEPRECATION")
            val display: Display = wm.defaultDisplay ?: return emptyList()
            val modes = display.supportedModes ?: return emptyList()
            val curW = display.mode?.physicalWidth ?: 0
            val curH = display.mode?.physicalHeight ?: 0
            val matching = if (curW > 0 && curH > 0) {
                modes.filter { it.physicalWidth == curW && it.physicalHeight == curH }.ifEmpty { modes.toList() }
            } else {
                modes.toList()
            }
            matching
                .map { it.refreshRate.roundToInt() }
                .filter { it in 24..500 }
                .distinct()
                .sorted()
        }.getOrDefault(emptyList())
    }

    private fun readMaxDisplayHz(context: Context): Int? {
        return runCatching {
            val wm = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return null
            @Suppress("DEPRECATION")
            val display: Display = wm.defaultDisplay ?: return null
            val maxSupported = display.supportedModes?.maxOfOrNull { it.refreshRate }
            val hz = maxSupported ?: display.refreshRate
            if (hz > 10f && hz < 500f) hz.roundToInt() else null
        }.getOrNull()
    }

    private fun queryTtsAvailable(context: Context): Boolean {
        return runCatching {
            val intent = Intent(TextToSpeech.Engine.INTENT_ACTION_TTS_SERVICE)
            val pm = context.packageManager
            val list = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentServices(intent, PackageManager.ResolveInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentServices(intent, 0)
            }
            list.isNotEmpty()
        }.getOrDefault(false)
    }

    private fun checkHasVibrator(context: Context): Boolean {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator?.hasVibrator() == true
            } else {
                @Suppress("DEPRECATION")
                val v = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                v?.hasVibrator() == true
            }
        }.getOrDefault(false)
    }
}
