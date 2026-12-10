# Auto-pilot: writing video documents

Auto-pilot's "Writing and checking video documents" tools: have the writing model write a draft, check it, show it.

A folder taken away takes its tools with it: Auto-pilot isn't offered them, and Settings → Permissions lists the group under Not available.

## Classes

- `ApDraftTools`: its tools (`ApTools.Part`).

## Depends on

The add-on's `api`, `tools` packages; the studio's `addons`, `http`, `util`.

## Used by

Nothing imports it: the studio loads it from `../addon.json`, and Auto-pilot (`tools.ApToolOffering`) finds it as an `ApTools.Part`.

## Tests

In the add-on's `test/`: `AutopilotCatalog.java`, `AutopilotMaking.java`, `AutopilotRules.java`.
