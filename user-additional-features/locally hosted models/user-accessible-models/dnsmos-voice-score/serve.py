#!/usr/bin/env python3
"""Pixel Studios host for DNSMOS (Microsoft, CC BY 4.0): scores how clean a voice recording sounds, from 1 to 5.

The Pixel Studios scorer contract, on 127.0.0.1 only:
  GET  /health -> {ok, role: "score", name, media, loaded} (without loading the model)
  POST /score  {kind, title, description, text, file, mime}   file is the path of a sound file on this computer
               -> {"score": overall, "scale": "1-5", "details": {"speech", "background"}}, or {error} with 400, 503 or 500
The sound is read with ffmpeg as one channel at 16 kHz, the first 2 minutes at most; short sound is repeated to 9.01 s.
DNSMOS's sig_bak_ovr model scores 9.01 s windows a second apart; each window's three raw scores are corrected with
Microsoft's published polynomials, then the windows are averaged. This is our own code around Microsoft's model file.
The model's own calls are in model.py, kept apart so tests can replace it. One request at a time; nothing goes online here.
Run:  .venv/bin/python serve.py --port 9115      (Windows: .venv\\Scripts\\python.exe serve.py --port 9115)
"""
import argparse, gc, json, os, threading, time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

os.environ["HF_HUB_OFFLINE"] = "1"          # no network after setup
import model

NAME = "DNSMOS voice quality score"
SHORT = "dnsmos"
ROLE = "score"
MAX_BYTES = 1024 * 1024
HEALTH = {"media": ["audio"]}
RATE = 16000
WINDOW = 9.01           # seconds the model hears at once
WINDOW_SAMPLES = int(WINDOW * RATE)
HOP = RATE              # a window each second
# Microsoft's published corrections (DNSMOS, sig_bak_ovr, not personalised): a x^2 + b x + c of each raw score.
SPEECH = (-0.08397278, 1.22083953, 0.0052439)
BACKGROUND = (-0.13166888, 1.60915514, -0.39604546)
OVERALL = (-0.06766283, 1.11546468, 0.04602535)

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


def corrected(raw, poly):
    a, b, c = poly
    return a * raw * raw + b * raw + c


def windows(n):
    """(start, end) of each whole 9.01 s window, a second apart, in sound of n samples (already repeated to at least one window)."""
    hops = int(n // RATE - WINDOW) + 1
    out = []
    for i in range(max(hops, 1)):
        a, b = i * HOP, i * HOP + WINDOW_SAMPLES
        if b <= n:
            out.append((a, b))
    return out


def summary(raws):
    """The answer from each window's raw (speech, background, overall): corrected, then averaged."""
    if not raws:
        raise ValueError("The sound is too short to score.")
    speech = sum(corrected(r[0], SPEECH) for r in raws) / len(raws)
    background = sum(corrected(r[1], BACKGROUND) for r in raws) / len(raws)
    overall = sum(corrected(r[2], OVERALL) for r in raws) / len(raws)
    return {"score": round(overall, 3), "scale": "1-5", "details": {"speech": round(speech, 3), "background": round(background, 3)}}


def score(m, body):
    if media(body) != "audio":
        raise ValueError("This scorer listens to voice recordings only; send sound (mime audio/...).")
    sound = model.sound(checked_file(body), WINDOW_SAMPLES)
    return summary([model.raw_scores(m, sound[a:b]) for a, b in windows(len(sound))])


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
            if media(body) != "audio":
                raise ValueError("This scorer listens to voice recordings only; it can't judge pictures or videos. Send sound (mime audio/...).")
            checked_file(body)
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
    main(9115)
