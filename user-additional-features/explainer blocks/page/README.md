# page

`explainer-blocks.js`: `ADDONS["explainer-blocks"]` (sceneSettings, sceneLayer, sceneReady, edit, catalog, count), the
scene's pop-up (its blocks, when each comes, where it sits, its look and its own fields, the scene playing beside them;
saved to the video's `explainers` with undo; it can open with a block already added). `explainer-blocks.css`: their styles.

`look-fields.js` (2026-12-28): the Look settings, drawn from each block's own `colours` and `sizes`: a new part needs only a line
in the block (and its name in `server/validation/OverlayLook.java`; the node test holds the two to each other).

`catalog-tab.js` (2026-12-17): Catalog → Templates → Smart overlays, like Template blocks: tabs (Charts and data,
Quizzes and stories, Clips), a search box, cards, and the studio's play area (`templates-ui/play-area.js`). A card's ⋮
has ✎ Change and try (its fields and look on a sample) and ＋ Add to a scene… (a video and a scene made from a template,
then the scene's pop-up with the block added); the heading's ＋ asks for the block first.
