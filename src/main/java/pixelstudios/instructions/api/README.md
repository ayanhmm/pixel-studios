# Asking for User's instructions

What the page and agents can ask to read.

## Classes

- `InstructionService`: the Global Instructions (all, or one project's), the Creation styles, the Guides.

## Depends on

Only `util` and `http` (the layout guard test checks this).

## Used by

`instructions.service` (which does the work), `web.InstructionRoutes` and `app.Main`.

## Tests

Through the API, in `src/test/java/pixelstudios/web/`.
