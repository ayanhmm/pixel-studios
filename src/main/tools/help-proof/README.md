# src/main/tools/help-proof/

The proofreading page for the "?" help texts. `help-proof.sh` (macOS) or `help-proof.bat` (Windows) runs
`HelpProof.java` as one source file with Java 21, the same Java the studio needs, and writes
`user-data/help-proof.html`: every help text, the studio's (`static/help-texts/`) and every add-on's (the file its
`addon.json` names under `"help_texts"`, turned on or not), grouped by area, in full with More, its id and its file.

The page is made fresh each run. Never edit it by hand and never commit it (`user-data/` is not in git).
