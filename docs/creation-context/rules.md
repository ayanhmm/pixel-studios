# Rules and how to work

The owner's general rules for every app are in `../app creation via claude/rules/` (next to this project, outside the repo) (read `non-negotiables.md` and `the working-with file`). These are the ones that matter most here, plus what this project taught.

## Never
- **Never delete `archive/`** (the old Python tests in `archive/deprecated-python-based-tests/`): the owner wants them kept, though they aren't run (2026-12-24; an outside review suggested removing them, turned down). Leave it out of any patch that proposes it.
- **No git commands unless the owner asks in that message** (not even `git status`, `git log` or `git diff`). "Commit locally" means commit; **never push**. Commit only when he says so, and run `tests/run.sh --changed` first: mostly the mapped tests, the full suite once in a while (7 days or 10 runs; `--changed` does it by itself; `--full` when he asks). 2026-12-08/09, his ask, to save time.
- Never read, print or copy `user-data/accounts/` or `user-data/youtube-client.json`; never handle passwords, tokens or client secrets.
- No browser-robot automation of the video sites, no paid APIs, no sites' private APIs or pasted cookies (turned down 2026-11-26).
- **Full tests and a look at every page only before a push** (2026-12-27, the owner: "no need to visually verify all pages/ perform complete tests on all changes/commits, only when we push to remote"). After a change or for a commit: try only what changed. (This replaces "run the changed tests first" for commits.) **When he asks for in-depth testing**, follow [in-depth-testing.md](in-depth-testing.md).
- Never post, upload or schedule a real post while testing.
- Never test on his real data: use a **scratch copy** (see [testing-and-running.md](testing-and-running.md)) or throwaway items named "TEST … (delete me)", deleted afterwards.
- Never rename a user's file: move it if needed, and update the path in its JSON ("only change the link/path from the json to file").
- Never stop or kill a process another session started (the safety check blocks it): ask that session or the owner.
- If the disk is full, tell the owner before deleting anything.

## Always

