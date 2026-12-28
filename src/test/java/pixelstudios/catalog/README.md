# Unit tests: the Catalog

Tests the Catalog's classes directly, with no running studio.

## Classes

- `SoundTriggersTest`: sound effects' trigger words in English and Hindi, and the effects a scene's spoken words suggest (2026-12-11).
- `AccuracyTest`: one accuracy value from an item's scores (the average, or a formula), the minimum a search asks for, and source tags in general names (2026-12-17).
- `MediaFindTest`: the words cases of `search-cases.json` and what a picture or sound says, read as the page reads them; the search's checks of its inputs (2026-12-28).
- `ImageWarningsTest`: a picture's warnings (rigged with no eyes, one eye, no mouth or head, a variant missing parts, a missing file; 3D models skipped) and the Catalog search's Sort (2026-12-18).

Sub-packages: `validation` (the Catalog's checks).

## Depends on

`catalog`, `store`, `testsupport.helpers`, `util`.

## Used by

`testsupport.unit`.

## Tests

These are unit tests. Run them with `src/test/run.sh unit`; `testsupport.unit.UnitGroups` calls them. The code they test is in `src/main/java/pixelstudios/catalog/`.
