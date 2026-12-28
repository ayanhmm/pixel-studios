# 3D player: checks run with node

Page code of the 3D player checked without a browser: each file loads the page scripts it needs into a node `vm` with small stand-ins, and is run by a Java test group.

- `p3_plan.js`: how a 3D picture's movement plan is worked out (`addons_3d`).
- `ornament_follow.mjs`: ornaments that follow a model's parts (`ornaments`).
- `st3_sounds.js` (2026-12-28): when a 3D scene's sounds play: movements' own sounds, chosen ones, loops, none, word cues, a scene that carries on, and that an old scene stays quiet (`addons_3d`).
