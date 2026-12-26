# 🧍 3D characters (an add-on of Pixel Studios)

Build a **3D character** from sliders: body (gender, age, height, weight, muscle, proportions, where they come from), 260 shape sliders
by part of the body (head, eyes, nose, mouth, ears, arms, legs…), skin and eye colours, clothes, and outfit pieces (crown, armbands, belt).
Each character is **baked into its own `.glb`**, with a skeleton (163 bones) and face shapes (blink, mouth open, smile, angry, surprised,
worried), kept as a picture in Catalog → Images, and **played by the 3D player** (this add-on needs it). A built character needs this add-on
only to be edited: ✎ Edit reopens the builder on the sliders it was made from.

## In Pixel Studios

Keep this folder directly at `Pixel Studios/user-additional-features/3d characters/` beside `3d player/`, and (re)start the studio.
**🧍 Build a 3D character** is in Catalog → Images → Add images, and on this add-on's page (`/addon/3d-characters`, with your characters and ✎ Edit).
The builder has a side menu of symbols (**Body**, **Skin and hair**, **Clothes**, **Pieces**, **Faces**, **Fine shape**, **Ornaments**; 2026-12-26), Details at the bottom, and a live preview (each change makes a new body: about a second). In the preview, drag across to turn it, drag up or down (or Shift-drag / right-drag) to move it (2026-12-08), scroll to come closer, double-click to put it back.

## What a character wears (2026-12-03)

Skin textures (young, middle-aged, old; African, Asian, Caucasian; female, male), eye colours, 8 hairstyles, 4 eyebrows, eyelashes, teeth, tongue,
4 proxy bodies (lighter or muscular), 17 clothes and shoes: all picked from MakeHuman's CC0 packs into `user-data/makehuman-source/packs/<pack>/`.
Drop another MakeHuman clothes or hair folder there and the builder offers it (`tools/wear.py` fits `.mhclo` files). Without the packs a body is plain.

## Ornaments: saved 3D props worn on the character (2026-12-11)

The builder's **Ornaments** tab (`page/ornaments.js`): **＋ Add ornament** picks any saved 3D prop (a 3D thing with no skeleton);
**Where** is head, face, neck, chest, back, waist, wrist, hand or ankle (**Which side** for the last three); sliders move it, turn it
and size it. Up to 12. In the spec: `ornaments: [{prop (its picture id), name, at, side: "l"|"r" ("l" is the screen's left),
x, y, z (right, up, forward, % of the height), rx, ry, rz (degrees), size (1 fits the spot)}]`.

- **Copied into the model, not attached while playing.** The converter (`tools/body_ornaments.py`, `tools/glb_merge.py`) copies the
  prop's shapes, materials and pictures into the character's `.glb` as a child of one bone. So previews, posters, rendered scenes and
  a studio without this add-on all show it with no change to the player, and characters without ornaments are made as before. The price:
  a prop changed later shows only after the character is saved again; the model grows by the prop's size.
- **Where it starts is measured on that body** (head width, how far the chest comes out, how thick the wrist is, hair height), so the
  same ornament fits a child and a tall man. A prop you can see through the middle of (a ring, a bangle) goes **round** a neck, waist,
  wrist or ankle; anything else sits on the surface (at the neck, as a pendant). In a hand a long thing (a sword) points forward;
  anything else stays upright.
- **Sliders** move the node in the preview directly (the node keeps what that needs: `extras.psOrnament`); adding one or changing
  where it is makes the body again, and so does Save.
- **Remembered places:** saving a character keeps where each prop sat, per spot, in the studio's
  `user-data/3d-characters/ornament-places.json` (`GET /api/3d-characters/ornament-places`). The same prop added to another character
  starts there (on the other wrist or ankle: mirrored).
- A prop that was deleted is left off the body (the build says `missing_ornaments`) but stays listed, so restoring it and saving
  brings it back.

## What it needs

- **Python 3 with numpy and Pillow** (`pip3 install numpy pillow`): the converter `tools/make-body.py`. The studio looks for one with numpy
  (`PIXEL_STUDIOS_PYTHON` names one).
- **MakeHuman's data** in `user-data/makehuman-source/` (downloaded 2026-12-03, with the owner's approval, from MakeHuman's official GitHub,
  `makehumancommunity/makehuman`, as its source zip; only the data folders were kept). See **Licence** below.

## Licence

- MakeHuman's **assets** (base mesh, targets, skeleton, skin weights, modifier lists, eyes, textures) are **CC0 1.0**
  (`makehuman-source/makehuman-master/LICENSE.ASSETS.md`: "anyone can do whatever they want with it"). Its **output** (what you make with it) is yours.
- MakeHuman's **program code is AGPL-3.0** (and its UI images). **None of it is copied or translated here**: `tools/make-body.py` is our own code
  that reads the CC0 data files (formats understood from the files and their names) and does the arithmetic itself. The program's source is not in
  this folder; only the data folders were kept (no `icons/`, `themes/`, `shaders/`, `languages/`).
- **The packs** (hair, clothes, skins, proxies, teeth…) are MakeHuman's CC0 asset packs from <https://files.makehumancommunity.org/asset_packs/>
  (`makehuman_system_assets`, `shirts01`, `pants01`, `dress01`, `skirts01`), taken 2026-12-03 with the owner's approval: **only the chosen items** (check each item's own file header:
  one, a Mycenaean tunic, said AGPL and was removed),
  read out of the zips by byte ranges. Other packs there are CC-BY (credit needed): none of those were taken.

## How a body is made (`tools/make-body.py`)

`make-body.py` builds the body; `body_data.py` reads MakeHuman's data, `body_sliders.py` turns sliders into shapes, `body_pieces.py` makes garments and pieces. Loading `make-body.py` still gives every name, so a script of your own can use or replace them.

`python3 make-body.py spec.json out.glb` (spec: `{name, sliders, colors, outfit, outfit_colors, pieces, ornaments}`; `--catalog` lists the sliders;
`--props=file.json` says which `.glb` each ornament's prop is).
The base mesh is shaped by blending target files (macro weights from the sliders, then each detail slider), the skeleton's joints are found on the
shaped mesh, the skin weights keep the 4 strongest bones per vertex, the face shapes are written as morph targets, clothes are cut from the body's
own triangles and pushed out a little, pieces are simple shapes on a bone. Parsed targets are cached in `user-data/cache/`. The spec is also written
into the `.glb` (`extras.pixelstudios`).

## On its own

`./start.sh` (needs the 3D player's folder beside it; short steps: `user-standalone-launch-instructions.md`), port 8787,
<http://127.0.0.1:8787/addon/3d-characters?alone=1>.
