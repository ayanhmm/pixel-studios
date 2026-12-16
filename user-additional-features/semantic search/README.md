# Semantic search (an add-on)

Finds things by what they mean, not only by the words in their names: "the sea" finds a picture described as "ocean
waves on a beach". By default it reads the Catalog's pictures, sounds and videos; the owner can turn on any of the
studio's search sources (projects, videos, movements, poses, aspects, templates, blocks, instructions, creation styles,
guides, the drawing desk's ready-made shapes, and any other add-on's) and choose which fields of each are read. Added 2026-12-13 (the owner: "for now we only set up the common layout - the
connections tab - the functioning - etc"). This is the framework only: no model ships with it and nothing is downloaded.
The meaning comes from an **embedder**, a locally hosted model you add yourself (see the guide's
`docs/guide/08-local-models.md`, role Embedder).

## Where it is

- **Connections → AI agents → Semantic index**: choose the embedder (or Off), which sources it reads and which of their
  fields (a box for each; 2026-12-16, the owner: "allow the user to choose whatever he wants indexed - he can choose
  images, inside images, he can choose tags/names/desc/etc"), see how much of each is read, the
  lowest score a result needs and the score that counts as a close match, and 🔄 Rebuild. The embedders themselves are
  added below it (＋ Add, as for any locally hosted model). The studio lists this tab itself, so it is there without this
  folder too; then it says who to ask for it (the studio's usual contact-admin box).
- **Catalog → Pictures / Sounds / Videos → 🧭 By meaning**, beside the search box. Without this folder it opens the
  contact-admin box; without an embedder it points to the Semantic index tab.
- **The studio's one search**, `GET /api/search?source=…&q=` (core, `pixelstudios.search`): what Auto-pilot's
  search_studio and the AI agents use instead of reading whole lists. Sources turned on here are searched by meaning, the
  others by words. Auto-pilot's Catalog search (`GET /api/catalog/search?by=meaning`) goes by meaning too, and by words
  for a list turned off here. Neither imports this add-on.

## What it reads, and when

For each source turned on, each item's kind in plain words first ("sound effect: …", "guide: …", "ready-made shape: …"),
then the fields ticked, in the source's order (`IndexSource.text` in the studio; for the Catalog this is the same text as
before sources could be chosen, so an index read then stays valid). Hidden items are left out; the files themselves are
never read. Each entry is keyed `<source>/<id>` and keeps a fingerprint of that text, so:

- a new item is read once; an edit reads only that item again; a deleted one is dropped;
- a check every few seconds (when the studio changed), once a minute anyway, and one before each search fix only what
  differs; a source turned off is dropped, one turned on is read;
- a search skips anything no longer in the Catalog;
- choosing another embedder keeps a separate index for it (`index-<embedder>.json`); Rebuild reads everything again.

## Files

- `addon.json`: id `semantic-search`, server `pixelstudios.addons.semantic.SemanticSearchAddOn`, `page/semantic-index.js`.
- `server/` (see its README): the index and its routes. `GET /api/semantic-index` (with `sources`: each one's
  on, fields, all_fields, total, indexed; `by_kind` kept for older pages); `POST /api/semantic-index {provider?,
  min_score?, close_score?, sources?: {<id>: {on?, fields?}}}` (`""` is Off); `POST /api/semantic-index/rebuild`.
  Searching is the studio's own `GET /api/search` and `GET /api/catalog/search?q=&kind=&tags=&by=meaning|words&limit=`.
- Settings: `settings.json` keeps `sources` only for those the owner changed; one never set keeps its default (the
  Catalog's three on, the rest off: big features are opt-in), and no `fields` means all of them. Settings from before
  read as the default.
- `page/` (see its README): the Semantic index tab.
- Data: `user-data/semantic-index/` (settings.json and one index per embedder), kept apart from `user-data/models/`, where
  the embedders live. Neither is in git.

## Tests

`test/` (group `semantic_search`), with the studio's stand-in embedder (`src/test/resources/fake_embedder.py`).
