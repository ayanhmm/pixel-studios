# Unit tests of `pixelstudios.ai`

- `CutoutCleanTest` (2026-12-29): a cut-out's clean-up on pictures drawn in the test: gaps in hair, the whites of the eyes on several skin tones (drawn and with noise), the edge's colour, specks and a held object, a background close to the hair; a card's generate settings without the switch keep their sig. Run with `src/test/run.sh unit`.
- `IdeaStoreTest` (2027-01-02): the same rules for the ideas' store on files (`JsonIdeaStore`) and in memory (`MemoryIdeaStore`, here): copies, versions, a save from an older version refused, the same id twice refused, removing; on files, one file per idea read again.
- `MemoryIdeaStore`: the ideas' store kept in memory only, the stand-in those tests use.
