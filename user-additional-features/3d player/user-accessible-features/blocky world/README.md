# 🌍 Blocky world maker (a part of the 3D player, 2026-12-25)

Two things for blocky-world style videos, both of our own design, made in the page (no Python, no server part, no third-party code; three.js (MIT) is the 3D player's):

1. **🌍 Build a blocky world**: a land made of blocks, seen from a camera angle, saved as a **picture** in Catalog → Images (tags `background`, `place`, `blocky world`, the land, the time of day and the weather) to use behind a scene. Sections (closed at first, each showing its choice): **Land** (meadow, forest, birch wood, jungle, savanna, desert, red mesa, snow, swamp, autumn wood, cherry grove, mountains), **Water** (none, river, lake, sea behind, island), **Main building** (house, village, castle, tower, windmill, barn, farm, pyramid, temple, lighthouse, camp, market, ruins, stone circle, open land), **Time of day** (dawn, morning, noon, golden hour, evening, night), **Weather** (clear, cloudy, rain, snowfall, fog), **Camera** (front, side, high up, along the path, far back, low, close to the building, bird's-eye), **Shape** (vertical 9:16, wide 16:9, square), **Size of the land** (small, medium, large) and **Scattered about** (flowers, bushes, rocks, logs, mushrooms, fences, lamp posts, crates, haystacks, pumpkins, tents, signposts, flags, graves, statues, ponds, boats; none, a few, some, lots), plus trees, hills, a path and clouds. 🎲 Another land gives a new seed (the same recipe and seed always give the same land); ✨ Surprise me picks everything. The middle of every land is a flat open place for your blocky characters to stand in front of. "↻ Build another like this" on a saved world starts from its recipe (kept on this Mac, `prefs.bwWorlds`; a recipe saved before the wider maker is still read).
2. **🧱 Make blocky props**, three ways in one window (like the 3D prop maker): **Pick a prop** (more than 60 recipes in five groups, Nature, Buildings, Furniture, Outdoors and Fun, each with its own sliders and choices, seen as you change them, 🎲 Surprise me, Turn), **Block by block** (a grid of 8, 12 or 16 blocks to paint layer by layer with any of the 50 blocks, with mirror, pick, erase, copy layer up, and "Start from" any recipe to change it) and **A whole set** (Village, Forest, Farm, Castle, Desert and jungle, Rooms, Winter, Fun: several matching props at once). Each is saved as a **3D model** (tags `blocky prop`, `prop`, its group) that the 3D player shows like any 3D thing. It is also under Catalog → Images → Make a 3D model → Build from skeleton → Build a prop → Blocky props.

Both are tabs of **Workshop → Blocky 3D art** (**Blocky world maker**, **Blocky prop maker**), whose Overview is this add-on's page and lists the blocky characters too.

## Licences and the open-licence commitment

Every block picture is painted in code (`world-blocks.js`) from colours and noise: **our own**, nothing of Mojang's or of any texture pack. The land, the trees, the house and the other shapes are our own designs. No name of Mojang's is used. glTF 2.0 (the prop files) is an open format.

## How it works

- `page/world-tiles.js` + `page/world-blocks.js`: the 64 block pictures (16×16 pixels, one 128×128 atlas, painted in code) and the table of 50 blocks.
- `page/world-gen.js`: `bwGenerate(spec)`: heights from smooth noise with a flat open place in the middle, the lands (`BW_BIOMES`), water, sand beaches, levelled ground for buildings. `page/world-structures.js`: the main building or village (`BW_CENTRES`), the path, trees kept off the open place, the buildings, the water and the front of the cameras, the things scattered about (`BW_SCATTER`) and clouds. Everything standing on the land is a prop recipe put there by `bwPlaceProp`.
- `page/world-mesh.js`: `bwMeshVoxels` (only the faces that show; water apart; the thin parts of props too), `bwMeshProp` (cells and thin boxes, cut into pieces of at most 16 pixels so a picture never runs into the next), `bwGlb` (a prop as a .glb: one mesh, the atlas as its picture, one block = one metre).
- `page/world-props.js` (how a recipe is described, shared choices and shapes) with `world-props-nature.js`, `-buildings.js`, `-things.js`: the recipes. `page/world-render.js`: the picture of a land (sky, stars, six times of day, weather, fog, eight cameras) and the small pictures of props.
- `page/world-builder.js` (the world window), `page/prop-builder.js` (the props window), `page/prop-editor.js` (block by block), `page/blocky-world.js` (the Workshop page, the tab pictures).

## Notes

- A land is a picture, not a 3D scene: the characters are placed in front of it like on any background. A shared 3D scene (moving camera, characters walking over the land) would need the 3D player to hold several models in one scene; not done.
- A prop's catalog picture is a front view (like any 3D model's); turn it with its View angle.
- The scripts and styles are read by the studio **at start**: restart it after adding or changing the file list in `addon.json`.
