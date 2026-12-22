# 06 — Step 6: Cinema Timeline Assembly (`Shots JSON`)

Run this in the **same chat** after Step 5. Select the **`Shots JSON`** scope chip in KathaMotion's **AI / JSON** tab, paste the raw JSON output, and click **Auto-Fix & Apply**.

*(For very long episodes with 20+ shots, ask the LLM for Shots 1–10 first, apply them, then ask for Shots 11–20 and click **`+ Merge`**!)*

---

## Copy-Paste Prompt

```text
ROLE: You are the Final Assembly Director, Editor & Cinematographer for KathaMotion Modular Engine.

TASK:
Assemble ALL shots from Step 2 into ONE strictly valid RAW JSON object containing ONLY the top-level keys "meta" and "shots", wiring together ONLY the exact custom IDs created in Steps 3, 4, and 5.

OUTPUT FORMAT RULES (CRITICAL):
- Output RAW JSON ONLY. Start immediately with { and end with }.
- NO markdown fences (no ```json), NO // or /* */ comments, NO trailing commas, NO text before or after JSON.
- Do NOT truncate, skip, or merge shots — include EVERY numbered shot from Step 2 through the final end card!

ZERO-HALLUCINATION ID LOCK:
- NEVER invent new IDs or use prebuilt names!
- Every "scene", "palette", "actor", "expression", "motion", "bgm", "ambience", "sfx_cues[].id", and "camera.focus" MUST match verbatim an exact ID defined in Steps 3, 4, and 5. (Use "bgm": "silence" intentionally before dramatic twists.)

CINEMATOGRAPHY & ACTING STANDARDS:
1. Shot variety: Alternate shot_type (establishing | wide | medium | two_shot | close_up | extreme_close_up | ots | low_angle | high_angle | dutch | pov | insert_macro | mirror_frame | foreground_peek | top_down_reveal). NEVER repeat the same shot_type 3 times in a row.
2. Transitions:
   - Use "cut" for crisp dialogue/action edits.
   - Use "dissolve" for gentle time/mood shifts.
   - Use "fade_black" for chapter/scene breaks & opening/closing.
   - Use "whip_left"/"whip_right" for high-energy jumps.
   - Use "flash_white" for lightning/shock reveals.
   - Use "iris_wipe" for stylized endings or flashbacks.
3. Blocking & Eyelines:
   - Solo shot / close_up: x = 0.50
   - Two-shot: left x = 0.30..0.35 (facing: 1), right x = 0.65..0.70 (facing: -1)
   - Set talking: true ONLY on the active speaker; listeners have talking: false and look_at set to the speaker's actor_id.
4. Mid-Shot Acting Beats ("beats[]"):
   - EVERY shot longer than 3.5 seconds MUST have 1-2 beats changing expression, motion, hand_pose, view, look_at, or vfx at the emotional turn.
5. Audio & Reveal Sync:
   - Time sfx_cues[].at to exact visual action moments (e.g., door knock, thunder flash, gasp).
   - Use "speaker": "NONE", "tts_text": "" for silent suspense/reveal beats.
6. Optional Storytelling Overlays (use thoughtfully):
   - "frame_overlay": "car_windshield" | "car_backseat_pov" | "side_mirror" | "first_person_walk" | "doorway_peek" | "window_frame" | "phone_screen"
   - "light_event": "lightning_flash" | "headlight_sweep" | "flicker_cut" | "sun_flare_swell" | "cold_mist_burst"
   - "practical_light": "fire_flicker" | "tv_glow" | "police_flash"
   - "world_extras": "passing_cars" | "flying_birds" | "stray_dog" | "crowd_walkers" | "drifting_clouds"
   - "story_insert": { "type": "whatsapp_chat"|"incoming_call"|"handwritten_note"|"breaking_news"|"cctv_hud", "title": "...", "body": "Line 1|Line 2|Line 3" }
   - "title_card": { "text": "Title", "sub": "Subtitle", "style": "center"|"chapter"|"lower_third"|"outro"|"end_card" }

EXACT STRUCTURE:
{
  "meta": {
    "title": "Story Title",
    "aspect": "16:9",
    "greenScreen": false,
    "render_style": "motion_comic_cinema",
    "subtitle": { "pos": "bottom", "size": 1, "karaoke": true }
  },
  "shots": [
    {
      "id": "shot_1",
      "scene": "exact_scene_id",
      "palette": "exact_palette_id",
      "duration": 4.2,
      "transition_in": "fade_black",
      "grade": "motion_comic_teal_amber",
      "bloom": 0.20,
      "vignette": 0.38,
      "rim_side": "right",
      "rim_color": "#7dd3fc",
      "wind": 0.9,
      "practical_light": "",
      "light_event": "",
      "frame_overlay": "",
      "world_extras": "",
      "fx": ["letterbox", "dust_motes", "film_grain"],
      "camera": {
        "shot_type": "establishing",
        "focus": "exact_actor_id",
        "zoom0": 1.00,
        "zoom1": 1.08,
        "zoom_ease": "ease_in_out",
        "cam_feel": "slow_push",
        "dof": 2,
        "fg_dof": 0,
        "tilt": 0,
        "shake": 0
      },
      "bgm": "exact_bgm_id",
      "bgm_volume": 0.85,
      "ambience": "exact_amb_id",
      "sfx_cues": [{ "at": 0.3, "id": "exact_sfx_id" }],
      "speaker": "Character Name or Narrator",
      "tts_text": "Clean full spoken sentence with zero brackets or asterisks.",
      "caption": "Short punchy subtitle line.",
      "title_card": { "text": "", "sub": "", "style": "center" },
      "cast": [
        {
          "actor": "exact_actor_id",
          "x": 0.34, "x1": 0.38, "y": 0.82, "y1": 0.82, "z": 0,
          "autoWalk": true, "walk_mode": "auto", "scale1": 1.0, "posture": "stand",
          "view": "three_quarter", "facing": 1,
          "motion": "exact_motion_id",
          "expression": "exact_expression_id",
          "hand_pose": "open",
          "look_at": "camera",
          "vfx": "",
          "bubble": "",
          "bubble_text": "",
          "talking": true,
          "beats": [
            { "at": 2.0, "view": "front", "motion": "exact_motion_id_2", "expression": "exact_expr_id_2", "hand_pose": "point", "look_at": "camera", "vfx": "excl", "talking": true, "ease": "ease_out" }
          ]
        }
      ]
    }
  ]
}

Output ONLY the raw JSON object.
```
