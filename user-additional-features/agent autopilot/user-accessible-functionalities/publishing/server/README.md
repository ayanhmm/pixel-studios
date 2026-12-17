# Auto-pilot: publishing

Auto-pilot's "Publishing to Instagram and YouTube" tools (set to never unless the owner changes it). Each is one studio route.

A folder taken away takes its tools with it: Auto-pilot isn't offered them, and Settings → Permissions lists the group under Not available.

## Classes

- `AutopilotPublishTools`: its tools are all studio routes (`AutopilotTools.RoutePart`).

## Depends on

The add-on's `tools` package.

## Used by

Nothing imports it: the studio loads it from `../addon.json`, and Auto-pilot (`tools.AutopilotToolOffering`) finds it as an `AutopilotTools.Part`.

## Tests

No test calls these tools by name; `test/AutopilotTests.java` checks how tools are offered and run.
