#!/bin/bash
# The cover maker on its own (2026-12-09): runs Pixel Studios on a private data folder (this folder's user-data/) and opens
# only the cover maker's page, where you make a cover from a background picture, up to three characters and a title, and
# download it as a PNG. Your own cover templates are kept in user-data/cover-maker/templates/.
#   ./start.sh [port]   (default 8788; needs Java 21+, like the studio)
# NO_OPEN=1 ./start.sh: don't open the browser.
set -e
HERE="$(cd "$(dirname "$0")" && pwd)"
APP="$(cd "$HERE/../.." && pwd)"   # Pixel Studios: an add-on sits directly in its user-additional-features/
if [ "$(basename "$(dirname "$HERE")")" != "user-additional-features" ] || [ ! -f "$APP/run.sh" ]; then
  echo "Put this folder directly in Pixel Studios/user-additional-features/ (not in a folder inside it), then run it again."; exit 1
fi
. "$HERE/../addon-start.sh" cover-maker 8788 "$@"   # the rest is the same for every add-on
