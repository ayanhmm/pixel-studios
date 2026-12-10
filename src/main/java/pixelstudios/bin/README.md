# Recently deleted

Bringing deleted things back, or deleting them for good. It reaches into many areas, so it has a package of its own. (`store.Bin` is the folder of deleted files itself.)

## Classes

No classes directly here: see `api/` (`BinService`) and `service/` (`BinServiceImpl`, `Reread`).

## Depends on

Nothing directly; its sub-packages list what they use.

## Used by

`web` (`BinRoutes`) and `app` (`Main`), through its sub-packages.

## Tests

`src/test/java/pixelstudios/web/catalog/` (`BinTests`, `BinRestoreTests`).
