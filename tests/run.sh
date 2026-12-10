#!/bin/bash
# The tests: tests/run.sh [group…] [--keep]
# Builds the test code (plain javac, no libraries) into a temporary folder and runs it. The studio it tests is built into
# another temporary folder, so a studio running from this folder is never touched.
set -e
cd "$(dirname "$0")/.."

if [ -z "$JAVA_HOME" ]; then
  JAVA_HOME="$(/usr/libexec/java_home -v 21+ 2>/dev/null || true)"
fi
JAVAC="${JAVA_HOME:+$JAVA_HOME/bin/}javac"
JAVA="${JAVA_HOME:+$JAVA_HOME/bin/}java"

OUT="$(mktemp -d "${TMPDIR:-/tmp}/pixelstudios-testcode-XXXXXX")"
trap 'rm -rf "$OUT"' EXIT
find tests/runner tests/helpers tests/areas -name '*.java' -print0 | xargs -0 "$JAVAC" --release 21 -encoding UTF-8 -d "$OUT"
[ "$1" = "--build-only" ] && exit 0

"$JAVA" -Djdk.httpclient.allowRestrictedHeaders=host -Dps.root="$PWD" -Xmx384m -cp "$OUT" runner.Main "$@"
