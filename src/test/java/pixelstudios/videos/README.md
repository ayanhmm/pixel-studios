# Unit tests: videos

Tests of the video build's own classes, called directly.

## Classes

- `FilterPathTest`: a file's path inside an ffmpeg filter (a drive's colon, spaces, a '), read back by ffmpeg.
- `AudioMixTest`: auto-ducking in a video's sound mix (2026-12-18): off is the mix as before, on lowers the music under the voices.

## Depends on

`testsupport.helpers`, `config`, `store`, `util`, `videos`; ffmpeg.

## Used by

`testsupport.unit`.

## Tests

These are unit tests. Run them with `src/test/run.sh unit`; `testsupport.unit.UnitGroups` calls them. The code they test is in `src/main/java/pixelstudios/videos/`.
