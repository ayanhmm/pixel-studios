# Auto-pilot: movements and movable parts

Auto-pilot's "Movements and movable parts" tools. Each is one studio route.

A folder taken away takes its tools with it: Auto-pilot isn't offered them, and Settings → Permissions lists the group under Not available.

## Classes

- `ApMovementTools`: its tools are all studio routes (`ApTools.RoutePart`).

## Depends on

The add-on's `tools` package.

## Used by

Nothing imports it: the studio loads it from `../addon.json`, and Auto-pilot (`tools.ApToolOffering`) finds it as an `ApTools.Part`.

## Tests

In the add-on's `test/`: `AutopilotRouteTools.java`.
