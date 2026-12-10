# What is done with deleted things

Restoring and deleting for good, behind the interface in `bin.api`.

## Classes

- `BinServiceImpl`: the list, whether an item can go back, moving its files back, deleting for good.
- `Reread`: reading a restored item back into the studio, by its kind.

## Depends on

`bin.api`, `store`, `store.dao`, `catalog`, `instructions`, `templates`, `videos`, `ai`, `config`, `http`, `util`.

## Used by

`web.BinRoutes` (through `bin.api.BinService`); `app.Main` connects the two.

## Tests

`src/test/java/pixelstudios/web/`: the `bin` group.
