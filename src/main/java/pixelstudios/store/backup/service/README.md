# Doing backups

Carries out each backup request, first dropping uploaded backups that have waited too long.

## Classes

- `BackupServiceImpl`: carries out `BackupService`.

## Depends on

`http`, `store.backup`, `store.backup.api`.

## Used by

`app`. `app.Main` gives it to `web.BackupRoutes`.

## Tests

API tests: `src/test/java/pixelstudios/web/backup/` (group `backup`).
