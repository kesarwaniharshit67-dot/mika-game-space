<p align="center">
  <img src="docs/media/hero-banner.png" alt="Mika Game Space v3.7.5 — Privacy-first Android Gaming Hub" width="100%" />
</p>

# Mika Game Space

[![License: MIT](https://img.shields.io/badge/License-MIT-34ebd8.svg)](LICENSE)
[![Release](https://img.shields.io/github/v/release/kesarwaniharshit67-dot/mika-game-space?color=4cbeff)](https://github.com/kesarwaniharshit67-dot/mika-game-space/releases/latest)
[![Android](https://img.shields.io/badge/Android-8.0%2B%20(API%2026%2B)-3ddc84.svg)](https://github.com/kesarwaniharshit67-dot/mika-game-space/releases/latest)
[![CI](https://github.com/kesarwaniharshit67-dot/mika-game-space/actions/workflows/ci.yml/badge.svg)](https://github.com/kesarwaniharshit67-dot/mika-game-space/actions/workflows/ci.yml)
[![PRs Welcome](https://img.shields.io/badge/PRs-welcome-34ebd8.svg)](CONTRIBUTING.md)

A lightweight, privacy-first **Android 8.0+ (API 26+)** gaming hub, floating in-game side bar, thermal/RAM stability guard, and optional **Mika AI** companion — built with Kotlin, Jetpack Compose, and Coroutines.

- **No root, no Shizuku, no proprietary vendor APIs**
- **No ads, no analytics, no fake FPS numbers, no enemy detection, no aim assist, no auto-tap**
- **Works offline without an API key or Mika AI**
- **Adaptive across devices:** runtime hardware/RAM detection (`Build.MODEL`, total RAM, `isLowRamDevice`), Android 8.0+ compatibility guards, and low-RAM mode (3D Mika defaults OFF on ≤4 GB / low-RAM devices)

## Promo Trailer & Showcase

<p align="center">
  <a href="docs/media/mika-gamespace-v3.7.5-promo.mp4">
    <img src="docs/media/promo-preview.gif" alt="Mika Game Space v3.7.5 Promo Preview — Click for 1080p MP4 with audio" width="78%" />
  </a>
  <br />
  <sub><em>Click preview above for the full <strong>33s 1080p MP4 trailer with audio</strong> (4.7 MB): <a href="docs/media/mika-gamespace-v3.7.5-promo.mp4">mika-gamespace-v3.7.5-promo.mp4</a></em></sub>
</p>

| Real App Screenshots | What's New (`v3.7.5`) | Optional Mika AI Companion |
| :---: | :---: | :---: |
| <img src="docs/media/showcase-console.png" alt="Console X & Honest Performance screenshots" width="100%" /> | <img src="docs/media/showcase-features.png" alt="v3.7.5 Liquid Glass Feature Grid" width="100%" /> | <img src="docs/media/showcase-mika.png" alt="Optional Mika AI Companion" width="100%" /> |

## Download (Direct from GitHub Releases)

- **Direct APK (`v3.7.5`, Android 8.0+, 42.8 MB):** [Download MikaGameSpace-v3.7.5-public.apk](https://github.com/kesarwaniharshit67-dot/mika-game-space/releases/download/v3.7.5/MikaGameSpace-v3.7.5-public.apk)
- **Releases page:** [GitHub Releases (Latest)](https://github.com/kesarwaniharshit67-dot/mika-game-space/releases/latest)
- **APK SHA-256:** `8ab10bd4487aae19d7311b4577f778a67fd8ae628c7541de4a59485805eb4e73`
- **Signing Cert SHA-256:** `e4b79b6a52830bdfe4aa3f9eff43a6d009efdaf68293d75414d3559542bb10ae`

*(Same persistent signing key — installs directly over `v3.1.0–v3.6.0`. Public APK bundles only the 2 verified-license 3D outfits: `model.glb` and `whitedress.glb`; see [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).)*

---

## Features

- **Landscape Console X, Liquid Glass UI, Per-Game Filters & Battery Drain Fix (`v3.7.0 → v3.7.5`):**
  - **Full landscape experience (`sensorLandscape`):** Console X 3D swipe game carousel (`ConsoleHomeView`), automatic game detection (`GameAutoDetector`), **Orbitron** + **Oxanium** variable fonts (`SIL OFL 1.1`), Classic Landscape Home redesign with a **Last Match Quick Badge**, and 2-column responsive tabs/sheets (`sheetMaxWidth = 860.dp`).
  - **Liquid Glass UI (`LiquidGlass.kt`):** ambient mesh backdrop, specular hairline glass cards, frosted overlays, and refined spacing across Home, Setup, Performance tabs, Sidebar tabs, and sheets — automatically staying lightweight on low-end / hot / Power Saving devices.
  - **Per-game visual screen filter & dimmer (`ScreenFilterOverlay`):** pure local non-touchable tint presets (`Off`, `Warm`, `Crisp`, `Vivid`, `Night`) saved per game, auto-applied on launch/exit, **`SCREEN_FILTER` Sidebar tile**, **`0–40%` Screen Dimmer slider**, and **8 filter voice commands**. Never reads or modifies game files or captures screen data.
  - **Safe Graphics & Sensitivity Guide (`GraphicsGuideCatalog` / `GraphicsGuideSheet`):** per-game visual recommendations + capped sliders for touch/swipe guidance (no box typing, no fake FPS/sensitivity hacks or system touch-driver changes) plus auto-apply badge and Reset.
  - **Background battery drain fix (`v3.7.2`):** event-driven polling replacing redundant background loops and zero silent tracking/telemetry anywhere in the app.
  - **Floating 3D Mika flicker fix (`v3.7.1`):** `preserveDrawingBuffer: true`, immediate first posed frame, `setTimeout -> rAF` pacing for low-FPS overlays (`≤20 FPS` in-game), `webglcontextlost` recovery, `onModelReady` sync, and stopped the `EliteUltron` PSS kill loop.
  - Verified with `ConsoleModeTest` & `MikaV35CoreTest` (**28/28 unit tests**, **0 lint errors**).
- **Multi-Brand Android 13–17 Restricted Settings Guide, Real 120/144 Hz & Studio FPS Clarity (`v3.6.0`):**
  - **Android 13–17 Restricted Settings unlock UI (`BrandCompatibilityGuide`):** when **Display over other apps**, **Usage access**, or **DND access** is greyed out on sideloaded APKs (`"App was denied access"`), Setup, Controls, and Focus tabs now show brand-specific steps (OPPO/ColorOS, OnePlus/OxygenOS, Realme UI, Xiaomi/HyperOS, Samsung/One UI, vivo/Funtouch/OriginOS, Infinix/Tecno/itel, Huawei/Honor, Pixel/Moto/Lava/Stock) plus a direct **`Open App Info (⋮ → Allow restricted settings)`** button. Never claims to bypass Android security checks programmatically.
  - **Removed hardcoded `90 Hz` ceiling:** `DeviceCapabilities` now reads real `supportedRefreshRates`, `MikaAutoOptimizer` preserves `120 Hz`/`144 Hz`, `UltronEngine.targetFps()`, `MikaMemoryStore`, `mika_3d_overlay.html`, and `MikaScreen` expose real display-supported FPS chips (`30 | 60 | 90 | 120 | 144`) in Studio while keeping in-game floating 3D strictly capped `≤20 FPS`.
  - **Entry-GPU tuning even on 8 GB RAM variants:** `DeviceCapabilities.isEntryGpuSoc()` detects entry GPUs (e.g., Dimensity 6300 / `MT6835` Mali-G57 MC2, Dimensity 700 / `MT6833`, Helio G-series, Snapdragon 4 Gen / 680 / 695, Unisoc) so auto-optimizer tunes default Studio target to **60 FPS** and **1.75× max DPR** instead of targeting 90 FPS at 2.5× DPR.
  - **Clear `Target` vs `Live` FPS pill + info dialog:** explains OS WebView 60 Hz caps (ColorOS 17, HyperOS, etc.) and GPU limits honestly, with quick `"Use 60 FPS"` and `"Display Settings"` buttons.
  - **Studio window Hz sync + Android 15–17 FGS hardening:** `MikaScreen` applies selected Studio Hz to the Activity window and restores Display tab choice on exit; `SidebarOverlayService` records an honest runtime fallback if Android 15–17 blocks a background foreground service start.
- **Core Stability, 3D Anti-Flap Fix, Full Voice Control & Creator Fix (`v3.5.0`):**
  - **Fixed 3D Mika ON/OFF blinking bug:** raised `EliteUltron` own-app PSS ceiling (`190 MB` → `310 MB`), synchronized `EliteUltron` RAM guard with `UltronEngine.notifyExternal3dPause()`, added **30s re-enable cooldown + temp/RAM hysteresis**, added transient system-overlay filter + **4s game-exit debounce** in `DeviceSensorBridge`, switched `FloatingMikaController` to `LOAD_DEFAULT` + `onRenderProcessGone` recovery + screen-bounds clamping, and moved `inMikaStudio` gating to `ON_STOP`/`ON_START`.
  - **Fixed developer attribution:** deterministic offline answer in `MikaBrain`, `MikaCommandRegistry`, `brain.js`, `config.json`, and explicit `MikaAiClient` system prompt now always credit **Harshit Kesarwani** (never phone OEM brands).
  - **Full voice & AI control while gaming:** `aiResult.commandId` now executes in both `SidebarOverlayService` and `MikaScreen` (with risky-action confirmation), plus 20+ new commands (call silencer, call prompt, brightness %, brightness lock, 60/90 Hz, inline Wi-Fi/Data/SIM/BT panels, Net Guard, themes, language, Mika size/lock, bubble, sidebar open/close, library game launch, notes/gallery/timers, full status, safe offline math).
  - **Smart Refresh Rate & Network panels (`SystemControlHelper`):** applies preferred refresh rate to Mika's own window immediately, supports optional one-time ADB `WRITE_SECURE_SETTINGS` direct global Hz (no root required, clearly documented in Display tab), and opens Android 10+ inline Quick Panels (`Settings.Panel`) for Wi-Fi / Mobile Internet.
  - Verified with `MikaV35CoreTest` (**18/18 unit tests**, **0 lint errors**).
- **Working 8 Brand Themes (`v3.4.0`):**
  - Replaced hardcoded neon-green chrome with a live animated **`ThemePalette`** (`LocalThemePalette`, 260 ms smooth crossfade) wired across **Home, Setup, Performance tabs, Sidebar, Sheets, Mika Studio, and floating overlays** (bubble, 3D bar, mini stats pill, mistouch unlock pill, call prompt).
  - Every theme (**Dark, OLED, Slate, HyperOS, Motorsport, Mecha Orange, ROG Crimson, Pixel Mono**) transforms primary/secondary accents, background gradients, card/panel/tile surfaces, tinted hairline borders, button `onPrimary` contrast, centerpiece cubes, and corner geometry — with **chamfered cut-corners** on Mecha Orange and ROG Crimson.
  - Gaming mode accents remain distinct (Power Saving = blue, Balanced = teal, Pro Gamer = red), keeping red strictly for Pro Gamer mode and real warnings.
  - Verified with `ThemePaletteTest` (**13/13 unit tests**, **0 lint errors**).
- **Multi-Language System, Transparent Feedback & Stability (`v3.3.0`):**
  - Instant runtime language switcher (**Hinglish / English / हिन्दी**) in Setup, Home Menu, and Sidebar Me tab (zero restart needed).
  - Public **Feedback & Bug Report** sheet (GitHub Issue templates, Share, Copy) with full preview of optional non-personal device info and optional redacted crash log — **never uploaded silently**.
  - Local secret-redacted crash store (`filesDir/crash_reports.json`, max 5) saved synchronously before `CrashActivity` + next-launch **Crash Recovery Dialog**.
  - Stability fixes: removed unsafe `!!` force-unwraps across `MikaAutoOptimizer`, `AppNavHost`, `SessionLogsSheet`, and `ScreenCaptureService`; replaced hardcoded Home version badge with `BuildConfig.VERSION_NAME`.
- **Crisp 3D Mika Graphics Fix (`v3.2.2`):**
  - Enabled MSAA antialiasing and device-tier adaptive DPR (`1.75`–`2.5` capped pixel ratio + `FLAG_HARDWARE_ACCELERATED`) in floating 3D overlay and Studio — eliminates blocky pixelation.
  - Balanced 3-point anime lighting (`HemisphereLight` + warm key + cyan rim light), texture anisotropy/mipmap filtering, cached greyscale texture tinting (`Mika lavender` gradient hair & shaded navy shorts), tighter framing (no clipped shoes), and `VRM 0.x` arm polarity fix.
- **Unified `MikaBrain` Wiring (`v3.2.1`):**
  - `MikaAutoOptimizer` is registered directly as `AutoOptimizerModule` inside `MikaBrain` — handles SoC/device/fallback queries, announces each new runtime fallback once, and records SoC/tier/RAM/fallbacks in `EliteUltron` memory.
  - `EliteUltron.supervise(...)` also runs when the floating side bar is idle (`MikaRuntime.flushPendingIfOrchestratorIdle`).
  - Floating bubble voice/quick prompts fall back silently to `MikaAiClient.ask(...)` off the main thread when `brain.handle()` does not handle a query.
- **Mika AI SoC & Device Auto-Optimizer (`v3.2.0`):**
  - Detects SoC family (Snapdragon, Dimensity, Helio, Exynos, Tensor, Unisoc, Kirin, x86, ARM), CPU cores, ABI, RAM tier (`Ultra-Low` / `Entry` / `Mid-Range` / `High-End`), max display Hz, OpenGL ES, WebView, TTS, SpeechRecognizer, blur, thermal APIs, and call role availability.
  - **Zero features removed:** when a feature is unavailable or fails at runtime (e.g., picky H.264 encoder, OOM/linkage error in OCR, missing WebView/TTS/mic), Mika records the fallback and automatically tunes safe app settings (3D FPS 30/60/90, OCR size/interval, recording res/FPS/bitrate, heat alert defaults, translucent UI fallback).
  - Run anytime via **Performance → Controls → Auto-optimize now** or voice/text command **`"phone optimize karo"` / `"device check"`**.
  - Never claims to overclock/boost CPU/GPU speed.
- **First-Launch Setup Screen:**
  - Requests basic runtime permissions together (Microphone, Phone, and Notifications on Android 13+).
  - Walks through special permissions one step at a time with short Hinglish explanations and live checkmarks (Overlay, Usage Access, DND, Modify System Settings, and optional Call Screening Role on Android 10+).
  - **Skip** any step or the whole setup anytime. VPN consent is requested only when toggling Net Guard ON; Screen Capture is requested per session only.
- **Game Library & Home Screen:**
  - Lists launcher apps via `<queries>` (**no `QUERY_ALL_PACKAGES`**).
  - Lazy background icon loading, 30-day play time (with Usage Access), per-game mode, launch intro pulse, and 8 visual themes.
- **Performance Settings (App Profiles Only — Never Claims CPU/GPU Speed Boost):**
  - Live triangle indicator (Battery, Cooling, Free RAM), thermal/battery arcs, Power Saving / Balanced / Pro Gamer profiles (with previous-setting restore even after crash/restart).
  - Refresh rate readout & system Display Settings shortcut.
  - Controls: mistouch lock, dimmed touch-protection clock, movable mini stats pill, edge handle position/size/opacity, auto-open in games, editable heat alert thresholds.
  - Network: live TCP RTT latency graph (not game-server ping), network type, system Internet/Wi-Fi settings, optional **Net Guard** local VPN firewall (OFF by default — blocks non-game apps on-device; other apps lose internet while ON).
  - Focus: DND toggle, Call Silencer (Android 10+ Call Screening Role; silences unknown callers, never rejects), and optional `"Call uthaun?"` incoming call prompt (Accept / Reject / Ignore — never auto).
- **In-Game Side Bar (`MIKA BOOST`):**
  - Translucent edge-swipe overlay supporting portrait & landscape with display cutout safety.
  - Performance tab, customizable Tools grid (Network, Wi-Fi, System status, honest RAM cleanup, Screenshot, Video-only Screen Recording, Mistouch lock, DND, Championship mode, Stats pill, Timers, Notes & match tally, My Moments gallery, Mika), and Me tab.
- **Stability Guard & Session Logs:**
  - Monitors battery temperature, thermal status (Android 10+), thermal headroom (Android 11+), free RAM, battery %, and charging state.
  - Saves local session graphs and post-match summary (never claims to prevent other apps from crashing).
- **Mika AI Companion (Optional, Bring Your Own Key):**
  - 3D VRM avatar viewer (lightweight WebGL via Three.js + `@pixiv/three-vrm`, capped ≤20 FPS in-game, paused on low-RAM/hot/Power Saving).
  - Offline command brain (Hinglish & English) + optional **BYO API key** for Gemini, OpenAI-compatible, Anthropic, or ElevenLabs TTS — encrypted locally with **Android Keystore (AES-256-GCM)**.
  - Optional on-device bilingual OCR (ML Kit Latin + Devanagari) for game banner events with user-configured banner words.
  - Voice commands run the same real actions as the tiles; risky actions ask for confirmation first.

---

## Permissions & Why Each Is Needed

| Permission | Required? | Purpose |
| --- | --- | --- |
| `SYSTEM_ALERT_WINDOW` | Optional | Floating side bar, mistouch lock, mini stats pill, Mika bubble/3D overlay |
| `PACKAGE_USAGE_STATS` | Optional | 30-day play time & auto-open side bar when an added game launches |
| `ACCESS_NOTIFICATION_POLICY` | Optional | DND toggle during gaming (restores prior DND on exit) |
| `WRITE_SETTINGS` | Optional | Brightness slider, brightness lock & Power saving brightness cap |
| `POST_NOTIFICATIONS` (API 33+) | Optional | Foreground service notification, heat alerts & timers |
| `RECORD_AUDIO` | Optional | Push-to-talk voice commands for Mika |
| `READ_PHONE_STATE` / `ANSWER_PHONE_CALLS` | Optional | `"Call uthaun?"` manual Accept / Reject / Ignore prompt (`endCall` requires Android 9+) |
| `READ_CONTACTS` | Optional | Spare saved contacts from Call Silencer |
| `ROLE_CALL_SCREENING` (API 29+) | Optional | Silence unknown incoming SIM calls without rejecting |
| `VpnService` (`BIND_VPN_SERVICE`) | Optional (Net Guard toggle) | On-device firewall blocking background apps during a match (OFF by default; requested only when enabled) |
| `MediaProjection` | Per session only | Screenshot, Screen Recording, or optional on-device Screen Watcher (consent every session) |
| `WRITE_EXTERNAL_STORAGE` / `READ_EXTERNAL_STORAGE` (API 26–28 only) | Android 8–9 only | Save & browse screenshots/recordings before Scoped Storage |
| `INTERNET` / `ACCESS_NETWORK_STATE` | Standard | Network type readout, optional TCP ping probe, and your own BYO AI/TTS calls |
| `KILL_BACKGROUND_PROCESSES` / `VIBRATE` / `RECEIVE_BOOT_COMPLETED` | Standard | Honest cleanup call, subtle alert haptics, restore settings after reboot |

See [PRIVACY.md](PRIVACY.md) for full details.

---

## Compatibility & Graceful Fallbacks

- **Minimum Android version:** Android 8.0 (`minSdk = 26`), `targetSdk = 34`.
- **Android 8–9 (API 26–28):** Call Screening Role, Thermal Status, and Quick Settings Panels are unavailable — the app uses Settings fallbacks or shows clear messages instead of crashing. Direct call reject (`endCall()`) requires Android 9+. Saving/browsing screenshots uses legacy Storage permission (`maxSdkVersion="28"`).
- **Android 10 (API 29):** Thermal Headroom prediction requires Android 11+ (shows `--`).
- **Android 13–17 (API 33–37) sideloaded APKs:** **Display over other apps**, **Usage access**, and **DND access** may appear greyed out (`"App was denied access"`). Tap the greyed-out toggle once, then open **App Info → top-right ⋮ → Allow restricted settings** and confirm your PIN/fingerprint, then return and enable the toggle.
- **Android 15–17 background & 16 KB page-size status:** the app keeps `targetSdk = 34` for broad compatibility and catches foreground-service start restrictions gracefully. ML Kit `text-recognition:16.0.1` is bundled for on-device OCR; full migration to `targetSdk 35+` / 16 KB native alignment verification has not yet been tested on a 16 KB kernel device.
- **Low-RAM devices (≤4 GB or `isLowRamDevice`):** 3D Mika defaults to paused/OFF to protect game smoothness (manual toggle available).
- **WebView missing/disabled:** Mika shows an honest fallback card; voice & text commands still work.

---

## Build Instructions

### Prerequisites
- JDK 17
- Android SDK (`compileSdk = 34`, Build-Tools 34+)
- Gradle 8.x

### Debug Build
```bash
gradle assembleDebug testDebugUnitTest lintDebug
```

### Signed Release Build (Bring Your Own Keystore)
No keystore or password is stored in this repository. Provide your own via environment variables or an untracked `keystore.properties` at the repo root:

```bash
export MIKA_KEYSTORE_PATH=/path/to/your-release.jks
export MIKA_STORE_PASSWORD=your_store_password
export MIKA_KEY_ALIAS=your_alias
export MIKA_KEY_PASSWORD=your_key_password
gradle assembleRelease
```

Or create `keystore.properties` (gitignored):
```properties
storeFile=/path/to/your-release.jks
storePassword=your_store_password
keyAlias=your_alias
keyPassword=your_key_password
```

### Bring Your Own AI / TTS API Keys
Open **Mika AI** → **Brain / Voice settings** and paste your own API key (Gemini, OpenAI-compatible, Anthropic, or ElevenLabs). Keys are encrypted on-device with **Android Keystore (AES-256-GCM)** and never leave your device except when calling the provider you selected.

---

## Testing Status (Honest)

### Tested (Automated / Build VM)
- Unit tests (`gradle testDebugUnitTest` — **28/28 passing**: `BrandCompatibilityTest`, `ConsoleModeTest`, `CrashAndLanguageTest`, `DeviceAutoOptimizerTest`, `MikaV35CoreTest`, `Phase4WatcherTest` & `ThemePaletteTest`)
- Android Lint (`gradle lintDebug` — **0 errors, 46 warnings**)
- R8 minified release build (`gradle assembleRelease`) with `vcsInfo { include = false }` (no `META-INF/version-control-info.textproto`), verified signature, manifest (`QUERY_ALL_PACKAGES` absent), and 2-GLB asset check (`model.glb`, `whitedress.glb` only)
- JavaScript syntax check (`node --check`) on Mika viewer module script

### Confirmed on Maintainer's Physical Device (`v3.7.5`)
- Background battery drain fix verified resolved and core `v3.7.5` features working on maintainer's test device

### NOT Tested (Needs Broad Physical Device Testing)
- Cold start timing & 90/120 Hz smoothness across other OEMs/ROMs (OPPO/ColorOS, HyperOS, One UI, Funtouch, XOS)
- Formal 30-minute benchmarked gaming session (thermals, RAM, FPS impact) across low-RAM (≤4 GB) phones
- Portrait/landscape overlay & display cutout positioning across different screen ratios and notches
- Android 8 / 9 / 10 / 11 / 12 / 13 / 14 / 15 / 16 / 17 edge cases (Restricted Settings unlock flow, legacy storage, call screening, `endCall()`, MediaProjection landscape capture, 16 KB page-size kernels)
- Live cloud AI / TTS voice round-trip, SpeechRecognizer push-to-talk, and real-match OCR banner detection
- Net Guard VPN on live Wi-Fi / 4G / 5G mobile networks and reboot restoration

Contributions and real-device test reports are welcome!

---

## For Developers & Contributors

This repository is free and open source under the **MIT License** — fork, learn, extend, and build your own APK freely.

- **How to contribute:** [CONTRIBUTING.md](CONTRIBUTING.md)
- **Codebase map & brain/overlay architecture:** [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md)
- **Community Q&A & device reports:** [GitHub Discussions](https://github.com/kesarwaniharshit67-dot/mika-game-space/discussions) · [Issues](https://github.com/kesarwaniharshit67-dot/mika-game-space/issues)
- **Security & vulnerability reports:** [SECURITY.md](SECURITY.md)
- **Code of Conduct:** [CODE_OF_CONDUCT.md](CODE_OF_CONDUCT.md)
- **Privacy guarantees:** [PRIVACY.md](PRIVACY.md)

---

## Licenses

- Code: [MIT License](LICENSE)
- Third-party libraries, fonts & 3D assets: [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)
