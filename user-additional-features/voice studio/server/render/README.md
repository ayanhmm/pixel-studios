# Voice studio: rendering a voice

A voice plan made into sound with ffmpeg: cleaning, voice changes, autotune, fades and sound effects.

## Classes

- `VoiceRenderChain`: the ffmpeg filters of a plan.
- `EqualiserFilters`: an equaliser as ffmpeg filters, and an audio rendered through them; also `DUCKING`, the auto-ducking filter a video's sound uses (2026-12-18).
- `Autotune`: the pitch found and moved to the key.
- `SpeechBalance`: how a voice's low, middle and high sounds compare with clear recorded speech.
- `Ffmpeg`: one ffmpeg command.
- `BackingMix`: (2026-12-30) a take and its backing music as one song, the voice on its beat.

## Depends on

`api`, `dao`, `validation`, and the studio's `voices` and `util`.

## Used by

`service`.

## Tests

`voice studio/test/` (through the running studio).
