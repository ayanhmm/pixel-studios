# What is done with a video

The work behind the routes about videos, behind the interfaces in `videos.api`.

## Classes

- `VideoServiceImpl`: a new video, an edit of one, and deleting one into Recently deleted.
- `ClipServiceImpl`: adding and ordering clips, sound times, building, showing the files.
- `SceneServiceImpl`: editing, deleting and duplicating one scene.
- `ClipVideoServiceImpl`: waiting for, uploading, importing and re-reading a scene's video.
- `ThumbnailServiceImpl`, `CaptionServiceImpl`: a video's thumbnail, and its captioned version.
- `BuildQueueServiceImpl`: listing and cancelling builds (the queue is `videos.Builds`).
- `SceneRenderServiceImpl`: a scene made on this Mac (`videos.SceneRenderer`) and its voice (`voices`).
- `CaptionLibraryServiceImpl`: saving and deleting captions and hashtag sets.

## Depends on

`videos`, `videos.api`, `videos.validation`, `scenes`, `templates`, `voices`, `catalog`, `store`, `store.dao`, `config`,
`addons`, `http`, `util`.

## Used by

The routes about videos in `web` (through the interfaces in `videos.api`); `app.Main` connects them.

## Tests

`src/test/java/pixelstudios/web/`: the groups that make, edit and delete videos.
