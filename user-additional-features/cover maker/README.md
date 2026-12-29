# Cover maker (an add-on)

Makes a video's YouTube thumbnail (1280×720) from the video's own frames, characters and title, laid out by a **cover
template**. Added 2026-12-09 (owner: "cover maker: built from the video's own frames, characters and title, using the
template system. accessible via clips editor > branding > yt thumbnail").

## Where it is

- In the studio: a video's **Branding → YouTube thumbnail → 🎨 Cover maker…**. Without this folder the button only says
  who to ask for it (the studio's usual "Contact the app administrator to get it.").
- On its own: `./start.sh` (see `user-standalone-launch-instructions.md`), port 8788, data in this folder's `user-data/`.

## What it does

1. **Cover template**: where the background, up to three characters and the title go, and how the title looks (size,
   colour, outline, a band behind it, capitals, how much darker the background is). Built in: Big title, Hero and title,
   Face-off, Bottom band, The whole cast. ＋ Save as my template keeps the current one as your own; 🗑 Delete template
   moves one of yours to Recently deleted.
2. **Background**: a frame of the finished video (slide to pick it) or one of the scenes' places.
3. **Characters**: the pictures the video's scenes use as characters, in order (pick another, or none, for each place).
   A 3D character shows its poster.
4. **Title**: the video's title (change it here for the cover only).
5. **Use as the thumbnail**: the cover is uploaded through the studio's own thumbnail route
   (`POST /api/reels/<id>/thumbnail/upload`) as an undoable step: ↶ brings the old thumbnail back (from Recently deleted),
   or removes the cover when there was none.

**Two ways** (2026-12-09, owner: "allow both"), chosen at the top of the pop-up:

- **🧩 A cover layout**: the steps above.
- **🎬 From a scene template**: a still of one of the video's scenes (those made from a template), drawn by the studio's
  own scene drawing (`sceneDoc`, as the video shows it: its template, characters, things and place) at a **Moment** you
  slide to, without captions. **Fit**: the whole scene with its sides filled by itself, blurred and darker (the default for
  a vertical video), or filled to the cover and cut to fit (the default for a landscape one). The title goes on top, placed
  as the cover layout picked last says, with the same title controls. How: every animation is paused at that moment, what
  each shows is written into it, pictures become data addresses, a background video becomes its frame, and the whole is
  drawn onto the canvas through an SVG `foreignObject`. 3D scenes and 3D characters stand as they are at that
  moment (2026-12-26, through the core's `still3d`; without the 3D player their pictures are used).
  (2026-12-29) This drawing (`sceneStill`, `freezeStage`, `stageCanvas`) is now the core's, in `static/js/scene-render/still.js`,
  so the video's overview sheet can draw scenes that aren't made yet too; the cover maker uses it from there, as before.

## Files

- `addon.json`: id `cover-maker`, server `pixelstudios.addons.covermaker.CoverMakerAddOn`, `page/*.js` (see `page/README.md`), `page/cover-maker.css`.
- `server/` (see its README; routes in `web/CoverTemplateRoutes.java`): the cover templates. `GET /api/cover-maker/templates`;
  `POST /api/cover-maker/templates {id?, from?, name, description?, layout}`; `DELETE /api/cover-maker/templates/<id>`.
  Your own are `user-data/cover-maker/templates/<id>.json` (the studio's user-data, or this folder's when on its own).
  A layout: `{bg: "frame"|"place", dim: 0–80, title: {x, y, w, size (3–30 % of the height), color, outline, band, caps,
  align}, chars: [{x, y (its feet), h (% of the height), flip?}] (0–3)}`.
- `page/*.js` (see `page/README.md`): draws the cover on a canvas in the browser (no AI model, nothing leaves this Mac).
- `user-data/`: only when it runs on its own.

## Tests

Group `cover_maker` (`src/test/run.sh cover_maker`).

## Sizes, dragging, poses, Thumbnails (2026-12-09)
Pick a size (YouTube thumbnail, Shorts/Reels, Instagram, link, Pinterest or custom); drag the background, characters and title on the preview (corner handles resize, arrows nudge, ⌘Z undoes); give each character a variant and a pose. A video keeps its design in its `cover` field (💾 Keep the design, or Use as the thumbnail). Resources → Branding → 🖼 Thumbnails lists the templates. Template `size` and `layout.bgbox/fit/chars[].pose` are new; sizes of title and characters are % of the shorter side.

## More covers per video
The pop-up's **Cover** row switches between the Main cover and up to 10 named extra covers (＋ Add a cover, ✎ Rename, 🗑 Remove, ⬇ PNG). Branding → YouTube thumbnail lists them as small previews with **Use** (as the thumbnail) and **✎ Edit**. Stored as the video's `cover` (main) and `covers` (list, each with a `name`).

## Turn and one-character form (2026-12-09)
A character place in a cover layout can carry `rot` (-180 to 180 degrees, clockwise, about its middle; drawn before mirroring). Set it with the Turn slider/number (↺ resets) in a video's cover pop-up (once a picture is chosen) and in a template's editor. The per-character settings (Picture, Variant, Pose, Turn, Mirrored) show one character at a time: pick it in the Character menu (or click it on the preview), like the template editor's Staging → Element-wise.

## The pop-ups in segments (2026-12-09)
A video's 🎨 Cover maker and a template's editor show a top bar (cover, size, made from) and **tabs** (Template, Characters, Title, Background), one card at a time; the preview stays in view on the right. In the scene way only Title and Background (the scene, its fit and moment) show.

**Made from** (2026-12-24) has four ways: a cover layout, a scene template, **your image** (kept in the design as `way: "image"`, `image`: its id in Catalog → Images) and an upload (used for the thumbnail, not kept in the design). On Branding → YouTube thumbnail the maker is drawn in the page, not as a pop-up.
