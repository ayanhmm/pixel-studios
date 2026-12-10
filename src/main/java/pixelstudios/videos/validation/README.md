# Checks of what is sent about videos

One validator per request.

## Classes

- `ProgressReportValidator`: whether a progress report makes sense.
- `VideoBodyValidator`: whether a new video, or an edit of one, can be kept.

## Depends on

`videos.api`, `videos`, `projects.validation`, `scenes`, `scenes.validation`, `catalog`, `addons`, `util`.

## Used by

`web.Api` and `videos.service`.

## Tests

`src/test/java/pixelstudios/web/builds/`.
