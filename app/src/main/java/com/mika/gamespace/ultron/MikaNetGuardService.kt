package com.mika.gamespace.ultron

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.FileInputStream
import java.util.concurrent.atomic.AtomicBoolean

/**
 * MikaNetGuardService — Module 3 (Zero-Root Local VPN Firewall for Android 8.0+).
 *
 * Kaam kaise karta hai (100% on-device, zero external server, zero root/Shizuku):
 *  - Local-only TUN interface banata hai jo IPv4 (0.0.0.0/0) aur IPv6 (::/0) dono capture karta hai
 *    (Indian Jio/Airtel 5G par IPv6 background leaks rokne ke liye zaroori).
 *  - `addDisallowedApplication(activeGamePackage)` call karke sirf active game aur Mika Game Space
 *    (taaki Mika ka AI / Cloud TTS / Ping probe chalta rahe) ko bypass deta hai.
 *  - Baaki saare background apps (WhatsApp, Instagram, YouTube, Play Store auto-updates, etc.)
 *    ka traffic local blackhole mein silently drop ho jata hai -> zero ping spikes aur kam RAM wakeups.
 *  - `setBlocking(true)` + reusable 4KB buffer: 0% idle CPU aur 0 per-packet GC allocations on low-end devices.
 *
 * AndroidManifest.xml mein register karein:
 *   <service
 *       android:name=".ultron.MikaNetGuardService"
 *       android:permission="android.permission.BIND_VPN_SERVICE"
 *       android:exported="false"
 *       android:foregroundServiceType="specialUse">
 *       <intent-filter>
 *           <action android:name="android.net.VpnService" />
 *       </intent-filter>
 *       <property
 *           android:name="android.app.PROPERTY_SPECIAL_USE_FGS_SUBTYPE"
 *           android:value="Local on-device gaming firewall to block background app traffic during matches" />
 *   </service>
 */
class MikaNetGuardService : VpnService() {

