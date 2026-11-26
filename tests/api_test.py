#!/usr/bin/env python3
"""Black-box tests for Pixel Studios's HTTP API.

They start the studio on a throwaway data folder and port, with stand-in Instagram and Google/YouTube servers
that behave the way Meta's and Google's docs describe, and check every feature through the API and the files.
They were written against the original Python backend and prove the Java rewrite behaves the same.

    python3 tests/api_test.py                     # every group
    python3 tests/api_test.py basics projects     # only some groups

Needs: Python 3.9+ (standard library), ffmpeg/ffprobe, macOS xattr. Never touches user-data/ or real accounts.
"""
import argparse
import datetime
import base64
import hashlib
import json
import os
import plistlib
import shutil
import signal
import subprocess
import sys
import tempfile
import threading
import time
import traceback
import urllib.error
import urllib.parse
import urllib.request
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SERVERS = {"java": ["./run.sh"]}
PORT, IG_PORT, G_PORT = 8799, 8798, 8797
B = f"http://127.0.0.1:{PORT}"
CHUNK = 262144   # small upload pieces so a short test video needs several (and one can fail)


# ================================================================ stand-in platforms

class Mock:
    log = []
    yt = {}
    tokens = {}
    flags = {"ig_expired": False, "yt_revoked": False}   # simulate an expired Instagram token / a revoked Google sign-in

    @classmethod
    def reset(cls):
        cls.log.clear()
        cls.yt.clear()
        cls.yt.update(total=0, got=0, failed_once=False, meta=None, fail_mid=True, uploads=0)


class _Base(BaseHTTPRequestHandler):
    def log_message(self, *a):
        pass

    def send(self, obj, code=200, headers=None):
        b = json.dumps(obj).encode() if obj is not None else b""
        self.send_response(code)
        for k, v in (headers or {}).items():
            self.send_header(k, v)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(b)))
        self.end_headers()
        self.wfile.write(b)

    def body(self):
        n = int(self.headers.get("Content-Length") or 0)
        return self.rfile.read(n) if n else b""


class FakeInstagram(_Base):
    def do_GET(self):
        u = urllib.parse.urlparse(self.path)
        q = urllib.parse.parse_qs(u.query)
        f = q.get("fields", [""])[0]
        Mock.log.append(("ig GET", u.path, f))
        if Mock.flags["ig_expired"]:
            return self.send({"error": {"message": "Error validating access token: Session has expired.", "type": "OAuthException", "code": 190, "error_subcode": 463}}, 400)
        if q.get("access_token") != ["IGTOKEN"]:
            return self.send({"error": {"message": "Invalid OAuth access token", "code": 190}}, 400)
        if u.path.endswith("/insights"):
            return self.send({"data": [{"name": "views", "values": [{"value": 1234}]}, {"name": "reach", "values": [{"value": 900}]}]})
        if "status_code" in f:
            return self.send({"status_code": "FINISHED"})
        if "like_count" in f:
            return self.send({"like_count": 88, "comments_count": 5})
        if "permalink" in f:
            return self.send({"permalink": "https://www.instagram.com/reel/FAKE/"})
        if u.path.endswith("/PAGEID"):   # a Facebook Page: answers, but has no username
            return self.send({"id": "PAGEID"})
        if u.path.endswith("/FBUSER"):   # a Facebook user
            return self.send({"error": {"message": "(#12) username field is deprecated for versions v2.0 and higher", "code": 12}}, 400)
        if "username" in f:
            return self.send({"username": "test_account"})
        self.send({"error": {"message": "unknown"}}, 400)

    def do_POST(self):
        b = self.body()
        p = urllib.parse.urlparse(self.path).path
        if Mock.flags["ig_expired"]:
            return self.send({"error": {"message": "Error validating access token: Session has expired.", "type": "OAuthException", "code": 190, "error_subcode": 463}}, 400)
        if p.endswith("/media"):
            form = dict(urllib.parse.parse_qsl(b.decode()))
            Mock.log.append(("ig media", form.get("media_type"), form.get("upload_type"), form.get("caption")))
            return self.send({"id": "C1", "uri": f"http://127.0.0.1:{IG_PORT}/up/v26.0/C1"})
        if p.startswith("/up/"):
            ok = (self.headers.get("Authorization") == "OAuth IGTOKEN" and self.headers.get("offset") == "0"
                  and int(self.headers.get("file_size", "0")) == len(b) > 1000)
            Mock.log.append(("ig upload", len(b), ok))
            return self.send({"success": True} if ok else {"error": {"message": "bad upload"}}, 200 if ok else 400)
        if p.endswith("/media_publish"):
            Mock.log.append(("ig publish", dict(urllib.parse.parse_qsl(b.decode())).get("creation_id")))
            return self.send({"id": "MEDIA42"})
        self.send({"error": {"message": "unknown"}}, 400)


class FakeGoogle(_Base):
    def do_POST(self):
        b = self.body()
        u = urllib.parse.urlparse(self.path)
        if u.path == "/token":
            f = dict(urllib.parse.parse_qsl(b.decode()))
            Mock.log.append(("token", f.get("grant_type"), f.get("redirect_uri", "")))
            if f.get("grant_type") == "authorization_code":
                challenge = base64.urlsafe_b64encode(hashlib.sha256(f.get("code_verifier", "").encode()).digest()).rstrip(b"=").decode()
                codes = {"GOODCODE": ("AT1", "RT1"), "GOODCODE2": ("AT3", "RT2")}   # two Google accounts: two channels
                if f.get("code") not in codes or challenge != Mock.tokens.get("challenge") or f.get("client_secret") != "SECRET":
                    return self.send({"error": "invalid_grant"}, 400)
                at, rt = codes[f["code"]]
                return self.send({"access_token": at, "refresh_token": rt, "expires_in": 3599})
            if f.get("grant_type") == "refresh_token":
                fresh = {"RT1": "AT2", "RT2": "AT4"}
                if f.get("refresh_token") not in fresh or Mock.flags["yt_revoked"]:
                    return self.send({"error": "invalid_grant"}, 400)
                return self.send({"access_token": fresh[f["refresh_token"]], "expires_in": 3599})
        if u.path == "/revoke":
            Mock.log.append(("revoke", dict(urllib.parse.parse_qsl(b.decode())).get("token")))
            return self.send({})
        if u.path == "/upload":
            q = urllib.parse.parse_qs(u.query)
            if q.get("uploadType") != ["resumable"] or self.headers.get("X-Upload-Content-Type") != "video/mp4":
                return self.send({"error": {"message": "bad start"}}, 400)
            Mock.yt.update(total=int(self.headers["X-Upload-Content-Length"]), got=0, meta=json.loads(b), failed_once=False)
            Mock.log.append(("yt start", Mock.yt["total"]))
            return self.send(None, 200, {"Location": f"http://127.0.0.1:{G_PORT}/session/1"})
        self.send({"error": {"message": "unknown"}}, 404)

    def do_PUT(self):
        b = self.body()
        cr = self.headers.get("Content-Range", "")
        y = Mock.yt
        if cr.startswith("bytes */"):
            Mock.log.append(("yt status query", y["got"]))
            return self.send(None, 308, {"Range": f"bytes=0-{y['got'] - 1}"} if y["got"] else {})
        a, rest = cr[6:].split("-")
        end, _total = rest.split("/")
        if int(a) != y["got"] or int(end) - int(a) + 1 != len(b):
            return self.send({"error": {"message": f"gap or bad range {cr}"}}, 400)
        if y["got"] > 0 and y["fail_mid"] and not y["failed_once"]:   # fail once mid-upload: the client must resume
            y["failed_once"] = True
            Mock.log.append(("yt 503", a))
            return self.send({"error": {"message": "backend"}}, 503)
        y["got"] += len(b)
        Mock.log.append(("yt chunk", a, end))
        if y["got"] >= y["total"]:
            y["uploads"] += 1
            return self.send({"id": f"VID{122 + y['uploads']}", "status": {"privacyStatus": y["meta"]["status"]["privacyStatus"]}}, 201)
        return self.send(None, 308, {"Range": f"bytes=0-{y['got'] - 1}"})

    def do_GET(self):
        u = urllib.parse.urlparse(self.path)
        q = urllib.parse.parse_qs(u.query)
        if self.headers.get("Authorization") not in ("Bearer AT1", "Bearer AT2", "Bearer AT3", "Bearer AT4"):
            return self.send({"error": {"message": "bad token"}}, 401)
        if u.path == "/yt/channels":
            if self.headers.get("Authorization") in ("Bearer AT3", "Bearer AT4"):
                return self.send({"items": [{"id": "UC2", "snippet": {"title": "Second Channel"}}]})
            return self.send({"items": [{"id": "UC1", "snippet": {"title": "Test Channel"}}]})
        if u.path == "/yt/videos":
            ids = q["id"][0].split(",")
            return self.send({"items": [{"id": i, "statistics": {"viewCount": "5000", "likeCount": "300", "commentCount": "12"},
                                         "status": {"privacyStatus": "public", "uploadStatus": "processed"}} for i in ids if i.startswith("VID")]})
        self.send({"error": {"message": "unknown"}}, 404)


