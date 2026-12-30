#!/bin/bash
# Builds bin/cutout from cutout.swift. Needs macOS 14+ and the Xcode Command Line Tools (xcode-select --install).
set -e
HOST=$(cd "$(dirname "$0")" && pwd)
cd "${PS_FOLDER:-$HOST}"   # the model's own folder
mkdir -p bin
SWIFTC=(xcrun swiftc)
"${SWIFTC[@]}" -O -o bin/cutout "$HOST/cutout.swift"
echo "built bin/cutout"
