# Editors, previews and long jobs

## A page where work is done looks like its tool
Not a stack of forms. "instead of the collapsible like look it has right now, lets make it look more like a video editor" (2026-11-27). The same goes for drawing and writing tools. Before calling one finished, compare it with two or three well-known ones.

**The layout that worked** (clips editor, template editor, film editor):
- **Left:** a narrow column of parts, as pictures or symbols with short names. Long lists show about five and scroll.
- **Middle:** the preview, as big as it can be, always showing the picked thing.
- **Right:** the picked thing's settings, in at most about three tabs.
- **Bottom:** the timeline or supporting tabs.
- Actions are symbols in one short bar. Everything rarely used goes into Details.

Rules:
- Pick something in a list and the preview shows it at once. No separate "try it" menu.
- One preview. Crop boxes, watermarks and guides are drawn **on it**, with an eye button to hide them.
- Change by dragging and by typing. Only the picked item shows handles.
- Choose *who* in a dropdown or a column of cards, then *what about them* in tabs. Never a long row of "Character 1, Character 2…".
- Layers: order, turn, size, see-through, hide, front and back one step; "edit only this layer" and "dim the others".
- Settings sit where they act. Ask "is this for one scene or the whole video?" first.
- Undo for everything, and the preview follows.
- Dragging one piece onto another moves the others aside; it never stacks them by accident and never refuses without a reason.
- Zoom and pan by pinch and scroll. In 3D, also from above and below, with a `?` saying how to turn and move.
- What was made with a tool can be opened again in that tool.
- An editor used in two places is one piece of code with a mode. "They both share the same source code because they should not go part ways from each other" (2026-12-25).
- Steps and other lists of parts are a dropdown to choose from, then its settings, with ＋ to add one.
- Links inside an editor open in a side panel; they never replace the work in front of the user.
- Related editors open **inside the page** as sections of the video, and stand alone in Workshop.

## Writing
A real writing desk: full screen, an outline to jump around, insert buttons for the format's parts, live word count and spoken time, find and replace, drafts kept. Every marker the format knows is shown styled. Double-click to edit in place; click outside to finish.

## Pickers
- Never list a library in a form. A button opens a picker: cards, search, filters, ▶ to hear it.
- The right kind comes first; things that don't fit aren't offered.
- A picker that shows only the project's own things says, behind `?`, where to add more.
- Offer the user's own saved pieces before making new ones.

## Previews
- Play on ▶ and load nothing before that. One at a time.
- One shared play area for a page of animated things, not a player on each card.
- Preview a thing on what it is for: a 3D movement on a 3D character. On anything else **warn, don't block**.
- Let the user preview before importing or saving: see the picture, hear the sound.
- A template preview uses real sample content, so it looks like something.

## Timing
- Anything timed can hang on a moment (a word, an action, the end of a path) with an offset. Seconds are the fallback.
- Moments survive when a voice is made again; seconds don't.
- How exact times are shown (0.1, 0.01, 0.001 s) is a setting used everywhere.

## Long jobs
- **One button does the whole job.** Compile makes what is missing or out of date, only that, then builds.
- Heavy work goes through **one queue**, one job at a time on a small computer. A job survives a restart.
- Show it where the result will be, and on one page for all jobs: running, place in line, failed with the reason. A progress bar first; details (which part, which step, what is done) for whoever opens them.
- Cancel works at every stage and really stops the work. If something can't be stopped, don't show Cancel.
- Stuck jobs fail by themselves after a set time and say so.
- The old result stays until the new one is ready.
- The rest of the app stays usable. Leaving the page doesn't lose the job.
- Tell the user before starting what will be missing, and let them go on.
- Know what is out of date by comparing what a thing was made from, not by guessing.

## Making things automatically
- Generate fills only what is empty and never replaces a hand-picked thing.
- Settings: where from, how good it must be, how many tries, what to do if none is good enough.
- What it makes is saved like any other thing, with a name, a description and an "auto generated" tag.
- Generate at the card, so one result serves every place that uses it.
- No hidden automatic behaviour: "since we want agent to have most control" (2026-12-02). A default is a visible field.

## Import and export
- **Everything an editor holds** goes in and out as one JSON document. The format is described field by field, so an agent can write it.
- Check first, change nothing: list every problem with a suggested fix and other choices. Undo puts it back.
- Import from a paste, a file or another item, for the whole thing or one part of it.
- "Export as one file" holds the project with its pictures, sounds and settings, to move to another computer. Import only adds.
- Exports offer the shapes and speeds people need.
- **A new setting isn't finished until** import, export, duplicate, backup, the format description, the agents' guide and the user guide all know it.
- Export JSON sits on the item's own page, not on cards or lists.
