#!/bin/bash
# Double-click in Finder to start Reel Studio. Close this window to stop it.
cd "$(dirname "$0")"
exec python3 server.py --open
