#!/bin/bash
# The page's JavaScript parses: src/test/check-pages.sh (node --check on every page file, the studio's and each add-on's).
# Run in CI before the tests (2026-12-15); needs node.
set -e
cd "$(dirname "$0")/../.."
n=0; bad=0
while IFS= read -r -d '' f; do
  n=$((n + 1))
  node --check "$f" || { bad=$((bad + 1)); echo "  does not parse: $f"; }
done < <(find static user-additional-features -name '*.js' -not -path '*/user-data/*' -not -path '*/node_modules/*' -print0 | sort -z)
echo "page syntax: $n files, $bad that don't parse"
[ "$bad" -eq 0 ]
