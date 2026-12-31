#!/usr/bin/env python3
"""Pixel Studios host for DreamShaper 8 (role: image), on a Mac.

Draws a picture from a prompt with draw-things-cli on this Mac, using the model file in the model's own folder. Python
standard library only. Nothing goes online: draw-things-cli is always called with --local --offline --no-download-missing
(never Draw Things' cloud or downloads); model file dreamshaper_v8_f16.ckpt (Draw Things' own format).

  GET  /health    -> {"ok": true, ...}
  POST /generate  {"prompt", "width", "height"} -> image/png
       optional: "negative", "seed", "steps", "cfg"

The card's "Largest side of a picture" setting (PS_SET_SIZE: 512, 640 or 768, 768 unless changed) keeps pictures smaller,
which takes less memory and time.
Run:  python3 serve.py --port 9117
"""

import argparse
import json
import os
import random
import shutil
import subprocess
import tempfile
import threading
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

HERE = os.environ.get("PS_FOLDER") or os.path.dirname(os.path.abspath(__file__))   # the model's own folder: this program runs from the app
MODEL = "dreamshaper_v8_f16.ckpt"

# DPM++ 2M Karras (sampler 0 in Draw Things' numbering), seed mode 2 ("Scale Alike"), clip skip 1, 25 steps, CFG 7:
# the settings DreamShaper's own page suggests for a painted, half-real look.
SAMPLER = 0
SEED_MODE = 2
CLIP_SKIP = 1
STEPS = 25
CFG = 7.0

# The CLI can't load embeddings, so plain quality words.
NEGATIVE = ("worst quality, low quality, normal quality, blurry, lowres, "
            "bad anatomy, bad hands, extra fingers, missing fingers, text, "
            "watermark, signature, jpeg artifacts, cropped")
QUALITY = "best quality, detailed, "

# These always go into the negative prompt, even when the request brings its own, so the studio's pictures stay safe for
# a general audience.
SAFE_NEGATIVE = ("nsfw, nude, cleavage, large breasts, revealing clothes, "
                 "swimsuit, underwear, lingerie, suggestive, ")

# Sizes are rounded to multiples of 64 and kept small enough for an 8 GB Mac; the card's setting can lower the largest side.
MIN_SIDE = 256
MAX_SIDE = {"512": 512, "640": 640, "768": 768}.get(os.environ.get("PS_SET_SIZE", ""), 768)   # unknown or missing: 768
TIMEOUT = 600  # seconds for one picture

LOCK = threading.Lock()  # one picture at a time


def find_cli():
    env = os.environ.get("DRAW_THINGS_CLI")
    if env and os.access(env, os.X_OK):
        return env
    for p in ("/opt/homebrew/bin/draw-things-cli", "/usr/local/bin/draw-things-cli"):
        if os.access(p, os.X_OK):
            return p
    return shutil.which("draw-things-cli")


def side(value, default):
    try:
        v = int(value)
    except (TypeError, ValueError):
        v = default
    v = max(MIN_SIDE, min(MAX_SIDE, v))
    return int(round(v / 64.0)) * 64


def fit(width, height):
    """Keep the asked shape, but no side above MAX_SIDE."""
    try:
        w, h = int(width), int(height)
    except (TypeError, ValueError):
        w, h = 512, 512
    w, h = max(1, w), max(1, h)
    scale = min(1.0, float(MAX_SIDE) / max(w, h))
    return side(w * scale, 512), side(h * scale, 512)


def mac_command(cli, prompt, negative, seed, steps, cfg, width, height, out):
    config = {"sampler": SAMPLER, "seedMode": SEED_MODE, "clipSkip": CLIP_SKIP,
              "batchCount": 1, "batchSize": 1}
    return [cli, "generate",
            "--local", "--offline", "--no-download-missing",
            "--disable-preview",
            "--models-dir", HERE,
            "--model", MODEL,
            "--prompt", prompt,
            "--negative-prompt", negative,
            "--seed", str(seed),
            "--steps", str(steps),
            "--cfg", str(cfg),
            "--width", str(width),
            "--height", str(height),
            "--config-json", json.dumps(config, sort_keys=True),
            "--output", out]


