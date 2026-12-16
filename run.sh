#!/bin/bash
# Build (only when the Java sources changed) and start Pixel Studios.  ./run.sh [--open]
# Needs Java 21+ (javac) and ffmpeg. No libraries, no Maven: plain javac into build/classes.
# (code review 2026-12-08 #4) A build is made in a folder of its own and then swapped in, so a studio already running
# from build/classes never finds it emptied, and a failed build leaves the old classes as they were.
# PIXEL_STUDIOS_CLASSES builds into (and runs from) another folder instead: the tests use their own.
set -e
cd "$(dirname "$0")"

if [ -z "$JAVA_HOME" ]; then
  JAVA_HOME="$(/usr/libexec/java_home -v 21+ 2>/dev/null || true)"
fi
JAVAC="${JAVA_HOME:+$JAVA_HOME/bin/}javac"
JAVA="${JAVA_HOME:+$JAVA_HOME/bin/}java"

# The studio's sources, and each add-on's server part (user-additional-features/<folder>/server/*.java, 2026-12-03):
# an add-on folder added or taken away changes the list, so it's built again. (Folder names may have spaces.)
CLASSES="${PIXEL_STUDIOS_CLASSES:-build/classes}"
STAMP="$CLASSES/.built"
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
if [ ! -f "$STAMP" ] || [ "$LIST" != "$(cat "$CLASSES/.sources" 2>/dev/null)" ] \
   || [ -n "$(find src/main -name '*.java' -newer "$STAMP" 2>/dev/null)" ] \
   || { [ -d "$ADDONS_DIR" ] && [ -n "$(find "$ADDONS_DIR" -path '*/server/*.java' -newer "$STAMP" 2>/dev/null)" ]; }; then
  echo "Building Pixel Studios…"
  NEW="$CLASSES.new-$$"
  OLD="$CLASSES.old-$$"
  trap 'rm -rf "$NEW"' EXIT
  rm -rf "$NEW"
  mkdir -p "$NEW"
  printf '%s\n' "$LIST" | tr '\n' '\0' | xargs -0 "$JAVAC" --release 21 -Xlint:all -Werror -encoding UTF-8 -d "$NEW"
  printf '%s' "$LIST" > "$NEW/.sources"
  # (review 2026-12-15) Java's name lookups go through the studio's own resolver (pixelstudios.util.PinnedResolverProvider)
  mkdir -p "$NEW/META-INF/services"
  printf 'pixelstudios.util.PinnedResolverProvider\n' > "$NEW/META-INF/services/java.net.spi.InetAddressResolverProvider"
  touch "$NEW/.built"
  # swapped in: the old folder is moved aside first (a plain mv onto an existing folder would put the new one inside it)
  if [ -d "$CLASSES" ]; then mv "$CLASSES" "$OLD"; fi
  mv "$NEW" "$CLASSES"
  rm -rf "$OLD"
  trap - EXIT
fi
[ "$1" = "--build-only" ] && exit 0

# Small memory settings: it's a light server on an 8 GB Mac. Videos are streamed, never held in memory.
exec "$JAVA" -Xms32m -Xmx256m -XX:+UseSerialGC -XX:TieredStopAtLevel=1 -Xss512k \
  -cp "$CLASSES" pixelstudios.app.Main "$@"
