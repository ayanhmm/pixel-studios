# 3D player: its data

- `configs/catalog/movements/<id>.json`, `configs/catalog/poses/<id>.json`: the ready 3D movements and poses, one card each (2027-01-02; they were `server/movements/`). `order` keeps them in the order the Catalog shows.
- `configs/catalog/aspects/3d-parts.json`: the movable parts only a 3D body has (body, hands, feet, every finger and toe, the face shapes), as one set (`{"cards": [...]}`), in the order shown.

The studio reads them with its own cards (`config/CardFiles`, `Config.builtinCards`) and marks each `builtin`; they are in Catalog → Templates while this add-on is installed, and go with it. What a movement's steps do is drawn by the player's page code (`page/`), found by each step's `kind` and part.
