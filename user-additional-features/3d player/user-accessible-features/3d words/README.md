# 3D words

Words as solid 3D letters that stand in a land or a scene (2026-12-26). Workshop → Basic art → 3D words; also **Write 3D words** in the World makers' 3D things and the 3D scene maker's Things.

| Part | What it is |
|---|---|
| `catalog/word-fonts.json` | the five fonts and what can be chosen for them (the page and Auto-pilot read it) |
| `page/letter-shapes.js` | letters drawn on a canvas and their edges followed (any script), then made solid |
| `page/pixel-letters.js` | the Blocky font's (id `blocks`) own letters, five by seven squares |
| `page/word-models.js` | how each font is built, and the `.glb` (what it was made from is in `extras.words`) |
| `page/3d-words.js` | the registration: a maker of the 3D player (`propEngines`), the small form other makers show (`writer`), the Words tab of Edit |

No server part and no font files: the letters come from the fonts of the computer that makes them, and the saved model holds their shapes, so a video looks the same everywhere.

Tests: `src/test/frontend/selftest/words-3d.js`.
