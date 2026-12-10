# Auto-pilot: sounds and music

Auto-pilot's "Sounds and music" tools: find and save sounds and music, make music beds and sound effects, set a project's sounds. Each is one studio route.

A folder taken away takes its tools with it: Auto-pilot isn't offered them, and Settings → Permissions lists the group under Not available.

## Classes

- `ApSoundTools`: its tools are all studio routes (`ApTools.RoutePart`).

## Depends on

The add-on's `tools` package.

## Used by

Nothing imports it: the studio loads it from `../addon.json`, and Auto-pilot (`tools.ApToolOffering`) finds it as an `ApTools.Part`.

## Tests

No test calls these tools by name; `test/AutopilotTests.java` checks how tools are offered and run.
