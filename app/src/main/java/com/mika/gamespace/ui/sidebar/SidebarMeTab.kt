package com.mika.gamespace.ui.sidebar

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mika.gamespace.data.GameEntry
import com.mika.gamespace.ui.state.AppThemeOption
import com.mika.gamespace.ui.state.Phase1UiState
import com.mika.gamespace.ui.theme.LocalThemePalette
import com.mika.gamespace.ui.theme.MikaColors
import com.mika.gamespace.ui.theme.brandAccent
import com.mika.gamespace.ui.theme.palette

@Composable
fun SidebarMeTab(
    state: Phase1UiState,
    accent: Color,
    games: List<GameEntry> = emptyList(),
    playTimeMinutes: Map<String, Int>? = null,
    showHideOverlayButton: Boolean = false,
    onHideOverlay: () -> Unit = {},
    onSelectTheme: (AppThemeOption) -> Unit,
    onMikaClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "Me",
            style = MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold)
        )

        val meTp = com.mika.gamespace.ui.theme.LocalThemePalette.current
        // Theme selector
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(meTp.shape(14))
                .background(meTp.tileSurface)
                .border(0.8.dp, meTp.cardBorder, meTp.shape(14))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("Theme (8 brand styles)", style = MaterialTheme.typography.labelMedium, color = MikaColors.TextPrimary)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                AppThemeOption.entries.forEach { option ->
                    val selected = state.themeOption == option
                    val optPal = option.palette()
                    Row(
                        modifier = Modifier
                            .clip(optPal.shape(10))
                            .background(
                                androidx.compose.ui.graphics.Brush.horizontalGradient(
                                    listOf(optPal.bgTop, optPal.bgMid)
                                )
                            )
                            .border(
                                width = if (selected) 1.8.dp else 0.8.dp,
                                color = if (selected) optPal.primary else optPal.cardBorder,
                                shape = optPal.shape(10)
                            )
                            .clickable { onSelectTheme(option) }
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(androidx.compose.foundation.shape.CircleShape)
                                .background(optPal.primary)
                        )
                        Text(
                            text = option.label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) optPal.primary else MikaColors.TextPrimary
                            )
                        )
                    }
                }
            }
        }

        // Time played per game (real 30-day UsageStats or honest "--")
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(LocalThemePalette.current.shape(14))
                .background(LocalThemePalette.current.tileSurface)
                .border(0.8.dp, Color.White.copy(alpha = if (state.reduceEffects) 0.12f else 0.22f), LocalThemePalette.current.shape(14))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Schedule, contentDescription = null, tint = accent)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Time played (30 days)", style = MaterialTheme.typography.labelMedium)
            }
            if (games.isEmpty()) {
                Text("No games added yet.", style = MaterialTheme.typography.bodySmall)
            } else {
                games.take(5).forEach { game ->
                    val minText = playTimeMinutes?.get(game.packageName)?.let { "$it min" } ?: "-- min"
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = game.label,
                            style = MaterialTheme.typography.bodySmall.copy(color = MikaColors.TextPrimary),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = minText,
                            style = MaterialTheme.typography.bodySmall.copy(color = accent, fontWeight = FontWeight.SemiBold)
                        )
                    }
                }
                if (playTimeMinutes == null) {
                    Text(
                        text = "Allow Usage access in Performance -> Controls to see play time.",
                        style = MaterialTheme.typography.labelSmall.copy(color = MikaColors.TextMuted)
                    )
                }
            }
        }

        // Mika settings
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(LocalThemePalette.current.shape(14))
                .background(LocalThemePalette.current.tileSurface)
                .border(0.8.dp, Color.White.copy(alpha = if (state.reduceEffects) 0.12f else 0.22f), LocalThemePalette.current.shape(14))
                .clickable(onClick = onMikaClick)
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = accent)
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text("Mika settings", style = MaterialTheme.typography.labelMedium)
                Spacer(modifier = Modifier.height(2.dp))
                Text("3D companion, outfits, voice & Keystore AI key", style = MaterialTheme.typography.bodySmall)
            }
        }

        // Language switcher (Hinglish / English / Hindi)
        val meCtx = androidx.compose.ui.platform.LocalContext.current
        val meStrings = com.mika.gamespace.data.LocalAppStrings.current
        val meLang = com.mika.gamespace.data.LocalAppLanguage.current
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(LocalThemePalette.current.shape(14))
                .background(LocalThemePalette.current.tileSurface)
                .border(0.8.dp, Color.White.copy(alpha = if (state.reduceEffects) 0.12f else 0.22f), LocalThemePalette.current.shape(14))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(meStrings.languageLabel, style = MaterialTheme.typography.labelMedium, color = MikaColors.TextPrimary)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                com.mika.gamespace.data.AppLanguage.entries.forEach { lang ->
                    val selected = lang == meLang
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(LocalThemePalette.current.shape(10))
                            .background(if (selected) accent.copy(alpha = 0.2f) else LocalThemePalette.current.tileSurface.copy(alpha = 0.7f))
                            .border(1.dp, if (selected) accent else LocalThemePalette.current.cardBorder, LocalThemePalette.current.shape(10))
                            .clickable { com.mika.gamespace.data.AppLanguageStore.set(meCtx, lang) }
                            .padding(vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = lang.displayName,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) accent else MikaColors.TextPrimary
                            )
                        )
                    }
                }
            }
        }

        // Public feedback & bug report (transparent, user-initiated)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(LocalThemePalette.current.shape(14))
                .background(LocalThemePalette.current.tileSurface)
                .border(0.8.dp, Color.White.copy(alpha = if (state.reduceEffects) 0.12f else 0.22f), LocalThemePalette.current.shape(14))
                .clickable {
                    val summary = com.mika.gamespace.data.CrashReportStore.buildDeviceSummary(meCtx)
                    val opened = com.mika.gamespace.data.CrashReportStore.openGitHubIssue(
                        context = meCtx,
                        title = "[Feedback] Mika Game Space",
                        body = "### Device Info (Non-personal)\n```\n$summary\n```"
                    )
                    if (!opened) {
                        com.mika.gamespace.data.CrashReportStore.shareTextReport(
                            meCtx,
                            "Mika Game Space Feedback",
                            summary
                        )
                    }
                }
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.BugReport, contentDescription = null, tint = accent)
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(meStrings.meFeedbackTitle, style = MaterialTheme.typography.labelMedium)
                Spacer(modifier = Modifier.height(2.dp))
                Text(meStrings.meFeedbackSub, style = MaterialTheme.typography.bodySmall)
            }
        }

        if (showHideOverlayButton) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(LocalThemePalette.current.shape(14))
                    .background(LocalThemePalette.current.tileSurface)
                    .border(0.5.dp, LocalThemePalette.current.cardBorder, LocalThemePalette.current.shape(14))
                    .clickable(onClick = onHideOverlay)
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(Icons.Rounded.VisibilityOff, contentDescription = null, tint = MikaColors.TextPrimary)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Hide edge handle", style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}
