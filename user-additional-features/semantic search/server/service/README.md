# Semantic search: service

Keeps the index in step with the Catalog and answers searches by meaning.

## Classes

- `Indexer`: the chosen embedder, the entries, a background check every few seconds when the Catalog changed (reads what's
  new or changed, drops what's gone; after the embedder fails, tried again 30 s later), Rebuild, the tab's status and `nearest` (closest first, under the lowest score left out).
- `Vectors`: unit length, how alike two are (0 to 1), and the short text a vector is saved as.

## Depends on

`api`, `dao`, and the studio's `ai` (Embedders), `catalog` (CatalogSearch), `store` and `util`.

## Used by

The add-on class and `web`.

## Tests

`semantic search/test/`.
