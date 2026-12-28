# Video styles (an add-on)

Whole looks for scenes (Silent Film, Paper Cutout Puppet, Limited Animation, Pixel Art, Minimal Counter Story, Stick
Figure Story, Sketch Note, Whiteboard Explainer, Colored Shadow Puppetry, Stop Motion Play, Woodcut Print, Dark Pixel Grunge, and for 3D scenes Low Poly Neon 3D, Papercraft, Cardboard Diorama, HD Pixel Sprite 3D and Hand Puppet Theater): a style changes how a scene looks (colour, grain, paper edges, shadows) and how it moves (in
steps of 10 or 15 pictures a second, with small fixed jitters), on top of any template. Added 2026-12-27 at the owner's
ask, laid out like the motion effects add-on: one folder per style in `user-accessible-functionalities/`, so more styles
can be added later. All of it is our own code and artwork; no library.

## Where it is

- **Catalog → Templates → Video styles**: a card for each style. Press a card to watch it on a sample scene; its menu
  has **Change and try** (nothing is saved) and **Add its Creation style card** (a card that tells agents how to write for the
  style; added only if no card has the same title, and never over one of yours). Each card says **Works on any scene**
  or **Needs its own artwork**.
- **The template editor, Camera → Video style**, on a template's own page (all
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
  through the animation helper. Title text moves in steps with the rest.
- Every picture comes from the scene's time and a fixed seed (the video's and the scene's ids and the style's
  **Variation** setting): grain, flicker and wobble are `@keyframes` with one held picture per frame, so any moment can
  be drawn first and every export is the same. No `Math.random`, no clock (the node checks fail if one appears).
- **Styles for 3D scenes (2026-12-28):** a style with `works: "3d"` also gives `look3d(settings, seed)`: plain values
  only (numbers, on/off, short text such as colours). The core asks add-ons for them with `scene3dLook(settings,
  content)` only when the scene's picture behind is a 3D scene, keeps only plain keys and values (`scenePlainLook`), and
  hands them to whatever draws the 3D scene with the backdrop call (`look`). The 3D player reads them in its own
  `stage-style.js`; neither add-on calls the other's code. A scene without a 3D scene is left exactly as it is (its
  frames and its picture don't change), and the Settings window says so. The scene's style comes first, then the
  template's, then the video's or project's, as for every style. These styles are listed only when the 3D player is
  installed; without it a saved one is kept, not applied. They never change saved data, and None draws the 3D scene as
  before. They don't add a second pixel filter or grain: everything is done in the 3D drawing.
- Smoothing inside a keyframe step becomes even steps (`steps(n)` per segment), so a style's movement is plain and
  regular, like a hand-made film.
- `core/`: the seed and pattern helpers and the list of styles. `page/`: the studio's hooks, the Style field and its
  Settings window, the Catalog tab. See each README.

## Adding a style

1. Make `user-accessible-functionalities/<name>/` with an `addon.json` (`id`, `name`, `what`, `order`, `scripts`, and
   `video_style`: `works` ("any", "artwork" or "3d"), `sample` (the sample scene's title text), `settings` (each `key`, `label`,
   `type` number/select/toggle/colour, `default`, `help`; give it `movement` and `variation`) and `creation_style`
   (`header`, `title`, `text`)) and a README.
2. In `page/<name>.js` call `vstRegister({ id, look(ctx, settings, seed) })` and return `{ css, cam, camAnims, over,
   root }`. Draw from the settings and the seed only, name keyframes `${ctx.id}-vst-…`, and use the shared part names
   (`SCENE_PART_CLASSES`), never a template's own.
3. Look at it in Catalog → Templates → Video styles, on a dark sunset and on a light picture, and render a scene: can the
   captions and the title text be read, and are the people still to be made out? A light look adds `vstCaptionEdge`.
