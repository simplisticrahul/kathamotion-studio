# KathaMotion Studio — LLM Prompt Library

This directory contains production-tested, engine-accurate prompts so **any LLM** (ChatGPT, Claude, Gemini, DeepSeek, Llama, Qwen, etc.) can generate **high-quality, cinema-paced 2D motion-comic videos** for **KathaMotion Studio**.

Every prompt matches the exact JSON schema, coordinate spaces, radian joint angles, vector primitives, Web Audio synthesis engine, and camera/lighting enums implemented in [`../index.html`](../index.html).

---

## Which Workflow Should You Use?

### Option A: Best Quality (Full Stories / 10–30+ Shots) — **6-Step Pipeline**
LLMs produce much richer character art, deeper 24–34 layer backgrounds, cleaner music, and tighter shot pacing when you split the work into focused turns in the **same chat session**:

| Step | Prompt File | Paste Output Into | Scope Chip |
|---|---|---|---|
| 1 | [`01_VISUAL_BIBLE_PROMPT.md`](01_VISUAL_BIBLE_PROMPT.md) | Keep in LLM chat context | — (plain text) |
| 2 | [`02_SCRIPT_AND_SHOTLIST_PROMPT.md`](02_SCRIPT_AND_SHOTLIST_PROMPT.md) | Keep in LLM chat + copy `=== CLEAN TTS SCRIPT ===` to voice generator | — (plain text) |
| 3 | [`03_CHARACTER_RIGS_AND_MOTIONS.md`](03_CHARACTER_RIGS_AND_MOTIONS.md) | KathaMotion → **AI / JSON** → click **Auto-Fix & Apply** | `Rig JSON` |
| 4 | [`04_SCENES_AND_PALETTES.md`](04_SCENES_AND_PALETTES.md) | KathaMotion → **AI / JSON** → click **Auto-Fix & Apply** | `Scene JSON` |
| 5 | [`05_AUDIO_BGM_AMBIENCE_SFX.md`](05_AUDIO_BGM_AMBIENCE_SFX.md) | KathaMotion → **AI / JSON** → click **Auto-Fix & Apply** | `Audio JSON` |
| 6 | [`06_SHOTS_TIMELINE_ASSEMBLY.md`](06_SHOTS_TIMELINE_ASSEMBLY.md) | KathaMotion → **AI / JSON** → click **Auto-Fix & Apply** | `Shots JSON` |

> **Tip:** KathaMotion's scoped merge preserves existing scenes, actors, motions, and audio dictionaries when you apply `Scene`, `Rig`, or `Audio` JSON. If a shot references a missing ID, the **Diagnostics Box** warns you immediately.

### Option B: Fast Draft (Short Videos / 4–8 Shots) — **One-Shot Prompt**
Use [`00_MASTER_ONE_SHOT_PROMPT.md`](00_MASTER_ONE_SHOT_PROMPT.md), select **`Master JSON`**, paste the LLM output, and click **Auto-Fix & Apply**.

---

## Extra Guides & Power Prompts

| File | Purpose |
|---|---|
| [`07_SINGLE_ACTOR_CUSTOM_PROMPT.md`](07_SINGLE_ACTOR_CUSTOM_PROMPT.md) | Sculpt 1 new character from scratch and add it via **`+ Merge`** without touching existing cast |
| [`08_GENRE_STYLE_PRESETS.md`](08_GENRE_STYLE_PRESETS.md) | Drop-in direction blocks for Thriller/Horror, Emotional Drama, Romance, Sci-Fi, Mystery, Kids/Moral, Comedy, and **9:16 YouTube Shorts / Reels** |
| [`09_REPAIR_AND_UPGRADE_PROMPTS.md`](09_REPAIR_AND_UPGRADE_PROMPTS.md) | Prompts to repair invalid JSON, fix missing IDs, add mid-shot `beats[]`, enrich flat rooms, upgrade camera pacing, or reframe 16:9 ↔ 9:16 |
| [`SCHEMA_REFERENCE.md`](SCHEMA_REFERENCE.md) | Complete exact reference of all primitives, coordinates, joint radians, colors, camera/FX/grade/audio enums, and validation rules |
| [`examples/demo_short_verified.json`](examples/demo_short_verified.json) | Working, zero-warning sample Master JSON you can paste directly into KathaMotion or attach to an LLM as a few-shot example |

---

## Pro Tips for Getting Cinema-Quality Results from Any LLM

1. **Keep Steps 1–6 in the same conversation** so the LLM remembers exact `actor_id`, `scene_id`, `palette_id`, `expression_id`, `motion_id`, and `sound` IDs.
2. **Tell the LLM your aspect ratio** (`16:9` YouTube or `9:16` Shorts/Reels) and **language** (English, Hindi, Hinglish, etc.) before Step 1.
3. **For weaker/smaller LLMs:** Attach [`examples/demo_short_verified.json`](examples/demo_short_verified.json) as a reference example and limit **Option A** batches to 6–8 shots per reply (then append batches using **`+ Merge`** in KathaMotion!).
4. **Always demand RAW JSON only** (no markdown fences, no `//` comments, no trailing commas). KathaMotion's **Auto-Fix** can repair fences, comments, and trailing commas, but strict raw JSON produces fewer truncations.
5. **For voiceovers baked into video export:** Upload an MP3/WAV voiceover (or record per-shot mic audio) inside the **Audio** tab. Browser Auto TTS works for live preview, while Web Audio BGM/Ambience/SFX + uploaded MP3/Mic are baked directly into exported MP4/WebM files.
6. **Verify visually after Step 6:** Open **Storyboard** to spot repeated shot angles, use **Cast Sheet** to check character silhouettes across Front / 3/4 / Side views, and check `#diag-box` for any dangling ID warnings.