# ================================================================ helpers

def call(method, path, body=None, headers=None, raw=None, timeout=120):
    data, h = None, dict(headers or {})
    if raw is not None:
        data = raw
    elif body is not None:
        data = json.dumps(body).encode()
        h["Content-Type"] = "application/json"
    req = urllib.request.Request(B + path, data=data, method=method, headers=h)
    try:
        with urllib.request.urlopen(req, timeout=timeout) as r:
            ct, payload = r.headers.get("Content-Type", ""), r.read()
            return r.status, (json.loads(payload) if "json" in ct else payload)
    except urllib.error.HTTPError as e:
        payload = e.read()
        try:
            return e.code, json.loads(payload)
        except ValueError:
            return e.code, payload


def ok(path, body=None, method="POST"):
    st, d = call(method, path, body)
    assert st == 200, f"{method} {path} -> {st} {d}"
    return d


def state():
    return ok("/api/state", method="GET")


def reel(rid):
    return next(r for r in state()["reels"] if r["id"] == rid)


def wait(fn, what, timeout=40):
    end = time.time() + timeout
    while time.time() < end:
        v = fn()
        if v:
            return v
        time.sleep(0.5)
    raise AssertionError(f"timed out waiting for {what}")


def probe(path, entries):
    return subprocess.run(["ffprobe", "-v", "error", "-show_entries", entries, "-of", "csv=p=0", str(path)],
                          capture_output=True, text=True).stdout.strip()


def make_video(path, w, h, secs=3, audio=True, rate=30):
    cmd = ["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", f"testsrc2=size={w}x{h}:rate={rate}"]
    if audio:
        cmd += ["-f", "lavfi", "-i", "sine=f=300:sample_rate=48000", "-shortest"]
    subprocess.run(cmd + ["-t", str(secs), str(path)], check=True)
    return path


def tag(path, *urls):
    """Set the macOS 'where from' tag a browser puts on a download."""
    hexdata = plistlib.dumps(list(urls), fmt=plistlib.FMT_BINARY).hex()
    subprocess.run(["xattr", "-wx", "com.apple.metadata:kMDItemWhereFroms", hexdata, str(path)], check=True)


def new_reel(project, title, prompts=("a",), **extra):
    return ok("/api/reels", {"project_id": project, "title": title, "prompts": list(prompts), **extra})


def import_and_wait(r, clip_index, video):
    cid = r["clips"][clip_index]["id"]
    ok(f"/api/reels/{r['id']}/clips/{cid}/import", {"path": str(video)})
    wait(lambda: next(c for c in reel(r["id"])["clips"] if c["id"] == cid)["status"] in ("ready", "error"), "clip crop")
    c = next(c for c in reel(r["id"])["clips"] if c["id"] == cid)
    assert c["status"] == "ready", c
    return c


def built(r):
    return ok(f"/api/reels/{r['id']}/build")


def check_spec(path, w, h):
    """The Reels/YouTube encoding the studio promises: H.264 4:2:0, exact size, 30 fps, AAC, index first, no edit list."""
    data = Path(path).read_bytes()
    assert b"elst" not in data, "edit list present"
    assert data.find(b"moov") < data.find(b"mdat"), "moov not at the front"
    v = probe(path, "stream=codec_name,width,height,pix_fmt,r_frame_rate").splitlines()
    assert v[0].startswith(f"h264,{w},{h},yuv420p,30/1"), v
    assert v[1].startswith("aac"), v


# ================================================================ test groups

def t_basics(ctx):
    s = state()
    assert len(s["sites"]) == 17 and {"kling", "pixverse", "seedance-dreamina"} <= {x["id"] for x in s["sites"]}
    assert sorted(p["id"] for p in s["projects"]) == ["anime-shorts", "cinematic-nature", "funny-animals"]
    assert set(s["accounts"]) == {"instagram", "youtube"} and "redirect_uri" in s["youtube_client"]
    assert "access_token" not in json.dumps(s) and "refresh_token" not in json.dumps(s) and "client_secret" not in json.dumps(s)
    assert s["config"]["inbox"].endswith("downloads") and s["config"]["user_data"] == str(ctx["data"])
    kling = next(x for x in s["sites"] if x["id"] == "kling")
    assert kling["match_domains"] == ["klingai.com"] and kling["plan"] == "free + paid" and kling["custom"] is False
    st, html = call("GET", "/")
    assert st == 200 and b"Pixel Studios" in html
    st, js = call("GET", "/app.js")
    assert st == 200 and b"function render" in js
    assert (ctx["data"] / "projects" / "cinematic-nature.json").exists() and (ctx["data"] / "settings.json").exists()
    f = json.loads((ctx["data"] / "settings.json").read_text())
    assert f["_v"] == 1 and "_at" in f and f["watch_folders"] == []
    assert next(p for p in s["projects"] if p["id"] == "cinematic-nature")["format"] == "vertical"


def t_security(ctx):
    # other websites can't use the API (DNS rebinding / CSRF)
    req = urllib.request.Request(B + "/api/state", headers={"Host": "evil.example"})
    try:
        urllib.request.urlopen(req)
        raise AssertionError("evil host allowed")
    except urllib.error.HTTPError as e:
        assert e.code == 403
    st, _ = call("POST", "/api/settings", {"watch_folders": []}, headers={"Origin": "https://evil.example"})
    assert st == 403
    # files: only videos inside reels/ and downloads/, nothing else, no escaping the folders
    for path in ("/user-data/settings.json", "/user-data/instagram.json", "/../settings.txt", "/%2e%2e/server.py",
                 "/user-data/../settings.txt"):
        out = subprocess.run(["curl", "-s", "-o", "/dev/null", "-w", "%{http_code}", "--path-as-is", B + path],
                             capture_output=True, text=True).stdout
        assert out in ("403", "404"), (path, out)
    st, d = call("GET", "/api/nope")
    assert st == 404 and "error" in d
    st, d = call("POST", "/api/settings", raw=b"{bad", headers={"Content-Type": "application/json"})
    assert st == 400


def t_projects(ctx):
    st, d = call("POST", "/api/projects", {"name": "X", "site": "nope"})
    assert st == 400
    st, d = call("POST", "/api/projects", {"name": "X", "site": "kling", "format": "square"})
    assert st == 400
    st, d = call("POST", "/api/projects", {"name": "X", "site": "kling", "yt_privacy": "secret"})
    assert st == 400
    p = ok("/api/projects", {"name": "Space Facts", "site": "vidu", "topic": "space", "prompt_prefix": "epic space scene,",
                            "prompt_suffix": "vertical 9:16", "yt_tags": "space, ai video"})
    assert p["id"].startswith("space-facts-") and p["format"] == "vertical" and p["crop"] == {"top": 0, "bottom": 0, "left": 0, "right": 0}
    p2 = ok("/api/projects", {"id": p["id"], "topic": "the universe"})
    assert p2["topic"] == "the universe" and p2["name"] == "Space Facts" and p2["recropping"] is False
    assert any(x["id"] == p["id"] for x in state()["projects"])
    r = new_reel(p["id"], "Mars")
    st, d = call("DELETE", f"/api/projects/{p['id']}")
    assert st == 400
    ok(f"/api/reels/{r['id']}", method="DELETE")
    ok(f"/api/projects/{p['id']}", method="DELETE")
    assert not (ctx["data"] / "projects" / f"{p['id']}.json").exists()


def t_sites(ctx):
    s = ok("/api/sites", {"name": "My Gen", "url": "https://studio.mygen.example/create", "plan": "paid",
                          "note": "$10", "domains": "cdn.mygencdn.net, https://x.othercdn.io/v"})
    assert s["id"] == "my-gen" and s["custom"] is True and s["plan"] == "paid" and s["domains"] == ["mygencdn.net", "othercdn.io"]
    site = next(x for x in state()["sites"] if x["id"] == "my-gen")
    assert site["match_domains"] == ["mygen.example", "mygencdn.net", "othercdn.io"]
    assert (ctx["data"] / "sites" / "my-gen.json").exists()
    for bad in ({"name": "Kling", "url": "https://x.example"}, {"name": "Bad", "url": "javascript:alert(1)"},
                {"name": "Cheap", "url": "https://c.example", "plan": "cheap"}, {"name": "My Gen", "url": "https://y.example"}):
        st, d = call("POST", "/api/sites", bad)
        assert st == 400, bad
    p = ok("/api/projects", {"name": "Mine", "site": "my-gen"})
    st, d = call("DELETE", "/api/sites/my-gen")
    assert st == 400 and "project" in d["error"]
    st, d = call("DELETE", "/api/sites/kling")
    assert st == 400
    ok(f"/api/projects/{p['id']}", method="DELETE")
    ok("/api/sites/my-gen", method="DELETE")
    assert not any(x["id"] == "my-gen" for x in state()["sites"])


