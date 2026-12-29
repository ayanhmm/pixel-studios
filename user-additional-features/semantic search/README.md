# Semantic search (an add-on)

Finds things by what they mean, not only by the words in their names: "the sea" finds a picture described as "ocean
waves on a beach". By default it reads the Catalog's pictures, sounds and videos; the owner can turn on any of the
studio's search sources (projects, videos, movements, poses, aspects, templates, blocks, instructions, creation styles,
guides, the drawing desk's ready-made shapes, and any other add-on's) and choose which fields of each are read. Added 2026-12-13 (the owner: "for now we only set up the common layout - the
connections tab - the functioning - etc"). This is the framework only: no model ships with it and nothing is downloaded.
The meaning comes from an **embedder**, a locally hosted model you add yourself (see the guide's
`docs/guide/08-local-models.md`, role Embedder).

## Where it is

- **Site Settings → Semantic index**: choose the embedder (or Off), which sources it reads and which of their
  fields (a box for each; 2026-12-16, the owner: "allow the user to choose whatever he wants indexed - he can choose
  images, inside images, he can choose tags/names/desc/etc"), see how much of each is read, the
  lowest score a result needs and the score that counts as a close match, and 🔄 Rebuild. The embedders themselves are
  added below it (＋ Add, as for any locally hosted model). The studio lists this tab itself, so it is there without this
  folder too; then it says who to ask for it (the studio's usual contact-admin box).
- **Catalog → Pictures / Sounds / Videos → 🧭 By meaning**, beside the search box. Without this folder it opens the
  contact-admin box; without an embedder it points to the Semantic index settings.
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
- the studio itself notes each change in a small to-do list (`user-data/settings/search-to-do.txt`, one `<source>/<id>`
  or `<source>/*` line each, never vectors; core `pixelstudios.store.ChangedItems`), also while this add-on is off.
  A search by meaning (the page, Auto-pilot, an agent) first reads what the list names, then searches; when the list
  reaches its most (10, 25, 50 or 100, default 25) it is read in the background in groups of that size. A single edit
  never wakes the model by itself, and nothing compares every item on a timer any more (2026-12-29, the owner). A line
  goes only once its index file is saved and the item hasn't changed since; when the model fails, the lines stay and
  it is tried again 30 s later. While a big batch is read, a search answers from what is ready and says "Still reading
  new items";
- a full check compares every fingerprint and sends the model only what differs. It runs by itself only when the index
  is first made, after a backup is brought back, when the embedder changes, or when the to-do list is missing or
  damaged; after a studio update only the lists whose shipped files changed are checked. A normal restart is not one.
  "Check everything by itself when needed" (on by default) can turn these off; then the page says a check is due and
  searches still work. "Check everything now" runs one by hand, one list at a time, never holding the studio's lock for
  all of it;
- a source turned off is dropped (its to-do lines too), one turned on again is read whole;
- a search skips anything no longer in the Catalog;
- each embedder has its own folder of index files; Rebuild forgets everything and reads it all again.

## The index files

`user-data/semantic-index/<embedder>/`: `info.json` (the set in use, how many files, dims, the last sync) and one folder
`set-<files>-<code>/` of binary files `0000.bin` … An item's file is a stable hash (FNV-1a) of `<source>/<id>`, so one
edit writes one file. The number of files is a power of two: 16 to start, doubled when the average file passes 256 KB
(both in `resources/configs/semantic-index.json`), up to the owner's most (64, 256 or 1024, default 1024); past it files
just grow, and they never shrink by themselves. Lowering the most below the number in use joins them at the next save.
Each `.bin`: `PSIX`, format version, dims, item count, then per item its key, list, kind, fingerprint and the raw
32-bit little-endian floats (bit for bit the vectors the model gave), and a CRC32 at the end. Every file is written
beside the old and moved in place; a doubling or joining writes a new set, switches `info.json`, then deletes the old, so
a stop at any step leaves a usable index, and half-written sets are cleaned up at start. A damaged file loses only its
own items, which are read again. An old `index-<embedder>.json` is turned into files once, with no model calls, and
deleted only after the new set has been written and read back the same.

Measured on Linux (2026-12-29, `test/java/unit/IndexTimings.java`, stand-in vectors of 384 dims, `-Xmx256m` as the
studio runs): 100,000 items: first save 0.97 s (1024 files, 151 MB), full check with nothing different 0.17 s, one edit
16 ms (one file), start-up 0.58 s, one search 72 ms, 179 MB of memory. 130,000 items still fit (231 MB); 160,000 don't.

## Files

- `addon.json`: id `semantic-search`, server `pixelstudios.addons.semantic.SemanticSearchAddOn`, `page/semantic-index.js`.
- `server/` (see its README): the index and its routes. `GET /api/semantic-index` (with `sources`: each one's
  on, fields, all_fields, total, indexed; `by_kind` kept for older pages); `POST /api/semantic-index {provider?,
  min_score?, close_score?, sources?: {<id>: {on?, fields?}}, max_files?: 64|256|1024, todo_max?: 10|25|50|100,
  auto_check?}` (`""` is Off); `POST /api/semantic-index/rebuild`; `POST /api/semantic-index/check` (Check everything
  now). The status also gives `waiting` (lines in the to-do list), `files`, `check_needed`, `checking` and `last_sync`.
  Searching is the studio's own `GET /api/search` and `GET /api/catalog/search?q=&kind=&tags=&by=meaning|words&limit=`.
- Settings: `settings.json` keeps `sources` only for those the owner changed; one never set keeps its default (the
  Catalog's three on, the rest off: big features are opt-in), and no `fields` means all of them. Settings from before
  read as the default.
- `page/` (see its README): the Semantic index panel; the two mosts and the switch are in "How the index is kept",
  closed at first.
- `resources/configs/semantic-index.json`: the start number of files, the size that doubles them, and which shipped
  files count as a studio update.
- Data: `user-data/semantic-index/` (settings.json and one folder per embedder), kept apart from `user-data/models/`, where
  the embedders live. Neither is in git.

## Tests

`test/` (groups `semantic_search` and `semantic_index`, and unit tests in the studio's `unit` group), with the studio's stand-in embedder (`src/test/resources/fake_embedder.py`).
