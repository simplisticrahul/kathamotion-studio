# KathaMotion Native — 100% Pure Kotlin + Jetpack Compose Android App

A **zero-WebView**, 100% native Android implementation of **KathaMotion Studio** (`com.kathamotion.studio.nativeapp`, `v3.5.0-native`, `versionCode 15`, Android 7.0–15+, `minSdk 24`, `targetSdk 35`).

## Architecture
| Module | Responsibility |
|---|---|
| `theme/Theme.kt` | Exact KathaMotion dark palette (`#090c12`, `#111622`, `#171f30`, `#f59e0b`, `#38bdf8`) |
| `data/ProjectEngine.kt` | `demo_project.json`, `prompts.json`, `libraries.json`, `studio_animations.json` (112 studio + 72 prebuilt + 22 poses = 206 animations), JSON Auto-Fixer, Scoped Merge, Reference Validator, Script → Shots, Undo/Redo, SRT exporter, Projects Library, Vault, and 5-slot manual Restore Checkpoints |
| `render/StudioRenderer.kt` / `CharacterRenderer.kt` / `CharacterLimbs.kt` | Native Android `Canvas`/`Paint` 2D engine with SVG paths, BG bitmap cache, 15 camera shots, **camera-transformed walk arrow & inverse hit-testing**, 4-view explicit arm solvers, **full Face Editor styles** (7 eyes, 7 noses, 6 ears, 6 brows, 5 lips, 8 face shapes, 7 face marks, `ear_size` morph), onion-skin ghost, smart alignment guides, `9:16` safe-zone overlay, hidden-actor skip, FX, dust puffs & karaoke subtitles |
| `render/CreatureRenderer.kt` | **4-View Creature Engine** (`front`, `three_quarter`, `side`, `back`) with `CreatureCatalog` (**29 non-human species**: 12 mammals, 5 birds + cobra/snake, 6 horror/myth, 5 sci-fi/fantasy), species-specific gaits (`walk`, `run`, `fly`, `hop`, `slither`, `sit`, `sleep`, `attack`, `happy`, `angry`, `fear`, `idle`), TTS lip-sync jaws/beaks/tongues/fire-breath, traits, custom color swatches & dynamic ground shadows |
| `audio/NativeAudioSynth.kt` / `OfflineAudioMixer.kt` | Native `AudioTrack` PCM synth, multi-engine `TextToSpeech` with voice search/favorites/pitch/rate & live lip-sync, mic capture, MP3/WAV voiceover, and offline AAC-LC audio mixer |
| `export/NativeVideoExporter.kt` | Deterministic frame-by-frame **`MediaCodec` H.264 + AAC-LC `MediaMuxer` MP4 encoder** with burn-in subtitles, `Shorts 9:16` preset, `FileProvider` sharing, Storyboard PNG & `.SRT` |
| `ui/StudioScreen.kt` | Adaptive Compose UI with `Saved` auto-save dot, `🔍` Quick Search, draggable `S/M/L` split divider, floating actor quick bar, camera-aware drag/tap gestures, transport (`-1f`/`+1f`/`Loop`/`Onion`/`Safe`/`Tracks`/`-0.5s`/`+0.5s`), inline `CAP` editor, `+ Cont` shot button, and expandable Multi-Track Timeline Drawer |
| `ui/InspectorTabs.kt` | `LocalSliderUndo` drag batching, Scene continuity (`Light→All`, `Cam Feel→All`, `Match Prev`), **`Non-Human Characters (29 Species)`** 1-tap spawner & **`Creature Editor`** card (live turnaround, species switcher, trait, size, swatches, action pills), **dedicated Face Editor card** for humans, Rig lock/hide toggles, Audio, AI/JSON, and Export tabs |
| `ui/AnimationTab.kt` | Dedicated `Anim` tab with `★` Favorites & Recent strip, Copy/Paste/Reverse queue, Saved Combos, step loop (`↻`), and haptic `⋮⋮` drag reordering |
| `ui/Modals.kt` | Projects & 5-Slot Checkpoints, Unified Vault, Storyboard Grid, Script → Shots, Cast Turnaround Sheet, Master Prompt Builder, Controls Help & **`QuickSearchModal` command palette** (incl. `"SPECIES"` instant spawn for all 29 creatures) |

## Current Status
- **100% Native & Zero WebView** — side-by-side install with `com.kathamotion.studio` (`releases/KathaMotion-Studio-v1.0.0.apk`).
- **Verification note:** Verified with `gradle assembleDebug`, `apksigner`, `aapt2`, SHA-256, 0-WebView checks, and headless-Chrome visual previews (not run on a physical Android device or emulator).

## Build Locally
```bash
cd android-native
gradle assembleDebug
```
Output APK: `app/build/outputs/apk/debug/app-debug.apk`.
