"""A stand-in voice host (no real model) that writes down every /speak request it gets, one JSON line each, in
requests.jsonl in its own folder (a voice sample as its length only). It answers 1 s of tone at 24 kHz; text with
REFUSE in it gets a 400 with an error the studio should pass on."""
import io, json, math, struct, sys, wave
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
port = int(sys.argv[sys.argv.index("--port") + 1])


class H(BaseHTTPRequestHandler):
    def log_message(self, *a): pass

    def send(self, code, body, ctype="application/json"):
        b = json.dumps(body).encode() if ctype == "application/json" else body
        self.send_response(code); self.send_header("Content-Type", ctype); self.send_header("Content-Length", str(len(b))); self.end_headers(); self.wfile.write(b)

    def do_GET(self):
        if self.path == "/health": return self.send(200, {"ok": True, "role": "voice"})
        self.send(404, {})

    def do_POST(self):
        if self.path != "/speak": return self.send(404, {})
        req = json.loads(self.rfile.read(int(self.headers.get("Content-Length") or 0)))
        for k in ("voice_sample", "emotion_sample"):
            if k in req: req[k] = len(req[k])
        with open("requests.jsonl", "a", encoding="utf-8") as f: f.write(json.dumps(req, sort_keys=True) + "\n")
        if "REFUSE" in req.get("text", ""): return self.send(400, {"error": "Stand-in refuses: use the other voice."})
        buf = io.BytesIO(); w = wave.open(buf, "wb"); w.setnchannels(1); w.setsampwidth(2); w.setframerate(24000)
        w.writeframes(b"".join(struct.pack("<h", int(8000 * math.sin(i / 9))) for i in range(24000))); w.close()
        self.send(200, buf.getvalue(), "audio/wav")


ThreadingHTTPServer(("127.0.0.1", port), H).serve_forever()
