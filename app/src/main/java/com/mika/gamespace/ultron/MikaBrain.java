package com.mika.gamespace.ultron;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * MikaBrain: poore game space ka ek hi darwaza.
 * MikaBrain -> ApexUltron -> EliteUltron -> UltronEngine.
 * Antigravity ke apne engines Module bankar register honge.
 */
public final class MikaBrain {

    public interface Module {
        String name();
        /** User ki baat aapki hai to jawab do, warna null. */
        String handle(String input, long nowMs);
        /** Har tick par. Kuch bolna ho to chhoti line lautao, warna null. Khud TTS mat chalao. */
        String tick(UltronEngine.ControlFrame frame, long nowMs);
    }

    private static final int MAX_FAILS = 3;

    private static final class Slot {
        final Module module;
        int fails;
        Slot(Module m) { module = m; }
    }

    public final UltronEngine core = new UltronEngine();
    public final EliteUltron elite = new EliteUltron(core);
    public final ApexUltron apex = new ApexUltron(core, elite);
    private final List<Slot> slots = new ArrayList<>();

    private UltronEngine.PhoneState last;
    private String lastSaid;
    private long sessionStart = -1L;
    private long remindAt = -1L;
    private boolean preferCloudVoice = false;

    public synchronized void setPreferCloudVoice(boolean v) {
        preferCloudVoice = v;
        core.configure(null, null, null, v);
    }

    public synchronized void register(Module m) {
        if (m != null) slots.add(new Slot(m));
    }

    /** Orchestrator engine.tick ki jagah ye bulaye. speech null ho to chup. */
    public synchronized UltronEngine.ControlFrame tick(UltronEngine.PhoneState state) {
        last = state;
        if (!state.inGame) sessionStart = -1L;
        else if (sessionStart < 0L) sessionStart = state.nowMs;
        if (remindAt >= 0L && state.nowMs >= remindAt) {
            remindAt = -1L;
            core.offer(UltronEngine.Event.CUSTOM, state.nowMs, "Time ho gaya, tumne yaad dilane ko bola tha!");
        }
        UltronEngine.ControlFrame frame = core.tick(state);
        if (frame.speech != null) lastSaid = frame.speech.spokenText;
        for (Slot s : slots) {
            if (s.fails >= MAX_FAILS) continue;
            try {
                String line = s.module.tick(frame, state.nowMs);
                if (line != null && !line.trim().isEmpty()) {
                    core.offer(UltronEngine.Event.TIP, state.nowMs, line);
                }
            } catch (RuntimeException ex) {
                s.fails++;   // kharab module baaki app ko nahi girayega
            }
        }
        return frame;
    }

    public synchronized boolean shouldSpeak(UltronEngine.SpeechCommand cmd, long nowMs) {
        return apex.shouldSpeak(cmd, nowMs);
    }

    /**
     * handled == false ho tabhi Gemini se poochho. Jawab Brain khud agle tick par bolta hai,
     * isliye caller TTS na chalaye.
     */
    public synchronized ApexUltron.Reply handle(String input, long nowMs) {
        ApexUltron.Reply r = route(input, nowMs);
        if (r.say != null) core.offer(UltronEngine.Event.CUSTOM, nowMs, r.say);
        return r;
    }

    private ApexUltron.Reply route(String input, long nowMs) {
        if (input != null && !apex.isRinging(nowMs)) {
            String own = ownCommand(input.toLowerCase(Locale.ROOT).trim(), nowMs);
            if (own != null) return new ApexUltron.Reply(true, ApexUltron.Action.NONE, own, "brain");
        }
        ApexUltron.Reply r = apex.handle(input, nowMs);
        if (r.handled) return r;
        for (Slot s : slots) {
            if (s.fails >= MAX_FAILS) continue;
            try {
                String say = s.module.handle(input, nowMs);
                if (say != null) return new ApexUltron.Reply(true, ApexUltron.Action.NONE, say, s.module.name());
            } catch (RuntimeException ex) {
                s.fails++;
            }
        }
        return r;
    }

    private static final Pattern REMIND = Pattern.compile("(\\d{1,3})\\s*min.*yaad (dila|kara)");
    private static final Pattern NAME = Pattern.compile("^mera naam (\\p{L}{2,20})( hai)?$");
    private static final Pattern DEV_ASK = Pattern.compile(
            "(developer|creator|founder|author|owner|malik|kisne banaya|banane wala|banaya hai|who made you|who built you|who created you|transsion|infinix|tecno|techna)");
    private static final Pattern MATH_ONLY = Pattern.compile("^[\\d\\s.+\\-*/()]+$");

