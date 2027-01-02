# When you add something: what else to update

Many parts of the studio now lean on each other. This page says, for each kind of thing you may add, **everything that has to change with it**, and **where each shared thing lives** so it isn't written twice (the owner, 2026-12-26: "whenever a new add-on or something is added, what all needs to be updated"). Find your row, do it all in the same change, then run the checks at the end.

**Bold = a test fails if you forget it.** The rest nobody will tell you about.

## Every change, whatever it is
1. The user guide (`docs/guide/`, shown under How to use), with a *How to* when a person has steps to follow.
2. The agents' guides (`user-additional-features/agent autopilot/agents/`): what an agent can now do, and what it can't.
3. This folder: [status.md](status.md), [history.md](history.md) (why), the topic file, [pending.md](pending.md), and [owner-vocabulary.md](owner-vocabulary.md) for a new name.
4. The README of each folder you added a file to (**a folder without one fails**).
5. The owner's preferences folder, when he said how he likes something in general.
6. **The Dev test studio's cases**, added, changed or taken away: see *Test cases* just below.
7. A test, and the test map (**a stale map fails** on a Mac).

## Test cases (Dev test studio, 2026-12-27)
The owner: whenever something is touched, the test studio is updated too. The built-in cases are `user-additional-features/dev test studio/test-cases/*.json`, a file for each area. First search them for the page, button or word you touched (`grep -rn "Template editor" "user-additional-features/dev test studio/test-cases/"`).

| You | Do |
|---|---|
| Add a page, add-on, maker, tool or setting that a person uses | A case for its main use, from opening it to the saved result, in the folder of its area; a new folder when it has none. A case for each part that could lose someone's work |
| Fix a fault that could be seen on the screen | A case with what went wrong, the date and the owner's words, also in *Bugs you reported* when the owner found it. In `history.md` write the cause and the rule, and point to the case; don't tell the fault twice |
| Rename or move a button, tab, page or section | The steps, starting point and `covers` of every case that names it: a step with a word that isn't on the screen is *Blocked* |
| Change how something behaves on purpose | *What you should see* of its cases |
| Take something away | Its cases too, and a look at the ones that pass through it |
| Touch something that may lose work, or that every page uses | Put its case in *Before a push* as well |
| Change what a case is about, but not what is seen | Nothing in the case; follow it once |

- Then follow the cases you wrote or changed, on a scratch copy, and save the results. **A case that isn't whole, has no folder or holds a private path fails `unit`** (`DevTestStudioTest`).
- Keep a case's `id` when you change it: results, links in these notes and the owner's own copy hang on it. If you must take one away, search the notes for ``case `its-id` ``.
- What a program can check well (data, sums, addresses, a server's answer) belongs in an automatic test, not here. How to write a case: the [add-on's README](../../user-additional-features/dev%20test%20studio/README.md).

## A built-in list, card, preset or menu entry
Its name, description, order and values go in a config file, and the page only draws it: [config-or-code.md](config-or-code.md) says what goes where and how.
- **A limit both sides check** (2027-01-02): an entry in `configs/lists/limits.json`, its id with today's number and highest in `config/Limits.java` (`KNOWN`), `Limits.value("id")` where the server checks and `studioLimit("id")` on the page. `LimitsTest` fails until all four are there.
- **A font** (2027-01-02): an entry in `configs/lists/fonts.json` with `use` `drawn` (and its `weight`, `mac` and `windows` file names) or `notes` (the families the browser tries). Nothing else: the server and the page read it.
- **A built-in Catalog card** (2027-01-02): a file `configs/catalog/<kind>/<id>.json` (the studio's, or the add-on's own `resources/configs/catalog/`), named after its id, with the fields the Catalog shows and an `"order"` number between its neighbours'. Nothing in code: the studio marks it built in. The unit test `CardFilesTest` counts each kind: raise its number.
- **A new video's default** (2027-01-02): a value in `configs/lists/video-defaults.json` and the same in `Records.BUILT_IN` (the fallback), checked like a video's own setting.
- **A ready colour theme** (2027-01-02): an entry in `configs/lists/colour-themes.json` with a new id and its three colours each side. Nothing else.

