package com.mika.gamespace.data

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import android.os.SystemClock
import androidx.compose.runtime.Immutable
import androidx.core.app.NotificationCompat
import com.mika.gamespace.mika.MikaMemoryStore
import com.mika.gamespace.mika.MikaVoiceEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@Immutable
data class GameTimerSlot(
    val id: Int,
    val label: String,
    val durationSec: Int,
    val endElapsedMs: Long,
    val remainingSec: Int
)

/**
 * Up to 4 simultaneous real game/respawn countdown timers (Xiaomi Game Turbo / RedMagic style).
 * Uses SystemClock.elapsedRealtime() so timers never drift on frame drops.
 * Ticks only while at least one timer is active (zero battery impact when empty).
 */
object GameTimersManager {

    const val MAX_TIMERS = 4
    private const val CHANNEL_ID = "mika_game_timers"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _timers = MutableStateFlow<List<GameTimerSlot>>(emptyList())
    val timers: StateFlow<List<GameTimerSlot>> = _timers.asStateFlow()

    private val _lastFinishedNotice = MutableStateFlow<String?>(null)
    val lastFinishedNotice: StateFlow<String?> = _lastFinishedNotice.asStateFlow()

    private val stateLock = Any()
    private var nextId = 1
    private var tickJob: Job? = null

    fun consumeNotice() {
        _lastFinishedNotice.value = null
    }

    fun startTimer(context: Context, label: String, durationSeconds: Int): String {
        val cleanSec = durationSeconds.coerceIn(5, 4 * 3600)
        val cleanLabel = label.trim().ifBlank { "Timer" }.take(18)
        synchronized(stateLock) {
            val current = _timers.value
            if (current.size >= MAX_TIMERS) {
                return "Max $MAX_TIMERS timers active hain. Pehle ek band karo."
            }
            val endMs = SystemClock.elapsedRealtime() + cleanSec * 1000L
            val slot = GameTimerSlot(
                id = nextId++,
                label = cleanLabel,
                durationSec = cleanSec,
                endElapsedMs = endMs,
                remainingSec = cleanSec
            )
            _timers.value = current + slot
        }
        ensureTicking(context.applicationContext)
        return "$cleanLabel timer set (${formatDuration(cleanSec)})."
    }

    fun cancelTimer(id: Int) {
        synchronized(stateLock) {
            _timers.value = _timers.value.filterNot { it.id == id }
            if (_timers.value.isEmpty()) {
                tickJob?.cancel()
                tickJob = null
            }
        }
    }

    fun clearAll(): String {
        val had = synchronized(stateLock) {
            val prev = _timers.value.isNotEmpty()
            _timers.value = emptyList()
            tickJob?.cancel()
            tickJob = null
            prev
        }
        return if (had) "Saare game timers band kar diye." else "Koi timer active nahi tha."
    }

    fun formatDuration(totalSec: Int): String {
        val s = totalSec.coerceAtLeast(0)
        val h = s / 3600
        val m = (s % 3600) / 60
        val sec = s % 60
        return when {
            h > 0 -> String.format(java.util.Locale.US, "%d:%02d:%02d", h, m, sec)
            else -> String.format(java.util.Locale.US, "%02d:%02d", m, sec)
        }
    }

    private fun ensureTicking(appContext: Context) {
        synchronized(stateLock) {
            if (tickJob?.isActive == true) return
            tickJob = scope.launch {
                while (isActive && _timers.value.isNotEmpty()) {
                    delay(1000L)
                    val now = SystemClock.elapsedRealtime()
                    val done = mutableListOf<GameTimerSlot>()
                    synchronized(stateLock) {
                        val alive = mutableListOf<GameTimerSlot>()
                        for (slot in _timers.value) {
                            val rem = ((slot.endElapsedMs - now + 999L) / 1000L).toInt().coerceAtLeast(0)
                            if (rem <= 0) done.add(slot) else alive.add(slot.copy(remainingSec = rem))
                        }
                        _timers.value = alive
                    }
                    for (finished in done) {
                        val msg = "${finished.label} timer khatam ho gaya!"
                        _lastFinishedNotice.value = msg
                        MikaMemoryStore.get(appContext).setLastReply(msg)
                        MikaVoiceEngine.get(appContext).speak(msg)
                        postDoneNotification(appContext, finished.id, msg)
                    }
                }
                synchronized(stateLock) { tickJob = null }
            }
        }
    }

    private fun postDoneNotification(context: Context, id: Int, msg: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !PermissionHelper.hasPostNotificationsPermission(context)
        ) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                nm.createNotificationChannel(
                    NotificationChannel(CHANNEL_ID, "Mika Game Timers", NotificationManager.IMPORTANCE_HIGH)
                )
            }
            val n = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle("Mika Timer Done")
                .setContentText(msg)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .build()
            nm.notify(5200 + (id % 50), n)
        }
    }
}
