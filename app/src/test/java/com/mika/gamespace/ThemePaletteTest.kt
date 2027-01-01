package com.mika.gamespace

import androidx.compose.ui.graphics.luminance
import com.mika.gamespace.ui.state.AppThemeOption
import com.mika.gamespace.ui.theme.backgroundColors
import com.mika.gamespace.ui.theme.brandAccent
import com.mika.gamespace.ui.theme.palette
import com.mika.gamespace.ui.theme.usesChamferCorners
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemePaletteTest {

    @Test
    fun allEightThemesHaveDistinctPalettesAndOpaqueColors() {
        val options = AppThemeOption.entries
        assertEquals(8, options.size)

        val signatures = options.map { option ->
            val p = option.palette()
            assertTrue("${option.name} primary alpha", p.primary.alpha > 0.99f)
            assertTrue("${option.name} secondary alpha", p.secondary.alpha > 0.99f)
            assertTrue("${option.name} bgTop alpha", p.bgTop.alpha > 0.99f)
            assertTrue("${option.name} bgMid alpha", p.bgMid.alpha > 0.99f)
            assertTrue("${option.name} bgBottom alpha", p.bgBottom.alpha > 0.99f)
            assertTrue("${option.name} cardSolid alpha", p.cardSolid.alpha > 0.99f)
            assertTrue("${option.name} cardSurface alpha", p.cardSurface.alpha > 0.5f)
            assertTrue("${option.name} panelSurface alpha", p.panelSurface.alpha > 0.7f)
            assertTrue("${option.name} cardBorder visible", p.cardBorder.alpha > 0.1f)
            assertTrue("${option.name} cornerDp positive", p.cornerDp in 8..28)
            Triple(p.primary, p.bgMid, p.secondary)
        }
        assertEquals("Each theme must have a distinct primary/bg/secondary combination", 8, signatures.toSet().size)
    }

    @Test
    fun chamferedCornersApplyOnlyToMechaAndCrimson() {
        for (option in AppThemeOption.entries) {
            val expectedChamfer = option == AppThemeOption.MECHA_ORANGE || option == AppThemeOption.ROG_CRIMSON
            assertEquals(option.name, expectedChamfer, option.palette().chamfered)
            assertEquals(option.name, expectedChamfer, option.usesChamferCorners())
        }
    }

    @Test
    fun helpersMatchPaletteAndContrastIsAccessible() {
        for (option in AppThemeOption.entries) {
            val p = option.palette()
            assertEquals(option.name, p.primary, option.brandAccent())
            assertEquals(option.name, Triple(p.bgTop, p.bgMid, p.bgBottom), option.backgroundColors())
        }
        assertTrue("ROG Crimson uses white text on crimson buttons", AppThemeOption.ROG_CRIMSON.palette().onPrimary.luminance() > 0.8f)
        assertTrue("Dark neon green uses dark text on bright buttons", AppThemeOption.DARK.palette().onPrimary.luminance() < 0.15f)
        assertTrue("Motorsport gold uses dark text on yellow buttons", AppThemeOption.MOTORSPORT_GOLD.palette().onPrimary.luminance() < 0.15f)
        assertFalse("OLED uses pure black mid/bottom background", AppThemeOption.OLED.palette().bgMid.luminance() > 0.001f)
        assertFalse("OLED uses pure black bottom background", AppThemeOption.OLED.palette().bgBottom.luminance() > 0.001f)
    }
}
