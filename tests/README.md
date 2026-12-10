# Tests

One command: `/usr/local/bin/python3 tests/api_test.py` (all groups), or name groups, or `--changed`.

- `api_test.py` starts a studio on a temporary data folder and runs the groups.
- `order.py` lists every group in the order the suite runs them. A new group is added there.
- `areas/<area>/` the groups, by what they test. `helpers/` what several of them share. `data/` expected results.
- `testmap.py`, `make_test_map.py`, `MapTracer.java`, `test-map*.json` work out which groups a change needs.
