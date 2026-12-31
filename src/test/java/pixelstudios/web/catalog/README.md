# API tests: the Catalog

Tests the Catalog, Recently deleted, ideas and generating files.

## Classes

- `CatalogGroups`: registers this folder's groups.
- `BinTests`: groups `bin`, `library_tags`.
- `BinRestoreTests`: groups `bin_sites_and_voices`, `bin_thumbnail`, `bin_video_card`, `bin_replaced_files`.
- `DeletingTests`: groups `delete_in_use`, `delete_while_processing`, `idea_bin_name`.
- `PicturesTests`, `SvgImagesTests`: groups `pictures`, `svg_images`.
- `VariantsTests`, `VariantsInScenes`, `VariantsMigrateTests`: groups `variants` (two halves) and `variants_migrate`.
- `RiggedPicturesTests`: groups `rigged_pictures`, `movements_catalog`.
- `MediaFindTests`: group `media_find` (paged search of pictures and sounds).
- `VideosTests`: group `videos`.
- `CatalogCardsTests`: group `catalog_cards` (Add from catalog: cards made from a Catalog picture or video; 2026-12-15).
- `MediaDetailsTests`, `MediaModelChecks`: group `media_details`.
- `AccuracyFilterTests`: group `accuracy_filter`: your own scores, leaving a score out or removing it, and the Catalog search by accuracy, formula, source tags and variants (2026-12-17).
- `SoundSuggestionsTests`: group `sound_suggestions` (sound effects' trigger words, and Suggested sounds at a scene's words; 2026-12-11).
- `GenerateTests`, `IdeasTests`: groups `generate`, `ideas`.
- `QueueTests`: group `queues` (card pictures in their connection's line, waiting for an OK; a restart mid-job; 2026-12-29).
- `CutoutCleanTests`: group `cutout_clean` (Remove background with and without the clean-up, cleaning an earlier cut-out: look, save, again into the same variant, back to the uncleaned version, a missing original; 2026-12-29).
- `CremaDTests`: group `cremad` (actors' emotion recordings; 2026-12-31).
- `CommonsTests`, `OpenverseTests`, `LottieTests`: groups `commons` and `transparency`, `openverse`, `lottie`.
- Helpers: `Calls` (short forms of common calls), `SecondStudio` (a separate studio for one test), `StandInModels` (pretend local models).

## Depends on

`testsupport.helpers`, `testsupport.helpers.standins`.

## Used by

`testsupport.runner`, `web.scenes`, `web.templates`.

## Tests

These are API tests. Run one group with `src/test/run.sh <group>`.
