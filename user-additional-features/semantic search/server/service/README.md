# Semantic search: service

Keeps the index in step with the studio's to-do list and answers searches by meaning.

## Classes

- `Indexer`: the chosen embedder and its settings, which full checks are due and why, Rebuild, Check everything now,
  the panel's status (in all and per source, with how many changes wait), `indexed` (the sources read), `nearest`
  (closest first, under the lowest score left out; first reads what the to-do list names) and `reading()` (the "Still
  reading new items" note).
- `IndexWork`: the background worker: clears the to-do list before a search or when it reaches its most (in groups of
  that size), runs full checks one list at a time, takes a line off only after its file is saved and the item is
  unchanged, and waits 30 s after the model fails.
- `IndexStore`: one embedder's entries in memory and on disk: load (and turning the old JSON into files), put, remove,
  save only the files that changed, doubling and joining through a new set, damaged files.
- `IndexLimits`: the owner's choices (64/256/1024 files; 10/25/50/100 lines) and the config file's numbers.
- `IndexChoices`: which sources are read and which of their fields, as saved in settings.json (`sources`); the defaults
  (the Catalog's pictures, sounds and videos; every field) and the check of a request's `sources`.
- `Vectors`: unit length, how alike two are (0 to 1), and the short text a vector was saved as in the old index.

## Depends on

`api`, `dao`, and the studio's `addons` (IndexSource), `ai` (Embedders), `search` (SearchSources), `store` (ChangedItems)
and `util`.

## Used by

The add-on class and `web`.

## Tests

`semantic search/test/`.
