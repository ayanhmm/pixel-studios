#!/usr/bin/env bash
# On GitHub only: shows what failed on the run's own page (as annotations), so it can be read without signing in.
# Used by both workflows (.github/workflows/). Give it the file with the tests' output.
out="$1"
# each failed group with its first lines, as an annotation
awk 'function put() { if (t != "" && n++ < 9) print "::error title=" t "::" substr(m, 1, 1500); t = "" }
  /^  FAIL  /{ put(); t = $2; m = ""; i = 0; next }
  /^  (PASS|SKIP)  |^--- server log|^java: /{ put(); next }
  t != "" && i++ < 7 { gsub(/%/, "%25"); m = m $0 "%0A" }
  END { put() }' "$out"
# (awk alone, not grep: grep finding nothing would fail this step when every test passed)
awk '/^  FAIL  /{ f = f " " $2 } END { if (f != "") print "::notice title=Failed groups::" f }' "$out"
awk '/^java: /{ after = 1; next } after && /^  - /{ m = m substr($0, 5) "%0A" } END { if (m != "") print "::notice title=Left out::" substr(m, 1, 1500) }' "$out"
grep '^java: ' "$out" | sed 's/^/::notice title=Result::/' || echo "::error title=No result::$(tail -15 "$out" | tr '\n' '|' | cut -c1-1500)"
