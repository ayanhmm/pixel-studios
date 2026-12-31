# Audio bridge: tests

- `AudioBridgeTests` (group `audio_bridge`, registered in `AudioBridgeGroups`): finding beats through ffmpeg on a made-up drum
  track, a steady tone with no beat, beats from a known rhythm, beats changed by hand, what is refused, Cancel, the wave.
- `unit/AudioBridgeBeatsTest` (in the `unit` group): the finder on made-up songs at 60, 90, 120 and 140 beats a minute, with
  noise and a late first beat (95% within 40 ms); silence, noise and speech-like sound give none; the checks.
- `unit/SyntheticSongs`: the made-up songs, made sample by sample.
- `AudioBridgeCutsTests` (group `audio_bridge_cuts`): a 20-scene video cut to a made-up drum song: every cut within a frame of a
  beat, the song as the video's music, the moments on each scene, other music asked about first (409), one Undo, Suggest cuts,
  the export keeping the setting and moments, a reorder, Off, and what is refused.
- `unit/AudioBridgeCutsTest` (in the `unit` group): 20 scenes at 140 beats a minute within a frame, snapped and suggested, with
  scenes left alone and with transitions; trimmed scenes; moments and parts.
