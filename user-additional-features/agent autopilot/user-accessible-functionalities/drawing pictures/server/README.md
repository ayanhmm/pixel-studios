# Auto-pilot: drawing pictures

Auto-pilot's "Drawing pictures" tools: read, draw, change and crop SVG pictures and their variants, and put one together from the drawing desk's shapes. Each is one studio route.

A folder taken away takes its tools with it: Auto-pilot isn't offered them, and Settings → Permissions lists the group under Not available.

## Classes

- `ApDrawingTools`: its tools are all studio routes (`ApTools.RoutePart`).

## Depends on

The add-on's `tools` package.

## Used by

Nothing imports it: the studio loads it from `../addon.json`, and Auto-pilot (`tools.ApToolOffering`) finds it as an `ApTools.Part`.

## Tests

In the add-on's `test/`: `AutopilotCatalog.java`, `AutopilotRouteTools.java`.
