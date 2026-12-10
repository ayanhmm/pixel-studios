#!/bin/bash
# What every add-on's start.sh does after its own checks (2026-12-03): builds the studio, then runs it as that one tool.
#   . addon-start.sh <add-on id> <default port> [port]
# Read in by the start.sh (with "."), which has set -e on and has set HERE (the add-on's folder) and APP (Pixel Studios).
if [ -z "$HERE" ] || [ -z "$APP" ]; then echo "Run an add-on's own start.sh: this file is only the part they share."; exit 1; fi
PORT="${3:-$2}"
if [ -z "$JAVA_HOME" ]; then JAVA_HOME="$(/usr/libexec/java_home -v 21+ 2>/dev/null || true)"; fi
JAVA="${JAVA_HOME:+$JAVA_HOME/bin/}java"
"$APP/run.sh" --build-only
mkdir -p "$HERE/user-data"
[ -z "$NO_OPEN" ] && ( sleep 3; open "http://127.0.0.1:$PORT/addon/$1?alone=1" 2>/dev/null || true ) &
cd "$APP"
PIXEL_STUDIOS_TOOL="$1" PIXEL_STUDIOS_DATA="$HERE/user-data" PIXEL_STUDIOS_PORT="$PORT" exec "$JAVA" -Xms32m -Xmx256m -XX:+UseSerialGC -cp "$APP/build/classes" pixelstudios.app.Main
