package com.mika.gamespace.ultron;

import java.util.EnumMap;
import java.util.Locale;

/**
 * UltronEngine v3.0 — Mika AI & Mika Game Space ka Master Autonomous Kernel.
 *
 * Pure Java (zero Android imports), thread-safe, zero-allocation hot paths,
 * aur Kotlin se seedha call ho sakta hai.
 *
 * Tuned for mid/low-end Android devices (LMKD-safe RAM & thermal defaults).
 *   - Storage   : 128GB UFS 2.2 (fast offline .ogg voice packs)
 *   - OS        : Stock Android 14 (API 34)
 *
 * Usage:
 *   1. Har 250ms–500ms par PhoneState build karke `tick(state)` call karo.
 *   2. OCR text ya system events aane par `ingestOcrText(text, nowMs)` ya `offer(event, nowMs, payload)` bulao.
 *   3. `tick()` se milne wale `ControlFrame` ko poore app (DND, NetGuard VPN, 3D WebView, OCR, Voice, Haptics) par apply karo.
 */
public final class UltronEngine {

    // =========================================================================
    // 1. ENUMS
    // =========================================================================

    public enum Event {
        CALL,
        OOM_RISK,
        HEAT,
        BATTERY_LOW,
        PING_SPIKE,
        WIN,
        LOSS,
        STREAK,
        HEADSHOT,
        KNOCKED_DOWN,
        KILL,
        MATCH_START,
        BREAK_REMINDER,
        TIP,
        CUSTOM
    }

    public enum GameMode {
        POWER_SAVING,
        BALANCED,
        PRO_GAMER
    }

    public enum Chattiness {
        QUIET,
        NORMAL,
        CHATTY
    }

    public enum Personality {
        CHEERFUL,
        COACH,
        FUNNY
    }

    public enum RenderMode {
        OFF,              // Screen off ya user ne floating overlay band rakha hai
        PAUSED_IN_STUDIO, // App ki apni Mika Studio screen khuli hai (double 3D WebView rokne ke liye)
        SUBTITLE_ONLY,    // 3D WebView fully destroyed (low-RAM / heat guard ya lightweight mode)
        GAME_3D_15FPS,    // Warm / low battery / tight RAM par ultra-light 3D
        GAME_3D_20FPS,    // Safe in-game 3D FPS cap
        STUDIO_3D_FULL    // Mika Studio screen par user ka 30/60/90 FPS
    }

    public enum AvatarReaction {
        IDLE,
        WAVE,
        TALK,
        CHEER,
        CELEBRATE,
        COMFORT,
        WARN
    }

    public enum HapticPattern {
        NONE,
        LIGHT,
        DOUBLE_TAP,
        WARNING
    }

    public enum VoiceRoute {
        OFFLINE_CLIP_FIRST, // Fast 0ms reaction: assets/voice_pack/*.ogg -> Phone TTS
        CLOUD_FIRST,        // Dynamic AI line: Cloud TTS -> Offline clip -> Phone TTS
        PHONE_TTS_ONLY      // Offline fallback only
    }

    // =========================================================================
    // 2. HARDWARE & SOFTWARE INPUT SNAPSHOT (with Builder for clean Kotlin use)
    // =========================================================================

    public static final class PhoneState {
        public final long nowMs;             // ALWAYS SystemClock.elapsedRealtime()
        public final float tempC;            // Battery temp in Celsius (e.g. 38.5f)
        public final float thermalHeadroom;  // PowerManager.getThermalHeadroom(10); -1f if unavailable
        public final int batteryPct;         // 0..100, -1 if unknown
        public final boolean charging;
        public final long freeRamMb;         // ActivityManager availMem / (1024*1024); -1 if unknown
        public final int pingMs;             // TCP connect ms; -1 if offline/unknown
        public final boolean inGame;         // True ONLY when an added game package is foreground
        public final boolean inMikaStudio;   // True when MainActivity Mika 3D tab is foreground
        public final boolean screenOn;
        public final boolean speaking;       // True when TTS or voice clip is currently playing
        public final boolean fighting;       // True during active gunfight / fire-zone touches
        public final boolean userWants3d;    // User toggle for floating 3D over games
        public final boolean userWantsNetGuard; // User opt-in for local VpnService Net Guard
        public final int userStudioFps;      // 30, 60, or 90
        public final GameMode gameMode;
        public final String activeGamePackage; // Nullable

        private PhoneState(Builder b) {
            this.nowMs = b.nowMs;
            this.tempC = b.tempC;
            this.thermalHeadroom = b.thermalHeadroom;
            this.batteryPct = b.batteryPct;
            this.charging = b.charging;
            this.freeRamMb = b.freeRamMb;
            this.pingMs = b.pingMs;
            this.inGame = b.inGame;
            this.inMikaStudio = b.inMikaStudio;
            this.screenOn = b.screenOn;
            this.speaking = b.speaking;
            this.fighting = b.fighting;
            this.userWants3d = b.userWants3d;
            this.userWantsNetGuard = b.userWantsNetGuard;
            this.userStudioFps = b.userStudioFps;
            this.gameMode = b.gameMode != null ? b.gameMode : GameMode.BALANCED;
            this.activeGamePackage = b.activeGamePackage;
        }

        public static Builder builder(long nowMs) {
            return new Builder(nowMs);
        }

        public static final class Builder {
            private final long nowMs;
            private float tempC = 34.0f;
            private float thermalHeadroom = -1.0f;
            private int batteryPct = 100;
            private boolean charging = false;
            private long freeRamMb = 1000L;
            private int pingMs = -1;
            private boolean inGame = false;
            private boolean inMikaStudio = false;
            private boolean screenOn = true;
            private boolean speaking = false;
            private boolean fighting = false;
            private boolean userWants3d = false;
            private boolean userWantsNetGuard = false;
            private int userStudioFps = 60;
            private GameMode gameMode = GameMode.BALANCED;
            private String activeGamePackage = null;

            public Builder(long nowMs) {
                this.nowMs = nowMs;
            }

