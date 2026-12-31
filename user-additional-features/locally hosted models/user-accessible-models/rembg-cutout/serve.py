#!/usr/bin/env python
"""Pixel Studios host for rembg: cuts the subject out of a picture, on Windows, a Mac or Linux.

The same endpoints as the Apple Vision host, on 127.0.0.1 only:
  GET  /health   -> {ok, role: "cutout", name, task: "cutout", model}
  POST /cutout   raw picture bytes (JPEG, PNG, WebP...); query ?crop=1 trims to the subject
                 -> image/png with a transparent background; headers X-Subjects, X-Width, X-Height
                 errors as JSON {error} with 400 (bad or empty picture), 422 (no subject found), 413 (too big), 500

rembg (MIT) runs the IS-Net model (Apache 2.0, about 180 MB) on the processor with onnxruntime. The model is downloaded
once, into the model's own folder (model/), the first time this starts; after that nothing goes online. REMBG_MODEL chooses another of rembg's.
Run:  .venv/bin/python serve.py --port 9107      (Windows: .venv\\Scripts\\python.exe serve.py --port 9107)
"""
import argparse, io, json, os, threading
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from urllib.parse import urlparse, parse_qs

HERE = Path(os.environ.get("PS_FOLDER") or Path(__file__).resolve().parent)   # the model's own folder: this program runs from the app
os.environ["U2NET_HOME"] = str(HERE / "model")   # rembg's older name for the folder; both are read, this one first
os.environ["REMBG_HOME"] = str(HERE / "model")

from PIL import Image, ImageOps
from rembg import new_session, remove

MODEL = os.environ.get("REMBG_MODEL", "isnet-general-use")
MAX_BYTES = 40 * 1024 * 1024
SEEN = 24   # a pixel at least this solid (of 255) counts as the subject
LOCK = threading.Lock()   # one picture at a time

# (2026-12-31) The card's Memory setting: "low" loads the model for each picture and lets it go after, with onnxruntime
# keeping no spare memory and using one thread; anything else ("auto", the default) loads it once here, as before.
LOW_MEMORY = os.environ.get("PS_SET_MEMORY") == "low"


def low_session():
    import onnxruntime as ort
    opts = ort.SessionOptions()
    opts.enable_cpu_mem_arena = False
    opts.enable_mem_pattern = False
    opts.intra_op_num_threads = 1
    return new_session(MODEL, sess_opts=opts)


if LOW_MEMORY:
    SESSION = None   # loaded for each picture
    print(f"[rembg] low memory: {MODEL} is loaded for each picture", flush=True)
else:
    print(f"[rembg] loading {MODEL} (the first time it is downloaded)...", flush=True)
    SESSION = new_session(MODEL)
    print("[rembg] ready", flush=True)


def cutout(data: bytes, crop: bool):
    try:
        picture = ImageOps.exif_transpose(Image.open(io.BytesIO(data))).convert("RGB")
    except Exception as e:
        raise ValueError(f"can't read the picture: {e}")
    cut = remove(picture, session=SESSION or low_session()).convert("RGBA")   # low memory: let go after this picture
    box = cut.getchannel("A").point(lambda a: 255 if a >= SEEN else 0).getbbox()
    if box is None:
        raise LookupError("no subject found")
    if crop:
        cut = cut.crop(box)
    out = io.BytesIO()
    cut.save(out, "PNG")
    return out.getvalue(), {"subjects": 1, "width": cut.width, "height": cut.height}


def local_request(h):
    """Only Pixel Studios on this computer: the Host is this address and port, and no web page sent it (a page sends Origin).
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
            return self.send(200, {"ok": True, "role": "cutout", "task": "cutout", "name": "rembg background removal", "model": MODEL})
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
    ap.add_argument("--port", type=int, default=9107)
    a = ap.parse_args()
    print(f"rembg cutout on http://127.0.0.1:{a.port}", flush=True)
    ThreadingHTTPServer(("127.0.0.1", a.port), Handler).serve_forever()
