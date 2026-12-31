# js/ui

- `folding.js`: folding cards
- `tooltips.js`: hover labels
- `tab-symbols.js`: turns the row of tabs pinned under the top bar into round symbols that slide open to show their name; which picture each tab has (`TAB_SYMBOLS`; an add-on names its own with `nameTabSymbols({"My tab": "mic"})`) (2026-12-25)
- `tab-symbol-pictures.js`: those pictures, drawn in the style of `static/icons` (a coloured disc, a solid white picture) (2026-12-25)
- `video-loading.js`: videos load when asked
- `alerts.js`: error boxes
- `rich-text.js`: fonts in notes
- `page-access.js`: the skip link, a name for every open pop-up, the tab's title
- `help-button.js`: `help("<id>", { vals })`, the one source of every ? button, and the box it opens: bold first line, points, More; hover opens, click keeps open, Esc or a click elsewhere closes and the focus goes back; the box stays on screen and while the pointer is inside it. Never write a ? by hand (2026-12-24; 2026-12-31)
- `help-texts.js`: loads the help texts the studio sends in `/help-texts.js` (from `static/help-texts/` and each add-on's `help-texts.json`), checks their shape and fills named blanks, escaped (2026-12-31)
- `help-search.js`: ⌘K's Help group: plain word search of every help text, the answer inside the ⌘K box with Back, Take me there and Read the guide; no network, nothing kept (2026-12-31)
- `page-help.js`: what the top bar's ? says on pages with no ? of their own; its words are in `static/help-texts/top-bar.json` (a Connections page: `connections.json`; an add-on page: its own file) (2026-12-17; 2026-12-31)
- `card-contents.js`: the Contents menu beside Filters and Sort: which fields a page's cards show (`prefs.cardFields`; the name always shows) (2026-12-18)
- `long-lists.js`: lists that can grow show 10 rows at a time with a thin scroll bar: boxes marked `.cap-list`, and any on-screen box of more than 10 stacked rows you act on; `listSearch()` puts a search box above a list (2026-12-21)
- `menu-options.js`: which options Filters, Sort and Contents show (`prefs.menuShow`), and the extra filters, orders and card parts that start hidden; applied in `pageOf`, `sortList` and `cardControls` (2026-12-21)
- `command-palette.js`: ⌘K (Ctrl+K) opens a box to jump to any page, project, video or action; lists what the rail, its menus and the shortcuts offer (2026-12-18); once something is typed, help answers show last (`help-search.js`, 2026-12-31)
- `workshop-menu.js`: the one list of the Workshop's tools (`WORKSHOP`), the second side column that shows it, and `openWorkshopTool(id, words)`; a new tool is one line there (2026-12-25)
- `catalog-button.js`: `fromCatalog()`, the round button beside a choice of Catalog cards, its link to the card and its switch (2026-12-27)
- `catalog-menu.js`: the Catalog's groups in its side column, their pages as tabs, and Browse all (`catalogGroups`, `catalogPages`, an add-on's own through `pages`), which one is open, drawn with `sideColumn` of `workshop-menu.js` (2026-12-27)
- `workshop-sections.js`: on a tool's page, windows show in a section of the page (`#ws-pane`, with ‹ Back) instead of as pop-ups (`modal()` asks `workshopInline()`) (2026-12-18; 2026-12-25: a row of tabs only for a tool with `tabs` in `WORKSHOP`)
- `searched-list.js`: (2026-12-26) the search box, Sort and tag filter over a page's cards, and the list they leave (Templates, blocks, Movements, Poses, Movable aspects, Motion effects, Smart overlays, Thumbnails).
- `waveform.js`: a sound's wave as bars (voice samples, the voice studio).
- `workshop-cards.js`: (2026-12-19) a Workshop page's list of what you made as cards, like the Catalog: a search box, a Show menu when the list holds kinds, Sort (newest, oldest, name) and its own Contents list (preview, created time). The add-on draws each card; `workshopCards(key, items, {card, fields, filters, wide})` adds the bar and the grid.

`maker-parts.js` (2026-12-26): what every maker uses: `canvasPng`, `saveFile`, `saveImage`, `rangeBox` / `setRange` (a slider with its number). Use these rather than writing them again. Also a name that fills itself (`suggestName`), `whenGone`, `offScreen`, `oneAtATime`, `besidePreview`.
`workshop-page.js` (2026-12-26): a Workshop page (`workshopPage`), its picture cards and their buttons (`madeCard`, `cardButtons`, `wireMadeCards`), and a Catalog page's heading and list (`pageHead`, `addButton`, `playList`). Every add-on's page uses these.
`setting-rows.js` (2026-12-26): the sliders, choices and colours something is made with (`settingRows`, `wireSettingRows`), and its values held to what is allowed (`heldValues`).
`side-folders.js` (2026-12-26): folders down the left and the picked one's cards beside them (Prompts, Concepts, Watermarks); its column alone (`sfColumn`, `sfRow`, `sfAdd`) for a page with a layout of its own (Dev test studio).
`library-search.js` (2026-12-26, was in `open apis/page`): the search box over an open library (`sourceSearch` and its parts).
