# What videos offer

The interfaces and request records of videos.

## Classes

- `VideoService`: make, change and remove videos.
- `ClipService`, `SceneService`, `ClipVideoService`: a video's list of clips, one scene, a scene's own video file.
- `VideoWarningService`: a video's warnings.
- `ThumbnailService`, `CaptionService`, `CaptionLibraryService`: thumbnail, captioned version, caption and hashtag library.
- `BuildQueueService`: the build queue as the page sees it.
- `FinishedCheckService`: checks of the compiled video that need no model, and pictures of it.
- `SceneRenderService`: making a scene and its voice on this Mac.
- `ProgressReport`: what the page says about a video it is getting ready to build.
- `VideoFiles`: where a video's folder, scenes, downloads and posts are on disk, for other features.
- `VideoKeys`: names of the saved and sent fields only `videos` uses.

## Depends on

`http`, `util`. An `api` package may use only `util` and `http`; the `layout_guard` test checks this.

## Used by

`app`, `bin.service`, `projects`, `projects.service`, `videos`, `videos.service`, `videos.validation`, `web`. Add-ons: `addons.filmeditor`, `addons.publishing`.

## Tests

No tests of its own (interfaces and records). Covered by `src/test/java/pixelstudios/web/videos/` and `src/test/java/pixelstudios/web/builds/` and `src/test/java/pixelstudios/web/voices/`.
