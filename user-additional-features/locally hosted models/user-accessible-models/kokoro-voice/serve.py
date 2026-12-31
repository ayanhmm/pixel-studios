#!/usr/bin/env python
"""Pixel Studios host for Kokoro-82M (ONNX, int8): a small, fast voice, best in English, with four Hindi voices.

Exposes the Pixel Studios voice contract on 127.0.0.1 only:
  GET  /health  -> {ok, role: "voice", name, voices, languages}
  POST /speak   {text, language?: "en" | "hi" | "hinglish" | "auto", voice?: e.g. "af_heart" or "hf_alpha", speed?: 0.5-2}  -> audio/wav

Hindi text in Devanagari is read with espeak-ng's Hindi phonemes; English letters with American English.
Mixed (Hinglish) text is read run by run in the same voice.
Run:  .venv/bin/python serve.py --port 9101
"""
import argparse, io, json, os, re, threading
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

import numpy as np
import soundfile as sf
from kokoro_onnx import Kokoro

HERE = Path(os.environ.get("PS_FOLDER") or Path(__file__).resolve().parent)   # the model's own folder: this program runs from the app
DEVANAGARI = re.compile(r"[ऀ-ॿ]")
LOCK = threading.Lock()

MODEL_FILE, VOICES_FILE = HERE / "model" / "kokoro-v1.0.int8.onnx", HERE / "model" / "voices-v1.0.bin"
# (2026-12-31) The card's Memory setting: "low" loads the model for each line and lets it go after, with onnxruntime keeping
# no spare memory and using one thread; anything else ("auto", the default) loads it once here, as before.
LOW_MEMORY = os.environ.get("PS_SET_MEMORY") == "low"


def load_kokoro():
    if not LOW_MEMORY:
        return Kokoro(str(MODEL_FILE), str(VOICES_FILE))
    import onnxruntime as rt
    opts = rt.SessionOptions()
    opts.enable_cpu_mem_arena = False
    opts.enable_mem_pattern = False
    opts.intra_op_num_threads = 1
    return Kokoro.from_session(rt.InferenceSession(str(MODEL_FILE), opts, providers=["CPUExecutionProvider"]), str(VOICES_FILE))


if LOW_MEMORY:
    kokoro = None   # loaded for each line
    with np.load(VOICES_FILE) as packed:   # the voices' names, without the model
        VOICES = sorted(packed.keys())
    print(f"[kokoro] low memory: the model is loaded for each line; {len(VOICES)} voices", flush=True)
else:
    print("[kokoro] loading the model…", flush=True)
    kokoro = load_kokoro()
    VOICES = sorted(kokoro.get_voices())
    print(f"[kokoro] ready: {len(VOICES)} voices", flush=True)


def runs(text):
    """Split into runs of Devanagari (Hindi) and Latin (English) words."""
    out, cur, lang = [], [], None
    for w in re.findall(r"\S+", text):
        l = "hi" if DEVANAGARI.search(w) else "en-us"
        if l != lang and cur:
            out.append((lang, " ".join(cur)))
            cur = []
        lang = l
        cur.append(w)
    if cur:
        out.append((lang, " ".join(cur)))
    return out


def speak(text, language, voice, speed):
    if language == "hi":
        parts = [("hi", text)]
    elif language == "en" and not DEVANAGARI.search(text):
        parts = [("en-us", text)]
    else:
        parts = runs(text)
    audio, sr = [], 24000
    k = kokoro or load_kokoro()
    for lang, t in parts:
        samples, sr = k.create(t, voice=voice, speed=speed, lang=lang)
        audio.append(samples)
    del k   # low memory: let it go after the line
    buf = io.BytesIO()
    sf.write(buf, np.concatenate(audio), sr, format="WAV")
    return buf.getvalue()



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
            return self.send(200, {"ok": True, "role": "voice", "name": "Kokoro-82M (ONNX int8)", "voices": VOICES, "languages": ["en", "hi", "hinglish"]})
        self.send(404, {"error": "Not found"})

    def do_POST(self):
        if not local_request(self):
            return
        if self.path != "/speak":
            return self.send(404, {"error": "Not found"})
        try:
            body = json.loads(self.rfile.read(int(self.headers.get("Content-Length") or 0)) or b"{}")
            text = str(body.get("text") or "").strip()
            if not text or len(text) > 5000:
                return self.send(400, {"error": "text must be 1 to 5000 characters"})
            language = str(body.get("language") or "auto")
            voice = str(body.get("voice") or ("hf_alpha" if language in ("hi", "hinglish") or DEVANAGARI.search(text) else "af_heart"))
            if voice not in VOICES:
                return self.send(400, {"error": f"Unknown voice {voice}"})
            speed = float(body.get("speed") or 1.0)
            if not 0.5 <= speed <= 2:
                return self.send(400, {"error": "speed is 0.5 to 2"})
            with LOCK:
                wav = speak(text, language, voice, speed)
            self.send(200, wav, "audio/wav")
        except Exception as e:   # noqa: BLE001
            self.send(500, {"error": str(e)})


if __name__ == "__main__":
    ap = argparse.ArgumentParser()
    ap.add_argument("--port", type=int, default=9101)
    a = ap.parse_args()
    print(f"[kokoro] listening on http://127.0.0.1:{a.port}", flush=True)
    ThreadingHTTPServer(("127.0.0.1", a.port), Host).serve_forever()
