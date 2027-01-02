# Blocky world: its data

- `configs/lists/` (2027-01-02): `3d-blocky-lands.json`: the lands a blocky world can have (the blocks on top and under, how thick the trees stand), by id. Which trees grow stays in the page (`BW_TREES` in `page/world-gen.js`), found by the land's id.

Read by the studio at start with its own lists (`config/Lists`); the page gets them from `/lists.js`, and a rendered scene carries the same ones (the 3D player's `server/service/RenderLists`). They go when this add-on goes. Never change an id: saved worlds and scenes use it.