    private String ownCommand(String t, long nowMs) {
        if (DEV_ASK.matcher(t).find() && (t.contains("dev") || t.contains("creat") || t.contains("banay")
                || t.contains("made") || t.contains("built") || t.contains("owner") || t.contains("founder")
                || t.contains("malik") || t.contains("author") || t.contains("transsion")
                || t.contains("infinix") || t.contains("tecno") || t.contains("techna"))) {
            return "Mujhe Harshit Kesarwani ne banaya hai! Main Mika Game Space ki AI companion hoon.";
        }
        Matcher m = REMIND.matcher(t);
        if (m.find()) {
            int min = Integer.parseInt(m.group(1));
            if (min < 1 || min > 180) return "1 se 180 minute ke beech bolo.";
            remindAt = nowMs + min * 60_000L;
            return "Theek hai, " + min + " minute baad yaad dilaungi.";
        }
        m = NAME.matcher(t);
        if (m.find()) {
            core.configure(m.group(1), null, null, preferCloudVoice);
            return "Theek hai " + m.group(1) + ", yaad rahega.";
        }
        for (UltronEngine.Personality p : UltronEngine.Personality.values()) {
            if (t.equals(p.name().toLowerCase(Locale.ROOT) + " mode")) {
                core.configure(null, null, p, preferCloudVoice);
                return "Ab main " + p.name().toLowerCase(Locale.ROOT) + " mode mein hoon.";
            }
        }
        if (t.equals("dobara bolo") || t.equals("phir se bolo") || t.equals("repeat")) {
            return lastSaid != null ? lastSaid : "Abhi tak kuch nahi bola.";
        }
        if (MATH_ONLY.matcher(t).matches() && t.matches(".*\\d\\s*[+\\-*/].*")) {
            double v = evalSafeMath(t);
            if (!Double.isNaN(v) && !Double.isInfinite(v)) {
                String formatted = (Math.floor(v) == v && Math.abs(v) < 1e12)
                        ? String.valueOf((long) v)
                        : String.format(Locale.US, "%.4f", v).replaceAll("0+$", "").replaceAll("\\.$", "");
                return "Jawab hai " + formatted + ".";
            }
            return "Ye hisaab nahi ho paaya.";
        }
        if (t.contains("kitni der")) {
            return sessionStart < 0L ? "Abhi koi game nahi chal raha."
                    : (nowMs - sessionStart) / 60_000L + " minute se khel rahe ho.";
        }
        if (t.startsWith("phone check") || t.startsWith("phone kaisa")) {
            return last == null ? "Abhi data nahi aaya."
                    : ApexUltron.preMatchCheck(last.tempC, last.freeRamMb, last.batteryPct, last.charging, last.pingMs);
        }
        if (last != null && t.contains("battery")) return "Battery " + last.batteryPct + "% hai.";
        if (last != null && (t.contains("temperature") || t.contains("garam"))) {
            return "Phone " + Math.round(last.tempC) + " degree par hai.";
        }
        if (last != null && t.contains("ping")) {
            return last.pingMs < 0 ? "Ping abhi pata nahi." : "Ping " + last.pingMs + "ms hai.";
        }
        return null;
    }

    /** Safe recursive-descent math parser (no eval, adopted from Mika brain.js). */
    static double evalSafeMath(String src) {
        final String s = src.replaceAll("\\s+", "");
        final int[] pos = { 0 };
        class Parser {
            double parseExpr() {
                double v = parseTerm();
                while (pos[0] < s.length()) {
                    char c = s.charAt(pos[0]);
                    if (c == '+' || c == '-') {
                        pos[0]++;
                        double rhs = parseTerm();
                        v = (c == '+') ? (v + rhs) : (v - rhs);
                    } else break;
                }
                return v;
            }
            double parseTerm() {
                double v = parseAtom();
                while (pos[0] < s.length()) {
                    char c = s.charAt(pos[0]);
                    if (c == '*' || c == '/') {
                        pos[0]++;
                        double rhs = parseAtom();
                        v = (c == '*') ? (v * rhs) : (rhs == 0.0 ? Double.NaN : (v / rhs));
                    } else break;
                }
                return v;
            }
            double parseAtom() {
                if (pos[0] >= s.length()) return Double.NaN;
                char c = s.charAt(pos[0]);
                if (c == '+') { pos[0]++; return parseAtom(); }
                if (c == '-') { pos[0]++; return -parseAtom(); }
                if (c == '(') {
                    pos[0]++;
                    double v = parseExpr();
                    if (pos[0] < s.length() && s.charAt(pos[0]) == ')') pos[0]++;
                    return v;
                }
                int start = pos[0];
                while (pos[0] < s.length() && (Character.isDigit(s.charAt(pos[0])) || s.charAt(pos[0]) == '.')) {
                    pos[0]++;
                }
                if (start == pos[0]) return Double.NaN;
                try {
                    return Double.parseDouble(s.substring(start, pos[0]));
                } catch (NumberFormatException e) {
                    return Double.NaN;
                }
            }
        }
        double res = new Parser().parseExpr();
        return pos[0] == s.length() ? res : Double.NaN;
    }

    public synchronized String status() {
        StringBuilder b = new StringBuilder("MikaBrain > Apex > Elite > Ultron");
        for (Slot s : slots) b.append(" | ").append(s.module.name()).append(s.fails >= MAX_FAILS ? " (OFF)" : " (ON)");
        return b.toString();
    }
}
