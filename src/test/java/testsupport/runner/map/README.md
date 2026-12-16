# The test map

Works out which test groups to run for the files that changed. The result is saved in `src/test/test-map/test-map.json`.

## Classes

- Using it (`--changed`, `--files`): `Choose`, `TestMap`, `Stamp` (what changed since the last passing run).
- Asking whether it is out of date (`--make-map --check`, GitHub's map job): `MakeMap.whyRebuild`.
- Building it (`--make-map`): `MakeMap`, `MapTracer` (records which code each group runs), `JavaEntries` (Java files, by method), `OtherEntries` (other files, by who reads them), `Rules` (the few hand-made choices), `SavedTrace`, `GroupSources`.
- Used by both: `JavaMethods`, `AppFiles`.

## Depends on

`testsupport.helpers`.

## Used by

`testsupport.runner`, `web.basics`.

## Tests

The `test_map` group, `MapTests` in `src/test/java/pixelstudios/web/basics/`.
