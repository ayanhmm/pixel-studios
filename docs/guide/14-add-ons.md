# Add-ons

## Add-ons (2026-12-03)

Bigger tools that not every owner needs are **add-ons**: folders in **`Pixel Studios/user-additional-features/`**. The
studio reads them when it starts: a folder that's there is used; one that isn't leaves the studio without that tool, and
its buttons, its page and its API answer say: **"Contact the app administrator to get it."** (To install one: put its
folder back directly in `user-additional-features/`, then restart with `./run.sh`, which builds it.)
Both start out installed.

**Publishing** (`publishing/`) is an add-on too, with no window of its own: `publishing/` holds what every platform needs
(uploading, scheduling, stats, accounts, sign-in checks, the dashboards), and in `publishing/user-accessible-dashboards/`
is one folder per platform (`youtube/`, `instagram/`) with its code, its addresses (`resources/configs/`), its pages and, for
Instagram, the Connect Instagram guide. Without `publishing/` the **Dashboards** menu entries stay and open to
**"Publishing cannot connect. Ask the administrator."**, the posting places on a video, a project, Edit project and AI
Scripts say the same, and scheduling is refused (a schedule made earlier is marked failed with those words when its time
comes). With one platform's folder missing, only that platform's places say it. Either way **Mark as posted** and
preparing a thumbnail keep working, what was posted stays on **All generations** and each video's **Publish** tab, and
your sign-ins stay in `user-data/accounts/` and `user-data/youtube-client.json`, untouched, for when the folder is back.
See `publishing/README.md`.

**Watermarks** (`watermarks/`) is your own watermarks, an add-on too. Folders are in the menu on the left, with **＋ New folder** last: drag a watermark onto one, or use **Move to** in its **⋮** menu (2026-12-26). Without it **Resources → Branding → Watermarks**
stays and opens to **"Watermarks cannot connect. Ask the administrator."**, and the **Your watermarks** panels say the
same while cropping beside them keeps working. Your saved watermarks and every project's, video's and clip's choice of
them are kept as they are. A video set to carry watermarks **is still built, without them**, and says **This build has
no watermark** on its page, by its final video and where it's posted from, until it's rebuilt with them or set to carry
none; a copy of such a video or clip says so too. A watermark waiting for a picture from your downloads keeps waiting.
When the folder is back, those videos need a rebuild before they're posted or exported. See `watermarks/README.md`.

**Locally hosted models** (`locally hosted models/`, 2026-12-13) is everything about models running on this Mac: the
Locally hosted cards in Connections, starting, stopping and testing a model, the hosts that come with the app
(`user-accessible-models/`, to copy into `user-data/models/`), the files Test sends (`samples/`) and the Local models
chapter of this guide. The studio keeps only the common way to ask any model (`ModelRole` and `Models` in
`src/main/java/pixelstudios/ai/`). Without the folder **Connections → Locally hosted** stays and says **"Locally hosted
models cannot connect. Ask the administrator."**, its ＋ opens the same box, and making a voice, timing words, rendering a
scene, or using a picture maker, scorer or background remover from this Mac stops with that message (Compile and
Generate included). Your model folders (`user-data/models/`) and cards (`user-data/connections/local-models/`) stay, and
work again as they were when the folder is back. See `locally hosted models/README.md`.

**Online models** (`online models/`, 2027-01-01) is models that run at a company's computers, with your key (any other online model you add with its address, and Google Gemini
voices): connecting, trying and removing one. Without the folder the heading in **＋ Create → Agents** stays and says to ask
the administrator, and a voice card that names one can't speak until you pick another.

**How to remove or put back locally hosted models:** stop the studio, move `user-additional-features/locally hosted models/`
out of there, or back into that exact place, then start with `./run.sh`.

**How to remove or put back watermarks:** stop the studio, move `user-additional-features/watermarks/` out of there, or
back into that exact place, then start with `./run.sh`.

**How to remove or put back publishing (or one platform):** stop the studio, move `user-additional-features/publishing/`
(or `publishing/user-accessible-dashboards/<platform>/`) out of there, or back into that exact place, then start with
`./run.sh`.

