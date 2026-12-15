# Lip sync

Works out a talking character's mouth shapes from its voice's timed words: the sounds of each word, then the nine mouth shapes of Rhubarb Lip Sync's scheme (A to H, and X at rest), spread over the word's time. Plain Java; no outside program.

## Classes

- `Phonemes`: a word's sounds. English from the CMU pronouncing dictionary (`src/main/resources/lipsync/`); Hindi in Devanagari by its spelling rules; Hindi in Latin letters, and English words the dictionary lacks, by letter rules.
- `MouthShapes`: sounds to mouth shapes over a word's time ({at, shape}, at from the word's start).
- `SoundEnergy`: where a WAV voice really has sound (loudness per 10 ms); a word's mouth stops at its last sound (`mouth_len`), not at whisper's word end (2026-12-15).
- `MouthCache`: a voice's shapes, worked out once and kept beside its audio (`<audio>.mouth.json`). Only an audio that is there, inside user-data, gets a file beside it (2026-12-15 review: a missing voice used to get a stray file).

## Depends on

`config`, `util`.

## Used by

`videos` (a scene as sent to the page gets its words' shapes), `catalog.service` and `voices` (an audio deleted, or a voice made again, takes its saved shapes with it into Recently deleted).

## Tests

Unit tests: `src/test/java/pixelstudios/lipsync/` (`LipSyncTest`), run with `src/test/run.sh unit`.
