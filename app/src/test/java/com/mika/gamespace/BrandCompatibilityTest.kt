package com.mika.gamespace

import com.mika.gamespace.data.BrandCompatibilityGuide
import com.mika.gamespace.data.DeviceCapabilities
import com.mika.gamespace.data.DeviceTier
import com.mika.gamespace.data.MikaAutoOptimizer
import com.mika.gamespace.data.OemFamily
import com.mika.gamespace.data.SocFamily
import com.mika.gamespace.ultron.UltronEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BrandCompatibilityTest {

    @Test
    fun allMajorBrandsReturnCompleteRestrictedBatteryAndHzGuides() {
        val cases = listOf(
            "OPPO" to OemFamily.OPPO_COLOROS,
            "OnePlus" to OemFamily.ONEPLUS_OXYGENOS,
            "realme" to OemFamily.REALME_UI,
            "Xiaomi" to OemFamily.XIAOMI_HYPEROS,
            "POCO" to OemFamily.XIAOMI_HYPEROS,
            "samsung" to OemFamily.SAMSUNG_ONEUI,
            "vivo" to OemFamily.VIVO_FUNTOUCH_ORIGIN,
            "iQOO" to OemFamily.VIVO_FUNTOUCH_ORIGIN,
            "Infinix" to OemFamily.TRANSSION_XOS_HIOS,
            "TECNO" to OemFamily.TRANSSION_XOS_HIOS,
            "itel" to OemFamily.TRANSSION_XOS_HIOS,
            "HONOR" to OemFamily.HUAWEI_HONOR,
            "Google" to OemFamily.STOCK_OTHER,
            "Lava" to OemFamily.STOCK_OTHER
        )
        for ((mfr, expected) in cases) {
            val guide = BrandCompatibilityGuide.forDevice(mfr, socFamily = SocFamily.MEDIATEK_DIMENSITY)
            assertEquals("Manufacturer '$mfr' should map to $expected", expected, guide.family)
            assertTrue("Restricted steps missing for $mfr", guide.restrictedSettingsSteps.contains("Allow restricted settings"))
            assertTrue("Battery steps missing for $mfr", guide.batteryKeepAliveSteps.isNotBlank())
            assertTrue("Refresh rate steps missing for $mfr", guide.refreshRateSteps.contains("Hz"))
            assertTrue("MediaTek note missing for $mfr", guide.batteryKeepAliveSteps.contains("DuraSpeed"))
        }
    }

    @Test
    fun dimensity6300On120HzOppoPreserves120OptionAndTunesToSmooth60() {
        val profile = MikaAutoOptimizer.computeProfile(
            tier = DeviceTier.HIGH, // 8 GB RAM variant
            totalRamMb = 7800L,
            maxDisplayHz = 120,
            supportsWebView3d = true,
            supportsBlur = true,
            manufacturer = "OPPO",
            socFamily = SocFamily.MEDIATEK_DIMENSITY,
            socModel = "MT6835",
            hardware = "mt6835"
        )
        assertEquals(120, profile.maxStudioFpsOption)
        assertEquals(60, profile.recommendedStudioFps)
        assertEquals(1.75f, profile.recommendedMaxDpr, 0.01f)
        assertTrue(profile.preferLightEffects)
        assertTrue(profile.oemKillRiskHint!!.contains("ColorOS"))
    }

    @Test
    fun studioFpsOptionsAndTargetFpsRespectHighRefreshWhileCappingInGame() {
        assertEquals(listOf(30, 60), DeviceCapabilities.studioFpsOptions(60))
        assertEquals(listOf(30, 60, 90), DeviceCapabilities.studioFpsOptions(90))
        assertEquals(listOf(30, 60, 90, 120), DeviceCapabilities.studioFpsOptions(120))
        assertEquals(listOf(30, 60, 90, 120, 144), DeviceCapabilities.studioFpsOptions(144))

        assertTrue(DeviceCapabilities.isEntryGpuSoc("MT6835", "mt6835", SocFamily.MEDIATEK_DIMENSITY))
        assertFalse(DeviceCapabilities.isEntryGpuSoc("SM8550", "kalama", SocFamily.QUALCOMM_SNAPDRAGON))

        // Studio unlocks 120/144 when cool & healthy; in-game strictly stays <= 20 FPS!
        assertEquals(120, UltronEngine.targetFps(120, 34f, 80, false))
        assertEquals(144, UltronEngine.targetFps(144, 34f, 80, false))
        assertEquals(20, UltronEngine.targetFps(120, 34f, 80, true))
        assertEquals(0, UltronEngine.targetFps(120, 42.5f, 80, true))
    }
}
