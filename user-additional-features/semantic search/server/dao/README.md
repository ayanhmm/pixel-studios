# Semantic search: dao

Where the index is kept: `user-data/semantic-index/` (the studio's shared `AddOnDao.dir`), apart from `user-data/models/`.

## Classes

- `IndexDao`: `settings.json` (embedder, lowest and close scores) and `index-<embedder>.json` (one entry a Catalog item:
  its list, kind, the fingerprint of the text read and its numbers).

## Depends on

The studio's `store` (AddOnDao, StoreFiles).

## Used by

`service`.

## Tests

`semantic search/test/`.
