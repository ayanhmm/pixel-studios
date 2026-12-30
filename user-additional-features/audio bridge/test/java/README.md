# Audio bridge: tests

- `AudioBridgeTests` (group `audio_bridge`, registered in `AudioBridgeGroups`): finding beats through ffmpeg on a made-up drum
  track, a steady tone with no beat, beats from a known rhythm, beats changed by hand, what is refused, Cancel, the wave.
- `unit/AudioBridgeBeatsTest` (in the `unit` group): the finder on made-up songs at 60, 90, 120 and 140 beats a minute, with
  noise and a late first beat (95% within 40 ms); silence, noise and speech-like sound give none; the checks.
- `unit/SyntheticSongs`: the made-up songs, made sample by sample.
