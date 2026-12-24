# Studio packs: server

- `StudioPacksAddOn`: plugs it into the studio.
- `dao/StudioPackDao`: the pack folders and their manifest.json.
- `web/StudioPacksRoutes`: `/api/studio-packs/packs` (list, read, make, retag, delete, files).

Depends on the studio's `addons`, `http` and `util`.
