# Semantic search: server

The server part of the Semantic search add-on. This package only plugs it into the studio; the work is in the folders
beside it.

## Classes

- `SemanticSearchAddOn`: starts the index, its routes, what it tells the page (`config["semantic-search"].ready`) and the
  studio's search by meaning (`AddOns.Meaning`).

## Depends on

`api`, `service`, `web`, and the studio's `addons` and `http`.

## Used by

The studio, which makes it from the class name in `addon.json`.

## Tests

`semantic search/test/` (through the running studio).
