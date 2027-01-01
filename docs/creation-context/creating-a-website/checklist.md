# Checklist: a new website from start to finish

Copy this list into your plan and tick it off. Each step links its detail.

## 1. Before any code
- [ ] Read [README.md](README.md), [how-to-work.md](how-to-work.md) and [lessons.md](lessons.md).
- [ ] Say in two or three sentences what the app is for, who uses it, and what it will **not** do.
- [ ] Look on the web for how good apps of this kind look and work, and for free tools that already do part of the job. Check each licence yourself.
- [ ] Explain any technology the owner hasn't used before, briefly, before planning with it.
- [ ] Write a plan in phases, with the choices that are the owner's marked. Wait for the green light.
- [ ] Suggest several names and let the owner pick. The name is about what the app does for the user.

## 2. Foundations ([foundations.md](foundations.md), [code-and-layout.md](code-and-layout.md))
- [ ] Project folders: `src/main`, `src/test`, `static`, `docs`, `user-data` (git-ignored), `user-additional-features`.
- [ ] Java 21 server, no libraries, listening on `127.0.0.1` with a readable address (`http://<name>.localhost:<port>`).
- [ ] `run.sh`, `run.bat`, `start.command`, `start.bat`: one command builds and starts it.
- [ ] One JSON file per stored thing, written safely, with a short version history.
- [ ] Config files for every address and limit; overrides in `user-data/configs/`.
- [ ] Built-in lists, cards, presets and menus in config files; the page only draws them ([config-or-code.md](../config-or-code.md)).
- [ ] Host and Origin checks, body limits and rate limits at the one door for requests.
- [ ] The layout guard test, from the first day.

## 3. The shell ([look-and-shell.md](look-and-shell.md))
- [ ] Left menu, top bar, pinned tabs, light and dark themes, the icon set.
- [ ] An address for every page, item, tab, filter and pop-up, so Back, Reload and sharing a link work.
- [ ] Site Settings with Appearance, Saving and Shortcuts from the start ([site-settings-and-shortcuts.md](site-settings-and-shortcuts.md)).
- [ ] The shared pieces once each: `?` button, pop-up, toast, error box, picker, page bar, filters, icons ([ui-rules.md](ui-rules.md)).

## 4. The first useful thing, end to end
- [ ] One full path a user cares about: make it, see it, save it, find it again, delete it, restore it.
- [ ] Demo content, marked as examples, removable in one click.
- [ ] Show the owner. Fix what he says before adding more.

## 5. Grow it in batches
- [ ] Take the features in [features-to-build.md](features-to-build.md) the app needs, a batch at a time.
- [ ] Anything not every user needs becomes an add-on ([add-ons.md](add-ons.md)).
- [ ] Editors and long jobs follow [editors-and-long-jobs.md](editors-and-long-jobs.md).
- [ ] Each new setting reaches import, export, duplicate, backup, the user guide and the agents' guide.
- [ ] Agents get the same powers as people, with permissions ([ai-and-agents.md](ai-and-agents.md)).

## 6. Every round, before you say "done"
- [ ] Used by hand on a scratch copy: real clicks, Enter in fields, pop-ups opened twice, page reloaded.
- [ ] Looked at in light and dark, at 1024 px and full width; no console errors; nothing cropped.
- [ ] The tests of what changed pass ([testing-docs-release.md](testing-docs-release.md)).
- [ ] Works with each add-on taken away, and with old saved data.
- [ ] User guide, agents' guide, status, history and vocabulary updated.
- [ ] Report: what changed, how to try it, what was checked, what wasn't.

## 7. Before a commit or push (only when told)
- [ ] Other sessions aren't editing the same folder.
- [ ] Full tests before a push.
- [ ] No secrets, user data, personal names or computer paths in the change.
- [ ] Clear message with a list of what changed.

## 8. If strangers will use it ([public-site.md](public-site.md))
- [ ] Front page, privacy page, start page, feedback, phone width, the licence and credits.
