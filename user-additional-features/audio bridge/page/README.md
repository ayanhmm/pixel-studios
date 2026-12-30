# Audio bridge: page

Plain page scripts, loaded in the order `addon.json` lists them. Colours only from the studio's variables.

- `beat-tool-edits.js`: each change to beats as a plain function (add, move, double, halve, move all, strong beats every bar,
  from taps), and the change between the kept form and the tool's.
- `beat-tool-draw.js`: drawing the wave and the beat lines, and the canvas's mouse and keys.
- `beat-tool.js`: the beat tool: play with a moving line and clicks, the buttons, its own Undo and Redo.
- `beats-tab.js`: Library → Audio → Edit → Beats (music only): find, progress and Cancel, then the beat tool.
- `audio-bridge.js`: the shared calls, and what the add-on gives the studio (`editTabs`, `cardNote`, `beatTool`).
- `audio-bridge.css`: the tool's and tab's look.
