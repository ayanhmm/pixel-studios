# How the code is organised

The owner reads the code. Folders must explain themselves, files must be short.

## Project folders
```
run.sh  run.bat  start.command  start.bat     one command builds and starts
src/main/java/<app>/...                       backend, a package per feature
src/main/resources/configs/                   addresses, limits, flags: one small JSON per thing
src/main/resources/{seed,templates}/          examples and built-in content
src/main/<language>/                          helper programs
src/test/{java,frontend,resources,windows}/   tests, laid out like the code
static/{index.html,js/<area>,styles/<use>,icons}/   the pages
user-additional-features/<add-on>/            optional parts (add-ons.md)
docs/{guide,creation-context,research}/       for users, for builders, notes
user-data/                                    the user's; git-ignored
archive/                                      retired things, never run, never deleted
```

## Files and names
- Aim for **under 300 lines, never over 500**. Very long lines count too. Split by job into named helper classes.
- Full words in class names (`AutopilotRoutes`, not `ApRoutes`). Keep only acronyms everyone in that field uses, and ask before adding one.
- Every folder of code has a short README: what it does, its classes, what it depends on, who uses it, its tests.
- Comments say **why**, and give the date and reason for a rule the owner set.
- Before adding a helper, search for one. Before naming it, check the name is free.

## Backend: features first, the same layers inside
```
web/        every route, thin, behind one RequestExecutor
<feature>/api         interfaces and request records
<feature>/service     what they do
<feature>/validation  checks of requests
store/dao             every storage path
config, util, http    shared, import nothing above them
app/                  starts it and connects the parts
```
- Direction is one way: `web` → `api` → `service` → `dao`. No two features use each other. Where a lower one needs a higher one, it owns the interface and `app` connects them.
- He weighed one shared `api` package against one per feature and chose **"Keep feature first"** (2026-12-10).
- Each feature owns its data; others ask through its `api`. No public state that others can change.
- When a page is renamed, give its routes the new name too and keep the old ones working, marked as old.
- Field names are constants. Settings are read by typed readers with defaults.
- Make a service at its first request, not at start-up.
- A built-in logger with a level setting; the same lines go to a file in `user-data/logs/`.

## Ready to grow, without paying for it now
The owner builds "based on future expansion in mind" (2026-12-10). So: a **modular monolith**. One program, but a feature could be moved out, hosted or put behind a sign-in later, because there is one request door, features sit behind interfaces, and storage sits behind DAOs. Don't add a framework, a message queue or services before they are needed.

## Settings outside the code
- "so, can we have settings.txt broken into multiple files and saved in src/main/resources" (2026-12-10): **one JSON per thing, in a folder per kind**, for example one file per website with its name, description, notes, limits and links.
- A config reader loads them once at start and names the file and field in any error.
- The user's override is a file with the same path in `user-data/configs/`.
- Outside addresses appear only there. A new website, provider or model is a new file, not new code.
- An add-on keeps its own configs in its own folder.

## Pages
- Plain scripts by area (`core`, `ui`, `nav`, `pages`, `dialogs`, `settings`, `<feature>`), loaded in order.
- **One source for each repeated piece.** Copy these ideas:

| Piece | Here |
|---|---|
| `?` help | `static/js/ui/help-button.js` |
| Pop-up | `static/js/dialogs/modal.js` |
| Requests, toasts | `static/js/core/dom.js` |
| Error box with Copy | `static/js/ui/alerts.js` |
| Pickers | `static/js/dialogs/pickers.js` |
| Filters and Sort | `static/js/ui/filters-menu.js` |
| Text sizes, corners, colours | `static/styles/shell/themes-and-basics.css` (names, never numbers) |
| A drop-down's choices | `optionList` in `static/js/core/dom.js` |
| Tabs | `tabBar`, `linkTabs` in `static/js/pages/guides.js` |
| The bar over a list of cards | `static/js/ui/searched-list.js` (a page's list), `workshop-cards.js` (a Workshop Overview) |
| A tool's page, its cards, a Catalog page's heading | `static/js/ui/workshop-page.js` |
| Rows of sliders, choices and colours, values held to what is allowed | `static/js/ui/setting-rows.js` |
| Small parts of a maker's window | `static/js/ui/maker-parts.js` |
| Contents of cards | `static/js/ui/card-contents.js` |
| Long lists in pages | `static/js/ui/long-lists.js` |
| Line icons | `static/js/ui/line-icons.js` |
| Tabs as symbols | `static/js/ui/tab-symbols.js` |
| Address of filters and pop-ups | `static/js/ui/url-state.js`, `popup-urls.js` |
| Settings and shortcuts | `static/js/settings/site-settings.js`, `keymap.js` |
| Add-on hooks | `static/js/core/addons.js` |

- If one editor appears in two places, build it once with a mode. Two copies of the template editor "went off sync" and had to be merged.
- One `[hidden]` rule for the whole app (`static/styles/shell/themes-and-basics.css`). A second one in another style sheet broke search boxes twice.
- Styles in folders by use, colours only through variables.

## Guards that keep it this way
A test (`src/test/java/pixelstudios/web/basics/LayoutGuardTests.java`) fails when:
- a file is too long, a package has no README, or a layer calls upwards;
- two features import each other, or one add-on names another;
- shared state can be changed from outside;
- one add-on calls another's function (2026-12-26: what two add-ons need moves to the core), or two scripts use one name for different things;
- someone writes a second copy of a shared piece, or a second `[hidden]` rule.

Another counts disk reads per request. Add a guard whenever the owner has to correct the same thing twice.

## Restructuring an existing app
Measure, write a plan with the new home of each file, get approval, move in batches with tests after each, write the READMEs, then compare behaviour and speed with the baseline. The step-by-step recipe is the `organise-codebase` skill in the owner's preferences folder.
