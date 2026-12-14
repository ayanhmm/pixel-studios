# Backups

Writes all the studio's data to a zip, looks inside one, and restores it. Private files (account tokens) are sealed with the owner's passphrase.

## Classes

- `Backup`: what the other classes share.
- `BackupExport`: writes a backup zip.
- `BackupInspect`: looks at a backup before importing it.
- `BackupRestore`: imports a backup.
- `BackupZip`: zip helpers.
- `BackupHooks`: what a restore tells the features above (templates reload, the Catalog's picture index); `app.Main` sets them.

## Depends on

`addons`, `config`, `http`, `store`, `store.dao`, `util`. Nothing above `store`: what a restore must tell a feature goes through `BackupHooks`.

## Used by

`app`, `store.backup.service`.

## Tests

No unit tests of its own. API tests: `src/test/java/pixelstudios/web/backup/` (group `backup`).

What can be asked is declared in `api/` and done in `service/`; the routes are `web.BackupRoutes`.
