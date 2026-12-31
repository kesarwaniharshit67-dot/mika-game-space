package com.mika.gamespace.ultron

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

/**
 * PostMatchReportCard — Module 5 (Zero-Lag Frosted Glass Session & Device Health Summary).
 *
 * Shows real UltronEngine.SessionStats after a gaming session:
 *  - Win Rate, Matches, Kills, Headshots, Knocks, Best Streak
 *  - Hardware health: Peak Temp (°C), Lowest Free RAM (MB), Play Time
 *  - Uses clip(RoundedCornerShape) properly to eliminate inner rectangle artifacts,
 *    and avoids expensive GPU blur when thermal/in-game safety is active.
 */
@Composable
fun PostMatchReportCard(
    stats: UltronEngine.SessionStats,
    accentColor: Color = Color(0xFFFF3B4E),
    onResetStats: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cardShape = RoundedCornerShape(22.dp)
    val tileShape = RoundedCornerShape(14.dp)

    val totalDecided = stats.wins + stats.losses
    val winRateText = if (totalDecided > 0) {
        "${(stats.wins * 100) / totalDecided}%"
    } else {
        "--"
    }
    val playMins = (stats.totalPlayMs / 60_000L).coerceAtLeast(0L)
    val healthLabel = when {
        stats.peakTempC >= 42.0f || (stats.minFreeRamMb in 1..450) -> "Heavy Load"
        stats.peakTempC >= 39.5f || (stats.minFreeRamMb in 1..560) -> "Warm / Tight RAM"
        else -> "Cool & Smooth"
    }
    val healthColor = when (healthLabel) {
        "Heavy Load" -> Color(0xFFFF4D5A)
        "Warm / Tight RAM" -> Color(0xFFFFB74D)
        else -> Color(0xFF00E676)
    }

    // Zero-Lag Frosted Glass: translucent gradient + 1dp specular border (0 GPU blur cost)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xF2181C22),
                        Color(0xF5111316)
                    )
                )
            )
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        accentColor.copy(alpha = 0.65f),
                        Color.White.copy(alpha = 0.12f)
                    )
                ),
                shape = cardShape
            )
            .padding(18.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "MIKA SESSION REPORT",
                    color = accentColor,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.2.sp
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${playMins} min played • ${stats.matches} matches",
                    color = Color(0xFFE5E9F0),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(healthColor.copy(alpha = 0.16f))
                    .border(1.dp, healthColor.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Text(
                    text = healthLabel,
                    color = healthColor,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Row 1: Combat metrics
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            StatTile(
                label = "Kills",
                value = "${stats.kills}",
                sub = "${stats.headshots} HS",
                accent = accentColor,
                shape = tileShape,
                modifier = Modifier.weight(1f)
            )
            StatTile(
                label = "Win Rate",
                value = winRateText,
                sub = "${stats.wins}W / ${stats.losses}L",
                accent = Color(0xFF00E676),
                shape = tileShape,
                modifier = Modifier.weight(1f)
            )
            StatTile(
                label = "Best Streak",
                value = "${stats.bestStreak}x",
                sub = "${stats.knocks} knocks",
                accent = Color(0xFF38BDF8),
                shape = tileShape,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Row 2: Runtime Hardware Telemetry
        val deviceInfo = com.mika.gamespace.data.DeviceCapabilities.get(
            androidx.compose.ui.platform.LocalContext.current
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val peakTempStr = if (stats.peakTempC > 0f) {
                String.format(Locale.US, "%.1f°C", stats.peakTempC)
            } else {
                "--"
            }
            val minRamStr = if (stats.minFreeRamMb > 0L) {
                "${stats.minFreeRamMb} MB"
            } else {
                "--"
            }

            StatTile(
                label = "Peak Temp",
                value = peakTempStr,
                sub = deviceInfo.displayLabel.take(18),
                accent = Color(0xFFFFB74D),
                shape = tileShape,
                modifier = Modifier.weight(1f)
            )
            StatTile(
                label = "Min Free RAM",
                value = minRamStr,
                sub = deviceInfo.ramLabel,
                accent = Color(0xFFA78BFA),
                shape = tileShape,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onResetStats,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(text = "Reset", color = Color(0xFFB0B8C2))
            }
            Button(
                onClick = onDismiss,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = accentColor)
            ) {
                Text(text = "Done", color = Color.White, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun StatTile(
    label: String,
    value: String,
    sub: String,
    accent: Color,
    shape: RoundedCornerShape,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(shape)
            .background(Color(0xFF1C2026))
            .border(1.dp, Color(0xFF2A3038), shape)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Text(
            text = label,
            color = Color(0xFF9AA3AE),
            fontSize = 11.sp
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = value,
            color = accent,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = sub,
            color = Color(0xFFB0B8C2),
            fontSize = 11.sp
        )
    }
}