def make_image(path, w, h):
    subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", f"testsrc2=size={w}x{h}", "-frames:v", "1", str(path)], check=True)
    return path


def image_size(path):
    out = subprocess.run(["sips", "-g", "pixelWidth", "-g", "pixelHeight", str(path)], capture_output=True, text=True).stdout
    return tuple(int(l.split(":")[1]) for l in out.splitlines()[1:3])


def t_pictures(ctx):
    tmp = ctx["data"].parent
    big = make_image(tmp / "photo.jpg", 1200, 900)
    logo = make_image(tmp / "logo.png", 600, 600)
    p = ok("/api/projects", {"name": "Pic Test", "site": "kling"})
    st, d = call("POST", f"/api/projects/{p['id']}/picture", raw=big.read_bytes(), headers={"X-Filename": "photo.jpg"})
    assert st == 200 and d["picture"].startswith("images/projects/pic-test-") and d["picture"].endswith(".jpg"), d
    first = ctx["data"] / d["picture"]
    assert first.exists() and max(image_size(first)) == 320, image_size(first)
    assert next(x for x in state()["projects"] if x["id"] == p["id"])["picture"] == d["picture"]
    st, body = call("GET", "/user-data/" + d["picture"])
    assert st == 200 and body[:3] == b"\xff\xd8\xff", "a JPEG should be served"
    # replacing keeps PNGs as PNG and removes the old file
    st, d2 = call("POST", f"/api/projects/{p['id']}/picture", raw=logo.read_bytes(), headers={"X-Filename": "logo.png"})
    assert st == 200 and d2["picture"].endswith(".png") and not first.exists() and (ctx["data"] / d2["picture"]).exists()
    # not a picture
    st, d3 = call("POST", f"/api/projects/{p['id']}/picture", raw=b"hello", headers={"X-Filename": "notes.txt"})
    assert st == 400
    st, d3 = call("POST", f"/api/projects/{p['id']}/picture", raw=b"not really", headers={"X-Filename": "fake.jpg"})
    assert st == 400 and "picture" in d3["error"]
    st, _ = call("POST", "/api/projects/nope/picture", raw=logo.read_bytes(), headers={"X-Filename": "logo.png"})
    assert st == 404
    # only pictures inside images/ are served
    for path in ("/user-data/images/../settings.json", "/user-data/projects/" + p["id"] + ".json"):
        out = subprocess.run(["curl", "-s", "-o", "/dev/null", "-w", "%{http_code}", "--path-as-is", B + path], capture_output=True, text=True).stdout
        assert out in ("403", "404"), (path, out)
    # remove; and deleting a project removes its picture
    d4 = ok(f"/api/projects/{p['id']}/picture", method="DELETE")
    assert "picture" not in d4 and not (ctx["data"] / d2["picture"]).exists()
    st, d6 = call("POST", f"/api/projects/{p['id']}/picture", raw=logo.read_bytes(), headers={"X-Filename": "logo.png"})
    pic = ctx["data"] / d6["picture"]
    ok(f"/api/projects/{p['id']}", method="DELETE")
    assert not pic.exists()


def t_ideas(ctx):
    tmp = ctx["data"].parent
    photo = make_image(tmp / "mood.jpg", 2400, 1600)
    sketch = make_image(tmp / "sketch.png", 500, 500)
    st, d = call("POST", "/api/ideas", {"title": "", "text": "  "})
    assert st == 400
    a = ok("/api/ideas", {"title": "Octopus facts", "text": "They have three hearts.\nhttps://example.com/octopus", "color": "#d6609a"})
    assert a["id"].startswith("i-") and a["pinned"] is False and a["images"] == [] and (ctx["data"] / "ideas" / f"{a['id']}.json").exists()
    # formatted notes: the plain copy is worked out when only html is sent; plain text replaces formatting
    h = ok("/api/ideas", {"title": "Fonts", "html": '<div><span style="font-family: Georgia">Big</span> <b>idea</b></div><ul><li>one</li><li>two &amp; three</li></ul>'})
    assert h["html"].startswith("<div>") and h["text"] == "Big idea\n• one\n• two & three", repr(h["text"])
    h2 = ok(f"/api/ideas/{h['id']}", {"html": "<script>evil()</script><style>p{}</style>safe <b>text</b>"})
    assert h2["text"] == "safe text", repr(h2["text"])
    h = ok(f"/api/ideas/{h['id']}", {"text": "just words"})
    assert "html" not in h and h["text"] == "just words"
    ok(f"/api/ideas/{h['id']}", method="DELETE")
    st, _ = call("POST", "/api/ideas", {"title": "x", "html": "a" * 300_001})
    assert st == 400
    st, _ = call("POST", "/api/ideas", {"title": "x", "color": "pink"})
    assert st == 400
    st, _ = call("POST", "/api/ideas", {"title": "x", "project_id": "nope"})
    assert st == 400
    # an idea that starts as pictures only
    b = ok("/api/ideas", {"expect_pictures": True, "project_id": "cinematic-nature"})
    st, b = call("POST", f"/api/ideas/{b['id']}/images", raw=photo.read_bytes(), headers={"X-Filename": "mood.jpg"})
    assert st == 200 and len(b["images"]) == 1
    st, b = call("POST", f"/api/ideas/{b['id']}/images", raw=sketch.read_bytes(), headers={"X-Filename": "sketch.png"})
    pics = b["images"]
    assert [p["file"].rsplit(".", 1)[1] for p in pics] == ["jpg", "png"] and all(p["file"].startswith("images/ideas/") for p in pics)
    assert max(image_size(ctx["data"] / pics[0]["file"])) == 1600
    assert image_size(ctx["data"] / pics[1]["file"]) == (500, 500), "small pictures must not be enlarged"
    st, body = call("GET", "/user-data/" + pics[1]["file"])
    assert st == 200 and body[:4] == b"\x89PNG"
    st, _ = call("POST", f"/api/ideas/{b['id']}/images", raw=b"nope", headers={"X-Filename": "x.jpg"})
    assert st == 400
    b = ok(f"/api/ideas/{b['id']}/images/{pics[0]['id']}", {"caption": "colour mood"})
    assert b["images"][0]["caption"] == "colour mood"
    b = ok(f"/api/ideas/{b['id']}/images/{pics[0]['id']}", method="DELETE")
    assert len(b["images"]) == 1 and not (ctx["data"] / pics[0]["file"]).exists()
    # edit and pin; pinned ideas come first
    b = ok(f"/api/ideas/{b['id']}", {"title": "Snow leopard series", "text": "Three parts: hunt, cubs, winter.", "pinned": True})
    order = [i["id"] for i in state()["ideas"]]
    assert order.index(b["id"]) < order.index(a["id"])
    # turn into a script-only video
    st, d = call("POST", f"/api/ideas/{a['id']}/to-video", {})
    assert st == 400   # no project chosen, none linked
    r = ok(f"/api/ideas/{b['id']}/to-video", {"prompts": ["cub in the snow"]})
    assert r["phase"] == "script" and r["project_id"] == "cinematic-nature" and r["title"] == "Snow leopard series"
    assert r["script"] == "Three parts: hunt, cubs, winter." and [c["prompt"] for c in r["clips"]] == ["cub in the snow"]
    assert next(i for i in state()["ideas"] if i["id"] == b["id"])["videos"] == [r["id"]]
    ok(f"/api/reels/{r['id']}", method="DELETE")
    # delete removes the idea's file and pictures
    left = ctx["data"] / b["images"][0]["file"]
    ok(f"/api/ideas/{b['id']}", method="DELETE")
    assert not left.exists() and not (ctx["data"] / "ideas" / f"{b['id']}.json").exists()
    st, _ = call("POST", f"/api/ideas/{b['id']}", {"title": "x"})
    assert st == 404
    ok(f"/api/ideas/{a['id']}", method="DELETE")


def t_settings_docs(ctx):
    c = ok("/api/settings", {"watch_folders": [str(ctx["extra_watch"]), " "], "accept_unknown_source": False, "ffmpeg_threads": 99})
    assert c["watch_folders"] == [str(ctx["extra_watch"])] and c["accept_unknown_source"] is False and c["ffmpeg_threads"] == 8
    ok("/api/settings", {"watch_folders": [], "accept_unknown_source": True, "ffmpeg_threads": 2})
    for kind, needle in (("human", "# Pixel Studios"), ("agents", "guide for AI agents")):
        d = ok(f"/api/docs/{kind}", method="GET")
        assert needle in d["text"] and d["name"].endswith(".md") and d["updated"]
    st, _ = call("GET", "/api/docs/secret")
    assert st == 404


