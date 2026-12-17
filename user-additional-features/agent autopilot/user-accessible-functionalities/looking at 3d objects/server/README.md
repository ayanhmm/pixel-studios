# Auto-pilot: looking at 3d objects

Auto-pilot's "Looking at 3D objects" tool: pictures of a 3D object from several sides (the 3D player's tools/look.mjs), shown in the chat and described by a model that sees. It only reads.

A folder taken away takes its tools with it: Auto-pilot isn't offered them, and Settings → Permissions lists the group under Not available.

## Classes

- `AutopilotLook3dTools`: its tools (`AutopilotTools.Part`).

## Depends on

The add-on's `api`, `tools` packages; the studio's `addons`, `ai`, `config`, `store`, `util`.

## Used by

Nothing imports it: the studio loads it from `../addon.json`, and Auto-pilot (`tools.AutopilotToolOffering`) finds it as an `AutopilotTools.Part`.

## Tests

In the add-on's `test/`: `AutopilotCatalog.java`.
