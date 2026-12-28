# Templates: how every studio-made scene is drawn

Part of the Pixel Studios guide for AI agents. Start at [main.md](main.md); always follow the owner's instructions first ([user-instructions.md](user-instructions.md)) and the project's creation style. **This is the one place that explains templates in full** (2026-11-30). Other files only point here. When you make scenes from templates, read this whole file once.

A scene made by the studio (`maker: render`) is drawn from a **template**: a recipe of nine **slots**, each filled by a **block**, plus each block's **settings**, plus an optional **cast** (who stands where and how each one moves). The scene supplies the pictures (place, characters, things), the words (narration, on-screen text) and its own changes. The owner sees templates in **Catalog → Templates** and blocks in **Catalog → Template blocks**. Movements and movable aspects are covered in [media.md](media.md).

## 1. The nine slots and their blocks

`GET /api/state` → `templates: {kinds, blocks, templates}`. Each block has `id`, `name`, `kind` (its slot), `settings` (with defaults) and `builtin`. Use block **ids** in data. Names work in documents too.

| Slot | Built-in blocks (id) | Their settings |
|---|---|---|
| `layout` | `full-picture`, `one-centre`, `one-left-text-right`, `two-facing`, `text-only` | `text_at` (top / middle / bottom), `size` (character height %), `gap` |
| `background` | `still`, `slow-zoom-in`, `slow-zoom-out`, `pan-left`, `pan-right`, `blur-behind`, `solid-colour` | `from`, `to`, `duration`, `distance`, `direction`, `blur`, `dim`, `colour`, `colour2`, `picture` |
| `character` | `slide-in-left`, `slide-in-right`, `pop-in`, `fade-in`, `still-character`, `breathe`, **`talking`, `wave-hello`, `walk-in`** | `delay`, `enter`, `bob`, `amount`, `nod`, `blink`, `wave_for`, `from`, `walk` |
| `things` | `things-corners`, `things-hero`, `things-beside`, `things-row`, `things-spread`, `things-none` | `size`, `support`, `count`, `at`, `enter`, `delay`, `move`, `amount`, `backing`, `backing_colour`, `plays` |
| `big_text` | `gold-fade`, `typewriter`, `punch-centre`, `lower-third`, `no-text` | `font`, `colour`, `outline`, `bar`, `size`, `delay`, `speed` |
| `captions` | `word-highlight`, `karaoke-bar`, `two-line`, `no-captions` | `font`, `colour`, `highlight`, `fill`, `size`, `position` |
| `camera` | `camera-still`, `push-in`, `pull-out`, `camera-pan`, `zoom-on-face`, `shake` | `amount`, `duration`, `direction`, `distance`, `strength`, `delay`; the moving ones also `when` (a moment, like a sound's) and `offset` (s) |
| `transition` | `cut`, `crossfade`, `dip-to-black`, `flash`, `whip` | `duration`, `direction`, `colour` |
| `sound` | `no-music`, `calm`, `upbeat`, `tense`, `epic`, `soft-devotional` (+ the owner's) | `track` (an audio's id; empty = the card plays nothing), `volume` (0-100), `duck` (yes / no), `fade` (0-5 s). With a track it is heard under its scenes at Compile (2026-12-28), unless the video has music of its own (`music_from` below). Never pick one for the owner unasked: suggest it |

The owner can also have **blocks of their own** (`POST /templates/blocks {from, name, values}`), some with their own keyframes (`custom`). Read each block's `instruction` before using it: the name alone doesn't say everything it does.

**Who speaks:** the three character blocks in bold (`talking`, `wave-hello`, `walk-in`) all make **the first character** lip-sync the narration and nod. Give them only to the narrator. Everyone else gets `breathe`, `slide-in-left` / `slide-in-right`, `pop-in`, `fade-in` or `still-character` (see **Who speaks** in [media.md](media.md)).

## 2. What a template is made of

A template in `/state` looks like this: `{id, name, note, slots: {slot: block id}, settings: {slot: {key: value}}, needs, needs_own?, cast?, sfx?, preview?, instructions, instructions_own?, builtin, base?, tags?}`.

- **`needs`:** what a scene must give it: `{characters: n, place: required | optional | none, text: required | optional | none}`. It comes from its blocks and cast, or from **`needs_own`** when the owner sets it (characters 0–20).
- **`instructions`:** the exact drawing spec the renderer follows: frame, places, timings. **`instructions_own`** is the owner's own text about the template, shown first. A scene's spec carries it as `template_notes`.
- **`preview`** (2026-12-26): `{place?: a picture's id (a 3D scene plays), text? (≤ 80), narration? (≤ 300)}`, what the template's own preview shows instead of the samples. Scenes never use it. Set it for a template made for one kind of picture, such as 3D scenes.
- **`cast`:** see section 4.
- **`sfx`:** its sound effects, each pinned to a moment of the scene: see section 4b.

**The spec for one scene:** `GET /api/reels/<rid>/clips/<cid>/template-spec` returns the template, its `needs`, `template_notes`, `cast`, the effective `slots` (overrides applied) and the scene's pictures. Read it when a scene looks wrong.

## 3. Choosing a template for a scene

1. **Where to choose from:** a scene can use the project's templates and the video's own (`reel.templates`: Setup → Templates). In a video document the top-level `templates: [names or ids]` sets the video's list.
2. **What to check:** read the template's `note`, `needs`, `cast` and `template_notes`, plus the project's **creation style** (Camera & framing, Animation & motion, Pacing & editing…). Match `needs` with the right number of characters, a place when required, and on-screen text when required.
3. **Keep one family:** stay in one template family per video (e.g. Cork wall · Punch / Picture / Presenter), so it looks like one design.
4. **Usual roles in a short:**
   - the hook is a Punch (title text) or a custom hook template
   - explaining beats are Picture (place + things + lower-third label)
   - the narrator is a Presenter
   - the end is the Presenter with `wave-hello`

## 4. The cast: who stands where, and how each one moves

`POST /api/templates {id, cast}` with `cast = {characters: [...], things: {...}}`. Every value is checked; a wrong one is refused with the reason.

**`cast.characters[n]`** (0–20 of them; the scene's `images.characters[n]` is drawn as cast member `n`):

| Field | Range / values | Meaning |
|---|---|---|
| `x` | 0–100 | Across, % of the frame (centre of the character) |
| `lift` | -30–60 | Raised above the bottom, % (feet position) |
| `size` | 10–120 | Height, % of the frame |
| `faces` | `left` / `right` / `as drawn` | Which way it looks on screen (2026-12-03), whatever its place: nothing is turned by itself. A picture drawn looking left (its `drawn_facing`) is mirrored to look right. Replaces `flip` (refused now). |
| `talks` | true / false | Its mouth moves with the words. Only a character with `talks: true` talks (2026-12-15): set it on the one speaking in the scene, never on the listeners; a narrator's voice alone moves no mouth. |
| `delay` | 0–30 s | When it comes in |
| `block` | a Characters block id | Its own block (e.g. `breathe` for a silent figure, `talking` for the narrator) |
| `settings` | `{key: value}` | That block's settings for it alone |
| `moves` | up to 6 movement ids | Catalog movements **made of steps** it does throughout (actions like `walk`, `wave`, `talk` are refused) |
| `enter` | `{style, duration 0.1–10, ease?, moves?}` | Its way in |
| `exit` | `{style, at: s before the end 0–60, duration, ease?, moves?}` | Its way out |
| `hide` | `[part names]` (characters and things, at most 40) | Parts of its picture hidden in this place, whatever its movements do (a rider in a chariot: `["leg-l","leg-r","shin-l","shin-r"]`); a part inside one goes with it. |
| `path` | `{points: [{x, y}] 2–8 (each -150–250: off screen is fine, so a wide picture can start and end fully outside), duration 0.1–60, mode: once / loop / pingpong, start 0–60, ease?, face?, moves?, curve?: straight / smooth, turn?: true / false}` | Moves across the frame; `loop` glides from the last point back to the first and goes again. For characters, `y` is how far it's raised. |
| `part_times` | up to 8 `{part, show: true / false, when, offset?}` (characters and things) | A named part of its picture goes (`show: false`) or appears (`show: true`: hidden before) at a moment: a bow dropped, armour taken off. Drawn pictures only, not 3D. |
| `rotate`, `opacity`, `z` | -180–180, 5–100, 0–99 | Turn (its lean), see-through, order (higher is in front) |
| `turn`, `tilt` | -180–180, -90–90 | (2026-12-27) A 3D picture's two other axes, in degrees: turned round (Horizontal) and seen from above (Vertical; minus: from below). A flat picture ignores them |

**`cast.things`** = `{count 0–30, size 25–300, max 0–30, items: [...]}`. Each item goes with the scene's `images.things[n]`:

| Field | Range / values | Meaning |
|---|---|---|
| `x`, `y` | 0–100 | Across and **down**, % of the frame. A thing with its own x and y is always drawn there. |
| `size` | 3–100 | Width, % of the frame |
| `move` | `still`, `float`, `sway`, `wiggle`, `breathe`, `spin`, `tilt`, `pulse` | Its loop while on screen |
| `delay` | 0–30 s | When it comes in |
| `enter`, `exit`, `path` | as for characters | (`path` `y` is down for things) |
| `faces`, `turn`, `tilt`, `rotate`, `opacity`, `z` | as above | (`faces` replaces `flip`, which did nothing on a thing) |
| `settings` | `{enter, amount, backing, backing_colour, plays}` | Its Things-block settings for it alone; each value is checked like the block's own (2026-12-02): `backing_colour` is `#rrggbb`, `amount` 1–10, choices from the block's list. A character's `settings` are checked the same way against its Characters block's settings. |

**Timed on a moment, not on seconds (2026-12-24).** `enter`, `exit` and `path` each take `when` (a moment like a sound's, section 4b: `word:4`, `action:characters.0.0`, `pathend:things.1`…) and `offset` (-5–30 s). `when` wins over `delay`, `exit.at` and `path.start`, and it follows the voice when that is made again, so use it for everything the story times.
- **A thing that appears on a word:** `"enter": {"style": "pop", "when": "word:4"}`. With `style: "none"` it is simply there from that moment. (`enter.at` doesn't exist and does nothing.)
- **An arrow:** `"enter": {"style": "none", "when": "word:6"}, "path": {"points": […], "duration": 0.3, "when": "word:6"}`.
- **Handing a thing over:** the giver's `part_times: [{"part": "held", "show": false, "when": "word:5"}]`; the thing itself with `enter` `none` and a `path` from hand to hand, both on `word:5`, and `exit` `{"style": "fade", "duration": 0.1, "when": "pathend:things.0"}`; the receiver's `part_times: [{"part": "held", "show": true, "when": "pathend:things.0"}]` (their picture is drawn holding it).
- **Someone lying down:** `rotate: 90` (or -90) with a `lift`: the whole picture turns near its feet. For a fall, move `x` away from the side they fall to, or the head leaves the frame (the warning `Cut off by the frame` says so).

**Styles and phase options**
- **`enter.style`:** `block` (the block's own way in), `none`, `fade`, `pop`, `zoom`, `from-left`, `from-right`, `from-top`, `from-bottom`, `spin`, `bounce`, `flip`, `blur`, `swing`, `grow`, `wipe`.
- **`exit.style`:** `none`, `fade`, `shrink`, `to-left`, `to-right`, `to-top`, `to-bottom`, `spin`, `flip`, `blur`, `fall`, `pop-out`, `wipe`.
- **`ease`:** `linear`, `springy`, `gentle`, `snappy` (none = smooth).
- **`face: true`:** mirrors the member on stretches of the path going left.
- **`curve: "smooth"`, `turn: true`** (2026-12-15, the Motion effects add-on): a smooth curve through the points instead of straight stretches (two points: a straight line), at an even pace (its `ease` isn't used), and with `turn` the member tilts with the curve (`turn` needs `curve: "smooth"`; back and forth, it turns round for the way back). Kept but ignored (straight, no turn) while that add-on isn't installed.
- **Phase `moves`:** up to 4 step-movements done **only during** that phase: while coming in, while going out, or while moving along the path.

**Placing them by eye (🎭 Staging → 📐 Layers; one part with Cast and Element-wise since 2026-12-08):** the template editor has a **📐 Layers** tab in its **🎭 Staging** part: its own screen shows the scene with sample pictures, held when all are in and before anyone leaves; the owner drags each member there, orders them front to back and sets turn and see-through. It writes the same fields (`x`, `lift` / `y`, `size`, `turn`, `tilt`, `rotate`, `opacity`, `z`). A scene changes its own in its template pop-up → 📐 Layers (`images.layers`, section 5). A thing its block finds no room for is shown faded there until it's placed.

**Walking along a path:** legs only move if you give the path a step movement. The built-in `walk` is an action and is refused there. Use **"March step"** (`mv-ab5140`: legs, arms and head in rhythm), or make one with `POST /api/movements {name, steps: [{part, kind: swing|nod|bob|pulse|spin|blink|glow|shake, amount, speed, mirror}], when}`.

**Walking that looks like walking (2026-11-30).** A rigged character that moves across the frame (a `path`, or an `enter` / `exit` of `from-left`, `from-right`, `to-left` or `to-right`) only slides like a paper cut-out unless that same phase carries a step movement in its `moves`. The studio does not add legs by itself (only the `walk-in` block does).
- **Every travelling phase gets steps:** put `"moves": ["mv-ab5140"]` (March step) on each sideways `enter`, `exit` and `path` of a rigged character. On the Shah Jahan video, the emperors' sideways entrances had none and glided in.
- **Big, unhurried strides:** March step swings the legs about ±22° and the arms about ±10°, one stride about every 0.8 s. A smaller or quicker swing (the first version had ±12° every 0.6 s) reads as a shuffle.
- **Travel slowly enough for the feet:** a walker crossing most of the frame needs about 5–6 s, and a sideways entrance from off-screen about 1.5–2 s with `ease: linear` or `gentle`. Faster than that, the body glides while the feet can't keep up (the Salt March marchers crossed in 3.6 s).
- **The narrator:** when Dadaji walks in, either use the `walk-in` block (it walks properly and talks), or give his sideways entrance March step too. An arm swing alone is not a walk.
- **Not walking:** pop, fade, zoom, bounce and grow are not travel, so they need no steps. Props never walk.
- **The narrator is on screen before their first word (owner's rule, 2026-11-30).** The narrator's first spoken word must never play over an empty frame. So in a short scene whose voice starts at once, don't walk them in from off-screen for long: keep the walk-in to about 0.6–0.8 s from just inside the frame, or have them already standing. Check: the narrator's arrival (delay + way in) ends before `voice.words[0].start`. On the Shah Jahan v2, Dadaji's 1.4 s walk-in let "पर कहते हैं" play over an empty board.
- **Robed characters may glide (owner's ruling, 2026-11-30).** Characters in ankle-length robes (Shah Jahan, Aurangzeb, Sultan Khalid, the Zamorin) hide their legs, so they seem to glide when they travel. The owner likes this: it looks good. Don't try to fix it, and don't avoid moving them for that reason.

## 4b. SFX: sound effects pinned to moments (2026-11-30)

A template's **`sfx`** (the template editor's **🔊 SFX** part) is `[{audio, when, offset?, volume?}]` (at most 12): a sound from Catalog → Audios (`audio`: its id; in a video document, its name), played at a moment of every scene made with the template, `offset` seconds after it (-5 to 30), at `volume` % (0–300, 100 by default). **They follow the scene**: when its voice makes it longer or shorter, or its template changes, the sounds move with the moments. Never time effects by hand in the video's `audio.tracks` again (those stay for music and ambience across scenes).

`when` is one of:
- `start`, `end` (the scene's), `text` (its title text appears)
- `word:first`, `word:last`, `word:<n>` (the n-th spoken word, from 0, by the voice's word timings)
- `enter:<m>` (starts coming in), `in:<m>` (is in), `exit:<m>` (starts going out), `path:<m>` (starts moving across), `pathend:<m>` (stops; a `once` path), with `<m>` = `characters.<n>` or `things.<n>`

For example the crown: `[{audio: "<Pop id>", when: "enter:things.1"}, {audio: "<Thud id>", when: "exit:things.1", offset: 0.6}]`. A scene can have its own (section 5). How it works: at Compile, the page works out each scene's moments as it draws it and sends `POST /api/reels/<rid>/sfx-times {clips: {<cid>: [{audio, at, volume?}]}}`; the build mixes them in at each scene's place (after its trim). `GET …/template-spec` shows a scene's `sfx` and its last `sfx_times`. Building from the API with `?make=all&build=1` does all of this; a bare `POST …/build` uses the last times sent.

## 4c. Background elements (2026-12-01)

Things moving in the background so it feels alive (birds, clouds, stars, the sun, falling leaves, bubbles, a balloon, swaying trees, a windmill, a fire). **`bg_element` is a kind of block but not a slot**: `templates.kinds` lists it last. Its blocks are actions only, never pictures: `el-fly` (Flying across), `el-drift` (Drifting slowly), `el-twinkle` (Twinkling), `el-shine` (Shining), `el-fall` (Falling), `el-rise` (Rising), `el-float` (Floating in place), `el-sway` (Swaying), `el-spin` (Turning), `el-flicker` (Flickering), plus the owner's copies. Their settings (each block has the ones that fit): `count` (1–40), `size` (% wide), `x_from`/`x_to`, `y_from`/`y_to` (the area, % across and down), `duration` (s per crossing, fall, pulse, turn…), `amount`, `direction`, `spin`, `mirror`, `glow`, `opacity`. Read each block's `instruction`.

A template's **`elements`** = `[{element: block id or name, image: a Catalog → Images id, settings?: {that block's settings}, moves?: [{movement, speed?, amount?}], note?}]` (at most 8; `POST /api/templates {id, elements}`; names are saved as ids). A scene can have its own (`POST …/clips/<cid> {elements}`: `null` = the template's, `[]` = none). They're drawn above the background and its motion, under its tint and behind everyone; an element without `image` is left out of real scenes. `template-spec` lists them under `elements` (action, values, picture, moves, instruction) and adds their instructions. Pick pictures with a see-through background.

- **Different pictures in one background:** an element's copies (`count`) all share one picture. For a mixed sky (crows and sparrows, three kinds of star, two clouds), **add the same action several times, each with its own picture** (and its own count, size or area), instead of one element with a big count.
- **Rigged elements move their parts (2026-12-01):** when the picture is rigged (parts named `ps-wing-l`, `ps-wing-r`, `ps-tail`, `ps-spin`, `ps-glow`, `ps-flame`…; `/state` → images → `rig`), it's drawn as its SVG: its idle loops and its own Movements (✎ Edit → Movements) play, and **`moves`** adds movements from Catalog → Templates → Movements (`/state` → `movements`, by id; at most 4; `speed` 0.25–4 and `amount` 0–3, 1 = as built), played all the time, each copy a little out of step. Use a movement whose steps move parts the picture has (Wing flap for `ps-wing-l`/`ps-wing-r`, Spin for `ps-spin`, Glow for `ps-glow`, Tail wag for `ps-tail`). A bird flying across that flaps: `{element: "el-fly", image: <a rigged bird>, moves: [{movement: "m-wing-flap"}]}`.
- **Ready ones (Components → BG Elements, 2026-12-01):** a project and a video can keep named elements ready to use: `project.elements` / `reel.elements` = `[{name, element, image, settings?, moves?, note?}]` (at most 40; `POST /api/projects {id, elements}`, `POST /api/reels/<rid> {elements}`; `null` or `[]` clears). They aren't drawn by themselves: a scene's template pop-up (Backdrop → Ambient motion → ＋ A ready one) copies one into the scene's own `elements` (the copy has no name). When you set up a project or video that keeps a look (a night sky, a busy market), save its elements there so every scene can pick them; for a scene, copy them into its `elements` yourself (the API has no "use a ready one" link). The owner does the same from a scene's **BG** tab → Elements (it offers only the video's and project's ready ones, ✕ takes one off, ↺ goes back to the template's).
- **In video and project documents (2026-12-01):** a video document has `elements` (the video's ready ones, named) and each scene may have `elements` (its own, as above); a project document has `project.elements`. Actions, pictures and movements go by name or id there (`picture` is read as `image`); an unknown action is left out and an unknown picture keeps the element without one (both reported as issues). See `/video-format.json` and `/project-format.json`.

## 4c-bis. Poses (2026-12-09)

Catalog → Templates → Poses: ready poses that are only joint angles (`{part, deg?, swing?, twist?, x?, y?}` per part, same signs as a movement's keys: arm-l + lifts it outward, arm-r −; a forearm bends inside its arm; swing and twist for 3D only), so one pose fits every jointed character. A character in a template's or scene's cast takes one as `pose: "<id>"`; a picture as `moves.pose` (✎ Edit → Movements → 🧍 Pose). The character's pose wins over its picture's. Held from the start of the scene, under every movement: a movement on the same part plays over it. Parts the picture hasn't got stay as drawn.

## 4d. Sounds on a picture's movements (2026-12-01)

A rigged picture's movements can make sounds: in `image.moves`, any action (`moves.moves.<action>`) or movement (`moves.custom[n]`) may have **`sfx`** = `[{audio, when: start | each | end, every?: 1–20, offset?: -5–30 s, volume?: 0–300}]` (at most 4). `each` plays each time the movement repeats (every n-th with `every`): a footstep on each step of `walk`, on each word of `talk`, each blink, each loop of a custom movement. Scenes time them as they draw the movement (at most 36 a scene), and Compile sends them with the template's SFX (`sfx_times`, up to 48 a scene). Use them for sounds that belong to the picture wherever it goes; use the template's SFX (4b) for sounds that belong to the scene.

## 4e. Jointed characters: keys, phase, whole-body moves and actions (2026-12-01)

For characters with joints (`ps-arm-r` holding a nested `ps-forearm-r`, `ps-leg-l` holding `ps-shin-l`, each with its `data-pivot`), a movement's steps can now do more than the fixed shapes (swing ±12°×amount, nod, bob…):

- **`kind: "keys"`**: the step's own keyframes, `keys: [{at: 0–1, deg?: -360–360, x?: -100–100, y?: -100–100, ease?}]` (2 to 16, `at` rising), over `duration` seconds (0.1–20, default 1.2; then `speed`). `deg` turns the part about its pivot; `x`/`y` move it (% of the part's own box). `ease` is how it goes on to the next key: `in-out` (default), `linear`, `in` (speeding up), `out` (slowing down), `snap` (a fast hit), `back` (overshoot), `ease`. A first key after 0 starts from rest; a last before 1 returns to the first. `amount` scales the keys; `mirror` turns the other way. Use it for beats: a strike = hold, slow wind-up back, a `snap` to the hit, settle: `[{at:0},{at:.35,deg:-50,ease:"out"},{at:.5,deg:-60,ease:"snap"},{at:.6,deg:95,ease:"out"},{at:.8,deg:85},{at:1}]`. An overhead swing goes to -150…-160°. The movement editor has ready-made keys (Strike, Overhead swing, Anticipate, Knee bend, Thigh swing, Step dip, Recoil) to start from.
- **`phase: 0–0.95`** (any step): how far behind in its cycle. A knee trails its thigh by a quarter: thigh `{part:"leg-l", kind:"keys", keys:[{at:0,deg:-25},{at:.5,deg:25},{at:1,deg:-25}], duration:.8}`, knee `{part:"shin-l", kind:"keys", keys:[{at:0,deg:5},{at:.3,deg:50},{at:.55,deg:5},{at:1,deg:5}], duration:.8, phase:.25}`; the other leg the same with `phase` 0.5 (and 0.75 for its knee), so the legs alternate instead of crossing.
- **`delay: 0–30` s** (any step): starts later.
- **`part: "whole"`**: the whole picture. A keys step on it with `y` dips the body (two dips a stride: `[{at:0},{at:.25,y:3},{at:.5},{at:.75,y:3},{at:1}]`, the stride's duration), so a walk looks planted; `x` sways it.
- **Plays once:** a movement with **`once: true`** (`POST /api/movements {id, once}`; a picture's own move may override it with `once: true | false` in `moves.custom[n]`) plays each step one cycle from when it starts (its `when`, or the start of the phase it's in), then the part is back at rest; without it, steps loop for as long as the movement plays (all scene, while talking, or during a phase). To play it at a chosen moment, use an action (below). The fixed kinds keep their 0–3 amount; for big angles use keys.
- **Turning the whole character about an axis (2026-12-09):** a `spin` or `keys` step on `part: "whole"` (or `"body"`) may say **`axis`**: `"round"` (about its own up line: a 3D character really turns, 90 faces right; a drawn one does a **coin turn**: squashed to its edge, then mirrored, and if the picture has variants named “Side…” / “Back…” they show at the quarter turns), `"forward"` (tips towards you or away: **3D only**, refused for drawn movements and pictures) or `"sideways"` (tips over to a side; a drawn picture's plain turn). On keys the angle is `deg` (slow it with a long `duration`, e.g. `[{at:0, ease:"linear"},{at:1, deg:360}]` over 8 s). **`once: true`** on a spin step: one turn round, then it stays; **`hold: true`** on a keys step: plays once and stays at its last key (turn to face right and stay: `[{at:0},{at:1, deg:90}]`, `hold:true`, axis round). On a 3D body, a key's `twist` tips it sideways too. Without `axis`, steps play as before.

**Actions: a movement once, at a moment.** A cast character or thing (template `cast.characters[n]` / `cast.things.items[n]`, or a scene's own cast) may have **`actions: [{move, when, offset?}]`** (at most 6): `move` a movement from the catalog (made of steps), played **once** (each step one cycle), starting at `when` + `offset` (-5–30 s). `when` takes the same moments as SFX (`start`, `end`, `text`, `word:<n>`, `enter|in|exit|path|pathend:characters.<n>|things.<n>`) and **`action:characters.<n>.<k>`** / **`action:things.<n>.<k>`**: another action's start, so a reaction follows a strike (`{move: <recoil>, when: "action:characters.0.0", offset: 0.25}`). Times are worked out when the scene is drawn (the page and Compile), so they follow the words. Template SFX can use `action:…` too (a clang 0.45 s into a chop). **Since 2026-12-08** `when` may also be **`actionend:characters.<n>.<k>`** / **`actionend:things.<n>.<k>`** (when that action has played once: its longest step, with delay and phase), and an action (not a sound) may use **`prev:end`** / **`prev:start`**: its own previous action's end or start (the first action: when it's fully in). A chain of moves is then `[{move: A, when: "word:2"}, {move: B, when: "prev:end"}, {move: C, when: "prev:end", offset: 0.2}]`, and a reaction can wait for the strike to finish (`when: "actionend:characters.0.0"`). SFX may use `actionend:…` (not `prev:`). In the editor: 🎭 Staging → ◎ Element-wise → ↻ Moves → ⚡ Actions (each row: movement · Starts [moment] · plus [ ] s, the moments grouped by who they belong to); SFX lists each action's start and end under "Actions". Feet can still slide when the whole body glides along a path; keep paths short and add the step dip.

**Deleting a character or thing (2026-12-08).** 🎭 Staging → 📐 Layers has a 🗑 on each character and thing row (not on title text, captions or watermark), in the template editor and in a scene's ✎ pop-up. It asks first, then takes that one out of the draft: its place, Visibility, motion, moves and actions go with it, the ones after it move up one (`characters.2` becomes `characters.1`), and anything that named the deleted one (an action's or sound's `when`, the camera's, a voice piece's `start`) now starts when the scene starts, its seconds kept. **↶ Undo the delete** brings back the last one; nothing is stored until Save (Discard drops all of it). In a scene the scene's own pictures (`images.characters` / `things` / `thing_sizes`), layers, looks (`morphs`) and variants move up the same way, and its picture pane is locked until the delete is saved. **The studio checks too:** whenever a template's cast or a scene's cast, sounds, settings, pictures or voice pieces are saved, a moment naming a character or thing the cast doesn't have (or an action it doesn't have) is changed to `start` with its offset kept, and a scene's layers, looks and variants of one that isn't there are dropped. So when you remove a member through the API, renumber what names the ones after it yourself (the studio can only see what points past the end).

## 4f. Text and captions as layers, background motion, the Custom layout, variants (2026-12-02/03)

- **The watermark is a template layer** (2026-12-04, needs the watermarks add-on): `cast.layers.watermark` {x?, y? (centre %), size? (1–100), opacity?, z?, hide?} places the video's own watermarks inside scenes made with that template (a low z puts them behind characters); unset, they are stamped on top at Build. Templates only, not a scene's `images.layers`.
- **Title text and captions are layers** too: `cast.layers.text` and `cast.layers.captions` (a template) or `images.layers.text` / `captions` (a scene) take `{x?, y?, z?, hide?}`: x and y are its **centre** (0–100 % across and down), z its order among the pictures (0–99; behind a picture it's drawn with the camera), hide leaves it out. A scene with its own cast still gets the template's text and caption places.
- **Background motion belongs to the template:** `bg_motion` (a list of up to 6 of particles, clouds, parallax, snow, rain, fireflies, bokeh, stars, dust, rays, fog, leaves, bubbles, sparkles, glow; in the template editor: Backdrop → Atmosphere). A scene's `bg.motion` wins; `[]` means none in that scene.
- **The Custom layout** (`layout: "custom-cast"`): no arrangement of its own; every member stands where the cast's Layers put it. Use it when you place each one yourself.
- **Variants in scenes:** which version of each picture a scene shows, and when it changes, is the scene's `images.variants` (see [video-json.md](video-json.md) → *Variants in a video document*); a background element can belong to one variant of the place (`elements[n].variant`). A change can cut, fade or flash; `variant:<key>.<k>` / `variant:all.<k>` are moments for SFX, camera moves and actions.

## 4g. Smooth motion: what the studio does, and what you must plan (2026-12-11)

**The studio does this itself** (drawn characters, rigged things, 3D characters and 3D props), so don't add keys just to avoid a snap:

- A movement that starts, ends or comes round away from rest is eased over a quarter of a second. `hold: true` stays at its last key.
- A path with `mode: loop` glides from its last point back to its first (0.4 to 1.5 s). A path that starts with the entrance, or within a second of it, has the character on its first point from the start; after a longer wait it stands at its own `x`, then glides over.
- In a short scene, a way out waits for the way in to finish.

**You must plan this**, because the studio plays exactly what you ask for:

- **One big movement per limb at a time.** Movements on the same part **add up**: a walk, a dance and a gesture together tangle the arms and bend the legs wrongly. `path.moves` and cast `moves` run the whole time, so an action on the same limbs lands on top of them.
- **Act after arriving.** Give an action an `offset` later than the way in ends (its `delay` plus `enter.duration`).
- **Keep a walking character's path `y` at 0.** `y` lifts it off the ground; points going 0, 18, 0, 18 look like floating unless a jump movement goes with them.
- **Choose the path's mode on purpose:** `once` (it stays at the end) for going somewhere, `pingpong` for pacing, `loop` only when going round is the point.
- **Look at frames** during the way in, where two movements meet, and where the path comes round.

## 5. Changing a template for one scene only

**The owner's way:** the scene's ✎ pop-up is **the same editor as the template's page** (parts, 🎭 Staging with its Cast, Layers and Element-wise tabs, 🔊 Audio with SFX), started from the template; what differs is saved on the scene.

Everything below lives on the clip, in `POST /api/reels/<rid>/clips/<cid>` or in a scene of a video document:
- **`overrides`:** `{slot: block}`, e.g. `{"character": "breathe", "transition": "flash", "layout": "two-facing"}`.
- **`template_settings`:** `{slot: {key: value}}`, e.g. `{"things": {"count": 3}, "transition": {"duration": 0.6}}`. When you switch a Things block, reset its settings or set `count`; old values carry over.
- **Transition:** `overrides.transition` is how this scene goes into the next one.
- **Background:** `bg: {same: true}` keeps the scene before's background, so only the foreground changes. `bg.motion` adds subtle background movement.
- **Layers:** `images.layers` = `{"characters.<n>" | "things.<n>": {x, y, size, turn, tilt, rotate, opacity, z, hide}}`, where one picture ends up in this scene. It wins over the cast.
- **Size:** `images.thing_sizes` makes one thing bigger or smaller.
- **Cast:** `cast` (the same shape as a template's) replaces the template's cast in this scene; `null` = the template's.
- **SFX:** `sfx` (as in 4b, words of this scene's narration included) replaces the template's sounds in this scene; `[]` = none here; `null` = the template's.
- **Background elements:** `elements` (as in 4c) replaces the template's in this scene; `[]` = none here; `null` = the template's.

**Rule of thumb:** a one-off change goes in the scene. A pattern used in two or more scenes, or in several videos, becomes a template.

## 6. Making your own templates

**When (owner's rule since 2026-12-01, User instructions "Make and reuse my own templates"):** whenever a kind of scene will come back (two warriors facing off, a hero's signature move, two armies, a narrator hook), make it a template and save it instead of rebuilding the setup with per-scene overrides. First check the project's and the series' own templates and reuse or improve them. Put everything the role needs into the template: cast placement and size, entrances, idle moves, actions timed on the line (`word:first`, `word:last`, `action:…`, so they fit any line in that role), camera with `when`, caption position, background zoom, elements and SFX. A scene then only names the template and its pictures; it gives its own cast only when its words need different timing (two people acting on two named words). Example series: Mahabharata · Hero's conch (t-f84246), · Two heroes (t-3c9030), · Armies face off (t-00727b), · Shaken army (t-6eb78b) in Mythology.

1. **Copy a template from the video's family** (the copy keeps every part of it you leave out of the body: cast, sfx, elements, bg_motion, needs_own, instructions_own; since code review 2026-12-08 #27): `POST /api/templates {from: <template id>, name: "<Series> · <role>", note: "<what it does, in one sentence>", slots?: {slot: block id}, settings?: {slot: {key: value}}}`. Names are unique; use the series name plus the role, e.g. "Salt March · Marchers". Returns the template with its `id`. Built-in templates can't be changed; yours can, with `{id, …}`.
2. **Give it a cast** if it needs placed or moving members: `POST /api/templates {id, cast}` (section 4).
3. **Optional:**
   - `needs_own` when what it needs differs from its blocks (e.g. `{characters: 6}`)
   - `instructions_own` only if the owner asked for notes
   - tags only when the owner asks
4. **List it on the video:** add it to the video's `templates` (the document's top-level list), so scenes may use it.
5. **Tell the owner** which templates you made and what each does. Reuse them in the next video of the series rather than making near-copies.

## 7. Timing and framing recipes (learned on the Salt March, 2026-11-30)

**Timing**
- **Scene length:** about the voice + 0.8 s. Seven scenes add 5.6 s on their own, so plan words for the target length (see the project's Pacing style), with no silent tails.
- **Paths end inside the frame:** a path's `duration` must be shorter than the scene, and its last point inside the frame (x 10–90). Otherwise the scene ends empty (marchers who walked off at x 112).
- **Staggering:** give each member a `start` 0.25–0.3 s apart. A crowd crossing in 3.5–4 s reads as purposeful.
- **Exits are timed from the end:** `exit.at` counts from the scene's end. A crown that falls `at: 1.0` drops just as the line ends, which is good for a hook. The same thing coming back and falling in the payoff scene makes a strong callback.
- **Order of arrival:** stagger props with `delay` (0.2 / 0.9 / 1.5 s), each with a different `enter` (grow, bounce, swing), so they land one after another, not all at once.

**Framing**
- **Keep the text bands clear:**
  - title text sits in the top third with `text_at: top`, so keep props below about y 25 or beside it (x 80)
  - `lower-third` labels sit around y 65–75
  - subtitles take the bottom ~15%, so lift standing characters to 14–22 when subtitles are on
- **Work out where faces land before building, especially for small characters.** A rigged character's face is in roughly the top quarter of its height. Its face sits at about `lift + size × 0.75` to `lift + size` (% up from the bottom). That band must not overlap the subtitles (bottom ~15%), a `lower-third` label (y 65–75 measured from the top, i.e. 25–35 up from the bottom) or the title text. A big presenter (size 56) only gets subtitles across the legs, but a small one (size 26–32) at lift 0 has its face right in the subtitle band. On the Salt March this cost an extra build.
- **Depth:** two rows, the back row smaller (size 26 vs 32), lifted more (+8) and with a lower `z`.
- **Prop sizes: big enough to read (2026-11-30).** A cast thing's `size` is % of the frame's **width**. The owner dislikes tiny, emoji-sized props.
  - The scene's main prop: 30–45.
  - Supporting props: 24–32.
  - Never under 20, unless it's deliberately far away.
  - A prop that is the scene's point (the crown in a hook, the payoff object): 38–50.

  On the Shah Jahan video, props at 18–24 read as emojis and had to be enlarged.
- **Bold props with a glow halo use the plain sizes (fixed 2026-12-01).** Most "(bold)" props have a `ps-glow` part: a soft circle filling their frame. Until 2026-12-01 the studio counted the halo when sizing a prop, and this guide said to set them about 1.7× bigger. It now leaves the halo out (the light spills round the prop), so use the plain sizes above. Props measured again come out 1.0–1.3× bigger than before (median 1.1×), so a scene sized up by 1.7× will look a little big once rebuilt: bring it back toward the plain sizes.
- **Title text must fit its lines.** The Punch template's title text (`punch-centre`, size 8) fits only about 12–14 letters on a line, and Gold-fade's about 18–20. Count the letters of `on_screen_text`, not just its words, and keep one idea per line, so no single word drops onto a line of its own ("बादशाह, पर कैद में!" left "में!" alone on its own line). Shorten it, or break it where you choose.
- **Don't repeat the place as a prop.** A prop must not show what the place picture already shows: no Taj Mahal prop over the Taj Mahal garden, no ship prop over a harbour that has ships. Read the place's `description` in `image-index.json` before adding things to a scene. A prop should add something the background doesn't have.
- **Know each member's box, and check it against the Idea.** For every cast member, work out the box it takes, in % of the frame (x across, y down from the top):
  - **A character** of `size` s at `lift` l spans height from `100 - l - s` to `100 - l`, and `x ± s × 0.44` across for the rig's whole box (a 200×400 rig is half as wide as tall; the frame is 9:16). The body and arms themselves take about `x ± s × 0.25`. Its head is the top quarter of that.
  - **A thing** of `size` w (% of width) at `x, y` spans `x ± w/2` across and about `y ± w × 0.28` down, for a roughly square drawing.

  Then check that the boxes say what the scene's `prompt` (Idea) says. "The crown above him" means the crown's box sits just over the head, centred on the same x, not in a corner. "Alone" means no other member overlaps the frame by the end. "Beside" means boxes next to each other, not overlapping. Writing the Idea and the numbers separately, without this check, put the Shah Jahan crown in the top-right corner instead of above Aurangzeb.

## 8. Checks before and after building

**Before:**
1. Only the narrator has a talking block, and the narrator is on screen before their first word (section 4, Walking).
2. Preview every reused picture once (one small sheet).
3. Every place is 9:16.
4. Each scene's `needs` is met.
5. Import the document without `apply` and handle every issue.
   Then check no character has two big movements on the same limbs at once, and no walking path lifts it off the ground (section 4g).
6. For each cast, check where faces land against the subtitle, label and big-text bands (section 7, Framing).
7. Work out every member's box (section 7) and check it against the scene's Idea, the other members and the text bands. Props are sized to read (main 30–45, never under 20), and no prop repeats what the place shows. Bold props with a glow part get about 1.7× those sizes.
8. **Look at how the main things will really draw, cheaply.** For each scene's main prop, render it once (`rsvg-convert` to a small PNG) to see how much of its frame is halo or margin. For title text, check its letter count against the template's line length. One small sheet for the whole video is enough.
9. **Check the whole shot against its line.** For every scene, ask whether the picture says what the narration says: where it happens, who is there, near or far, day or night. If the line says "from the window, far away", a close-up of the place is wrong even when every rule above passes. Where something can't be shown right with what exists (a missing place or person), say so in the script's `# Notes` and to the owner; don't leave it silent.

**When fixing a reported flaw, re-check the whole scene, not just the flaw.** Removing a duplicate Taj prop fixed the duplicate, but left a close-up Taj behind a line about seeing it "far away". A better fix (a sky backdrop with a small Taj low on the horizon) needed no new drawing. Ask what the shot should look like, then fix to that.

**When the owner asks for only the JSON** (no import, no build), these "Before" checks are the only safety net: there will be no frames to look at. Do every one of them on paper, with the box arithmetic, before handing the document over.

**Sound effects go in `sfx`, not in seconds.** Put each effect on the template (or the scene) at its moment (section 4b): it then follows the scene, so `?make=all&build=1` in one go is fine, and a scene that changes length after a fix needs no re-timing. (Before SFX, effects were timed in seconds from the video's start, which cost the Salt March an extra build.)

**After:**
1. Check the total length (`final_duration`) against the target.
2. Make one sheet of 1–2 frames per scene from `final.mp4` (e.g. at 35% and 85% of each scene). **Go through every item on this list for every frame, not only what catches your eye.** Fixing only the obvious problems and finding the rest on the next build cost the Salt March a round:
   - text over text
   - text or subtitles over faces
   - pictures cut by the edge
   - empty frames at a scene's end
   - members off-frame or still walking at the end
   - props over the title text
   - a character who isn't the narrator lip-syncing
3. Listen to the effects once: each should land on its moment (a pop as the prop appears, a thud as the crown lands). If one is early or late, change its `offset`, not the video's tracks.

## 9. Fixed issues (2026-11-30, round 9)

- **Import cap (fixed):** importing a video no longer caps a scene at 3 characters (or 10 things): it takes 20 and 30, as the scene API does, and it now reads `images.layers` and `voice_pick` too. No workaround needed after the studio is restarted with it.
- **Layers on a cast thing (fixed):** a thing with a way in or out that slides (`from-bottom`, `to-left`…) used to end up half its width right of (and half its height below) where it was placed, because the slide replaced its centring. "Salt March · Shore reveal" showed it (the crowd at about x 80 instead of 50). Things now sit exactly at their x and y. Check positions on the frame sheet after a rebuild; scenes made before the fix need making again.

## 10. Worked example: the Salt March templates

Five templates copied from the Cork wall family (2026-11-30). Use them as patterns.

- **Salt March · Crown falls** (from Cork wall · Punch, background `slow-zoom-in`). The hook's crown lands on a spring, wobbles, then falls as the line ends:
  `{"things": {"count": 1, "items": [{"x": 50, "y": 22, "size": 40, "move": "wiggle", "enter": {"style": "bounce", "duration": 0.7, "ease": "springy"}, "exit": {"style": "fall", "at": 1.0, "duration": 0.9}}]}}`
- **Salt March · Marchers** (from Cork wall · Presenter, character `breathe`, transition `crossfade`). 6 silent marchers in two rows walk in step and stop in frame; a date pops in at the side:
  `{"x": 10, "lift": 14, "size": 32, "z": 20, "block": "breathe", "enter": {"style": "fade", "duration": 0.3}, "path": {"points": [{"x": -12, "y": 14}, {"x": 88, "y": 14}], "duration": 3.6, "mode": "once", "start": 0, "ease": "gentle", "face": true, "moves": ["mv-ab5140"]}}` (3.6 s turned out too fast: use 5–6 s, see **Walking that looks like walking** in section 4)
  Each next member starts 0.25 s later and ends 13% further left. Back-row members have lift 22, size 26, z 10. Thing: `{x: 80, y: 32, size: 28, enter: pop, move: float}` (the Salt March used 20, which reads as an emoji: use 26–32 for a supporting prop).
- **Salt March · Dadaji asks** (from Presenter). The narrator (`talking`) enters `from-right`, `springy`, with `moves: ["m-arm-swing"]` during the way in; a scroll swings in at x 80, y 28, size 26 or more.
- **Salt March · Map facts** (from Cork wall · Picture). Three props at x 50/28/72, sizes 32/28/28, delays 0.2/0.9/1.5, entering grow/bounce/swing, then moving tilt/float/sway.
- **Salt March · Shore reveal** (from Picture). The crowd rises `from-bottom` (`gentle`); the crown pops in and falls (`exit fall at 0.8`).

**A scene's own cast (the Shah Jahan video, 2026-11-30).** Scene 3, "the sons' war, and Aurangzeb won": Aurangzeb at `{x: 52, lift: 12, size: 46}` (box: height 42–88 from the top, head about 42–54). The crown "above him" sits centred at `{x: 52, y: 22, size: 30}` (box about y 14–30), between the title text and his head. The sword is beside his head at `{x: 17, y: 34, size: 30}`. The first try put the crown at x 80, y 30, size 24: in a corner and too small, so it didn't say "he took the crown".

**2026-12-02:** a template's **`bg_motion`** (Backdrop → Atmosphere; up to 6) is drawn over its scenes' place picture; a scene's `bg.motion` overrides it. **`cast.layers`** {text?, captions?: {z?, hide?}} puts the title text and captions in the Layers' order (behind a picture they're drawn with the pictures and move with the camera). Layout **`custom-cast`**: characters as the cast places them, none mirrored by itself. In the editor, SFX is a tab of Audio.


## Motion effects (2026-12-15, add-on)

When `/state` → `addons` has `motion-effects`, title text and captions blocks get more settings, all with keys starting
`fx_` and `addon` naming the effect (see each add-on's `block_settings` in `/state` → `addons`). They go in a template's
`settings.big_text` / `settings.captions` or a clip's `template_settings` like any setting, and all start at `None`:

| Key | Values | On |
|---|---|---|
| `fx_letters` | None, Fade in, Rise, Drop, Pop, Blur in, Spin, Wave | title text, captions (not karaoke) |
| `fx_letter_gap` | 0.01–0.3 s between letters | title text, captions (not karaoke) |
| `fx_letter_ease` | Spring, Smooth, Gentle, Snappy, Back, Elastic, Bounce, Linear | title text, captions (not karaoke) |
| `fx_line`, `fx_line_colour`, `fx_line_time` | None, Underline, Highlight, Strike, Box, Circle, Scribble; a colour; 0.2–3 s | title text, captions |
| `fx_shape`, `fx_shape_to`, `fx_shape_colour`, `fx_morph_time` | None, Circle, Square, Star, Heart, Burst, Blob, Speech bubble; "Stays the same" or a shape; a colour; 0.3–5 s | title text |
| `fx_path`, `fx_path_time`, `fx_path_turn` | None, Arc, Wave, Loop, Swoop in, Zigzag, Spiral in; 0.4–6 s; Turns with it, Stays upright | title text |

None of them is on a block whose motion is `none` (it draws nothing). A wrong value, or one on a block it isn't on, is refused while the effect is installed; while it isn't, an `fx_` value is kept as it is if it's a number, a text of 200 letters at most or true/false. Pick effects
only when the owner asks for them or the template already uses them (rules: big features are opt-in).

**Smart overlays (2026-12-13, add-on)** are not part of a template: a scene carries its own (the video's `explainers` field; video-json.md), drawn above its things and below its title text and captions. The Catalog's Smart overlays pages only show them playing. **Their order (2026-12-27):** each may have `layer: {z: 0–99, hide?: true}`, on the same scale as the pictures' and words' `z` in `images.layers` (higher is nearer the front; words can be put behind one). Without it, an overlay is just in front of the characters and things and behind the words. Its place and size stay `place: {x, y, w}`. The owner arranges them in Staging → Layers.

## Video styles (2026-12-27, add-on)

When `/state` → `addons` has `video-styles`, each style is listed there too (`silent-film`, `paper-cutout-puppet`, `limited-animation`, `pixel-art`, `minimal-counter-story`, `stick-figure-story`, `sketch-note`, `whiteboard-explainer`, `colored-shadow-puppetry`, `stop-motion-play`, `woodcut-print`, `dark-pixel-grunge`, and with the 3D player installed `low-poly-neon-3d`, `papercraft`, `cardboard-diorama`, `hd-pixel-sprite-3d`, `hand-puppet-theater`) with
`video_style`: `works` (`any`: works on any scene; `artwork`: needs its own artwork; `3d`, 2026-12-28: for 3D scenes only), `settings` (each `key`, `label`,
`type`, `default`, limits and `help`) and `creation_style`. A style is laid over the template; it doesn't change blocks.

- The owner picks it in the template editor under Camera → Video style: on a template (`POST /templates` with `video_style`,
  `video_style_settings`; every scene that uses it) or on one scene (`change_scene`, same fields). A scene follows its
  own, then its template's, then its video's, then its project's; `set_video_settings` and `set_project_settings` still
  take the fields (kept from before 2026-12-27), but set it on the template or the scene unless asked otherwise. A scene's `"none"` turns it off for that scene; `null` takes the field away (the level above's again).
- The `studio_resources` tool lists every style with its settings and defaults, so no id or setting has to be guessed.
- **Which fits what:** light looks (`sketch-note`, `whiteboard-explainer`, `stick-figure-story`, `minimal-counter-story`) replace or pale the background, so don't tell the story with the place (a 3D scene as the place stays, paler: its people are in it); `colored-shadow-puppetry` hides faces, so nothing may depend on a look or a mouth; `pixel-art` and `dark-pixel-grunge` lose small things, so keep people and things large. `whiteboard-explainer` draws the characters first, then the things, and is done by three quarters of the scene: give it two or three.
- **For 3D scenes (2026-12-28):** `low-poly-neon-3d` (flat faces, dark colours, neon edges and floor lines, a dark sky) `papercraft` (paper or card, folded faces, soft colours, cut edges, a paper sky), `cardboard-diorama` (card in a box, brown, one lamp), `hd-pixel-sprite-3d` (big square pixels, few shades, outlines) and `hand-puppet-theater` (felt, the cast bobbing like puppets, a stage lamp and curtains) change only a scene whose place is a 3D scene (a picture with `scene3d`); any other scene stays exactly as it is, so give them to scenes made in the 3D scene maker. They are listed only when the 3D player is installed; without it a saved one is kept, not applied. A land or thing with its own Surface keeps it under Papercraft, Cardboard Diorama and Hand Puppet Theater. Their Movement steps the 3D scene too.
- `movement`: `Smooth`, `15 a second` or `10 a second`. In steps, everything moves in steps except captions and talking mouths. (Limited Animation calls it Hold each pose.)
- `variation`: 1–99; the same number always gives the same grain, wobble, shapes or poses, a new one a different but steady pattern.
- A wrong id shape or value type is refused; an unknown id is kept (drawn without a style until it is installed). A
  setting outside its limits is held to them when drawn.
