# What search offers

The names of the fields the studio's one search across sources sends and reads.

## Classes

- `SearchKeys`: names of the request and reply fields only `search` uses.

## Depends on

Nothing. An `api` package may use only `util` and `http`; the `layout_guard` test checks this.

## Used by

`search`, `web`.

## Tests

API tests: `src/test/java/pixelstudios/web/catalog/` (`SearchSourcesChecks`).
