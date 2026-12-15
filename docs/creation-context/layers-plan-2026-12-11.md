# Layered layout plan (2026-12-11, approved)

The owner: "commit current codes and then yes, start all". These ideas come from discussing his reference School-Management-App (~/Downloads/Vs Code/School-Management-App/School-Management-App) and Spring Boot's layers, built with no libraries. Behaviour must not change at any step.

Target shape: `web` (routes) → `<package>.api` (interfaces + DTO records) → services (interface + impl) → DAOs → `store`. `util`, `config`, `http` sit at the bottom and import nothing above them.

## Steps, in order

0. **Commit** the package regrouping and the layout fixes (already live, 161/161) before starting.
12. **Layout guard test (first).** A test group that fails when: a two-way package pair appears (the 2 known ones are allowed until step 3 removes them, then none); a file's package doesn't match its folder; util/config/http import a higher package; a `*.api` package imports anything but util/http; a live file passes 500 lines.
1. **`web` package.** Move the 9 route classes (app: Bin, Project, Reel, Studio; catalog: Media, Movement, Variant; connections: Site; templates: Template) into `pixelstudios.web`. Routes stay thin: read the request, call inside, reply. Add-ons keep their own routes.
2. **One request executor** in `web`. Every request goes through it: logging, timing, one error-reply format, and a hook for the validators.
3. **`api` sub-package per package**, each owned by the package it describes (never one central api package). Removes catalog↔ai and voices↔videos; `app.Main` wires the implementations.
4. **DTO records at the edges.** What crosses `api` interfaces, and fixed request shapes. Project, scene and card data stay maps.
5. **Validation.** One validator per DTO, in each package's `validation` sub-package. Gather the checks now spread over ProjectChecks, SceneElementFields, TemplateLayerChecks and inside routes.
6. **Services as interface + impl.** Replace static entry points with services wired by hand in `app.Main` (no reflection, no library), so tests can swap in fakes. Do it package by package; static helpers that are pure functions can stay static.
7. **DAOs** per saved thing: projects, reels/videos, cards, templates, guides (and others found on the way). The 100+ direct `Store.*` path calls go behind them; only DAOs know folder layouts.
10. **Test layout.** `src/test/java/pixelstudios/web/` for today's API tests (one per route class); `src/test/java/testsupport/` for runner, helpers, stand-ins and test map; each add-on's tests in its own folder (next to `server/`). run.sh/tests runner, --changed and the map follow. `tests/deprecated-python-based/` stays as it is.
11. **Unit tests** mirroring `src/main` for the new DAOs, validators and services: fast, no studio started.
8. **Field-name constants.** Name the ~1,900 literal map keys once per area (constants next to the DTOs).
9. **Typed settings readers.** One small reader per settings file, typed with defaults. Outside addresses stay in settings.txt.
13. **Notes.** Record the layout in the app-creation preferences folder and the organise-codebase skill, so every new app starts this way; update the handover.

## Added 2026-12-11 (owner: "also add readme files to all packages/subpackages explaining what each does plus, do the above and the before mentioned changed for addon cadebases as well")

