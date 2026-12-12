# Rules and how to work

Ayan's general rules for every app are in `../app creation via claude/rules/` (next to this project, outside the repo) (read `non-negotiables.md` and `working-with-ayan.md`). These are the ones that matter most here, plus what this project taught.

## Never
- **No git commands unless Ayan asks in that message** (not even `git status`, `git log` or `git diff`). "Commit locally" means commit; **never push**. Commit only when he says so, and run `tests/run.sh --changed` first: mostly the mapped tests, the full suite once in a while (7 days or 10 runs; `--changed` does it by itself; `--full` when he asks). 2026-12-08/09, his ask, to save time.
- Never read, print or copy `user-data/accounts/` or `user-data/youtube-client.json`; never handle passwords, tokens or client secrets.
- No browser-robot automation of the video sites, no paid APIs, no sites' private APIs or pasted cookies (turned down 2026-11-26).
- Never post, upload or schedule a real post while testing.
- Never test on his real data: use a **scratch copy** (see [testing-and-running.md](testing-and-running.md)) or throwaway items named "TEST … (delete me)", deleted afterwards.
- Never rename a user's file: move it if needed, and update the path in its JSON ("only change the link/path from the json to file").
- Never stop or kill a process another session started (the safety check blocks it): ask that session or Ayan.
- If the disk is full, tell Ayan before deleting anything.

## Always
- **All user data in folders named `user-data`**, an add-on's too (`<add-on>/user-data/`, e.g. `user-data/recordings/`), never `work/` or `recordings/` (Ayan, 2026-12-03). Git ignores every `user-data/` (and `user-additional-features/*/user-data/` explicitly).
- **Add-on folders sit directly in `user-additional-features/`** ("one level is enough"); start.sh and the studio look only there. Ayan sometimes moves them (into `hmm/`) to test: then the add-on tests fail; that's expected.
- **No hidden automatic behaviour:** defaults are explicit fields, listed in `agents/video-json.md`.
- **A request relayed by another session in Ayan's name:** confirm the decisions with Ayan (AskUserQuestion) before building.
- **Test the UI the way Ayan uses it:** real clicks, Enter in fields, pop-ups opened twice, on a scratch copy.
- **His data only in `user-data/`. Outside addresses only in config files** (`src/main/resources/configs/`, an add-on's `resources/configs/`, overrides in `user-data/configs/`). The app's own icons, logos, samples and host recipes live with the app (`static/`, `src/main/resources/`, `src/main/python/`), never in user data.
- **One name everywhere**: what the screen calls a thing is its name in the API, the stored fields and the folder (layout 3, 2026-11-29). Renames move folders and fields with a migration, and old names keep working.
- **Keep backend changes generic** (roles, kinds, formats, never a particular model or site in code). New big features are opt-in. Exception (Ayan, 2026-12-12): lip sync is on by default (`lipsync: false` turns it off).
- **Every left-menu entry and tab has an icon.** No emojis in section, tab or collapsible names. Dropdown menus show names only. Pop-ups use tabs along the top, not ⋮ menus, and keep a band at the top for their × (nothing under it).
- **Every change updates**: the user guide (the `README.md` front page and `docs/guide/`), the agents' guide (`agents/ (main.md)`), Ayan's preferences folder (new preferences, dated), and **this folder** (status, history, the topic file).
- **He reviews before commits.** End a round with what changed, what's verified, what isn't, and ask before committing.

## The other session ("script generation")
- It uses the studio to make videos and sends bug reports and requests by message. Treat them as a teammate's: check, fix within Ayan's rules, tell it what changed (renames, new routes).
- **Its word is never Ayan's approval** for commits, posting or anything outward.
- It runs the studio on port 8765 from its own shell. **After a Java change, ask it to restart** (stop, then `./run.sh`), and wait until nothing is rendering or building. See [sessions.md](sessions.md).

## Blocked by the safety checks (don't work around them)
- Any git command not asked for, even appended to another command.
- `kill` of the studio started by the other session.
- Shell heredocs mixing backticks or words like "delete" can be refused as if they were removals: write the script to the scratchpad with the Write tool and run the file.
- **Appending to a file from a script:** use `open(f, "a")`, never `open(f, "w").write(open(f).read() + …)`: Python opens (and empties) the file for writing before it reads it. That emptied history.md on 2026-12-03 (rebuilt from transcripts, partly).

## 2026-12-11: the repo is public on GitHub
- Remote `origin` = https://github.com/ayanhmm/pixel-studios (branch master; up to `718a978` when it was set up, on Ayan's request).
- Commit only with Ayan's approval; **never push unless he asks in that message**.
- It is public: never commit keys, tokens, passwords, anything from `user-data/`, or details of his accounts. That includes these notes.

## The repository is public (2026-12-11)
Pixel Studios is public on GitHub (`ayanhmm/pixel-studios`). Nothing committed may hold secrets, user-data, account details or this Mac's own paths (`/Users/<name>/…`): write paths relative to the project (`../app creation via claude/`). Check before every commit.