def t_reels(ctx):
    v = ctx["videos"]
    # script only
    r = new_reel("cinematic-nature", "Leopard <dawn>", ("stalking on a ridge", "close-up"), script="Hook: they can't roar.", stage="script")
    assert r["phase"] == "script" and r["stage"] == "script" and r["script"] == "Hook: they can't roar."
    folder = ctx["data"] / "reels" / r["folder"]
    assert (folder / "script.md").read_text() == "Hook: they can't roar." and (folder / "reel.json").exists()
    assert r["clips"][0]["full_prompt"].startswith("Cinematic documentary shot") and ", stalking on a ridge, photorealistic" in r["clips"][0]["full_prompt"]
    st, d = call("POST", f"/api/reels/{r['id']}", {"stage": "later"})
    assert st == 400
    r = ok(f"/api/reels/{r['id']}", {"stage": "making", "script": "Hook v2"})
    assert r["phase"] == "in progress" and (folder / "script.md").read_text() == "Hook v2"
    assert any((ctx["data"] / "versions").rglob("script.md/*"))
    # clips: edit, import (copy), upload, order, delete
    c0 = r["clips"][0]
    c = ok(f"/api/reels/{r['id']}/clips/{c0['id']}", {"prompt": "leaping"})
    assert c["prompt"] == "leaping" and ", leaping," in c["full_prompt"]
    import_and_wait(r, 0, v["wide"])
    assert v["wide"].exists(), "import must copy, not move"
    c1 = r["clips"][1]
    st, d = call("POST", f"/api/reels/{r['id']}/clips/{c1['id']}/upload", raw=v["tall"].read_bytes(),
                 headers={"X-Filename": "my%20clip.mp4"})
    assert st == 200 and d["source_manual"] is True, d
    wait(lambda: reel(r["id"])["clips"][1]["status"] == "ready", "uploaded clip")
    rr = reel(r["id"])
    for cl in rr["clips"]:
        assert cl["file"].startswith("user-data/reels/") and cl["original"].startswith(f"downloads/kling/{r['folder']}/")
        check_spec(ctx["data"] / cl["cropped"], 1080, 1920)
        assert probe(ctx["data"] / cl["cropped"], "format=duration")
    st, _ = call("POST", f"/api/reels/{r['id']}/clips/{c1['id']}/upload", raw=b"x", headers={"X-Filename": "notes.txt"})
    assert st == 400
    st, _ = call("POST", f"/api/reels/{r['id']}/clips/{c1['id']}/import", {"path": "/etc/passwd"})
    assert st == 400
    # build
    b = built(r)
    assert b["phase"] == "ready" and b["final_format"] == "vertical" and 5.5 < b["final_duration"] < 6.6, b["final_duration"]
    check_spec(ctx["data"] / b["final"], 1080, 1920)
    st, vid = call("GET", "/" + b["final_file"], headers={"Range": "bytes=0-99"})
    assert st == 206 and len(vid) == 100
    # reorder makes the build stale; bad order refused
    ids = [x["id"] for x in b["clips"]]
    st, _ = call("POST", f"/api/reels/{r['id']}/order", {"clip_ids": ids[:1]})
    assert st == 400
    o = ok(f"/api/reels/{r['id']}/order", {"clip_ids": ids[::-1]})
    assert [x["id"] for x in o["clips"]] == ids[::-1] and o["final_stale"] is True and o["phase"] == "in progress"
    assert all(x["state"] == "not ready" for x in o["publish"]["instagram"].values())
    built(r)
    # add / delete clip
    nc = ok(f"/api/reels/{r['id']}/clips", {"prompt": "extra"})
    assert len(reel(r["id"])["clips"]) == 3
    ok(f"/api/reels/{r['id']}/clips/{nc['id']}", method="DELETE")
    assert len(reel(r["id"])["clips"]) == 2 and reel(r["id"])["final_stale"] is True
    built(r)
    rj = json.loads((folder / "reel.json").read_text())
    assert rj["clip_order"] == ids[::-1] and "publish" not in rj and "clips" not in rj
    ctx["vertical_reel"] = r["id"]
    # landscape: changing the project's shape re-crops every clip
    p = ok("/api/projects", {"name": "Wide", "site": "pixverse"})
    w = new_reel(p["id"], "Wide one")
    import_and_wait(w, 0, v["tall"])
    pp = ok("/api/projects", {"id": p["id"], "format": "landscape"})
    assert pp["recropping"] is True
    wait(lambda: reel(w["id"])["clips"][0].get("cropped_format") == "landscape" and reel(w["id"])["clips"][0]["status"] == "ready", "re-crop")
    wb = built(w)
    assert wb["final_format"] == "landscape" and wb["format"] == "landscape"
    check_spec(ctx["data"] / wb["final"], 1920, 1080)
    assert wb["youtube_kind"] == "video"
    for x in wb["publish"]["instagram"].values():
        assert x["state"] == "not suitable" and "Landscape" in x["why_not"]
    ctx["landscape_reel"] = w["id"]
    # deleting a reel removes its folder and its downloads
    d = new_reel("anime-shorts", "Temp")
    import_and_wait(d, 0, v["tall"])
    dl = ctx["data"] / "downloads" / "seedance-dreamina" / d["folder"]
    assert dl.exists()
    ok(f"/api/reels/{d['id']}", method="DELETE")
    assert not (ctx["data"] / "reels" / d["folder"]).exists() and not dl.exists() and not dl.parent.exists()


def t_watcher(ctx):
    v, inbox = ctx["videos"], ctx["data"] / "downloads"
    k = new_reel("cinematic-nature", "K reel")       # kling
    p = new_reel("funny-animals", "P reel")          # pixverse
    a = new_reel("anime-shorts", "U reel")           # seedance, gets the untagged one
    for r in (k, p, a):
        ok(f"/api/reels/{r['id']}/clips/{r['clips'][0]['id']}/await")
    time.sleep(1.1)

    def drop(name, src, *urls):
        f = inbox / name
        shutil.copy(src, f)
        if urls:
            tag(f, *urls)
        return f
    drop("a_pix.mp4", v["tall"], "https://media.pixverse.ai/v/1.mp4", "https://app.pixverse.ai/create")
    drop("b_canva.mp4", v["tall"], "https://export-download.canva.com/x.mp4", "https://www.canva.com/")
    drop("c_kling.mp4", v["tall"], "blob:https://app.klingai.com/abc")
    wait(lambda: all(reel(r["id"])["clips"][0]["status"] == "ready" for r in (k, p)), "kling and pixverse pick-up")
    kc, pc = reel(k["id"])["clips"][0], reel(p["id"])["clips"][0]
    assert kc["source_site"] == "kling" and kc["original"] == f"downloads/kling/{k['folder']}/K reel - clip 1.mp4", kc
    assert kc["source_name"] == "c_kling.mp4"
    # files keep their names: renaming the video or reordering its clips only changes the records
    ok(f"/api/reels/{k['id']}/clips", {"prompt": "second"})
    ok(f"/api/reels/{k['id']}", {"title": "K reel renamed"})
    k2 = reel(k["id"])
    ok(f"/api/reels/{k['id']}/order", {"clip_ids": [k2["clips"][1]["id"], kc["id"]]})
    moved = next(c for c in reel(k["id"])["clips"] if c["id"] == kc["id"])
    assert moved["original"] == kc["original"] and moved["cropped"] == kc["cropped"], moved
    assert (ctx["data"] / kc["original"]).exists() and reel(k["id"])["folder"] == k["folder"]
    ok(f"/api/reels/{k['id']}/clips/{k2['clips'][1]['id']}", method="DELETE")
    assert pc["source_site"] == "pixverse" and pc["source_page"] == "https://app.pixverse.ai/create" and pc["source_manual"] is False
    assert (inbox / "b_canva.mp4").exists(), "a download from an unused site must be left alone"
    assert reel(a["id"])["clips"][0]["status"] == "waiting"
    drop("d_untagged.mp4", v["tall"])
    wait(lambda: reel(a["id"])["clips"][0]["status"] == "ready", "untagged pick-up")
    ac = reel(a["id"])["clips"][0]
    assert ac["source_site"] == "" and ac["original"].startswith(f"downloads/seedance-dreamina/{a['folder']}/")
    # untagged files are skipped when the setting is off; cancel stops waiting
    ok("/api/settings", {"accept_unknown_source": False})
    ok(f"/api/reels/{a['id']}/clips/{ac['id']}/await")
    time.sleep(1.1)
    drop("e_untagged.mp4", v["tall"])
    time.sleep(6)
    assert (inbox / "e_untagged.mp4").exists() and reel(a["id"])["clips"][0]["status"] == "waiting"
    c = ok(f"/api/reels/{a['id']}/clips/{ac['id']}/cancel")
    assert c["status"] == "ready"
    ok("/api/settings", {"accept_unknown_source": True})
    # an extra watched folder works too
    ok("/api/settings", {"watch_folders": [str(ctx["extra_watch"])]})
    ok(f"/api/reels/{k['id']}/clips/{kc['id']}/await")
    time.sleep(1.1)
    f = ctx["extra_watch"] / "k2.mp4"
    shutil.copy(v["wide"], f)
    tag(f, "https://cdn.klingai.com/x.mp4")
    wait(lambda: reel(k["id"])["clips"][0]["source_name"] == "k2.mp4" and reel(k["id"])["clips"][0]["status"] == "ready", "extra folder pick-up")
    assert not f.exists()
    ok("/api/settings", {"watch_folders": []})


