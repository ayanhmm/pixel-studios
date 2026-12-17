# API tests: importing

Tests importing and exporting JSON documents.

## Classes

- `ImportsGroups`: registers this folder's groups.
- `ImportTests`: group `import`.
- `ImportMoreTests`: groups `import_gen`, `video_import`, `import_fixes`.
- `ImportEdgeTests`: groups `import_own_settings`, `import_hindi_names`, `import_many_video_cards`.
- `ImportRulesTests`, `ImportCastStyleTests`: groups `import_rules`, `import_cast_and_style`.
- `GoldenF2Tests`: group `golden_f2`, which compares answers with saved expected ones. Its parts: `GoldenProjects`, `GoldenNewProject`, `GoldenVideos`, `GoldenVideoDoc`, and `GoldenF2Answers` (collects and compares).

## Depends on

`testsupport.helpers`.

## Used by

`testsupport.runner`.

## Tests

These are API tests. Run one group with `src/test/run.sh <group>`.
