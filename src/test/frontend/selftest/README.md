# The page's own checks

Run by opening the page with `?selftest=1` (test group `page_checks`). `index.js` runs the areas in this order:

- `page-basics.js`: menus, number boxes, labels, undo
- `scene-drawing.js`: how a scene is drawn
- `film-editor.js`: the film editor add-on
- `page-fixes.js`: small page bugs, the writing desk
- `review-fixes.js`: fixes from the code review of 2026-12-08
- `autopilot.js`: the Auto-pilot add-on's page
- `three-d.js`: the 3D player and the makers inside it
