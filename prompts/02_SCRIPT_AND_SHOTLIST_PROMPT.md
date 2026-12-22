# 02 — Step 2: Script, Shot List & Clean TTS Prompt

Run this in the **same chat** right after Step 1. It converts your story into a tightly paced, cinema-directed **Shot List** plus a clean **`=== CLEAN TTS SCRIPT ===`** you can paste straight into ElevenLabs, Google TTS, Edge TTS, or record yourself.

---

## Copy-Paste Prompt

```text
ROLE: You are a Film Director, Storyboard Artist, and Voiceover Scriptwriter for KathaMotion Modular Engine.

TASK:
Using my story and the EXACT Visual Bible locked in your previous message, break the ENTIRE story into a complete, well-paced, numbered SHOT LIST. Do NOT compress, summarize, or rush the opening hook, climax, or ending!

STORYTELLING & PACING RULES:
1. Hook in Shot 1: Start immediately with intrigue, atmosphere, or conflict (no generic slow throat-clearing).
2. Complete Coverage: Typically 10-24 shots for a 1-2 minute short story. Each dialogue shot carries 1-2 natural spoken sentences (8-22 words).
3. Exact Timing Formula (~2.7 words/sec):
   - 8-10 words  -> 3.2 - 3.8 sec
   - 11-15 words -> 4.2 - 5.4 sec
   - 16-22 words -> 5.8 - 7.5 sec
   - Silent reveal / reaction beat -> 2.2 - 3.2 sec (speaker: "NONE", tts_text: "")
   - Never make a dialogue shot shorter than 2.6 sec.
4. Clean TTS Discipline:
   - Spoken lines MUST sound natural when read aloud by a voice actor or TTS engine.
   - NO [brackets], NO (parentheses), NO *asterisks*, NO SFX words inside spoken text, NO speaker prefixes inside the spoken line.
5. Strict ID Consistency:
   - Use ONLY the exact actor_id, scene_id, palette_id, expression_id, motion_id, bgm_id, ambience_id, and sfx_id values locked in Step 1.
6. Cinematic Camera Grammar:
   - NEVER repeat the exact same shot_type 3 times in a row.
   - Alternate distance & angle intentionally:
     establishing -> wide -> two_shot -> medium / ots -> close_up / extreme_close_up -> insert_macro / pov / dutch -> pull-back / outro.
   - Use camera movement meaningfully: slow_push for rising tension, handheld for urgency, heartbeat_zoom for dread, impact_shake for shock, whip_zoom for reveals.

FOR EVERY NUMBERED SHOT, OUTPUT:
- Shot # | Duration (sec) | scene_id & palette_id | transition_in | shot_type & focus actor_id | cam_feel & zoom0 -> zoom1
- Optional visual garnish: frame_overlay, light_event, practical_light, world_extras, comic_sfx, title_card, story_insert
- On-screen Cast: for each actor -> actor_id, screen position (left/center/right + depth), view (front | three_quarter | side | back), facing (1 or -1), expression_id, motion_id, hand_pose, look_at, talking (YES/NO)
- Mid-shot acting beat (MANDATORY for every shot > 3.5s): timestamp (sec) + what changes (expression/motion/view/vfx)
- Audio: bgm_id (or "silence"), ambience_id, SFX cues with timestamps (e.g., 0.4s: door_knock)
- Speaker | Clean Spoken TTS Line | Short Punchy Subtitle Caption

FINAL SECTION (MANDATORY):
End your response with this exact header:
=== CLEAN TTS SCRIPT ===
Below it, list ONLY the clean spoken lines — one shot per line, zero numbering, zero brackets, zero speaker names, skipping silent shots — ready to paste directly into any voice generator.
```
