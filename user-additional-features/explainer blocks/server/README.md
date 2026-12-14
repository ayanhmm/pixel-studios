# server

`ExplainerBlocksAddOn`: the video field `explainers` (scene id → up to 3 blocks). `ExplainerCheck` says what's wrong with
a value (block names, moments, places, looks, each block's data); `ExplainerDocument` writes it into a video document
by scene number with comic pictures by name, and reads it back (a missing scene or a wrong block is left out with a note).