            public Builder tempC(float v) { this.tempC = v; return this; }
            public Builder thermalHeadroom(float v) { this.thermalHeadroom = v; return this; }
            public Builder batteryPct(int v) { this.batteryPct = v; return this; }
            public Builder charging(boolean v) { this.charging = v; return this; }
            public Builder freeRamMb(long v) { this.freeRamMb = v; return this; }
            public Builder pingMs(int v) { this.pingMs = v; return this; }
            public Builder inGame(boolean v) { this.inGame = v; return this; }
            public Builder inMikaStudio(boolean v) { this.inMikaStudio = v; return this; }
            public Builder screenOn(boolean v) { this.screenOn = v; return this; }
            public Builder speaking(boolean v) { this.speaking = v; return this; }
            public Builder fighting(boolean v) { this.fighting = v; return this; }
            public Builder userWants3d(boolean v) { this.userWants3d = v; return this; }
            public Builder userWantsNetGuard(boolean v) { this.userWantsNetGuard = v; return this; }
            public Builder userStudioFps(int v) { this.userStudioFps = v; return this; }
            public Builder gameMode(GameMode v) { this.gameMode = v; return this; }
            public Builder activeGamePackage(String v) { this.activeGamePackage = v; return this; }

            public PhoneState build() {
                return new PhoneState(this);
            }
        }
    }

    // =========================================================================
    // 3. SPEECH COMMAND, CONTROL FRAME & SESSION STATS
    // =========================================================================

    public static final class SpeechCommand {
        public final Event event;
        public final int priority;
        public final boolean interrupt;       // True -> stop/flush ongoing speech immediately
        public final String payload;          // Context string (temp, caller, streak, custom AI text)
        public final String clipKey;          // Key for assets/voice_pack/<clipKey>.ogg
        public final String spokenText;       // Ready-to-speak Hinglish line (never null/empty)
        public final long subtitleDurationMs; // Auto-hide duration for compact 1-line in-game caption
        public final AvatarReaction reaction;
        public final HapticPattern haptic;
        public final VoiceRoute voiceRoute;

        SpeechCommand(Event event, int priority, boolean interrupt, String payload,
                      String clipKey, String spokenText, long subtitleDurationMs,
                      AvatarReaction reaction, HapticPattern haptic, VoiceRoute voiceRoute) {
            this.event = event;
            this.priority = priority;
            this.interrupt = interrupt;
            this.payload = payload;
            this.clipKey = clipKey;
            this.spokenText = spokenText;
            this.subtitleDurationMs = subtitleDurationMs;
            this.reaction = reaction;
            this.haptic = haptic;
            this.voiceRoute = voiceRoute;
        }
    }

    public static final class ControlFrame {
        // 1. Game Session Transitions & System Controls
        public final boolean enterGameProfile;    // Edge trigger: apply DND, brightness, silencer
        public final boolean restoreSystemState;  // Edge trigger: restore previous phone settings
        public final boolean dndActive;
        public final boolean callSilencerActive;
        public final boolean brightnessLockActive;
        public final boolean netGuardVpnActive;   // Local VpnService (game exempt, background blocked)
        public final boolean keepScreenOn;

        // 2. 3D Mika WebView & UI Performance
        public final RenderMode renderMode;
        public final int targetFps;               // 0 = destroy/unload 3D WebView completely
        public final boolean useGpuBlur;          // False during gameplay or heat (Zero-Lag Glass)

        // 3. Privacy-Gated Screen Watcher, OCR & AI Vision Budget
        public final boolean allowScreenCapture;  // STRICT: false whenever outside added games
        public final long ocrIntervalMs;          // 0 = paused, 1500-2500ms in-game cropped strip
        public final boolean allowAiVisionNow;    // True only when calm + gap clear + not backed off
        public final String activeAiModel;        // Auto-rotated healthy Gemini model ID
        public final long aiBackoffRemainingMs;

        // 4. Voice, Subtitle & Reactions
        public final SpeechCommand speech;        // Null = stay silent this tick

        // 5. Predictive Device Guard Telemetry
        public final boolean ramEmergency;        // <450MB or rapid drop toward LMKD danger
        public final boolean heatEmergency;       // >=42C (39C PowerSaving) or high thermal headroom
        public final float tempTrendC;            // Positive means rising over sliding window
        public final long ramDropMb;              // Positive means RAM dropped over sliding window

        ControlFrame(
                boolean enterGameProfile, boolean restoreSystemState,
                boolean dndActive, boolean callSilencerActive, boolean brightnessLockActive,
                boolean netGuardVpnActive, boolean keepScreenOn,
                RenderMode renderMode, int targetFps, boolean useGpuBlur,
                boolean allowScreenCapture, long ocrIntervalMs, boolean allowAiVisionNow,
                String activeAiModel, long aiBackoffRemainingMs,
                SpeechCommand speech,
                boolean ramEmergency, boolean heatEmergency, float tempTrendC, long ramDropMb) {
            this.enterGameProfile = enterGameProfile;
            this.restoreSystemState = restoreSystemState;
            this.dndActive = dndActive;
            this.callSilencerActive = callSilencerActive;
            this.brightnessLockActive = brightnessLockActive;
            this.netGuardVpnActive = netGuardVpnActive;
            this.keepScreenOn = keepScreenOn;
            this.renderMode = renderMode;
            this.targetFps = targetFps;
            this.useGpuBlur = useGpuBlur;
            this.allowScreenCapture = allowScreenCapture;
            this.ocrIntervalMs = ocrIntervalMs;
            this.allowAiVisionNow = allowAiVisionNow;
            this.activeAiModel = activeAiModel;
            this.aiBackoffRemainingMs = aiBackoffRemainingMs;
            this.speech = speech;
            this.ramEmergency = ramEmergency;
            this.heatEmergency = heatEmergency;
            this.tempTrendC = tempTrendC;
            this.ramDropMb = ramDropMb;
        }
    }

    public static final class SessionStats {
        public final int matches;
        public final int kills;
        public final int headshots;
        public final int knocks;
        public final int wins;
        public final int losses;
        public final int bestStreak;
        public final float peakTempC;
        public final long minFreeRamMb;
        public final long totalPlayMs;

        SessionStats(int matches, int kills, int headshots, int knocks, int wins, int losses,
                     int bestStreak, float peakTempC, long minFreeRamMb, long totalPlayMs) {
            this.matches = matches;
            this.kills = kills;
            this.headshots = headshots;
            this.knocks = knocks;
            this.wins = wins;
            this.losses = losses;
            this.bestStreak = bestStreak;
            this.peakTempC = peakTempC;
            this.minFreeRamMb = minFreeRamMb;
            this.totalPlayMs = totalPlayMs;
        }
    }

    /** Legacy compatibility wrapper (v1.0 callers). */
    public static final class Line {
        public final Event event;
        public final int priority;
        public final long expiresAt;
        public final boolean interrupt;
        public final String payload;

