# Whiteboard Explainer

Fades the background into a whiteboard, turns the cast and things into marker drawings, and draws them one after
another while you watch: a cover of the board's colour over each picture is cut away from the left as a hand with a
marker (our own drawing) moves across it. When and how fast are visible settings (Start drawing at, Drawing time,
Overlap), and every moment follows from the scene's time, so any moment can be drawn first. Works on any scene.

- `addon.json`: id `whiteboard-explainer`, its settings and Creation style card.
- `page/whiteboard-explainer.js`: the hand and pen, and the look (each picture's cover and pen are its own ::after and
  ::before, so the picture keeps its own movements).
