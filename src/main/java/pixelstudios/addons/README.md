# How add-ons plug in

Finds the installed add-ons and lets them add routes and features. The core reaches an add-on only through this package; each add-on's code is in `pixelstudios.addons.<name>`, in its own folder under `user-additional-features/`.

## Classes

- `AddOns`: finds each `addon.json`, creates its server class, and holds the interfaces add-ons implement. `AddOns.Meaning` is the search by meaning the semantic search add-on gives.
- `IndexSource` (2026-12-16): one kind of thing the studio search reads (id, label, about, its named fields and its items). `AddOns.Indexable` is the interface an add-on implements to offer its own (the drawing desk's ready-made shapes); core `search` gathers them. `AddOns.Meaning.indexed()` says which sources the semantic index reads.
- `AddOnData`: what the installed add-ons add to the studio (files, fields, movements, poses and settings).

## Depends on

`config`, `http`, `util`.

## Used by

`ai`, `app`, `catalog`, `connections`, `imports`, `projects.validation`, `store`, `store.backup`, `videos`, `videos.service`, `videos.validation`, `voices`, `web`. Many of the add-ons (`pixelstudios.addons.<name>`, in `user-additional-features/`).

## Tests

`src/test/java/pixelstudios/web/addons/` (groups `addons` and `addon_start_scripts`). Each add-on's own tests are in `user-additional-features/<name>/test/`.

`AddOns.route` and `AddOns.openApi` are the one place outside `web` where requests are routed: it is where add-ons plug their own routes in.
