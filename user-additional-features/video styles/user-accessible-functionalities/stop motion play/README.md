# Stop Motion Play

Moves 10 times a second, shifts the whole picture and its light a hair on every frame, stands each character and thing
a little crooked (its own `rotate`, so its moves still play), gives everything a clay or felt surface and darkens the
corners like a lamp-lit set. Works on any scene.

- `addon.json`: id `stop-motion-play`, its settings and Creation style card.
- `page/stop-motion-play.js`: the look (the frame-by-frame shift and light from the seed, the surfaces as small SVG
  pictures made in code).
- One jitter for the whole picture, not one per piece: a piece's own movements are inline animations, which a style
  can't add to without replacing them.