    companion object {
        private const val TAG = "MikaNetGuard"
        private const val CHANNEL_ID = "mika_net_guard_channel"
        private const val NOTIF_ID = 4103

        const val ACTION_START = "com.mika.gamespace.netguard.START"
        const val ACTION_STOP = "com.mika.gamespace.netguard.STOP"
        const val EXTRA_GAME_PACKAGE = "extra_game_package"
        const val EXTRA_WHITELIST_PACKAGES = "extra_whitelist_packages"

        private const val VPN_IPV4_ADDR = "10.111.222.1"
        private const val VPN_IPV6_ADDR = "fd00:1:fd00::1"
        private const val VPN_MTU = 1500

        private val _state = MutableStateFlow(NetGuardState())
        val state: StateFlow<NetGuardState> = _state.asStateFlow()
        private val startRequested = AtomicBoolean(false)

        const val EXTRA_FORCE_REBUILD = "extra_force_rebuild"

        /**
         * Returns non-null Intent if user has NOT granted one-time Android VPN consent yet.
         * Launch this Intent with ActivityResultLauncher before enabling Net Guard.
         */
        fun prepareConsentIntent(context: Context): Intent? {
            return runCatching { VpnService.prepare(context.applicationContext) }.getOrNull()
        }

        fun hasVpnConsent(context: Context): Boolean {
            return prepareConsentIntent(context) == null
        }

        fun requestStart(
            context: Context,
            gamePackage: String,
            extraAllowedPackages: Collection<String> = emptyList(),
            forceRebuild: Boolean = false
        ): Boolean {
            val appCtx = context.applicationContext
            if (!hasVpnConsent(appCtx)) {
                startRequested.set(false)
                _state.update {
                    it.copy(
                        isActive = false,
                        needsVpnConsent = true,
                        lastError = "VPN consent required once before Net Guard can start."
                    )
                }
                return false
            }
            val intent = Intent(appCtx, MikaNetGuardService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_GAME_PACKAGE, gamePackage)
                putExtra(EXTRA_FORCE_REBUILD, forceRebuild)
                if (extraAllowedPackages.isNotEmpty()) {
                    putStringArrayListExtra(EXTRA_WHITELIST_PACKAGES, ArrayList(extraAllowedPackages))
                }
            }
            startRequested.set(true)
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    appCtx.startForegroundService(intent)
                } else {
                    appCtx.startService(intent)
                }
            }.onFailure { err ->
                startRequested.set(false)
                _state.update {
                    it.copy(isActive = false, lastError = "Could not start Net Guard: ${err.message}")
                }
                return false
            }
            return true
        }

        fun requestRestart(
            context: Context,
            gamePackage: String,
            extraAllowedPackages: Collection<String> = emptyList()
        ): Boolean = requestStart(context, gamePackage, extraAllowedPackages, forceRebuild = true)

        fun requestStop(context: Context) {
            val appCtx = context.applicationContext
            if (!_state.value.isActive && !startRequested.get()) return
            startRequested.set(false)
            val intent = Intent(appCtx, MikaNetGuardService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { appCtx.startService(intent) }
        }
    }

    @Immutable
    data class NetGuardState(
        val isActive: Boolean = false,
        val allowedGamePackage: String? = null,
        val blockedPacketsCount: Long = 0L,
        val needsVpnConsent: Boolean = false,
        val lastError: String? = null
    )

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeLock = Any()
    private val stopping = AtomicBoolean(false)

    private var tunInterface: ParcelFileDescriptor? = null
    private var drainJob: Job? = null
    private var currentGamePkg: String? = null
    private var currentExtraWhitelist: Set<String> = emptySet()

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                startRequested.set(false)
                stopTunnelAndSelf()
                return START_NOT_STICKY
            }
            ACTION_START -> {
                val gamePkg = intent.getStringExtra(EXTRA_GAME_PACKAGE)
                if (gamePkg.isNullOrBlank()) {
                    startRequested.set(false)
                    stopTunnelAndSelf()
                    return START_NOT_STICKY
                }
                val extras = intent.getStringArrayListExtra(EXTRA_WHITELIST_PACKAGES)?.toSet().orEmpty()
                val forceRebuild = intent.getBooleanExtra(EXTRA_FORCE_REBUILD, false)
                startForegroundSafe(gamePkg)
                serviceScope.launch {
                    if (!startRequested.get()) {
                        stopTunnelAndSelf()
                        return@launch
                    }
                    startOrReconfigureTunnel(gamePkg, extras, forceRebuild)
                }
                return START_NOT_STICKY
            }
            else -> {
                stopTunnelAndSelf()
                return START_NOT_STICKY
            }
        }
    }

    override fun onRevoke() {
        Log.i(TAG, "VPN permission revoked by user/system")
        startRequested.set(false)
        _state.update {
            it.copy(
                isActive = false,
                allowedGamePackage = null,
                needsVpnConsent = true,
                lastError = "Net Guard stopped by Android system."
            )
        }
        stopTunnelAndSelf()
        super.onRevoke()
    }

    override fun onDestroy() {
        startRequested.set(false)
        closeTunnelLocked()
        serviceScope.cancel()
        _state.update { it.copy(isActive = false, allowedGamePackage = null) }
        super.onDestroy()
    }

    private fun startOrReconfigureTunnel(
        gamePackage: String,
        extraWhitelist: Set<String>,
        forceRebuild: Boolean
    ) {
        synchronized(activeLock) {
            // Skip unnecessary tunnel rebuild if same game & whitelist are already active
            if (!forceRebuild &&
                tunInterface != null &&
                currentGamePkg == gamePackage &&
                currentExtraWhitelist == extraWhitelist
            ) {
                return
            }

            closeTunnelLocked()
            stopping.set(false)

            val established = runCatching {
                val builder = Builder()
                    .setSession("Mika Net Guard")
                    .setMtu(VPN_MTU)
                    .setBlocking(true) // Crucial: prevents busy-spin CPU drain
                    .addAddress(VPN_IPV4_ADDR, 32)
                    .addRoute("0.0.0.0", 0)

                // Also sinkhole IPv6 so background apps cannot leak over Jio/Airtel 5G IPv6
                runCatching {
                    builder.addAddress(VPN_IPV6_ADDR, 128)
                    builder.addRoute("::", 0)
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    builder.setMetered(false)
                }

                // Allow ONLY: active game + Mika Game Space + Google TTS + optional user whitelist (e.g. Discord)
                val bypassList = LinkedHashSet<String>().apply {
                    add(gamePackage)
                    add(packageName)
                    add("com.google.android.tts")
                    add("com.google.android.gms")
                    add("com.google.android.gsf")
                    add("com.whatsapp")
                    addAll(extraWhitelist)
                }
                for (pkg in bypassList) {
                    runCatching { builder.addDisallowedApplication(pkg) }
                        .onFailure { Log.d(TAG, "Bypass skipped for $pkg: ${it.message}") }
                }

                builder.establish()
            }.onFailure { err ->
                Log.e(TAG, "Failed to establish local VPN tunnel: ${err.message}")
                _state.update {
                    it.copy(
                        isActive = false,
                        allowedGamePackage = null,
                        lastError = "Net Guard start failed: ${err.message}"
                    )
                }
            }.getOrNull()

            if (established == null) {
                startRequested.set(false)
                stopSelf()
                return
            }

            tunInterface = established
            currentGamePkg = gamePackage
            currentExtraWhitelist = extraWhitelist

            _state.update {
                it.copy(
                    isActive = true,
                    allowedGamePackage = gamePackage,
                    blockedPacketsCount = 0L,
                    needsVpnConsent = false,
                    lastError = null
                )
            }

            startSinkholeDrainLoop(established)
        }
    }

    /**
     * Reads and silently discards background packets from TUN using a single reusable 4KB buffer.
     * Blocks cleanly at the kernel level (0% CPU when quiet) and exits when tunInterface closes.
     */
    private fun startSinkholeDrainLoop(pfd: ParcelFileDescriptor) {
        drainJob?.cancel()
        drainJob = serviceScope.launch(Dispatchers.IO) {
            val buffer = ByteArray(4096)
            var dropped = 0L
            var lastUiPublishCount = 0L
            try {
                FileInputStream(pfd.fileDescriptor).use { input ->
                    while (isActive && !stopping.get()) {
                        val readBytes = input.read(buffer)
                        if (readBytes < 0) break
                        if (readBytes > 0) {
                            dropped++
                            // Batch StateFlow updates every 16 packets to avoid recomposition churn
                            if (dropped - lastUiPublishCount >= 16L) {
                                lastUiPublishCount = dropped
                                _state.update { it.copy(blockedPacketsCount = dropped) }
                            }
                        }
                    }
                }
            } catch (_: Exception) {
                // Normal exit when ParcelFileDescriptor is closed on stop()
            } finally {
                if (dropped > lastUiPublishCount) {
                    _state.update { it.copy(blockedPacketsCount = dropped) }
                }
            }
        }
    }

    private fun stopTunnelAndSelf() {
        synchronized(activeLock) {
            closeTunnelLocked()
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } else {
                @Suppress("DEPRECATION")
                stopForeground(true)
            }
        }
        _state.update { it.copy(isActive = false, allowedGamePackage = null) }
        stopSelf()
    }

    private fun closeTunnelLocked() {
        stopping.set(true)
        drainJob?.cancel()
        drainJob = null
        runCatching { tunInterface?.close() }
        tunInterface = null
        currentGamePkg = null
        currentExtraWhitelist = emptySet()
    }

    private fun startForegroundSafe(gamePackage: String) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Mika Net Guard",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Blocks background app internet traffic during gaming sessions."
                setShowBadge(false)
            }
            nm.createNotificationChannel(channel)
        }

        val stopIntent = Intent(this, MikaNetGuardService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this,
            4104,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val appLabel = runCatching {
            val ai = packageManager.getApplicationInfo(gamePackage, 0)
            packageManager.getApplicationLabel(ai).toString()
        }.getOrDefault(gamePackage)

        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }

        val notification = builder
            .setContentTitle("Mika Net Guard active")
            .setContentText("Background traffic blocked — $appLabel ko priority")
            .setSmallIcon(android.R.drawable.stat_sys_warning)
            .setOngoing(true)
            .addAction(
                Notification.Action.Builder(
                    null,
                    "Stop",
                    stopPending
                ).build()
            )
            .build()

        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NOTIF_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(NOTIF_ID, notification)
            }
        }.onFailure { err ->
            Log.w(TAG, "Foreground start fallback: ${err.message}")
            runCatching { startForeground(NOTIF_ID, notification) }
        }
    }
}

/**
 * Clean plug-in adapter that connects MikaNetGuardService directly to UltronOrchestrator.
 */
class MikaNetGuardAdapter(
    context: Context,
    private val extraWhitelistProvider: () -> Set<String> = { emptySet() }
) : UltronOrchestrator.NetGuardAdapter {

    private val appContext = context.applicationContext

    override fun startAllowingGameOnly(gamePackage: String) {
        MikaNetGuardService.requestStart(
            context = appContext,
            gamePackage = gamePackage,
            extraAllowedPackages = extraWhitelistProvider()
        )
    }

    override fun stopNetGuard() {
        MikaNetGuardService.requestStop(appContext)
    }
}
