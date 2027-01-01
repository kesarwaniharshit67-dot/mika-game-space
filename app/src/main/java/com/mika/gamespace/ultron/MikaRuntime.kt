package com.mika.gamespace.ultron

import android.content.Context
import android.os.SystemClock
import com.mika.gamespace.data.GameSpaceRepository
import com.mika.gamespace.mika.MikaMemoryStore
import com.mika.gamespace.mika.MikaVoiceEngine
import com.mika.gamespace.mika.MikaVoiceProvider
import com.mika.gamespace.stats.DeviceStatsMonitor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Process-wide holder guaranteeing STRICTLY ONE [MikaBrain] and ONE [MikaVoiceManager]
 * across MainActivity, SidebarOverlayService, and legacy wrappers.
 * SidebarOverlayService owns starting/stopping [DeviceSensorBridge] and [UltronOrchestrator].
 */
object MikaRuntime {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    @Volatile
    private var _brain: MikaBrain? = null

    @Volatile
    private var _voiceManager: MikaVoiceManager? = null

    @Volatile
    var orchestrator: UltronOrchestrator? = null

    @Volatile
    var sensorBridge: DeviceSensorBridge? = null

    @Volatile
    var floatingMikaController: FloatingMikaController? = null

    @Volatile
    var activeScreenWatcher: MikaScreenWatcher? = null

    data class CapturePolicy(
        val allowCapture: Boolean = false,
        val ocrIntervalMs: Long = 0L,
        val allowAiVisionNow: Boolean = false,
        val activeAiModel: String = "gemini-3.5-flash-lite"
    )

    @Volatile
    var lastCapturePolicy: CapturePolicy = CapturePolicy()

    fun dispatchCapturePolicy(
        allowCapture: Boolean,
        ocrIntervalMs: Long,
        allowAiVisionNow: Boolean,
        activeAiModel: String
    ) {
        lastCapturePolicy = CapturePolicy(allowCapture, ocrIntervalMs, allowAiVisionNow, activeAiModel)
        activeScreenWatcher?.updateCapturePolicy(allowCapture, ocrIntervalMs, allowAiVisionNow, activeAiModel)
    }

    @Volatile
    var speakingListener: ((Boolean) -> Unit)? = null

    @Volatile
    var panelOpenRequestListener: ((Boolean) -> Unit)? = null

    @Volatile
    var openMainScreenListener: ((String) -> Unit)? = null

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _measuredFloat3dFps = MutableStateFlow(0)
    val measuredFloat3dFps: StateFlow<Int> = _measuredFloat3dFps.asStateFlow()

    private val _brainStatus = MutableStateFlow("MikaBrain initializing…")
    val brainStatus: StateFlow<String> = _brainStatus.asStateFlow()

    private val _lastSubtitle = MutableStateFlow<String?>(null)
    val lastSubtitle: StateFlow<String?> = _lastSubtitle.asStateFlow()

    private val _activeGameCallState = MutableStateFlow(false)
    val activeGameCallRinging: StateFlow<Boolean> = _activeGameCallState.asStateFlow()

    private val _eliteEstimatedLoadPct = MutableStateFlow(-1)
    val eliteEstimatedLoadPct: StateFlow<Int> = _eliteEstimatedLoadPct.asStateFlow()

    fun updateEliteEstimatedLoad(pct: Int) {
        _eliteEstimatedLoadPct.value = pct.coerceIn(-1, 100)
    }

    @Volatile
    private var modulesRegistered = false

    fun getBrain(context: Context): MikaBrain {
        val existing = _brain
        if (existing != null) return existing
        synchronized(this) {
            _brain?.let { return it }
            val created = MikaBrain()
            _brain = created
            hydrateFromPrefs(context.applicationContext, created)
            registerModulesIfNeeded(context.applicationContext, created)
            _brainStatus.value = created.status()
            return created
        }
    }

    fun getVoiceManager(context: Context): MikaVoiceManager {
        val existing = _voiceManager
        if (existing != null) return existing
        synchronized(this) {
            _voiceManager?.let { return it }
            val appCtx = context.applicationContext
            val cloud = MikaCloudVoiceProvider(appCtx)
            val vm = MikaVoiceManager(
                context = appCtx,
                scope = appScope,
                cloudProvider = cloud,
                onSpeakingStateChanged = { speaking ->
                    _isSpeaking.value = speaking
                    speakingListener?.invoke(speaking)
                    MikaVoiceEngine.onSpeakingChanged(speaking)
                }
            )
            val mem = MikaMemoryStore.get(appCtx).state.value
            vm.setMuted(!mem.voiceEnabled)
            vm.setVoiceTuning(mem.voiceSpeed, mem.voicePitch)
            _voiceManager = vm
            return vm
        }
    }

    fun updateMeasuredFloat3dFps(fps: Int) {
        _measuredFloat3dFps.value = fps.coerceIn(0, 120)
    }

    fun refreshBrainStatus(context: Context) {
        _brainStatus.value = getBrain(context).status()
    }

    fun setLastSubtitle(text: String?) {
        _lastSubtitle.value = text
    }

    fun setCallRingingUi(ringing: Boolean) {
        _activeGameCallState.value = ringing
    }

