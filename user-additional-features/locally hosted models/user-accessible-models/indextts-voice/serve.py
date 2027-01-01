#!/usr/bin/env python
"""Pixel Studios host for an expressive voice model. This file is the same in every such host; what the model is and how
its request is read are in engine.py beside it, and the model's own calls are in model.py.

The Pixel Studios voice contract, on 127.0.0.1 only:
  GET  /health -> {ok, role: "voice", name, voices, languages, loaded}
  POST /speak  {text, language?, voice?, speed?, emotion?, intensity?, direction?, voice_description?, voice_sample?, emotion_sample?, seed?}
               -> audio/wav, or {error} with 400 (what was sent), 503 (busy or short of memory) or 500
One line is spoken at a time: another waits its turn for up to 4 minutes. The model is loaded for the first line and let
go after --idle minutes with nothing to say, or after every line when engine.py sets LET_GO_EACH. Nothing is fetched from the internet here (setup.py downloads the model).
Run:  .venv/bin/python serve.py --port <port>
"""
import argparse, gc, json, os, subprocess, sys, threading, time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

os.environ["HF_HUB_OFFLINE"] = "1"         # no network after setup
os.environ["TRANSFORMERS_OFFLINE"] = "1"
import engine

LOCK = threading.Lock()                     # one line at a time: the model isn't shared between threads
WAIT_SECONDS = 240                          # how long a second line waits its turn
STATE = {"model": None, "used": time.time()}


class Short(Exception):
    """Not enough free memory to load the model."""


def free_gb():
    """Free memory in GB (free + inactive pages on a Mac, MemAvailable on Linux), or None when it can't be read."""
    try:
        if sys.platform == "darwin":
            out = subprocess.run(["vm_stat"], capture_output=True, text=True, timeout=5).stdout
            size = int(out.split("page size of")[1].split()[0])
            pages = {k.strip(): int(v.strip().rstrip(".")) for k, v in (l.split(":") for l in out.splitlines()[1:] if ":" in l)}
            return (pages.get("Pages free", 0) + pages.get("Pages inactive", 0) + pages.get("Pages speculative", 0)) * size / 1e9
        if os.path.exists("/proc/meminfo"):
            for line in open("/proc/meminfo"):
                if line.startswith("MemAvailable:"):
                    return int(line.split()[1]) / 1e6
    except Exception:   # noqa: BLE001
        return None
    return None


def model():
    if STATE["model"] is None:
        gb = free_gb()
        if gb is not None and gb < engine.NEED_GB:
            raise Short(f"{engine.NAME} needs about {engine.NEED_GB:g} GB of free memory to load, and this computer has {gb:.1f} GB free. "
                        "Close other apps or stop other local models (Connections), then try again.")
        os.environ["PS_FREE_GB"] = "" if gb is None else f"{gb:.1f}"   # for a model that loads in less memory when there is little
        print(f"[{engine.SHORT}] loading the model…", flush=True)
        STATE["model"] = engine.load()
        print(f"[{engine.SHORT}] ready", flush=True)
    return STATE["model"]


def idle_watch(minutes):
    """Let the model go after this many minutes with nothing to say (0: keep it)."""
    while minutes > 0:
        time.sleep(min(15, max(1, minutes * 30)))
        if STATE["model"] is not None and time.time() - STATE["used"] > minutes * 60 and LOCK.acquire(blocking=False):
            try:
                engine.unload(STATE["model"])
                STATE["model"] = None
                gc.collect()
                print(f"[{engine.SHORT}] let the model go (idle)", flush=True)
            finally:
                LOCK.release()


def local_request(h):
    """Only Pixel Studios on this computer: the Host is this address and port, and no web page sent it (a page sends Origin)."""
    port = h.server.server_address[1]
    host = (h.headers.get("Host") or "").strip().lower()
    if host not in (f"127.0.0.1:{port}", f"localhost:{port}") or h.headers.get("Origin") is not None:
        h.rfile.read(min(int(h.headers.get("Content-Length") or 0), 30_000_000))   # taken in first, or the refusal may not arrive
        h.send_response(403)
        h.send_header("Content-Length", "0")
        h.end_headers()
        return False
    return True


