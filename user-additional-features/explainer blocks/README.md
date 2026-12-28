# Smart overlays (add-on)

Blocks drawn into a scene for explainer videos (2026-12-13, the owner): a quiz with a countdown and its answer, a timeline
that slides along, bar and line charts and counted-up numbers, comic panels with speech bubbles and a moving camera, a
map with pins and a route, and a Manim maths clip. Up to 3 per scene, each at a moment of the scene (its start, a word of
its narration, another block's moment), set in a scene's template editor → Blocks → **📊 Smart overlays** (since 2026-12-27; under Staging before) and shown playing in Catalog →
Templates → Smart overlays. The user guide is `docs/guide/14-add-ons.md`.

- `core/`: timing (every movement an @keyframes from the scene's start, so any frame can be drawn on its own), SVG and
  number helpers, and the list of blocks.
  A block lists its parts' colours and sizes (`colours`, `sizes`) and asks for them as it draws (`core/look.js`).
- `page/`: what the studio asks of the add-on (a scene's blocks, its layer, the scene's pop-up, the Catalog tab).
- `server/`: the video's `explainers` field: its checks, and its form in a video document (scene numbers, picture names).
- `user-accessible-functionalities/`: one folder per block, each an add-on of its own. Take one away and the rest work.
- `test/`: test group `explainer_blocks`.

Opt-in: a scene without blocks is drawn exactly as without the add-on. Without the add-on the scene's button and the
Catalog tab stay and open the contact-admin box. More map outlines than the built-in World, and Manim, are set up by the owner in user-data (the
studio downloads nothing).

(2026-12-18) A block may give `sampleNow()` instead of a fixed `sample` (the Catalog tab's `xbSample`), for a sample that comes from the studio.
