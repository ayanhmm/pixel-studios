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
- `strip.js`: the section in the Clips editor's Video music card: what is chosen and not saved (`ABS.ui`), reading the video, and each
  change as one ⌘Z step (it puts back what the server answered as `before`): Apply, moving a scene's end, stopping. The
  moments are kept up to date after a reorder. Nothing about the video changes before Apply or a drag.
- `strip-view.js`: the layout: no music yet, finding the song's beats, and the board (its beat, picture with its key, chosen scene,
  problems, paces, Apply).
- `strip-draw.js`: the picture: seconds, scenes with their voices inside, the song with its beats, a handle where each scene ends, zoom.
- `strip-drag.js`: the mouse and keys on the picture.
- `strip-play.js`: hearing the cuts: the song, the voices, the scenes' videos on the small screen, a click at each change. While it
  plays the section has `data-keep-page`, so the page isn't drawn again under it.
- `strip-pace.js`: how often the scenes change (asked of the server, saved nowhere), and Apply's words.
- `strip-problems.js`: the chosen scene, and one line with one button for each kind of problem.
- `audio-bridge.css`: the beat tool's and tab's look; `audio-bridge-strip.css`: the section's.
