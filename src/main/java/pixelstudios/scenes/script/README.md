# The script follows the scenes

When a scene changes, its own lines in the video's script change with it. Notes, headings and other lines stay.

## Classes

- `SceneScript`: the way in: `before` a change, `follow` after it, `all` for every scene; remembers what was changed, so Undo gives the script back exactly.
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
