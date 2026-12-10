# Publishing: what it offers

The interfaces of publishing's services, and the names of the saved fields only publishing uses.

## Classes

- `PublishingKeys`: names of fields in saved JSON, requests and replies.
- `SignInHealthService`: sign-in problems, and the checks that find them.
- `AccountService`: testing, removing, renaming and linking accounts.
- `UploadService`: uploading a video in the background.
- `StatsService`: fetching the numbers of posted videos.
- `ScheduleService`: scheduled posts.
- `PostRecordService`: uploading, editing and forgetting a video's post.

## Depends on

The studio's `http` and `util` only.

## Used by

`service`, `web`, `channel`, the root package, and the platform folders.

## Tests

`publishing/test/java/unit/` (through the services).
