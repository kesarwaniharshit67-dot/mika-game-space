package com.mika.gamespace.ui.setup

import android.Manifest
import android.app.Activity
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.PhoneInTalk
import androidx.compose.material.icons.rounded.QueryStats
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.mika.gamespace.data.DeviceCapabilities
import com.mika.gamespace.data.PermissionHelper
import com.mika.gamespace.data.PermissionsSnapshot
import com.mika.gamespace.ui.state.AppThemeOption
import com.mika.gamespace.ui.theme.MikaColors
import com.mika.gamespace.ui.theme.backgroundColors
import com.mika.gamespace.ui.theme.LocalThemePalette
import com.mika.gamespace.ui.theme.liquidAmbientMesh
import com.mika.gamespace.ui.theme.liquidGlassSurface

private enum class SetupStep {
    RUNTIME_BATCH,
    OVERLAY,
    USAGE_ACCESS,
    DND_ACCESS,
    WRITE_SETTINGS,
    CALL_SCREENING
}

/**
 * First-launch onboarding & permission wizard.
 * - Step 1 asks normal runtime permissions together (Mic, Phone, Notifications on Android 13+).
 * - Steps 2-6 walk through special permissions one-by-one with a short Hinglish reason and live checkmarks.
 * - VPN consent (Net Guard) and MediaProjection (Screen capture) are intentionally NOT asked here.
 * - Every step and the entire Setup can be skipped; app keeps working even if denied.
 */
