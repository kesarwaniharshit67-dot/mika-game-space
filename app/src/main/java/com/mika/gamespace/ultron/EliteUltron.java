package com.mika.gamespace.ultron;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * EliteUltron v1.0 — Mika Game Space ka "Founder & CEO" Meta-Engine
 * aur Mika AI ke Brain ka Doosra Hissa (Strategic Cortex + Self-Healing Supervisor).
 *
 * Dual-Brain Architecture:
 *   - Hemisphere 1: UltronEngine v3.0 (Fast Reflex Brain — 250ms–500ms voice, RAM/heat guard, OCR).
 *   - Hemisphere 2: EliteUltron v1.0  (Strategic CEO — Tactical Analytics, Offline Memory,
 *                                      Self-Healing Watchdog, Auto-Tuning, Active Cooler, Crosshair,
 *                                      and Honest Non-Root / Optional-Shizuku Hardware Telemetry).
 *
 * Pure Java (zero Android imports), thread-safe, zero-allocation hot paths,
 * tuned for mobile devices of varying RAM and Android 8.0+.
 */
public final class EliteUltron {

    // =========================================================================
    // 1. ENUMS & MODELS
    // =========================================================================

    public enum GameProfileType {
        FREE_FIRE,
        BGMI,
        GENERIC
    }

    public enum Subsystem {
        VOICE_TTS,
        OVERLAY_3D,
        NET_GUARD_VPN,
        SCREEN_WATCHER_OCR,
        AI_VISION
    }

    public enum RecoveryAction {
        NONE,
        REINIT_TTS_ENGINE,
        UNLOAD_3D_WEBVIEW_NOW,
        RESTART_NET_GUARD,
        THROTTLE_OCR_AND_TRIM_CACHE,
        ROTATE_AI_MODEL_SILENTLY,
        FORCE_GC_AND_TRIM_OWN_MEMORY
    }

    public enum CrosshairStyle {
        OFF,
        DOT,
        PLUS,
        CIRCLE_DOT,
        TACTICAL_T
    }

    public static final class CrosshairPreset {
        public final CrosshairStyle style;
        public final String hexColor;
        public final int sizeDp;
        public final float opacity;

        public CrosshairPreset(CrosshairStyle style, String hexColor, int sizeDp, float opacity) {
            this.style = style != null ? style : CrosshairStyle.OFF;
            this.hexColor = (hexColor != null && !hexColor.isEmpty()) ? hexColor : "#00E676";
            this.sizeDp = Math.max(8, Math.min(48, sizeDp));
            this.opacity = Math.max(0.15f, Math.min(1.0f, opacity));
        }
    }

    public static final class TacticalProfile {
        public final GameProfileType type;
        public final String displayName;
        public final CrosshairPreset crosshair;
        public final long zoneReminderIntervalMs;
        public final long healReminderCooldownMs;
        public final boolean preferNetGuard;
        public final UltronEngine.GameMode defaultGameMode;

        public TacticalProfile(
                GameProfileType type,
                String displayName,
                CrosshairPreset crosshair,
                long zoneReminderIntervalMs,
                long healReminderCooldownMs,
                boolean preferNetGuard,
                UltronEngine.GameMode defaultGameMode) {
            this.type = type;
            this.displayName = displayName;
            this.crosshair = crosshair;
            this.zoneReminderIntervalMs = zoneReminderIntervalMs;
            this.healReminderCooldownMs = healReminderCooldownMs;
            this.preferNetGuard = preferNetGuard;
            this.defaultGameMode = defaultGameMode;
        }
    }

