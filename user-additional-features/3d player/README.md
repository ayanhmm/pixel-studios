# 🧊 3D player (an add-on of Pixel Studios)

Plays **3D characters** (`.glb` files) in scenes the way drawn ones play: a 3D model is a picture of Catalog → Images (its
**poster**, made when you add it) and a scene shows it as a see-through canvas on top of the poster, placed, sized and timed like
any character. three.js (MIT, in `page/vendor/`) runs in the browser and inside the renderer; no AI model, no network.

## In Pixel Studios

Keep this folder directly at `Pixel Studios/user-additional-features/3d player/` and (re)start the studio (`./run.sh` builds it).

- **Catalog → Images → Add images → 🧊 Add a 3D model (.glb)**, or this add-on's own page (`/addon/3d-player`: import, and each model alive with
  its own animations, test movements and talking).
- A model's picture works everywhere a picture does (cards, scenes, exports). In a scene it is **moved by the same movements** when the
  player knows its skeleton: it finds the head, neck, arms, forearms, legs and shins by their bone names (MakeHuman, Mixamo, Ready Player Me,
  VRM, plain names) and moves them as the drawn jointed parts (`head`, `arm-l`, `forearm-r`, `hand-l`, `leg-l`, `shin-r`, `foot-r`…; as on drawn characters, `-l` is the one on the left of the screen). Movement keys may also carry `swing` (forward and back) and `twist` (about the bone's own length), which a flat drawing has no use for.
  Its face shapes (morph targets: mouth open, blink, smile, angry, surprised, worried) give talking, blinking and expressions.
  With lip sync (on by default since 2026-12-12), a model with no mouth-open shape but a jaw bone drops its jaw for each sound, about a hinge worked out from that bone (any rig); with lip sync off it keeps the old open-and-shut mouth.
  A model with an animation of its own plays it (the first, looped); the page lets you pick another.
- **When the studio renders a scene** the runtime, three.js and the models are put inside the scene's page (about 2 MB plus each model),
  and the renderer's clock (`hf-seek`) draws each frame: the same time always draws the same picture.
- **Drag across to turn, scroll to come closer**, double-click to put it back as it was (builder, this add-on's page, ✎ Edit → Movements, Catalog → Movements' play area). **(2026-12-08) Move it too:** drag up or down to move it up or down; Shift-drag (or right-drag) to move it anywhere, so a zoom comes close to the part you want (feet, a hand, the face). It moves the camera (`panX`/`panY` in the view, in the model's heights, at most 0.3 across and 0.5 up or down so it never leaves the view). Previews only: scenes and posters are as before.
- **✎ Edit → Movements** on a 3D picture: the built-in actions (breathing, blinking, talking, nodding, waving, walking) and any catalog movement whose parts the model has.
- **Without this add-on** a model is still a picture (its poster) with a warning where it is used: "Contact the app administrator to get it."

## Parts and movements (2026-12-03)

Beyond the jointed parts: `thumb-`, `index-`, `middle-`, `ring-`, `pinky-l/-r` and `fingers-l/-r` (curl: `deg`), `toe1-…toe5-`, `toes-l/-r`, `body`
(the whole character: `deg` turns it round, 90 faces the screen's right) and, on a built character, every small face shape `f-<name>` (0 to 100).
The player brings ready movements to Catalog → Templates → Movements (`resources/configs/catalog/movements/`, one file each): walking and running side on, standing side
on or three-quarter, turning round, bowing, cheering, jumping, sitting, fists, pointing, wiggling fingers and toes, a wink, an eyebrow, a pout;
and (2026-12-03) head gestures, four face expressions, explaining, hands on hips, thinking, namaste, clapping, raising a hand, saluting,
shrugging, punching, kicking, crouching, kneeling and dancing.

**Grown-up parts** (`breast-l/-r`, `seat-l/-r`, `pelvis`; keys `y` up is minus, `swing`, `deg`): only on a character built by 3D characters
with `age` 25 or more, read from inside its `.glb` (`PS3D.grownUp`). On anyone else (younger, or a model of unknown age) the whole of any
movement that uses them is skipped, and such a picture isn't offered it. **Pec bounce**, **Pelvic bounce** and **Pretty walk** use them.
Keep this rule when adding movements: it is enforced in `page/runtime/model.js`, not only in the menus.

**Belt and collar** (2026-12-04): parts `belt` (drawn round the waist, to the outline of the clothes; each side rides with that hand) and
`collar` (the clothes' own collar, pulled towards a hand near it). A keys step with `deg` 1 turns either on.

**Scarf** (2026-12-04): part `scarf`, a checked scarf; a keys step's `deg`: 1 round the neck, 2 an end in each hand, 3 across the
face, 4 wound round the face with the ends in the hands, 5 wound, ends let fall. The wound part is fitted to the face's outline.

**The cigarette** (2026-12-04): part `cigarette`, a keys step whose `deg` says where it is from
that key on (1 mouth, 2 between the fingers of the screen's right hand, 3 thrown: it tumbles to the screen's right and lies on the ground).
Grown-ups only, like the parts above: the whole movement is skipped for anyone else.

## 3D things, and the angle they're seen from (2026-12-03)

- A `.glb` with no skeleton is a **thing**: put it on a thing card and pick it in a scene's things. It is drawn live over its poster,
  with the Things block's place, size, entrance and gentle move, moved by 3D movements of the **whole** model (Spin round, Bob, Pulse,
  Shake) and playing its own animation. Wide or flat objects are framed to their shape.
- **🧊 View angle** (this add-on's page, or the model's ✎ Edit pop-up): the horizontal angle (−180 to 180°), the vertical one (−90 to 90°: 90 looks straight down), by sliders or dragging, and an optional turntable. Saving makes the poster
  again from that angle (`model_meta.view {turn, tilt, spin}`). A card that already copied the old poster keeps that copy.
- Not yet: moving one part of a thing, holding it in a hand, many moving copies (background elements show the poster), 3D places;
  a scene's change to another variant of a thing shows that variant's poster.

## Add-ons inside the 3D player (2026-12-09)

The 3D player holds four add-ons of its own (the three below and, since 2026-12-10, `3d characters/`, the **Pixel Studios 3D character maker**); the three that make props and movements in `user-accessible-features/` (its `addon.json` says `"holds": "user-accessible-features"`): each is a folder with `addon.json`, `server/`, `page/`, `README.md` and `user-data/`, and drops out cleanly when its folder is removed.

| Folder | What | Licence |
|---|---|---|
| `movement maker/` | 🎞 **Make a movement** (BoneDry as WebAssembly, sliders, live preview, saved as a 3D movement) and **Import a clip** (a rigged `.glb`, fitted onto our joints); the eight starter clips | BoneDry MIT OR Apache-2.0 |
| `prop maker/` | 🧱 **Make a prop** engine of our own: recipes (data files) of basic shapes → a `.glb` | ours, no third-party code |
| `sculta prop maker/` | an optional second engine for the same form (Sculta, for shapes with hollows and cut-outs) | **GPL-3.0**: kept apart, never imported elsewhere |
| `blocky characters/` | 🧱 **Blocky character maker** (2026-12-25): blocky-world style people (10 looks), four-legged animals (4) and stalkers (4) of our own design, from colours or (a person) a skin you bring, and smooth toy-style people (10 looks, 2026-12-26); a rigged .glb made in the page | ours, no third-party code |
| `basic world/` | 🌄 **World maker** (2026-12-26): smooth lands as background pictures, to walk around and to record flights in; made in the page | ours, no third-party code |
| `3d words/` | **3D words** (2026-12-26): solid letters in five 3D fonts, for lands and scenes | ours, no third-party code, no font files |
| `3d scenes/` | 🎬 **3D scene maker** (2026-12-26): characters walking and talking in a town, with camera cuts, to use as a scene's background; played by `page/stages/` | ours, no third-party code |
| `blocky world/` | 🌍 **Blocky world maker** (2026-12-25): blocky lands (meadow, forest, desert, snow; day or night; four camera angles) as background pictures, and blocky props (trees, a house, a chest, a campfire…) as 3D models; made in the page | ours, no third-party code |

The player itself owns the **🧱 Make a prop** form (`page/prop-form.js`) and a small registry (`ADDONS["3d-player"].tools` for toolbar buttons, `.propEngines` for prop engines). With no prop maker installed the button says "Contact the app administrator to get it."; with both installed the form asks which engine ("Pixel Studios (built-in)" or "Sculta"). Each add-on's README has its details and tests (groups `movement_maker`, `prop_maker`, `sculta_prop_maker`).

## What's in this folder

| Path | What |
|---|---|
| `addon.json` | id `3d-player`, its server class, scripts and styles |
| `server/` (see `server/README.md`) | upload (`POST /api/3d-player/upload`), add or replace a model (`POST /api/3d-player/models`), list (`GET`), and putting the player inside a scene about to be rendered |
| `page/runtime/` | the runtime (plain scripts; also go inside rendered scenes): load, frame, pose, move, talk, `seek(t)` |
| `page/overview.js` | this add-on's page: the models as pictures, one opened in 3D at a time |
| `page/preview-picture.js` | a model's own preview picture (`preview` in its record, `preview_url` in what the studio sends; `POST /api/3d-player/preview {id, picture}`, an empty picture takes it off). The poster stays: scenes use it |
| `page/worlds/` | what both world makers share: sky and cameras, the builder's window, walking around, flights; wind, waves, ground, wobble and rough (`world-motion.js`, 2026-12-27: all off at first; wind for many copies of a plant, `wdWindyMany`, 2026-12-28); Surface: what props, 3D words and smooth worlds are made of, worn and dirty (`world-surface.js`, with the measured materials in `surface-materials.js`; off at first; ambientCG materials, when the open APIs add-on saved some, show under Yours) |
| `page/3d-player.js` | the studio's part: import with a poster, the page, what a scene's picture carries |
| `page/prop-form.js` | the 🧱 Make a prop form shared by the prop makers (engine choice, sliders from the recipe, preview, Save as a 3D thing) |
| `user-accessible-features/` | the three add-ons above |
| `page/vendor/` | three.js 0.170.0 (`three.module.js`, `GLTFLoader.js`, `BufferGeometryUtils.js`) and its licence; edits noted in `vendor/README.md` |
| `tools/glbwrite.py`, `tools/make-test-model.py` | our small `.glb` writer (numpy) and a test character (boxes on a MakeHuman-named skeleton) |
| `user-data/` | what the standalone tool keeps |

## The way in: Catalog → Images → Add images → Make a 3D model (2026-12-10)

Cards inside cards, each with ← Back (and a ← Back on the maker it opens):

- **Build from skeleton** → *Build a prop* (Sculta · Pixel Studios 3D props maker) · *Build a character* (Pixel Studios 3D character maker)
- **Draw from scratch** → *Draw a prop* (Sculta · Pixel Studios 3D props maker): add boxes, cylinders, cones, balls and rings one at a time, move, resize, turn and colour them with a live preview; Sculta can also cut a shape out of the others. Save as a 3D thing, or as a recipe that then appears under Build a prop with a Size slider (kept in `user-data/prop-maker/recipes/` or `user-data/sculta-prop-maker/recipes/`).
- **Make a 3D movement** → *Build from skeleton* (Pixel Studios 3D movements maker: gestures, sitting, turning, pose it yourself; walking and fighting based on BoneDry) · *Import a clip file* (with the bone names the file needs)

A card whose add-on isn't installed still shows, and says to contact the app administrator. The menu is `M3D` in `static/js/catalog/images.js`; the drawing form is `page/prop-draw.js`.

### Named parts (2026-12-10)
In **Draw a prop** each shape can have a **Part name** (lid, handle…). Shapes with the same name make one part. The `.glb` marks those nodes (`extras.psPart`), and the runtime (`page/runtime/`) groups them into one part that turns about its own middle: a movement step with `"part": "lid"` moves it (deg, swing, twist), and the name is listed with the model's joints. Words movements already use (body, whole, mouth…) get "-part" added.

**Turns around (2026-12-10):** a named part turns about its middle, or about its top, bottom, left or right edge, like a hinge (the form's **Turns around**; `extras.psPivot` in the `.glb`, one per part). A door: left edge and `twist`; a lid: left or right edge and `deg` (a minus value turns the other way).

**Looking round a preview (2026-12-10):** every live 3D preview (this page, Movements, Draw a prop, Build a prop, the character maker, the movement maker) turns three ways: drag across or up and down, or Option-drag to lean it over, or use the **Horizontal**, **Vertical** and **Lean** sliders under it (Lean 2026-12-26: `roll`, in the hand's view and in a saved `model_meta.view`); two fingers (or Shift-drag) move it, a pinch or a mouse wheel comes closer, double-click goes back. The **?** in its corner says so. This only changes the preview. The angle a scene shows is the saved one (🧊 View angle). A maker's preview fills its whole box, the thing in the middle (`fill` in `runtime/model.js`), so something wide and low isn't on the bottom edge and nothing is cut off as it turns.

**Looking from any angle, for agents (2026-12-10):** `node tools/look.mjs <id or name> [front,right,back,top | H:V | H:V:L,…] [out.png]` saves one picture with a panel per view (`page/look.html` in a hidden Chrome). Nothing is changed.
