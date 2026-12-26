# Test helpers

What many test groups share.

## Classes

- `Api`: studio actions many groups need.
- `Http`: plain web calls.
- `JsonValue`, `JsonText`: reading JSON (the tests have their own, so a fault in the studio's JSON code cannot hide).
- `Check`: what must be true.
- `TestContext`: what the groups share. `Group`: one test group.
- `TestEnvironment`: ports and paths. `Fixtures`: files fed to the studio.
- `FileModes`: whether only the owner may open a file, on a Mac, Linux or Windows.
- `Media`: test videos and pictures. `Programs`: running other programs. `Text`: files and patterns.
- `ChromePage`: opens a page in headless Chrome on the ordinary clock and reads what it wrote.
- `Steps`: steps several of the review-fix groups use.
- `TempDirs`: temporary folders.

## Depends on

`testsupport.helpers.standins`.

## Used by

`catalog.validation`, `connections.service`, `connections.validation`, `projects.validation`, `store.dao`, `testsupport.helpers.standins`, `testsupport.runner`, `testsupport.runner.map`, `testsupport.unit`, `videos.validation`, `web.addons`, `web.backup`, `web.basics`, `web.basics.layout`, `web.builds`, `web.catalog`, `web.connections`, `web.imports`, `web.instructions`, `web.projects`, `web.publishing`, `web.scenes`, `web.templates`, `web.videos`, `web.voices`. The add-ons' tests (`addontests.*`, in `user-additional-features/<name>/test/`).

## Tests

No tests of its own; every API test uses it.

The stand-in websites are in `standins/`.
