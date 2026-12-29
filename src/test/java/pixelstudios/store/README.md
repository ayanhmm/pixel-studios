# Unit tests: the store

Tests of `src/main/java/pixelstudios/store/` with no running studio.

- `ChangedItemsTest` (2026-12-29): the search's to-do list: the line for every kind of saved thing, each line once, a
  line taken off only when it hasn't been noted again, read back after a restart, a damaged file, and a backup brought
  back. Run with `src/test/run.sh unit`.

Sub-packages: `dao`.
