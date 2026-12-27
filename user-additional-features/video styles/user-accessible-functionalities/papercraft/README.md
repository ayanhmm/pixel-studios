# Papercraft

For 3D scenes: everything made of paper or card (the 3D player's own surfaces, with their fibres and folds), flat folded
faces, soft pale colours, a dark cut edge round every shape, a little more light and a paper-coloured sky. Moves 15
times a second by default, the 3D scene too. A land or thing that already has a surface keeps its own, so there is
never a second grain. On a scene without a 3D scene behind it, nothing changes. Listed only when the 3D player is
installed.

- `addon.json`: id `papercraft`, `works: "3d"`, its settings and Creation style card.
- `page/papercraft.js`: `look3d(set, seed)`, plain values only. The studio passes them to the 3D player
  (`static/js/scene-render/context.js`, `sceneAddOn3dLook`), which draws them (`3d player/page/stages/stage-style.js`).
  This folder never uses the player's code.
