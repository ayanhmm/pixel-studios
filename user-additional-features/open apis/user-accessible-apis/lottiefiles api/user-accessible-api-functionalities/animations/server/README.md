# LottieFiles animations: server

Search LottieFiles and save an animation. Three classes, so no layers of its own.

## Classes

- `LottieAddOn`: the entry: its routes, and what Generate fetches from it.
- `Lottie`: searching, checking and saving an animation into Catalog → Images.
- `LottieSettings`: its addresses in `resources/configs/addresses.json`.

## Depends on

`openapis.api`, and the studio's `addons`, `catalog`, `config`, `http`, `store`, `store.dao`, `util`, `web`.

## Used by

The studio's add-on loader (named in `addon.json`).

## Tests

The open API groups of the running studio (`src/test/java/pixelstudios/web/`), and `open apis/test/OpenApiAloneChecks.java` (each folder can go on its own).
