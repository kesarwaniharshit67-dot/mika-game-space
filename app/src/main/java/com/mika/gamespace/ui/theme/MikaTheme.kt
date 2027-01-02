package com.mika.gamespace.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mika.gamespace.R
import com.mika.gamespace.ui.state.AppThemeOption
import com.mika.gamespace.ui.state.GamingMode

object MikaColors {
    val BgTop = Color(0xFF1D2126)
    val BgMid = Color(0xFF14161A)
    val BgBottom = Color(0xFF0E1013)
    val BgOled = Color(0xFF000000)
    val BgSlate = Color(0xFF1A2330)

    val CardSurface = Color(0xCC2A2F36)
    val CardSurfaceSoft = Color(0x99252A31)
    val CardSurfaceSolid = Color(0xFF23282F)
    val CardBorderSubtle = Color(0x28FFFFFF)

    val PanelSurface = Color(0xE0111418)
    val RailSurface = Color(0xD9101317)
    val TileSurface = Color(0x88242A32)

    val HomeNeonGreen = Color(0xFF00E639)
    val HomeNeonGreenDark = Color(0xFF00B82B)
    val HomeNeonGreenGlow = Color(0x6600FF4D)
    val HomeNeonCyan = Color(0xFF00D1FF)

    val ModePowerSaving = Color(0xFF3B82F6)
    val ModeBalanced = Color(0xFF14B8A6)
    val ModeProGamer = Color(0xFFFF3B47)

    val TextPrimary = Color(0xFFF5F7FA)
    val TextSecondary = Color(0xFFA6B0BC)
    val TextMuted = Color(0xFF6F7A87)

    val ArcHeatLow = Color(0xFFEAB308)
    val ArcHeatMid = Color(0xFFF97316)
    val ArcHeatHigh = Color(0xFFEF4444)
    val ArcBatteryGreen = Color(0xFF22C55E)
    val StatusGoodGreen = Color(0xFF22C55E)
    val StatusWarnAmber = Color(0xFFF59E0B)
    val ArcTrack = Color(0x38FFFFFF)
}

/**
 * Full dynamic visual palette for each of the 8 brand themes.
 * Every theme drives primary accent, secondary highlight, background gradient,
 * card/panel/tile surfaces, tinted hairline borders, on-accent text contrast,
 * and corner geometry (rounded vs chamfered cut-corners).
 */
@Immutable
data class ThemePalette(
    val option: AppThemeOption,
    val primary: Color,
    val primaryDark: Color,
    val primaryGlow: Color,
    val secondary: Color,
    val onPrimary: Color,
    val bgTop: Color,
    val bgMid: Color,
    val bgBottom: Color,
    val cardSurface: Color,
    val cardSolid: Color,
    val cardBorder: Color,
    val panelSurface: Color,
    val tileSurface: Color,
    val cornerDp: Int,
    val chamfered: Boolean
) {
    fun shape(radiusDp: Int = cornerDp): Shape =
        if (chamfered) CutCornerShape(radiusDp.dp) else RoundedCornerShape(radiusDp.dp)

    fun pillShape(): Shape =
        if (chamfered) CutCornerShape(8.dp) else RoundedCornerShape(999.dp)
}

