# Asking for the instructions

What the page and agents can ask to read.

## Classes

- `InstructionService`: the Global Instructions (all, or one project's), the Creation styles, the Guides.
- `InstructionKeys`: names of the saved and sent fields only `instructions` uses.

## Depends on

`http`. An `api` package may use only `util` and `http`; the `layout_guard` test checks this.

## Used by

`instructions.service`, `web`.

## Tests

API tests: `src/test/java/pixelstudios/web/instructions/` (groups `instructions`, `guides`).
