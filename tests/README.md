# Tests

Black-box tests of the studio's HTTP API, in Java with no libraries (rewritten from Python on 2026-12-10).

```
tests/run.sh                      # every group (about 8 minutes)
tests/run.sh basics projects      # only some groups
tests/run.sh --changed            # the groups that run what changed since the last passing run
tests/run.sh --changed --list     # only say which groups those are
tests/run.sh --full               # the whole suite (--changed does this by itself every 7 days or 10 runs)
tests/run.sh --make-map           # rebuild the test map after adding a group or a source file
```

They start the studio on a temporary data folder with stand-in Instagram, Google, Openverse, Commons and LottieFiles
sites, so nothing goes outside and user-data/ is never touched. Needs Java 21+, ffmpeg and macOS.

- `run.sh` builds the test code into a temporary folder and runs it.
- `runner/` starts the studio and runs the groups; `runner/map/` decides which groups a change needs.
- `areas/<area>/` the groups, by what they test.
- `helpers/` what several areas share.
- `data/` expected results and files the tests feed in.
- `test-map*.json`, `test-trace*` belong to the test map (`runner/map/` makes them).
- `deprecated-python-based/` the earlier Python tests, kept as they were. They are not run any more.
