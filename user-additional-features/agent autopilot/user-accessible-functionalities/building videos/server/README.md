# Auto-pilot: building videos

Auto-pilot's "Building videos" tools: build a video (a page job; held back while its warnings say pictures are missing or a scene is left out, unless `anyway`), save a copy of a built video, render one scene, cancel a build.

A folder taken away takes its tools with it: Auto-pilot isn't offered them, and Settings → Permissions lists the group under Not available.

## Classes

- `ApBuildTools`: its tools are all studio routes (`ApTools.RoutePart`).

## Depends on

The add-on's `tools` package; the studio's `http`, `util`.

## Used by

Nothing imports it: the studio loads it from `../addon.json`, and Auto-pilot (`tools.ApToolOffering`) finds it as an `ApTools.Part`.

## Tests

In the add-on's `test/`: `AutopilotBuild.java`, `AutopilotLimits.java`.
