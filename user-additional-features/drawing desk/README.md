# 🎨 Drawing desk (an add-on of Pixel Studios)

Draw and change SVG pictures layer by layer: characters with moving parts (or built from a skeleton: simple or
jointed, with held items and expressions), objects, and scenes with moving elements and a timeline. Its ready-made
shapes are files in this folder (**user-readymade-shapes/**: a folder per pack, a file per shape), read each time the desk opens.

## In Pixel Studios

Keep this folder directly at `Pixel Studios/user-additional-features/drawing desk/` (one level: not in a folder inside it; the studio and `start.sh` look only there) and (re)start the studio. It then opens from:

- **Catalog → Images → ＋ → Make an SVG** (build from a skeleton, draw a character / scene / object, paste SVG code);
- a picture's **✎ Edit → Drawing desk** (change it; Undo; **＋ Add expressions**);
- a picture's **✎ Edit → Variants** (**🎨 Draw it**, and 🎨 on a variant);
- its own page: **/addon/drawing-desk** (your drawings, and a new one).

Without this folder those buttons say "Contact the app administrator to get it." Your SVGs stay in the Catalog and keep working in scenes (their
moving parts, movements and variants are the studio's own); only drawing and changing them needs the desk.

## On its own

(Short steps: `user-standalone-launch-instructions.md`.)

`./start.sh` runs Pixel Studios on a private data folder (this folder's own `user-data/`) and opens just the desk's page
at <http://127.0.0.1:8792/addon/drawing-desk?alone=1> (`./start.sh 8800` for another port; `NO_OPEN=1` not to open the
browser), with movements and scene previews. ⬇ SVG on a drawing saves it as a file. This folder must sit directly in
`user-additional-features/`. (There's no double-click page any more: The owner, 2026-12-03, "standalone via start.sh only".)

**What its `user-data/` keeps** (2026-12-03): only what this tool uses: `settings/`, and once you save, `media/` (your drawings, in `media/images/`)
and `versions/` (each saved file's earlier versions). `start.sh` starts the studio in tool-only mode
(`PIXEL_STUDIOS_TOOL=drawing-desk`): no example projects, captions, guides or instructions, and none of the studio's own jobs.


## Ready-made shapes (packs)

The shapes in **Ready-made shapes** come from the packs in **`user-readymade-shapes/`** (one folder per pack), read fresh each time the desk
opens (inside the studio and with start.sh alike): add, change or remove a pack, then open the desk again. No restart.
The **?** beside *Ready-made shapes* on the desk says the same in short.

| Pack | For | What |
|---|---|---|
| `characters/` | characters | faces, hair, eyes, mouths, expressions, face details, bodies, arms, legs, held items |
| `backgrounds/` | scenes | skies, sun/moon/clouds, far away, middle, ground and water, in front (Build a scene uses **Skies** and **Ground and water**) |
| `objects/` | objects | shapes, things |
| `animals/` | characters and objects | animal wings, torsos, heads, tails, legs |
| `ancient-india/` (2026-12-24) | characters | stories from the epics, legends and old India: clothes (dhoti and shoulder cloth, sage's robe, royal silk, king's robe, saree, breastplate), bare feet, armlets and beads, topknots and crowns, beards, closed eyes and forehead marks, a bow, a water pot |
| `ancient-india-places/` (2026-12-24) | scenes | dawn, moonlit and stormy skies; Himalaya, forest line, palace city; ashram huts, big old trees, stone temple, palace hall; riverbank, forest path, village earth, palace floor; leaves, reeds, diyas in front; the forest and river pieces also in night colours |
| `hero-looks/` | characters | the 2D Hero's pieces: five bodies (police uniform, leather jacket, field jacket and checked scarf, bare chest and wrestling shorts, open check shirt over vest), three hair and headwear pieces plus a red bandana, aviator shades, a thick moustache, sideburns |

A pack is **one folder** (2026-12-16, the owner: "separate the readymades from a single json format to a
package-folder/individual-json-for-each-object format", so a search result fetches just the shapes it found). `pack.json`
names the pack and lists its categories; each category's folder holds one `.json` file per shape:

```
user-readymade-shapes/mughal-era/
  pack.json        { "name": "Mughal era pack", "for": ["scene"], "order": 3, "note": "…",
                     "categories": [ { "name": "Palaces", "viewBox": "0 0 540 960", "folder": "palaces" } ] }
  palaces/red-fort-gate.json
                   { "name": "Red fort gate", "description": "A red sandstone gate with two towers and an arch.", "order": 10,
                     "svg": "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 540 960\"><g data-desk-layer=\"middle\">…</g></svg>" }
```

- `description`: one sentence on what the shape is (every ready-made shape has one). It's what the studio search and
  Auto-pilot find a shape by (`GET /api/search?source=readymades&q=…`; the Semantic index can read it too).
- `order`: shapes in a category are listed by it, then by file name.
- **Old packs still work** (backward compatible): a single `<pack name>.json` file with each shape's SVG inside it, as
  before 2026-12-16, is read just the same, and can sit beside folder packs (a folder of the same name wins, and the desk says the file is left out).

To share a pack, send its folder (or an old single-file pack); to add one, drop it into `user-readymade-shapes/`.

**Index files** (2026-12-09, owner: "add index files with each pack so that this process becomes faster"): beside each pack the
studio keeps `<pack>.index.json`, a short list of its shapes without their SVG: per category its viewBox, per shape the layers
it draws on and its colours. It's written again whenever the pack is newer, so a pack you add gets one by itself; you never
need to edit or send one. A file ending `.index.json` is never read as a pack.

**For Auto-pilot and other tools** (same day, so models can build good-looking characters from these pieces):
- `GET /api/drawing-desk/packs/index`: every pack's categories and shape names (short); `?pack=characters`: that pack's index.
- `GET /api/drawing-desk/shapes?pack=…&category=…&names=a|b`: chosen shapes' SVG (a wrong name answers with the real ones).
- `POST /api/drawing-desk/compose` `{kind: character|scene|object, name, pieces: [{pack, category, shape, colors?: ["#old>#new"] or {"#old": "#new"}, move?: {x, y, scale}}], skin?: "#rrggbb" (every piece's skin alike), jointed?, tags?, save? (default true), image_id?}`:
  puts the pieces together in the desk's layer order and saves the picture to Catalog → Images (or over `image_id`). A character
  is built on the house rig (200 x 400) as the desk saves one: ps-head with the face, eyes, both mouths and expression layers in
  it, ps-arm-l/r carrying what each hand holds, ps-leg-l/r; `jointed` also cuts each arm at the elbow (ps-forearm-*) and each leg at
  the knee (ps-shin-*). A face piece always goes under the rest of the head. A wrong piece name saves nothing and says which.

- `for`: which desks show it: `character`, `scene`, `object` (one or more).
- `order`: packs are listed by it (smaller first), then by name; categories keep their order in the file.
- `viewBox`: the category's drawing area (the desk's own: character `0 0 400 600`, scene `0 0 540 960`, object
  `0 0 400 400`); a shape with `"own_view": true` uses its SVG's own viewBox instead (it's fitted in).
- `svg`: a whole SVG, written as a JSON string (quotes as `\"`). It puts its pieces in groups that say which layer they go on:
  `<g data-desk-layer="head">…</g>` (the desk's layer names; empty `""` = the layer you're on). `{ID}` in a shape is
  replaced by a fresh id each time it's added (for gradients).

A pack or shape that can't be read is left out, and the desk says which (a folder with no `pack.json` is named too). Taking away a pack the desk relies on (Skies,
Ground and water for Build a scene; Expressions for ＋ Add expressions) just leaves that choice empty.

## What's in this folder

| Path | What |
|---|---|
| `addon.json` | its id (`drawing-desk`), name, page script and style, server part |
| `page/*.js` (see `page/README.md`) | the desk, Make an SVG (skeleton builders), its Edit tab, expressions, its own page; reads the packs as it opens (`deskPacks()`); all the SVG drawing code (also `svgLayers`, `RIG_PARTS`, moved from the studio) |
| `page/drawing-desk.css` | its styles |
| `server/` (see its README) | `GET /api/drawing-desk/packs`: the packs and their SVGs (built with the studio by run.sh) |
| `user-readymade-shapes/` | the ready-made shapes, one `.json` file per pack (part of the project) |
| `start.sh` | using it on its own with the studio's server |
| `user-standalone-launch-instructions.md` | short steps for opening the desk on its own |
| `user-data/` | what it keeps when used on its own (yours: not part of the project's history) |

## Character sheet
On the ★ default card of a jointed character (Catalog → Images → ✎ Edit → Variants), **🎭 Sheet** adds its expressions when it has none (movable face parts inside the one drawing, no copies), makes a **Side view** variant (tag “character sheet”) if it has none, and shows the sheet: As drawn, Happy, Sad, Angry and the side view. Show a look in a scene with a face movement or a cast action. Side view is made only for the studio's own body shape (200 × 400).

## Mouth shapes (lip sync)
2026-12-16: Ready-made shapes → **Mouth shapes** (all nine at once, or each of A to H and X), and on a character's board **Mouth shapes (for lip sync) → Make all mouth shapes from this mouth**, which builds the nine from the mouth you drew. See `page/mouth-shapes/README.md`.

## Layout (2026-12-26)
The board (`page/board/open.js`): tools down the left (`.dc-rail`), the page in the middle with undo, colours and the picked shape's buttons above it, ready-made shapes and layers in sections (`.dc-sec`) on the right. The movement windows (`page/svg-movement.js`) and Add SVG code (`page/dialogs.js`) share the `.sg-` layout: what you make on the left, how it looks on the right (`svgMovePreview` plays the steps on a sample character with the studio's own renderer), Details below.
