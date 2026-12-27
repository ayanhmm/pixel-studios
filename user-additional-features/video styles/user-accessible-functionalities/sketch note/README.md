# Sketch Note

Turns the pictures to pencil on lined, squared or plain notebook paper, makes the lines wobble a hair from frame to
frame (three seeded displacement filters, one per frame), and shows the big text as a handwritten note on a sticky
slip. Moves 10 times a second by default. Works on any scene.

- `addon.json`: id `sketch-note`, its settings and Creation style card.
- `page/sketch-note.js`: the look (a pencil filter and the wobble on the pictures, the paper laid over them with
  multiply, CSS for the note).
- The wobble filter runs over the whole picture on every frame, so it may be slower to render: see the pull request's
  timings, and set Line wobble to 0 to leave it out.
