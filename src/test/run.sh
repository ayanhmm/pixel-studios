#!/bin/bash
# The tests: src/test/run.sh [group…] [--keep]
# Builds the test code (plain javac, no libraries) into a temporary folder and runs it. The studio it tests is built into
# another temporary folder, so a studio running from this folder is never touched.
set -e
cd "$(dirname "$0")/../.."

if [ -z "$JAVA_HOME" ]; then
  JAVA_HOME="$(/usr/libexec/java_home -v 21+ 2>/dev/null || true)"
fi
JAVAC="${JAVA_HOME:+$JAVA_HOME/bin/}javac"
JAVA="${JAVA_HOME:+$JAVA_HOME/bin/}java"

OUT="$(mktemp -d "${TMPDIR:-/tmp}/pixelstudios-testcode-XXXXXX")"
trap 'rm -rf "$OUT"' EXIT
ROOT="$PWD"
if command -v cygpath >/dev/null; then OUT="$(cygpath -m "$OUT")"; ROOT="$(cygpath -m "$PWD")"; fi   # Windows' own names for them
# The test code: src/test/java, and each add-on's test/ folder; with the studio's and add-ons' own sources, for the
# unit tests.
# (2026-12-24) The list goes to javac in a file: Windows (Git Bash) can't take a command line that long.
{ find src/main/java src/test/java -name '*.java'
  find user-additional-features -name '*.java' \( -path '*/test/*' -o -path '*/server/*' \) -not -path '*/user-data/*'; } | sed 's/.*/"&"/' > "$OUT/sources.txt"
"$JAVAC" --release 21 -encoding UTF-8 -d "$OUT" "@$OUT/sources.txt"
mkdir -p "$OUT/META-INF/services"   # the studio's own name lookups for the unit tests too, as run.sh sets them up
printf 'pixelstudios.util.PinnedResolverProvider\n' > "$OUT/META-INF/services/java.net.spi.InetAddressResolverProvider"
[ "$1" = "--build-only" ] && exit 0

"$JAVA" -Djdk.httpclient.allowRestrictedHeaders=host -Dps.root="$ROOT" -Xmx384m -cp "$OUT" testsupport.runner.Main "$@"
