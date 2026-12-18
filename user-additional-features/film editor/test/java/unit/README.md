# Unit tests: film editor

Call the add-on's classes directly, on an empty data folder. No studio is started.

## Classes

- `FilmValidationTest`: checking an edit list and a piece's place.
- `FilmDaoTest`: where its files are, and reading back what it wrote.
- `FilmServicesTest`: a project of its own from start to end, and what is refused.
- `FilmExportEqualiserTest`: a video's equaliser on the export's final sound, before the levelling (2026-12-18).

## Depends on

`filmeditor.validation`, `filmeditor.dao`, `filmeditor.service`, `filmeditor.export`; `testsupport.helpers`.

## Used by

The `unit` group (`testsupport.unit.UnitGroups`).

## Tests

These are the tests: `src/test/run.sh unit`.