## An add-on
| Update | Where |
|---|---|
| Its folder, `addon.json`, READMEs, `start.sh` | [creating-a-website/add-ons.md](creating-a-website/add-ons.md) has the shape |
| **Its on/off switch** | `src/main/resources/configs/features/feature-flags.json` |
| Its name and what the "contact the app administrator" box says | `ADDON_INFO` in `static/js/core/addons.js` |
| Its entry in the Workshop, if it makes something: name, picture, one line, tabs | `WORKSHOP` in `static/js/ui/workshop-menu.js`; the tab's picture in `TAB_SYMBOLS` (`static/js/ui/tab-symbols.js`), or `nameTabSymbols` from the add-on; **no two alike in one row** |
| Auto-pilot: a folder of tools (below), and what it needs | `AutopilotAddOnNeeds` (names, routes, groups) |
| Settings, import, export, duplicate, backup and Recently deleted, for what it stores | the add-on's own hooks |
| Its test cases, in a folder of their own or its area's | `dev test studio/test-cases/` (above) |
| Its row, and why it exists | [creating-a-website/add-ons-catalogue.md](creating-a-website/add-ons-catalogue.md); the guide's chapter 14 |
| New script or style files | listed in its `addon.json`, which is read **at start: restart the studio** |

## A tool for Auto-pilot
| Update | Where |
|---|---|
| The tool: a folder with `addon.json` and a `Part` | `agent autopilot/user-accessible-functionalities/<name>/` |
| **Its words** (2027-01-02): the description, each setting's words (`pieces.shape` for a field of a list's items) and, for a route tool, the line shown while it runs | the folder's `resources/configs/autopilot/words.json`, by the tool's id. The code only names the tool, its group and its settings' types: `AutopilotTools.tool(id, group, schema(name, type, required, …))`. `AutopilotWordsTest` fails on a tool without its words or words without their tool, and the layout guard on words written in code |
| **The folder's switch** | `feature-flags.json` (`autopilot-<name>`) |
| Its permission group: an existing one, or a new `ToolGroup` with a safe start (Ask me for whatever changes rules, deletes or costs; Never for posting) | `server/api/ToolGroup.java` (id and first permission), **its name and line in the add-on's `resources/configs/autopilot/words.json` (`groups`)**; **its name in the Permissions list of `docs/guide/06`**; **the expected modes in `AutopilotTests`** |
| The add-on it works through | `needs()` on the part, or its route in `AutopilotAddOnNeeds.ROUTES` |
| Whether an assistant over **MCP** gets the group from the start | `McpData.READ_GROUPS` / `EDIT_GROUPS`; the list in guide 06. Leave out what builds, deletes or changes rules. Page work needs nothing more: `McpToolbox` waits for it. A list of objects is declared `"objects"` in `AutopilotTools.schema`, not `"array"` (that says strings) |
| **Workflows**: nothing. A step's list of tool groups is read from the server | (check that it shows on a node) |
| A new picture it saves needs a description and tags | `NEW_ITEM`, `NEW_3D` or `NEW_VIEW` in `AutopilotRouteTools` |
| How long its words are: they are sent with every message of every chat | Keep the description to a line; one tool with a choice in it, rather than one for each kind |
| A test case where an agent uses it, when it does something a person can see | `dev test studio/test-cases/auto-pilot.json` |
| What the model is told | the tool's own description first; the chat's instructions (`parts.instructions` in the add-on's words file) only for something every chat needs |

**Work only a page can do** (WebGL, a canvas, the page's import): add a `PageJobKind` in Java and **the same id in `JOBS`** in `page/page-jobs.js`, which calls the add-on's own function. Never a second copy of how the maker does it.

## A choice in a 3D maker (a land, a building, a prop recipe, a flight, a body place)
- Add it to the maker's list in the page, then **to its catalog file**: `blocky world/catalog/blocky-catalog.json` or `basic world/catalog/world-catalog.json`. Auto-pilot reads only the file.
- A new **kind of world**: register it in `WD_KITS`, give it a catalog, add it to the check in `selftest/blocky-makers.js`, and a tool that uses `WorldChoices`.
- A **toy-style look, face, hair, hat or piece of clothing** (2026-12-26): its list in `blocky characters/page/toy-*.js`, then the same id and name in `blocky world/catalog/blocky-catalog.json` (`characters.types.toy`), which Auto-pilot and MCP read; `selftest/blocky-makers.js` fails when the two differ.
- Something for **3D scenes** (a ready town, a step a character can do, a way to show someone): `SC3_TOWNS`, `ST3_DO` or `SC3_FRAMES`, then `3d scenes/catalog/scene-catalog.json` (a check in `selftest/scenes-3d.js` compares them), and `StageValidator` for a new step (its button's group is `SC3_STEP_GROUPS`; how the body does it is in `stage-gestures.js`). A step of a thing: `ST3_THING_DO` and `stage-movers.js`; an effect: `ST3_EFFECTS` and `ST3_KINDS`; a colour look: `ST3_LOOKS` and `ST3_GRADES`; a ready scene: `SC3_READY`. The catalog and `make_3d_scene`'s description get each of them too. A new script of the player goes into `addon.json`, `LandPacker` and the list in `selftest/scenes-3d.js`. A new feeling: `FEEL` in `blocky-glb.js` and `ST3_FACES`. A land's scripts also run alone in a render: a name only the page has must not be used while they load.
- A new **3D font**: a line in `3d words/catalog/word-fonts.json` and how it is made in `word-models.js` (`w3Heaps`, `W3_LETTERS`); Auto-pilot and every form read the list.
- A new **maker of 3D things**: give it the shared pictures list (`poListHtml`, `poListWire`, `poPlaceOn`) and bake with `poBake` before saving, or press them onto a land through `wdScene`; never a list of its own. Auto-pilot: `put_pictures_on_3d` works on any `.glb` already.
- A new camera flight: `WD_FLIGHTS`, its line in `WD_FLIGHT_SAYS`, its drawing in `wdFlightPic`, its way in `wdFlightCam`, both catalog files.
- A new **choice of a land** (like wind, waves, plants, how the water looks; 2026-12-28): its list on the page (in the kit, `K.plants`, when only one kind of world has it), the builder's `T` and its section in `world-builder.js`, the keep list in `wdDescribe` (`world-3d.js`), the kit's catalog file, `WorldChoices` (`WORLD_CHOICES`, the kit-only list and the keys list) and the tool's description, and `selftest/blocky-makers.js`. Leave it out of the recipe until it is picked, so an old land stays as it was.
- A new **choice of a 3D scene's shot** (like rays or corner shading; 2026-12-28): its list in `stage-data.js` (and in `st3ShotOf`), how it is drawn (`stage-lens.js`), its picker and wire in `desk-camera.js`, `scene-plan.js`, `scene-catalog.json`, `AutopilotScene3dTools` (the word check and the description) and the comparison in `selftest/scenes-3d.js`.
- A new **video style for 3D scenes** (2026-12-28): its folder in `video styles/user-accessible-functionalities/` with `works: "3d"` and `look3d` (plain values only), its line in `feature-flags.json` (**the unit group fails without it**), the `STYLES` list in `VideoStylesTests.java`, its node checks in `video_styles.mjs`, its page checks in `src/test/frontend/selftest/styles-3d.js` (smooth and blocky lands, smooth, blocky and toy characters), the folder list in `user-accessible-functionalities/README.md`, the Styles table in the add-on's README, the agents' `templates.md` → *Video styles* and `main.md`, and guides 05a and 07. A kind of value the 3D player doesn't know yet goes into `3d player/page/stages/stage-style.js` (`st3StyleOf` and the drawing) and its README.

## A maker (a window or desk where something is made)
- `modal()` or a Workshop page, the settings as `.mk-side` tabs, **one Details card at the bottom** (`detailsBoard`, `detailsApart`): name, tags, description, Save. Never a tab for it.
- **Its own tags**: `detailsBoard({ own: [...] })`, general to exact (*3d*, *blocky 3d*, *blocky movement*), and `detailsOwn` when they change with a choice (2026-12-27).
- **A choice between Catalog cards** gets `fromCatalog("<page>")` beside it (`ui/catalog-button.js`).
- **A window that may be opened from a menu, a notice or a shortcut** passes `popup: true` to `modal()`, or is opened by a press on the studio's own frame: it then opens above an open window instead of in its place (`dialogs/window-over.js`). A part of an add-on that floats over the page and opens windows carries `data-over-windows`. Take `$("#modal")` **after** calling `modal()`, never before; a maker that looks its window up again later uses `windowWith(".a-class-of-its-own")`.
- **An event the browser also sends from inside** (`cancel` and `close` of a dialog, `toggle` of a details): check `e.target` before acting. A file chooser's Cancel sends `cancel` too, and it travels up (case `cancel-file-chooser`).
- **A picture of an exact size** isn't refused when it is another size: `await pictureFit(file, { title, why, sizes, sharp })` (`dialogs/picture-fit.js`) crops and resizes it and answers a canvas, or null for Cancel.
- Saves to the library with `keepDetails`; its cards on the tool's Overview with `workshopCards`.
- A "?" drawn with `help("<id>")`, its entry in the area's file (`static/help-texts/<area>.json`) or the add-on's `help-texts.json`: what it is for, and a link to a how-to ([how-to-write-a-question-mark.md](how-to-write-a-question-mark.md)).
- A test case: make one, save it, open it again (above).
- Can Auto-pilot make the same thing? Give it a tool. Can a pack hold it? See below.

## A maker of 3D things
- **Three axes wherever it is turned** (2026-12-27, the owner's rule): Horizontal, Vertical, Lean. Live preview: `PS3D.orbit`. A preview that is a picture: `p3AngleBar` and `p3AngleWire`. In a land: `wdTipped`, so it still stands on the ground.
- Keep how it was made in the model's file: `p3KeepMade(glb, {engine, recipe, values})` (or an entry of your own in `extras`), and answer `editsModel(json, opts, buffer)` in your registration, so ✎ Edit and every variant open your window again. If saving there would lose something, answer `{why}`.
- Use `p3EditOf(opts)` and `p3SaveMade(…)` in the window: new, saved again and a variant are then one code path.
- A card's Edit button is `editButton(x)` with `...EDIT_ACT` in the page's acts; never test for a field like `character_spec` yourself (`makerOf`, dialogs/item-maker.js).

## A kind of card a studio pack can hold
`SPK_KINDS` and `SPK_ORDER` in `studio packs/page/` (what it needs comes before it), `KINDS` in `StudioPacksRoutes.java`, and, if it changes what agents follow, `RULES` in `AutopilotPackTools`.

## Something on the page
| Adding | Update |
|---|---|
| A page | `PAGES` and the router; its title, its "?" (`page-help.js`, an entry in `static/help-texts/pages.json`), ⌘K; a test case. *Every page opens without an error* finds it through the menu |
| A kind of section or card | the lists in `static/styles/shell/section-shading.css`, so it is shaded like the rest; when it is a grid, `cards-keep-their-width.css` too, so nothing in it hangs over its edge (an add-on's card says `grid-template-columns: minmax(0, 1fr)` itself) |
| A colour or shade | a variable in `themes-and-basics.css` (**a name that isn't there fails**; write `var(--warn)`, with no spare colour after a comma), in the dark **and both light blocks, which must be equal** |
| A local or online model's logo | a 128 px PNG in the add-on's `logos/`, named by `"logo"` in `pixel-host.json` or `online-model.json` |
| A connection's logo (2027-01-02) | a 128 px PNG in `static/graphics/site-logos/` (one connection's) or `company-logos/` (a company's that several show), or its add-on's `logos/`; `"logo"` in its config names it (a short name: small letters, numbers and dashes). Only from the company's own site or press page. `GraphicsTest` fails on a built-in connection with none |
| A picture of the studio itself | the right folder of `static/graphics/` (see its README); never a new folder at the top of `static/`; an address that moves gets a line in `configs/lists/old-addresses.json` |
| An icon | `static/js/ui/line-icons.js`; no emoji in names |
| A script or style file of the studio | `static/index.html`, in the order it is needed; also `3d player/page/look.html` and the node tests, when a script they load on its own uses it; **no style sheet writes a rule for `[hidden]`** (case `hidden-things-stay-hidden`) |
| A setting | Site Settings, its default, import and export of settings, the guide, a test case that turns it on and off |

## A request to the server from the page
| It | Use |
|---|---|
| changes something | `call("POST", …)`: it draws the page again |
| only reads | `call("GET", …)`: draws nothing |
| only asks, but needs a POST (a suggestion, a check before an import) | `askStudio(path, body)`: draws nothing |

**Never send `call("POST", …)` from code that runs while the page is drawn** (a `wire…`, `mount…` or draw function): the page is drawn, it asks, the page is drawn again, for ever. If something must be asked while drawing, use `askStudio` and keep the answer. A page check opens every page and fails if one does it (cases `sound-tab-steady`, `page-does-not-redraw-itself`).

## Something on the server
| Adding | Update |
|---|---|
| A route | the area's `…Routes` class, `agents/api.md`; **its layer (web, service, dao) as `layout_guard` wants** |
| A stored field | [data-and-names.md](data-and-names.md); optional, so old files open; import, export, duplicate, backup |
| An outside address | a config file under `resources/configs/`, never in the code |
| A warning (alert) | an entry in the file of its group in `configs/lists/warnings/` (its add-on's own file for an add-on): a rule when it is simple, or `"check": "code"` and code that calls `WarningList.warn("<id>", …)` (page: `warnText("<id>", …)`). Never change a warning's id or name: a turned-off alert is saved by its name. The `unit` tests fail on an entry with no code or code with no entry |
| A test group | its `…Groups.java` and `runner/Order.java` |

## The one place each shared thing lives
**Two add-ons that need the same piece get it from the core (`static/js`, `static/styles`), never from each other** (2026-12-26, owner). A maker inside another add-on may also use that add-on's own pieces (the 3D makers use the 3D player's engine). `layout_guard` fails when an add-on calls a function only another one has, or when two scripts use one name for different things.

Look here before you write something that may exist. If you need it slightly different, give the shared one an option.

| What | Where |
|---|---|
| The tools of the Workshop, their tabs and side column | `static/js/ui/workshop-menu.js` |
| Tabs of any kind | `tabBar`, `wireTabBar` in `static/js/pages/guides.js` |
| A maker's name, tags, description and Save | `static/js/dialogs/details-board.js` |
| A slider with its number, a canvas as a PNG, giving a file, saving a picture | `static/js/ui/maker-parts.js`, `static/styles/popups/maker-parts.css` |
| Side tabs of a desk, round colour boxes | `.mk-sided`, `.mk-side`, `.mk-pane`, `.col-dot` in `maker-parts.css` |
| A list of cards with its search, Sort and tags | three, by the kind of page: `workshopCards` (`ui/workshop-cards.js`) for a Workshop Overview, `searchedList` (`ui/searched-list.js`) for a list that is a page of its own, `cardControls` (`pages/all-generations.js`) for one with a Show menu and its own orders. All three use the same search box, Created filter and Sort |
| Text sizes and corners | the scale in `themes-and-basics.css`: `--size-tiny` (11) … `--size-poster` (34), `--round-hair` (2) … `--round-full`. **A number of pixels in a style fails**; in a script's `style="…"` write `var(--size-small)` too |
| A page an add-on or a desk shows in the Workshop: heading, buttons, credit, list | `workshopPage(main, {title, buttons, credit, about, list, items, acts})` in `static/js/ui/workshop-page.js` |
| A made thing with a picture as a card, a card's buttons, what they do | `madeCard`, `cardButtons`, `wireMadeCards` in the same file |
| A Catalog page's heading, its ＋, the cards beside a play area | `pageHead`, `addButton`, `playList` in the same file |
| The sliders, choices and colours something is made with, and holding their values to what is allowed | `settingRows`, `wireSettingRows`, `heldValues` in `static/js/ui/setting-rows.js` (`.setting-row`) |
| A name that fills itself until one is typed; letting go when a window closes; drawing out of sight; one slow preview at a time; a preview with its settings beside it | `suggestName`, `whenGone`, `offScreen`, `oneAtATime`, `besidePreview` in `static/js/ui/maker-parts.js` |
| A drop-down's choices | `optionList(list, picked)` (`core/dom.js`): pairs `[value, label]`, or things with an id and a name |
| A row of tabs | `tabBar` + `wireTabBar` (panes or a redraw) or `linkTabs` (each tab is a page), both in `pages/guides.js` |
| The last row of a window (Cancel, Save) | `<div class="row window-buttons">` |
| A page of cards kept in folders | `sideFolders`, `projectFoldersOf`, `folderPic`, `sfEmpty` (`static/js/ui/side-folders.js`): the folders on the left, the cards beside them (`add`: its last button, ＋ New folder). A page with a layout of its own beside the folders draws only the column: `sfColumn`, `sfRow`, `sfAdd` |
| A side menu of symbols in a maker | `.mk-sided` with `tabBar(…, { cls: "mk-side" })`, each tab's words from `sideTab(icon, name, count)` (`maker-parts.js`) |
| A search box over an open library | `srcFrame`, `srcQuery`, `srcPick`, `srcTick`, `srcMore`, `srcTags` and `sourceSearch` (`static/js/ui/library-search.js`); the library gives its filters and its card |
| Choosing one of your pictures or sounds, or a long list to pick from | `pickImage`, `pickAudio`; `pickDialog` (`dialogs/pickers.js`), with `per` and `find` for a long list drawn 40 at a time (2026-12-28) |
| Searching your pictures or sounds by words on the studio | `mediaFind(list, ask, tag)` (`catalog/by-words.js`), `/api/images/find` and `/api/audio/find`; the text searched is `imgSearchText`, `audSearchText` (the page) and `MediaFindText` (the studio), kept alike by `search-cases.json` (2026-12-28) |
| A new kind of image | one line in `IMG_SHELVES` and a case in `imgShelf` (`catalog/media-tabs.js`), the same in `MediaFindText.shelf`, its name in `MediaFindValidator`, a symbol in `IMG_SHELF_PIC`: the Library's row and every picker follow (2026-12-29) |
| Anything that is only on or off | a slider: `<input type="checkbox" role="switch">` (or `<button class="ui-switch" role="switch" aria-checked>`); its look, and the looks to pick from, are in `static/styles/shell/ticks-and-sliders.css`. Its words say "turn on", not "tick". In Site Settings options `1` and `0` get one by themselves; mark a checkbox `data-onoff` to stand it at the end of its row. Picking from a list, agreeing, or choosing what goes into a file stays a plain checkbox: write no style of its own |
| Line icons; the "?" button; what folds | `line-icons.js`, `help-button.js`, `folding.js` (all in `static/js/ui/`) |
| The words of every "?" | `static/help-texts/<area>.json` (core) and each add-on's `help-texts.json` (named in `addon.json` as `"help_texts"`), loaded by `ui/help-texts.js`, searched by ⌘K (`ui/help-search.js`); never words in `help()` ([how-to-write-a-question-mark.md](how-to-write-a-question-mark.md)) |
| Shades of sections; colours of the themes | `section-shading.css`, `themes-and-basics.css` (both in `static/styles/shell/`) |
| Both kinds of 3D world: builder, walk, flights, preview, saving | `3d player/page/worlds/` |
| Writing a `.glb`; movements from key moments; a prop's live preview; a movement tried on a character | `glb-file.js`, `key-moments.js`, `prop-preview.js` in `3d player/page/` |
| Bringing a pack's cards in | `spkImport` in `studio packs/page/pack-import.js` |
| Auto-pilot's groups and their first permission | `server/api/ToolGroup.java` (the page, workflows and MCP all read it); their names and lines in the add-on's `resources/configs/autopilot/words.json` |
| What Auto-pilot is told (tools, settings, progress lines, the chat's and MCP's instructions) | each folder's `resources/configs/autopilot/words.json`, read by `dao/AutopilotWords` |
| Page jobs and their words | `server/tools/PageJobKind.java` |
| What a world may hold | `server/tools/WorldChoices.java` and the two catalog files |
| Field names on the server | `util/Keys.java`, an add-on's `…Keys.java` |

**Copies that are meant to be:** Java import lines; each local model's `serve.py` and `start.sh` (each is a program that must run alone); borrowed code kept as its authors wrote it.

## Checks before you say it is done
1. `src/test/check-pages.sh`, then `src/test/run.sh --changed` (`layout_guard`, `page_checks`, `unit` and `autopilot` hold the bold rules above).
2. Look at it: light and dark, 1440, 1024, 768 and phone width.
3. Take the add-on's folder away on a scratch copy: the rest still works, and its buttons say who to ask.
4. Search for the old name if you renamed or moved something: code, guides, READMEs, tests, **test cases**.
5. Follow the Dev test studio's cases for what you touched; before a push, the whole folder *Before a push*.
6. Go through [pr-self-review.md](pr-self-review.md), sections 3 and 4: the same list, asked as a reviewer would.
