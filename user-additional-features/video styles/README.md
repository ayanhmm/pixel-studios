# Video styles (an add-on)

Whole looks for scenes (Silent Film, Paper Cutout Puppet, Limited Animation, Pixel Art, Minimal Counter Story, Stick
Figure Story, Sketch Note, Whiteboard Explainer, Colored Shadow Puppetry, Stop Motion Play, Woodcut Print, Dark Pixel Grunge): a style changes how a scene looks (colour, grain, paper edges, shadows) and how it moves (in
steps of 10 or 15 pictures a second, with small fixed jitters), on top of any template. Added 2026-12-27 at the owner's
ask, laid out like the motion effects add-on: one folder per style in `user-accessible-functionalities/`, so more styles
can be added later. All of it is our own code and artwork; no library.

## Where it is

- **Catalog → Templates → Video styles**: a card for each style. Press a card to watch it on a sample scene; its menu
  has **Change and try** (nothing is saved) and **Add its Creation style card** (a card that tells agents how to write for the
  style; added only if no card has the same title, and never over one of yours). Each card says **Works on any scene**
  or **Needs its own artwork**.
- **The template editor's Video style tab** (the last entry of its Blocks side menu), on a template's own page (all
  its scenes) or in a scene's template editor (that scene only). A scene follows its own, then its template's, then
  what its video or project kept from before (owner, 2026-12-27: not in Setup → Visuals).
  It starts at **None**, so nothing changes until you pick one (opt-in, rules.md). The style's few controls show under
  it, the editor's preview beside them; **Back to the style's own settings** clears your changes.
- A scene can say **None** to have no style even when its video has one.
- Agents: `/state` → `addons[]` lists each style with its `video_style` (settings with help, `works`, `creation_style`)
  and `order`; templates, scenes, videos and projects keep `video_style` and `video_style_settings`.

When a project's style changes, the videos it already has keep the style they had (like its template and camera), so
old videos look as they did. Without this folder the studio is as it was: no tab, scenes drawn as before. A saved style
is kept and shows "kept, not applied" with the contact-admin box; a style whose folder is gone is kept the same way.

## How it works

- The studio's scene drawing asks add-ons two new things (`static/js/scene-render/context.js`): `sceneFrames(settings)`
  (how many pictures a second a scene moves at; `frame-steps.js` then snaps every animation to that grid) and
  `sceneLook(ctx)` (CSS, filters on the pictures, a layer above them and a class on the scene). Preview and the made
  video use the same drawing, so they match. With no style both answers are empty and the scene is exactly what the
  studio drew before (checked in node for every template).
- Captions and mouths stay smooth: captions are drawn with the steps turned off, and lip-sync keyframes don't go
  through the animation helper. Big text moves in steps with the rest.
- Every picture comes from the scene's time and a fixed seed (the video's and the scene's ids and the style's
  **Variation** setting): grain, flicker and wobble are `@keyframes` with one held picture per frame, so any moment can
  be drawn first and every export is the same. No `Math.random`, no clock (the node checks fail if one appears).
- Smoothing inside a keyframe step becomes even steps (`steps(n)` per segment), so a style's movement is plain and
  regular, like a hand-made film.
- `core/`: the seed and pattern helpers and the list of styles. `page/`: the studio's hooks, the Style field and its
  Settings window, the Catalog tab. See each README.

## Adding a style

1. Make `user-accessible-functionalities/<name>/` with an `addon.json` (`id`, `name`, `what`, `order`, `scripts`, and
   `video_style`: `works` ("any" or "own art"), `sample` (the sample scene's big text), `settings` (each `key`, `label`,
   `type` number/select/toggle/colour, `default`, `help`; give it `movement` and `variation`) and `creation_style`
   (`header`, `title`, `text`)) and a README.
2. In `page/<name>.js` call `vstRegister({ id, look(ctx, settings, seed) })` and return `{ css, cam, camAnims, over,
   root }`. Draw from the settings and the seed only, name keyframes `${ctx.id}-vst-…`, and use the shared part names
   (`SCENE_PART_CLASSES`), never a template's own.
3. Add its checks to `test/frontend/video_styles.mjs`.

## Styles

| Folder | What it does | Settings |
|---|---|---|
| `silent film` | Grey or old brown, grain, flicker, dust and scratches, a dark edge, a little frame wobble; big text becomes a title card. 15 pictures a second. Works on any scene. | Colour, Grain, Flicker, Dark edge, Scratches and dust, Frame wobble, Big text as title cards, Movement, Variation |
| `paper cutout puppet` | Torn paper edges and soft shadows on the cast and things, paper texture over the picture, a small hand wobble. 10 pictures a second. Works on any scene; looks best with jointed characters. | Paper, Rough edges, Shadow, Paper texture, Hand wobble, Movement, Variation |

## Files

- `addon.json`: id `video-styles`, holds `user-accessible-functionalities`, `core/*.js`, `page/*.js`, `page/video-styles.css`.
- `core/`, `page/`, `test/`, `user-accessible-functionalities/`: see each one's README.

## Tests

`src/test/run.sh video_styles`: the add-on and its styles load and are served with their settings; projects, videos and
scenes keep a style and refuse wrong ones; a project's new style reaches only new videos; a studio with only Silent
Film, and with no add-on at all (the saved style is kept); and `test/frontend/video_styles.mjs` in node.
