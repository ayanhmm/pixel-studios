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
