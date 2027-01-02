# 3D player: its data

- `configs/catalog/movements/<id>.json`, `configs/catalog/poses/<id>.json`: the ready 3D movements and poses, one card each (2027-01-02; they were `server/movements/`). `order` keeps them in the order the Catalog shows.
- `configs/catalog/aspects/3d-parts.json`: the movable parts only a 3D body has (body, hands, feet, every finger and toe, the face shapes), as one set (`{"cards": [...]}`), in the order shown.

- `configs/lists/3d-*.json` (2027-01-02): the 3D lists the page and a rendered scene read (`globalThis.LISTS`): `3d-times-of-day.json` (the times of day), `3d-colour-looks.json` (a shot's colour looks), `3d-materials.json` (what a thing can be made of: the studio's own three and the simple ones, the same as the prop maker's), `3d-measured-materials.json` (the measured ones, from the Physically Based database, CC0). Names and plain values only: what each one does is drawn by the page, found by its id. The add-ons inside this one keep theirs in their own `resources/configs/lists/` (lands, towns, ready scenes).

The studio reads them with its own cards (`config/CardFiles`, `Config.builtinCards`) and marks each `builtin`; they are in Catalog → Templates while this add-on is installed, and go with it. What a movement's steps do is drawn by the player's page code (`page/`), found by each step's `kind` and part.