    /**
     * Real hardware & system signals (100% honest Android 14 non-root + optional Shizuku).
     */
    public static final class EliteTelemetryInput {
        public final long nowMs;                 // SystemClock.elapsedRealtime()
        public final float tempC;                // Battery temp in Celsius
        public final float thermalHeadroom;      // PowerManager.getThermalHeadroom(10); -1 if N/A
        public final int batteryCurrentMa;       // BatteryManager.BATTERY_PROPERTY_CURRENT_NOW (abs mA); -1 if N/A
        public final long freeRamMb;             // ActivityManager availMem MB
        public final long ownAppPssMb;           // Debug.MemoryInfo totalPss MB (Mika's own RAM)
        public final int pingMs;                 // Real TCP ping ms; -1 if offline
        public final int displayHz;              // Display.getRefreshRate()
        public final int choreographerFps;       // Real UI/Overlay frame pacing FPS (non-root)
        public final int shizukuRealGameFps;     // SurfaceFlinger game FPS ONLY if Shizuku active; -1 otherwise
        public final boolean shizukuActive;
        public final boolean inGame;
        public final String activeGamePackage;

        public EliteTelemetryInput(
                long nowMs, float tempC, float thermalHeadroom, int batteryCurrentMa,
                long freeRamMb, long ownAppPssMb, int pingMs, int displayHz,
                int choreographerFps, int shizukuRealGameFps, boolean shizukuActive,
                boolean inGame, String activeGamePackage) {
            this.nowMs = nowMs;
            this.tempC = tempC;
            this.thermalHeadroom = thermalHeadroom;
            this.batteryCurrentMa = batteryCurrentMa;
            this.freeRamMb = freeRamMb;
            this.ownAppPssMb = ownAppPssMb;
            this.pingMs = pingMs;
            this.displayHz = displayHz;
            this.choreographerFps = choreographerFps;
            this.shizukuRealGameFps = shizukuRealGameFps;
            this.shizukuActive = shizukuActive;
            this.inGame = inGame;
            this.activeGamePackage = activeGamePackage;
        }
    }

    /**
     * CEO Supervisor output — controls optimization, self-healing, tactical HUD & honest load index.
     */
    public static final class ExecutiveDirective {
        public final int estimatedSocLoadPct;    // 0..100 derived from thermalHeadroom + temp + battery mA
        public final int displayedFps;           // shizukuRealGameFps if active, else choreographerFps
        public final boolean isRealGameFps;      // True ONLY when Shizuku SurfaceFlinger is active
        public final int tiltScore;              // 0..100 player tilt/fatigue estimator
        public final boolean activeCoolerMode;
        public final TacticalProfile activeProfile;
        public final List<RecoveryAction> recoveryActions;
        public final String statusSummary;

        ExecutiveDirective(
                int estimatedSocLoadPct,
                int displayedFps,
                boolean isRealGameFps,
                int tiltScore,
                boolean activeCoolerMode,
                TacticalProfile activeProfile,
                List<RecoveryAction> recoveryActions,
                String statusSummary) {
            this.estimatedSocLoadPct = estimatedSocLoadPct;
            this.displayedFps = displayedFps;
            this.isRealGameFps = isRealGameFps;
            this.tiltScore = tiltScore;
            this.activeCoolerMode = activeCoolerMode;
            this.activeProfile = activeProfile;
            this.recoveryActions = Collections.unmodifiableList(recoveryActions);
            this.statusSummary = statusSummary;
        }
    }

    public static final class OfflineReply {
        public final boolean handled;
        public final String replyText;
        public final String actionTag; // e.g., "COOLER_ON", "CROSSHAIR_NEXT", "SHOW_REPORT", null

        OfflineReply(boolean handled, String replyText, String actionTag) {
            this.handled = handled;
            this.replyText = replyText;
            this.actionTag = actionTag;
        }
    }

    public static final class MatchRecord {
        public final long timestampMs;
        public final GameProfileType game;
        public final int kills;
        public final int headshots;
        public final boolean won;
        public final float peakTempC;
        public final long minFreeRamMb;

