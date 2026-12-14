"""Shared by the test groups: import_and_wait, built, check_spec, page_scripts, page_source, image_size…."""
import json
import re
import shutil
import struct
import subprocess
import tempfile
import time
import urllib.request
from pathlib import Path

from helpers.base import Mock, ROOT, call, free_port, ok, probe, reel, skip, state, wait


def import_and_wait(r, clip_index, video):
    cid = r["clips"][clip_index]["id"]
    ok(f"/api/reels/{r['id']}/clips/{cid}/import", {"path": str(video)})
    wait(lambda: next(c for c in reel(r["id"])["clips"] if c["id"] == cid)["status"] in ("ready", "error"), "clip crop")
    c = next(c for c in reel(r["id"])["clips"] if c["id"] == cid)
    assert c["status"] == "ready", c
    return c


def built(r):
    return ok(f"/api/reels/{r['id']}/build?wait=1")


def check_spec(path, w, h):
    """The Reels/YouTube encoding the studio promises: H.264 4:2:0, exact size, 30 fps, AAC, index first, no edit list."""
    data = Path(path).read_bytes()
    assert b"elst" not in data, "edit list present"
    assert data.find(b"moov") < data.find(b"mdat"), "moov not at the front"
    v = probe(path, "stream=codec_name,width,height,pix_fmt,r_frame_rate").splitlines()
    assert v[0].startswith(f"h264,{w},{h},yuv420p,30/1"), v
    assert v[1].startswith("aac"), v


def page_scripts():
    """The studio page's own scripts, in the order static/index.html loads them (2026-12-10: tests ask for "the page's
    code", never for one file by name)."""
    return re.findall(r'<script src="(/[^"]+\.js)"></script>', (ROOT / "static" / "index.html").read_text())


def page_source():
    return "\n".join((ROOT / "static" / p.lstrip("/")).read_text() for p in page_scripts())


def image_size(path):
    out = subprocess.run(["sips", "-g", "pixelWidth", "-g", "pixelHeight", str(path)], capture_output=True, text=True).stdout
    return tuple(int(l.split(":")[1]) for l in out.splitlines()[1:3])


def ig_account(name, uid, token="IGTOKEN"):
    return ok("/api/accounts/instagram", {"name": name, "ig_user_id": uid, "access_token": token})["account"]


def account(platform, aid):
    return next(a for a in state()["accounts"][platform] if a["id"] == aid)


def yt_signin(code="GOODCODE", account=None, name=""):
    """Sign a YouTube channel in through the stand-in Google, as the browser would. Returns the page."""
    ok("/api/youtube/client", {"client_id": "123-abc.apps.googleusercontent.com", "client_secret": "SECRET"})
    d = ok(f"/api/accounts/youtube/{account}/signin" if account else "/api/accounts/youtube", {"name": name})
    q = dict(urllib.parse.parse_qsl(urllib.parse.urlsplit(d["auth_url"]).query))
    Mock.tokens["challenge"] = q["code_challenge"]
    st, page = call("GET", f"/?state={urllib.parse.quote(q['state'])}&code={code}")
    return page, q


def link(project, instagram=None, youtube=None):
    p = next(x for x in state()["projects"] if x["id"] == project)
    links = {"instagram": list(p.get("accounts", {}).get("instagram", [])), "youtube": list(p.get("accounts", {}).get("youtube", []))}
    for pl, ids in (("instagram", instagram), ("youtube", youtube)):
        if ids is not None:
            links[pl] = ids
    return ok("/api/projects", {"id": project, "accounts": links})


def posted(rid, pl, aid, timeout=60):
    return wait(lambda: reel(rid)["publish"][pl][aid] if reel(rid)["publish"][pl][aid]["state"] in ("posted", "failed") else None, f"{pl} upload", timeout)


def outline(since=None):
    return ok("/api/outline" + ("" if since is None else f"?since={since}"), method="GET")


def region(path, x, y, w, h):
    """The raw pixels of one area of a video's first frame (to tell whether something was stamped there)."""
    return subprocess.run(["ffmpeg", "-v", "error", "-ss", "0.5", "-i", str(path), "-frames:v", "1", "-vf", f"crop={w}:{h}:{x}:{y}",
                           "-f", "rawvideo", "-pix_fmt", "rgb24", "-"], capture_output=True, check=True).stdout


def ok_raw(path, f):
    st_, d = call("POST", path, raw=f.read_bytes(), headers={"X-Filename": f.name})
    assert st_ == 200, (path, d)
    return d


