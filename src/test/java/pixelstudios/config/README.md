# config (tests)

Unit tests for the package `pixelstudios.config`, in the same package so they can reach what it keeps to itself.

- `ConfigSourceTest`: the registry reads only through its `ConfigSource`: the JSON files and the same entries kept in
  memory load the same registry; `Config.map` falls back to its default; each entry's label (page or server).
- `SourceListTest` (2027-01-02): where a Catalog item came from: `sources.json` and each library's own give the same names and tags as the copies they replaced; a made-up library's folder adds its entry with no other change.
- `MemoryConfigSource`: config entries kept in memory, the stand-in the tests use.
