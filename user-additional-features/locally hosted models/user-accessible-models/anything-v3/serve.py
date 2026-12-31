#!/usr/bin/env python3
"""Pixel Studios host for Anything V3 (role: image).

Draws a picture from a prompt with a program on this computer, using the model
files in the model's own folder. Python standard library only. Nothing goes online:
  on a Mac      draw-things-cli, always called with --local --offline
                --no-download-missing (never Draw Things' cloud or downloads);
                model file anything_v3_f16.ckpt (Draw Things' own format)
  on Windows    sd-cli.exe from stable-diffusion.cpp, unpacked into bin/;
                model file anything-v3.safetensors (or .ckpt), the usual one
                (Draw Things' file can't be read by anything else)

  GET  /health    -> {"ok": true, ...}
  POST /generate  {"prompt", "width", "height"} -> image/png
       optional: "negative", "seed", "steps", "cfg"

Run:  python3 serve.py --port 9106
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
WINDOWS = os.name == "nt"


def find_model():
    """The model file's name in this folder (the first one there is; the usual name when there is none)."""
    names = (["anything-v3.safetensors", "anything-v3.ckpt", "anything-v3-fp16-pruned.safetensors"] if WINDOWS
             else ["anything_v3_f16.ckpt"])
    if WINDOWS:   # it's shared under several names (Anything-V3.0-pruned-fp16.safetensors ...): any of them will do
        names += sorted(n for n in os.listdir(HERE) if n.lower().startswith("anything") and n.lower().endswith((".safetensors", ".ckpt")))
    return next((n for n in names if os.path.exists(os.path.join(HERE, n))), names[0])


MODEL = find_model()

# Settings that worked for this model in Dream of Power (Script/DOP/dop-run.py):
# DPM++ 2M Karras (sampler 0 in Draw Things' numbering), seed mode 2
# ("Scale Alike"), clip skip 2, 20 steps, CFG 7.
SAMPLER = 0
SEED_MODE = 2
CLIP_SKIP = 2
STEPS = 20
CFG = 7.0

# The CLI can't load embeddings such as EasyNegative, so plain quality tags.
NEGATIVE = ("worst quality, low quality, normal quality, blurry, lowres, "
            "bad anatomy, bad hands, extra fingers, missing fingers, text, "
            "watermark, signature, jpeg artifacts, cropped")
QUALITY = "masterpiece, best quality, "

# Anything V3 drifts toward revealing outfits. These always go into the
# negative prompt, even when the request brings its own, so the studio's
# pictures stay safe for a general audience.
SAFE_NEGATIVE = ("nsfw, nude, cleavage, large breasts, revealing clothes, "
                 "swimsuit, underwear, lingerie, suggestive, ")

# Sizes are rounded to multiples of 64 and kept small enough for an 8 GB Mac.
# (2026-12-31) The card's "Largest side of a picture" setting (PS_SET_SIZE): 512, 640 or 768; anything else is 768, as before.
MIN_SIDE, MAX_SIDE = 256, {"512": 512, "640": 640}.get(os.environ.get("PS_SET_SIZE", ""), 768)
TIMEOUT = 600  # seconds for one picture

LOCK = threading.Lock()  # one picture at a time


def find_cli():
    if WINDOWS:
        env = os.environ.get("SD_CLI")
        places = [env] if env else []
        places += [os.path.join(HERE, "bin", n) for n in ("sd-cli.exe", "sd.exe")]
        return next((p for p in places if os.path.isfile(p)), None) or shutil.which("sd-cli")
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


def windows_command(cli, prompt, negative, seed, steps, cfg, width, height, out):
    """The same settings for stable-diffusion.cpp: DPM++ 2M Karras, clip skip 2."""
    return [cli, "--model", os.path.join(HERE, MODEL),
            "--prompt", prompt, "--negative-prompt", negative,
            "--seed", str(seed), "--steps", str(steps), "--cfg-scale", str(cfg),
            "--width", str(width), "--height", str(height),
            "--sampling-method", "dpm++2m", "--scheduler", "karras",
            "--clip-skip", str(CLIP_SKIP), "--output", out]


def generate(body):
    prompt = str(body.get("prompt") or "").strip()
    if not prompt:
        raise ValueError("prompt is empty")
    cli = find_cli()
    if not cli:
        raise RuntimeError("sd-cli.exe not found: unpack stable-diffusion.cpp's Windows build into bin/ (or set SD_CLI)" if WINDOWS
                           else "draw-things-cli not found (brew install, or set DRAW_THINGS_CLI)")
    width, height = fit(body.get("width", 512), body.get("height", 512))
    seed = body.get("seed")
    seed = int(seed) if isinstance(seed, (int, float, str)) and str(seed).strip().lstrip("-").isdigit() else random.randint(0, 2**31 - 1)
    steps = max(4, min(40, int(body.get("steps") or STEPS)))
    cfg = max(1.0, min(15.0, float(body.get("cfg") or CFG)))
    negative = SAFE_NEGATIVE + str(body.get("negative") or body.get("negative_prompt") or NEGATIVE)
    if not prompt.lower().startswith(("masterpiece", "best quality")):
        prompt = QUALITY + prompt
    prompt = "(sfw:1.2), fully clothed, " + prompt
    with tempfile.TemporaryDirectory(prefix="pixel-anything-") as tmp:
        out = os.path.join(tmp, "out.png")
        command = windows_command if WINDOWS else mac_command
        argv = command(cli, prompt, negative, seed, steps, cfg, width, height, out)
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
    server_version = "PixelAnythingV3/1"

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
    ap.add_argument("--port", type=int, default=9106)
    a = ap.parse_args()
    srv = ThreadingHTTPServer(("127.0.0.1", a.port), Handler)
    print("Anything V3 image host on http://127.0.0.1:%d" % a.port, flush=True)
    srv.serve_forever()


if __name__ == "__main__":
    main()
