# Auto-pilot: models on this mac

Auto-pilot's "Models on this Mac" tools: start, stop, check and score with the models on this Mac. Each is one studio route.

A folder taken away takes its tools with it: Auto-pilot isn't offered them, and Settings → Permissions lists the group under Not available.

## Classes

- `AutopilotLocalModelTools`: its tools are all studio routes (`AutopilotTools.RoutePart`).

## Depends on

The add-on's `tools` package.

## Used by

Nothing imports it: the studio loads it from `../addon.json`, and Auto-pilot (`tools.AutopilotToolOffering`) finds it as an `AutopilotTools.Part`.

## Tests

In the add-on's `test/`: `AutopilotCatalog.java`.
