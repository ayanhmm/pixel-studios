# Blocks

One folder per block, each an add-on of its own (`addon.json`, `page/<block>.js` calling `xbRegister` once; map and
Manim clips also have a server part). Blocks never use each other; each needs only this add-on's `core/`. To add a
block: a new folder here (its `addon.json` has its `name`, `what` and `order`, and `block_name` when its card's name
differs from the add-on's: since 2027-01-02 the page reads them only from there), and its name in `server/validation/ExplainerCheck.java` (BLOCKS, and its data's checks).
