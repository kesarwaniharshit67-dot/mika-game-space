package com.mika.gamespace.ui.components

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DisplaySettings
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mika.gamespace.data.DeviceCapabilities
import com.mika.gamespace.data.GameEntry
import com.mika.gamespace.data.GraphicsGuideCatalog
import com.mika.gamespace.data.ScreenFilterPreset
import com.mika.gamespace.data.SensitivityNote
import com.mika.gamespace.data.SensitivityNotesStore
import com.mika.gamespace.overlay.ScreenFilterMath
import com.mika.gamespace.ui.state.GamingMode
import com.mika.gamespace.ui.theme.ChamferShape
import com.mika.gamespace.ui.theme.LocalThemePalette
import com.mika.gamespace.ui.theme.MikaColors
import com.mika.gamespace.ui.theme.OrbitronFamily
import com.mika.gamespace.ui.theme.OxaniumFamily
import com.mika.gamespace.ui.theme.accentColor
import com.mika.gamespace.ui.theme.liquidGlassPrimaryCta
import com.mika.gamespace.ui.theme.liquidGlassSurface
import com.mika.gamespace.ui.theme.liquidPressGlow
import kotlin.math.roundToInt

/**
 * Workable, ban-free Graphics Guide, Real Screen Color Filter (non-touchable overlay),
 * and capped Slider-Bar Sensitivity Notebook (no keyboard number boxes!).
 * Never modifies game files or fakes hardware touch/swipe/GPU-shader sliders.
 */
