# A stand-in embedder for the tests: POST /embed {"texts": [...]} answers {"vectors": [[...], ...]}.
# No real model. Words that mean the same thing share one number of the 64, so "sea" and "ocean waves" come out
# close and "city traffic" comes out far. Other words land on a number picked from their letters, weakly.
# A text with FAIL in it gets a 500, so the tests can check what happens when the embedder breaks.
import json, math, re, sys, zlib
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

port = int(sys.argv[sys.argv.index("--port") + 1])
DIMS = 64
GROUPS = [
    "sea ocean waves wave beach shore surf tide coast",
    "dog dogs puppy bark barking hound",
    "cat cats kitten meow",
    "rain storm thunder thunderstorm drizzle shower",
    "city street traffic town cars downtown night",
    "apple apples fruit orange banana",
    "forest woods trees tree jungle",
    "bell chime ring ding",
    "laugh laughing giggle laughter chuckle",
    "music song tune melody",
    "voice voiceover narration speech",
    "fire flames burning campfire",
    "space stars galaxy planet rocket",
    "mountain mountains hill peak",
]
CONCEPT = {w: i for i, g in enumerate(GROUPS) for w in g.split()}

def vector(text):
    v = [0.0] * DIMS
    for w in re.findall(r"[a-z]+", text.lower()):
        if w in CONCEPT:
            v[CONCEPT[w]] += 1.0
        else:
            v[32 + zlib.crc32(w.encode()) % 32] += 0.15
    n = math.sqrt(sum(x * x for x in v)) or 1.0
    return [x / n for x in v]

class H(BaseHTTPRequestHandler):
    def log_message(self, *a): pass
    def send(self, code, body):
        b = json.dumps(body).encode()
        self.send_response(code); self.send_header("Content-Type", "application/json"); self.send_header("Content-Length", str(len(b))); self.end_headers(); self.wfile.write(b)
    def do_GET(self):
        if self.path in ("/health", "/"): return self.send(200, {"ok": True})
        self.send(404, {})
    def do_POST(self):
        if self.path != "/embed": return self.send(404, {})
        req = json.loads(self.rfile.read(int(self.headers.get("Content-Length") or 0)) or b"{}")
        texts = req.get("texts")
        if not isinstance(texts, list) or not all(isinstance(t, str) for t in texts): return self.send(400, {"error": "send texts"})
        if any("FAIL" in t for t in texts): return self.send(500, {"error": "the stand-in embedder was asked to fail"})
        with open("calls.log", "a") as f: f.write(json.dumps(texts) + "\n")
        self.send(200, {"vectors": [vector(t) for t in texts]})

print("fake embedder listening", port, flush=True)
ThreadingHTTPServer(("127.0.0.1", port), H).serve_forever()
