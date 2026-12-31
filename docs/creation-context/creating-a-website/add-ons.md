# Add-ons: how to split an app, and the shape of one

## Why the owner wanted them
"with us adding so many features to the app, a single user might not need many of them … so lets sort of modularise the app" (2026-12-02). An add-on is a **folder the user has or doesn't have**. With it, a feature is there. Without it, the app still works, and says who to ask.

What it gives: a lighter app for most people, tools that also run on their own, licences kept apart, and features built without touching the core.

## Is it an add-on?
| Make it an add-on | Keep it in the core |
|---|---|
| Not every user needs it | Almost every page uses it |
| It could be useful by itself | It's a very basic feature (he kept some in for this) |
| It brings a heavy tool, a model or a licence of its own | Moving it would only move a button |
| It talks to an outside service | It is the common code others ask (roles, storage) |

Ask him where a new feature should live; he cares about the place: "you are placing the Sculta feature in the appropriate addon right?"

## Rules
1. **Directly in `user-additional-features/<name>/`.** One level. A misplaced folder is ignored, not half-loaded.
2. **Everything of the add-on is inside it**: server code, pages, styles, menu entries, icons, configs, guide, tests, credits. Nothing named after it stays in the core. The core has only general hooks.
3. **Independent.** Separate add-ons never need, import or name each other. One may do more when another is there, asked through the app. Only parts inside its own folder may depend on it.
4. **Its parts are folders too**: `user-accessible-features/`, `-functionalities/`, `-apis/`, `-dashboards/`, `-models/`, one folder per part. Take one away and only that part goes.
5. **Its data is in its own or the app's `user-data`**, git-ignored. Taking the folder away deletes nothing the user made.
6. **Opt-in.** Adding it changes nothing until the user uses it.
7. **Same code rules**: layers, small files, READMEs, tests.
8. **Generic hooks.** The app asks "who can make a voice?" (a role), never "is this product installed?".

## When it isn't there
- Its buttons stay and explain themselves: what it does, why it's useful, "Contact the app administrator to get it." No paths, no commands. "also add how an agent is useful and what all it can do in such messages everywhere".
- A page that is only that add-on shows the same message instead of an empty page.
- What was made with it keeps working where it can. If a result will differ (no watermark on a video), **warn and go on**.
- Scheduled work that needs it says so when it is planned, not only when it fails.
- An item in the user's data that needs it is kept as it is.

## The folder
```
user-additional-features/<name>/
  addon.json                 what it is and what to load
  README.md                  for builders: files, hooks, tests, how to take it out
  user-standalone-launch-instructions.md   for people: short steps
  start.sh  start.bat        run it alone
  server/<Name>AddOn.java    the entry; web/ service/ api/ validation/ dao/ beside it
  page/*.js  page/*.css      its screens
  resources/configs/         its addresses and settings
  user-accessible-…/         its optional parts, each a small add-on
  test/                      its tests
  user-data/                 only when it runs alone; git-ignored
```
`addon.json`:
```json
{ "id": "cover-maker", "name": "Cover maker", "what": "One or two plain sentences.",
  "server": "pixelstudios.addons.covermaker.CoverMakerAddOn",
  "scripts": ["page/layout.js", "page/covers.js"], "styles": ["page/cover-maker.css"],
  "standalone": "start.sh", "holds": "user-accessible-features", "help_texts": "help-texts.json" }
```
"holds" only when it has parts. `what` is the text the user sees, so write it for them. `"help_texts"` (2026-12-31) names the file with the words of its "?" buttons; the area of their ids is the add-on's id ([how-to-write-a-question-mark.md](../how-to-write-a-question-mark.md)).

## How it plugs in
- **Server:** the core knows interfaces only (`src/main/java/pixelstudios/addons/AddOns.java`): routes, a voice maker, a search source, a step in the build. It compiles and starts with no add-ons.
- **Page:** each add-on registers itself (`ADDONS["cover-maker"] = {…}`) and uses hooks in `static/js/core/addons.js`: `addOnPage` for a page and menu entry, `addOnConnGroup` for a Connections tab, `addOnTplTab` for a Catalog tab, a pushed entry for Site Settings, `nameTabSymbols` for tab pictures.
- **What two add-ons need lives in the core** (2026-12-26): their page (`workshopPage`), cards, rows of settings and search boxes come from `static/js/ui/`. One add-on never calls another's function.
- The core asks `addOn(id)` quietly or `needAddOn(id)`, which shows the message.
- Code read while the page loads must not need the add-on, or its absence breaks the whole page.
- A part can bring one more tool to Auto-pilot, one more search source, one more block, without either side naming the other.

## On its own
`start.sh` runs the same server on a private `user-data/` with only this page and what it needs, on its own port. No second copy of the code. It explains itself if the folder is in the wrong place. (He first wanted a page that opens by double-click; a browser can't read folders that way, so `start.sh` won.)

## On and off
Folder present and allowed by the administrator's list and switched on by the user: only then it loads. Switched off means the same as missing. See [site-settings-and-shortcuts.md](site-settings-and-shortcuts.md).

## Steps to add one
1. Say why, who needs it, where it goes, what the core must offer. Get his yes.
2. Check licences of anything borrowed; credit it on screen and in `NOTICE`.
3. Build the folder. Add hooks to the core only if they are general.
4. Reach it from where the user is working (a video's Branding tab), and in **Workshop**, the menu of all tools.
5. Give Auto-pilot tools for it, with their own permission.
6. Add its settings to import, export, duplicate and backup.
7. Test: with it; **without it**; alone; with old data; each other add-on taken away.
8. Write its README, guide chapter, agents' notes and a catalogue row in [add-ons-catalogue.md](add-ons-catalogue.md).

For Pixel Studios itself, the full list of what changes with an add-on is [../when-you-add-something.md](../when-you-add-something.md). In a new app, start such a page when the second add-on arrives.

## Moving an existing feature out
List every place that uses its names. Move or guard each one. Keep old addresses working. Prove it with a test that takes the folder away. Afterwards search the core for leftovers: he will ask "is anything still present inside the main app?"
