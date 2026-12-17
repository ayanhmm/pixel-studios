# A request and its answer

The two simple objects every route works with, the shape of a group of routes, and a way for the studio to call its own routes.

## Classes

- `Request`: one request (method, path, JSON body, uploaded file, query).
- `Response`: the answer: a status and a body sent back as JSON.
- `Routes`: one group of routes, answering a request or null; `Routes.first` asks an ordered list (the studio's route tables are such lists).
- `Internal`: calls a route from inside the studio, so the work is checked and saved like a request from the page.

## Depends on

`util`.

## Used by

`addons`, `ai`, `ai.api`, `ai.service`, `app`, `bin.api`, `bin.service`, `catalog.api`, `catalog.service`, `connections.api`, `connections.service`, `imports`, `imports.api`, `imports.service`, `imports.validation`, `instructions.api`, `instructions.service`, `projects.api`, `projects.service`, `store.backup`, `store.backup.api`, `store.backup.service`, `templates.api`, `templates.service`, `videos`, `videos.api`, `videos.service`, `voices`, `web`. Many of the add-ons (`pixelstudios.addons.<name>`, in `user-additional-features/`).

## Tests

`RoutesTest` (in `src/test/java/pixelstudios/http/`, `src/test/run.sh unit`) checks the route tables. Every API test goes through it; see also `src/test/java/pixelstudios/web/basics/` (`WebSafetyTests`).

This package is at the bottom: it may use only `util` and `config`.
