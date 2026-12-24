# Studio packs: dao

- `StudioPackDao`: reads and writes the packs in `user-studio-packs/<id>/manifest.json` (atomic writes, plain ids only, 20 MB cap) and says where a pack's `files/` folder is.
