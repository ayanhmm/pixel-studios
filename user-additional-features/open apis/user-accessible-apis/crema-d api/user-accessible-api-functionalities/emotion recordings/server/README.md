# CREMA-D emotion recordings: server

Search CREMA-D by emotion and save a recording. Two classes, so no layers of its own.

## Classes

- `CremaDEmotionsAddOn`: the entry: its routes.
- `CremaDEmotions`: searching (the clearest first, by the listeners' rating), and saving a recording into Catalog → Audios with its licence and credit.

## Depends on

`openapis.api`, and the studio's `addons`, `catalog`, `config`, `http`, `store`, `store.dao`, `util`, `web`. The addresses are in the CREMA-D API folder's `resources/configs/addresses.json`.

## Used by

The studio's add-on loader (named in `addon.json`).

## Tests

The `cremad` group of the running studio (`src/test/java/pixelstudios/web/catalog/CremaDTests.java`).
