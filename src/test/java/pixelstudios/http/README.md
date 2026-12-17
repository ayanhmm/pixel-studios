# Unit tests: route tables

Checks `pixelstudios.http.Routes`, the ordered lists the studio's routes are kept in.

## Classes

- `RoutesTest`: groups are asked in order, the first answer wins and later groups aren't asked, and a request no group knows gets null so the next table, or the 404, is reached as before.

## Depends on

`testsupport.helpers`.

## Used by

`testsupport.unit`.

## Tests

These are unit tests. Run them with `src/test/run.sh unit`; `testsupport.unit.UnitGroups` calls them. The code they test is in `src/main/java/pixelstudios/http/`.
