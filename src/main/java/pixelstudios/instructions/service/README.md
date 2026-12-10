# Giving User's instructions

The lists, each with the Markdown file agents read.

## Classes

- `InstructionServiceImpl`: carries out each request of `InstructionService`.

## Depends on

`instructions`, `instructions.api`, `store`, `store.dao`, `http`, `util`.

## Used by

`app.Main` (which gives it to `web.InstructionRoutes`).

## Tests

Through the API, in `src/test/java/pixelstudios/web/`.
