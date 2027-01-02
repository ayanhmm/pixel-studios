# Agent autopilot: its files

Where the add-on's own files are, and reading and writing them. Auto-pilot's are in the add-on's `user-data/autopilot/` (a studio on other data uses that folder's `autopilot/`; `PIXEL_STUDIOS_AUTOPILOT_DATA` names one).

## Classes

- `AutopilotData`: the data folder, `providers.json`, `keyrest.json` (the keys themselves are in the studio's one keys file, `connections.KeysFile`, as `autopilot/<provider>`; the old `keys.json` is moved there once, at start), `settings.json`, `rules.md`, `usage.json`, and the lock for them.
- `AutopilotChoices`: the settings, typed.
- `ChatDao`: `chats/` and `chats/deleted/`.
- `ScriptInboxDao`: the script inbox, `user-data/work/agent-scripts/` with `done/` and `discarded/`.
- `PresetDao`: the add-on's `resources/configs/providers.json`.
- `AutopilotWords` (2027-01-02): Auto-pilot's words, read once at start through the studio's config source from the add-on's `resources/configs/autopilot/words.json` and the one in each functionality folder: the tools' descriptions, progress lines and settings, the groups' names, and the longer texts (`parts`, which a text names as `{{name}}`). Problems (an entry with no id, an id twice) are named in the log. It never decides who may use a tool.
- `WorkflowDao`: (2026-12-19) workflows (`workflows/wf-….json`, deleted ones in `workflows/deleted/`), runs (`workflows/runs/run-….json`) and the starters in the add-on's `resources/workflows/`.

## Depends on

`api`; the studio's `addons`, `config`, `store`, `store.dao`, `util`.

## Used by

`llm`, `tools`, `chat`, `validation`, `service`, `web`, and the tool group `reading the studio`.

## Tests

`test/java/unit/AutopilotDaoTest.java`, and `test/java/unit/AutopilotWordsTest.java` (the words and the tools go together, both ways; a words file can't change a permission).