        Line(Event e, int p, long x, boolean interrupt, String payload) {
            this.event = e;
            this.priority = p;
            this.expiresAt = x;
            this.interrupt = interrupt;
            this.payload = payload;
        }
    }

    private static final class PendingLine {
        final Event event;
        final int priority;
        final long expiresAt;
        final String payload;

        PendingLine(Event e, int p, long x, String payload) {
            this.event = e;
            this.priority = p;
            this.expiresAt = x;
            this.payload = payload;
        }
    }

    // =========================================================================
    // 4. TUNING CONSTANTS (Conservative low/mid-end defaults)
    // =========================================================================

    private static final int WINDOW_SIZE = 6;              // 6 samples * 2s = 12s trend window
    private static final long SAMPLE_INTERVAL_MS = 2_000L;
    private static final long STREAK_WINDOW_MS = 20_000L;
    private static final long OCR_DEBOUNCE_MS = 3_500L;

    // Low-RAM LMKD protection thresholds
    private long ramEmergencyMb = 450L;
    private long ramRapidDropWatchMb = 530L;
    private long ramRapidDropDeltaMb = 120L;
    private long ramTight3dMb = 600L;

    // Default mobile thermal thresholds
    private float warnTempC = 39.0f;
    private float emergencyTempC = 42.0f;
    private float powerSavingTempOffsetC = 3.0f;
    private float headroomEmergencyThreshold = 0.85f;

    // Network & AI Vision intervals
    private int pingSpikeThresholdMs = 120;
    private long aiVisionMinGapMs = 25_000L;
    private long breakIntervalMs = 45L * 60_000L;

    private static final String[] DEFAULT_MODEL_CHAIN = {
        "gemini-3.5-flash-lite",
        "gemini-3.8-flash"
    };

    // =========================================================================
    // 5. MUTABLE KERNEL STATE
    // =========================================================================

    private final EnumMap<Event, Long> lastSpoken = new EnumMap<>(Event.class);
    private final EnumMap<Event, Integer> lineCursor = new EnumMap<>(Event.class);

    private final float[] tempWindow = new float[WINDOW_SIZE];
    private final long[] ramWindow = new long[WINDOW_SIZE];
    private int windowIdx = 0;
    private int windowCount = 0;
    private long lastSampleAt = 0L;

    private PendingLine pending;
    private long quietUntil = 0L;
    private long fightingSince = -1L;
    private String[][] customWords = new String[0][];

    // Session & game lifecycle state
    private boolean wasInGame = false;
    private long sessionStartMs = 0L;
    private long lastBreakCheckMs = 0L;
    private long accumulatedPlayMs = 0L;
    private long lastPlayTickMs = 0L;

    // Combat streak & tilt state
    private int rapidKillCount = 0;
    private long lastKillAt = 0L;
    private int consecutiveLosses = 0;
    private Event lastOcrEvent = null;
    private long lastOcrEventAt = 0L;

    // Daily/session stats
    private int statMatches = 0;
    private int statKills = 0;
    private int statHeadshots = 0;
    private int statKnocks = 0;
    private int statWins = 0;
    private int statLosses = 0;
    private int statBestStreak = 0;
    private float statPeakTempC = 0f;
    private long statMinFreeRamMb = Long.MAX_VALUE;

    // API resilience & model fallback
    private String[] modelChain = DEFAULT_MODEL_CHAIN;
    private int currentModelIdx = 0;
    private int apiFailures = 0;
    private long aiBackoffUntil = 0L;
    private long lastAiVisionAt = 0L;

    // 3D Overlay anti-flap hysteresis & escalating cooldown (stops ON/OFF blinking loops)
    private static final long THREE_D_REENABLE_COOLDOWN_MS = 30_000L;
    private static final long THREE_D_SECOND_COOLDOWN_MS = 120_000L;
    private static final int THREE_D_MAX_AUTO_PAUSES = 3;
    private static final float THREE_D_TEMP_RECOVERY_MARGIN_C = 1.5f;
    private static final long THREE_D_RAM_RECOVERY_MARGIN_MB = 140L;
    private static final float THREE_D_FPS_TEMP_HYSTERESIS_C = 1.0f;
    private static final long THREE_D_FPS_RAM_HYSTERESIS_MB = 80L;

    // User preferences
    private String playerName = "bro";
    private Chattiness chattiness = Chattiness.NORMAL;
    private Personality personality = Personality.CHEERFUL;
    private boolean preferCloudVoice = false;

    // 3D anti-flap runtime state
    private boolean threeDAutoPaused = false;
    private long threeDAutoPausedAtMs = -1L;
    private int threeDAutoPauseCount = 0;
    private boolean threeDFpsClamped15 = false;

    // =========================================================================
    // 6. CONFIGURATION APIs
    // =========================================================================

    public synchronized void configure(
            String playerName,
            Chattiness chattiness,
            Personality personality,
            boolean preferCloudVoice) {
        if (playerName != null && !playerName.trim().isEmpty()) {
            this.playerName = playerName.trim();
        }
        if (chattiness != null) this.chattiness = chattiness;
        if (personality != null) this.personality = personality;
        this.preferCloudVoice = preferCloudVoice;
    }

    public synchronized void configureHardwareThresholds(
            long ramEmergencyMb,
            float warnTempC,
            float emergencyTempC,
            int pingSpikeThresholdMs,
            long aiVisionMinGapMs,
            long breakIntervalMs) {
        if (ramEmergencyMb >= 250L && ramEmergencyMb <= 1500L) this.ramEmergencyMb = ramEmergencyMb;
        if (warnTempC >= 35f && warnTempC <= 45f) this.warnTempC = warnTempC;
        if (emergencyTempC > this.warnTempC && emergencyTempC <= 50f) this.emergencyTempC = emergencyTempC;
        if (pingSpikeThresholdMs >= 60) this.pingSpikeThresholdMs = pingSpikeThresholdMs;
        if (aiVisionMinGapMs >= 10_000L) this.aiVisionMinGapMs = aiVisionMinGapMs;
        if (breakIntervalMs >= 10L * 60_000L) this.breakIntervalMs = breakIntervalMs;
    }

    public synchronized void setModelChain(String... models) {
        if (models != null && models.length > 0) {
            this.modelChain = models.clone();
            this.currentModelIdx = 0;
        }
    }

    public synchronized Personality getPersonality() {
        return personality;
    }

    public synchronized long getRamEmergencyMb() {
        return ramEmergencyMb;
    }

    public synchronized boolean isThreeDAutoPaused() {
        return threeDAutoPaused;
    }

