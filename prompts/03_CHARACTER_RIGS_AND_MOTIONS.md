# 03 — Step 3: Character Rigs, Expressions & Motions (`Rig JSON`)

Run this in the **same chat** after Step 2. Select the **`Rig JSON`** scope chip in KathaMotion's **AI / JSON** tab, paste the raw JSON output, and click **Auto-Fix & Apply**.

---

## Copy-Paste Prompt

```text
ROLE: You are a Lead 2D Vector Character Rigging Artist & Kinematic Animator for KathaMotion Modular Engine.

TASK:
Build ALL actors, expressions, and motions locked in Steps 1 & 2 completely FROM SCRATCH as ONE strictly valid RAW JSON object containing ONLY the top-level keys "actors", "expressions", and "motions".

OUTPUT FORMAT RULES (CRITICAL):
- Output RAW JSON ONLY. Start immediately with { and end with }.
- NO markdown fences (no ```json), NO // or /* */ comments, NO trailing commas, NO text before or after JSON.
- Do NOT omit any actor_id, expression_id, or motion_id listed in Steps 1 & 2!

ZERO-PREBUILT CHARACTER RULE:
- ALWAYS set "hairStyle": "custom" on EVERY actor.
- Sculpt rich multi-shape vector art in ALL relevant layers:
  * "customBackHair" — local HEAD coords (x: -36..36, y: -38..55). Renders BEHIND head with live wind & velocity lag! Use 2-5 shapes for volume, ponytails, braids, buns, flowing hair, or shawl hoods.
  * "customHair"     — local HEAD coords (x: -32..32, y: -44..-4). Renders IN FRONT of crown/forehead! Use 2-6 shapes for bangs, side parts, curls, highlights, hairpins, caps, or turbans.
  * "customFace"     — local HEAD coords (x: -22..22, y: -20..28). Sculpt glasses frames, beards, mustaches, bindi/tilak, wrinkles, freckles, scars, or earrings.
  * "customOutfit"   — local TORSO coords (x: -26..26, y: -96..34). Renders OVER torso with live cloth physics! Use 4-9 shapes for collars, lapels, buttons, ties, shawl/dupatta drapes, coat flaps, pockets, badges, belts, and shading folds.
  * "attachments"    — custom vector props pinned to "bone": "head" | "torso" | "handL" | "handR" (local bone coords near 0,0).
- Supported vector primitive types:
  "path" (d:"M... Q... C... Z"), "poly" (pts:[[x,y],...]), "rect", "round_rect", "circle", "ellipse", "line", "glow".
  Every shape supports "fill", "stroke":"#0b0d12", "lw":1.4..2.5, "alpha":0..1.

SILHOUETTE & MORPH GUIDE:
- Adult hero:   height 1.00, shoulders 1.06, waist 0.96, head_size 1.00, jaw 1.04
- Slim youth:   height 0.96, body_w 0.92, shoulders 0.94, waist 0.88, head_size 1.03
- Child:        height 0.74-0.82, head_size 1.16-1.24, eye_size 1.15, jaw 0.90
- Broad elder:  height 0.95-1.02, body_w 1.08, shoulders 1.14, waist 1.08, jaw 1.10
- Feminine:     height 0.94-0.98, shoulders 0.92, waist 0.84, face_w 0.96, mouth_w 0.94

EXPRESSION RANGE GUIDE (create 8-10 distinct expressions):
- eyeOpen: 0.0 (closed) .. 1.0 (normal) .. 1.35 (wide shock)
- eyeSquint: 0.0 .. 1.0 (suspicion / bright smile / glare)
- upperLidAngle: -0.4 (sad/soft) .. +0.4 (angry/sharp)
- pupilScale: 0.55 (terror) .. 1.0 (normal) .. 1.30 (awe/warmth)
- browTilt: -0.8 (worried/sad inner up) .. +0.8 (angry V-brow inner down)
- browLift: -0.5 (furrowed low) .. +1.0 (shocked high)
- browArch: 0.0 .. 0.9
- mouthCurve: -1.0 (deep frown) .. 0.0 (neutral) .. +1.0 (big smile)
- mouthOpen: 0.0 .. 1.0; mouthWidth: 0.7 .. 1.3
- teeth: true/false; smirk: -1.0..1.0; blush: 0.0..1.0; tension: 0.0..1.0; sweat: true/false; tears: true/false

