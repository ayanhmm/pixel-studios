# Drawing desk: page scripts

Loaded in the order `../addon.json` lists them (one shared global scope).

- `character-builder/parts.js`: rig parts, faces, the built character's SVG
- `board/open.js`: the drawing board
- `board/core.js`: the board's core and ready shapes
- `board/tools.js`: tools, selection, layers
- `board/export.js`: export and tabs
- `dialogs.js`: new SVG, the builder, pasted code
- `edit-and-sheet.js`: Edit → Drawing desk, character sheet; registers the add-on
- `mouth-shapes/` (see its README): the nine lip-sync mouth shapes made from a character's mouth: the geometry and the board's button and preview row
