# Unit tests: locally hosted models

Tests how a local model's start command is put together.

## Classes

- `ModelRunnerTest`: the model's folder goes into its start command as one quoted shell word, so a name with spaces, quotes or `$(…)` is passed whole and never run.

## Depends on

`testsupport.helpers`, `ai`.

## Used by

`testsupport.unit`.

## Tests

These are unit tests. Run them with `src/test/run.sh unit`; `testsupport.unit.UnitGroups` calls them. The code they test is `src/main/java/pixelstudios/ai/ModelRunner.java`. They run `/bin/sh`.
