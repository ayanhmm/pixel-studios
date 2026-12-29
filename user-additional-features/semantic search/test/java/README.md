# Tests: semantic search

The add-on's tests through the running studio, and unit tests of the index files.

## Classes

- `SemanticSearchTests`: group `semantic_search`. Search by words without an embedder, a stand-in embedder added as a
  local model, everything read once, search by meaning (closest first, close marked, lists kept apart, tags), an edit and a
  delete seen through the to-do list, Rebuild, bad settings, a broken embedder falling back to words, and Off.
- `SemanticIndexTests`: group `semantic_index`. With the full check switched off: for each of the 14 kinds an add, an
  edit and a delete found by the next search; the embedder off, changes, then on; the model failing and recovering; a
  backup brought back; Check everything now; the two mosts and bad values.
- `SemanticSearchGroups`: registers this folder's groups.
- `unit/` (see its README): run in the studio's `unit` group.

## Depends on

The studio's test helpers, and the studio's `src/test/resources/fake_embedder.py` (`Fixtures.fakeEmbedder`).

## Used by

The test runner.

## Tests

These are the tests.
