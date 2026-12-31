package com.mika.gamespace

import com.mika.gamespace.data.DeviceCapabilities
import com.mika.gamespace.data.DeviceTier
import com.mika.gamespace.data.MikaAutoOptimizer
import com.mika.gamespace.data.SocFamily
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceAutoOptimizerTest {

    @Test
    fun classifiesMajorAndroidSocFamilies() {
        assertEquals(
            SocFamily.QUALCOMM_SNAPDRAGON,
            DeviceCapabilities.classifySocFamily("QTI", "SM8550", "qcom", "kalama", "arm64-v8a")
        )
        assertEquals(
            SocFamily.MEDIATEK_DIMENSITY,
            DeviceCapabilities.classifySocFamily("MediaTek", "MT6833V", "mt6833", "", "arm64-v8a")
        )
        assertEquals(
            SocFamily.MEDIATEK_HELIO,
            DeviceCapabilities.classifySocFamily("MediaTek", "MT6769Z", "mt6768", "", "arm64-v8a")
        )
        assertEquals(
            SocFamily.SAMSUNG_EXYNOS,
            DeviceCapabilities.classifySocFamily("Samsung", "s5e8835", "exynos", "", "arm64-v8a")
        )
        assertEquals(
            SocFamily.GOOGLE_TENSOR,
            DeviceCapabilities.classifySocFamily("Google", "Tensor G3", "zuma", "", "arm64-v8a")
        )
        assertEquals(
            SocFamily.UNISOC,
            DeviceCapabilities.classifySocFamily("UNISOC", "T606", "ums9230", "", "arm64-v8a")
        )
        assertEquals(
            SocFamily.HISILICON_KIRIN,
            DeviceCapabilities.classifySocFamily("HiSilicon", "Kirin 990", "hi3690", "", "arm64-v8a")
        )
        assertEquals(
            SocFamily.X86,
            DeviceCapabilities.classifySocFamily("", "", "ranchu", "goldfish", "x86_64")
        )
    }

    @Test
    fun classifiesDeviceTiersAccurately() {
        assertEquals(
            DeviceTier.ULTRA_LOW,
            DeviceCapabilities.classifyDeviceTier(2800L, 4, false, "armeabi-v7a", SocFamily.UNISOC, "T310")
        )
        assertEquals(
            DeviceTier.ENTRY,
            DeviceCapabilities.classifyDeviceTier(3900L, 8, false, "arm64-v8a", SocFamily.MEDIATEK_DIMENSITY, "MT6833")
        )
        assertEquals(
            DeviceTier.MID,
            DeviceCapabilities.classifyDeviceTier(5800L, 8, false, "arm64-v8a", SocFamily.QUALCOMM_SNAPDRAGON, "SM6375")
        )
        assertEquals(
            DeviceTier.HIGH,
            DeviceCapabilities.classifyDeviceTier(11200L, 8, false, "arm64-v8a", SocFamily.QUALCOMM_SNAPDRAGON, "SM8550")
        )
    }

    @Test
    fun optimizationProfileAdaptsByTierAndPreservesOemHints() {
        val low = MikaAutoOptimizer.computeProfile(
            tier = DeviceTier.ULTRA_LOW,
            totalRamMb = 1700L,
            maxDisplayHz = 60,
            supportsWebView3d = true,
            supportsBlur = false,
            manufacturer = "Xiaomi",
            socFamily = SocFamily.UNISOC
        )
        assertFalse(low.default3dEnabled)
        assertFalse(low.enableDualOcr)
        assertEquals(30, low.recommendedStudioFps)
        assertEquals(24, low.recordFps)
        assertNotNull(low.oemKillRiskHint)

        val high = MikaAutoOptimizer.computeProfile(
            tier = DeviceTier.HIGH,
            totalRamMb = 11200L,
            maxDisplayHz = 120,
            supportsWebView3d = true,
            supportsBlur = true,
            manufacturer = "OnePlus",
            socFamily = SocFamily.QUALCOMM_SNAPDRAGON
        )
        assertTrue(high.default3dEnabled)
        assertTrue(high.enableDualOcr)
        assertEquals(90, high.recommendedStudioFps)
        assertEquals(30, high.recordFps)
        assertTrue(high.recordBitrateBps > low.recordBitrateBps)
        assertTrue(high.ocrMaxLongEdge > low.ocrMaxLongEdge)
        assertNotNull(high.oemKillRiskHint)
    }
}
