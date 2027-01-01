"""Downloads the part of w2v-BERT 2.0 that IndexTTS listens with: the first 17 of its 24 layers, at half size (0.8 GB kept
instead of 2.3 GB). Run by the app's setup in the model's own folder. A download that broke off goes on where it was, and the
finished file is used only when its checksum is right."""
import hashlib
import json
import os
import re
import struct
import subprocess
import sys
from pathlib import Path

import numpy as np

SITE = "https://huggingface.co/facebook/w2v-bert-2.0/resolve/main/"
URL = SITE + "model.safetensors"
SHA256 = "a2e6cfd4d41f4cc0e678e7fc5222fc504a432291b56dadc98f5d4c0bdc404411"
CONFIG_SHA256 = "03984c48fa84ee79a3279c003513c05bfd749f70338c998327df62921b113db7"   # as written here, with its layer count changed
LAYERS = 17
AT_ONCE = 150_000_000


def fetch(a, b):
    """Bytes a to b of the file."""
    x = subprocess.run(["curl", "-sSfL", "--retry", "5", "-r", f"{a}-{b - 1}", URL], capture_output=True, check=True).stdout
    if len(x) != b - a:
        raise OSError("The download broke off. Set it up again: it goes on from where it stopped.")
    return x


def config(place):
    """The model's settings, saying it has only the layers kept here."""
    c = json.loads(subprocess.run(["curl", "-sSfL", "--retry", "5", SITE + "config.json"], capture_output=True, check=True).stdout)
    c["num_hidden_layers"] = LAYERS
    text = json.dumps(c, indent=1).encode()
    if hashlib.sha256(text).hexdigest() != CONFIG_SHA256:
        print("config.json isn't the version this app was tested with.", file=sys.stderr)
        sys.exit(1)
    (place / "config.json").write_bytes(text)


def needed(name):
    m = re.match(r"encoder\.layers\.(\d+)\.", name)
    return not m or int(m[1]) < LAYERS


def checksum(f):
    h = hashlib.sha256()
    with open(f, "rb") as r:
        for b in iter(lambda: r.read(1 << 20), b""):
            h.update(b)
    return h.hexdigest()


def main():
    place = Path.cwd() / "weights" / "w2v-bert"
    place.mkdir(parents=True, exist_ok=True)
    config(place)
    done, part = place / "model.safetensors", place / "model.part"
    n = struct.unpack("<Q", fetch(0, 8))[0]
    head = json.loads(fetch(8, 8 + n))
    head.pop("__metadata__", None)
    base = 8 + n
    names = sorted((k for k in head if needed(k)), key=lambda k: head[k]["data_offsets"][0])
    out, at = {}, 0
    for k in names:
        a, b = head[k]["data_offsets"]
        out[k] = {"dtype": "F16", "shape": head[k]["shape"], "data_offsets": [at, at + (b - a) // 2]}
        at += (b - a) // 2
    j = json.dumps(out).encode()
    j += b" " * (-len(j) % 8)
    start = struct.pack("<Q", len(j)) + j
    if not (part.exists() and part.stat().st_size >= len(start) and part.open("rb").read(len(start)) == start):
        part.write_bytes(start)
    groups = []
    for k in names:   # neighbours are fetched together
        a, b = head[k]["data_offsets"]
        if groups and groups[-1][1] == a and b - groups[-1][0] <= AT_ONCE:
            groups[-1][1] = b
        else:
            groups.append([a, b])
    have, pos = part.stat().st_size - len(start), 0
    with open(part, "r+b") as f:
        for a, b in groups:
            size = (b - a) // 2
            if pos + size <= have:
                pos += size
                continue
            f.seek(len(start) + pos)
            f.truncate()
            f.write(np.frombuffer(fetch(base + a, base + b), "<f4").astype("<f2").tobytes())
            f.flush()
            pos += size
            print(f"   {pos // 1_000_000} of {at // 1_000_000} MB", flush=True)
    if checksum(part) != SHA256:
        part.unlink()
        print("The file isn't the version this app was tested with (its checksum is wrong), so it was deleted.", file=sys.stderr)
        sys.exit(1)
    os.replace(part, done)


if __name__ == "__main__":
    main()
