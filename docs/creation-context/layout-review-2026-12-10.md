# Layout review after the package regrouping (2026-12-10)

**Done 2026-12-10:** all six fixed (status.md says how; two package pairs were kept on purpose). Not committed.

The owner: "why was this not done first time right? review once if everything else is done fine".

## Why the packages were missed in the tidy-up

The tidy-up plan (reorganise-plan-2026-12-10.md, decisions 1 and 2) recommended keeping most core classes and every add-on in the one `pixelstudios` package, so that about 445 members would not have to be made public. The owner's answer "bit of both, whatever is suited wherever" was taken as agreement, and the supervising session (Claude) recommended it and approved it. The checks after each batch were file sizes, READMEs, a compile and the tests; none checked that a file's package matched its folder. That check is now in the organise-codebase skill.

## What is fine now

- Every Java file's package matches its folder; no add-on is left in `pixelstudios`.
- The core never imports add-on code, and no add-on imports another add-on.
- Every addon.json `server` class exists; every script and style the page links exists.
- Only the vendored Sculta `edge.js` is over 500 lines (exempt).
- Very little repeated code: only imports, and the same 6-line folder check in six add-on `start.sh` files (each add-on must run alone).

## Findings

| # | Severity | What | Fix |
|---|---|---|---|
| 1 | Medium | **Packages depend on each other both ways (43 pairs).** The request and response types every route uses (`Api.Req`, `Api.Resp`, 768 uses) live in `pixelstudios.app.Api`, and `Main.ext` / `Main.VIDEO` in `Main`, so 48 files in every package import `app`. `util/Net.java` imports `app.Api`; `config/Config.java` imports store, ai and addons. The folders exist, but the layers don't: util and config should depend on nothing above them. | Move Req/Resp into a small `pixelstudios.http` package and `ext`/`VIDEO` into `util`; make `Config` only read settings; then break the remaining pairs one by one, counting them after each batch. |
| 2 | Medium | **Tests named by history, not by use.** `tests/areas/review_fixes/` holds 23 files named after review rounds (`Rv47Tests`, `Round1130hTests`…), plus `VoiceStudioDec8Tests`. `tests/areas/addons/` is 38 files in one folder instead of one folder per add-on. Someone looking for the film editor's tests can't find them by name. | Move each test into the area or add-on folder it checks, named by what it checks (the Python tests were the same; the Java port copied them 1:1). |
| 3 | Low | **About 80 code folders have no README**, almost all the `page/` and `server/` folders inside add-ons, plus `defaults/local-model-hosts/*` and `static/`. | Either a short README in each, or a written rule that an add-on's own README covers its page/ and server/ folders. The owner's call. |
| 4 | Low | **37 live files are between 300 and 500 lines** (the aim is under 300). Largest: MusicBeds 469, Variants 463, ProjectImport 452, Clips 406, Movements 398, AddOns 398. Within the hard limit. | Split the largest when they are next changed, or in one batch now. |
| 5 | Low | **Stale test instructions.** The handover `status.md` tells readers to run `tests/api_test.py` five times; code comments in `static/js/main.js:86`, `static/selftest/index.js:2` and `tests/helpers/p3_plan.js:1` name it too. | Point them to `tests/run.sh`. |
| 6 | Low | **Script code kept in a data folder.** `3d player/.../3d characters/user-data/custom-pieces/` holds `dress.py` and two older ~800-line copies of it (`dress.before-lighter-hair.py`, `dress.before-one-character.py`). | Leave the data there, but keep only the current script (older copies to the bin), or move the script next to the add-on's tools/ if it is code rather than data. The owner's call. |