    /** Called by EliteUltron or WebView renderer recovery so 3D does not immediately re-attach and flap. */
    public synchronized void notifyExternal3dPause(long nowMs) {
        if (!threeDAutoPaused) {
            threeDAutoPauseCount++;
        }
        threeDAutoPaused = true;
        threeDAutoPausedAtMs = nowMs;
    }

    public synchronized Chattiness getChattiness() {
        return chattiness;
    }

    public synchronized String getActiveModel() {
        return modelChain[currentModelIdx];
    }

    public synchronized void resetSessionStats() {
        statMatches = 0;
        statKills = 0;
        statHeadshots = 0;
        statKnocks = 0;
        statWins = 0;
        statLosses = 0;
        statBestStreak = 0;
        statPeakTempC = 0f;
        statMinFreeRamMb = Long.MAX_VALUE;
        accumulatedPlayMs = 0L;
        rapidKillCount = 0;
        consecutiveLosses = 0;
    }

    public synchronized SessionStats getSessionStats() {
        long minRam = (statMinFreeRamMb == Long.MAX_VALUE) ? 0L : statMinFreeRamMb;
        return new SessionStats(
                statMatches, statKills, statHeadshots, statKnocks,
                statWins, statLosses, statBestStreak,
                statPeakTempC, minRam, accumulatedPlayMs
        );
    }

    // =========================================================================
    // 7. EVENT INGESTION & BILINGUAL OCR CLASSIFIER (ENGLISH + HINDI)
    // =========================================================================

    public synchronized void offer(Event e, long nowMs) {
        offer(e, nowMs, null);
    }

    public synchronized void offer(Event e, long nowMs, String payload) {
        if (e == null) return;

        // Update match stats & detect streaks/tilt
        switch (e) {
            case MATCH_START:
                statMatches++;
                rapidKillCount = 0;
                break;
            case KILL:
            case HEADSHOT:
                statKills++;
                if (e == Event.HEADSHOT) statHeadshots++;
                if (lastKillAt > 0L && (nowMs - lastKillAt) <= STREAK_WINDOW_MS) {
                    rapidKillCount++;
                    if (rapidKillCount > statBestStreak) statBestStreak = rapidKillCount;
                    if (rapidKillCount >= 2) {
                        e = Event.STREAK;
                        payload = rapidKillCount + "x streak";
                    }
                } else {
                    rapidKillCount = 1;
                    if (statBestStreak < 1) statBestStreak = 1;
                }
                lastKillAt = nowMs;
                break;
            case KNOCKED_DOWN:
                statKnocks++;
                break;
            case WIN:
                statWins++;
                consecutiveLosses = 0;
                rapidKillCount = 0;
                break;
            case LOSS:
                statLosses++;
                consecutiveLosses++;
                rapidKillCount = 0;
                if (consecutiveLosses >= 3) {
                    enqueueInternal(Event.BREAK_REMINDER, nowMs, "3 losses");
                    consecutiveLosses = 0;
                }
                break;
            default:
                break;
        }

        enqueueInternal(e, nowMs, payload);
    }

    /**
     * Feed cropped HUD OCR text (ML Kit Latin + Devanagari) directly into Ultron.
     * Debounces repeated frames of the same banner and returns the detected Event (or null).
     */
    public synchronized Event ingestOcrText(String rawHudText, long nowMs) {
        Event detected = classifyCustom(rawHudText);
        if (detected == null) detected = classifyHudText(rawHudText);
        if (detected == null) return null;

        // Same banner visible across consecutive OCR ticks -> ignore duplicate
        if (detected == lastOcrEvent && (nowMs - lastOcrEventAt) < OCR_DEBOUNCE_MS) {
            lastOcrEventAt = nowMs; // banner abhi bhi screen par hai
            return null;
        }
        lastOcrEvent = detected;
        lastOcrEventAt = nowMs;
        offer(detected, nowMs, null);
        return detected;
    }

    /**
     * Bilingual (English + Hindi Devanagari) Free Fire / BGMI HUD event classifier.
     * Pure Java, zero regex allocations on hot path.
     */
    public static Event classifyHudText(String raw) {
        if (raw == null || raw.isEmpty()) return null;
        String t = raw.toLowerCase(Locale.ROOT);

        // Sirf wahi banner gino jo player ke apne hain. Kill-feed (dusron ke kill) ignore.
        if (has(t, "booyah", "victory", "chicken dinner", "बूयाह", "बुयाह", "विजय", "जीत गए")) return Event.WIN;
        if (has(t, "defeat", "better luck", "हार गए", "पराजय")) return Event.LOSS;
        // Player khud gira/mara: tareef bilkul nahi
        if (has(t, "you were", "you are knocked", "knocked you", "eliminated you", "आपको")) return null;
        if (has(t, "headshot", "head shot", "हेडशॉट", "हेड शॉट")) return Event.HEADSHOT;
        if (has(t, "double kill", "triple kill", "quadra kill", "rampage", "डबल किल", "ट्रिपल किल")) return Event.STREAK;
        if (has(t, "you knocked", "आपने नॉक")) return Event.KNOCKED_DOWN;
        if (has(t, "you eliminated", "you killed", "आपने एलिमिनेट")) return Event.KILL;
        if (has(t, "round 1", "match start", "राउंड 1", "इस मैच के लिए बफ")) return Event.MATCH_START;
        return null;
    }

    private static boolean has(String text, String... needles) {
        for (String n : needles) if (text.contains(n)) return true;
        return false;
    }

    /** Settings se: is event ke banner par jo shabd dikhte hain. Khali = hata do. */
    public synchronized void setBannerWords(Event event, String... words) {
        if (event == null) return;
        java.util.List<String[]> next = new java.util.ArrayList<>();
        for (String[] row : customWords) if (!row[0].equals(event.name())) next.add(row);
        if (words != null) {
            for (String w : words) {
                if (w != null && w.trim().length() >= 3) {
                    next.add(new String[] { event.name(), w.trim().toLowerCase(Locale.ROOT) });
                }
            }
        }
        customWords = next.toArray(new String[0][]);
    }

    private Event classifyCustom(String raw) {
        if (raw == null || customWords.length == 0) return null;
        String t = raw.toLowerCase(Locale.ROOT);
        for (String[] row : customWords) if (t.contains(row[1])) return Event.valueOf(row[0]);
        return null;
    }

