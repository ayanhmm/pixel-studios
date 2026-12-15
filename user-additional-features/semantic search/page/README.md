# Semantic search: page

What this add-on adds to the studio's page.

## Files

- `semantic-index.js`: Connections → AI agents → Semantic index when the add-on is there: the embedder to use, how much of
  the Catalog is read (by list), what it reads, the lowest and close-match scores and 🔄 Rebuild, then the embedders
  themselves (the studio's locally hosted list for this tab). The studio's `connections/semantic-index.js` draws the tab
  without the add-on.

## Depends on

The studio's page helpers (`api`, `connLocalSection`, `connWireLocal`, `call`).

## Used by

The studio's page, through `addon.json`.

## Tests

`semantic search/test/` (the routes); the page is checked by hand.
