package com.mika.gamespace.ultron

import android.app.ActivityManager
import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.display.DisplayManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.os.SystemClock
import android.view.Display
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/**
 * DeviceSensorBridge — Android 8.0+ Telemetry Bridge
 * ke liye ultra-lightweight, zero-root hardware & software telemetry reader.
 *
 * Design rules:
 *  - Battery & Screen On/Off event-driven BroadcastReceiver se read hote hain (0 polling cost).
 *  - Screen OFF par sabhi polling loops suspend ho jate hain (0 background wakeups).
 *  - Outside games & panel closed: RAM/Thermal/Display IPC skip hota hai; sirf auto-open ke liye lightweight check.
 *  - TCP Ping sirf tab chalta hai jab game foreground mein ho ya user ne panel khola ho.
 *  - Always uses SystemClock.elapsedRealtime() for UltronEngine monotonic timestamps.
 */
class DeviceSensorBridge(
    context: Context,
    private val scope: CoroutineScope
) {
    private val appContext = context.applicationContext
    private val activityManager = appContext.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    private val powerManager = appContext.getSystemService(Context.POWER_SERVICE) as PowerManager
    private val usageStatsManager = appContext.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
    private val appOpsManager = appContext.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
    private val connectivityManager = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    private val displayManager = appContext.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager

    @Immutable
    data class HardwareTelemetry(
        val tempC: Float = 34.0f,
        val thermalStatus: Int = PowerManager.THERMAL_STATUS_NONE,
        val thermalHeadroom: Float = -1.0f,
        val batteryPct: Int = 100,
        val charging: Boolean = false,
        val freeRamMb: Long = 1000L,
        val totalRamMb: Long = 3584L,
        val isLowMemory: Boolean = false,
        val screenHz: Int = 90,
        val pingMs: Int = -1,
        val networkType: String = "Offline",
        val screenOn: Boolean = true,
        val activePackage: String? = null,
        val inAddedGame: Boolean = false,
        val hasUsageStatsAccess: Boolean = false
    )

    private val _telemetry = MutableStateFlow(HardwareTelemetry())
    val telemetry: StateFlow<HardwareTelemetry> = _telemetry.asStateFlow()

    private val _screenOnFlow = MutableStateFlow(true)
    val screenOnFlow: StateFlow<Boolean> = _screenOnFlow.asStateFlow()

    private val _pingDemand = MutableStateFlow(false)
    private val _sensorDemand = MutableStateFlow(false)

    // Reusable MemoryInfo object to avoid per-tick GC allocations on low-RAM devices
    private val memoryInfo = ActivityManager.MemoryInfo()

    private val addedGamePackages = AtomicReference<Set<String>>(emptySet())
    private val manualLaunchPkg = AtomicReference<String?>(null)
    @Volatile private var manualGraceUntilMs: Long = 0L
    @Volatile private var gameExitGraceUntilMs: Long = 0L
    @Volatile private var autoOpenEnabled: Boolean = true
    @Volatile private var pingProbeEnabled: Boolean = true
    @Volatile private var forcePingWhilePanelOpen: Boolean = false
    @Volatile var externalPingProvider: (() -> Int?)? = null

    private val started = AtomicBoolean(false)
    private var sensorLoopJob: Job? = null
    private var pingLoopJob: Job? = null

    private var lastThermalHeadroomAtMs: Long = 0L
    private var cachedHeadroom: Float = -1.0f

    private val systemReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_BATTERY_CHANGED -> parseBatteryIntent(intent)
                Intent.ACTION_SCREEN_ON -> {
                    _screenOnFlow.value = true
                    _telemetry.update { it.copy(screenOn = true) }
                    refreshDemands()
                }
                Intent.ACTION_SCREEN_OFF -> {
                    _screenOnFlow.value = false
                    _telemetry.update { it.copy(screenOn = false, pingMs = -1) }
                    refreshDemands()
                }
            }
        }
    }

    private fun refreshDemands() {
        val cur = _telemetry.value
        val screenInteractive = _screenOnFlow.value
        val hasGames = addedGamePackages.get().isNotEmpty()
        _pingDemand.value = screenInteractive && pingProbeEnabled && (cur.inAddedGame || forcePingWhilePanelOpen)
        _sensorDemand.value = screenInteractive && (
            cur.inAddedGame || forcePingWhilePanelOpen || (autoOpenEnabled && hasGames)
        )
    }

    /** Game library update hone par yahan se added package names set karo. */
    fun setAddedGamePackages(packages: Set<String>) {
        addedGamePackages.set(packages.toSet())
        refreshDemands()
    }

    fun setAutoOpenEnabled(enabled: Boolean) {
        autoOpenEnabled = enabled
        refreshDemands()
    }

    /**
     * Jab user Mika Game Space se 'Launch' dabaye, 12s ka grace window deta hai
     * taaki UsageStats delay ke bawajood game turant active mana jaye.
     */
    fun notifyManualGameLaunch(packageName: String) {
        manualLaunchPkg.set(packageName)
        manualGraceUntilMs = SystemClock.elapsedRealtime() + 12_000L
        _telemetry.update {
            it.copy(activePackage = packageName, inAddedGame = true)
        }
        refreshDemands()
        if (started.get()) {
            scope.launch(Dispatchers.Default) {
                sampleSystemMetrics(lightweightOnly = false)
            }
        }
    }

    fun setPingPolicy(enabled: Boolean, forceWhilePanelOpen: Boolean = false) {
        pingProbeEnabled = enabled
        forcePingWhilePanelOpen = forceWhilePanelOpen
        refreshDemands()
    }

    fun start() {
        if (!started.compareAndSet(false, true)) return

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        val stickyBattery = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            appContext.registerReceiver(systemReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            appContext.registerReceiver(systemReceiver, filter)
        }
        if (stickyBattery != null) {
            parseBatteryIntent(stickyBattery)
        }

        val interactive = powerManager.isInteractive
        _screenOnFlow.value = interactive
        _telemetry.update {
            it.copy(
                screenOn = interactive,
                screenHz = readDisplayHz()
            )
        }
        refreshDemands()

        // Loop 1: Event-gated hardware & foreground package poll (0 wakeups while screen is off or idle without auto-open)
        sensorLoopJob = scope.launch(Dispatchers.Default) {
            while (isActive) {
                if (!_sensorDemand.value) {
                    _sensorDemand.first { it }
                    continue
                }
                val snap = _telemetry.value
                val activeMonitoring = snap.inAddedGame || forcePingWhilePanelOpen
                sampleSystemMetrics(lightweightOnly = !activeMonitoring)
                delay(if (activeMonitoring) 2_500L else 4_000L)
            }
        }

        // Loop 2: Zero-payload TCP ping probe (0 wakeups outside active game or open panel; reuses external ping when panel is open)
        pingLoopJob = scope.launch(Dispatchers.IO) {
            while (isActive) {
                if (!_pingDemand.value) {
                    val cur = _telemetry.value
                    val netType = if (cur.screenOn) readNetworkType() else cur.networkType
                    if (cur.pingMs != -1 || cur.networkType != netType) {
                        _telemetry.update { it.copy(networkType = netType, pingMs = -1) }
                    }
                    _pingDemand.first { it }
                    continue
                }
                val netType = readNetworkType()
                val sharedPing = if (forcePingWhilePanelOpen) externalPingProvider?.invoke() else null
                val ms = when {
                    netType == "Offline" -> -1
                    sharedPing != null -> sharedPing
                    else -> measureTcpPingMs()
                }
                _telemetry.update { it.copy(networkType = netType, pingMs = ms) }
                delay(if (forcePingWhilePanelOpen) 1_500L else 3_000L)
            }
        }
    }

    fun stop() {
        if (!started.compareAndSet(true, false)) return
        sensorLoopJob?.cancel()
        pingLoopJob?.cancel()
        sensorLoopJob = null
        pingLoopJob = null
        runCatching { appContext.unregisterReceiver(systemReceiver) }
    }

    /**
     * Current hardware/software state ko UltronEngine.PhoneState mein convert karta hai.
     */
    fun buildPhoneState(
        inMikaStudio: Boolean,
        speaking: Boolean,
        fighting: Boolean,
        userWants3d: Boolean,
        userWantsNetGuard: Boolean,
        userStudioFps: Int,
        gameMode: UltronEngine.GameMode
    ): UltronEngine.PhoneState {
        val snap = _telemetry.value
        val now = SystemClock.elapsedRealtime()
        return UltronEngine.PhoneState.builder(now)
            .tempC(snap.tempC)
            .thermalHeadroom(snap.thermalHeadroom)
            .batteryPct(snap.batteryPct)
            .charging(snap.charging)
            .freeRamMb(snap.freeRamMb)
            .pingMs(snap.pingMs)
            .inGame(snap.inAddedGame)
            .inMikaStudio(inMikaStudio)
            .screenOn(snap.screenOn)
            .speaking(speaking)
            .fighting(fighting)
            .userWants3d(userWants3d)
            .userWantsNetGuard(userWantsNetGuard)
            .userStudioFps(userStudioFps)
            .gameMode(gameMode)
            .activeGamePackage(if (snap.inAddedGame) snap.activePackage else null)
            .build()
    }

    private fun parseBatteryIntent(intent: Intent) {
        val tempTenths = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 340)
        val tempC = (tempTenths / 10f).coerceIn(10f, 70f)

        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        val pct = if (level >= 0 && scale > 0) ((level * 100) / scale).coerceIn(0, 100) else -1

        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

        _telemetry.update {
            it.copy(
                tempC = tempC,
                batteryPct = if (pct >= 0) pct else it.batteryPct,
                charging = isCharging
            )
        }
    }

    private fun sampleSystemMetrics(lightweightOnly: Boolean = false) {
        val nowElapsed = SystemClock.elapsedRealtime()
        val prevSnap = _telemetry.value
        val prevPkg = prevSnap.activePackage
        val prevInGame = prevSnap.inAddedGame

        // 1. Foreground package detection via UsageStatsManager (skip when auto-open off & not in game)
        val hasUsage = hasUsageStatsPermission()
        val games = addedGamePackages.get()
        var currentPkg = prevPkg
        if (hasUsage && (games.isNotEmpty() || prevInGame)) {
            val detected = queryTopPackage()
            if (detected != null && !isTransientOverlayPackage(detected)) {
                currentPkg = detected
            }
        }

        // Respect manual launch grace period while game initializes
        val manualPkg = manualLaunchPkg.get()
        if (manualPkg != null && nowElapsed <= manualGraceUntilMs && currentPkg != manualPkg) {
            if (currentPkg == null || currentPkg == appContext.packageName) {
                currentPkg = manualPkg
            }
        } else if (nowElapsed > manualGraceUntilMs) {
            manualLaunchPkg.set(null)
        }

        val rawInGame = currentPkg != null && games.contains(currentPkg)
        val inGame: Boolean
        if (rawInGame) {
            gameExitGraceUntilMs = 0L
            inGame = true
        } else if (prevInGame && currentPkg != appContext.packageName) {
            // Brief 4s debounce prevents notification shade / quick settings panels from tearing down overlays
            if (gameExitGraceUntilMs == 0L) {
                gameExitGraceUntilMs = nowElapsed + 4_000L
            }
            if (nowElapsed < gameExitGraceUntilMs) {
                currentPkg = prevPkg
                inGame = true
            } else {
                gameExitGraceUntilMs = 0L
                inGame = false
            }
        } else {
            gameExitGraceUntilMs = 0L
            inGame = false
        }

        val stateChanged = (prevPkg != currentPkg) ||
            (prevInGame != inGame) ||
            (prevSnap.hasUsageStatsAccess != hasUsage)

        if (lightweightOnly && !inGame) {
            if (stateChanged) {
                _telemetry.update {
                    it.copy(
                        activePackage = currentPkg,
                        inAddedGame = false,
                        hasUsageStatsAccess = hasUsage
                    )
                }
                refreshDemands()
            }
            return
        }

        // 2. RAM (reusing MemoryInfo instance)
        activityManager.getMemoryInfo(memoryInfo)
        val freeMb = memoryInfo.availMem / (1024L * 1024L)
        val totalMb = memoryInfo.totalMem / (1024L * 1024L)
        val lowMem = memoryInfo.lowMemory

        // 3. Thermal status & Android 11+ headroom (rate-limited to every 15s for battery efficiency)
        val thermalStatus = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            powerManager.currentThermalStatus
        } else {
            PowerManager.THERMAL_STATUS_NONE
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && (nowElapsed - lastThermalHeadroomAtMs) >= 15_000L) {
            lastThermalHeadroomAtMs = nowElapsed
            val hr = runCatching { powerManager.getThermalHeadroom(10) }.getOrDefault(Float.NaN)
            if (!hr.isNaN() && hr >= 0f) {
                cachedHeadroom = hr
            }
        }

        // 4. Display refresh rate
        val hz = readDisplayHz()

        _telemetry.update {
            it.copy(
                thermalStatus = thermalStatus,
                thermalHeadroom = cachedHeadroom,
                freeRamMb = freeMb,
                totalRamMb = totalMb,
                isLowMemory = lowMem,
                screenHz = hz,
                activePackage = currentPkg,
                inAddedGame = inGame,
                hasUsageStatsAccess = hasUsage
            )
        }
        if (prevInGame != inGame) {
            refreshDemands()
        }
    }

    private fun hasUsageStatsPermission(): Boolean {
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOpsManager.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                appContext.packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOpsManager.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                appContext.packageName
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    private fun queryTopPackage(): String? {
        return runCatching {
            val end = System.currentTimeMillis()
            val start = end - 10_000L
            val events = usageStatsManager.queryEvents(start, end) ?: return null
            val ev = UsageEvents.Event()
            var latestPkg: String? = null
            var latestTime = 0L
            while (events.hasNextEvent()) {
                events.getNextEvent(ev)
                val isForeground = ev.eventType == UsageEvents.Event.ACTIVITY_RESUMED ||
                    @Suppress("DEPRECATION")
                    (ev.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND)
                if (isForeground && ev.timeStamp >= latestTime) {
                    latestTime = ev.timeStamp
                    latestPkg = ev.packageName
                }
            }
            latestPkg
        }.getOrNull()
    }

    private fun isTransientOverlayPackage(pkg: String): Boolean {
        return pkg == "android" ||
            pkg == "com.android.systemui" ||
            pkg == "com.android.permissioncontroller" ||
            pkg == "com.google.android.permissioncontroller" ||
            pkg == "com.android.packageinstaller" ||
            pkg == "com.google.android.packageinstaller"
    }

    private fun readDisplayHz(): Int {
        return runCatching {
            val display = displayManager.getDisplay(Display.DEFAULT_DISPLAY)
            display?.refreshRate?.toInt() ?: 60
        }.getOrDefault(60)
    }

    private fun readNetworkType(): String {
        val network = connectivityManager.activeNetwork ?: return "Offline"
        val caps = connectivityManager.getNetworkCapabilities(network) ?: return "Offline"
        if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) return "Offline"
        return when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile Data"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            else -> "Connected"
        }
    }

    private suspend fun measureTcpPingMs(): Int = withContext(Dispatchers.IO) {
        val hosts = arrayOf("1.1.1.1", "8.8.8.8")
        for (host in hosts) {
            val start = SystemClock.elapsedRealtime()
            val ok = runCatching {
                Socket().use { socket ->
                    socket.connect(InetSocketAddress(host, 443), 1_500)
                }
                true
            }.getOrDefault(false)
            if (ok) {
                return@withContext (SystemClock.elapsedRealtime() - start).toInt().coerceIn(1, 999)
            }
        }
        -1
    }
}