@Composable
fun GraphicsGuideSheetContent(
    game: GameEntry,
    accent: Color,
    filterPreset: ScreenFilterPreset,
    filterStrength: Float,
    dimLevel: Float,
    hasOverlayPermission: Boolean,
    hasCustomFilter: Boolean = false,
    onSelectGameMode: (GamingMode) -> Unit,
    onFilterChange: (ScreenFilterPreset, Float, Float) -> Unit,
    onResetFilterToGlobal: () -> Unit = {},
    onOpenDisplaySettings: () -> Unit,
    onLaunchGame: () -> Unit,
    onSaved: (String) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val tp = LocalThemePalette.current
    val config = LocalConfiguration.current
    val isLandscape = config.orientation == Configuration.ORIENTATION_LANDSCAPE
    val device = remember(context) { DeviceCapabilities.get(context) }
    val guide = remember(game.packageName, game.label, device.tier) {
        GraphicsGuideCatalog.guideFor(game.packageName, game.label, device.tier)
    }
    val initial = remember(game.packageName) {
        SensitivityNotesStore.load(context, game.packageName, game.label)
    }
    val defaults = remember(game.packageName, game.label) {
        GraphicsGuideCatalog.defaultSensitivity(game.packageName, game.label)
    }

    var general by remember(game.packageName) {
        mutableIntStateOf(GraphicsGuideCatalog.parseSensValue(initial.general, 200, GraphicsGuideCatalog.parseSensValue(defaults.general, 200, 90)))
    }
    var redDot by remember(game.packageName) {
        mutableIntStateOf(GraphicsGuideCatalog.parseSensValue(initial.redDot, 200, GraphicsGuideCatalog.parseSensValue(defaults.redDot, 200, 75)))
    }
    var scope2x by remember(game.packageName) {
        mutableIntStateOf(GraphicsGuideCatalog.parseSensValue(initial.scope2x, 200, GraphicsGuideCatalog.parseSensValue(defaults.scope2x, 200, 55)))
    }
    var scope4x by remember(game.packageName) {
        mutableIntStateOf(GraphicsGuideCatalog.parseSensValue(initial.scope4x, 200, GraphicsGuideCatalog.parseSensValue(defaults.scope4x, 200, 35)))
    }
    var gyro by remember(game.packageName) {
        mutableIntStateOf(GraphicsGuideCatalog.parseSensValue(initial.gyro, 400, GraphicsGuideCatalog.parseSensValue(defaults.gyro, 400, 0)))
    }

    var localStrength by remember(filterPreset, filterStrength) {
        mutableFloatStateOf(ScreenFilterMath.clampStrength(filterStrength))
    }
    var localDim by remember(dimLevel) {
        mutableFloatStateOf(ScreenFilterMath.clampDim(dimLevel))
    }

    val maxBodyHeight = (config.screenHeightDp * 0.72f).coerceIn(220f, 560f).dp

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp)
            .padding(bottom = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Header row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = game.label.uppercase(),
                    fontFamily = OrbitronFamily,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 15.sp,
                    letterSpacing = 1.0.sp,
                    color = MikaColors.TextPrimary,
                    maxLines = 1
                )
                Text(
                    text = "${guide.gameFamily} • ${device.socLabel} (${device.tier.label})",
                    fontFamily = OxaniumFamily,
                    fontSize = 11.sp,
                    color = accent,
                    maxLines = 1
                )
            }
            IconButton(onClick = onClose, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Rounded.Close, contentDescription = "Close", tint = MikaColors.TextSecondary)
            }
        }

        val leftCard: @Composable (Modifier) -> Unit = { colMod ->
            Column(
                modifier = colMod,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Safe Graphics Guide + real quick controls
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .liquidGlassSurface(
                            shape = ChamferShape(14f),
                            baseColor = tp.cardSolid,
                            accent = accent,
                            alpha = 0.62f
                        )
                        .padding(11.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Rounded.Shield, contentDescription = null, tint = MikaColors.StatusGoodGreen, modifier = Modifier.size(16.dp))
                        Text(
                            text = "SAFE GRAPHICS GUIDE & PROFILE",
                            fontFamily = OrbitronFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp,
                            letterSpacing = 0.7.sp,
                            color = MikaColors.StatusGoodGreen
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        GuidePill("Quality", guide.quality, accent, Modifier.weight(1f))
                        GuidePill("FPS Target", guide.fpsTarget, MikaColors.StatusGoodGreen, Modifier.weight(1f))
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        GuidePill("Shadows / AA", guide.shadowsAa, MikaColors.TextPrimary, Modifier.weight(1f))
                        GuidePill("Heat / Battery", guide.batteryLoad, MikaColors.StatusWarnAmber, Modifier.weight(1f))
                    }
                    Text(
                        text = guide.note,
                        style = MaterialTheme.typography.labelSmall.copy(color = MikaColors.TextSecondary, fontSize = 10.5.sp)
                    )
                    // Real per-game mode selector
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        GamingMode.entries.forEach { mode ->
                            val selected = game.mode == mode
                            val mColor = mode.accentColor()
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (selected) mColor.copy(alpha = 0.22f) else Color(0x660B1018))
                                    .border(1.dp, if (selected) mColor else Color(0x28FFFFFF), RoundedCornerShape(8.dp))
                                    .clickable { onSelectGameMode(mode) }
                                    .padding(vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = mode.title,
                                    fontFamily = OxaniumFamily,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = 10.sp,
                                    color = if (selected) mColor else MikaColors.TextSecondary,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .liquidPressGlow()
                                .clip(ChamferShape(9f))
                                .background(tp.cardSurface)
                                .border(1.dp, tp.cardBorder, ChamferShape(9f))
                                .clickable(onClick = onOpenDisplaySettings)
                                .padding(vertical = 7.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Icon(Icons.Rounded.DisplaySettings, contentDescription = null, tint = tp.secondary, modifier = Modifier.size(14.dp))
                                Text("DISPLAY HZ", fontFamily = OrbitronFamily, fontWeight = FontWeight.Bold, fontSize = 9.5.sp, color = MikaColors.TextPrimary)
                            }
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .liquidPressGlow()
                                .liquidGlassPrimaryCta(
                                    shape = ChamferShape(9f),
                                    primary = accent,
                                    secondary = tp.secondary
                                )
                                .clickable(onClick = onLaunchGame)
                                .padding(vertical = 7.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color(0xFF041016), modifier = Modifier.size(15.dp))
                                Text("LAUNCH", fontFamily = OrbitronFamily, fontWeight = FontWeight.Black, fontSize = 9.5.sp, color = Color(0xFF041016))
                            }
                        }
                    }
                }

                // Real Non-Touchable Screen Color Filter & Dimmer Overlay
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .liquidGlassSurface(
                            shape = ChamferShape(14f),
                            baseColor = tp.cardSolid,
                            accent = tp.secondary,
                            alpha = 0.62f
                        )
                        .padding(11.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Tune, contentDescription = null, tint = tp.secondary, modifier = Modifier.size(15.dp))
                            Text(
                                text = "SCREEN FILTER (AUTO IN GAME)",
                                fontFamily = OrbitronFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp,
                                letterSpacing = 0.6.sp,
                                color = MikaColors.TextPrimary,
                                maxLines = 1
                            )
                        }
                        if (hasCustomFilter) {
                            Text(
                                text = "Reset",
                                fontFamily = OxaniumFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp,
                                color = accent,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(accent.copy(alpha = 0.16f))
                                    .border(0.7.dp, accent.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
                                    .clickable(onClick = onResetFilterToGlobal)
                                    .padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                    if (hasCustomFilter) {
                        Text(
                            text = "Auto-applies in ${game.label} • exits back to normal",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = MikaColors.StatusGoodGreen,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ScreenFilterPreset.entries.forEach { preset ->
                            val selected = filterPreset == preset
                            val chipColor = if (preset == ScreenFilterPreset.OFF) MikaColors.TextSecondary else Color(0xFF000000 or preset.rgbHex.toLong())
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (selected) chipColor.copy(alpha = 0.25f) else Color(0x660B1018))
                                    .border(1.dp, if (selected) chipColor else Color(0x28FFFFFF), RoundedCornerShape(8.dp))
                                    .clickable { onFilterChange(preset, localStrength, localDim) }
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = preset.label,
                                    fontFamily = OxaniumFamily,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = 10.5.sp,
                                    color = if (selected) MikaColors.TextPrimary else MikaColors.TextSecondary
                                )
                            }
                        }
                    }

                    val strengthPct = (localStrength * 100f).roundToInt()
                    LabeledLimitSlider(
                        label = "Filter Strength",
                        valueText = if (filterPreset == ScreenFilterPreset.OFF) "Off" else "$strengthPct%",
                        value = localStrength,
                        valueRange = 0f..ScreenFilterMath.MAX_FILTER_STRENGTH,
                        minLabel = "0%",
                        maxLabel = "40%",
                        accent = if (filterPreset == ScreenFilterPreset.OFF) MikaColors.TextMuted else Color(0xFF000000 or filterPreset.rgbHex.toLong()),
                        enabled = filterPreset != ScreenFilterPreset.OFF,
                        onValueChange = {
                            localStrength = it
                            onFilterChange(filterPreset, it, localDim)
                        }
                    )

                    val dimPct = (localDim * 100f).roundToInt()
                    LabeledLimitSlider(
                        label = "Screen Dimmer",
                        valueText = "$dimPct%",
                        value = localDim,
                        valueRange = 0f..ScreenFilterMath.MAX_DIM_LEVEL,
                        minLabel = "0%",
                        maxLabel = "40%",
                        accent = accent,
                        enabled = true,
                        onValueChange = {
                            localDim = it
                            onFilterChange(filterPreset, localStrength, it)
                        }
                    )

                    Text(
                        text = if (hasOverlayPermission) {
                            "Sirf games ke andar apply hota hai (non-touchable overlay). GPU shaders / game files edit nahi hoti."
                        } else {
                            "Preview active hai — games ke upar lagane ke liye Controls mein Overlay permission allow karein."
                        },
                        style = MaterialTheme.typography.labelSmall.copy(color = MikaColors.TextMuted, fontSize = 9.5.sp)
                    )
                }
            }
        }

        val rightCard: @Composable (Modifier) -> Unit = { colMod ->
            Column(
                modifier = colMod
                    .liquidGlassSurface(
                        shape = ChamferShape(14f),
                        baseColor = tp.cardSolid,
                        accent = tp.secondary,
                        alpha = 0.62f
                    )
                    .padding(11.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = "SENSITIVITY NOTEBOOK (SLIDER BARS)",
                    fontFamily = OrbitronFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                    letterSpacing = 0.7.sp,
                    color = MikaColors.TextPrimary
                )
                Text(
                    text = "Apne in-game presets slide karke save karein (keyboard box hataya gaya). Android bina root ke hardware touch/swipe Hz modify nahi karne deta.",
                    style = MaterialTheme.typography.labelSmall.copy(color = MikaColors.TextSecondary, fontSize = 9.5.sp)
                )

                LabeledIntSlider("General", general, 0..200, accent) { general = it }
                LabeledIntSlider("Red Dot", redDot, 0..200, accent) { redDot = it }
                LabeledIntSlider("2x Scope", scope2x, 0..200, accent) { scope2x = it }
                LabeledIntSlider("4x Scope", scope4x, 0..200, accent) { scope4x = it }
                LabeledIntSlider("Gyro", gyro, 0..400, tp.secondary) { gyro = it }

                Spacer(modifier = Modifier.height(2.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .clip(ChamferShape(9f))
                            .background(tp.cardSurface)
                            .border(1.dp, tp.cardBorder, ChamferShape(9f))
                            .clickable {
                                general = GraphicsGuideCatalog.parseSensValue(defaults.general, 200, 90)
                                redDot = GraphicsGuideCatalog.parseSensValue(defaults.redDot, 200, 75)
                                scope2x = GraphicsGuideCatalog.parseSensValue(defaults.scope2x, 200, 55)
                                scope4x = GraphicsGuideCatalog.parseSensValue(defaults.scope4x, 200, 35)
                                gyro = GraphicsGuideCatalog.parseSensValue(defaults.gyro, 400, 0)
                            }
                            .padding(horizontal = 12.dp, vertical = 9.dp)
                    ) {
                        Text(
                            text = "LOAD PRESET",
                            fontFamily = OrbitronFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 9.5.sp,
                            color = MikaColors.TextSecondary
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(ChamferShape(9f))
                            .background(accent)
                            .clickable {
                                SensitivityNotesStore.save(
                                    context,
                                    game.packageName,
                                    SensitivityNote(
                                        general = general.toString(),
                                        redDot = redDot.toString(),
                                        scope2x = scope2x.toString(),
                                        scope4x = scope4x.toString(),
                                        gyro = gyro.toString()
                                    )
                                )
                                onSaved("${game.label} preset sliders saved!")
                                onClose()
                            }
                            .padding(vertical = 9.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Save, contentDescription = null, tint = Color(0xFF041016), modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "SAVE NOTE",
                                fontFamily = OrbitronFamily,
                                fontWeight = FontWeight.Black,
                                fontSize = 10.sp,
                                letterSpacing = 0.8.sp,
                                color = Color(0xFF041016)
                            )
                        }
                    }
                }
            }
        }

        if (isLandscape) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = maxBodyHeight),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                leftCard(
                    Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                )
                rightCard(
                    Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = maxBodyHeight)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                leftCard(Modifier.fillMaxWidth())
                rightCard(Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun GuidePill(title: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(9.dp))
            .background(Color(0x880B1018))
            .border(0.8.dp, Color(0x28FFFFFF), RoundedCornerShape(9.dp))
            .padding(horizontal = 9.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(1.dp)
    ) {
        Text(title, fontFamily = OxaniumFamily, fontSize = 9.5.sp, color = MikaColors.TextSecondary, maxLines = 1)
        Text(value, fontFamily = OxaniumFamily, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = color, maxLines = 1)
    }
}

