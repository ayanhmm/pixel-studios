# How a pull request is reviewed (self-review)

The recipe used for the 2026-12-15 reviews of PRs #1 to #10. Follow it for any PR, merged or open. A review is a numbered list of changes required, each checked in the code; it changes no code unless the owner says "fix them".

Work committed straight to `master` without a pull request goes through sections 2 and 3 as well, before the commit (2026-12-26).

## 1. Read first
- `rules.md` (the owner's rules), `architecture.md` (layers and files), `status.md` and the dated rows of `history.md` and `features.md` for the PR's topic. The PR's own description lists its claims: check every one.
- Fetch the PR's diff (`https://patch-diff.githubusercontent.com/raw/<owner>/<repo>/pull/<n>.diff`) and its description (`https://api.github.com/repos/<owner>/<repo>/pulls/<n>`). Read the whole diff, then the surrounding code, callers and other add-ons, not just the changed lines. Compare against the current `master`: it may already hold later changes.
- Merged PRs: the real folder equals `master`, so review it there. Open PRs: review the diff against `master` and name the files and hunks that will conflict.

## 2. What to check
- **Correctness:** edge cases (empty, odd, Hindi/Devanagari text, very long input, missing files), races and locks, threads and interrupts, off-by-one timing, errors shown to the user, status codes and messages.
- **Regressions:** what the changed code's callers, other add-ons, the 2D and 3D renderers, imports, exports and old saved videos now do. A changed default changes every saved video: say so.
- **Security:** paths and traversal, downloads (redirects, private and non-public addresses, size limits), key and token files owner-only from creation, input validation.
- **Rules** (enforced by the `layout_guard` test): layers web → api → service → dao → store; package = folder; a README in each code folder; files at most 500 lines; no two features using each other; **add-ons stay independent** (see `rules.md`): one never requires or imports another's code, folder or ids, and works when another is absent; **what two add-ons need lives in the core** (section 3); user data only in `user-data` folders; config in `resources/configs`; no personal names, accounts or absolute `/Users/` paths in a public repo.
- **Tests:** each fix has a test that fails on the old code (say when it is a race that can't be tested); new test files get into the test map (`src/test/test-map/`) through GitHub's map job on the PR: don't rebuild it or run the whole suite yourself (the owner, 2026-12-16); GitHub's run on the PR is the test run. A quick run of the PR's own groups is fine. Later pushes rerun only the groups that failed plus what the push changed (2026-12-17); there is no full run before merging: only PRs whose number is a multiple of 5 run the whole suite (see `testing-and-running.md`, "On GitHub").
- **Test cases** (2026-12-27): a fault that was seen on the screen has a case in the Dev test studio; cases that name something renamed, moved or taken away were changed too; the ones touched were followed on a scratch copy.
- **What had to change with it:** docs, test cases, how-tos, Auto-pilot, MCP, packs, import and export (section 4). Something forgotten there is a finding like any other.
- **Verify every finding** in the code before reporting it; drop the ones that don't survive. Do not run tests the owner said are already done.

## 3. Shared code (2026-12-26, the owner: "make them share from core - not with each other")
Look at every new page, window, list, row of settings and helper, and ask:
- **Does it exist already?** Search the table "The one place each shared thing lives" in [when-you-add-something.md](when-you-add-something.md). An add-on's page in the Workshop is `workshopPage`; its cards `madeCard`; a Catalog page's heading `pageHead`; sliders and choices `settingRows` and `heldValues`; an open library's search `sourceSearch`. A hand-written copy is a finding. If the shared piece almost fits, it gets an option.
- **Is it now needed twice?** Then it moves to `static/js` or `static/styles`, both use it there, and it gets a row in that table. A maker inside another add-on may use that add-on's own pieces.
- **Is its name free?** All page scripts share one set of names, and the later one silently wins. `layout_guard` fails on two alike, and on an add-on calling a function only another add-on has.
- **Was something renamed or moved?** Search code, tests and docs for the old name, and check who defines each match: another file may mean a different function.
- **Which pages load without the rest of the studio?** `3d player/page/look.html` lists its own scripts, and tests in node load single files. A script of theirs that starts using a core piece needs that core file listed there too.
- **Sizes, corners and colours** are names from `themes-and-basics.css`, never numbers.

## 4. What had to change with it
[when-you-add-something.md](when-you-add-something.md) says how, row by row. Here is what the reviewer asks. **Bold = a test fails by itself**; look hardest at the rest. For each line write "done", "not needed, because…" or a finding.

| Ask | Where to look |
|---|---|
| Can the user read how to use it? | `docs/guide/`, its *How to* steps, its pictures; the page's "?" (`help(…)`, `page-help.js`) |
| Do the studio's own how-tos still tell the truth? | Concepts → User's instructions → Guides lives in the owner's data, so it isn't in the PR: name the guide that needs new words and let the owner change it |
| Do agents know what they can now do, and what they can't? | `user-additional-features/agent autopilot/agents/` (`main.md`, `api.md` for a route, `video-json.md` for a field, `media.md`, `rules.md`) |
| Can Auto-pilot do what the page can? | a tool folder under `user-accessible-functionalities/`, **its switch in `feature-flags.json`**, its description; `AutopilotAddOnNeeds` when it works through an add-on |
| Is its permission right? | `ToolGroup.java`: Ask me for what deletes, costs or changes rules, Never for posting; **named in `docs/guide/06`**, **expected in `AutopilotTests`** |
| Should an assistant over MCP get it? | `McpData.READ_GROUPS` and `EDIT_GROUPS`, and the list in guide 06. Not what builds, deletes or changes rules. Work only a page can do runs over MCP too (`PageJobKind.ask`): test one of them there |
| Do workflows offer it? | they read the groups from the server: look at one step's list |
| Work only a page can do? | **`PageJobKind` in Java and the same id in `JOBS`** |
| A new choice in a 3D maker? | its catalog file, which is all Auto-pilot reads |
| Can a studio pack hold it? | `SPK_KINDS`, `SPK_ORDER`, `KINDS` in `StudioPacksRoutes.java` |
| Does a new field or setting survive? | import, export, duplicate, backup, Recently deleted, undo; old files still open; [data-and-names.md](data-and-names.md) |
| Can it be found? | `WORKSHOP` (`workshop-menu.js`), ⌘K, the page's title, `ADDON_INFO` |
| Do the Dev test studio's cases still fit? | Search `user-additional-features/dev test studio/test-cases/` for each page, button and tab the change touches: new cases for new things, new words in the steps, *What you should see* after a wanted change, none left for what is gone. The rows are in [when-you-add-something.md](when-you-add-something.md), *Test cases* |
| Do the builders' notes know? | [status.md](status.md), [history.md](history.md) (why), [features.md](features.md), [architecture.md](architecture.md), [pending.md](pending.md), [owner-vocabulary.md](owner-vocabulary.md), **a README in each folder** and the files it lists; [creating-a-website/](creating-a-website/README.md) for a general lesson; [rules.md](rules.md) for a new rule of the owner |
| Does it need a restart? | a changed `addon.json` or Java file does; say so in the description |
| Borrowed code, pictures or sounds? | `NOTICE` and credit on screen |

A change that only moves code still answers every line. Most answers are then "not needed, because nothing the user or an agent sees changed", and that sentence belongs in the description.

## 5. How to run it
- Parallel readers, one per PR or per theme, read-only, each told the rules above, the diff path and to report under a word limit. A fresh reader is not anchored on the author's own view.
- Merged PRs the owner wants checked "on the UI": a throwaway studio on a scratch copy without `user-data` (see `testing-and-running.md`), never the live studio on port 8765.

## 6. The report
A numbered list per PR: severity (high, medium, low), `file:line` (say whether in the PR's version or on `master`), what is wrong, a failure scenario, the fix. Add the answers of section 4 that are not "done". Split into **must change before merging** and **nice to have**; say plainly when a PR is fine. Name the PRs reviewed and whether each was merged or open.

## 7. Posting
Post each PR's findings as one comment on that PR (the owner asks for this). With no `gh` or token, use the browser: open the PR, fill the comment box, press Comment, and confirm through the public API (`/repos/<owner>/<repo>/issues/<n>/comments`). Write "the owner", not a name, in comments and docs. Never post secrets, local paths or user data.