def ig_account(name, uid, token="IGTOKEN"):
    return ok("/api/accounts/instagram", {"name": name, "ig_user_id": uid, "access_token": token})["account"]


def yt_signin(code="GOODCODE", account=None, name=""):
    """Sign a YouTube channel in through the stand-in Google, as the browser would. Returns the page."""
    ok("/api/youtube/client", {"client_id": "123-abc.apps.googleusercontent.com", "client_secret": "SECRET"})
    d = ok(f"/api/accounts/youtube/{account}/signin" if account else "/api/accounts/youtube", {"name": name})
    q = dict(urllib.parse.parse_qsl(urllib.parse.urlsplit(d["auth_url"]).query))
    Mock.tokens["challenge"] = q["code_challenge"]
    st, page = call("GET", f"/?state={urllib.parse.quote(q['state'])}&code={code}")
    return page, q


def t_youtube_add(ctx):
    """A YouTube channel is saved only after Google's sign-in works; failures and swaps save nothing."""
    n = len(state()["accounts"]["youtube"])
    page, _ = yt_signin("BADCODE", name="Never")
    assert b"Nothing was changed" in page or b"invalid_grant" in page, page[:300]
    d = ok("/api/accounts/youtube", {"name": "Abandoned"})   # sign-in started, never finished
    assert "auth_url" in d and len(state()["accounts"]["youtube"]) == n
    page, _ = yt_signin("GOODCODE", name="First")
    yts = state()["accounts"]["youtube"]
    uc1 = next(a for a in yts if a["channel_id"] == "UC1")
    cnt = len(yts)
    # signing UC1's card in with another channel is refused, and nothing changes
    page, _ = yt_signin("GOODCODE2", account=uc1["id"])
    assert b"Nothing was changed" in page, page[:400]
    after = state()["accounts"]["youtube"]
    assert len(after) == cnt and next(a for a in after if a["id"] == uc1["id"])["channel_id"] == "UC1"
    # the same channel again updates it instead of adding a second one
    yt_signin("GOODCODE")
    assert len(state()["accounts"]["youtube"]) == cnt


def account(platform, aid):
    return next(a for a in state()["accounts"][platform] if a["id"] == aid)


def link(project, instagram=None, youtube=None):
    p = next(x for x in state()["projects"] if x["id"] == project)
    links = {"instagram": list(p.get("accounts", {}).get("instagram", [])), "youtube": list(p.get("accounts", {}).get("youtube", []))}
    for pl, ids in (("instagram", instagram), ("youtube", youtube)):
        if ids is not None:
            links[pl] = ids
    return ok("/api/projects", {"id": project, "accounts": links})


def posted(rid, pl, aid, timeout=60):
    return wait(lambda: reel(rid)["publish"][pl][aid] if reel(rid)["publish"][pl][aid]["state"] in ("posted", "failed") else None, f"{pl} upload", timeout)


def t_accounts(ctx):
    """Several Instagram accounts and YouTube channels; each project publishes only to the accounts linked to it."""
    a = ig_account("Main page", "111")
    assert a["label"] == "Main page" and a["connected"] and a["username"] == "test_account" and a["id"].startswith("ig-")
    b = ig_account("Second page", "222")
    assert oct((ctx["data"] / "accounts" / "instagram" / f"{a['id']}.json").stat().st_mode & 0o777) == "0o600"
    st, d = call("POST", "/api/accounts/instagram", {"ig_user_id": "111", "access_token": "IGTOKEN"})
    assert st == 400 and "already here" in d["error"]
    st, d = call("POST", "/api/accounts/instagram", {"ig_user_id": "333"})
    assert st == 400
    # a new account is saved only when its ID and token work, so failed tries don't pile up
    n = len(state()["accounts"]["instagram"])
    st, d = call("POST", "/api/accounts/instagram", {"name": "Broken", "ig_user_id": "444", "access_token": "WRONG"})
    assert st == 400 and "190" in d["error"] and "Nothing was saved" in d["error"]
    st, d = call("POST", "/api/accounts/instagram", {"name": "Page", "ig_user_id": "PAGEID", "access_token": "IGTOKEN"})
    assert st == 400 and "Facebook Page" in d["error"] and "instagram_business_account" in d["error"], d
    st, d = call("POST", "/api/accounts/instagram", {"name": "Me", "ig_user_id": "FBUSER", "access_token": "IGTOKEN"})
    assert st == 400 and "Facebook user" in d["error"], d
    assert len(state()["accounts"]["instagram"]) == n
    assert ok(f"/api/accounts/instagram/{b['id']}", {"name": "Second"})["account"]["label"] == "Second"
    # a project linked to one account only
    p = ok("/api/projects", {"name": "Linked", "site": "kling", "accounts": {"instagram": [b["id"]], "youtube": []}})
    assert p["accounts"] == {"instagram": [b["id"]], "youtube": []}
    st, _ = call("POST", "/api/projects", {"id": p["id"], "accounts": {"instagram": ["ig-000000"]}})
    assert st == 400
    r = new_reel(p["id"], "Only second")
    import_and_wait(r, 0, ctx["videos"]["tall"])
    rr = built(r)
    assert list(rr["publish"]["instagram"]) == [b["id"]] and rr["publish"]["youtube"] == {}
    st, d = call("POST", f"/api/reels/{r['id']}/publish/instagram/{a['id']}/upload")
    assert st == 400 and "isn't linked" in d["error"]
    ok(f"/api/reels/{r['id']}/publish/instagram/{b['id']}/upload")
    x = posted(r["id"], "instagram", b["id"])
    assert x["state"] == "posted" and x["account"] == b["id"], x
    assert a["id"] not in reel(r["id"])["publish"]["instagram"]
    # two YouTube channels; signing the same channel in again updates it instead of adding a copy
    page, _ = yt_signin("GOODCODE", name="Nature channel")
    assert b"Test Channel" in page
    page, _ = yt_signin("GOODCODE2")
    assert b"Second Channel" in page
    page, _ = yt_signin("GOODCODE")
    yts = state()["accounts"]["youtube"]
    assert sorted(c["channel_title"] for c in yts if c["connected"]) == ["Second Channel", "Test Channel"], yts
    c1 = next(c for c in yts if c["channel_title"] == "Test Channel")
    c2 = next(c for c in yts if c["channel_title"] == "Second Channel")
    assert c1["label"] == "Nature channel" and c2["label"] == "Second Channel"
    assert (ctx["data"] / "youtube-client.json").exists() and state()["youtube_client"]["has_client"]
    link(p["id"], youtube=[c2["id"]])
    assert list(reel(r["id"])["publish"]["youtube"]) == [c2["id"]]
    ok(f"/api/reels/{r['id']}/publish/youtube/{c2['id']}/upload")
    y = posted(r["id"], "youtube", c2["id"])
    assert y["state"] == "posted", y
    st, d = call("POST", f"/api/reels/{r['id']}/publish/youtube/{c1['id']}/upload")
    assert st == 400 and "isn't linked" in d["error"]
    # stats per account
    assert ok(f"/api/publish/youtube/{c2['id']}/stats")["updated"] == 1
    # removing an account unlinks it; the video keeps its record (history)
    ok(f"/api/accounts/instagram/{b['id']}", method="DELETE")
    assert next(x for x in state()["projects"] if x["id"] == p["id"])["accounts"]["instagram"] == []
    assert reel(r["id"])["publish"]["instagram"][b["id"]]["state"] == "posted"
    ok(f"/api/accounts/youtube/{c2['id']}", method="DELETE")
    assert ("revoke", "RT2") in Mock.log
    ok(f"/api/reels/{r['id']}", method="DELETE")
    ok(f"/api/projects/{p['id']}", method="DELETE")
    ctx["ig_main"], ctx["yt_main"] = a["id"], c1["id"]


