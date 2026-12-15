# The earlier Python tests (not run any more)

> **Frozen (2026-12-11).** These Python tests are not maintained and may not match the current code. The tests that run
> are in Java (`src/test/run.sh`). Anyone who needs these is welcome to update them.

The tests as they were until 2026-12-10, when they were rewritten in Java (now `src/test/run.sh`). Kept unchanged, at the owner's
word; new tests are written in Java only, so these fall behind as the studio changes.

They expect to sit directly in `tests/`. To run them again, do it on a scratch copy of the app: copy this folder's
contents over that copy's `tests/`, then `/usr/local/bin/python3 tests/api_test.py`.
