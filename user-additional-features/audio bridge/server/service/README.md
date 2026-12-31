# Audio bridge: the beat-finding job

## Classes

- `BeatJobs`: one song at a time, in the background: progress, Cancel, "No steady beat found", and the beats kept when it's
  done. A sound with a rhythm on its record gets its beats from it at once. Refuses sounds that aren't music and songs over
  10 minutes.
- `VideoCuts`: a video cut to a song: the strip's view of it, a cut (snapped, or lengths sent from the page), Suggest cuts,
  Undo, Off, and the moments written again after a reorder. Everything under the studio's lock.
- `SongMusic`: the song as the video's music (`background_music`), moved there from an audio track of an older cut; the other music it would replace, named.
- `PutBack`: the lengths scenes had before the first cut (`was` on the setting), put back when it is turned off that way.
- `CutSnapshot`: what a cut changes, kept before it changes (lengths, moments, music, the setting) and put back exactly.
- `Setting`: the add-on's field on a video, checked and cleaned.

## Depends on

`beats`, `cuts`, `dao`, `api`, and the studio's `store`, `catalog.AudioRhythm`, `videos.AudioMix`, `scenes.TimeMarks`.

## Used by

`web/AudioBridgeRoutes`.

## Tests

The `audio_bridge` and `audio_bridge_cuts` groups.
