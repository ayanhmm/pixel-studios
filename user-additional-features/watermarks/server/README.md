# Watermarks: server

The owner's own watermarks: made, sorted into folders, and stamped on at Build.

## Classes

- `WatermarksAddOn`: the add-on's entry: its routes, and what the studio asks of it (the build filter, the folders, a downloaded picture).

## Depends on

`api`, `service`, `web`, and the studio's `addons`, `http`.

## Used by

The studio's add-on loader (named in `addon.json`).

## Tests

`src/test/java/pixelstudios/web/publishing/BrandTests.java` and the `watermarks_addon` group.
