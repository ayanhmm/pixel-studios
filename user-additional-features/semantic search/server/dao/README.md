# Semantic search: dao

Where the index is kept: `user-data/semantic-index/` (the studio's shared `AddOnDao.dir`), apart from `user-data/models/`.

## Classes

- `IndexDao`: `settings.json` (embedder, scores, sources, the two mosts, the switch, who last read the to-do list), the
  old one-file index `index-<embedder>.json` (read once to be turned into files, then deleted) and the limits in
  `configs/semantic-index.json`.
- `IndexFiles`: one embedder's folder: `info.json`, the sets of binary files, which file an item goes in (FNV-1a of
  `<source>/<id>`), writing a file beside the old and moving it in place, the file's layout and its CRC32, and clearing
  half-written sets.

## Depends on

The studio's `store` (AddOnDao, StoreFiles) and `util`.

## Used by

`service`.

## Tests

`semantic search/test/` (`unit/IndexStoreTest` for the files).
