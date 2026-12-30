# Audio bridge (add-on)

Finds a song's beats, keeps them with the song, lets you check and change them by ear, and (from step 5 of its first pull
request) cuts a video's scenes to them. Added 2026-12-30 at the owner's ask. A folder only loads from its proper place; put
elsewhere it's ignored.

```
addon.json                     id "audio-bridge"
server/AudioBridgeAddOn.java   the entry (the folders below are in server/; each has a README)
server/beats/                  finding beats: pure functions (onset strength, tempo, beats, strong beats) and ffmpeg listening
server/service/                the one job at a time: progress, Cancel, beats from a rhythm the sound already has
server/dao/                    the kept beats, one file per sound
server/validation/             checks on beats changed by hand
server/web/                    the /api/audio-bridge routes
server/api/                    names and plain-word messages
page/beat-tool-edits.js        each change to beats, as plain functions (add, move, double, halve, move all, tap along)
page/beat-tool-draw.js         drawing the beat tool, and its mouse and keys
page/beat-tool.js              the beat tool itself
page/beats-tab.js              Library → Audio → Edit → Beats
page/audio-bridge.js           what the add-on offers the studio's page (loaded last)
test/java/                     the audio_bridge group; test/java/unit: the beat finder on made-up songs
```

## How to

- **Find a song's beats:** Library → Audio → a music card's ✎ Edit → **Beats** → choose the beats in a bar (4 unless the song is
  a waltz or the like) → **Find beats**. A bar shows how far it has listened, with Cancel. One song at a time; songs up to
  10 minutes long. A sound that already knows its rhythm (a music bed, a song recorded over backing music) gets its beats at
  once. The card then says "beats found". Silence, speech or a held note give "No steady beat found".
- **Check them:** press **Play** with **Click on each beat** on. "The beat is clear" means the finder was sure; "Check these by
  ear" means listen first.
- **Change them:** drag a line; double-click to add one; choose one and press Delete; S makes it strong or not. **More changes**:
  Double, Halve, move all earlier or later, beats in a bar, Find again. **Tap along** (or T) while it plays, at least four
  times, and the beats follow your taps. The tool has its own ↶ Undo and ↷ Redo, and each change kept is one step for ⌘Z.
- **Remove the add-on:** stop the studio, take this folder out, start with `./run.sh`. A music sound's Beats tab stays and says
  that the Audio bridge isn't connected, with who to ask. Kept beats stay in `user-data/audio-bridge/` for when it's back.

## Kept in the studio

Beats are the add-on's own data, in `user-data/audio-bridge/beats/<sound id>.json`: `{audio, tempo, bar, beats: [seconds],
strong: [seconds], confidence: clear | check, source: found | rhythm | edited, made}`. They go into a full backup and come back
with it. Nothing is written on the sound's own record, so a sound looks and plays the same with or without the add-on.

## How it finds beats

All written here, in Java's standard library, with ffmpeg only to read the file:

1. ffmpeg streams the song as one channel at 11,025 samples a second, in small pieces (a ten-minute song never sits in memory).
2. **Onset strength:** each frame of 512 samples (a new one every 128) goes through a fast Fourier transform; the frequencies are
   grouped into bands a sixth of an octave wide, compressed on a log scale, and the rises from the frame before are added up
   (spectral flux). A second sum keeps the bands below 200 Hz.
3. **Tempo** by autocorrelation of that envelope between 40 and 240 beats a minute, weighted gently towards 120.
4. **Beats** by dynamic programming: the best chain of strong frames whose gaps stay close to the beat length (Ellis 2007).
   Each beat then moves to the exact peak nearby. Quiet beats at either end are dropped.
5. **Strong beats:** the place in the bar whose beats carry the most low-frequency energy.
6. **How sure:** how strongly the envelope repeats at the beat length, and how much stronger it is on the beats than between.

The papers behind it, named here as the owner asked (no code or samples were copied from anywhere):

- Daniel P. W. Ellis, "Beat Tracking by Dynamic Programming", Journal of New Music Research 36(1), 2007.
- Juan Pablo Bello et al., "A Tutorial on Onset Detection in Music Signals", IEEE Transactions on Speech and Audio Processing
  13(5), 2005 (spectral flux).

The tests make their own songs sample by sample (`test/java/unit/SyntheticSongs.java`): at 60, 90, 120 and 140 beats a minute,
with noise and a late first beat, at least 95% of the beats are found within 40 ms. Real songs by ear are for the owner's Mac.

## Routes

`GET /api/audio-bridge/beats/<sound>`, `POST /api/audio-bridge/beats/<sound>` `{beats, strong, bar, tempo?}` (or `{beats: null}`),
`POST /api/audio-bridge/find` `{audio, bar?}`, `GET /api/audio-bridge/job`, `POST /api/audio-bridge/cancel`,
`GET /api/audio-bridge/peaks/<sound>`. The studio's config carries `audio_bridge_beats` (the sounds with beats kept).
