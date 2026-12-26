# KathaMotion Native — 100% Pure Kotlin + Jetpack Compose Android App

A **zero-WebView**, 100% native Android implementation of **KathaMotion Studio** (`com.kathamotion.studio.nativeapp`, `v4.0.0-native`, `versionCode 16`, Android 7.0–15+, `minSdk 24`, `targetSdk 35`).

## Architecture
| Module | Responsibility |
|---|---|
| `theme/Theme.kt` | Exact KathaMotion dark palette (`#090c12`, `#111622`, `#171f30`, `#f59e0b`, `#38bdf8`) |
| `data/ProjectEngine.kt` | `demo_project.json`, `prompts.json`, `libraries.json`, `studio_animations.json` (206 animations), JSON Auto-Fixer, Scoped Merge, Reference Validator, Script → Shots, Undo/Redo, SRT, Vault & 5-slot Checkpoints |
| `data/ProjectBundleIO.kt` | Portable **`.kmproj` ZIP backup/restore** (with Zip-Slip guard) + pure-Kotlin **Animated GIF89a LZW encoder** |
| `render/AnimationEnhancers.kt` | Cubic Bezier speed curve solver, `On 2s`/`On 3s` stepped cadence, Quadratic Bezier motion paths, **analytical 2-bone IK solver**, volume-preserving **squash & stretch**, secondary lag & **8-viseme phoneme lip-sync** |
| `render/PropsAndFxRenderer.kt` | **24 vector props** (`behind`/`mid`/`front` Z-buckets), custom gallery sticker image props, dynamic hand attachments & **Grease-Pencil FX strokes** (`brush`/`smear`/`spark`/`arrow`) |
| `render/StudioRenderer.kt` / `CharacterRenderer.kt` / `CharacterLimbs.kt` | Native Android `Canvas` 2D engine with **real previous-frame cross-shot transitions**, close-up rack-focus bokeh, curved Bezier walk arrow + `ARC` handle, **Pose Mode IK joint pins**, 4-view explicit arm solvers, full Face Editor, onion-skin, smart guides & `9:16` safe zones |
| `render/CreatureRenderer.kt` | **4-View Creature Engine** with **29 non-human species** (30 total w/ `human`), gaits, viseme lip-sync jaws/beaks/fire-breath & squash/stretch |
| `audio/NativeAudioSynth.kt` / `OfflineAudioMixer.kt` / `VoiceEffectsProcessor.kt` | PCM synth, multi-engine TTS w/ lip-sync, **PCM Voice FX DSP** (`robot`/`ghost`/`demon`/`deity`/`chipmunk`), **WAV/MP3/M4A waveform peak extractor**, & offline AAC-LC mixer |
| `export/NativeVideoExporter.kt` | **`MediaCodec` H.264 + AAC-LC MP4** (full or **single-shot**), **Green Screen `#00B140`**, **Animated GIF89a**, **PNG Sequence ZIP**, Storyboard PNG & `.SRT` |
| `ui/StudioScreen.kt` / `ProAnimationPanels.kt` | Adaptive Compose UI w/ `Pose` IK bar, `FX Draw` toolbar, `Proxy` preview, **Graph Curve Editor**, **24-Prop Library**, **Waveform & Draggable Beat Dope Sheet**, pair interactions, mount links & Quick Search |
| `ui/InspectorTabs.kt` / `AnimationTab.kt` / `Modals.kt` | `LocalSliderUndo`, Scene continuity, Auto-Speaker Cuts, Creature Editor, Face Editor, Anim Favorites/Combos, Voice FX dropdown, Pro Export tab & `QuickSearchModal` |

## Current Status
- **100% Native & Zero WebView** — side-by-side install with `com.kathamotion.studio` (`releases/KathaMotion-Studio-v1.0.0.apk`).
- **Verification note:** Verified with `gradle assembleDebug`, `apksigner`, `aapt2`, SHA-256, 0-WebView checks, and headless-Chrome visual previews (not run on a physical Android device or emulator).

## Build Locally
```bash
cd android-native
gradle assembleDebug
```
Output APK: `app/build/outputs/apk/debug/app-debug.apk`.