    private void enqueueInternal(Event e, long nowMs, String payload) {
        // Quiet mode mein sirf urgent alerts + win/loss/break bolna hai
        if (chattiness == Chattiness.QUIET && priority(e) < 60 && e != Event.CUSTOM) {
            return;
        }

        Long last = lastSpoken.get(e);
        long cd = scaledCooldown(e);
        if (last != null && (nowMs - last) < cd) return;

        int p = priority(e);
        // Prevent infinite expiry extension while the same event is waiting in slot
        if (pending != null && pending.event == e && nowMs < pending.expiresAt) return;

        if (pending == null || nowMs >= pending.expiresAt || p > pending.priority) {
            pending = new PendingLine(e, p, nowMs + life(e), payload);
        }
    }

    // =========================================================================
    // 8. API HEALTH, MODEL ROTATION & BACKOFF FEEDBACK
    // =========================================================================

    public synchronized void reportAiSuccess(long nowMs) {
        apiFailures = 0;
        aiBackoffUntil = 0L;
        lastAiVisionAt = nowMs;
    }

    public synchronized long reportAiFailure(int httpCode, long nowMs) {
        apiFailures++;
        long delay = retryDelayMs(apiFailures);
        aiBackoffUntil = nowMs + delay;
        // 404 / 429 / 503 par backup model par shift karo
        if ((httpCode == 403 || httpCode == 404 || httpCode == 429 || httpCode == 503 || httpCode == 500)
                && modelChain.length > 1) {
            currentModelIdx = (currentModelIdx + 1) % modelChain.length;
        }
        return delay;
    }

    public synchronized void markAiVisionDispatched(long nowMs) {
        lastAiVisionAt = nowMs;
    }

    // =========================================================================
    // 9. MASTER AUTONOMOUS TICK (POORE APP KA CONTROL OUTPUT)
    // =========================================================================

