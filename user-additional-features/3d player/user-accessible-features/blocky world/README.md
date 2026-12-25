# 🌍 Blocky world maker (a part of the 3D player, 2026-12-25)

Two things for blocky-world style videos, both of our own design, made in the page (no Python, no server part, no third-party code; three.js (MIT) is the 3D player's):

1. **🌍 Build a blocky world**: a land made of blocks, seen from a camera angle, saved as a **picture** in Catalog → Images (tags `background`, `place`, `blocky world`, the land and the time of day) to use behind a scene. Pick the **land** (meadow, forest, desert, snow), the **time of day** (morning, noon, evening, night with stars and a moon), the **camera** (front, side, high up, along the path), the **shape** (vertical 9:16, wide 16:9, square), trees and hills, and whether there is a river, a house, a path to it and clouds. 🎲 Another land gives a new seed (the same recipe and seed always give the same land). The middle of every land is a flat open place for your blocky characters to stand in front of. "↻ Build another like this" on a saved world starts from its recipe (kept on this Mac, `prefs.bwWorlds`).
2. **🧱 Make blocky props**: tick trees (oak, pine), a cactus, a house, a well, a chest, a torch, a fence, a boat, a campfire, a big mushroom or a crate; each is added as a **3D model** (tags `blocky prop`, `prop`) that the 3D player shows like any 3D thing. It is also under Catalog → Images → Make a 3D model → Build from skeleton → Build a prop → Blocky props.

Both appear as Workshop tabs of the 3D player (**Blocky world maker**, **Build a blocky world**, **Make blocky props**).

## Licences and the open-licence commitment

Every block picture is painted in code (`world-blocks.js`) from colours and noise: **our own**, nothing of Mojang's or of any texture pack. The land, the trees, the house and the other shapes are our own designs. No name of Mojang's is used. glTF 2.0 (the prop files) is an open format.

## How it works

- `page/world-blocks.js`: the 27 block pictures (16×16 pixels, one 128×128 atlas) and the block table.
- `page/world-gen.js`: `bwGenerate(spec)`: heights from smooth noise with a flat open place in the middle, a river, sand beaches, a house standing level, a path, trees (oak, pine, cactus) kept off the open place, the path, the house, the water and the front of the cameras, and clouds.
- `page/world-mesh.js`: `bwMeshVoxels` (only the faces that show; water apart), `bwMeshProp` (cells and thin boxes), `bwGlb` (a prop as a .glb: one mesh, the atlas as its picture, one block = one metre).
- `page/world-props.js`: the props as cells and boxes. `page/world-render.js`: the picture of a land (sky gradient, stars at night, fog, camera presets, time-of-day tint) and the small pictures of props.
- `page/blocky-world.js`: the two builders, the Workshop page, the tab pictures.

## Notes

- A land is a picture, not a 3D scene: the characters are placed in front of it like on any background. A shared 3D scene (moving camera, characters walking over the land) would need the 3D player to hold several models in one scene; not done.
- A prop's catalog picture is a front view (like any 3D model's); turn it with its View angle.
- The scripts and styles are read by the studio **at start**: restart it after adding or changing the file list in `addon.json`.
