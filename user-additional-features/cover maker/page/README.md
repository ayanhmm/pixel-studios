# Cover maker: page scripts

Loaded in the order `../addon.json` lists them (one shared global scope).

- `layout.js`: state and drawing the cover (2026-12-29: a scene drawn as a still, `sceneStill` and `stageCanvas`, moved into the core, `static/js/scene-render/still.js`, so the overview sheet can use it too; the cover maker uses it from there and works as before)
- `sizes.js`: cover sizes
- `poses.js`: posed characters
- `editor.js`: the editor
- `video-dialog.js`: a video's cover pop-up
- `templates-page.js`: Branding → Thumbnails
- `covers.js`: a video's covers; registers the add-on

The side tabs, sliders and colour boxes are the shared ones (`static/styles/popups/maker-parts.css`, `static/js/ui/maker-parts.js`). `makeCover` (covers.js) makes a cover without the desk, for Auto-pilot.
