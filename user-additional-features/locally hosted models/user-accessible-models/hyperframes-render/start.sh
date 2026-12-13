#!/bin/sh
# Starts the HyperFrames host. Finds Node 22+ and ffmpeg even when the studio was started without your shell's PATH
# (from Finder, or on another Mac): PATH first, then Homebrew, /usr/local and the newest nvm Node.
# Usage: ./start.sh --port 9104
cd "$(dirname "$0")" || exit 1
PATH="$PATH:/opt/homebrew/bin:/usr/local/bin"
NODE=$(command -v node)
if [ -z "$NODE" ] || ! "$NODE" -e 'process.exit(+process.versions.node.split(".")[0] >= 22 ? 0 : 1)' 2>/dev/null; then
  for n in $(ls -d "$HOME"/.nvm/versions/node/v*/bin/node 2>/dev/null | sort -V -r); do
    if "$n" -e 'process.exit(+process.versions.node.split(".")[0] >= 22 ? 0 : 1)' 2>/dev/null; then NODE=$n; break; fi
  done
fi
if [ -z "$NODE" ]; then echo "HyperFrames needs Node 22 or newer: none found on PATH, in Homebrew or in nvm." >&2; exit 1; fi
command -v ffmpeg >/dev/null || { echo "HyperFrames needs ffmpeg: install it (brew install ffmpeg)." >&2; exit 1; }
PATH="$(dirname "$NODE"):$PATH"; export PATH
exec "$NODE" serve.js "$@"
