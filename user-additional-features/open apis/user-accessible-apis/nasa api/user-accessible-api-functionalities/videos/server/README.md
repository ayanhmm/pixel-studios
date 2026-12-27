# NASA videos: server

Search NASA's videos, say how big each is, and save them. Three classes, so no layers of its own.

## Classes

- `NasaVideosAddOn`: the entry: its routes, and what Generate fetches from it.
- `NasaVideoFiles`: the copies NASA keeps of a video (mobile, small, medium, large, the original), how big each is and which one a quality needs (GET /api/nasa/videos/sizes).
- `NasaVideos`: saving a video into Catalog → Videos (POST /api/nasa/videos/save). One that is too big is refused by its size, before it is downloaded.

## Depends on

The NASA API folder, `openapis.api`, and the studio's `addons`, `catalog`, `http`, `store`, `util`, `web`.

## Used by

The studio's add-on loader (named in `addon.json`).

## Tests

The group `nasa` (`src/test/java/pixelstudios/web/catalog/NasaTests.java`).