def t_instagram(ctx):
    vr = ctx.get("vertical_reel") or _quick_vertical(ctx)
    acc = ctx.get("ig_main") or ig_account("Main page", "111")["id"]
    link("cinematic-nature", instagram=[acc])
    r = ok(f"/api/reels/{vr}/publish/instagram/{acc}", {"caption": "Custom caption #test"})
    assert r["publish"]["instagram"][acc]["details"]["caption"] == "Custom caption #test"
    r = ok(f"/api/reels/{vr}/publish/instagram/{acc}/upload")
    assert r["publish"]["instagram"][acc]["state"] == "uploading"
    st, d = call("POST", f"/api/reels/{vr}/publish/instagram/{acc}/upload")
    assert st == 400
    x = posted(vr, "instagram", acc)
    assert x["state"] == "posted" and x["media_id"] == "MEDIA42" and x["permalink"].endswith("/FAKE/"), x
    assert ("ig media", "REELS", "resumable", "Custom caption #test") in Mock.log and any(e[0] == "ig upload" and e[2] for e in Mock.log)
    st, d = call("POST", f"/api/reels/{vr}/publish/instagram/{acc}/upload")
    assert st == 400 and "Already" in d["error"]
    if ctx.get("landscape_reel"):
        lp = reel(ctx["landscape_reel"])["project_id"]
        link(lp, instagram=[acc])
        st, d = call("POST", f"/api/reels/{ctx['landscape_reel']}/publish/instagram/{acc}/upload")
        assert st == 400 and "Landscape" in d["error"]
    ok("/api/publish/instagram/stats")
    stx = reel(vr)["publish"]["instagram"][acc]["stats"]
    assert stx["likes"] == 88 and stx["views"] == 1234 and stx["reach"] == 900 and stx["fetched"]
    ok(f"/api/reels/{vr}/publish/instagram/{acc}/stats")
    pj = json.loads((ctx["data"] / "reels" / reel(vr)["folder"] / "publish" / "instagram" / f"{acc}.json").read_text())
    assert pj["status"] == "posted" and pj["sent"]["caption"] == "Custom caption #test"
    f = ok(f"/api/reels/{vr}/publish/instagram/{acc}/forget")
    assert f["publish"]["instagram"][acc]["state"] == "ready" and f["publish"]["instagram"][acc]["details"]["caption"] == "Custom caption #test"
    r = ok(f"/api/reels/{vr}/publish/instagram/{acc}", {"reset": True})
    assert r["publish"]["instagram"][acc]["details"]["caption"].startswith(reel(vr)["title"])
    assert ok(f"/api/accounts/instagram/{acc}/test")["account"]["username"] == "test_account"


def t_youtube(ctx):
    vr = ctx.get("vertical_reel") or _quick_vertical(ctx)
    st, d = call("POST", "/api/youtube/client", {"client_id": "nope", "client_secret": "x"})
    assert st == 400
    page, q = yt_signin("GOODCODE")
    assert q["redirect_uri"] == f"http://127.0.0.1:{PORT}" and q["response_type"] == "code" and q["code_challenge_method"] == "S256"
    assert q["access_type"] == "offline" and "consent" in q["prompt"] and "youtube.upload" in q["scope"] and len(q["code_challenge"]) == 43
    assert b"YouTube connected" in page and b"Test Channel" in page, page[:300]
    st, page = call("GET", f"/?state={urllib.parse.quote(q['state'])}&code=GOODCODE")
    assert b"failed" in page, "a sign-in link must work only once"
    st, page = call("GET", "/?state=WRONG&code=GOODCODE")
    assert b"failed" in page
    st, page = call("GET", "/?state=X&error=access_denied")
    assert b"access_denied" in page
    acc = next(c for c in state()["accounts"]["youtube"] if c["channel_title"] == "Test Channel")["id"]
    assert oct((ctx["data"] / "accounts" / "youtube" / f"{acc}.json").stat().st_mode & 0o777) == "0o600"
    link("cinematic-nature", youtube=[acc])
    yd = reel(vr)["publish"]["youtube"][acc]["details"]
    assert yd["title"] == "Leopard dawn" and yd["category"] == "15" and yd["privacy"] == "public" and yd["synthetic"] is True, yd
    st, _ = call("POST", f"/api/reels/{vr}/publish/youtube/{acc}", {"privacy": "secret"})
    assert st == 400
    r = ok(f"/api/reels/{vr}/publish/youtube/{acc}", {"privacy": "unlisted", "tags": "leopard, big cats, ai video", "title": "x" * 150})
    assert r["publish"]["youtube"][acc]["details"]["privacy"] == "unlisted" and len(r["publish"]["youtube"][acc]["details"]["title"]) == 100
    ok(f"/api/reels/{vr}/publish/youtube/{acc}", {"title": "Leopard <b>dawn</b>"})
    assert r["publish"]["youtube"][acc]["kind"] == "short"
    ok(f"/api/reels/{vr}/publish/youtube/{acc}/upload")
    x = posted(vr, "youtube", acc)
    assert x["state"] == "posted" and x["video_id"].startswith("VID") and x["url"].endswith("/shorts/" + x["video_id"]) and x["kind"] == "short", x
    assert Mock.yt["meta"]["snippet"]["title"] == "Leopard bdawn/b" and Mock.yt["meta"]["snippet"]["tags"] == ["leopard", "big cats", "ai video"]
    assert Mock.yt["meta"]["status"] == {"privacyStatus": "unlisted", "selfDeclaredMadeForKids": False, "containsSyntheticMedia": True}
    assert any(e[0] == "yt 503" for e in Mock.log) and any(e[0] == "yt status query" for e in Mock.log)
    assert Mock.yt["got"] == Mock.yt["total"] == (ctx["data"] / reel(vr)["final"]).stat().st_size
    if ctx.get("landscape_reel"):
        lr = ctx["landscape_reel"]
        link(reel(lr)["project_id"], youtube=[acc])
        ok(f"/api/reels/{lr}/publish/youtube/{acc}/upload")
        y = posted(lr, "youtube", acc)
        assert y["state"] == "posted" and y["kind"] == "video" and "watch?v=" in y["url"], y
    ok("/api/publish/youtube/stats")
    s = reel(vr)["publish"]["youtube"][acc]["stats"]
    assert s["views"] == 5000 and s["likes"] == 300 and s["comments"] == 12 and s["privacy"] == "public"
    assert ok(f"/api/accounts/youtube/{acc}/test")["result"]["channel_title"] == "Test Channel"
    ctx["yt_main"] = acc


def t_expiry(ctx):
    """Expired or revoked sign-ins are noticed per account, block uploads with a clear message, and clear on reconnecting."""
    vr = ctx.get("vertical_reel") or _quick_vertical(ctx)
    ig = ig_account("Expiry test", "777")["id"]
    link("cinematic-nature", instagram=[ig])
    c = account("instagram", ig)
    assert c["problem"] is None and c["token_saved"] and c["token_age_days"] == 0 and c["expires_soon"] is False
    Mock.flags["ig_expired"] = True
    r = ok("/api/connections/check")
    assert r["result"][ig] == "expired", r
    p = account("instagram", ig)["problem"]
    assert p["kind"] == "expired" and "sign-in" in p["message"] and "190" in p["detail"], p
    st, d = call("POST", f"/api/reels/{vr}/publish/instagram/{ig}/upload")
    assert st == 409 and "needs reconnecting" in d["error"], d
    Mock.flags["ig_expired"] = False
    ok(f"/api/accounts/instagram/{ig}", {"access_token": "IGTOKEN"})   # pasting a token again clears it
    assert account("instagram", ig)["problem"] is None
    ok(f"/api/reels/{vr}/publish/instagram/{ig}/upload")
    Mock.flags["ig_expired"] = True
    x = posted(vr, "instagram", ig, 30)
    Mock.flags["ig_expired"] = False
    if x["state"] == "failed":
        assert "sign-in expired" in x["error"] and account("instagram", ig)["problem"], x
        ok(f"/api/accounts/instagram/{ig}/test")
        assert account("instagram", ig)["problem"] is None
    f = ctx["data"] / "accounts" / "instagram" / f"{ig}.json"
    data = json.loads(f.read_text())
    old = (datetime.datetime.now().astimezone() - datetime.timedelta(days=55)).isoformat(timespec="seconds")
    f.write_text(json.dumps({**data, "token_saved": old}))
    c = account("instagram", ig)
    assert c["expires_soon"] is True and c["token_age_days"] == 55, c
    ok(f"/api/accounts/instagram/{ig}", method="DELETE")
    # YouTube: a revoked sign-in on one channel
    yt = ctx.get("yt_main") or next(c for c in state()["accounts"]["youtube"] if c["connected"])["id"] if any(
        c["connected"] for c in state()["accounts"]["youtube"]) else None
    if not yt:
        yt_signin("GOODCODE")
        yt = next(c for c in state()["accounts"]["youtube"] if c["channel_title"] == "Test Channel")["id"]
    link("cinematic-nature", youtube=[yt])
    ok(f"/api/reels/{vr}/publish/youtube/{yt}/forget")
    Mock.flags["yt_revoked"] = True
    f = ctx["data"] / "accounts" / "youtube" / f"{yt}.json"
    f.write_text(json.dumps({**json.loads(f.read_text()), "access_expires": 0}))   # make it ask Google for a new access token
    r = ok("/api/connections/check")
    assert r["result"][yt] == "expired", r
    p = account("youtube", yt)["problem"]
    assert p and "sign-in" in p["message"] and "Testing" in p["message"]
    st, d = call("POST", f"/api/reels/{vr}/publish/youtube/{yt}/upload")
    assert st == 409 and "needs reconnecting" in d["error"]
    Mock.flags["yt_revoked"] = False
    page, _ = yt_signin("GOODCODE", account=yt)   # sign that channel in again
    assert b"YouTube connected" in page and account("youtube", yt)["problem"] is None


