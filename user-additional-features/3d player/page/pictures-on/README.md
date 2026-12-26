# Pictures on 3D things

2D pictures pressed onto the surface of a 3D model or a land (2026-12-26). One place for every maker: smooth and blocky characters, props and worlds, and the Library's Edit pop-up.

- `cut.js`: the surface under a picture, cut out as a thin layer just above it (`poCut`). A place is {side, x, y, z?, size, turn, flip}: percent of the thing's box, seen from that side. No link to the page.
- `words.js`: text as a picture (`poWordsClean`, `poWordsDraw`): an entry with `words: {text, font, colour, back}` instead of a file. Also runs inside a render.
- `land-pictures.js`: the pictures of a land's recipe (`pictures: [{image, …}]`), pressed on each time the land is built. Also runs inside a scene being rendered (`server/service/LandPacker.java` puts it and the picture files there).
- `bake.js`: pictures written into a model's own `.glb` (`poBake`), so everything that shows the model shows them. They are listed in the file (`extras.pictures`), so `poListOf` reads them back and `poBare` takes them off exactly.
- `list.js`: the list with its sliders, "Click where it goes", the desk with a turning preview, the Pictures tab of the Edit pop-up, and `poPutOn` for Auto-pilot.

A blocky character's pictures are painted into its skin instead (`blocky characters/page/blocky-decals.js`), with this same list.

## Tests

`src/test/frontend/selftest/pictures-on.js`.
