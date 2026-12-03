#!/bin/bash
# Build (only when the Java sources changed) and start Pixel Studios.  ./run.sh [--open]
# Needs Java 21+ (javac) and ffmpeg. No libraries, no Maven: plain javac into build/classes.
set -e
cd "$(dirname "$0")"

if [ -z "$JAVA_HOME" ]; then
  JAVA_HOME="$(/usr/libexec/java_home -v 21+ 2>/dev/null || true)"
fi
JAVAC="${JAVA_HOME:+$JAVA_HOME/bin/}javac"
JAVA="${JAVA_HOME:+$JAVA_HOME/bin/}java"

# The studio's sources, and each add-on's server part (user-additional-features/<folder>/server/*.java, 2026-12-03):
# an add-on folder added or taken away changes the list, so it's built again. (Folder names may have spaces.)
STAMP=build/classes/.built
ADDONS_DIR="${PIXEL_STUDIOS_ADDONS:-user-additional-features}"
# Only add-ons in their proper places are built (the same rule as AddOns.folders): directly in the add-ons folder, or
# directly in the "user-accessible-…" folder such an add-on's addon.json "holds", and so on down.
addon_sources() {
  [ -f "$1/addon.json" ] || return 0
  [ -d "$1/server" ] && find "$1/server" -name '*.java'
  local held inner
  held="$(sed -n 's/.*"holds"[[:space:]]*:[[:space:]]*"\(user-accessible-[a-z-]*\)".*/\1/p' "$1/addon.json")"
  [ -n "$held" ] && for inner in "$1/$held"/*/; do addon_sources "${inner%/}"; done
  return 0
}
sources() {
  find src/main/java -name '*.java'
  local d
  for d in "$ADDONS_DIR"/*/; do addon_sources "${d%/}"; done
  return 0
}
LIST="$(sources | sort)"
if [ ! -f "$STAMP" ] || [ "$LIST" != "$(cat build/classes/.sources 2>/dev/null)" ] \
   || [ -n "$(find src -name '*.java' -newer "$STAMP" 2>/dev/null)" ] \
   || { [ -d "$ADDONS_DIR" ] && [ -n "$(find "$ADDONS_DIR" -path '*/server/*.java' -newer "$STAMP" 2>/dev/null)" ]; }; then
  echo "Building Pixel Studios…"
  rm -rf build/classes
  mkdir -p build/classes
  printf '%s\n' "$LIST" | tr '\n' '\0' | xargs -0 "$JAVAC" --release 21 -Xlint:all -Werror -encoding UTF-8 -d build/classes
  printf '%s' "$LIST" > build/classes/.sources
  touch "$STAMP"
fi
[ "$1" = "--build-only" ] && exit 0

# Small memory settings: it's a light server on an 8 GB Mac. Videos are streamed, never held in memory.
exec "$JAVA" -Xms32m -Xmx256m -XX:+UseSerialGC -XX:TieredStopAtLevel=1 -Xss512k \
  -cp build/classes pixelstudios.Main "$@"