        public MatchRecord(long timestampMs, GameProfileType game, int kills, int headshots,
                           boolean won, float peakTempC, long minFreeRamMb) {
            this.timestampMs = timestampMs;
            this.game = game;
            this.kills = kills;
            this.headshots = headshots;
            this.won = won;
            this.peakTempC = peakTempC;
            this.minFreeRamMb = minFreeRamMb;
        }
    }

    // =========================================================================
    // 2. INTERNAL STATE
    // =========================================================================

    private static final int MAX_MEMORY_ENTRIES = 80;
    private static final int MAX_MATCH_HISTORY = 30;
    private static final long OWN_APP_RAM_CEILING_MB = 520L; // Android 13/14 64-bit Compose + ML Kit + Chromium WebView + 11MB VRM normally hits 320-450MB PSS

    private final UltronEngine coreUltron;

    // 1. Tactical Profiles & Active Cooler
    private final EnumMap<GameProfileType, TacticalProfile> profiles = new EnumMap<>(GameProfileType.class);
    private GameProfileType activeGameType = GameProfileType.FREE_FIRE;
    private boolean activeCoolerMode = false;
    private long lastZoneReminderAtMs = 0L;

    // 2. Self-Healing Watchdog State
    private final EnumMap<Subsystem, Integer> failureCounts = new EnumMap<>(Subsystem.class);
    private final EnumMap<Subsystem, Long> lastRecoveryAt = new EnumMap<>(Subsystem.class);
    private long lastThresholdSyncAtMs = 0L;

    // 3. Offline Long-Term Memory (Sensitivity, Favourite Guns, Squad Callouts, Notes)
    private final LinkedHashMap<String, String> memoryVault = new LinkedHashMap<>();

    // 4. Match History & Pro Analytics
    private final List<MatchRecord> matchHistory = new ArrayList<>();
    private int tiltScore = 0;

    public EliteUltron(UltronEngine coreUltron) {
        if (coreUltron == null) {
            throw new IllegalArgumentException("coreUltron must not be null");
        }
        this.coreUltron = coreUltron;
        initDefaultProfiles();
        for (Subsystem s : Subsystem.values()) {
            failureCounts.put(s, 0);
            lastRecoveryAt.put(s, 0L);
        }
    }

    private void initDefaultProfiles() {
        profiles.put(
                GameProfileType.FREE_FIRE,
                new TacticalProfile(
                        GameProfileType.FREE_FIRE,
                        "Free Fire / Max",
                        new CrosshairPreset(CrosshairStyle.OFF, "#00E676", 14, 0.85f),
                        180_000L, // 3 min zone rotation check
                        45_000L,
                        true,
                        UltronEngine.GameMode.PRO_GAMER
                )
        );
        profiles.put(
                GameProfileType.BGMI,
                new TacticalProfile(
                        GameProfileType.BGMI,
                        "BGMI",
                        new CrosshairPreset(CrosshairStyle.OFF, "#35E0FF", 18, 0.80f),
                        240_000L, // 4 min zone rotation check
                        60_000L,
                        true,
                        UltronEngine.GameMode.PRO_GAMER
                )
        );
        profiles.put(
                GameProfileType.GENERIC,
                new TacticalProfile(
                        GameProfileType.GENERIC,
                        "General Game",
                        new CrosshairPreset(CrosshairStyle.OFF, "#FFFFFF", 16, 0.75f),
                        0L,
                        60_000L,
                        false,
                        UltronEngine.GameMode.BALANCED
                )
        );
    }

    // =========================================================================
    // 3. ACTIVE COOLER & TACTICAL PROFILE CONTROLS
    // =========================================================================

    /**
     * External semiconductor cooler (e.g. Ant Esports ICE20) lagane par thermal threshold +2.5C
     * relax karta hai; hatane par safe defaults (39C / 42C) wapas set karta hai.
     */
    public synchronized void setActiveCoolerMode(boolean enabled) {
        this.activeCoolerMode = enabled;
        syncCoreUltronThresholds();
    }

    public synchronized boolean isActiveCoolerMode() {
        return activeCoolerMode;
    }

