# Drawing desk: mouth shapes

The nine lip-sync mouth shapes of Rhubarb's scheme (A to H, and X at rest), made from a character's own mouth (2026-12-16).

- `mouth-geometry.js`: pure functions, no page and no network (`DC_MOUTH`): `describe` reads a mouth (colours, line width, size, place) from what the board measured, `shapes` draws the nine as SVG markup on layers `mouth-a` … `mouth-h` and `mouth-x`, `frame` gives a preview viewBox. Tested in node (`../../test/frontend/mouth_shapes_test.mjs`).
- `make-mouths.js`: the board's part (`dcMouths`): the **Make all mouth shapes from this mouth** button and the row of the nine to check and click. Measures the board, puts the layers in as one undo step, asks before replacing nine it made before, offers a ready-made mouth when there is none. Never deletes the original mouth layers.

The ready-made "Mouth shapes" group (all nine at once, and each) is in `../../user-readymade-shapes/characters.json`.
