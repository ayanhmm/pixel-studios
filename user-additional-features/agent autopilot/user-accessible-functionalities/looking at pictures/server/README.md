# Auto-pilot: looking at pictures

Auto-pilot's "Looking at pictures and videos" tool: shows a Catalog picture, or a moment of a built video, to a model that can see.

A folder taken away takes its tools with it: Auto-pilot isn't offered them, and Settings → Permissions lists the group under Not available.

## Classes

- `AutopilotPictureTools`: its tools (`AutopilotTools.Part`).

## Depends on

The add-on's `api`, `chat`, `tools` packages; the studio's `addons`, `config`, `store`, `util`.

## Used by

Nothing imports it: the studio loads it from `../addon.json`, and Auto-pilot (`tools.AutopilotToolOffering`) finds it as an `AutopilotTools.Part`.

## Tests

In the add-on's `test/`: `AutopilotRouteToolsTests.java`.
