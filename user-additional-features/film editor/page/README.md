# Film editor: page scripts

Loaded in the order `../addon.json` lists them (one shared global scope).

- `state.js`: the editor's state and small helpers
- `open-save.js`: opening, closing, undo, saving
- `timeline/draw.js`: the layout and the timeline
- `bin.js`: the files bin
- `inspector.js`: the selected piece's settings
- `editing/pieces.js`: split, delete, copy, tracks added
- `timeline/pointer.js`: select, move, trim, fade
- `timeline/tracks.js`: a track's menu
- `playing/play.js`: playback
- `playing/stage-handles.js`: dragging on the preview
- `keys.js`: keyboard
- `export-page.js`: export, its own page; registers the add-on
