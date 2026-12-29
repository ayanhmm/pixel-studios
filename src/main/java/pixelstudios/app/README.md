# Starting the studio

Starts the program, connects the parts to each other, and runs the folder watcher. Requests are answered in `web`.

## Classes

- `Main`: the entry point: the start-up steps below, in order, then the address it runs at.
- `RouteWiring`: gives each group of routes its services, each made at its first request (`Lazy.proxy`), and sets the hooks lower packages ask through.
- `RequiredTools`: stops the studio, saying how to install them, when ffmpeg or ffprobe is missing; and names the parts an ffmpeg was built without (`drawtext`, `rubberband`, `libwebp`) without stopping, since the rest of the studio works.
- `OneTimeFixes`: puts old saved data right as the studio starts (each step changes data an older version wrote, once), so old projects keep working.
- `BackgroundJobs`: loads the libraries and starts the clocks, the watcher and the build queue; a tool on its own loads only what it uses.
  It also registers the card pictures' work with the waiting lines (`queues`) and starts their workers after the build queue (2026-12-29).
- `WebServer`: the web server on 127.0.0.1 (a pool for reading, one for changes).
- `FeatureWiring`: connects each feature's `api` to the feature, for what others ask about its files (first thing at start; the unit tests use it too).
- `StartUp`: reads everything in `user-data/` when the studio starts.
- `Watcher`: every 2 seconds, while a clip is waiting, takes new videos from the watched download folders and gives them to that clip. A file counts as finished once it has kept the same size for two looks in a row, so one that pauses mid-download isn't taken half-written.

## Depends on

`addons`, `ai`, `ai.api`, `ai.service`, `bin.api`, `bin.service`, `catalog`, `catalog.api`, `catalog.service`, `config`, `connections`, `connections.api`, `connections.service`, `http`, `imports.api`, `imports.service`, `instructions`, `instructions.api`, `instructions.service`, `projects`, `projects.api`, `projects.service`, `store`, `store.backup`, `store.backup.api`, `store.backup.service`, `store.dao`, `templates`, `templates.api`, `templates.service`, `util`, `videos`, `videos.api`, `videos.service`, `voices`, `web`.

## Used by

No other package imports it.

## Tests

No unit tests of its own. Every API test starts the studio through it; see `src/test/java/pixelstudios/web/basics/` (`StartTests`) and `src/test/java/pixelstudios/web/videos/` (`WatcherTests`).
