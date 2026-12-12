# 🎞 Movement maker (a part of the 3D player, 2026-12-09)

Makes **3D movements** for built characters, and brings movement clips in. It lives in `3d player/user-accessible-features/movement maker/` and
needs the 3D player. Take the folder away and its buttons, scripts and the eight ready clips go with it; nothing else changes.

## What you do

On the 3D player's page (`/addon/3d-player`), **🎞 Make a movement**:

- **Make one:** pick a kind, set its sliders, watch it on one of your 3D characters (live), name it, **Save as a movement**. It is an ordinary 3D movement card (Catalog → Templates → Movements): editable, duplicable, used by templates and scenes, drawn the same way in the video as every other movement. The Kind menu is in five groups:

  | Group | Kind | Sliders and choices |
  |---|---|---|
  | Getting around | Walk | stride, speed |
  | | Run | speed, stride |
  | | Crouch walk | speed |
  | | Jump | height, forward lean, length |
  | | Dodge roll | distance, direction, length |
  | | Turn | angle (-360 to 360), how long the turn takes, stay that way or turn back (and the wait) |
  | | Sit down and stand up | seat height, how long it stays seated, stand up or stay seated |
  | Hands and arms | Raise a hand | right, left or both; how high; lower it or keep it up; how long it stays up |
  | | Wave | right, left or both; how fast; how many waves |
  | | Point | to the screen's right or left, forward or up; which hand (forward and up); put it down or keep pointing |
  | | Clap | how fast, how many claps, hand height |
  | | Shrug | how big |
  | | Reach and pick up | low, middle or high; which hand; keep holding it or put the hand down |
  | Head and body | Nod or shake the head | which, how far, how many times |
  | | Bow | how deep, how long it stays down |
  | | Idle breathing | how much, length |
  | Fighting | Sword swing | arm, reach, length |
  | | Hit reaction | strength, direction, length |
  | Your own | Pose it yourself | any body parts (up to 12), each with a start and an end angle on every axis; length; go back, stay at the end, or back and forth |

  A hand's "right" and "left" are the character's own (its right is on the screen's left). A movement that stays somewhere (keep it up, stay seated…) is saved with `hold` on its steps. The thing picked up and the seat aren't drawn.

- **Import a clip file:** a `.glb` with a skeleton and an animation (up to 8 MB and 20 seconds) is fitted onto the character the same way.

You never type a script: the BoneDry script is made from the sliders (every number held to its slider's range, every choice to its list).

## How it works

- `page/bonedry-web.js` runs **BoneDry** as WebAssembly in the page (`wasm/bonedry.wasm`, unchanged) and holds the kinds and their sliders (`P3B_TYPES`).
- `page/clip-retarget.js` fits any rigged clip onto the character's own MakeHuman joints (the method of the three.js test in `rt/index.html` of the AI-tools research): the two bodies are lined up from the hips and head; each limb is aimed the way the source limb points; a forearm follows the source bone's own long axis; a foot follows how far the source foot turned from rest; the pelvis' bob is scaled by leg length; BoneDry's slight hunch is taken off the spine. The turns are solved into the player's own *deg / swing / twist* per part, at most 16 keys a part. A clip that ends where it began loops; any other plays once (the movement's `once`). A turn past 360° (a tumble) is held at 360°.
- `page/movement-maker.js` is the form; `page/movement-maker.css` its look.
- **The kinds added on 2026-12-11 don't use BoneDry:** `page/gesture-kinds.js` holds each one (`P3G_KINDS`: its sliders and the moments of its motion), `page/gesture-poses.js` the arm poses (worked out on a built character, so the wrist and palm land where they should) and what turns moments into a movement's keys, `page/pose-yourself.js` Pose it yourself. Each starts at rest and comes back or holds, and no turn is faster than about one a second, so nothing jumps. A step for a part the chosen model lacks (finger bones) is left out.
- `server/MovementMakerAddOn.java` brings the **starter pack** (`clips/starter-clips.json`): *Run, Jump, Dodge roll, Crouch walk, Sword swing, Hit reaction, Idle breathing, Gentle walk* as built-in 3D movements (`m3d-clip-…`, tag `clip`). ⧉ Duplicate to change one. They were made with BoneDry outside the app and looked at on built characters. Honest notes: BoneDry's figure is stiff; Run's arms swing straight; Idle breathing is very gentle; Crouch walk is only slightly lower; Dodge roll tumbles roughly (look at it before using it). All play **in place**: the character doesn't travel (walk-in and slides do that).
- **Other rigs:** the bone names of each rig are one table, `P3C_RIGS` at the top of `clip-retarget.js` (BoneDry's: `pelvis, head, thigh_L/R, shin_L/R, foot_L/R, upper_arm_L/R, forearm_L/R`). Another rig is one more entry.
- Refused in plain words: no file, not a .glb, no skeleton, a skeleton with no animation, longer than 20 s, bigger than 8 MB, a skeleton the importer doesn't know (it names the missing bones).
- Not done: cloth and capes, lip-sync, paired fights, travel (root motion), 2D skinning.

## BoneDry and its licence

- **BoneDry** `bonedry-3d` 0.2.0 by wrong-nebula, <https://github.com/wrong-nebula/bonedry> (folder `npm/`), commit `8a24102c8b73fbead8049dce04d2fbd9a69c8183`. Not on npm under that name at the time of copying; copied from the AI-tools research's scratch copy.
- Licence as its `package.json` declares (kept here as `wasm/bonedry-package.json`): **MIT OR Apache-2.0**. The package carried no LICENSE file; the licence text to include when this folder is shared is MIT's (or Apache-2.0's), copyright wrong-nebula.
- `wasm/bonedry.wasm` is the unchanged file (sha256 `44747a14851530e6fb28a42ae9fee0bdb067794a4c0b5fbc3b0c638fdbdae252`). `page/bonedry-web.js` is our own page-side code that calls its exports the way BoneDry's own `lib/runtime.mjs` does.

## Tests

Group `movement_maker` (`src/test/run.sh movement_maker`): the add-on is listed, its page files are served and its server code isn't; eight built-in clips (not deletable); `tests/movement_maker_test.mjs` (node) fits the BoneDry walk (`tests/fixtures/walkcape.glb`, from the AI-tools research) onto a MakeHuman-named skeleton, makes every BoneDry kind with the real wasm, and checks the refusals; `test/frontend/gestures_test.mjs` makes every other kind with every choice and checks it is a movement the studio takes, starts and ends where it should and bends the right way; a studio built **without** this folder has no clips and no scripts.

## For agents

The maker and the importer run in the studio's page, so there is no plain API call that makes a movement (Auto-pilot's `make_3d_movement` makes any kind as a page job, `pose` too). An agent can offer the eight clips (`GET /movements`, ids `m3d-clip-…`), tell the owner to use **🎞 Make a movement** for others, then use the new movement by its id. Movements the owner makes there have the tag `made`.
