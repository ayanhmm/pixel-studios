# API tests: builds

Tests building videos and the build queue.

## Classes

- `CardMusicTests`: the music of the scenes' Audio cards, measured in compiled videos.
- `BuildsGroups`: registers this folder's groups.
- `BuildsTests`: groups `failed_builds`, `queue`.
- `CompileTests`: groups `compile_stall`, `compile_stuck`.
- `OverlapsCropTests`: group `overlaps_crop`.
- `RequeuedBuildTests`: group `cancel_requeued_build`.
- `RotatedVideoTests`: group `rotated_video_crop`.
- `FinishedChecksTests`: group `finished_checks`.

## Depends on

`testsupport.helpers`.

## Used by

`testsupport.runner`.

## Tests

These are API tests. Run one group with `src/test/run.sh <group>`.
