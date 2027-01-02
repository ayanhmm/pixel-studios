# Pixel Studios: creation context (handover)

**Start here.** This folder is the handover for anyone (a new Claude chat, an agent, or the owner) picking up work on **Pixel Studios**: what was built, why, how it fits together, the rules, and where it stands. Read this page, then open **only** the file for the part you'll touch.

**What Pixel Studios is:** a local website that runs only on the owner's Mac (<http://pixelstudios.localhost:8765>). It brings free AI video sites into one place: write a video (script, scenes), make each scene on a site by hand or on the Mac itself (voices, a renderer), and the studio picks up each download, crops the site's watermark, joins the scenes with voices, music, captions and watermarks (**Compile**), and posts to Instagram Reels and YouTube through their official APIs. It's **not part of Dream of Power** (owner's story); only the Mac is shared. Started 2026-11-26.

**Where things are:**
- Code: this repository (`Pixel Studios/`; public on GitHub as `ayanhmm/pixel-studios` since 2026-12-11; commits only when the owner says "commit", pushes only when he asks).
- The user guide: `README.md` (a short front page) and `docs/guide/` (one file per part) in that folder; the app shows them joined under ⚙ ▾ → How to use. The agents' guide and full API: `user-additional-features/agent autopilot/agents/` (main.md). **Don't repeat them here**: this folder says why and how it fits; they say how to use it.
- The owner's taste and rules for every app: `../app creation via claude/` (next to this project, outside the repo) (the skill the owner's app-preferences skill points to it); its `projects/pixel-studios/` has the developer's notes this folder grew from.
- **Add-ons** (2026-12-03): optional tools in `Pixel Studios/user-additional-features/<folder>/` (the 🎙 voice studio, the 🎨 drawing desk, the 🧊 3D player and the 🧍 3D characters), each with its own README, `start.sh` (runs it on its own) and `user-standalone-launch-instructions.md` (short launch steps for people); see [architecture.md](architecture.md) and [features.md](features.md).
- This folder is `docs/creation-context/`, saved in git since 2026-12-11 (before that it was in `user-data/`). The app never reads it. Never put keys, tokens or passwords in it.

## Read only what you need

| File | Read it when… |
|---|---|
| [status.md](status.md) | **Always, first.** Where it stands now: last commit, what's uncommitted, what's live, open threads. |
| [rules.md](rules.md) | **Always, before changing anything.** the owner's rules, how to work with him and with the other session, actions that are blocked. |
| [test-cases-from-past-issues.md](test-cases-from-past-issues.md) | Which past faults have a test case in the Dev test studio, and which don't, with the reason (2026-12-27). |
| **[when-you-add-something.md](when-you-add-something.md)** | **Always, when adding or renaming anything** (an add-on, a tool, a page, a maker, a setting, an icon…): everything that must change with it, and the one place each shared piece lives. |
| [config-or-code.md](config-or-code.md) | Before writing any list, card, preset or menu entry: what goes in a config file and what stays in page code |
| [owner-vocabulary.md](owner-vocabulary.md) | The names the owner uses when prompting (pages, buttons, menus, features) and what each means; old names marked "was". Use his words. |
| [history.md](history.md) | You need to know *why* something is the way it is: every round in date order, with the reasons. |
| [architecture.md](architecture.md) | Changing code: the Java files, routing and the lock, the build queue, the page's structure. |
| [class-names.md](class-names.md) | You meet an old class name in a note (`Ap…`, `U`, `Req`, `Resp`): the 2026-12-17 renames, and the acronyms kept. |
| [data-and-names.md](data-and-names.md) | Anything stored in `user-data/`, field names, site kinds, `settings.txt` lines, migrations. |
| [features.md](features.md) | Working on a feature: where it lives, how it works, why it was built that way. |
| [testing-and-running.md](testing-and-running.md) | Running, restarting, testing, checking in the browser on a scratch copy; gotchas. |
| **[in-depth-testing.md](in-depth-testing.md)** | **The owner asks for in-depth testing**, or a big batch is about to be pushed: everything such a round covers, step by step, and how to report it. |
| [how-to-write-a-question-mark.md](how-to-write-a-question-mark.md) | Writing or changing the words of a "?" button: the shape (bold first line, points, More), which help-texts file it goes in, ids, ⌘K search words, the proofreading script. |
| [guides-and-writing.md](guides-and-writing.md) | Writing a script or a guide: the story, dialogue, narration and picture guides (ids), the owner's cards, the Kurukshetra example. |
| [voice-and-sound.md](voice-and-sound.md) | Voices, Goonj findings, voice level, the synthesised sound-effects library, how effects are mixed and measured. |
| [pr-self-review.md](pr-self-review.md) | Reviewing a pull request (merged or open), or your own work before a commit: what to check, shared code, what had to change with it (docs, how-tos, Auto-pilot, MCP), how to run, report and post it. |
| [sessions.md](sessions.md) | Who else works on the studio (the "script generation" session) and how to talk to it. |
| **[creating-a-website/](creating-a-website/README.md)** (folder) | **Starting a new website or app**, or asking "how does the owner like this done?": how to work, foundations, look, UI rules, settings, every add-on and why it exists, AI, testing, lessons, a checklist. Start at its README. |
| [storage-plan-2027-01-01.md](storage-plan-2027-01-01.md) | Putting configs and ideas behind a storage class, so a database can take over later. Done in the PR after #45 (2027-01-02). |
| [pending.md](pending.md) | Planning: what's next, ideas kept for later, suggested, turned down. |

## Keep it current

Every change to Pixel Studios updates this folder in the same turn, the way the preferences folder is kept:
- **status.md** after every round (what changed, what's uncommitted, what's live).
- **history.md**: one short dated entry per round (what and why).
- The topic file the change touched (architecture, data, features), and **pending.md** when an idea is postponed, built or turned down.
- **creating-a-website/**: a new general preference, a new add-on (its row in `add-ons-catalogue.md`), or something turned down (`lessons.md`).
- Dates are absolute (2026-11-29), never "today". Keep each file short and about one thing; add a new file (and a row above) rather than growing one past ~150 lines.
