# 🎙 Voice studio (an add-on of Pixel Studios)

Record voiceovers live, take after take; join, split and trim the takes; clean them (silence, noise, rumble, gate,
de-ess, compression, loudness); change the voice (pitch, speed, bass, treble, echo, radio / telephone / robot, autotune
with key detection); add fades and sound effects. Light ffmpeg work on this Mac, no AI model.

**New on 2026-12-08:** the 🎭 Voice tab picks a voice from a **dropdown** (the ready-made ones, then your own with ★).
**Tuning** in a take's Voice tab opens the voice tunings as cards; **＋ Save as new** keeps the take's Voice and Clean settings as one of yours; **💾 Update it**, **✎ Rename** and **🗑 Delete** change it, there or in Catalog → Audio → **Voice tuning** (they're kept in `user-data/settings/voice-studio-voices.json`). And when it isn't recording a scene's voice, its
**📜 Lyrics** box takes your words (they scroll while you record) and saves them with the voice, each word timed.

## In Pixel Studios

Keep this folder directly at `Pixel Studios/user-additional-features/voice studio/` (one level: not in a folder inside it; the studio and `start.sh` look only there) and (re)start the studio (`./run.sh`, which
builds it). It then opens from:

- the Clips editor's **Voice studio** section (under the Template editor) → its **Studio** way, drawn right there (and 🎙 on the scene's voice starts it from that voice; a voice piece's studio is still a pop-up);
- **Catalog → Audios** → ＋ Add audio → **🎙 Voiceover**, and ✎ Edit → **Edit the sound** on any audio;
- a voice card's **🎛 Effects** (projects and videos): the effects are put on every voice the card makes.
- **🎚 Equaliser** on the voice studio's page, **Open the Equaliser** in any sound's ✎ Edit → **Edit the sound**, the studio's **Finish** tab, a voice card's **🎛 Effects**, and a video's (or project's) **Setup → Voice → Equaliser**.

