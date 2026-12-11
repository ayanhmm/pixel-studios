# Tests: the web layer

The folders here hold the tests that use a running studio, by feature. The one file at this level is a unit test.

## Classes

- `FileServingTest`: which bytes a Range header gets when a file is served, and which headers are answered 416.

## Depends on

`testsupport.helpers`, `web`.

## Used by

`testsupport.unit`.

## Tests

`FileServingTest` is a unit test. Run it with `src/test/run.sh unit`; `testsupport.unit.UnitGroups` calls it. The code it tests is `src/main/java/pixelstudios/web/FileServing.java`. The same ranges are checked over HTTP in the `security` group (`basics/StartTests`).
