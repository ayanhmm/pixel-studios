# Auto-pilot: changing instructions

Auto-pilot's tools that add or change the owner's instructions, Creation style cards and guides. Each is one studio route.

A folder taken away takes its tools with it: Auto-pilot isn't offered them, and Settings → Permissions lists the group under Not available.

## Classes

- `AutopilotInstructionTools`: its tools are all studio routes (`AutopilotTools.RoutePart`).

## Depends on

The add-on's `tools` package.

## Used by

Nothing imports it: the studio loads it from `../addon.json`, and Auto-pilot (`tools.AutopilotToolOffering`) finds it as an `AutopilotTools.Part`.

## Tests

No test calls these tools by name; `test/AutopilotTests.java` checks how tools are offered and run.