@Composable
fun SetupScreen(
    themeOption: AppThemeOption,
    onFinish: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val device = remember(context) { DeviceCapabilities.get(context) }

    val steps = remember(device.supportsCallScreeningRole) {
        buildList {
            add(SetupStep.RUNTIME_BATCH)
            add(SetupStep.OVERLAY)
            add(SetupStep.USAGE_ACCESS)
            add(SetupStep.DND_ACCESS)
            add(SetupStep.WRITE_SETTINGS)
            if (device.supportsCallScreeningRole) {
                add(SetupStep.CALL_SCREENING)
            }
        }
    }

    var stepIndex by remember { mutableIntStateOf(0) }
    var perms by remember { mutableStateOf(PermissionHelper.snapshot(context)) }
    var hasMic by remember { mutableStateOf(PermissionHelper.hasRecordAudio(context)) }

    val refreshPermissions = {
        perms = PermissionHelper.snapshot(context)
        hasMic = PermissionHelper.hasRecordAudio(context)
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshPermissions()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val runtimeBatchLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        refreshPermissions()
        if (stepIndex == 0) {
            val allOk = hasMic && perms.hasReadPhoneState && perms.hasAnswerCalls && perms.hasPostNotifications
            if (allOk) {
                onShowMessage("Saari basic permissions mil gayi!")
            } else {
                onShowMessage("Kuch permissions skip/deny hui — app phir bhi chalega.")
            }
        }
    }

    val callRoleLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { res ->
        refreshPermissions()
        if (res.resultCode == Activity.RESULT_OK && perms.hasCallScreeningRole) {
            onShowMessage("Call screening role allow ho gaya!")
        } else {
            onShowMessage("Call screening optional hai — skip kar sakte ho.")
        }
    }

    val tp = com.mika.gamespace.ui.theme.LocalThemePalette.current
    val isLandscape = androidx.compose.ui.platform.LocalConfiguration.current.orientation ==
        android.content.res.Configuration.ORIENTATION_LANDSCAPE
    val currentStep = steps[stepIndex.coerceIn(0, steps.lastIndex)]
    val isLastStep = stepIndex >= steps.lastIndex

    val headerBlock: @Composable () -> Unit = {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(LocalThemePalette.current.primary.copy(alpha = 0.16f))
                        .border(1.dp, LocalThemePalette.current.primary.copy(alpha = 0.65f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = LocalThemePalette.current.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Column {
                    Text(
                        text = "Mika Game Space",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                    Text(
                        text = "Quick setup • Step ${stepIndex + 1}/${steps.size}",
                        style = MaterialTheme.typography.labelSmall.copy(color = MikaColors.TextSecondary)
                    )
                }
            }
            TextButton(onClick = onFinish) {
                Text(
                    text = "Skip",
                    color = MikaColors.TextSecondary,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }

    val langAndProgressBlock: @Composable () -> Unit = {
        val setupLang = com.mika.gamespace.data.LocalAppLanguage.current
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            com.mika.gamespace.data.AppLanguage.entries.forEach { lang ->
                val selected = lang == setupLang
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(LocalThemePalette.current.shape(10))
                        .background(if (selected) LocalThemePalette.current.primary.copy(alpha = 0.16f) else LocalThemePalette.current.tileSurface.copy(alpha = 0.7f))
                        .border(
                            1.dp,
                            if (selected) LocalThemePalette.current.primary else LocalThemePalette.current.cardBorder,
                            LocalThemePalette.current.shape(10)
                        )
                        .clickable { com.mika.gamespace.data.AppLanguageStore.set(context, lang) }
                        .padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = lang.displayName,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (selected) LocalThemePalette.current.primary else MikaColors.TextPrimary
                    )
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            steps.indices.forEach { idx ->
                val active = idx == stepIndex
                val done = idx < stepIndex
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(5.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(
                            when {
                                done -> LocalThemePalette.current.primary
                                active -> LocalThemePalette.current.secondary
                                else -> Color(0x33FFFFFF)
                            }
                        )
                )
            }
        }
    }

    val deviceCardBlock: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .liquidGlassSurface(
                    shape = tp.shape(16),
                    baseColor = tp.cardSolid,
                    accent = tp.secondary,
                    alpha = 0.54f
                )
                .padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${device.displayLabel} • Android ${device.androidVersion}",
                    style = MaterialTheme.typography.labelMedium.copy(color = MikaColors.TextPrimary, fontWeight = FontWeight.SemiBold)
                )
                Text(
                    text = buildString {
                        append("${device.socLabel} • ${device.cpuCores} cores • ${device.ramLabel} • ${device.tier.label}")
                        if (device.isLowEndDevice) append("\nMika auto-tuned: 3D default OFF (manually ON kar sakte ho)")
                    },
                    style = MaterialTheme.typography.labelSmall.copy(color = MikaColors.TextSecondary)
                )
            }
            Icon(
                imageVector = Icons.Rounded.Security,
                contentDescription = null,
                tint = LocalThemePalette.current.secondary,
                modifier = Modifier.size(18.dp)
            )
        }
    }

    val stepCardBlock: @Composable () -> Unit = {
        AnimatedContent(
            targetState = currentStep,
            transitionSpec = {
                val forward = targetState.ordinal >= initialState.ordinal
                val dir = if (forward) 1 else -1
                (slideInHorizontally(tween(220)) { dir * it / 4 } + fadeIn(tween(180))) togetherWith
                    (slideOutHorizontally(tween(140)) { -dir * it / 5 } + fadeOut(tween(120)))
            },
            label = "setupStep"
        ) { step ->
            when (step) {
                SetupStep.RUNTIME_BATCH -> RuntimeBatchStepCard(
                    hasMic = hasMic,
                    perms = perms,
                    needsNotifPerm = device.supportsPostNotifications,
                    onAllowAll = {
                        val list = buildList {
                            add(Manifest.permission.RECORD_AUDIO)
                            add(Manifest.permission.READ_PHONE_STATE)
                            add(Manifest.permission.ANSWER_PHONE_CALLS)
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                add(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        }
                        runtimeBatchLauncher.launch(list.toTypedArray())
                    }
                )

                SetupStep.OVERLAY -> SpecialPermissionStepCard(
                    icon = Icons.Rounded.Layers,
                    title = "Display over other apps",
                    reason = "Game ke upar MIKA BOOST side bar, mistouch lock, stats pill aur Mika bubble dikhane ke liye zaroori hai.",
                    granted = perms.hasOverlay,
                    buttonLabel = "Allow overlay",
                    onGrant = { PermissionHelper.openOverlaySettings(context) },
                    restrictedGuide = if (device.supportsRestrictedSettings && !perms.hasOverlay) {
                        com.mika.gamespace.data.BrandCompatibilityGuide.forDevice(
                            manufacturer = device.manufacturer,
                            socFamily = device.socFamily
                        )
                    } else null,
                    onOpenAppInfo = { PermissionHelper.openAppInfoSettings(context) }
                )

                SetupStep.USAGE_ACCESS -> SpecialPermissionStepCard(
                    icon = Icons.Rounded.QueryStats,
                    title = "Usage access",
                    reason = "30-day play time ('Played X min') aur added game khulte hi side bar auto-open karne ke liye chahiye.",
                    granted = perms.hasUsageStats,
                    buttonLabel = "Allow usage access",
                    onGrant = { PermissionHelper.openUsageAccessSettings(context) },
                    restrictedGuide = if (device.supportsRestrictedSettings && !perms.hasUsageStats) {
                        com.mika.gamespace.data.BrandCompatibilityGuide.forDevice(
                            manufacturer = device.manufacturer,
                            socFamily = device.socFamily
                        )
                    } else null,
                    onOpenAppInfo = { PermissionHelper.openAppInfoSettings(context) }
                )

                SetupStep.DND_ACCESS -> SpecialPermissionStepCard(
                    icon = Icons.Rounded.NotificationsOff,
                    title = "Do Not Disturb access",
                    reason = "Gaming ke dauran pop-up notifications mute karne ke liye. Game band hote hi purani DND setting wapas lag jati hai.",
                    granted = perms.hasDndAccess,
                    buttonLabel = "Allow DND access",
                    onGrant = { PermissionHelper.openDndAccessSettings(context) },
                    restrictedGuide = if (device.supportsRestrictedSettings && !perms.hasDndAccess) {
                        com.mika.gamespace.data.BrandCompatibilityGuide.forDevice(
                            manufacturer = device.manufacturer,
                            socFamily = device.socFamily
                        )
                    } else null,
                    onOpenAppInfo = { PermissionHelper.openAppInfoSettings(context) }
                )

                SetupStep.WRITE_SETTINGS -> SpecialPermissionStepCard(
                    icon = Icons.Rounded.Tune,
                    title = "Modify system settings",
                    reason = "In-game brightness slider, brightness lock aur Power saving brightness cap ke liye chahiye.",
                    granted = perms.hasWriteSettings,
                    buttonLabel = "Allow modify settings",
                    onGrant = { PermissionHelper.openWriteSettings(context) }
                )

                SetupStep.CALL_SCREENING -> SpecialPermissionStepCard(
                    icon = Icons.Rounded.PhoneInTalk,
                    title = "Call screening role (optional)",
                    reason = "Unknown incoming SIM calls ko sirf silence karne ke liye (reject kabhi nahi). Android 10+ feature.",
                    granted = perms.hasCallScreeningRole,
                    buttonLabel = "Allow call role",
                    onGrant = {
                        val roleIntent = PermissionHelper.createCallScreeningRoleIntent(context)
                        if (roleIntent != null) {
                            callRoleLauncher.launch(roleIntent)
                        } else {
                            onShowMessage("Call screening role is device par available nahi hai.")
                        }
                    }
                )
            }
        }
    }

    val infoNoteBlock: @Composable () -> Unit = {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .liquidGlassSurface(
                    shape = tp.shape(16),
                    baseColor = tp.cardSolid,
                    accent = tp.secondary,
                    alpha = 0.44f
                )
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = "Kab kya permission maangi jayegi?",
                style = MaterialTheme.typography.labelMedium.copy(color = LocalThemePalette.current.secondary, fontWeight = FontWeight.Bold)
            )
            Text(
                text = "• VPN consent sirf Net Guard ON karne par maanga jayega (abhi nahi).\n" +
                    "• Screen Capture sirf har session/recording par hi maanga jayega.\n" +
                    "• Android 8/9 par Call Screening role available nahi hota — app crash nahi hoga.\n" +
                    "• Kisi bhi permission ko skip kar sakte ho; bina key/internet bhi app chalega.",
                style = MaterialTheme.typography.labelSmall.copy(color = MikaColors.TextSecondary, lineHeight = 15.sp)
            )
        }
    }

    val navRowBlock: @Composable () -> Unit = {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (stepIndex > 0) {
                OutlinedButton(
                    onClick = { stepIndex-- },
                    modifier = Modifier.weight(1f).height(46.dp),
                    shape = LocalThemePalette.current.shape(14)
                ) {
                    Text("Back", color = MikaColors.TextPrimary)
                }
            } else {
                OutlinedButton(
                    onClick = onFinish,
                    modifier = Modifier.weight(1f).height(46.dp),
                    shape = LocalThemePalette.current.shape(14)
                ) {
                    Text("Skip setup", color = MikaColors.TextSecondary)
                }
            }

            Button(
                onClick = {
                    if (isLastStep) onFinish() else stepIndex++
                },
                modifier = Modifier.weight(1f).height(46.dp),
                shape = LocalThemePalette.current.shape(14),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isLastStep) LocalThemePalette.current.primary else LocalThemePalette.current.secondary
                )
            ) {
                Text(
                    text = if (isLastStep) "Finish" else "Next",
                    color = if (isLastStep) LocalThemePalette.current.onPrimary else Color(0xFF061015),
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(tp.bgTop, tp.bgMid, tp.bgBottom)))
            .liquidAmbientMesh(primary = tp.primary, secondary = tp.secondary, enabled = true)
            .safeDrawingPadding()
    ) {
        if (isLandscape) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Column(
                    modifier = Modifier
                        .weight(0.92f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    headerBlock()
                    langAndProgressBlock()
                    deviceCardBlock()
                    infoNoteBlock()
                }
                Column(
                    modifier = Modifier
                        .weight(1.08f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    stepCardBlock()
                    navRowBlock()
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                headerBlock()
                langAndProgressBlock()
                deviceCardBlock()
                stepCardBlock()
                infoNoteBlock()
                Spacer(modifier = Modifier.weight(1f, fill = false))
                navRowBlock()
            }
        }
    }
}

