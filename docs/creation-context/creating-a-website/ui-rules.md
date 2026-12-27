# UI rules

The shell and colours are in [look-and-shell.md](look-and-shell.md); editors in [editors-and-long-jobs.md](editors-and-long-jobs.md).

## Same things look the same
"try to keep the ui similar for similar things always please" (2026-12-03). Before designing a screen, find the closest one that exists and follow it. When he says "similar to…", open that page and copy its behaviour, not only its look.

## Show less
- "most of the time user will not need most of the features we added" (2026-12-17). Show the few things used every day; everything else is one click away.
- One place for each action and each setting. If two controls choose the same thing, merge them.
- Don't offer what doesn't fit. A captions website has no "remove watermark" option; a picture is never offered an audio scorer.

## Buttons
- **Common actions are symbols only**, with the name on hover and an `aria-label`: ＋ add, ✎ edit, 🗑 delete, ⬇ download, ⤓ import, ⧉ copy, ▶ play, ■ stop, ↺ reset, ✕ close, 🔍 search.
- **A symbol people won't know gets its name.** "the symbols which are not common are very hard to recognize" (2026-12-25).
- Words stay on the main action of a page (Compile, Save, Create) and on rare, serious ones (Delete forever).
- **Checkboxes, switches and dropdowns always show a written label.** "how will anyone know what this box is for" (2026-12-09).
- One **Create** button per list page, opening a pop-up with a tab per way: make it, upload it, find it online, from the user's own.
- Put a button where its result appears. Tools for the thing in the player sit on the player.
- Short names: "Compile", "Subtitles", "Images".
- A small ＋ box may say that the administrator can add more of something.

## The `?`
- Instructions are **never written on the page**. They sit behind one shared `?` beside the heading they explain: hover shows it, a click keeps it open.
- Warnings, errors and the state of things stay visible. Only teaching moves behind `?`.
- Every page has one, saying what the page is for, with a link to its guide.
- Every permission, every column of a settings table and every unusual word gets one.
- All `?` buttons can be hidden with one switch; nothing may break when they are.
- Keep the `?` outside the label it explains, or clicking the label opens it.

## Collapsibles
- **All start closed**, everywhere, and close again when the page changes or reloads.
- Opening one in a filter menu closes the others.
- The face shows only the name: no counts, no descriptions, no extra buttons.
- Inside an editor's tab, use a row of small **sub-tabs** instead of a stack of collapsibles.
- Don't fold a section that is the only one there.
- Related collapsibles share a look; different kinds look different.

## Lists and cards
- Every list is **cards with search, Filters, Sort, Contents and Create**, in pages of 20 with a page bar (previous, a number you can type, next). Per-page is a choice.
- Search runs on Enter, looks in names, descriptions, tags and other names, and understands `-word`.
- **Tabs, side menus and headings show their name only** (2026-12-27, said more than once): never how many things are in them or how many are picked. A dot may mark "changed here" or "something must be fixed". Counts belong in the list itself ("12 results"), in a filter's choices or in a hover tip.
- **A section of many kinds is a side column of pages, not a dropdown** (owner, 2026-12-27): the Catalog works like the Workshop. A page has the same name as the place where its things are used.
- **One setting has one home** (owner, 2026-12-27): two places that change the same thing change the same stored value.
- **A list and the settings of its picked row are two clearly separate parts**, each with a heading (owner, 2026-12-27).
- **Filters** is one menu: tags, kind, status, created, accuracy, hidden, semantic search, all in the same style. It glows when something is on, and one button clears all. Tags have their own search box and a "not" toggle. The sections of a page (its **Category**) are not in it: they are a dropdown of their own beside it that says the one you are in (2026-12-27).
- **Contents** chooses what cards show. The name always shows. Filters, Sort and Contents always come together, on every list page.
- Site Settings can switch off options in these menus nobody needs, with "restore defaults".
- Filters, page, search, sort and open tab are **in the address**, so a reload or a link keeps them.
- A card: picture, name, a few facts, and **one ✎ Edit**, which opens a pop-up. No ⋮ menu on cards.
- Click the picture to open or play. Click the name to rename where it stands.
- Drag to reorder, and into and out of folders. Folders group the user's own things.
- Renaming offers to keep the old name among the other names. Things linked both ways (an object and its owner) stay in step from either side.
- Empty results say so ("nothing matches").
- "Built in", "yours", "auto generated" and kinds are **tags** you can filter by, not separate sections. Where a thing came from is a field, not a tag.
- Any number of items: "allow addition of any number of characters and things". Limits only protect speed.

