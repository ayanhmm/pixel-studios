# 3D player: server

The server part of the 3D player add-on. `Player3dAddOn` plugs it into the studio and connects the parts; each sub-folder is one layer:

- `web/`: the routes.
- `api/`: what the player offers, also to the add-ons it holds.
- `service/`: adding models, and putting the player inside a scene.
- `validation/`: checks of a model file and of its form.
- `movements/`: the ready movements, poses and movable parts.
- `dao/`: where the models are.

No two of these use each other both ways. The add-ons it holds (`../user-accessible-features/`) use only `api`, and nothing here uses them, so each can be removed on its own.

## Classes

- `Player3dAddOn`: the add-on's entry (named in `addon.json`).

## Depends on

`web`, `service`, `movements`, `dao`, `api`; the studio's `addons`, `http`.

## Used by

The studio's add-on loader.

## Tests

`../test/`: the groups `addons_3d`, `builder_preview_cleanup`.
