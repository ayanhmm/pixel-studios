# Auto-pilot: creating videos and projects

Auto-pilot's "Creating and changing videos and projects" tools: new videos and projects from drafts, and importing a draft into a video. A draft with problems is refused unless the owner allows it as it is.

A folder taken away takes its tools with it: Auto-pilot isn't offered them, and Settings → Permissions lists the group under Not available.

## Classes

- `AutopilotCreateTools`: its tools (`AutopilotTools.Part`).

## Depends on

The add-on's `api`, `tools` packages; the studio's `addons`, `http`, `util`.

## Used by

Nothing imports it: the studio loads it from `../addon.json`, and Auto-pilot (`tools.AutopilotToolOffering`) finds it as an `AutopilotTools.Part`.

## Tests

In the add-on's `test/`: `AutopilotBuild.java`, `AutopilotCatalog.java`, `AutopilotRules.java`.
