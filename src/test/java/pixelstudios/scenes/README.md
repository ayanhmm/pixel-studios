# Unit tests: scenes

Tests the scene classes directly, with no running studio.

## Classes

- `TimeMarksTest`: a scene's named marks (`time_marks`, checked and saved in order), their `mark:<name>:<n>` moments (taken wherever a sound's moment is) and a sound's rhythm (`rhythm` on its record) (2026-12-30).

Sub-packages: `script` (a scene's script lines).

## Depends on

`scenes`, `catalog`, `testsupport.helpers`, `util`.

## Used by

`testsupport.unit`.

## Tests

These are unit tests. Run them with `src/test/run.sh unit`; `testsupport.unit.UnitGroups` calls them. The code they test is in `src/main/java/pixelstudios/scenes/` and `src/main/java/pixelstudios/catalog/`.
- `VideoDefaultsTest` (2027-01-02): video-defaults.json has every setting of a video with its old default, each passes a video's own check, a wrong one keeps its built-in value, and the page reads the same list.
