package com.mika.gamespace.focus

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.PixelFormat
import android.os.Build
import android.telecom.TelecomManager
import android.telephony.TelephonyManager
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PhoneInTalk
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.mika.gamespace.data.GameSpaceRepository
import com.mika.gamespace.data.PermissionHelper
import com.mika.gamespace.mika.MikaVoiceEngine
import com.mika.gamespace.overlay.OverlayLifecycleOwner
import com.mika.gamespace.ui.theme.MikaColors
import com.mika.gamespace.ui.theme.MikaTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import com.mika.gamespace.ui.theme.LocalThemePalette

data class IncomingCallInfo(
    val displayName: String,
    val number: String?
)

/**
 * Floating "Call uthaun?" overlay banner with explicit Accept / Reject / Ignore buttons.
 * NEVER auto-answers or auto-rejects any call.
 * Requires ANSWER_PHONE_CALLS for TelecomManager.acceptRingingCall()/endCall(); if denied,
 * falls back cleanly to opening the system Phone screen / hiding the banner honestly.
 */
class MikaCallPromptOverlay(
    private val context: Context,
    private val windowManager: WindowManager
) {
    private var view: ComposeView? = null
    private var owner: OverlayLifecycleOwner? = null
    private var autoDismissJob: Job? = null
    private var phoneStateReceiver: BroadcastReceiver? = null

    fun startObserving() {
        registerPhoneStateReceiverIfPermitted()
    }

    fun stopObserving() {
        unregisterPhoneStateReceiver()
        hideBanner()
    }

    fun refreshReceiver() {
        unregisterPhoneStateReceiver()
        registerPhoneStateReceiverIfPermitted()
    }

    private fun registerPhoneStateReceiverIfPermitted() {
        if (phoneStateReceiver != null) return
        if (!PermissionHelper.hasReadPhoneState(context)) return
        val rcv = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                if (intent.action != TelephonyManager.ACTION_PHONE_STATE_CHANGED) return
                val state = intent.getStringExtra(TelephonyManager.EXTRA_STATE)
                when (state) {
                    TelephonyManager.EXTRA_STATE_RINGING -> {
                        val repo = GameSpaceRepository.get(ctx)
                        if (repo.state.value.callPromptEnabled && repo.activeGamePackage.value != null) {
                            @Suppress("DEPRECATION")
                            val num = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER)
                            onIncomingCall(ctx, num, null)
                        }
                    }
                    TelephonyManager.EXTRA_STATE_IDLE,
                    TelephonyManager.EXTRA_STATE_OFFHOOK -> {
                        com.mika.gamespace.ultron.MikaRuntime.getBrain(ctx).apex.onCallEnded()
                        dismissCallPrompt()
                    }
                }
            }
        }
        runCatching {
            val filter = IntentFilter(TelephonyManager.ACTION_PHONE_STATE_CHANGED)
            ContextCompat.registerReceiver(context, rcv, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
            phoneStateReceiver = rcv
        }
    }

    private fun unregisterPhoneStateReceiver() {
        val r = phoneStateReceiver ?: return
        phoneStateReceiver = null
        runCatching { context.unregisterReceiver(r) }
    }

    private fun hideBanner() {
        autoDismissJob?.cancel()
        autoDismissJob = null
        val v = view ?: return
        view = null
        runCatching { windowManager.removeView(v) }
        owner?.performDestroy()
        owner = null
    }

    companion object {
        val incomingCallFlow = MutableStateFlow<IncomingCallInfo?>(null)
        @Volatile
        private var lastSpokenAtMs = 0L

        fun onIncomingCall(context: Context, number: String?, contactName: String?) {
            val repo = GameSpaceRepository.get(context)
            val prefs = repo.state.value
            if (!prefs.callPromptEnabled) return

            val display = when {
                !contactName.isNullOrBlank() -> contactName
                !number.isNullOrBlank() -> number
                else -> "Unknown caller"
            }
            incomingCallFlow.value = IncomingCallInfo(displayName = display, number = number)

            val now = System.currentTimeMillis()
            if (now - lastSpokenAtMs > 10_000L) {
                lastSpokenAtMs = now
                val brain = com.mika.gamespace.ultron.MikaRuntime.getBrain(context)
                brain.apex.onRinging(contactName?.takeIf { it.isNotBlank() }, android.os.SystemClock.elapsedRealtime())
                com.mika.gamespace.ultron.MikaRuntime.setCallRingingUi(true)
            }
        }

        fun dismissCallPrompt() {
            lastSpokenAtMs = 0L
            incomingCallFlow.value = null
            com.mika.gamespace.ultron.MikaRuntime.setCallRingingUi(false)
        }

        @SuppressLint("MissingPermission")
        fun acceptRingingCallSafely(ctx: Context) {
            val tm = ctx.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
            if (PermissionHelper.hasAnswerCalls(ctx) && tm != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                runCatching {
                    @Suppress("DEPRECATION")
                    tm.acceptRingingCall()
                    return
                }
            }
            // Fallback: open the system dialer/call screen honestly
            runCatching {
                ctx.startActivity(
                    Intent(Intent.ACTION_DIAL).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
            GameSpaceRepository.get(ctx).setLatestCaptureNotice("Allow Phone Calls permission to accept directly.")
        }

        @SuppressLint("MissingPermission")
        fun endCallSafely(ctx: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
                GameSpaceRepository.get(ctx).setLatestCaptureNotice("Direct call reject requires Android 9+. Use dialer to reject.")
                runCatching {
                    ctx.startActivity(Intent(Intent.ACTION_DIAL).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
                return
            }
            val tm = ctx.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
            if (PermissionHelper.hasAnswerCalls(ctx) && tm != null) {
                runCatching {
                    @Suppress("DEPRECATION")
                    val ended = tm.endCall()
                    if (ended) return
                }
            }
            GameSpaceRepository.get(ctx).setLatestCaptureNotice("Allow Phone Calls permission to reject directly.")
        }
    }
}

@Composable
private fun CallPromptCard(
    info: IncomingCallInfo,
    canControlCalls: Boolean,
    onAccept: () -> Unit,
    onReject: () -> Unit,
    onIgnore: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .shadow(14.dp, LocalThemePalette.current.shape(20))
            .clip(LocalThemePalette.current.shape(20))
            .background(LocalThemePalette.current.panelSurface.copy(alpha = 0.95f))
            .border(1.2.dp, LocalThemePalette.current.secondary.copy(alpha = 0.75f), LocalThemePalette.current.shape(20))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(LocalThemePalette.current.secondary.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.PhoneInTalk, contentDescription = null, tint = LocalThemePalette.current.secondary, modifier = Modifier.size(20.dp))
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = "Call uthaun?",
                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold, color = LocalThemePalette.current.secondary)
                    )
                    Text(
                        text = info.displayName,
                        style = MaterialTheme.typography.bodySmall.copy(color = MikaColors.TextPrimary),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Icon(
                Icons.Rounded.Close,
                contentDescription = "Ignore",
                tint = MikaColors.TextMuted,
                modifier = Modifier.size(20.dp).clickable(onClick = onIgnore)
            )
        }

        if (!canControlCalls) {
            Text(
                text = "Grant Phone Calls permission in Focus tab for one-tap Accept/Reject.",
                style = MaterialTheme.typography.labelSmall.copy(color = MikaColors.StatusWarnAmber, fontSize = 10.sp)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(LocalThemePalette.current.shape(12))
                    .background(MikaColors.StatusGoodGreen)
                    .clickable(onClick = onAccept)
                    .padding(vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(Icons.Rounded.Call, contentDescription = null, tint = Color(0xFF041A0B), modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Accept", color = Color(0xFF041A0B), fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(LocalThemePalette.current.shape(12))
                    .background(MikaColors.ModeProGamer)
                    .clickable(onClick = onReject)
                    .padding(vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(Icons.Rounded.CallEnd, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Reject", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
            Box(
                modifier = Modifier
                    .clip(LocalThemePalette.current.shape(12))
                    .background(Color(0x552A3038))
                    .clickable(onClick = onIgnore)
                    .padding(horizontal = 14.dp, vertical = 9.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("Ignore", color = MikaColors.TextPrimary, fontWeight = FontWeight.Medium, fontSize = 12.sp)
            }
        }
    }
}
