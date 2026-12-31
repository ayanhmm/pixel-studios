#!/usr/bin/env python3
"""Pixel Studios host for multilingual-e5-small (Microsoft/intfloat, MIT): an embedder for Semantic search.

Exposes the Pixel Studios embedder contract on 127.0.0.1 only:
  GET  /health -> {ok, role: "embedder", name}
  POST /embed  {"texts": ["...", ...]} -> {"vectors": [[...384 numbers...], ...]}  (one per text, length 1)

Runs the 8-bit quantized ONNX model (models/model_quantized.onnx, 118 MB) on the CPU with onnxruntime and the model's
tokenizer. Hindi, English and about 100 other languages. The model wants a prefix on each text; the studio sends plain
texts, so "query: " (the symmetric-similarity prefix) is added here. Run:  venv/bin/python serve.py --port 9110
"""
import argparse, json, os, threading
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

import numpy as np
import onnxruntime as ort
from tokenizers import Tokenizer

HERE = Path(os.environ.get("PS_FOLDER") or Path(__file__).resolve().parent)   # the model's own folder: this program runs from the app
MODEL = HERE / "models" / "model_quantized.onnx"
TOKENIZER = HERE / "models" / "tokenizer.json"
MAX_TOKENS, MAX_TEXTS = 512, 64
LOCK = threading.Lock()
_state = {}
# (2026-12-31) The card's settings. Memory (PS_SET_MEMORY): "low" lets the model go after every request and has
# onnxruntime keep no spare memory, on one thread; anything else keeps it loaded, as before. Texts at a time
# (PS_SET_BATCH): "1" or "8" texts per run; anything else ("all", the default) runs every text of a request at once, as before.
LOW_MEMORY = os.environ.get("PS_SET_MEMORY") == "low"
BATCH = {"1": 1, "8": 8}.get(os.environ.get("PS_SET_BATCH", ""), 0)

def load():
    if not _state:
        opts = ort.SessionOptions()
        opts.intra_op_num_threads = 2    # keep the Mac usable while it reads the Catalog
        if LOW_MEMORY:
            opts.enable_cpu_mem_arena = False
            opts.enable_mem_pattern = False
            opts.intra_op_num_threads = 1
        tok = Tokenizer.from_file(str(TOKENIZER))
        tok.enable_truncation(max_length=MAX_TOKENS)
        tok.enable_padding(pad_id=1, pad_token="<pad>")   # XLM-R's pad id
        _state["tok"], _state["sess"] = tok, ort.InferenceSession(str(MODEL), opts, providers=["CPUExecutionProvider"])
        _state["inputs"] = {i.name for i in _state["sess"].get_inputs()}
    return _state["tok"], _state["sess"], _state["inputs"]

def embed(texts):
    if BATCH and len(texts) > BATCH:
        return [v for i in range(0, len(texts), BATCH) for v in embed_run(texts[i:i + BATCH])]
    return embed_run(texts)

def embed_run(texts):
    tok, sess, wanted = load()
    enc = tok.encode_batch(["query: " + t for t in texts])
    ids = np.array([e.ids for e in enc], dtype=np.int64)
    mask = np.array([e.attention_mask for e in enc], dtype=np.int64)
    feeds = {"input_ids": ids, "attention_mask": mask}
    if "token_type_ids" in wanted:
        feeds["token_type_ids"] = np.zeros_like(ids)
    hidden = sess.run(None, feeds)[0]                       # (batch, tokens, 384)
    m = mask[:, :, None].astype(np.float32)
    mean = (hidden * m).sum(axis=1) / np.maximum(m.sum(axis=1), 1e-9)
    mean /= np.maximum(np.linalg.norm(mean, axis=1, keepdims=True), 1e-9)
    return [[round(float(x), 6) for x in row] for row in mean]

def local_request(h):
    """Only Pixel Studios on this Mac: the Host is this address and port, and no web page sent it (a page sends Origin)."""
    port = h.server.server_address[1]
    host = (h.headers.get("Host") or "").strip().lower()
    if host not in (f"127.0.0.1:{port}", f"localhost:{port}") or h.headers.get("Origin") is not None:
        h.send_response(403)
        h.send_header("Content-Length", "0")
        h.end_headers()
        return False
    return True

class Host(BaseHTTPRequestHandler):
    def log_message(self, *a):
        pass

    def send(self, code, body):
        b = json.dumps(body, ensure_ascii=False).encode()
        self.send_response(code)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(b)))
        self.end_headers()
        self.wfile.write(b)

    def do_GET(self):
        if not local_request(self):
            return
        if self.path == "/health":
            ok = MODEL.exists() and TOKENIZER.exists()
            return self.send(200 if ok else 500, {"ok": ok, "role": "embedder", "name": "multilingual-e5-small"})
        self.send(404, {"error": "Not found"})

    def do_POST(self):
        if not local_request(self):
            return
        if self.path != "/embed":
            return self.send(404, {"error": "Not found"})
        try:
            n = int(self.headers.get("Content-Length") or 0)
            if not 0 < n <= 4 * 1024 * 1024:
                return self.send(400, {"error": "Send {\"texts\": [...]} as the request body (at most 4 MB)."})
            texts = json.loads(self.rfile.read(n)).get("texts")
            if not isinstance(texts, list) or not texts or len(texts) > MAX_TEXTS or not all(isinstance(t, str) for t in texts):
                return self.send(400, {"error": f"\"texts\" must be 1 to {MAX_TEXTS} strings."})
            with LOCK:
                try:
                    vectors = embed(texts)
                finally:
                    if LOW_MEMORY:
                        _state.clear()   # let the model go until the next request
                self.send(200, {"vectors": vectors})
        except Exception as e:   # noqa: BLE001
            self.send(500, {"error": str(e)})

if __name__ == "__main__":
    ap = argparse.ArgumentParser()
    ap.add_argument("--port", type=int, default=9110)
    a = ap.parse_args()
    print(f"[multilingual-e5-small] listening on http://127.0.0.1:{a.port}", flush=True)
    ThreadingHTTPServer(("127.0.0.1", a.port), Host).serve_forever()
