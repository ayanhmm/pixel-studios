# Unit tests: connections

Checks `pixelstudios.connections` on its own, without a running studio.

## Classes

- `KeysFileTest`: every connection's key in one owner-only file (2027-01-01): several keys for one connection, in order; a removed key is off the disk; an older add-on's file moved in once and deleted only after its keys were written; an unreadable one left where it is.

Sub-folders: `service` and `validation` (the sites' own unit tests).

## Depends on

`testsupport.helpers`.

## Used by

`testsupport.unit.UnitGroups` (the `unit` group).
