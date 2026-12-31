#!/bin/bash
# Writes user-data/help-proof.html: every "?" help text, the studio's and every add-on's, grouped by area.
# Needs only Java 21+ (the same as the studio). Run from anywhere: src/main/tools/help-proof/help-proof.sh
set -e
cd "$(dirname "$0")/../../../.."
if [ -z "$JAVA_HOME" ]; then
  JAVA_HOME="$(/usr/libexec/java_home -v 21+ 2>/dev/null || true)"
fi
JAVA="${JAVA_HOME:+$JAVA_HOME/bin/}java"
exec "$JAVA" src/main/tools/help-proof/HelpProof.java .
