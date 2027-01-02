# 3d scenes: its data

- `configs/lists/` (2027-01-02): `3d-towns.json`: the ready towns (a name and the recipe of the land); `3d-ready-scenes.json`: the ready scenes' names, what happens, how many play and whether a thing is needed. Each ready scene's plan stays in the page (`SC3_PLANS` in `page/desk-ready.js`), found by its id.

Read by the studio at start with its own lists (`config/Lists`); the page gets them from `/lists.js`, and a rendered scene carries the same ones (the 3D player's `server/service/RenderLists`). They go when this add-on goes. Never change an id: saved worlds and scenes use it.