def problem(body):
    """What's wrong with a /speak request in the fields every such host reads, or None."""
    text = body.get("text")
    if not isinstance(text, str) or not text.strip() or len(text) > engine.MAX_TEXT:
        return f"text must be 1 to {engine.MAX_TEXT} characters"
    for k in ("direction", "voice_description"):
        if body.get(k) is not None and not (isinstance(body[k], str) and len(body[k]) <= 300):
            return f"{k} is text of at most 300 characters"
    if body.get("seed") is not None and not (isinstance(body["seed"], int) and 0 <= body["seed"] <= 2147483647):
        return "seed is a whole number from 0 to 2147483647"
    if body.get("speed") is not None and not (isinstance(body["speed"], (int, float)) and 0.5 <= body["speed"] <= 2):
        return "speed is 0.5 to 2"
    if body.get("intensity") is not None and not (isinstance(body["intensity"], (int, float)) and 0 <= body["intensity"] <= 2):
        return "intensity is 0 to 2"
    for k in ("voice_sample", "emotion_sample"):
        if body.get(k) is not None and not (isinstance(body[k], str) and len(body[k]) <= 14_000_000):
            return f"{k} is a WAV file in base64, at most 10 MB"
    return engine.problem(body)


class Host(BaseHTTPRequestHandler):
    def log_message(self, *a):
        pass

    def send(self, code, body, ctype="application/json"):
        b = json.dumps(body).encode() if ctype == "application/json" else body
        self.send_response(code)
        self.send_header("Content-Type", ctype)
        self.send_header("Content-Length", str(len(b)))
        self.end_headers()
        self.wfile.write(b)

    def do_GET(self):
        if not local_request(self):
            return
        if self.path == "/health":
            return self.send(200, {"ok": True, "role": "voice", "name": engine.NAME, "voices": list(engine.VOICES),
                                   "languages": engine.LANGUAGES, "loaded": STATE["model"] is not None})
        self.send(404, {"error": "Not found"})

    def do_POST(self):
        if not local_request(self):
            return
        if self.path != "/speak":
            return self.send(404, {"error": "Not found"})
        try:
            n = int(self.headers.get("Content-Length") or 0)
            if n > 30_000_000:
                return self.send(400, {"error": "The request is too big."})
            body = json.loads(self.rfile.read(n) or b"{}")
            if not isinstance(body, dict):
                return self.send(400, {"error": "Send a JSON object."})
        except ValueError:
            return self.send(400, {"error": "Send a JSON object."})
        bad = problem(body)
        if bad:
            return self.send(400, {"error": bad})
        if not LOCK.acquire(timeout=WAIT_SECONDS):
            return self.send(503, {"error": f"{engine.NAME} is still speaking another line. Try again in a moment."})
        try:
            STATE["used"] = time.time()
            wav = engine.speak(model(), body)
            STATE["used"] = time.time()
            if getattr(engine, "LET_GO_EACH", False):   # the card's Memory setting asks for the least memory between lines
                engine.unload(STATE["model"])
                STATE["model"] = None
                gc.collect()
            self.send(200, wav, "audio/wav")
        except Short as e:
            self.send(503, {"error": str(e)})
        except ValueError as e:
            self.send(400, {"error": str(e)})
        except Exception as e:   # noqa: BLE001
            self.send(500, {"error": f"{engine.NAME} failed: {e}"})
        finally:
            LOCK.release()


if __name__ == "__main__":
    ap = argparse.ArgumentParser()
    ap.add_argument("--port", type=int, required=True)
    ap.add_argument("--idle", type=float, default=10, help="minutes with nothing to say before the model is let go (0: keep it)")
    a = ap.parse_args()
    threading.Thread(target=idle_watch, args=(a.idle,), daemon=True).start()
    print(f"[{engine.SHORT}] listening on http://127.0.0.1:{a.port}", flush=True)
    ThreadingHTTPServer(("127.0.0.1", a.port), Host).serve_forever()
