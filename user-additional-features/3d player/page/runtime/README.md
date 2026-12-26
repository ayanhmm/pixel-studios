# The 3D player's runtime

Plain scripts, loaded in this order by the studio's page (`addon.json`), by `look.html`, and joined into each rendered 3D scene by `server/service/SceneEmbedderImpl.java`: a new part goes in all three.

- `three-loader.js`
- `skeleton-names.js`
- `face-and-keys.js`: face shapes, keys, kinds, and `PS3D.blend` (smooth starts, ends and loops)
- `wearables.js`
- `model.js`
- `orbit.js`
- `scene-driver.js` (`PS3D.mountAll` live previews, `PS3D.stillAll` everything 3D held at one moment, `PS3D.boot` inside a render)
