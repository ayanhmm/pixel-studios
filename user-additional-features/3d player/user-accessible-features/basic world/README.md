# World maker (a part of the 3D player, 2026-12-26)

Smooth 3D lands of our own design, seen from a camera and saved as a **picture** to use behind a scene, and as a real 3D place to walk around. Under **Workshop → Basic art → Worlds**. Made in the page: no Python, no model, no server part, no third-party code (three.js, MIT, is the 3D player's).

- **Land** (12): meadow, forest, birch wood, autumn wood, blossom garden, tropical beach, desert, red canyon, savanna, snow, mountains, volcanic. **Water**: none, river, lake, sea behind, island.
- **Main building** (14): house, village, city, castle, watch tower, windmill, farm, lighthouse, temple, pyramid, market, camp, stone circle, open land.
- Time of day, weather, camera, shape, size, things scattered about, your own 3D models, camera flights and walking around work as in the Blocky world maker: both use `3d player/page/worlds/`.
- The same recipe and seed always give the same land. The recipe is kept in the saved picture's description, so any copy of its card opens in 3D again.

| File | What |
|---|---|
| `page/shapes.js` | the pen: boxes, balls, roofs and other flat-sided shapes, gathered into a few meshes |
| `page/land.js` | the ground: heights, colours, water, the flat open place in the middle |
| `page/plants.js`, `page/buildings.js`, `page/things.js` | trees and flowers; the main buildings; what is scattered about |
| `page/basic-world.js` | the sky and light, the scene, this maker's entry in `WD_KITS`, its page |
| `catalog/world-catalog.json` | every land, water, building, time, weather, camera, size, scattered thing and flight, for Auto-pilot; a page check (`selftest/blocky-makers.js`) fails when it and the page differ |

Adding a land or a building: add it to its table; the window, the surprise button and the walk-around view read the table.

**Wind, waves and ground** (2026-12-27, all off at first): `shapes.js` keeps for each corner how much it sways (`pen.sway`, none at the foot, most at the tips) and puts floating things in their own part (`pen.floating`) that rides the waves; `basic-world.js` hands them to the 3D player's `world-motion.js`, which moves them on the GPU from the video's time. `land.js` adds bumpy or rocky ground away from houses, paths and water. The catalog lists the three choices.

**Plants and water** (2026-12-28, all off at first): `branching-plants.js` grows each leafy tree from a seeded recipe (`WB_BRANCHING`, through the pen, so it still bends in the wind) and lays a meadow over green ground: one grass clump and one flower drawn once and copied (`InstancedMesh`, with the 3D player's `wdWindyMany`). `clear-water.js` makes the water see-through (the land is drawn again without it just before the water) and draws drifting light lines on the ground under it. A tree kind with no recipe (pine, palm, cactus) is drawn as before.
