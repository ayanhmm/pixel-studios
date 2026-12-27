# Dev test studio

Test cases for the studio itself: short steps an AI agent, or a person, can follow to check that a part still works, with what should be seen at the end and why the case exists (2026-12-27, the owner's design). Nothing here runs by itself: an agent reads a case, follows it and saves what it saw.

- **Where it is:** Site Settings → Developer tools → Dev test studio → Open, and only there (not in the left menu, the Workshop or the command palette). Its page is `/addon/dev-test-studio`, with `?folder=…` for a folder and `/addon/dev-test-studio/<case>` for a case.
- **A case:** `{id, name, description, folders: ["Workshop/Drawing desk"], start, steps: [...], expect, clean_up, covers: [...]}`. A folder is a path; a case can be in several without being copied.
- **Built in or yours:** cases in `test-cases/*.json` come with the studio (one file for each area). The user's own are in `user-data/cases/`; changing a built-in one keeps a copy there, with the same id, that wins over it.
- **Results:** `user-data/results/<case>.json`, the 40 newest, each with a date, pass / fail / blocked, one line of why, who ran it and perhaps a screenshot (`user-data/screenshots/`). A pass counts for 30 days, or until the case changes; a fail stays until it is run again.
- **Agents:** Auto-pilot's group "Testing the studio" (offered over MCP): `list_test_cases`, `open_test_case`, `save_test_result`, `add_test_case`, `change_test_case`.
- **Off or taken away:** the row in Site Settings goes; the user's cases and results stay in `user-data`.

## Writing a case

- 3 to 8 steps, one thing in each, with the words that are on the screen. "What you should see" must let anyone tell a pass from a fail: never "it looks fine".
- The description says why it is here: what went wrong once, and when. These files are public: say "the owner", with no names, accounts or paths of a computer.
- Things a case makes are called "TEST …", and Clean up says to delete them.
- When the studio changes, its cases change with it: what to do when is in [when-you-add-something.md](../../docs/creation-context/when-you-add-something.md), *Test cases*. Keep a case's `id`: results and the notes point to it.
- Cases don't replace the automatic tests in `src/test/`: what a program can check well belongs there.

## Folders

- `server/`: the routes, the rules and the files. `page/`: the page and the row in Site Settings. `test-cases/`: the built-in cases. `test/`: its tests.
