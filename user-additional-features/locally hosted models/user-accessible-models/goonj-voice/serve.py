#!/usr/bin/env python
"""Pixel Studios host for goonj-1-82M (a Kokoro-82M fine-tune for Hindi, Indian English and Hinglish).

Exposes the Pixel Studios voice contract on 127.0.0.1 only:
  GET  /health  -> {ok, role: "voice", name, voices, languages}
  POST /speak   {text, language?: "hi" | "en" | "hinglish" | "auto", voice?: e.g. "hi_meera", speed?: 0.5-2}  -> audio/wav (24 kHz mono)

Text: Hindi in Devanagari, English in English letters. Romanised Hindi words that are in the model's
lexicon (model/hinglish_lexicon.py) are read as Hindi; other Latin words as English.
Run:  .venv/bin/python serve.py --port 9103
"""
import argparse, io, json, os, re, sys, threading
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

HERE = Path(os.environ.get("PS_FOLDER") or Path(__file__).resolve().parent)   # the model's own folder: this program runs from the app
MODEL = HERE / "model"
sys.path.insert(0, str(MODEL))

import numpy as np
import soundfile as sf
import torch
from kokoro import KModel
from misaki import en
from misaki.espeak import EspeakFallback, EspeakG2P
from hinglish_lexicon import HINDI_LEX


def espeak_data_short_path():
    """espeak-ng (in phonemizer-fork) silently ignores a data folder whose full path is longer than about 160
    characters, then fails. Inside a deep folder (another Mac, a longer user name), use a copy in the system's
    temporary folder instead: about 19 MB, made once and reused."""
    import espeakng_loader, hashlib, shutil, tempfile
    src = os.path.realpath(espeakng_loader.get_data_path())
    if len(src) <= 140:
        return src
    dst = os.path.join(tempfile.gettempdir(), "pixel-espeak-" + hashlib.sha1(src.encode()).hexdigest()[:10])
    if not os.path.isfile(os.path.join(dst, "phontab")):
        tmp = dst + f".{os.getpid()}"
        shutil.copytree(src, tmp, dirs_exist_ok=True)
        shutil.rmtree(dst, ignore_errors=True)   # macOS clears old files in the temp folder, leaving a half-empty copy (no phontab): replace it
        try:
            os.replace(tmp, dst)
        except OSError:
            shutil.rmtree(tmp, ignore_errors=True)   # another copy of the host got there first
    return dst


from phonemizer.backend.espeak.wrapper import EspeakWrapper
EspeakWrapper.set_data_path(espeak_data_short_path())

DEVANAGARI = re.compile(r"[ऀ-ॿ]")
VOICES = sorted(p.stem for p in (MODEL / "voices").glob("*.pt"))
DEFAULT_VOICE = "hi_meera" if "hi_meera" in VOICES else VOICES[0]
LOCK = threading.Lock()   # one sentence at a time: the model isn't shared between threads

# (2026-12-31) The card's settings: Processor use (PS_SET_THREADS: 1, 2 or 4 threads, 4 as before) and Memory (PS_SET_MEMORY:
# "low" loads the model for each line and lets it go after; anything else loads it once here, as before).
THREADS = {"1": 1, "2": 2, "4": 4}.get(os.environ.get("PS_SET_THREADS", ""), 4)
LOW_MEMORY = os.environ.get("PS_SET_MEMORY") == "low"


def load_model():
    return KModel(repo_id="hexgrad/Kokoro-82M", config=str(MODEL / "config.json"), model=str(MODEL / "kokoro_hindi_final.pth")).eval()


torch.set_num_threads(THREADS)
if LOW_MEMORY:
    model = None   # loaded for each line
    print("[goonj] low memory: the model is loaded for each line", flush=True)
else:
    print("[goonj] loading the model…", flush=True)
    model = load_model()
G2P_HI = EspeakG2P(language="hi")
G2P_EN = en.G2P(trf=False, british=False, fallback=EspeakFallback(british=False))
PACKS = {}
print(f"[goonj] ready: {len(VOICES)} voices", flush=True)


def pack(voice):
    if voice not in PACKS:
        PACKS[voice] = torch.load(MODEL / "voices" / f"{voice}.pt", map_location="cpu", weights_only=True)
    return PACKS[voice]


def phonemes_en(text):
    ps, _ = G2P_EN(text)
    return ps


def phonemes_hi(text):
    ps, _ = G2P_HI(text)
    return ps


def phonemes(text, language):
    """Devanagari runs -> Hindi; Latin words: lexicon hits -> Hindi, the rest -> English."""
    if language == "en" and not DEVANAGARI.search(text):
        return phonemes_en(text)
    if language == "hi" and not re.search(r"[A-Za-z]", text):
        return phonemes_hi(text)
    out, run, run_lang = [], [], None
    def flush():
        if run:
            chunk = " ".join(run)
            out.append(phonemes_hi(chunk) if run_lang == "hi" else phonemes_en(chunk))
            run.clear()
    for word in re.findall(r"\S+", text):
        core = re.sub(r"[^\wऀ-ॿ']", "", word).lower()
        if DEVANAGARI.search(word):
            lang, w = "hi", word
        elif core in HINDI_LEX:
            lang, w = "hi", HINDI_LEX[core] + re.sub(r"[\w']", "", word)
        else:
            lang, w = "en", word
        if lang != run_lang:
            flush()
            run_lang = lang
        run.append(w)
    flush()
    return " ".join(p for p in out if p)


def speak(text, language, voice, speed):
    sentences = [s.strip() for s in re.split(r"(?<=[.!?।])\s+", text) if s.strip()]
    audio = []
    p = pack(voice)
    m = model or load_model()   # low memory: loaded for this line, let go when it ends
    for s in sentences:
        ps = phonemes(s, language)
        for i in range(0, len(ps), 500):   # Kokoro takes at most ~510 phonemes at once
            chunk = ps[i:i + 500]
            if not chunk.strip():
                continue
            with torch.no_grad():
                a = m(chunk, p[min(len(chunk) - 1, p.shape[0] - 1)], speed=speed)
            audio.append(a.numpy())
            audio.append(np.zeros(int(24000 * 0.12), dtype=np.float32))   # a short breath between sentences
    if not audio:
        raise ValueError("Nothing to say.")
    buf = io.BytesIO()
    sf.write(buf, np.concatenate(audio), 24000, format="WAV")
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
            return self.send(200, {"ok": True, "role": "voice", "name": "goonj-1-82M", "voices": VOICES, "languages": ["hi", "en", "hinglish"]})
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
            voice = str(body.get("voice") or DEFAULT_VOICE)
            if voice not in VOICES:
                return self.send(400, {"error": f"Unknown voice {voice}. Voices: {', '.join(VOICES)}"})
            speed = float(body.get("speed") or 1.0)
            if not 0.5 <= speed <= 2:
                return self.send(400, {"error": "speed is 0.5 to 2"})
            language = str(body.get("language") or "auto")
            with LOCK:
                wav = speak(text, language, voice, speed)
            self.send(200, wav, "audio/wav")
        except Exception as e:   # noqa: BLE001
            self.send(500, {"error": str(e)})


if __name__ == "__main__":
    ap = argparse.ArgumentParser()
    ap.add_argument("--port", type=int, default=9103)
    a = ap.parse_args()
    print(f"[goonj] listening on http://127.0.0.1:{a.port}", flush=True)
    ThreadingHTTPServer(("127.0.0.1", a.port), Host).serve_forever()
