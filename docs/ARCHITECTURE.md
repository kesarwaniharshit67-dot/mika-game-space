# Mika Game Space — Architecture Guide

A concise map of `app/src/main/java/com/mika/gamespace/` so contributors can locate features quickly.

## Core Design

- **Tech stack:** Kotlin + Java (legacy/core brain engines), Jetpack Compose (Material 3), Kotlin Coroutines, `minSdk = 26`, `targetSdk = 34`.
- **Single-activity UI:** `MainActivity.kt` locks `sensorLandscape` for the Console X experience and hosts `ui/navigation/AppNavHost.kt`.
- **Overlay lifecycle safety:** `overlay/OverlayLifecycleOwner.kt` supplies `LifecycleOwner`, `SavedStateRegistryOwner`, and `ViewModelStoreOwner` to ComposeViews inside `TYPE_APPLICATION_OVERLAY` windows.
- **Brain hierarchy:** `MikaBrain` coordinates modules (`MikaBrainModules.kt`), `ApexUltron`, `EliteUltron`, and `UltronEngine`. Only `MikaBrain` / `MikaVoiceManager` should decide when Mika speaks — do not call `TextToSpeech` directly from random UI components.

## Package Map

| Package | Responsibility |
| --- | --- |
| `(root)` | `MikaApplication.kt` (startup + local crash handler), `MainActivity.kt`, `CrashActivity.kt` (copyable redacted crash screen) |
| `data/` | `GameSpaceRepository.kt` (settings/library persistence), `Models.kt`, `AppLibraryLoader.kt` (`<queries>` launcher scan, no `QUERY_ALL_PACKAGES`), `GameAutoDetector.kt`, `DeviceCapabilities.kt`, `MikaAutoOptimizer.kt`, `BrandCompatibilityGuide.kt`, `GraphicsGuideCatalog.kt`, `AppLanguage.kt`, `CrashReportStore.kt`, `PermissionHelper.kt`, `UsageStatsHelper.kt`, `GameNotesStore.kt`, `GameTimersManager.kt` |
| `ui/home/` | `ConsoleHomeView.kt` (3D swipe landscape carousel), `HomeScreen.kt` (Classic Landscape Home + Last Match badge), `NeonGlassCubesArt.kt`, `LaunchPulseOverlay.kt` |
| `ui/theme/` | `MikaTheme.kt` (8 live `ThemePalette` themes + `Orbitron`/`Oxanium` typography), `LiquidGlass.kt` (ambient mesh, specular glass cards), `Motion.kt` |
| `ui/performance/` | `PerformanceScreen.kt` + 5 tabs: `PerformanceTab.kt`, `DisplayTab.kt`, `ControlsTab.kt`, `NetworkTab.kt`, `FocusTab.kt` |
| `ui/sidebar/` | In-game `MIKA BOOST` overlay UI (`SidebarRail.kt`, `SidebarPerformanceTab.kt`, `SidebarToolsTab.kt`, `SidebarMeTab.kt`, `SidebarPreviewOverlay.kt`) |
| `ui/mika/` | `MikaScreen.kt` — 3D Studio WebView (`assets/mika/mika_3d_overlay.html`), voice/provider settings, outfits, memory, and command help |
| `ui/setup/` | `SetupScreen.kt` — first-launch permission walkthrough with skip & brand-specific Restricted Settings guidance |
| `ui/components/` | Modal sheets & dialogs (`GraphicsGuideSheet.kt`, `SessionLogsSheet.kt`, `MyMomentsSheet.kt`, `TimersSheet.kt`, `GameNotesSheet.kt`, `FeedbackSheet.kt`, `AppPickerSheets.kt`, `EsportsChecklistDialog.kt`) |
| `overlay/` | `SidebarOverlayService.kt` (foreground overlay service), `ScreenFilterOverlay.kt` (visual tint + 0–40% dimmer), `MistouchLockOverlay.kt`, `MiniStatsPillOverlay.kt`, `OverlayLifecycleOwner.kt` |
| `ultron/` | `MikaBrain.java`, `ApexUltron.java`, `EliteUltron.java`, `UltronEngine.java`, `UltronOrchestrator.kt`, `DeviceSensorBridge.kt`, `MikaRuntime.kt`, `MikaBrainModules.kt`, `FloatingMikaController.kt`, `MikaVoiceManager.kt`, `MikaCloudVoiceProvider.kt`, `MikaNetGuardService.kt`, `MikaScreenWatcher.kt`, `MlKitBilingualOcrEngine.kt`, `PostMatchReportCard.kt` |
| `mika/` | `MikaCommandRegistry.kt` / `MikaCommandRouter.kt` (unified voice/text command list), `MikaAiClient.kt`, `MikaKeystore.kt` (AES-256-GCM Keystore), `MikaMemoryStore.kt`, `MikaVoiceEngine.kt`, `MikaSpeechHelper.kt`, `MikaListenActivity.kt`, `MikaBubbleOverlay.kt`, `MikaFloating3dOverlay.kt`, `MikaCommentaryController.kt`, `MikaSessionTracker.kt` |
| `profile/` | `ProfileStateManager.kt` (saves/restores previous DND/brightness/screen-on state even after crash/reboot), `SystemControlHelper.kt`, `CleanupHelper.kt` |
| `focus/` | `MikaCallScreeningService.kt` (silences unknown callers without rejecting), `MikaCallPromptOverlay.kt` (`Accept / Reject / Ignore` prompt) |
| `capture/` | `ScreenCaptureActivity.kt` & `ScreenCaptureService.kt` (per-session `MediaProjection` for screenshots, video-only recording & optional OCR) |
| `guard/` & `stats/` | `StabilityGuard.kt`, `SessionLogStore.kt`, `DeviceStatsMonitor.kt` |
| `receiver/` | `BootReceiver.kt` (restores prior settings after reboot) |

## Assets & Tests

- `app/src/main/assets/mika/` — `mika_3d_overlay.html` (Three.js + `@pixiv/three-vrm`), companion scripts, `config.json`, and verified-license `.glb` models (`model.glb`, `whitedress.glb`).
- `app/src/main/res/font/` — `orbitron_var.ttf` and `oxanium_var.ttf` (`SIL OFL 1.1`).
- `app/src/test/java/com/mika/gamespace/` — 7 JUnit 4 suites (28 unit tests): `BrandCompatibilityTest`, `ConsoleModeTest`, `CrashAndLanguageTest`, `DeviceAutoOptimizerTest`, `MikaV35CoreTest`, `Phase4WatcherTest`, `ThemePaletteTest`.

## Building & Extending Safely

- **Adding a voice/text command:** register it once in `MikaCommandRegistry.kt` and handle it inside `MikaCommandRouter.kt` / `SidebarOverlayService.kt` so voice, text, and AI all execute the exact same action.
- **Adding a 3D outfit (local self-build only):** place a licensed `.glb` under `app/src/main/assets/mika/` and register it in `config.json`, `mika_3d_overlay.html` (`DEFAULT_OUTFITS`), and `MikaOutfit.ALL` (`MikaMemoryStore.kt`).
- **Adding a theme:** define its `ThemePalette` in `ui/theme/MikaTheme.kt` — UI screens consume `LocalThemePalette` automatically.
