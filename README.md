# KathaMotion Studio

A zero-dependency, 100% data-driven JSON 2D motion-comic & animation studio that runs entirely in the browser from a single `index.html` file.

## Features
- **Simple / Pro Modes** — Clean defaults for quick creation, plus full joint morphs, layer stack, acting keyframes (`beats[]`), and live frame-time badge (`#perf-badge`) in Pro mode.
- **Guided 6-Step AI Workflow** — Visual Bible → Script → Rigs → Scenes → Audio → Shots, with scoped JSON editing (`Master`, `Scene`, `Rig`, `Audio`, `Shots`), Auto-Fix, and Merge.
- **2D Camera & Layer Engine** — Camera shot types, parallax, DoF blur, rack focus, split-screen/PiP/comic panel modes, rim lighting, wind, atmosphere FX, and draggable camera/light gizmos.
- **Character Rigs & Expressions** — View-aware articulated rigs (front, 3/4, side profile, back), facial expression sculptor, and cast turnaround sheet.
- **Procedural Audio & Voiceover** — Built-in Web Audio BGM/ambience/SFX synth, 4-channel mixer with VU meter, MP3/WAV waveform scrubbing, and shot/full TTS script panels.
- **Export & Storyboards** — MP4/WebM video export with codec detection, stall watchdog, `.SRT` captions, storyboard contact sheet, and visual storyboard grid.

## Audit & Upgrade Highlights
- **Security & JSON Integrity:** Added HTML escaping (`escHtml`) across dynamic `innerHTML` views, true key-level merging in `applyScopedJson()`, dangling-reference validation (`validateProjectRefs()`), error cursor jumping (`focusJsonError()`), and AI Wizard gating so failed applies don't advance steps.
- **Performance & Resilience:** Added offscreen static background caching (`bgStaticCache`), IndexedDB mirroring (`kmIDB`) with quota warnings and draft recovery, `safeClone()` (`structuredClone` fallback), overlay-free timeline/storyboard thumbnails, and clean SVG placeholders.
- **Accessibility & UX:** Added modal `role="dialog"` / `aria-modal="true"`, global `Escape` close, tab `aria-selected` / `aria-controls`, `:focus-visible` outlines, inline SVG favicon, deduplicated focus actor selects, unclipped camera move button, and repositioned toast notifications.

## LLM Prompt Library (`prompts/`)
Detailed, engine-accurate prompts so **any LLM** (ChatGPT, Claude, Gemini, local models) can generate cinema-paced videos:
- **Start here:** [`prompts/README.md`](prompts/README.md)
- **Fast one-shot video:** [`prompts/00_MASTER_ONE_SHOT_PROMPT.md`](prompts/00_MASTER_ONE_SHOT_PROMPT.md)
- **Best-quality 6-step workflow:**
  1. [`prompts/01_VISUAL_BIBLE_PROMPT.md`](prompts/01_VISUAL_BIBLE_PROMPT.md) — Art direction, characters, sets & IDs
  2. [`prompts/02_SCRIPT_AND_SHOTLIST_PROMPT.md`](prompts/02_SCRIPT_AND_SHOTLIST_PROMPT.md) — Paced shot list & clean TTS script
  3. [`prompts/03_CHARACTER_RIGS_AND_MOTIONS.md`](prompts/03_CHARACTER_RIGS_AND_MOTIONS.md) — Custom vector rigs, expressions & poses (`Rig JSON`)
  4. [`prompts/04_SCENES_AND_PALETTES.md`](prompts/04_SCENES_AND_PALETTES.md) — 24–34 layer perspective rooms (`Scene JSON`)
  5. [`prompts/05_AUDIO_BGM_AMBIENCE_SFX.md`](prompts/05_AUDIO_BGM_AMBIENCE_SFX.md) — Original music, ambience & SFX (`Audio JSON`)
  6. [`prompts/06_SHOTS_TIMELINE_ASSEMBLY.md`](prompts/06_SHOTS_TIMELINE_ASSEMBLY.md) — Camera timeline, acting beats & transitions (`Shots JSON`)
- **Extras:** [`Single Custom Character`](prompts/07_SINGLE_ACTOR_CUSTOM_PROMPT.md) · [`Genre & 9:16 Presets`](prompts/08_GENRE_STYLE_PRESETS.md) · [`Repair & Upgrade Prompts`](prompts/09_REPAIR_AND_UPGRADE_PROMPTS.md) · [`Exact Schema Reference`](prompts/SCHEMA_REFERENCE.md) · [`Verified Example JSON`](prompts/examples/demo_short_verified.json)

## Android Apps (APK)
Both editions install side-by-side on Android 7.0–15+ (`minSdk 24`, `targetSdk 35`):

1. **Pure Native Kotlin + Jetpack Compose (`com.kathamotion.studio.nativeapp` — ZERO WebView)** — [`android-native/`](android-native/README.md)
   - **Direct APK Download:** [KathaMotion-Native-v3.5.0.apk](https://github.com/simplisticrahul/kathamotion-studio/raw/main/releases/KathaMotion-Native-v3.5.0.apk)
   - Pure native Compose UI with **v3.5.0 4-View Creature Engine & 29 Non-Human Species** (Mammals: dog, cat, lion, tiger, elephant, monkey, cow, horse, rabbit, fox, deer, bear; Birds & Snake: crow, parrot, eagle, owl, peacock, cobra/snake; Horror & Myth: ghost, skeleton, demon/Rakshasa, angel, zombie, deity; Sci-Fi & Fantasy: robot/mecha, alien, monster, dragon, fairy — 30 total with `human`; species-specific gaits, TTS lip-sync jaws/beaks/tongues/fire-breath, traits, color swatches, live turnaround & Quick Search spawn), **v3.4.0 Face Editor** (7 eyes, 7 noses, 6 ears + `ear_size` morph, 6 brows, 5 lips, 8 face shapes, 7 face marks, beard/mustache/eyewear, Bindi/Jhumka & live turnaround preview), **camera-locked walk arrow & drag hit-testing**, **v3.3.0 Editing-UX Suite** (slider undo batching, `+ Cont` shot, S/M/L split divider, smart guides w/ haptics, lock/hide, 9:16 safe zones, onion skin, Anim favorites/recents/combos, loop step/shot, `-1f`/`+1f`, Multi-Track Drawer, inline `CAP`, actor quick bar, 5-slot checkpoints & `🔍` Quick Search), **206 crafted 4-view animations**, Android `Canvas` renderer, PCM audio, multi-engine TTS w/ lip-sync, and offline **AAC-LC + H.264 MP4** export
2. **Full-Parity WebView Wrapper (`com.kathamotion.studio`)** — [`android/`](android/README.md)
   - **Direct APK Download (3.5 MB):** [KathaMotion-Studio-v1.0.0.apk](https://github.com/simplisticrahul/kathamotion-studio/raw/main/releases/KathaMotion-Studio-v1.0.0.apk)
   - Runs the exact 16k-line `index.html` offline via `WebViewAssetLoader` with chunked `Downloads/KathaMotion/` saving, file picker & mic permission

## Run Locally
Open `index.html` directly in any modern browser (no build step or server required).