def t_migration(ctx):
    """Older data: one Instagram/YouTube connection each, and one publish record per platform, become accounts."""
    s = state()
    igs = s["accounts"]["instagram"]
    assert len(igs) == 1 and igs[0]["connected"] and igs[0]["username"] == "old_user", igs
    ig = igs[0]["id"]
    assert s["youtube_client"]["has_client"] and s["youtube_client"]["client_id"].startswith("123-")
    yts = s["accounts"]["youtube"]
    assert len(yts) == 1 and yts[0]["name"] == "Earlier posts" and not yts[0]["connected"], yts
    for p in s["projects"]:   # the old single connection applied to every project
        assert p["accounts"]["instagram"] == [ig], p
    r = next(r for r in s["reels"] if r["id"] == "r-aaaaaa")
    x = r["publish"]["instagram"][ig]
    assert x["state"] == "posted" and x["media_id"] == "MEDIA9" and x["details"]["caption"] == "Old caption" and x["stats"]["likes"] == 3
    r2 = next(r for r in s["reels"] if r["id"] == "r-bbbbbb")
    y = r2["publish"]["youtube"][yts[0]["id"]]
    assert y["state"] == "posted" and y["video_id"] == "VIDOLD" and y["linked"] is False
    d = ctx["data"]
    for gone in ("instagram.json", "youtube.json", "reels/old-one--aaaaaa/publish/instagram.json", "reels/old-one--aaaaaa/stats.json",
                 "reels/old-two--bbbbbb/publish/youtube.json"):
        assert not (d / gone).exists(), gone
    assert (d / "reels" / "old-one--aaaaaa" / "publish" / "instagram" / f"{ig}.json").exists()
    assert "post_status" not in json.loads((d / "reels" / "old-one--aaaaaa" / "reel.json").read_text())
    assert (d / "projects").exists() and not (d / "styles").exists()


def _quick_vertical(ctx):
    r = new_reel("cinematic-nature", "Leopard <dawn>")
    import_and_wait(r, 0, ctx["videos"]["tall"])
    import_and_wait(new_reel("cinematic-nature", "unused"), 0, ctx["videos"]["tall"])
    built(r)
    ctx["vertical_reel"] = r["id"]
    return r["id"]


DEFER = {"X-Defer": "1"}


def outline(since=None):
    return ok("/api/outline" + ("" if since is None else f"?since={since}"), method="GET")


def t_saving(ctx):
    """Page edits wait for Save, autosave or the next real action; everything else writes at once."""
    ok("/api/settings", {"autosave": 0})
    r = new_reel("cinematic-nature", "Save test", ("a", "b"))
    folder = ctx["data"] / "reels" / r["folder"]
    title_on_disk = lambda: json.loads((folder / "reel.json").read_text())["title"]
    versions = ctx["data"] / "versions" / "reels" / r["folder"] / "reel.json"
    nver = lambda: len(list(versions.glob("*"))) if versions.exists() else 0
    before = nver()
    # an edit sent the way the page sends it changes the model, not the file
    st, d = call("POST", f"/api/reels/{r['id']}", {"title": "Waiting"}, headers=DEFER)
    assert st == 200 and reel(r["id"])["title"] == "Waiting" and title_on_disk() == "Save test"
    call("POST", f"/api/reels/{r['id']}", {"title": "Waiting 2"}, headers=DEFER)
    assert outline()["config"]["unsaved"] == 1 and title_on_disk() == "Save test"
    # Save writes it once, keeping one earlier version
    d = ok("/api/save")
    assert d["saved"] == 1 and d["saved_at"] and title_on_disk() == "Waiting 2" and nver() == before + 1
    assert outline()["config"]["unsaved"] == 0 and ok("/api/save")["saved"] == 0
    # a real action (adding a clip without the header) saves everything that was waiting first
    call("POST", f"/api/reels/{r['id']}", {"script": "Hook: waiting"}, headers=DEFER)
    assert (folder / "script.md").read_text() == ""
    c = r["clips"][0]["id"]
    call("POST", f"/api/reels/{r['id']}/clips/{c}", {"prompt": "changed idea"}, headers=DEFER)
    ok(f"/api/reels/{r['id']}/clips", {"prompt": "c"})
    assert (folder / "script.md").read_text() == "Hook: waiting"
    assert json.loads((folder / "clips" / f"{c}.json").read_text())["prompt"] == "changed idea"
    # a waiting edit never brings back a deleted video
    gone = new_reel("cinematic-nature", "Delete me")
    call("POST", f"/api/reels/{gone['id']}", {"title": "Edited then deleted"}, headers=DEFER)
    ok(f"/api/reels/{gone['id']}", method="DELETE")
    ok("/api/save")
    assert not (ctx["data"] / "reels" / gone["folder"]).exists()
    # autosave: after the set number of seconds
    assert ok("/api/settings", {"autosave": 1})["autosave"] == 1
    call("POST", f"/api/reels/{r['id']}", {"title": "Autosaved"}, headers=DEFER)
    wait(lambda: title_on_disk() == "Autosaved", "autosave", timeout=8)
    assert ok("/api/settings", {"autosave": 99999})["autosave"] == 3600
    ok("/api/settings", {"autosave": 60})
    # private files and calls without the header are never held back
    ok(f"/api/reels/{r['id']}", {"title": "At once"})
    assert title_on_disk() == "At once"
    ok(f"/api/reels/{r['id']}", method="DELETE")


def t_outline(ctx):
    """GET /api/outline: light lists, "nothing changed" answers, only changed videos, details per item."""
    a = new_reel("cinematic-nature", "Outline A", ("first idea", "second idea"), script="A long script " * 50)
    b = new_reel("cinematic-nature", "Outline B")
    o = outline()
    assert o["full"] is True and o["rev"] and a["id"] in o["reel_ids"] and b["id"] in o["reel_ids"]
    la = next(x for x in o["reels"] if x["id"] == a["id"])
    assert la["light"] is True and "script" not in la and la["has_script"] is True
    assert all(set(c) == {"id", "status"} for c in la["clips"]) and len(la["clips"]) == 2
    # nothing changed
    again = outline(o["rev"])
    assert again == {"same": True, "rev": o["rev"]}
    # one video changed: only that one comes back, the id list still has all
    ok(f"/api/reels/{a['id']}", {"title": "Outline A2"})
    d = outline(o["rev"])
    assert d["full"] is False and [x["id"] for x in d["reels"]] == [a["id"]] and d["reels"][0]["title"] == "Outline A2"
    assert b["id"] in d["reel_ids"] and d["rev"] > o["rev"]
    # a project change can change every video's publish state: everything again
    ok("/api/projects", {"id": "cinematic-nature", "topic": "Nature, changed"})
    assert outline(d["rev"])["full"] is True
    # a page from an earlier run (unknown rev) gets everything
    assert outline(1)["full"] is True
    # a video in full
    fa = ok(f"/api/reels/{a['id']}", method="GET")
    assert fa["script"].startswith("A long script") and fa["clips"][0]["prompt"] == "first idea" and "full_prompt" in fa["clips"][0]
    for pl, recs in fa["publish"].items():
        for rec in recs.values():
            assert "details" in rec and (pl != "youtube" or "title" in rec["details"])
    st, _ = call("GET", "/api/reels/nope")
    assert st == 404
    # ideas: short plain preview in the list, full notes per idea, search over the full notes
    long_text = "Start of the note. " + "filler words " * 40 + "the hidden-word at the end"
    i = ok("/api/ideas", {"title": "Long note", "text": long_text})
    f = ok("/api/ideas", {"title": "Formatted", "html": "<b>bold</b> idea"})
    li = next(x for x in outline()["ideas"] if x["id"] == i["id"])
    assert len(li["text"]) == 280 and li["more"] is True and "html" not in li
    lf = next(x for x in outline()["ideas"] if x["id"] == f["id"])
    assert lf["more"] is True and lf["text"] == "bold idea"
    assert ok(f"/api/ideas/{i['id']}", method="GET")["text"] == long_text
    assert ok(f"/api/ideas/{f['id']}", method="GET")["html"].startswith("<b>")
    assert ok("/api/ideas?q=HIDDEN-WORD", method="GET")["ids"] == [i["id"]]
    # a deleted video drops out of reel_ids
    rev = outline()["rev"]
    ok(f"/api/reels/{b['id']}", method="DELETE")
    assert b["id"] not in outline(rev)["reel_ids"]
    for x in (a, ):
        ok(f"/api/reels/{x['id']}", method="DELETE")
    for x in (i, f):
        ok(f"/api/ideas/{x['id']}", method="DELETE")


