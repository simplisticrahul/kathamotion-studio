# 09 — Repair, Upgrade & Polish Prompts

Keep these handy whenever an LLM produces truncated JSON, flat rooms, stiff acting, or dangling IDs — paste them directly into the same chat (alongside the JSON snippet or diagnostics message from KathaMotion's `#diag-box`).

---

### A. Fix Invalid JSON / Dangling IDs
```text
KathaMotion Studio reported these validation errors/warnings on your JSON:
[PASTE EXACT ERROR OR WARNINGS FROM #diag-box]

TASK:
1. Return the COMPLETE corrected RAW JSON object (start with {, end with }).
2. NO markdown fences, NO comments, NO trailing commas.
3. Ensure every referenced scene, palette, actor, expression, motion, bgm, ambience, and sfx ID exists verbatim in its dictionary.
4. Do NOT delete shots or simplify custom actor vector art while fixing the error.
```

---

### B. Upgrade Stiff Acting into Expressive Cinema Performance
```text
Upgrade the "cast" and "beats" inside the Shots JSON below WITHOUT changing any IDs or dialogue text:
1. For EVERY shot > 3.5 seconds, add 1-2 mid-shot entries in "beats[]" changing expression, motion, hand_pose, view, or vfx right at the emotional shift.
2. Verify "talking": true ONLY on the speaking actor (false on all listeners).
3. Add realistic "look_at" eye-tracking on listeners pointing to the speaker's actor_id.
4. Vary "hand_pose" ("open", "point", "fist", "palm_up", "hold_grip", "wave", "namaste") and add subtle "ease" ("ease_out", "overshoot", "snap_back").
5. Output RAW JSON ONLY.

[PASTE SHOTS JSON HERE]
```

---

### C. Upgrade Flat Rooms into 28-Layer Perspective Sets
```text
Upgrade the Scene JSON below so EVERY location feels like a richly illustrated graphic-novel film set:
1. Expand each scene's "bg" to 26-34 layered primitives back-to-front (wall gradient + baseboard, perspective window/door with exterior sky/trees/moon + mullions + light beam "poly", shelves/clock/art/lamps + radial "glow", grounded furniture with #0b0d12 ink outlines + dark "ellipse" contact shadows at floorY).
2. Add 2-3 edge-framing silhouettes in "fg" (x < 220 or x > 1700) for 2.5D parallax.
3. Add a tailored "angles.close_up" backdrop (10-14 tight layers behind the actor's face).
4. Keep every existing scene_id and palette_id identical. Output RAW JSON ONLY.

[PASTE SCENE JSON HERE]
```

---

### D. Upgrade Shot Pacing & Camera Variety
```text
Review and upgrade ONLY the "camera", "transition_in", "grade", "rim_side", "rim_color", "fx", "light_event", and "sfx_cues" fields in this Shots JSON:
1. Eliminate ANY 3 identical consecutive shot_type values. Mix establishing, wide, two_shot, medium, ots, close_up, extreme_close_up, low_angle, high_angle, dutch, pov, and insert_macro.
2. Add zoom motion (zoom0 -> zoom1) and cam_feel ("slow_push", "handheld", "heartbeat_zoom", "impact_shake", "whip_zoom") aligned to emotional intensity.
3. Keep all actor/scene/palette/sound IDs and spoken text untouched.
4. Output RAW JSON ONLY.

[PASTE SHOTS JSON HERE]
```

---

### E. Convert a 16:9 Project JSON to 9:16 Shorts/Reels
```text
Adapt the Shots JSON below from 16:9 widescreen to 9:16 vertical Shorts/Reels:
1. Set meta.aspect = "9:16" and meta.subtitle = { "pos": "mid", "size": 1.18, "karaoke": true }.
2. Tighten horizontal staging so ALL actors stay inside x = 0.26..0.74 (solo: x = 0.50; two-shot: x = 0.34 facing 1, x = 0.66 facing -1).
3. Slightly increase zoom0/zoom1 where needed so faces fill the vertical frame boldly.
4. Output RAW JSON ONLY.

[PASTE SHOTS JSON HERE]
```

---

### F. Continue / Append Next Batch of Shots (`+ Merge`)
```text
Continue the episode seamlessly from Shot #[N] using the EXACT same actor_id, scene_id, palette_id, expression_id, motion_id, bgm_id, ambience_id, and sfx_id values already established above.
Generate ONLY the next 8 shots (Shot #[N+1] through Shot #[N+8]) as a strictly valid RAW JSON object containing ONLY { "shots": [ ... ] } so I can click "+ Merge" in KathaMotion Studio.
Use unique shot IDs ("shot_[N+1]" .. "shot_[N+8]"). Output RAW JSON ONLY.
```
