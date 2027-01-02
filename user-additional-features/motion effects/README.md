# Motion effects (an add-on)

Text and motion effects for scenes: letters that come in one by one, lines drawn on like a pen, shapes that melt into
other shapes, and curves that text and cast members travel along and turn with. Added 2026-12-15, in this layout at the
owner's ask: one folder per effect in `user-accessible-functionalities/`, so more effects can be added later.

Self-built, after ideas from [Anime.js](https://animejs.com) (MIT): its timing (easings, springs, stagger, keyframes),
text splitting, line drawing, morphing and motion paths. No Anime.js code is copied or ported, so NOTICE has no line for
it; if code is ever ported, credit it there.

## Where it is

- **Catalog → Templates → ✦ Motion effects**: every effect and its looks, each card playing on hover (or when pressed; only when pressed if the device asks for less motion).
- **A title text or captions block's Settings tab**: the effects' settings, under each effect's name (Letter by letter,
  Drawn lines, Morph, Motion paths). They start at None, so nothing changes until you pick one (opt-in, rules.md). A
  setting is left off blocks it does nothing on (`skip_motions`: blocks that draw no text, and karaoke captions for the letters).
- **A cast member's path** (template → Cast → Moves across): **Smooth curve** and **Turns along the way**.
- Agents: `/state` → `addons[]` lists each effect with its `block_settings`; `templates.blocks[].settings` carries the
  `fx_…` settings with `addon` naming the effect.

Without this folder the studio is as it was: no tab, no settings, scenes drawn as before. A template that has an
effect's setting keeps it (unchecked, if it's a number, a short text or true/false) while that effect isn't installed.

## How it works

- Everything is a pure function of time. Each effect samples its motion into CSS `@keyframes` (24 to 40 steps, linear
  between them), so a scene stays CSS only (no scripts), the preview and the export match, and every export is the same.
- `core/`: the timing (easings, springs, stagger, keyframes), the shape maths (curves through points, a point and
  direction along a path, resampling and aligning shapes) and the list of effects. See `core/README.md`.
- `user-accessible-functionalities/<effect>/`: one folder per effect, each an add-on of its own (`addon.json` with its
  `block_settings`, and `page/<effect>.js` that registers it with `mfxRegister`). An effect draws from the time and its
  settings only and never uses or names another effect (the node checks fail if one does); take a folder out and the rest
  still work. An effect whose script loads before `core/registry.js` waits in `MFX_WAITING` and is registered when it loads.
- `page/motion-effects.js` hands the studio two hooks (`ADDONS["motion-effects"]`): `sceneText` (the studio's title text
  and captions ask it for letters, a wrap and extra animations) and `castPath` (a smooth curve for a cast path).
  `page/catalog-tab.js` adds the Catalog tab.

## Adding an effect

1. Make `user-accessible-functionalities/<name>/` with an `addon.json` (`id`, `name`, `what`, `order` (where its settings come in a block's Settings tab, and where it comes in the Catalog and in drawing; since 2027-01-02 the effect's name and order are read only from here), `scripts`, and
   `block_settings` for the kinds it works on: settings like a block's own, keys starting `fx_`) and a README.
2. In `page/<name>.js` register it as the other effects do (`mfxRegister({ id, pic, parts, text?, wrap?, anims?,
   castPath?, looks })`, see `core/registry.js`). Draw from time and settings only; no `Math.random`, no clock; look up a
   saved name with `mfxPick` (only the table's own entries).
3. Add its checks to `test/frontend/motion_effects.mjs`.

## Effects

| Folder | What it does | Settings |
|---|---|---|
| `letter by letter` | Title text and captions come in one letter at a time: Fade in, Rise, Drop, Pop, Blur in, Spin, Wave. Whole letters, so Hindi conjuncts (क्ष, स्ते) stay together; Arabic, Urdu, Hebrew and other joining or right-to-left text comes in as one piece. | Letters come in, Between letters, Letters move |
| `drawn lines` | A line drawn on like a pen: Underline, Highlight, Strike, Scribble (on every line of the text), Box, Circle (round all of it). | Line drawn on, Line colour, Line draws in |
| `morph` | A shape behind title text that pops in and melts into another: Circle, Square, Star, Heart, Burst, Blob, Speech bubble. | Shape behind, Shape melts into, Shape colour, Melts over |
| `motion paths` | Title text arrives along a curve (Arc, Wave, Loop, Swoop in, Zigzag, Spiral in), turning with it or staying upright; and cast paths can be smooth curves that turn. | Flies in along, Flight takes, On the way it |

## Files

- `addon.json`: id `motion-effects`, holds `user-accessible-functionalities`, `core/*.js`, `page/*.js`, `page/motion-effects.css`.
- `core/`, `page/`, `test/`, `user-accessible-functionalities/`: see each one's README.

## Tests

`src/test/run.sh motion_effects`: the add-on and its effects load and are served, the blocks carry their settings, a
template keeps them and refuses wrong ones, a cast path takes `curve` and `turn`, the studio with only one effect, and
`test/frontend/motion_effects.mjs` in node (timing, shapes, Hindi letters, every effect's scene output, and the same
output as without the add-on while every effect is None, for 16 cases: four title text motions by four caption modes;
headings that never take the long way round; right-to-left, long and empty text; no effect naming another).