    public synchronized void updateCrosshair(GameProfileType type, CrosshairPreset preset) {
        TacticalProfile old = profiles.get(type);
        if (old == null || preset == null) return;
        profiles.put(type, new TacticalProfile(
                old.type, old.displayName, preset,
                old.zoneReminderIntervalMs, old.healReminderCooldownMs,
                old.preferNetGuard, old.defaultGameMode
        ));
    }

    public synchronized TacticalProfile getActiveProfile() {
        TacticalProfile p = profiles.get(activeGameType);
        return p != null ? p : profiles.get(GameProfileType.GENERIC);
    }

    public static GameProfileType detectGameType(String packageName) {
        if (packageName == null) return GameProfileType.GENERIC;
        String p = packageName.toLowerCase(Locale.ROOT);
        if (p.contains("freefire") || p.contains("dts.freefire")) {
            return GameProfileType.FREE_FIRE;
        }
        if (p.contains("pubg") || p.contains("imobile") || p.contains("bgmi")) {
            return GameProfileType.BGMI;
        }
        return GameProfileType.GENERIC;
    }

    private void syncCoreUltronThresholds() {
        if (activeCoolerMode) {
            coreUltron.configureHardwareThresholds(
                    450L,       // low-RAM LMKD guard stays strict
                    41.5f,      // +2.5C warn relaxation with cooler
                    44.5f,      // +2.5C emergency relaxation with cooler
                    115,
                    25_000L,
                    45L * 60_000L
            );
        } else {
            coreUltron.configureHardwareThresholds(
                    450L,
                    39.0f,
                    42.0f,
                    120,
                    25_000L,
                    45L * 60_000L
            );
        }
    }

    // =========================================================================
    // 4. SELF-HEALING WATCHDOG (AUTO-OPTIMIZES & RECOVERS SUB-ENGINES)
    // =========================================================================

    public synchronized void reportSubsystemHealthy(Subsystem subsystem) {
        if (subsystem != null) {
            failureCounts.put(subsystem, 0);
        }
    }

    public synchronized void reportSubsystemError(Subsystem subsystem, long nowMs) {
        if (subsystem == null) return;
        int count = failureCounts.getOrDefault(subsystem, 0) + 1;
        failureCounts.put(subsystem, count);
    }