Without this folder, those buttons say "Contact the app administrator to get it." A voice card keeps its effects but doesn't apply them (the card
and the scene's voice say so); everything else works. A video's equaliser setting stays in its Setup as a button that says the same; a value chosen earlier is kept and
not applied (the build's Sound step says so).

## On its own

```bash
./start.sh
```

(Short steps: `user-standalone-launch-instructions.md`.) It runs Pixel Studios on a private data folder (this folder's
own `user-data/`) and opens just the voice studio's page at <http://127.0.0.1:8791/addon/voice-studio?alone=1>
(`./start.sh 8800` for another port; `NO_OPEN=1` not to open the browser): 🎙 Record a new voice, and your voices with
✎ Edit → Edit the sound. What you save goes to that private studio's Catalog → Audios (in `user-data/media/`). There's no separate
page any more (owner, 2026-12-03: "a completely start.sh based app"). This folder must sit directly in
`user-additional-features/`.

The same page opens inside the studio at `/addon/voice-studio`.

**What its `user-data/` keeps** (2026-12-03): only what this tool uses: `settings/`, and once you save, `media/` (your voices, in `media/audio/`)
and `versions/` (each saved file's earlier versions). `start.sh` starts the studio in tool-only mode
(`PIXEL_STUDIOS_TOOL=voice-studio`): no example projects, captions, guides or instructions, and none of the studio's own jobs.


## What's in this folder

| Path | What |
|---|---|
| `addon.json` | its id (`voice-studio`), name, server class, page scripts and styles |
| `server/` | rendering, cleaning, voice changes, autotune, saving, in folders by what they do (see `server/README.md`; built with the studio) |
| `server/VoiceStudioAddOn.java` | how the studio uses it (routes, start-up tidy, uploads, voice card effects) |
| `page/*.js` (listed in order in `addon.json`; see `page/README.md`), `page/voice-studio.css` | its page (loaded by the studio's page after its own scripts), and its own page `/addon/voice-studio` |
| `start.sh` | using it on its own with the studio's server |
| `user-standalone-launch-instructions.md` | short steps for opening it on its own |
| `user-data/` | what it keeps when used on its own (yours: not part of the project's history) |

## 🎼 Music beds (2026-12-09)
Quiet music for under a voice, made on this Mac by code (`server/synth/BedSynth.java`: sine waves, envelopes, a little noise and reverb; no samples, no AI model, no outside service). Pick a mood (calm, tense, epic, playful, devotional), a key, a tempo, a length (5–120 s) and instruments (tanpura, pad, flute-like lead, tabla-like drums, bass, piano); the seed makes the notes, so the same settings always give the same track (🎲 for another). ▶ Hear it, then 💾 Save to Catalog → Audios (kind music, tagged “music bed” and the mood, its settings kept). Open it from the voice studio's page (🎼 Make a music bed), Catalog → Audios → ＋ Add audio → 🎼 Music bed, or 🎼 Bed on a bed's card to change its settings (saved as a new bed). It sounds like a synthesiser: best at drone and pad beds, okay for a simple tabla loop, not for composed melodies.

**Beat, loudness and tune grid (2026-12-30, the owner).** Two more moods start with a beat to rap over: **Hip-hop** (about 90 beats a minute, boom bap) and **Dark trap** (about 140, trap). The folded **Beat** section is a grid of 16 steps a bar (1 to 4 bars) with one row a drum: kick, snare, clap, closed hi-hat, open hi-hat, 808 bass, dhol and shaker. Press a step for normal, again for strong, again for soft, again for off (the closed hi-hat also rolls two or three quick hits); arrow keys move, Space changes a step, 1 2 3 set how hard, Delete clears. Ready patterns: boom bap, trap, dholak, four on the floor, slow and sparse; Swing plays every second step a little late; Clear, Undo, No beat. While it plays, the playing step lights. The 808 plays the root of the chord under it (the mood's chords, or the tune's chord symbols). The drums are made by code (`server/synth/BedDrums.java`), no recordings. **Loudness of each part** has a slider (0 to 200%) and Mute for every instrument and drum that plays. **Your own tune** has a grid as well: rows are the notes of the mood's scale over two octaves from the key, columns are eighth notes; a click places a note (its length picked above the grid). The ABC text stays the one copy: the grid writes it, and a tune the grid can't show (chords, ties, flats, more voices, other meters) is left as it is, with a line saying why. A saved bed also writes its rhythm (tempo, first beat at 0, beats in a bar from the tune's M:) on its record, for anything that lines things up with beats. Settings: `beat: {bars, swing, rows}` (`null` is no beat) and `volumes: {name: 0–200}`; old settings, with neither, make the same bytes as before (checked against checksums recorded before the change, `MusicBedBeatTest`).

## 🎧 Backing music (2026-12-30)
On the Recording page, under the microphone's settings, the folded **Backing music** section (it says None until a song is picked): music that plays while you record, so you can sing or rap in time. Pick any Catalog audio of kind music, where to start from, how loud it is in your headphones, a count-in (1 or 2 bars: clicks on the beat, and the music before your start; the bar comes from the song's rhythm when it has one), and **Move my voice** earlier or later if it sounds a little off. The page plays the music and times the take on one audio clock, takes off the time the sound needs to reach the speakers, and Pause stops both. With **Save with the voice** on, the one take and the music are saved as one song (kind music, stereo), its words timed and the music's rhythm kept; **Music loudness** sets how loud the music is in it. The take keeps its place on the beat however it is trimmed: its speed stays at 1× and silence at its start isn't cut (`server/render/BackingMix.java`). From a scene the music is only to sing along to and is never mixed in. With no backing music picked, recording and saving are exactly as before, here and on its own (start.sh). Plan field: `backing: {audio, from, listen, count_in, nudge, save, volume}`, and a take's `backing_at` (where in the song it started). Wear headphones.

## 🔊 Sound effects from recipes (2026-12-09)
A sound effect is a recipe: a length, an optional reverb, a seed and 1–8 layers. Each layer is a tone (sine, triangle, square, saw) or noise (white, pink, brown) with its pitch and glide, harmonics, wobble, when it starts and how long it lasts, its attack, hold, decay and fade-out, its volume, and optionally a filter (low, high or band, sweeping), an echo and a repeat. They are settings, not a program: the studio checks them and renders the sound itself (`server/validation/RecipeValidator.java`, `server/synth/RecipeSynth.java`), so nothing pasted ever runs. Start from a ready one (bell, whoosh, drum hit, impact, laser zap, coin ding, wind bed, heartbeat), ▶ Hear it, 💾 Save to Catalog → Audios (kind effect, its recipe kept). Open it from the voice studio's page (🔊 Make a sound effect), Catalog → Audios → ＋ Add audio → 🔊 Sound effect, or 🔊 Recipe on an effect's card to change it (saved as a new sound).

## 📝 Sounds from text: sfxr / jsfxr (2026-12-09)
Retro sound effects (coin, laser, explosion, power-up, hit, jump, blip) written in the existing **sfxr / jsfxr** format: a small JSON of named numbers (`wave_type`, `p_base_freq`, `p_env_decay`…). Paste yours (or ask an AI agent for “jsfxr parameters”), or 🎲 draw a random one of a kind, ▶ Hear it, 💾 Save to Catalog → Audios (kind effect, its text kept). It is parameters only: the studio checks each name and number and renders the sound itself (`server/validation/SfxrValidator.java`, `server/synth/SfxrSynth.java`), so nothing pasted can run. From the voice studio's page (📝 Sound from text) or 📝 Text on an effect's card. Good for game-style effects; bells, whooshes and beds are better in 🔊 Sound effects from recipes.

## 🎵 Tunes in ABC notation (2026-12-09)
In the 🎼 music bed dialog, **🎵 Write the tune (ABC notation)**: paste or write a tune in the standard ABC text format (notes `C D E F G A B c d`, lengths `C2 C/2`, rests `z`, bars `|`, repeats `|: :|`, chords `[CEG]`, ties `-`, triplets `(3`, voices `V:`, chord symbols in quotes like `"Am"` that drive the pad and bass; header lines `L: Q: K:`). It is the melody (played by flute or piano); the key, tempo and length fill in from it and it repeats to fill the length. Read strictly (`server/abc/AbcNotation.java`): anything not understood is refused with its line, and nothing in it runs. Not understood: key/meter/tempo changes inside the tune, numbered endings, inline fields, more than 3 voices, more than 2000 notes.

## 🎚 Equaliser (2026-12-18)
Auto-ducking (2026-12-18) comes through the same hook: a video's Setup → Voice → Auto-ducking (Off / On) makes the music drop under the voices by itself; this add-on gives the studio the filter (`EqualiserFilters.DUCKING`, a sidechain compressor). Without the add-on the setting is kept and not applied.

Shape any sound's tone: up to 8 bands (low cut, low shelf, bell, notch, high shelf, high cut) drawn as one curve. Drag a band's dot left or right for its frequency and up or down for its gain, turn the wheel over a bell or notch to make it wider or narrower, click the curve to add a bell; each band also has its own row of numbers and an on/off switch, and there's an output gain. You hear it live while you change it (the browser's own filters, with an A/B switch), and the studio makes the sound with ffmpeg's matching filters (`server/render/EqualiserFilters.java`), so what you heard is what you get. Ready-made: Flat, Voice clarity, Warm narrator, Podcast, Remove mud, Under a voice (for music), Bass boost, Brighten, Remove hum. ＋ Keep as my equaliser saves your own (at most 40, in `user-data/settings/voice-studio-eq.json`).

**Suggested (2026-12-26):** `POST /api/voice-studio/eq/suggest {video or audio}` measures those voices through every equaliser and names the one closest to clear speech, or `off`; it changes nothing (`page/equaliser-suggest.js` shows them side by side).

Where it's used: 💾 Save as a new audio (any Catalog audio through it, saved as a new audio of the same kind, tagged “equalised”; the first stays as it was); the studio's Finish tab (the whole voice, before the gain); a voice card's 🎛 Effects (every voice the card makes); and a video's or project's Setup → Voice → Equaliser (the whole finished sound, after the mix and before it's levelled). Auto-pilot has it too: `equalisers`, `try_equaliser`, `equalise_audio`, `save_equaliser`, and `equaliser` in `set_video_settings`. Our own code; the layout of the window follows weq8 (github.com/teropa/weq8, ISC licence), nothing copied.

## Layout (2026-12-26)
The voice studio: recorder beside the words, takes under them, one player for the result, Voice details as a card of its own. The music bed maker and Sound from text are one page each, built from the sound effect maker's parts (`page/sound-player.js`, `sd-` sliders, `page/sound-tools.css`): pick one and hear it, shape it, save it in Details. In Sound from text the sliders write into the text and the text moves the sliders (`SF_SLIDERS`).
