# Film editor: page scripts

Loaded in the order `../addon.json` lists them (one shared global scope).

- `state.js`: the editor's state and small helpers
- `open-save.js`: opening, closing, undo, saving
- `timeline/draw.js`: the layout and the timeline
- `bin.js`: the ＋ Add pop-up (scenes, voices, files, Catalog)
- `inspector.js`: the two sides: the video's settings and how a piece sits on the screen (left), the selected piece (right)
- `editing/pieces.js`: split, delete, copy, tracks added
- `timeline/pointer.js`: select, move, trim, fade
- `timeline/tracks.js`: a track's and a piece's right-click menus, and the menus' shared parts (`feMenuShow`)
- `playing/play.js`: playback
- `playing/stage-handles.js`: dragging on the preview
- `keys.js`: keyboard; lists its keys in Site Settings → Shortcuts
- `export-page.js`: export, its own page; registers the add-on
