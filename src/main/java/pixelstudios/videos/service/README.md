# What is done with a video

Making, changing and removing videos, behind the interface in `videos.api`.

## Classes

- `VideoServiceImpl`: a new video, an edit of one, and deleting one into Recently deleted.

## Depends on

`videos`, `videos.api`, `videos.validation`, `scenes`, `store`, `store.dao`, `addons`, `http`, `util`.

## Used by

`web.ReelRoutes` (through `videos.api.VideoService`); `app.Main` connects the two.

## Tests

`src/test/java/pixelstudios/web/`: the groups that make, edit and delete videos.
