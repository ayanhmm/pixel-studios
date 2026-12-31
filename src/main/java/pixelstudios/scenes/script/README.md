# The script and the scenes say the same

The scenes are the one source of truth: the script is worked out from them, and a script edited by hand changes them. Notes, headings and other lines stay.

## Classes

- `SceneScript`: the way in: `now` is the script to give out; `write` saves one edited by hand; `before` a change, `follow` after it, `all` for every scene; remembers what was changed, so Undo gives the script back exactly.
- `ScriptEdits`: what an edited script changes in the scenes (a plan; `videos.service.ScriptServiceImpl` does it).
- `SpokenEdit`: its spoken lines, as a scene's narration, lines and delivery.
- `BlockMatch`: which scene of the edited script is which of the one before.
- `SceneSaid`: what a script says about one scene.
- `ScriptText`: a script cut at its scene headings.
- `ScriptBlock`: one scene's lines: Visual, On-screen and VO.
- `ScriptWriter`: a script with headings, after scenes changed, came, went or moved.
- `PlainScript`: a script with no headings, where only the spoken words follow.

## Depends on

`store`, `util`.

## Used by

`bin.service`, `videos.service`, `voices`.

## Tests

Unit tests: `src/test/java/pixelstudios/scenes/script/`. API tests: `ScriptFollowsTests` in `src/test/java/pixelstudios/web/scenes/`.
