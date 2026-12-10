# Pixel Studios 3D character maker: server

The server part of the add-on: bakes a character's sliders, colours and outfit into a .glb with `tools/make-body.py`, and keeps the spec a saved character was made from. One class, so it has no layers of its own.

## Classes

- `Characters3dAddOn`: the routes under `/api/3d-characters/`, and old previews removed.

## Depends on

The 3D player's `api`; the studio's `addons`, `catalog`, `store`, `store.dao`, `http`, `util`.

## Used by

The studio's add-on loader.

## Tests

`../../../test/`: the groups `addons_3d`, `builder_preview_cleanup`.
