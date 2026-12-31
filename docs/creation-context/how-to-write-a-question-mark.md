# How to write a "?"

Every "?" button on the site takes its words from a help-texts file, not from page code (2026-12-31, the owner: "Every "?" button on the site gets its words from help-text files instead of from page code, all of them follow one short, easy shape, and ⌘K can search them"). This page is the shape, the rules, which file a text goes in, and how to proofread them all.

## The shape

What a person sees when the "?" opens:

1. **The first line, in bold**: one sentence of about 12 words, never more than 18. What it is, or what it does for you.
2. Up to three short points. Button names are in bold, written exactly as on screen.
3. **More**, closed until pressed: the rest (how it works, exceptions, what happens to your work).
4. A link to the guide (**Go to …**) when the full steps are in it.

Plain, simple English: short words, no jargon, no emojis. Use the owner's names for things (owner-vocabulary.md). No pictures or clips.

## The rules

- **Lose nothing.** When you shorten an old text, every fact goes in the points or in More. If you remove a fact (because it is wrong, or said twice), say so in the pull request.
- **Check it against the code.** If the text says one thing and the code does another, fix the text and list it in the pull request.
- **A warning that matters is on the screen, not only behind a "?".** If the "?" is the only place that warns about losing work, spending money or something that can't be undone, put a short visible line beside the control as well (class `help-warn`), and list it in the pull request.
- **Only `**bold**`.** No HTML, no other formatting.
- **Live values are named blanks**: `{site}`, `{note}`. The page fills them with `help(id, { vals: { site } })`, and the value is always escaped. A blank with no value fails the checks.
- **Choices are separate entries.** When the words differ with a setting (a site with a note and one without), write one entry for each and let the code pick the id.

## The files

- The studio's own texts: `static/help-texts/<area>.json`, one file per area of the site. `static/help-texts/README.md` lists which area is in which file.
- Each add-on's texts: its own file (usually `help-texts.json` in its folder), named in its `addon.json` as `"help_texts": "help-texts.json"`. Its area is the add-on's id. Core never holds an add-on's texts, and add-ons never read each other's.
- The one exception: the short line core shows when an add-on is missing (the contact-admin box) stays in core.
- The studio sends all of them to the page in one script, `/help-texts.js` (`HelpTextFiles.java`), before the first draw. A turned-off or missing add-on sends nothing.

## An entry

```json
"clips-editor.timeline": {
  "title": "Timeline",
  "where": "Clips editor → Timeline",
  "short": "Every scene of the video in order: drag one to move it.",
  "points": ["**Split** cuts a scene in two at the line you picked."],
  "more": "Scenes made on {site} show its {shape} shape.",
  "link": { "href": "/help#clips-editor", "label": "Go to the clips editor guide" },
  "go": { "needs": "video", "say": "Open a video → Clips editor → Timeline" },
  "words": ["scenes", "order", "drag"]
}
```

- **The id** starts with its file's area, then readable words joined by `-` and `.`: `clips-editor.timeline`. It never changes once it is used. The same id twice is an error.
- `title`, `where` and `short` are needed. `points`, `more`, `link`, `go` and `words` are not.
- `where`: the path to it on screen, in the owner's names (`Site Settings → Auto-pilot → Workflows`). ⌘K shows it under the title.
- `go`: where ⌘K's **Take me there** goes. `page` is an address (`/library/images`). `needs: "video"` means it is inside a video: the open video is used, never another, and with none open ⌘K says `say` in words instead of showing a button.
- `words`: extra search words, other names people may type (in any language).

A good one and a bad one:

- Good: `"short": "Lowers the music while someone speaks."` with the numbers in More.
- Bad: `"short": "<b>Ducking</b>: when enabled, the audio bed's gain is attenuated by the configured dB amount during detected speech regions, see below."` (HTML, jargon, 22 words).

## Adding one

In page code, draw the "?" with its id. Never write words in `help()`:

```js
help("clips-editor.timeline", { vals: { site: s.name, shape: s.shape } })
```

1. Add the entry to the area's file (core) or the add-on's own file (an add-on).
2. Draw it with `help("<id>")` where the control is.
3. Run the checks: `src/test/run.sh layout_guard` finds an id with no entry, an entry used nowhere, a blank with no value, a first line over 18 words, more than three points and HTML.

Plain words in `help("…")` still work (an add-on outside this repository keeps working), but new code in this repository uses ids. The few places that hand over words on purpose (Auto-pilot's tool descriptions, a local model's settings in `pixel-host.json`, a video style's settings in `addon.json`) are listed with their reason in `HelpTexts.PLAIN_WORDS` (`src/test/java/pixelstudios/web/basics/layout/HelpTexts.java`).

## Search words

⌘K searches every text once something is typed. Every typed word must be found somewhere in the entry; the title counts most, then `words`, the first line, the points, and More. Matching ignores case and works in any script (Hindi too). Add to `words` the names people use that aren't in the text.

## Proofreading them all

The proofreading script writes every text, add-ons' included, into one readable page grouped by area, with each id and file:

- macOS: `src/main/tools/help-proof/help-proof.sh`
- Windows: `src\main\tools\help-proof\help-proof.bat`

It writes `user-data/help-proof.html` (open it in a browser). The page is made fresh each time: never edit it by hand, and never commit it.