    public synchronized ControlFrame tick(PhoneState s) {
        long now = s.nowMs;

        // 1. Game session transitions (Auto-Apply & Auto-Restore)
        boolean enterGame = s.inGame && !wasInGame;
        boolean exitGame = !s.inGame && wasInGame;

        if (enterGame) {
            sessionStartMs = now;
            lastBreakCheckMs = now;
            lastPlayTickMs = now;
            rapidKillCount = 0;
        } else if (s.inGame && s.screenOn) {
            if (lastPlayTickMs > 0L && now > lastPlayTickMs) {
                long delta = Math.min(5_000L, now - lastPlayTickMs);
                accumulatedPlayMs += delta;
            }
            lastPlayTickMs = now;
        } else if (exitGame) {
            sessionStartMs = 0L;
            lastBreakCheckMs = 0L;
            lastPlayTickMs = 0L;
        }
        wasInGame = s.inGame;

        // 2. Telemetry peak/min stats + sliding window (1 sample / 2 sec)
        if (s.inGame) {
            if (s.tempC > statPeakTempC) statPeakTempC = s.tempC;
            if (s.freeRamMb > 0L && s.freeRamMb < statMinFreeRamMb) statMinFreeRamMb = s.freeRamMb;
        }

        if (lastSampleAt == 0L || (now - lastSampleAt) >= SAMPLE_INTERVAL_MS) {
            tempWindow[windowIdx] = s.tempC;
            ramWindow[windowIdx] = s.freeRamMb;
            windowIdx = (windowIdx + 1) % WINDOW_SIZE;
            if (windowCount < WINDOW_SIZE) windowCount++;
            lastSampleAt = now;
        }

        float tempRise = computeTempRise();
        long ramDrop = computeRamDrop();

        // 3. Predictive Heat & Low-RAM OOM Guard
        float activeEmergencyTemp = (s.gameMode == GameMode.POWER_SAVING)
                ? (emergencyTempC - powerSavingTempOffsetC)
                : emergencyTempC;
        float activeWarnTemp = (s.gameMode == GameMode.POWER_SAVING)
                ? (warnTempC - powerSavingTempOffsetC)
                : warnTempC;

        boolean heatEmergency = s.tempC >= activeEmergencyTemp
                || (s.thermalHeadroom >= headroomEmergencyThreshold)
                || (s.tempC >= (activeWarnTemp + 0.5f) && tempRise >= 1.5f);

        boolean ramEmergency = (s.freeRamMb > 0L && s.freeRamMb < ramEmergencyMb)
                || (s.freeRamMb > 0L && s.freeRamMb < ramRapidDropWatchMb && ramDrop >= ramRapidDropDeltaMb);

        // 4. Autonomous Health & Break Alerts (active only when in game & screen on)
        if (s.inGame && s.screenOn) {
            if (ramEmergency) {
                enqueueInternal(Event.OOM_RISK, now, s.freeRamMb + "MB");
            }
            if (heatEmergency) {
                enqueueInternal(Event.HEAT, now, String.format(Locale.US, "%.1f°C", s.tempC));
            }
            if (s.batteryPct > 0 && s.batteryPct <= 15 && !s.charging) {
                enqueueInternal(Event.BATTERY_LOW, now, s.batteryPct + "%");
            }
            if (s.pingMs >= pingSpikeThresholdMs) {
                enqueueInternal(Event.PING_SPIKE, now, s.pingMs + "ms");
            }
            if (lastBreakCheckMs > 0L && (now - lastBreakCheckMs) >= breakIntervalMs) {
                long mins = (sessionStartMs > 0L) ? Math.max(1L, (now - sessionStartMs) / 60_000L) : 45L;
                enqueueInternal(Event.BREAK_REMINDER, now, mins + " min");
                lastBreakCheckMs = now;
            }
        }

        // 5. System Profile Controls (Non-root Android 14 safe)
        boolean dnd = s.inGame && (s.gameMode == GameMode.PRO_GAMER);
        boolean callSilencer = s.inGame && (s.gameMode == GameMode.PRO_GAMER);
        boolean brightnessLock = s.inGame && (s.gameMode != GameMode.BALANCED);
        boolean netGuard = s.inGame && s.userWantsNetGuard
                && (s.gameMode == GameMode.PRO_GAMER || s.pingMs >= pingSpikeThresholdMs);
        boolean keepScreenOn = s.inGame && s.screenOn;

        // 6. 3D Mika WebView Lifecycle & Low-GPU Safe FPS (with hysteresis + 30s cooldown)
        RenderMode renderMode;
        int fps;
        if (!s.screenOn) {
            renderMode = RenderMode.OFF;
            fps = 0;
        } else if (s.inMikaStudio) {
            // Mika Studio foreground -> pause floating overlay so double 3D WebView never loads
            renderMode = RenderMode.PAUSED_IN_STUDIO;
            fps = targetFps(s.userStudioFps, s.tempC, s.batteryPct, false);
        } else if (!s.userWants3d) {
            threeDAutoPaused = false;
            threeDAutoPausedAtMs = -1L;
            threeDAutoPauseCount = 0;
            threeDFpsClamped15 = false;
            renderMode = s.inGame ? RenderMode.SUBTITLE_ONLY : RenderMode.OFF;
            fps = 0;
        } else {
            boolean lowBatTrigger = (s.batteryPct >= 0 && s.batteryPct <= 12);
            boolean shouldPauseNow = heatEmergency || ramEmergency || lowBatTrigger
                    || (s.inGame && s.gameMode == GameMode.POWER_SAVING);

            if (shouldPauseNow) {
                if (!threeDAutoPaused) {
                    threeDAutoPaused = true;
                    threeDAutoPausedAtMs = now;
                    threeDAutoPauseCount++;
                }
            } else if (threeDAutoPaused && threeDAutoPauseCount < THREE_D_MAX_AUTO_PAUSES) {
                long requiredCooldownMs = (threeDAutoPauseCount <= 1)
                        ? THREE_D_REENABLE_COOLDOWN_MS
                        : THREE_D_SECOND_COOLDOWN_MS;
                boolean cooledDown = (s.tempC <= (activeEmergencyTemp - THREE_D_TEMP_RECOVERY_MARGIN_C))
                        && (s.thermalHeadroom < 0f || s.thermalHeadroom <= (headroomEmergencyThreshold - 0.12f));
                boolean ramRecovered = (s.freeRamMb <= 0L)
                        || (s.freeRamMb >= (ramEmergencyMb + THREE_D_RAM_RECOVERY_MARGIN_MB));
                boolean batRecovered = (s.batteryPct < 0 || s.batteryPct >= 16);
                boolean heldLongEnough = (threeDAutoPausedAtMs < 0L)
                        || (now - threeDAutoPausedAtMs) >= requiredCooldownMs;
                if (cooledDown && ramRecovered && batRecovered && heldLongEnough) {
                    threeDAutoPaused = false;
                    threeDAutoPausedAtMs = -1L;
                }
            }

            if (!s.inGame) {
                // Keep floating 3D WebGL strictly inside games so it never drains GPU/CPU/RAM over chat/launcher apps.
                // (Users can still open Mika Studio anytime for full 3D customization.)
                renderMode = RenderMode.OFF;
                fps = 0;
            } else if (threeDAutoPaused) {
                renderMode = RenderMode.SUBTITLE_ONLY;
                fps = 0; // Signal to destroy WebView completely until real recovery + cooldown
            } else {
                // Hysteresis between 15 FPS and 20 FPS so FPS mode does not oscillate every tick
                boolean clamp15Now = s.tempC >= activeWarnTemp
                        || (s.batteryPct >= 0 && s.batteryPct <= 22)
                        || (s.freeRamMb > 0L && s.freeRamMb < ramTight3dMb);
                boolean release15 = s.tempC <= (activeWarnTemp - THREE_D_FPS_TEMP_HYSTERESIS_C)
                        && (s.batteryPct < 0 || s.batteryPct >= 26)
                        && (s.freeRamMb <= 0L || s.freeRamMb >= (ramTight3dMb + THREE_D_FPS_RAM_HYSTERESIS_MB));
                if (clamp15Now) threeDFpsClamped15 = true;
                else if (release15) threeDFpsClamped15 = false;

                if (threeDFpsClamped15) {
                    renderMode = RenderMode.GAME_3D_15FPS;
                    fps = 15;
                } else {
                    renderMode = RenderMode.GAME_3D_20FPS;
                    fps = 20;
                }
            }
        }

        // Zero-Lag Frosted Glass: GPU RenderEffect blur only when idle & cool
        boolean useGpuBlur = !s.inGame && s.screenOn && s.tempC < 38.0f && !ramEmergency;

        // 7. Strict Privacy Gate & Smart Vision/OCR Budget
        boolean allowCapture = s.inGame && s.screenOn && !ramEmergency;
        long ocrInterval = !allowCapture
                ? 0L
                : ((heatEmergency || s.tempC >= activeWarnTemp) ? 2_500L : 1_500L);
        long backoffRemaining = Math.max(0L, aiBackoffUntil - now);
        boolean allowAiVision = allowCapture
                && !s.fighting
                && backoffRemaining == 0L
                && (lastAiVisionAt == 0L || (now - lastAiVisionAt) >= aiVisionMinGapMs);

        // 8. Speech Arbitration
        if (!s.fighting) fightingSince = -1L;
        else if (fightingSince < 0L) fightingSince = now;
        // Camera ghumne se bhi "fighting" lagta hai, isliye 8s se zyada mat roko
        boolean busy = s.fighting && (now - fightingSince) < 8_000L;
        SpeechCommand speech = pollSpeechInternal(now, s.speaking, busy);

        return new ControlFrame(
                enterGame, exitGame, dnd, callSilencer, brightnessLock, netGuard, keepScreenOn,
                renderMode, fps, useGpuBlur,
                allowCapture, ocrInterval, allowAiVision, modelChain[currentModelIdx], backoffRemaining,
                speech,
                ramEmergency, heatEmergency, tempRise, ramDrop
        );
    }

    /** Legacy v1.0 poll method kept for backward compatibility. */
    public synchronized Line poll(long nowMs, boolean speaking, boolean fighting) {
        if (pending == null) return null;
        if (nowMs >= pending.expiresAt) {
            pending = null;
            return null;
        }
        boolean urgent = pending.priority >= 80;
        if (!urgent && (speaking || fighting || nowMs < quietUntil)) {
            return null;
        }
        PendingLine out = pending;
        pending = null;
        lastSpoken.put(out.event, nowMs);
        quietUntil = nowMs + gapMs();
        return new Line(out.event, out.priority, out.expiresAt, urgent, out.payload);
    }

    // =========================================================================
    // 10. SPEECH ARBITER, PERSONALITY LINES & VOICE PACK KEYS
    // =========================================================================

