# Drawing desk: its files

The packs in `user-readymade-shapes/` and the index kept beside each. A pack is a folder (`pack.json` plus one file per
shape in each category's folder, 2026-12-16) or, as before, one `.json` file; both are read the same way.

## Classes

- `PackDao`: listing packs (folders and files; a folder wins over a file of the same name), reading a whole pack or one
  category, reading and writing indexes.

## Depends on

The studio's `addons` and `util`.

## Used by

`DrawingDeskAddOn`, `service`.

## Tests

`drawing desk/test/java/unit/`.
