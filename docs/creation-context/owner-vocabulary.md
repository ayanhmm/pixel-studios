# The owner's words

The names the owner uses when prompting, and what each one means in the studio, so every session keeps the same words.
Collected 2026-12-24 from the sessions that worked with him (3D characters, agent autopilot, script - story writing,
Personal preference app making skill, Personal pref Before models created, code review). Only words he used himself.
"Was" marks a name the app has since changed: read the old one as the new one.

## The app and its sessions
- **the website / the app / the studio / Pixel Studios**: the whole studio.
- **live studio / restart live**: the studio he uses (port 8765). **scratch studio**: a test copy.
- **3d characters session**: the session that writes studio and add-on code. **agent autopilot session**: works on Auto-pilot. **script generation session**: scripts, guides, sounds, Auto-pilot supervision.
- **addons / add-ons**: the folders in `user-additional-features/`. **user-accessible-…**: tool groups inside an add-on.
- **Scriptorium**, **Dream of Power**: his other app and his story. Not Pixel Studios.
- **the skill / create-an-app-based-on-ayans-preference**: his app-preferences folder and the skill that points to it.
- **commit**: he decides when. **creation context**: `docs/creation-context/`. **user instructions / guides**: his instruction cards and the Guides page.

## The left menu (the rail)
- **left menu**: the sidebar. Groups: **Concepts** (AI scripts, Idea board), **Prompts** (Global instructions, Creation style, Guides), **Branding** (Hashtags, Captions, Watermarks, Thumbnails), **Catalog** (Templates, Template blocks, Movements, Poses, Movable aspects, Motion effects, Explainer blocks), **Library** (Audios, Images, Videos), **Connections**, **Workshop** (add-on tools; was "Tools"; since 2026-12-25 a page with every tool as a card, not a drop-down).
- **editing desk** (2026-12-25): the tab where a tool's work is done, beside its Overview (drawing desk, cover maker, watermark maker, film editor).
- **Basic art** / **Blocky art** (2026-12-25; first "Basic 3D art" / "Blocky 3D art"): his names for the two entries of the Workshop's **3D player** section; the 3D player's makers are tabs of the first, everything blocky of the second. Its tabs: **Characters**, **Worlds**, **Props**, **Movements** (renamed 2026-12-25 from Character desk, 2D world desk, Props desk; Basic art's are **Characters**, **Props**, **Movements** too; the voice studio add-on's Workshop tool is **Music studio**, its record tab **Voice studio** and the sound effects' **SFX desk**).
- **sub side column** (2026-12-25): the second column beside the left menu on the Workshop page and every tool's page, listing the tools (`#sub-rail`, `static/js/ui/workshop-menu.js`).
- **Videos**: All videos and Compiling. **All generations**: the list of every video (now Videos).
- **resources** (was): the group that became Concepts, Catalog and Branding. **script inbox** (was): AI Scripts. **websites catalog** (was): Connections → the sites.
- **top level menu**: the bar along the top. **section tab row**: the tabs under it. **back option**: the ← in the top bar.
- **settings menu / ⚙ ▾**: Site Settings. Its groups: Appearance (theme, text boxes, **Top tabs**, time precision, ? buttons, hover labels), **Saving** (autosave, storage), **Page menus**, Auto-pilot, **Semantic index**, **Developer tools** (**Feature flags** and **Develop app**, 2026-12-25), Shortcuts. **Restore defaults**: reset in Page menus (was "As at first").
- **Save button**: the cloud in the rail (a cross when something is unsaved). **how to use / how to section**: the Guides in the docs.

## The row above a list
- **Filters**, **Sort**, **Contents** (what each card shows), **Create** (the one add button; was ＋ Add…). They appear together on every list page. **Category** (a Catalog page's sections) is a dropdown of its own beside Filters (2026-12-27).
- **warning pop-up**: a pop-up with choices instead of a refusal (the 30-minute tool limit, the 32 MB body cap). **live outline**: the page's copy of the studio's lists. **archive/**: never delete.
- **? / help pop-up**: the explanation on each page. **pop-up**: a dialog; buttons that open one stay pop-ups.
- **symbol-only buttons**: his rule that buttons show a symbol, not words. **headingless checkbox**: an unlabelled checkbox he wants labelled.

## Projects and videos
- **main page**: the project list. **new project pop-up**: task first, then names. **edit project**, **folders**, **all the projects dropdown** (every project picker).
- **project page tabs**: Videos, Default settings, **Description**. **new video**: a pop-up.
- **video editor / script/video page**: a video's page. **script tab / writing desk**, **scene board**, **clips / scenes**, **clips section**, **final video** (the built video), **split scene**, **cut a part**, **time fields**, **copy timestamp**.
- **clipwise / per-clip cropping** (a clip's own crop and watermark), **script wise** (a whole video's), **Crop & formats** (was "watermark crop").
- **meant to be a story / story**: a video marked as a story, with **characters/places** (story items).
- **Compile**, **Compiling**: the build and its queue; **Ongoing / Failed** tabs. **output**: the finished video. **covers / thumbnails**: video covers (Cover maker).
- **Reviews**, **named reviews**, **pinned**, **version picker**, **individual clip level reviews**, **inline editing**: review comments on a video and on its scenes.
- **film editor / post production**: the timeline editor add-on (the Post production button is removed, 2026-12-24). **top bar** (its symbol buttons), **＋ button** (Add; was the left tab / the bin), **left tab** and **right tab** (the video's settings, the selected piece's), **drop-downs** (its right-click menus).
- **top tab menu**: the All videos / Compiling tabs.
- **video editor** tabs: Clips editor, Script, Setup, Branding, Components, Publish.

## The templates editor
- **templates editor / template editor**: the editor for a scene's template (in the video editor, and on the Catalog template page).
- **templates blocks / left menu of the editor**: the list of parts: Layout, Background, Big text, Captions, Camera, Transition, Sound (the **sounds template block** is the Sound part, its SFX tab).
- **preview box**: the middle pane. **right tab**: the Block / Settings / Instruction panel.
- **Staging**: Cast, Layers, Element-wise and Explainer blocks tabs. **final video clip**: the "Final video" card in the video timeline.

## Catalog and sounds
- **catalog / catalog items**: the pictures, audio and videos kept in the studio. **tags / descriptions**: what every item needs. **accuracy score**: the score filter. **semantic search / search results**: search by meaning.
- **bg / backgrounds / blur**: place pictures with their Soften and Blurred-behind effects. **characters / new characters / mouth positions / talking**: rigged jointed SVG cut-outs with mouth-open and mouth-closed parts.
- **watermarks / watermarked areas / watermark windows / drag canvas / edit screen**: a site's marks, where and when they show, and the placing canvas.
- **audio section / Images section**: Library → Audios, Images. **openverse**, **wikimedia commons**: free sources.
- **idea board**, **captions and hashtags**, **AI scripts**, **resources**, **templates** (blocks: backgrounds, characters, big text).

## Auto-pilot
- **auto pilot / autopilot mode / agent autopilot**: the add-on; **Agent Chat** and **Agent Workflows** are its two sections. **chat / agent workflow run**: one chat or one run.
- **pin this chat to screen / pinned chat / dock**: the chat that stays on every page.
- **Workflows**: **diagram box** (the node diagram), **right tab** (the node's settings, under the diagram since 2026-12-26: Tools with Tool groups and Models), **Copy** (a node), **uid in the url** (each run's own id in the address), **Diagram** and **Chats** tabs, **node / step / condition**, **run** (has its own address), **default workflows** (the starters), **combined chat**.
- **model memory / memory based models / cached tokens**: provider cache modes. **google ai studio models**: the Gemini provider. **learned model capabilities / auto routing by job / several keys per provider**: how Auto-pilot picks models and keys.
- **eklavya script / karna video / mythology project**: his test videos and project.

## Code words (code review sessions)
- **src/main**, **routes** (the `*Routes` classes, which he called "/api"), **the index** (the semantic search file), **user-data**, **environment variables** (a per-install switch for which add-ons exist), **Claude Duet** (where he runs the prompts written for him).

## Not heard from
- script generation - features declined to send its list; ask it directly for a glossary if wanted.
- **library** (2026-12-26): his word on buttons for where made things are kept: "Add from library", "Save to library", not Catalog.
- **SVG art** (2026-12-25): the Workshop entry of the drawing desk add-on; its **Drawing desk** tab is where a drawing is made.
- **… desk** (2026-12-25): his word for the tab where a thing is made: Drawing, Cover, Watermark, Film, Character, World, Props and Movements desk. One Props desk holds both prop makers.
- **source of truth** (2026-12-26): the one place a shared thing is written; listed in [when-you-add-something.md](when-you-add-something.md). **section shading**: the slight gradient that sets sections apart. **camera flight preview**: playing a flight in the world maker before saving.
- **3D scene** (2026-12-26): a town with characters acting in it and camera shots, used as a scene's background. Its parts are called **Town**, **Characters** and **Camera**; a **shot** is one camera view, and going to the next is a **cut**. Not a “scene” of a video (that is a clip).
- **Things** (2026-12-26): the 3D props of a 3D scene that people pick up, give and drop. **Pictures on it**: 2D pictures on a 3D character, prop or world. **Overview sheet** and **Report**: the two ways to look a finished video over.
- **3D text / 3D words** (2026-12-26): solid letters that stand in a 3D world, not flat text pressed onto something (that is **text on it**).
- **video style** (2026-12-27): a whole look for scenes (Silent Film, Pixel Art, Whiteboard Explainer…), picked in the template editor's Video style tab (the last entry of its Blocks side menu), for a template or one scene; stored as `video_style`. Not the same as a **Creation style** (words for agents) or a **voice style**.
- **Dev test studio** (2026-12-27): the page of test cases for the studio itself. A **test case** is one check with steps; its **folder** is any way of sorting them; **Blocked** means a step couldn't be done.