    private SpeechCommand pollSpeechInternal(long nowMs, boolean speaking, boolean fighting) {
        if (pending == null) return null;
        if (nowMs >= pending.expiresAt) {
            pending = null;
            return null;
        }
        boolean urgent = pending.priority >= 80;
        if (!urgent && (speaking || fighting || nowMs < quietUntil)) {
            return null;
        }

        PendingLine out = pending;
        pending = null;
        lastSpoken.put(out.event, nowMs);
        quietUntil = nowMs + gapMs();

        String clipKey = clipKeyFor(out.event);
        String text = buildSpokenLine(out.event, out.payload);
        long subDuration = (out.event == Event.CALL || out.event == Event.HEAT || out.event == Event.OOM_RISK)
                ? 5_500L : 4_000L;

        VoiceRoute route;
        if (out.event == Event.TIP || out.event == Event.CUSTOM) {
            route = preferCloudVoice ? VoiceRoute.CLOUD_FIRST : VoiceRoute.PHONE_TTS_ONLY;
        } else {
            route = VoiceRoute.OFFLINE_CLIP_FIRST;
        }

        return new SpeechCommand(
                out.event, out.priority, urgent, out.payload,
                clipKey, text, subDuration,
                reactionFor(out.event), hapticFor(out.event), route
        );
    }

    private String buildSpokenLine(Event e, String payload) {
        // Custom / AI strategy tip uses provided text directly
        if ((e == Event.TIP || e == Event.CUSTOM) && payload != null && !payload.trim().isEmpty()) {
            return payload.trim();
        }
        if (e == Event.CALL) {
            return (payload != null && !payload.trim().isEmpty())
                    ? (payload.trim() + " ka call aa raha hai, uthaun?")
                    : "Call aa raha hai, uthaun?";
        }
        if (e == Event.HEAT) {
            return (payload != null && !payload.isEmpty())
                    ? ("Phone garam hai (" + payload + "), 3D pause kar diya — thoda break lo!")
                    : "Phone kaafi garam ho raha hai, graphics kam kar lo!";
        }
        if (e == Event.OOM_RISK) {
            return (payload != null && !payload.isEmpty())
                    ? ("RAM kam bachi hai (" + payload + "), game bachane ke liye 3D off kiya!")
                    : "RAM low hai, 3D pause karke game safe kar diya!";
        }
        if (e == Event.BATTERY_LOW) {
            return (payload != null && !payload.isEmpty())
                    ? ("Battery sirf " + payload + " bachi hai " + playerName + ", charger check kar lo!")
                    : "Battery low ho rahi hai, safe time par charge laga lena!";
        }
        if (e == Event.PING_SPIKE) {
            return (payload != null && !payload.isEmpty())
                    ? ("Ping spike aaya (" + payload + "), Net Guard check karo!")
                    : "Network thoda slow lag raha hai, sambhal kar khelo!";
        }
        if (e == Event.BREAK_REMINDER) {
            if ("3 losses".equals(payload)) {
                return "Lagataar 3 haar ho gayi " + playerName + ", 2 minute paani peelo phir fresh comeback!";
            }
            return "Kaafi der ho gayi khelte hue, aankhein aaram karo aur paani pee lo!";
        }

        String[] pool = linePoolFor(e, personality);
        int idx = nextCursor(e, pool.length);
        String line = pool[idx];
        if (e == Event.STREAK && payload != null && !payload.isEmpty()) {
            return payload + "! " + line;
        }
        return line;
    }

    private int nextCursor(Event e, int size) {
        Integer cur = lineCursor.get(e);
        int idx = (cur == null) ? 0 : (cur % size);
        lineCursor.put(e, (idx + 1) % size);
        return idx;
    }

    private static String[] linePoolFor(Event e, Personality p) {
        switch (e) {
            case HEADSHOT:
                if (p == Personality.COACH) return new String[] {
                    "Clean headshot! Crosshair placement perfect hai.",
                    "Solid one-tap, ab cover leke reload karo."
                };
                if (p == Personality.FUNNY) return new String[] {
                    "Arre seedha khopdi khol di! Opponent sadme mein hai.",
                    "Kya headshot tha bhai, hacker mat samajh lein log!"
                };
                return new String[] {
                    "Wah! Ekdum saaf headshot tha!",
                    "Kya nishana lagaya, maza aa gaya!"
                };
            case STREAK:
                if (p == Personality.COACH) return new String[] {
                    "Momentum tumhara hai, heal karke position hold karo.",
                    "Unstoppable streak! Over-push mat karna."
                };
                if (p == Personality.FUNNY) return new String[] {
                    "Ruk ja bhai, lobby khali kar dega kya aaj!",
                    "Aag laga di poori squad mein!"
                };
                return new String[] {
                    "On fire ho aaj! Aise hi khelo!",
                    "Zabardast streak! Pro player mode ON!"
                };
            case KILL:
                if (p == Personality.COACH) return new String[] {
                    "Nice finish, loot quick karo aur zone dekho.",
                    "Clean elim! Teammates ke saath raho."
                };
                if (p == Personality.FUNNY) return new String[] {
                    "Ek aur lobby wapas bhej diya!",
                    "Tata bye-bye! Agla kaun hai?"
                };
                return new String[] {
                    "Nice kill! Full focus banaye rakho!",
                    "Mast khela! Aise hi aage badho!"
                };
            case KNOCKED_DOWN:
                if (p == Personality.COACH) return new String[] {
                    "Knock mila hai, rush se pehle teammates ka angle check karo."
                };
                return new String[] {
                    "Ek knock! Jaldi finish ya bait plan karo."
                };
            case WIN:
                if (p == Personality.COACH) return new String[] {
                    "Well played victory! Rotation aur discipline top-notch tha."
                };
                if (p == Personality.FUNNY) return new String[] {
                    "Booyah! Aaj to party banti hai champion!"
                };
                return new String[] {
                    "Yay! Zabardast jeet! Maza aa gaya!",
                    "Booyah! Tumne kar dikhaya!"
                };
            case LOSS:
                if (p == Personality.COACH) return new String[] {
                    "Koi baat nahi, galti samjho aur agle match mein clean reset."
                };
                if (p == Personality.FUNNY) return new String[] {
                    "Warmup tha bas! Asli game to agle match mein hoga."
                };
                return new String[] {
                    "Koi nahi, agla match pakka tumhara hai!",
                    "Thoda saans lo, next round mein comeback karenge!"
                };
            case MATCH_START:
                return new String[] {
                    "All the best! Full focus rakho, main saath hoon.",
                    "Match shuru! Best of luck, phod dena!"
                };
            default:
                return new String[] { "Full focus rakho, badhiya khel rahe ho!" };
        }
    }

