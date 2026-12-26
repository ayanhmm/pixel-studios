# Auto-pilot: 3d props and movements

Auto-pilot's "3D props and movements" tools: it lists and keeps prop recipes, and makes 3D props and movements (page jobs, because they need three.js).

A folder taken away takes its tools with it: Auto-pilot isn't offered them, and Settings → Permissions lists the group under Not available.

## Classes

- `AutopilotProp3dTools`: its tools (`AutopilotTools.Part`), also `put_pictures_on_3d` (a page job, `pictures3d`; the 3D player's `putPictures` does it).

## Depends on

The add-on's `api`, `tools` packages; the studio's `addons`, `config`, `http`, `store`, `util`.

## Used by

Nothing imports it: the studio loads it from `../addon.json`, and Auto-pilot (`tools.AutopilotToolOffering`) finds it as an `AutopilotTools.Part`.

## Tests

In the add-on's `test/`: `AutopilotCatalog.java`.
