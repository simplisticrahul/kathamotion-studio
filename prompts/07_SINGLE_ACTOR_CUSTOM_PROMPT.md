# 07 — Single Custom Character Prompt (`+ Merge`)

Use this anytime you want to design **one brand-new, detailed character** from scratch and drop them into an existing KathaMotion project via **AI / JSON → `+ Merge`** (without overwriting your current cast, scenes, or shots).

---

## Copy-Paste Prompt

```text
ROLE: You are a Lead 2D Vector Character Designer & Rigging Artist for KathaMotion Modular Engine.

TASK:
Sculpt ONE single custom character completely FROM SCRATCH as a strictly valid RAW JSON object ready to paste into KathaMotion's AI / JSON tab and add via "+ Merge" (without overwriting existing actors).

OUTPUT FORMAT RULES:
- Output RAW JSON ONLY. Start with { and end with }.
- NO markdown fences, NO comments, NO trailing commas, NO prose outside JSON.

ZERO-PREBUILT CHARACTER RULE:
- ALWAYS set "hairStyle": "custom".
- Sculpt bespoke multi-shape vector art in:
  * "customBackHair" (local HEAD coords x: -36..36, y: -38..55 — behind head, wind/velocity physics)
  * "customHair"     (local HEAD coords x: -32..32, y: -44..-4 — front bangs, crown, curls, highlights, headwear)
  * "customFace"     (local HEAD coords x: -22..22, y: -20..28 — glasses, beard/mustache, bindi/tilak, scars, wrinkles, earrings)
  * "customOutfit"   (local TORSO coords x: -26..26, y: -96..34 — collars, lapels, buttons, shawl/dupatta, coat flaps, pockets, belt, badge)
  * "attachments"    (custom vector props pinned to "bone": "head"|"torso"|"handL"|"handR")
- Supported primitives: "path" (d:"M... Q... Z"), "poly" (pts:[[x,y],...]), "rect", "round_rect", "circle", "ellipse", "line", "glow".

DESIGN QUALITY CHECKLIST:
- Distinct silhouette through morphs (height, shoulders, waist, head_size, jaw).
- High-contrast clothing palette (primary / secondary / accent clearly separated from skin & dark ink #0b0d12).
- Add at least 2 highlight/shadow strokes in hair & outfit so the character reads like illustrated graphic-novel art rather than flat shapes.
- Include realistic voice casting (gender, pitch, rate).

EXACT TEMPLATE:
{
  "actors": {
    "character_id": {
      "name": "Display Name",
      "age": 30,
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
      "morph": { "height": 1.0, "body_w": 1.0, "shoulders": 1.04, "waist": 0.96, "limbs": 1.0, "head_size": 1.0, "face_w": 1.0, "jaw": 1.02, "eye_size": 1.0, "eye_space": 1.0, "nose_size": 1.0, "mouth_w": 1.0 },
      "voice": { "gender": "male", "pitch": 1.0, "rate": 1.0 },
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
  }
}

CHARACTER TO CREATE:
- Name / Role: [e.g. Inspector Kavita Rao — sharp homicide detective]
- Age / Gender / Build: [e.g. 38, female, athletic]
- Hair & Face: [e.g. sleek shoulder-length dark hair tucked behind one ear, subtle round gold glasses, determined eyes]
- Outfit: [e.g. olive trench coat over charcoal turtleneck, silver lapel badge, dark belt]
- Signature Prop: [e.g. silver flashlight or leather notebook in handR]
- Colors to AVOID (already used by other cast): [e.g. crimson #8b1e2d, navy #1f3b5c]
```