    /** Exact filename stem for assets/voice_pack/<clipKey>.ogg */
    public static String clipKeyFor(Event e) {
        switch (e) {
            case CALL: return "call_incoming";
            case OOM_RISK: return "ram_low";
            case HEAT: return "heat_warn";
            case BATTERY_LOW: return "battery_low";
            case PING_SPIKE: return "ping_spike";
            case WIN: return "win_booyah";
            case LOSS: return "loss_comfort";
            case STREAK: return "kill_streak";
            case HEADSHOT: return "headshot";
            case KNOCKED_DOWN: return "knocked";
            case KILL: return "kill";
            case MATCH_START: return "match_start";
            case BREAK_REMINDER: return "break_time";
            default: return "tip_generic";
        }
    }

    // =========================================================================
    // 11. TELEMETRY MATH, PRIORITY TABLES & FPS POLICY
    // =========================================================================

    private float computeTempRise() {
        if (windowCount < 3) return 0f;
        int oldest = (windowIdx - windowCount + WINDOW_SIZE) % WINDOW_SIZE;
        int newest = (windowIdx - 1 + WINDOW_SIZE) % WINDOW_SIZE;
        return tempWindow[newest] - tempWindow[oldest];
    }

    private long computeRamDrop() {
        if (windowCount < 3) return 0L;
        int oldest = (windowIdx - windowCount + WINDOW_SIZE) % WINDOW_SIZE;
        int newest = (windowIdx - 1 + WINDOW_SIZE) % WINDOW_SIZE;
        long oldVal = ramWindow[oldest];
        long newVal = ramWindow[newest];
        if (oldVal <= 0L || newVal <= 0L) return 0L;
        return oldVal - newVal;
    }

    private long gapMs() {
        switch (chattiness) {
            case QUIET: return 6_000L;
            case CHATTY: return 2_000L;
            default: return 3_000L;
        }
    }

    private long scaledCooldown(Event e) {
        long base = cooldown(e);
        if (base == 0L || e == Event.HEAT || e == Event.BATTERY_LOW || e == Event.OOM_RISK) {
            return base;
        }
        if (chattiness == Chattiness.QUIET) return base * 2L;
        if (chattiness == Chattiness.CHATTY) return Math.max(2_000L, base / 2L);
        return base;
    }

    public static int priority(Event e) {
        switch (e) {
            case CALL: return 100;
            case OOM_RISK: return 92;
            case HEAT: return 85;
            case BATTERY_LOW: return 80;
            case WIN:
            case LOSS: return 65;
            case STREAK: return 60;
            case HEADSHOT: return 55;
            case KNOCKED_DOWN: return 45;
            case KILL: return 40;
            case PING_SPIKE: return 35;
            case BREAK_REMINDER: return 32;
            case MATCH_START: return 30;
            case CUSTOM: return 25;
            default: return 15;
        }
    }

    public static long cooldown(Event e) {
        switch (e) {
            case CALL: return 0L;
            case OOM_RISK: return 90_000L;
            case HEAT:
            case BATTERY_LOW: return 180_000L;
            case PING_SPIKE: return 60_000L;
            case BREAK_REMINDER: return 600_000L;
            case TIP: return 30_000L;
            case KILL:
            case HEADSHOT:
            case KNOCKED_DOWN:
            case STREAK: return 6_000L;
            case CUSTOM: return 1_000L;
            default: return 15_000L;
        }
    }

    public static long life(Event e) {
        switch (e) {
            case CALL: return 15_000L;
            case OOM_RISK:
            case HEAT:
            case BATTERY_LOW: return 30_000L;
            case KILL:
            case HEADSHOT:
            case KNOCKED_DOWN:
            case STREAK: return 4_500L;
            case TIP:
            case PING_SPIKE:
            case CUSTOM: return 8_000L;
            default: return 15_000L;
        }
    }

    private static AvatarReaction reactionFor(Event e) {
        switch (e) {
            case WIN:
            case STREAK: return AvatarReaction.CELEBRATE;
            case HEADSHOT:
            case KILL: return AvatarReaction.CHEER;
            case LOSS:
            case KNOCKED_DOWN:
            case BREAK_REMINDER: return AvatarReaction.COMFORT;
            case CALL:
            case OOM_RISK:
            case HEAT:
            case BATTERY_LOW:
            case PING_SPIKE: return AvatarReaction.WARN;
            case MATCH_START: return AvatarReaction.WAVE;
            case TIP:
            case CUSTOM: return AvatarReaction.TALK;
            default: return AvatarReaction.IDLE;
        }
    }

    private static HapticPattern hapticFor(Event e) {
        switch (e) {
            case CALL:
            case OOM_RISK:
            case HEAT: return HapticPattern.WARNING;
            case HEADSHOT:
            case STREAK:
            case WIN: return HapticPattern.DOUBLE_TAP;
            case KILL:
            case KNOCKED_DOWN: return HapticPattern.LIGHT;
            default: return HapticPattern.NONE;
        }
    }

    /**
     * Floating Mika / Studio frame rate policy tuned for mobile GPUs.
     * Returns 0 when in-game 3D should be completely unloaded to protect game FPS & RAM.
     */
    public static int targetFps(int userFps, float tempC, int batteryPct, boolean inGame) {
        int clamped = Math.max(10, Math.min(144, userFps));
        if (inGame) {
            int cap = Math.min(clamped, 20);
            if (tempC >= 42.0f || (batteryPct >= 0 && batteryPct <= 12)) return 0;
            if (tempC >= 39.0f || (batteryPct >= 0 && batteryPct <= 22)) return Math.min(cap, 15);
            return cap;
        }
        // Studio screen par full 60/90/120/144 FPS when device is cool
        if (tempC >= 42.0f || (batteryPct >= 0 && batteryPct <= 10)) return Math.min(clamped, 24);
        if (tempC >= 39.0f || (batteryPct >= 0 && batteryPct <= 20)) return Math.min(clamped, 30);
        return clamped;
    }

    /** 503/429 exponential retry backoff: 5s, 10s, 20s, 40s, then 60s cap. */
    public static long retryDelayMs(int failures) {
        return Math.min(60_000L, 5_000L << Math.min(4, Math.max(0, failures - 1)));
    }

    public synchronized String dumpDebugState(long nowMs) {
        return "UltronEngine v3.0 {"
                + "inGame=" + wasInGame
                + ", model=" + modelChain[currentModelIdx]
                + ", apiFailures=" + apiFailures
                + ", backoffLeftMs=" + Math.max(0L, aiBackoffUntil - nowMs)
                + ", pending=" + (pending == null ? "none" : pending.event)
                + ", personality=" + personality
                + ", chattiness=" + chattiness
                + ", kills=" + statKills
                + ", headshots=" + statHeadshots
                + ", wins=" + statWins
                + ", losses=" + statLosses
                + "}";
    }
}