def t_inbox(ctx):
    """Script inbox: agents hand in scripts (file or API); the owner edits, makes a video or sets it aside."""
    inbox = ctx["data"] / "agent-scripts"
    inbox.mkdir(exist_ok=True)
    # an agent writes a file directly
    (inbox / "leopard.json").write_text(json.dumps({
        "title": "Snow leopards can't roar", "project": "cinematic-nature", "script": "Hook: no roar.",
        "prompts": ["leopard on a ridge", "  ", "close-up of its eyes"], "caption": "No roar! #wildlife",
        "youtube_title": "Why snow leopards can't roar", "youtube_tags": ["snow leopard", "facts"],
        "notes": "Source: snowleopard.org", "by": "Test agent", "evil": "<script>"}))
    (inbox / "broken.json").write_text("{not json")
    # the page hears about new files without any API call
    wait(lambda: outline()["config"]["agent_scripts"] == 2, "inbox count")
    d = ok("/api/agent-scripts", method="GET")
    by = {x["name"]: x for x in d["scripts"]}
    a = by["leopard.json"]
    assert a["ok"] and a["prompts"] == ["leopard on a ridge", "close-up of its eyes"] and a["youtube_tags"] == "snow leopard, facts"
    assert "evil" not in a and a["by"] == "Test agent"
    assert by["broken.json"]["ok"] is False and "JSON" in by["broken.json"]["error"]
    # an agent hands one in through the API; an unknown project is kept for the owner to fix
    b = ok("/api/agent-scripts", {"title": "Octopus hearts", "project": "no-such", "prompts": ["octopus swimming"]})
    assert b["name"].startswith("octopus-hearts-") and b["project"] == "" and b["project_unknown"] == "no-such"
    st, _ = call("POST", "/api/agent-scripts", {"notes": "only notes"})
    assert st == 400
    # the owner's changes stay in the file
    e = ok(f"/api/agent-scripts/{b['name']}", {"title": "Octopus: three hearts", "project": "cinematic-nature", "prompts": ["one", "two"]})
    assert e["title"] == "Octopus: three hearts" and e["project"] == "cinematic-nature" and e["prompts"] == ["one", "two"]
    # create: a video in the project, script and clips from the (edited) script, file moved to done/
    st, err = call("POST", "/api/agent-scripts/leopard.json/create", {"project_id": "nope"})
    assert st == 400
    v = ok("/api/agent-scripts/leopard.json/create", {"project_id": "cinematic-nature", "title": "Snow leopards: no roar", "stage": "script"})
    full = ok(f"/api/reels/{v['id']}", method="GET")
    assert full["title"] == "Snow leopards: no roar" and full["script"] == "Hook: no roar." and full["stage"] == "script"
    assert [c["prompt"] for c in full["clips"]] == ["leopard on a ridge", "close-up of its eyes"]
    done = json.loads((inbox / "done" / "leopard.json").read_text())
    assert done["video"] == v["id"] and not (inbox / "leopard.json").exists()
    st, _ = call("POST", "/api/agent-scripts/leopard.json/create", {"project_id": "cinematic-nature"})
    assert st == 404
    m = ok(f"/api/agent-scripts/{b['name']}/create", {"stage": "making"})
    assert m["stage"] == "making" and len(m["clips"]) == 2
    # set aside: moved, not deleted
    ok("/api/agent-scripts/broken.json", method="DELETE")
    assert (inbox / "discarded" / "broken.json").exists() and ok("/api/agent-scripts", method="GET")["scripts"] == []
    st, _ = call("GET", "/api/agent-scripts/..%2Fsettings.json")
    assert st == 404
    for x in (v, m):
        ok(f"/api/reels/{x['id']}", method="DELETE")


# run in this order: migration reads the old data before later groups change it
GROUPS = {"basics": t_basics, "migration": t_migration, "security": t_security, "projects": t_projects, "sites": t_sites,
          "pictures": t_pictures, "ideas": t_ideas, "settings": t_settings_docs, "reels": t_reels, "watcher": t_watcher,
          "accounts": t_accounts, "instagram": t_instagram, "youtube": t_youtube, "expiry": t_expiry,
          "saving": t_saving, "outline": t_outline, "inbox": t_inbox,
          "youtube-add": t_youtube_add}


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
    two = data / "reels" / "old-two--bbbbbb"
    (two / "publish").mkdir(parents=True)
    (two / "reel.json").write_text(json.dumps({"_v": 1, "id": "r-bbbbbb", "project": "anime-shorts", "title": "Old two", "stage": "making",
                                               "clip_order": []}))
    (two / "publish" / "youtube.json").write_text(json.dumps({"_v": 1, "status": "posted", "video_id": "VIDOLD",
                                                              "url": "https://www.youtube.com/shorts/VIDOLD"}))


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--server", default="java", choices=SERVERS)
    ap.add_argument("--keep", action="store_true", help="keep the temp folder")
    ap.add_argument("groups", nargs="*")
    a = ap.parse_args()
    groups = a.groups or list(GROUPS)
    if _up():   # something else is on the test port: the tests would talk to it instead of their own server
        sys.exit(f"Port {PORT} is already in use (another Pixel Studios?). Stop it, then run the tests again.")
    tmp = Path(tempfile.mkdtemp(prefix="pixelstudios-test-"))
    data, extra = tmp / "data", tmp / "watch"
    extra.mkdir()
    if "migration" in groups:
        seed_old_layout(data)
    settings = (ROOT / "settings.txt").read_text()
    for k, v in {"graphApi": f"http://127.0.0.1:{IG_PORT}", "graphUpload": f"http://127.0.0.1:{IG_PORT}/up",
                 "googleAuth": f"http://127.0.0.1:{G_PORT}/auth", "googleToken": f"http://127.0.0.1:{G_PORT}/token",
                 "googleRevoke": f"http://127.0.0.1:{G_PORT}/revoke", "youtubeApi": f"http://127.0.0.1:{G_PORT}/yt",
                 "youtubeUpload": f"http://127.0.0.1:{G_PORT}/upload"}.items():
        settings = "\n".join(f"{k} = {v}" if line.split("=")[0].strip() == k else line for line in settings.splitlines())
    (tmp / "settings.txt").write_text(settings)
    videos = {"tall": make_video(tmp / "tall.mp4", 720, 1280, 3, audio=True, rate=24),
              "wide": make_video(tmp / "wide.mp4", 1280, 720, 3, audio=False, rate=25)}
    Mock.reset()
    for port, h in ((IG_PORT, FakeInstagram), (G_PORT, FakeGoogle)):
        threading.Thread(target=ThreadingHTTPServer(("127.0.0.1", port), h).serve_forever, daemon=True).start()
    env = {**os.environ, "PIXEL_STUDIOS_DATA": str(data), "PIXEL_STUDIOS_PORT": str(PORT),
           "PIXEL_STUDIOS_SETTINGS": str(tmp / "settings.txt"), "PIXEL_STUDIOS_CHUNK": str(CHUNK)}
    log = open(tmp / "server.log", "w")
    proc = subprocess.Popen(SERVERS[a.server], cwd=ROOT, env=env, stdout=log, stderr=subprocess.STDOUT, start_new_session=True)
    passed, failed = [], []
    try:
        wait(lambda: _up() or proc.poll() is not None, "server start", 120)
        if proc.poll() is not None:
            raise SystemExit("The server stopped while starting:\n" + (tmp / "server.log").read_text()[-3000:])
        ctx = {"data": data.resolve(), "videos": videos, "extra_watch": extra}
        for g in groups:
            t0 = time.time()
            try:
                GROUPS[g](ctx)
                passed.append(g)
                print(f"  PASS  {g}  ({time.time() - t0:.1f}s)")
            except Exception:  # noqa: BLE001
                failed.append(g)
                print(f"  FAIL  {g}\n" + "".join("        " + l for l in traceback.format_exc().splitlines(True)))
    finally:
        try:
            os.killpg(proc.pid, signal.SIGTERM)
        except (ProcessLookupError, PermissionError):
            pass   # it already stopped (for example a build error, shown in the log below)
        proc.wait(10)
        log.close()
        if failed:
            print("\n--- server log (last 40 lines) ---\n" + "\n".join((tmp / "server.log").read_text().splitlines()[-40:]))
        if not a.keep and not failed:
            shutil.rmtree(tmp, ignore_errors=True)
        else:
            print(f"(test files kept in {tmp})")
    print(f"\n{a.server}: {len(passed)} passed, {len(failed)} failed")
    sys.exit(1 if failed else 0)


def _up():
    try:
        return call("GET", "/api/state", timeout=2)[0] == 200
    except Exception:  # noqa: BLE001
        return False


if __name__ == "__main__":
    main()