    /**
     * CEO Supervisor tick — har 1–2 second par bulao.
     * Sub-engines ki health check karta hai, khud recovery actions deta hai,
     * honest SoC load compute karta hai, aur tactical zone reminders trigger karta hai.
     */
    public synchronized ExecutiveDirective supervise(EliteTelemetryInput in) {
        long now = in.nowMs;
        if (in.inGame && in.activeGamePackage != null) {
            activeGameType = detectGameType(in.activeGamePackage);
        }
        TacticalProfile profile = getActiveProfile();

        // Periodically keep core Ultron thresholds synced
        if (now - lastThresholdSyncAtMs >= 15_000L) {
            syncCoreUltronThresholds();
            lastThresholdSyncAtMs = now;
        }

        List<RecoveryAction> actions = new ArrayList<>(4);

        // 1. Self-Healing: TTS failed repeatedly -> trigger clean re-init
        if (failureCounts.getOrDefault(Subsystem.VOICE_TTS, 0) >= 2 && canRecover(Subsystem.VOICE_TTS, now, 15_000L)) {
            actions.add(RecoveryAction.REINIT_TTS_ENGINE);
            markRecovered(Subsystem.VOICE_TTS, now);
        }

        // 2. Self-Healing: Own app RAM bloat or device RAM tight -> unload 3D + trim caches
        boolean ownRamHigh = in.ownAppPssMb > OWN_APP_RAM_CEILING_MB;
        long coreRamEmergency = coreUltron.getRamEmergencyMb();
        boolean deviceRamTight = in.freeRamMb > 0L && in.freeRamMb < coreRamEmergency;
        if ((ownRamHigh || deviceRamTight) && canRecover(Subsystem.OVERLAY_3D, now, 30_000L)) {
            coreUltron.notifyExternal3dPause(now);
            actions.add(RecoveryAction.UNLOAD_3D_WEBVIEW_NOW);
            actions.add(RecoveryAction.FORCE_GC_AND_TRIM_OWN_MEMORY);
            markRecovered(Subsystem.OVERLAY_3D, now);
        }

        // 3. Self-Healing: NetGuard dropped mid-game -> restart tunnel
        if (in.inGame && failureCounts.getOrDefault(Subsystem.NET_GUARD_VPN, 0) >= 1
                && canRecover(Subsystem.NET_GUARD_VPN, now, 20_000L)) {
            actions.add(RecoveryAction.RESTART_NET_GUARD);
            markRecovered(Subsystem.NET_GUARD_VPN, now);
        }

        // 4. Self-Healing: OCR lagging or failing -> throttle & trim bitmap cache
        if (failureCounts.getOrDefault(Subsystem.SCREEN_WATCHER_OCR, 0) >= 3
                && canRecover(Subsystem.SCREEN_WATCHER_OCR, now, 30_000L)) {
            actions.add(RecoveryAction.THROTTLE_OCR_AND_TRIM_CACHE);
            markRecovered(Subsystem.SCREEN_WATCHER_OCR, now);
        }

        // 5. Self-Healing: AI Vision 503/429 streak -> force silent model rotation
        if (failureCounts.getOrDefault(Subsystem.AI_VISION, 0) >= 2
                && canRecover(Subsystem.AI_VISION, now, 15_000L)) {
            actions.add(RecoveryAction.ROTATE_AI_MODEL_SILENTLY);
            markRecovered(Subsystem.AI_VISION, now);
        }

        // 6. Tactical Zone Rotation Reminder (in-game, non-intrusive via UltronEngine)
        if (in.inGame && profile.zoneReminderIntervalMs > 0L) {
            if (lastZoneReminderAtMs == 0L) {
                lastZoneReminderAtMs = now;
            } else if ((now - lastZoneReminderAtMs) >= profile.zoneReminderIntervalMs) {
                lastZoneReminderAtMs = now;
                coreUltron.offer(
                        UltronEngine.Event.TIP,
                        now,
                        "Zone aur medkits check kar lo, rotation time par rakhna!"
                );
            }
        } else {
            lastZoneReminderAtMs = 0L;
        }

        // 7. Honest SoC Load Estimator (0..100%) from real non-root Android 14 signals
        int socLoad = computeHonestSocLoadPct(in);

        // 8. Honest FPS selection (Shizuku SurfaceFlinger if active, else Choreographer UI pacing)
        boolean isRealGameFps = in.shizukuActive && in.shizukuRealGameFps > 0;
        int displayedFps = isRealGameFps
                ? in.shizukuRealGameFps
                : Math.max(0, Math.min(in.displayHz > 0 ? in.displayHz : 90, in.choreographerFps));

        String summary = String.format(
                Locale.US,
                "EliteUltron [%s] Load:%d%% | %s:%d | RAM:%dMB | Tilt:%d%%",
                profile.type.name(),
                socLoad,
                isRealGameFps ? "GameFPS" : "UI-FPS",
                displayedFps,
                in.freeRamMb,
                tiltScore
        );

        return new ExecutiveDirective(
                socLoad, displayedFps, isRealGameFps, tiltScore,
                activeCoolerMode, profile, actions, summary
        );
    }

    private boolean canRecover(Subsystem s, long nowMs, long cooldownMs) {
        long last = lastRecoveryAt.getOrDefault(s, 0L);
        return (nowMs - last) >= cooldownMs;
    }

    private void markRecovered(Subsystem s, long nowMs) {
        lastRecoveryAt.put(s, nowMs);
        failureCounts.put(s, 0);
    }