@Composable
private fun RuntimeBatchStepCard(
    hasMic: Boolean,
    perms: PermissionsSnapshot,
    needsNotifPerm: Boolean,
    onAllowAll: () -> Unit
) {
    val tp = LocalThemePalette.current
    val allGranted = hasMic && perms.hasReadPhoneState && perms.hasAnswerCalls && perms.hasPostNotifications
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlassSurface(
                shape = tp.shape(22),
                baseColor = tp.cardSolid,
                accent = if (allGranted) tp.primary else tp.secondary,
                alpha = 0.56f
            )
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Step 1: Basic permissions (ek saath)",
            style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold)
        )
        Text(
            text = "Mic, Phone aur Notification permissions ek hi tap mein allow kar sakte ho. Baad mein Settings se bhi badal sakte ho.",
            style = MaterialTheme.typography.bodySmall.copy(color = MikaColors.TextSecondary)
        )

        PermissionCheckRow(
            label = "Microphone",
            reason = "Mika se voice commands bolne ke liye",
            granted = hasMic
        )
        PermissionCheckRow(
            label = "Phone calls",
            reason = "\"Call uthaun?\" banner ke Accept/Reject ke liye (kabhi auto nahi)",
            granted = perms.hasReadPhoneState && perms.hasAnswerCalls
        )
        PermissionCheckRow(
            label = "Notifications",
            reason = if (needsNotifPerm) "Overlay, heat alert aur timers dikhane ke liye" else "Android 12 ya niche par auto-allowed",
            granted = perms.hasPostNotifications
        )

        Spacer(modifier = Modifier.height(2.dp))
        Button(
            onClick = onAllowAll,
            enabled = !allGranted,
            modifier = Modifier.fillMaxWidth().height(48.dp),
            shape = LocalThemePalette.current.shape(14),
            colors = ButtonDefaults.buttonColors(
                containerColor = LocalThemePalette.current.primary,
                disabledContainerColor = LocalThemePalette.current.primary.copy(alpha = 0.25f)
            )
        ) {
            Text(
                text = if (allGranted) "✅ Sab permissions allowed" else "Allow Mic, Phone & Notifications",
                color = if (allGranted) MikaColors.TextPrimary else LocalThemePalette.current.onPrimary,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun SpecialPermissionStepCard(
    icon: ImageVector,
    title: String,
    reason: String,
    granted: Boolean,
    buttonLabel: String,
    onGrant: () -> Unit,
    restrictedGuide: com.mika.gamespace.data.BrandGuide? = null,
    onOpenAppInfo: (() -> Unit)? = null
) {
    val tp = LocalThemePalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlassSurface(
                shape = tp.shape(22),
                baseColor = tp.cardSolid,
                accent = if (granted) tp.primary else tp.secondary,
                alpha = 0.56f
            )
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.weight(1f)) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(LocalThemePalette.current.shape(14))
                        .background(if (granted) LocalThemePalette.current.primary.copy(alpha = 0.18f) else LocalThemePalette.current.secondary.copy(alpha = 0.14f))
                        .border(1.dp, if (granted) LocalThemePalette.current.primary else LocalThemePalette.current.secondary.copy(alpha = 0.6f), LocalThemePalette.current.shape(14)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (granted) LocalThemePalette.current.primary else LocalThemePalette.current.secondary,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold)
                )
            }
            if (granted) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = "Allowed",
                    tint = LocalThemePalette.current.primary,
                    modifier = Modifier.size(26.dp)
                )
            }
        }

        Text(
            text = reason,
            style = MaterialTheme.typography.bodyMedium.copy(color = MikaColors.TextSecondary, lineHeight = 20.sp)
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(LocalThemePalette.current.shape(14))
                .background(if (granted) LocalThemePalette.current.primary.copy(alpha = 0.18f) else LocalThemePalette.current.secondary.copy(alpha = 0.2f))
                .border(1.dp, if (granted) LocalThemePalette.current.primary else LocalThemePalette.current.secondary, LocalThemePalette.current.shape(14))
                .clickable(onClick = onGrant)
                .padding(vertical = 13.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (granted) "✅ Allowed (tap to review)" else buttonLabel,
                style = MaterialTheme.typography.labelLarge.copy(
                    color = if (granted) LocalThemePalette.current.primary else LocalThemePalette.current.secondary,
                    fontWeight = FontWeight.Bold
                )
            )
        }

        if (restrictedGuide != null && onOpenAppInfo != null && !granted) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(LocalThemePalette.current.shape(14))
                    .background(Color(0x402B2214))
                    .border(1.dp, MikaColors.ArcHeatLow.copy(alpha = 0.55f), LocalThemePalette.current.shape(14))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Toggle greyed out / \"App was denied access\"? (${restrictedGuide.skinLabel})",
                    style = MaterialTheme.typography.labelSmall.copy(color = MikaColors.ArcHeatLow, fontWeight = FontWeight.Bold)
                )
                Text(
                    text = restrictedGuide.restrictedSettingsSteps,
                    style = MaterialTheme.typography.labelSmall.copy(color = MikaColors.TextSecondary, lineHeight = 16.sp)
                )
                Text(
                    text = restrictedGuide.missingDotsTip,
                    style = MaterialTheme.typography.labelSmall.copy(color = MikaColors.TextMuted, fontSize = 10.sp)
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(LocalThemePalette.current.shape(10))
                        .background(MikaColors.ArcHeatLow.copy(alpha = 0.16f))
                        .border(1.dp, MikaColors.ArcHeatLow.copy(alpha = 0.75f), LocalThemePalette.current.shape(10))
                        .clickable(onClick = onOpenAppInfo)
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
}

@Composable
private fun PermissionCheckRow(
    label: String,
    reason: String,
    granted: Boolean
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(LocalThemePalette.current.shape(14))
            .background(Color(0x4410141A))
            .border(1.dp, if (granted) LocalThemePalette.current.primary.copy(alpha = 0.45f) else LocalThemePalette.current.cardBorder, LocalThemePalette.current.shape(14))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(text = if (granted) "✅" else "⚪", fontSize = 16.sp)
        Column(modifier = Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.labelMedium.copy(color = MikaColors.TextPrimary, fontWeight = FontWeight.Bold))
            Text(reason, style = MaterialTheme.typography.labelSmall.copy(color = MikaColors.TextSecondary))
        }
    }
}
