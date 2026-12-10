# Tests: publishing

- `AccountsTests.java`: groups `accounts`
- `BrandTests.java`: groups `brand`
- `ExpiryTests.java`: groups `expiry`
- `LostAnswerTests.java`: groups `lost_post_answer`
- `PlatformTests.java`: groups `instagram`, `youtube`
- `Pub.java`: Small things the publishing groups share
- `PublishingAddonTests.java`: groups `publishing_addon`
- `PublishingChecks.java`: What publishing_addon looks at in a studio with no publishing, or with one platform only
- `ScheduleTests.java`: groups `schedule`
- `UploadStateTests.java`: groups `upload_while_scheduled`, `delete_while_uploading`, `failed_youtube_schedule`, `deleted_instagram_post`
- `Variants.java`: A second studio with only some add-ons, on a copy of the data, and a page of it as Chrome draws it
- `WatermarkChecks.java`: What watermarks_addon looks at in a studio without the add-on, and then with it back
- `WatermarksAddonTests.java`: groups `watermarks_addon`
