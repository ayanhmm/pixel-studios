# What is done with deleted things

Restoring and deleting for good, behind the interface in `bin.api`.

## Classes

- `BinServiceImpl`: the list, whether an item can go back, moving its files back, deleting for good.
- `Reread`: reads a restored item back into the studio, according to its kind.

## Depends on

`ai`, `ai.api`, `bin.api`, `catalog`, `catalog.api`, `config`, `connections.api`, `http`, `instructions`, `projects.api`, `store`, `store.dao`, `templates`, `util`, `videos`, `videos.api`.

## Used by

`app`. `web.BinRoutes` reaches it through `bin.api.BinService`.

## Tests

`src/test/java/pixelstudios/web/catalog/` (`BinTests`, `BinRestoreTests`).
