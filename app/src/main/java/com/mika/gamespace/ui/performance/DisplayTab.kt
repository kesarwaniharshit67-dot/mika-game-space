package com.mika.gamespace.ui.performance

import android.content.res.Configuration
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mika.gamespace.data.DeviceStats
import com.mika.gamespace.ui.state.Phase1UiState
import com.mika.gamespace.ui.state.RefreshRateChoice
import com.mika.gamespace.ui.theme.LocalThemePalette
import com.mika.gamespace.ui.theme.MikaColors
import com.mika.gamespace.ui.theme.MikaMotion
import com.mika.gamespace.ui.theme.liquidGlassSurface
import com.mika.gamespace.ui.theme.liquidPressGlow
import com.mika.gamespace.ui.theme.tilePressScale

@Composable
fun DisplayTab(
    state: Phase1UiState,
    stats: DeviceStats,
    accent: Color,
    onSelectChoice: (RefreshRateChoice) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val tp = LocalThemePalette.current
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val scrollState = rememberScrollState()

    val devInfo = androidx.compose.runtime.remember(context) { com.mika.gamespace.data.DeviceCapabilities.get(context) }
    val maxHz = devInfo.maxDisplayHz
    val ratesText = if (devInfo.supportedRefreshRates.isNotEmpty()) {
        devInfo.supportedRefreshRates.joinToString(" / ") { "$it Hz" }
    } else {
        maxHz?.let { "$it Hz" } ?: "--"
    }
    val brandGuide = androidx.compose.runtime.remember(devInfo) {
        com.mika.gamespace.data.BrandCompatibilityGuide.forDevice(devInfo.manufacturer, socFamily = devInfo.socFamily)
    }
    val hasSecureWrite = com.mika.gamespace.profile.SystemControlHelper.hasWriteSecureSettings(context)

    val infoCard: @Composable (Modifier) -> Unit = { mod ->
        Column(
            modifier = mod
                .liquidGlassSurface(
                    shape = tp.shape(24),
                    baseColor = tp.cardSolid,
                    accent = accent,
                    alpha = 0.56f,
                    reduceEffects = state.reduceEffects
                )
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Current refresh rate",
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp)
                )
                Text(
                    text = stats.screenHz?.let { "$it Hz" } ?: "-- Hz",
                    style = MaterialTheme.typography.titleMedium.copy(
                        color = accent,
                        fontWeight = FontWeight.Bold
                    )
                )
            }
            Text(
                text = if (hasSecureWrite) {
                    "Direct system Hz control active (WRITE_SECURE_SETTINGS granted). Panel modes: $ratesText."
                } else {
                    "Android bina special permission global Hz directly switch nahi karne deta. " +
                        "Panel modes: $ratesText. " +
                        "Card tap par app window turant switch hoga aur system Display Settings khulegi."
                },
                style = MaterialTheme.typography.bodySmall
            )
            Text(
                text = "${brandGuide.skinLabel}: ${brandGuide.refreshRateSteps}",
                style = MaterialTheme.typography.labelSmall.copy(color = MikaColors.TextSecondary)
            )
            Text(
                text = "Note: Ye device display ka refresh rate (Hz) hai, kisi game ka FPS nahi.",
                style = MaterialTheme.typography.labelSmall.copy(color = MikaColors.TextMuted)
            )
        }
    }

    val cardsBlock: @Composable (Modifier) -> Unit = { mod ->
        Column(
            modifier = mod,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                RefreshRateChoice.entries.forEach { choice ->
                    val selected = state.refreshRateChoice == choice
                    val borderColor by animateColorAsState(
                        targetValue = if (selected) accent else tp.cardBorder,
                        animationSpec = MikaMotion.accentCrossfadeSpec(state.reduceEffects),
                        label = "dispBorder"
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .height(106.dp)
                            .tilePressScale(reduceEffects = state.reduceEffects)
                            .liquidPressGlow(reduceEffects = state.reduceEffects)
                            .shadow(
                                elevation = if (selected && !state.reduceEffects) 12.dp else 0.dp,
                                shape = tp.shape(18),
                                ambientColor = accent.copy(alpha = 0.45f),
                                spotColor = accent.copy(alpha = 0.45f)
                            )
                            .liquidGlassSurface(
                                shape = tp.shape(18),
                                baseColor = if (selected) accent.copy(alpha = 0.30f) else tp.cardSolid,
                                accent = if (selected) accent else tp.secondary,
                                alpha = if (selected) 0.56f else 0.46f,
                                borderWidth = if (selected) 1.5.dp else 0.9.dp,
                                reduceEffects = state.reduceEffects
                            )
                            .border(if (selected) 1.5.dp else 0.dp, if (selected) borderColor else Color.Transparent, tp.shape(18))
                            .clickable {
                                onSelectChoice(choice)
                                val res = com.mika.gamespace.profile.SystemControlHelper.applyRefreshRateSmart(
                                    context = context,
                                    choice = choice,
                                    openSettingsIfBlocked = true
                                )
                                onShowMessage(res.message)
                            }
                            .padding(14.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = choice.label,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                color = if (selected) accent else MikaColors.TextPrimary
                            )
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = choice.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            if (!hasSecureWrite) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .liquidPressGlow(reduceEffects = state.reduceEffects)
                        .liquidGlassSurface(
                            shape = tp.shape(16),
                            baseColor = tp.cardSolid,
                            accent = accent,
                            alpha = 0.46f,
                            reduceEffects = state.reduceEffects
                        )
                        .clickable {
                            com.mika.gamespace.data.CrashReportStore.copyToClipboard(
                                context,
                                "ADB Secure Settings Command",
                                com.mika.gamespace.profile.SystemControlHelper.ADB_SECURE_SETTINGS_CMD
                            )
                            onShowMessage("Optional ADB command copied! (No root needed.)")
                        }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = "Optional: Direct system Hz bina Settings khole (Tap to copy ADB)",
                        style = MaterialTheme.typography.labelSmall.copy(color = accent, fontWeight = FontWeight.Bold)
                    )
                    Text(
                        text = com.mika.gamespace.profile.SystemControlHelper.ADB_SECURE_SETTINGS_CMD,
                        style = MaterialTheme.typography.labelSmall.copy(color = MikaColors.TextSecondary, fontSize = 10.sp)
                    )
                }
            }
        }
    }

    if (isLandscape) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            infoCard(Modifier.weight(0.46f))
            cardsBlock(Modifier.weight(0.54f))
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            infoCard(Modifier.fillMaxWidth())
            cardsBlock(Modifier.fillMaxWidth())
        }
    }
}
