#!/bin/bash
# Build (only when the Java sources changed) and start Pixel Studios.  ./run.sh [--open]
# Needs Java 21+ (javac) and ffmpeg. No libraries, no Maven: plain javac into build/classes.
set -e
cd "$(dirname "$0")"

if [ -z "$JAVA_HOME" ]; then
  JAVA_HOME="$(/usr/libexec/java_home -v 21+ 2>/dev/null || true)"
fi
JAVAC="${JAVA_HOME:+$JAVA_HOME/bin/}javac"
JAVA="${JAVA_HOME:+$JAVA_HOME/bin/}java"

STAMP=build/classes/.built
if [ ! -f "$STAMP" ] || [ -n "$(find src -name '*.java' -newer "$STAMP" 2>/dev/null)" ]; then
  echo "Building Pixel Studios…"
  rm -rf build/classes
  mkdir -p build/classes
  "$JAVAC" --release 21 -Xlint:all -Werror -encoding UTF-8 -d build/classes $(find src/main/java -name '*.java')
  touch "$STAMP"
fi

# Small memory settings: it's a light server on an 8 GB Mac. Videos are streamed, never held in memory.
exec "$JAVA" -Xms32m -Xmx256m -XX:+UseSerialGC -XX:TieredStopAtLevel=1 -Xss512k \
  -cp build/classes pixelstudios.Main "$@"
