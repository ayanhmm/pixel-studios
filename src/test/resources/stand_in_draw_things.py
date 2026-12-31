#!/usr/bin/env python3
"""A stand-in draw-things-cli (no model): writes its arguments in cli.jsonl beside it and makes a 1 x 1 picture at --output."""
import json, struct, sys, zlib
from pathlib import Path

args = sys.argv[1:]
with open(Path(__file__).resolve().parent / "cli.jsonl", "a") as f:
    f.write(json.dumps(args) + "\n")
out = args[args.index("--output") + 1]
chunk = lambda t, d: struct.pack(">I", len(d)) + t + d + struct.pack(">I", zlib.crc32(t + d) & 0xffffffff)
open(out, "wb").write(b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", 1, 1, 8, 2, 0, 0, 0)) + chunk(b"IDAT", zlib.compress(b"\x00\x10\x20\x30")) + chunk(b"IEND", b""))
