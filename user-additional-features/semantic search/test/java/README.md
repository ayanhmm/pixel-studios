# Tests: semantic search

The add-on's tests through the running studio.

## Classes

- `SemanticSearchTests`: group `semantic_search`. Search by words without an embedder, a stand-in embedder added as a
  local model, everything read once, search by meaning (closest first, close marked, lists kept apart, tags), an edit and a
  delete, Rebuild, bad settings, a broken embedder falling back to words, and Off.
- `SemanticSearchGroups`: registers this folder's groups.

## Depends on

The studio's test helpers, and the studio's `src/test/resources/fake_embedder.py` (`Fixtures.fakeEmbedder`).

## Used by

The test runner.

## Tests

These are the tests.
