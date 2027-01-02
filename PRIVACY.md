# Privacy Policy — Mika Game Space

Mika Game Space is designed to keep your data on your device with **no ads, no analytics, no tracking SDKs, and no developer-operated servers**.

## What stays on your device
- **Game list, modes, themes, play-time stats, timers, notes, and session logs** are stored locally in app-private storage (`SharedPreferences` / JSON files).
- **API keys (optional):** If you choose to add your own AI or TTS provider key (Gemini, OpenAI-compatible, Anthropic, or ElevenLabs), it is encrypted using **Android Keystore (AES-256-GCM)** and stored only on your device. Keys are never hardcoded, never logged, and never injected into WebView JavaScript.
- **Mika memory & preferences** (name, facts, notes, banner words, muted events, and UI language choice) are stored locally.
- **Crash logs (local only):** If the app crashes, up to 5 recent redacted crash logs (with API-key-like strings scrubbed) are stored locally in app-private storage (`filesDir/crash_reports.json`). They are **never uploaded silently in the background**.
- **Screenshots & screen recordings** (only when you tap Screenshot / Record) are saved locally to your device's `Pictures/MikaGameSpace` or `Movies/MikaGameSpace` folder.
- **Android backup is disabled** (`android:allowBackup="false"`), so app data and preferences are not automatically uploaded to cloud backups.

## Network traffic
The app makes network requests **only** in these user-controlled cases:
1. **Live Ping probe (optional toggle):** Zero-payload TCP connect timing to well-known public DNS endpoints to estimate network latency (not game-server ping).
2. **Your own AI / TTS provider (optional):** Only when you configure your own API key and ask Mika a question, trigger cloud speech, or enable cloud commentary. Requests go directly from your device to the provider you chose (e.g., Google Gemini, OpenAI-compatible endpoint, Anthropic, ElevenLabs) under that provider's privacy policy.
3. **Net Guard (local VPN firewall, OFF by default):** Uses Android's `VpnService` strictly **on-device** to drop background network packets for non-game apps during a match. Zero packets are sent to any external VPN server.
4. **Feedback & Bug Reports (manual only):** Opening a GitHub Issue or tapping Share in the Feedback / Crash screen passes only the previewed non-personal text (optional device specs + optional redacted crash log) to your browser or chosen app. Nothing is ever sent automatically or silently.

## Sensitive permissions explained
- **Display over other apps (`SYSTEM_ALERT_WINDOW`):** Shows the in-game side bar, mistouch lock, mini stats pill, Mika bubble/3D overlay, and the optional visual screen filter/dimmer tint overlay (a purely visual non-touchable color tint that never reads or captures screen content).
- **Usage access (`PACKAGE_USAGE_STATS`):** Reads 30-day foreground play time and detects when an added game opens (for auto-open side bar).
- **Do Not Disturb (`ACCESS_NOTIFICATION_POLICY`):** Temporarily silences notifications during gameplay; restores previous DND state when the game closes.
- **Modify system settings (`WRITE_SETTINGS`):** Controls brightness slider, brightness lock, and Power saving brightness cap.
- **Call screening role (Android 10+):** Silences unknown incoming SIM calls without rejecting them.
- **Phone (`READ_PHONE_STATE`, `ANSWER_PHONE_CALLS`):** Powers the optional "Call uthaun?" prompt with manual Accept / Reject / Ignore buttons (never auto-answers or auto-rejects).
- **Contacts (`READ_CONTACTS`, optional):** Distinguishes saved contacts from unknown callers for Call Silencer.
- **Microphone (`RECORD_AUDIO`):** Used only while you tap/hold push-to-talk for Mika voice commands.
- **Screen capture (`MediaProjection`):** Requested **per session only** when you explicitly start Screenshot, Screen Recording, or the optional on-device Screen Watcher (ML Kit OCR). Frames stay on-device unless you explicitly send an AI request.
- **Notifications (`POST_NOTIFICATIONS`, Android 13+):** Displays foreground service status, timers, and heat/RAM warnings.
- **Legacy storage (`WRITE_EXTERNAL_STORAGE` / `READ_EXTERNAL_STORAGE`, Android 8–9 only):** Required on Android 8/9 (`maxSdkVersion="28"`) to save and browse screenshots/recordings.

## Data deletion
Uninstall the app or clear its storage in Android Settings to permanently delete all locally stored preferences, logs, memory, and encrypted keys. Saved photos/videos can be deleted from your Gallery app or inside **My Moments**.
