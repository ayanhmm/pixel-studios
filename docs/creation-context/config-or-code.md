# Config file or page code?

The owner, 2027-01-01: card information and other built-in lists are "saved in backend configs", and "frontend only has display logic"; newer things "follow this config type pattern".

**The rule: what the studio offers is data, in a config file on the server. How it is shown and what it does is code.**

Ask: *could someone want to add one, take one away, reorder them or reword one, without touching how the page works?* Yes → config file. No → code.

## In a config file

| What | Where |
|---|---|
| A built-in website, open API, AI provider, online or local model: name, description, links, limits, prices, warnings, models, voices | one file each: `src/main/resources/configs/sites/`, or the add-on's `resources/configs/` or `user-accessible-…/<name>/` |
| What an online model costs and what is known of its company (price, free limit, commercial use, data use, the day they were read, and rates per second or minute) | its `online-model.json` (`facts`, `rates`); how the cost is worked out stays code (`Make.cost`) |
| The request formats an own online model can use, and the names of what it can do | the online models add-on's `resources/configs/request-formats.json` (what each format sends stays code) |
| A list the page offers: menus, tabs and sections, kinds of a thing, presets, ready-made looks, recipes, fonts, with their names and descriptions | the studio's `src/main/resources/configs/`; an add-on's own in its `resources/configs/` |
| The Filters, Sort and Contents menus: each option's id, name, picture, order, the pages that have it, whether it shows at first, its simple ranges; each sort order's name, once | `configs/lists/page-menus.json` (2027-01-02), an add-on's pages in its own; what an option does stays code, by id |
| Menus that lead to a page: their sections, groups and pages, each one's name, picture, order and line about it; an add-on's entries with `group` and `after` | `configs/lists/menu-<name>.json` (2027-01-02), arranged by one reader (`core/menus.js`); what an entry opens stays code, by id |
| The guide pages: each one's title, opening line, which guide and which of its headings it shows, and their order in the Guides row | `configs/lists/menu-guides.json` (2027-01-02), an add-on's page in its own; each page's address stays in `pages/guides.js` |
| The built-in folders of the card libraries (Global Instructions' and Guides' topics, Creation style's headers): names, order, picture and colour | `configs/lists/card-folders.json` (2027-01-02), read by the page and the server; where cards go when a folder is removed stays code |
| The Catalog's and the Workshop's side columns: sections, groups and tools in order, each one's name, picture and line | `configs/lists/menu-catalog.json`, `menu-workshop.json` (2027-01-02); what each opens, a Workshop tool's tabs and an add-on's own pages stay code, by id |
| Where a Catalog item came from: each source's saved id, shown name, source tag and other names; which tags an online library gives | `configs/lists/sources.json` (2027-01-02), each online library's own in its folder; read by the page and the server. Licence checks and how a library is called stay code |
| An online library's search filters: id, label, choices, default, tip, in order; choices several libraries share alike | `configs/lists/library-filters.json` (2027-01-02), each library's own in its folder; what a choice sends and how the library is asked stay code |
| The model names a message offers (“add one (goonj, Kokoro)”) | the models that come with the app, by role: each host's `pixel-host.json` in the locally hosted models add-on (`Models.offered`, `window.OFFERED_MODELS`), 2027-01-02 |
| A connection's logo | its config's `"logo"` (2027-01-02), a short name; the picture in `static/graphics/site-logos/`, `company-logos/` or the add-on's `logos/`; the one lookup that finds it (`AddOns.logo`, `connections.Logos`) stays code |
| Where a moved picture is now (an old address → the new one) | `configs/lists/old-addresses.json` (2027-01-02); sending the browser on stays code (`web/OldAddresses`) |
| What a model on this Mac does (its role's name and picture), and the role a new model gets by its Connections section | the locally hosted models add-on's `resources/configs/lists/model-roles.json` (2027-01-02); `ModelRolesTest` checks it against `ai.ModelRole` |
| A limit the page and the server both check (most tags, elements, characters, things, crop versions, own alerts): its number, unit and line | `configs/lists/limits.json` (2027-01-02), read by `config/Limits` and, through `/lists.js`, by the page's `studioLimit(id)`; today's number and the highest allowed stay in code, and safety limits stay in code and `server.json` |
| The ready colour themes (their names and three colours each side) and the success, warning and error colours | `configs/lists/colour-themes.json` (2027-01-02); how the other colours are worked out from them, and Default (no colours), stay in code |
| The fonts: the ones text is drawn in (family, weight, the Mac's and Windows' file names) and the ones a note's rich text offers (the families the browser tries) | `configs/lists/fonts.json` (2027-01-02), one list marked `drawn` or `notes`; which folder holds a computer's fonts and the fallback stay in code (`config/Fonts`) |
| What a new video starts from (its language, voice style, loudness, equaliser and the rest) | `configs/lists/video-defaults.json` (2027-01-02); the same values in `Records.BUILT_IN` stay as the fallback for a wrong entry |
| A built-in Catalog card (a movement, pose, part, dialogue delivery, equaliser, cover template, voice tuning): one file each, with its id, name, words, tags, values and `"order"` | `configs/catalog/<kind>/<id>.json` (2027-01-02), the studio's or an add-on's `resources/configs/catalog/`; a set a loop once made can be one file, `{"cards": [...]}` |
| What Auto-pilot is told: each tool's description, the line the chat shows while a tool runs, each setting's words, the Permissions tab's group names and lines, the chat's and the MCP server's instructions, the 3D builder's help | `resources/configs/autopilot/words.json` of the agent autopilot add-on and of each of its functionality folders (2027-01-02), found by the tool's or group's id (`dao/AutopilotWords`); the tools, their types and routes, and every permission stay in code |
| The voice studio's music moods and ready sound recipes; the names of its instruments and sound sources | its `resources/configs/catalog/music-moods/`, `sound-starters/` and `lists/sound-parts.json` (2027-01-02); how a sound is made and the pictures stay code |
| The 3D makers' times of day, colour looks, materials, lands, towns and ready scenes (names and plain values) | each add-on's `resources/configs/lists/3d-*.json` (2027-01-02), carried into a render by `RenderLists`; what each does (a land's trees, a scene's plan) stays code, by id |
| A smart overlay's or a motion effect's name, what it does and its order | its `addon.json` (`name`, `what`, `order`; a smart overlay's card may have its own `block_name`); its drawing stays in its script |
| Outside addresses, limits, on/off switches | the same folders |
| The words of a "?" | `help-texts` files ([how-to-write-a-question-mark.md](how-to-write-a-question-mark.md)) |
| A warning (alert): its id, name, group, words with `{placeholders}`, limits, must fix or hint, on at first | `src/main/resources/configs/lists/warnings/` (one file per group, 2027-01-02), or an add-on's `resources/configs/lists/warnings.json` or `warnings/` ([its README](../../src/main/resources/configs/lists/README.md)); the server (`catalog.WarningList`) and the page (`core/lists.js`) read the same files |
| A simple warning's condition | a rule in the same entry, over named facts (more than, less than, is, is not, is missing, joined with all/any). Never a script or a formula |

## In code

| What | Why |
|---|---|
| Plain button and box labels: Save, Cancel, Add, Name | They belong to one window and change only with it |
| Icon drawings | They are drawings. A config names an icon (`"icon": "mic"`); the page draws it |
| Lists that are part of the drawing code: joints, shape points, the steps of a movement's sum, surface numbers the drawer was tuned to | Changing one without the code beside it breaks the picture, so the two stay together |
| A warning that needs more than a plain rule (measuring the compiled video, drawing the scene) | `"check": "code"`: the code is found by the warning's id and takes its words and limits from the list |
| Error messages for requests that failed | They belong to the request |
| Who may use an Auto-pilot tool: each group's default (allowed, ask me, never), the tools that always ask first, the owner's own choices | A text file can never allow something (2027-01-02): `api/ToolGroup`, `tools/AutopilotToolOffering`. A group's words are in its words file; the rule is here |
| A text an answer also uses, or whose words depend on a condition: the pictures-on-a-3D-thing line (`PicturesOn`), each tool's one-line summary in the chat, why a tool was held back over MCP | The same code builds the answer, so the words stay beside it, written once |
| What an entry does (read a value, save it, check it) | A config holds no code: it names an action by its id, and the page has a function for that id |

A list that is half and half is split: names, descriptions, order and plain values go in the config; the functions stay in code, found by the entry's `id`.

## How to add one

1. Write the entry in its config file, with a fixed `id`. Saved projects keep the id, so **never change or reuse it**; names may change.
2. The server reads config files once, at start, and says which file and field is wrong. The page gets lists once when it opens, not with every poll of `/api/state`.
3. The page draws whatever the list holds. It never checks for one entry by name; an id or icon it doesn't know is shown plainly, not as an error.
4. Escape every text from a config like any other text.
5. An add-on's lists stay in its own folder, so they go when it goes. Words needed while an add-on is missing (its name, who to ask) stay with the studio.
6. Say in the folder's README what the fields mean, and test that every entry is whole and its `id`s are all different.

## Keys

Built 2027-01-01. Every connection's key is in one owner-only file, `user-data/keys/keys.json`, through one core class, `connections.KeysFile`, that add-ons ask (`list`, `first`, `set`, `put`, `remove`, `moveIn`). One entry per connection, named by its owner (`autopilot/<provider>`, `online-models/<model>`); an entry may hold several keys. A key is never in a config file, the page, a log, an error, a backup or git. YouTube and Instagram sign-ins stay where they are.

## Shared lists

Built 2027-01-01 with the warnings. A list that the page and the server both need is one file in `configs/lists/<name>.json`, or (2027-01-02) a folder `configs/lists/<name>/` whose files are joined into one list in name order (the numbers in front set it). The server reads it at start (`config.Lists`, merged with the add-ons' files of the same name); the page gets every list once, in `GET /lists.js` (`window.LISTS`), before it draws. A rule that needs no drawing runs on the server only, and the page shows the server's answer, so the same warning is never worked out twice.

## Not moved yet

These are still in code from before this rule. Move one when you work on it, and compare before and after: nothing on the screen, and nothing sent to a model, may change.
- **Connections:** `CONN_GROUPS` (`core/dom.js`), `KIND_INFO` and `SITE_KIND_WHAT` (`connections/watermark-areas.js`), `LM_SECTION` (locally hosted models: it puts a renderer "in Video", while the server's `ModelRole` puts it under Renderers, so it waits for the owner's answer); the open APIs' text boxes in their search filters (a place to type, no choices); the library's inputs.
- **Menus and names:** the Library menu, the Branding, Concept and Video tabs, the Connections menu, the left menu, the settings menu and the names of Site Settings, the Home sections, the Workshop tools' tabs (their names sit with the code each one runs), the Catalog's tabs, `ADDON_INFO` (`core/addons.js`), `RAIL_GROUPS`, `SHORTCUTS`, the studio's own name, and "Ollama" where it is named.
- **Sound:** the beat patterns (`BeatPatterns`), the sfxr presets (`SfxrPresets`), the music moods' pictures and the instruments' icons (drawings, found by id).
- **3D:** the prop maker's materials (`P3P_MATERIALS`, a copy of the 3D player's list kept for the maker page), `BK_LOOKS`, `WB_CENTRES` and the other `ST3_*` and `WD_*` menus; the scene catalog Auto-pilot reads (`scene-catalog.json`, a copy that a test compares with the 3D scene maker's lists).
- **Auto-pilot:** the tags it refuses as "where it came from" (`AutopilotRouteTools`: a different set from the libraries' tags, so moving it would change what an agent may save); each tool's one-line summary in the chat and the MCP server's held-back reasons (built with conditions, see above); the fresh reader's instructions (`chat/AutopilotFreshReader`), which weren't on the owner's list.