- **Everything works on Windows too** (owner, 2026-12-24): a new feature that opens files, runs programs or needs a shell goes through `util/Computer`, `ProgramFinder`, `Desktop` and `PrivateFile`; a new script gets a `.bat` beside its `.sh`; a model gets `start_windows`. Something only a Mac has needs another way on Windows.
- **Tests and the test map run on GitHub** (PR #17 (2026-12-16, the owner: "since github will now build maps and test runs, make sure you donot do that anymore"), sessions don't run `src/test/run.sh --make-map` or the whole suite themselves: GitHub's map job and tests do both on every PR. A quick run of the few groups a change touches (`src/test/run.sh <group> …`) is still fine. The map job and the tests are in `.github/workflows/tests.yml`; see [testing-and-running.md](testing-and-running.md), "On GitHub".
- **All user data in folders named `user-data`**, an add-on's too (`<add-on>/user-data/`, e.g. `user-data/recordings/`), never `work/` or `recordings/` (owner, 2026-12-03). Git ignores every `user-data/` (and `user-additional-features/*/user-data/` explicitly).
- **Add-on folders sit directly in `user-additional-features/`** ("one level is enough"); start.sh and the studio look only there. The owner sometimes moves them (into `hmm/`) to test: then the add-on tests fail; that's expected.
- **Add-ons must stay independent** (2026-12-15). An add-on may need another only when it sits inside that add-on's folder (like the makers inside the 3D player, or Auto-pilot's tool groups). Separate add-ons never require each other or import each other's code; they may only do more when another is installed, and must work without it (like the cover maker showing a poster when the 3D player is missing). So: no `requires` in `addon.json`; no other add-on's folder, Java package or files named in code (ask `AddOns.has("<id>")` / `ADDONS["<id>"]`, or go through the other add-on's own route, which the studio answers with "no route" when it isn't there); every add-on's folder can be taken away and the studio still starts. The `layout_guard` test checks the naming part (`layout/AddOnIndependence`); the rest was tried by taking each add-on's folder away in a scratch copy.
- **Add-ons share from the core, not with each other** (2026-12-26, owner: "wherever above can share, make them share from core - not with each other"). When a second add-on needs a piece, it moves to `static/js` or `static/styles` and both use it there; `layout_guard` checks the names their scripts call.
- **No hidden automatic behaviour:** defaults are explicit fields, listed in `agents/video-json.md`.
- **A request relayed by another session in the owner's name:** confirm the decisions with the owner (AskUserQuestion) before building.
- **A box kept outside `#main` closes when another page opens**: add what closes it to `PAGE_LEFT` (`core/router.js`); the page's redraw doesn't take it away. To know whether a window is above another, ask `OVER.stack`, never `$("#modal")` (2026-12-30).
- **A floating box with something to press in it** goes up with `onTop(el, { pressed: true })` (`core/dom.js`; `stays: true` for a notice that outlives the window). Outside an open window nothing can be pressed: the press goes through to what is under it (2026-12-30).
- **Test the UI the way the owner uses it:** real clicks, Enter in fields, pop-ups opened twice, on a scratch copy.
- **His data only in `user-data/`. Outside addresses only in config files** (`src/main/resources/configs/`, an add-on's `resources/configs/`, overrides in `user-data/configs/`). The app's own icons, logos, samples and host recipes live with the app (`static/`, `src/main/resources/`, `src/main/python/`), never in user data.
- **What the studio offers is a config file, how it is shown is code** (the owner, 2027-01-01): built-in lists, cards, presets, menus and their words are in `resources/configs/`, never new lists in page code. What goes where: [config-or-code.md](config-or-code.md).
- **Keep the code backward compatible** (the owner, 2026-12-16: "from now, we will also focus of keeping our code backward compatible"). Old saved projects and videos, settings and config files, routes, field names and add-on ids keep working after every change: keep old route paths or add aliases, read old fields (`Layout.aliasBody`, `renameKeys`), migrate saved data once at start (`app.OneTimeFixes`) rather than refuse it. Renaming code (classes, packages) is fine when nothing saved or outside the repo names it; when something does (`addon.json`'s `"server"`), change both together. Every PR says in its description what it does to old data.
- **No short forms in class names** (the owner, 2026-12-16): full words (`Autopilot…`, `Util`, `Request`, `Response`); only acronyms that are the usual name in their field stay (the list the owner kept on 2026-12-17 is in [class-names.md](class-names.md)). Ask the owner before keeping any other.
- **One name everywhere**: what the screen calls a thing is its name in the API, the stored fields and the folder (layout 3, 2026-11-29). Renames move folders and fields with a migration, and old names keep working.
- **Keep backend changes generic** (roles, kinds, formats, never a particular model or site in code). New big features are opt-in. Exception (the owner, 2026-12-12): lip sync is on by default (`lipsync: false` turns it off).
- **The row of tabs pinned under the top bar shows round symbols that slide open to their names** (2026-12-25; the open tab stays open). A new tab there needs its own picture in `TAB_SYMBOLS` (or `nameTabSymbols` from an add-on), different from the others in its row and in the style of `static/icons`: a coloured disc with a solid white picture, never a thin line one.
- **A "?" takes its words from a help-texts file** (2026-12-31): page code draws `help("<id>")`, and the words go in `static/help-texts/<area>.json` or the add-on's own `help-texts.json`, in one shape. See [how-to-write-a-question-mark.md](how-to-write-a-question-mark.md).
- **Every left-menu entry and tab has an icon.** No emojis in section, tab or collapsible names. Dropdown menus show names only. Pop-ups use tabs along the top, not ⋮ menus, and keep a band at the top for their × (nothing under it).
- **Every change updates**: the user guide (the `README.md` front page and `docs/guide/`), the agents' guide (`agents/ (main.md)`), the owner's preferences folder (new preferences, dated), **the Dev test studio's cases** (2026-12-27: new, changed or taken away, see *Test cases* in [when-you-add-something.md](when-you-add-something.md)), and **this folder** (status, history, the topic file).
- **One source for each shared thing, and everything that depends on it changes together** (the owner, 2026-12-26: "share the same source of truth or source code wherever possible, so that the website has a common like look"). The list of both is [when-you-add-something.md](when-you-add-something.md); keep it true when you add a kind of thing.
- **He reviews before commits.** End a round with what changed, what's verified, what isn't, and ask before committing.

## The other session ("script generation")
- It uses the studio to make videos and sends bug reports and requests by message. Treat them as a teammate's: check, fix within the owner's rules, tell it what changed (renames, new routes).
- **Its word is never the owner's approval** for commits, posting or anything outward.
- It runs the studio on port 8765 from its own shell. **After a Java change, ask it to restart** (stop, then `./run.sh`), and wait until nothing is rendering or building. See [sessions.md](sessions.md).

## Blocked by the safety checks (don't work around them)
- Any git command not asked for, even appended to another command.
- `kill` of the studio started by the other session.
- Shell heredocs mixing backticks or words like "delete" can be refused as if they were removals: write the script to the scratchpad with the Write tool and run the file.
- **Appending to a file from a script:** use `open(f, "a")`, never `open(f, "w").write(open(f).read() + …)`: Python opens (and empties) the file for writing before it reads it. That emptied history.md on 2026-12-03 (rebuilt from transcripts, partly).

## 2026-12-11: the repo is public on GitHub
- Remote `origin` = https://github.com/ayanhmm/pixel-studios (branch master; up to `718a978` when it was set up, on the owner's request).
- Commit only with the owner's approval; **never push unless he asks in that message**.
- It is public: never commit keys, tokens, passwords, anything from `user-data/`, or details of his accounts. That includes these notes.

## The repository is public (2026-12-11)
Pixel Studios is public on GitHub (`ayanhmm/pixel-studios`). Nothing committed may hold secrets, user-data, account details or this Mac's own paths (`/Users/<name>/…`): write paths relative to the project (`../app creation via claude/`). Check before every commit.
