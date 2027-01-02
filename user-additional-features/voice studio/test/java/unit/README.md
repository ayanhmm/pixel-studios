# Unit tests: voice studio

Call the add-on's classes directly: no studio started, no ffmpeg, an empty data folder.

## Classes

- `VoiceStudioValidatorsTest`: what is accepted and refused.
- `VoiceStudioDaoTest`: its files.
- `VoiceStudioServicesTest`: its services, where no sound has to be made.
- `ReadyMadesTest` (2027-01-02): the moods and sound starters read from their cards, a wrong card refused, and the instruments' and sources' names (one for each id the server plays, a picture for each in the page).
- `MusicBedBeatTest`: (2026-12-30) the music bed's beat and volumes; old settings make the same bytes as before.

## Depends on

`validation`, `dao`, `service` of the add-on, and `testsupport.helpers`.

## Used by

The `unit` group (`testsupport.unit.UnitGroups`).

## Tests

These are the tests.
