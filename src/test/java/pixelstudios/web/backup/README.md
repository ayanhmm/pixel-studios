# API tests: backup

Tests making and restoring backups.

## Classes

- `BackupGroups`: registers this folder's groups.
- `BackupTests`: group `backup`.
- `ZipFiles`: looks inside a zip the studio made, and makes one to give it.

## Depends on

`testsupport.helpers`.

## Used by

`testsupport.runner`, `web.basics`.

## Tests

These are API tests. Run one group with `src/test/run.sh <group>`.
