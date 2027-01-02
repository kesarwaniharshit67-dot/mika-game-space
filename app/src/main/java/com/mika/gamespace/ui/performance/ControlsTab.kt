package com.mika.gamespace.ui.performance

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import com.mika.gamespace.data.PermissionHelper
import com.mika.gamespace.data.PermissionsSnapshot
import com.mika.gamespace.ui.state.HandleSide
import com.mika.gamespace.ui.state.Phase1UiState
import com.mika.gamespace.ui.theme.LocalThemePalette
import com.mika.gamespace.ui.theme.MikaColors
import com.mika.gamespace.ui.theme.liquidGlassSurface
import kotlin.math.roundToInt

@Composable
fun ControlsTab(
    state: Phase1UiState,
    permissions: PermissionsSnapshot,
    overlayRunning: Boolean,
    warnTempC: Int,
    strongWarnTempC: Int,
    accent: Color,
    onToggleMistouch: (Boolean) -> Unit,
    dimmedClockMode: Boolean,
    statsPillEnabled: Boolean,
    launchIntroEnabled: Boolean,
    onToggleDimmedClock: (Boolean) -> Unit,
    onToggleStatsPill: (Boolean) -> Unit,
    onToggleLaunchIntro: (Boolean) -> Unit,
    onSelectHandleSide: (HandleSide) -> Unit,
    onHandleSizeChange: (Float) -> Unit,
    onHandleOpacityChange: (Float) -> Unit,
    onToggleAutoOpen: (Boolean) -> Unit,
    onTempThresholdsChange: (Int, Int) -> Unit,
    onOpenSessionLogs: () -> Unit,
    onStartOverlay: () -> Unit,
    onStopOverlay: () -> Unit,
    onRequestOverlayPermission: () -> Unit,
    onRequestUsageAccess: () -> Unit
) {
    val context = LocalContext.current
    val tp = LocalThemePalette.current
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val scrollState = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (isLandscape) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SettingsToggleCard(
                        title = "Mistouch lock",
                        subtitle = "In-game touch blocker overlay active during floating side bar (hold 2s to unlock).",
                        checked = state.mistouchLockEnabled,
                        accent = accent,
                        onCheckedChange = onToggleMistouch
                    )
                    SettingsToggleCard(
                        title = "Dimmed touch-protection clock",
                        subtitle = "Mistouch lock ko deep black screen clock (time, battery, temp, timers) mein badalta hai.",
                        checked = dimmedClockMode,
                        accent = accent,
                        onCheckedChange = onToggleDimmedClock
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SettingsToggleCard(
                        title = "Movable mini stats pill",
                        subtitle = "Draggable floating pill (Temp, Battery, Ping — tap for RAM & Hz). Overlay required.",
                        checked = statsPillEnabled,
                        accent = accent,
                        onCheckedChange = onToggleStatsPill
                    )
                    SettingsToggleCard(
                        title = "Launch intro animation",
                        subtitle = "Game launch par ~500 ms flare + \"MIKA READY\". Power saving / 42°C+ par off.",
                        checked = launchIntroEnabled,
                        accent = accent,
                        onCheckedChange = onToggleLaunchIntro
                    )
                }
            }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .liquidGlassSurface(
                    shape = tp.shape(22),
                    baseColor = tp.cardSolid,
                    accent = accent,
                    alpha = 0.56f,
                    reduceEffects = state.reduceEffects
                )
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "System side bar overlay",
                style = MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold)
            )
            Text(
                text = "Overlay: ${if (permissions.hasOverlay) "Allowed" else "Off"}  •  Usage access: ${if (permissions.hasUsageStats) "Allowed" else "Off"}",
                style = MaterialTheme.typography.bodySmall,
                color = if (permissions.hasOverlay) accent else MikaColors.TextSecondary
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(LocalThemePalette.current.shape(14))
                        .background(accent.copy(alpha = 0.18f))
                        .border(1.dp, accent, LocalThemePalette.current.shape(14))
                        .clickable {
                            if (permissions.hasOverlay) onStartOverlay() else onRequestOverlayPermission()
                        }
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (permissions.hasOverlay) "Show handle" else "Allow overlay",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, color = accent)
                    )
                }
                if (overlayRunning) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(LocalThemePalette.current.shape(14))
                            .background(Color(0x553E454E))
                            .border(1.dp, LocalThemePalette.current.cardBorder, LocalThemePalette.current.shape(14))
                            .clickable(onClick = onStopOverlay)
                            .padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Stop service",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, color = MikaColors.TextPrimary)
                        )
                    }
                } else if (!permissions.hasUsageStats) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(LocalThemePalette.current.shape(14))
                            .background(Color(0x553E454E))
                            .border(1.dp, LocalThemePalette.current.cardBorder, LocalThemePalette.current.shape(14))
                            .clickable(onClick = onRequestUsageAccess)
                            .padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Usage access",
                            style = MaterialTheme.typography.labelMedium.copy(color = MikaColors.TextPrimary)
                        )
                    }
                }
            }
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU &&
                (!permissions.hasOverlay || !permissions.hasUsageStats)
            ) {
                val dev = androidx.compose.runtime.remember(context) { com.mika.gamespace.data.DeviceCapabilities.get(context) }
                val guide = androidx.compose.runtime.remember(dev) {
                    com.mika.gamespace.data.BrandCompatibilityGuide.forDevice(dev.manufacturer, socFamily = dev.socFamily)
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(LocalThemePalette.current.shape(14))
                        .background(Color(0x402B2214))
                        .border(1.dp, MikaColors.ArcHeatLow.copy(alpha = 0.5f), LocalThemePalette.current.shape(14))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Toggle greyed out / \"App was denied access\"? (${guide.skinLabel})",
                        style = MaterialTheme.typography.labelSmall.copy(color = MikaColors.ArcHeatLow, fontWeight = FontWeight.Bold)
                    )
                    Text(
                        text = guide.restrictedSettingsSteps,
                        style = MaterialTheme.typography.labelSmall.copy(color = MikaColors.TextSecondary, lineHeight = 16.sp)
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(LocalThemePalette.current.shape(10))
                            .background(MikaColors.ArcHeatLow.copy(alpha = 0.16f))
                            .border(1.dp, MikaColors.ArcHeatLow.copy(alpha = 0.7f), LocalThemePalette.current.shape(10))
                            .clickable { PermissionHelper.openAppInfoSettings(context) }
                            .padding(vertical = 9.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Open App Info (⋮ → Allow restricted settings)",
                            style = MaterialTheme.typography.labelSmall.copy(color = MikaColors.ArcHeatLow, fontWeight = FontWeight.Bold)
                        )
                    }
                }
            }
        }

        if (!isLandscape) {
            SettingsToggleCard(
                title = "Mistouch lock",
                subtitle = "In-game touch blocker overlay active during floating side bar (hold 2s to unlock). Power/volume buttons aur system gestures 100% block nahi hote.",
                checked = state.mistouchLockEnabled,
                accent = accent,
                onCheckedChange = onToggleMistouch
            )

            SettingsToggleCard(
                title = "Dimmed touch-protection clock",
                subtitle = "Mistouch lock ko deep black screen clock (time, battery, temp, timers) mein badalta hai, burn-in shift ke sath.",
                checked = dimmedClockMode,
                accent = accent,
                onCheckedChange = onToggleDimmedClock
            )

            SettingsToggleCard(
                title = "Movable mini stats pill",
                subtitle = "Draggable floating pill (Temp, Battery, Ping — tap for RAM & Hz). Overlay permission required.",
                checked = statsPillEnabled,
                accent = accent,
                onCheckedChange = onToggleStatsPill
            )

            SettingsToggleCard(
                title = "Launch intro animation",
                subtitle = "Game launch par ~500 ms horizontal flare + \"MIKA READY\" HUD. Power saving ya 42°C+ par auto off.",
                checked = launchIntroEnabled,
                accent = accent,
                onCheckedChange = onToggleLaunchIntro
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .liquidGlassSurface(
                    shape = tp.shape(22),
                    baseColor = tp.cardSolid,
                    accent = accent,
                    alpha = 0.56f,
                    reduceEffects = state.reduceEffects
                )
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Side bar handle",
                style = MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Edge side", style = MaterialTheme.typography.bodyMedium, color = MikaColors.TextPrimary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HandleSide.entries.forEach { side ->
                        val selected = state.handleSide == side
                        Box(
                            modifier = Modifier
                                .clip(LocalThemePalette.current.shape(12))
                                .background(if (selected) accent.copy(alpha = 0.2f) else Color(0x553E454E))
                                .border(1.dp, if (selected) accent else LocalThemePalette.current.cardBorder, LocalThemePalette.current.shape(12))
                                .clickable { onSelectHandleSide(side) }
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = side.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) accent else MikaColors.TextPrimary
                            )
                        }
                    }
                }
            }

            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Handle size", style = MaterialTheme.typography.bodyMedium, color = MikaColors.TextPrimary)
                    Text("${(48 + state.handleSizeFraction * 72).roundToInt()} dp", style = MaterialTheme.typography.bodySmall, color = accent)
                }
                Slider(
                    value = state.handleSizeFraction,
                    onValueChange = onHandleSizeChange,
                    colors = SliderDefaults.colors(
                        thumbColor = accent,
                        activeTrackColor = accent,
                        inactiveTrackColor = Color(0x44FFFFFF)
                    )
                )
            }

            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Handle opacity", style = MaterialTheme.typography.bodyMedium, color = MikaColors.TextPrimary)
                    Text("${(state.handleOpacity * 100).roundToInt()}%", style = MaterialTheme.typography.bodySmall, color = accent)
                }
                Slider(
                    value = state.handleOpacity,
                    onValueChange = onHandleOpacityChange,
                    valueRange = 0.25f..1.0f,
                    colors = SliderDefaults.colors(
                        thumbColor = accent,
                        activeTrackColor = accent,
                        inactiveTrackColor = Color(0x44FFFFFF)
                    )
                )
            }
        }

        SettingsToggleCard(
            title = "Auto-open in games",
            subtitle = "Added game khulte hi MIKA BOOST handle automatically dikhayega (Usage access + Overlay needed; 1–3s delay ho sakta hai).",
            checked = state.autoOpenInGames,
            accent = accent,
            onCheckedChange = onToggleAutoOpen
        )

        // Stability Guard editable thresholds + session log viewer
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .liquidGlassSurface(
                    shape = tp.shape(22),
                    baseColor = tp.cardSolid,
                    accent = accent,
                    alpha = 0.56f,
                    reduceEffects = state.reduceEffects
                )
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Stability Guard thresholds",
                style = MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold)
            )
            Text(
                text = "Power saving mode mein warning automatically 3°C pehle aati hai. Ye app kisi dusre app ka crash rokne ka daawa nahi karta.",
                style = MaterialTheme.typography.labelSmall
            )
            Column {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Warm warning", style = MaterialTheme.typography.bodySmall, color = MikaColors.TextPrimary)
                    Text("$warnTempC°C", style = MaterialTheme.typography.bodySmall, color = MikaColors.ArcHeatLow, fontWeight = FontWeight.Bold)
                }
                Slider(
                    value = warnTempC.toFloat(),
                    onValueChange = { onTempThresholdsChange(it.roundToInt(), strongWarnTempC) },
                    valueRange = 36f..47f,
                    colors = SliderDefaults.colors(
                        thumbColor = MikaColors.ArcHeatLow,
                        activeTrackColor = MikaColors.ArcHeatLow,
                        inactiveTrackColor = Color(0x44FFFFFF)
                    )
                )
            }
            Column {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Strong heat warning", style = MaterialTheme.typography.bodySmall, color = MikaColors.TextPrimary)
                    Text("$strongWarnTempC°C", style = MaterialTheme.typography.bodySmall, color = MikaColors.ArcHeatHigh, fontWeight = FontWeight.Bold)
                }
                Slider(
                    value = strongWarnTempC.toFloat(),
                    onValueChange = { onTempThresholdsChange(warnTempC, it.roundToInt()) },
                    valueRange = (warnTempC + 1).toFloat()..52f,
                    colors = SliderDefaults.colors(
                        thumbColor = MikaColors.ArcHeatHigh,
                        activeTrackColor = MikaColors.ArcHeatHigh,
                        inactiveTrackColor = Color(0x44FFFFFF)
                    )
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(LocalThemePalette.current.shape(14))
                    .background(accent.copy(alpha = 0.16f))
                    .border(1.dp, accent, LocalThemePalette.current.shape(14))
                    .clickable(onClick = onOpenSessionLogs)
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "View session logs & graphs",
                    style = MaterialTheme.typography.labelMedium.copy(color = accent, fontWeight = FontWeight.Bold)
                )
            }
        }

        val optFallbacks by com.mika.gamespace.data.MikaAutoOptimizer.runtimeFallbacks.collectAsState()
        var optTick by androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(0) }
        val optReport = androidx.compose.runtime.remember(optTick, optFallbacks) {
            com.mika.gamespace.data.MikaAutoOptimizer.buildReport(context)
        }
        var showAllChecks by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .liquidGlassSurface(
                    shape = tp.shape(22),
                    baseColor = tp.cardSolid,
                    accent = accent,
                    alpha = 0.56f,
                    reduceEffects = state.reduceEffects
                )
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Mika AI Auto-Optimizer",
                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    )
                    Text(
                        text = "${optReport.device.socLabel} • ${optReport.device.cpuCores} cores • ${optReport.device.primaryAbi.ifBlank { "--" }} • ${optReport.device.ramLabel}",
                        style = MaterialTheme.typography.labelSmall.copy(color = MikaColors.TextSecondary)
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(LocalThemePalette.current.shape(10))
                        .background(accent.copy(alpha = 0.16f))
                        .border(1.dp, accent.copy(alpha = 0.6f), LocalThemePalette.current.shape(10))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = optReport.profile.tier.label,
                        style = MaterialTheme.typography.labelSmall.copy(color = accent, fontWeight = FontWeight.Bold)
                    )
                }
            }

            Text(
                text = "Koi feature remove nahi hota. Agar koi feature is device par supported na ho ya fail ho, to Mika automatically safe fallback aur tuned settings lagata hai (CPU/GPU overclock nahi karta).",
                style = MaterialTheme.typography.labelSmall.copy(color = MikaColors.TextSecondary)
            )

            Text(
                text = optReport.lastSummary,
                style = MaterialTheme.typography.labelSmall.copy(color = MikaColors.TextPrimary)
            )

            val visibleChecks = if (showAllChecks) optReport.checks else optReport.checks.take(4)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                visibleChecks.forEach { check ->
                    val badge = when (check.status) {
                        com.mika.gamespace.data.FeatureStatus.OK -> "✅"
                        com.mika.gamespace.data.FeatureStatus.OPTIMIZED -> "⚡"
                        com.mika.gamespace.data.FeatureStatus.FALLBACK -> "⚠️"
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(LocalThemePalette.current.shape(10))
                            .background(Color(0x4410141A))
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(badge, fontSize = 13.sp)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                check.label,
                                style = MaterialTheme.typography.labelSmall.copy(color = MikaColors.TextPrimary, fontWeight = FontWeight.Bold)
                            )
                            Text(
                                check.detail,
                                style = MaterialTheme.typography.labelSmall.copy(color = MikaColors.TextSecondary, fontSize = 10.sp)
                            )
                        }
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(LocalThemePalette.current.shape(14))
                        .background(accent.copy(alpha = 0.2f))
                        .border(1.dp, accent, LocalThemePalette.current.shape(14))
                        .clickable {
                            com.mika.gamespace.data.MikaAutoOptimizer.applyAutoOptimize(context)
                            optTick++
                        }
                        .padding(vertical = 11.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Auto-optimize now",
                        style = MaterialTheme.typography.labelMedium.copy(color = accent, fontWeight = FontWeight.Bold)
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(LocalThemePalette.current.shape(14))
                        .background(Color(0x553E454E))
                        .border(1.dp, LocalThemePalette.current.cardBorder, LocalThemePalette.current.shape(14))
                        .clickable { showAllChecks = !showAllChecks }
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (showAllChecks) "Less" else "All (${optReport.checks.size})",
                        style = MaterialTheme.typography.labelMedium.copy(color = MikaColors.TextPrimary)
                    )
                }
            }
        }

        val ignoringBat = PermissionHelper.isIgnoringBatteryOptimizations(context)
        if (!ignoringBat) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlassSurface(
                        shape = tp.shape(18),
                        baseColor = tp.cardSolid,
                        accent = accent,
                        alpha = 0.46f,
                        reduceEffects = state.reduceEffects
                    )
                    .clickable { PermissionHelper.openBatteryOptimizationSettings(context) }
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "Tip: Battery optimization off karein",
                    style = MaterialTheme.typography.labelMedium.copy(color = accent, fontWeight = FontWeight.Bold)
                )
                Text(
                    text = optReport.profile.oemKillRiskHint
                        ?: "Kuch phone brands background mein side bar service band kar sakte hain. Tap karke Unrestricted / Don't optimize choose kar sakte ho.",
                    style = MaterialTheme.typography.labelSmall.copy(color = MikaColors.TextSecondary)
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
internal fun SettingsToggleCard(
    title: String,
    subtitle: String,
    checked: Boolean,
    accent: Color,
    onCheckedChange: (Boolean) -> Unit
) {
    val tp = LocalThemePalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlassSurface(
                shape = tp.shape(22),
                baseColor = tp.cardSolid,
                accent = if (checked) accent else tp.secondary,
                alpha = if (checked) 0.56f else 0.46f,
                reduceEffects = false
            )
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.5.sp, fontWeight = FontWeight.Bold)
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = accent,
                uncheckedThumbColor = Color.White,
                uncheckedTrackColor = Color(0x55707A87),
                uncheckedBorderColor = Color.Transparent
            )
        )
    }
}
