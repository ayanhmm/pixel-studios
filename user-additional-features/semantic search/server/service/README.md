# Semantic search: service

Keeps the index in step with the sources the owner chose and answers searches by meaning.

## Classes

- `Indexer`: the chosen embedder, the entries (keyed `<source>/<id>`), a background check every few seconds when the
  studio changed and once a minute anyway (reads what's new or changed, drops what's gone or turned off; after the
  embedder fails, tried again 30 s later), Rebuild, the tab's status (in all and per source), `indexed` (the sources
  read) and `nearest` (closest first, under the lowest score left out).
- `IndexChoices`: which sources are read and which of their fields, as saved in settings.json (`sources`); the defaults
  (the Catalog's pictures, sounds and videos; every field) and the check of a request's `sources`.
- `Vectors`: unit length, how alike two are (0 to 1), and the short text a vector is saved as.

## Depends on

`api`, `dao`, and the studio's `addons` (IndexSource), `ai` (Embedders), `search` (SearchSources), `store` and `util`.

## Used by

The add-on class and `web`.

## Tests

`semantic search/test/`.
