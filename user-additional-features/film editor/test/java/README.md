# Tests: film editor

The tests of the add-on that run against a studio. The fast ones that call its classes directly are in `unit/`.

## Classes

- `FilmEditorGroups`: registers this folder's groups.
- `FilmEditorTests`: group `film_editor`.
- `FilmEditorLaterChecks`: part of `film_editor`: Compile again, a changed or new scene, captions, backup and Recently deleted.
- `FilmEditorOwnChecks`: part of `film_editor`: its own projects, of any files from the Mac.
- `FilmEditorReviewTests`: group `film_editor_review`.
- `FilmEditorFrameChecks`: part of `film_editor_review`: a picture on the frame, saved versions, a voice piece's words.
- `FilmEditorTracksTests`: group `film_editor_tracks`.
- `FilmEditorEditTests`: groups `film_freeze_frame`, `film_square_corners`, `film_remade_scene`, `film_stills`.

## Depends on

`testsupport.helpers`.

## Used by

The test runner (`testsupport.runner.Registry`).

## Tests

These are the tests: `src/test/run.sh <group>`.
