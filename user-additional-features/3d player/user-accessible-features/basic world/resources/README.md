# Basic world: its data

- `configs/lists/` (2027-01-02): `3d-basic-lands.json`: the lands a basic world can have (colours, rock, roughness, which trees), by id.

Read by the studio at start with its own lists (`config/Lists`); the page gets them from `/lists.js`, and a rendered scene carries the same ones (the 3D player's `server/service/RenderLists`). They go when this add-on goes. Never change an id: saved worlds and scenes use it.
