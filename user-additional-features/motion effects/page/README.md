# page

- `motion-effects.js`: the hooks the studio calls (`ADDONS["motion-effects"]`): `sceneText`, `castPath`,
  `castPathFields` (shows Smooth curve / Turns along the way on a cast path) and `effects`.
- `catalog-tab.js`: Catalog → Templates → ✦ Motion effects (registered with the studio's `addOnTplTab`). Since
  2026-12-17 it looks like Template blocks: a tab per effect, a search box, a card per look in the studio's `.tp-card`
  style, and the studio's play area (`templates-ui/play-area.js`): pressing a card plays it there. A card's ⋮ has
  ✎ Change and try (its settings on a sample, then ＋ Make a block with these) and ＋ Make a block with it (a big text or
  captions block with that look); the heading's ＋ picks a look first. An effect's look may carry `sample`, the words its
  card shows.
- `motion-effects.css`: nothing of its own now (the cards are the studio's).
