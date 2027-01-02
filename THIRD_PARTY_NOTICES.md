# Third-Party Notices & Asset Licenses

Mika Game Space's own source code is licensed under the [MIT License](LICENSE). Third-party libraries, SDKs, and 3D assets retain their respective licenses listed below.

## Software Libraries

| Component | Version / Source | License | Notes |
| --- | --- | --- | --- |
| AndroidX Core KTX, Lifecycle, Activity Compose | `1.13.1` / `2.8.6` / `1.9.2` | Apache License 2.0 | Google / Android Open Source Project |
| AndroidX WebKit | `1.12.1` | Apache License 2.0 | Google / Android Open Source Project |
| Jetpack Compose BOM (`ui`, `foundation`, `animation`, `material3`, `material-icons-extended`) | `2024.09.00` | Apache License 2.0 | Google / Android Open Source Project |
| Kotlinx Coroutines Android | `1.8.1` | Apache License 2.0 | JetBrains s.r.o. |
| Google ML Kit Text Recognition (Latin & Devanagari) | `16.0.1` | [ML Kit Terms of Service](https://developers.google.com/ml-kit/terms) | Proprietary binary SDK downloaded from Google Maven at build time (not vendored in repo) |
| Three.js (`three.module.js`, `GLTFLoader.js`, `BufferGeometryUtils.js`) | Vendored under `app/src/main/assets/mika/lib/three/` | **MIT License** | © 2010–2023 Three.js authors. Full text: `app/src/main/assets/mika/lib/three/LICENSE` |
| `@pixiv/three-vrm` (`three-vrm.module.js`) | Vendored under `app/src/main/assets/mika/lib/` | **MIT License** | © 2019–2024 pixiv Inc. Full text: `app/src/main/assets/mika/lib/three-vrm.LICENSE` |
| JUnit 4 (test dependency) | `4.13.2` | Eclipse Public License 1.0 | Test-only dependency |

## Bundled Fonts

| File | Font Family & Author | License | Notes |
| --- | --- | --- | --- |
| `app/src/main/res/font/orbitron_var.ttf` | **Orbitron** — © 2018 The Orbitron Project Authors (Matt McInerney, [theleagueof/orbitron](https://github.com/theleagueof/orbitron)) | **SIL Open Font License 1.1** ([OFL](http://scripts.sil.org/OFL)) | Embedded license metadata verified in TTF `name` table; Reserved Font Name: `"Orbitron"` |
| `app/src/main/res/font/oxanium_var.ttf` | **Oxanium** — © 2019 The Oxanium Project Authors (Severin Meyer, [sevmeyer/oxanium](https://github.com/sevmeyer/oxanium)) | **SIL Open Font License 1.1** ([OFL](http://scripts.sil.org/OFL)) | Embedded license metadata verified in TTF `name` table |

## 3D Models (`.glb` / VRM)

| File | Embedded Model Title | Author / Source | License | Status in Public Repo |
| --- | --- | --- | --- | --- |
| `app/src/main/assets/mika/model.glb` | `VRM1_Constraint_Twist_Sample` (`v1.0.1`) | © 2022 pixiv Inc. | **VRM Public License 1.0** (`https://vrm.dev/licenses/1.0/`) — redistribution & modification allowed, commercial allowed, credit unnecessary, antisocial/hate usage disallowed | **Included** (verified in-file VRM 1.0 metadata) |
| `app/src/main/assets/mika/whitedress.glb` | `HairSample_Female` | pixiv Inc. (VRoid Studio beta sample) | **CC0 1.0** ([VRoid official CC0 FAQ](https://vroid.pixiv.help/hc/en-us/articles/4402614652569-Do-VRoid-Studio-s-sample-models-come-with-conditions-of-use)) | **Included** (note: embedded VRM 0.x `author` field is blank; origin confirmed via pixiv FAQ) |
| `princess.glb` | `Victoria Rubin` (`β Ver AvatarSample_4`) | pixiv Inc. (VRoid Studio beta sample) | Originally released as CC0 on pixiv's beta help page (`360014900233`); renamed to `AvatarSample_G` in v0.14.0 and removed from the main FAQ list | **Excluded from public repo** (conservative precaution due to delisted FAQ status & blank embedded author metadata; users can supply their own `.glb`/VRM files) |
| `gothic.glb` | `Darkness Shibu` (`β Ver AvatarSample_1` Darkness version) | pixiv Inc. (VRoid Studio beta sample) | Originally released as CC0 on pixiv's beta help page (`360012381793`); renamed to `AvatarSample_D` in v0.14.0 and removed from the main FAQ list | **Excluded from public repo** (same conservative precaution) |

## Mika Companion Web Pack Files

The following files under `app/src/main/assets/mika/` originated from the project owner's Mika companion starter pack and do **not** carry embedded third-party license headers:
- `brain.js`, `fx.js`, `voice.js`, `mika-embed.js`, `index.html`, `example.html`, `config.json`

`mika_3d_overlay.html` and `app/src/main/assets/voice_pack/voice_pack_script.json` were authored for this app. Confirm ownership/redistribution rights for the companion web pack files before publishing publicly.

## Bring Your Own 3D Outfits
If you want extra outfits in a self-built APK, place your own legally licensed `.glb` / VRM files in `app/src/main/assets/mika/` and register them in `config.json`, `mika_3d_overlay.html`, and `MikaOutfit.ALL` (`MikaMemoryStore.kt`).
