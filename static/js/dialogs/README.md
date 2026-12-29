# js/dialogs

- `list-search.js`: the search on long dropdowns, the project picker and tag rows
- `pickers.js`: pickers and tag editor; (2026-12-28) the picture and sound pickers draw 40 cards at a time from the studio's paged search, more as the list scrolls
- `details-board.js`: the Details section at the bottom of every maker (`detailsBoard`, `detailsOf`, `keepDetails`), a card apart from the tools (`detailsApart`, called by `modal()`)
- `item-maker.js`: which workshop opens a picture, or one of its variants, to change it (`makerOf`), and a card's Edit button (2026-12-27)
- `edit-item.js`: ✎ Edit pop-up of a picture, sound or video, and its Variants part
- `edit-item-stage.js`: the thing itself on the left of that pop-up (with its player) and its facts (2026-12-26)
- `cutout-and-score.js`: remove background (with the Clean after removal switch, 2026-12-29), accuracy score
- `cutout-clean.js`: clean up a cut-out: Before and After, Show on, Strength, Save, Back to the uncleaned version (2026-12-29)
- `cutout-brushes.js`: Erase and Bring back on that After side, with size, zoom and Undo (2026-12-29)
- `modal.js`: pop-ups
- `window-over.js`: a window from outside the open one (Site Settings while a maker is open) opens above it, never in its place; Back closes the open window and stays on the page (2026-12-27)
- `picture-fit.js`: crop and resize a picture to the size a maker needs (`pictureFit`, 2026-12-27)
- `limit-warning.js`: warnings that ask instead of refusing: a request over the usual size, a tool running past its usual time (`askLimit`, `askBigRequest`, `slowToolsCheck`)