4. Add its checks to `test/frontend/video_styles.mjs`.
5. A style for 3D scenes (`works: "3d"`): in `page/<name>.js` give `look3d(settings, seed)` and return only the plain
   values the 3D player knows (`facets`, `tint`, `tint_mix`, `pastel`, `rim`, `rim_glow`, `ink`, `grid`, `grid_glow`,
   `light`, `sky`, `made`, `fps`, `pixels`, `shades`, `spot`, `curtain`, `bob`, `seed`: see the 3D player's `page/stages/README.md`); a new kind of value needs the
   3D player to learn it too. Add its page checks to `src/test/frontend/selftest/styles-3d.js` (smooth and blocky lands,
   smooth, blocky and toy characters).

## Styles

| Folder | What it does | Settings |
|---|---|---|
| `silent film` | A scene as an old film: grey or old brown, with grain, a flicker of light, a dark edge, scratches and dust, and a small wobble of the frame. The title text can become a title card, and the movement jumps 15 or 10 times a second. Works on any scene. | Colour, Grain, Flicker, Dark edge, Scratches and dust, Frame wobble, Title text as title cards, Movement, Variation |
| `paper cutout puppet` | A scene as paper cutouts on a table: rough cut edges and soft shadows on the cast and things, a paper colour and fibres over the picture, and movement that jumps 10 or 15 times a second like puppets moved by hand. Jointed characters bend at their joints. Works on any scene. | Paper, Rough edges, Shadow, Paper texture, Hand wobble, Movement, Variation |
| `limited animation` | A scene as quick TV cartoon animation: each pose held for two or three pictures, bold outlines, flat colours in a few bands, and speed lines if you like. Works on any scene. | Hold each pose, Outline, Outline colour, Colour bands, Colour strength, Speed lines, Variation |
| `pixel art` | A scene as an old game screen: the pictures in big square pixels and a small set of colours, the title text in blocky letters, and thin lines across the screen if you like. Works on any scene. | Pixels down the picture, Colours, Colour strength, Blocky title text, Screen lines, Movement, Variation |
| `minimal counter story` | A scene as a clean, flat explainer built round one number: a plain background with a few simple shapes, the characters and things as flat shapes if you like, and the title text as a very large number or word. Works on any scene. | Background colour, Accent colour, Simple shapes, Characters and things, Title text size, Movement, Variation |
| `stick figure story` | A scene told with stick figures on paper: each character drawn as a stick figure in one of a set of poses (standing, waving, pointing, cheering, thinking), standing and moving where the character does, and swinging its arms and legs if you like. The background fades to paper. Works on any scene. | Ink colour, A colour for each figure, Line thickness, Swing arms and legs, Fade the background, Movement, Variation |
| `sketch note` | A scene as hand-drawn notes in a notebook: the pictures in pencil on lined or squared paper, lines that shift a hair from frame to frame as drawn lines do, and the title text as a handwritten note on a sticky slip. Works on any scene. | Paper, Colour kept, Line wobble, Title text as a note, Note colour, Movement, Variation |
| `whiteboard explainer` | A scene drawn on a whiteboard while you watch: the characters and things turn into marker drawings and appear one after another as a hand with a pen moves across them, and the title text is written in marker. Works on any scene. | Draw while you watch, Start drawing at, Drawing time, Overlap, Drawings, Pen colour, Board colour, Fade the background, Movement, Variation |
| `colored shadow puppetry` | A scene as a shadow play with coloured puppets: a screen lit from behind, and the characters and things as see-through coloured shapes held against it, each in a colour of its own. Jointed characters bend at their joints. Works on any scene. | Light behind the screen, Puppet colour, See-through, Soft edges, Shadows of the set, Lamp flicker, Movement, Variation |
| `stop motion play` | A scene as a little stop-motion film made on a table: fewer pictures a second, a tiny shift and change of light on every frame, characters and things standing a little crooked, a clay or felt surface, and a lamp's soft shadow in the corners. Works on any scene. | Movement, Frame jitter, Crooked pieces, Surface, Surface strength, Lamp shadow, Variation |
| `woodcut print` | A scene as a print cut in wood: only a few ink shades from the ink colour to the paper, carved lines across the darks, the characters in a second ink if wanted, and the paper's grain showing through. Works on any scene. | Ink colour, Paper colour, Ink shades, Contrast, Carved lines, Second ink for characters, Second ink colour, Movement, Variation |
| `dark pixel grunge` | A scene as a dark, dirty pixel game: big square pixels and few colours pushed dark and cold, grime and dust that change on every frame, a heavy shadow round the edges and hard blocky title text. Best with artwork made for it. | Pixels down the picture, Shades of each colour, Darkness, Tint, Grime, Edge shadow, Movement, Variation |
| `low poly neon 3d` | For 3D scenes (2026-12-28): the 3D scene with flat faces, dark colours, glowing neon edges, neon lines on the floor and a dark sky. | Neon colour, Glow, Floor lines, Floor line colour, Darkness, Sky, Flat faces, Movement, Variation |
| `papercraft` | For 3D scenes (2026-12-28): the 3D scene folded from paper or card: flat folded faces, soft colours, darker cut edges, a paper sky and the paper's own texture (a land or thing with its own Surface keeps it). Moves at 15 pictures a second. | Paper, Softness, Cut edges, Folded faces, Light, Sky, Movement, Variation |
| `cardboard diorama` | For 3D scenes (2026-12-28): a cardboard world in a box: everything of card, colours pulled towards brown card, flat cut faces, dark cut edges, one lamp over it and a card sky. | Card colour, How brown, Cut edges, Flat faces, Lamp, Back of the box, Movement, Variation |
| `hd pixel sprite 3d` | For 3D scenes (2026-12-28): a modern pixel game: the 3D picture in big square pixels with a few shades of each colour and a dark outline (the 3D player makes the pixels; no second pixel filter). | Pixels down the picture, Shades of each colour, Outline, Light, Sky, Movement, Variation |
| `hand puppet theater` | For 3D scenes (2026-12-28): a hand-puppet show: the cast bob like puppets, everything of felt, one stage lamp, warm colours, stage curtains and a dark back cloth. The characters keep their own bodies. | Curtain colour, Curtains, Bobbing, Made of felt, Stage lamp, Warmth, Back of the stage, Movement, Variation |

## Files

- `addon.json`: id `video-styles`, holds `user-accessible-functionalities`, `core/*.js`, `page/*.js`, `page/video-styles.css`.
- `core/`, `page/`, `test/`, `user-accessible-functionalities/`: see each one's README.

## Tests

`src/test/run.sh video_styles`: the add-on and its styles load and are served with their settings; projects, videos and
scenes keep a style and refuse wrong ones; a project's new style reaches only new videos; a studio with only Silent
Film, and with no add-on at all (the saved style is kept); and `test/frontend/video_styles.mjs` in node (with and
without the 3D player for the 3D styles). The 3D drawing itself is checked in GitHub's Chrome by the page checks
`src/test/frontend/selftest/styles-3d.js`.
