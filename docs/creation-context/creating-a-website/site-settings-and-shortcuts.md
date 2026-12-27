# Site Settings, shortcuts, flags and developer tools

## One window for every setting of the site
The ⚙ menu once held folding groups, then became **Site Settings** (⌘⇧S), a window with the search and the categories on the left and the open page on the right.

**Its look (2026-12-26, the owner asked for all its pages to be better):** each category has a line icon in its own colour, its pages listed under it, and every page starts with its name and a line saying what it is for. Settings sit in cards. A choice about looks shows a picture of each option. A page scrolls once: no list with a scroll bar of its own inside it. On a phone the categories are small tiles.

- Everything comes from **one list** (`SITE_SETTINGS` in `static/js/settings/site-settings.js`). A new setting is one entry; an add-on can push its own.
- A row: name, a short line, a `?` if needed, its shortcut, and the choices as buttons with the current one lit.
- A category with many parts lists them under its name on the left. The right side isn't collapsible.
- Changes work at once. No Save button in this window.
- Settings that belong to one feature but apply to all its items (models, permissions, prompts) live here too, under that feature.

| Category | What it holds here |
|---|---|
| Appearance | Theme, text boxes, top tabs, time precision, `?` buttons, hover labels |
| Saving | Autosave, storage folders |
| Page menus | Which options Filters, Sort and Contents show |
| Auto-pilot | Chat box, jobs, permissions, rules and prompts, workflows, MCP server |
| Semantic index | What is indexed, which fields, how close a match must be |
| Developer tools | Feature flags, Develop app |
| Shortcuts | Every shortcut, editable |

**Offer a choice of looks when taste differs.** Text boxes, top tabs, tick boxes and on/off sliders each have three or four styles because "Depends on people's taste" (2026-12-25). Keep the original look as one of them, and name each plainly.

When you move a setting, let the old address open the new place (`SS_MOVED`).

## Every switch has three homes
Any show/hide or on/off feature gets **a shortcut, a row in Site Settings, and a line in Shortcuts** (2026-12-18).

## Shortcuts
- Defined in one list (`defineShortcut`), each with a name, its keys and what it does.
- **Editable:** several keys for one action, remove, back to the first ones. A key already used says by what.
- Grouped: Everywhere first, then each editor.
- Never take a key the browser or the system needs. ⌘ is Ctrl on Windows, also in the words shown.
- Shown in hover labels and Site Settings. No separate shortcuts button inside editors.

First set: ⌘S save, ⌘Z and ⇧⌘Z undo and redo, ⌘K go anywhere, ⌘J the chat box, `?` the shortcuts list, ⌘⇧S Site Settings, ⌘⇧K hide or show every `?`, ⌘⇧L hide or show hover labels. A shortcut may replace a button that is rarely pressed (⌘⇧E opens or closes every section on the page; undo and redo).

**⌘K, go anywhere:** a box that finds pages, projects, items and commands by name.

## Feature flags
- Two levels. **The administrator** decides what exists: allow and deny lists of add-ons and features in a config file (`configs/features/feature-flags.json`), overridden in `user-data/configs/`. **The user** turns the allowed ones on and off in Site Settings.
- A part switched off behaves **exactly as if its folder were missing**: no buttons that fail, saved data kept.
- Changing one while the app runs takes effect at once, or shows a small "Reload to apply".
- A big new power ships **off** until the owner turns it on.

## Developer tools
Added so the owner can point at things precisely when writing to an agent. Off twice: a flag, then switches.
- **Element names:** a key-click names what you click (page, section, element) and copies it.
- **Copy as a prompt:** the name, the address and a place to say what should change.
- **Copy page state:** the page, versions, recent requests and errors, without contents.
- **Show errors on screen**, instead of in the console.

Give the same idea to any app an agent will help build: it saves a screenshot and a paragraph each time.

## Also here
- **Storage:** where data lives, the downloads folder, extra folders to watch. Choose folders with the computer's own window.
- **Recently deleted** opens from the ⚙ menu.
- **How to use** opens the guide.
