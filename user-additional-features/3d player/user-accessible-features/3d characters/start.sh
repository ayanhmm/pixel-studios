#!/bin/bash
# The Pixel Studios 3D character maker on its own (2026-12-03): runs Pixel Studios on a private data folder (this folder's user-data/) and opens
# only its page.   ./start.sh [port]   (default 8787; needs Java 21+ and ffmpeg, like the studio)
# NO_OPEN=1 ./start.sh: don't open the browser.
set -e
HERE="$(cd "$(dirname "$0")" && pwd)"
APP="$(cd "$HERE/../../../.." && pwd)"   # Pixel Studios: this add-on sits in the 3D player's user-accessible-features/
if [ "$(basename "$(dirname "$HERE")")" != "user-accessible-features" ] || [ ! -f "$APP/run.sh" ]; then
  echo "Put this folder back in Pixel Studios/user-additional-features/3d player/user-accessible-features/, then run it again."; exit 1
fi
. "$APP/user-additional-features/addon-start.sh" 3d-characters 8787 "$@"   # the rest is the same for every add-on
