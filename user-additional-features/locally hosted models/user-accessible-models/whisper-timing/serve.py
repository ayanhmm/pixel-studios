#!/usr/bin/env python3
"""Pixel Studios host for whisper.cpp: word timings (when each word is said) for captions and sound cues.

Exposes the Pixel Studios word-timing contract on 127.0.0.1 only:
  GET  /health   -> {ok, role: "timing", name, languages}
  POST /timings  raw audio (any format ffmpeg reads); header X-Language: en | hi | hinglish | auto
                 -> {words: [{word, start, end}] (seconds), text, language}

Uses only Python's standard library, ffmpeg (to make 16 kHz mono WAV) and whisper-cli (build/bin on a Mac, bin on Windows,
in the model's own folder).
Run:  python3 serve.py --port 9102
"""
import argparse, json, os, shutil, subprocess, tempfile, threading
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

HERE = Path(os.environ.get("PS_FOLDER") or Path(__file__).resolve().parent)   # the model's own folder: this program runs from the app
# built here on a Mac (build/bin/whisper-cli); on Windows the ready-made one, unpacked into bin/ (or built, in build/bin/Release/)
EXE = "whisper-cli.exe" if os.name == "nt" else "whisper-cli"
PLACES = [HERE / "build" / "bin" / EXE, HERE / "bin" / EXE, HERE / "bin" / "Release" / EXE, HERE / "build" / "bin" / "Release" / EXE]
CLI = next((p for p in PLACES if p.exists()), PLACES[0])
SIZE = os.environ.get("PS_SET_MODEL") or "base"   # the card's Model setting: base, or small (better Hindi)
MODEL = HERE / "models" / f"ggml-{SIZE}.bin"
FFMPEG = shutil.which("ffmpeg") or "/opt/homebrew/bin/ffmpeg"
LOCK = threading.Lock()


def timings(audio: bytes, language: str):
    lang = {"hinglish": "hi", "": "auto"}.get(language, language)
    with tempfile.TemporaryDirectory() as d:
        src, wav, out = Path(d) / "in.audio", Path(d) / "in.wav", Path(d) / "out"
        src.write_bytes(audio)
        subprocess.run([FFMPEG, "-y", "-v", "error", "-i", str(src), "-ar", "16000", "-ac", "1", "-c:a", "pcm_s16le", str(wav)], check=True, capture_output=True)
        # one word per segment (-ml 1, split on words), JSON out
        r = subprocess.run([str(CLI), "-m", str(MODEL), "-l", lang, "-ml", "1", "-sow", "-oj", "-of", str(out), "-np", "-f", str(wav)],
                           capture_output=True, text=True, encoding="utf-8", errors="replace", timeout=600)
        if r.returncode != 0:
            raise RuntimeError(f"whisper-cli failed: {r.stderr[-500:]}")
        data = json.loads((Path(str(out) + ".json")).read_text(encoding="utf-8", errors="replace"))
    words = []
    for seg in data.get("transcription", []):
        w = seg.get("text", "").strip()
        if not w:
            continue
        o = seg.get("offsets", {})
        words.append({"word": w, "start": round(o.get("from", 0) / 1000, 3), "end": round(o.get("to", 0) / 1000, 3)})
    return {"words": words, "text": " ".join(x["word"] for x in words), "language": data.get("result", {}).get("language", lang)}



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
            ok = CLI.exists() and MODEL.exists()
            return self.send(200 if ok else 500, {"ok": ok, "role": "timing", "name": f"whisper.cpp ({SIZE})", "languages": ["auto", "en", "hi", "hinglish"]})
        self.send(404, {"error": "Not found"})

    def do_POST(self):
        if not local_request(self):
            return
        if self.path != "/timings":
            return self.send(404, {"error": "Not found"})
        try:
            n = int(self.headers.get("Content-Length") or 0)
            if not 0 < n <= 200 * 1024 * 1024:
                return self.send(400, {"error": "Send the audio as the request body (at most 200 MB)."})
            audio = self.rfile.read(n)
            with LOCK:
                self.send(200, timings(audio, (self.headers.get("X-Language") or "auto").strip().lower()))
        except Exception as e:   # noqa: BLE001
            self.send(500, {"error": str(e)})


if __name__ == "__main__":
    ap = argparse.ArgumentParser()
    ap.add_argument("--port", type=int, default=9102)
    a = ap.parse_args()
    if not MODEL.exists():
        raise SystemExit(f"The {SIZE} model isn't downloaded: {MODEL} is missing. This model's README says how to get it.")
    print(f"[whisper] listening on http://127.0.0.1:{a.port}", flush=True)
    ThreadingHTTPServer(("127.0.0.1", a.port), Host).serve_forever()
