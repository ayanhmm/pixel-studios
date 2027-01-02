# config (tests)

Unit tests for the package `pixelstudios.config`, in the same package so they can reach what it keeps to itself.

- `ConfigSourceTest`: the registry reads only through its `ConfigSource`: the JSON files and the same entries kept in
  memory load the same registry; `Config.map` falls back to its default; each entry's label (page or server).
- `SourceListTest` (2027-01-02): where a Catalog item came from: `sources.json` and each library's own give the same names and tags as the copies they replaced; a made-up library's folder adds its entry with no other change.
- `MemoryConfigSource`: config entries kept in memory, the stand-in the tests use.
- `LimitsTest` (2027-01-02): limits.json is whole, each limit has its code and the other way round, the numbers are the old ones, a wrong value gives today's number, and the page and the server both read each one.
- `FontsTest` (2027-01-02): fonts.json holds the server's old table and the notes' old fonts field by field, a wrong entry is skipped, an unknown font draws in the usual one.
- `ColourThemesTest` (2027-01-02): colour-themes.json holds the old ready themes and meaning colours, in order, a wrong theme is named, and the page no longer writes them.
CardFilesTest.java — the built-in Catalog cards in configs/catalog/ (the studio's and the add-ons'): they load whole, ids once, in order, an add-on's with it, a bad one named and left out, and the old lists not in code again.
