# Unit tests: voice studio

Call the add-on's classes directly: no studio started, no ffmpeg, an empty data folder.

## Classes

- `VoiceStudioValidatorsTest`: what is accepted and refused.
- `VoiceStudioDaoTest`: its files.
- `VoiceStudioServicesTest`: its services, where no sound has to be made.
- `MusicBedBeatTest`: (2026-12-30) the music bed's beat and volumes; old settings make the same bytes as before.

## Depends on

`validation`, `dao`, `service` of the add-on, and `testsupport.helpers`.

## Used by

The `unit` group (`testsupport.unit.UnitGroups`).

## Tests

These are the tests.
