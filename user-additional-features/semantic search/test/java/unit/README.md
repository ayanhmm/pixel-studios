# Tests: semantic search, unit

Tests of the index files with no studio running.

## Classes

- `IndexStoreTest` (run in the studio's `unit` group): one edit writes one file; doubling and joining; a stop at each
  step of a switch leaves a usable index; a damaged file loses only its own items; the old JSON index turned into files
  with no model calls, bit for bit, with the same scores.
- `IndexTimings`: not in any group; run by hand (`java -Xmx256m -cp <classes> addontests.semanticsearch.unit.IndexTimings
  100000 384`) for the figures in the add-on's README.

## Depends on

`pixelstudios.addons.semantic.service` and the studio's `config`.

## Used by

`testsupport.unit.UnitGroups`.

## Tests

These are the tests.