    /**
     * Computes a realistic 0..100% SoC thermal/power pressure index using only real Android 14 APIs:
     * thermalHeadroom (primary), battery current draw in mA (CPU+GPU power proxy), and tempC.
     */
    public static int computeHonestSocLoadPct(EliteTelemetryInput in) {
        float score = 0f;
        float weightSum = 0f;

        if (in.thermalHeadroom >= 0f) {
            float hrPct = Math.min(100f, in.thermalHeadroom * 100f);
            score += hrPct * 0.50f;
            weightSum += 0.50f;
        }
        if (in.batteryCurrentMa > 0) {
            // typical mobile gaming draw: ~350mA idle -> ~1350mA heavy load
            float maPct = Math.max(0f, Math.min(100f, ((in.batteryCurrentMa - 250f) / 1150f) * 100f));
            score += maPct * 0.30f;
            weightSum += 0.30f;
        }
        if (in.tempC > 0f) {
            float tempPct = Math.max(0f, Math.min(100f, ((in.tempC - 30f) / 15f) * 100f));
            score += tempPct * 0.20f;
            weightSum += 0.20f;
        }

        if (weightSum <= 0f) return 0;
        return Math.max(0, Math.min(100, Math.round(score / weightSum)));
    }

    // =========================================================================
    // 5. PRO ANALYTICS & TILT ENGINE
    // =========================================================================

    public synchronized void recordMatchCompleted(
            long nowMs, GameProfileType game, int kills, int headshots,
            boolean won, float peakTempC, long minFreeRamMb) {
        if (matchHistory.size() >= MAX_MATCH_HISTORY) {
            matchHistory.remove(0);
        }
        matchHistory.add(new MatchRecord(nowMs, game, kills, headshots, won, peakTempC, minFreeRamMb));

        // Update Tilt Score (0..100): losses & hot phone increase tilt, wins cool it down
        if (won) {
            tiltScore = Math.max(0, tiltScore - 30);
        } else {
            int delta = (kills == 0) ? 28 : 18;
            if (peakTempC >= 41.5f) delta += 10;
            tiltScore = Math.min(100, tiltScore + delta);
        }
    }

    public synchronized String buildProAnalyticsSummary() {
        UltronEngine.SessionStats s = coreUltron.getSessionStats();
        int totalMatches = Math.max(s.matches, s.wins + s.losses);
        int hsPct = s.kills > 0 ? (s.headshots * 100) / s.kills : 0;
        int winPct = (s.wins + s.losses) > 0 ? (s.wins * 100) / (s.wins + s.losses) : 0;
        return String.format(
                Locale.US,
                "Matches: %d | Kills: %d (%d%% HS) | Win Rate: %d%% | Best Streak: %dx | Tilt: %d%%",
                totalMatches, s.kills, hsPct, winPct, s.bestStreak, tiltScore
        );
    }

    public synchronized List<MatchRecord> getMatchHistory() {
        return Collections.unmodifiableList(new ArrayList<>(matchHistory));
    }

    // =========================================================================
    // 6. OFFLINE AI & LONG-TERM MEMORY (ZERO-INTERNET SECOND BRAIN)
    // =========================================================================

    public synchronized void remember(String key, String value) {
        if (key == null || value == null) return;
        String k = normalizeKey(key);
        String v = value.trim();
        if (k.isEmpty() || v.isEmpty()) return;
        if (memoryVault.size() >= MAX_MEMORY_ENTRIES && !memoryVault.containsKey(k)) {
            String firstKey = memoryVault.keySet().iterator().next();
            memoryVault.remove(firstKey);
        }
        memoryVault.put(k, v);
    }

    public synchronized String recall(String key) {
        if (key == null) return null;
        return memoryVault.get(normalizeKey(key));
    }

    public synchronized Map<String, String> exportMemory() {
        return new LinkedHashMap<>(memoryVault);
    }

