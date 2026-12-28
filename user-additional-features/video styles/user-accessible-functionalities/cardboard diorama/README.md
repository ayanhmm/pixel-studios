# Cardboard Diorama

For 3D scenes: a little world built from cardboard in a box. Everything is made of card (the 3D player's own card
surface, with its ribbed edges), the colours are pulled towards brown card, faces are flat and cut, with a dark cut edge,
one warm lamp darkens the edges and the sky is the card at the back of the box. Moves 15 times a second by default, the
3D scene too. A land or thing that already has a surface keeps its own. On a scene without a 3D scene behind it,
nothing changes. Listed only when the 3D player is installed.

- `addon.json`: id `cardboard-diorama`, `works: "3d"`, its settings and Creation style card.
- `page/cardboard-diorama.js`: `look3d(set, seed)`, plain values only. The studio passes them to the 3D player
  (`static/js/scene-render/context.js`, `sceneAddOn3dLook`), which draws them (`3d player/page/stages/stage-style.js`).
  This folder never uses the player's code.
