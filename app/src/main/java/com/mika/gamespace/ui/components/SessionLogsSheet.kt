package com.mika.gamespace.ui.components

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mika.gamespace.data.SessionLog
import com.mika.gamespace.ui.theme.MikaColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.mika.gamespace.ui.theme.LocalThemePalette

@Composable
fun SessionLogsSheetContent(
    logs: List<SessionLog>,
    ultronStats: com.mika.gamespace.ultron.UltronEngine.SessionStats? = null,
    estimatedSocLoadPct: Int = -1,
    onResetUltronStats: () -> Unit = {},
    onClearAll: () -> Unit,
    onClose: () -> Unit
) {
    var selectedLogId by remember(logs) { mutableStateOf(logs.firstOrNull()?.id) }
    var lastTwoMinutesOnly by remember { mutableStateOf(false) }
    val selected = logs.firstOrNull { it.id == selectedLogId } ?: logs.firstOrNull()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text("Session logs", style = MaterialTheme.typography.titleLarge)
                Text("Temp, RAM & battery history saved locally", style = MaterialTheme.typography.bodySmall)
            }
            Row {
                if (logs.isNotEmpty()) {
                    IconButton(onClick = onClearAll) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Clear logs", tint = MikaColors.ModeProGamer)
                    }
                }
                IconButton(onClick = onClose) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = MikaColors.TextSecondary)
                }
            }
        }

        if (estimatedSocLoadPct >= 0) {
            Text(
                text = "Estimated load (thermal + current proxy): $estimatedSocLoadPct%",
                style = MaterialTheme.typography.labelSmall.copy(color = LocalThemePalette.current.secondary)
            )
        }

        if (ultronStats != null) {
            com.mika.gamespace.ultron.PostMatchReportCard(
                stats = ultronStats,
                accentColor = MikaColors.ModeProGamer,
                onResetStats = onResetUltronStats,
                onDismiss = onClose
            )
        }

        if (selected == null) {
            Text(
                text = "Abhi koi gaming session graph record nahi hua hai. Game launch karo aur kam se kam 20 sec khelne ke baad wapas aao!",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(vertical = 14.dp)
            )
            return@Column
        }

        // Quick session selector pills
        if (logs.size > 1) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                logs.take(3).forEach { log ->
                    val isSel = log.id == selected.id
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(LocalThemePalette.current.shape(10))
                            .background(if (isSel) LocalThemePalette.current.primary.copy(alpha = 0.16f) else LocalThemePalette.current.tileSurface)
                            .border(1.dp, if (isSel) LocalThemePalette.current.primary else LocalThemePalette.current.cardBorder, LocalThemePalette.current.shape(10))
                            .clickable { selectedLogId = log.id }
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        val timeStr = SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()).format(Date(log.startedAtMs))
                        Text(
                            text = "${log.gameLabel.take(8)}\n$timeStr",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                color = if (isSel) LocalThemePalette.current.primary else MikaColors.TextSecondary
                            ),
                            maxLines = 2
                        )
                    }
                }
            }
        }

        // Full session vs Last 2 minutes toggle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(LocalThemePalette.current.shape(12))
                .background(Color(0x661A1E24))
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf(false to "Full session", true to "Last 2 minutes").forEach { (isLast2, label) ->
                val active = lastTwoMinutesOnly == isLast2
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (active) MikaColors.ModeBalanced else Color.Transparent)
                        .clickable { lastTwoMinutesOnly = isLast2 }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = if (active) Color.White else MikaColors.TextSecondary,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                        )
                    )
                }
            }
        }

        val displayedSamples = remember(selected, lastTwoMinutesOnly) {
            if (!lastTwoMinutesOnly) selected.samples
            else {
                val cutoff = selected.endedAtMs - 120_000L
                selected.samples.filter { it.timestampMs >= cutoff }.ifEmpty { selected.samples.takeLast(15) }
            }
        }

        // Summary metrics
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(LocalThemePalette.current.shape(16))
                .background(LocalThemePalette.current.tileSurface)
                .border(1.dp, LocalThemePalette.current.cardBorder, LocalThemePalette.current.shape(16))
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            SummaryStat("Duration", "${selected.durationMinutes} min", MikaColors.TextPrimary)
            SummaryStat(
                "Peak temp",
                selected.peakTempC?.let { String.format(Locale.US, "%.1f°C", it) } ?: "--",
                MikaColors.ArcHeatMid
            )
            SummaryStat("Low RAM", selected.minFreeRamMb?.let { "$it MB" } ?: "--", MikaColors.ModePowerSaving)
            SummaryStat(
                "Battery",
                selected.batteryDeltaPercent?.let { "${if (it > 0) "+$it" else "$it"}%" } ?: "--",
                MikaColors.ArcBatteryGreen
            )
        }

        // Temperature graph
        TelemetryLineChart(
            title = "Battery temperature (°C)",
            values = displayedSamples.mapNotNull { it.tempC },
            lineColor = MikaColors.ArcHeatMid,
            unit = "°C"
        )

        // Free RAM graph
        TelemetryLineChart(
            title = "Free RAM (MB)",
            values = displayedSamples.mapNotNull { it.freeRamMb?.toFloat() },
            lineColor = MikaColors.ModePowerSaving,
            unit = " MB"
        )

        // Battery % graph
        TelemetryLineChart(
            title = "Battery (%)",
            values = displayedSamples.mapNotNull { it.batteryPercent?.toFloat() },
            lineColor = MikaColors.ArcBatteryGreen,
            unit = "%"
        )

        // Stability Guard warnings during session
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(LocalThemePalette.current.shape(16))
                .background(LocalThemePalette.current.tileSurface)
                .border(1.dp, LocalThemePalette.current.cardBorder, LocalThemePalette.current.shape(16))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text("Warnings (${selected.warnings.size})", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            if (selected.warnings.isEmpty()) {
                Text("No Stability Guard warnings in this session.", style = MaterialTheme.typography.bodySmall)
            } else {
                selected.warnings.forEach { w ->
                    Text(w, style = MaterialTheme.typography.labelSmall.copy(color = MikaColors.ArcHeatMid))
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "Note: Mika Game Space warns you when device is hot or low on memory; it cannot prevent another app from crashing.",
                style = MaterialTheme.typography.labelSmall.copy(color = MikaColors.TextMuted)
            )
        }
    }
}

