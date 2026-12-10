# Doing backups

Each request about backups, after dropping the uploaded ones that have waited too long.

## Classes

- `BackupServiceImpl`: carries out each request of `BackupService`.

## Depends on

`store.backup`, `store.backup.api`, `http`.

## Used by

`app.Main` (which gives it to `web.BackupRoutes`).

## Tests

Through the API, in `src/test/java/pixelstudios/web/`.