    fun registerModulesIfNeeded(context: Context, brain: MikaBrain) {
        synchronized(this) {
            if (modulesRegistered) return
            modulesRegistered = true
            val appCtx = context.applicationContext
            brain.register(GameSpaceCommandsModule(appCtx))
            brain.register(SessionTrackerModule(appCtx))
            brain.register(DeviceTelemetryModule(appCtx))
            brain.register(AutoOptimizerModule(appCtx))
            _brainStatus.value = brain.status()
        }
    }

    /**
     * Hydrates persisted settings into MikaBrain (personality, chattiness, cloud voice,
     * player name, muted events, Elite memory vault, device SoC/tier, and custom OCR banner words).
     */
    fun hydrateFromPrefs(context: Context, brain: MikaBrain) {
        val mem = MikaMemoryStore.get(context).state.value
        val personality = runCatching {
            UltronEngine.Personality.valueOf(mem.personalityName)
        }.getOrDefault(UltronEngine.Personality.CHEERFUL)
        val chattiness = runCatching {
            UltronEngine.Chattiness.valueOf(mem.chattinessName)
        }.getOrDefault(UltronEngine.Chattiness.NORMAL)
        val preferCloud = mem.preferCloudVoice

        brain.core.configure(mem.userName, chattiness, personality, preferCloud)
        brain.setPreferCloudVoice(preferCloud)
        brain.apex.importMuted(mem.mutedEventsCsv)
        if (mem.eliteMemory.isNotEmpty()) {
            brain.elite.importMemory(mem.eliteMemory)
        }
        runCatching {
            val info = com.mika.gamespace.data.DeviceCapabilities.get(context)
            brain.elite.remember("device_soc", info.socLabel)
            brain.elite.remember("device_tier", info.tier.label)
            brain.elite.remember("device_ram", info.ramLabel)
        }
        mem.bannerWords.forEach { (eventName, csv) ->
            val ev = UltronEngine.Event.entries.firstOrNull { it.name == eventName } ?: return@forEach
            val words = csv.split(",").map { it.trim() }.filter { it.length >= 3 }.toTypedArray()
            brain.core.setBannerWords(ev, *words)
        }
    }

    fun persistBrainState(context: Context) {
        val brain = _brain ?: return
        val mem = MikaMemoryStore.get(context)
        mem.setMutedEventsCsv(brain.apex.exportMuted())
        mem.setEliteMemory(brain.elite.exportMemory())
        mem.setPersonalityName(brain.core.personality.name)
        mem.setChattinessName(brain.core.chattiness.name)
    }

    /**
     * Used when a foreground screen (e.g. MikaScreen or Bubble) triggers brain.handle/offer while
     * SidebarOverlayService isn't actively looping yet, so MikaBrain + EliteUltron stay active.
     */
    fun flushPendingIfOrchestratorIdle(context: Context) {
        val orch = orchestrator
        if (orch != null && orch.uiState.value.isRunning) return
        val appCtx = context.applicationContext
        val brain = getBrain(appCtx)
        val vm = getVoiceManager(appCtx)
        val stats = DeviceStatsMonitor.get(appCtx).stats.value
        val now = SystemClock.elapsedRealtime()
        val tempC = stats.temperatureCelsius ?: 34f
        val freeRamMb = stats.freeRamMb ?: 1000L
        val activeGamePkg = GameSpaceRepository.get(appCtx).activeGamePackage.value
        runCatching {
            val eliteInput = EliteUltron.EliteTelemetryInput(
                now,
                tempC,
                stats.thermalHeadroom ?: -1f,
                -1,
                freeRamMb,
                0L,
                stats.pingMs ?: -1,
                stats.screenHz ?: 60,
                measuredFloat3dFps.value,
                -1,
                false,
                activeGamePkg != null,
                activeGamePkg
            )
            val directive = brain.elite.supervise(eliteInput)
            updateEliteEstimatedLoad(directive.estimatedSocLoadPct)
        }
        val state = UltronEngine.PhoneState.builder(now)
            .tempC(tempC)
            .batteryPct(stats.batteryPercent ?: 100)
            .charging(stats.isCharging)
            .freeRamMb(freeRamMb)
            .pingMs(stats.pingMs ?: -1)
            .inGame(activeGamePkg != null)
            .inMikaStudio(true)
            .screenOn(true)
            .speaking(vm.isSpeakingNow())
            .build()
        val frame = brain.tick(state)
        val cmd = frame.speech ?: return
        if (brain.shouldSpeak(cmd, now)) {
            appScope.launch {
                _lastSubtitle.value = cmd.spokenText
                MikaMemoryStore.get(appCtx).setLastReply(cmd.spokenText)
                if (cmd.interrupt) vm.stopImmediately()
                vm.speak(cmd, brain.core.personality)
            }
        }
    }

    fun syncVoiceSettings(context: Context) {
        val appCtx = context.applicationContext
        val mem = MikaMemoryStore.get(appCtx).state.value
        _voiceManager?.let { vm ->
            vm.setMuted(!mem.voiceEnabled)
            vm.setVoiceTuning(mem.voiceSpeed, mem.voicePitch)
        }
        _brain?.let { b ->
            b.setPreferCloudVoice(mem.preferCloudVoice)
        }
    }
}
