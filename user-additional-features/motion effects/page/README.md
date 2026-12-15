# page

- `motion-effects.js`: the hooks the studio calls (`ADDONS["motion-effects"]`): `sceneText`, `castPath`,
  `castPathFields` (shows Smooth curve / Turns along the way on a cast path) and `effects`.
- `catalog-tab.js`: Catalog → Templates → ✦ Motion effects (registered with the studio's `addOnTplTab`): a card per
  look, played with the studio's template preview on hover or when pressed (only when pressed if the device asks for
  less motion). An effect's look may carry `sample`, the words its card shows.
- `motion-effects.css`: that tab's cards.
