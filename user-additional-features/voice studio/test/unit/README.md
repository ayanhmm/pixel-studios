# Unit tests: voice studio

Call the add-on's classes directly: no studio started, no ffmpeg, an empty data folder.

## Classes

- `VoiceStudioValidatorsTest`: what is accepted and refused.
- `VoiceStudioDaoTest`: its files.
- `VoiceStudioServicesTest`: its services, where no sound has to be made.

## Depends on

`validation`, `dao`, `service` of the add-on, and `testsupport.helpers`.

## Used by

The `unit` group (`testsupport.unit.UnitGroups`).

## Tests

These are the tests.
