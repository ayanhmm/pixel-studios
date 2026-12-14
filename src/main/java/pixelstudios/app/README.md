# Starting the studio

Starts the program, connects the parts to each other, and runs the folder watcher. Requests are answered in `web`.

## Classes

- `Main`: the entry point; gives each route its service, loads data, starts the web server.
- `FeatureWiring`: connects each feature's `api` to the feature, for what others ask about its files (first thing at start; the unit tests use it too).
- `StartUp`: reads everything in `user-data/` when the studio starts.
- `Watcher`: every 2 seconds, while a clip is waiting, takes new videos from the watched download folders and gives them to that clip.

## Depends on

`addons`, `ai`, `ai.api`, `ai.service`, `bin.service`, `catalog`, `catalog.api`, `catalog.service`, `config`, `connections`, `connections.api`, `connections.service`, `http`, `imports.service`, `instructions`, `instructions.service`, `projects`, `projects.api`, `projects.service`, `store`, `store.backup`, `store.backup.service`, `store.dao`, `templates`, `templates.service`, `util`, `videos`, `videos.api`, `videos.service`, `voices`, `web`.

## Used by

No other package imports it.

## Tests

No unit tests of its own. Every API test starts the studio through it; see `src/test/java/pixelstudios/web/basics/` (`StartTests`) and `src/test/java/pixelstudios/web/videos/` (`WatcherTests`).
