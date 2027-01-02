# Unit tests: 3d player

Call the add-on's classes directly, on an empty data folder. No studio is started.

## Classes

- `ModelValidatorTest`: model files, names and posters.
- `ModelServiceTest`: the models folder, a refused add, and a scene with no 3D character.
- `Lists3dTest` (2027-01-02): the 3D lists (times of day, colour looks, materials, lands, towns, ready scenes): each entry complete, each land's trees and each ready scene's plan in the page and the other way round, and the same names as Auto-pilot's catalog of the 3D scene maker.

## Depends on

`player3d.validation`, `player3d.dao`, `player3d.service`; `testsupport.helpers`.

## Used by

The `unit` group (`testsupport.unit.UnitGroups`).

## Tests

These are the tests: `src/test/run.sh unit`.
