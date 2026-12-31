# Audio bridge: page

Plain page scripts, loaded in the order `addon.json` lists them. Colours only from the studio's variables.

- `beat-tool-edits.js`: each change to beats as a plain function (add, move, double, halve, move all, strong beats every bar,
  from taps), and the change between the kept form and the tool's.
- `beat-tool-draw.js`: drawing the wave and the beat lines, and the canvas's mouse and keys.
- `beat-tool.js`: the beat tool: play with a moving line and clicks, the buttons, its own Undo and Redo.
- `beats-tab.js`: Library → Audio → Edit → Beats (music only): find, progress and Cancel, then the beat tool.
- `audio-bridge.js`: the shared calls, and what the add-on gives the studio (`editTabs`, `cardNote`, `beatTool`, `timelineSection`; `momentGroups` in moments.js).
- `moments.js`: `momentGroups`: the group "The song's beats" in every moment menu of a scene that has the song's beats
  (the first 64 listed; none in a template).
- `strip-draw.js`: the strip's picture (the song's part, its beats, the scenes as blocks) and dragging a scene's end, or moving it
  a beat with the keys.
- `strip-suggest.js`: Suggest cuts: every 1, 2, 4 or 8 beats, the shortest scene, scenes left alone, Preview, Apply, Cancel.
- `strip.js`: the strip under the Clips editor's timeline: choosing the song and part, cutting, warnings, Turn off, and the
  moments kept up to date after a reorder. Each change is one ⌘Z step (it puts back what the server answered as `before`).
- `audio-bridge.css`: the tool's, tab's and strip's look.
