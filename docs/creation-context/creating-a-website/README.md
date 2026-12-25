# Creating a website the way the owner likes it

Instructions for building a new website or local app, taken from everything the owner asked for while Pixel Studios was made (2026-11-26 to 2026-12-25), from Scriptorium (the owner's story-planning app) and from the owner's app-preferences folder. Pixel Studios is the worked example: paths such as `static/js/ui/help-button.js` point at real code in this repository that you can copy the idea from.

**Every file here is written as an instruction.** "Do this" means the owner asked for it or corrected us into it. Quotes are the owner's own words, with the date.

## How to use this folder

1. Read this page and [how-to-work.md](how-to-work.md) before anything else.
2. Follow [checklist.md](checklist.md) from top to bottom; each step links the file with the detail.
3. Open a topic file only when you reach that part. You don't need the whole folder in your head.
4. When the owner says something new, his words win. Write the new rule here, dated, in the file it belongs to.

**When two notes disagree, the newer one wins.** The older idea is kept in [lessons.md](lessons.md) so nobody brings it back.

## The files

| File | What it tells you |
|---|---|
| [checklist.md](checklist.md) | The whole job, start to finish, as tick-boxes. |
| [how-to-work.md](how-to-work.md) | How to work with the owner: discuss, green light, batches, reviews, reports, when to ask, parallel sessions. |
| [foundations.md](foundations.md) | What every app stands on: free, private, plain files, saving, the stack, Windows, security. |
| [code-and-layout.md](code-and-layout.md) | How the code is organised: packages, layers, small files, configs, guards, speed. |
| [look-and-shell.md](look-and-shell.md) | The left menu, top bar, tabs, colours, icons, text boxes, themes. |
| [ui-rules.md](ui-rules.md) | Lists, cards, buttons, the `?`, pop-ups, menus, warnings, words. |
| [editors-and-long-jobs.md](editors-and-long-jobs.md) | Editor pages, canvases, previews, pickers, queues, progress, import and export. |
| [site-settings-and-shortcuts.md](site-settings-and-shortcuts.md) | The one settings window, shortcuts, feature flags, developer tools. |
| [features-to-build.md](features-to-build.md) | Features the owner expects in any app of this kind, and why each was wanted. |
| [public-site.md](public-site.md) | Only if strangers will open it: front page, privacy page, start page, hosting, feedback. |
| [add-ons.md](add-ons.md) | How to split an app into add-ons, and the exact shape of one. |
| [add-ons-catalogue.md](add-ons-catalogue.md) | Every add-on of Pixel Studios: why it was added, how it helps, what to copy. |
| [add-ons-parts.md](add-ons-parts.md) | The parts inside add-ons: Auto-pilot's tool groups, open APIs, 3D makers, explainer blocks, motion effects. |
| [ai-and-agents.md](ai-and-agents.md) | Guides for agents, the in-app Auto-pilot, workflows, the MCP server, local models. |
| [testing-docs-release.md](testing-docs-release.md) | Tests, checking by hand, documents, commits, GitHub, reviews. |
| [lessons.md](lessons.md) | What was turned down, what went wrong, and what replaced it. |

## The twelve rules that matter most

1. **Free and private.** No paid service is needed to build or run it; the user's data stays on the user's computer. ([foundations.md](foundations.md))
2. **All user data in folders named `user-data`**, never in git. ([foundations.md](foundations.md))
3. **Discuss, get the green light, then build.** Commit and push only when told. ([how-to-work.md](how-to-work.md))
4. **Show only what's needed.** "i feel like we are throwing to much infomation at the user" (2026-12-17). ([ui-rules.md](ui-rules.md))
5. **Explanations live behind one shared `?`**, never as text on the page. ([ui-rules.md](ui-rules.md))
6. **The same shell on every page:** left menu, top bar, tabs, one toolbar row. ([look-and-shell.md](look-and-shell.md))
7. **One source for anything that appears twice.** "repetition of code is a bad thing to have" (2026-11-30). ([code-and-layout.md](code-and-layout.md))
8. **Collapsibles start closed. Buttons are symbols; checkboxes always have words.** ([ui-rules.md](ui-rules.md))
9. **Anything optional is an add-on that can be taken away** without breaking the rest. ([add-ons.md](add-ons.md))
10. **Everything a person can do, an agent can do, and the other way round.** ([ai-and-agents.md](ai-and-agents.md))
11. **Nothing is lost:** undo, a Recently deleted bin, old versions, old data that still opens. ([foundations.md](foundations.md))
12. **Look at it before you hand it over**, with real clicks, on a copy. ([testing-docs-release.md](testing-docs-release.md))

## Related notes

- This app's own handover: [../README.md](../README.md), its [rules](../rules.md), [words the owner uses](../owner-vocabulary.md), [history with reasons](../history.md) and [pending ideas](../pending.md).
- The owner's general preferences for every app live next to this project, outside the repository, in `../app creation via claude/` (start at its `README.md`). This folder brings together what is useful there with what this app taught.