fun AppThemeOption.palette(): ThemePalette = when (this) {
    AppThemeOption.DARK -> ThemePalette(
        option = this,
        primary = Color(0xFF00E639),
        primaryDark = Color(0xFF00A82A),
        primaryGlow = Color(0x6600FF4D),
        secondary = Color(0xFF00D1FF),
        onPrimary = Color(0xFF041708),
        bgTop = Color(0xFF1D2228),
        bgMid = Color(0xFF14161A),
        bgBottom = Color(0xFF0D0F12),
        cardSurface = Color(0xCC252B33),
        cardSolid = Color(0xFF1E232A),
        cardBorder = Color(0x2AFFFFFF),
        panelSurface = Color(0xE6111418),
        tileSurface = Color(0x88242A32),
        cornerDp = 18,
        chamfered = false
    )
    AppThemeOption.OLED -> ThemePalette(
        option = this,
        primary = Color(0xFF00F0FF),
        primaryDark = Color(0xFF009FB8),
        primaryGlow = Color(0x6600F0FF),
        secondary = Color(0xFF38BDF8),
        onPrimary = Color(0xFF021116),
        bgTop = Color(0xFF05090D),
        bgMid = Color(0xFF000000),
        bgBottom = Color(0xFF000000),
        cardSurface = Color(0xCC0A0F14),
        cardSolid = Color(0xFF0B1016),
        cardBorder = Color(0x4000F0FF),
        panelSurface = Color(0xF0030507),
        tileSurface = Color(0x990D141C),
        cornerDp = 18,
        chamfered = false
    )
    AppThemeOption.SLATE -> ThemePalette(
        option = this,
        primary = Color(0xFF38BDF8),
        primaryDark = Color(0xFF0284C7),
        primaryGlow = Color(0x6638BDF8),
        secondary = Color(0xFF818CF8),
        onPrimary = Color(0xFF051524),
        bgTop = Color(0xFF28364A),
        bgMid = Color(0xFF1B2533),
        bgBottom = Color(0xFF101722),
        cardSurface = Color(0xCC273548),
        cardSolid = Color(0xFF222E3F),
        cardBorder = Color(0x407DD3FC),
        panelSurface = Color(0xE6141C27),
        tileSurface = Color(0x882B3A4E),
        cornerDp = 18,
        chamfered = false
    )
    AppThemeOption.HYPER_BLUE -> ThemePalette(
        option = this,
        primary = Color(0xFF4DA3FF),
        primaryDark = Color(0xFF1D62D6),
        primaryGlow = Color(0x664DA3FF),
        secondary = Color(0xFF38E8FF),
        onPrimary = Color(0xFF041022),
        bgTop = Color(0xFF132746),
        bgMid = Color(0xFF0C182D),
        bgBottom = Color(0xFF060C18),
        cardSurface = Color(0xCC162947),
        cardSolid = Color(0xFF14223B),
        cardBorder = Color(0x484DA3FF),
        panelSurface = Color(0xE80A1426),
        tileSurface = Color(0x881B3154),
        cornerDp = 22,
        chamfered = false
    )
    AppThemeOption.MOTORSPORT_GOLD -> ThemePalette(
        option = this,
        primary = Color(0xFFFFC400),
        primaryDark = Color(0xFFB38600),
        primaryGlow = Color(0x66FFC400),
        secondary = Color(0xFFFFE566),
        onPrimary = Color(0xFF181100),
        bgTop = Color(0xFF33280E),
        bgMid = Color(0xFF1D1709),
        bgBottom = Color(0xFF0E0B05),
        cardSurface = Color(0xCC2A2210),
        cardSolid = Color(0xFF231C0E),
        cardBorder = Color(0x4DFFCA28),
        panelSurface = Color(0xE8161209),
        tileSurface = Color(0x88332914),
        cornerDp = 12,
        chamfered = false
    )
    AppThemeOption.MECHA_ORANGE -> ThemePalette(
        option = this,
        primary = Color(0xFFFF7A00),
        primaryDark = Color(0xFFC45200),
        primaryGlow = Color(0x66FF7A00),
        secondary = Color(0xFFFFB732),
        onPrimary = Color(0xFF1A0A00),
        bgTop = Color(0xFF361E0F),
        bgMid = Color(0xFF1E120B),
        bgBottom = Color(0xFF0F0906),
        cardSurface = Color(0xCC2C1C12),
        cardSolid = Color(0xFF251710),
        cardBorder = Color(0x55FF8826),
        panelSurface = Color(0xE8170F0A),
        tileSurface = Color(0x88362216),
        cornerDp = 12,
        chamfered = true
    )
    AppThemeOption.ROG_CRIMSON -> ThemePalette(
        option = this,
        primary = Color(0xFFFF2D55),
        primaryDark = Color(0xFFB81234),
        primaryGlow = Color(0x66FF2D55),
        secondary = Color(0xFFFF7096),
        onPrimary = Color(0xFFFFFFFF),
        bgTop = Color(0xFF380F1E),
        bgMid = Color(0xFF1E0A12),
        bgBottom = Color(0xFF0E0509),
        cardSurface = Color(0xCC2C111B),
        cardSolid = Color(0xFF240F17),
        cardBorder = Color(0x55FF2D55),
        panelSurface = Color(0xE817090F),
        tileSurface = Color(0x88361522),
        cornerDp = 10,
        chamfered = true
    )
    AppThemeOption.PIXEL_MONO -> ThemePalette(
        option = this,
        primary = Color(0xFFE5E7EB),
        primaryDark = Color(0xFF9CA3AF),
        primaryGlow = Color(0x55E5E7EB),
        secondary = Color(0xFF8AB4F8),
        onPrimary = Color(0xFF0D1014),
        bgTop = Color(0xFF20242A),
        bgMid = Color(0xFF14161A),
        bgBottom = Color(0xFF0B0D10),
        cardSurface = Color(0xCC1E2228),
        cardSolid = Color(0xFF1A1E24),
        cardBorder = Color(0x38E5E7EB),
        panelSurface = Color(0xEA121418),
        tileSurface = Color(0x88242830),
        cornerDp = 16,
        chamfered = false
    )
}

