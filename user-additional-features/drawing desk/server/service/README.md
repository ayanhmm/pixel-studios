# Drawing desk: what is done

The packs read and cleaned, shapes looked up, and pieces put together into a drawing.

## Classes

- `ShapeLibraryServiceImpl`: the answers to the routes.
- `PackLibrary`: the packs read and cleaned, their indexes, a shape found by name.
- `ReadymadeCompose`: pieces put together and saved to Catalog → Images.
- `CharacterRig`: a character built on the house rig.
- `SvgLayers`: the layers inside a shape's SVG.

## Depends on

`api`, `dao`, and the studio's `catalog`, `web` (to save a drawing), `http`, `util`.

## Used by

`DrawingDeskAddOn`.

## Tests

`drawing desk/test/java/unit/` and `drawing desk/test/`.
