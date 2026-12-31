package com.mika.gamespace.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.MilitaryTech
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.mika.gamespace.data.DeviceStats
import com.mika.gamespace.data.GameSpacePrefs
import com.mika.gamespace.data.PermissionsSnapshot
import com.mika.gamespace.ui.theme.MikaColors
import java.util.Locale

/**
 * Pre-match Esports Checklist Modal (inspired by Infinix X-Boost Esports Mode).
 * Shows real Android permission status and current device thermal reading before activating
 * Championship mode. Never claims CPU/GPU boost.
 */
@Composable
fun EsportsChecklistDialog(
    prefs: GameSpacePrefs,
    perms: PermissionsSnapshot,
    stats: DeviceStats,
    accent: Color,
    onConfirmActivate: () -> Unit,
    onTurnOff: () -> Unit,
    onOpenFocus: () -> Unit,
    onDismiss: () -> Unit
) {
    val active = prefs.championshipModeActive
    val isHot = (stats.temperatureCelsius ?: 0f) >= prefs.warnTempC

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(Color(0xF512161C))
                .border(1.dp, accent.copy(alpha = 0.6f), RoundedCornerShape(22.dp))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.MilitaryTech, contentDescription = null, tint = accent, modifier = Modifier.size(26.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = if (active) "Esports Mode Active" else "Esports Pre-Match Check",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                    Text(
                        text = "Focus profile only • Does not change CPU/GPU speed",
                        style = MaterialTheme.typography.labelSmall.copy(color = MikaColors.TextMuted)
                    )
                }
            }

            if (isHot) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0x33EF4444))
                        .border(1.dp, MikaColors.ArcHeatHigh.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                        .padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Warning, contentDescription = null, tint = MikaColors.ArcHeatHigh, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Phone warm: ${stats.temperatureCelsius?.let { String.format(Locale.US, "%.1f°C", it) } ?: "--"} — lower in-game graphics if needed.",
                        style = MaterialTheme.typography.labelSmall.copy(color = Color(0xFFFFC0C6))
                    )
                }
            }

            ChecklistRow(
                label = "Do Not Disturb (DND)",
                detail = if (perms.hasDndAccess) "Access granted" else "Missing DND access",
                ready = perms.hasDndAccess
            )
            ChecklistRow(
                label = "Call Silencer (no auto-reject)",
                detail = if (perms.hasCallScreeningRole) "Call screening role active" else "Optional role not set",
                ready = perms.hasCallScreeningRole
            )
            ChecklistRow(
                label = "Call Prompt (\"Call uthaun?\")",
                detail = if (perms.hasAnswerCalls) "Accept / Reject buttons ready" else "Needs phone permission (optional)",
                ready = perms.hasAnswerCalls
            )
            ChecklistRow(
                label = "Brightness Lock",
                detail = if (perms.hasWriteSettings) "Can lock at ${prefs.lockedBrightnessValue}/255" else "Missing Modify system settings",
                ready = perms.hasWriteSettings
            )
            ChecklistRow(
                label = "Mistouch / Dimmed Clock",
                detail = if (perms.hasOverlay) "Overlay ready (2s hold unlock)" else "Missing Display over other apps",
                ready = perms.hasOverlay
            )
            ChecklistRow(
                label = "Movable Mini Stats Pill",
                detail = if (prefs.statsPillEnabled) "Enabled (Temp, Bat, Ping)" else "Optional (currently off)",
                ready = prefs.statsPillEnabled
            )

            Spacer(modifier = Modifier.height(2.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = {
                    onDismiss()
                    onOpenFocus()
                }) {
                    Text("Fix perms", color = MikaColors.TextSecondary, fontSize = 12.sp)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel", color = MikaColors.TextSecondary, fontSize = 12.sp)
                    }
                    Button(
                        onClick = {
                            if (active) onTurnOff() else onConfirmActivate()
                            onDismiss()
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (active) MikaColors.ModeProGamer else accent,
                            contentColor = Color.Black
                        ),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            text = if (active) "Turn OFF" else "Enable All",
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChecklistRow(
    label: String,
    detail: String,
    ready: Boolean
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF1A2028))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (ready) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
            contentDescription = null,
            tint = if (ready) MikaColors.StatusGoodGreen else MikaColors.TextMuted,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Column {
            Text(label, style = MaterialTheme.typography.labelMedium.copy(color = MikaColors.TextPrimary))
            Text(detail, style = MaterialTheme.typography.labelSmall.copy(color = MikaColors.TextMuted))
        }
    }
}
