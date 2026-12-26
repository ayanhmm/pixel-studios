# Testing, documents and release

## By hand, the way the owner uses it
On a **scratch copy**, never his real data:
- Open each changed page from its real button. Click every new control, twice. Press Enter in every field. Open each pop-up a second time. Type odd values. Drag.
- Save, reload, go Back, open the address again.
- Light and dark; 1024 px and full width; Safari as well as Chrome for menus and hover.
- Look at pictures of every page before and after. Read the console: no errors.
- For anything that moves or sounds, look at frames one second apart and listen to it. A still picture hides most faults.
- With no data, with a lot of data, and with each add-on away.
- After a new setting: import, export, duplicate, the agents' guide and the user guide know it.

Say what you checked and what you didn't. "Tests pass" is not the same as "I used it".

## Automated tests
- In the backend's language, no libraries. Laid out like the code, with helpers and stand-in servers of our own.
- Kinds: unit tests; tests that call the running app from outside; page checks in a real browser; guards for layout, disk reads and limits.
- Every fix gets a test that **fails on the old code**. Every feature gets one when it is built.
- Known answers saved for big formats, so a refactor can prove nothing changed.
- Nothing public happens in a test: posting goes to a stand-in. Never real keys.
- Tests clean up after themselves; the disk filled once.

## Which tests to run
"Have I not told you not to run tests all the time? Only when we push to remote." (2026-12-24)
- While building: only the groups the change touches, from a **map of which test covers which code**, made by watching the tests run.
- The full suite: right before a push. GitHub runs it too, sooner or later in full.
- One heavy run at a time on a small computer. If tests fail under load, run the failing one alone before believing it.

## Speed
Before a big change note start-up time, memory and the time of a few pages. Compare after. More than about 10% slower needs a reason he accepts.

## Documents, in the same round as the change
| Document | For | Holds |
|---|---|---|
| `README.md` | Anyone | What it is, how to start, licence |
| `docs/guide/` | Users | One chapter per part, real pictures; shown inside the app |
| Agents' guide | Agents | See [ai-and-agents.md](ai-and-agents.md) |
| `docs/creation-context/` | Builders | Status, history with reasons, rules, features, pending, vocabulary |
| Folder READMEs | Builders | What is in this folder |
| `docs/research/` | Builders | What was looked into and what was decided |

- Short files about one thing, linked from one entry page, so nobody has to read everything.
- Dates are written out (2026-12-25), never "today".
- History keeps **why**, with the owner's words.
- Old names are marked "was", so old notes still make sense.
- Ideas go into three lists: next, later, turned down.

## Commits and pushes
- **Only when he says so**, for that work. In a long job, commit after each group of steps once its checks pass and he has agreed.
- A clear title, a list of what changed, what it means for old data. Straight to the main branch, no pull request for your own work.
- Before each: other sessions quiet, tests, then read the change for secrets, `user-data`, names and computer paths. The repository is public.
- Check that ignore rules don't hide real code. One once hid a package named `history`, and a fresh copy didn't build.
- After a push, look at the automatic checks if he asks.

## Reviewing
- Pull requests written elsewhere: read the whole change **and** what it touches, try it on a copy, post numbered findings, then fix or merge as he says. Recipe: [../pr-self-review.md](../pr-self-review.md). Its list of what must change with a feature (guide, how-tos, agents, permissions, MCP, import and export) is asked of your own work too, before a commit (2026-12-26).
- A review of the whole project: record that tests pass, split by area, check every finding in the code, report by severity, change nothing until he picks numbers.
- Once in a while review the look too: each page and pop-up against [ui-rules.md](ui-rules.md).

## Giving it to people
- One double-click starts it on a Mac and on Windows; it says clearly if Java or ffmpeg is missing.
- A version tag can build and check a ready zip without `user-data`.
- An open page notices a new version and offers Reload.
- Before restarting his running app, check nothing is building.
