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
page/strip.js                  its section in the Clips editor's Video music card: what is chosen, and each change with Undo
page/strip-view.js             its layout: the song, the picture and its key, the chosen scene, paces, Apply
page/strip-draw.js             its picture: seconds, scenes with their voices, the song's beats, where scenes end, zoom
page/strip-drag.js             its mouse and keys
page/strip-play.js             hearing and seeing the cuts before they are saved
page/strip-pace.js             how often scenes change, and what would change
page/strip-problems.js         the chosen scene, and what needs a look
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
- **Make a video's scenes follow a song** (drawn again 2026-12-31): the video's Clips editor → **Video music** → choose the song → **Change scenes on the beat** →
  **Find beats** (once per song) → pick **how often the scenes should change** → **Play** → **Apply**. Nothing about
  the video changes until Apply. The paces: *Close to now* (each scene moves to its nearest beat), *Strong beats*, or every 1,
  2, 4 or 8 beats, with the seconds each comes to for this song. The box above Apply says how many scenes get longer or
  shorter, the video's length before and after, and that every voice fits; **Show the cuts as they are now** compares. If the video has
  other music you're asked first. Each scene then ends on a beat, the song plays as the video's music (lowered under the voices
  when auto-ducking is on), and each scene has the song's beats as moments of its own. ⌘Z takes it back in one step.
- **Read the picture:** the seconds on top; each scene with its number, its length and its voice as a bar inside; the song with its
  beats as dots (bigger: strong beats); a blue handle where each scene ends. − and ＋ look closer, **Whole video** shows it all.
- **Hear it:** **Play** plays the song and the voices with the cuts shown, the scenes' own videos on the small screen, and a click
  at each change if you turn it on. Press the seconds to start somewhere else. It is a quick listen, not the finished sound.
- **A scene is never made shorter than its voice** by a pace; it ends on the next beat after it. Dragging an end by hand can
  go shorter: the voice then turns orange and **Make room for the voices** puts it right.
- **Change one scene:** click it for its length, **A beat shorter**, **A beat longer**, **Leave this scene alone** (paces pass it by) and
  **Open scene**; or drag its end. With the picture focused, [ and ] choose a scene, the arrow keys move its end, Space plays.
  A scene trimmed in its clip edit keeps its length.
- **More choices** (folded): the shortest a scene may be, and what a dragged end lands on. The song, its part, volume and fades are
  the video's own music, above in the same card; after changing them the scenes stay until you press **See the new cuts** and Apply.
- **What needs a look** is one line for each kind, with its button: voices that don't fit, scenes between two beats, beats changed since
  (**See the new cuts**), and scenes made at another length (**Make them again**, after asking; it makes them on this Mac).
- **Put something on a beat:** in a scene of a video cut to a song, every menu of moments (a sound, an action, coming in,
  going out, moving across, the camera, Smart overlays) has a group **The song's beats**: the scene's first or last beat, each
  beat, and each strong beat. "plus … s" moves it later, or earlier with a minus (−0.1 s lands just before the beat). The
  times are the scene's own marks, so the video plays and builds the same without this add-on; a beat the scene no longer has
  (after the scene got shorter) starts the thing at its own seconds and the video's Alerts name it.
- **Stop following the beat:** keep the new lengths, or **Put the old lengths back** (the ones from before the song; a video cut before
  2026-12-31 gets each scene as long as its voice). The song stays as the video's music, and the moments stay.
- **Workshop → Music studio → Audio bridge** (2026-12-31): **Find the beats** is the Beats tab for any song, songs with beats first; **Cut a video
  to a song** opens the video's Video music card at this part. The tab is a line in the core's list of tools; without this add-on it says who to ask.
- **Remove the add-on:** stop the studio, take this folder out, start with `./run.sh`. A music sound's Beats tab stays and says
  that the Audio bridge isn't connected, with who to ask, and so does its section in the Video music card. A video cut to a song keeps
its scene lengths, music and moments, and plays and builds exactly the same. Kept beats stay in `user-data/audio-bridge/` for when it's back.

## Kept in the studio

Beats are the add-on's own data, in `user-data/audio-bridge/beats/<sound id>.json`: `{audio, tempo, bar, beats: [seconds],
strong: [seconds], confidence: clear | check, source: found | rhythm | edited, made}`. They go into a full backup and come back
with it. Nothing is written on the sound's own record, so a sound looks and plays the same with or without the add-on.

On a video, the add-on's own field `audio_bridge` = `{audio, from, to, bar, snap: all | strong | off, beats_made, was}` (`was`: each scene's length before the song, by scene id; not exported) says which song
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
`POST …/suggest` `{every: 0 (nearest beat)|1|2|4|8, shortest, keep, audio?, from?, to?, snap?}` (saves nothing; `audio` looks at a song not used yet); `POST …/restore` `{before}` (Undo: every change answers
`before`); `POST …/off` `{put_back?: true}`; `POST …/marks` (the moments written again from where each scene now starts). The studio's config carries `audio_bridge_beats` (the sounds with beats kept).
