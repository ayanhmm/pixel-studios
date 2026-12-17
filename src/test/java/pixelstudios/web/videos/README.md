# API tests: videos

Tests videos, clips, editing and the download watcher.

## Classes

- `VideosGroups`: registers this folder's groups.
- `ReelsTests`, `EditingTests`: groups `reels`; `editing`, `cuts`.
- `ClipsTests`: groups `clip_names_and_duplicate`, `card_lengths`, `fit_fields`.
- `ClippingTests`, `CoverFieldTests`: groups `clipping`, `cover_field`.
- `WarningsTests`: group `video_warnings`.
- `InboxTests`, `WatcherTests`: groups `inbox`, `watcher`.
- `MediaTests`, `LimitsTests`, `StoryTests`: groups `media`, `limits`, `story`.
- `VideoEditTests`: groups `refused_video_edit`, `reprocess_and_thumbnail`.
- `VideoOptionsTests`: groups `video_options`, `video_voice_and_layout`.
- `VideoReviewsTests`: group `video_reviews`.
- `VideoHelp`: small things these groups share.

## Depends on

`testsupport.helpers`.

## Used by

`testsupport.runner`.

## Tests

These are API tests. Run one group with `src/test/run.sh <group>`.
