# 🧱 Blocky character maker (a part of the 3D player, 2026-12-25)

Builds **blocky-world style characters of our own design** and gives them to the 3D player: a **person**, a **four-legged animal** and a **stalker** (an upright body on four stubby legs), with **10 looks for the person, 4 for the animal and 4 for the stalker** (colour sets painted in the page). Each is a rigged `.glb` that the 3D player moves with the studio's movements (walk, wave, nod, sit…) and makes **talk and blink**, like any 3D character. It lives in `3d player/user-accessible-features/blocky characters/`, is a tab of **Workshop → Blocky art** and under Catalog → Images → Add images → Make a 3D model → Build from skeleton → Build a character.

**No third-party code, nothing downloaded, no Python, no server part.** Everything runs in the page; the .glb is written by `page/blocky-glb.js`; three.js (MIT) is the 3D player's.

## Two styles (2026-12-26)

Tabs along the top of the maker: **Pixel style** (person, animal, stalker, above) and **Toy style** (type `toy`): a smooth person with rounded edges, a barrel-shaped head, a drawn face, 3D hair and hats, and painted clothes. Same skeleton names and heights as the pixel person, so the same movements, scenes and renders work. Switching style loses nothing until the window is closed.

- `page/toy-shapes.js`: the smooth shapes (rounded columns, spikes, balls), with their light directions and bone weights.
- `page/toy-body.js`: the bones, the whole figure (`tyFigure`), the .glb (`tyBuild`) and the small pictures of the choices (`tyPicture`, drawn flat, no WebGL).
- `page/toy-face.js`: the faces, as flat shapes on the front of the head; each moves to its six face shapes (`mouthOpen, blink, smile, angry, surprised, worried`). A new face is one entry in `TY_FACES` and one in the parts list.
- `page/toy-wear.js`: hair, hats and what is on the back.
- `page/toy-skin.js`: the 1024×1024 picture round the body, the painted shirts and trousers, and clothes of your own (`TY_WEAR`: the usual 585×559 layout; `tyWearSheet` makes the empty sheet).
- `page/toy-looks.js`: the ten looks and the maker's panels.

A new look, face, hat or shirt also goes into `../blocky world/catalog/blocky-catalog.json` (`characters.types.toy`), which Auto-pilot and MCP read; a page check compares the two. Researched, nothing copied or downloaded: two MIT-licensed skills on GitHub for such figures (body proportions only) and the published clothing layout. Not Roblox's models, faces, clothes or logo, and the add-on's own text on the page doesn't use that name.

## Licences and the open-licence commitment

- The bodies, skins and looks are **our own** (made from boxes and colours in code), free to share with the studio. They are **not** Mojang's models, textures or skins, and the add-on's name and text don't use Mojang's name. The usage guidelines of that game are permissions Mojang can withdraw, so nothing of theirs is kept or shipped.
- A person can wear **a skin picture you bring**. The studio keeps none of anyone else's: the picture is embedded only in the characters you save. The builder says "use only skins you made or are allowed to use".
- Researched, **not** used (licences read from search results only, not yet confirmed at the source; nothing was downloaded or copied, so nothing depends on them): skinview3d (MIT, a viewer; we have our own), Luanti's default character (CC BY-SA 3.0: needs share-alike), Blockbench (GPL-3.0 editor; never bundled), Kenney and KayKit packs (CC0; low-poly, not blocky). See docs/creation-context/history.md, 2026-12-25.

## How a body is made

- `page/blocky-models.js`: each kind is a list of **boxes on a skeleton** (pixels; 1 pixel = 1.8/32 m, 32 pixels tall), each face of each box mapped to a place on a 64×64 skin picture. Bones use the 3D player's names (`hips, spine01, neck01, head, upperarm01.L/R, lowerarm01.L/R, upperleg01.L/R, lowerleg01.L/R`): a person's arms and legs are two halves (they bend); an animal's front legs are the "arms" and its back legs the "legs", so the walk swings them in diagonal pairs.
- `page/blocky-glb.js`: builds the mesh, the skin, the skeleton and **face patches** (a painted face can't move, so a mouth patch and an eyelid patch per eye sit just in front of it, shut until the `mouthOpen` and `blink` face shapes open them; brows and mouth corners for smile, angry, surprised and worried, 2026-12-26), and writes the .glb. What it was made from goes in `extras.blocky`, so ✎ Edit reopens it (`bkRead`).
- `page/blocky-skin.js`: paints skins from colours (`bkPaint` for a person, `bkPaintCreature` for the others), the built-in looks (colour sets), and reads a picture you bring (`bkFromImage`: 64×64 or a multiple of it, or the old 64×32, which gets its left arm and leg from the right ones; the inner layer is made solid).
- `page/blocky-decals.js`: **pictures on the body** (custom characters). A picture from a file or from Catalog → Images goes on one face of one part: a person's face, back of the head, chest, back, either arm (front, back, outside, inside) or leg, an animal's face, nose, sides, back or legs, a stalker's face or body; with size, left–right, up–down, fill, flip and (a person) over the clothes (the outer layer) or painted into them. Up to 8. They are painted into the skin, which is made 256×256 when it has any (`bkApplyDecals`), so nothing new is needed by the player, the scenes or the renders. Each picture is kept in the character (`extras.blocky.decals`: shrunk to 96 px, its place and size; an uploaded skin keeps its own base picture in `baseSkin`) so ✎ Edit opens it again; tagged `custom character`. `bkMake(input)` makes one without the window (Auto-pilot's and MCP's `make_blocky_character`).\n- `page/blocky-characters.js`: the builder (a live preview by the 3D player's stage, kind of body, look, colours, slim arms, hair, your own skin, eye and mouth rows) and the Workshop page (your blocky characters as cards). A saved one is tagged `blocky character` and `3d character`.

## Movements

The same 3D movements work, by the same part names: `head, neck, spine, hips, arm-l/r, forearm-l/r, hand-l/r, leg-l/r, shin-l/r, foot-l/r`, plus the player's `body`, `whole` and the `mouth`/`eyes` face shapes. A hand (or paw) and a foot are bones of their own (the last 2 pixels of a person's limb, 1.5 of a creature's), so wrist and ankle turns work. An animal's or stalker's front legs are `arm`/`forearm`/`hand` and the back legs `leg`/`shin`/`foot`, so a walk swings them in diagonal pairs. Of the 72 3D movements about 49 play fully; the rest use fingers, toes, eyebrows or a wink (no such parts on a blocky body: the studio warns "no fingers…", and the rest of the movement still plays) or need a grown-up body (chest, pelvis). No separate movement set was needed. The skin is two-sided, so a bent limb doesn't open a hole at the joint.

## Notes

- No grown-up parts and no `age`: the 3D player skips movements that need them for these.
- The scripts and styles are read by the studio **at start**: restart it after adding or changing the file list in `addon.json`.
- The animal's and stalker's mouth is a patch on the snout or face that moves with the head. Not yet: other mobs (a villager's nose, a bird, a fish, a spider), animations of their own.