val LocalThemePalette = staticCompositionLocalOf { AppThemeOption.DARK.palette() }

fun GamingMode.accentColor(): Color = when (this) {
    GamingMode.POWER_SAVING -> MikaColors.ModePowerSaving
    GamingMode.BALANCED -> MikaColors.ModeBalanced
    GamingMode.PRO_GAMER -> MikaColors.ModeProGamer
}

/** Red is reserved strictly for Pro Gamer mode and real warnings. */
fun tempStatusColor(tempC: Float?, warnTempC: Int = 42): Color = when {
    tempC == null -> MikaColors.TextSecondary
    tempC >= warnTempC -> MikaColors.ArcHeatHigh
    tempC >= 38f -> MikaColors.StatusWarnAmber
    else -> MikaColors.StatusGoodGreen
}

fun pingStatusColor(pingMs: Int?): Color = when {
    pingMs == null -> MikaColors.TextSecondary
    pingMs > 120 -> MikaColors.ArcHeatHigh
    pingMs > 60 -> MikaColors.StatusWarnAmber
    else -> MikaColors.StatusGoodGreen
}

fun batteryStatusColor(percent: Int?): Color = when {
    percent == null -> MikaColors.TextSecondary
    percent <= 15 -> MikaColors.ArcHeatHigh
    percent <= 30 -> MikaColors.StatusWarnAmber
    else -> MikaColors.StatusGoodGreen
}

fun ramStatusColor(freeMb: Long?, totalMb: Long?, isLowMemory: Boolean): Color {
    if (isLowMemory) return MikaColors.ArcHeatHigh
    if (freeMb == null || totalMb == null || totalMb <= 0L) return MikaColors.TextSecondary
    val pct = freeMb.toFloat() / totalMb.toFloat()
    return when {
        pct < 0.15f -> MikaColors.ArcHeatHigh
        pct < 0.25f -> MikaColors.StatusWarnAmber
        else -> MikaColors.StatusGoodGreen
    }
}

fun AppThemeOption.backgroundColors(): Triple<Color, Color, Color> {
    val p = palette()
    return Triple(p.bgTop, p.bgMid, p.bgBottom)
}

fun AppThemeOption.brandAccent(): Color = palette().primary

fun AppThemeOption.usesChamferCorners(): Boolean = palette().chamfered

@OptIn(ExperimentalTextApi::class)
val OrbitronFamily = FontFamily(
    Font(
        resId = R.font.orbitron_var,
        weight = FontWeight.Medium,
        variationSettings = FontVariation.Settings(FontVariation.weight(500))
    ),
    Font(
        resId = R.font.orbitron_var,
        weight = FontWeight.Bold,
        variationSettings = FontVariation.Settings(FontVariation.weight(700))
    ),
    Font(
        resId = R.font.orbitron_var,
        weight = FontWeight.ExtraBold,
        variationSettings = FontVariation.Settings(FontVariation.weight(800))
    ),
    Font(
        resId = R.font.orbitron_var,
        weight = FontWeight.Black,
        variationSettings = FontVariation.Settings(FontVariation.weight(900))
    )
)

@OptIn(ExperimentalTextApi::class)
val OxaniumFamily = FontFamily(
    Font(
        resId = R.font.oxanium_var,
        weight = FontWeight.Normal,
        variationSettings = FontVariation.Settings(FontVariation.weight(400))
    ),
    Font(
        resId = R.font.oxanium_var,
        weight = FontWeight.Medium,
        variationSettings = FontVariation.Settings(FontVariation.weight(500))
    ),
    Font(
        resId = R.font.oxanium_var,
        weight = FontWeight.SemiBold,
        variationSettings = FontVariation.Settings(FontVariation.weight(600))
    ),
    Font(
        resId = R.font.oxanium_var,
        weight = FontWeight.Bold,
        variationSettings = FontVariation.Settings(FontVariation.weight(700))
    )
)

