# Auto-pilot: movements and movable parts

Auto-pilot's "Movements and movable parts" tools. Each is one studio route.

A folder taken away takes its tools with it: Auto-pilot isn't offered them, and Settings → Permissions lists the group under Not available.

## Classes

- `AutopilotMovementTools`: its tools are all studio routes (`AutopilotTools.RoutePart`).

## Depends on

The add-on's `tools` package.

## Used by

Nothing imports it: the studio loads it from `../addon.json`, and Auto-pilot (`tools.AutopilotToolOffering`) finds it as an `AutopilotTools.Part`.

## Tests

In the add-on's `test/`: `AutopilotRouteToolsTests.java`.
