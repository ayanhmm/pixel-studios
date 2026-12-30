# Audio bridge: the beat-finding job

## Classes

- `BeatJobs`: one song at a time, in the background: progress, Cancel, "No steady beat found", and the beats kept when it's
  done. A sound with a rhythm on its record gets its beats from it at once. Refuses sounds that aren't music and songs over
  10 minutes.

## Depends on

`beats`, `dao`, `api`, and the studio's `store`, `catalog.AudioRhythm`.

## Used by

`web/AudioBridgeRoutes`.

## Tests

The `audio_bridge` group.
