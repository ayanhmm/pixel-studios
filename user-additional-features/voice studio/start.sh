#!/bin/bash
# The voice studio on its own (2026-12-03): runs Pixel Studios on a private data folder (this folder's user-data/) and opens
# only the voice studio's page.   ./start.sh [port]   (default 8791; needs Java 21+ and ffmpeg, like the studio)
# NO_OPEN=1 ./start.sh: don't open the browser.
set -e
HERE="$(cd "$(dirname "$0")" && pwd)"
APP="$(cd "$HERE/../.." && pwd)"   # Pixel Studios: an add-on sits directly in its user-additional-features/
if [ "$(basename "$(dirname "$HERE")")" != "user-additional-features" ] || [ ! -f "$APP/run.sh" ]; then
  echo "Put this folder directly in Pixel Studios/user-additional-features/ (not in a folder inside it), then run it again."; exit 1
fi
PORT="${1:-8791}"
if [ -z "$JAVA_HOME" ]; then JAVA_HOME="$(/usr/libexec/java_home -v 21+ 2>/dev/null || true)"; fi
JAVA="${JAVA_HOME:+$JAVA_HOME/bin/}java"
"$APP/run.sh" --build-only
mkdir -p "$HERE/user-data"
[ -z "$NO_OPEN" ] && ( sleep 3; open "http://127.0.0.1:$PORT/addon/voice-studio?alone=1" 2>/dev/null || true ) &
cd "$APP"
PIXEL_STUDIOS_TOOL=voice-studio PIXEL_STUDIOS_DATA="$HERE/user-data" PIXEL_STUDIOS_PORT="$PORT" exec "$JAVA" -Xms32m -Xmx256m -XX:+UseSerialGC -cp "$APP/build/classes" pixelstudios.Main
