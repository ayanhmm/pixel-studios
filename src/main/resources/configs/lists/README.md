# Shared lists

Lists that the page and the server both read (2027-01-01). One file per list, `<name>.json`, or (2027-01-02) a folder `<name>/` whose files are joined into one list in name order: a list field adds the next file's entries after the last's, anything else keeps the first file's. An override in `user-data/configs/lists/` replaces the file at the same path. Where a list is a folder, a `<name>.json` beside it is left out and named in the log (an override from before the split). An add-on adds entries with a file of the same name in its own `resources/configs/lists/`; its entries get `"from": "<its folder>"` and go when the add-on goes. The server reads them at start (`config/Lists.java`); the page gets all of them once, in `/lists.js` (`window.LISTS`). A list is data only: nothing in it is ever run as code.

## warnings/

The studio's alerts, one file per group (2027-01-02; until then one file, `warnings.json`, whose override no longer applies): `0-groups-and-facts.json` (`about`, `facts`, `groups`), `1-scenes.json`, `2-pictures.json`, `3-words.json`, `4-compiled.json`, `5-whole-video.json`. The numbers set the reading order. Within a group the order is the order shown. Read by `catalog/WarningList.java` (server) and `static/js/core/lists.js` (page).

- `facts`: what a rule may ask, each with `name`, `kind` (`yes_no`, `number` or `text`), `unit` and `about`.
- `groups`: `id` and `name` of each group.
- `warnings`, in each group's file, in the order they are shown. Each has:
  - `id`: fixed; code finds it by this. Never change or reuse one.
  - `name`: the kind shown beside it. A turned-off alert is saved by this name, so never change it.
  - `group`: one of the groups.
  - `text`: the words, with `{placeholders}`; or an object of forms (`"one"`, `"many"`…) that the code picks from. A placeholder is filled from what the code gives, then from the warning's own `limits`. A whole number shows as `2`, any other as `2.5`.
  - `limits` (optional): `{name: {value, unit, about}}`.
  - `must_fix`: true stops Compile until it is fixed; false is a hint.
  - `on`: false starts it turned off (it shows once turned on).
  - `fix` (optional): the id of the fix its button does.
  - Either `"check": "code"` (worked out by code, found by the id) or `rule`. A rule is `{"fact": f, "more_than" | "less_than" | "is" | "is_not" | "is_missing": value}`, or `{"all": [rules]}` / `{"any": [rules]}`. A value can name a limit: `{"limit": "seconds"}`. A fact that isn't given is missing. Rules run on the server only.
  - `where` (optional): `"page"` for checks that need the scene drawn (they stay in the page's code).

A wrong entry (an unknown fact, a value of the wrong kind, a missing field) fails the `unit` tests; the running studio skips it and says so once in the log.

## page-menus.json

The Filters, Sort and Contents menus above a list (2027-01-02), read by the page only (`ui/menu-options.js`, `ui/card-contents.js`, `core/lists.js`); the server checks it at start (`catalog/PageMenus.java`) and names a wrong entry in the log. What each option does stays in the page's code, found by its `id`; an entry without code, or code without an entry, fails the `unit` tests (`PageMenusTest`). Never change an id: what a person picked is saved by it.

- `filters`, in the order shown: `id`, `name`, and either `from_page: true` (a row the Filters menu gathers from the page itself, shown at first) or an extra filter (hidden at first) with `icon` and its `choices` (`id`, `name`). A choice may have a simple range over the number the code reads (`unit` says what it is): `at_least`, `at_most`, `under`, `over`. `choices_from_items: true` takes the choices from the items on the page (kinds, shapes).
- `sorts`: each order once, with its `id` and `name`. `also` lists other ids a page saved it under (`"name"` for `az`). `plain: true`: offered to a list with no orders of its own. `more: true`: under "More orders" in Sort, hidden at first. A page names an order by its id (`sortName("newest")`) and keeps how it compares two items.
- `card_parts`: parts many pages' cards have (`preview`, `created`), with `name` and `hidden` (starts hidden until ticked).
- `every_card`: parts every card can show, added to every page, hidden at first.
- `contents`: each page's cards, by the page's id: its `name` (in Site Settings → Page menus) and `parts` in order (`id`, `name`, `hidden`; a part given by `id` alone is one of `card_parts`). An add-on adds its own pages in its `resources/configs/lists/page-menus.json`.

## menu-<name>.json: menus that lead to a page

One list per menu (2027-01-02), read by the page when it opens and arranged by one shared reader, `static/js/core/menus.js` (plain functions, tested in node by `src/test/frontend/menus.mjs`). Reordering, renaming or regrouping entries here changes the menu; what an entry opens stays in the page's code, found by its `id`. Never change an id.

- `sections`: `id`, `name`, in order.
- `groups`: `id`, `section`, `name`, `picture` (an app icon's name), `about`, and `pages` (page ids, in order).
- `pages`: `id`, `name`, `picture`, `about`, and what the menu needs besides (`tabs`, or for the Guides menu `title`, `guide` and `headings`).
- An add-on adds its own entries in its `resources/configs/lists/menu-<name>.json`, each saying where it goes: `group` (which group it joins) and `after` (the entry it follows). One whose place isn't there goes last, under **More**, so it is never lost.

### menu-guides.json

The guides in the row at the top of a guide's page (⚙ ▾ → How to use), read by `pages/guides.js`. Each page: `id`, `name` (its tab), `picture`, `title`, `about` (the line under the title; `` `code` `` in backticks), `guide` (which guide it shows: `human` is `README.md` with `docs/guide/`) and `headings` (the `## ` parts of that guide it shows, in order; none shows the whole guide). A heading that isn't in the guide shows a notice with a link to the whole guide. Each page's address stays in `pages/guides.js` (`GUIDE_AT`); an add-on adds its own address there from its page code. `MenuGuidesTest` checks every heading against the guide, without add-ons and with each add-on's own chapters.

### menu-catalog.json

The Catalog's side column and Browse all, read by `ui/catalog-menu.js`: `sections`, `groups` (each with its `section`, `picture`, `about`, the line on its card, and `pages` in order: the row of tabs at the top of the group's pages) and `pages`. A page's `id` is its address after `/catalog/` (`address` when it differs: Templates is `""`). `block_kind: true`: a kind of block, named as the template editor names it unless it has a `name`. `add_on_tab: true`: an add-on's tab, named by the add-on, left out while it isn't installed. `needs_tab`: left out while that add-on's tab isn't there. The pages an add-on gives itself (Smart overlays, Motion effects) are added in the code (`CATALOG_GROUP_PAGES`), and an add-on's other tabs are groups of their own under the section `more`. `MenusTest` checks the list.

### menu-workshop.json

The Workshop's tools, read by `ui/workshop-menu.js` (the Workshop page, its side column and ⌘K): `sections`, and `pages`, one per tool, with its `section`, `name`, `picture` and `about` (the line on its card). What a tool opens, its tabs and their buttons stay in the code (`WS_TOOL_CODE`), by the tool's id, which is also its address (`/workshop/<id>`). A tool without code is left out and said in the browser's console; `MenusTest` fails on either side missing.

## card-folders.json

The built-in folders of the card libraries under Concepts (2027-01-02), one list for the page (`instructions/card-library.js`) and the server (`catalog/CardFolders.java`): `instructions` (Global Instructions' topics), `guides` (Guides' topics) and `styles` (Creation style's headers), each in order. A folder: `name`, and `picture` (a line icon, `ui/line-icons.js`) with `colour` (`#rrggbb`); without them it gets the plain folder. A card saves its folder by name, so never rename a folder here: add one. Where cards go when a folder is removed (`Other`) stays in the code, and `CardFoldersTest` checks that it is in the list.

## sources.json

Where a Catalog picture, sound or video came from (2027-01-02), one list for the page (`core/lists.js`: `SOURCE_NAMES`, `SOURCE_GENERAL`, `libraryTags`) and the server (`catalog/SourceList.java`, which `Sources`, `MediaDetails` and `ItemDetailsValidator` ask). A source: `id` (what an item saves as its source; never change it), `name` (how the studio shows it; without one it shows as saved), `tag` (its source tag, the general name the filters find), `also` (other names it was saved or typed under). The studio's own sources are here; each online library adds its own in its folder's `resources/configs/lists/sources.json`, with `library_tag_in` (the Catalog parts, `images`, `audio`, `videos`, where the library gives its tag, so a new file doesn't get it from the filter and it doesn't count as a describing tag) and `older_saves_tagged` (its older saves put the tag in the item's own tags, taken off once). A new library needs only its own folder. Without a library's folder its items keep their saved source, name, credit and licence; the source shows as saved ("commons"), and its other names aren't joined any more. `SourceListTest` checks it.

## library-filters.json

The search filters of the online libraries under ＋ Add → Online libraries (2027-01-02), read by `ui/library-search.js` (`libPick`, `libTickBox`, `libDefault`, `libLabel`, `libChoices`). `filters`: each search box's own, by its box (`cm`, `ov`…), in the library's own folder (`resources/configs/lists/library-filters.json`), in the order shown. A filter: `id` (its place in the box's state; never change it), `label` (the words before it under More filters), `choices` (`[what is sent, what is shown]` pairs, or the name of a shared list), or `tick` (the words beside a tick box), `default` and `tip`. `shared` (the studio's file): choices that several libraries offer exactly alike (today `shapes`, for Wikimedia Commons pictures and NASA). What each choice sends to the service and how it is asked stay in the library's code. The text boxes (sizes, categories, names) stay in the code. `LibraryFiltersTest` fails on a filter the code names that no config has, or one a config has that the code doesn't use.

## old-addresses.json

Where the studio's pictures are since they moved to `static/graphics/` (2027-01-02). `files`: one old address and its new one, first; a logo kept once for several connections sends each removed copy's name to the one kept. `folders`: an old folder and its new one, for every other file. The server asks it only for an address that has no file any more, and answers 301 with the new address (`web/OldAddresses.java`), so a picture saved in a template, a scene or a bookmark keeps working without changing anything saved. `GraphicsTest` fails on one that leads nowhere, or on an old folder that is back.

## limits.json

Limits the page and the server both check (2027-01-02), each written once: `limits`, each with `id` (fixed: code finds it by this), `value` (a whole number), `unit` and `about`. The server reads them with `config/Limits.value(id)` and always checks; the page gets the same numbers from `/lists.js` (`window.LIMITS`, read with `studioLimit(id)` in `core/lists.js`) and only says it sooner. A value may be lowered; code keeps each one's highest allowed number, which is today's, so a file can't raise one past what the drawing and the saved files were made for. A missing or wrong value gives today's number, and the log says so. Limits only the server checks stay where they are, and safety limits (request and download sizes, JSON depth, time limits, picture memory) stay in code and `server/server.json`: they are never here.

## fonts.json

The fonts (2027-01-02), one list for the page and the server. `fonts`, in the order offered, each with `id` (fixed: saved settings use it), `name`, `css` (font families only) and `use`: `drawn` for text the studio draws into a picture or a video (thumbnails, templates' font settings, text watermarks; also `weight`, and `mac` / `windows`, the file's name in that computer's fonts folder, `""` when it hasn't got it), `notes` for a note's rich text, shown by the browser. `config/Fonts.java` reads the drawn ones and offers only those whose file is on this computer; `ui/rich-text.js` offers the notes ones after Default. An unknown or missing font draws in the usual one, as before. A wrong entry is skipped and named in the log.

## colour-themes.json

The ready colour themes of Site Settings → Appearance → Colours (2027-01-02), after Default, which has no colours and is not in the file. `themes`, in the order offered, each with `id` (fixed: a saved pick uses it), `name`, and `dark` and `light`, each with `main` (buttons and links), `bg` and `text` as `#rrggbb`; the rest of the page's colours are worked out from them (`settings/colour-themes.js`). `meaning`: the green, amber and red of success, warning and error, each side; they keep their hue and are only made lighter or darker until they read. A theme with a wrong colour is left out, and `config/ColourThemes` names it in the log.


## video-defaults.json

What a new video starts from (2027-01-02), `defaults`: one value for each of a video's own settings (`language`,
`voice_style`, `voice_volume`, `loudness`, `equaliser`, `maker` and the rest), checked as a video's own setting is. A
value that is wrong, missing or not a known setting is named in the log and the one in the code (`Records.BUILT_IN`) is
used. The page gets the same values (`window.VIDEO_DEFAULTS`), so both start alike. A video that has its own value keeps it.

## languages.json

The languages a project, a video or a voice sample can be in (2027-01-02; until then in `options/render-options.json`, which is gone). `languages`, in the order offered, each with `id` (fixed: projects and videos save it) and `name`. The server allows only these ids (`scenes/Languages.java`); the page offers them by name (`videos/voice-style.js`). `/api/state` still has them as `render_options.languages`, `[[id, name]…]`, for anything that reads them there. A wrong entry is skipped and named in the log.
