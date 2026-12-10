# Prop maker: server

The server part of the add-on: lists the prop recipes (its own in `recipes/`, and the owner's in user-data) and keeps new ones. One class, so it has no layers of its own.

## Classes

- `PropMakerAddOn`: the routes under `/api/prop-maker/`.

## Depends on

The 3D player's `api`; the studio's `addons`, `config`, `http`, `util`.

## Used by

The studio's add-on loader.

## Tests

`../../../test/`: the group `prop_maker`; the generator's Node test is in `../tests/`.
