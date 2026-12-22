# 08 — Genre & Format Direction Presets

Paste ONE of these style blocks into the `Style Block` section of [`00_MASTER_ONE_SHOT_PROMPT.md`](00_MASTER_ONE_SHOT_PROMPT.md) or Step 1 (`01_VISUAL_BIBLE_PROMPT.md`) to instantly steer cinematography, color grading, pacing, music, and FX toward a specific genre.

---

### 1. Midnight Thriller / Horror Mystery (Hindi or English)
```text
GENRE DIRECTION: Midnight Thriller / Horror Motion-Comic Cinema
- renderStyle: "motion_comic_cinema" | grade: "midnight_thriller" (alternate "motion_comic_teal_amber" for warm lamp interiors)
- Lighting: High contrast cool moonlight rim (#7dd3fc) vs. isolated warm tungsten pools (#f5be64). Strong vignette (0.42..0.52).
- FX: ["letterbox", "film_grain", "wet_reflections"] + occasional "light_event": "lightning_flash" or "flicker_cut" on climax beats.
- Camera: Mix establishing -> ots -> dutch -> close_up -> extreme_close_up -> pov ("car_windshield" / "doorway_peek"). Use cam_feel: "slow_push", "heartbeat_zoom", "impact_shake".
- Pacing: Build dread with a 2.5s silent visual shot ("speaker": "NONE", "bgm": "silence") right before the reveal, then fire a sharp SFX transient.
- Music: C minor chords, instrument "piano" or "santoor", padInstrument "strings" or "tanpura", percussion "heartbeat" or "none".
```

### 2. Emotional Family Drama / Heartfelt Storytelling
```text
GENRE DIRECTION: Warm Intimate Cinema Drama
- renderStyle: "semi_realistic" or "motion_comic_cinema" | grade: "warm_amber_intimate" (use "flashback_sepia" for memories)
- Lighting: Soft golden key light (#f5be64), gentle shadows, bloom 0.22..0.30, vignette 0.30..0.36.
- FX: ["letterbox", "dust_motes", "sunbeams"] (minimal shake — favor "steady" or "slow_push").
- Camera: Lingering medium, two_shot, ots, and close_up holds (4.5-6.5s). Use gentle "dissolve" transitions and slow zoom0:1.0 -> zoom1:1.07 pushes.
- Acting: Prioritize eye contact (look_at speaker), subtle brows, soft tears/blush on peak beats, and mid-shot posture shifts.
- Music: A minor or G major, instrument "bansuri" or "piano", padInstrument "strings", percussion "none" or "soft_pulse", tempoSec 0.54..0.68.
```

### 3. Romance / Slice-of-Life
```text
GENRE DIRECTION: Golden Hour Romantic Graphic Novel
- renderStyle: "anime_cel" or "motion_comic_clean" | grade: "golden_hour" or "warm_storybook"
- Lighting: Rich amber-peach sunset skies, bright warm rim light (#fde68a), bloom 0.28..0.36.
- FX: ["dust_motes", "sunbeams", "petals"] or ["fireflies"] for evening scenes.
- Camera: Dreamy establishing -> two_shot -> medium -> close_up with smooth "ease_in_out" zooms and subtle "vfx": "sparkle" or "hearts" sparingly on comic beats.
- Music: G major, instrument "guitar" or "piano", padInstrument "strings", tempoSec 0.46..0.58.
```

### 4. Sci-Fi / Cyberpunk / Futuristic Mystery
```text
GENRE DIRECTION: Neo-Noir Sci-Fi Motion Comic
- renderStyle: "graphic_novel" or "motion_comic_cinema" | grade: "sterile_cold" or "motion_comic_teal_amber"
- Lighting: Cyan (#38bdf8) + magenta/amber accent pools, sharp rim light, bloom 0.30..0.38, vignette 0.44.
- FX: ["letterbox", "film_grain"] + "story_insert": "cctv_hud" / "breaking_news" / "whatsapp_chat".
- Camera: Crisp geometric 1-point perspective corridors, low_angle heroic shots, insert_macro, top_down_reveal, whip transitions.
- Music: C minor or D minor, instrument "pad" or "strings", percussion "soft_pulse", tempoSec 0.30..0.40.
```

### 5. Comedy / Lighthearted Moral Story / Kids Explainer
```text
GENRE DIRECTION: Bright Expressive Storybook
- renderStyle: "explainer_flat" or "motion_comic_clean" | grade: "warm_storybook"
- Lighting: Cheerful sky gradients, crisp readable outlines, low vignette (0.18..0.26).
- FX: Expressive "vfx" icons ("lightbulb", "excl", "quest", "anger", "sweat_drop", "zzz") + comic bubbles ("speech", "shout", "thought") for punchlines.
- Camera: Energetic wide -> two_shot -> medium -> close_up reaction cuts using "whip_left" / "whip_right" / "cut" and "ease": "bounce" or "overshoot".
- Music: Bright major key, instrument "santoor" or "guitar", percussion "tabla" or "soft_pulse", tempoSec 0.28..0.36.
```

### 6. Viral 9:16 YouTube Shorts / Instagram Reels / TikTok
```text
FORMAT OVERRIDE: High-Retention 9:16 Vertical Short (35–55 seconds)
- meta.aspect: "9:16"
- meta.subtitle: { "pos": "mid", "size": 1.18, "karaoke": true } (avoid bottom 20% & right 20% platform UI overlay zones!)
- Shot length: Snappy 2.2 - 3.8 sec per shot (10-16 shots total). Open Shot 1 with an immediate visual hook & motion in frame 1!
- Staging: Keep ALL actors centered inside x = 0.28..0.72 (solo: x = 0.50; two-shot: x = 0.34 & 0.66). Never park important props at x < 0.14 or x > 0.86.
- Camera: Dynamic zooms (zoom0: 1.0 -> zoom1: 1.14), alternate close_up / medium / pov / dutch rapidly, use whip_left / flash_white transitions for twists.
- End card: Final shot uses title_card style "outro" or "end_card" with a crisp cliffhanger or call-to-action question.
```