STAND_IN_HOST = r"""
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
            if "/template-samples/" in req["html"] or "/user-data/" in req["html"]:
                return self.send(400, {"error": "pictures were not put inside the scene"})
            if "data-ps3d=" in req["html"] and not ('data-ps3d="m0"' in req["html"] and "PS3D.boot(" in req["html"] and "hf-seek" in req["html"] and '"m0":"H4sI' in req["html"]):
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
        if self.path.startswith("/cutout"):   # a background remover: the subject on a see-through background
            if len(body) < 100: return self.send(400, {"error": "send a picture"})
            if os.path.exists("slow"): import time; time.sleep(5)
            out = tempfile.mktemp(suffix=".png")
            subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", "color=c=black@0.0:s=100x100,format=rgba", "-vf", "drawbox=x=30:y=30:w=40:h=40:color=red@1:t=fill", "-frames:v", "1", out], check=True)
            data = open(out, "rb").read(); os.remove(out)
            return self.send(200, data, "image/png")
        self.send(404, {})
print("stand-in listening", port, flush=True)
ThreadingHTTPServer(("127.0.0.1", port), H).serve_forever()
"""


RIGGED = ('<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 200 400"><g id="ps-leg-l" data-pivot="89 252"><rect x="79" y="248" width="20" height="130"/></g>'
          '<g id="ps-head" data-pivot="100 146"><circle cx="100" cy="92" r="46" fill="url(#skin)"/><g id="ps-eyes"><circle cx="83" cy="95" r="5"/></g>'
          '<path id="ps-mouth-closed" d="M89 119 Q100 128 111 119"/><g id="ps-mouth-open" style="opacity:0"><ellipse cx="100" cy="121" rx="9" ry="7"/></g></g>'
          '<defs><linearGradient id="skin"><stop offset="0" stop-color="#e3ad78"/></linearGradient></defs></svg>')


