# Checks of what is sent about videos

Checks each request about a video before anything is changed.

## Classes

- `VideoBodyValidator`: a new video, or an edit of one.
- `ClipEditValidator`: a change to a scene.
- `SfxTimesValidator`: the times sent for sounds, voice pieces and camera notes.
- `ProgressReportValidator`: whether a progress report makes sense.
- `VideoTextValidator`: a video's title and script (also used by `imports`).

## Depends on

`addons`, `catalog`, `scenes`, `scenes.validation`, `store`, `templates`, `util`, `videos`, `videos.api`, `voices`.

## Used by

`imports`, `imports.service`, `videos.service`, `web`.

## Tests

Unit tests: `src/test/java/pixelstudios/videos/validation/`. API tests: `src/test/java/pixelstudios/web/videos/` and `src/test/java/pixelstudios/web/builds/`.
