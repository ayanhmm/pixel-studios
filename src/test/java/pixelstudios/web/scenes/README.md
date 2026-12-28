# API tests: scenes

Tests scenes and what is drawn in them.

## Classes

- `ScenesGroups`: registers this folder's groups.
- `ScenesTests`: group `scenes`.
- `CaptionWordsTests`: group `caption_words`: captions of a scene's own set its narration and voice aside, and give them back.
- `ScriptFollowsTests`: group `script_follows`: a changed scene changes its lines in the script.
- `SceneDetailTests`: groups `desk_edit`, `carry`, `camera_when`, `scene_elements`, `element_carry`.
- `ElementsComponentsTests`, `KeysActionsTests`, `MoveSfxTests`: groups `elements_components`, `keys_actions`, `move_sfx_elements`.
- `FacesTests`, `MovingFacesTests`, `TurnAxisTests`: groups `faces`, `moving_faces`, `turn_axis`.
- `OwnOnlyTests`: groups `own_only`, `off_screen`, `cast_hide`.
- `SceneSfxTests`: group `scene_sfx`.
- `LastingSfxTests`: group `lasting_sfx` (2026-12-28): timed sounds that last (`secs`), loop and start partway (`skip`), refused when wrong, heard at the right moments in a built video.
- `RestartTests`: groups `damaged_scene`, `faces_migrate` (they restart their own studio).

## Depends on

`testsupport.helpers`, `web.catalog`.

## Used by

`testsupport.runner`.

## Tests

These are API tests. Run one group with `src/test/run.sh <group>`.
