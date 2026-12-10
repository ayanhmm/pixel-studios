# Asking for backups

What can be asked about backups.

## Classes

- `BackupService`: make a backup, look at one, bring one back.

## Depends on

Only `util` and `http` (the layout guard test checks this).

## Used by

`store.backup.service` (which does the work), `web.BackupRoutes` and `app.Main`.

## Tests

Through the API, in `src/test/java/pixelstudios/web/`.
