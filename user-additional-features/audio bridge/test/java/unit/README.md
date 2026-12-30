# Audio bridge: unit tests

- `AudioBridgeBeatsTest`: the beat finder on made-up songs, beats from a rhythm, strong beats, and the checks on beats sent by hand.
- `SyntheticSongs`: the made-up songs (drums with noise, silence, noise, speech-like bursts), made sample by sample.
- `AudioBridgeCutsTest`: where cuts fall on beats (20 scenes at 140 beats a minute, within a frame), Suggest cuts, scenes left
  alone, transitions, scenes trimmed in their clip edit, and the moments in each scene.
