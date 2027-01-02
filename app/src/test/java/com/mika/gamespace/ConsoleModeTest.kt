package com.mika.gamespace

import android.content.pm.ApplicationInfo
import com.mika.gamespace.data.DeviceTier
import com.mika.gamespace.data.GameAutoDetector
import com.mika.gamespace.data.GraphicsGuideCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConsoleModeTest {

    @Test
    fun autoDetectorIdentifiesGamesAndRejectsSystemAndSelf() {
        assertTrue(GameAutoDetector.isLikelyGame("com.dts.freefiremax", ApplicationInfo.CATEGORY_UNDEFINED, false))
        assertTrue(GameAutoDetector.isLikelyGame("com.pubg.imobile", ApplicationInfo.CATEGORY_UNDEFINED, false))
        assertTrue(GameAutoDetector.isLikelyGame("com.tencent.ig", ApplicationInfo.CATEGORY_UNDEFINED, false))
        assertTrue(GameAutoDetector.isLikelyGame("com.activision.callofduty.shooter", ApplicationInfo.CATEGORY_UNDEFINED, false))
        assertTrue(GameAutoDetector.isLikelyGame("com.mihoyo.genshinimpact", ApplicationInfo.CATEGORY_UNDEFINED, false))
        assertTrue(GameAutoDetector.isLikelyGame("com.supercell.clashroyale", ApplicationInfo.CATEGORY_UNDEFINED, false))
        assertTrue(GameAutoDetector.isLikelyGame("com.unknown.indie", ApplicationInfo.CATEGORY_GAME, false))
        assertTrue(GameAutoDetector.isLikelyGame("com.legacy.apk", ApplicationInfo.CATEGORY_UNDEFINED, true))

        assertFalse(GameAutoDetector.isLikelyGame("com.android.settings", ApplicationInfo.CATEGORY_UNDEFINED, false))
        assertFalse(GameAutoDetector.isLikelyGame("com.google.android.youtube", ApplicationInfo.CATEGORY_VIDEO, false))
        assertFalse(GameAutoDetector.isLikelyGame("com.mika.gamespace", ApplicationInfo.CATEGORY_GAME, true))
        assertFalse(GameAutoDetector.isLikelyGame("com.mika.gamespace.console", ApplicationInfo.CATEGORY_GAME, true))
    }

    @Test
    fun graphicsGuideMatchesOgDeviceTiers() {
        val bgmiEntry = GraphicsGuideCatalog.guideFor("com.pubg.imobile", "BGMI", DeviceTier.ENTRY)
        assertEquals("BGMI", bgmiEntry.gameFamily)
        assertTrue(bgmiEntry.quality.contains("Smooth"))

        val ffHigh = GraphicsGuideCatalog.guideFor("com.dts.freefiremax", "Free Fire MAX", DeviceTier.HIGH)
        assertEquals("Free Fire / MAX", ffHigh.gameFamily)

        val genshinMid = GraphicsGuideCatalog.guideFor("com.mihoyo.genshinimpact", "Genshin Impact", DeviceTier.MID)
        assertEquals("Open World RPG", genshinMid.gameFamily)

        val bgmiSens = GraphicsGuideCatalog.defaultSensitivity("com.pubg.imobile", "BGMI")
        assertEquals("300", bgmiSens.gyro)
    }

    @Test
    fun parseSensValueHandlesLegacyTextAndBounds() {
        assertEquals(95, GraphicsGuideCatalog.parseSensValue("95", 200, 50))
        assertEquals(95, GraphicsGuideCatalog.parseSensValue("95 - 105", 200, 50))
        assertEquals(50, GraphicsGuideCatalog.parseSensValue("--", 200, 50))
        assertEquals(200, GraphicsGuideCatalog.parseSensValue("999", 200, 50))
        assertEquals(400, GraphicsGuideCatalog.parseSensValue("450", 400, 0))
    }

    @Test
    fun screenFilterMathCapsAlphaAndCompositesCleanly() {
        val off = com.mika.gamespace.overlay.ScreenFilterMath.computeArgb(
            com.mika.gamespace.data.ScreenFilterPreset.OFF, 0.35f, 0f
        )
        assertEquals(0, off)

        val dimOnly = com.mika.gamespace.overlay.ScreenFilterMath.computeArgb(
            com.mika.gamespace.data.ScreenFilterPreset.OFF, 0f, 0.25f
        )
        val dimAlpha = (dimOnly ushr 24) and 0xFF
        assertTrue(dimAlpha in 60..68)
        assertEquals(0, dimOnly and 0x00FFFFFF)

        val capped = com.mika.gamespace.overlay.ScreenFilterMath.computeArgb(
            com.mika.gamespace.data.ScreenFilterPreset.WARM, 0.99f, 0.99f
        )
        val cappedAlpha = (capped ushr 24) and 0xFF
        // Max combined opacity: 0.40 + 0.40 * 0.60 = 0.64 (~163/255), never blacks out screen.
        assertTrue(cappedAlpha in 158..168)
    }

    @Test
    fun screenFilterPresetCyclesAndConfigActiveCheck() {
        val presets = com.mika.gamespace.data.ScreenFilterPreset.entries
        var cur = com.mika.gamespace.data.ScreenFilterPreset.OFF
        presets.forEachIndexed { idx, expected ->
            assertEquals(expected, cur)
            cur = cur.next()
        }
        assertEquals(com.mika.gamespace.data.ScreenFilterPreset.OFF, cur)

        val inactive = com.mika.gamespace.data.ScreenFilterConfig(
            com.mika.gamespace.data.ScreenFilterPreset.OFF, 0.25f, 0f
        )
        assertFalse(inactive.isActive)

        val dimActive = com.mika.gamespace.data.ScreenFilterConfig(
            com.mika.gamespace.data.ScreenFilterPreset.OFF, 0f, 0.15f
        )
        assertTrue(dimActive.isActive)

        val presetActive = com.mika.gamespace.data.ScreenFilterConfig(
            com.mika.gamespace.data.ScreenFilterPreset.WARM, 0.20f, 0f
        )
        assertTrue(presetActive.isActive)
    }

    @Test
    fun filterVoiceCommandsMatchExpectedSpecs() {
        assertEquals("filter_warm", com.mika.gamespace.mika.MikaCommandRegistry.findMatch("warm filter on")?.id)
        assertEquals("filter_cool", com.mika.gamespace.mika.MikaCommandRegistry.findMatch("cool filter lagao")?.id)
        assertEquals("filter_vivid", com.mika.gamespace.mika.MikaCommandRegistry.findMatch("vivid filter on")?.id)
        assertEquals("filter_night", com.mika.gamespace.mika.MikaCommandRegistry.findMatch("night filter on karo")?.id)
        assertEquals("filter_esports", com.mika.gamespace.mika.MikaCommandRegistry.findMatch("esports filter on")?.id)
        assertEquals("filter_dim", com.mika.gamespace.mika.MikaCommandRegistry.findMatch("dimmer 20")?.id)
        assertEquals("filter_off", com.mika.gamespace.mika.MikaCommandRegistry.findMatch("filter band karo")?.id)
        assertEquals("filter_status", com.mika.gamespace.mika.MikaCommandRegistry.findMatch("filter status")?.id)
    }
}
