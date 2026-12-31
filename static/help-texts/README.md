# static/help-texts/

The words of every "?" button in the main studio. One JSON file per area of the site; the file's name is the area, and
every id in it starts with that area and a dot (`clips-editor.timeline`). The studio sends all of them to the page in one
script (`/help-texts.js`, made by `HelpTextFiles.java`) before the first draw, so no "?" waits for a request.

Add-ons keep their own texts in their own folder, named in their `addon.json` under `"help_texts"`; the area of those ids
is the add-on's id. Core never holds an add-on's texts.

How to write one, and the fields an entry can have: docs/creation-context/how-to-write-a-question-mark.md.
To read every text on one page: `src/main/tools/help-proof/help-proof.sh` (Windows: `help-proof.bat`).

| File | Area |
|---|---|
