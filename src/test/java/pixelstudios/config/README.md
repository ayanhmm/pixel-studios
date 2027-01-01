# config (tests)

Unit tests for the package `pixelstudios.config`, in the same package so they can reach what it keeps to itself.

- `ConfigSourceTest`: the registry reads only through its `ConfigSource`: the JSON files and the same entries kept in
  memory load the same registry; `Config.map` falls back to its default; each entry's label (page or server).
- `MemoryConfigSource`: config entries kept in memory, the stand-in the tests use.
