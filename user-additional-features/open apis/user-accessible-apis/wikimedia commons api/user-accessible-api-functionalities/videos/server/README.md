# Wikimedia Commons videos: server

Search and save Commons videos. Two classes, so no layers of its own.

## Classes

- `CommonsVideosAddOn`: the entry: its routes, and what Generate fetches from it.
- `CommonsVideos`: saving a video into Catalog → Videos (POST /api/videos/commons).

## Depends on

The Commons API folder, `openapis.api`, and the studio's `addons`, `catalog`, `http`, `store`, `util`, `web`.

## Used by

The studio's add-on loader (named in `addon.json`).

## Tests

The open API groups of the running studio (`src/test/java/pixelstudios/web/`), and `open apis/test/OpenApiAloneChecks.java` (each folder can go on its own).
