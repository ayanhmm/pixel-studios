# Unit tests: 3d player

Call the add-on's classes directly, on an empty data folder. No studio is started.

## Classes

- `ModelValidatorTest`: model files, names and posters.
- `ModelServiceTest`: the models folder, a refused add, and a scene with no 3D character.

## Depends on

`player3d.validation`, `player3d.dao`, `player3d.service`; `testsupport.helpers`.

## Used by

The `unit` group (`testsupport.unit.UnitGroups`).

## Tests

These are the tests: `src/test/run.sh unit`.
