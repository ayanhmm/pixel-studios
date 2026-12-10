# Wikimedia Commons pictures: server

Search and save Commons pictures and SVG drawings. Two classes, so no layers of its own.

## Classes

- `CommonsPicturesAddOn`: the entry: its routes, and what Generate fetches from it.
- `CommonsPictures`: saving a picture into Catalog → Images (POST /api/commons/save), and Wikidata's names.

## Depends on

The Commons API folder, `openapis.api`, and the studio's `addons`, `catalog`, `http`, `store`, `store.dao`, `util`, `web`.

## Used by

The studio's add-on loader (named in `addon.json`).

## Tests

The open API groups of the running studio (`src/test/java/pixelstudios/web/`), and `open apis/test/OpenApiAloneChecks.java` (each folder can go on its own).
