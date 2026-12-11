# Built-in templates

The blocks and templates that come with the studio: part of the app, not user data. They can't be changed in the studio; ⧉ Duplicate one to make your own, which is saved in `user-data/catalog/`. Read once at start by `Templates` (`src/main/java/pixelstudios/templates/`), with the same reader as the owner's own files.

## Files

- `kinds.json`: `{kinds: [[kind, name, what it is], …]}`, the kinds of block in the order the page shows them.
- `blocks/<kind>/<id>.json`: one block each: `{id, kind, order, name, motion, note, settings, instruction}`, and for some `needs` or `move`. `settings` is a list of `{key, label, type, default, …}`; `instruction` is what a renderer or a model follows, with `{key}` where a setting's value goes.
- `templates/<id>.json`: one template each: `{id, order, name, note, slots: {kind: block id}}`, and for some `settings: {kind: {key: value}}`.

The file name is the id. The owner's own files use the same folders; their blocks are `{id, kind, base, name, note, values}` (`base` is the built-in block it moves like).

## Order

`order` is a number: blocks are listed smallest first (one numbering across all kinds), and templates likewise (a numbering of their own). They go up in tens, so a new one fits between two others. It only sorts the files and is not part of what the API gives.

A new kind of block also needs its name in `Templates.SLOTS` or `Templates.BLOCK_KINDS`, or its folder isn't read.
