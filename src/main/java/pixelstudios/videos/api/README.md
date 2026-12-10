# What videos offer

The interfaces and request records of videos.

## Classes

- `VideoService`: make, change and remove videos.
- `ClipService`, `SceneService`, `ClipVideoService`: a video's list of clips, one scene, a scene's own video file.
- `ThumbnailService`, `CaptionService`, `CaptionLibraryService`: thumbnail, captioned version, caption and hashtag library.
- `BuildQueueService`: the build queue as the page sees it.
- `SceneRenderService`: making a scene and its voice on this Mac.
- `ClipViews`: a scene as the page is told about it, for code outside `videos`.
- `ProgressReport`: what the page says about a video it is getting ready to build.
- `VideoKeys`: names of the saved and sent fields only `videos` uses.

## Depends on

`http`, `util`. An `api` package may use only `util` and `http`; the `layout_guard` test checks this.

## Used by

`videos`, `videos.service`, `videos.validation`, `voices`, `web`. `voices` gets its `ClipViews` through `voices.VoicesNeeds`, which `app.Main` fills in.

## Tests

No tests of its own (interfaces and records). Covered by `src/test/java/pixelstudios/web/videos/` and `src/test/java/pixelstudios/web/builds/` and `src/test/java/pixelstudios/web/voices/`.
