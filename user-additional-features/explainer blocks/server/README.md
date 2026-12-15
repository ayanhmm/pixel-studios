# server

`ExplainerBlocksAddOn`: the video field `explainers` (scene id → up to 3 blocks), handed to `validation/` and `service/`.
- `validation/ExplainerCheck`: what's wrong with a value (block names, moments, places, looks, each block's data).
- `service/ExplainerDocument`: the field in a video document, by scene number with comic pictures by name, and back (a
  missing scene or a wrong block is left out with a note).

Depends on: the studio's `AddOns`, `Story`, `Records`. Used by: the studio's video saving, export and import.
