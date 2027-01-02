package com.mika.gamespace.ui.components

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
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mika.gamespace.data.GameTimersManager
import com.mika.gamespace.ui.theme.LocalThemePalette
import com.mika.gamespace.ui.theme.MikaColors
import com.mika.gamespace.ui.theme.liquidGlassSurface

@Composable
fun TimersSheetContent(
    accent: Color,
    onShowMessage: (String) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val tp = LocalThemePalette.current
    val timers by GameTimersManager.timers.collectAsState()
    var customLabel by remember { mutableStateOf("") }
    var customMins by remember { mutableStateOf("5") }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Alarm, contentDescription = null, tint = accent)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Game / Respawn Timers (${timers.size}/${GameTimersManager.MAX_TIMERS})", style = MaterialTheme.typography.titleLarge)
            }
            IconButton(onClick = onClose) {
                Icon(Icons.Rounded.Close, contentDescription = "Close", tint = MikaColors.TextSecondary)
            }
        }

        Text("Quick presets", style = MaterialTheme.typography.labelMedium, color = MikaColors.TextSecondary)
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                "Respawn 30s" to ("Respawn" to 30),
                "Buff 2m" to ("Buff" to 120),
                "Zone 3m" to ("Zone" to 180),
                "Match 15m" to ("Match" to 900),
                "Break 30m" to ("Break" to 1800)
            ).forEach { (chipLabel, pair) ->
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(accent.copy(alpha = 0.16f))
                        .border(1.dp, accent.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                        .clickable {
                            onShowMessage(GameTimersManager.startTimer(context, pair.first, pair.second))
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(chipLabel, style = MaterialTheme.typography.labelSmall.copy(color = accent, fontWeight = FontWeight.Bold))
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = customLabel,
                onValueChange = { customLabel = it },
                label = { Text("Label") },
                placeholder = { Text("Drop / Drink") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = customMins,
                onValueChange = { customMins = it.filter { ch -> ch.isDigit() }.take(3) },
                label = { Text("Min") },
                singleLine = true,
                modifier = Modifier.width(80.dp)
            )
            TextButton(onClick = {
                val mins = customMins.toIntOrNull() ?: 5
                onShowMessage(GameTimersManager.startTimer(context, customLabel.ifBlank { "Custom" }, mins * 60))
                customLabel = ""
            }) {
                Text("Start", color = accent, fontWeight = FontWeight.Bold)
            }
        }

        if (timers.isEmpty()) {
            Text(
                "Abhi koi active timer nahi hai. Up to 4 simultaneous timers chal sakte hain — khatam hone par Mika bolkar batayegi!",
                style = MaterialTheme.typography.bodySmall
            )
        } else {
            timers.forEach { slot ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .liquidGlassSurface(
                            shape = tp.shape(14),
                            baseColor = tp.cardSolid,
                            accent = accent,
                            alpha = 0.56f
                        )
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(slot.label, style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp))
                        Text(
                            GameTimersManager.formatDuration(slot.remainingSec),
                            style = MaterialTheme.typography.headlineMedium.copy(color = accent, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        )
                    }
                    IconButton(onClick = { GameTimersManager.cancelTimer(slot.id) }) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Cancel", tint = MikaColors.ModeProGamer)
                    }
                }
            }
            TextButton(onClick = { onShowMessage(GameTimersManager.clearAll()) }) {
                Text("Clear all timers", color = MikaColors.ModeProGamer)
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
    }
}
