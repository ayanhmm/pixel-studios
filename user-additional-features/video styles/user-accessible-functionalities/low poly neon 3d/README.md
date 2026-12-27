# Low Poly Neon 3D

For 3D scenes: every surface in flat faces, the colours pushed towards a night blue, a glowing edge round every shape,
glowing lines one block apart on what faces up, and a dark sky. Smooth movement by default. On a scene without a 3D
scene behind it, nothing changes. Listed only when the 3D player is installed.

- `addon.json`: id `low-poly-neon-3d`, `works: "3d"`, its settings and Creation style card.
- `page/low-poly-neon-3d.js`: `look3d(set, seed)`, plain values only. The studio passes them to the 3D player
  (`static/js/scene-render/context.js`, `sceneAddOn3dLook`), which draws them (`3d player/page/stages/stage-style.js`).
  This folder never uses the player's code.
