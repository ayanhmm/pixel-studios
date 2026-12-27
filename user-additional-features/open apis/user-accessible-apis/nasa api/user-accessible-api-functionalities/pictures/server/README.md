# NASA pictures: server

Search and save NASA's pictures. Two classes, so no layers of its own.

## Classes

- `NasaPicturesAddOn`: the entry: its routes, and what Generate fetches from it.
- `NasaPictures`: saving a picture into Catalog → Images (POST /api/nasa/pictures/save), from the smallest copy that still fills a screen.

## Depends on

The NASA API folder, `openapis.api`, and the studio's `addons`, `catalog`, `http`, `store`, `util`, `web`.

## Used by

The studio's add-on loader (named in `addon.json`).

## Tests

The group `nasa` (`src/test/java/pixelstudios/web/catalog/NasaTests.java`).
