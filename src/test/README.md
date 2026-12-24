# Tests

Tests of the studio's HTTP API and unit tests of its classes, in Java with no libraries (rewritten from Python on 2026-12-10).

```
src/test/run.sh                      # every group (about 8 minutes)
src/test/run.sh basics projects      # only some groups
src/test/run.sh --changed            # the groups that run what changed since the last passing run
src/test/run.sh --changed --list     # only say which groups those are
src/test/run.sh --full               # the whole suite (--changed does this by itself every 7 days or 10 runs)
src/test/run.sh --make-map           # rebuild the test map after adding a group or a source file
src/test/run.sh --make-map --check   # only say whether the map is out of date
```

On a pull request GitHub rebuilds the map and runs the tests (below), so sessions don't run `--make-map` or the whole
suite themselves any more (the owner, 2026-12-16); a quick run of a few groups is fine.

They start the studio on a temporary data folder with stand-in Instagram, Google, Openverse, Commons and LottieFiles
sites, so nothing goes outside and user-data/ is never touched. Needs Java 21+, ffmpeg and macOS.

On GitHub (`.github/workflows/tests.yml`) they run on Linux for every pull request and every push to `master`, after
`src/test/check-pages.sh` (every page file parses). Off a Mac, a group listed in `Order.MAC_ONLY` and a part wrapped
in `TestEnvironment.macOnly(…)` are skipped and listed at the end, and a stale test map is a warning, not a failure. Before them, a
Linux runner rebuilds a PR's map when it is out of date and pushes it to the PR's branch. A PR numbered 5, 10, 15, … runs the
whole suite and a full map rebuild; other PRs run only the groups their changed files need. `PS_TEST_CHROME` points the
Chrome checks at another Chrome.

On a real Windows machine (`.github/workflows/windows.yml`, 2026-12-24) GitHub starts the studio with `run.bat` and runs every group, in six parts side by side; `windows-models.yml` sets the local models up there when their files change.

What is where:

- `java/`: the API and unit tests, and what runs them (`java/testsupport/`).
- `resources/`: expected results and files the tests feed in.
- `frontend/selftest/`: the page's own checks. The studio serves them at `/selftest/` and the page runs them when opened with `?selftest=1` (group `page_checks`).
- `test-map/`: which groups a change needs (generated).
- `windows/`: the checks for a real Windows machine.
- `run.sh`: builds the test code into a temporary folder and runs it.
- `check-pages.sh`: `node --check` on every page file, the studio's and each add-on's.

An add-on's tests are in its own folder: `test/java/`, `test/resources/` and `test/frontend/`. The earlier Python tests are kept in `archive/deprecated-python-based-tests/`: they are not run any more, but the owner wants them there. Never delete `archive/` (owner, 2026-12-24). The map rules ignore `archive/**`.
