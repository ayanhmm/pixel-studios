# Pixel Art

Draws the background, cast and things in big square pixels and a few colours, the big text in blocky letters, and can
add screen lines. Moves 10 times a second by default. Works on any scene.

- `addon.json`: id `pixel-art`, its settings and Creation style card.
- `page/pixel-art.js`: the look (an SVG filter that samples one colour per square and spreads it, its sizes in parts
  of the picture so a preview and the made video have the same pixels; one filter each for wide, square and tall
  pictures, picked by the scene's frame).
