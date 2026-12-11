# Publishing: the work

The implementations of the interfaces in `api`.

## Classes

- `SignInHealthServiceImpl`: records and clears sign-in problems; checks every 6 hours.
- `UploadServiceImpl`: checks an upload can start, runs it in the background, saves what happened.
- `StatsServiceImpl`: asks each account's platform for the numbers.
- `ScheduleServiceImpl`: sets, cancels and sends scheduled posts.
- `PostRecordServiceImpl`: upload now, a video's own text and settings, forget a post.
- `AccountServiceImpl`: test, remove, rename; which projects an account is linked to.

## Depends on

`api`, `channel`, `validation`, and the studio's `addons`, `connections`, `http`, `store`, `util`, `videos`, `videos.api`.

## Used by

The root package (makes them); `web` and the platform folders through the interfaces in `api`.

## Tests

`publishing/test/java/unit/`; uploads, stats and schedules: `src/test/java/pixelstudios/web/publishing/` (through the running studio).
