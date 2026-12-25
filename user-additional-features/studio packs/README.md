# Studio packs

A pack is a folder of things the studio's authors made (so they are free to share): pictures drawn in code, movements, templates (each brings the movements it uses), Auto-pilot workflows (each brings the guides its steps read), guides, creation styles and agent instructions so far; sounds, drawing-desk shapes and captions are still to come. The **Studio packs** page lists the packs, lets you tick what you want and imports it into your own cards (edit or delete them as you like). The **Create pack** tab turns your own cards into a pack.

- Only things we made ourselves go into a pack: nothing taken from Openverse, Wikimedia Commons, Kenney or LottieFiles, and no private details. The packs are in the repo, so a clone already has them.
- Importing never overwrites: a card you already have (same title) is marked and skipped. Each imported card says `from pack: <name>`.
- Importing calls the studio's own card routes (the same as pressing Create), so names and limits are checked in one place.
- Without this folder the Studio packs page isn't there; everyone's own cards stay as they are.

## Pack format

`user-studio-packs/<pack>/manifest.json`: `{name, description, version, licence, by, credits, made, items: [{kind: guides | styles | instructions | captions | shapes | sounds | images | movements | templates | workflows | blocky | blockyworld, ref, title, group, data: {title, text, group|header, when?}}]}`. `files/` beside it is kept for pictures and sounds later. 3D models are not in the plan yet (they are big: a separate downloadable pack, undecided).

## Folders

- `addon.json`: what the studio shows for it.
- `server/`: reads and writes the pack files (`/api/studio-packs/packs`).
- `page/`: the Studio packs page.
- `user-studio-packs/`: the packs.

## Tags, sources and the showcase filter

- A pack has tags of its own (set when it is created, or later with ✎ Edit tags, starter packs too); each item may have tags. The Showcase filters by tags and by how much you already have: Not imported, Partly imported, Imported (cards are matched by title).
- Every imported card says where it came from: guides, styles and instructions get `by: studio pack: <name>`; pictures get the source tag `studio pack` and the tag `from studio pack`; movements and templates get the tag `from studio pack`. Cards that came from a pack are not offered again in Create pack.
- `page/pack-kinds.js` says, per kind, which cards could go in a pack, how one is written and how it is made again. A template's movements are imported first and its movement ids are rewritten to the new ones (a movement you already had by that name is used).
- The starter packs were made from our own catalog with a script that left out anything third-party (Openverse, Commons…), pictures with a credit, and anything naming a private detail.

- Sounds and captions (2026-12-24): `sounds` items keep their file in the pack's `files/` folder (`GET /api/studio-packs/packs/<id>/files/<name>` answers it as base64; the page uploads it with the catalog's own audio upload, then sets description, aliases, tags and source); `captions` items are Captions & hashtags cards (`POST /api/library`). Both are made by hand into packs for now, not from Create pack.
- Blocky props (2026-12-25): `blocky` items hold a recipe of the Blocky prop maker (`data: {recipe, values?, name, what}`), made again as a 3D thing by that add-on's `makeProp` (`page/pack-blocky.js`); without the Blocky world maker add-on they can't be ticked. The eight `blocky-*` packs were the prop maker's whole sets.
- Blocky worlds (2026-12-25): `blockyworld` items hold a land's recipe (`data: {world: {biome, water, centre, time, weather, view, shape, size, seed, trees, hills, path, clouds, scatter}, name, what}`), built again by that add-on's `makeWorld` as a picture to use behind a scene, with its recipe kept so it opens as a 3D place (`page/pack-blocky.js`). Packs `blocky-worlds-lands` (8 lands) and `blocky-worlds-moods` (6 weathers and lights). A page check compares every item with the maker's own choices.
