#!/bin/bash
# The 3D characters on its own (2026-12-03): runs Pixel Studios on a private data folder (this folder's user-data/) and opens
# only the 3D characters's page.   ./start.sh [port]   (default 8787; needs Java 21+ and ffmpeg, like the studio)
# NO_OPEN=1 ./start.sh: don't open the browser.
set -e
HERE="$(cd "$(dirname "$0")" && pwd)"
APP="$(cd "$HERE/../.." && pwd)"   # Pixel Studios: an add-on sits directly in its user-additional-features/
if [ "$(basename "$(dirname "$HERE")")" != "user-additional-features" ] || [ ! -f "$APP/run.sh" ]; then
  echo "Put this folder directly in Pixel Studios/user-additional-features/ (not in a folder inside it), then run it again."; exit 1
fi
. "$HERE/../addon-start.sh" 3d-characters 8787 "$@"   # the rest is the same for every add-on