14. **A README in every package and sub-package**, core and add-ons, main and test code. Each says: what the package does (in plain words), its main classes in one line each, what it may depend on and what depends on it, and where its tests are. Existing READMEs are rewritten to this shape where they don't already say it. The guard test (12) also fails on a Java package folder with no README.
15. **Add-ons get the same treatment**, every one with server code (film editor, agent autopilot and its tool groups, voice studio, publishing with Instagram/YouTube, open apis and each api's functionalities, 3d player and its features, drawing desk, cover maker, watermarks…), scaled to its size:
    - inside each add-on's package: `web` (its routes, thin), `api` (interfaces + DTO records it offers or needs), `validation`, services (interface + impl), DAOs for what it saves in its own user-data;
    - an add-on talks to the core only through the core's `api` packages and the interfaces in `pixelstudios.addons`, never another add-on's internals;
    - its tests in its own `test/` folder next to `server/`, laid out like its packages, with unit tests for its DAOs, validators and services;
    - field-name constants and typed settings readers where it has its own keys and settings;
    - the guard test covers add-ons too (package = folder, no two-way pairs, no add-on importing another add-on's internals, README per package, file sizes).
    Small add-ons (one or two classes) get only what makes sense; no empty layers for show.

## Approved 2026-12-11, after steps 6–7b, 8–9, 13–15 finish

The owner: "add all waiting items after the approved steps finish"; packages: "Keep feature first".

16. **Feature first stays.** No layer-first move. The feature READMEs make the shape obvious (api/ service/ validation/ in every feature, shared web, http, store/dao, util, config).
17. **Rate-limit check** in RequestExecutor: requests per caller per minute, with a lower limit for heavy work (video builds, AI generation, background removal). Limits in settings, set very high for local use so nothing changes today. Tested with a low limit on a scratch copy.
18. **Guard rule: each feature owns its data.** A feature uses only its own DAOs; other features ask through its `api`. Fix the existing breaks first (e.g. CatalogDao used by videos/voices code like Videos, VoiceEffects, Extras, Story; VideoDao used by Images, Model), then the guard enforces it. Add-ons included: an add-on's DAOs are its own.
19. **Guard rule: no shared changing state between features.** No public static mutable collections or fields reached from another package (e.g. `instructions/Styles.java` `public static final Map ALL`); hide them behind methods returning read-only views or copies. Then the guard enforces it.
20. **Notes:** record "modular monolith, microservice-ready" and these rules in the preferences folder and organise-codebase skill.

Same checks per batch, commit per group (16–17, then 18–19, then 20).

## Approved 2026-12-11: all tests under src/test, split frontend/backend

The owner: "move the entire pixel studios/tests into sub folders according to usage, frontend ones into frontend backend ones in backend folder; python-depricated folder into src/test, etc". Done right after 13–15, before 16–20, as its own commit.

21. Target, changed 2026-12-11 (owner: "Yes, change it"): the top-level `tests/` folder goes away.
```
src/test/
  README.md, run.sh          what is where, how to run (was tests/run.sh)
  java/pixelstudios/...      backend API and unit tests (standard Java layout, unchanged place)
  java/testsupport/...       runner, helpers, stand-ins, unit groups (unchanged place)
  resources/                 expected results and files fed in (was tests/data)
  frontend/selftest/         the page checks (was static/selftest/)
  test-map/                  test-map*.json, test-trace* (generated; its README says so)
archive/deprecated-python-based-tests/   the old Python tests, contents unchanged, never run, never deleted (was tests/deprecated-python-based)
```
- Why not `src/test/backend/java`: Maven, Gradle and IDEs expect `src/test/java`; keeping it leaves the door open for a build tool if the app is hosted later. Why the archive is outside `src/`: retired code shouldn't sit with live code (searches, reviews, size checks).
- Add-ons: `<add-on>/test/java/...` for backend, `<add-on>/test/resources/` for data, `<add-on>/test/frontend/...` for page/JS tests (e.g. 3d player's `p3_plan.js`).
- Catch: the page loads its checks from `/selftest/index.js` when opened with `?selftest=1`. After the move the studio must still serve them at that address (only in that mode is fine), or the page_checks group breaks. Prove page_checks passes.
- run.sh's compile lists, the test map paths, the --changed picker, the guard (archive/ excluded from size checks), READMEs and handover all follow; update every doc and script that names tests/run.sh. Same test counts before and after.

## Approved 2026-12-11: settings.txt split into JSON configs (step 22, after step 21, its own commit)

The owner: "can we have settings.txt broken into multiple files and saved in src/main/resources similar to how we had in school management app and then they can be read via a config reader"; then one JSON per website ("Yes, add it").

22. Layout:
```
src/main/resources/configs/
  README.md                         what each folder is, how to edit, restart after changing
  server/server.json                host, port
  sites/README.md                   the fields, what each means, how order works
  sites/<category>/<id>.json        one file per built-in site; categories: video, image, audio, removal,
                                    video-removal, scoring, caption, clipping, render (80 sites today)
<add-on>/resources/configs/...      each add-on's own (replaces its settings.txt, 15 of them), same shapes
user-data/configs/...               optional overrides: a file with the same path wins over the shipped one
```
- Site fields: id, name, url, description, notes, plan, freePlan, domains, order; where it applies testUrl, testBody, status, checkedOn. The `#` comments in settings.txt move into the READMEs or a site's notes.
- The same Site record, validator and DAO serve built-in sites and the user's own sites (user-data/connections/sites/), which already use this shape: one reading path, not two.
- `config` package like School-Management-App: ConfigRegistry (loads each file once at startup, typed lookup by key), one small typed reader per kind, clear errors naming the file and field. Add-ons register their own files, so removing an add-on removes its addresses.
- Proof: the Connections catalog lists exactly the same sites, in the same order, with the same fields before and after (compare the API output on a scratch copy); every add-on's open APIs answer their Test the same way.
- Rule change: "outside addresses live only in settings.txt files" becomes "only in config files under resources/configs (or user-data/configs overrides)". Update the preferences folder, the organise-codebase skill, memory and handover.
- settings.txt and the add-ons' settings.txt are removed once nothing reads them (moved to the Trash, recoverable).
- **defaults/ folded in** (owner: "yes, fold it in, src/main/python/model-hosts/ looks a good path"); the top-level defaults/ folder goes away:
  - `site-limits.json` and `watermarks.json` become fields of each site's own file (`limits`, `watermarks`), keyed by the same site id.
  - `render-options.json` -> `src/main/resources/configs/options/` (languages, voices…).
  - `library.json` and `projects/` (the examples copied in on first start) -> `src/main/resources/seed/`; first-start behaviour unchanged (examples added once, deleting them doesn't bring them back).
  - `local-model-hosts/` (Python programs) -> `src/main/python/model-hosts/<name>/`, with a README; drop the generated `__pycache__`. Whatever starts them (paths in code and in each pixel-host.json) follows.
  - `local-model-samples/` (inputs for the model Test buttons) -> `src/test/resources/model-samples/`, or next to the hosts if the running studio reads them at Test time (keep the Test buttons working).
  - Proof: Catalog limits, watermark areas and trims, the example projects and library items on a fresh studio, the option lists, and every local model's Test button behave exactly as before (scratch copy).
- **templates/ folded in** (owner: "Yes, add it"); the top-level templates/ folder goes away:
  - `src/main/resources/templates/blocks/<kind>/<id>.json`: one file per built-in block (64 today, 10 kinds), the same shape as the owner's own blocks in user-data/templates/blocks/<kind>/<id>.json.
  - `src/main/resources/templates/templates/<id>.json`: one file per built-in template (7 today), the same shape as the owner's in user-data/templates/templates/<id>.json.
  - The kinds list (now `kinds` in blocks.json) -> `src/main/resources/templates/kinds.json`; the `_note` texts -> a README explaining kinds, fields and order (an `order` field keeps today's order).
  - One reader for built-ins and the owner's (TemplateDao), built-ins read once at startup as today.
  - Proof: the Templates page/API lists the same 7 templates and 64 blocks in the same order with the same fields, and a scene built from each template renders the same (scratch copy).

## Approved 2026-12-11: speed, memory and disk-read checks (owner: "yes, add the check")

Baseline taken now (before 21, 22, 16–20) on a scratch copy of the current code, and again at the end on the same machine and data:
- memory after startup and after a fixed set of typical requests (opening a project, the videos list, the catalog, a template, the connections page); startup time; time of each of those requests (median of several); a full test run's time; the number of compiled classes.
- **Disk reads per request:** add a small read counter in `store` (counts calls of the store's file-reading functions; visible to the tests only), and a test group that runs the same typical requests and records how many files each one reads. Today's counts are saved as the expected numbers; any later step that makes a request read more files fails the test.
- Rules that keep the in-memory design: projects, reels, sites, ideas, layout and watermarks stay loaded in memory at startup (Store's maps) and reads come from memory; DAOs never read from disk per call except at startup, an explicit reload, or for data that is read from disk today too. Step 19 hides Store's public maps behind methods that return **read-only views, never copies**.
- Anything that grows more than a little (memory over ~10%, a typical request noticeably slower, more disk reads) is fixed before the plan is called done. Report the before/after table.

## Approved 2026-12-11: docs/ folder (step 23, last of the file moves, its own commit)

The owner: "yes move it to, docs/research/ and also do that with creation-context - ig we can commit them to git aswell, that will be fine".

23. Do it after 22 and before 16–20 (this file moves with it, so write nothing new into user-data/creation-context once it starts):
- `research/` -> `docs/research/`, with a README listing each note, its date and what it decided.
- `user-data/creation-context/` -> `docs/creation-context/` (whole folder, unchanged contents), now saved in git. Checked 2026-12-11 for keys, tokens and passwords: none found; check again just before committing, and keep the rule that no secrets ever go into these notes.
- Update every reference to the old paths (grep for "creation-context" and "research/"): Pixel Studios READMEs, the agent autopilot add-on's agents/ docs (data-layout.md, main.md), the app-creation preferences folder (projects/pixel-studios/README.md and decisions.md, rules/the working-with file, pending-ideas.md), the organise-codebase and code-review skills if they name it. The supervising session updates its own memory and tells the other sessions.
- `docs/README.md`: what is in docs/ (handover first, then research).
- The rule "handover lives in user-data/creation-context" becomes "handover lives in docs/creation-context, in git".

## Discussed earlier (now approved above)

The owner (2026-12-11): "i am creating the website based on future expansion in mind - donot make any new changes yet once we have discussed everything and i give a green light - let the existing changes being made move forward tho".

- Keep feature-first packages (recommended) vs switch to layer-first like School-Management-App: undecided.
- A rate-limit check at the request door (RequestExecutor), very high for local use, ready for hosting.
- Microservice-ready guard rules: each feature owns its data (no feature reads another's files or DAOs, only its api); no shared changing state between features.
- Design stance: modular monolith, microservice-ready; no actual splitting now.

## Not doing

Spring Boot, Maven or any library; one central api package; turning all project data into fixed classes; the reference project's gRPC/microservice proxy.

## Each batch

-Werror compile, the full Java suite on scratch copies (never the live studio or its data), all 52 add-ons load, the size script, the guard test. Other sessions paused during steps 1–7 and 10. Live restart by the script session at the end (or when a batch must be seen live). Commits only when the owner asks.
