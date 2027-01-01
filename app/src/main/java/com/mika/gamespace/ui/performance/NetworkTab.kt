package com.mika.gamespace.ui.performance

import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SimCard
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mika.gamespace.data.DeviceStats
import com.mika.gamespace.stats.DeviceStatsMonitor
import com.mika.gamespace.ui.state.Phase1UiState
import com.mika.gamespace.ui.theme.MikaColors
import com.mika.gamespace.ui.theme.pingStatusColor
import com.mika.gamespace.ui.theme.tilePressScale
import com.mika.gamespace.ultron.MikaNetGuardService
import kotlin.math.max
import kotlin.math.roundToInt
import com.mika.gamespace.ui.theme.LocalThemePalette

@Composable
fun NetworkTab(
    state: Phase1UiState,
    stats: DeviceStats,
    livePingEnabled: Boolean,
    netGuardEnabled: Boolean,
    accent: Color,
    onToggleLivePing: (Boolean) -> Unit,
    onToggleNetGuard: (Boolean) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scrollState = rememberScrollState()
    val netGuardState by MikaNetGuardService.state.collectAsState()
    val pingColor = pingStatusColor(stats.pingMs)
    val history = stats.pingHistory
    val minPing = androidx.compose.runtime.remember(history) { history.minOrNull() }
    val maxPing = androidx.compose.runtime.remember(history) { history.maxOrNull() }
    val avgPing = androidx.compose.runtime.remember(history) {
        if (history.isNotEmpty()) history.average().roundToInt() else null
    }
    val dashEffect = androidx.compose.runtime.remember {
        PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
    }
    val linePath = androidx.compose.runtime.remember { Path() }
    val fillPath = androidx.compose.runtime.remember { Path() }
    // Keep neutral cyan for buttons when Pro Gamer red is active so red stays warning/mode-only
    val btnAccent = if (accent == MikaColors.ModeProGamer) com.mika.gamespace.ui.theme.LocalThemePalette.current.secondary else accent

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
                .clip(LocalThemePalette.current.shape(22))
                .background(LocalThemePalette.current.cardSurface)
                .border(1.dp, LocalThemePalette.current.cardBorder, LocalThemePalette.current.shape(22))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Network latency",
                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    )
                    Text(
                        text = "General internet TCP ping (not game server; no data sent)",
                        style = MaterialTheme.typography.labelSmall
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stats.pingMs?.let { "$it ms" } ?: "-- ms",
                    style = MaterialTheme.typography.titleLarge.copy(
                        color = pingColor,
                        fontWeight = FontWeight.Bold
                    )
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(144.dp)
                    .clip(LocalThemePalette.current.shape(14))
                    .background(Color(0x5512161B)),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize().padding(vertical = 12.dp, horizontal = 8.dp)) {
                    val maxMs = max(140, maxPing ?: 140).toFloat()
                    // Threshold guides: 60 ms good (green) and 120 ms high (amber)
                    val guide60Y = size.height * (1f - (60f / maxMs).coerceIn(0f, 1f) * 0.9f) - size.height * 0.05f
                    drawLine(
                        color = MikaColors.StatusGoodGreen.copy(alpha = 0.28f),
                        start = Offset(0f, guide60Y),
                        end = Offset(size.width, guide60Y),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = dashEffect
                    )
                    val guide120Y = size.height * (1f - (120f / maxMs).coerceIn(0f, 1f) * 0.9f) - size.height * 0.05f
                    drawLine(
                        color = MikaColors.StatusWarnAmber.copy(alpha = 0.28f),
                        start = Offset(0f, guide120Y),
                        end = Offset(size.width, guide120Y),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = dashEffect
                    )

                    if (history.size >= 2) {
                        val stepX = size.width / (history.size - 1).coerceAtLeast(1)
                        linePath.rewind()
                        fillPath.rewind()
                        var lastPt = Offset.Zero

                        history.forEachIndexed { idx, value ->
                            val x = idx * stepX
                            val norm = (value / maxMs).coerceIn(0f, 1f)
                            val y = size.height * (1f - norm * 0.9f) - size.height * 0.05f
                            lastPt = Offset(x, y)
                            if (idx == 0) {
                                linePath.moveTo(x, y)
                                fillPath.moveTo(x, size.height)
                                fillPath.lineTo(x, y)
                            } else {
                                linePath.lineTo(x, y)
                                fillPath.lineTo(x, y)
                            }
                        }
                        fillPath.lineTo((history.size - 1) * stepX, size.height)
                        fillPath.close()

                        drawPath(
                            path = fillPath,
                            brush = Brush.verticalGradient(
                                listOf(pingColor.copy(alpha = 0.34f), Color.Transparent)
                            )
                        )
                        drawPath(
                            path = linePath,
                            color = pingColor,
                            style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                        if (history.size <= 45) {
                            history.forEachIndexed { idx, value ->
                                val x = idx * stepX
                                val norm = (value / maxMs).coerceIn(0f, 1f)
                                val y = size.height * (1f - norm * 0.9f) - size.height * 0.05f
                                drawCircle(pingStatusColor(value), radius = 2.2.dp.toPx(), center = Offset(x, y))
                            }
                        }
                        drawCircle(pingColor.copy(alpha = 0.38f), radius = 7.dp.toPx(), center = lastPt)
                        drawCircle(Color.White, radius = 2.6.dp.toPx(), center = lastPt)
                    } else if (history.size == 1) {
                        val norm = (history[0] / maxMs).coerceIn(0f, 1f)
                        val y = size.height * (1f - norm * 0.9f) - size.height * 0.05f
                        drawCircle(pingStatusColor(history[0]).copy(alpha = 0.4f), radius = 7.dp.toPx(), center = Offset(size.width / 2f, y))
                        drawCircle(Color.White, radius = 2.8.dp.toPx(), center = Offset(size.width / 2f, y))
                    }
                }

                if (history.size < 2) {
                    Text(
                        text = when {
                            !livePingEnabled -> "Live ping paused"
                            stats.networkType == "Offline" -> "Offline — -- ms"
                            else -> "Collecting samples…"
                        },
                        style = MaterialTheme.typography.bodySmall.copy(color = MikaColors.TextMuted)
                    )
                }
            }

            // Real collected samples summary
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                PingStatChip("Samples", "${history.size}/${DeviceStatsMonitor.MAX_PING_HISTORY}", MikaColors.TextPrimary)
                PingStatChip("Min", minPing?.let { "$it ms" } ?: "--", pingStatusColor(minPing))
                PingStatChip("Avg", avgPing?.let { "$it ms" } ?: "--", pingStatusColor(avgPing))
                PingStatChip("Max", maxPing?.let { "$it ms" } ?: "--", pingStatusColor(maxPing))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Network type", style = MaterialTheme.typography.bodyMedium, color = MikaColors.TextSecondary)
                Text(
                    text = stats.networkType ?: "--",
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = if (stats.networkType == "Offline") MikaColors.ArcHeatHigh else MikaColors.TextPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                )
            }
        }

        SettingsToggleCard(
            title = "Live ping probe",
            subtitle = "Zero-payload TCP connect check to 1.1.1.1:443 / 8.8.8.8:443 while Mika Game Space or the panel is open (1s fast polling on this tab; up to 120 samples).",
            checked = livePingEnabled,
            accent = btnAccent,
            onCheckedChange = onToggleLivePing
        )

        // Net Guard local VPN firewall (OFF by default, honest internet warning + live status)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(LocalThemePalette.current.shape(22))
                .background(LocalThemePalette.current.cardSurface)
                .border(
                    1.dp,
                    if (netGuardState.isActive) MikaColors.StatusGoodGreen.copy(alpha = 0.65f)
                    else LocalThemePalette.current.cardBorder,
                    LocalThemePalette.current.shape(22)
                )
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SettingsToggleCard(
                title = "Net Guard (local VPN firewall)",
                subtitle = "Default OFF. On-device VPN active game ke alawa baaki background apps ka net drop karta hai. One-time VPN consent chahiye.",
                checked = netGuardEnabled,
                accent = btnAccent,
                onCheckedChange = onToggleNetGuard
            )
            // Mandatory honest warning: other apps lose internet while Net Guard is on
            Text(
                text = "⚠ Warning: Net Guard ON rehne par baaki saare apps (YouTube, Instagram, browser, Play Store) ka internet band ho jata hai. Sirf active game, Mika, Google TTS, GMS aur WhatsApp allowed rehte hain.",
                style = MaterialTheme.typography.labelSmall.copy(
                    color = MikaColors.StatusWarnAmber
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(LocalThemePalette.current.shape(10))
                    .background(Color(0x26F59E0B))
                    .border(0.8.dp, MikaColors.StatusWarnAmber.copy(alpha = 0.45f), LocalThemePalette.current.shape(10))
                    .padding(horizontal = 10.dp, vertical = 7.dp)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (netGuardState.isActive) {
                        "Status: ACTIVE (${netGuardState.allowedGamePackage ?: "--"})"
                    } else if (netGuardEnabled) {
                        "Status: Armed (waiting for game)"
                    } else {
                        "Status: Off"
                    },
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = if (netGuardState.isActive) MikaColors.StatusGoodGreen else MikaColors.TextSecondary,
                        fontWeight = FontWeight.SemiBold
                    ),
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "Blocked: ${netGuardState.blockedPacketsCount} pkts",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = MikaColors.TextPrimary,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1,
                    softWrap = false
                )
            }
            if (!netGuardState.lastError.isNullOrBlank()) {
                Text(
                    text = netGuardState.lastError.orEmpty(),
                    style = MaterialTheme.typography.labelSmall.copy(color = Color(0xFFFFB4C0))
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            NetworkShortcutButton(
                icon = Icons.Rounded.Wifi,
                title = "Internet panel",
                accent = btnAccent,
                reduceEffects = state.reduceEffects,
                modifier = Modifier.weight(1f),
                onClick = {
                    val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY)
                    } else {
                        Intent(Settings.ACTION_WIFI_SETTINGS)
                    }
                    runCatching { context.startActivity(intent) }.onFailure {
                        runCatching { context.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS)) }
                            .onFailure { onShowMessage("Internet panel open nahi ho paya.") }
                    }
                }
            )
            NetworkShortcutButton(
                icon = Icons.Rounded.SimCard,
                title = "SIM settings",
                accent = btnAccent,
                reduceEffects = state.reduceEffects,
                modifier = Modifier.weight(1f),
                onClick = {
                    runCatching {
                        context.startActivity(Intent(Settings.ACTION_NETWORK_OPERATOR_SETTINGS))
                    }.onFailure {
                        runCatching { context.startActivity(Intent(Settings.ACTION_WIRELESS_SETTINGS)) }
                            .onFailure { onShowMessage("SIM settings open nahi ho payi.") }
                    }
                }
            )
        }

        Text(
            text = "Android bina system privileges ke Wi-Fi ya SIM auto-switch allow nahi karta — isliye yeh buttons seedha system settings kholte hain.",
            style = MaterialTheme.typography.labelSmall.copy(color = MikaColors.TextMuted),
            modifier = Modifier.padding(horizontal = 4.dp)
        )
    }
}

@Composable
private fun PingStatChip(label: String, value: String, valueColor: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelSmall.copy(color = MikaColors.TextMuted))
        Text(value, style = MaterialTheme.typography.labelMedium.copy(color = valueColor, fontWeight = FontWeight.Bold))
    }
}

@Composable
private fun NetworkShortcutButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    accent: Color,
    reduceEffects: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .tilePressScale(reduceEffects = reduceEffects)
            .clip(LocalThemePalette.current.shape(18))
            .background(LocalThemePalette.current.cardSurface)
            .border(1.dp, accent.copy(alpha = 0.45f), LocalThemePalette.current.shape(18))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(icon, contentDescription = null, tint = accent)
        Spacer(modifier = Modifier.width(8.dp))
        Text(title, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold))
    }
}
