# Hand Puppet Theater

For 3D scenes: a hand-puppet show. The characters bob up and down, each to its own beat, everything is made of
felt (the 3D player's own felt surface), one stage lamp lights the middle, the colours go warm, stage curtains frame the
picture and the sky is a dark back cloth. Moves 15 times a second by default, the 3D scene too. The characters keep
their own bodies: they are not turned into glove puppets. A land or thing that already has a surface keeps its own. On
a scene without a 3D scene behind it, nothing changes. Listed only when the 3D player is installed.

- `addon.json`: id `hand-puppet-theater`, `works: "3d"`, its settings and Creation style card.
- `page/hand-puppet-theater.js`: `look3d(set, seed)`, plain values only. The studio passes them to the 3D player
  (`static/js/scene-render/context.js`, `sceneAddOn3dLook`), which draws them (`3d player/page/stages/stage-style.js`).
  This folder never uses the player's code.
