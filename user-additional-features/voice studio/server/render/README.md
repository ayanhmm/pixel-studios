# Voice studio: rendering a voice

A voice plan made into sound with ffmpeg: cleaning, voice changes, autotune, fades and sound effects.

## Classes

- `VoiceRenderChain`: the ffmpeg filters of a plan.
- `Autotune`: the pitch found and moved to the key.
- `Ffmpeg`: one ffmpeg command.

## Depends on

`api`, `dao`, `validation`, and the studio's `voices` and `util`.

## Used by

`service`.

## Tests

`voice studio/test/` (through the running studio).
