# What the queues offer

The waiting lines of work, one per connection (2026-12-29), as interfaces.

## Classes

- `QueueService`: putting a job in its line, the listing (`GET /api/queues`), pausing a line, and a job's Move to front, Skip and Try again.
- `QueueWork`: one kind of work done from a line; a feature registers its own (`ai` does card pictures). The queues know nothing of what a job makes.
- `QueueKeys`: the fields of a job and of a line, as saved and as the page gets them.

## Depends on

`http`. An `api` package may use only `util` and `http`; the `layout_guard` test checks this.

## Used by

`ai`, `ai.service`, `app`, `queues`, `web`.

## Tests

`src/test/java/pixelstudios/web/catalog/` (`QueueTests`).
