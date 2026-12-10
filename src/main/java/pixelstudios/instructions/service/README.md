# Giving the instructions

Gives each list, together with the Markdown file agents read.

## Classes

- `InstructionServiceImpl`: carries out `InstructionService`.

## Depends on

`http`, `instructions`, `instructions.api`, `store`, `store.dao`, `util`.

## Used by

`app`. `app.Main` gives it to `web.InstructionRoutes`.

## Tests

API tests: `src/test/java/pixelstudios/web/instructions/` (groups `instructions`, `guides`).
