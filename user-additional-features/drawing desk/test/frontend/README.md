# Tests: drawing desk, page side

- `mouth_shapes_test.mjs`: node test of the nine lip-sync mouth shapes (`page/mouth-shapes/mouth-geometry.js`), the "Mouth shapes" ready-made group and the button's wiring. Run by `../java/MouthShapesChecks.java` (the `addons` group), or by hand: `node mouth_shapes_test.mjs`.

## Depends on

`../../page/mouth-shapes/` and `../../user-readymade-shapes/characters.json`. Needs node; the group skips it when node is missing.

## Used by

`pixelstudios.web.addons.AddonsTests`, through `DrawingDeskChecks`.
