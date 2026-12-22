# Data to look at after "Platform wide bug fixes" (2026-12-21)

A list for a later session that moves the owner's own data on their Mac to what this PR changed. **Nothing here is needed for
the studio to keep working**: every change is backward compatible, so old data opens and works as it is. Each line says what
could be moved, where it lives in `user-data/`, and what points at it (all of that has to change together, or links break).

Rules for whoever does it: make a backup first (⚙ ▾ → Storage → Back up), work on a copy before the real folder, never open
`user-data/accounts/` or `user-data/youtube-client.json`, and stop the studio while files are moved.

## 1. Item ids: 6 hex digits → 16 (optional)

New items get ids like `img-3f9a0c1b7e2d4a56` (kind, `-`, 16 hex digits). Items made before keep ids like `img-0a1b2c`, and
both kinds of id work everywhere (`Util.ID_TAIL`). Moving old items to 16-digit ids is optional and touches many files, so do
it one kind at a time, or not at all.

| Kind | Id | Kept in | Pointed at from |
|---|---|---|---|
| Pictures | `img-` | `media/image-library/*.json`, `media/image-index.json`, `media/transparency.json` | videos' `images`, scenes' `image_refs` and `images`, projects' `images`, variants (`v-`), ideas, Auto-pilot chats, semantic index |
| Sounds | `aud-` | `media/audio/` records | scenes' sounds and sound triggers, videos' music, voice studio pieces |
| Catalog videos | `vid-` | `media/videos/` records | scenes, film editor projects |
| Videos | `r-` | `work/reels/<title>--<id>/reel.json` (the id is in the folder name too) | builds (`work/builds/…/<video>--<clip>.json`), projects' video lists, reviews (`rv-`, `rc-`), scores (`sc-`), Auto-pilot chats and workflow runs, bin entries |
| Your templates and blocks | `t-`, `b-` | `catalog/templates/`, `catalog/blocks/` | videos' and scenes' `template`, workflows |
| Movements, poses | `mv-`, `ps-` | `catalog/movements/`, `catalog/poses/` | scenes, pictures' rigs |
| Ideas, pictures on ideas | `i-`, `p-` | `work/ideas/` | — |
| Scenes (clips), story characters, places and things | `c-`, `s-` | inside each video's `reel.json` and its project | builds (`<video>--<clip>.json`), `?select=` addresses, renders, voices |
| Captions, hashtags libraries | `lib-` and the library's own prefix | `branding/library/` | videos' captions |
| Watermarks | `wm-` | `branding/watermarks/` | projects' and videos' branding |
| Cover templates | `cv-` | the cover maker's data | videos' covers |
| Auto-pilot chats, workflows, runs | `ch-`, `wf-`, `run-` | the Auto-pilot add-on's `user-data/autopilot/` (`chats/`, `workflows/`, `workflows/runs/`) | runs point at workflows; chats point at videos and pictures by id |
| Film editor projects, their media | `fp-`, `m-` | the film editor add-on's data | — |
| Equaliser presets, voice presets | `eq-`, `vv-` | the voice studio add-on's data | videos' equaliser setting, voices |
| Local models | `lm-` | `connections/local-models/` | site settings that pick a model |
| Instagram and YouTube accounts | `ig-`, `yt-` | `accounts/` | **don't touch**: sign-ins are never read |

## 2. Project ids made from the name (optional)

New projects get `proj-` + 16 hex digits. Older projects keep ids made from their name (`space-facts-1a2b`), which still work.
A project's id is in `work/projects/<id>.json`, in its pictures' folder `media/images/project-images/<id>/`, in every video's
`project`, in project settings layouts, in builds and in Auto-pilot chats. Moving one means renaming that folder and changing
all of those together. Links saved in the browser (`/projects/<old id>`) would stop working, so leave them unless the owner
asks.

## 3. Tags get ids (nothing to do)

Tags are still kept as words on each item, so nothing is rewritten. `settings/tag-ids.json` pairs each tag's words with an id
(`tag-` + 16 hex digits); a tag gets its id the first time the page writes it into an address. Optional: give every existing
tag its id at once by sending all tag words to `POST /api/tag-ids` (at most 200 per call). Addresses saved with tag words
(`?filters=tags:blue`) still open.

## 4. Pop-up addresses (nothing to do)

A pop-up opened from an item's card is now in the address by the item's id (`?popup=edit~img-…`). Addresses saved with the
older name form (`?popup=edit_pic3`) still open when one button on the page has that name.

## 5. Feature flags (nothing to do)

New files: `src/main/resources/configs/features/feature-flags.json` (the app's: every add-on `true`), an optional override in
`user-data/configs/features/feature-flags.json`, and the owner's own switches in `user-data/settings/feature-flags.json`,
written by Site Settings → Feature flags. With none of them, every add-on is on as before.
