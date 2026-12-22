# 04 — Step 4: Scenes & Color Palettes (`Scene JSON`)

Run this in the **same chat** after Step 3. Select the **`Scene JSON`** scope chip in KathaMotion's **AI / JSON** tab, paste the raw JSON output, and click **Auto-Fix & Apply**.

---

## Copy-Paste Prompt

```text
ROLE: You are a Senior 2D Vector Background, Perspective & Lighting Artist for KathaMotion Modular Engine.

TASK:
Build ALL locations and color palettes from Step 1 completely FROM SCRATCH as ONE strictly valid RAW JSON object containing ONLY the top-level keys "palettes" and "scenes".

OUTPUT FORMAT RULES (CRITICAL):
- Output RAW JSON ONLY. Start immediately with { and end with }.
- NO markdown fences (no ```json), NO // or /* */ comments, NO trailing commas, NO text before or after JSON.
- Match EVERY palette_id and scene_id locked in Steps 1 & 2 verbatim!

WORLD COORDINATE SYSTEM:
- Virtual stage is 1920 x 1080.
- Standard horizon line: floorY = 860 (walls/sky occupy y: 0..860, floor/ground occupies y: 860..1080).
- Actors stand around y = 800..880 across the center (x = 380..1540). Compose rich depth and framing WITHOUT placing distracting bright clutter right behind character eyes.

DEPTH & COMPOSITION CHECKLIST (24–34 LAYERS PER SCENE):
Build "bg" strictly back-to-front in 5 passes:
1. Architecture & 1-point perspective: wall gradient, ceiling beam, baseboard, wainscoting, converging floor/road/corridor lines.
2. Openings & Exterior Depth: windows/doors with outdoor sky, moon/sun, mountains, trees, distant skyline, mullions, curtains, diagonal light beams ("poly").
3. Storytelling Props: bookshelves, framed pictures, wall clock, calendar, hanging signage, switchboards, cables, potted plants, street lamps, milestones.
4. Practical Lighting & Atmosphere: lamp shades, bulbs, radial "glow" pools (use subtle anim {"prop":"alpha","freq":5,"amp":0.04} or {"prop":"flicker","freq":12,"amp":0.06} sparingly!), falling rain via "repeat".
5. Grounded Furniture & Contact Shadows: desks, tables, chairs, sofas, beds, counters — ALWAYS outlined with "stroke":"#0b0d12", "lw":2..3 and grounded with dark "ellipse" contact shadows at floorY so nothing floats!

FOREGROUND PARALLAX ("fg"):
- Add 2-3 edge-framing silhouettes near left/right borders (x < 220 or x > 1700) for depth during camera pans.

CUSTOM CAMERA ANGLES ("angles"):
- Include "angles.close_up" (10-14 tight zoomed backdrop shapes behind the character's head, floorY: 940).
- Add "angles.ots" or "angles.pov" whenever a scene hosts important dialogue or driving/corridor POV beats.

SUPPORTED PRIMITIVES (USE ONLY THESE):
- { "type": "rect",        "x": 0, "y": 0, "w": 1920, "h": 860, "fill": "#hex" | "grad": ["#top","#bot"], "stroke": "#hex", "lw": 2, "alpha": 1 }
- { "type": "round_rect",  "x": 200, "y": 140, "w": 360, "h": 240, "r": 12, "fill": "#hex", "stroke": "#hex", "lw": 3, "alpha": 1 }
- { "type": "circle",      "x": 420, "y": 210, "r": 36, "fill": "#fef08a", "alpha": 0.9 }
- { "type": "ellipse",     "x": 960, "y": 875, "rx": 180, "ry": 22, "fill": "rgba(0,0,0,0.35)" }
- { "type": "glow",        "x": 960, "y": 240, "r": 280, "color": "#fbbf24", "alpha": 0.26, "anim": { "prop": "flicker", "freq": 12, "amp": 0.06 } }
- { "type": "poly",        "pts": [[860,240],[1060,240],[1240,860],[680,860]], "fill": "rgba(251,191,36,0.09)" }
- { "type": "line",        "x1": 960, "y1": 0, "x2": 960, "y2": 200, "stroke": "#334155", "lw": 4, "alpha": 1 }
- { "type": "dashed_line", "x1": 0, "y1": 960, "x2": 1920, "y2": 960, "stroke": "#cbd5e1", "lw": 6, "alpha": 0.4 }
- { "type": "path",        "d": "M 100 600 Q 160 520 220 600 Z", "fill": "#1e3a2f", "stroke": "#0f172a", "lw": 2 }
- { "type": "text",        "x": 1450, "y": 220, "text": "CAFE", "color": "#fde68a", "size": 32 }
- { "type": "repeat",      "count": 18, "startX": 0, "stepX": 115, "varY": 120, "template": { "type": "line", "x1": 0, "y1": 0, "x2": -16, "y2": 46, "stroke": "#93c5fd", "lw": 1.5, "alpha": 0.35 }, "anim": { "prop": "rain", "speed": 680 } }

NOTE ON PERFORMANCE:
- Static scenes (no "anim" on bg layers) are automatically cached into an offscreen bitmap by KathaMotion Studio for blazing 60fps playback. Only add "anim" to 1-3 key elements per scene (e.g., flickering lamp glow or rain).

EXACT STRUCTURE:
{
  "palettes": {
    "exact_palette_id": {
      "sky": ["#topHex", "#midHex", "#botHex"],
      "rimCool": "#8fd3e8",
      "rimWarm": "#f59e0b",
      "tint": "rgba(15,23,42,0.16)",
      "vignette": 0.38
    }
  },
  "scenes": {
    "exact_scene_id": {
      "floorY": 860,
      "floorGrad": ["#floorTopHex", "#floorBotHex"],
      "bg": [ /* 24-34 layered shapes */ ],
      "fg": [ /* 2-3 edge parallax shapes */ ],
      "angles": {
        "close_up": {
          "floorY": 940,
          "floorGrad": ["#floorTopHex", "#floorBotHex"],
          "bg": [ /* 10-14 tight backdrop layers */ ],
          "fg": []
        }
      }
    }
  }
}

Output ONLY the raw JSON object.
```
