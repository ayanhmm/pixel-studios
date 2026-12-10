# The unit group

Runs all the unit tests on an empty data folder. It starts no studio and takes under a second.

## Classes

- `UnitGroups`: registers the `unit` group and calls every `…Test` class under `src/test/java/pixelstudios/`.

## Depends on

`catalog.validation`, `config`, `connections.service`, `connections.validation`, `projects.validation`, `store.dao`, `testsupport.helpers`, `videos.validation`.

## Used by

`testsupport.runner`.

## Tests

No tests of its own. Run it with `src/test/run.sh unit`.

An add-on's own unit tests are in its `test/java/unit/` folder and are listed in `UnitGroups` too.