| Add-on | Folder | What it adds | On its own |
|---|---|---|---|
| 🎙 **Voice studio** | `voice studio/` | recording voiceovers, editing any voice, lyrics kept and timed with a voice, your own named voices (2026-12-08), a voice card's 🎛 Effects, the 🎚 equaliser (2026-12-18) (without it, a card keeps its effects but they aren't put on its voices: the card and the scene's voice say so) | `./start.sh` in its folder (the studio on the voice studio's own `user-data/`, only its page, port 8791) |
| **Audio bridge** | `audio bridge/` | finding a song's beats and checking them by ear: **Library → Audio → a music sound's ✎ Edit → Beats** (find, play with a click, drag, add, delete, strong or not, double, halve, move all, tap along); the card says "beats found"; and cutting a video's scenes to a song: **the video's Clips editor → Video music → Change scenes on the beat** (since 2026-12-31; it uses the video's music) (find the song's beats, pick how often the scenes should change, **Play** to hear and see it, then **Apply**: nothing about the video changes before that, and no scene is made shorter than its voice; click a scene or drag its end to change one; **Stop following the beat** can put the old lengths back; each scene gets the song's beats as moments); and putting a sound, an action, a character coming in or going out, the camera or a Smart overlay on a beat: **any menu of moments in such a scene → The song's beats**, with "plus … s" for a little after, or before with a minus (2026-12-30). In a 3D scene used as the background of such a video, its desk offers **On a beat** beside each "Starts on the word". Without it the Beats tab and the section stay and say the Audio bridge isn't connected, with who to ask; a video already cut keeps its lengths, music and moments and plays the same; kept beats wait in `user-data/audio-bridge/`. Auto-pilot and an assistant over MCP can find and read a song's beats and suggest or make the cuts (*Sounds and music* and *Scenes and video settings*); without the add-on those tools aren't offered | no |
| 🎨 **Drawing desk** | `drawing desk/` | ＋ Make an SVG (skeleton builders, draw a character / scene / object), Edit → Drawing desk, expressions, 🎨 Draw it for variants, its page `/addon/drawing-desk` | `./start.sh` in its folder (the studio on the desk's own `user-data/`, only the desk, port 8792) |
| 🧊 **3D player** | `3d player/` | 3D characters (.glb) as pictures that play in scenes: **Catalog → Images → Add images → Upload files → Choose 3D models**, ✎ Edit → Movements, moved by the same movements (head, arms, forearms, legs, shins), talking and blinking with their face shapes, rendered into the video; its page `/addon/3d-player` | `./start.sh` in its folder (port 8793) |
| 🧍 **3D characters** | `3d player/user-accessible-features/3d characters/` | **Catalog → Images → Add images → Make a 3D model → Build a character** (or `/addon/3d-characters`): body, 260 shape sliders, skin, eyes, hair, clothes and pieces; saved as a 3D model (needs the 3D player and Python 3 with numpy); ✎ Edit reopens it | `./start.sh` in its folder (port 8787) |
| 🧱 **Blocky character maker** | `3d player/user-accessible-features/blocky characters/` | **Catalog → Images → Add images → Make a 3D model → Build from skeleton → Build a character → Blocky character maker**, or **Workshop → Blocky art → Characters** (2026-12-25): blocky-world style characters of our own design: a person (10 looks), a four-legged animal (4) or a stalker (4), from colours, or a person with a skin picture you bring (use only skins you made or are allowed to use). **Two styles, as tabs along the top** (2026-12-26): **Pixel style** (those) and **Toy style**: a smooth, rounded toy-figure person with a drawn face, 3D hair, hats and clothes (10 looks). Each becomes a 3D model in Catalog → Images that the 3D player moves and makes talk and blink like any 3D character. Its face can smile, be angry, surprised or worried (2026-12-26): try them with the buttons under the preview; a character saved before that needs **✎ Edit → Save** once to get them. Made in the page: no Python, no model, no third-party code. |
| 🌄 **World maker** | `3d player/user-accessible-features/basic world/` | **Workshop → Basic art → Worlds** (2026-12-26): smooth 3D lands of our own design: twelve lands, five waters, fourteen main buildings, six times of day, five weathers, eight cameras. Saved as a picture to use behind a scene; walk around it, stand your 3D models in it, record camera flights. |
| **3D words** | `3d player/user-accessible-features/3d words/` | **Workshop → Basic art → 3D words** (2026-12-26), and **Write 3D words** in the World makers (3D things) and the 3D scene maker (Things): words in five 3D fonts that stand in your lands, in any language. How to: [3D words](05c-catalog-videos-3d-characters.md). |
| 🎬 **3D scene maker** | `3d player/user-accessible-features/3d scenes/` | **Workshop → 3D scenes** (2026-12-26): your 3D characters acting in a town, filmed with camera cuts. **Town**: pick a ready town or a world you saved, its time of day, weather and light. **Characters**: put them on the plan by clicking it, and give each one steps, one after another: walk to a spot or next to someone, talk, wave, nod, shake the head, turn, look at or point at somebody or something, bow, jump, sit down, lie down, stand up, **get on and ride** (a cart, a boat, or an animal you added as a character: they go wherever it goes; two can sit side by side with **Sideways**), get off, appear, disappear, show a feeling (happy, angry, surprised, worried: it stays until the next one), a movement. Turn on **Looks at whoever talks** and their head follows the conversation. They go round houses and trees by themselves. **Camera**: one button makes three shots, or show somebody close-up, half, full, from afar, over the shoulder, from below, from above, through their eyes, or everyone together; drag the picture to move the camera, and open **Exact numbers** when you need them. A step or a cut can start when a word is spoken: write the word (`bread 2` is its second time). **Things**: put any 3D prop in the town (a coin on a table, a loaf on a shelf) and add the steps **pick up**, **give** and **drop** to a character: the thing goes into the hand, to the other person, or to the ground. If someone stands too far away, the step says so. Open **Moves by itself** and a thing gets steps of its own: go to a spot (above 0 it flies), spin, hop, grow, fall over, appear, disappear. **Effects**: fire, smoke, dust, sparkles, a magic burst, confetti, falling petals or leaves, fireflies and hearts, on the ground or on somebody (then they go along). **Film style**, in Camera, is per shot: begin by melting in or through black or white, colours (warm, cold, black and white, old film, dreamy, dark), a soft background, hand-held, leaning, circling round. **Ready scenes**: choose who plays and press one (two friends meet, a gift, a chase, a magic arrival, a story by the fire, a ride, a celebration, alone with a thought), then change what you like. The arrows beside ▶ are **Undo** and **Redo** (⌘Z, ⇧⌘Z). **Voice**: choose a scene of a video, hear its voice while the 3D scene plays, and press the button that fits the steps and shots to it: what waits for a word starts on it, cuts move to the pauses. Shots that may look wrong (a head cut off, somebody talking with their back to the camera, something in front of a face) are listed in Camera with a button to fix each, and you are asked before saving. ▶ plays it, Save keeps it in the Video library (tab **3D scenes**). One 3D scene is one place; a video can use several. |
| 🌍 **Blocky world maker** | `3d player/user-accessible-features/blocky world/` | **Workshop → Blocky art → Worlds / Props desk** (2026-12-25; wider the same day). **🌍 Build a blocky world**: twelve lands, water, a house or village or castle and more (15 main buildings, one of them a **Town street** of shops round a clock tower), six times of day, weather, **light** (soft sun and shadows, or flat as painted), eight cameras, things scattered about, saved as a picture to use behind a scene. **🧱 Make blocky props**: more than 70 recipes with sliders (trees, houses, towers, furniture, boats, a rainbow…), a block-by-block grid, saved as 3D things; whole sets of props are Studio packs. Our own blocks painted in code; nothing of Mojang's. |
| 🎞 **Film editor** | `film editor/` | **post production** (2026-12-08): a video's **🎬 Final video → 🎞 Post production** opens a timeline editor with its scenes, voices, sound effects and music as pieces to trim, split, move (a voice can run on into the next scene), fade, speed up, turn up or down; Export makes the edit the Final video (the compiled one is kept); its page `/addon/film-editor` edits any files in projects of its own | `./start.sh` in its folder (the studio on the film editor's own `user-data/`, only its page, port 8790) |

The five share `user-additional-features/addon-start.sh` (each folder's `start.sh` calls it).

**Agent autopilot** (`agent autopilot/`) holds the instructions an AI agent needs to operate the studio
(`agents/`, start at `main.md`) and the whole script inbox agents hand scripts into: its server (`server/`) and the AI Scripts screen (`page/`). Without it, AI Scripts, User's instructions, a project's Prompts tab and the
buttons that copy a message for an agent say **"Agent autopilot cannot connect"**, with what an agent can do with it (write scripts, make and change videos and projects, look after the library, plan, render, publish when asked) and **Ask the administrator** (the buttons in a short line).

**Cover maker** (`cover maker/`, 2026-12-09) makes a video's YouTube thumbnail (1280×720) from its own frames, characters and title, laid out by a **cover template** (built in: Big title, Hero and title, Face-off, Bottom band, The whole cast; ＋ Save as my template keeps your own in `user-data/cover-maker/templates/`). Its second way, **🎬 From a scene template**, makes the cover from a still of one of the video's scenes, drawn by the studio's own scene drawing at a moment you pick (the whole scene with blurred sides for a vertical video, or filling the cover), the title on top. It can also be made from one of your images or a picture you upload. It is on a video's **Branding → Thumbnail**; **Use as the thumbnail** saves it as the video's thumbnail, and ↶ undo brings the old one back. Without the folder the button only says who to ask. On its own: `./start.sh` in its folder (port 8788), making a cover from pictures on this Mac and downloading it. See its README.

**Semantic search** (`semantic search/`, 2026-12-13) finds Catalog pictures, sounds and videos by what they mean: "the sea" finds a picture described as "ocean waves on a beach". It needs an **embedder**, a locally hosted model with that role, so it also needs the **locally hosted models** add-on (see [Local models](08-local-models.md)); one comes with the app, `multilingual-e5-small`, to set up in Connections → AI agents → Semantic index. Choose it in **Connections → AI agents → Semantic index**, which shows how much of the Catalog is read, what it reads (each item's kind, name, description, other names and tags; never the files), the lowest score a result needs, the score that counts as a close match, and 🔄 Rebuild. Then **🧭 By meaning** beside the Catalog search box sorts closest first, and Auto-pilot's Catalog search finds by meaning too. A new item is read once, an edit reads only that item again and a delete drops it. The index is kept in `user-data/semantic-index/`, apart from `user-data/models/`. Without the folder the tab and the button stay and say who to ask, and the search goes by words. See its README.

**Motion effects** (`motion effects/`, 2026-12-15) adds text and motion effects to scenes, one folder per effect in
`motion effects/user-accessible-functionalities/`: **Letter by letter** (title text and captions come in one letter at a
time: fade in, rise, drop, pop, blur in, spin or wave; Hindi conjuncts stay whole), **Drawn lines** (an underline,
highlight, strike, box, circle or scribble drawn on like a pen), **Morph** (a shape behind title text that pops in and melts
into another) and **Motion paths** (title text flies in along an arc, wave, loop, swoop, zigzag or spiral; a cast member's
path can be a **Smooth curve** that it **Turns along the way** with). See them all, playing, in **Catalog → Templates →
✦ Motion effects**; pick one in a title text or captions block's **Settings** tab, under the effect's name. Every setting
starts at None, so nothing changes until you pick one. Without the folder (or one effect's folder) those settings and the
tab are gone, scenes look as before, and templates keep the values for when it's back. Self-built after ideas from
Anime.js (MIT); no code copied. See `motion effects/README.md`.

**Video styles** (`video styles/`, 2026-12-27) gives scenes a whole look, one folder per style in
`video styles/user-accessible-functionalities/`: **Silent Film** (grey or old brown, grain, flicker, scratches, title
cards), **Paper Cutout Puppet** (paper edges, soft shadows, paper texture), **Limited Animation** (poses held, bold
outlines, flat colours), **Pixel Art** (square pixels, a few colours), **Minimal Counter Story** (a plain background, simple
shapes, a big number), **Stick Figure Story** (stick figures in a set of poses), **Sketch Note** (pencil on notebook
paper, a sticky note), **Whiteboard Explainer** (drawn by a hand and pen as you watch), **Colored Shadow Puppetry**
(see-through coloured puppets on a glowing screen), **Stop Motion Play** (fewer frames, tiny jitters, clay or felt),
**Woodcut Print** (carved lines, few ink colours) and **Dark Pixel Grunge** (dark, dirty pixels; best with artwork made for it). See them playing in **Catalog → Templates →
Video styles**; pick one in the template editor, **Camera → Video style**, for a
template (all its scenes) or for one scene. It starts at None. Without the folder the tab says who to ask, scenes look as before, and a picked style is kept
(it says "kept, not applied" and who to ask). See `video styles/README.md`.

**Open APIs** (the free online libraries, and the open APIs Connections lists for scoring, background removal and rendering) are add-ons too, all in **`user-additional-features/open apis/`**, with no
window of their own. `open apis/` holds what every one needs (the search box); in `user-accessible-apis/` is one folder
per API (`wikimedia commons api/`, `openverse api/`, `lottiefiles api/`, `nasa api/`, `hugging face spaces api/`, `renderer apis/`) with what that API needs, and in its
`user-accessible-api-functionalities/` one folder per thing it gives (`pictures/`, `videos/`, `sounds/`, `animations/`).
All of theirs is in there: code, styles, web addresses and Connections cards (`resources/configs/`) and logos. Take out an API or
one functionality and its card under **Online libraries**, its **Generate** choice and its Connections card are gone;
files already saved from it stay (saved animations still play). A folder only loads from its proper place; put
elsewhere it's ignored. See `open apis/README.md`.

Each folder has its own `README.md`, an `addon.json` (its id, name, server class, page scripts and styles, and since 2026-12-31 `help_texts`: the file with the words of its "?" buttons), its page
files (`page/`), and its server code (`server/`, built with the studio). An add-on's page can also
open inside the studio at `/addon/<id>`. What an add-on keeps when used on its own is in that add-on's own **`user-data/`**
folder (like the studio's): yours, and not part of the project's history. It keeps only what that tool uses (settings, and the
media and versions of what you save): start.sh starts the studio with `PIXEL_STUDIOS_TOOL=<id>`, which skips the
example projects, captions, guides, instructions and the studio's own jobs.

**Add → Online libraries** (2026-12-03): in ＋ Add images / audio / videos, the online libraries (open APIs)
are one tab with a card each (images: Wikimedia Commons, Openverse, LottieFiles, NASA; audio: Openverse; videos: Wikimedia
Commons, NASA); a card opens that library's search, and **← All libraries** goes back. The cards are the installed folders of
`open apis/`; the **+** beside the **?** says whom to ask for more.

**The drawing desk's ready-made shapes** (2026-12-03) are packs in its folder: `drawing desk/user-readymade-shapes/<pack
name>.json` (one file per pack, each shape's SVG inside it), read each time the desk opens, in the studio or with its start.sh. It comes
with a characters, a backgrounds, an objects and an animals pack; add your own (a Mughal era pack, a mythology pack) the
same way (the **?** beside *Ready-made shapes* on the desk says how). The desk's README says how a pack is written. All the
drawing and building code, and its styles, are in the desk's folder; the studio keeps only what plays, moves and stores
pictures (Movements, variants, scenes).

**Cover maker sizes and design** (2026-12-09): any cover size (presets or custom), drag and drop with undo, a variant and pose per character, the design kept on the video as its `cover` field (import/export, copy, backup, agents' docs), and Resources → Branding → 🖼 Thumbnails for the cover templates (shows who to ask without the add-on).

**More covers per video** (2026-12-09): the cover maker keeps a Main cover and up to 10 named extra covers on a video (`cover`, `covers`); Branding → Thumbnail shows each and uses one as the thumbnail.

**Character sheet** (2026-12-09): 🎭 Sheet on a jointed character's default variant card adds its expressions if missing (movable face parts), makes a Side view variant, and shows Happy, Sad, Angry and the side view as a sheet, so a cast looks the same in every video.

**🎼 Music beds** (2026-12-09, voice studio add-on): quiet music made on this Mac by code from a mood, key, tempo, length, instruments and a seed (same settings, same track); ▶ Hear it, 💾 Save to Catalog → Audios (kind music, its settings kept). From the voice studio page, Catalog → Audios → ＋ Add audio → 🎼 Music bed, or 🎼 Bed on a bed's card. A synthesiser: best at drone and pad beds.

**🔊 Sound effects from recipes** (2026-12-09, voice studio add-on): build a whoosh, bell, drum hit… from layers of tone and noise (pitch, glide, shape, filter, echo, repeat), start from a ready one, ▶ Hear it, 💾 Save to Catalog → Audios (kind effect, its recipe kept). Settings only, never pasted code. From the voice studio page, Catalog → Audios → ＋ Add audio → 🔊 Sound effect, or 🔊 Recipe on a card.

**📝 Sounds from text** (2026-12-09, voice studio add-on): retro effects written in the existing sfxr / jsfxr format (a JSON of named numbers): paste one or 🎲 draw a coin, laser, explosion, power-up, hit, jump or blip; ▶ Hear it, 💾 Save to Catalog → Audios. Parameters only, checked, never run as code.

**🎵 ABC tunes in music beds** (2026-12-09, voice studio add-on): write a melody in ABC notation (the standard text format); its chord symbols drive the pad and bass. **Thumbnail maker:** each character can be turned by an angle (-180 to 180°), and a character's settings are one form at a time chosen from a menu.

**🎚 Equaliser** (2026-12-18, voice studio add-on): shape a sound's tone with up to 8 bands (low cut, low shelf, bell, notch, high shelf, high cut) drawn as one curve: drag a dot for frequency and gain, the wheel for width, click to add a bell. You hear it live (A/B to compare) and the studio makes it with matching ffmpeg filters. Nine ready-made ones (Voice clarity, Warm narrator, Podcast, Remove mud, Under a voice, Bass boost, Brighten, Remove hum, Flat) and up to 40 of your own. 💾 Save as a new audio (the first stays). Open it from the voice studio page (🎚 Equaliser) or from any sound in Library → Audios: ✎ Edit → **Edit the sound** → Open the Equaliser; it's also in the studio's Finish tab, a voice card's 🎛 Effects and a video's Setup → Voice. Without the add-on those buttons say to contact the app administrator.

**The Equaliser window** (redesigned 2026-12-25), top to bottom: the sound with a big play button and its wave (press the wave to jump), **Original / Equalised**; the ready-made ones as pictures of their curves; the curve, with what is playing moving behind it. Under the curve are six parts in plain words (Rumble, Warmth, Boxy, Body, Clarity, Air) with **−** and **＋**. Beside it, the picked point's kind and sliders. Below: **Save to Catalog → Audios** (a new sound) and **Keep as mine** (the settings).

**Make a sound effect** (redesigned 2026-12-25): press a ready sound to hear it, change the whole of it (Pitch, Tail, Room, Length), or **Try a variation**. Each layer is drawn over time: drag its shape to start it earlier or later, copy it or take it out; the picked layer's sliders are below. **Play after each change** can be switched off; **Undo** goes back a step.

**📊 Smart overlays** (2026-12-13, add-on `user-additional-features/explainer blocks/`): blocks drawn into a scene for explainer videos, up to 3 per scene, each coming at a moment of the scene (its start, a word of its narration, another block's moment) and staying to the scene's end or for a length you give. Open a scene's template editor (the **🧩 Template editor** box under the clips editor's video) → **Blocks → 📊 Smart overlays** (since 2026-12-27; it was under Staging), ＋ a block, fill in its fields and ▶ Play the scene with these: each change is saved at once (undo puts it back). They are listed, playing, in Catalog → Templates → **Smart overlays**. Each block is a folder of its own in `user-accessible-functionalities/`; take one away and the rest still work. Without the add-on the entry in Blocks and the Catalog tab stay and say who to ask.
- **Quiz:** a question and 2 to 4 options that pop in, a countdown (1 to 10 s), then the right option lights up with a ✓ (or at a moment you pick).
- **Timeline:** 2 to 8 dated points along a line that grows to each in turn; with more than 4 the line slides along.
- **Chart:** bars that grow, a line that draws itself, or one number counted up (Indian grouping if you like: 1,40,00,00,000), each value at its own moment if you want it timed to a word.
- **Comic panels:** 2 to 4 panels from the video's pictures, each with a speech bubble and a caption; the camera can move from panel to panel and back out.
- **Map:** up to 8 pins that pop in with their labels, a route drawn from pin to pin, fitted to the pins. **Click the map to drop a pin** (2026-12-28), type its name, drag a pin to move it; drag the map to look elsewhere, **＋ −** (or a pinch) to come closer. The dashed frame is what the scene shows. **＋ Pin by numbers** is for a latitude and longitude you know. The land is the built-in **World**; **Borders** draws the lines between countries (off in a new map: they are only roughly right and some are disputed). More detail, like a country's states, comes from outline files you add once (below).
- **Manim clip:** a short maths clip made on this Mac by Manim (an equation step by step, a graph on its axes, shapes turning into one another, a number line), kept in Catalog → Videos (tagged manim) and played in a box. Made once, when you press Make the clip, not at every render.

**Look: every part's colour and size** (2026-12-28). Under an overlay's fields, **Look** has the panel (dark, light, none), the **Main colour**, and two lists that fold: **Colour of each part** (a quiz's question, options, circles, right answer; each bar of a chart; a map's sea, land, route and each pin…) and **Size of each part** (words, lines, points, corners, the overlay's height, how solid the panel is…). A part you haven't changed follows the panel and the main colour; **↺** beside one you have takes it back. The overlay's width is under **Place**. What is drawn inside a Manim clip was coloured when Manim made it: only its background, edge, corners and height change here.

Each block's moments (`quiz:0:reveal`, `chart:0:value:2`, `map:0:pin:1`…) are moments of the scene like its words, so a later block can come at one. All of it is HTML and SVG timed from the scene's start, so every render of a scene is the same.

**More map outlines, once.** World is built in. For more detail the studio downloads nothing: put GeoJSON files in `user-data/explainer-blocks/maps/` and they appear in the Map block's **Outlines** menu by their file name. Natural Earth's are free (public domain). From the Pixel Studios folder in Terminal:

```
mkdir -p user-data/explainer-blocks/maps
curl -L -o "user-data/explainer-blocks/maps/World countries.geojson" https://raw.githubusercontent.com/nvkelso/natural-earth-vector/master/geojson/ne_110m_admin_0_countries.geojson
```

`ne_50m_admin_0_countries.geojson` has more detail (bigger), and `ne_50m_admin_1_states_provinces.geojson` has states. A file over 30 MB isn't offered. Only the outline's lines near the pins go into a scene.

**Manim clips, once.** Manim Community Edition (MIT) runs in a Python of its own in `user-data/explainer-blocks/manim/.venv`; equations also need LaTeX (BasicTeX is enough). On a Mac with Homebrew, from the Pixel Studios folder:

```
brew install py3cairo ffmpeg pango pkg-config
python3 -m venv user-data/explainer-blocks/manim/.venv
user-data/explainer-blocks/manim/.venv/bin/pip install -r "user-additional-features/explainer blocks/user-accessible-functionalities/manim clips/host/requirements.txt"
brew install --cask basictex
sudo tlmgr update --self
sudo tlmgr install standalone preview doublestroke ms setspace rsfs relsize ragged2e fundus-calligra microtype wasysym physics dvisvgm jknapltx wasy cm-super babel-english gnu-freefont mathastext cbfonts-fd
```

Open a new Terminal after BasicTeX so `latex` is found (the studio also looks in `/Library/TeX/texbin`). The Manim block's form then says "Manim is ready". Without LaTeX, graphs, shapes and number lines still work. Clips are kept light for an 8 GB Mac: 720p, 30 fps, a few seconds, one at a time, stopped after 5 minutes. Only the recipes in `host/pixel_manim.py` run: an expression is read as numbers, `x` and a few functions (never run as code), and LaTeX lines may only use common maths commands.

### Studio packs: sharing Auto-pilot workflows (2026-12-24)

**Workshop → Studio packs** holds packs of pictures, movements, templates, sounds, guides, styles, instructions and **Auto-pilot workflows**.

- **To save a workflow from a pack:** open the pack, open **🤖 Auto-pilot workflows**, tick it and press **Import**. It's then your own, under Auto-pilot → Workflows, to change or delete. The guides its steps read come with it when you don't have them. Workflows must be on (Site Settings → Auto-pilot → Workflows); if they're off, the page says so.
- **To share yours:** **Create pack** lists the workflows you made. Which AI models you chose and past runs are left out, and the ones that come with the studio aren't listed (everyone has them).
- **Safety:** a step that may build or delete something waits for your OK after you import it, whatever the pack says. You can turn that off in the step yourself.

## Turning add-ons on and off without moving folders (2026-12-16)

An add-on can also be switched off for one install while its folder stays where it is. A switched-off add-on behaves
**exactly as if its folder were missing**: its buttons stay and say "Contact the app administrator to get it.", its data
stays untouched, and it works again as before once it's switched back on. Restart the studio after a change.

Put an `"addons"` setting in `user-data/configs/server/server.json` (copy the app's own
`src/main/resources/configs/server/server.json` there first: that file replaces the app's one whole):

```json
{ "host": "pixelstudios.localhost", "port": 8765,
  "addons": { "allow": [], "deny": ["film-editor", "publishing-instagram"] } }
```

- **deny**: these add-ons are off. Everything else is on.
- **allow**: when it isn't empty, only these add-ons are on.
- Each entry is an add-on's id (the `"id"` in its `addon.json`, e.g. `drawing-desk`, `voice-studio`) or a pattern where
  `*` stands for any letters (`publishing-*`, `explainer-*`).
- **Add-ons inside add-ons go by their own ids**: `publishing-instagram`, `autopilot-deleting`, `explainer-quiz`. Switching
  off a parent switches off everything inside it. To allow an inner one, allow its whole parent chain too
  (`["publishing", "publishing-youtube"]`).
- The environment can do the same for one run: `PIXEL_STUDIOS_ADDONS_ALLOW` and `PIXEL_STUDIOS_ADDONS_DENY`, ids or
  patterns separated by commas. Either one, when set, replaces that list from `server.json`.
- A wrong entry stops the studio from starting with a message naming it, so an add-on meant to be off is never left on.
- Nothing set: every add-on that's there is on, as before.

### Feature flags in Site Settings (2026-12-21)

**⚙ ▾ → Site Settings → 🛠 Developer tools → Feature flags** lists every add-on with an on/off slider (an add-on with features inside it folds: press its name to show them, closed at first; 2026-12-24), and the features inside an add-on
(add-ons in its `user-accessible-…` folders) indented under it. Off works exactly like the switches above: as if the folder
weren't there. Its buttons stay and open the "Contact the app administrator" box, which adds "You turned it off in Site
Settings → Developer tools → Feature flags." and a button back to the switch. Turning off an add-on turns off the features inside it. The
studio reads add-ons when it starts, so a change takes effect at the next start (the panel says so). The **?** next to the
title explains this.

- Your own switches are kept in `user-data/settings/feature-flags.json` (`{"off": [ids]}`).
- The administrator's file is `src/main/resources/configs/features/feature-flags.json` (override it whole in
  `user-data/configs/features/feature-flags.json`). Its `"addons"` names add-on ids with `true` or `false`. **false** is off
  for good: the switch shows Off and can't be moved, whatever the person picks. An add-on the file doesn't name is on.
- An add-on that isn't installed, or that `server.json`'s `"addons"` turns off, also shows Off for good.

**Built into the studio** (2026-12-24): under the add-ons, Feature flags also lists parts of the studio itself that the
administrator can allow, so far **Develop app**. The file's `"features"` list names them with `true` or `false`; one it
doesn't name is **off** (they are opt-in), so an older copy of the file keeps them off.

### Developer tools (2026-12-24)

How to name something on screen for a prompt to an agent:

1. The administrator sets `"features": {"developer-tools": true}` in `user-data/configs/features/feature-flags.json` (a copy
   of the whole shipped file) and restarts the studio. Until then **Site Settings → 🛠 Developer tools → Develop app** says to contact the
   administrator.
2. In **Site Settings → 🛠 Developer tools → Develop app** turn on **Alt+Shift+click names what you click** (or press ⌘⌥1). An **Inspecting**
   badge shows in the left menu while it's on.
3. Alt+Shift+click (⌥⇧+click on a Mac) anything, pop-ups too. A label shows its name (page > section > element, like *Home > Card "Mythology" >
   "Open" button (2 of 3)*), its CSS selector and the address, and the name is already copied. **Copy as a prompt** copies one
   sentence with all three and room for what to change. While this is on, Alt+Shift+click does nothing else; plain Shift+click works as usual.

The other two switches: **Copy page state** (⌘⌥2) adds a button that copies the page's state for a bug report (address,
tabs, pop-up, selection, Filters, Sort, Contents, the last 10 requests with their status but no contents, the last errors).
**Show errors on screen** (⌘⌥3) puts a small bubble in the bottom right corner that counts errors; press it for the list,
with Copy and Clear. Every switch starts off, and one that is off watches nothing. A developer can give an element its own
name with a `data-name="…"` attribute, which wins over the guessed one.

### Dev test studio (2026-12-27)

**⚙ ▾ → Site Settings → 🛠 Developer tools → Dev test studio → Open** leads to a page of test cases: short steps that an AI agent, or you, can follow to check that a part of the studio still works. It is reached only from there. The row also shows how the last runs went.

- **Folders** are on the left. A case can be in several (*Workshop*, *Before a push*, *Bugs you reported*…), and a folder can hold folders. On *All test cases* they start closed, each with a line such as "22 passed, 5 not run lately".
- **A case** says what it checks and why it exists, where to start, the steps, what you should see, and what to clean up, as one path from top to bottom. Beside it: how it stands, its runs, what it covers and its folders. The arrows go to the next case of the folder.
- **To run one yourself:** open it, follow the steps, press **Record a result**: Passed, Failed or Blocked, one line of why, and a picture if you like. A pass counts for 30 days, or until the case is changed; after that it says *Not run lately*.
- **To have an agent run them:** press **Copy for an agent** on a case or a folder and paste it into Claude Code, or let it use the group *Testing the studio* over MCP. Nothing runs by itself, and no paid model is used.
- **To add your own:** **Create** for a case, **＋ New folder**, the last button of the folder column, for a folder, **⋮ → Duplicate** on any case. Something went wrong? Turn on **I saw this go wrong** in Create: the case is saved as failed today and also goes in *Bugs you reported*.
- **Changing a case that comes with the studio** keeps your own copy; the original can be brought back. Your cases, results and pictures are in the add-on's `user-data` folder, and stay there when the add-on is off.

Auto-pilot follows along: tools that work through a switched-off or missing add-on aren't offered, and its Permissions tab
names the add-on a group needs (see `agent autopilot/README.md`).

**The Workshop** (2026-12-25): press **Workshop** at the bottom of the left menu for a page with every tool as a card: a picture, what it is for, and buttons for what you can start there (**Record a new voice**, **Build a 3D character**, **Import a clip file**…). Press the card to open the tool, or a button to start that at once. A tool that isn't installed keeps its card and says who to ask.

On that page and on every tool's own page, a **second column** beside the left menu lists all the tools, so another one is always one click away; the tool you are in is lit, and **All tools** goes back to the cards. It rests as a slim strip of symbols: move the cursor onto it and it opens to show the names, over the page; move away and it closes. Reaching it with Tab opens it too. On a tablet, with no cursor, each symbol has its name under it; on a phone the column is a row above the page. 

The tools are in sections: **Sound**, **Pictures**, **Video**, **3D player** and **Miscellaneous** (the Ideas keeper and Studio packs). Each has a row of **tabs** under the top bar, with **Overview** (what you made there) first (2026-12-25):

- **Music studio** (the voice studio add-on): **Voice studio** (record a new voice), Equaliser, **Audio bridge** (2026-12-31, an add-on of its own: **Find the beats** of any song in Library → Audio, and **Cut a video to a song**, which opens that video's Video music card at Change scenes on the beat). **Music beds**: Make a music bed. **Sound effects**: **SFX desk** (make a sound effect), Sound from text. The three are one add-on, the voice studio.
- **SVG art** (the drawing desk add-on): **Drawing desk** (the drawing you opened last, or an empty one), **Build from skeleton**, **Draw from scratch**, **Make an SVG movement** and **Paste SVG code**. Those with several ways (a simple character, a jointed one, a scene…) show them as buttons above the window.
- **Cover maker**: Overview is your thumbnail templates (as on Branding → Thumbnails); **Cover desk** is where a cover is made. The cover stays on the desk while you look elsewhere in the studio, until you press **Start again** or reload the page.
- **Watermark maker**: Overview is your watermarks (as on Branding → Watermarks); press one, or **Create**, to open it on the **Watermark desk**.
- **Film editor**: **Film desk** opens the project you had open last (or the one changed last; with none, it asks for a new one). Going back to Overview saves it first.
- **Basic art** (the 3D player and its makers): **Characters**, **Props**, **Movements**. Props has both prop makers as buttons above the window: **Prop maker: with sliders** or **from shapes**, and **Sculta: with sliders** or **from shapes** (only those installed show). Overview lists your 3D models, with **⬆ Import a 3D model**; one built in the character maker has **✎ Edit**.
- **Blocky art**: **Characters**, **Worlds**, **Props**, **Movements**. Overview lists the characters, worlds and props together; **Filters** shows one kind.

What a tool's buttons open (Build a …, Make a …, a card's Edit) shows in the page, not as a pop-up. **Overview** (or, on a tool without tabs, **‹ Back to …** above it), Cancel, Save or Esc brings the list back, and it asks first when something isn't saved. The film editor's full-screen editor still opens over the page, and windows opened from outside the page (Site Settings, ⌘K, a "contact the administrator" box) stay pop-ups.

What you made with a tool is listed on its page as cards like the Catalog's, with the search box, **Filters** (a Show menu where the list has kinds: voices, music beds and sound effects; characters, objects and scenes), **Sort** and **Contents** (preview, details, buttons, created time). On **Basic art**, **Contents** can also hide the **Horizontal**, **Vertical** and **Lean** angle sliders under each model, the top bar's **?** says how 3D models play in scenes, and **⬆ Import a 3D model** takes one or more .glb or .gltf files. The **Template editor** has two tabs: **Overview** (the templates as cards; each opens in the editor) and **Templates desk** (the template being edited; with none open it starts a new one).

### How to: walk a world while you build it, and make blocky movements (2026-12-25)
1. **Workshop → Blocky art** (or **Basic art**) **→ Worlds**: open the **Walk around** tab. Press **▶ Preview** and the land as you have set it so far (saved or not) is drawn there as a real 3D place (2026-12-26; nothing is loaded until you press it). **■ Close the preview** empties the tab; the world you are building is not touched.
2. **Workshop → Blocky art → Movements**: pick one of your blocky characters and a kind (walk, run, jump, turn, sit, raise an arm, wave, point, clap, shrug, punch, sword swing, hit reaction, nod or shake, bow, dance, idle breathing), set its sliders, watch it, name it and press **💾 Save as a movement**. It is an ordinary 3D movement card (Catalog → Templates → Movements, tag `blocky`).
3. **Workshop → Music studio**: **Make a music bed** and **Sound from text** are now cards in numbered steps, each with a **?** that explains it.

*Change one later* (2026-12-27): every 3D thing's card has **✎ Edit**, which opens the maker it was made in with the settings you chose, and **Save changes** puts it in its place. A prop saved before 27 December 2026 opens as well: a blocky one block by block, exactly as it was; one from the other prop makers with the usual settings (the window says so). Imported models, props drawn from shapes before that date and characters with a specially made outfit open **Pictures and text on it**.

### How to: make blocky props, worlds and characters (2026-12-25)
1. **Workshop → Blocky art → Props**: pick a prop (more than 60), move its sliders, 🎲 Surprise me, then 💾 Save as a 3D thing. Or paint **Block by block**.
2. **Workshop → Blocky art → Worlds** (or **Basic art → Worlds** for smooth lands): go through the menu on the left (**Land**, **Scenery**, **Sky and camera**, **3D things**, **Camera flight**, **Walk around**), give it a name and tags at the bottom, then **Save to library**; use it as a scene background.
3. Whole sets of props and ready-made lands: **Studio packs** → "Blocky town kit" (shops, houses, a clock tower, street things and four ready streets), "Blocky props: Village / Forest / Farm…", "Blocky worlds: Lands" and "Moods" → import.
4. Auto-pilot: group **3D props, worlds and movements** makes smooth lands (`list_3d_world_options`, `make_3d_world`); group **Blocky 3D art** (`list_blocky_options`, `make_blocky_prop`, `make_blocky_world`, `make_blocky_character`); allow it in Settings → Permissions. An AI assistant over MCP can use both groups too (since 2026-12-26).

### How to: walk around a 3D world and record a camera flight (2026-12-25)
1. **Workshop → Basic art** or **Blocky art**: open the **Walk around** tab and pick a world from the list, or press **🧊 Walk around it** on a saved world (it opens the same tab). In **Library → Images**, a saved world's **✎ Edit** has a **Walk around** tab too (2026-12-26). **↺ Reset position** takes you back to where you started; the time, weather and speed stay as you set them. Drag to look, **W A S D** to move, **Q / E** down and up, the wheel forward and back. **Speed** (2026-12-26) sets how fast you move, from a quarter to six times the usual pace: the slider, its − and ＋, or the **[** and **]** keys; hold **Shift** to run. **Go to** jumps to one of the eight cameras; **Time** and **Weather** change the light.
2. **Your own 3D things in it**: add any 3D model of your library (a character, a prop, something you imported; up to eight). Each has a **Size**, **Right** and **Forward** (where it stands), **Horizontal**, **Vertical** and **Lean** (its three turns, in degrees: 90 Vertical lays it flat), and **Walks to the building**. The same list is in the world builder (tab **3D things**), and they are drawn into the saved picture, the views and the flights.
3. **📷 Save this view as a picture** keeps what you see as a background (Library → Images).
4. **▶ Preview the flight** plays the flight's camera right here before you record it (press again to stop). **🎬 Record the flight as a video**: pick a flight (along the path, slow orbit, push in to the building, rise over the land, slide across) and the seconds (3 to 20); it records in real time and saves a video to **the library's Videos** (tags: background, the kind of world, camera flight). Use it as a scene's background in the scene's **BG** tab. Keep the studio in front while it records.
5. While building a world you can also open the **Camera flight** tab and turn on **Record it too when I save** to save the picture and the flight together.
6. A world picture made by an older studio, or one with no recipe, can't be opened in 3D (it says so): build it again.

### How to: see a camera flight before you save the world (2026-12-26)
1. **Workshop → Basic art** or **Blocky art → Worlds**, open the **Camera flight** tab. Each flight is a card with a small drawing of the way the camera goes.
2. Press a card, set **Length** (3 to 20 seconds), then **Preview the flight**: it plays on the picture at the left, over the land as you have set it so far. Press another card to see that one instead. Nothing is recorded or saved.
3. Turn on **Record it too when I save** when you want it: **Save to library** then keeps the picture and the flight (in the library's Videos).

### How to: make a cover on the Cover desk (2026-12-26)
1. **Workshop → Cover maker → Cover desk**. **Template**: press one of the pictures; each shows what that cover looks like.
2. On the cover itself, press **Choose a background** and each **Add** where a character stands: pick from your library or this computer. (The same choices are under **Characters** and **Background**.)
3. **Title**: write it, and set its size, colour, outline and band. Drag any part on the cover to move it, its corner to resize it.
4. **Details** at the bottom: size, what the cover is made from, a name, then **Save to library** or **Download the cover**.

### How to: make a watermark on the Watermark desk (2026-12-26)
1. **Workshop → Watermark maker → Watermark desk**. **What it is**: press **Text** or **Picture**; for text, write it and press a style (shadow, outline, dark box, plain) and a colour.
2. **Where it sits**: press one of nine places, and set its size and opacity. Or drag it on the picture.
3. **See it on** shows it over a picture, something light and something dark, so you can tell whether it can always be read. The picture behind is only a sample: it is not saved.
4. **Details** at the bottom: its name and folder, then Save.

### How to: build a toy-style character (2026-12-26)
1. **Workshop → Blocky art → Characters → Build a blocky character**, then the tab **Toy style** at the top. What you chose under **Pixel style** stays there while the window is open.
2. **Look**: press one of the ten pictures to start from; **Slim body** makes it narrower.
3. **Face** (nine drawn faces, or none), **Hair and hat** (nine kinds of hair or none, eight hats or none), **Clothes** (nine shirts, four kinds of trousers, a backpack or cape), **Colours**. Every choice is shown on your own character.
4. **Clothes of your own** (at the end of Clothes): press **⬇ Empty sheet**, draw on it in any drawing app, and bring it back with **⬆ Choose a picture**. It is a picture in the usual 585×559 clothing layout; clear places show skin (a JPG has none). One of another size opens **Crop and resize** (below). Use only clothes you made or are allowed to use.
5. **Pictures and text** puts a logo or words on any place, as on a pixel character. For a face of your own: Face → **No face**, then a picture on the place **Face**.
6. Try **Blink**, **Mouth** and the feelings under the preview, then name it and save. It walks, waves, sits, talks and plays in 3D scenes like every other 3D character, and is tagged `toy style`.
7. In Auto-pilot: “make a toy-style skater with curly hair and a cap” (`make_blocky_character`, kind `toy`).

The designs are the studio's own. Before you earn money from videos that look like a certain game, read that game's own rules on its name and logo.

### A skin of your own, and Crop and resize (2026-12-27)

**Build a blocky character → Pixel style → Your skin → ⬆ Choose a skin picture** takes a PNG, JPG or WebP. A skin is 64×64 squares (128×128, 256×256, 512×512 and the old 64×32 work too) and goes straight on. A picture of any other size opens **Crop and resize**:

1. Put the box round the skin: drag it, drag its edges, or type **Left**, **Top**, **Width** and **Height**. The arrow keys move it by one (Shift: ten), **+** and **−** resize it. **What you get** shows the result.
2. Pick the **Size**. **Keep the shape** holds the box in that shape; off, what is in it is stretched. **Whole picture** takes everything.
3. **Sharp squares** gives every small square one clean colour (for pixel pictures); off, colours are blended (for photos and drawings).
4. **Use this picture**. **Cancel** changes nothing. **Crop or resize…** beside your skin opens it again.

A skin with no see-through places (any JPG, or one on a white background) has its background colour left off the outer layer, so it doesn't cover the body.

### How to: put your own pictures on a blocky character (2026-12-25)
1. **Workshop → Blocky art → Characters → Build a blocky character**, choose the body and the look.
2. In the menu on the left open **Pictures** (since 2026-12-26 the parts are a menu of symbols: **Body**, **Look**, **Colours**, **Your skin**, **Pictures**): **⬆ Add a picture from a file**, or open **Or one of your pictures in Catalog → Images** and press one. It lands on the chest.
3. Choose where it goes (chest, back, a sleeve, a trouser leg, the face, the hat…), and set **Size**, **Left ↔ right**, **Up ↕ down**; **Fill it** stretches it over the whole place, **Flip** turns it round, **Over the clothes** puts it on the outer layer (a badge or logo) instead of painting it into the clothes. Up to 8 pictures.
4. Save. The character is tagged `custom character` and works like any other (movements, talking, blinking). **✎ Edit** opens it again with its pictures.
5. Use only pictures you made or may use. Auto-pilot can do the same with `make_blocky_character` and the `pictures` list.


### How to: write an idea in the Workshop, and the ways into the Workshop (2026-12-25)
1. **Workshop → Miscellaneous → Ideas keeper**: **Overview** is your idea board; the **Idea board** tab is the new-idea box (title, notes, colour, pictures, project) on the page. The **＋** on the Idea board page leads here.
2. **Create** on Watermarks, Thumbnails (the cover maker's list) and Templates now leads to the Workshop page that makes them (Watermark desk, Cover desk, Template editor), not a pop-up.
3. **Library → Audios → ＋ Add audio** has the tabs *Upload files*, *Online libraries* and *Workshop ↗* (opens the Workshop's page of all tools at its Sound heading). **Add images** has *Make an SVG ↗* and *Make a 3D model ↗*, **Add videos** *Film editor ↗*: links to those tools.
4. **Prompts → Global instructions → Create** is just the card to write. The sample rules and styles are Studio packs (*Making videos: working with Auto-pilot agents*, *Making videos: starter creation styles*).


### How to: the Details section, covers and preview pictures (2026-12-26)
1. **Every maker ends with Details**: the name, tags and description of what you are making, and its Save button, are in one section at the bottom of the window, whichever tab is open. This is so in the Voice studio, Music beds, Sound effects, Drawing desk, Cover desk, Watermark desk, the 3D and blocky makers and the Ideas keeper. In the Template editor it is called **Template details**.
2. **Save a cover**: **Workshop → Cover maker → Cover desk**, give it a name, then **💾 Save to library**. It is kept in the library's Images with the tag `thumbnail`, ready to be picked as any video's thumbnail. **⬇ Download the cover** still gives you the file.
3. **A preview picture for a 3D model**: in a 3D maker's Details, in **🧊 View angle** or in **✎ Edit**, **Preview picture** takes **⬆ Choose a picture** or **📷 Use this view**. Lists and pages show this picture; the model itself is only drawn in 3D when you press **▶ Open in 3D**, one at a time, so pages with many models stay light. Without one, the front view is shown. Scenes always use the model itself.
4. **Voice studio → Recording → Takes & clips**: **＋ Add from library** adds one of your audios; the **⬆** symbol adds a file from this computer. Rest the pointer on a button to see what it does.

### How to: the addresses of the Workshop pages (2026-12-26)
- Every tool has its own address: **/workshop/<tool>** (for example `/workshop/music-beds`, `/workshop/blocky-world`) and a window opened by a tab is **/workshop/<tool>/<tab>** (`/workshop/blocky-world/movements`, `/workshop/drawing-desk/svg-code`). Back, Forward, a reload and a saved link all open the same place. The Music studio, Music beds and Sound effects, which draw one page, are three standalone pages with their own address. Ideas keeper is `/workshop/ideas-keeper`; the Concepts → Idea board page `/ideas` is not a Workshop page. The older `/addon/…?part=…&popup=…` addresses still open and are rewritten to these.
- **SVG art** tabs: **Drawing desk** (character, scene or object, drawn from scratch), **Build from skeleton**, **Movements**, **SVG code**.
- **Music beds → Make a music bed** is one page (2026-12-26): press a mood to hear it, then change its instruments, speed, length or key; **Another tune** plays the same mood with other notes; **Your own tune** (ABC notation) is folded away below. **Sound from text** works the same way: press a kind to hear a random one, then shape it with sliders or in its text (each changes the other). The voice studio and **Blocky art → Props** windows have the same strip of tabs as the drawing desk.
- **Catalog → Movements → ＋** opens a pop-up with **Create from existing** (a blank movement or a copy of one, then the form beside the player) and links to the makers: **SVG movements**, **3D movements**, **Blocky movements**. **Library → ＋ Add** tabs *Make an SVG*, *Make a 3D model*, *Film editor* and *Workshop* lead to the Workshop's page of all tools at the heading of Pictures, 3D player, Video and Sound.
