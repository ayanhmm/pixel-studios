# The test map (generated)

Made by `src/test/run.sh --make-map`; don't edit these by hand. `src/test/run.sh --make-map --check` says whether they are out of date.
On a pull request, GitHub's map job (`.github/workflows/tests.yml`) rebuilds them on a Mac runner when they are out of date and pushes them to the PR's branch.

- `test-map.json`, `test-map-methods.json`: which test groups to run for which changed file (`--changed`, `--files`).
- `test-trace.tsv`, `test-trace-stamp.json`: the saved record of a traced run the map is rebuilt from.
