# Watermarks: the work

Changing watermarks and stamping them on.

## Classes

- `WatermarkServiceImpl`: saving a watermark, its picture, waiting for one from a site, deleting.
- `WatermarkFolderServiceImpl`: adding, renaming and removing folders.
- `Stamp`: stamping them on at Build: shapes, places, the ffmpeg filter.

## Depends on

`api`, `validation`, `dao`, and the studio's `catalog`, `config`, `http`, `store`, `util`, `videos`.

## Used by

The root package; `web` through `api`.

## Tests

`watermarks/test/java/unit/`; stamping: `src/test/java/pixelstudios/web/publishing/BrandTests.java` and the `watermarks_addon` group.
