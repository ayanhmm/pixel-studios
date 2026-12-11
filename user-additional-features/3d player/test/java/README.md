# Tests: 3d player

The tests of the add-on and the ones it holds that run against a studio. The fast ones that call its classes directly are in `unit/`.

## Classes

- `Player3dGroups`: registers this folder's groups.
- `Addons3dTests`: group `addons_3d`.
- `Models3dChecks`: part of `addons_3d`: uploading a model, looking at it, and the characters builder.
- `Characters3dChecks`: part of `addons_3d`: the characters builder and a 3D character's variants.
- `BuilderPreviewTests`: group `builder_preview_cleanup`.
- `OrnamentTests`: group `ornaments`: props worn by a character (uses `../python/` and `../frontend/ornament_follow.mjs`).
- `MovementMakerTests`: group `movement_maker`.
- `PropMakerTests`: groups `prop_maker`, `sculta_prop_maker`.
- `PlayerVariant`: the studio built (run.sh) with the 3D player, and of its nested add-ons only the ones named, on fresh data.

## Depends on

`testsupport.helpers`.

## Used by

The test runner (`testsupport.runner.Registry`).

## Tests

These are the tests: `src/test/run.sh <group>`.
