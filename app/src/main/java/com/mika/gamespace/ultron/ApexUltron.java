package com.mika.gamespace.ultron;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;

/**
 * ApexUltron: UltronEngine aur EliteUltron ke upar ki layer.
 * User ki baat sunna, call ka faisla, kab chup rehna, match se pehle phone check.
 * Pure Java, koi Android import nahi.
 */
public final class ApexUltron {

    public enum Action { NONE, ANSWER_CALL, REJECT_CALL, QUIET_ON, QUIET_OFF, EVENT_OFF, EVENT_ON, ELITE }

    public static final class Reply {
        public final boolean handled;
        public final Action action;
        public final String say;      // null = kuch mat bolo
        public final String tag;      // Elite ka actionTag
        Reply(boolean handled, Action action, String say, String tag) {
            this.handled = handled; this.action = action; this.say = say; this.tag = tag;
        }
    }

    private static final long QUIET_MS = 10 * 60_000L;
    private static final long RING_MS = 45_000L;

    private final UltronEngine core;
    private final EliteUltron elite;
    private final EnumSet<UltronEngine.Event> off = EnumSet.noneOf(UltronEngine.Event.class);
    private long quietUntil = 0L;
    private long ringingUntil = 0L;

    public ApexUltron(UltronEngine core, EliteUltron elite) {
        if (core == null || elite == null) throw new IllegalArgumentException("engines required");
        this.core = core;
        this.elite = elite;
    }

    // ---- Call ----

    public synchronized void onRinging(String callerName, long nowMs) {
        ringingUntil = nowMs + RING_MS;
        core.offer(UltronEngine.Event.CALL, nowMs, callerName);
    }

    public synchronized void onCallEnded() {
        ringingUntil = 0L;
    }

    public synchronized boolean isRinging(long nowMs) {
        return nowMs < ringingUntil;
    }

    // ---- Speech gate: orchestrator har SpeechCommand yahan se pass kare ----

    public synchronized boolean shouldSpeak(UltronEngine.SpeechCommand cmd, long nowMs) {
        if (cmd == null) return false;
        if (cmd.priority >= 80 || cmd.event == UltronEngine.Event.CUSTOM) return true;            // call, RAM, heat, battery hamesha
        return nowMs >= quietUntil && !off.contains(cmd.event);
    }

    // ---- User command (voice ya button) ----

    public synchronized Reply handle(String input, long nowMs) {
        if (input == null || input.trim().isEmpty()) return new Reply(false, Action.NONE, null, null);
        String t = input.toLowerCase(Locale.ROOT).trim();
        List<String> w = Arrays.asList(t.split("[^\\p{L}\\p{M}\\p{N}]+"));

        if (isRinging(nowMs) && eventIn(w) == null && !any(w, "bolo")) {
            // "mat uthao" ko "uthao" se pehle check karna zaroori hai
            if (any(w, "nahi", "nahin", "no", "mat", "kaat", "kat", "reject", "cut", "नहीं", "मत", "काट")) {
                ringingUntil = 0L;
                return new Reply(true, Action.REJECT_CALL, "Theek hai, call kaat di.", null);
            }
            if (any(w, "haan", "han", "ha", "yes", "utha", "uthao", "uthalo", "accept", "receive", "हाँ", "हां", "उठाओ")) {
                ringingUntil = 0L;
                return new Reply(true, Action.ANSWER_CALL, "Call utha rahi hoon.", null);
            }
        }

        UltronEngine.Event e = eventIn(w);
        if (e != null && any(w, "mat", "band", "off")) {
            off.add(e);
            return new Reply(true, Action.EVENT_OFF, "Theek hai, ye ab nahi bolungi.", null);
        }
        if (e != null && any(w, "bolo", "chalu", "on")) {
            off.remove(e);
            return new Reply(true, Action.EVENT_ON, "Theek hai, ye phir se bolungi.", null);
        }
        if (any(w, "chup", "shant", "quiet") || t.equals("mat bolo")) {
            quietUntil = nowMs + QUIET_MS;
            return new Reply(true, Action.QUIET_ON, "10 minute chup. Zaroori alert phir bhi dungi.", null);
        }
        if (t.equals("bolo") || t.equals("wapas bolo") || t.equals("ab bolo")) {
            quietUntil = 0L;
            return new Reply(true, Action.QUIET_OFF, "Main wapas aa gayi!", null);
        }

        EliteUltron.OfflineReply r = elite.processOfflineQuery(input);
        if (r.handled) return new Reply(true, Action.ELITE, r.replyText, r.actionTag);
        return new Reply(false, Action.NONE, null, null);   // ab Gemini se poochho
    }

    // ---- Match se pehle ek line ----

    public static String preMatchCheck(float tempC, long freeRamMb, int batteryPct,
                                       boolean charging, int pingMs) {
        StringBuilder bad = new StringBuilder();
        if (tempC >= 39f) add(bad, "phone garam hai");
        if (freeRamMb > 0 && freeRamMb < 600) add(bad, "RAM kam hai, background apps band karo");
        if (batteryPct >= 0 && batteryPct <= 20 && !charging) add(bad, "battery " + batteryPct + "% hai");
        if (pingMs >= 120) add(bad, "ping " + pingMs + "ms hai");
        if (pingMs < 0) add(bad, "ping pata nahi chala");
        return bad.length() == 0 ? "Phone ready hai, match lagao!" : "Ruko: " + bad + ".";
    }

    // ---- Settings yaad rakhna (SharedPreferences mein save karo) ----

    public synchronized String exportMuted() {
        StringBuilder b = new StringBuilder();
        for (UltronEngine.Event e : off) { if (b.length() > 0) b.append(','); b.append(e.name()); }
        return b.toString();
    }

    public synchronized void importMuted(String saved) {
        off.clear();
        if (saved == null) return;
        for (String s : saved.split(",")) {
            for (UltronEngine.Event e : UltronEngine.Event.values()) if (e.name().equals(s)) off.add(e);
        }
    }

    private static UltronEngine.Event eventIn(List<String> w) {
        if (any(w, "headshot")) return UltronEngine.Event.HEADSHOT;
        if (any(w, "kill", "kills")) return UltronEngine.Event.KILL;
        if (any(w, "knock")) return UltronEngine.Event.KNOCKED_DOWN;
        if (any(w, "streak")) return UltronEngine.Event.STREAK;
        if (any(w, "tip", "tips")) return UltronEngine.Event.TIP;
        return null;
    }

    private static boolean any(List<String> words, String... keys) {
        for (String k : keys) if (words.contains(k)) return true;
        return false;
    }

    private static void add(StringBuilder b, String s) {
        if (b.length() > 0) b.append(", ");
        b.append(s);
    }
}
