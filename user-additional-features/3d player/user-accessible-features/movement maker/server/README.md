# Movement maker: server

The server part of the add-on: the starter pack of movement clips (`clips/starter-clips.json`) as built-in 3D movements. One class, so it has no layers of its own.

## Classes

- `MovementMakerAddOn`: reads the clips.

## Depends on

The 3D player's `api`; the studio's `addons`, `catalog`, `util`.

## Used by

The studio's add-on loader.

## Tests

`../../../test/`: the group `movement_maker`; the importer's Node test is in `../tests/`.
