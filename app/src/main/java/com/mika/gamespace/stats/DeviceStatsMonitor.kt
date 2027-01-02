package com.mika.gamespace.stats

import android.app.ActivityManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.view.Display
import android.view.WindowManager
import com.mika.gamespace.data.DeviceStats
import com.mika.gamespace.data.GameSpaceRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket
import kotlin.math.roundToInt

/**
 * Shared real-time hardware & network latency monitor.
 * Never fakes values: unavailable readings remain null so UI renders "--".
 * Polling pauses automatically when no screen/overlay requests updates.
 */
class DeviceStatsMonitor private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val repo = GameSpaceRepository.get(appContext)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _stats = MutableStateFlow(DeviceStats())
    val stats: StateFlow<DeviceStats> = _stats.asStateFlow()

    private val activeClients = mutableSetOf<String>()
    private val pingHistoryLock = Any()
    private val pingHistory = ArrayDeque<Int>(MAX_PING_HISTORY)
    private val cachedMemInfo = ActivityManager.MemoryInfo()
    private var lastHeadroomAtMs = 0L
    private var cachedHeadroom: Float? = null
    @Volatile
    private var fastPing = false
    private var pollJob: Job? = null
    private var pingJob: Job? = null
    private var batteryReceiverRegistered = false

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent == null) return
            updateBatteryFromIntent(intent)
        }
    }

    @Synchronized
    fun acquire(clientId: String, includePing: Boolean = true) {
        activeClients.add(clientId)
        ensureStarted(includePing)
    }

    @Synchronized
    fun setPingActive(active: Boolean) {
        if (active && activeClients.isNotEmpty() && repo.state.value.livePingEnabled) {
            if (pingJob?.isActive != true) startPingLoop()
        } else {
            pingJob?.cancel()
            pingJob = null
        }
    }

    @Synchronized
    fun setPingFast(fast: Boolean) {
        fastPing = fast
    }

    @Synchronized
    fun release(clientId: String) {
        activeClients.remove(clientId)
        if (activeClients.isEmpty()) {
            pollJob?.cancel()
            pollJob = null
            pingJob?.cancel()
            pingJob = null
            fastPing = false
            unregisterBatteryReceiver()
        }
    }

    fun refreshNow() {
        scope.launch {
            sampleSystemStats()
        }
    }

    private fun isScreenInteractive(): Boolean {
        val pm = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
        return pm?.isInteractive ?: true
    }

    private fun ensureStarted(includePing: Boolean) {
        registerBatteryReceiver()
        if (pollJob?.isActive != true) {
            pollJob = scope.launch {
                while (isActive) {
                    if (isScreenInteractive()) {
                        sampleSystemStats()
                        delay(STATS_INTERVAL_MS)
                    } else {
                        delay(30_000L)
                    }
                }
            }
        }
        if (includePing && repo.state.value.livePingEnabled && pingJob?.isActive != true) {
            startPingLoop()
        }
    }

    private fun startPingLoop() {
        pingJob?.cancel()
        pingJob = scope.launch {
            while (isActive) {
                val intervalMs = if (fastPing) PING_FAST_INTERVAL_MS else PING_IDLE_INTERVAL_MS
                if (!isScreenInteractive()) {
                    delay(30_000L)
                    continue
                }
                if (!repo.state.value.livePingEnabled) {
                    _stats.update { it.copy(pingMs = null) }
                    delay(intervalMs)
                    continue
                }
                val netType = readNetworkType()
                if (netType == "Offline" || netType == null) {
                    _stats.update { it.copy(networkType = netType, pingMs = null) }
                    delay(intervalMs)
                    continue
                }
                val rtt = measureTcpConnectLatencyMs()
                if (rtt != null) {
                    val historySnapshot = synchronized(pingHistoryLock) {
                        if (pingHistory.size >= MAX_PING_HISTORY) pingHistory.removeFirst()
                        pingHistory.addLast(rtt)
                        pingHistory.toList()
                    }
                    _stats.update {
                        it.copy(
                            networkType = netType,
                            pingMs = rtt,
                            pingHistory = historySnapshot
                        )
                    }
                } else {
                    _stats.update { it.copy(networkType = netType, pingMs = null) }
                }
                delay(intervalMs)
            }
        }
    }

    private fun registerBatteryReceiver() {
        if (batteryReceiverRegistered) return
        val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        val sticky = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                appContext.registerReceiver(batteryReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("DEPRECATION")
                appContext.registerReceiver(batteryReceiver, filter)
            }
        }.getOrNull()
        batteryReceiverRegistered = true
        if (sticky != null) {
            updateBatteryFromIntent(sticky)
        }
    }

    private fun unregisterBatteryReceiver() {
        if (!batteryReceiverRegistered) return
        runCatching { appContext.unregisterReceiver(batteryReceiver) }
        batteryReceiverRegistered = false
    }

    private fun updateBatteryFromIntent(intent: Intent) {
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        val percent = if (level >= 0 && scale > 0) ((level * 100f) / scale).roundToInt() else null

        val tempTenths = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
        val tempC = if (tempTenths != Int.MIN_VALUE && tempTenths > -200 && tempTenths < 1200) {
            tempTenths / 10f
        } else null

        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

        _stats.update {
            it.copy(
                batteryPercent = percent,
                isCharging = charging,
                temperatureCelsius = tempC
            )
        }
    }

    private suspend fun sampleSystemStats() = withContext(Dispatchers.IO) {
        val am = appContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val hasMem = if (am != null) {
            synchronized(cachedMemInfo) {
                runCatching { am.getMemoryInfo(cachedMemInfo); true }.getOrDefault(false)
            }
        } else false
        val freeMb = if (hasMem) synchronized(cachedMemInfo) { cachedMemInfo.availMem / (1024L * 1024L) } else null
        val totalMb = if (hasMem) synchronized(cachedMemInfo) { cachedMemInfo.totalMem / (1024L * 1024L) } else null
        val lowMem = hasMem && synchronized(cachedMemInfo) { cachedMemInfo.lowMemory }

        val pm = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val thermalStatus = if (pm != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching { pm.currentThermalStatus }.getOrNull()
        } else {
            null
        }
        val nowElapsed = android.os.SystemClock.elapsedRealtime()
        if (pm != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && (nowElapsed - lastHeadroomAtMs) >= 10_000L) {
            lastHeadroomAtMs = nowElapsed
            val hr = runCatching { pm.getThermalHeadroom(10) }
                .getOrNull()
                ?.takeIf { !it.isNaN() && !it.isInfinite() && it >= 0f }
            if (hr != null) cachedHeadroom = hr
        }

        val hz = readRefreshRateHz()
        val netType = readNetworkType()

        // Only query sticky battery snapshot if the registered receiver hasn't delivered one yet
        if (_stats.value.batteryPercent == null) {
            val batteryIntent = runCatching {
                appContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            }.getOrNull()
            if (batteryIntent != null) {
                updateBatteryFromIntent(batteryIntent)
            }
        }

        _stats.update {
            it.copy(
                thermalStatus = thermalStatus,
                thermalHeadroom = cachedHeadroom,
                freeRamMb = freeMb,
                totalRamMb = totalMb,
                isLowMemory = lowMem,
                screenHz = hz,
                networkType = netType
            )
        }
    }

    private fun readRefreshRateHz(): Int? {
        return runCatching {
            val wm = appContext.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
            val display: Display? = @Suppress("DEPRECATION") wm?.defaultDisplay
            val rate = display?.refreshRate ?: return null
            if (rate > 10f && rate < 500f) rate.roundToInt() else null
        }.getOrNull()
    }

    private fun readNetworkType(): String? {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return null
        val activeNetwork = cm.activeNetwork ?: return "Offline"
        val caps = cm.getNetworkCapabilities(activeNetwork) ?: return "Offline"
        if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) return "Offline"
        return when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile Data"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            else -> "Connected"
        }
    }

    /**
     * Zero-payload TCP connect RTT probe to well-known anycast DNS endpoints.
     * Measures general network latency only (NOT game server ping).
     */
    private fun measureTcpConnectLatencyMs(): Int? {
        val targets = listOf("1.1.1.1" to 443, "8.8.8.8" to 443)
        for ((host, port) in targets) {
            val result = runCatching {
                Socket().use { socket ->
                    val startNs = System.nanoTime()
                    socket.connect(InetSocketAddress(host, port), 1500)
                    val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000L).toInt()
                    elapsedMs.coerceIn(1, 9999)
                }
            }.getOrNull()
            if (result != null) return result
        }
        return null
    }

    companion object {
        private const val STATS_INTERVAL_MS = 2_500L
        private const val PING_FAST_INTERVAL_MS = 1_000L
        private const val PING_IDLE_INTERVAL_MS = 4_000L
        const val MAX_PING_HISTORY = 120

        @Volatile
        private var instance: DeviceStatsMonitor? = null

        fun get(context: Context): DeviceStatsMonitor {
            return instance ?: synchronized(this) {
                instance ?: DeviceStatsMonitor(context).also { instance = it }
            }
        }
    }
}
