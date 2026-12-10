# Watermarks: saved files

Writes the saved watermarks (`user-data/branding/watermarks/`) and the folder list. The studio's `catalog.Brand` says where they are, since it loads them with or without this add-on.

## Classes

- `WatermarkDao`: save a watermark, save the folders, move one to Recently deleted.

## Depends on

`api`, and the studio's `catalog`, `store`, `util`.

## Used by

`service`.

## Tests

`watermarks/test/java/unit/` (`WatermarkServicesTest`).
