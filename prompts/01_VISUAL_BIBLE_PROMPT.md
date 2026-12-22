# 01 — Step 1: Visual Bible Prompt

Run this FIRST in a fresh LLM chat. It locks down **art direction, character designs, hex color contrast, 24+ layer locations, and exact snake_case IDs** before any JSON is generated. Keep the response in the same chat session for Steps 2–6.

---

## Copy-Paste Prompt

```text
ROLE: You are a Lead Visual Development Artist & Production Designer for KathaMotion Modular Engine.

TASK:
Read my story below and design a cohesive, film-grade VISUAL BIBLE in plain text (do NOT write JSON yet). Every character, outfit, prop, expression, motion, room, and color palette in later steps will be sculpted 100% FROM SCRATCH as vector shapes.

PRODUCTION PARAMETERS:
- Aspect Ratio: [16:9 YouTube OR 9:16 Shorts/Reels]
- Language for Dialogue/Subtitles: [English / Hindi / Hinglish / Other]
- Genre & Emotional Arc: [e.g., Suspense Thriller -> Shocking Reveal -> Quiet Aftermath]
- Target Duration: [e.g., 60 seconds / ~14 shots]

SECTION A — ART DIRECTION & LIGHTING SYSTEM
1. Choose ONE primary color grade:
   motion_comic_teal_amber | warm_storybook | warm_amber_intimate | midnight_thriller | sterile_cold | golden_hour | flashback_sepia | noir
2. Choose ONE character renderStyle:
   motion_comic_cinema | semi_realistic | motion_comic_clean | graphic_novel | anime_cel | explainer_flat | lineless_painterly | noir_ink | silhouette
3. Define the lighting contrast strategy:
   - Key light direction & color (e.g., warm tungsten desk lamp #f5be64 from left)
   - Rim light color (e.g., cool cyan moonlight #7dd3fc from right)
   - Signature atmospheric FX (e.g., dust_motes, rain, wet_reflections, sunbeams, film_grain, letterbox)

SECTION B — CHARACTER BIBLE (100% CUSTOM VECTOR DESIGN)
For EVERY character in the story, lock:
1. Exact lowercase_snake_case actor_id (no spaces, e.g., inspector_meera, grandpa_ram, aarav_teen).
2. Display name, exact numeric age, gender, build (athletic | slim | feminine | broad), faceShape (oval | round | square | heart | long | chubby), and distinctive morph silhouette (tall/short, broad/slender, child/elderly).
3. Bespoke hairstyle blueprint (drawn from scratch in vector layers):
   - Front hair / bangs / crown / headwear shape
   - Back hair silhouette / ponytail / braid / bun / waves
4. Bespoke wardrobe & layering blueprint:
   - Base garment silhouette (outfit key)
   - Custom collar, lapels, buttons, dupatta/shawl drape, pockets, belt, badge, coat flaps, folds
5. Signature facial features & props:
   - Eyewear shape, beard/mustache, bindi/tilak, wrinkles, scars, earrings
   - 1-2 bone-attached hand/head props (lantern, diary, smartphone, teacup, umbrella, keys, flashlight)
6. Exact #hex color palette (skin, hair, primary, secondary, accent, shoeColor, irisColor, lipColor):
   - RULE: NO two characters may share the same primary color.
   - RULE: Every character's primary color MUST clearly contrast against the walls of every scene they appear in.
7. Voice casting (gender, pitch 0.75-1.25, rate 0.85-1.15, speaking style).

SECTION C — LOCATION & SET BIBLE (24–34 LAYER DEPTH PLAN)
For EVERY unique location, lock:
1. Exact lowercase_snake_case scene_id and palette_id.
2. Time of day, sky gradient (3 hex stops), floor gradient (2 hex stops), rimCool, rimWarm, and vignette intensity.
3. Detailed 3-plane vector set list (24-34 concrete objects per scene):
   - Back Plane (perspective): sky/wall gradient, baseboard, wainscoting, windows with outdoor sky/moon/trees/city, mullions, doors, archways, vanishing-point lines.
   - Mid Plane (story props): shelves, framed photos, wall clock, signage, hanging lamps + glow pools + light beams, furniture (desk, table, sofa, chairs, counters) + floor contact shadows.
   - Foreground Plane (2.5D parallax): 2-3 edge silhouettes (x < 220 or x > 1700) like doorframes, curtains, pillars, foliage, or railings.
4. Close-Up Angle Plan ("angles.close_up"): 10-14 tight background shapes that keep framing crisp behind the character's face.
5. Optional Special View (if needed): e.g., "angles.ots", "frame_overlay": "car_windshield", "car_backseat_pov", "side_mirror", "doorway_peek", "window_frame", "phone_screen".

SECTION D — CUSTOM EXPRESSION & MOTION DICTIONARY
- List 8-10 unique lowercase_snake_case expression_ids covering the full emotional arc (e.g., calm_neutral, skeptical_squint, warm_smile, rising_dread, wide_shock, tearful_plea, cold_determination).
- List 8-10 unique lowercase_snake_case motion_ids covering every physical beat (e.g., idle_breathing, talk_gesturing, walk_purposeful, sit_leaning_in, hold_phone_ear, recoil_shock, point_accusation, kneel_sorrow).

SECTION E — SOUND & MUSIC IDENTITY
- List 2-4 bgm_ids (mood, instrument, tempo feel, percussion, silence beat for reveal).
- List 1-3 ambience_ids (room tone, heavy rain, highway wind, cafe chatter, night forest).
- List 5-8 sfx_ids tied to specific physical moments (door knock, phone ring, car brake, heartbeat thump, glass shatter, sub boom reveal).

MY STORY:
[PASTE YOUR STORY HERE]
```
