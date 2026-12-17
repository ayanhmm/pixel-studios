# Auto-pilot: reading the guides

Auto-pilot's "Reading the guides" tools: list the guides, read one, or ask a reading model a question about them. Changes nothing.

A folder taken away takes its tools with it: Auto-pilot isn't offered them, and Settings → Permissions lists the group under Not available.

## Classes

- `AutopilotGuideTools`: its tools (`AutopilotTools.Part`).

## Depends on

The add-on's `api`, `tools` packages; the studio's `addons`, `util`.

## Used by

Nothing imports it: the studio loads it from `../addon.json`, and Auto-pilot (`tools.AutopilotToolOffering`) finds it as an `AutopilotTools.Part`.

## Tests

In the add-on's `test/`: `AutopilotRouteToolsTests.java`.
