# 🎙 Voice studio (an add-on of Pixel Studios)

Record voiceovers live, take after take; join, split and trim the takes; clean them (silence, noise, rumble, gate,
de-ess, compression, loudness); change the voice (pitch, speed, bass, treble, echo, radio / telephone / robot, autotune
with key detection); add fades and sound effects. Light ffmpeg work on this Mac, no AI model.

**New on 2026-12-08:** the 🎭 Voice tab picks a voice from a **dropdown** (the ready-made ones, then your own with ★).
**＋ Save as my voice** keeps a take's Voice and Clean settings under your name for it; **💾 Update it**, **✎ Rename** and **🗑 Delete** change it (they're kept in `user-data/settings/voice-studio-voices.json`). And when it isn't recording a scene's voice, its
**📜 Lyrics** box takes your words (they scroll while you record) and saves them with the voice, each word timed.

## In Pixel Studios

Keep this folder directly at `Pixel Studios/user-additional-features/voice studio/` (one level: not in a folder inside it; the studio and `start.sh` look only there) and (re)start the studio (`./run.sh`, which
builds it). It then opens from:

- a scene's **Voice** tab → **Voiceover** (and **✎ Edit in studio** on its voice);
- **Catalog → Audios** → ＋ Add audio → **🎙 Voiceover**, and **🎙 Studio** on any audio;
- a voice card's **🎛 Effects** (projects and videos): the effects are put on every voice the card makes.

Without this folder, those buttons say "Contact the app administrator to get it." A voice card keeps its effects but doesn't apply them (the card
and the scene's voice say so); everything else works.

## On its own

```bash
./start.sh
```

(Short steps: `user-standalone-launch-instructions.md`.) It runs Pixel Studios on a private data folder (this folder's
own `user-data/`) and opens just the voice studio's page at <http://127.0.0.1:8791/addon/voice-studio?alone=1>
(`./start.sh 8800` for another port; `NO_OPEN=1` not to open the browser): 🎙 Record a new voice, and your voices with
🎙 Edit. What you save goes to that private studio's Catalog → Audios (in `user-data/media/`). There's no separate
page any more (Ayan, 2026-12-03: "a completely start.sh based app"). This folder must sit directly in
`user-additional-features/`.

The same page opens inside the studio at `/addon/voice-studio`.

**What its `user-data/` keeps** (2026-12-03): only what this tool uses: `settings/`, and once you save, `media/` (your voices, in `media/audio/`)
and `versions/` (each saved file's earlier versions). `start.sh` starts the studio in tool-only mode
(`PIXEL_STUDIOS_TOOL=voice-studio`): no example projects, captions, guides or instructions, and none of the studio's own jobs.


## What's in this folder

| Path | What |
|---|---|
| `addon.json` | its id (`voice-studio`), name, server class, page scripts and styles |
| `server/VoiceStudio.java` | rendering, cleaning, voice changes, autotune, saving (built with the studio, package `pixelstudios`) |
| `server/VoiceStudioAddOn.java` | how the studio uses it (routes, start-up tidy, uploads, voice card effects) |
| `page/voice-studio.js`, `page/voice-studio.css` | its page (loaded by the studio's page after `app.js`), and its own page `/addon/voice-studio` |
| `start.sh` | using it on its own with the studio's server |
| `user-standalone-launch-instructions.md` | short steps for opening it on its own |
| `user-data/` | what it keeps when used on its own (yours: not part of the project's history) |

## 🎼 Music beds (2026-12-09)
Quiet music for under a voice, made on this Mac by code (`server/MusicBeds.java`: sine waves, envelopes, a little noise and reverb; no samples, no AI model, no outside service). Pick a mood (calm, tense, epic, playful, devotional), a key, a tempo, a length (5–120 s) and instruments (tanpura, pad, flute-like lead, tabla-like drums, bass, piano); the seed makes the notes, so the same settings always give the same track (🎲 for another). ▶ Hear it, then 💾 Save to Catalog → Audios (kind music, tagged “music bed” and the mood, its settings kept). Open it from the voice studio's page (🎼 Make a music bed), Catalog → Audios → ＋ Add audio → 🎼 Music bed, or 🎼 Bed on a bed's card to change its settings (saved as a new bed). It sounds like a synthesiser: best at drone and pad beds, okay for a simple tabla loop, not for composed melodies.
