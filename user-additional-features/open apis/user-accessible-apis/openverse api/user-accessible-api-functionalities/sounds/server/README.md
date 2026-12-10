# Openverse sounds: server

Search and save Openverse music and sounds. Two classes, so no layers of its own.

## Classes

- `OpenverseSoundsAddOn`: the entry: its routes (it gives Generate nothing: Generate makes pictures and videos).
- `OpenverseSounds`: searching, and saving a sound into Catalog → Audios.

## Depends on

The Openverse API folder, `openapis.api`, and the studio's `addons`, `catalog`, `http`, `store`, `store.dao`, `util`, `web`.

## Used by

The studio's add-on loader (named in `addon.json`).

## Tests

The open API groups of the running studio (`src/test/java/pixelstudios/web/`), and `open apis/test/OpenApiAloneChecks.java` (each folder can go on its own).
