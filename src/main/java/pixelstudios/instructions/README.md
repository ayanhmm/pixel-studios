# What an AI is told

The owner's own instructions for AI agents: rules, styles and how-to guides, kept as cards.

## Classes

- `Instructions`: Global Instructions, extra rules that can be turned on or off.
- `Styles`: Creation styles, ways of making things that a project picks from.
- `Guides`: how-to knowledge agents read when a task needs it.

## Depends on

`catalog`, `store`, `util`.

## Used by

`app`, `bin.service`, `imports`, `instructions.service`, `scenes`, `scenes.validation`, `web`. Add-ons: `addons.autopilot`.

## Tests

No unit tests of its own. API tests: `src/test/java/pixelstudios/web/instructions/` (groups `instructions`, `guides`).

Lists are asked for through `api/` and given by `service/`. Changing their cards goes through `catalog.api.CardLibraryService`.