    public synchronized void importMemory(Map<String, String> saved) {
        if (saved == null) return;
        for (Map.Entry<String, String> e : saved.entrySet()) {
            remember(e.getKey(), e.getValue());
        }
    }

    public synchronized void clearAllMemory() {
        memoryVault.clear();
    }

    /**
     * Instant 0ms offline Hinglish command & memory router.
     * Agar match mil jaye to bina internet / bina Gemini API call ke turant reply deta hai.
     */
    public synchronized OfflineReply processOfflineQuery(String rawInput) {
        if (rawInput == null || rawInput.trim().isEmpty()) {
            return new OfflineReply(false, null, null);
        }
        String text = rawInput.trim();
        String lower = text.toLowerCase(Locale.ROOT);

        // 1. Active Cooler toggle
        if (lower.contains("cooler")) {
            if (lower.contains("off") || lower.contains("band") || lower.contains("hata")) {
                setActiveCoolerMode(false);
                return new OfflineReply(true, "Active Cooler mode OFF! Normal 39°C/42°C thermal guard active.", "COOLER_OFF");
            }
            if (lower.contains("on") || lower.contains("chalu") || lower.contains("laga")) {
                setActiveCoolerMode(true);
                return new OfflineReply(true, "Active Cooler mode ON! Thermal limit +2.5°C relax kar di hai.", "COOLER_ON");
            }
        }

        // 3. Pro Stats / KD / Report recall
        if (lower.contains("kd") || lower.contains("k/d") || lower.contains("report")
                || lower.contains("headshot rate") || lower.contains("stats")) {
            return new OfflineReply(true, buildProAnalyticsSummary(), "SHOW_REPORT");
        }

        // 4. Save memory: "yaad rakh mera <key> <value> hai" or "save <key> = <value>"
        if (lower.startsWith("yaad rakh") || lower.startsWith("remember")) {
            String cleaned = text.replaceFirst("(?i)^(yaad rakh(?:na|o)?|remember)\\s*(?:ki|that)?\\s*", "").trim();
            if (cleaned.contains("=")) {
                String[] parts = cleaned.split("=", 2);
                remember(parts[0], parts[1]);
                return new OfflineReply(true, "Yaad rakh liya: " + parts[0].trim() + " = " + parts[1].trim(), null);
            }
            if (!cleaned.isEmpty()) {
                remember("note_" + (memoryVault.size() + 1), cleaned);
                return new OfflineReply(true, "Theek hai, yaad rakh liya: " + cleaned, null);
            }
        }

        // 5. Recall saved sensitivity / gun / callout / memory
        if (lower.contains("sensi") || lower.contains("sensitivity")) {
            String val = recall("sensitivity");
            if (val != null) return new OfflineReply(true, "Tumhari saved sensitivity: " + val, null);
            return new OfflineReply(true, "Abhi koi sensitivity save nahi hai. Bolo: 'yaad rakh sensitivity = 95-90-85'", null);
        }

        if (lower.contains("kya yaad") || lower.contains("memory dikhao")) {
            if (memoryVault.isEmpty()) {
                return new OfflineReply(true, "Abhi kuch save nahi hai. Sensitivity ya fav gun save kara sakte ho!", null);
            }
            StringBuilder sb = new StringBuilder("Mujhe ye yaad hai: ");
            int count = 0;
            for (Map.Entry<String, String> e : memoryVault.entrySet()) {
                if (count > 0) sb.append(" • ");
                sb.append(e.getKey()).append(": ").append(e.getValue());
                if (++count >= 5) break;
            }
            return new OfflineReply(true, sb.toString(), null);
        }

        // Direct key lookup in vault
        for (Map.Entry<String, String> e : memoryVault.entrySet()) {
            if (lower.contains(e.getKey())) {
                return new OfflineReply(true, e.getKey() + ": " + e.getValue(), null);
            }
        }

        return new OfflineReply(false, null, null);
    }

    private static String normalizeKey(String key) {
        return key.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
    }
}