def rgba_png(path, w, h, box):
    """A see-through PNG with a red rectangle at box = (x0, y0, x1, y1) in pixels."""
    import struct, zlib
    rows = b"".join(b"\x00" + b"".join((b"\xff\x00\x00\xff" if box[0] <= x < box[2] and box[1] <= y < box[3] else b"\x00\x00\x00\x00") for x in range(w)) for y in range(h))
    chunk = lambda t, d: struct.pack(">I", len(d)) + t + d + struct.pack(">I", zlib.crc32(t + d) & 0xffffffff)
    path.write_bytes(b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", w, h, 8, 6, 0, 0, 0)) + chunk(b"IDAT", zlib.compress(rows)) + chunk(b"IEND", b""))
    return path


def call_on(port, method, path, body=None):
    """A call to another studio (port), or (0, None) when nothing answers there."""
    req = urllib.request.Request(f"http://127.0.0.1:{port}{path}", data=json.dumps(body).encode() if body is not None else None,
                                 headers={"Content-Type": "application/json", "Host": f"127.0.0.1:{port}"}, method=method)
    try:
        with urllib.request.urlopen(req, timeout=5) as r:
            return r.status, json.loads(r.read().decode() or "null")
    except urllib.error.HTTPError as e:
        return e.code, e.read().decode()[:300]
    except (urllib.error.URLError, ConnectionError, TimeoutError, OSError):
        return 0, None


CHROME = "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome"


def make_test_glb(ctx):
    """The 3D player's test model (needs Python 3 with numpy: left out, with a note, when this Python hasn't got it)."""
    out = Path(ctx["data"]).parent / "box-man.glb"
    if subprocess.run(["python3", "-I", "-c", "import numpy"], capture_output=True).returncode != 0:
        skip("its 3D model checks (python3 has no numpy)")
        return None
    subprocess.run(["python3", "-I", str(ROOT / "user-additional-features" / "3d player" / "tools" / "make-test-model.py"), str(out)], check=True, capture_output=True)
    return out


def _addon(aid):
    there = any(a["id"] == aid and not a.get("problem") for a in state()["addons"])
    if not there:
        skip(f"the {aid} add-on's checks (it isn't installed)")
    return there


# ---------------------------------------------------------------- Auto-pilot (2026-12-08): the agent autopilot add-on's chats
AP_LOCAL = free_port()   # (2026-12-09) ports the system picks: fixed ones clashed when two sessions ran the suite at once


AP_REMOTE = next(p for p in iter(free_port, None) if p != AP_LOCAL)   # stand-in models: one "on this Mac", one acting as a paid online provider (PIXEL_STUDIOS_AUTOPILOT_REMOTE_PORTS)


# ---------- temp folders (owner, 2026-12-09: the disk filled up with old test folders) ----------
_MINE = []   # helper folders this run made: removed at the end, even after Ctrl+C (atexit)


_SWEPT = ("pixelstudios-test-", "pixelstudios-chrome-", "ps-bk-", "ps-heard-", "ps-vm3-", "ps-vs8-", "ps-vs-")


def _tmpdir(prefix):
    d = Path(tempfile.mkdtemp(prefix=prefix))
    _MINE.append(d)
    return d


def _remove_mine():
    for d in _MINE:
        shutil.rmtree(d, ignore_errors=True)
    _MINE.clear()


def _sweep_old_temp():
    """Earlier runs' leftovers: test folders older than a day go, and of those kept after a failure (or --keep) only the
    3 newest stay; helper folders (Chrome profiles, ps-…) live only during a run, so they go after an hour. Nothing
    touched in the last hour is removed (another run may be using it)."""
    root, now, gone = Path(tempfile.gettempdir()), time.time(), []
    found = [p for p in root.iterdir() if p.is_dir() and p.name.startswith(_SWEPT)] if root.is_dir() else []
    kept = sorted((p for p in found if p.name.startswith("pixelstudios-test-") and not p.name.startswith("pixelstudios-test-classes-")),
                  key=lambda p: p.stat().st_mtime, reverse=True)
    for p in found:
        age = now - p.stat().st_mtime
        helper = not p.name.startswith("pixelstudios-test-")
        if age > 86400 or (age > 3600 and (helper or p in kept[3:])):
            shutil.rmtree(p, ignore_errors=True)
            gone.append(p.name)
    if gone:
        print(f"Removed {len(gone)} old test folder{'s' if len(gone) != 1 else ''} from {root}: " + ", ".join(sorted(gone)))


# ================================================================ runner

def seed_old_layout(data):
    """Data as an older version left it: a 'styles' folder and Instagram state inside reel.json."""
    (data / "styles").mkdir(parents=True)
    src = ROOT / "defaults" / "projects"
    for f in src.glob("*.json"):
        shutil.copy(f, data / "styles" / f.name)
    folder = data / "reels" / "old-one--aaaaaa"
    (folder / "clips").mkdir(parents=True)
    (folder / "reel.json").write_text(json.dumps({"_v": 1, "id": "r-aaaaaa", "style": "funny-animals", "title": "Old one", "stage": "making",
                                                  "caption": "Old caption", "post_status": "posted", "ig_media_id": "MEDIA9",
                                                  "ig_permalink": "https://www.instagram.com/reel/OLD/", "posted_at": "2026-11-20T10:00:00+05:30",
                                                  "clip_order": []}))
    (folder / "stats.json").write_text(json.dumps({"_v": 1, "likes": 3, "fetched": "2026-11-21T10:00:00+05:30"}))
    # the one-connection-per-platform layout (before accounts): a connected Instagram, a YouTube app without a channel,
    # and a video with one YouTube record
    (data / "instagram.json").write_text(json.dumps({"_v": 1, "ig_user_id": "999", "access_token": "IGTOKEN", "username": "old_user"}))
    (data / "youtube.json").write_text(json.dumps({"_v": 1, "client_id": "123-abc.apps.googleusercontent.com", "client_secret": "SECRET"}))
    (data / "images" / "ideas").mkdir(parents=True)
    (data / "images" / "ideas" / "old.jpg").write_bytes(b"\xff\xd8old")
    (data / "ideas").mkdir(parents=True)
    (data / "ideas" / "i-oldidea.json").write_text(json.dumps({"_v": 1, "id": "i-oldidea", "title": "Old idea", "text": "x", "created": "2026-11-20T10:00:00+05:30",
                                                                "images": [{"file": "images/ideas/old.jpg", "caption": ""}], "mime": "audio/wav",
                                                                "kind_test": "audio", "gone": "images/ideas/missing.jpg"}))
    two = data / "reels" / "old-two--bbbbbb"
    (two / "publish").mkdir(parents=True)
    (two / "reel.json").write_text(json.dumps({"_v": 1, "id": "r-bbbbbb", "project": "anime-shorts", "title": "Old two", "stage": "making",
                                               "clip_order": []}))
    (two / "publish" / "youtube.json").write_text(json.dumps({"_v": 1, "status": "posted", "video_id": "VIDOLD",
                                                              "url": "https://www.youtube.com/shorts/VIDOLD"}))
    # older names (before 2026-11-29): a video's story (story_items, story/ folder, the story switch), a scene's pictures
    # and story_refs, your templates in templates/, and a site of kind "image"
    (two / "story").mkdir()
    (two / "story" / "hero.png").write_bytes(b"\x89PNG old")
    rj = json.loads((two / "reel.json").read_text())
    rj.update({"story": True, "clip_order": ["c-old1"], "story_items": [{"id": "s-aaa", "kind": "character", "name": "Hero", "notes": "", "image": "reels/old-two--bbbbbb/story/hero.png"}]})
    (two / "reel.json").write_text(json.dumps(rj))
    (two / "clips").mkdir()
    (two / "clips" / "c-old1.json").write_text(json.dumps({"_v": 1, "id": "c-old1", "prompt": "a hero", "status": "empty", "story_refs": ["s-aaa"], "pictures": {"thing_sizes": [120]}}))
    (data / "templates").mkdir()
    (data / "templates" / "tags.json").write_text(json.dumps({"_v": 1, "tags": {}}))
    (data / "sites").mkdir()
    (data / "sites" / "old-pics.json").write_text(json.dumps({"_v": 1, "id": "old-pics", "name": "Old pics", "url": "https://example.com", "kind": "image", "domains": [], "plan": "free"}))
