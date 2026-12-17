# Unit tests: where things are saved

Makes sure things are still saved where they always have been.

## Classes

- `DaoPathsTest`: the paths the `store.dao` classes give, including the one-file-per-entry folders (`EntryFolder`), which keep their old places.

## Depends on

`config`, `store`, `testsupport.helpers`.

## Used by

`connections.service`, `testsupport.unit`.

## Tests

These are unit tests. Run them with `src/test/run.sh unit`; `testsupport.unit.UnitGroups` calls them. The code they test is in `src/main/java/pixelstudios/store/dao/`.
