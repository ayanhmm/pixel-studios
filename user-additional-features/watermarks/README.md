# Watermarks (add-on)

Your own watermarks, pictures or lines of text: made and sorted in **Resources → Branding → Watermarks**, added to a
project, video or clip in its crop and watermark section, and stamped on when videos are built. A folder only loads from
its proper place; put elsewhere it's ignored.

```
addon.json                    id "watermarks"
server/WatermarksAddOn.java   the entry (the folders below are in server/; each has a README)
server/web/                   the /api/watermarks routes
server/service/               watermarks, folders, a downloaded picture; Stamp = stamping them on at Build
server/api/, server/validation/, server/dao/   interfaces and constants; checks; writing the saved files
test/java/unit/                    unit tests
page/marks-and-panels.js      drawing watermarks on the crop box, the "Your watermarks" panels
page/marks-page.js            the Watermarks page
page/mark-editor.js           making or editing one watermark
page/watermarks.js            the template layer, and what the add-on gives the studio's page (loaded last)
```

## How to

- **Add a watermark to videos:** Resources → Branding → Watermarks → ＋ (opens Workshop → Watermark maker: text or picture) → Save watermark; then add it
  in Edit project → Branding (or a video's, or a clip's, crop and watermark) → Save, and build.
- **Place a watermark inside scenes:** Catalog → Templates → a template of yours → 🎭 Staging → 📐 Layers → **Watermark** (it has no 🗑: only characters and things can be deleted there): drag it, set
  across, down, size and seen, or move it behind characters. It shows your first watermark; each video draws its own there.
  Once set, the watermarks are drawn into the scene as it is made (Build doesn't stamp them again); after changing a
  watermark, Compile makes those scenes again. A shape other than the video's own is cut from that picture, mark and all.
  Left untouched, watermarks are stamped on top at Build.
- **Remove watermarks:** stop the studio, take this folder out, start with `./run.sh`. The Watermarks entry stays and
  says "Watermarks cannot connect. Ask the administrator." Videos set to carry watermarks are built without them, with a
  warning that stays until they're rebuilt with them or set to carry none.
- **Put it back:** the folder into the same place, then `./run.sh`. Videos built without their watermarks need a rebuild.

## Kept in the studio

Saved watermarks stay in the studio's `user-data/branding/watermarks/` (pictures in `pictures/`) and
`user-data/branding/watermark-folders.json` (an agreed exception to an add-on keeping its data in its own folder), and
each project's, video's and clip's choice in its `brand`. The studio itself loads them, backs them up and restores
them, checks them on import, and restores them from Recently deleted (`Brand.java`). Cropping, the fonts and a site's
watermark areas (Connections) are the studio's own. A video built without its watermarks has `final_unmarked` in its
`reel.json`.
