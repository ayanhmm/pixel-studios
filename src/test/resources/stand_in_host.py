
import json, math, struct, subprocess, sys, tempfile, wave, io, os
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
port = int(sys.argv[sys.argv.index("--port") + 1])
class H(BaseHTTPRequestHandler):
    def log_message(self, *a): pass
    def send(self, code, body, ctype="application/json"):
        b = json.dumps(body).encode() if ctype == "application/json" else body
        self.send_response(code); self.send_header("Content-Type", ctype); self.send_header("Content-Length", str(len(b))); self.end_headers(); self.wfile.write(b)
    def do_GET(self):
        if self.path in ("/health", "/"): return self.send(200, {"ok": True})
        self.send(404, {})
    def do_POST(self):
        body = self.rfile.read(int(self.headers.get("Content-Length") or 0))
        if self.path == "/speak":
            req = json.loads(body)
            if req.get("voice") == "bad": return self.send(400, {"error": "no such voice"})
            buf = io.BytesIO(); w = wave.open(buf, "wb"); w.setnchannels(1); w.setsampwidth(2); w.setframerate(16000)
            w.writeframes(b"".join(struct.pack("<h", int(8000 * math.sin(i / 8))) for i in range(16000))); w.close()
            return self.send(200, buf.getvalue(), "audio/wav")
        if self.path == "/timings":
            return self.send(200, {"words": [{"word": "Hello", "start": 0.1, "end": 0.5}, {"word": "there", "start": 0.5, "end": 0.9}], "text": "Hello there", "lang": self.headers.get("X-Language")})
        if self.path == "/render":
            req = json.loads(body)
            if "slow-render" in req["html"]:   # (2026-12-08) a long render, to stop midway
                import time; time.sleep(8)
            seen = req["html"]
            if 'class="ps3d-land"' in seen:   # (2026-12-26) a 3D scene: its land's scripts, and each of its cast packed under its address (there the address is only a name)
                import re
                cast = [u for g in re.findall(r'data-ps3d-glbs="([^"]*)"', seen) for u in json.loads(g.replace("&quot;", '"'))]
                # (2026-12-28) and the pictures it names (a land's pictures, a saved material's maps), by the same rule
                shown = [re.sub(r"^/?user-data/", "", u) for g in re.findall(r'data-ps3d-pictures="([^"]*)"', seen) for u in json.loads(g.replace("&quot;", '"'))]
                if "PS3D.bootLands(" not in seen or "WD_KITS[" not in seen or any(f'"/user-data/{u}":"H4sI' not in seen for u in cast + shown):
                    return self.send(400, {"error": "a 3D scene was not put inside the scene"})
                seen = re.sub(r'<script>.*?</script>|data-ps3d-(glbs|land|pictures)="[^"]*"', "", seen, flags=re.S)
            if "/template-samples/" in seen or "/user-data/" in seen:
                return self.send(400, {"error": "pictures were not put inside the scene"})
            if "data-ps3d=" in seen and not ('data-ps3d="m0"' in req["html"] and "PS3D.boot(" in req["html"] and "hf-seek" in req["html"] and '"m0":"H4sI' in req["html"]):
                return self.send(400, {"error": "a 3D model was not put inside the scene"})   # (2026-12-03) the 3D player's runtime, three.js and the model (gzip, in base64)
            for name, p in (req.get("files") or {}).items():   # a background video: a file on this Mac, named in the scene
                if not os.path.isfile(p) or f'src="{name}"' not in req["html"]:
                    return self.send(400, {"error": "files: " + name + " missing"})
            out = tempfile.mktemp(suffix=".mp4")
            subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", f"color=c=blue:s={req['width']}x{req['height']}:d={req['duration']}", "-pix_fmt", "yuv420p", out], check=True)
            data = open(out, "rb").read(); os.remove(out)
            return self.send(200, data, "video/mp4")
        if self.path == "/score":   # a scorer: how well the file matches its words
            req = json.loads(body)
            if not os.path.isfile(req.get("file", "")) or not req.get("text"): return self.send(400, {"error": "send a file and its words"})
            if os.path.exists("slow"): import time; time.sleep(5)   # (code review 2026-12-08 #11) a slow answer, to delete the picture meanwhile
            return self.send(200, {"score": 0.73, "scale": "0-1", "details": {"kind": req["kind"], "words": req["text"]}})
        if self.path == "/generate":   # (2026-12-29) a painter: a picture for a prompt ("fail" in it: an error; "slow": 6 seconds)
            req = json.loads(body)
            if "fail" in req.get("prompt", ""): return self.send(500, {"error": "the painter ran out of memory"})
            if "slow" in req.get("prompt", ""): import time; time.sleep(6)
            out = tempfile.mktemp(suffix=".png")
            subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", "color=c=green:s=64x64", "-frames:v", "1", out], check=True)
            data = open(out, "rb").read(); os.remove(out)
            return self.send(200, data, "image/png")
        if self.path.startswith("/cutout"):   # a background remover: the subject on a see-through background
            if len(body) < 100: return self.send(400, {"error": "send a picture"})
            if os.path.exists("slow"): import time; time.sleep(5)
            out = tempfile.mktemp(suffix=".png")
            if os.path.exists("colorkey"):   # (2026-12-29) the picture itself, its near-white background taken out (same size)
                src = tempfile.mktemp(suffix=".img"); open(src, "wb").write(body)
                subprocess.run(["ffmpeg", "-y", "-v", "error", "-i", src, "-vf", "format=rgba,colorkey=0xFAFAFA:0.12:0.0", "-frames:v", "1", out], check=True)
                os.remove(src); data = open(out, "rb").read(); os.remove(out)
                return self.send(200, data, "image/png")
            subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", "color=c=black@0.0:s=100x100,format=rgba", "-vf", "drawbox=x=30:y=30:w=40:h=40:color=red@1:t=fill", "-frames:v", "1", out], check=True)
            data = open(out, "rb").read(); os.remove(out)
            return self.send(200, data, "image/png")
        self.send(404, {})
print("stand-in listening", port, flush=True)
ThreadingHTTPServer(("127.0.0.1", port), H).serve_forever()
