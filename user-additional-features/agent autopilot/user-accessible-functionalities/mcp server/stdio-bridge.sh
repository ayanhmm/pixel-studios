#!/bin/bash
# Pixel Studios' MCP server for assistants that run a local server as a program over stdin/stdout (Claude Desktop).
# It only passes messages on to the studio's MCP server (http://127.0.0.1:8766/mcp by default), which must be running
# and turned on in Site Settings → Auto-pilot → MCP server.  stdio-bridge.sh [--port 8766]
# Uses the studio's built classes (./run.sh builds them), so the studio must have been started once from this folder.
cd "$(dirname "$0")/../../../.." || exit 1
if [ -z "$JAVA_HOME" ]; then
  JAVA_HOME="$(/usr/libexec/java_home -v 21+ 2>/dev/null || true)"
fi
JAVA="${JAVA_HOME:+$JAVA_HOME/bin/}java"
CLASSES="${PIXEL_STUDIOS_CLASSES:-build/classes}"
if [ ! -f "$CLASSES/pixelstudios/addons/autopilot/mcp/bridge/McpStdioBridge.class" ]; then
  echo "Pixel Studios isn't built yet: start it once with ./run.sh" >&2
  exit 1
fi
exec "$JAVA" -Xmx32m -XX:+UseSerialGC -XX:TieredStopAtLevel=1 -cp "$CLASSES" pixelstudios.addons.autopilot.mcp.bridge.McpStdioBridge "$@"
