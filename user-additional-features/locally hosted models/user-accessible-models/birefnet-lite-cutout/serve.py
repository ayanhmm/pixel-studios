#!/usr/bin/env python3
"""Pixel Studios host for BiRefNet lite (MIT): cuts the subject out of a picture, on Windows, a Mac or Linux.

The same endpoints as the other cut-out hosts, on 127.0.0.1 only:
  GET  /health   -> {ok, role: "cutout", name, task: "cutout", loaded} (without loading the model)
  POST /cutout   raw picture bytes (JPEG, PNG, WebP...); query ?crop=1 trims to the subject
                 -> image/png with a transparent background; headers X-Subjects, X-Width, X-Height
                 errors as JSON {error} with 400 (bad or empty picture), 422 (no subject found), 413 (too big), 503 (busy), 500

The model (onnx/model_fp16.onnx, downloaded by the setup into model/) runs on the processor with onnxruntime; the picture is
read and turned into a mask in model.py, kept apart so tests can replace it. One picture at a time; the model is loaded for
the first picture and let go after --idle minutes with nothing to do (the card's Memory setting: Low lets it go after every
picture, Faster keeps it). Nothing goes online here.
Run:  .venv/bin/python serve.py --port 9113      (Windows: .venv\\Scripts\\python.exe serve.py --port 9113)
"""
import argparse, gc, json, os, threading, time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

os.environ["HF_HUB_OFFLINE"] = "1"          # no network after setup
import model

from urllib.parse import urlparse, parse_qs

NAME = "BiRefNet lite background removal"
SHORT = "birefnet-lite"
ROLE = "cutout"
MAX_BYTES = 40 * 1024 * 1024
HEALTH = {"task": "cutout"}

MEMORY = os.environ.get("PS_SET_MEMORY", "auto")
if MEMORY not in ("auto", "low", "fast"):    # an unknown or missing choice is the default
    MEMORY = "auto"
LOCK = threading.Lock()                      # one job at a time: the model isn't shared between threads
WAIT_SECONDS = 240                           # how long a second request waits its turn
STATE = {"model": None, "used": time.time()}


def loaded():
    if STATE["model"] is None:
        print(f"[{SHORT}] loading the model" + (" (low memory)" if MEMORY == "low" else "") + "…", flush=True)
        STATE["model"] = model.load(low=MEMORY == "low")
        print(f"[{SHORT}] ready", flush=True)
    return STATE["model"]


def finished():
    """After each request: Low memory lets the model go at once."""
    STATE["used"] = time.time()
    if MEMORY == "low" and STATE["model"] is not None:
        model.unload(STATE["model"])
        STATE["model"] = None
        gc.collect()
        print(f"[{SHORT}] let the model go (low memory)", flush=True)


def idle_watch(minutes):
    """Let the model go after this many minutes with nothing to do (0: keep it)."""
    while minutes > 0:
        time.sleep(min(15, max(1, minutes * 30)))
        if STATE["model"] is not None and time.time() - STATE["used"] > minutes * 60 and LOCK.acquire(blocking=False):
            try:
                model.unload(STATE["model"])
                STATE["model"] = None
                gc.collect()
                print(f"[{SHORT}] let the model go (idle)", flush=True)
            finally:
                LOCK.release()


def local_request(h):
    """Only Pixel Studios on this computer: the Host is this address and port, and no web page sent it (a page sends Origin)."""
    port = h.server.server_address[1]
    host = (h.headers.get("Host") or "").strip().lower()
    if host not in (f"127.0.0.1:{port}", f"localhost:{port}") or h.headers.get("Origin") is not None:
        h.rfile.read(min(int(h.headers.get("Content-Length") or 0), MAX_BYTES))   # taken in first, or the refusal may not arrive
        h.send_response(403)
        h.send_header("Content-Length", "0")
        h.end_headers()
        return False
    return True


class Base(BaseHTTPRequestHandler):
    def log_message(self, *a):
        pass

    def send(self, code, body, ctype="application/json", headers=None):
        b = json.dumps(body, ensure_ascii=False).encode() if ctype == "application/json" else body
        self.send_response(code)
        self.send_header("Content-Type", ctype)
        self.send_header("Content-Length", str(len(b)))
        for k, v in (headers or {}).items():
            self.send_header(k, str(v))
        self.end_headers()
        self.wfile.write(b)

    def do_GET(self):
        if not local_request(self):
            return
        if self.path.split("?")[0] == "/health":
            missing = model.missing()
            if missing:
                return self.send(500, {"ok": False, "role": ROLE, "name": NAME,
                                       "error": "The model isn't downloaded (missing " + ", ".join(missing) + "): run its setup again."})
            return self.send(200, {"ok": True, "role": ROLE, "name": NAME, **HEALTH, "loaded": STATE["model"] is not None, "memory": MEMORY})
        self.send(404, {"error": "Not found"})

    def json_body(self):
        """The request's JSON object, or None after answering 400."""
        try:
            n = int(self.headers.get("Content-Length") or 0)
            if not 0 < n <= MAX_BYTES:
                self.send(400, {"error": "Send a JSON object as the request body."})
                return None
            body = json.loads(self.rfile.read(n))
        except ValueError:
            self.send(400, {"error": "Send a JSON object as the request body."})
            return None
        if not isinstance(body, dict):
            self.send(400, {"error": "Send a JSON object as the request body."})
            return None
        return body

    def job(self, work):
        """Runs work(model) alone, and answers its errors in plain words. Returns its result, or None after answering."""
        if not LOCK.acquire(timeout=WAIT_SECONDS):
            self.send(503, {"error": f"{NAME} is busy with another request. Try again in a moment."})
            return None
        try:
            STATE["used"] = time.time()
            return work(loaded())
        except ValueError as e:
            self.send(400, {"error": str(e)})
        except LookupError as e:
            self.send(422, {"error": str(e)})
        except Exception as e:   # noqa: BLE001
            self.send(500, {"error": f"{NAME} failed: {e}"})
        finally:
            finished()
            LOCK.release()
        return None


class Handler(Base):
    def do_POST(self):
        if not local_request(self):
            return
        u = urlparse(self.path)
        if u.path != "/cutout":
            return self.send(404, {"error": "Not found"})
        n = int(self.headers.get("Content-Length") or 0)
        if n <= 0:
            return self.send(400, {"error": "Send the picture's bytes as the body."})
        if n > MAX_BYTES:
            self.rfile.read(n)
            return self.send(413, {"error": "The picture is over 40 MB."})
        data = self.rfile.read(n)
        crop = parse_qs(u.query).get("crop", ["0"])[0] in ("1", "true", "yes")
        made = self.job(lambda m: model.cutout(m, data, crop))
        if made is not None:
            png, info = made
            self.send(200, png, "image/png", {"X-Subjects": info.get("subjects", 1), "X-Width": info.get("width", 0), "X-Height": info.get("height", 0)})

def main(default_port):
    ap = argparse.ArgumentParser()
    ap.add_argument("--port", type=int, default=default_port)
    ap.add_argument("--idle", type=float, default=10, help="minutes with nothing to do before the model is let go (0: keep it)")
    a = ap.parse_args()
    idle = 0 if MEMORY == "fast" else a.idle   # Faster keeps it loaded until the card's own idle time stops the host
    threading.Thread(target=idle_watch, args=(idle,), daemon=True).start()
    print(f"[{SHORT}] listening on http://127.0.0.1:{a.port} (memory: {MEMORY})", flush=True)
    ThreadingHTTPServer(("127.0.0.1", a.port), Handler).serve_forever()


if __name__ == "__main__":
    main(9113)
