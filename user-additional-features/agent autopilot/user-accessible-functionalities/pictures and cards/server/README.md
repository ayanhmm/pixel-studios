# Auto-pilot: pictures and cards

Auto-pilot's "Pictures and cards" tools: tidy Catalog pictures, find open-licence ones, set cards of videos and projects. Each is one studio route.

A folder taken away takes its tools with it: Auto-pilot isn't offered them, and Settings → Permissions lists the group under Not available.

## Classes

- `AutopilotImageTools`: its tools are all studio routes (`AutopilotTools.RoutePart`).
  (2026-12-29) `remove_background` takes `clean`, and `clean_cutout` cleans an earlier cut-out up, or puts it back uncleaned.

## Depends on

The add-on's `tools` package.

## Used by

Nothing imports it: the studio loads it from `../addon.json`, and Auto-pilot (`tools.AutopilotToolOffering`) finds it as an `AutopilotTools.Part`.

## Tests

No test calls these tools by name; `test/AutopilotTests.java` checks how tools are offered and run.
