#!/bin/bash
# Builds bin/cutout from cutout.swift. Needs macOS 14+ and the Xcode Command Line Tools (xcode-select --install).
set -e
cd "$(dirname "$0")"
mkdir -p bin
SWIFTC=(xcrun swiftc)
"${SWIFTC[@]}" -O -o bin/cutout cutout.swift
echo "built bin/cutout"
