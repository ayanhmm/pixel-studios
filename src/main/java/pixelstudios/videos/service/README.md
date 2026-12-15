# What is done with a video

The work behind the routes about videos.

## Classes

- `VideoServiceImpl`: a new video, an edit, deleting into Recently deleted.
- `ClipServiceImpl`: adding and ordering clips, sound times, building, showing files.
- `SceneServiceImpl`: editing, deleting and duplicating one scene.
- `ClipVideoServiceImpl`: waiting for, uploading and re-reading a scene's video.
- `VideoWarningServiceImpl`: a video's warnings (`VideoWarnings`).
- `ThumbnailServiceImpl`, `CaptionServiceImpl`, `CaptionLibraryServiceImpl`: thumbnail, captioned version, caption library.
- `BuildQueueServiceImpl`: listing and cancelling builds.
- `FinishedCheckServiceImpl`: the compiled video's checks and pictures.
- `SceneRenderServiceImpl`: makes a scene and its voice on this Mac.

## Depends on

`addons`, `catalog`, `config`, `http`, `scenes`, `store`, `store.dao`, `templates`, `util`, `videos`, `videos.api`, `videos.validation`, `voices`.

## Used by

`app`. `app.Main` connects them to the routes in `web`, which use the interfaces in `videos.api`.

## Tests

No unit tests of its own. API tests: `src/test/java/pixelstudios/web/videos/` and `src/test/java/pixelstudios/web/builds/`.
