# Unit tests: locally hosted models

## Classes

- `ModelRunnerTest`: a model's start command gets its folder whole (spaces, quotes and `$(…)` in it are never run), and a saved command that names a host by its old place in the app finds it in `user-accessible-models/`, still as one shell word.

## Depends on

`testsupport.helpers`, and the add-on's `service`.

## Used by

`testsupport.unit`.

## Tests

These are unit tests. Run them with `src/test/run.sh unit`; `testsupport.unit.UnitGroups` calls them. They run `/bin/sh`.
- `ModelRolesTest` (2027-01-02): the add-on's `resources/configs/lists/model-roles.json` names only the studio's roles (`ModelRole`), each once with a name and a line icon; every studio role is there or said to show as Other; a new model's role by section is in the list.
- `OfferedModelsTest` (2027-01-02): a message that names a model (“add one (goonj, Kokoro)”) takes the names from the hosts in `user-accessible-models/`, by role, each once; no message names them in its own words.
