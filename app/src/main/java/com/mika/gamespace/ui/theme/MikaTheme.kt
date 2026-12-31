package com.mika.gamespace.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.mika.gamespace.ui.state.AppThemeOption
import com.mika.gamespace.ui.state.GamingMode

object MikaColors {
    val BgTop = Color(0xFF1D2126)
    val BgMid = Color(0xFF14161A)
    val BgBottom = Color(0xFF0E1013)
    val BgOled = Color(0xFF040507)
    val BgSlate = Color(0xFF1A2029)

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

fun AppThemeOption.backgroundColors(): Triple<Color, Color, Color> = when (this) {
    AppThemeOption.DARK -> Triple(MikaColors.BgTop, MikaColors.BgMid, MikaColors.BgBottom)
    AppThemeOption.OLED -> Triple(Color(0xFF0A0C0F), MikaColors.BgOled, MikaColors.BgOled)
    AppThemeOption.SLATE -> Triple(Color(0xFF242D38), MikaColors.BgSlate, Color(0xFF10151C))
    AppThemeOption.HYPER_BLUE -> Triple(Color(0xFF1A2230), Color(0xFF111620), Color(0xFF090C12))
    AppThemeOption.MOTORSPORT_GOLD -> Triple(Color(0xFF232016), Color(0xFF161511), Color(0xFF0C0B09))
    AppThemeOption.MECHA_ORANGE -> Triple(Color(0xFF201A15), Color(0xFF131110), Color(0xFF0A0908))
    AppThemeOption.ROG_CRIMSON -> Triple(Color(0xFF241319), Color(0xFF140B0E), Color(0xFF0A0608))
    AppThemeOption.PIXEL_MONO -> Triple(Color(0xFF1D2024), Color(0xFF141619), Color(0xFF0D0F12))
}

fun AppThemeOption.brandAccent(): Color = when (this) {
    AppThemeOption.DARK -> MikaColors.HomeNeonGreen
    AppThemeOption.OLED -> MikaColors.HomeNeonCyan
    AppThemeOption.SLATE -> Color(0xFF38BDF8)
    AppThemeOption.HYPER_BLUE -> Color(0xFF38BDF8)
    AppThemeOption.MOTORSPORT_GOLD -> Color(0xFFF5B800)
    AppThemeOption.MECHA_ORANGE -> Color(0xFFF59E0B)
    AppThemeOption.ROG_CRIMSON -> Color(0xFFFF3355)
    AppThemeOption.PIXEL_MONO -> Color(0xFF8AB4F8)
}

fun AppThemeOption.usesChamferCorners(): Boolean = this == AppThemeOption.MECHA_ORANGE

private val MikaDarkColorScheme = darkColorScheme(
    primary = MikaColors.HomeNeonGreen,
    onPrimary = Color(0xFF061509),
    secondary = MikaColors.ModeBalanced,
    onSecondary = Color.White,
    background = MikaColors.BgBottom,
    onBackground = MikaColors.TextPrimary,
    surface = MikaColors.CardSurfaceSolid,
    onSurface = MikaColors.TextPrimary,
    surfaceVariant = Color(0xFF2B3139),
    onSurfaceVariant = MikaColors.TextSecondary,
    error = MikaColors.ModeProGamer
)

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
fun MikaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = MikaDarkColorScheme,
        typography = MikaTypography,
        content = content
    )
}
