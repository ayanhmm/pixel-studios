# 🧱 Prop maker (a part of the 3D player, 2026-12-09)

The studio's **own** generator for simple 3D props: swords, shields, bows, spears, maces, gadas, wheels, pillars, thrones, crowns and lanterns, from sliders, colours and materials. **No third-party code, nothing downloaded**, free to share. It lives in `3d player/user-accessible-features/prop maker/` and needs the 3D player. Take the folder away and its props go; the 3D player's **🧱 Make a prop** button then offers only the Sculta prop maker (if installed), or says it isn't installed.

## What you do

On the 3D player's page, **🧱 Make a prop**: pick a prop, move its sliders, choose colours and materials, turn it round in the preview (drag; scroll to come closer), name it, **Save as a 3D thing**. It becomes a picture in Catalog → Images (a 3D thing, no skeleton) through the 3D player's own import, and can be placed in scenes like any 3D thing. The form lives in the 3D player (`page/prop-form.js`); with both prop makers installed it lets you choose the engine ("Pixel Studios (built-in)" or "Sculta"), with one it doesn't.

## How a prop is made

- A prop is a **recipe**: one JSON file in `recipes/` (add a file, no code). It has `params` (sliders `number`, `choice`, `color`), optional `vars` (named expressions), `materials` and a list of `parts`.
- Parts are basic shapes: `box`, `cyl` (a cone when `r2` is 0), `sphere`, `torus` (full ring or an arc), `lathe` (a profile turned about the y axis), `extrude` (an outline thickened along z). Each has `at`, `rot` (degrees), `scale`, `segs`, `mat`, optionally `if` (made only when the expression is not 0) and `repeat` (`count` with `axis` x/y/z and a `pivot` to go round it, or a `step`).
- Numbers are **expressions** over the sliders and `vars`: `+ - * / ^ ( )`, `min max abs sqrt sin cos` (degrees) and `pi`. They go through a small reader (`p3pExpr`): nothing in a recipe is ever run as code.
- Materials: `{preset: "$slider"}` (steel, silver, gold, bronze, iron, copper, wood, dark wood, pale wood, stone, marble, leather, red/blue/green/white cloth, black, glass) or `{color, metal, rough, emit}`.
- `page/prop-engine.js` builds the triangles and writes the **.glb** itself (metres, Y up, standing on y = 0, facing +z, one primitive per material, at most 120 000 triangles). The 3D player draws the preview with the three.js it already has.
- `server/PropMakerAddOn.java` lists the recipe files (`GET /api/prop-maker/recipes`), leaving out any that is damaged (and saying so on the log).

## Tests

Group `prop_maker`: the add-on is listed and its page and recipes are served (not its server code); the recipes route; `tests/prop_maker_test.mjs` (node) builds every recipe at its defaults, extremes and 20 random settings and checks each .glb (header, chunks, accessors, finite positions, bounds, triangle limit), repeatability, that sliders change the prop, that wrong values are held to the sliders, that the expression reader refuses anything but arithmetic, and that a damaged recipe says what is wrong; a studio built without this folder has no recipes route. Also looked at by eye on a scratch studio (all eleven props).

## For agents

The form runs in the page. To make a prop an agent can tell the owner to use **🧱 Make a prop**, or add a recipe file (a new prop is data). Props saved become Catalog images with a `model`.

**Rough** (2026-12-27): every recipe gets two more sliders, Rough and Bump size (the 3D player's `wdRough`, in `page/worlds/world-motion.js`): the triangles are split until they are smaller than the bumps, then every corner is moved by noise from where it is, the same way for every face that shares it, so a box keeps its edges closed. At 0 a prop is byte for byte as before. Glowing parts stay smooth. Tested in `test/frontend/prop_maker_test.mjs`.
