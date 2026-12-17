# A request and its answer

The two simple objects every route works with, and a way for the studio to call its own routes.

## Classes

- `Request`: one request (method, path, JSON body, uploaded file, query).
- `Response`: the answer: a status and a body sent back as JSON.
- `Internal`: calls a route from inside the studio, so the work is checked and saved like a request from the page.

## Depends on

`util`.

## Used by

`addons`, `ai`, `ai.api`, `ai.service`, `app`, `bin.api`, `bin.service`, `catalog.api`, `catalog.service`, `connections.api`, `connections.service`, `imports`, `imports.api`, `imports.service`, `imports.validation`, `instructions.api`, `instructions.service`, `projects.api`, `projects.service`, `store.backup`, `store.backup.api`, `store.backup.service`, `templates.api`, `templates.service`, `videos`, `videos.api`, `videos.service`, `voices`, `web`. Many of the add-ons (`pixelstudios.addons.<name>`, in `user-additional-features/`).

## Tests

No tests of its own. Every API test goes through it; see also `src/test/java/pixelstudios/web/basics/` (`WebSafetyTests`).

This package is at the bottom: it may use only `util` and `config`.
