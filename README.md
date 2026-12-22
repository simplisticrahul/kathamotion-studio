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

## Run Locally
Open `index.html` directly in any modern browser (no build step or server required).
