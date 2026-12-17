# Auto-pilot: reviews

Auto-pilot's "Reviews" tools: read the owner's review comments, mark a fixed one as picked by the agent, comment. It never resolves one.

A folder taken away takes its tools with it: Auto-pilot isn't offered them, and Settings → Permissions lists the group under Not available.

## Classes

- `AutopilotReviewTools`: its tools are all studio routes (`AutopilotTools.RoutePart`).

## Depends on

The add-on's `api`, `tools` packages; the studio's `http`, `util`.

## Used by

Nothing imports it: the studio loads it from `../addon.json`, and Auto-pilot (`tools.AutopilotToolOffering`) finds it as an `AutopilotTools.Part`.

## Tests

In the add-on's `test/`: `AutopilotRules.java`.
