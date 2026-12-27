# The page's own checks

Run by opening the page with `?selftest=1` (test group `page_checks`). `index.js` runs the areas in this order:

- `page-basics.js`: menus, number boxes, labels, undo
- `scene-drawing.js`: how a scene is drawn
- `film-editor.js`: the film editor add-on
- `page-fixes.js`: small page bugs, the writing desk
- `review-fixes.js`: fixes from the code review of 2026-12-08
- `autopilot.js`: the Auto-pilot add-on's page
- `three-d.js`: the 3D player and the makers inside it
- `rig-names.js`: the names table in the drawing desk's Paste SVG pop-up, read from the catalog (2026-12-11)
- `svg-movements.js`: Make an SVG movement: the three ways (skeleton sliders, poses, import) build the right steps (2026-12-11)
- `smooth.js`: no jumps when movements start, end, overlap or loop (drawn, drawn things, 3D characters and props)
- `catalog-cards.js`: Add from catalog under a cards panel's Add: what it asks the server for, one undo step (2026-12-15)
- `batch-fixes.js`: the fixes of 2026-12-12: several tags in a filter, a closed error box catches no clicks, stand-in lip-sync mouths, 🧍 Edit character on a 3D character
- `warnings.js`: the video's Warnings tab shows the studio's whole-video warning (no cover) once, and none of the scene ones twice (2026-12-15)
- `lip-sync.js`: who moves a mouth (only a character the scene or cast names the speaker), and a mouth stops at its word's last sound (2026-12-15)
- `drawing-mouths.js`: the drawing desk's nine lip-sync mouth shapes: the ready-made Mouth shapes group and the Make all mouth shapes button (2026-12-16)
- `platform-fixes.js`: accuracy scores and source tags on the Catalog's pages, the search box's cursor, pop-ups that stop their sound, Home's + New video, the background blur, the shared play area (Templates, Motion effects, Smart overlays) and the top bar's ? on every page (2026-12-17)
- `platform-fixes-2.js`: the second round (2026-12-18, issue #23): "N results" counts, Sort on every list, Remove all filters, the Contents menu, Create and New folder beside the search (Projects), the Watermarks Create pop-up, a picture's warnings, and a video's copy kept on screen while it is fetched again (moving clips)
- `platform-fixes-3.js`: the third round (2026-12-18): one Create pop-up with a "From samples" tab on Global instructions, the command palette (⌘K), a project page's tab bar first with Export and Edit project in its Description tab, the clips editor's buttons (clip panel, Timeline tab), and a Workshop page's window opening inside the page (and pop-ups opened from outside it)
- `platform-fixes-4.js`: the fourth round (2026-12-19): Preview and Created time in Contents (created time starts hidden), a Workshop page's list as cards with search, Sort, Show and Contents, Images → Filters → Hide faulty (and its address), the Clips editor tab (was Timeline), and the 3D player's words under the top bar's ? with Import a 3D model as a button
- `platform-fixes-5.js`: the fifth round (2026-12-19): a connections page's header (area and task), the Scene tab without its template buttons and the Template editor box under the video, Smart overlays in the template editor's Staging, Workshop tabs and Template editor in the Workshop menu, a menu in Filters drawn as a row with its list (a project picker too), Remove all filters, the Created and Status filters, "?" on hover, the Prompts tab, On/Off choices in Site Settings, and the Workflows diagram's ＋ and tabbed panel
- `platform-fixes-6.js`: the sixth round (2026-12-20): the template editor and writing desk on their pages (kept across redraws, clean after Save), one row of tabs per workshop group, Status counts that follow the other filters, Tidy, the Site Settings height, workflow ＋ and paste.
- `platform-fixes-7.js`: the seventh round (2026-12-21): Remove all filters with a Tags list open, Manim previews in the explainer catalog, Templates under Setup, lists that show 10 rows, the guides search box, the ⌘K box's pins and folding sections, and the round's other points.
- `member-moments.js`: a character or thing timed on a moment (coming in, going out, a path, parts that go or appear), a movement edited after its scene was made, and what the frame cuts off (2026-12-24)
- `movement-suits.js`: which characters a movement is made for, and the preview's warning for another one (2026-12-24)
- `studio-packs.js`: Auto-pilot workflows in studio packs: what goes into a pack, and what is made from one (2026-12-24)
- `help-and-staging.js`: the one ? button and that every setting's ? opens, Quiet mix as the default text boxes, Staging's parts down the side in both editors (2026-12-24)
- `developer-tools.js`: Developer tools (2026-12-24): the administrator's flag (off: contact-admin box, nothing runs), the three switches off at first, Alt+Shift+click naming (sections, data-name, "(2 of 3)", a selector that finds one element, Copy as a prompt), Copy page state (no request bodies, no ?… values), Show errors on screen, and its Feature flags row
- `editors-in-depth.js`: what the detailed test of the film editor, the voice studio and the Workflows page found (2026-12-25)
- `tab-symbols.js`: the pinned tabs are symbols on every page, each with its own picture, closed until pointed at (2026-12-25)
- `workshop.js`: the Workshop page has a card for every tool, the side column marks the one you are on, and every button named on a card is on its tool's page (2026-12-25)
- `catalog-buttons.js`: the "from the Catalog" buttons, the card their link opens, their switch, and a maker's own tags (2026-12-27).
- `settings-sections.js`: settings in lines that fold, the "Add" menus, and Layers' Order beside Place (2026-12-27).
- `details-and-worlds.js`: the Details section at the bottom of every maker, sky colours, a saved smooth world, preview pictures
- `scenes-3d.js`: 3D scenes: old scenes unchanged, the seam, cues, walking, one moment one picture, the scripts a render gets, the desk (2026-12-26).
- `previews-3d.js`: 3D previews: three turns (Lean), a preview that fills its box, a template's own preview (2026-12-26).
- `scenes-3d-things.js`: 3D scenes: things held, given and dropped, fitting to a voice, shots that may look wrong (2026-12-26).
- `motion-3d.js`: things that move in 3D lands and scenes: wind, waves, ground, light rays, wobble, rough 3D words (2026-12-27); corner shading (2026-12-28).
- `surface-3d.js`: the Surface section: paper, card, felt, simple and measured materials, worn and dirty, on props, 3D words, smooth worlds, things and characters (2026-12-27); soft glow (2026-12-28).
- `nature-3d.js`: branching trees with a meadow of grass and flowers, clear water and light patterns under it, in smooth lands (2026-12-28).
- `styles-3d.js`: video styles made for 3D scenes (Low Poly Neon 3D, Papercraft, Cardboard Diorama, HD Pixel Sprite 3D, Hand Puppet Theater; 2026-12-28): the plain values the 3D player gets, on smooth and blocky lands and on stand-ins for smooth, blocky and toy characters, with no shader error and the same moment twice the same; a land with its own surface keeps it.
- `scenes-3d-more.js`: 3D scenes: poses, looks and pointing, things that move by themselves, riding, effects, film style, ready scenes, undo (2026-12-26).
- `pictures-on.js`: 2D pictures on 3D things and lands: placed, written into the model, taken off (2026-12-26).
- `toy-characters.js`: the toy style of the blocky character maker: its two tabs, every choice builds, the skeleton and the face, clothes pictures, what is kept for ✎ Edit (2026-12-26).
- `settled-page.js`: a drawn page stays still (no request that draws it again), and the Backgrounds part's side tabs (2026-12-26).
- `back-and-folders.js`: Back closes an open window and stays on the page, the folder column's last button (New topic), a connection's pop-up, and menus that stay inside their box (2026-12-27).
- `looking-over.js`: the overview sheet and the report of a finished video (2026-12-26).
- `edit-and-settings.js`: the Library's Edit pop-up for a picture, a sound and a video; every page of Site Settings, its pictures of choices and its search; the character makers' side menus; the Workshop's Walk around tabs.
- `maker-looks.js`: each maker's tools and its Details are two separate cards; Sound from text's sliders and text agree; a movement file fills Details; the setting rows and the Workshop page that add-ons share; the one bar over cards (`searchedList`) searches, sorts and filters; styles use only theme colours that exist and the one scale of text sizes and corners; a drop-down's choices (`optionList`)
- `windows-above.js`: a window from outside the open one opens above it and gives it back as it was; a file chooser's Cancel closes nothing; the crop and resize window; a skin on white (2026-12-27)
- `blocky-makers.js`: the Blocky world maker's catalog file (read by Auto-pilot) and the blocky studio packs match the recipes and choices the page has (2026-12-25)
- `usage-notes.js`: the Usage notes box of the connections' pop-ups: built in or yours, Save, the built-in ones back, the voices with no line yet (2026-12-27)
- `catalog-column.js`: the Catalog's side column: its pages, named as in the template editor, one for each kind, motion effect and group of smart overlays (2026-12-27)
- `scene-text-camera-layers.js`: Text → Title text → Wording, the one Camera setting of a scene, Instruction in every part, and smart overlays in Staging → Layers (2026-12-27)
- `dev-test-studio.js`: the Dev test studio: its row in Site Settings, folders and how they stand, a case's page, and that no menu lists it (2026-12-27)

`?selftest=1` runs them all; `&part=1of2` and `&part=2of2` run half each, in two windows at once. In Safari a check waits when the address has changed often: Safari refuses more than 100 changes in 10 seconds.
