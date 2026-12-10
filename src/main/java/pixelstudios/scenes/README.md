# A scene and what is drawn in it

A scene is one clip of a video. This package knows what a scene made by the studio needs, and what is in it.

## Classes

- `Scenes`: a scene's words, prompt, pictures and other settings.
- `SceneElementFields`: the elements of a project, video or scene.
- `Overlaps`: estimates where characters end up and which of them overlap.

## Depends on

`catalog`, `config`, `instructions`, `store`, `templates`, `util`, `voices`.

## Used by

`imports`, `projects.service`, `projects.validation`, `scenes.validation`, `videos`, `videos.service`, `videos.validation`, `web`. Add-ons: `addons.autopilot`, `addons.voicestudio`.

## Tests

No unit tests of its own. API tests: `src/test/java/pixelstudios/web/scenes/`.
