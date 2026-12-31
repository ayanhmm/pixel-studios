# Audio bridge: where cuts fall

## Classes

- `BeatCuts`: pure arithmetic on seconds and frames (30 a second, as the studio makes scenes). Snapping each scene's end to the
  nearest beat, Suggest cuts (a whole number of steps of 1, 2, 4 or 8 beats, at least the shortest length), both leave each scene as
  long as its voice needs (it ends on the next beat after it), the cuts off the beat, the beats inside one scene (its moments), and a song's beats in a part as video times. A cut is the sum of the lengths
  before it, each a whole number of frames, so every cut is within one frame of its beat however many scenes come first.
- `SceneTimes`: a video's scenes as they'll be built: in order, without the ones left out at Compile, each with its length
  (its own Length, else as long as its voice or words, as the page counts it), how long its voice is, and the length it was
  made at. A scene trimmed or sped up in its clip edit is fixed.

## Depends on

The studio's `util` and `videos.VideoBuild` (a clip edit's length).

## Used by

`service/VideoCuts`.

## Tests

`unit/AudioBridgeCutsTest` (in the `unit` group) and the `audio_bridge_cuts` group.