## Pop-ups
- × in its own band at the top right, with nothing under it.
- **Tabs along the top**, no ⋮ inside.
- Short things only. A big or visual job gets a page, or opens in the page.
- **Settings opened over unfinished work open above it** and give it back untouched; they never take its place (owner, 2026-12-27).
- **A file of the wrong size isn't refused**: offer to crop and resize it there (owner, 2026-12-27).
- Never open a pop-up from a pop-up; show the choice inside it, with **Back** to the step before.
- Create opens here, over the page the user is on. It doesn't send them to another page.
- Hover labels and small menus appear above the pop-up, never behind it.
- Closing with unsaved changes asks. Esc works. Enter in a field doesn't close it by surprise.
- Each has its own address, so a reload opens it again.

## Menus and dropdowns
- Menus list names only; explanations are on hover.
- A dropdown shows at most ten rows, then scrolls and gets a search box.
- Long choices are grouped: projects by folder; tools by "On this computer", "Open APIs", "Websites".
- Right-click menus are short: a row of symbols, then a few lines; choices of one thing (speed, colour) are one line with a menu beside it.
- Hover menus have a small delay and touch their button, so the pointer can cross. Test them in Safari too.

## Forms
- Ask the choice that shapes everything first, then show only what fits it.
- Every input has a visible label, also in the first empty row.
- Known values are a menu, never a box to type in. Tags are chips.
- Fill in what the app already knows and let the user change it. "Auto: …" shows a value worked out by the app.
- Offer "None" wherever that makes sense. Paths get a **Choose…** button.
- Something already described is never typed again: **Add from catalog** fills it in.

## Settings at every level
Things repeated for each item (style, sound, captions, crop) are set once on the project, filled into new items, and can be changed on one item. Show which level is in force ("Project's crop", "Its own crop") and a Reset to the level above.

## Messages
- Toasts confirm and leave by themselves. They never pile up.
- A failed save or action shows a red box for five seconds with the reason, and the reason stays where it happened.
- **Every error has ⧉ Copy** with the message, request, answer, page and time, ready to paste to an agent.
- Checks don't interrupt. They wait behind a ⚠ count, grouped by scene and by kind, each with a way to fix it.
- Prefer a warning with a choice to a refusal. "just display the warning, and then the user can decide".
- A missing add-on says what it does, why it's useful and **"Contact the app administrator to get it."** No folder paths, no commands.

## Words
- Plain words for the user, not the developer. No file names, field names or jargon.
- The word on screen is the word everywhere, also in code and guides.
- When two things need different names, name what differs: "simple" and "jointed (elbows & knees)", not "basic" and "advanced".
- Offer the owner a short list of names when unsure; he renames until it is right.

## Reach
- Works by keyboard: Tab, Enter, Space, Esc, arrow keys in menus.
- Symbol buttons have names for screen readers. Text has enough contrast in both themes.
- Motion is small, and respects "less motion".

- **What a thing is called goes at the bottom, not in a tab** (2026-12-26): a maker's name, tags, description and Save are one Details section at the end of the window, the same in every maker. Never a tab, never at the top.
- **Details must look apart from the tools** (2026-12-26): a separate card below them with its own heading and button bar, never one more panel among the editing tools. A maker shows its result beside (or above) what changes it, live.
- **A symbol alone is enough when it is clear** (2026-12-26): no words beside it, but always an explanation on hover.
- **Lists show pictures; heavy things open on request** (2026-12-26): a 3D model is a preview picture in a list and is drawn in 3D only when opened.
- **A "?" on a big tool explains it and links to a how-to page in depth** (2026-12-26); write the page if there is none.

- **Sections are told apart by a slight gradient** (2026-12-26): each section a touch lighter at its top, with a soft shadow, in light and dark; only variables, so it can be made stronger in one place.
- **Choosing something with a look is done by pressing its picture** (2026-12-26: cover templates, watermark styles, camera flights), not from a drop-down; and what is moving is played before it is saved.
