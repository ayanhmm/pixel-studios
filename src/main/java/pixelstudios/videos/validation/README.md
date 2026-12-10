# Checks of what is sent about videos

One validator per request.

## Classes

- `ProgressReportValidator`: whether a progress report makes sense.
- `VideoBodyValidator`: whether a new video, or an edit of one, can be kept.
- `ClipEditValidator`: whether a change to a scene can be kept.
- `SfxTimesValidator`: whether the times sent for sounds, voice pieces and camera notes can be kept.

## Depends on

`videos.api`, `videos`, `projects.validation`, `scenes`, `scenes.validation`, `templates`, `voices`, `catalog`, `store`,
`addons`, `util`.

## Used by

`web.Api` and `videos.service`.

## Tests

`src/test/java/pixelstudios/web/builds/`.
