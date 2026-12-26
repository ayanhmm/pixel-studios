# Unit tests: agent autopilot

Fast tests of the add-on's files, checks and services. No studio is started; they use only the empty data folder the studio's `unit` group gives.

## Classes

- `AutopilotUnitTests`: runs them all (`AutopilotUnitTests.run()`).
- `AutopilotDaoTest`: chat files and the script inbox's files.
- `AutopilotValidatorsTest`: settings, providers, keys, chat names, scripts.
- `AutopilotServicesTest`: a provider's keys, the script inbox, a chat that isn't there.
- `AutopilotMemoryUnitTest`: model memory: records (made, reused, expired, per model and job), the model to stay on, the shortened history, the memory modes.
- `AutopilotFixesUnitTest`: word stems, tags, the same-name check, which warnings hold a build, the check before done, variants, Stop's signal, trimming old answers, the chat list's cache.
- `AutopilotWorkingVideoUnitTest`: (2026-12-19) the video a chat works on: its line in the instructions and the summary, reading it again before the closing message, "I couldn't review it" when a review was refused.

## Depends on

The add-on's `api`, `dao`, `validation`, `service`, `tools`, `chat`; `testsupport.helpers`.

## Used by

The studio's `unit` group (`testsupport.unit.UnitGroups`).

## Tests

These are the tests.
- `AutopilotInStepTest`: what must be added together: a page job on the server and on the page, a folder of tools and its on/off flag, a tool group and its name in the user guide (see `docs/creation-context/when-you-add-something.md`).