@Composable
private fun LabeledIntSlider(
    label: String,
    value: Int,
    range: IntRange,
    accent: Color,
    onChange: (Int) -> Unit
) {
    LabeledLimitSlider(
        label = label,
        valueText = "$value",
        value = value.toFloat(),
        valueRange = range.first.toFloat()..range.last.toFloat(),
        minLabel = "${range.first}",
        maxLabel = "${range.last}",
        accent = accent,
        enabled = true,
        onValueChange = { onChange(it.roundToInt().coerceIn(range.first, range.last)) }
    )
}

@Composable
private fun LabeledLimitSlider(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    minLabel: String,
    maxLabel: String,
    accent: Color,
    enabled: Boolean,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                fontFamily = OxaniumFamily,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Medium,
                color = if (enabled) MikaColors.TextPrimary else MikaColors.TextMuted
            )
            Text(
                text = "$valueText  ($minLabel–$maxLabel)",
                fontFamily = OxaniumFamily,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = if (enabled) accent else MikaColors.TextMuted
            )
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            enabled = enabled,
            modifier = Modifier
                .fillMaxWidth()
                .height(26.dp),
            colors = SliderDefaults.colors(
                thumbColor = accent,
                activeTrackColor = accent,
                inactiveTrackColor = Color(0x33FFFFFF)
            )
        )
    }
}
