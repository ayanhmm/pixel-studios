"""A stand-in for the model.py of the onnxruntime hosts (BiRefNet lite, CLIP, DNSMOS, EmbeddingGemma): no real model, no
numpy. Their own serve.py runs around it. Each call is written to calls.jsonl beside it; the answers are fixed numbers, so
the host's own sums can be checked."""
import json, struct, zlib
from pathlib import Path

LOG = Path(__file__).resolve().parent / "calls.jsonl"


def _log(**kw):
    with open(LOG, "a") as f:
        f.write(json.dumps(kw, sort_keys=True) + "\n")


def missing():
    return []


def load(low=False):
    _log(call="load", low=low)
    return {"loaded": True}


def unload(m):
    _log(call="unload")


def _png(w, h):
    """A w x h picture, see-through on the left half."""
    rows = b"".join(b"\x00" + b"".join(bytes((200, 30, 30, 0 if x < w // 2 else 255)) for x in range(w)) for _ in range(h))
    chunk = lambda t, d: struct.pack(">I", len(d)) + t + d + struct.pack(">I", zlib.crc32(t + d) & 0xffffffff)
    return b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", w, h, 8, 6, 0, 0, 0)) + chunk(b"IDAT", zlib.compress(rows)) + chunk(b"IEND", b"")


def cutout(m, data, crop):
    _log(call="cutout", crop=crop, size=len(data))
    if data.startswith(b"EMPTY"):
        raise LookupError("No subject found in the picture.")
    if not data.startswith((b"\x89PNG", b"\xff\xd8")):
        raise ValueError("Can't read the picture: not a picture")
    w, h = (2, 2) if crop else (4, 3)
    return _png(w, h), {"subjects": 1, "width": w, "height": h}


def picture(path):
    return {"path": path}


def seconds(path):
    return 10.0


def frames(path, times):
    _log(call="frames", times=times)
    return [{"t": t} for t in times]


def vectors(m, pictures, text):
    """The text along one axis, every picture at a cosine of 0.3 from it: each scores min(1, 2.5 x 0.3) = 0.75."""
    _log(call="vectors", pictures=len(pictures), text=text)
    return [1.0, 0.0, 0.0], [[0.3, 0.9539392014169456, 0.0] for _ in pictures]


def sound(path, at_least):
    """11 s of silence at 16 kHz: two whole 9.01 s windows, a second apart."""
    _log(call="sound", at_least=at_least)
    return [0.0] * (16000 * 11)


def raw_scores(m, window):
    _log(call="raw_scores", samples=len(window))
    return 3.0, 4.0, 3.5


def embed(m, texts):
    _log(call="embed", texts=len(texts))
    return [[1.0, 0.0] for _ in texts]