def generate(body):
    prompt = str(body.get("prompt") or "").strip()
    if not prompt:
        raise ValueError("prompt is empty")
    cli = find_cli()
    if not cli:
        raise RuntimeError("draw-things-cli not found (brew install, or set DRAW_THINGS_CLI)")
    width, height = fit(body.get("width", 512), body.get("height", 512))
    seed = body.get("seed")
    seed = int(seed) if isinstance(seed, (int, float, str)) and str(seed).strip().lstrip("-").isdigit() else random.randint(0, 2**31 - 1)
    steps = max(4, min(40, int(body.get("steps") or STEPS)))
    cfg = max(1.0, min(15.0, float(body.get("cfg") or CFG)))
    negative = SAFE_NEGATIVE + str(body.get("negative") or body.get("negative_prompt") or NEGATIVE)
    if not prompt.lower().startswith("best quality"):
        prompt = QUALITY + prompt
    prompt = "(sfw:1.2), fully clothed, " + prompt
    with tempfile.TemporaryDirectory(prefix="pixel-dreamshaper-") as tmp:
        out = os.path.join(tmp, "out.png")
        argv = mac_command(cli, prompt, negative, seed, steps, cfg, width, height, out)
        r = subprocess.run(argv, capture_output=True, text=True, encoding="utf-8", errors="replace", timeout=TIMEOUT)
        if r.returncode != 0 or not os.path.exists(out):
            tail = (r.stderr or r.stdout or "").strip()[-600:]
            raise RuntimeError("%s failed (%s): %s" % (os.path.basename(cli), r.returncode, tail))
        with open(out, "rb") as f:
            return f.read(), seed, width, height



def local_request(h):
    """Only Pixel Studios on this Mac: the Host is this address and port, and no web page sent it (a page sends Origin).
    (Pixel Studios code review 2026-12-02 #11: any website could make this host work while it ran.)"""
    port = h.server.server_address[1]
    host = (h.headers.get("Host") or "").strip().lower()
    if host not in (f"127.0.0.1:{port}", f"localhost:{port}") or h.headers.get("Origin") is not None:
        h.send_response(403)
        h.send_header("Content-Length", "0")
        h.end_headers()
        return False
    return True

class Handler(BaseHTTPRequestHandler):
    server_version = "PixelDreamShaper8/1"

    def log_message(self, fmt, *args):
        print("%s %s" % (time.strftime("%H:%M:%S"), fmt % args), flush=True)

    def send_json(self, code, obj):
        data = json.dumps(obj).encode()
        self.send_response(code)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(data)))
        self.end_headers()
        self.wfile.write(data)

    def do_GET(self):
        if not local_request(self):
            return
        if self.path.split("?")[0] == "/health":
            cli = find_cli()
            ok = bool(cli) and os.path.exists(os.path.join(HERE, MODEL))
            self.send_json(200 if ok else 503, {
                "ok": ok, "role": "image", "model": MODEL,
                "busy": LOCK.locked(), "cli": bool(cli),
                "max_side": MAX_SIDE})
        else:
            self.send_json(404, {"ok": False, "error": "not found"})

    def do_POST(self):
        if not local_request(self):
            return
        if self.path.split("?")[0] != "/generate":
            return self.send_json(404, {"ok": False, "error": "not found"})
        try:
            n = int(self.headers.get("Content-Length") or 0)
            body = json.loads(self.rfile.read(n) or b"{}")
            if not isinstance(body, dict):
                raise ValueError("body must be a JSON object")
        except (ValueError, json.JSONDecodeError) as e:
            return self.send_json(400, {"ok": False, "error": "bad request: %s" % e})
        try:
            with LOCK:
                png, seed, w, h = generate(body)
        except ValueError as e:
            return self.send_json(400, {"ok": False, "error": str(e)})
        except subprocess.TimeoutExpired:
            return self.send_json(504, {"ok": False, "error": "timed out"})
        except Exception as e:
            return self.send_json(500, {"ok": False, "error": str(e)})
        self.send_response(200)
        self.send_header("Content-Type", "image/png")
        self.send_header("Content-Length", str(len(png)))
        self.send_header("X-Seed", str(seed))
        self.send_header("X-Size", "%dx%d" % (w, h))
        self.end_headers()
        self.wfile.write(png)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--port", type=int, default=9117)
    a = ap.parse_args()
    srv = ThreadingHTTPServer(("127.0.0.1", a.port), Handler)
    print("DreamShaper 8 image host on http://127.0.0.1:%d" % a.port, flush=True)
    srv.serve_forever()


if __name__ == "__main__":
    main()
