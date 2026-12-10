# What the videos package offers to others

Interfaces and request records of videos.

## Classes

- `ClipViews`: a scene as the page is told about it.
- `VideoService`: making, changing and removing videos.
- `ClipService`: a video's list of clips (add, order, sound times, build, reveal, mark as posted).
- `SceneService`: one scene (find, edit, delete, duplicate).
- `ClipVideoService`: a scene's own video file.
- `ThumbnailService`, `CaptionService`: a video's thumbnail, and its captioned version.
- `BuildQueueService`: the build queue as the page sees it.
- `SceneRenderService`: making a scene and its voice on this Mac.
- `ProgressReport`: what the page says about a video it is getting ready to build.
- `CaptionLibraryService`: the caption and hashtag library.

## Depends on

Only `util` and `http` (the layout guard test checks this).

## Used by

`voices` (through `VoicesNeeds`), `videos.validation`, `videos.service` and `web`.

## Tests

`src/test/java/pixelstudios/web/voices/` and `src/test/java/pixelstudios/web/builds/`.