@Composable
private fun SummaryStat(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MikaColors.TextMuted)
        Text(value, style = MaterialTheme.typography.labelMedium.copy(color = color, fontWeight = FontWeight.Bold))
    }
}

@Composable
private fun TelemetryLineChart(
    title: String,
    values: List<Float>,
    lineColor: Color,
    unit: String
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(LocalThemePalette.current.shape(16))
            .background(LocalThemePalette.current.tileSurface)
            .border(1.dp, LocalThemePalette.current.cardBorder, LocalThemePalette.current.shape(16))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(title, style = MaterialTheme.typography.labelMedium)
            val minV = values.minOrNull()
            val maxV = values.maxOrNull()
            val rangeStr = if (minV != null && maxV != null) {
                "${minV.toInt()}–${maxV.toInt()}$unit"
            } else "--"
            Text(rangeStr, style = MaterialTheme.typography.labelSmall.copy(color = lineColor, fontWeight = FontWeight.Bold))
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(82.dp)
                .heightIn(min = 72.dp),
            contentAlignment = Alignment.Center
        ) {
            if (values.size < 2) {
                Text("--", style = MaterialTheme.typography.bodySmall, color = MikaColors.TextMuted)
            } else {
                Canvas(modifier = Modifier.fillMaxSize().padding(vertical = 6.dp)) {
                    val minV = values.minOrNull() ?: 0f
                    val maxV = values.maxOrNull() ?: 1f
                    val span = (maxV - minV).coerceAtLeast(1f)
                    val stepX = size.width / (values.size - 1).coerceAtLeast(1)

                    val line = Path()
                    val fill = Path()
                    values.forEachIndexed { i, v ->
                        val x = i * stepX
                        val norm = ((v - minV) / span).coerceIn(0f, 1f)
                        val y = size.height * (1f - norm * 0.85f) - size.height * 0.07f
                        if (i == 0) {
                            line.moveTo(x, y)
                            fill.moveTo(x, size.height)
                            fill.lineTo(x, y)
                        } else {
                            line.lineTo(x, y)
                            fill.lineTo(x, y)
                        }
                    }
                    fill.lineTo((values.size - 1) * stepX, size.height)
                    fill.close()
                    drawPath(
                        fill,
                        Brush.verticalGradient(listOf(lineColor.copy(alpha = 0.28f), Color.Transparent))
                    )
                    drawPath(
                        line,
                        lineColor,
                        style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                    drawCircle(lineColor, radius = 3.dp.toPx(), center = Offset((values.size - 1) * stepX, size.height * (1f - ((values.last() - minV) / span) * 0.85f) - size.height * 0.07f))
                }
            }
        }
    }
}
