# Reading the sources

Reads the source files so the `layout_guard` group can check the code's shape.

## Classes

- `Sources`: lists source files, their packages, what they use and how long they are.
- `FeatureData`: finds a feature's DAO used by anyone else.
- `SharedState`: finds a public static field that can be set again, or a collection others could change.

## Depends on

`testsupport.helpers`.

## Used by

`web.basics`.

## Tests

No tests of its own. It is used by `LayoutGuardTests` in `src/test/java/pixelstudios/web/basics/`.
