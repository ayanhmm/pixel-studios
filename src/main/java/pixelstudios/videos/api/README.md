# What the videos package offers to others

Interfaces and request records of videos.

## Classes

- `ClipViews`: a scene as the page is told about it.
- `VideoService`: making, changing and removing videos.
- `ProgressReport`: what the page says about a video it is getting ready to build.

## Depends on

Only `util` and `http` (the layout guard test checks this).

## Used by

`voices` (through `VoicesNeeds`), `videos.validation`, `videos.service` and `web`.

## Tests

`src/test/java/pixelstudios/web/voices/` and `src/test/java/pixelstudios/web/builds/`.
