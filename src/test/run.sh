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
# The test code: src/test/java, and each add-on's test/ folder; with the studio's and add-ons' own sources, for the
# unit tests.
{ find src/main/java src/test/java -name '*.java' -print0
  find user-additional-features -name '*.java' \( -path '*/test/*' -o -path '*/server/*' \) -not -path '*/user-data/*' -print0; } | xargs -0 "$JAVAC" --release 21 -encoding UTF-8 -d "$OUT"
mkdir -p "$OUT/META-INF/services"   # the studio's own name lookups for the unit tests too, as run.sh sets them up
printf 'pixelstudios.util.PinnedResolverProvider\n' > "$OUT/META-INF/services/java.net.spi.InetAddressResolverProvider"
[ "$1" = "--build-only" ] && exit 0

"$JAVA" -Djdk.httpclient.allowRestrictedHeaders=host -Dps.root="$PWD" -Xmx384m -cp "$OUT" testsupport.runner.Main "$@"
