# KathaMotion Studio — Exact Engine Schema Reference

Quick-lookup cheat sheet verified directly against [`../index.html`](../index.html). Attach or paste relevant sections into any LLM system prompt to prevent hallucinated field names.

---

## 1. Top-Level Project Keys
```text
meta         { title, aspect ("16:9"|"9:16"), greenScreen (bool), render_style, subtitle: { pos, size, karaoke } }
palettes     { [palette_id]: { sky: [hex, hex, hex], rimCool, rimWarm, tint, vignette } }
scenes       { [scene_id]: { floorY, floorGrad: [hex, hex], bg: Primitive[], fg: Primitive[], angles?: { [shot_type]: SceneObj } } }
actors       { [actor_id]: ActorRig }
expressions  { [expr_id]: Expression }
motions      { [motion_id]: Motion }
sounds       { bgm: { [bgm_id]: BgmSpec }, ambience: { [amb_id]: AmbSpec }, sfx: { [sfx_id]: { layers: SfxLayer[] } } }
shots        Shot[]
```

---

## 2. World & Local Coordinate Systems

| Space | X Range | Y Range | Notes |
|---|---|---|---|
| **Scene (`bg` / `fg`)** | `0 .. 1920` | `0 .. 1080` | Standard `floorY: 860`; wall `0..860`; floor `860..1080`; `angles.close_up` often uses `floorY: 940` |
| **Actor Stage Position (`cast[]`)** | `0.0 .. 1.0` | `0.0 .. 1.0` | Normalized! Standard standing ground `y: 0.80..0.88`; center `x: 0.50` |
| **`customBackHair` (head local)** | `-36 .. 36` | `-38 .. 55` | Renders behind head with wind/velocity physics |
| **`customHair` (head local)** | `-32 .. 32` | `-44 .. -4` | Renders over forehead/crown |
| **`customFace` (head local)** | `-22 .. 22` | `-20 .. 28` | Glasses, beard, mustache, bindi, wrinkles, scars |
| **`customOutfit` (torso local)** | `-26 .. 26` | `-96 .. 34` | Renders over torso with cloth physics |
| **`attachments` (bone local)** | around `0` | around `0` | Set `"bone": "head" \| "torso" \| "handL" \| "handR"` |

---

## 3. Supported Vector Primitives (`drawPrimitive`)
| `type` | Key Fields |
|---|---|
| `rect` | `x, y, w, h, fill \| grad:[c1,c2], stroke, lw, alpha` |
| `round_rect` | `x, y, w, h, r, fill \| grad:[c1,c2], stroke, lw, alpha` |
| `circle` | `x, y, r, fill, stroke, lw, alpha` |
| `ellipse` | `x, y, rx, ry, fill, stroke, lw, alpha` |
| `glow` | `x, y, r, color, alpha, anim?: { prop: "alpha"\|"flicker", freq, amp }` |
| `poly` | `pts: [[x,y], ...], fill, stroke, lw, alpha` |
| `line` | `x1, y1, x2, y2, stroke, lw, alpha` |
| `dashed_line` | `x1, y1, x2, y2, stroke, lw, alpha` |
| `path` | `d: "M... Q... C... Z", fill, stroke, lw, alpha` |
| `text` | `x, y, text, color, size` |
| `repeat` | `count, startX, stepX, varY, template: Primitive, anim?: { prop: "rain", speed }` |
| `image` | `asset / key, x, y, w, h, alpha` |

> **Caching note:** Scenes whose `bg` layers have no `anim` / `pulse_glow` / animated motion are automatically cached onto an offscreen canvas by KathaMotion Studio for faster preview rendering.

---

## 4. Camera, Transition, Grade, FX & Overlay Enums

