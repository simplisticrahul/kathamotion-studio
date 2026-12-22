# KathaMotion Native — 100% Pure Kotlin + Jetpack Compose Android App

A **zero-WebView**, 100% native Android implementation of **KathaMotion Studio** (`com.kathamotion.studio.nativeapp`, `v2.0.0-native`, Android 7.0–15+, `minSdk 24`, `targetSdk 35`).

## Architecture (5,133 lines of Pure Kotlin)
| Module | Responsibility |
|---|---|
| `theme/Theme.kt` | Exact KathaMotion dark palette (`#090c12`, `#111622`, `#171f30`, `#f59e0b`, `#38bdf8`) |
| `data/ProjectEngine.kt` | Exact `demo_project.json`, `prompts.json`, `libraries.json` (44 SFX, 25 BGM, 16 Ambience, 18 Expressions, 22 Poses, 6 Weather, 7 Cinema Looks, 6 Voices), JSON Auto-Fixer, Scoped Merge (`Master`/`Scene`/`Rig`/`Audio`/`Shots`), `+ Merge`, Reference Validator, Script → Shots generator, Undo/Redo, SRT exporter, and file-backed Projects Library & Vault (no 5 MB limit) |
| `render/StudioRenderer.kt` | Native Android `Canvas`/`Paint` 2D engine with SVG `path` parser (`M/L/H/V/Q/C/Z`), all 12 primitives, static BG bitmap caching, 15 camera shot types, zoom curves, `cam_feel`, parallax, Dutch tilt, articulated rigs (`front`/`three_quarter`/`side`/`back`, morphs, custom hair/backHair/face/outfit/attachments, blinking, lip-sync, acting `beats[]`, rim light), world extras, grades, practical/light events, FX, story inserts, bubbles, comic SFX, title cards, karaoke subtitles, safe guides, gizmos & cast turnaround sheet |
| `audio/NativeAudioSynth.kt` | Native `AudioTrack` PCM synthesizer (7 BGM instruments + tabla/soft_pulse/heartbeat percussion, filtered-noise ambience, multi-layer SFX), 4-channel mixer + live VU meter, auto-duck, Android `TextToSpeech`, `MediaRecorder` per-shot mic capture & MP3/WAV voiceover player |
| `export/NativeVideoExporter.kt` | Deterministic frame-by-frame **`MediaCodec` H.264 + `MediaMuxer` MP4 encoder** (zero dropped frames, saves to `Downloads/KathaMotion/`), Storyboard PNG contact sheet & `.SRT` exporter |
| `ui/StudioScreen.kt` | Adaptive landscape/portrait Compose UI matching the web studio: Topbar (Simple/Pro pill), Stage Toolbar + Floating Actor Quick Bar, draggable Canvas, Transport bar, 5-tab Inspector, Bottom Shot Timeline with real thumbnails & top Toast pill |
| `ui/InspectorTabs.kt` | Full Scene, Rig (with Pro joint sliders & `beats[]`), Audio (libraries + mixer + mic + TTS), AI/JSON (6-step wizard + scope chips + Auto-Fix), and Export (native MP4) tabs |
| `ui/Modals.kt` | Projects Library, Unified Vault, Visual Storyboard Grid, Script → Shots, Cast Turnaround Sheet, Master Prompt Builder & Controls Help |

## Current Parity Notes (Transparent Status)
- **Complete & Native:** Full UI shell, Simple/Pro mode, all 5 tabs, 7 modals, all 144 extracted library presets, full JSON brain (Auto-Fix, Scoped Merge, `+ Merge`, Validator), Undo/Redo, SVG-path custom character & scene rendering, camera/FX/subtitles, PCM audio synth, mic/TTS/voiceover, and hardware `MediaCodec` H.264 MP4 export.
- **Audio muxing & long-tail presets:** Video export encodes crisp H.264 video frames directly (AAC audio muxing into the MP4 container and porting every one of the 46 hardcoded legacy outfit / 37 hairstyle drawings beyond custom SVG shapes are queued for the next phase). The WebView wrapper APK (`releases/KathaMotion-Studio-v1.0.0.apk`) remains available alongside this native app (`com.kathamotion.studio`) so both install side-by-side!

## Build Locally
```bash
cd android-native
gradle assembleDebug
```
Output APK: `app/build/outputs/apk/debug/app-debug.apk`.
