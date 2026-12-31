package com.mika.gamespace.guard

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.mika.gamespace.data.DeviceStats
import com.mika.gamespace.data.GameSpaceRepository
import com.mika.gamespace.data.PermissionHelper
import com.mika.gamespace.data.SessionLog
import com.mika.gamespace.data.SessionSample
import com.mika.gamespace.ui.state.GamingMode
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Monitors battery temperature, thermal status, RAM pressure, battery %, and charging state
 * every ~8 seconds during an active game session. Saves session log on finish.
 *
 * Never claims it can prevent another app from crashing.
 */
class StabilityGuard(private val context: Context) {

    private val repo = GameSpaceRepository.get(context)
    private val lock = Any()
    @Volatile
    private var sessionId: String? = null
    @Volatile
    private var sessionPkg: String? = null
    private var sessionLabel: String? = null
    private var sessionMode: String = GamingMode.BALANCED.title
    private var startedAtMs: Long = 0L

    private val samples = mutableListOf<SessionSample>()
    private val recordedWarnings = mutableListOf<String>()
    private val lastAlertTimeMs = mutableMapOf<String, Long>()

    init {
        createAlertChannel()
    }

    fun startSession(packageName: String, label: String, mode: GamingMode) {
        synchronized(lock) {
            if (sessionPkg == packageName && sessionId != null) return
            sessionId = SessionLogStore.newId()
            sessionPkg = packageName
            sessionLabel = label
            sessionMode = mode.title
            startedAtMs = System.currentTimeMillis()
            samples.clear()
            recordedWarnings.clear()
            lastAlertTimeMs.clear()
        }
        repo.setLatestWarning(null)
    }

    fun isSessionActive(): Boolean = sessionId != null

    fun activePackage(): String? = sessionPkg

    fun recordAndEvaluate(stats: DeviceStats, mode: GamingMode) {
        val now = System.currentTimeMillis()
        val added = synchronized(lock) {
            if (sessionId == null) return@synchronized false
            samples.add(
                SessionSample(
                    timestampMs = now,
                    tempC = stats.temperatureCelsius,
                    freeRamMb = stats.freeRamMb,
                    batteryPercent = stats.batteryPercent,
                    isCharging = stats.isCharging,
                    thermalStatus = stats.thermalStatus
                )
            )
            // Guard against unbounded memory on ultra-long sessions (keep ~2.5 hours at 8s interval)
            if (samples.size > 1100) {
                samples.removeAt(0)
            }
            true
        }
        if (!added) return

        val prefs = repo.state.value
        val warnTemp = if (mode == GamingMode.POWER_SAVING) {
            (prefs.warnTempC - 3).coerceAtLeast(36)
        } else prefs.warnTempC
        val strongTemp = if (mode == GamingMode.POWER_SAVING) {
            (prefs.strongWarnTempC - 3).coerceAtLeast(warnTemp + 1)
        } else prefs.strongWarnTempC

        val temp = stats.temperatureCelsius
        val chargeHint = if (stats.isCharging) " Charger unplug karein." else ""

        if (temp != null && temp >= strongTemp) {
            emitAlert(
                key = "temp_strong",
                title = "High Heat Alert (${String.format(Locale.US, "%.1f", temp)}°C)",
                message = "In-game graphics/FPS kam karein, heavy apps band karein aur thoda break lein.$chargeHint",
                highPriority = true,
                now = now
            )
        } else if (temp != null && temp >= warnTemp) {
            emitAlert(
                key = "temp_warn",
                title = "Phone Warm (${String.format(Locale.US, "%.1f", temp)}°C)",
                message = "Graphics/FPS thoda kam karein.$chargeHint",
                highPriority = false,
                now = now
            )
        }

        val thermal = stats.thermalStatus
        if (thermal != null && thermal >= PowerManager.THERMAL_STATUS_SEVERE) {
            emitAlert(
                key = "thermal_severe",
                title = "Thermal Warning: ${stats.thermalStatusLabel}",
                message = "Phone kaafi garam hai. Graphics/FPS kam karein aur break lein.$chargeHint",
                highPriority = true,
                now = now
            )
        }

        val freeMb = stats.freeRamMb
        val totalMb = stats.totalRamMb
        val lowRamRatio = freeMb != null && totalMb != null && totalMb > 0L && (freeMb.toFloat() / totalMb) < 0.12f
        if (stats.isLowMemory || lowRamRatio) {
            emitAlert(
                key = "low_ram",
                title = "Low Memory (${freeMb ?: "--"} MB free)",
                message = "Heavy background apps close karein taaki game smoother rahe.",
                highPriority = false,
                now = now
            )
        }

        val bat = stats.batteryPercent
        if (bat != null && bat <= 15 && !stats.isCharging) {
            emitAlert(
                key = "low_battery",
                title = "Low Battery ($bat%)",
                message = "Power saving mode on karein ya safe time par charge karein.",
                highPriority = false,
                now = now
            )
        }
    }

    suspend fun finishSession(): SessionLog? {
        val log = synchronized(lock) {
            val id = sessionId ?: return null
            val pkg = sessionPkg ?: return null
            val label = sessionLabel ?: pkg
            val endedAt = System.currentTimeMillis()
            val snapshotSamples = samples.toList()
            val snapshotWarnings = recordedWarnings.toList()
            val modeName = sessionMode
            val started = startedAtMs

            sessionId = null
            sessionPkg = null
            sessionLabel = null
            samples.clear()
            recordedWarnings.clear()

            if (snapshotSamples.size < 2) return null

            SessionLog(
                id = id,
                gamePackage = pkg,
                gameLabel = label,
                modeName = modeName,
                startedAtMs = started,
                endedAtMs = endedAt,
                warnings = snapshotWarnings,
                samples = snapshotSamples
            )
        }
        SessionLogStore.saveSession(context, log)
        repo.notifySessionLogsUpdated()
        return log
    }

    private fun emitAlert(
        key: String,
        title: String,
        message: String,
        highPriority: Boolean,
        now: Long
    ) {
        val stamp = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(now))
        val shouldEmit = synchronized(lock) {
            val last = lastAlertTimeMs[key] ?: 0L
            if (now - last < ALERT_COOLDOWN_MS) return@synchronized false
            lastAlertTimeMs[key] = now
            recordedWarnings.add("[$stamp] $title — $message")
            true
        }
        if (!shouldEmit) return
        repo.setLatestWarning("$title: $message")

        if (!PermissionHelper.hasPostNotificationsPermission(context)) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return
        val notif = NotificationCompat.Builder(context, ALERT_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_warning)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(if (highPriority) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .build()
        runCatching { nm.notify(key.hashCode(), notif) }
    }

    private fun createAlertChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                ALERT_CHANNEL_ID,
                "Stability Guard Alerts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Warns when device gets hot, low memory, or low battery during games."
            }
            nm.createNotificationChannel(channel)
        }
    }

    companion object {
        private const val ALERT_CHANNEL_ID = "mika_stability_alerts"
        private const val ALERT_COOLDOWN_MS = 180_000L // 3 min cooldown per alert type
    }
}
