# Small helpers

Small tools used everywhere. This package uses nothing else in the studio.

## Classes

- `SlowTools`: the tools waiting for the person's word (listed for the page, answered keep or stop)
- `Util`: maps, text, ids, times, files, running programs. A program it runs is never cut off on its own: past its usual time (30 minutes, or 6 hours for a render) `SlowTools` asks the person on the page whether to keep waiting or stop it, and with no answer it goes on. It is never left running when the call ends; `withToolAdvice` turns ffmpeg's "No such filter" into a line that says what to install.
- `Log`: the studio's one logger (Java's `java.util.logging`): the terminal as before, and `user-data/logs/studio.0.log` with time and level once the data folder is known. Level from `log_level` in server.json or `PIXEL_STUDIOS_LOG_LEVEL`.
- `Lazy`: a value made at its first use, once; `Lazy.proxy` hands over a service (an interface) that is made at its first call.
- `MacTurn`: the one turn on this Mac that voices, scenes and video builds, background removal and painting share, in that order of need; a picture being painted is never cut off (2026-12-29).
- `Json`: reads and writes JSON (Java has none built in).
- `Net`: requests to outside sites, and downloads from them (each address checked, the whole download under one time limit).
- `PinnedResolverProvider`: Java's name lookups, with a name `Net` checked for a download pinned to the addresses it checked (so a name server can't answer something else to the download). `run.sh` writes `META-INF/services/java.net.spi.InetAddressResolverProvider` into the build so Java uses it.
- `Keys`: field names in saved JSON, requests and replies that several parts use. Changing a value changes the saved format.
- `FileTypes`: what kind of file a path is.
- `Fonts`: the fonts the studio draws text in, by where macOS or Windows keeps them.
- `Computer`: which kind of computer this is, and its words (this Mac / this PC, Finder / File Explorer, ⌘ / Ctrl). `PIXEL_STUDIOS_COMPUTER=windows` shows a Mac the Windows words, for checking.
- `ProgramFinder`: where programs are: Chrome (or Edge on Windows), one by its name on the PATH, Python and a `.venv`'s Python.
- `Desktop`: opens a page or a folder, or shows a file in Finder or File Explorer.
- `PrivateFile`: a file only the owner may open (0600; an access list on Windows), and one file taking another's place.
- `Probe`: asks `ffprobe` about a media file.
- `ImageTool`: a picture's size, and saving it again as JPEG or PNG, shrunk. macOS's `sips` on the Mac; Java's ImageIO (with `ffmpeg` for WebP and HEIC) where `sips` is missing.
- `Ranges`: whether a number is in its range.
- `Who` (2027-01-02): who is asking, passed from a route to its service and on to a store; always `Who.OWNER` until there is a sign-in.
- `StorageException` (2027-01-02): a store that can't be read or written, in plain words; `StorageException.Changed` when a save came from an older version (answered 409).

## Depends on

No other package of the studio.

## Used by

`addons`, `ai`, `ai.service`, `ai.validation`, `app`, `bin.service`, `catalog`, `catalog.api`, `catalog.service`, `catalog.validation`, `config`, `connections`, `connections.api`, `connections.service`, `connections.validation`, `http`, `imports`, `imports.service`, `imports.validation`, `instructions`, `instructions.service`, `projects`, `projects.service`, `projects.validation`, `queues`, `queues.api`, `scenes`, `scenes.validation`, `store`, `store.backup`, `templates`, `templates.service`, `templates.validation`, `videos`, `videos.api`, `videos.service`, `videos.validation`, `voices`, `web`. Many of the add-ons (`pixelstudios.addons.<name>`, in `user-additional-features/`).

## Tests

`ImageToolTest` (in `src/test/java/pixelstudios/util/`, run with `src/test/run.sh unit`) checks `ImageTool`'s ImageIO way; `ComputerTest` what differs on Windows; `LogTest` the logger and its file; `LazyTest` lazy values and services; `NetTest` the refused addresses, the pinned names and a download's time limit. The rest is exercised by all the other tests.
