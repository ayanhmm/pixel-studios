#!/usr/bin/env python3
"""Pixel Studios host for EmbeddingGemma 300M (Google, Gemma licence): an embedder for Semantic search.

The Pixel Studios embedder contract, on 127.0.0.1 only:
  GET  /health -> {ok, role: "embedder", name, loaded} (without loading the model)
  POST /embed  {"texts": ["...", ...]} -> {"vectors": [[...768 numbers...], ...]}  (one per text, length 1)

Runs the 4-bit ONNX build (onnx-community) on the processor with onnxruntime and the model's tokenizer; each text gets the
model's sentence-similarity prefix and is cut at 512 tokens. The card's Texts at a time setting runs 1, 8 or all the texts
of a request together (all unless changed). The model's own calls are in model.py, kept apart so tests can replace it.
One request at a time; nothing goes online here.
Run:  .venv/bin/python serve.py --port 9116      (Windows: .venv\\Scripts\\python.exe serve.py --port 9116)
"""
import argparse, gc, json, os, threading, time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

os.environ["HF_HUB_OFFLINE"] = "1"          # no network after setup
import model

NAME = "EmbeddingGemma 300M (embedder)"
SHORT = "embeddinggemma"
ROLE = "embedder"
MAX_BYTES = 4 * 1024 * 1024
MAX_TEXTS = 64
HEALTH = {}
BATCH = {"1": 1, "8": 8}.get(os.environ.get("PS_SET_BATCH", ""), 0)   # 0: all the texts at once (the default, also for an unknown choice)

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




def batches(texts, size):
    if not size:
        return [texts]
    return [texts[i:i + size] for i in range(0, len(texts), size)]


def embed(m, texts):
    out = []
    for part in batches(texts, BATCH):
        out.extend(model.embed(m, part))
    return {"vectors": [[round(float(x), 6) for x in row] for row in out]}


class Handler(Base):
    def do_POST(self):
        if not local_request(self):
            return
        if self.path != "/embed":
            return self.send(404, {"error": "Not found"})
        body = self.json_body()
        if body is None:
            return
        texts = body.get("texts")
        if not isinstance(texts, list) or not texts or len(texts) > MAX_TEXTS or not all(isinstance(t, str) for t in texts):
            return self.send(400, {"error": f"\"texts\" must be 1 to {MAX_TEXTS} strings."})
        out = self.job(lambda m: embed(m, texts))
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
    main(9116)
