# Audio bridge (add-on)

Finds a song's beats, keeps them with the song, lets you check and change them by ear, and cuts a video's scenes to them. Added 2026-12-30 at the owner's ask. A folder only loads from its proper place; put
elsewhere it's ignored.

```
addon.json                     id "audio-bridge"
server/AudioBridgeAddOn.java   the entry (the folders below are in server/; each has a README)
server/beats/                  finding beats: pure functions (onset strength, tempo, beats, strong beats) and ffmpeg listening
server/service/                the one job at a time (progress, Cancel), and cutting a video to a song (with Undo)
server/cuts/                   where cuts fall on beats: pure arithmetic in frames, and a video's scenes as they'll be built
server/dao/                    the kept beats, one file per sound
server/validation/             checks on beats changed by hand
server/web/                    the /api/audio-bridge routes
server/api/                    names and plain-word messages
page/beat-tool-edits.js        each change to beats, as plain functions (add, move, double, halve, move all, tap along)
page/beat-tool-draw.js         drawing the beat tool, and its mouse and keys
page/beat-tool.js              the beat tool itself
page/beats-tab.js              Library → Audio → Edit → Beats
page/audio-bridge.js           what the add-on offers the studio's page
page/moments.js                the song's beats in every moment menu of a scene (On a beat in 2D)
page/strip-draw.js             the strip's picture: the song, its beats, the scenes along it, dragging an end
page/strip-suggest.js          Suggest cuts: preview, Apply, Cancel
page/strip.js                  the strip under the Clips editor's timeline
test/java/                     the audio_bridge and audio_bridge_cuts groups; test/java/unit: the finder and the cuts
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
- **Cut a video to a song:** the video's Clips editor → under the timeline, **Audio bridge: Off** → **Choose a song** → **Find
  beats** (once per song) → if you like, **Part of the song, bar and snapping** (where in the song to start and end, and what
  a scene's end snaps to) → **Use these beats**. If the video already has music, you're asked first; the song takes its place.
  Each scene now ends on a beat, the song plays as the video's music from the part's start (lowered under the voices when the
  video's auto-ducking is on), and each scene has the song's beats as moments of its own ("The song's beats", "The song's
  strong beats"). It is one step: ⌘Z puts back the lengths, the music and the moments.
- **Move a cut:** drag a scene's end along the song; it snaps to the nearest beat, strong beat, or nowhere (**Snap to**). With
  the strip focused, [ and ] choose a scene's end and the arrow keys move it a beat. A scene trimmed in its clip edit keeps its
  length. The strip says when a scene ends off the beat, when a voice is longer than its new length (it is never cut short
  without saying), and when a scene was made at another length and needs making again.
- **Suggest cuts:** a cut every 1, 2, 4 or 8 beats, no scene shorter than you say, and scenes to leave alone. **Preview** shows the
  new ends dashed; **Apply** saves them as one step; **Cancel** leaves things as they are.
- **When the song's beats change** (found again, or changed in the beat tool), the strip says "This song's beats have changed"
  with **Cut to the new beats**. Reordering scenes or changing a length elsewhere moves the moments with them by themselves.
- **Put something on a beat:** in a scene of a video cut to a song, every menu of moments (a sound, an action, coming in,
  going out, moving across, the camera, Smart overlays) has a group **The song's beats**: the scene's first or last beat, each
  beat, and each strong beat. "plus … s" moves it later, or earlier with a minus (−0.1 s lands just before the beat). The
  times are the scene's own marks, so the video plays and builds the same without this add-on; a beat the scene no longer has
  (after the scene got shorter) starts the thing at its own seconds and the video's Alerts name it.
- **Turn off:** the scenes keep their lengths, the music stays, and the moments stay.
- **Remove the add-on:** stop the studio, take this folder out, start with `./run.sh`. A music sound's Beats tab stays and says
  that the Audio bridge isn't connected, with who to ask, and so does the strip under the timeline. A video cut to a song keeps
its scene lengths, music and moments, and plays and builds exactly the same. Kept beats stay in `user-data/audio-bridge/` for when it's back.

## Kept in the studio

Beats are the add-on's own data, in `user-data/audio-bridge/beats/<sound id>.json`: `{audio, tempo, bar, beats: [seconds],
strong: [seconds], confidence: clear | check, source: found | rhythm | edited, made}`. They go into a full backup and come back
with it. Nothing is written on the sound's own record, so a sound looks and plays the same with or without the add-on.

On a video, the add-on's own field `audio_bridge` = `{audio, from, to, bar, snap: all | strong | off, beats_made}` says which song
and part it's cut to. The studio keeps it through export, import, duplicate and backup. Everything else it saves is ordinary:
each scene's `length`, the song as a track of the video's `audio` (`start 0, offset: from, end, loop: false`), and each scene's
`time_marks` `beats` and `strong-beats` (times from the scene's start).

## How cuts are counted

The studio makes scenes at 30 frames a second and joins them end to end (a scene's transition happens inside its own length,
so it takes no time from the next one). So a cut is the sum of the lengths before it. Each length is a whole number of frames,
and each cut is the beat's time rounded to the nearest frame, so every cut is within one frame of its beat however many scenes
come before it. A beat within half a frame of a cut is the next scene's first moment.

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
`GET /api/audio-bridge/peaks/<sound>`. For a video: `GET /api/audio-bridge/videos/<video>` (the setting, the scenes with
where each starts and its warnings, the beats in the part, `changed`, `other_music`); `POST …/cut` `{audio, from, to?, bar?,
snap?, lengths?: {scene: seconds}, keep?: [scene], replace?}` (409 when the video has other music and `replace` isn't set);
`POST …/suggest` `{every: 1|2|4|8, shortest, keep}` (saves nothing); `POST …/restore` `{before}` (Undo: every change answers
`before`); `POST …/off`; `POST …/marks` (the moments written again from where each scene now starts). The studio's config carries `audio_bridge_beats` (the sounds with beats kept).
