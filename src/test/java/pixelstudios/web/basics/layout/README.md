# Reading the sources

Reads the source files so the `layout_guard` group can check the code's shape.

## Classes

- `Sources`: lists source files, their packages, what they use and how long they are; page files that write a ? button by hand.
- `FeatureData`: finds a feature's DAO used by anyone else.
- `ConfigFiles` (2027-01-02): finds code outside the package config that opens a file under a configs folder itself, instead of asking `Config.source()` or `Config.map(...)`.
- `WordsInCode` (2027-01-02): finds Auto-pilot's words written in code again (a tool, a route tool or a text block made outside `tools/AutopilotTools.java`; the fresh reader's instructions are the one exception), and any page script or Java file holding a copy of a text from a words file (`resources/configs/autopilot/words.json`) or a built-in card file (`configs/catalog/`).
- `SharedState`: finds a public static field that can be set again, or a collection others could change.
- `AddOnIndependence`: finds an add-on's code naming a sibling add-on's folder, Java package or served files, or an `addon.json` that requires something (add-ons stay independent; only an add-on's own inner folders may need it).
- `FixedColours` (2026-12-30): counts the colours written by hand (a hex colour, an rgb() or rgba()) in each folder of the page scripts and styles, and in each add-on's style sheets; none may have more than it had after the colour themes' step 8.
- `CardColumns`: finds a card that is a grid but doesn't say how wide its column is, so its contents would hang over its edge (2026-12-30)
- `HelpTexts` (2026-12-31): reads every help-texts file and the page code: an id used with no entry, an entry used nowhere, an id twice or not starting with its file's area, a named blank not filled, a first line over 18 words, more than three points, HTML, and plain words in `help()` outside the list `PLAIN_WORDS`. Also used by `HelpTextsTests`.
- `PageNames`: finds two page scripts giving one name to different things, and an add-on calling a function only another add-on has (2026-12-26: what two add-ons need lives in `static/js`).

## Depends on

`testsupport.helpers`.

## Used by

`web.basics`.

## Tests

No tests of its own. It is used by `LayoutGuardTests` in `src/test/java/pixelstudios/web/basics/`.
