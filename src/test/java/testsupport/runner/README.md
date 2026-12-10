# The test runner

Starts a test studio on a temporary data folder and runs the test groups.

## Classes

- `Main`: reads the command line and runs the groups.
- `TestStudio`: starts the studio and the stand-in sites.
- `Order`: every group, in the order it runs.
- `Registry`: collects every area's groups by name.
- `OldLayout`: makes old-style data for the `migration` group.
- `TracerSignal`: tells the test map's tracer which group is starting.

## Depends on

`addontests.autopilot`, `addontests.covermaker`, `addontests.filmeditor`, `addontests.player3d`, `addontests.voicestudio`, `testsupport.helpers`, `testsupport.helpers.standins`, `testsupport.runner.map`, `testsupport.unit`, `web.addons`, `web.backup`, `web.basics`, `web.builds`, `web.catalog`, `web.connections`, `web.imports`, `web.instructions`, `web.projects`, `web.publishing`, `web.scenes`, `web.templates`, `web.videos`, `web.voices`.

## Used by

`web.basics`.

## Tests

No tests of its own.

`map/` picks the groups to run for changed files.
