# 05 — Step 5: Original Music, Ambience & SFX (`Audio JSON`)

Run this in the **same chat** after Step 4. Select the **`Audio JSON`** scope chip in KathaMotion's **AI / JSON** tab, paste the raw JSON output, and click **Auto-Fix & Apply**.

---

## Copy-Paste Prompt

```text
ROLE: You are a Film Composer & Procedural Web-Audio Sound Designer for KathaMotion Modular Engine.

TASK:
Compose 100% ORIGINAL music tracks, room/outdoor ambience beds, and multi-layered sound effects matching Steps 1 & 2 as ONE strictly valid RAW JSON object containing ONLY the top-level key "sounds" ("bgm", "ambience", "sfx").

OUTPUT FORMAT RULES (CRITICAL):
- Output RAW JSON ONLY. Start immediately with { and end with }.
- NO markdown fences (no ```json), NO // or /* */ comments, NO trailing commas, NO text before or after JSON.
- Match EVERY bgm_id, ambience_id, and sfx_id locked in Steps 1 & 2 verbatim!

COMPOSITION QUALITY RULES:
- Create 2-4 distinct BGM tracks reflecting the story's emotional arc (e.g., intrigue/opening, rising suspense, heartfelt resolution).
- Each BGM track MUST contain:
  * "chords": 4 three-note chord arrays in Hz (harmonically coherent — stick to one key!).
  * "melody": 16 notes in Hz, including musical rests (0) so phrases breathe and leave room for spoken dialogue!
  * "tempoSec": seconds per melody step (slow emotional: 0.55..0.72 | normal drama: 0.38..0.48 | tense chase: 0.22..0.32).
- Keep ambience "vol" low (0.04..0.09) so voiceover dialogue stays crystal clear.
- Design SFX with 2-4 layered transients (combine pitch-swept "tone" body + filtered "noise" texture for realistic slams, footsteps, rain bursts, phone rings, and cinematic reveal booms).

SYNTHESIS ENUM REFERENCE:
- BGM "instrument":    "piano" | "santoor" | "bansuri" | "sitar" | "strings" | "guitar" | "pad"
- BGM "padInstrument": "strings" | "tanpura" | "piano" | "santoor" | "guitar" | "pad"
- BGM "percussion":    "none" | "tabla" | "soft_pulse" | "heartbeat"
- Ambience "filter":   "lowpass" | "bandpass" | "highpass" (freq: 150..2400, q: 0.6..4.0, vol: 0.04..0.10)
- SFX layer "kind":    "tone" | "noise"
- SFX layer "wave":    "sine" | "triangle" | "sawtooth" | "square"
- SFX layer "filter":  "lowpass" | "bandpass" | "highpass"

EXACT FREQUENCY TABLE (Hz):
- C3=130.81  D3=146.83  Eb3=155.56  E3=164.81  F3=174.61  G3=196.00  Ab3=207.65  A3=220.00  Bb3=233.08  B3=246.94
- C4=261.63  D4=293.66  Eb4=311.13  E4=329.63  F4=349.23  G4=392.00  Ab4=415.30  A4=440.00  Bb4=466.16  B4=493.88
- C5=523.25  D5=587.33  Eb5=622.25  E5=659.25  F5=698.46  G5=783.99  A5=880.00

SCALE RECIPES:
- Dark Thriller / Mystery (C minor): C3-Eb3-G3, Ab3-C4-Eb4, F3-Ab3-C4, G3-B3-D4
- Sad / Emotional (A minor):         A3-C4-E4, F3-A3-C4, C3-E3-G3, G3-B3-D4
- Warm / Hopeful (G major):          G3-B3-D4, E3-G3-B3, C3-E3-G3, D3-F#3(185.00)-A3
- Indian Devotional / Mystery (Bhairav/Raga feel): use instrument "santoor" or "bansuri" + padInstrument "tanpura" + percussion "tabla"

EXACT STRUCTURE:
{
  "sounds": {
    "bgm": {
      "exact_bgm_id": {
        "tempoSec": 0.44,
        "instrument": "piano",
        "padInstrument": "strings",
        "percussion": "soft_pulse",
        "chords": [
          [130.81, 196.00, 261.63],
          [130.81, 196.00, 311.13],
          [116.54, 174.61, 261.63],
          [130.81, 196.00, 261.63]
        ],
        "melody": [523.25, 622.25, 783.99, 0, 698.46, 622.25, 587.33, 523.25, 466.16, 523.25, 622.25, 0, 587.33, 523.25, 392.00, 0]
      }
    },
    "ambience": {
      "exact_amb_id": { "filter": "lowpass", "freq": 380, "q": 1.4, "vol": 0.06 }
    },
    "sfx": {
      "exact_sfx_id": {
        "layers": [
          { "kind": "tone",  "wave": "sine", "filter": "bandpass", "freq0": 520, "freq1": 240, "dur": 0.28, "vol": 0.24, "delay": 0.0, "repeat": 1, "interval": 0.15 },
          { "kind": "noise", "wave": "sine", "filter": "highpass", "freq0": 1800, "freq1": 900, "dur": 0.14, "vol": 0.12, "delay": 0.04, "repeat": 1, "interval": 0.10 }
        ]
      }
    }
  }
}

Output ONLY the raw JSON object.
```
