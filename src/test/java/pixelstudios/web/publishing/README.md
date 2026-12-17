# API tests: publishing and watermarks

Tests accounts, posting and scheduling against stand-in Instagram and YouTube sites, and watermarks. The publishing and watermarks add-ons have their tests here.

## Classes

- `PublishingGroups`: registers this folder's groups.
- `AccountsTests`: groups `youtube-add`, `accounts`.
- `PlatformTests`: groups `instagram`, `youtube`.
- `ScheduleTests`, `ExpiryTests`, `BrandTests`: groups `schedule`, `expiry`, `brand`.
- `UploadStateTests`: groups `upload_while_scheduled`, `delete_while_uploading`, `failed_youtube_schedule`, `deleted_instagram_post`.
- `LostAnswerTests`: group `lost_post_answer`.
- `PublishingAddonTests`, `PublishingChecks`: group `publishing_addon` (without publishing, or with one platform).
- `WatermarksAddonTests`, `WatermarkChecks`: group `watermarks_addon` (without the add-on, then with it).
- Helpers: `PublishingHelp` (shared bits), `Variants` (a second studio with only some add-ons).

## Depends on

`testsupport.helpers`, `testsupport.helpers.standins`.

## Used by

`testsupport.runner`.

## Tests

These are API tests. Run one group with `src/test/run.sh <group>`.
