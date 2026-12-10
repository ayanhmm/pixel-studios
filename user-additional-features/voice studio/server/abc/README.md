# Voice studio: ABC notation

Reads a tune written as text into notes and chords. Nothing in the text runs; what isn't understood is refused with its line.

## Classes

- `AbcNotation`: the reader.
- `AbcKeys`: keys, note names and chord symbols.
- `AbcValues`: a metre, a fraction, a tempo, a note's length and pitch.

## Depends on

`api`, and the studio's `util`.

## Used by

`validation`, `service`, `synth`.

## Tests

`voice studio/test/` (through the running studio) (`AbcTunesTests`).
