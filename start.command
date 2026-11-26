#!/bin/bash
# Double-click in Finder to start Pixel Studios. Close this window to stop it.
cd "$(dirname "$0")"
exec ./run.sh --open
