# Semantic search (an add-on)

Finds Catalog pictures, sounds and videos by what they mean, not only by the words in their names: "the sea" finds a
picture described as "ocean waves on a beach". Added 2026-12-13 (the owner: "for now we only set up the common layout - the
connections tab - the functioning - etc"). This is the framework only: no model ships with it and nothing is downloaded.
The meaning comes from an **embedder**, a locally hosted model you add yourself (see the guide's
`docs/guide/08-local-models.md`, role Embedder).

## Where it is

- **Connections → AI agents → Semantic index**: choose the embedder (or Off), see how much of the Catalog is read, the
  lowest score a result needs and the score that counts as a close match, and 🔄 Rebuild. The embedders themselves are
  added below it (＋ Add, as for any locally hosted model). The studio lists this tab itself, so it is there without this
  folder too; then it says who to ask for it (the studio's usual contact-admin box).
- **Catalog → Pictures / Sounds / Videos → 🧭 By meaning**, beside the search box. Without this folder it opens the
  contact-admin box; without an embedder it points to the Semantic index tab.
- **Auto-pilot's Catalog search** asks the same studio search (`GET /api/catalog/search?by=meaning`), so it finds by
  meaning too when this is set up. It never imports this add-on.

## What it reads, and when

Each item's kind in plain words first ("sound effect: …", "picture: …", "character: …"), then its name, description,
other names and tags (`CatalogSearch.text` in the studio). Hidden items are left out; the files themselves are never read.
Each entry is tied to the item's Catalog id and list and keeps a fingerprint of that text, so:

- a new item is read once; an edit reads only that item again; a deleted one is dropped;
- a check every few seconds (only when the Catalog changed) and one before each search fix only what differs;
- a search skips anything no longer in the Catalog;
- choosing another embedder keeps a separate index for it (`index-<embedder>.json`); Rebuild reads everything again.

## Files

- `addon.json`: id `semantic-search`, server `pixelstudios.addons.semantic.SemanticSearchAddOn`, `page/semantic-index.js`.
- `server/` (see its README): the index and its routes. `GET /api/semantic-index`; `POST /api/semantic-index {provider?,
  min_score?, close_score?}` (`""` is Off); `POST /api/semantic-index/rebuild`. Searching is the studio's own
  `GET /api/catalog/search?q=&kind=&tags=&by=meaning|words&limit=`.
- `page/` (see its README): the Semantic index tab.
- Data: `user-data/semantic-index/` (settings.json and one index per embedder), kept apart from `user-data/models/`, where
  the embedders live. Neither is in git.

## Tests

`test/` (group `semantic_search`), with the studio's stand-in embedder (`src/test/resources/fake_embedder.py`).
