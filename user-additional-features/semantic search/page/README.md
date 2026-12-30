# Semantic search: page

What this add-on adds to the studio's page.

## Files

- `semantic-index.js`: Site Settings → Semantic index (and the older Connections → AI agents → Semantic index tab) when
  the add-on is there: the embedder to use, how much of each source is read, how many changes wait in the to-do list,
  what it reads, the lowest and close-match scores and 🔄 Rebuild. "How the index is kept" (closed at first): the most
  index files, the most changes before they're read in the background, the switch "Check everything by itself when
  needed" and "Check everything now". The studio's `connections/semantic-index.js` draws the tab without the add-on.

## Depends on

The studio's page helpers (`api`, `connLocalSection`, `connWireLocal`, `call`).

## Used by

The studio's page, through `addon.json`.

## Tests

`semantic search/test/` (the routes); the page is checked by hand.
