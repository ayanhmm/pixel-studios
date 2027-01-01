# Semantic search: page

What this add-on adds to the studio's page.

## Files

- `semantic-index.js`: Site Settings → Semantic index, when
  the add-on is there: the embedder to use, how much of each source is read, how many changes wait in the to-do list,
  what it reads, the lowest and close-match scores and 🔄 Rebuild. "How the index is kept" (closed at first): the most
  index files, the most changes before they're read in the background, the switch "Check everything by itself when
  needed" and "Check everything now". Connections → AI agents → Semantic index is the studio's own (`connections/agent-tabs.js`).

## Depends on

The studio's page helpers (`help`, `call`).

## Used by

The studio's page, through `addon.json`.

## Tests

`semantic search/test/` (the routes); the page is checked by hand.
