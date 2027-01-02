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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mika.gamespace.data.PermissionsSnapshot
import com.mika.gamespace.ui.state.Phase1UiState
import com.mika.gamespace.ui.theme.LocalThemePalette
import com.mika.gamespace.ui.theme.MikaColors
import com.mika.gamespace.ui.theme.liquidGlassSurface

@Composable
fun FocusTab(
    state: Phase1UiState,
    permissions: PermissionsSnapshot,
    silenceAllIfNoContacts: Boolean,
    accent: Color,
    onToggleBlockNotifications: (Boolean) -> Unit,
    onToggleCallSilencer: (Boolean) -> Unit,
    onToggleSilenceAllNoContacts: (Boolean) -> Unit,
    callPromptEnabled: Boolean,
    callPromptVoiceEnabled: Boolean,
    onToggleCallPrompt: (Boolean) -> Unit,
    onToggleCallPromptVoice: (Boolean) -> Unit,
    onRequestPhonePermissions: () -> Unit,
    onRequestDndAccess: () -> Unit,
    onRequestCallScreeningRole: () -> Unit,
    onRequestContactsPermission: () -> Unit
) {
    val tp = LocalThemePalette.current
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val scrollState = rememberScrollState()
    val supportsCallRole = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q

    val leftCol: @Composable (Modifier) -> Unit = { mod ->
        Column(modifier = mod, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = "Call silencer",
                style = MaterialTheme.typography.labelMedium,
                color = MikaColors.TextSecondary,
                modifier = Modifier.padding(start = 6.dp)
            )
            SettingsToggleCard(
                title = "Call silencer",
                subtitle = if (supportsCallRole) {
                    "Call screening role se unknown callers ko sirf silence karega (reject kabhi nahi). Role: ${if (permissions.hasCallScreeningRole) "Granted" else "Not set"}. SIM calls only."
                } else {
                    "Android 10+ required for Call Screening role (unknown caller silence). Is device par supported nahi hai."
                },
                checked = supportsCallRole && state.callSilencerEnabled,
                accent = accent,
                onCheckedChange = { enabled ->
                    if (!supportsCallRole) {
                        onRequestCallScreeningRole()
                    } else if (enabled && !permissions.hasCallScreeningRole) {
                        onRequestCallScreeningRole()
                    } else {
                        onToggleCallSilencer(enabled)
                    }
                }
            )

            if (!permissions.hasReadContacts) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .liquidGlassSurface(
                            shape = tp.shape(16),
                            baseColor = tp.cardSolid,
                            accent = accent,
                            alpha = 0.48f,
                            reduceEffects = state.reduceEffects
                        )
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Contacts check (optional)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        Text(
                            "Saved family contacts ko silence na karein iske liye Contacts permission helpful hai.",
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(tp.shape(10))
                            .background(accent.copy(alpha = 0.2f))
                            .border(1.dp, accent, tp.shape(10))
                            .clickable(onClick = onRequestContactsPermission)
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text("Allow", style = MaterialTheme.typography.labelSmall.copy(color = accent, fontWeight = FontWeight.Bold))
                    }
                }

                SettingsToggleCard(
                    title = "Silence all calls (without Contacts)",
                    subtitle = "Default OFF: agar Contacts denied ho to saved calls galti se mute nahi hongi.",
                    checked = silenceAllIfNoContacts,
                    accent = accent,
                    onCheckedChange = onToggleSilenceAllNoContacts
                )
            }
        }
    }

    val rightCol: @Composable (Modifier) -> Unit = { mod ->
        Column(modifier = mod, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = "Block notifications",
                style = MaterialTheme.typography.labelMedium,
                color = MikaColors.TextSecondary,
                modifier = Modifier.padding(start = 6.dp)
            )
            SettingsToggleCard(
                title = "Block notifications (DND)",
                subtitle = "Do Not Disturb ON karta hai taaki gaming mein popup na aayein. DND access: ${if (permissions.hasDndAccess) "Allowed" else "Off"}.",
                checked = state.blockNotificationsEnabled,
                accent = accent,
                onCheckedChange = { enabled ->
                    if (enabled && !permissions.hasDndAccess) {
                        onRequestDndAccess()
                    } else {
                        onToggleBlockNotifications(enabled)
                    }
                }
            )

            if (!permissions.hasDndAccess) {
                val context = androidx.compose.ui.platform.LocalContext.current
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Open DND access settings",
                        style = MaterialTheme.typography.labelSmall.copy(color = accent, fontWeight = FontWeight.Bold),
                        modifier = Modifier.clickable(onClick = onRequestDndAccess)
                    )
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                        Text(
                            text = "Greyed out? Open App Info (⋮)",
                            style = MaterialTheme.typography.labelSmall.copy(color = MikaColors.ArcHeatLow, fontWeight = FontWeight.Bold),
                            modifier = Modifier.clickable {
                                com.mika.gamespace.data.PermissionHelper.openAppInfoSettings(context)
                            }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "Incoming call prompt",
                style = MaterialTheme.typography.labelMedium,
                color = MikaColors.TextSecondary,
                modifier = Modifier.padding(start = 6.dp)
            )
            SettingsToggleCard(
                title = "Call Prompt (\"Call uthaun?\")",
                subtitle = "Game mein call aane par Accept / Reject / Ignore banner dikhayega. Kabhi auto-answer ya auto-reject nahi karega.",
                checked = callPromptEnabled,
                accent = accent,
                onCheckedChange = onToggleCallPrompt
            )
            if (callPromptEnabled) {
                SettingsToggleCard(
                    title = "Voice call alert",
                    subtitle = "Incoming call par Mika bolkar puchegi: \"Call uthaun?\"",
                    checked = callPromptVoiceEnabled,
                    accent = accent,
                    onCheckedChange = onToggleCallPromptVoice
                )
                if (!permissions.hasAnswerCalls || !permissions.hasReadPhoneState) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .liquidGlassSurface(
                                shape = tp.shape(16),
                                baseColor = tp.cardSolid,
                                accent = accent,
                                alpha = 0.48f,
                                reduceEffects = state.reduceEffects
                            )
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Phone Calls permission (optional)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            Text(
                                "One-tap Accept/Reject buttons aur call state detect karne ke liye. Deny hone par bhi Ignore & dialer fallback chalega.",
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(tp.shape(10))
                                .background(accent.copy(alpha = 0.2f))
                                .border(1.dp, accent, tp.shape(10))
                                .clickable(onClick = onRequestPhonePermissions)
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text("Allow", style = MaterialTheme.typography.labelSmall.copy(color = accent, fontWeight = FontWeight.Bold))
                        }
                    }
                }
            }

            Text(
                text = "Agar koi permission deny kar do to bhi Mika Game Space normal kaam karta rahega. Game band hote hi purani DND/brightness setting restore ho jati hai.",
                style = MaterialTheme.typography.labelSmall.copy(color = MikaColors.TextMuted),
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
            )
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
            leftCol(Modifier.weight(1f))
            rightCol(Modifier.weight(1f))
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            leftCol(Modifier.fillMaxWidth())
            rightCol(Modifier.fillMaxWidth())
        }
    }
}
