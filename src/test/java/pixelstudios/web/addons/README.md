# API tests: what every add-on shares

Tests of what all add-ons share, and helpers the add-ons' own tests use.

## Classes

- `AddonsGroups`: registers this folder's groups.
- `AddonsTests`: group `addons`.
- `AddonStartTests`: group `addon_start_scripts` (every add-on's `start.sh` runs).
- `NoAddonsChecks`: part of `addons`: a studio with no add-ons at all.
- `AddonSwitchChecks`: part of `addons`: per-install add-on on/off (server.json `"addons"`, `PIXEL_STUDIOS_ADDONS_ALLOW` / `_DENY`) at every level, and a studio with two turned off.
- `SideStudio`: a second studio beside the one under test.
- `AudioChecks`: makes test sounds, and looks inside sounds and pictures.
- `Support`: small helpers the add-on groups share.

## Depends on

`addontests.drawingdesk`, `addontests.openapis`, `pixelstudios.config` (`AddOnFolders`, `AddOnSwitches`), `testsupport.helpers`.

## Used by

`testsupport.runner`. The add-ons' tests (`addontests.*`, in `user-additional-features/<name>/test/`).

## Tests

These are API tests. Run one group with `src/test/run.sh <group>`.
- `FeatureFlagChecks`: part of `addons`: Site Settings → Feature flags (configs/features/feature-flags.json and the person's switches) at every level, and a studio with flags set (2026-12-21).
