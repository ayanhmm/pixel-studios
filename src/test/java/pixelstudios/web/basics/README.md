# API tests: basics

Tests starting, saving, safety and the shape of the code itself.

## Classes

- `BasicsGroups`: registers this folder's groups.
- `StartTests`: groups `basics`, `security`, `settings`, `migration`.
- `GuideChecks`: what the help pages rely on in `README.md` and `docs/guide/` (the parts `guides.js` names, every link and picture); run from `StartTests`' settings group.
- `SavingOutlineTests`: groups `saving`, `outline`.
- `LayoutVersionsTests`: groups `layout`, `versions`.
- `LayoutGuardTests`: group `layout_guard` (package dependencies go one way, packages match folders, no storage paths outside `store`, no routes outside `web`, files at most 500 lines, and add-ons that stay independent: none names a sibling add-on's folder, package or files).
- `CleanupLimitsTests`: groups `cleanup`, `route_limits`.
- `ExamplesKeptTests`: groups `examples_kept`, `tool_only`.
- `WebSafetyTests`: groups `web_safety`, `deep_json`, `no_outside_markup`.
- `PageChecksTests`: group `page_checks`.
- `IntroPageTests`: group `intro_reduced_motion`.
- `OneFileTests`: group `one_file`.
- `MapTests`: group `test_map`.
- `DiskReadsTests`: the page's usual requests read no more files than before.
- `RateLimitTests`: past the limits in `server.json` the studio says to wait.

## Depends on

`testsupport.helpers`, `testsupport.helpers.standins`, `testsupport.runner`, `testsupport.runner.map`, `web.backup`, `web.basics.layout`.

## Used by

`testsupport.runner`.

## Tests

These are API tests. Run one group with `src/test/run.sh <group>`.
