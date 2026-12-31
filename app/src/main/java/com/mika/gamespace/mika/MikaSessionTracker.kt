package com.mika.gamespace.mika

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import com.mika.gamespace.data.PermissionHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Tracks v4 manual gaming session stats ("game shuru", "score", "kitni der hua")
 * and runs repeating break reminders ("30 minute break yaad dilana" / "break band").
 * Never pretends to see the game screen — reacts strictly to user-reported events.
 */
object MikaSessionTracker {

    private const val CHANNEL_ID = "mika_break_reminders"
    private const val NOTIF_ID = 4102

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    @Volatile var sessionStartMs: Long = 0L
        private set
    @Volatile var wins: Int = 0
        private set
    @Volatile var losses: Int = 0
        private set
    @Volatile var breakIntervalMinutes: Int = 0
        private set

    private var reminderJob: Job? = null
    @Volatile private var pendingDueMessage: String? = null

    fun startSession(): String {
        sessionStartMs = System.currentTimeMillis()
        wins = 0
        losses = 0
        return "All the best! Main time aur score ginti hoon."
    }

    fun elapsedMinutes(): Int? {
        val start = sessionStartMs
        if (start <= 0L) return null
        return ((System.currentTimeMillis() - start) / 60_000L).toInt().coerceAtLeast(0)
    }

    fun recordWin(): Int {
        if (sessionStartMs <= 0L) sessionStartMs = System.currentTimeMillis()
        wins += 1
        return wins
    }

    fun recordLoss(): Int {
        if (sessionStartMs <= 0L) sessionStartMs = System.currentTimeMillis()
        losses += 1
        return losses
    }

    fun scheduleBreakReminder(context: Context, minutes: Int): String {
        val clamped = minutes.coerceIn(1, 240)
        cancelBreakReminder()
        breakIntervalMinutes = clamped
        reminderJob = scope.launch {
            while (isActive) {
                delay(clamped * 60_000L)
                pendingDueMessage = "$clamped minute ho gaye! Aankhein aaram karo aur paani piyo."
            }
        }
        return "Har $clamped minute par break yaad dilaungi."
    }

    fun pollDueBreakMessage(): String? {
        val msg = pendingDueMessage ?: return null
        pendingDueMessage = null
        return msg
    }

    fun cancelBreakReminder(): String {
        reminderJob?.cancel()
        reminderJob = null
        pendingDueMessage = null
        breakIntervalMinutes = 0
        return "Theek hai, break reminder band."
    }
}
