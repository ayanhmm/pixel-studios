# Auto-pilot: deleting

Auto-pilot's "Deleting" tools: videos, scenes, cards, pictures and the rest. They go to Recently deleted, never away for good.

A folder taken away takes its tools with it: Auto-pilot isn't offered them, and Settings → Permissions lists the group under Not available.

## Classes

- `AutopilotDeleteTools`: its tools are all studio routes (`AutopilotTools.RoutePart`).

## Depends on

The add-on's `tools` package; the studio's `http`, `util`.

## Used by

Nothing imports it: the studio loads it from `../addon.json`, and Auto-pilot (`tools.AutopilotToolOffering`) finds it as an `AutopilotTools.Part`.

## Tests

In the add-on's `test/`: `AutopilotBuild.java`, `AutopilotMissingGroupTests.java`, `AutopilotRouteToolsTests.java`.
