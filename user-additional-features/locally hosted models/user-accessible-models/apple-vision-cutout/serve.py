#!/usr/bin/env python3
"""Pixel Studios host for Apple Vision background removal: cuts the subject out of a picture.

Exposes on 127.0.0.1 only:
  GET  /health   -> {ok, role: "cutout", name, task: "cutout"}
  POST /cutout   raw picture bytes (JPEG, PNG, HEIC, WebP…); query ?crop=1 trims to the subject
                 -> image/png with a transparent background; headers X-Subjects, X-Width, X-Height
                 errors as JSON {error} with 400 (bad or empty picture), 422 (no subject found), 413 (too big), 500

Uses only Python's standard library and bin/cutout in the model's own folder (Swift + Apple's Vision framework, macOS 14 or later,
no model download: the model is part of macOS and runs on the Neural Engine). The setup builds it.
Run:  python3 serve.py --port 9105
"""
import argparse, json, os, subprocess, tempfile, threading
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from urllib.parse import urlparse, parse_qs

HERE = Path(os.environ.get("PS_FOLDER") or Path(__file__).resolve().parent)   # the model's own folder: this program runs from the app
CLI = HERE / "bin" / "cutout"
MAX_BYTES = 40 * 1024 * 1024
LOCK = threading.Lock()   # one picture at a time


def cutout(data: bytes, crop: bool):
    with tempfile.TemporaryDirectory() as d:
        src, out = Path(d) / "in.image", Path(d) / "out.png"
        src.write_bytes(data)
        r = subprocess.run([str(CLI), str(src), str(out)] + (["--crop"] if crop else []), capture_output=True, text=True, timeout=120)
        if r.returncode == 1:
            raise ValueError(r.stderr.strip() or "can't read the picture")
        if r.returncode == 2:
            raise LookupError("no subject found")
        if r.returncode != 0:
            raise RuntimeError(r.stderr.strip()[-400:] or "cutout failed")
        info = json.loads(r.stdout.strip().splitlines()[-1])
        return out.read_bytes(), info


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
    def send(self, code, body, ctype="application/json", headers=None):
        if isinstance(body, (dict, list)):
            body = json.dumps(body).encode()
        self.send_response(code)
        self.send_header("Content-Type", ctype)
        self.send_header("Content-Length", str(len(body)))
        for k, v in (headers or {}).items():
            self.send_header(k, str(v))
        self.end_headers()
        self.wfile.write(body)

    def do_GET(self):
        if not local_request(self):
            return
        if urlparse(self.path).path == "/health":
            ok = CLI.exists()
            return self.send(200 if ok else 503, {"ok": ok, "role": "cutout", "task": "cutout", "name": "Apple Vision background removal"}
                             if ok else {"ok": False, "error": "bin/cutout missing: set this model up again"})
        self.send(404, {"error": "not found"})

    def do_POST(self):
        if not local_request(self):
            return
        u = urlparse(self.path)
        if u.path != "/cutout":
            return self.send(404, {"error": "not found"})
        n = int(self.headers.get("Content-Length") or 0)
        if n <= 0:
            return self.send(400, {"error": "send the picture's bytes as the body"})
        if n > MAX_BYTES:
            return self.send(413, {"error": "picture over 40 MB"})
        data = self.rfile.read(n)
        crop = parse_qs(u.query).get("crop", ["0"])[0] in ("1", "true", "yes")
        if not LOCK.acquire(timeout=60):
            return self.send(503, {"error": "busy, try again"})
        try:
            png, info = cutout(data, crop)
        except ValueError as e:
            return self.send(400, {"error": str(e)})
        except LookupError as e:
            return self.send(422, {"error": str(e)})
        except Exception as e:
            return self.send(500, {"error": str(e)})
        finally:
            LOCK.release()
        self.send(200, png, "image/png", {"X-Subjects": info.get("subjects", 0), "X-Width": info.get("width", 0), "X-Height": info.get("height", 0)})

    def log_message(self, *a):
        pass


if __name__ == "__main__":
    ap = argparse.ArgumentParser()
    ap.add_argument("--port", type=int, default=9105)
    a = ap.parse_args()
    print(f"Apple Vision cutout on http://127.0.0.1:{a.port}", flush=True)
    ThreadingHTTPServer(("127.0.0.1", a.port), Handler).serve_forever()
