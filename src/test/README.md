# Tests

Tests of the studio's HTTP API and unit tests of its classes, in Java with no libraries (rewritten from Python on 2026-12-10).

```
src/test/run.sh                      # every group (about 8 minutes)
src/test/run.sh basics projects      # only some groups
src/test/run.sh --changed            # the groups that run what changed since the last passing run
src/test/run.sh --changed --list     # only say which groups those are
src/test/run.sh --full               # the whole suite (--changed does this by itself every 7 days or 10 runs)
src/test/run.sh --make-map           # rebuild the test map after adding a group or a source file
```

They start the studio on a temporary data folder with stand-in Instagram, Google, Openverse, Commons and LottieFiles
sites, so nothing goes outside and user-data/ is never touched. Needs Java 21+, ffmpeg and macOS.

On GitHub (`.github/workflows/tests.yml`) they run on Linux for every pull request and every push to `master`, after
`src/test/check-pages.sh` (every page file parses). Off a Mac, a group listed in `Order.MAC_ONLY` and a part wrapped
in `Env.macOnly(…)` are skipped and listed at the end, and a stale test map is a warning, not a failure (only the Mac
rebuilds it). `PS_TEST_CHROME` points the Chrome checks at another Chrome.

What is where:

- `java/`: the API and unit tests, and what runs them (`java/testsupport/`).
- `resources/`: expected results and files the tests feed in.
- `frontend/selftest/`: the page's own checks. The studio serves them at `/selftest/` and the page runs them when opened with `?selftest=1` (group `page_checks`).
- `test-map/`: which groups a change needs (generated).
- `run.sh`: builds the test code into a temporary folder and runs it.
- `check-pages.sh`: `node --check` on every page file, the studio's and each add-on's.

An add-on's tests are in its own folder: `test/java/`, `test/resources/` and `test/frontend/`. The earlier Python tests are in `archive/deprecated-python-based-tests/` at the top, kept as they were and not run any more.