- **`camera.shot_type`:** `establishing`, `wide`, `medium`, `two_shot`, `close_up`, `extreme_close_up`, `ots`, `low_angle`, `high_angle`, `dutch`, `pov`, `insert_macro`, `mirror_frame`, `foreground_peek`, `top_down_reveal`
- **`camera.cam_feel`:** `steady`, `handheld`, `impact_shake`, `heartbeat_zoom`, `whip_zoom`, `slow_push`, `run_bounce`, `earthquake`
- **`camera.zoom_ease`:** `linear`, `ease_in_out`, `ease_out`, `snap`
- **`transition_in`:** `cut`, `dissolve`, `whip_left`, `whip_right`, `wipe_left`, `fade_black`, `flash_white`, `iris_wipe`
- **`grade`:** `motion_comic_teal_amber`, `warm_storybook`, `warm_amber_intimate`, `midnight_thriller`, `sterile_cold`, `golden_hour`, `flashback_sepia`, `noir`
- **`frame_overlay`:** `car_windshield`, `car_backseat_pov`, `side_mirror`, `first_person_walk`, `doorway_peek`, `window_frame`, `phone_screen`
- **`light_event`:** `lightning_flash`, `headlight_sweep`, `flicker_cut`, `sun_flare_swell`, `cold_mist_burst`
- **`practical_light`:** `fire_flicker`, `tv_glow`, `police_flash`
- **`world_extras`:** `passing_cars`, `flying_birds`, `stray_dog`, `crowd_walkers`, `drifting_clouds`
- **`fx[]`:** `letterbox`, `dust_motes`, `sunbeams`, `fireflies`, `petals`, `snow`, `lightning`, `film_grain`, `film_scratches`, `wet_reflections`, `lens_flare`, `speed_lines`
- **`story_insert.type`:** `whatsapp_chat`, `incoming_call`, `handwritten_note`, `breaking_news`, `cctv_hud`
- **`title_card.style`:** `center`, `chapter`, `lower_third`, `outro`, `end_card`
- **`subtitle.pos`:** `bottom`, `mid`, `top` | **`subtitle.theme`:** `classic`, `shorts_pop`, `cinema`, `yellow_box`, `reels_pop`
- **`split_mode`:** `vertical`, `diagonal`, `pip`, `comic_3panel`, `comic_4panel`

---

## 5. Actor Rig & Performance Enums

- **`renderStyle`:** `motion_comic_cinema`, `semi_realistic`, `motion_comic_clean`, `youtube_portrait`, `graphic_novel`, `anime_cel`, `explainer_flat`, `lineless_painterly`, `noir_ink`, `silhouette`
- **`build`:** `athletic`, `slim`, `feminine`, `broad`
- **`faceShape`:** `oval`, `round`, `square`, `heart`, `long`, `chubby`
- **`view`:** `three_quarter`, `front`, `side`, `back`
- **`facing`:** `1` (right), `-1` (left)
- **`posture`:** `stand`, `sit`, `kneel`, `lean`
- **`walk_mode`:** `auto`, `toward`, `away`, `inplace`
- **`hand_pose`:** `open`, `point`, `fist`, `palm_up`, `hold_grip`, `wave`, `namaste`
- **`special_pose`:** `sleeping_bed`, `lying_floor`, `curled_fetal`, `peeking_corner`, `falling_air`, `crawling_floor`, `driving_seat`, `praying_kneel`, `lounging_recline`
- **`condition`:** `rain_soaked`, `bandaged`, `bruised`, `muddy`, `sweaty`, `dusty`
- **`vfx`:** `shock`, `excl`, `quest`, `anger`, `sparkle`, `hearts`, `lightbulb`, `sweat_drop`, `zzz`
- **`bubble`:** `speech`, `shout`, `thought`, `whisper`
- **`ease`:** `ease_in_out`, `linear`, `ease_out`, `bounce`, `overshoot`, `snap_back`

---

## 6. Audio Synthesis Enums

- **`bgm.instrument`:** `piano`, `santoor`, `bansuri`, `sitar`, `strings`, `guitar`, `pad`
- **`bgm.padInstrument`:** `strings`, `tanpura`, `piano`, `santoor`, `guitar`, `pad`
- **`bgm.percussion`:** `none`, `tabla`, `soft_pulse`, `heartbeat`
- **`ambience.filter`:** `lowpass`, `bandpass`, `highpass` (`vol: 0.04..0.10`)
- **`sfx.layers[].kind`:** `tone`, `noise` | **`wave`:** `sine`, `triangle`, `sawtooth`, `square` | **`filter`:** `lowpass`, `bandpass`, `highpass`
