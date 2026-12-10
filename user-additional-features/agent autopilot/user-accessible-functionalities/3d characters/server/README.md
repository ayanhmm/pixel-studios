# Auto-pilot: 3d characters

Auto-pilot's "3D characters" tools: it lists the builder's parts, tries a body, and saves a 3D character (a page job, because the poster is drawn with WebGL).

A folder taken away takes its tools with it: Auto-pilot isn't offered them, and Settings → Permissions lists the group under Not available.

## Classes

- `ApCharacter3dTools`: its tools are all studio routes (`ApTools.RoutePart`).

## Depends on

The add-on's `api`, `tools` packages; the studio's `http`, `util`.

## Used by

Nothing imports it: the studio loads it from `../addon.json`, and Auto-pilot (`tools.ApToolOffering`) finds it as an `ApTools.Part`.

## Tests

In the add-on's `test/`: `AutopilotRouteTools.java`.