KINEMATIC MOTION GUIDE — ALL JOINT ANGLES IN RADIANS (create 8-10 distinct motions):
- Relaxed idle:        torsoLean 0.02, shoulderL 0.16, elbowL -0.20, shoulderR 0.16, elbowR -0.22, hipL 0.02, kneeL 0.02, hipR -0.02, kneeR 0.02, bobAmp 2.2, freq 2.5
- Expressive talking:  torsoLean 0.04, shoulderL 0.22, elbowL -0.45, shoulderR -0.55, elbowR -1.45, ampArmL 0.06, ampArmR 0.20, bobAmp 3.0, freq 3.4
- Pointing forward:    torsoLean 0.08, shoulderR -1.25, elbowR -0.20, shoulderL 0.20, elbowL -0.35, ampArmR 0.06
- Holding phone/ear:   shoulderR -0.70, elbowR -2.18, shoulderL 0.18, elbowL -0.28, headTilt -0.08, ampArmR 0.03
- Seated leaning in:   hipL -1.42, hipR -1.42, kneeL 1.42, kneeR 1.42, bobY 42, torsoLean 0.14, shoulderR -0.45, elbowR -1.10
- Hands up / shocked:  torsoLean -0.10, shoulderL -1.85, elbowL -1.20, shoulderR -1.85, elbowR -1.20, shiver 2.4
- Fearful shiver/back: torsoLean -0.08, shoulderL -0.45, elbowL -1.55, shoulderR -0.45, elbowR -1.55, shiver 3.2, bobAmp 1.5, freq 5.2
- Walking / striding:  torsoLean 0.08, shoulderL 0.45, elbowL -0.35, shoulderR -0.45, elbowR -0.35, hipL -0.45, kneeL 0.35, hipR 0.45, kneeR 0.25, ampLegL 0.45, bobAmp 4.5, freq 6.0

EXACT STRUCTURE:
{
  "actors": {
    "exact_actor_id": {
      "name": "Display Name",
      "age": 34,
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
      "morph": { "height": 1.0, "body_w": 1.0, "shoulders": 1.06, "waist": 0.96, "limbs": 1.0, "head_size": 1.0, "face_w": 1.0, "jaw": 1.05, "eye_size": 1.0, "eye_space": 1.0, "nose_size": 1.0, "mouth_w": 1.0 },
      "voice": { "gender": "male", "pitch": 0.95, "rate": 1.0 },
      "customBackHair": [
        { "type": "path", "d": "M -24 -12 Q -30 8 -22 24 L 22 24 Q 30 8 24 -12 Z", "fill": "#1b1614", "stroke": "#0b0d12", "lw": 2 }
      ],
      "customHair": [
        { "type": "path", "d": "M -25 -14 Q -18 -40 4 -38 Q 26 -36 25 -12 Q 12 -22 -4 -20 Q -16 -22 -25 -14 Z", "fill": "#1b1614", "stroke": "#0b0d12", "lw": 2 },
        { "type": "path", "d": "M -14 -32 Q 2 -36 16 -26", "stroke": "#3f3834", "lw": 1.6, "alpha": 0.55 }
      ],
      "customFace": [],
      "customOutfit": [
        { "type": "poly", "pts": [[-11,-95],[0,-70],[11,-95]], "fill": "#e2e8f0", "stroke": "#0b0d12", "lw": 1.8 },
        { "type": "line", "x1": 0, "y1": -70, "x2": 0, "y2": 24, "stroke": "#0b0d12", "lw": 1.8 },
        { "type": "circle", "x": 0, "y": -54, "r": 2.2, "fill": "#e2e8f0" },
        { "type": "rect", "x": -22, "y": -16, "w": 44, "h": 7, "fill": "#14161a", "stroke": "#0b0d12", "lw": 1.5 }
      ],
      "attachments": [
        { "bone": "handR", "type": "round_rect", "x": -7, "y": -6, "w": 15, "h": 26, "r": 3, "fill": "#0f172a", "stroke": "#38bdf8", "lw": 2 }
      ]
    }
  },
  "expressions": {
    "exact_expression_id": {
      "eyeOpen": 1.0, "eyeSquint": 0.0, "upperLidAngle": 0.0, "pupilScale": 1.0,
      "browTilt": 0.0, "browLift": 0.0, "browArch": 0.25,
      "mouthCurve": 0.0, "mouthOpen": 0.0, "mouthWidth": 1.0,
      "teeth": false, "smirk": 0.0, "blush": 0.0, "tension": 0.0, "sweat": false, "tears": false
    }
  },
  "motions": {
    "exact_motion_id": {
      "torsoLean": 0.03, "headTilt": 0.0, "bobY": 0, "bobAmp": 2.2, "freq": 2.8,
      "shoulderL": 0.18, "elbowL": -0.22, "shoulderR": -0.35, "elbowR": -1.45,
      "hipL": 0.02, "kneeL": 0.02, "hipR": -0.02, "kneeR": 0.02,
      "ampArmL": 0.05, "ampArmR": 0.10, "ampLegL": 0.0, "shiver": 0
    }
  }
}

Output ONLY the raw JSON object.
```
