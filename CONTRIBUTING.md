# Contributing to Mika Game Space

Thank you for helping make **Mika Game Space** better! This project is free and open source under the [MIT License](LICENSE), and contributions from Android developers, UI designers, translators, and real-device testers are all welcome.

## Core Principles (Please Keep These)

Every pull request must follow these project rules:

1. **Honesty over hype:** Never fake FPS counters, CPU/GPU boost claims, touch-driver changes, or unverified test results. If a hardware value is unavailable on a device, display `--` or hide it cleanly.
2. **Fair play & safety:** Do **not** add enemy detection, aim assist, auto-tap/macros, crosshairs, off-screen autoplay, or game file/memory tampering.
3. **Privacy-first:** No ads, no analytics, no silent telemetry, no `QUERY_ALL_PACKAGES`, and no background uploads. User-supplied AI/TTS keys must stay encrypted in Android Keystore (`MikaKeystore`) and never be passed into WebView JavaScript.
4. **Broad Android compatibility:** Keep `minSdk = 26` (Android 8.0+) working with graceful fallbacks instead of crashes or hardcoded single-device values.
5. **No secrets or unlicensed assets:** Never commit keystores, passwords, API keys, personal data, or 3D models without verified redistribution rights (see [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)).

## Quick Setup & Build

### Prerequisites
- **JDK 17**
- **Android SDK** (`compileSdk = 34`, Build-Tools `34.0.0+`)
- **Gradle 8.x** (no wrapper jar is bundled; install Gradle 8.8+ locally or open in Android Studio)

### Fork, Clone & Run Checks
```bash
git clone https://github.com/<your-username>/mika-game-space.git
cd mika-game-space
gradle --no-daemon testDebugUnitTest lintDebug assembleDebug
```

All unit tests (`app/src/test/java/com/mika/gamespace/`) should pass and Android Lint should report **0 errors**.

> **Tip:** Debug builds run without any keystore. To test a signed release build locally, supply your own keystore via `MIKA_KEYSTORE_PATH` / `MIKA_STORE_PASSWORD` / `MIKA_KEY_ALIAS` / `MIKA_KEY_PASSWORD` or an untracked `keystore.properties` (see [README.md](README.md)).

## Pull Request Workflow

1. Check [Issues](https://github.com/kesarwaniharshit67-dot/mika-game-space/issues) or [Discussions](https://github.com/kesarwaniharshit67-dot/mika-game-space/discussions) before starting a large feature.
2. Create a focused branch (`feat/short-name`, `fix/short-name`, or `docs/short-name`).
3. Keep changes minimal, readable, and aligned with `kotlin.code.style=official`.
4. Add or update JUnit tests under `app/src/test/` for new logic or bug fixes.
5. Clearly state in your PR what you **actually tested** (device model, Android version, OEM ROM) vs. what was only build-VM/unit-tested.
6. Read [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) for a quick map of packages and brain/overlay wiring.

## Helpful Ways to Contribute

- **Real-device testing reports:** Android 8–17 compatibility, color/cutout layout, Restricted Settings steps, 90/120/144 Hz behavior, and 30-min thermal/RAM logs across OEM ROMs.
- **Translations & UI copy:** Hinglish, English, and Hindi strings in `data/AppLanguage.kt`.
- **New themes & polish:** Palettes in `ui/theme/MikaTheme.kt` and Liquid Glass components in `ui/theme/LiquidGlass.kt`.
- **Bug fixes & optimizations:** Lower RAM/battery overhead, WebView fallback handling, and accessibility improvements.

By contributing, you agree that your contributions will be licensed under the same [MIT License](LICENSE).
