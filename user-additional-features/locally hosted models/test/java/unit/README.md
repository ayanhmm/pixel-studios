# Unit tests: locally hosted models

## Classes

- `ModelRunnerTest`: a model's start command gets its folder whole (spaces, quotes and `$(…)` in it are never run), and a saved command that names a host by its old place in the app finds it in `user-accessible-models/`, still as one shell word.

## Depends on

`testsupport.helpers`, and the add-on's `service`.

## Used by

`testsupport.unit`.

## Tests

These are unit tests. Run them with `src/test/run.sh unit`; `testsupport.unit.UnitGroups` calls them. They run `/bin/sh`.
