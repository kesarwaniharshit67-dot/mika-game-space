package com.mika.gamespace.ui.performance

import android.content.Intent
import android.provider.Settings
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mika.gamespace.data.DeviceStats
import com.mika.gamespace.ui.state.Phase1UiState
import com.mika.gamespace.ui.state.RefreshRateChoice
import com.mika.gamespace.ui.theme.MikaColors
import com.mika.gamespace.ui.theme.MikaMotion
import com.mika.gamespace.ui.theme.tilePressScale
import com.mika.gamespace.ui.theme.LocalThemePalette

@Composable
fun DisplayTab(
    state: Phase1UiState,
    stats: DeviceStats,
    accent: Color,
    onSelectChoice: (RefreshRateChoice) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scrollState = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(LocalThemePalette.current.shape(26))
                .background(LocalThemePalette.current.cardSurface)
                .border(1.dp, LocalThemePalette.current.cardBorder, LocalThemePalette.current.shape(26))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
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

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                RefreshRateChoice.entries.forEach { choice ->
                    val selected = state.refreshRateChoice == choice
                    val borderColor by animateColorAsState(
                        targetValue = if (selected) accent else LocalThemePalette.current.cardBorder,
                        animationSpec = MikaMotion.accentCrossfadeSpec(state.reduceEffects),
                        label = "dispBorder"
                    )
                    val bgColor by animateColorAsState(
                        targetValue = if (selected) accent.copy(alpha = 0.16f) else Color(0x553E454E),
                        animationSpec = MikaMotion.accentCrossfadeSpec(state.reduceEffects),
                        label = "dispBg"
                    )

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .height(106.dp)
                            .tilePressScale(reduceEffects = state.reduceEffects)
                            .shadow(
                                elevation = if (selected && !state.reduceEffects) 10.dp else 0.dp,
                                shape = LocalThemePalette.current.shape(18),
                                ambientColor = accent.copy(alpha = 0.45f),
                                spotColor = accent.copy(alpha = 0.45f)
                            )
                            .clip(LocalThemePalette.current.shape(18))
                            .background(bgColor)
                            .border(if (selected) 2.dp else 1.dp, borderColor, LocalThemePalette.current.shape(18))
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
                        .clip(LocalThemePalette.current.shape(14))
                        .background(LocalThemePalette.current.tileSurface)
                        .border(0.8.dp, LocalThemePalette.current.cardBorder, LocalThemePalette.current.shape(14))
                        .clickable {
                            com.mika.gamespace.data.CrashReportStore.copyToClipboard(
                                context,
                                "ADB Secure Settings Command",
                                com.mika.gamespace.profile.SystemControlHelper.ADB_SECURE_SETTINGS_CMD
                            )
                            onShowMessage("Optional ADB command copied! (No root needed.)")
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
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

            Text(
                text = "Note: Ye device display ka refresh rate (Hz) hai, kisi game ka FPS nahi.",
                style = MaterialTheme.typography.labelSmall.copy(color = MikaColors.TextMuted)
            )
        }
    }
}
