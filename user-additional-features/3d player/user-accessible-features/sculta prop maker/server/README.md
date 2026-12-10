# Sculta prop maker: server

The server part of the add-on: lists its prop recipes (in `recipes/`, and the owner's in user-data) and keeps new ones. Sculta is GPL-3.0 and stays in this folder. One class, so it has no layers of its own.

## Classes

- `ScultaPropMakerAddOn`: the routes under `/api/sculta-prop-maker/`.

## Depends on

The 3D player's `api` (field names); the studio's `addons`, `config`, `http`, `util`.

## Used by

The studio's add-on loader.

## Tests

`../../../test/`: the group `sculta_prop_maker`; the Node test is in `../tests/`.