/** Futuristic chamfered cut-corner shape for Console X cards & START GAME button. */
class ChamferShape(private val cutDp: Float = 14f) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val c = (cutDp * density.density).coerceAtMost(minOf(size.width, size.height) / 3f)
        val path = Path().apply {
            moveTo(c, 0f)
            lineTo(size.width - c, 0f)
            lineTo(size.width, c)
            lineTo(size.width, size.height - c)
            lineTo(size.width - c, size.height)
            lineTo(c, size.height)
            lineTo(0f, size.height - c)
            lineTo(0f, c)
            close()
        }
        return Outline.Generic(path)
    }
}

private val MikaTypography = Typography(
    displaySmall = TextStyle(
        fontSize = 36.sp,
        lineHeight = 42.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.5).sp,
        color = MikaColors.TextPrimary
    ),
    headlineMedium = TextStyle(
        fontSize = 24.sp,
        lineHeight = 30.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.2).sp,
        color = MikaColors.TextPrimary
    ),
    titleLarge = TextStyle(
        fontSize = 20.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.SemiBold,
        color = MikaColors.TextPrimary
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.SemiBold,
        color = MikaColors.TextPrimary
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Normal,
        color = MikaColors.TextSecondary
    ),
    bodySmall = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Normal,
        color = MikaColors.TextSecondary
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium,
        color = MikaColors.TextPrimary
    ),
    labelSmall = TextStyle(
        fontSize = 10.sp,
        lineHeight = 13.sp,
        fontWeight = FontWeight.Medium,
        color = MikaColors.TextSecondary
    )
)

@Composable
fun MikaTheme(
    themeOption: AppThemeOption = AppThemeOption.DARK,
    reduceEffects: Boolean = false,
    content: @Composable () -> Unit
) {
    val target = themeOption.palette()
    val spec = if (reduceEffects) snap<Color>() else tween<Color>(durationMillis = 260)

    val primary by animateColorAsState(target.primary, spec, label = "themePrimary")
    val primaryDark by animateColorAsState(target.primaryDark, spec, label = "themePrimaryDark")
    val primaryGlow by animateColorAsState(target.primaryGlow, spec, label = "themePrimaryGlow")
    val secondary by animateColorAsState(target.secondary, spec, label = "themeSecondary")
    val bgTop by animateColorAsState(target.bgTop, spec, label = "themeBgTop")
    val bgMid by animateColorAsState(target.bgMid, spec, label = "themeBgMid")
    val bgBottom by animateColorAsState(target.bgBottom, spec, label = "themeBgBottom")
    val cardSurface by animateColorAsState(target.cardSurface, spec, label = "themeCardSurface")
    val cardSolid by animateColorAsState(target.cardSolid, spec, label = "themeCardSolid")
    val cardBorder by animateColorAsState(target.cardBorder, spec, label = "themeCardBorder")
    val panelSurface by animateColorAsState(target.panelSurface, spec, label = "themePanelSurface")
    val tileSurface by animateColorAsState(target.tileSurface, spec, label = "themeTileSurface")

    val livePalette = target.copy(
        primary = primary,
        primaryDark = primaryDark,
        primaryGlow = primaryGlow,
        secondary = secondary,
        bgTop = bgTop,
        bgMid = bgMid,
        bgBottom = bgBottom,
        cardSurface = cardSurface,
        cardSolid = cardSolid,
        cardBorder = cardBorder,
        panelSurface = panelSurface,
        tileSurface = tileSurface
    )

    val colorScheme = darkColorScheme(
        primary = primary,
        onPrimary = target.onPrimary,
        secondary = secondary,
        onSecondary = Color.White,
        background = bgBottom,
        onBackground = MikaColors.TextPrimary,
        surface = cardSolid,
        onSurface = MikaColors.TextPrimary,
        surfaceVariant = cardSurface,
        onSurfaceVariant = MikaColors.TextSecondary,
        outline = cardBorder,
        error = MikaColors.ModeProGamer
    )

    CompositionLocalProvider(LocalThemePalette provides livePalette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = MikaTypography,
            content = content
        )
    }
}
