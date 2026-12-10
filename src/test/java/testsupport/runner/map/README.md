# The test map

`tests/test-map.json` says which groups run for which file.

- Using it (`--changed`, `--files`): `Choose`, `TestMap`, `Stamp` (what changed since the last passing run).
- Building it (`--make-map`): `MakeMap`, `JavaEntries` (Java, by method, from a traced run), `OtherEntries` (other
  files, by who reads them), `Rules` (the few hand-made choices), `SavedTrace`, `GroupSources`.
- `JavaMethods` and `AppFiles` serve both.
