# API tests: what every add-on shares

Tests of what all add-ons share, and helpers the add-ons' own tests use.

## Classes

- `AddonsGroups`: registers this folder's groups.
- `AddonsTests`: group `addons`.
- `AddonStartTests`: group `addon_start_scripts` (every add-on's `start.sh` runs).
- `NoAddonsChecks`: part of `addons`: a studio with no add-ons at all.
- `SideStudio`: a second studio beside the one under test.
- `AudioChecks`: makes test sounds, and looks inside sounds and pictures.
- `Support`: small helpers the add-on groups share.

## Depends on

`addontests.drawingdesk`, `addontests.openapis`, `testsupport.helpers`.

## Used by

`testsupport.runner`. The add-ons' tests (`addontests.*`, in `user-additional-features/<name>/test/`).

## Tests

These are API tests. Run one group with `src/test/run.sh <group>`.
