# HD Pixel Sprite 3D

For 3D scenes: a modern pixel game. The 3D player draws the scene in big square pixels (240 down the picture by
default) with a few shades of each colour, a dark outline round the shapes, a little more light and a clear sky. The
pixels are made once, by the 3D player: this style adds no second pixel filter. Moves 15 times a second by default,
the 3D scene too. On a scene without a 3D scene behind it, nothing changes. Listed only when the 3D player is
installed.

- `addon.json`: id `hd-pixel-sprite-3d`, `works: "3d"`, its settings and Creation style card.
- `page/hd-pixel-sprite-3d.js`: `look3d(set, seed)`, plain values only. The studio passes them to the 3D player
  (`static/js/scene-render/context.js`, `sceneAddOn3dLook`), which draws them (`3d player/page/stages/stage-style.js`).
  This folder never uses the player's code.
