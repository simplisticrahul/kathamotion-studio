# 00 — Master One-Shot Prompt (Full Video in One RAW JSON)

Use this prompt when you want **one complete KathaMotion project JSON** (meta, palettes, scenes, actors, expressions, motions, sounds, and shots) in a single LLM response. Best for **4–10 shot shorts** (30–60 seconds). For longer episodes (12–30+ shots), use the [6-Step Pipeline](README.md#option-a-best-quality-full-stories--1030-shots--6-step-pipeline).

---

## Copy-Paste Prompt

```text
You are a Senior 2D Motion-Comic Cinema Director, Production Designer, Character Rigging Artist, Kinematic Animator, Film Composer, and Voice Director for KathaMotion Modular Engine.

MISSION:
Convert the story below into ONE complete, strictly valid, ready-to-import RAW JSON project for KathaMotion Studio.

=====================================================================
1. OUTPUT FORMAT RULES (CRITICAL — ZERO EXCEPTIONS)
=====================================================================
- Output RAW JSON ONLY. Start immediately with { and end with }.
- NO markdown fences (no ```json), NO // or /* */ comments, NO trailing commas, NO explanation before or after the JSON.
- Use valid double-quoted JSON keys and strings everywhere. Escape any quotes inside dialogue cleanly.
- Do NOT truncate, summarize, or write "// add more shots here" — complete EVERY scene, character, motion, sound, and shot.

=====================================================================
2. CINEMATIC DIRECTION STANDARDS
=====================================================================
- Default meta:
  "render_style": "motion_comic_cinema" (bold comic ink outlines + two-tone directional cel shading + crisp rim light).
  Set "aspect": "16:9" for YouTube/widescreen OR "9:16" for Shorts/Reels (requested below).
- Shot variety: NEVER repeat the exact same camera.shot_type 3 times in a row.
  Build classic cinematic pacing:
  establishing -> wide -> two_shot -> medium / ots -> close_up / extreme_close_up -> reaction shot -> pull-back / end_card.
- Staging discipline (normalized coordinates x: 0..1, y: 0..1):
  * Solo shot / close_up: x = 0.50, y = 0.82
  * Two-shot conversation: left actor x = 0.30..0.35 (facing: 1), right actor x = 0.65..0.70 (facing: -1)
  * Three actors: x = 0.24, 0.50, 0.76 (use z depth: foreground = 2, midground = 0, background = -2)
  * In 9:16 vertical, tighten spacing: x = 0.34 and 0.66.
- Living acting:
  * Set "talking": true ONLY on the speaking actor (false on all listeners).
  * Set "look_at" on listeners to the speaker's exact actor_id (or "camera" for narrator address).
  * Add 1-2 mid-shot "beats[]" inside cast[] for EVERY shot longer than 3.5 seconds so characters blink, shift pose, react, or change expression on emotional turns.
- Visual unity:
  * Use 1-point perspective backgrounds (converging walls, roads, corridors, windows, railings) + floor contact shadows ("ellipse") on floorY so actors feel grounded.
  * Every character MUST wear a distinct "primary" hex color that contrasts strongly against the scene's back wall.
  * Pair moody shots with matching "grade", "rim_side", "rim_color", "bloom" (0.12..0.35), "vignette" (0.28..0.48), and subtle "fx" (e.g. ["letterbox", "dust_motes", "film_grain"] or ["letterbox", "wet_reflections"]).
- Silent reveal beats:
  * For tense twists or reveals, include a short 2.2-3.2s visual shot with "speaker": "NONE", "tts_text": "", "caption": "", "bgm": "silence" (or dramatic pulse), paired with an SFX hit!
- Natural TTS pacing:
  * Duration = word_count / 2.7 seconds (clamp dialogue shots >= 2.6s; e.g., 10 words = 3.8s, 15 words = 5.5s).
  * "tts_text" MUST be clean, natural spoken prose — ZERO [brackets], ZERO (stage directions), ZERO *asterisks*, ZERO speaker prefixes inside tts_text.
  * "caption" should be a short, punchy subtitle (can match tts_text for short lines).

=====================================================================
3. EXACT ID INTEGRITY RULES (MANDATORY)
=====================================================================
- Every lowercase_snake_case ID referenced in "shots[]" MUST exist verbatim in its top-level dictionary:
  * shot.scene          -> key in "scenes"
  * shot.palette        -> key in "palettes"
  * shot.bgm            -> key in "sounds.bgm" (or "silence")
  * shot.ambience       -> key in "sounds.ambience" (or "")
  * shot.sfx_cues[].id  -> key in "sounds.sfx"
  * cast[].actor        -> key in "actors"
  * cast[].expression   -> key in "expressions"
  * cast[].motion       -> key in "motions"
  * cast[].beats[].expression -> key in "expressions"
  * cast[].beats[].motion     -> key in "motions"
  * camera.focus        -> actor_id present in shot.cast[] (or "")

