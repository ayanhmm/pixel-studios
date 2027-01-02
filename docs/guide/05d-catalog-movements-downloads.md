# The Catalog: things that move, and where downloads go

### Things that move: whole, or by their parts

Every thing in a scene can keep moving after it comes in: the Things block's **Moves** setting (above) moves the whole picture, for any picture, SVG or not.

An SVG thing can also have **moving parts**, like a rigged character: groups with these ids. Then a bird's tail wags and its wings flap, a fan spins, a lamp's flame flickers. Any part can be left out, and parts move together with the **Moves** setting:

| Part id | What it does | Turns around |
|---|---|---|
| `ps-tail` | wags | its left edge (draw the tail on the left, or give a pivot) |
| `ps-wing-l`, `ps-wing-r` | flap together | the edge nearest the body |
| `ps-head` | tilts now and then | its bottom |
| `ps-eyes` (or `ps-eye-l`, `ps-eye-r`) | blink | its centre |
| `ps-ear-l`, `ps-ear-r` | twitch | its bottom |
| `ps-leg-l`, `ps-leg-r` | paddle, taking turns | its top |
| `ps-fin` | sways | its left edge |
| `ps-petals`, `ps-leaves` | open a little, rustle (a character can wear leaves too) | their bottom |
| `ps-hair`, `ps-cloth` | long hair; a cape, a scarf's end, a flag: stir a little (2026-12-29) | their top |
| `ps-spin` | turns round and round (a wheel, fan, propeller, planet's ring) | its centre |
| `ps-glow` | glows brighter and dimmer | |
| `ps-flame` | flickers | its centre |

Add `data-pivot="x y"` (in the SVG's own units) to turn a part around another point; that's best for tails and wings. Draw it as it's seen in the scene (side-on for animals), filling its square. It's worth it for things that come back often, like a project's mascot animal; most things are fine with **Moves** alone. The sample bird (`static/graphics/template-samples/thing-bird.svg`) shows how.

**Wind and waves as movements** (2026-12-29): Catalog → Rigging → Movements has **Wind, gentle breeze**, **Wind, strong**, **Waves, floating gently** and **Waves, stormy**, each for 2D and for 3D. The wind blows to the right of the screen. They fit any picture that moves: in the wind the whole picture leans, and its leaves, petals, hair, cape, scarf or tail stream, whichever it has; on the waves it rises, falls and rocks like a boat. In 3D, **Leaves in the wind (3D)** also puts a crown and shoulders of leaves on a character.
*How to give a character something that moves in the wind:* Workshop → Drawing desk → build a character → **Moves in the wind**: leaves on the head, a scarf or a cape. Long hair and a braid move too. Save it, then its **✎ Edit → Movements** → add a Wind movement. For a 3D character add **Leaves in the wind (3D)**.

**The first character in a scene speaks.** Its mouth moves through each word of the scene's narration (spread over the scene for now; with word timings from a timing model, it will follow the voice). The second character of a two-character layout is drawn mirrored, facing the first.

**Lip sync** (2026-12-11; on by default since 2026-12-12): with a timed voice, a talking character's mouth takes the shape of each sound instead of only opening and closing. The studio works out the sounds of each word itself (English from the CMU pronouncing dictionary that ships with it; Hindi in Devanagari or in Latin letters by its spelling), turns them into nine mouth shapes, and keeps them in a small file beside the voice's audio (`<audio>.mouth.json`), so Compile reuses them. The nine shapes follow Rhubarb Lip Sync's naming:

| Shape | Layer | Mouth | Sounds |
|---|---|---|---|
| A | `ps-mouth-a` | lips pressed together | M, B, P |
| B | `ps-mouth-b` | a little open, teeth together | K, S, T, EE and most consonants |
| C | `ps-mouth-c` | open | EH, AE (bed, cat) |
| D | `ps-mouth-d` | wide open | AA (father) |
| E | `ps-mouth-e` | a little rounded | AO, ER (thought, bird) |
| F | `ps-mouth-f` | puckered | OO, W |
| G | `ps-mouth-g` | upper teeth on the lower lip | F, V |
| H | `ps-mouth-h` | tongue up behind the teeth | L |
| X | `ps-mouth-x` | at rest | the pauses between words |

- **Drawn characters:** draw the mouth's lip-sync positions (Catalog → Templates → Movable aspects → Mouth: *Lip sync A* to *Lip sync X*) as layers inside `ps-head`. With lip sync on, a character with at least one of A to H speaks with them; a shape it hasn't got is shown by the nearest one it has (C for D, B for G…), then by the open or closed mouth. A character with none gets **default shapes** (2026-12-12): its open mouth (`ps-mouth-open`) is shown wider, narrower, taller or flatter for each sound (round and small for OO and W, flat for F and V, closed for M, B and P), and a drawing with only a closed mouth has that one stretched open the same way (to at most one and a half times its height). A mouth you moved or turned in the drawing stays where you put it. These layers stay hidden whenever it isn't speaking with them (with lip sync off, a drawing that has them but no `ps-mouth-open` opens and closes with them).
- **3D characters:** the mouth opens as wide as each shape and rounds its lips for E and F (with a pucker shape such as `mouthPucker`, `viseme_O` or `viseme_U`, or the studio's own `f-mouth-pursing`). A model with only a mouth-open shape still opens and closes in time with the sounds, and one with no mouth shapes but a jaw bone drops its jaw for each sound (2026-12-12; with lip sync off it keeps its jaw still, as before).
- **Turning it off:** it's on by default (the owner, 2026-12-12), for 2D and 3D characters alike. A template's cast (**Lip sync: Off**) turns it off for a character in every scene made from it; a scene's Pictures tab (**Lip sync**: As its cast says, On, Off) turns it on or off for one character in that scene. Off, its mouth only opens and closes. Videos and templates saved before 2026-12-12 that never set it now play and compile with lip sync; set Off to keep the old mouth.
- Words not timed (no timing model) keep the old open-and-closed mouth.
- How to draw the nine mouths, what a missing one falls back to and how to check a character: *Drawing a character that speaks (mouth shapes)* in the Catalog's SVG characters part.

**Making your own:**
1. **In the studio:** Catalog → Images → **＋** → **Build a character** (quick) or **Draw a character** (from scratch), above.
2. **In a design app:** draw the character in layers, name the layers (groups) `ps-head`, `ps-eyes`, `ps-mouth-closed`, `ps-mouth-open`, `ps-arm-l`, `ps-arm-r`, `ps-leg-l`, `ps-leg-r`, export as SVG with layer names as ids, and add the file in **Catalog → Images**. Tag it *character*.
3. **Ask an AI agent:** paste this into Claude Code, with your description:
   > Read user-additional-features/agent autopilot/agents/main.md in the Pixel Studios folder, then user-additional-features/agent autopilot/agents/media.md, the part "SVG characters". Draw a rigged SVG character for Pixel Studios: <who: age, clothes, colours, hair>. Follow the rig exactly (ids ps-head, ps-eyes, ps-mouth-closed, ps-mouth-open with opacity 0, ps-arm-l, ps-arm-r, ps-leg-l, ps-leg-r, with data-pivot), viewBox 0 0 200 400, flat colours, no scripts or outside links. Add it with POST /api/images/code, tagged character, person, rigged.
4. **Copy a demo one:** open its file in `user-data/media/images/library/`, change the colours or shapes, and add it again with **＋ SVG code**.

**🦴 means rigged:** the character's parts are named, so scenes can move them (a skeleton). Its card says what it can do (talks, blinks, waves, walks, nods). Make any drawn character rigged in **＋ → Paste SVG code → 🦴 Make it move (rig)**, or build one with **＋ → Build a character**.

**Trying one:** pick the character in the scene's **Images** tab (or give a character in Components → Images the picture with **🖼**), pick the **Talking character** template (or a template with the Talking, Wave hello or Walk in block) for the scene, and press **▶ Generate on this Mac**. The ▶ previews on Catalog → Templates use two rigged sample characters, so they show the talking too.

**Using them:**

- **A project** picks the templates it uses and its default (its page → Default settings → Voice & style), so its videos keep one look.
- **A video** can choose another default, tick more templates for itself, and choose its own **music** (a Sound block) over the template's (its **Voice & style** tab).
- **A scene** can pick its own template and change it just for that scene (Clip tab → Scene → **Change the template for this scene only**): swap a block (for example the camera "Zoom on face" for the dramatic line), and change any block's settings (a slower zoom, another caption colour). **Save for this scene** keeps them; **↺ The template's settings** goes back. **▶** plays the scene's version, and **Instructions for this scene** shows exactly what a renderer would be given: the frame, the scene's words and pictures, and each part with this scene's values.
- **Each scene is checked against its template:** "needs 2 characters, has 1", "needs a place", "needs on-screen text", or "Krishna has no picture yet". **AI Scripts** shows the same check for each scene before you create the video.
- A template in use can't be deleted; neither can a block one of your templates uses.

![Resources → Templates](../../static/graphics/guide/templates.jpg)

![A template on its own page: its blocks, the template playing, what it needs](../../static/graphics/guide/template-editor.jpg)

![⑂ Split into clips: the script's parts become clips on the scene board](../../static/graphics/guide/split-script.mp4)

1. Pick a project → **＋** (beside **Edit project**) for a **New video**. Type a title, an optional **script** (voiceover, on-screen text, notes), and one clip idea per line (most videos are 3–6 clips of 5 seconds). Then either:
   - **Create & start making clips**, or
   - **Save script for later**: keeps the title, script and clip ideas and starts nothing. Open it any time and switch it to **Produce** at the start of its timeline (or back to **Script** to park it again).
2. On a clip, click **Copy prompt & open Kling** (or whichever site). The site opens in a new tab with the full prompt on your clipboard.
3. On the site: paste (`⌘V`), choose the project's shape (9:16 or 16:9) if it has the option, generate, then **download** the video.
4. Back in the studio, the clip changes from *waiting* → *processing* → *ready* on its own.
   - You can start several clips at once.
   - Downloaded the video some other way? Use **or add a file…** on the clip (it copies the file in).
   - **↑ ↓** change the clip order.
5. When the clips are ready, click **Build**. Each clip is cropped and fitted to the project's shape and they're joined in order into `final.mp4`, in one go (plus the project's other formats). If you change clips or the crop afterwards, the page tells you to rebuild. While a scene is still being made (rendered on this Mac, or its video still being read), Build says which one and waits for you to press it again, instead of making a video without it.

**Resources → Branding → Watermarks** (the **watermarks add-on**: see **Add-ons**) is where watermarks are made, edited and sorted. Each is a **card** with its preview; the bar above filters them (text, pictures, waiting), searches and sorts. **Click a card** to edit it on **a page of its own**, with its name and folder in a bar on top, two side tabs (**What it is**, **Where it sits**) and a large preview with the shapes above it; **Save watermark** keeps it, and changes not saved yet wait while you look elsewhere. **＋** opens **Workshop → Watermark maker** (also at the foot of a video's **Branding → Crop & watermark**), where **Made from** has two ways: the **Watermark creator** (made here) or **Create externally**, which describes a logo and has an image site from Connections draw it: the prompt is copied, the site opens, and the first picture you download from it becomes the watermark (white made see-through if that is on). **Drag** a watermark onto a folder to move it in, or onto the list to take it out. The **Watermark creator** makes a **picture** (a PNG with a see-through background works best; kept in `user-data/branding/watermarks/pictures/`, apart from Catalog → Images) or a line of **text** with a **font** (the Mac's own fonts), **colour** and **style** (shadow, outline, dark box or plain), with a live preview. **Where it sits** sets its default place, size and opacity for every video shape: pick a shape (9:16, 4:5, 1:1, 16:9, 2:3, 4:3) to see it there, and tick **Only for this shape** to give that shape its own place. Folders (the folder button; rename or remove on hover) group them; each watermark's folder menu moves it.

![A watermark's own page: what it is, a large canvas, where it sits](../../static/graphics/guide/watermark-editor.jpg)

**One crop and watermark for the whole video.** The card **Crop & watermark for this video** sets them for this video only: choose **One crop for every clip of this video** and drag the box, so all its clips are cut to the same size, and pick its own watermark (or **None**). Both start as the project's (**The project's crop**, **Same as the project**).

**A clip's own crop and watermark.** Each clip's preview shows the video as it was downloaded, with what the crop cuts off **greyed out**, the site's watermark areas marked, and your watermark drawn on it. Press **✎ Crop & mark** under it to drag the box for that clip alone (edges and corners resize, the middle moves) and to give it its own watermark (or none), then **Save**; **Reset** puts it back on the video's. The most specific one wins: a clip's own, else the video's, else the project's. Undo works for all of them.

**🎞 Post production (2026-12-08, the film editor add-on).** Click a video's **🎬 Final video** card, then **🎞 Post production**: a video editor opens, laid out as Compile joins the video. Each scene is a piece on the **Video** track (the **Overlay** track above it is for pictures and clips drawn on top: higher tracks cover lower ones), and each scene's voice, each sound effect and the music are pieces on the **Voices**, **Sound effects** and **Music** tracks. Drag a piece to move it (a voice can run past its scene's cut into the next), drag its edges to trim it, drag the dots at its top corners to fade it, and press **S** to split it at the playhead (linked pieces split together; ⌥-drag moves a copy). **🔊 Detach sound** (right-click a scene) gives a scene's own sound a piece of its own, to start it before the cut or carry it on after. A piece's settings (on the right) have its volume, speed, fades, loop and fit; ❄ Freeze frame makes a still on the nearest free track above. Tracks can be renamed, hidden, muted, locked, and **⤵ ducked** (music goes quieter under voices). **＋ Add** in the top bar opens a pop-up with the scenes, voices, files you bring in from your Mac, and your Catalog's sounds, pictures and videos: press ＋ on one, or drag it onto a track. ⌘Z undoes; the keys are in Site Settings → Shortcuts → Film editor. (2026-12-24) The top bar's buttons are symbols (rest on one to see what it does); the left side has the whole video's settings and how the selected piece sits on the screen, the right side the piece itself; right-click menus are short, with Speed, Fades, Select, Colour and Height opening beside their line. **Export** makes the edit the video's Final video, the one that's posted; the compiled one is kept, and **↩ Use the compiled one** (on the Final video card, or in the editor) switches back. The scenes themselves never change: the edit is a list of its own (`post-production.json` in the video's folder). A scene changed later keeps its place and trims where they fit (⚠). Compiling again makes the compiled video the Final video again, and the edit waits, out of date, for its next export. A scene added to the video later is pointed out once (add it from ＋ Add → 🎬 Scenes). **Later on 2026-12-08:** every voice is in the editor (each scene's own and its voice pieces, a voice added later put in once; **＋ Add → 🎙 Voices** lists them all, ⚠ marking one that starts outside its scene, which Compile leaves out); **never two pieces at once on one track** (trims stop at the next piece; a piece dropped where another is makes room: in before it on its first half, after it on its second half, the pieces from there on move later, linked ones and ⛓ sync-locked tracks with them, ⌘Z puts them back); a picture or clip can be **placed, sized, cropped and cut into a shape** (rounded, circle, heart, star, diamond) on the preview; **track functions** (🎧 solo; in a track's ⋯ menu: volume, opacity, colour, height, select all / after the playhead, ⛓ sync lock, move, duplicate, delete with its pieces; drag ⠿ to move a track); and **Save** keeps the edit as a video of its own (a version), listed on the video's timeline under **🎞 Post production video**, after the Final video card (open, show in Finder, delete into Recently deleted). Only the project's main shape is edited; other shapes stay as compiled (the Final video card says so). A captioned version remembers which Final video it was made from: switching between the edited and the compiled one puts it out of date, and switching back makes it current again. Files brought into a video's edit and its stills go into Recently deleted and into a project backup with the video; a video's JSON export doesn't carry the edit. Without the film editor add-on, the button (and the switch) show a pop-up saying to contact the app administrator, and a video already using its edit keeps it.

**Safer post production** (code review 2026-12-08 #13–#19): one export or save at a time per video (opening the editor no longer clears that guard; each export writes its own temp file); ✕ waits for a save that's still sending, sends what changed meanwhile, and asks before closing if it couldn't be saved; ❄ Freeze frame works on a file brought into a studio video; a piece copied in another editor isn't pasted here (its files are that editor's); Corners at 0 % are square in the export as in the preview, and a fade is at most half its piece in the inspector, the preview and the export alike; a phone video stored on its side is placed and cropped as it's shown; and ⬇ Export says so when a scene was remade or taken out while the editor was open ("close the editor and open it again") instead of exporting something other than the preview.

**With the keyboard** (code review 2026-12-08 #43): Tab reaches each piece on the timeline, and Enter or Space selects it (⇧ adds it to the selection); a focused slider keeps its arrow keys and a focused button its Space and Enter (they no longer move the playhead or play).

**Keeping a copy without posting.** **⬇ Export a copy** (under the finished video), **⬇ Export** next to each other format, and **⬇ Export** under each clip (that clip cropped and fitted on its own) save a copy in `user-data/work/exports/` and show it in Finder. Copies are named after the video and never replace an earlier copy ("… (2).mp4").
**Faster copies** (2026-12-01): each ⬇ has a speed menu beside it (**1×** as built, 1.25×, 1.5×, 1.75×, 2×, 2.5×, 3×). A faster copy plays that much faster, its sound too at the same pitch, and is named with its speed ("… (1.5x).mp4"). The video itself stays as built. The menus follow the last speed you picked.
6. The video's page shows where it can go. Press **Open Instagram dashboard** or **Open YouTube dashboard** to post it.

### Where downloads go, and how the studio knows which site they're from

**Set your browser to download into the studio's inbox, `user-data/downloads/`.** In Chrome: Settings → Downloads → Location → Change… (**Settings → Storage… → Copy path** gives you the full path). Or turn on "Ask where to save each file" and pick that folder. You can add other folders to watch in **Settings → Storage…**.

**Each video is matched to its site.** Your Mac tags every downloaded file with where it came from (Finder → Get Info → "Where from"). When a new video lands in the inbox:

1. The studio reads that tag and finds the **waiting clip whose site it is**. A Kling download goes to the Kling clip even if a PixVerse clip has been waiting longer.
2. It moves the original to **`user-data/downloads/<site>/<video>/`**, and the clip shows *✓ Downloaded from Kling (app.klingai.com)*.
3. A video from a site **no waiting clip uses** (say a Canva export) is **left alone** in the inbox.
4. A video **with no tag** (rare) goes to the oldest waiting clip, marked *Source unknown, check it's the right video*. Turn that off in **Settings → Storage…** to make the studio skip untagged videos.

It only looks while a clip is *waiting*, only at video files (`.mp4 .mov .webm .m4v`) that appeared after you clicked *Copy prompt & open*, and never inside subfolders. If a site's downloads stay *waiting*, its videos probably come from another domain: check "Where from" in Get Info and add that domain to the site.

**Tip:** for voiceover, music or on-screen captions, open `final.mp4` in the free CapCut app first, then add the edited file back to a clip.

---
