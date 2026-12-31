#!/usr/bin/env python3
"""Pixel Studios host for CLIP ViT-B/32 (OpenAI weights, MIT; Xenova's 8-bit ONNX build): scores how well a picture or a
video matches its English description.

The Pixel Studios scorer contract, on 127.0.0.1 only:
  GET  /health -> {ok, role: "score", name, media, loaded} (without loading the model)
  POST /score  {kind, title, description, text, file, mime}   file is the path of a picture or video on this computer
               -> {"score": 0 to 1, "scale": "0-1"}, or {error} with 400 (what was sent, or sound), 503 (busy) or 500
A picture is scored once; a video at a few frames spread through it (the card's Video frames setting, 5 unless changed),
taken with ffmpeg, and the scores averaged. The score is min(1, 2.5 x max(0, cosine)) of the picture and the text. The
model's own calls are in model.py, kept apart so tests can replace it. One request at a time; nothing goes online here.
Run:  .venv/bin/python serve.py --port 9114      (Windows: .venv\\Scripts\\python.exe serve.py --port 9114)
"""
import argparse, gc, json, os, threading, time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

os.environ["HF_HUB_OFFLINE"] = "1"          # no network after setup
import model

import math

NAME = "CLIP match score (pictures and videos)"
SHORT = "clip-match"
ROLE = "score"
MAX_BYTES = 1024 * 1024
HEALTH = {"media": ["image", "video"]}
FRAMES = {"3": 3, "5": 5, "9": 9}.get(os.environ.get("PS_SET_FRAMES", ""), 5)   # an unknown or missing choice is 5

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




def media(body):
    """image, video or audio, from the file's type (mime) or the request's kind."""
    mime = str(body.get("mime") or "").lower()
    for m in ("image", "video", "audio"):
        if mime.startswith(m + "/"):
            return m
    kind = str(body.get("kind") or "").lower()
    return kind if kind in ("image", "video", "audio") else ""


def checked_file(body):
    f = body.get("file")
    if not isinstance(f, str) or not f.strip() or not os.path.isfile(f):
        raise ValueError("Send the path of a file on this computer as file.")
    return f


def cosine(a, b):
    dot = sum(x * y for x, y in zip(a, b))
    na, nb = math.sqrt(sum(x * x for x in a)), math.sqrt(sum(y * y for y in b))
    return dot / (na * nb) if na and nb else 0.0


def match(cos):
    """CLIP's cosines of a good match sit near 0.3 to 0.35: stretched so a good match is near 0.8, and kept in 0 to 1."""
    return min(1.0, 2.5 * max(0.0, cos))


def frame_times(seconds, n):
    """n moments spread through a video, away from its first and last frames."""
    if not seconds or seconds <= 0:
        return [0.0]
    return [round(seconds * (i + 0.5) / n, 3) for i in range(n)]


def described(body):
    for k in ("description", "text", "title"):
        v = body.get(k)
        if isinstance(v, str) and v.strip():
            return v.strip()
    raise ValueError("Send a description (or text, or title) to score the file against.")


def score(m, body):
    kind = media(body)
    if kind == "audio":
        raise ValueError("This scorer looks at pictures and videos; it can't hear sound. Use a voice scorer such as dnsmos-voice-score for sound.")
    if kind not in ("image", "video"):
        raise ValueError("Send a picture or a video (mime image/... or video/...).")
    path, text = checked_file(body), described(body)
    if kind == "image":
        text_vec, picture_vecs = model.vectors(m, [model.picture(path)], text)
    else:
        text_vec, picture_vecs = model.vectors(m, model.frames(path, frame_times(model.seconds(path), FRAMES)), text)
    if not picture_vecs:
        raise ValueError("No picture could be read from the file.")
    n = sum(match(cosine(v, text_vec)) for v in picture_vecs) / len(picture_vecs)
    return {"score": round(n, 4), "scale": "0-1"}


class Handler(Base):
    def do_POST(self):
        if not local_request(self):
            return
        if self.path != "/score":
            return self.send(404, {"error": "Not found"})
        body = self.json_body()
        if body is None:
            return
        try:   # what was sent is checked before the model is loaded
            if media(body) == "audio":
                raise ValueError("This scorer looks at pictures and videos; it can't hear sound. Use a voice scorer such as dnsmos-voice-score for sound.")
            checked_file(body), described(body)
        except ValueError as e:
            return self.send(400, {"error": str(e)})
        out = self.job(lambda m: score(m, body))
        if out is not None:
            self.send(200, out)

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
    main(9114)
