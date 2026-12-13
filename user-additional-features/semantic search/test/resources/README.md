# Test resources: semantic search

## Files

- `fake_embedder.py`: a stand-in embedder (no real model). `POST /embed {texts}` answers `{vectors}` of 64 numbers; words
  that mean the same thing (sea, ocean, waves…) share a number, so they come out close. A text with `FAIL` in it gets a 500.

## Used by

`../java/SemanticSearchTests.java`, which copies it into the test studio's `models/` folder.
