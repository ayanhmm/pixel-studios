#!/bin/bash
# Auto-pilot on its own (2026-12-08): runs Pixel Studios on a private data folder (this folder's user-data/) and opens
# only the Auto-pilot page: connect a model (its AI agents link), chat, and it makes videos and projects in that
# private studio. Your main studio and its data are not touched.
#   ./start.sh [port]   (default 8771; needs Java 21+ and ffmpeg, like the studio)
# NO_OPEN=1 ./start.sh: don't open the browser.
set -e
HERE="$(cd "$(dirname "$0")" && pwd)"
APP="$(cd "$HERE/../.." && pwd)"   # Pixel Studios: an add-on sits directly in its user-additional-features/
if [ "$(basename "$(dirname "$HERE")")" != "user-additional-features" ] || [ ! -f "$APP/run.sh" ]; then
  echo "Put this folder directly in Pixel Studios/user-additional-features/ (not in a folder inside it), then run it again."; exit 1
fi
. "$HERE/../addon-start.sh" agent-autopilot 8771 "$@"   # the rest is the same for every add-on