=====================================================================
4. ZERO-PREBUILT CHARACTER & WORLD DESIGN
=====================================================================
- Set "hairStyle": "custom" on EVERY actor and sculpt bespoke vector layers:
  * "customBackHair" (local HEAD coords x: -36..36, y: -38..55, renders behind head with wind physics)
  * "customHair"     (local HEAD coords x: -32..32, y: -44..-4, renders over crown/forehead)
  * "customFace"     (local HEAD coords x: -22..22, y: -20..28, beard/glasses/bindi/wrinkles/scars)
  * "customOutfit"   (local TORSO coords x: -26..26, y: -96..34, collar/lapels/buttons/shawl/belt/coat)
  * "attachments"    (props pinned to "bone": "head"|"torso"|"handL"|"handR")
- Build 20-32 layered primitives in EVERY scene's "bg" (1920x1080 world, floorY: 860), 2-3 edge silhouettes in "fg", and a tailored "angles.close_up" backdrop (10-14 tight layers).
- Create 6-8 distinct "expressions" and 6-8 distinct kinematic "motions" (angles in RADIANS!).
- Compose 1-3 original BGM tracks (4 three-note chords + 16-note melody using Hz frequencies), 1-2 ambience beds, and 4-6 multi-layered SFX cues.

=====================================================================
5. EXACT JSON SCHEMA
=====================================================================
{
  "meta": {
    "title": "Story Title",
    "aspect": "16:9",
    "greenScreen": false,
    "render_style": "motion_comic_cinema",
    "subtitle": { "pos": "bottom", "size": 1, "karaoke": true }
  },
  "palettes": {
    "palette_id": {
      "sky": ["#080d18", "#122033", "#1e3448"],
      "rimCool": "#7dd3fc",
      "rimWarm": "#f59e0b",
      "tint": "rgba(12,24,38,0.16)",
      "vignette": 0.40
    }
  },
  "scenes": {
    "scene_id": {
      "floorY": 860,
      "floorGrad": ["#29221d", "#120f0c"],
      "bg": [
        { "type": "rect", "x": 0, "y": 0, "w": 1920, "h": 860, "grad": ["#161b2a", "#0d121d"] },
        { "type": "round_rect", "x": 180, "y": 160, "w": 360, "h": 270, "r": 10, "fill": "#0a1426", "stroke": "#3b2a1e", "lw": 8 },
        { "type": "circle", "x": 420, "y": 235, "r": 32, "fill": "#dbeafe", "alpha": 0.88 },
        { "type": "poly", "pts": [[900, 240], [1020, 240], [1260, 860], [660, 860]], "fill": "rgba(251,191,36,0.08)" },
        { "type": "glow", "x": 960, "y": 250, "r": 320, "color": "#f6c86e", "alpha": 0.24, "anim": { "prop": "alpha", "freq": 5, "amp": 0.04 } },
        { "type": "ellipse", "x": 960, "y": 872, "rx": 180, "ry": 22, "fill": "rgba(0,0,0,0.38)" }
      ],
      "fg": [
        { "type": "rect", "x": 0, "y": 0, "w": 92, "h": 1080, "fill": "#05070c", "alpha": 0.45 }
      ],
      "angles": {
        "close_up": {
          "floorY": 940,
          "floorGrad": ["#1b1613", "#0c0907"],
          "bg": [
            { "type": "rect", "x": 0, "y": 0, "w": 1920, "h": 1080, "grad": ["#121826", "#0b0f18"] },
            { "type": "glow", "x": 960, "y": 420, "r": 520, "color": "#f59e0b", "alpha": 0.14 }
          ],
          "fg": []
        }
      }
    }
  },
  "actors": {
    "actor_id": {
      "name": "Display Name",
      "age": 32,
      "gender": "male",
      "renderStyle": "motion_comic_cinema",
      "build": "athletic",
      "faceShape": "oval",
      "scale": 1.0,
      "hairStyle": "custom",
      "outfit": "shirt",
      "skin": "#c98f6b",
      "hair": "#1b1614",
      "primary": "#2f4e78",
      "secondary": "#1e2633",
      "accent": "#e2e8f0",
      "shoeColor": "#14161a",
      "eyeColor": "#ffffff",
      "irisColor": "#3b2314",
      "pupilColor": "#0e0b0a",
      "lipColor": "#b56a5a",
      "morph": { "height": 1.0, "body_w": 1.0, "shoulders": 1.05, "waist": 0.96, "limbs": 1.0, "head_size": 1.0, "face_w": 1.0, "jaw": 1.04, "eye_size": 1.0, "eye_space": 1.0, "nose_size": 1.0, "mouth_w": 1.0 },
      "voice": { "gender": "male", "pitch": 0.95, "rate": 1.0 },
      "customBackHair": [
        { "type": "path", "d": "M -24 -12 Q -30 8 -22 24 L 22 24 Q 30 8 24 -12 Z", "fill": "#1b1614", "stroke": "#0b0d12", "lw": 2 }
      ],
      "customHair": [
        { "type": "path", "d": "M -25 -14 Q -18 -40 4 -38 Q 26 -36 25 -12 Q 12 -22 -4 -20 Q -16 -22 -25 -14 Z", "fill": "#1b1614", "stroke": "#0b0d12", "lw": 2 }
      ],
      "customFace": [],
      "customOutfit": [
        { "type": "poly", "pts": [[-11,-95],[0,-70],[11,-95]], "fill": "#e2e8f0", "stroke": "#0b0d12", "lw": 1.8 },
        { "type": "rect", "x": -22, "y": -16, "w": 44, "h": 7, "fill": "#14161a", "stroke": "#0b0d12", "lw": 1.5 }
      ],
      "attachments": []
    }
  },
  "expressions": {
    "expr_id": {
      "eyeOpen": 1.0, "eyeSquint": 0.0, "upperLidAngle": 0.0, "pupilScale": 1.0,
      "browTilt": 0.0, "browLift": 0.0, "browArch": 0.25,
      "mouthCurve": 0.0, "mouthOpen": 0.0, "mouthWidth": 1.0,
      "teeth": false, "smirk": 0.0, "blush": 0.0, "tension": 0.0, "sweat": false, "tears": false
    }
  },
  "motions": {
    "motion_id": {
      "torsoLean": 0.03, "headTilt": 0.0, "bobY": 0, "bobAmp": 2.2, "freq": 2.8,
      "shoulderL": 0.18, "elbowL": -0.22, "shoulderR": -0.35, "elbowR": -1.45,
      "hipL": 0.02, "kneeL": 0.02, "hipR": -0.02, "kneeR": 0.02,
      "ampArmL": 0.05, "ampArmR": 0.10, "ampLegL": 0.0, "shiver": 0
    }
  },
  "sounds": {
    "bgm": {
      "bgm_id": {
        "tempoSec": 0.44,
        "instrument": "piano",
        "padInstrument": "strings",
        "percussion": "soft_pulse",
        "chords": [[130.81,196.0,261.63],[130.81,196.0,311.13],[116.54,174.61,261.63],[130.81,196.0,261.63]],
        "melody": [523.25,622.25,783.99,0,698.46,622.25,587.33,523.25,466.16,523.25,622.25,0,587.33,523.25,392.0,0]
      }
    },
    "ambience": {
      "amb_id": { "filter": "lowpass", "freq": 420, "q": 1.5, "vol": 0.06 }
    },
    "sfx": {
      "sfx_id": {
        "layers": [
          { "kind": "tone", "wave": "sine", "filter": "bandpass", "freq0": 420, "freq1": 180, "dur": 0.30, "vol": 0.25, "delay": 0, "repeat": 1, "interval": 0.2 }
        ]
      }
    }
  },
  "shots": [
    {
      "id": "shot_1",
      "scene": "scene_id",
      "palette": "palette_id",
      "duration": 4.2,
      "transition_in": "fade_black",
      "grade": "motion_comic_teal_amber",
      "bloom": 0.22,
      "vignette": 0.40,
      "rim_side": "right",
      "rim_color": "#7dd3fc",
      "wind": 0.8,
      "practical_light": "",
      "light_event": "",
      "frame_overlay": "",
      "world_extras": "",
      "fx": ["letterbox", "dust_motes", "film_grain"],
      "camera": {
        "shot_type": "establishing",
        "focus": "actor_id",
        "zoom0": 1.0,
        "zoom1": 1.08,
        "zoom_ease": "ease_in_out",
        "cam_feel": "slow_push",
        "dof": 2,
        "fg_dof": 0,
        "tilt": 0,
        "shake": 0
      },
      "bgm": "bgm_id",
      "bgm_volume": 0.85,
      "ambience": "amb_id",
      "sfx_cues": [{ "at": 0.4, "id": "sfx_id" }],
      "speaker": "Narrator",
      "tts_text": "Clean speakable narration line with zero brackets or asterisks.",
      "caption": "Short punchy subtitle.",
      "title_card": { "text": "", "sub": "", "style": "center" },
      "cast": [
        {
          "actor": "actor_id",
          "x": 0.38, "x1": 0.42, "y": 0.82, "y1": 0.82, "z": 0,
          "autoWalk": true, "walk_mode": "auto", "scale1": 1.0, "posture": "stand",
          "view": "three_quarter", "facing": 1,
          "motion": "motion_id", "expression": "expr_id",
          "hand_pose": "open", "look_at": "camera",
          "vfx": "", "bubble": "", "bubble_text": "",
          "talking": true,
          "beats": [
            { "at": 2.0, "view": "front", "motion": "motion_id", "expression": "expr_id", "hand_pose": "point", "look_at": "camera", "vfx": "", "talking": true, "ease": "ease_out" }
          ]
        }
      ]
    }
  ]
}

=====================================================================
6. USER REQUEST
=====================================================================
Aspect Ratio: [16:9 OR 9:16]
Language: [English / Hindi / Hinglish / Other]
Genre & Tone: [e.g. Midnight Mystery Thriller / Emotional Family Drama / Sci-Fi / Romantic Comedy]
Target Shot Count: [e.g. 6-8 shots]
Style Block (optional): [Paste a block from 08_GENRE_STYLE_PRESETS.md]

STORY:
[PASTE YOUR STORY HERE]
```
