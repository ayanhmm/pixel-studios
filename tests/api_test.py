#!/usr/bin/env python3
"""Black-box tests for Pixel Studios's HTTP API.

They start the studio on a throwaway data folder and port, with stand-in Instagram and Google/YouTube servers
that behave the way Meta's and Google's docs describe, and check every feature through the API and the files.
They were written against the original Python backend and prove the Java rewrite behaves the same.

    python3 tests/api_test.py                     # every group
    python3 tests/api_test.py basics projects     # only some groups

Needs: Python 3.9+ (standard library), ffmpeg/ffprobe, macOS xattr. Never touches user-data/ or real accounts.
"""
import re
import argparse
import atexit
import datetime
import base64
import hashlib
import html
import json, re, struct
import os
import plistlib
import shutil
import signal
import socket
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
# (code review 2026-12-08 #4) the tests build the studio into a folder of their own (PIXEL_STUDIOS_CLASSES, set in main),
# never into build/classes, which a studio running from this folder is using
def classes():
    return os.environ.get("PIXEL_STUDIOS_CLASSES", "build/classes")
PORT, IG_PORT, G_PORT, OV_PORT, CM_PORT, LT_PORT = 8799, 8798, 8797, 8796, 8795, 8794
# (code review 2026-12-08 #50) parts left out for want of a tool (Chrome, numpy, node, MakeHuman's data): listed and
# counted as skipped at the end, and on the group's PASS line, never passed quietly
SKIPPED, RUNNING = [], [""]


def skip(what):
    w = f"{RUNNING[0]}: {what}"
    if w not in SKIPPED:
        SKIPPED.append(w)
    print(f"    (skipped: {what})")
B = f"http://127.0.0.1:{PORT}"
CHUNK = 262144   # small upload pieces so a short test video needs several (and one can fail)


# ================================================================ stand-in platforms

class Mock:
    log = []
    yt = {}
    tokens = {}
    flags = {"ig_expired": False, "yt_revoked": False,   # simulate an expired Instagram token / a revoked Google sign-in
             "ig_slow": False, "ig_gone": False, "yt_bad_start": False, "bad_numbers": False,   # (code review 2026-12-08 #29–#32)
             "ig_publish_drop": False, "ov_redirect": ""}   # (#47) Instagram's last answer lost; Openverse's file redirected there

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


class FakeCommons(_Base):
    """A stand-in for Wikimedia Commons' API: an SVG under CC0 (with a script to be cleaned out), a PNG under CC BY,
    an SVG under CC BY-SA, one under GFDL only (never offered) and a wide JPEG; and their files."""
    PNG = b""
    FILES = {
        "File:Moon drawing.svg": ("cc0", "CC0", "image/svg+xml", 200, 300, "moon.svg"),
        "File:Red rocket.png": ("cc-by-4.0", "CC BY 4.0", "image/png", 300, 400, "rocket.png"),
        "File:Share tree.svg": ("cc-by-sa-4.0", "CC BY-SA 4.0", "image/svg+xml", 200, 300, "tree.svg"),
        "File:Gfdl thing.svg": ("", "GFDL", "image/svg+xml", 200, 300, "gfdl.svg"),
        "File:Wide sea.jpg": ("pd", "Public domain", "image/jpeg", 800, 300, "sea.jpg"),
        "File:Brand logo.svg": ("pd", "Public domain", "image/svg+xml", 200, 300, "logo.svg"),
    }
    SEEN = []
    BUSY = 0   # answer "too many searches" (429) to this many searches first
    VIDEO = b""
    VIDEOS = {"File:Clouds timelapse.webm": ("cc0", "CC0"), "File:Share sea.webm": ("cc-by-sa-4.0", "CC BY-SA 4.0")}

    def vpage(self, i, title):   # a video: its own size, how long, and Commons' ready-made smaller copies
        lic, short = self.VIDEOS[title]
        f = title.split(":", 1)[1].replace(" ", "_")
        base = f"http://127.0.0.1:{CM_PORT}/files/{f}"
        return {"pageid": 100 + i, "ns": 6, "title": title, "index": i, "videoinfo": [{"url": base, "thumburl": base + ".jpg", "descriptionurl": f"http://127.0.0.1:{CM_PORT}/wiki/{f}",
                "mime": "video/webm", "width": 1280, "height": 720, "size": 9_000_000, "duration": 3.0,
                "extmetadata": {"LicenseShortName": {"value": short}, "License": {"value": lic}, "Artist": {"value": "Ana"}},
                "derivatives": [{"src": base + ".360p.vp9.webm", "type": 'video/webm; codecs="vp9, opus"', "width": 640, "height": 360},
                                {"src": base + ".720p.vp9.webm", "type": 'video/webm; codecs="vp9, opus"', "width": 1280, "height": 720},
                                {"src": base + ".480p.mpeg4.mov", "type": 'video/quicktime; codecs="mp4v"', "width": 854, "height": 480}]}]}

    def page(self, i, title):
        lic, short, mime, w, h, f = self.FILES[title]
        meta = {"LicenseShortName": {"value": short}, "LicenseUrl": {"value": "https://creativecommons.org/"}, "Artist": {"value": '<a href="//x">Ana <b>Painter</b></a>'}}
        if lic:
            meta["License"] = {"value": lic}
        if title == "File:Brand logo.svg":   # marked as a trademark on Commons
            meta["Restrictions"] = {"value": "trademarked"}
        return {"pageid": i, "ns": 6, "title": title, "index": i, "imageinfo": [{"url": f"http://127.0.0.1:{CM_PORT}/files/{f}", "thumburl": f"http://127.0.0.1:{CM_PORT}/files/{f}",
                "descriptionurl": f"http://127.0.0.1:{CM_PORT}/wiki/{f}", "mime": mime, "width": w, "height": h, "size": 1000, "extmetadata": meta}]}

    def do_GET(self):
        FakeCommons.SEEN.append(self.path)
        q = urllib.parse.parse_qs(urllib.parse.urlparse(self.path).query)
        if self.path.startswith("/wikidata"):   # Wikidata's search by name (for depicts=)
            return self.send({"search": [{"id": "Q146", "label": "house cat", "description": "domesticated feline"}]})
        if self.path.startswith("/w/api.php") and "gsrsearch" in q and FakeCommons.BUSY > 0:
            FakeCommons.BUSY -= 1
            return self.send({"error": "too many requests"}, 429)
        if self.path.startswith("/w/api.php") and "gsrsearch" in q:
            want = q["gsrsearch"][0]
            if "filetype:video" in want:
                assert q.get("prop") == ["videoinfo"], q
                return self.send({"batchcomplete": True, "query": {"pages": [self.vpage(i + 1, t) for i, t in enumerate(self.VIDEOS)]}})
            if "deepcat:" in want:   # a tree of categories too big to search: Commons warns (as it really does)
                return self.send({"batchcomplete": True, "warnings": {"search": {"warnings": "Deep category search timed out. Most likely the category has too many subcategories"}}, "query": {"pages": []}})
            names = [t for t in self.FILES if ("svg+xml" not in want or t.endswith(".svg")) and ("image/png" not in want or t.endswith(".png"))]
            return self.send({"batchcomplete": True, "continue": {"gsroffset": 40}, "query": {"pages": [self.page(i + 1, t) for i, t in enumerate(names)]}})
        if self.path.startswith("/w/api.php") and "titles" in q:
            t = q["titles"][0]
            if t in self.VIDEOS:
                return self.send({"query": {"pages": [self.vpage(1, t)]}})
            return self.send({"query": {"pages": [self.page(1, t)] if t in self.FILES else [{"title": t, "missing": True}]}})
        if self.path.startswith("/files/") and ".webm" in self.path:
            self.send_response(200); self.send_header("Content-Length", str(len(self.VIDEO))); self.end_headers()
            return self.wfile.write(self.VIDEO)
        if self.path.startswith("/files/"):
            f = self.path.rsplit("/", 1)[1]
            body = self.PNG if f.endswith(".png") or f.endswith(".jpg") else (b'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 10 10"><script>alert(1)</script><circle cx="5" cy="5" r="4" fill="#eee" onclick="x()"/></svg>')
            self.send_response(200); self.send_header("Content-Length", str(len(body))); self.end_headers()
            return self.wfile.write(body)
        self.send({"error": "not found"}, 404)


class FakeLottie(_Base):
    """A stand-in for LottieFiles' GraphQL search: a tiger (kept), a loader (user-interface), a famous mouse (a brand),
    a 5 MB elephant (too big) and one whose pictures are kept outside it (refused when saved); their files."""
    PNG = b""
    NODES = {1: ("Cute tiger", 9000), 2: ("Loading spinner", 4000), 3: ("Mickey dance", 6000), 4: ("Big elephant", 5_000_000), 5: ("Outside pictures owl", 7000)}
    SEEN = []

    def node(self, i):
        name, size = self.NODES[i]
        base = f"http://127.0.0.1:{LT_PORT}/files/{i}"
        return {"id": i, "name": name, "url": f"https://lottiefiles.com/animations/x-{i}", "gifUrl": base + ".gif", "jsonUrl": base + ".json", "imageUrl": base + ".png",
                "lottieFileSize": size, "frameRate": 30, "downloads": '<img src=x onerror="alert(1)">' if Mock.flags["bad_numbers"] else 10 * i, "likesCount": 6 - i, "createdBy": {"username": "/ana", "firstName": "Ana", "lastName": "Painter"}}

    def do_POST(self):
        b = json.loads(self.rfile.read(int(self.headers.get("Content-Length", 0))) or b"{}")
        FakeLottie.SEEN.append(b)
        q, v = b.get("query", ""), b.get("variables", {})
        if "searchPublicAnimations" in q:
            assert "String!" in q   # LottieFiles wants the words as a required string
            return self.send({"data": {"searchPublicAnimations": {"pageInfo": {"hasNextPage": True, "endCursor": "YXJyYXk6NA=="}, "edges": [{"node": self.node(i)} for i in self.NODES]}}})
        if "publicAnimation(" in q:
            i = int(v.get("id", 0))
            return self.send({"data": {"publicAnimation": self.node(i) if i in self.NODES else None}})
        self.send({"errors": [{"message": "bad query"}]}, 400)

    def do_GET(self):
        f = self.path.rsplit("/", 1)[1]
        if f.endswith(".png"):
            body = self.PNG
        elif f.endswith(".json"):
            anim = {"v": "5.7.0", "fr": 30, "ip": 0, "op": 60, "w": 512, "h": 512, "layers": [{"ty": 4, "nm": "body", "shapes": []}], "assets": []}
            if f.startswith("5"):
                anim["assets"] = [{"id": "img_0", "w": 10, "h": 10, "u": "images/", "p": "img_0.png"}]
            body = json.dumps(anim).encode()
        else:
            return self.send({"error": "not found"}, 404)
        self.send_response(200); self.send_header("Content-Length", str(len(body))); self.end_headers()
        self.wfile.write(body)


class FakeOpenverse(_Base):
    """A stand-in for Openverse's audio API: two results (one CC BY, one CC BY-NC) and their files."""
    SOUND = b""
    AIFF = b""
    SEEN = []

    def rec(self, id_, lic, title):
        return {"id": id_, "title": title, "creator": "Test Artist", "creator_url": "http://example.invalid/artist", "license": lic, "license_version": "4.0",
                "license_url": f"https://creativecommons.org/licenses/{lic}/4.0/", "foreign_landing_url": "http://example.invalid/track",
                "url": f"http://127.0.0.1:{OV_PORT}/files/{id_}.{'aif' if lic == 'cc0' else 'mp3'}", "filetype": "aiff" if lic == "cc0" else "mp32", "duration": 2000, "category": "music", "source": "jamendo",
                "attribution": f'"{title}" by Test Artist is licensed under CC {lic.upper()} 4.0.'}

    IMG = ("dddddddd-1111-2222-3333-444444444444", "by", "Blue Planet")
    RV47 = "eeeeeeee-1111-2222-3333-444444444444"   # rv47's own picture: no earlier group puts it in use
    def img(self, own=""):
        id_, lic, title = self.IMG
        if own: id_, title = own, "RV47 planet"
        return {"id": id_, "title": title, "creator": "Pic Maker", "license": lic, "license_version": "4.0", "license_url": "https://creativecommons.org/licenses/by/4.0/",
                "foreign_landing_url": "http://example.invalid/pic", "url": f"http://127.0.0.1:{OV_PORT}/files/{id_}.png", "thumbnail": f"http://127.0.0.1:{OV_PORT}/files/{id_}.png",
                "width": "<b>wide</b>" if Mock.flags["bad_numbers"] else 1080, "height": 1920, "filetype": "png", "category": "illustration", "source": "flickr", "attribution": f'"{title}" by Pic Maker is licensed under CC BY 4.0.',
                "tags": [{"name": "planet"}, {"name": "blue", "accuracy": 0.912}]}

    def do_GET(self):
        FakeOpenverse.SEEN.append(self.path)
        if self.path.startswith("/v1/images/?"):
            if "q=jslink" in self.path:
                bad = {**self.img(), "foreign_landing_url": "javascript:alert(1)", "license_url": " JavaScript:alert(2)", "creator_url": "data:text/html,x"}
                return self.send({"result_count": 1, "page_count": 1, "results": [bad]})
            return self.send({"result_count": 1, "page_count": 1, "results": [self.img()]})
        if self.path == f"/v1/images/{self.IMG[0]}/":
            return self.send(self.img())
        if self.path == f"/v1/images/{self.RV47}/":
            return self.send(self.img(self.RV47))
        if self.path.endswith("/related/"):
            return self.send({"results": [self.img()] if "/images/" in self.path else [self.rec("aaaaaaaa-1111-2222-3333-444444444444", "by", "Calm Flute")]})
        if self.path in (f"/files/{self.IMG[0]}.png", f"/files/{self.RV47}.png") and Mock.flags["ov_redirect"]:
            self.send_response(302); self.send_header("Location", Mock.flags["ov_redirect"]); self.send_header("Content-Length", "0"); self.end_headers()
            return
        if self.path in (f"/files/{self.IMG[0]}.png", f"/files/{self.IMG[0]}.png?hop", f"/files/{self.RV47}.png", f"/files/{self.RV47}.png?hop"):
            self.send_response(200); self.send_header("Content-Length", str(len(FakeCommons.PNG))); self.end_headers()
            return self.wfile.write(FakeCommons.PNG)
        if self.path.startswith("/v1/audio/?"):
            res = [self.rec("aaaaaaaa-1111-2222-3333-444444444444", "by", "Calm Flute")]
            if "license=" not in self.path:
                res.append(self.rec("bbbbbbbb-1111-2222-3333-444444444444", "by-nc", "Night Drums"))
            return self.send({"result_count": len(res), "page_count": 1, "results": res})
        for id_, lic, t in (("aaaaaaaa-1111-2222-3333-444444444444", "by", "Calm Flute"), ("bbbbbbbb-1111-2222-3333-444444444444", "by-nc", "Night Drums"),
                            ("cccccccc-1111-2222-3333-444444444444", "cc0", "Old Bell")):
            if self.path == f"/v1/audio/{id_}/":
                return self.send(self.rec(id_, lic, t))
            if self.path == f"/files/{id_}.aif":
                self.send_response(200); self.send_header("Content-Length", str(len(self.AIFF))); self.end_headers()
                return self.wfile.write(self.AIFF)
            if self.path == f"/files/{id_}.mp3":
                self.send_response(200); self.send_header("Content-Type", "audio/mpeg"); self.send_header("Content-Length", str(len(self.SOUND))); self.end_headers()
                return self.wfile.write(self.SOUND)
        self.send({"detail": "not found"}, 404)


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
        if Mock.flags["ig_gone"] and "like_count" in f:   # the post was deleted on Instagram
            return self.send({"error": {"message": f"Unsupported get request. Object with ID '{u.path.rsplit('/', 1)[-1]}' does not exist", "code": 100}}, 400)
        if u.path.endswith("/insights"):
            return self.send({"data": [{"name": "views", "values": [{"value": 1234}]}, {"name": "reach", "values": [{"value": 900}]}]})
        if "status_code" in f:
            return self.send({"status_code": "FINISHED"})
        if "like_count" in f:
            return self.send({"like_count": 88, "comments_count": 5})
        if "permalink" in f:
            return self.send({"permalink": "https://www.instagram.com/reel/FAKE/"})
        if u.path.endswith("/990001"):   # a Facebook Page: answers, but has no username
            return self.send({"id": "990001"})
        if u.path.endswith("/990003"):   # an answer that repeats the address it was asked (with its token)
            return self.send({"error": {"message": f"Bad request {self.path}", "code": 100}}, 400)
        if u.path.endswith("/990002"):   # a Facebook user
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
            if Mock.flags["ig_slow"]:
                time.sleep(4)
            form = dict(urllib.parse.parse_qsl(b.decode()))
            Mock.log.append(("ig media", form.get("media_type"), form.get("upload_type"), form.get("caption")))
            return self.send({"id": "C1", "uri": f"http://127.0.0.1:{IG_PORT}/up/v26.0/C1"})
        if p.startswith("/up/"):
            ok = (self.headers.get("Authorization") == "OAuth IGTOKEN" and self.headers.get("offset") == "0"
                  and int(self.headers.get("file_size", "0")) == len(b) > 1000)
            Mock.log.append(("ig upload", len(b), ok))
            return self.send({"success": True} if ok else {"error": {"message": "bad upload"}}, 200 if ok else 400)
        if p.endswith("/media_publish"):
            if Mock.flags["ig_publish_drop"]:   # the connection closes with no answer
                self.close_connection = True
                return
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
        if u.path == "/thumb":   # thumbnails.set
            Mock.log.append(("yt thumb", urllib.parse.parse_qs(u.query).get("videoId", [""])[0], self.headers.get("Content-Type"), len(b)))
            return self.send({"items": [{"default": {"url": "x"}}]})
        if u.path == "/upload":
            q = urllib.parse.parse_qs(u.query)
            if q.get("uploadType") != ["resumable"] or self.headers.get("X-Upload-Content-Type") != "video/mp4" or Mock.flags["yt_bad_start"]:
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


def own_for(base, pics=(), els=()):
    """(2026-12-01) A scene only uses the video's or its project's own pictures and ready background elements: these
    Catalog pictures become cards of the video, and these elements its Components → Elements (added to what it has)."""
    rid = base.split("/")[3]
    for i in pics:
        if not str(i).startswith("img-"):
            continue
        c = ok(f"/api/reels/{rid}/images", {"kind": "thing", "name": f"own {i}"})
        ok(f"/api/reels/{rid}/images/{c['id']}/image?from_image={i}", {})
    if els:
        have = reel(rid).get("elements") or []
        ok(f"/api/reels/{rid}", {"elements": have + [{"name": f"own {len(have) + k}", **{a: b for a, b in e.items() if a in ("element", "image")}} for k, e in enumerate(els)]})


def free_port():
    """A port nothing listens on now (the system picks it), for a second studio a test starts beside its own."""
    with socket.socket(socket.AF_INET, socket.SOCK_STREAM) as sk:
        sk.bind(("127.0.0.1", 0))
        return sk.getsockname()[1]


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


# ================================================================ test groups

def t_basics(ctx):
    s = state()
    assert len([x for x in s["sites"] if x["kind"] == "video" and x.get("type") != "api" and not x.get("local")]) == 17 and [x["name"] for x in s["sites"] if x["kind"] == "video" and x.get("type") == "api"] == ["Wikimedia Commons videos"] and len([x for x in s["sites"] if x["kind"] == "clipping"]) == 6
    assert {"kling", "pixverse", "seedance-dreamina", "opusclip", "vizard"} <= {x["id"] for x in s["sites"]}
    assert sorted(p["id"] for p in s["projects"]) == ["anime-shorts", "cinematic-nature", "funny-animals"]
    assert set(s["accounts"]) == {"instagram", "youtube"} and "redirect_uri" in s["youtube_client"]
    assert "access_token" not in json.dumps(s) and "refresh_token" not in json.dumps(s) and "client_secret" not in json.dumps(s)
    assert s["config"]["inbox"].endswith("downloads") and s["config"]["user_data"] == str(ctx["data"])
    kling = next(x for x in s["sites"] if x["id"] == "kling")
    assert kling["match_domains"] == ["klingai.com"] and kling["plan"] == "free + paid" and kling["custom"] is False
    st, html = call("GET", "/")
    assert st == 200 and b"Pixel Studios" in html
    scripts = [call("GET", p) for p in page_scripts()]
    assert scripts and all(st == 200 for st, _ in scripts) and any(b"function render" in js for _, js in scripts)
    assert (ctx["data"] / "work" / "projects" / "cinematic-nature.json").exists() and (ctx["data"] / "settings" / "settings.json").exists()
    f = json.loads((ctx["data"] / "settings" / "settings.json").read_text())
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
    for path in ("/user-data/settings/settings.json", "/user-data/settings.json", "/user-data/instagram.json", "/../settings.txt", "/%2e%2e/server.py",
                 "/user-data/../settings.txt"):
        out = subprocess.run(["curl", "-s", "-o", "/dev/null", "-w", "%{http_code}", "--path-as-is", B + path],
                             capture_output=True, text=True).stdout
        assert out in ("403", "404"), (path, out)
    st, d = call("GET", "/api/nope")
    assert st == 404 and "error" in d
    # the studio's own names work (pixelstudios.localhost too), and pages have clean addresses
    st, page = call("GET", "/inbox", headers={"Host": "pixelstudios.localhost:8799"})
    assert st == 200 and b"<title>Pixel Studios</title>" in page
    for path in ("/home", "/cinematic-nature/r-123456", "/help-instagram"):
        st, page = call("GET", path)
        assert st == 200 and all(f'src="{p}"'.encode() in page for p in page_scripts()), path
    st, page = call("GET", "/intro")
    assert st == 200 and b"Start creating" in page
    for old, new in (("/intro.html", "/intro"), ("/index.html", "/")):
        out = subprocess.run(["curl", "-s", "-o", "/dev/null", "-w", "%{http_code} %{redirect_url}", B + old], capture_output=True, text=True).stdout
        assert out.startswith("301") and out.endswith(new), (old, out)
    st, _ = call("GET", "/nope.css")
    assert st == 404
    req = urllib.request.Request(B + "/home", headers={"Host": "evil.example"})
    try:
        urllib.request.urlopen(req)
        raise AssertionError("evil host got a page")
    except urllib.error.HTTPError as e:
        assert e.code == 403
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
    # a new project's crop starts by cutting away its site's watermark areas (Vidu: bottom-right), its trims from the site's marks
    assert p["id"].startswith("space-facts-") and p["format"] == "vertical" and p["crop"] == {"top": 0, "bottom": 7, "left": 0, "right": 0, "lock": False}, p["crop"]
    assert p["trim"] == {"start": 0, "end": 0}, p["trim"]
    assert p["voice_style"] == "expressive", p.get("voice_style")   # new projects speak expressively; the 3 older ones keep plain
    p2 = ok("/api/projects", {"id": p["id"], "topic": "the universe"})
    assert p2["topic"] == "the universe" and p2["name"] == "Space Facts" and p2["recropping"] is False
    assert any(x["id"] == p["id"] for x in state()["projects"])
    r = new_reel(p["id"], "Mars")
    st, d = call("DELETE", f"/api/projects/{p['id']}")
    assert st == 400
    ok(f"/api/reels/{r['id']}", method="DELETE")
    ok(f"/api/projects/{p['id']}", method="DELETE")
    assert not (ctx["data"] / "work" / "projects" / f"{p['id']}.json").exists()


def t_sites(ctx):
    s = ok("/api/sites", {"name": "My Gen", "url": "https://studio.mygen.example/create", "plan": "paid",
                          "note": "$10", "domains": "cdn.mygencdn.net, https://x.othercdn.io/v"})
    assert s["id"] == "my-gen" and s["custom"] is True and s["plan"] == "paid" and s["domains"] == ["mygencdn.net", "othercdn.io"]
    site = next(x for x in state()["sites"] if x["id"] == "my-gen")
    assert site["match_domains"] == ["mygen.example", "mygencdn.net", "othercdn.io"]
    assert (ctx["data"] / "connections" / "sites" / "my-gen.json").exists()
    for bad in ({"name": "Kling", "url": "https://x.example"}, {"name": "Bad", "url": "javascript:alert(1)"},
                {"name": "Cheap", "url": "https://c.example", "plan": "cheap"}, {"name": "My Gen", "url": "https://y.example"}):
        st, d = call("POST", "/api/sites", bad)
        assert st == 400, bad
    # open APIs: a type of their own, with a Test (here an address nothing answers, so no outside network is used)
    api = ok("/api/sites", {"name": "My API", "url": "https://api.example.org/docs", "kind": "images", "type": "api", "test": "http://127.0.0.1:9/nothing"})
    assert api["type"] == "api" and api["kind"] == "images" and api["test"] == "http://127.0.0.1:9/nothing", api
    assert call("POST", "/api/sites", {"name": "Bad test", "url": "https://a.example", "type": "api", "test": "ftp://x"})[0] == 400
    assert call("POST", "/api/sites/my-gen/test")[0] == 400        # a website has no Test
    assert call("POST", "/api/sites/nope/test")[0] == 404
    t = ok("/api/sites/my-api/test")
    assert t["ok"] is False and t["error"] and t["address"] == "http://127.0.0.1:9/nothing" and t["ms"] >= 0, t
    assert next(x for x in state()["sites"] if x["id"] == "my-api")["last_test"]["ok"] is False
    assert {x["id"]: x for x in state()["sites"]}["openverse-images"]["type"] == "api" and {x["id"]: x for x in state()["sites"]}["lottiefiles"]["test_body"].startswith("{")
    ok("/api/sites/my-api", method="DELETE")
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
    assert st == 200 and d["picture"].startswith("media/images/projects/pic-test-") and d["picture"].endswith(".jpg"), d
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
    for path in ("/user-data/media/images/../../settings/settings.json", "/user-data/work/projects/" + p["id"] + ".json"):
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
    assert a["id"].startswith("i-") and a["pinned"] is False and a["images"] == [] and (ctx["data"] / "work" / "ideas" / f"{a['id']}.json").exists()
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
    assert [p["file"].rsplit(".", 1)[1] for p in pics] == ["jpg", "png"] and all(p["file"].startswith("media/images/ideas/") for p in pics)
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
    # (code review 2026-12-08 #6) it went to Recently deleted, and restoring it puts it back in the idea (caption and all)
    it = next(x for x in ok("/api/bin", method="GET")["items"] if x["kind"] == "idea-picture" and x["meta"]["idea"] == b["id"])
    assert it["files"] == [pics[0]["file"]] and it["meta"]["picture"]["caption"] == "colour mood" and "colour mood" in it["name"], it
    ok("/api/bin/restore", {"ids": [it["id"]]})
    back = next(i for i in state()["ideas"] if i["id"] == b["id"])
    assert [x["id"] for x in back["images"]] == [pics[1]["id"], pics[0]["id"]] and back["images"][1]["caption"] == "colour mood" and (ctx["data"] / pics[0]["file"]).exists(), back["images"]
    b = ok(f"/api/ideas/{b['id']}/images/{pics[0]['id']}", method="DELETE")   # and off again, for what follows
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
    assert not left.exists() and not (ctx["data"] / "work" / "ideas" / f"{b['id']}.json").exists()
    st, _ = call("POST", f"/api/ideas/{b['id']}", {"title": "x"})
    assert st == 404
    ok(f"/api/ideas/{a['id']}", method="DELETE")


def t_settings_docs(ctx):
    c = ok("/api/settings", {"watch_folders": [str(ctx["extra_watch"]), " "], "accept_unknown_source": False, "ffmpeg_threads": 99})
    assert c["watch_folders"] == [str(ctx["extra_watch"])] and c["accept_unknown_source"] is False and c["ffmpeg_threads"] == 8
    ok("/api/settings", {"watch_folders": [], "accept_unknown_source": True, "ffmpeg_threads": 2})
    for kind, needle in (("human", "# Pixel Studios"), ("agents", "guide for AI agents"), ("instagram", "instagram_business_account")):
        d = ok(f"/api/docs/{kind}", method="GET")
        assert needle in d["text"] and d["name"].endswith(".md") and d["updated"]
    st, _ = call("GET", "/api/docs/secret")
    assert st == 404


def t_reels(ctx):
    v = ctx["videos"]
    # script only
    r = new_reel("cinematic-nature", "Leopard <dawn>", ("stalking on a ridge", "close-up"), script="Hook: they can't roar.", stage="script")
    assert r["phase"] == "script" and r["stage"] == "script" and r["script"] == "Hook: they can't roar."
    folder = ctx["data"] / "work" / "reels" / r["folder"]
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
    for cl in rr["clips"]:   # kept only as downloaded: no cropped copy; the crop is applied at Build
        assert cl["original"].startswith(f"downloads/kling/{r['folder']}/") and cl["file"] == "user-data/" + cl["original"]
        assert "cropped" not in cl and cl["width"] > 0 and cl["height"] > 0 and cl["duration"] > 0
    assert not (folder / "cropped").exists()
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
    # landscape: changing the project's shape is for its new videos; one already made keeps its shape (and isn't stale)
    p = ok("/api/projects", {"name": "Wide", "site": "pixverse"})
    old = new_reel(p["id"], "Wide one")
    import_and_wait(old, 0, v["tall"])
    built(old)
    pp = ok("/api/projects", {"id": p["id"], "format": "landscape", "prompt_suffix": "wide shot"})
    assert pp["videos_kept"] == 1 and pp["recropping"] is False
    ro = reel(old["id"])
    assert ro["format"] == "vertical" and ro["final_stale"] is False and ro["frozen"]["format"] == {"v": "vertical"}, ro
    assert "wide shot" not in ro["clips"][0]["full_prompt"]   # its prompts keep the style words it had
    assert built(old)["final_format"] == "vertical"
    w = new_reel(p["id"], "Wide two")   # a new video gets the new shape
    assert reel(w["id"])["format"] == "landscape" and "frozen" not in reel(w["id"]) and "wide shot" in reel(w["id"])["clips"][0]["full_prompt"]
    import_and_wait(w, 0, v["tall"])
    # a clip's own crop wins over the project's, and makes the build stale
    wc = reel(w["id"])["clips"][0]
    st, _ = call("POST", f"/api/reels/{w['id']}/clips/{wc['id']}", {"crop": {"top": 95}})
    assert st == 400
    assert ok(f"/api/reels/{w['id']}/clips/{wc['id']}", {"crop": {"top": 10, "bottom": 10, "left": 0, "right": 0}})["crop"]["top"] == 10
    assert "crop" not in ok(f"/api/reels/{w['id']}/clips/{wc['id']}", {"crop": None})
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
    assert not (ctx["data"] / "work" / "reels" / d["folder"]).exists() and not dl.exists() and not dl.parent.exists()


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
    # a clip and a project can carry a description (a note; never part of the prompt)
    d = ok(f"/api/reels/{k['id']}/clips/{kc['id']}", {"description": "hook shot"})
    assert d["description"] == "hook shot" and "hook shot" not in d["full_prompt"], d
    assert ok("/api/projects", {"id": "cinematic-nature", "description": "Wildlife facts"})["description"] == "Wildlife facts"
    # files keep their names: renaming the video or reordering its clips only changes the records
    ok(f"/api/reels/{k['id']}/clips", {"prompt": "second"})
    ok(f"/api/reels/{k['id']}", {"title": "K reel renamed"})
    k2 = reel(k["id"])
    ok(f"/api/reels/{k['id']}/order", {"clip_ids": [k2["clips"][1]["id"], kc["id"]]})
    moved = next(c for c in reel(k["id"])["clips"] if c["id"] == kc["id"])
    assert moved["original"] == kc["original"], moved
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
    scans_past(3)   # a download is taken after two scans see its size settle: three finished scans prove it wasn't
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


def scans_past(n, limit=60):
    """Wait until the download watcher has finished n more scans (code review 2026-12-02 #37)."""
    start = ok("/api/watcher", method="GET")["scans"]
    t0 = time.time()
    while ok("/api/watcher", method="GET")["scans"] < start + n:
        assert time.time() - t0 < limit, "the watcher stopped scanning"
        time.sleep(0.2)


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
    st, d = call("POST", "/api/accounts/instagram", {"name": "Page", "ig_user_id": "990001", "access_token": "IGTOKEN"})
    assert st == 400 and "Facebook Page" in d["error"] and "instagram_business_account" in d["error"], d
    st, d = call("POST", "/api/accounts/instagram", {"name": "Me", "ig_user_id": "990002", "access_token": "IGTOKEN"})
    assert st == 400 and "Facebook user" in d["error"], d
    # (2026-12-02 #31) an id is a number; an error that repeats the address never shows the token
    st, d = call("POST", "/api/accounts/instagram", {"name": "Odd", "ig_user_id": "12 34?x=1", "access_token": "IGTOKEN"})
    assert st == 400 and "is a number" in d["error"], d
    st, d = call("POST", "/api/accounts/instagram", {"name": "Echo", "ig_user_id": "990003", "access_token": "IGTOKEN"})
    assert st == 400 and "access_token=" in d["error"] and "IGTOKEN" not in d["error"], d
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
    pj = json.loads((ctx["data"] / "work" / "reels" / reel(vr)["folder"] / "publish" / "instagram" / f"{acc}.json").read_text())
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
    for gone in ("instagram.json", "youtube.json", "work/reels/old-one--aaaaaa/publish/instagram.json", "work/reels/old-one--aaaaaa/stats.json",
                 "work/reels/old-two--bbbbbb/publish/youtube.json"):
        assert not (d / gone).exists(), gone
    assert (d / "work" / "reels" / "old-one--aaaaaa" / "publish" / "instagram" / f"{ig}.json").exists()
    assert "post_status" not in json.loads((d / "work" / "reels" / "old-one--aaaaaa" / "reel.json").read_text())
    assert (d / "work" / "projects").exists() and not (d / "styles").exists() and not (d / "projects").exists()
    # the older flat user-data/ moved into folders, and the paths stored in its files with it (only real paths)
    for old in ("reels", "ideas", "images", "settings.json"):
        assert not (d / old).exists(), old
    idea = json.loads((d / "work" / "ideas" / "i-oldidea.json").read_text())
    assert idea["images"][0]["file"] == "media/images/ideas/old.jpg" and (d / idea["images"][0]["file"]).exists(), idea
    assert idea["mime"] == "audio/wav" and idea["kind_test"] == "audio" and idea["gone"] == "images/ideas/missing.jpg", idea
    assert (d / "versions" / "work" / "reels").exists() or not (d / "versions" / "reels").exists()
    # layout 3: folders and fields named as the screen names them; files keep their names, records point to them
    assert "story" not in r2 and r2["images"][0]["image"] == "work/reels/old-two--bbbbbb/images/hero.png" and (d / r2["images"][0]["image"]).exists(), r2
    c1 = r2["clips"][0]
    assert "image_refs" not in c1 and c1["images"] == {"thing_sizes": [120], "characters": ["s-aaa"]} and "pictures" not in c1 and "story_refs" not in c1, c1
    on_disk = json.loads((d / "work" / "reels" / "old-two--bbbbbb" / "clips" / "c-old1.json").read_text())
    assert "images" in on_disk and "pictures" not in on_disk, on_disk
    assert (d / "catalog" / "tags.json").exists() and not (d / "templates").exists() and (d / "connections" / "sites" / "old-pics.json").exists()
    assert next(x for x in s["sites"] if x["id"] == "old-pics")["kind"] == "images"
    assert json.loads((d / "connections" / "sites" / "old-pics.json").read_text())["kind"] == "images"
    assert json.loads((d / "settings" / "layout.json").read_text())["layout"] == 3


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
    folder = ctx["data"] / "work" / "reels" / r["folder"]
    title_on_disk = lambda: json.loads((folder / "reel.json").read_text())["title"]
    versions = ctx["data"] / "versions" / "work" / "reels" / r["folder"] / "reel.json"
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
    assert not (ctx["data"] / "work" / "reels" / gone["folder"]).exists()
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


def t_clipping(ctx):
    """Clipping sites and projects: the long video's link, the moment to cut, and the credit line."""
    sites = {x["id"]: x for x in state()["sites"]}
    assert sites["opusclip"]["kind"] == "clipping" and sites["kling"]["kind"] == "video"
    mine = ok("/api/sites", {"name": "My Clipper", "url": "https://clipper.example.com", "kind": "clipping"})
    assert mine["kind"] == "clipping" and mine["custom"]
    p = ok("/api/projects", {"name": "Space Moments", "topic": "NASA launches", "site": "opusclip", "format": "vertical", "folder": "Clipping",
                             "source_url": "https://www.nasa.gov/nasa-plus/", "credit": "Footage: NASA (public domain)", "clip_length": 40,
                             "caption_template": "{title}\n\n{credit}"})
    assert p["folder"] == "Clipping" and p["credit"].startswith("Footage") and p["clip_length"] == 40
    r = new_reel(p["id"], "Booster catch", ("about 12:30-13:05: the booster is caught",), source_url="https://example.org/long-video",
                 credit="Footage: NASA")
    assert r["kind"] == "clipping" and r["source_url"] == "https://example.org/long-video"
    fp = r["clips"][0]["full_prompt"]
    assert "Source video: https://example.org/long-video" in fp and "Moment to cut: about 12:30-13:05" in fp and "about 40 seconds" in fp, fp
    ok(f"/api/reels/{r['id']}", {"source_url": "https://example.org/other"})
    assert "https://example.org/other" in reel(r["id"])["clips"][0]["full_prompt"]
    # generation projects are unchanged
    g = new_reel("cinematic-nature", "Gen check", ("a fox",))
    assert g["kind"] == "generation" and "a fox" in g["clips"][0]["full_prompt"] and "Source video" not in g["clips"][0]["full_prompt"]
    for x in (r, g):
        ok(f"/api/reels/{x['id']}", method="DELETE")
    ok(f"/api/projects/{p['id']}", method="DELETE")
    ok(f"/api/sites/{mine['id']}", method="DELETE")


def t_layout(ctx):
    """The left menu's layout: project order, moving in and out of folders, empty folders, renaming."""
    a = ok("/api/projects", {"name": "Layout A", "topic": "t", "site": "kling"})
    b = ok("/api/projects", {"name": "Layout B", "topic": "t", "site": "kling", "folder": "Typed Folder"})
    assert "Typed Folder" in state()["folders"]          # a folder typed in Edit project is kept in the list
    ids = [p["id"] for p in state()["projects"]]
    rest = [i for i in ids if i not in (a["id"], b["id"])]
    lay = {"folders": ["Empty One", "Typed Folder"],
           "items": [{"id": b["id"], "folder": ""}, {"id": a["id"], "folder": "Typed Folder"}] + [{"id": i, "folder": ""} for i in rest]}
    ok("/api/projects/layout", lay)
    st = state()
    order = [p["id"] for p in st["projects"]]
    assert order[:2] == [b["id"], a["id"]], order
    by = {p["id"]: p for p in st["projects"]}
    assert by[b["id"]]["folder"] == "" and by[a["id"]]["folder"] == "Typed Folder"
    assert st["folders"][:2] == ["Empty One", "Typed Folder"], st["folders"]   # empty folders stay, in order
    # rename = send the projects with the new name; remove = leave it out
    lay["folders"] = ["Renamed"]
    lay["items"][1]["folder"] = "Renamed"
    ok("/api/projects/layout", lay)
    st = state()
    assert "Empty One" not in st["folders"] and "Typed Folder" not in st["folders"] and "Renamed" in st["folders"]
    assert next(p for p in st["projects"] if p["id"] == a["id"])["folder"] == "Renamed"
    st_, d = call("POST", "/api/projects/layout", {"folders": [], "items": [{"id": "nope", "folder": ""}]})
    assert st_ == 400
    st_, d = call("POST", "/api/projects/layout", {"folders": ["x" * 61], "items": []})
    assert st_ == 400
    for p in (a, b):
        ok(f"/api/projects/{p['id']}", method="DELETE")


def t_versions(ctx):
    """Extra crop versions: each clip and the finished video are also made in other shapes."""
    bad = [{"shape": "round"}, {"shape": "square", "top": 95}, {"shape": "square", "left": 50, "right": 45}, {"shape": "square", "name": "x" * 41}]
    for b in bad:
        st_, _ = call("POST", "/api/projects", {"name": "V bad", "topic": "t", "site": "kling", "crops": [b]})
        assert st_ == 400, b
    st_, _ = call("POST", "/api/projects", {"name": "V bad", "topic": "t", "site": "kling", "crops": [{"shape": "square"}] * 5})
    assert st_ == 400
    st_, _ = call("POST", "/api/projects", {"name": "V bad", "topic": "t", "site": "kling", "format": "square"})
    assert st_ == 400, "the project's own shape stays vertical or landscape"
    st_, _ = call("POST", "/api/projects", {"name": "V bad", "topic": "t", "site": "kling", "crops": [{"shape": "pin", "preset": "Bad Preset!"}]})
    assert st_ == 400
    pp = ok("/api/projects", {"name": "V presets", "topic": "t", "site": "kling",
                              "crops": [{"name": "", "shape": "pin", "preset": "pinterest-pin"}, {"name": "Old TV", "shape": "classic"}]})
    assert [(v["name"], v["shape"], v["preset"]) for v in pp["crops"]] == [("Tall 2:3", "pin", "pinterest-pin"), ("Old TV", "classic", "")], pp["crops"]
    ok(f"/api/projects/{pp['id']}", method="DELETE")
    # your own sizes: kept in settings; a version can be made at any even size
    for bad_size in ({"name": "x", "width": 1201, "height": 628}, {"name": "x", "width": 20, "height": 628}, {"name": "", "width": 1200, "height": 628}):
        st_, _ = call("POST", "/api/settings", {"custom_sizes": [bad_size]})
        assert st_ == 400, bad_size
    cfg = ok("/api/settings", {"custom_sizes": [{"name": "Banner", "width": 1600, "height": 400}]})
    assert cfg["custom_sizes"][0]["id"] and state()["config"]["custom_sizes"][0]["width"] == 1600
    st_, _ = call("POST", "/api/projects", {"name": "V bad", "topic": "t", "site": "kling", "crops": [{"shape": "custom", "width": 999, "height": 400}]})
    assert st_ == 400
    ok("/api/settings", {"custom_sizes": []})
    p = ok("/api/projects", {"name": "Versions", "topic": "t", "site": "kling", "format": "vertical",
                             "crop": {"top": 0, "bottom": 8, "left": 0, "right": 0, "lock": False},
                             "crops": [{"name": "", "shape": "square", "lock": True, "top": 21.9, "bottom": 21.9, "left": 0, "right": 0},
                                       {"name": "YouTube", "shape": "landscape", "lock": True, "top": 34.2, "bottom": 34.2}]})
    vs = p["crops"]
    assert [v["name"] for v in vs] == ["Square 1:1", "YouTube"] and all(v["id"] for v in vs) and vs[0]["lock"] is True
    r = new_reel(p["id"], "Version check", ("a", "b"))
    tall = make_video(ctx["data"].parent / "v-tall.mp4", 540, 960, secs=2)
    for i in (0, 1):
        c = import_and_wait(r, i, tall)
    b = built(r)
    fv = {v["id"]: v for v in b["final_versions"]}
    sq = ctx["data"] / fv[vs[0]["id"]]["file"].removeprefix("user-data/")
    assert probe(sq, "stream=width,height").splitlines()[0] == "1080,1080"
    assert set(fv) == {v["id"] for v in vs} and not b["versions_missing"], b["final_versions"]
    yt =ctx["data"] / fv[vs[1]["id"]]["file"].removeprefix("user-data/")
    check_spec(yt, 1920, 1080)
    st_, page_ = call("GET", "/" + fv[vs[0]["id"]]["file"])
    assert st_ == 200
    # a format added later is missing until the next build
    p2 = ok("/api/projects", {"id": p["id"], "crops": vs + [{"name": "Feed", "shape": "custom", "width": 1600, "height": 400, "preset": "c-s-abc"}]})
    assert p2["crops"][2]["width"] == 1600 and p2["crops"][2]["shape"] == "custom"
    new_id = p2["crops"][2]["id"]
    assert [v["id"] for v in p2["crops"][:2]] == [v["id"] for v in vs], "existing versions keep their ids"
    assert "Feed" not in reel(r["id"])["versions_missing"] and reel(r["id"])["final_stale"] is False   # the video already made keeps its formats
    first = r
    r = new_reel(p["id"], "Versions two")   # a new video gets the new format
    import_and_wait(r, 0, ctx["videos"]["tall"])
    b = built(r)
    feed = next(v for v in b["final_versions"] if v["id"] == new_id)
    check_spec(ctx["data"] / feed["file"].removeprefix("user-data/"), 1600, 400)   # a custom size is made at exactly that size
    # export: copies to user-data/exports/, never replacing an earlier one; a clip is cropped on the way out
    e1 = ok(f"/api/reels/{r['id']}/export", {"what": "final", "quiet": True})
    e2 = ok(f"/api/reels/{r['id']}/export", {"what": "final", "quiet": True})
    assert e1["file"].startswith("work/exports/") and e1["file"] != e2["file"] and (ctx["data"] / e2["file"]).exists(), (e1, e2)
    ev = ok(f"/api/reels/{r['id']}/export", {"what": new_id, "quiet": True})
    assert "Feed" in ev["name"]
    cid = reel(r["id"])["clips"][0]["id"]
    ec = ok(f"/api/reels/{r['id']}/export", {"what": "clip:" + cid, "quiet": True})
    check_spec(ctx["data"] / ec["file"], 1080, 1920)
    st_, _ = call("POST", f"/api/reels/{r['id']}/export", {"what": "nope", "quiet": True})
    assert st_ == 400
    # a faster copy (2026-12-01): shorter by the speed, sound too, same encoding, named with its speed; the video stays as built
    full = float(probe(ctx["data"] / e1["file"], "format=duration"))
    ef = ok(f"/api/reels/{r['id']}/export", {"what": "final", "speed": 2, "quiet": True})
    assert ef["name"].endswith("(2x).mp4"), ef
    check_spec(ctx["data"] / ef["file"], 1080, 1920)
    fast = float(probe(ctx["data"] / ef["file"], "format=duration"))
    assert abs(fast - full / 2) < 0.15, (full, fast)
    a_fast = float(probe(ctx["data"] / ef["file"], "stream=duration").splitlines()[1])
    assert abs(a_fast - full / 2) < 0.15, (full, a_fast)
    ec2 = ok(f"/api/reels/{r['id']}/export", {"what": "clip:" + cid, "speed": 1.5, "quiet": True})
    assert ec2["name"].endswith("(1.5x).mp4"), ec2
    check_spec(ctx["data"] / ec2["file"], 1080, 1920)
    assert abs(float(probe(ctx["data"] / ec2["file"], "format=duration")) - float(probe(ctx["data"] / ec["file"], "format=duration")) / 1.5) < 0.15
    ev2 = ok(f"/api/reels/{r['id']}/export", {"what": new_id, "speed": 3, "quiet": True})
    assert "Feed" in ev2["name"] and ev2["name"].endswith("(3x).mp4"), ev2
    assert abs(float(probe(ctx["data"] / reel(r["id"])["final"], "format=duration")) - full) < 0.05, "the video itself stays as built"
    # (2026-12-01) any speed 0.25–3, slower too: half speed is twice as long, its sound too (atempo in steps below 0.5)
    es = ok(f"/api/reels/{r['id']}/export", {"what": "final", "speed": 0.5, "quiet": True})
    assert es["name"].endswith("(0.5x).mp4"), es
    assert abs(float(probe(ctx["data"] / es["file"], "format=duration")) - full * 2) < 0.3, "half speed: twice as long"
    assert abs(float(probe(ctx["data"] / es["file"], "stream=duration").splitlines()[1]) - full * 2) < 0.3, "its sound too"
    assert ok(f"/api/reels/{r['id']}/export", {"what": "final", "speed": 1.35, "quiet": True})["name"].endswith("(1.35x).mp4")
    for bad in (0.2, 4, "2", True):
        assert call("POST", f"/api/reels/{r['id']}/export", {"what": "final", "speed": bad, "quiet": True})[0] == 400, bad
    assert not [x for x in (ctx["data"] / "work/exports").iterdir() if x.name.startswith(".")], "no half-made files left"
    # removing a format is for new videos too: one already made keeps its formats (and their files)
    ok("/api/projects", {"id": p["id"], "crops": []})
    b2 = built(r)
    assert {v["name"] for v in b2["final_versions"]} == {"Square 1:1", "YouTube", "Feed"} and sq.exists(), b2["final_versions"]
    # watermark areas per site: own areas win over the defaults; reset goes back
    st0 = {x["id"]: x for x in state()["sites"]}
    assert st0["kapwing"]["watermarks"] and not st0["kapwing"]["watermarks_own"]
    st_, _ = call("POST", "/api/sites/kapwing/watermarks", {"areas": [{"x": 90, "y": 0, "w": 20, "h": 5}]})
    assert st_ == 400
    ok("/api/sites/kapwing/watermarks", {"areas": [{"label": "logo", "x": 5, "y": 5, "w": 20, "h": 5}]})
    k = next(x for x in state()["sites"] if x["id"] == "kapwing")
    assert k["watermarks_own"] and k["watermarks"][0]["label"] == "logo" and (ctx["data"] / "connections" / "site-marks" / "kapwing.json").exists()
    ok("/api/sites/kapwing/watermarks", {"reset": True})
    assert not next(x for x in state()["sites"] if x["id"] == "kapwing")["watermarks_own"]
    ok(f"/api/reels/{r['id']}", method="DELETE")
    ok(f"/api/reels/{first['id']}", method="DELETE")
    ok(f"/api/projects/{p['id']}", method="DELETE")


def region(path, x, y, w, h):
    """The raw pixels of one area of a video's first frame (to tell whether something was stamped there)."""
    return subprocess.run(["ffmpeg", "-v", "error", "-ss", "0.5", "-i", str(path), "-frames:v", "1", "-vf", f"crop={w}:{h}:{x}:{y}",
                           "-f", "rawvideo", "-pix_fmt", "rgb24", "-"], capture_output=True, check=True).stdout


def t_brand(ctx):
    """Your own watermark (a picture or text) stamped at Build, per project, per video or per clip; one crop for a whole video."""
    st_, _ = call("POST", "/api/watermarks", {"name": "", "kind": "text"})
    assert st_ == 400
    st_, _ = call("POST", "/api/watermarks", {"name": "Handle", "kind": "text", "text": ""})
    assert st_ == 400
    tm = ok("/api/watermarks", {"name": "Handle", "kind": "text", "text": "@pixel.studios", "color": "#ff3366"})
    pm = ok("/api/watermarks", {"name": "Logo", "kind": "picture"})
    logo = ctx["data"].parent / "logo.png"
    subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", "color=c=red@0.9:s=200x100,format=rgba", "-frames:v", "1", str(logo)], check=True)
    st_, d = call("POST", f"/api/watermarks/{pm['id']}/image", raw=logo.read_bytes(), headers={"X-Filename": "logo.png"})
    assert st_ == 200 and d["image"].startswith("branding/watermarks/pictures/") and d["image"].endswith(".png"), d   # apart from the image catalog
    stt = state()
    marks = {w["id"]: w for w in stt["watermarks"]}
    assert set(marks) >= {tm["id"], pm["id"]} and marks[pm["id"]]["file"].startswith("user-data/branding/watermarks/pictures/")
    assert any(f["id"] == "arial-bold" for f in stt["watermark_fonts"])
    assert call("GET", "/" + marks[pm["id"]]["file"])[0] == 200   # the picture is shown in the studio
    # fonts, styles, a default place for every shape and its own place for one; folders
    for bad in ({"font": "nope"}, {"style": "glow"}, {"places": {"round": {"x": 1}}}, {"place": {"x": 150}}):
        st_, _ = call("POST", "/api/watermarks", {"id": tm["id"], **bad})
        assert st_ == 400, bad
    ok("/api/watermarks", {"id": tm["id"], "font": "impact", "style": "outline", "place": {"x": 50, "y": 10, "size": 5, "opacity": 100},
                           "places": {"landscape": {"x": 20, "y": 20, "size": 8, "opacity": 90}}})
    ok("/api/watermarks/folders", {"name": "Logos"})
    st_, _ = call("POST", "/api/watermarks/folders", {"name": "Logos"})
    assert st_ == 400
    ok("/api/watermarks", {"id": pm["id"], "folder": "Logos"})
    ok("/api/watermarks/folders", {"name": "Brand", "from": "Logos"})
    stt = state()
    assert stt["watermark_folders"] == ["Brand"] and next(w for w in stt["watermarks"] if w["id"] == pm["id"])["folder"] == "Brand"
    ok("/api/watermarks/folders/Brand", method="DELETE")
    assert next(w for w in state()["watermarks"] if w["id"] == pm["id"])["folder"] == ""
    st_, _ = call("POST", "/api/projects", {"name": "B bad", "topic": "t", "site": "kling", "brand": {"mark": "nope"}})
    assert st_ == 400
    st_, _ = call("POST", "/api/projects", {"name": "B bad", "topic": "t", "site": "kling", "brand": {"mark": pm["id"], "opacity": 150}})
    assert st_ == 400
    p = ok("/api/projects", {"name": "Branded", "topic": "t", "site": "kling", "format": "vertical",
                             "brand": {"mark": pm["id"], "x": 85, "y": 90, "size": 20, "opacity": 100}})
    r = new_reel(p["id"], "Brand check", ("a",))
    import_and_wait(r, 0, make_video(ctx["data"].parent / "b-tall.mp4", 540, 960, secs=2))
    b = built(r)
    final = ctx["data"] / b["final"]
    check_spec(final, 1080, 1920)
    stamped = region(final, 860, 1680, 60, 40)   # inside the logo (centre 85% / 90% of 1080x1920, 216 px wide)
    # the video's own watermark setting: none
    rr = ok(f"/api/reels/{r['id']}", {"brand": {"off": True}})
    assert rr["final_stale"] is True
    built(r)
    plain = region(final, 860, 1680, 60, 40)
    assert stamped != plain, "the picture watermark should change those pixels"
    # a clip's own (text) watermark wins over the video's
    cid = reel(r["id"])["clips"][0]["id"]
    st_, _ = call("POST", f"/api/reels/{r['id']}/clips/{cid}", {"brand": {"mark": "nope"}})
    assert st_ == 400
    ok(f"/api/reels/{r['id']}/clips/{cid}", {"brand": {"mark": tm["id"], "x": 50, "y": 50, "size": 6, "opacity": 100}})
    built(r)
    texted = region(final, 440, 920, 200, 80)
    ok(f"/api/reels/{r['id']}/clips/{cid}", {"brand": None})
    assert "brand" not in reel(r["id"])["clips"][0]
    built(r)
    assert texted != region(final, 440, 920, 200, 80), "the text watermark should show in the middle"
    # several watermarks on one video; one left without a place uses its own (the text's: top middle for this shape)
    st_, _ = call("POST", f"/api/reels/{r['id']}", {"brand": {"marks": [{"mark": pm["id"]}] * 7}})
    assert st_ == 400
    ok(f"/api/reels/{r['id']}", {"brand": {"marks": [{"mark": pm["id"], "x": 85, "y": 90, "size": 20, "opacity": 100}, {"mark": tm["id"]}]}})
    built(r)
    assert region(final, 860, 1680, 60, 40) != plain, "the picture should be there"
    top = region(final, 440, 150, 200, 80)
    ok(f"/api/reels/{r['id']}", {"brand": {"marks": [{"mark": pm["id"], "x": 85, "y": 90, "size": 20, "opacity": 100}]}})
    built(r)
    assert top != region(final, 440, 150, 200, 80), "the text should sit at its own place (top middle)"
    # a clip's own name
    st_, _ = call("POST", f"/api/reels/{r['id']}/clips/{cid}", {"name": "x" * 61})
    assert st_ == 400
    assert ok(f"/api/reels/{r['id']}/clips/{cid}", {"name": "  Hook shot "})["name"] == "Hook shot"
    # one crop for every clip of the video: wins over the project's, loses to a clip's own
    st_, _ = call("POST", f"/api/reels/{r['id']}", {"crop": {"top": 95}})
    assert st_ == 400
    assert ok(f"/api/reels/{r['id']}", {"crop": {"top": 10, "bottom": 10, "left": 0, "right": 0}})["crop"]["top"] == 10
    built(r)
    assert "crop" not in ok(f"/api/reels/{r['id']}", {"crop": None})
    # exporting a clip uses the same settings; a deleted watermark is simply left off
    ok(f"/api/reels/{r['id']}", {"brand": None})
    ec = ok(f"/api/reels/{r['id']}/export", {"what": "clip:" + cid, "quiet": True})
    check_spec(ctx["data"] / ec["file"], 1080, 1920)
    ok(f"/api/watermarks/{pm['id']}", method="DELETE")
    assert not (ctx["data"] / d["image"]).exists()
    built(r)
    ok(f"/api/watermarks/{tm['id']}", method="DELETE")
    ok(f"/api/reels/{r['id']}", method="DELETE")
    ok(f"/api/projects/{p['id']}", method="DELETE")


def reset_len(c):
    return c["duration"]


def t_editing(ctx):
    """Basic editing before joining: trim, speed, mute, leave out; sites' start/end marks trimmed off new clips by default."""
    p = ok("/api/projects", {"name": "Edit test", "topic": "t", "site": "capcut", "format": "vertical"})
    r = new_reel(p["id"], "Edit check", ("a", "b", "c"))
    src = make_video(ctx["data"].parent / "e-tall.mp4", 540, 960, secs=4)
    cs = [import_and_wait(r, i, src) for i in range(3)]
    # CapCut puts an end card on its videos: its default end trim (2 s) is set on new clips
    assert cs[0]["edit"]["start"] == 0 and abs(cs[0]["edit"]["end"] - 2.0) < 0.15 and cs[0]["edit"]["from_site"], cs[0].get("edit")
    for bad in ({"speed": 3}, {"start": -1}, {"start": 2, "end": 2.1}, {"end": "x"}):
        st_, _ = call("POST", f"/api/reels/{r['id']}/clips/{cs[0]['id']}", {"edit": bad})
        assert st_ == 400, bad
    ok(f"/api/reels/{r['id']}/clips/{cs[0]['id']}", {"edit": {"start": 0.5, "end": 3.5, "speed": 2}})   # 3 s at double speed = 1.5 s
    ok(f"/api/reels/{r['id']}/clips/{cs[1]['id']}", {"edit": {"start": 0, "end": 0, "mute": True}})      # whole clip, no sound = 4 s
    ok(f"/api/reels/{r['id']}/clips/{cs[2]['id']}", {"edit": {"skip": True}})                            # left out
    b = built(r)
    assert 5.2 < b["final_duration"] < 5.9, b["final_duration"]
    check_spec(ctx["data"] / b["final"], 1080, 1920)
    for c in cs:
        ok(f"/api/reels/{r['id']}/clips/{c['id']}", {"edit": {"skip": True}})
    st_, d = call("POST", f"/api/reels/{r['id']}/build")
    assert st_ == 400 and "left out" in d["error"]
    reset = ok(f"/api/reels/{r['id']}/clips/{cs[0]['id']}", {"edit": None})["edit"]   # no edit = the whole clip, its end saved
    assert reset["start"] == 0 and abs(reset["end"] - reset_len(cs[0])) < 0.01, reset
    # a site's start/end marks are set in Connections (with its watermark areas)
    ok("/api/sites/kling/watermarks", {"trim_start": 1.5, "trim_end": 0})
    k = next(x for x in state()["sites"] if x["id"] == "kling")
    assert k["trim_start"] == 1.5 and k["trim_end"] == 0 and k["trim_own"] and k["watermarks"], k
    st_, _ = call("POST", "/api/sites/kling/watermarks", {"trim_start": 40})
    assert st_ == 400
    ok("/api/sites/kling/watermarks", {"reset": True})
    assert next(x for x in state()["sites"] if x["id"] == "kling")["trim_start"] == 0
    ok(f"/api/reels/{r['id']}", method="DELETE")
    ok(f"/api/projects/{p['id']}", method="DELETE")


def t_schedule(ctx):
    """Scheduled posting (the studio posts at the time; YouTube's own publishAt), thumbnails, and the caption library."""
    from datetime import datetime, timedelta, timezone
    at = lambda secs: (datetime.now(timezone.utc) + timedelta(seconds=secs)).isoformat(timespec="seconds")
    # the library
    st_, _ = call("POST", "/api/library", {"kind": "hashtags", "name": "", "text": "#a"})
    assert st_ == 400
    h = ok("/api/library", {"kind": "hashtags", "name": "Nature tags", "text": "#nature #wildlife"})
    c = ok("/api/library", {"kind": "caption", "name": "Follow line", "text": "Follow for more!"})
    assert {x["id"] for x in state()["library"]} >= {h["id"], c["id"]}
    assert ok("/api/library", {"id": h["id"], "text": "#nature #wild"})["text"] == "#nature #wild"
    ok(f"/api/library/{c['id']}", method="DELETE")
    assert c["id"] not in {x["id"] for x in state()["library"]}
    acc = ctx.get("yt_main")
    if not acc:
        return
    p = ok("/api/projects", {"name": "Sched", "topic": "t", "site": "kling", "format": "vertical"})
    link(p["id"], youtube=[acc])
    r = new_reel(p["id"], "Scheduled one", ("a",))
    import_and_wait(r, 0, make_video(ctx["data"].parent / "s-tall.mp4", 540, 960, secs=2))
    built(r)
    # thumbnails: a frame, a project template with the title written over it
    st_, _ = call("POST", f"/api/reels/{r['id']}/thumbnail", {"frame": 0.5})
    t1 = reel(r["id"])["thumb"]
    assert st_ == 200 and t1["kind"] == "frame" and (ctx["data"] / t1["file"]).exists() and t1["file"].startswith("media/images/thumbs/")
    st_, _ = call("POST", f"/api/reels/{r['id']}/thumbnail", {"project": True})
    assert st_ == 400   # no template yet
    tpl = ctx["data"].parent / "tpl.png"
    subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", "color=c=navy:s=1600x900", "-frames:v", "1", str(tpl)], check=True)
    st_, pp = call("POST", f"/api/projects/{p['id']}/thumbnail", raw=tpl.read_bytes(), headers={"X-Filename": "tpl.png"})
    assert st_ == 200 and pp["yt_thumb"]["image"] and pp["yt_thumb"]["auto"] is True
    ok("/api/projects", {"id": p["id"], "yt_thumb_style": {"color": "#ffcc00", "place": "top"}})
    assert call("POST", f"/api/reels/{r['id']}/thumbnail", {"project": True})[0] == 400   # this video was made before the template: it keeps none
    r_new = new_reel(p["id"], "Thumb later")
    ok(f"/api/reels/{r_new['id']}/thumbnail", {"project": True})
    t2 = reel(r_new["id"])["thumb"]
    assert t2["kind"] == "project" and image_size(ctx["data"] / t2["file"]) == (1280, 720)
    ok(f"/api/reels/{r_new['id']}", method="DELETE")
    # thumbnails: one setting decides (thumb_mode); the old "use it for every video" box (yt_thumb.auto) follows it.
    # An old client turning the box off while on the template means "none"; choosing the template again turns it back on.
    pp = ok("/api/projects", {"id": p["id"], "yt_thumb_style": {"color": "#ffcc00", "place": "top", "auto": False}})
    assert pp["thumb_mode"] == "none" and pp["yt_thumb"]["auto"] is False, pp
    pp = ok("/api/projects", {"id": p["id"], "thumb_mode": "template"})
    assert pp["thumb_mode"] == "template" and pp["yt_thumb"]["auto"] is True, pp
    pp = ok("/api/projects", {"id": p["id"], "thumb_mode": "pool"})
    assert pp["thumb_mode"] == "pool" and pp["yt_thumb"]["auto"] is False, pp
    pp = ok("/api/projects", {"id": p["id"], "yt_thumb_style": {"color": "#ffcc00", "place": "top"}})   # Edit project now sends no box: the mode stays
    assert pp["thumb_mode"] == "pool" and pp["yt_thumb"]["auto"] is False, pp
    pp = ok("/api/projects", {"id": p["id"], "thumb_mode": "template"})
    assert pp["thumb_mode"] == "template" and pp["yt_thumb"]["auto"] is True and pp["yt_thumb"]["image"], pp
    # schedule: bad times refused; the studio posts it when it's due
    for bad in ({"at": "tomorrow"}, {"at": at(-60)}, {"at": at(60), "mode": "youtube-ish"}):
        st_, _ = call("POST", f"/api/reels/{r['id']}/publish/youtube/{acc}/schedule", bad)
        assert st_ == 400, bad
    ok(f"/api/reels/{r['id']}/publish/youtube/{acc}/schedule", {"at": at(30)})
    assert reel(r["id"])["publish"]["youtube"][acc]["state"] == "scheduled"
    ok(f"/api/reels/{r['id']}/publish/youtube/{acc}/schedule", {"cancel": True})
    assert reel(r["id"])["publish"]["youtube"][acc]["state"] == "ready"
    ok(f"/api/reels/{r['id']}/publish/youtube/{acc}/schedule", {"at": at(3)})
    x = posted(r["id"], "youtube", acc)
    assert x["state"] == "posted" and not x.get("schedule"), x
    assert any(e[0] == "yt thumb" and e[1] == x["video_id"] and e[2] == "image/jpeg" and e[3] > 1000 for e in Mock.log), "thumbnail sent"
    # YouTube's own scheduling: uploaded now, private, public at that time
    r2 = new_reel(p["id"], "On YouTube later", ("a",))
    import_and_wait(r2, 0, make_video(ctx["data"].parent / "s2.mp4", 540, 960, secs=2))
    built(r2)
    when = at(3600)
    ok(f"/api/reels/{r2['id']}/publish/youtube/{acc}/schedule", {"at": when, "mode": "youtube"})
    y = posted(r2["id"], "youtube", acc)
    assert y["state"] == "posted" and Mock.yt["meta"]["status"]["privacyStatus"] == "private" and Mock.yt["meta"]["status"]["publishAt"].startswith(when[:16]), Mock.yt["meta"]
    st_, d = call("POST", f"/api/reels/{r2['id']}/publish/youtube/{acc}/schedule", {"cancel": True})
    assert st_ == 400 and "YouTube Studio" in d["error"]
    ok(f"/api/projects/{p['id']}/thumbnail", method="DELETE")


def t_media(ctx):
    """Connections → Captions, Audio and Images; audio mixed in at Build; a captioned version posted instead; clip lengths saved."""
    kinds = {}
    for x in state()["sites"]:
        kinds[x["kind"]] = kinds.get(x["kind"], 0) + 1
    assert kinds.get("captions", 0) >= 5 and kinds.get("audio", 0) >= 5 and kinds.get("images", 0) >= 5 and kinds.get("scoring", 0) >= 5, kinds
    assert set(kinds) <= {"video", "clipping", "captions", "audio", "images", "scoring", "background-removal", "render"} and kinds.get("background-removal", 0) >= 10 and kinds.get("render", 0) >= 10, kinds   # named as on screen; renderers apart (2026-11-30)
    cap_site = next(x["id"] for x in state()["sites"] if x["kind"] == "captions")
    st_, d = call("POST", "/api/projects", {"name": "On a caption site", "topic": "t", "site": cap_site})
    assert st_ == 400 and "finished video" in d["error"]
    assert ok("/api/sites", {"name": "My Voice Site", "url": "https://voice.example.com", "kind": "audio"})["kind"] == "audio"
    # audio: upload, mixed in at Build (the video keeps its length)
    tone = ctx["data"].parent / "tone.mp3"
    subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", "sine=f=440:duration=1.5", str(tone)], check=True)
    st_, a = call("POST", "/api/audio/upload?kind=music&name=Beep", raw=tone.read_bytes(), headers={"X-Filename": "tone.mp3"})
    assert st_ == 200 and a["kind"] == "music" and 1.3 < a["duration"] < 1.7 and a["url"].startswith("user-data/media/audio/files/"), a
    st_, _ = call("GET", "/" + a["url"])
    assert st_ == 200
    st_, _ = call("POST", "/api/audio/upload", raw=b"x", headers={"X-Filename": "notes.txt"})
    assert st_ == 400
    p = ok("/api/projects", {"name": "Media", "topic": "t", "site": "kling", "format": "vertical"})
    r = new_reel(p["id"], "Media check", ("a",))
    c = import_and_wait(r, 0, make_video(ctx["data"].parent / "m-tall.mp4", 540, 960, secs=3, audio=False))
    # the clip's length is saved, and its end defaults to it
    assert c["duration"] > 2.9 and abs(c["edit"]["end"] - c["duration"]) < 0.01 and c["edit"]["start"] == 0, c
    # a clip made again (or downloaded again) at another length: an end that was the old whole length follows the new
    # one; a trim the owner chose stays
    r2 = new_reel(p["id"], "Made again", ("a",))
    c2 = import_and_wait(r2, 0, make_video(ctx["data"].parent / "m-short.mp4", 540, 960, secs=2, audio=False))
    cid2 = c2["id"]
    clip2 = lambda: next(x for x in reel(r2["id"])["clips"] if x["id"] == cid2)
    ok(f"/api/reels/{r2['id']}/clips/{cid2}/import", {"path": str(make_video(ctx["data"].parent / "m-long.mp4", 540, 960, secs=4, audio=False))})
    wait(lambda: clip2()["status"] == "ready" and clip2()["duration"] > 3.5, "the longer video")
    assert abs(clip2()["edit"]["end"] - clip2()["duration"]) < 0.01, clip2()["edit"]
    ok(f"/api/reels/{r2['id']}/clips/{cid2}", {"edit": {"start": 0, "end": 1.5}})
    ok(f"/api/reels/{r2['id']}/clips/{cid2}/import", {"path": str(ctx["data"].parent / "m-short.mp4")})
    wait(lambda: clip2()["status"] == "ready" and clip2()["duration"] < 2.5, "the shorter video")
    assert clip2()["edit"]["end"] == 1.5, clip2()["edit"]
    ok(f"/api/reels/{r2['id']}", method="DELETE")
    st_, _ = call("POST", f"/api/reels/{r['id']}", {"audio": {"tracks": [{"id": "nope"}]}})
    assert st_ == 400
    ok(f"/api/reels/{r['id']}", {"audio": {"clip_volume": 50, "tracks": [{"id": a["id"], "volume": 80, "start": 0.5, "offset": 0, "loop": True}]}})
    b = built(r)
    pg = ok(f"/api/reels/{r['id']}/progress", method="GET")   # Compile's progress: every step done
    assert pg["state"] == "done" and pg["percent"] == 100 and pg["steps"][0]["state"] == "done" and pg["steps"][-1]["state"] == "done", pg
    final = ctx["data"] / b["final"]
    assert 2.9 < b["final_duration"] < 3.2, b["final_duration"]
    check_spec(final, 1080, 1920)
    loud = subprocess.run(["ffmpeg", "-v", "info", "-i", str(final), "-af", "volumedetect", "-f", "null", "-"], capture_output=True, text=True).stderr
    mean = float(re.search(r"mean_volume: (-?[\d.]+) dB", loud).group(1))
    assert mean > -40, f"the music should be heard (mean {mean} dB)"
    # images: upload, thumbnail from it, keep a thumbnail
    pic = ctx["data"].parent / "pic.png"
    subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", "color=c=green:s=1600x900", "-frames:v", "1", str(pic)], check=True)
    st_, im = call("POST", "/api/images/upload?name=Green", raw=pic.read_bytes(), headers={"X-Filename": "pic.png"})
    assert st_ == 200 and im["file"].startswith("media/images/library/") and im["name"] == "Green", im
    ok(f"/api/reels/{r['id']}/thumbnail", {"image": im["id"]})
    t = reel(r["id"])["thumb"]
    assert t["kind"] == "image" and (ctx["data"] / t["file"]).exists() and t["file"] != im["file"]
    kept = ok(f"/api/reels/{r['id']}/thumbnail/keep")
    assert kept["source"] == "thumbnail" and kept["id"] in {x["id"] for x in state()["images"]}
    pp = ok(f"/api/projects/{p['id']}/thumbnail-from", {"image": im["id"]})
    assert pp["yt_thumb"]["image"].startswith("media/images/thumbs/")
    # captions: wait for it from a caption site, or add the file; it's posted instead until the video is rebuilt
    st_, _ = call("POST", f"/api/reels/{r['id']}/captions", {"site": "kling"})
    assert st_ == 400
    w = ok(f"/api/reels/{r['id']}/captions", {"site": cap_site})
    assert w["captioned"]["status"] == "waiting"
    capfile = make_video(ctx["data"].parent / "captioned.mp4", 1080, 1920, secs=3)
    st_, d = call("POST", f"/api/reels/{r['id']}/captions/upload", raw=capfile.read_bytes(), headers={"X-Filename": "captioned.mp4"})
    assert st_ == 200 and d["captioned"]["status"] == "ready" and d["captioned"]["use"] is True and d["captioned"]["file"].startswith("work/reels/"), d["captioned"]
    ok(f"/api/reels/{r['id']}/captions", {"use": False})
    assert reel(r["id"])["captioned"]["use"] is False
    ok(f"/api/reels/{r['id']}/captions", {"use": True})
    built(r)
    assert reel(r["id"])["captioned"]["stale"] is True, "a rebuild makes the captioned version out of date"
    capped = ctx["data"] / reel(r["id"])["captioned"]["file"]
    ok(f"/api/reels/{r['id']}/captions", method="DELETE")
    assert not capped.exists() and "captioned" not in reel(r["id"])
    # cleaning up
    for x in state()["images"]:
        if x["id"] in (im["id"], kept["id"]):
            ok(f"/api/images/{x['id']}", method="DELETE")
    assert call("DELETE", f"/api/audio/{a['id']}")[0] == 400, "a sound a video uses can't be deleted (code review #10)"
    ok(f"/api/reels/{r['id']}", method="DELETE")
    ok(f"/api/audio/{a['id']}", method="DELETE")
    ok(f"/api/projects/{p['id']}", method="DELETE")


def t_defaults(ctx):
    """A project's defaults: trims, sound (with tracks given out in turn), caption site and thumbnails, inherited by its videos."""
    mk = lambda name, f: (subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", f"sine=f={f}:duration=2", str(ctx["data"].parent / name)], check=True),
                          ok_raw(f"/api/audio/upload?kind=music&name={name}", ctx["data"].parent / name))[1]
    a1, a2 = mk("one.mp3", 300), mk("two.mp3", 500)
    pic = ctx["data"].parent / "dp.png"
    subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", "color=c=red:s=640x360", "-frames:v", "1", str(pic)], check=True)
    im = ok_raw("/api/images/upload?name=Red", pic)
    cap = next(x["id"] for x in state()["sites"] if x["kind"] == "captions")
    for bad in ({"audio": {"mode": "loud"}}, {"audio": {"pool": ["nope"]}}, {"caption_site": "kling"}, {"thumb_mode": "x"}, {"trim": {"start": 20}}, {"thumb_pool": ["nope"]}):
        st_, _ = call("POST", "/api/projects", {"name": "D bad", "topic": "t", "site": "kling", **bad})
        assert st_ == 400, bad
    p = ok("/api/projects", {"name": "Defaults", "topic": "t", "site": "kling", "format": "vertical", "trim": {"start": 0.5, "end": 1},
                             "audio": {"mode": "music", "pool": [a1["id"], a2["id"]], "volume": 80, "fade_in": 0.5, "fade_out": 0.5, "loop": True},
                             "caption_site": cap, "thumb_mode": "pool", "thumb_pool": [im["id"]]})
    rs = [new_reel(p["id"], f"D{i}", ("a",)) for i in range(3)]
    picks = [reel(r["id"]).get("audio_pick") for r in rs]
    assert picks == [a1["id"], a2["id"], a1["id"]], picks   # round robin
    assert all(reel(r["id"]).get("thumb_pick") == im["id"] for r in rs)
    eff = reel(rs[1]["id"])["audio_effective"]
    assert eff["tracks"][0]["id"] == a2["id"] and eff["tracks"][0]["volume"] == 80 and eff["from_project"], eff
    # a clip arriving: the project's trims, and muted because the project uses music instead
    c = import_and_wait(rs[0], 0, make_video(ctx["data"].parent / "d.mp4", 540, 960, secs=4))
    assert c["edit"]["start"] == 0.5 and abs(c["edit"]["end"] - (c["duration"] - 1)) < 0.05 and c["edit"]["mute"] is True, c["edit"]
    b = built(rs[0])
    assert 2.3 < b["final_duration"] < 2.7, b["final_duration"]
    # a video's own sound wins; sounds have an end time and fades
    st_, _ = call("POST", f"/api/reels/{rs[0]['id']}", {"audio": {"tracks": [{"id": a1["id"], "start": 1, "end": 0.5}]}})
    assert st_ == 400
    ok(f"/api/reels/{rs[0]['id']}", {"audio": {"clip_volume": 100, "tracks": [{"id": a1["id"], "volume": 100, "start": 0.2, "end": 1.5, "fade_in": 0.3, "fade_out": 0.3},
                                                                        {"id": a2["id"], "volume": 50, "start": 1, "loop": True}]}})
    assert reel(rs[0]["id"])["audio_effective"]["tracks"][0]["end"] == 1.5
    b = built(rs[0])
    check_spec(ctx["data"] / b["final"], 1080, 1920)
    ok(f"/api/reels/{rs[0]['id']}", {"audio": None})
    assert reel(rs[0]["id"])["audio_effective"]["from_project"]
    for r in rs:
        ok(f"/api/reels/{r['id']}", method="DELETE")
    ok(f"/api/projects/{p['id']}", method="DELETE")
    for x in (a1, a2):
        ok(f"/api/audio/{x['id']}", method="DELETE")
    ok(f"/api/images/{im['id']}", method="DELETE")


def ok_raw(path, f):
    st_, d = call("POST", path, raw=f.read_bytes(), headers={"X-Filename": f.name})
    assert st_ == 200, (path, d)
    return d


def t_cuts(ctx):
    """Cutting parts out of the middle of a clip, and sites' timed marks (several ranges) set on new clips."""
    for bad in ([{"from": 1, "to": 0.5}], [{"from": 0, "to": 1, "end": True}], [{"from": -1, "to": 1}]):
        st_, _ = call("POST", "/api/sites/kling/watermarks", {"times": bad})
        assert st_ == 400, bad
    # Kling, for this test: a logo for the first 0.5 s, a flash at 1.5–2 s, and an end card in the last 1 s
    ok("/api/sites/kling/watermarks", {"times": [{"from": 0, "to": 0.5}, {"from": 1.5, "to": 2}, {"from": 1, "to": 0, "end": True}]})
    k = next(x for x in state()["sites"] if x["id"] == "kling")
    assert len(k["times"]) == 3 and k["trim_start"] == 0.5 and k["trim_end"] == 1, k
    p = ok("/api/projects", {"name": "Cuts", "topic": "t", "site": "kling", "format": "vertical"})
    assert len(p["times"]) == 3, p.get("times")
    r = new_reel(p["id"], "Cut check", ("a", "b"))
    c = import_and_wait(r, 0, make_video(ctx["data"].parent / "c4.mp4", 540, 960, secs=4))
    e = c["edit"]
    assert e["start"] == 0.5 and abs(e["end"] - 3.0) < 0.05 and e["cuts"] == [{"from": 1.5, "to": 2.0}], e   # 0.5–3.0 without 1.5–2.0 = 2 s
    st_, _ = call("POST", f"/api/reels/{r['id']}/clips/{c['id']}", {"edit": {"start": 0, "end": 4, "cuts": [{"from": 2, "to": 1}]}})
    assert st_ == 400
    c2 = import_and_wait(r, 1, make_video(ctx["data"].parent / "c4b.mp4", 540, 960, secs=4))
    ok(f"/api/reels/{r['id']}/clips/{c2['id']}", {"edit": {"start": 0, "end": 4, "cuts": [{"from": 1, "to": 2}, {"from": 3, "to": 3.5}]}})   # 4 − 1 − 0.5 = 2.5 s
    b = built(r)
    assert 4.3 < b["final_duration"] < 4.8, b["final_duration"]   # 2 + 2.5 s
    check_spec(ctx["data"] / b["final"], 1080, 1920)
    # a project's own timed marks win over its site's
    ok("/api/projects", {"id": p["id"], "times": [{"from": 0, "to": 1}]})
    c3 = new_reel(p["id"], "Own marks", ("a",))
    e3 = import_and_wait(c3, 0, make_video(ctx["data"].parent / "c4c.mp4", 540, 960, secs=4))["edit"]
    assert e3["start"] == 1 and abs(e3["end"] - 4) < 0.05 and not e3.get("cuts"), e3
    ok("/api/sites/kling/watermarks", {"reset": True})
    for x in (r, c3):
        ok(f"/api/reels/{x['id']}", method="DELETE")
    ok(f"/api/projects/{p['id']}", method="DELETE")


def t_limits(ctx):
    """Site limits (defaults, the owner's own), usage counted from what arrives, and site icons (logos kept with the app)."""
    k = next(x for x in state()["sites"] if x["id"] == "kling")
    assert k["limit"]["count"] == 6 and k["limit"]["per"] == "day" and not k["limit_own"] and k["icon"] == "/site-logos/kling.png", k
    assert call("GET", "/site-logos/kling.png")[0] == 200
    for bad in ({"count": -1, "per": "day"}, {"count": 2, "per": "year"}, {"count": 1.5, "per": "day"}):
        assert call("POST", "/api/sites/kling/limit", bad)[0] == 400, bad
    d = ok("/api/sites/kling/limit", {"count": 2, "per": "hour"})
    assert d["limit"] == {"count": 2, "per": "hour"}
    u0 = d["used"]   # earlier tests may have downloaded from Kling this hour
    assert ok("/api/sites/kling/usage", {"add": 1})["used"] == u0 + 1
    assert call("POST", "/api/sites/kling/usage", {"add": 5})[0] == 400
    k = next(x for x in state()["sites"] if x["id"] == "kling")
    assert k["used"] == u0 + 1 and k["limit_own"]
    # a clip arriving from the site counts too
    p = ok("/api/projects", {"name": "Lim", "topic": "t", "site": "kling", "format": "vertical"})
    r = new_reel(p["id"], "Lim", ("a",))
    ok(f"/api/reels/{r['id']}/clips/{r['clips'][0]['id']}/await")
    time.sleep(1.1)
    f = ctx["data"] / "downloads" / "lim_kling.mp4"
    shutil.copy(make_video(ctx["data"].parent / "lim.mp4", 540, 960, secs=1), f)
    tag(f, "blob:https://app.klingai.com/x")
    wait(lambda: reel(r["id"])["clips"][0]["status"] == "ready", "kling pick-up")
    assert next(x for x in state()["sites"] if x["id"] == "kling")["used"] == u0 + 2
    ok("/api/sites/kling/usage", {"add": -1})
    ok("/api/sites/kling/limit", {"reset": True})
    assert next(x for x in state()["sites"] if x["id"] == "kling")["limit"]["count"] == 6
    # the owner's own icon, then back to the logo
    pic = ctx["data"].parent / "icon.png"
    subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", "color=c=blue:s=64x64", "-frames:v", "1", str(pic)], check=True)
    st_, d = call("POST", "/api/sites/kling/icon", raw=pic.read_bytes(), headers={"X-Filename": "icon.png"})
    assert st_ == 200 and d["icon"].startswith("/user-data/connections/site-icons/"), d
    assert call("GET", d["icon"])[0] == 200
    ok("/api/sites/kling/icon", method="DELETE")
    assert next(x for x in state()["sites"] if x["id"] == "kling")["icon"] == "/site-logos/kling.png"
    ok(f"/api/reels/{r['id']}", method="DELETE")
    ok(f"/api/projects/{p['id']}", method="DELETE")


def t_story(ctx):
    """A story video's characters and places: pictures uploaded or picked up from an image site, and added to prompts;
    a watermark made on an image site (white made see-through)."""
    p = ok("/api/projects", {"name": "Story", "topic": "t", "site": "kling", "format": "vertical", "prompt_suffix": "anime style"})
    r = new_reel(p["id"], "Tale", ("she walks in", "she sits"))
    assert call("POST", f"/api/reels/{r['id']}/images", {"kind": "hero", "name": "Mira"})[0] == 400
    assert call("POST", f"/api/reels/{r['id']}/images", {"kind": "character", "name": ""})[0] == 400
    mira = ok(f"/api/reels/{r['id']}/images", {"kind": "character", "name": "Mira", "notes": "red scarf, short black hair"})
    harbour = ok(f"/api/reels/{r['id']}/images", {"kind": "place", "name": "The harbour"})
    cid = r["clips"][0]["id"]
    assert call("POST", f"/api/reels/{r['id']}/clips/{cid}", {"image_refs": ["nope"]})[0] == 400
    c = ok(f"/api/reels/{r['id']}/clips/{cid}", {"image_refs": [mira["id"], harbour["id"]]})
    assert "Keep these consistent: The harbour (place); Mira (character): red scarf, short black hair" in c["full_prompt"], c["full_prompt"]
    assert "image_refs" not in c and c["images"]["place"] == harbour["id"] and c["images"]["characters"] == [mira["id"]], c   # ticks become its Images
    # an uploaded picture
    pic = ctx["data"].parent / "mira.png"
    subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", "color=c=red:s=120x160", "-frames:v", "1", str(pic)], check=True)
    st_, d = call("POST", f"/api/reels/{r['id']}/images/{mira['id']}/image", raw=pic.read_bytes(), headers={"X-Filename": "mira.png"})
    assert st_ == 200 and d["file"].startswith("user-data/work/reels/") and "/images/" in d["file"] and "/story/" not in d["file"], d
    assert call("GET", "/" + d["file"])[0] == 200
    # a picture made on an image site: the next picture downloaded from it
    assert call("POST", f"/api/reels/{r['id']}/images/{harbour['id']}/await", {"site": "kling"})[0] == 400   # not an image site
    w = ok(f"/api/reels/{r['id']}/images/{harbour['id']}/await", {"site": "ideogram"})
    assert "Establishing shot" in w["prompt"] and "anime style" in w["prompt"], w
    time.sleep(1.1)
    f = ctx["data"] / "downloads" / "harbour.png"
    shutil.copy(pic, f)
    tag(f, "https://ideogram.ai/api/images/x.png", "https://ideogram.ai/g/abc")
    wait(lambda: next(x for x in reel(r["id"])["images"] if x["id"] == harbour["id"]).get("image"), "story picture pick-up")
    h = next(x for x in reel(r["id"])["images"] if x["id"] == harbour["id"])
    assert "waiting" not in h and not f.exists(), h
    assert next(x for x in state()["sites"] if x["id"] == "ideogram")["used"] >= 1
    # a watermark made on an image site, white made see-through
    wm = ok("/api/watermarks", {"name": "Made", "kind": "picture"})
    ok(f"/api/watermarks/{wm['id']}/await", {"site": "ideogram", "see_through": True})
    time.sleep(1.1)
    logo = ctx["data"].parent / "wlogo.png"
    subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", "color=c=white:s=100x100", "-vf", "drawbox=x=30:y=30:w=40:h=40:color=red:t=fill", "-frames:v", "1", str(logo)], check=True)
    f2 = ctx["data"] / "downloads" / "logo.png"
    shutil.copy(logo, f2)
    tag(f2, "https://ideogram.ai/api/images/y.png")
    wait(lambda: next(x for x in state()["watermarks"] if x["id"] == wm["id"]).get("image"), "watermark picture pick-up")
    m = next(x for x in state()["watermarks"] if x["id"] == wm["id"])
    corner = subprocess.run(["ffmpeg", "-v", "error", "-i", str(ctx["data"] / m["image"]), "-vf", "crop=4:4:0:0,format=rgba", "-f", "rawvideo", "-"], capture_output=True).stdout
    assert corner[3] < 40, "white should be see-through"
    # removing an item takes it off the clips
    ok(f"/api/reels/{r['id']}/images/{harbour['id']}", method="DELETE")
    assert "place" not in reel(r["id"])["clips"][0]["images"] and reel(r["id"])["clips"][0]["images"]["characters"] == [mira["id"]]
    ok(f"/api/watermarks/{wm['id']}", method="DELETE")
    ok(f"/api/reels/{r['id']}", method="DELETE")
    ok(f"/api/projects/{p['id']}", method="DELETE")


def t_inbox(ctx):
    """Script inbox: agents hand in scripts (file or API); the owner edits, makes a video or sets it aside."""
    inbox = ctx["data"] / "work" / "agent-scripts"
    inbox.mkdir(exist_ok=True)
    # an agent writes a file directly
    (inbox / "leopard.json").write_text(json.dumps({
        "title": "Snow leopards can't roar", "project": "cinematic-nature", "script": "Hook: no roar.",
        "prompts": ["leopard on a ridge", "  ", "close-up of its eyes"], "caption": "No roar! #wildlife",
        "youtube_title": "Why snow leopards can't roar", "youtube_tags": ["snow leopard", "facts"],
        "notes": "Source: snowleopard.org", "by": "Test agent", "evil": "<script>"}))
    (inbox / "broken.json").write_text("{not json")
    # nothing watches the folder (2026-12-03, Ayan): the page's Refresh button looks, and the count follows it
    rev = outline()["rev"]
    time.sleep(4.5)
    assert outline()["rev"] == rev, "the inbox folder is still being watched"
    d = ok("/api/agent-scripts/refresh", {})
    assert len(d["scripts"]) == 2 and outline()["config"]["agent_scripts"] == 2 and outline()["rev"] != rev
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
def t_backup(ctx):
    """Back up projects (videos, pictures, extras, sealed sign-ins) as one zip, and bring them back without replacing anything."""
    import io, zipfile
    data = ctx["data"]
    p = ok("/api/projects", {"name": "Backup Test", "site": "kling"})
    r = new_reel(p["id"], "Kept safe", ("a fox",))
    import_and_wait(r, 0, ctx["videos"]["tall"])
    # (code review 2026-12-08 #1) a voice and a sound effect: Catalog entries the backup must carry
    bk_wav = _tmpdir("ps-bk-") / "v.wav"
    subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", "sine=frequency=300:duration=1", str(bk_wav)], check=True)
    cid0 = r["clips"][0]["id"]
    st, vo = call("POST", f"/api/reels/{r['id']}/clips/{cid0}/voice/upload", raw=bk_wav.read_bytes(), headers={"X-Filename": "v.wav"})
    assert st == 200, vo
    voice_id = vo["clip"]["voice"]["audio"]
    st, fx = call("POST", "/api/audio/upload?kind=effect&name=TEST%20backup%20sound", raw=bk_wav.read_bytes(), headers={"X-Filename": "fx.wav"})
    assert st == 200, fx
    ok(f"/api/reels/{r['id']}/clips/{cid0}", {"sfx": [{"audio": fx["id"], "when": "start"}]})
    catalog = {a["id"]: a for a in state()["audio"] if a["id"] in (voice_id, fx["id"])}
    assert len(catalog) == 2, catalog
    # obviously fake sign-ins, only in this throwaway folder
    fakes = {data / "accounts" / "instagram" / "ig-abc123.json":
             json.dumps({"_v": 1, "id": "ig-abc123", "name": "Fake", "ig_user_id": "111", "access_token": "test-not-real"}).encode(),
             data / "accounts" / "youtube" / "yt-def456.json":
             json.dumps({"_v": 1, "id": "yt-def456", "refresh_token": "test-not-real-refresh", "access_token": "test-not-real"}).encode()}
    client = data / "youtube-client.json"
    if not client.exists():
        fakes[client] = json.dumps({"_v": 1, "client_id": "test-not-real.apps.googleusercontent.com", "client_secret": "test-not-real"}).encode()
    for f, b in fakes.items():
        f.parent.mkdir(parents=True, exist_ok=True)
        f.write_bytes(b)
    try:
        n_ig = len(list((data / "accounts" / "instagram").glob("*.json")))
        n_yt = len(list((data / "accounts" / "youtube").glob("*.json")))
        for body in ({"projects": [p["id"]], "connections": True}, {"projects": [p["id"]], "connections": True, "passphrase": "short"},
                     {"projects": ["no-such-project"]}, {}):
            st, d = call("POST", "/api/backup/export", body)
            assert st == 400, (body, st, d)
        d = ok("/api/backup/export", {"projects": [p["id"]], "connections": True, "passphrase": "correct horse 123"})
        assert d["name"].startswith("Pixel Studios backup ") and d["name"].endswith(".zip") and d["file"] == "work/exports/" + d["name"], d
        assert d["projects"] == 1 and d["videos"] == 1 and d["connections"] == n_ig + n_yt and d["size"] > 1000, d
        zipbytes = (data / d["file"]).read_bytes()
        assert b"test-not-real" not in zipbytes, "a sign-in left the studio unsealed"
        z = zipfile.ZipFile(io.BytesIO(zipbytes))
        names = z.namelist()
        man = json.loads(z.read("backup.json"))
        assert b"test-not-real" not in z.read("backup.json")
        assert man["app"] == "Pixel Studios" and man["_v"] == 1 and man["projects"] == [p["id"]] and man["videos"] == [r["id"]], man
        assert man["connections"] is True and man["connections_count"] == {"instagram": n_ig, "youtube": n_yt, "google_app": True}, man
        assert man["connections_crypto"]["iterations"] == 210000 and man["connections_crypto"]["cipher"] == "AES-256-GCM"
        assert "connections.enc" in names and f"work/projects/{p['id']}.json" in names and f"work/reels/{r['folder']}/reel.json" in names
        assert any(n.endswith(".mp4") and n.startswith(f"downloads/kling/{r['folder']}/") for n in names), names
        assert not any(n.startswith("accounts/") or n == "youtube-client.json" for n in names), names
        assert not any(n.endswith(".tmp") for n in names)
        for a in catalog.values():   # the voice and the sound: entry and file
            assert f"media/audio/{a['id']}.json" in names and a["url"][len("user-data/"):] in names, (a, names)
            assert p["id"] in man["catalog_users"][a["id"]], man["catalog_users"]
        lite = ok("/api/backup/export", {"projects": [p["id"]], "media": False})   # only the JSON and scripts
        assert lite["name"] != d["name"] and lite["connections"] == 0
        lz = zipfile.ZipFile(data / lite["file"])
        assert not any(n.endswith(".mp4") for n in lz.namelist()) and "connections.enc" not in lz.namelist()
        assert f"work/reels/{r['folder']}/reel.json" in lz.namelist() and json.loads(lz.read("backup.json"))["media"] is False

        # everything goes: the video, the project, its voice and sound, the sign-ins
        ok(f"/api/reels/{r['id']}", method="DELETE")
        ok(f"/api/projects/{p['id']}", method="DELETE")
        for a in catalog.values():
            ok(f"/api/audio/{a['id']}", method="DELETE")
            assert not (data / a["url"][len("user-data/"):]).exists()
        for f in fakes:
            f.unlink()
        assert not any(x["id"] == p["id"] for x in state()["projects"])
        st, _ = call("POST", "/api/backup/inspect", raw=b"not a zip", headers={"X-Filename": "x.zip"})
        assert st == 400
        st, ins = call("POST", "/api/backup/inspect", raw=zipbytes, headers={"X-Filename": "backup.zip"})
        assert st == 200 and ins["projects"] == [{"id": p["id"], "name": "Backup Test", "exists": False, "videos": 1, "new_videos": 1}] and ins["scope"] == "projects" and ins["videos"] == 1, ins
        assert ins["connections"] is True and ins["connections_count"]["instagram"] == n_ig and (data / "work" / "exports" / ".incoming" / f"{ins['token']}.zip").exists()
        st, e = call("POST", "/api/backup/import", {"token": ins["token"], "connections": True, "passphrase": "wrong horse 123"})
        assert st == 400 and e["error"] == "That passphrase doesn't open the sign-ins.", e
        assert not any(x["id"] == p["id"] for x in state()["projects"]), "a wrong passphrase must change nothing"
        st, _ = call("POST", "/api/backup/import", {"token": "0123456789abcdef"})
        assert st == 400
        got = ok("/api/backup/import", {"token": ins["token"], "connections": True, "passphrase": "correct horse 123"})
        assert got["added"]["projects"] == 1 and got["added"]["videos"] == 1 and got["added"]["connections"] == len(fakes), got
        s = state()
        assert any(x["id"] == p["id"] and x["name"] == "Backup Test" for x in s["projects"])
        back = next(x for x in s["reels"] if x["id"] == r["id"])
        assert back["title"] == "Kept safe" and back["clips"][0]["status"] == "ready" and (data / back["clips"][0]["original"]).exists(), back
        for f, b in fakes.items():
            assert f.read_bytes() == b, f
            assert oct(f.stat().st_mode & 0o777) == "0o600", f
        assert any(a["id"] == "ig-abc123" for a in s["accounts"]["instagram"])
        assert got["added"]["catalog"] == 2, got
        back_audio = {a["id"]: a for a in s["audio"]}
        for a in catalog.values():   # the voice and the sound are back in the Catalog, with their files
            assert a["id"] in back_audio and (data / back_audio[a["id"]]["url"][len("user-data/"):]).exists(), a
        assert back["clips"][0]["voice"]["audio"] == voice_id
        again = ok("/api/backup/import", {"token": ins["token"], "connections": True, "passphrase": "correct horse 123"})
        assert all(v == 0 for v in again["added"].values()), again
        kinds = {(x["kind"], x["id"]) for x in again["skipped"]}
        assert ("project", p["id"]) in kinds and ("video", r["id"]) in kinds and ("account", "ig-abc123") in kinds, again

        # a zip with a file outside the studio's folders is refused whole
        bad = io.BytesIO()
        with zipfile.ZipFile(bad, "w") as zb:
            zb.writestr("backup.json", json.dumps({"_v": 1, "app": "Pixel Studios", "projects": [], "videos": [], "files": {"../evil.txt": "extra"}}))
            zb.writestr("../evil.txt", "nope")
        st, ins2 = call("POST", "/api/backup/inspect", raw=bad.getvalue(), headers={"X-Filename": "bad.zip"})
        assert st == 200, ins2
        st, e = call("POST", "/api/backup/import", {"token": ins2["token"]})
        assert st == 400 and not (data.parent / "evil.txt").exists(), e
    finally:
        for f in fakes:
            if f.exists():
                f.unlink()


def t_round4(ctx):
    """No captions (a video's own choice or its project's), a project's common story items, a site's watermark areas per
    shape of video, and the example captions & hashtags the studio starts with."""
    # examples in Captions & hashtags, marked demo
    demos = [x for x in state()["library"] if x.get("demo")]
    assert len(demos) >= 3 and any(x["kind"] == "hashtags" for x in demos), demos
    # no captions
    p = ok("/api/projects", {"name": "Cap", "topic": "t", "site": "kling", "format": "vertical"})
    r = new_reel(p["id"], "Capless", ("a",))
    assert reel(r["id"])["captions_off"] is False
    assert call("POST", "/api/projects", {"id": p["id"], "caption_site": "nope"})[0] == 400
    ok("/api/projects", {"id": p["id"], "caption_site": "none"})
    assert reel(r["id"])["captions_off"] is False   # made before: keeps captions
    r2 = new_reel(p["id"], "Capless two", ("a",))
    assert reel(r2["id"])["captions_off"] is True   # new videos: none
    ok(f"/api/reels/{r2['id']}", method="DELETE")
    assert call("POST", f"/api/reels/{r['id']}", {"captions": "maybe"})[0] == 400
    ok(f"/api/reels/{r['id']}", {"captions": "site"})
    assert reel(r["id"])["captions_off"] is False
    ok(f"/api/reels/{r['id']}", {"captions": "none"})
    assert reel(r["id"])["captions_off"] is True and reel(r["id"])["captions"] == "none"
    ok(f"/api/reels/{r['id']}", {"captions": None})
    assert reel(r["id"])["captions_off"] is False and "captions" not in reel(r["id"])   # back to what it had
    # a project's common characters, places and things, used by its story videos
    hero = ok(f"/api/projects/{p['id']}/images", {"kind": "character", "name": "Kai", "notes": "blue jacket"})
    assert any(x["id"] == hero["id"] for x in next(x for x in state()["projects"] if x["id"] == p["id"])["images"])
    cid = r["clips"][0]["id"]
    c = ok(f"/api/reels/{r['id']}/clips/{cid}", {"image_refs": [hero["id"]]})
    assert "Kai (character): blue jacket" in c["full_prompt"], c["full_prompt"]
    pic = ctx["data"].parent / "kai.png"
    subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", "color=c=green:s=80x80", "-frames:v", "1", str(pic)], check=True)
    st_, d = call("POST", f"/api/projects/{p['id']}/images/{hero['id']}/image", raw=pic.read_bytes(), headers={"X-Filename": "kai.png"})
    assert st_ == 200 and d["file"].startswith("user-data/media/images/project-images/"), d
    assert call("GET", "/" + d["file"])[0] == 200
    w = ok(f"/api/projects/{p['id']}/images/{hero['id']}/await", {"site": "ideogram"})
    assert "Character reference sheet" in w["prompt"]
    ok(f"/api/projects/{p['id']}/images/{hero['id']}/cancel")
    ok(f"/api/projects/{p['id']}/images/{hero['id']}", method="DELETE")
    old = ok(f"/api/projects/{p['id']}/story", {"kind": "thing", "name": "Old route"})   # the older address still works
    ok(f"/api/projects/{p['id']}/images/{old['id']}", method="DELETE")
    assert "images" not in reel(r["id"])["clips"][0] or not reel(r["id"])["clips"][0]["images"].get("characters")
    # a site's watermark areas for one shape of video
    assert call("POST", "/api/sites/kling/watermarks", {"shape": "round", "areas": []})[0] == 400
    assert call("POST", "/api/sites/kling/watermarks", {"shape": "landscape", "areas": [{"x": 90, "y": 0, "w": 20, "h": 5}]})[0] == 400
    base = next(x for x in state()["sites"] if x["id"] == "kling")["watermarks"]
    ok("/api/sites/kling/watermarks", {"shape": "landscape", "areas": [{"label": "logo", "x": 80, "y": 2, "w": 15, "h": 6}]})
    k = next(x for x in state()["sites"] if x["id"] == "kling")
    assert k["watermarks_by_shape"]["landscape"][0]["x"] == 80 and k["watermarks"] == base and not k["watermarks_own"], k
    wide = ok("/api/projects", {"name": "Wide", "topic": "t", "site": "kling", "format": "landscape"})
    assert wide["crop"]["top"] > 0, wide["crop"]   # the landscape areas (at the top) are cut away
    ok("/api/sites/kling/watermarks", {"shape": "landscape", "same": True})
    assert not next(x for x in state()["sites"] if x["id"] == "kling")["watermarks_by_shape"]
    ok(f"/api/projects/{wide['id']}", method="DELETE")
    ok(f"/api/reels/{r['id']}", method="DELETE")
    ok(f"/api/projects/{p['id']}", method="DELETE")


def t_round5(ctx):
    """Setting how much of a site's limit is used (uses the studio didn't see)."""
    for bad in ({"set": -1}, {"set": 1.5}, {"set": "3"}, {"add": 2}):
        assert call("POST", "/api/sites/pika/usage", bad)[0] == 400, bad
    assert ok("/api/sites/pika/usage", {"set": 4})["used"] == 4
    assert next(x for x in state()["sites"] if x["id"] == "pika")["used"] == 4
    assert ok("/api/sites/pika/usage", {"set": 1})["used"] == 1
    assert ok("/api/sites/pika/usage", {"add": 1})["used"] == 2
    assert ok("/api/sites/pika/usage", {"set": 0})["used"] == 0
    # the guide pictures are served with the app
    for f in ("how-a-video-is-made", "left-menu", "video-editor", "crop-box", "ai-scripts"):
        assert call("GET", f"/guide/{f}.svg")[0] == 200, f
    for f in ("catalog", "concepts"):
        assert call("GET", f"/icons/{f}.svg")[0] == 200, f


def t_scenes(ctx):
    """Scenes with narration, on-screen text, camera, length and maker; a video's voice & style, falling back to its
    project's; scripts in AI Scripts carrying all of it (and their characters, places and things)."""
    assert {"voices", "music_moods", "cameras", "languages", "makers"} <= set(state()["render_options"])
    p = ok("/api/projects", {"name": "Sc", "topic": "t", "site": "kling", "format": "vertical"})
    for bad in ({"language": "fr"}, {"subtitles": "yes"}, {"maker": "paint"}, {"maker": "site:nope"}, {"voice": "x" * 81}):
        assert call("POST", "/api/projects", {"id": p["id"], **bad})[0] == 400, bad
    ok("/api/projects", {"id": p["id"], "language": "hinglish", "voice": "Studio voice (female)", "subtitles": False, "template": "Story card",
                         "music_mood": "Calm", "maker": "render", "camera": "Slow push-in"})
    # a video follows its project, then has its own
    r = ok("/api/reels", {"project_id": p["id"], "title": "Plain", "prompts": ["a cat"]})
    ss = r["setup"]
    assert ss["language"] == "hinglish" and ss["subtitles"] is False and ss["maker"] == "render" and ss["camera"] == "Slow push-in", ss
    assert r["clips"][0]["maker_effective"] == "render" and r["clips"][0]["camera_effective"] == "Slow push-in"
    assert "Camera: Slow push-in" in r["clips"][0]["full_prompt"]
    r2 = ok(f"/api/reels/{r['id']}", {"language": "hi", "maker": "site:pika", "subtitles": True})
    assert r2["setup"]["language"] == "hi" and r2["setup"]["maker"] == "site:pika" and r2["setup"]["voice"] == "Studio voice (female)"
    assert call("POST", f"/api/reels/{r['id']}", {"language": "de"})[0] == 400
    ok(f"/api/reels/{r['id']}", {"language": None})
    assert reel(r["id"])["setup"]["language"] == "hinglish"
    # a scene's own fields
    cid = r["clips"][0]["id"]
    for bad in ({"length": 0}, {"length": "5"}, {"maker": "x"}, {"on_screen_text": "x" * 301}):
        assert call("POST", f"/api/reels/{r['id']}/clips/{cid}", bad)[0] == 400, bad
    c = ok(f"/api/reels/{r['id']}/clips/{cid}", {"narration": "यह एक बिल्ली है. It's a cat.", "on_screen_text": "MEOW", "camera": "Pan left", "length": 4.5, "maker": "custom"})
    assert c["narration"].startswith("यह") and c["camera_effective"] == "Pan left" and c["maker_effective"] == "custom" and c["length"] == 4.5
    c = ok(f"/api/reels/{r['id']}/clips/{cid}", {"camera": None, "maker": ""})
    assert "camera" not in c and "maker" not in c and c["camera_effective"] == "Slow push-in"
    # a new video from scene objects, with its story items matched by name (the project's common ones too)
    hero = ok(f"/api/projects/{p['id']}/images", {"kind": "character", "name": "Radha", "notes": "blue saree"})
    v = ok("/api/reels", {"project_id": p["id"], "title": "Story", "language": "hi",
        "images": [{"kind": "place", "name": "Vrindavan", "notes": "forest by the river"}],
        "prompts": [{"visual": "Radha walks to the river", "narration": "राधा नदी की ओर चलती है।", "characters": ["radha"], "places": "Vrindavan",
                     "camera": "Slow push-in", "length": 5, "maker": "render"},
                    {"visual": "a flute on the grass", "things": ["Flute"], "on_screen_text": "The flute"}, "plain idea"]})
    full = reel(v["id"])
    items = {x["name"]: x["id"] for x in full["images"]}
    assert "story" not in full and set(items) == {"Vrindavan", "Flute"}, items
    assert full["clips"][0]["images"] == {"place": items["Vrindavan"], "characters": [hero["id"]]} and full["clips"][1]["images"] == {"things": [items["Flute"]]}, [c.get("images") for c in full["clips"]]
    assert not any("image_refs" in c for c in full["clips"])
    assert full["clips"][0]["narration"].startswith("राधा") and full["clips"][0]["length"] == 5 and full["clips"][2]["prompt"] == "plain idea"
    assert "_names" not in full["clips"][0] and full["setup"]["language"] == "hi"
    assert call("POST", "/api/reels", {"project_id": p["id"], "title": "Bad", "prompts": [{"visual": "x", "length": -1}]})[0] == 400
    # AI Scripts: a script with scenes, settings and story items becomes such a video
    sc = ok("/api/agent-scripts", {"title": "Krishna and the flute", "project": p["id"], "language": "hinglish", "voice": "My own recording", "subtitles": False,
        "template": "Two characters", "music_mood": "Devotional", "maker": "render", "camera": "Orbit", "language_bad": 1,
        "images": [{"kind": "character", "name": "Krishna", "notes": "blue skin, peacock feather"}, {"name": ""}],
        "prompts": [{"visual": "Krishna plays the flute", "narration": "Krishna ki bansuri…", "characters": ["Krishna", "Radha"], "camera": "Slow push-in"}, "cows listen"]})
    assert sc["prompts"][1] == "cows listen" and sc["prompts"][0]["characters"] == ["Krishna", "Radha"] and sc["subtitles"] is False and len(sc["images"]) == 1, sc
    assert ok("/api/agent-scripts", {"title": "x", "language": "klingon", "prompts": ["a"]}).get("language") is None
    ok(f"/api/agent-scripts/{sc['name']}", {"music_mood": "Epic", "prompts": sc["prompts"] + [{"visual": "", "narration": "the end"}]})
    made = ok(f"/api/agent-scripts/{sc['name']}/create", {"project_id": p["id"], "stage": "script", "template": None})
    mf = reel(made["id"])
    assert mf["music_mood"] == "Epic" and mf["voice"] == "My own recording" and "template" not in mf and mf["setup"]["template"] == "story-card", mf["setup"]
    assert len(mf["clips"]) == 3 and mf["clips"][2]["narration"] == "the end"
    names = {x["name"] for x in mf["images"]}
    assert names == {"Krishna"} and set(mf["clips"][0]["images"]["characters"]) == {hero["id"], next(x["id"] for x in mf["images"] if x["name"] == "Krishna")}
    for x in (made, v, r):
        ok(f"/api/reels/{x['id']}", method="DELETE")
    ok(f"/api/projects/{p['id']}", method="DELETE")


def t_templates(ctx):
    """Resources → Templates: built-in blocks and templates, your own copies, what a template needs, and templates on
    projects, videos and scenes (with a scene's own parts)."""
    T = state()["templates"]
    kinds = [k[0] for k in T["kinds"]]
    assert kinds == ["layout", "background", "character", "things", "big_text", "captions", "camera", "transition", "sound", "bg_element"], kinds   # bg_element: not a slot (2026-12-01)
    assert all(any(b["kind"] == k and b["builtin"] for b in T["blocks"]) for k in kinds)
    # your own tags on any template or block, built-in ones too (user-data/templates/tags.json), to filter by
    t0, b0 = T["templates"][0], T["blocks"][0]
    assert t0["tags"] == [] and b0["tags"] == []
    assert ok("/api/templates/tags", {"id": t0["id"], "tags": "Facts, Hindi,facts"})["tags"] == ["facts", "hindi"]
    ok("/api/templates/tags", {"id": b0["id"], "tags": ["calm"]})
    T2 = state()["templates"]
    assert next(x for x in T2["templates"] if x["id"] == t0["id"])["tags"] == ["facts", "hindi"] and next(x for x in T2["blocks"] if x["id"] == b0["id"])["tags"] == ["calm"]
    assert call("POST", "/api/templates/tags", {"id": "nope", "tags": "x"})[0] == 404
    assert call("POST", "/api/templates/tags", {"id": t0["id"], "tags": ["x" * 31]})[0] == 400
    ok("/api/templates/tags", {"id": b0["id"], "tags": ""})
    assert next(x for x in state()["templates"]["blocks"] if x["id"] == b0["id"])["tags"] == []
    assert (ctx["data"] / "catalog" / "tags.json").exists()
    # things keep moving once they're in: Moves (with auto, sway, pulse…) and How much, on every placement but "none"
    for b in (b for b in T["blocks"] if b["kind"] == "things" and b["id"] != "things-none"):
        keys = {s["key"]: s for s in b["settings"]}
        assert "bob" not in keys and {"move", "amount"} <= set(keys), b["id"]
        assert {"auto", "still", "sway", "wiggle", "breathe", "spin", "tilt", "pulse", "float"} == set(keys["move"]["options"]), b["id"]
        assert "{move}" in b["instruction"] and "{amount}" in b["instruction"], b["id"]
    assert all("things" in t["slots"] for t in T["templates"] if t["builtin"])
    sc = next(t for t in T["templates"] if t["id"] == "story-card")
    assert sc["builtin"] and sc["needs"] == {"characters": 1, "place": "required", "text": "optional"}, sc["needs"]
    assert next(t for t in T["templates"] if t["id"] == "two-characters")["needs"]["characters"] == 2
    assert next(t for t in T["templates"] if t["id"] == "caption-punch")["needs"] == {"characters": 0, "place": "none", "text": "required"}
    # built-in ones stay as they are; copies are yours
    assert call("POST", "/api/templates", {"id": "story-card", "name": "x"})[0] == 400
    assert call("POST", "/api/templates/blocks", {"id": "slow-zoom-in", "name": "x"})[0] == 400
    assert call("DELETE", "/api/templates/story-card")[0] == 400
    for bad in ({"from": "slow-zoom-in", "values": {"to": 999}}, {"from": "slow-zoom-in", "values": {"speed": 1}}, {"from": "gold-fade", "values": {"colour": "gold"}},
                {"from": "gold-fade", "values": {"font": "comic-neue"}}, {"from": "pan-left", "values": {"direction": "up"}}, {"from": "nope"}):
        assert call("POST", "/api/templates/blocks", bad)[0] == 400, bad
    fast = ok("/api/templates/blocks", {"from": "slow-zoom-in", "name": "Fast zoom", "values": {"duration": 2, "to": 130}})
    assert not fast["builtin"] and fast["base"] == "slow-zoom-in" and fast["kind"] == "background"
    assert next(x for x in fast["settings"] if x["key"] == "to")["default"] == 130
    fast = ok("/api/templates/blocks", {"id": fast["id"], "values": {"to": 125}})
    assert next(x for x in fast["settings"] if x["key"] == "to")["default"] == 125 and next(x for x in fast["settings"] if x["key"] == "duration")["default"] == 2
    # a template of your own: from a built-in one, with a block changed and settings of its own
    assert call("POST", "/api/templates", {"name": "Bad", "slots": {"layout": "one-centre"}})[0] == 400   # every slot needs a block
    assert call("POST", "/api/templates", {"from": "story-card", "name": "Story card"})[0] == 400        # names are unique
    assert call("POST", "/api/templates", {"from": "story-card", "name": "Mine", "slots": {"background": "pop-in"}})[0] == 400   # wrong kind
    assert call("POST", "/api/templates", {"from": "story-card", "name": "Mine", "settings": {"background": {"blur": 3}}})[0] == 400
    mine = ok("/api/templates", {"from": "story-card", "name": "Quick story", "slots": {"background": "Fast zoom", "layout": "two-facing"},
                                  "settings": {"background": {"duration": 1.5}, "captions": {"highlight": "#ff0000"}}})
    assert mine["slots"]["background"] == fast["id"] and mine["needs"]["characters"] == 2 and not mine["builtin"], mine
    assert call("DELETE", f"/api/templates/blocks/{fast['id']}")[0] == 400   # used by "Quick story"
    # projects pick templates and a default; a video adds more and its own sound; a scene picks one and changes parts
    p = ok("/api/projects", {"name": "Tp", "topic": "t", "site": "kling", "format": "vertical"})
    assert call("POST", "/api/projects", {"id": p["id"], "templates": ["nope"]})[0] == 400
    assert call("POST", "/api/projects", {"id": p["id"], "template": "nope"})[0] == 400
    pr = ok("/api/projects", {"id": p["id"], "templates": ["caption-punch"], "template": "Story card"})
    assert pr["template"] == "story-card" and pr["templates"] == ["story-card", "caption-punch"], pr
    hero = ok(f"/api/projects/{p['id']}/images", {"kind": "character", "name": "Kai"})
    r = ok("/api/reels", {"project_id": p["id"], "title": "T", "prompts": [{"visual": "Kai at the river", "characters": ["Kai"]}, {"visual": "a title", "template": "caption-punch"}]})
    c0, c1 = r["clips"]
    assert c0["template_effective"] == "story-card" and c0["sound_effective"] == "soft-devotional"
    assert "needs a place" in c0["template_check"] and "Kai has no picture yet" in c0["template_check"], c0["template_check"]
    assert c1["template_effective"] == "caption-punch" and c1["template_check"] == ["needs on-screen text"], c1["template_check"]
    assert call("POST", f"/api/reels/{r['id']}", {"sound": "slide-in-left"})[0] == 400   # not a sound block
    rv = ok(f"/api/reels/{r['id']}", {"templates": ["Quick story"], "sound": "epic", "template": "dramatic-moment"})
    assert rv["templates"] == [mine["id"]] and rv["sound"] == "epic" and rv["clips"][0]["sound_effective"] == "epic" and rv["clips"][0]["template_effective"] == "dramatic-moment"
    base = f"/api/reels/{r['id']}/clips/{c0['id']}"
    for bad in ({"template": "nope"}, {"overrides": {"camera": "slow-zoom-in"}}, {"overrides": {"wings": "x"}}, {"overrides": "x"}):
        assert call("POST", base, bad)[0] == 400, bad
    c = ok(base, {"template": "two-characters", "overrides": {"camera": "Zoom on face", "layout": "one-centre"}})
    assert c["template"] == "two-characters" and c["overrides"] == {"camera": "zoom-on-face", "layout": "one-centre"}
    assert c["template_check"] == ["needs a place", "Kai has no picture yet"], c["template_check"]   # its layout is one-centre now: 1 character is right
    c = ok(base, {"overrides": {}})
    assert "overrides" not in c and "needs 2 characters, has 1" in c["template_check"], c["template_check"]
    # a script names templates and parts by name
    s1 = ok("/api/agent-scripts", {"title": "Tpl script", "project": p["id"], "template": "Caption punch",
        "prompts": [{"visual": "x", "template": "Two characters", "overrides": {"camera": "Shake", "wings": "x", "sound": "nope"}}, {"visual": "y", "template": "made up"}]})
    assert s1["template"] == "caption-punch" and s1["prompts"][0]["template"] == "two-characters" and s1["prompts"][0]["overrides"] == {"camera": "shake"}, s1
    assert s1["prompts"][1] == "y"
    made = ok(f"/api/agent-scripts/{s1['name']}/create", {"project_id": p["id"]})
    assert reel(made["id"])["clips"][0]["overrides"] == {"camera": "shake"} and reel(made["id"])["template"] == "caption-punch"
    # in use: can't be removed; afterwards it can
    assert call("DELETE", f"/api/templates/{mine['id']}")[0] == 400
    for x in (made, r):
        ok(f"/api/reels/{x['id']}", method="DELETE")
    ok(f"/api/projects/{p['id']}/images/{hero['id']}", method="DELETE")
    ok(f"/api/projects/{p['id']}", method="DELETE")
    ok(f"/api/templates/{mine['id']}", method="DELETE")
    ok(f"/api/templates/blocks/{fast['id']}", method="DELETE")
    assert not any(t["id"] == mine["id"] for t in state()["templates"]["templates"])
    # your own templates and blocks go into a backup (extras) and come back from it
    blk = ok("/api/templates/blocks", {"from": "gold-fade", "name": "Backup gold"})
    tp = ok("/api/templates", {"from": "title-card", "name": "Backup title", "slots": {"big_text": blk["id"]}})
    import zipfile
    ps = [x["id"] for x in state()["projects"]][:1]
    ex = ok("/api/backup/export", {"projects": ps, "extras": True, "media": False})
    with zipfile.ZipFile(ctx["data"] / ex["file"]) as z:
        names = z.namelist()
    assert f"catalog/templates/{tp['id']}.json" in names and f"catalog/blocks/big_text/{blk['id']}.json" in names, [n for n in names if n.startswith("catalog")]
    ok(f"/api/templates/{tp['id']}", method="DELETE")
    ok(f"/api/templates/blocks/{blk['id']}", method="DELETE")
    _, ins = call("POST", "/api/backup/inspect", raw=(ctx["data"] / ex["file"]).read_bytes(), headers={"X-Filename": "b.zip"})
    ok("/api/backup/import", {"token": ins["token"], "projects": []})
    T2 = state()["templates"]
    assert any(t["id"] == tp["id"] for t in T2["templates"]) and any(b["id"] == blk["id"] for b in T2["blocks"])
    ok(f"/api/templates/{tp['id']}", method="DELETE")
    ok(f"/api/templates/blocks/{blk['id']}", method="DELETE")


def t_openverse(ctx):
    """Openverse: searching (safe licences by default), saving into Connections → Audio with licence and credit, once;
    a licence with limits only when allowed; and audio and pictures as template settings."""
    assert call("GET", "/api/openverse/search?q=")[0] == 400
    d = ok("/api/openverse/search?q=flute&category=music", method="GET")
    assert [x["title"] for x in d["results"]] == ["Calm Flute"] and d["results"][0]["safe"] and d["results"][0]["duration"] == 2.0, d
    assert any("license=cc0,pdm,by" in u and "category=music" in u for u in FakeOpenverse.SEEN), FakeOpenverse.SEEN
    ok("/api/openverse/search?q=flute&source=jamendo,ccmixter&extension=mp3&license_type=commercial,modification", method="GET")
    assert "source=jamendo%2Cccmixter" in FakeOpenverse.SEEN[-1] and "extension=mp3" in FakeOpenverse.SEEN[-1] and "license_type=commercial,modification" in FakeOpenverse.SEEN[-1], FakeOpenverse.SEEN[-1]
    assert "extension=mp3,mp32" in FakeOpenverse.SEEN[-1]   # Jamendo's MP3s are "mp32" on Openverse
    ok("/api/openverse/search?q=whoosh&category=sound_effect&source=freesound", method="GET")
    assert "category=" not in FakeOpenverse.SEEN[-1] and "source=freesound" in FakeOpenverse.SEEN[-1], FakeOpenverse.SEEN[-1]   # Freesound has no categories there
    for ours, theirs in (("short", "length=shortest"), ("medium", "length=short"), ("long", "length=medium,long")):   # Openverse's own groups (2026-12-01)
        ok(f"/api/openverse/search?q=rain&source=freesound&length={ours}", method="GET")
        assert theirs in FakeOpenverse.SEEN[-1] and (ours != "short" or "length=short&" not in FakeOpenverse.SEEN[-1] + "&"), (ours, FakeOpenverse.SEEN[-1])
    for bad in ("source=" + urllib.parse.quote("a b"), "license_type=free", "extension=" + urllib.parse.quote("m p3")):
        assert call("GET", "/api/openverse/search?q=flute&" + bad)[0] == 400, bad
    # pictures: searched with their own filters, saved into your images with licence, credit and tags
    d = ok("/api/openverse/images/search?q=planet&category=illustration&aspect_ratio=tall&size=large&extension=png", method="GET")
    u = FakeOpenverse.SEEN[-1]
    assert u.startswith("/v1/images/?") and all(w in u for w in ("category=illustration", "aspect_ratio=tall", "size=large", "license=cc0,pdm,by", "mature=false")), u
    pic = d["results"][0]
    assert pic["width"] == 1080 and pic["height"] == 1920 and {"name": "blue", "accuracy": 0.91} in pic["tags"] and pic["safe"], pic
    im = ok("/api/openverse/images/save", {"id": pic["id"], "tags": "planet, place"})
    assert not im["existing"] and im["image"]["license"] == "by" and im["image"]["source"] == "openverse" and "openverse" not in im["image"]["tags"] and "planet" in im["image"]["tags"] and "Pic Maker" in im["image"]["credit"], im
    assert ok("/api/openverse/images/save", {"id": pic["id"]})["existing"]
    assert call("POST", "/api/openverse/images/save", {"id": "../x"})[0] == 400
    assert ok("/api/openverse/related?kind=images&id=" + pic["id"], method="GET")["results"][0]["id"] == pic["id"]
    assert ok("/api/openverse/related?kind=audio&id=aaaaaaaa-1111-2222-3333-444444444444", method="GET")["results"][0]["title"] == "Calm Flute"
    ok(f"/api/images/{im['image']['id']}", method="DELETE")
    d = ok("/api/openverse/search?q=flute&all=1", method="GET")
    nc = next(x for x in d["results"] if x["license"] == "by-nc")
    assert not nc["safe"] and "Non-commercial" in nc["warning"]
    assert call("POST", "/api/openverse/save", {"id": "../../etc"})[0] == 400
    assert call("POST", "/api/openverse/save", {"id": nc["id"]})[0] == 400   # limits: only when allowed
    a = ok("/api/openverse/save", {"id": "aaaaaaaa-1111-2222-3333-444444444444"})
    au = a["audio"]
    assert au.get("tags") == [] and au["source"] == "openverse", au   # where it came from is its source, not a tag
    assert not a["existing"] and au["license"] == "by" and au["source"] == "openverse" and "Test Artist" in au["credit"] and au["duration"] > 1.5, au
    assert call("GET", "/" + urllib.parse.quote(au["url"]))[0] == 200
    assert ok("/api/openverse/save", {"id": "aaaaaaaa-1111-2222-3333-444444444444"})["existing"]   # once only
    b = ok("/api/openverse/save", {"id": nc["id"], "allow": True, "kind": "effect"})["audio"]
    assert b["kind"] == "effect" and "Non-commercial" in b["license_warning"]
    assert au["file"].endswith(".mp3")   # Openverse called it "mp32"
    c = ok("/api/openverse/save", {"id": "cccccccc-1111-2222-3333-444444444444"})["audio"]   # an AIFF: made into an MP3
    assert c["file"].endswith(".mp3") and c["duration"] > 1.5 and c["license"] == "cc0", c
    ok(f"/api/audio/{c['id']}", method="DELETE")
    assert sum(1 for x in state()["audio"] if x.get("openverse_id")) == 2
    # a template's Sound block plays one of your tracks; a background shows one of your pictures
    pic = ctx["data"].parent / "bgpic.png"
    subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", "color=c=purple:s=90x160", "-frames:v", "1", str(pic)], check=True)
    st_, im = call("POST", "/api/images/upload?name=Backdrop", raw=pic.read_bytes(), headers={"X-Filename": "bgpic.png"})
    assert st_ == 200, im
    assert call("POST", "/api/templates", {"from": "story-card", "name": "Bad track", "settings": {"sound": {"track": "aud-nope"}}})[0] == 400
    assert call("POST", "/api/templates", {"from": "story-card", "name": "Bad pic", "settings": {"background": {"picture": "img-nope"}}})[0] == 400
    t = ok("/api/templates", {"from": "story-card", "name": "With my media", "settings": {"sound": {"track": au["id"]}, "background": {"picture": im["id"]}}})
    assert t["settings"]["sound"]["track"] == au["id"] and t["settings"]["background"]["picture"] == im["id"]
    ok(f"/api/templates/{t['id']}", method="DELETE")
    for x in (au, b):
        ok(f"/api/audio/{x['id']}", method="DELETE")
    ok(f"/api/images/{im['id']}", method="DELETE")
    assert any(s_["id"] == "openverse" and s_["kind"] == "audio" and not (s_.get("limit") or {}).get("count") for s_ in state()["sites"])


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


def t_local_models(ctx):
    """Connections → Locally hosted: a model folder with pixel-host.json is read, added through the API, started by the
    studio, tested for its role (voice, word timing, renderer), stopped, and stopped when idle; bad entries refused."""
    import socket
    def free_port():
        with socket.socket() as so:
            so.bind(("127.0.0.1", 0)); return so.getsockname()[1]
    folder = ctx["data"] / "models" / "stand-in"
    folder.mkdir(parents=True, exist_ok=True)
    (folder / "serve.py").write_text(STAND_IN_HOST)
    port = free_port()
    (folder / "pixel-host.json").write_text(json.dumps({"name": "Stand-in voice", "role": "voice", "type": "service", "start": f"{sys.executable} serve.py --port {{port}}",
                                                        "port": port, "health": "/health", "idle_minutes": 10, "start_timeout": 30, "languages": ["en", "hi"], "voices": ["v1", "v2"]}))
    assert (ctx["data"] / "models").is_dir()
    assert call("POST", "/api/local-models/read-folder", {"folder": "nope"})[0] == 400
    m = ok("/api/local-models/read-folder", {"folder": "stand-in"})
    assert m["name"] == "Stand-in voice" and m["port"] == port and m["voices"] == ["v1", "v2"] and m["folder_path"].endswith("models/stand-in"), m
    base = {k: m[k] for k in ("name", "role", "type", "start", "port", "health", "idle_minutes", "start_timeout", "languages", "voices")}
    base["folder"] = "stand-in"
    for bad in ({"port": 80}, {"port": 8799}, {"role": "wizard"}, {"type": "x"}, {"folder": "missing-folder"}, {"health": "health"}, {"name": ""}, {"folder": "", "start": "python3 x.py"}):
        assert call("POST", "/api/local-models", {**base, **bad})[0] == 400, bad
    v = ok("/api/local-models", base)
    assert v["show_in"] == "audio" and v["status"] == "stopped" and not v["folder_missing"], v
    assert call("POST", "/api/local-models", {**base, "name": "Same port"})[0] == 400   # one entry per port
    assert any(x["id"] == v["id"] for x in state()["local_models"])
    # Test starts it, speaks, and keeps the result
    t = ok(f"/api/local-models/{v['id']}/test", {"text": "Hello", "language": "en", "voice": "v2"})
    assert t["kind"] == "audio" and t["duration"] > 0.9 and t["voice"] == "v2", t
    assert call("GET", "/user-data/" + t["file"])[0] == 200
    st_ = next(x for x in state()["local_models"] if x["id"] == v["id"])
    assert st_["status"] == "running" and st_["started_here"] and st_["last_test"]["ok"], st_
    assert call("POST", f"/api/local-models/{v['id']}/test", {"voice": "bad"})[0] == 502   # the host's own error is passed on
    assert "starting:" in ok(f"/api/local-models/{v['id']}/log", method="GET")["log"]   # what it printed, for when something goes wrong
    ok(f"/api/local-models/{v['id']}/stop")
    assert next(x for x in state()["local_models"] if x["id"] == v["id"])["status"] == "stopped"
    with socket.socket() as so:
        assert so.connect_ex(("127.0.0.1", port)) != 0, "the host should be stopped"
    # the same host as a word-timing service and as a renderer
    tp, rp = free_port(), free_port()
    ti = ok("/api/local-models", {**base, "name": "Stand-in timing", "role": "timing", "port": tp, "languages": [], "voices": []})
    assert ti["show_in"] == "captions"
    tt = ok(f"/api/local-models/{ti['id']}/test")
    assert tt["kind"] == "words" and tt["words"][0]["word"] == "Hello", tt
    # (2026-12-02) a voiceover's words timed by what was heard ("Hello" 0.1–0.5, "there" 0.5–0.9 from the stand-in)
    vp = ok("/api/projects", {"name": "TEST heard p", "topic": "t", "site": "kling", "format": "vertical", "template": "story-card"})
    vr = new_reel(vp["id"], "TEST heard v", ("a", "b"))
    for c_, said_ in zip(vr["clips"], ("Hello there", "Completely different words said here today")):
        ok(f"/api/reels/{vr['id']}/clips/{c_['id']}", {"narration": said_})
    wav = _tmpdir("ps-heard-") / "v.wav"
    subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", "sine=frequency=200:duration=1.2", str(wav)], check=True)
    st, same = call("POST", f"/api/reels/{vr['id']}/clips/{vr['clips'][0]['id']}/voice/upload", raw=wav.read_bytes(), headers={"X-Filename": "v.wav"})
    sv = same["clip"]["voice"]
    assert st == 200 and [w["start"] for w in sv["words"]] == [0.1, 0.5] and not sv.get("mismatch") and sv["heard"] == "Hello there", sv
    st, other = call("POST", f"/api/reels/{vr['id']}/clips/{vr['clips'][1]['id']}/voice/upload", raw=wav.read_bytes(), headers={"X-Filename": "v.wav"})
    ov = other["clip"]["voice"]
    assert ov["mismatch"] is True and 0.1 <= ov["words"][0]["start"] < ov["words"][-1]["end"] <= 0.91, ov   # follows the speech, not the whole file
    used = ok(f"/api/reels/{vr['id']}/clips/{vr['clips'][1]['id']}/voice/use-heard", {"text": "Hello there"})
    assert used["narration"] == "Hello there" and not used["voice"].get("mismatch") and [w["end"] for w in used["voice"]["words"]] == [0.5, 0.9], used
    # (2026-12-02, Ayan's clip) the model heard only the first second of a voice that speaks for 4.5 s: the words follow
    # the voice's own stretches of speech (from its silences), and it isn't called "other words"
    gapped = wav.parent / "gapped.wav"
    subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", "sine=frequency=200:duration=1", "-f", "lavfi", "-i", "anullsrc=r=44100:cl=mono:d=1",
                    "-f", "lavfi", "-i", "sine=frequency=200:duration=1", "-f", "lavfi", "-i", "anullsrc=r=44100:cl=mono:d=0.5", "-f", "lavfi", "-i", "sine=frequency=200:duration=1",
                    "-filter_complex", "[0:a]aresample=44100[a];[2:a]aresample=44100[b];[4:a]aresample=44100[c];[a][1:a][b][3:a][c]concat=n=5:v=0:a=1", str(gapped)], check=True)
    vr2 = new_reel(vp["id"], "TEST gapped v", ("a",))
    ok(f"/api/reels/{vr2['id']}/clips/{vr2['clips'][0]['id']}", {"narration": "one two three four five six"})
    st, gp = call("POST", f"/api/reels/{vr2['id']}/clips/{vr2['clips'][0]['id']}/voice/upload", raw=gapped.read_bytes(), headers={"X-Filename": "g.wav"})
    gv = gp["clip"]["voice"]
    assert st == 200 and not gv.get("mismatch") and gv.get("heard_partial") and len(gv["speech"]) == 3, gv
    assert gv["words"][0]["start"] < 0.1 and gv["words"][-1]["end"] > 4.3 and not any(1.05 < w["start"] < 1.95 or 3.05 < w["start"] < 3.45 for w in gv["words"]), gv["words"]   # none starts in a silence (1–2 s, 3–3.5 s)
    ok(f"/api/reels/{vr2['id']}", method="DELETE")
    # (2026-12-02) a voice card's studio effects: checked, and put on each voice it makes
    st, d = call("POST", "/api/projects", {"id": vp["id"], "voices": [{"name": "Deep", "model": v["id"], "effects": {"voice": {"pitch": 40}}}]})
    assert st == 400 and "pitch" in d["error"], d
    st, d = call("POST", "/api/projects", {"id": vp["id"], "voices": [{"name": "Deep", "model": v["id"], "effects": {"voice": {"wobble": 1}}}]})
    assert st == 400 and "wobble" in d["error"], d
    ok("/api/projects", {"id": vp["id"], "voices": [{"name": "Deep", "model": v["id"], "default": True, "effects": {"clean": {"normalize": True}, "voice": {"pitch": -3, "echo": "room"}}}]})
    made = ok(f"/api/reels/{vr['id']}/clips/{vr['clips'][1]['id']}/voice", {})["voice"]
    assert made["effects"] == {"clean": {"normalize": True}, "voice": {"pitch": -3, "echo": "room"}} and made["duration"] > 0.5, made
    ok("/api/projects", {"id": vp["id"], "voices": []})
    # a recorded or uploaded voice isn't marked for a model to remake when the narration changes; ⟳ times it again
    c0u = ok(f"/api/reels/{vr['id']}/clips/{vr['clips'][0]['id']}", {"narration": "Hello there my friend"})
    assert not c0u.get("voice_remake") and c0u["voice_stale"] is True, c0u
    rt = ok(f"/api/reels/{vr['id']}/clips/{vr['clips'][0]['id']}/voice/retime")
    assert not rt["voice_stale"] and [w["word"] for w in rt["voice"]["words"]] == ["Hello", "there", "my", "friend"] and rt["voice"]["words"][-1]["end"] <= 0.91, rt["voice"]
    ok(f"/api/reels/{vr['id']}", method="DELETE")
    ok(f"/api/projects/{vp['id']}", method="DELETE")
    re_ = ok("/api/local-models", {**base, "name": "Stand-in renderer", "role": "render", "port": rp, "show_in": "audio"})
    assert re_["show_in"] == "render", re_   # the role decides the section (renderers apart from generators, 2026-11-30); show_in is ignored
    tr = ok(f"/api/local-models/{re_['id']}/test")
    assert tr["kind"] == "video" and abs(tr["duration"] - 2) < 0.2, tr
    assert call("GET", "/user-data/" + tr["file"])[0] == 200
    # a background remover (role cutout): in Connections → Background removal; its Test cuts the sample apple out
    cu = ok("/api/local-models", {**base, "name": "Stand-in cutout", "role": "cutout", "port": free_port()})
    assert cu["show_in"] == "background-removal", cu
    tc = ok(f"/api/local-models/{cu['id']}/test")
    assert tc["ok"] is True and tc["kind"] == "image" and tc["file"].endswith("-cutout.png"), tc
    assert call("GET", "/user-data/" + tc["file"])[0] == 200   # its result is shown in the card
    assert next(x for x in state()["sites"] if x["id"] == cu["id"])["kind"] == "background-removal"
    ok(f"/api/local-models/{cu['id']}", method="DELETE")
    # a page-type entry with no start command: started elsewhere, so the studio only checks it
    pg = ok("/api/local-models", {"name": "Some web UI", "role": "image", "type": "page", "port": rp, "start": "", "folder": "", "page_path": "/", "health": "/health"} | {"port": free_port()})
    assert call("POST", f"/api/local-models/{pg['id']}/start")[0] == 502   # nothing there, no start command
    ok(f"/api/local-models/{pg['id']}", method="DELETE")
    # a start command that fails shows its log
    bad = ok("/api/local-models", {**base, "name": "Broken", "port": free_port(), "start": "echo oops-it-broke; exit 3"})
    st_, d = call("POST", f"/api/local-models/{bad['id']}/start")
    assert st_ == 502 and "oops-it-broke" in d["error"], d
    ok(f"/api/local-models/{bad['id']}", method="DELETE")
    # stopped when idle (the watcher looks every 15 s)
    ok("/api/local-models", {"id": v["id"], "idle_minutes": 0.05})
    ok(f"/api/local-models/{v['id']}/start")
    wait(lambda: next(x for x in state()["local_models"] if x["id"] == v["id"])["status"] == "stopped", "idle stop", 60)
    # every entry is also a site of its role's kind: a project can be made on a local renderer, which then can't be removed
    sites = {x["id"]: x for x in state()["sites"]}
    assert sites[re_["id"]]["kind"] == "render" and sites[re_["id"]]["local"] and sites[ti["id"]]["kind"] == "captions" and sites[v["id"]]["kind"] == "audio"
    # a local renderer's watermark areas and marked times, like a video site's: new projects on it start cropped and trimmed
    ok(f"/api/sites/{re_['id']}/watermarks", {"areas": [{"label": "logo", "x": 80, "y": 90, "w": 20, "h": 10}], "times": [{"from": 0, "to": 0.5}]})
    rs = next(x for x in state()["sites"] if x["id"] == re_["id"])
    assert rs["watermarks_own"] and rs["watermarks"][0]["label"] == "logo" and rs["times"] and rs["trim_start"] == 0.5, rs
    lp = ok("/api/projects", {"name": "On my Mac", "topic": "t", "site": re_["id"], "format": "vertical"})
    assert lp["crop"]["bottom"] >= 10 or lp["crop"]["right"] >= 20, lp["crop"]   # cut away from the start
    assert call("POST", "/api/projects", {"name": "Voice as site", "topic": "t", "site": v["id"], "format": "vertical"})[0] == 400   # a voice doesn't make videos
    st_, d = call("DELETE", f"/api/local-models/{re_['id']}")
    assert st_ == 400 and "On my Mac" in d["error"], d
    assert call("POST", "/api/local-models", {"id": re_["id"], "role": "voice"})[0] == 400   # its role can't change while a project uses it
    # a scene made on this Mac: the page's HTML goes to the project's renderer, the MP4 becomes the clip's video
    rr = ok("/api/reels", {"project_id": lp["id"], "title": "Made here", "prompts": [{"visual": "a sea"}, {"visual": "a hill", "maker": "site:kling"}]})
    c1, c2 = rr["clips"][0]["id"], rr["clips"][1]["id"]
    scene = '<div class="ps-scene" style="position:absolute;inset:0;background:url(\'/template-samples/place.svg\') center/cover"><img src="/template-samples/character-a.svg"></div>'
    assert call("POST", f"/api/reels/{rr['id']}/clips/{c1}/render", {"html": "", "duration": 2})[0] == 400
    assert call("POST", f"/api/reels/{rr['id']}/clips/{c1}/render", {"html": scene, "duration": 0})[0] == 400
    st_, d = call("POST", f"/api/reels/{rr['id']}/clips/{c2}/render", {"html": scene, "duration": 2})
    assert st_ == 400 and "online site" in d["error"], d   # that scene is made on Kling
    d = ok(f"/api/reels/{rr['id']}/clips/{c1}/render", {"html": scene, "duration": 1.5, "sig": "abc123"})
    assert d["rendered"]["sig"] == "abc123"   # what it was drawn from: Compile makes it again when that changes
    # (2026-12-04) a template's watermark layer draws the watermarks into the scene: that file isn't stamped again at Build
    wm = ok("/api/watermarks", {"name": "In scene", "kind": "text", "text": "@in", "color": "#ff0000", "place": {"x": 50, "y": 50, "size": 20, "opacity": 100}})["id"]
    ok(f"/api/reels/{rr['id']}/clips/{c1}", {"brand": {"marks": [{"mark": wm}]}})
    red = lambda: region(ctx["data"] / "work" / "reels" / reel(rr["id"])["folder"] / "final.mp4", 160, 800, 760, 320)
    def made(**extra):
        d = ok(f"/api/reels/{rr['id']}/clips/{c1}/render", {"html": scene, "duration": 1.5, "sig": "abc123", **extra})
        ok(f"/api/reels/{rr['id']}/clips/{c2}", {"edit": {"skip": True}})
        for _ in range(60):   # (the new file is read first)
            code, said = call("POST", f"/api/reels/{rr['id']}/build?wait=1")
            if code != 409: break
            time.sleep(0.5)
        assert code == 200, said
        return d, red()
    stamped, with_stamp = made()
    assert "marked_file" not in stamped["rendered"], stamped["rendered"]
    drawn, without = made(watermarks_drawn=True, sig_plain="plain1")
    assert drawn["rendered"]["sig_plain"] == "plain1" and drawn["original_file"].endswith(drawn["rendered"]["marked_file"]), drawn["rendered"]
    assert with_stamp != without, "the watermark is stamped on a plain scene, and not a second time on one drawn with it"
    ok(f"/api/reels/{rr['id']}/clips/{c1}", {"brand": None})
    ok(f"/api/reels/{rr['id']}/clips/{c2}", {"edit": None})
    ok(f"/api/watermarks/{wm}", method="DELETE")
    tpl = ok("/api/templates", {"name": "TEST marked tpl", "from": state()["templates"]["templates"][0]["id"]})
    kept = ok("/api/templates", {"id": tpl["id"], "cast": {"layers": {"watermark": {"x": 20, "y": 30, "size": 25, "opacity": 60, "z": 3}}}})
    assert kept["cast"]["layers"]["watermark"]["z"] == 3, kept.get("cast")
    assert call("POST", "/api/templates", {"id": tpl["id"], "cast": {"layers": {"watermark": {"size": 200}}}})[0] == 400
    assert call("POST", "/api/templates", {"id": tpl["id"], "cast": {"layers": {"watermark": {"rotate": 1}}}})[0] == 400
    ok(f"/api/templates/{tpl['id']}", method="DELETE")
    # a background video (Catalog → Videos) is cut to the scene's length and sent as a file, never inside the HTML
    bv = ok_raw("/api/videos/upload?name=Render%20bg&quality=360", ctx["videos"]["wide"])
    vscene = f'<div class="ps-scene"><div class="bg"><video data-start="0" data-duration="1.5" muted playsinline src="/{urllib.parse.quote(bv["url"])}#t=0.5"></video></div></div>'
    d = ok(f"/api/reels/{rr['id']}/clips/{c1}/render", {"html": vscene, "duration": 1.5})
    assert d["rendered"]["renderer"] == re_["id"], d
    ok(f"/api/videos/{bv['id']}?force=1", method="DELETE")
    # (2026-12-03) a 3D character in a scene (the 3D player add-on): its model, the player and three.js go inside the page
    glb = make_test_glb(ctx)
    if glb:
        up = ok_raw("/api/3d-player/upload?name=Render%20model", glb)
        tscene = f'<div class="ps-scene"><div class="c"><img src="/template-samples/character-a.svg" data-ps3d="/user-data/{up["file"]}" data-ps3d-moves="[]"></div></div>'
        d3 = ok(f"/api/reels/{rr['id']}/clips/{c1}/render", {"html": tscene, "duration": 1.5})
        assert d3["rendered"]["renderer"] == re_["id"], d3
        bad3 = tscene.replace(up["file"], "media/images/models/../../../settings.txt")
        st_, d3 = call("POST", f"/api/reels/{rr['id']}/clips/{c1}/render", {"html": bad3, "duration": 1.5})
        assert st_ == 502 and ("3D model was not put inside" in d3["error"] or "pictures were not put inside" in d3["error"]), (st_, d3)   # a path outside the models folder is left alone, never read
        # (code review 2026-12-08 #35) a model too big for the renderer: a warning when it's added, a clear refusal when rendered
        big = ctx["data"].parent / "big-model.glb"
        big.write_bytes(b"glTF" + os.urandom(16_000_000))   # (random bytes don't squeeze: about 21 MB packed)
        upb = ok_raw("/api/3d-player/upload?name=Big%20model", big)
        big.unlink()
        assert "can't be made" in upb.get("warning", ""), upb
        st_, d3 = call("POST", f"/api/reels/{rr['id']}/clips/{c1}/render", {"html": tscene.replace(up["file"], upb["file"]), "duration": 1.5})
        assert st_ == 502 and "too big to render together" in d3["error"], (st_, d3)
    assert d["rendered"]["renderer"] == re_["id"] and d["rendered"]["width"] == 1080 and d["rendered"]["height"] == 1920 and not d.get("rendering"), d
    wait(lambda: reel(rr["id"])["clips"][0]["status"] == "ready", "rendered clip processed", 60)
    cl = reel(rr["id"])["clips"][0]
    assert cl["original"].startswith(f"downloads/{re_['id']}/") and abs(cl["duration"] - 1.5) < 0.2 and cl["source_site"] == re_["id"], cl
    # (2026-12-03) a scene made while a video builds waits its turn in the build queue, shows there, and can be taken out while it waits
    import threading
    qv = new_reel("cinematic-nature", "TEST scene queue", ("a",))
    import_and_wait(qv, 0, make_video(ctx["data"].parent / "sq-long.mp4", 1080, 1920, secs=20))
    ok(f"/api/reels/{qv['id']}/build")
    wait(lambda: ok(f"/api/reels/{qv['id']}/progress", method="GET")["state"] == "running", "video building", timeout=20)
    qv2 = new_reel("cinematic-nature", "TEST scene queue 2", ("a",))   # a video waiting: the scene goes ahead of it
    import_and_wait(qv2, 0, make_video(ctx["data"].parent / "sq-short.mp4", 540, 960, secs=2))
    ok(f"/api/reels/{qv2['id']}/build")
    got = {}
    def ask(tag):
        got[tag] = call("POST", f"/api/reels/{rr['id']}/clips/{c1}/render", {"html": scene, "duration": 1})
        got[tag + "-other"] = reel(qv2["id"]).get("final")   # the waiting video isn't built yet when the scene is made
    th = threading.Thread(target=ask, args=("first",)); th.start()
    key = f"{rr['id']}--{c1}"
    wait(lambda: any(j.get("kind") == "scene" for j in ok("/api/builds", method="GET")["jobs"]), "scene in line", timeout=10)
    jobs = ok("/api/builds", method="GET")["jobs"]
    sj = next(j for j in jobs if j.get("kind") == "scene")
    assert sj["state"] == "queued" and sj["position"] == 2 and sj["clip"] == c1 and sj["scene"] == "“Clip 1”" and jobs[0]["video"] == qv["id"], jobs
    assert [j["video"] for j in jobs] == [qv["id"], rr["id"], qv2["id"]] and jobs[2]["position"] == 3, jobs   # ahead of the waiting video
    assert ok(f"/api/reels/{qv2['id']}/progress", method="GET")["now"].endswith("3rd in line")
    assert "rendering" not in reel(rr["id"])["clips"][0]   # not marked as being made while it only waits
    assert ok(f"/api/reels/{qv['id']}/progress", method="GET")["state"] == "running"   # the video's own progress is untouched
    st_, d = call("POST", f"/api/reels/{rr['id']}/clips/{c1}/render", {"html": scene, "duration": 1})
    assert st_ == 409 and "already" in d["error"], d   # in line once
    ok(f"/api/builds/{key}", method="DELETE")   # taken out while it waits
    th.join(20)
    assert got["first"][0] == 409 and "Cancelled" in got["first"][1]["error"], got
    th = threading.Thread(target=ask, args=("second",)); th.start()   # asked again: made once the video has built
    wait(lambda: ok(f"/api/reels/{qv['id']}/progress", method="GET")["state"] == "done", "video built", timeout=120)
    th.join(60)
    assert got["second"][0] == 200 and got["second"][1]["rendered"]["duration"] == 1, got["second"]
    assert not got["second-other"], "the waiting video was built before the scene"
    wait(lambda: ok(f"/api/reels/{qv2['id']}/progress", method="GET")["state"] == "done", "second video built", timeout=60)
    assert ok("/api/builds", method="GET")["jobs"] == [] and not list((ctx["data"] / "work" / "builds").rglob("*--*.json"))
    ok(f"/api/reels/{qv['id']}", method="DELETE")
    ok(f"/api/reels/{qv2['id']}", method="DELETE")
    # (2026-12-08, Ayan: "cancel build" in a clip's details) a scene being made is stopped midway: nothing is saved
    before = next(x for x in reel(rr["id"])["clips"] if x["id"] == c1)
    def ask_stop():   # (the queue videos above are gone: only the scene's own answer)
        got["stopped"] = call("POST", f"/api/reels/{rr['id']}/clips/{c1}/render", {"html": scene, "duration": 1})
    th = threading.Thread(target=ask_stop)
    scene_was, scene = scene, scene + '<i class="slow-render"></i>'
    th.start()
    wait(lambda: next(x for x in reel(rr["id"])["clips"] if x["id"] == c1).get("rendering"), "scene being made", timeout=20)
    t0 = time.time()
    ok(f"/api/builds/{key}", method="DELETE")
    th.join(20)
    scene = scene_was
    assert got["stopped"][0] == 409 and "Cancelled" in got["stopped"][1]["error"] and time.time() - t0 < 5, got["stopped"]
    after = next(x for x in reel(rr["id"])["clips"] if x["id"] == c1)
    assert not after.get("rendering") and after.get("rendered") == before.get("rendered") and after.get("original") == before.get("original"), after
    assert ok("/api/builds", method="GET")["jobs"] == []
    assert ok(f"/api/reels/{rr['id']}/clips/{c1}/render", {"html": scene, "duration": 1})["rendered"]["duration"] == 1   # and it can be made again at once
    # a scene's voice, made here by the voice model: plain (one go) when the project or video says so; expressive (new projects) line by line with
    # emotions and pauses; word timings from the timing model; made again = the old one to Recently deleted
    assert call("POST", f"/api/reels/{rr['id']}/clips/{c1}/voice", {})[0] == 400   # no narration yet
    for bad in ({"intensity": 2}, {"speed": 3}, {"pause_after": -1}, {"emotion": 5}, {"lines": "x"}, {"lines": [{"text": ""}]}, {"lines": [{"text": "a", "speed": 9}]}):
        assert call("POST", f"/api/reels/{rr['id']}/clips/{c1}", bad)[0] == 400, bad
    ok(f"/api/reels/{rr['id']}/clips/{c1}", {"narration": "One. Two! Three [pause 0.5] four"})
    ok(f"/api/reels/{rr['id']}", {"voice_style": "plain"})   # its new project speaks expressively; this video is set to plain
    d = ok(f"/api/reels/{rr['id']}/clips/{c1}/voice", {})
    vo = d["voice"]
    assert vo["style"] == "plain" and vo["lines"] == 1 and vo["model"] == v["id"] and 0.9 < vo["duration"] < 1.2, vo
    a1 = next(x for x in state()["audio"] if x["id"] == vo["audio"])
    assert ok(f"/api/audio/{vo['audio']}", {"tags": "Banana, voice"})["tags"] == ["banana", "voice"]
    assert call("POST", f"/api/audio/{vo['audio']}", {"tags": ["x" * 31]})[0] == 400
    assert a1["kind"] == "voice" and a1["reel"] == rr["id"] and a1["clip"] == c1 and a1["name"].endswith("scene 1 voice"), a1
    # the words are the script's, whisper only times them (it heard "Hello there": 2 words for 4, so spread over 0.1–0.9 s)
    assert [w["word"] for w in vo["words"]] == ["One.", "Two!", "Three", "four"] and vo["words"][0]["start"] == 0.1 and vo["words"][-1]["end"] == 0.9, vo["words"]
    ok(f"/api/reels/{rr['id']}/clips/{c1}", {"narration": "दिल धड़कता"})   # as many words as whisper heard: each takes its time
    # (2026-12-01) Needs remake: kept until the voice is made again (any way), then off; true or false only
    assert call("POST", f"/api/reels/{rr['id']}/clips/{c1}", {"voice_remake": "yes"})[0] == 400
    ok(f"/api/reels/{rr['id']}/clips/{c1}", {"voice_remake": True})
    assert next(x for x in reel(rr["id"])["clips"] if x["id"] == c1)["voice_remake"] is True
    vw = ok(f"/api/reels/{rr['id']}/clips/{c1}/voice", {})["voice"]["words"]
    assert "voice_remake" not in next(x for x in reel(rr["id"])["clips"] if x["id"] == c1)
    # (2026-12-01) the new voice is in the scene's own file too (it used to be only in memory, and a restart brought the old one back)
    cf = next(p for p in Path(ctx["data"]).rglob(f"clips/{c1}.json") if p.is_file() and "versions" not in p.parts)
    assert json.loads(cf.read_text())["voice"]["audio"] == next(x for x in reel(rr["id"])["clips"] if x["id"] == c1)["voice"]["audio"], cf
    # a voice whose recording is gone is flagged (Compile makes it again; a build refuses until then)
    va = next(x for x in reel(rr["id"])["clips"] if x["id"] == c1)["voice"]["audio"]
    assert not next(x for x in reel(rr["id"])["clips"] if x["id"] == c1).get("voice_missing")
    st_, _ = call("DELETE", f"/api/audio/{va}?force=1")
    assert st_ == 200, st_
    assert next(x for x in reel(rr["id"])["clips"] if x["id"] == c1).get("voice_missing") is True
    ok(f"/api/reels/{rr['id']}/clips/{c1}", {"narration": "दिल धड़कता है"})   # its words changed: Needs remake turns on by itself
    assert next(x for x in reel(rr["id"])["clips"] if x["id"] == c1).get("voice_remake") is True
    ok(f"/api/reels/{rr['id']}/clips/{c1}", {"narration": "दिल धड़कता", "voice_remake": False})   # unless the edit says otherwise
    assert "voice_remake" not in next(x for x in reel(rr["id"])["clips"] if x["id"] == c1)
    assert vw == [{"word": "दिल", "start": 0.1, "end": 0.5}, {"word": "धड़कता", "start": 0.5, "end": 0.9}], vw
    # (2026-12-02) a built video has its scenes' voices mixed in: making one again marks it out of date (it used to stay
    # "built", so the finished video kept the old voice with nothing saying so)
    one = ok("/api/reels", {"project_id": lp["id"], "title": "Voice then build", "prompts": [{"visual": "a sea", "maker": "site:kling"}]})
    ok(f"/api/reels/{one['id']}/clips/{one['clips'][0]['id']}", {"narration": "One two"})
    import_and_wait(one, 0, ctx["videos"]["tall"])
    ok(f"/api/reels/{one['id']}/build?wait=1")   # (this group has its own "built" further down)
    assert not reel(one["id"]).get("final_stale"), reel(one["id"]).get("final_stale")
    ok(f"/api/reels/{one['id']}/clips/{one['clips'][0]['id']}/voice", {})
    assert reel(one["id"])["final_stale"] is True
    # (2026-12-02) the voice volume: 50–300 %, per video (else the project's); changing it marks the build out of date,
    # and the built voice is louder; "loudness" off or normal
    def mean_db(rid):
        f = Path(ctx["data"]) / reel(rid)["final"]
        out = subprocess.run(["ffmpeg", "-hide_banner", "-i", str(f), "-af", "volumedetect", "-f", "null", "-"], capture_output=True, text=True).stderr
        return float(re.search(r"mean_volume: (-?[\d.]+) dB", out).group(1))
    for bad in ({"voice_volume": 20}, {"voice_volume": 400}, {"voice_volume": "loud"}, {"loudness": "max"}):
        assert call("POST", f"/api/reels/{one['id']}", bad)[0] == 400, bad
    ok(f"/api/reels/{one['id']}", {"audio": {"clip_volume": 0}})   # only the voice, to measure it
    ok(f"/api/reels/{one['id']}/build?wait=1")
    quiet = mean_db(one["id"])
    ok(f"/api/reels/{one['id']}", {"voice_volume": 250})
    assert reel(one["id"])["final_stale"] is True
    ok(f"/api/reels/{one['id']}/build?wait=1")
    loud = mean_db(one["id"])
    assert loud > quiet + 4, (quiet, loud)
    ok(f"/api/projects", {"id": lp["id"], "voice_volume": 150, "loudness": "normal"})
    ok(f"/api/reels/{one['id']}", {"voice_volume": None})   # back to the project's
    ok(f"/api/reels/{one['id']}/build?wait=1")
    ok(f"/api/projects", {"id": lp["id"], "voice_volume": None, "loudness": None})
    ok(f"/api/reels/{one['id']}", method="DELETE")
    ok(f"/api/reels/{rr['id']}/clips/{c1}", {"narration": "One. Two! Three [pause 0.5] four"})
    assert call("POST", f"/api/reels/{rr['id']}", {"voice_style": "loud"})[0] == 400
    ok(f"/api/reels/{rr['id']}", {"voice_style": "expressive"})
    vo2 = ok(f"/api/reels/{rr['id']}/clips/{c1}/voice", {})["voice"]
    assert vo2["style"] == "expressive" and vo2["lines"] == 4 and 4.8 < vo2["duration"] < 5.3, vo2   # 4 pieces of 1 s, pauses 0.25 + 0.25 + 0.5
    assert vo["audio"] not in {x["id"] for x in state()["audio"]} and any(x["meta"].get("id") == vo["audio"] for x in ok("/api/bin", method="GET")["items"])
    ok(f"/api/reels/{rr['id']}/clips/{c1}", {"lines": [{"text": "Hi", "emotion": "sad", "pause_after": 1}, {"text": "there", "emotion": "excited", "intensity": 0.5}], "pause_after": 0.5})
    vo3 = ok(f"/api/reels/{rr['id']}/clips/{c1}/voice", {})["voice"]
    assert vo3["lines"] == 2 and 3.3 < vo3["duration"] < 3.8, vo3   # sad is slower, so a little longer; 1 s pause between, 0.5 s after
    # the scene lasts as long as its voice (+0.8 s) until its length is set by hand
    cl = reel(rr["id"])["clips"][0]
    assert cl["length"] == round(vo3["duration"] + 0.8, 1) and cl.get("length_auto") is True, cl.get("length")
    ok(f"/api/reels/{rr['id']}/clips/{c1}", {"length": cl["length"]})   # sent again unchanged: still follows the voice
    assert reel(rr["id"])["clips"][0].get("length_auto") is True
    # (code review 2026-12-08 #3) made again by the voice model with a voice piece after it: the piece stays in the
    # scene's automatic length (it used to drop to the new voice alone + 0.8 s, cutting the piece off)
    ptone = ctx["data"].parent / "lm-piece.wav"
    subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", "sine=f=350:duration=1.5", str(ptone)], check=True)
    st_, pa = call("POST", "/api/audio/upload?kind=voice&name=TEST%20lm%20piece", raw=ptone.read_bytes(), headers={"X-Filename": "piece.wav"})
    assert st_ == 200, pa
    pc = ok(f"/api/reels/{rr['id']}/clips/{c1}/voice-more", {"pieces": [{"audio": pa["id"], "start": "after", "offset": 0.2}]})["voice_more"][0]
    vo4 = ok(f"/api/reels/{rr['id']}/clips/{c1}/voice", {})["voice"]
    cl = reel(rr["id"])["clips"][0]
    want = round(vo4["duration"] + 0.15 + 0.2 + pc["duration"] + 0.65, 1)
    assert cl.get("length_auto") is True and abs(cl["length"] - want) < 0.11 and cl["length"] > round(vo4["duration"] + 0.8, 1) + 1, (cl["length"], want, vo4["duration"])
    ok(f"/api/reels/{rr['id']}/clips/{c1}/voice-more", {"pieces": []})
    ok(f"/api/reels/{rr['id']}/clips/{c1}", {"length": 9})
    ok(f"/api/reels/{rr['id']}/clips/{c1}/voice", {})
    cl = reel(rr["id"])["clips"][0]
    assert cl["length"] == 9 and not cl.get("length_auto"), cl.get("length")
    # Build mixes each scene's voice in at its scene (the clip's own sound muted here, so only the voice is heard)
    ok(f"/api/reels/{rr['id']}", {"audio": {"clip_volume": 0, "tracks": []}})
    built = ok(f"/api/reels/{rr['id']}/build?wait=1", {})
    vd = subprocess.run(["ffmpeg", "-v", "info", "-i", str(ctx["data"] / built["final"]), "-af", "volumedetect", "-f", "null", "-"], capture_output=True, text=True).stderr
    peak = float(re.search(r"max_volume: (-?[0-9.]+) dB", vd).group(1))
    assert peak > -30, vd[-400:]   # the voice is in the finished video
    # background music: one track under the whole video, looped and quiet; checked, mixed in at Build, and taken away
    bg = reel(rr["id"])["clips"][0]["voice"]["audio"]
    for bad in ({"id": "nope"}, {"id": bg, "volume": 150}, {"id": bg, "fade_in": 20}, "loud"):
        assert call("POST", f"/api/reels/{rr['id']}", {"background_music": bad})[0] == 400, bad
    ok(f"/api/reels/{rr['id']}", {"background_music": {"id": bg, "volume": 12, "fade_in": 1, "fade_out": 2}})
    assert reel(rr["id"])["background_music"]["volume"] == 12
    ok(f"/api/reels/{rr['id']}/build?wait=1", {})
    ok(f"/api/reels/{rr['id']}", {"background_music": None})
    assert "background_music" not in reel(rr["id"])
    ok(f"/api/reels/{rr['id']}", {"audio": None})
    # the project's own emotion table
    for bad in ({"emotions": {"Bad Name": {}}}, {"emotions": {"x": {"speed": 5}}}, {"emotions": "x"}):
        assert call("POST", "/api/projects", {"id": lp["id"], **bad})[0] == 400, bad
    ok("/api/projects", {"id": lp["id"], "emotions": {"hopeful": {"speed": 1.04, "pitch": 1, "pause": 0.3}}})
    pj = next(x for x in state()["projects"] if x["id"] == lp["id"])
    assert pj["emotions"]["hopeful"] == {"speed": 1.04, "pitch": 1.0, "volume": 0.0, "reverb": 0.0, "pause": 0.3} and "excited" in state()["voice_emotions"], pj["emotions"]
    ok(f"/api/reels/{rr['id']}", {"voice_style": None})
    ok(f"/api/reels/{rr['id']}", method="DELETE")
    ok(f"/api/projects/{lp['id']}", method="DELETE")
    for x in (v, ti, re_):
        ok(f"/api/local-models/{x['id']}", method="DELETE")   # stops it; its folder stays
    assert (folder / "serve.py").exists() and not state()["local_models"]


RIGGED = ('<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 200 400"><g id="ps-leg-l" data-pivot="89 252"><rect x="79" y="248" width="20" height="130"/></g>'
          '<g id="ps-head" data-pivot="100 146"><circle cx="100" cy="92" r="46" fill="url(#skin)"/><g id="ps-eyes"><circle cx="83" cy="95" r="5"/></g>'
          '<path id="ps-mouth-closed" d="M89 119 Q100 128 111 119"/><g id="ps-mouth-open" style="opacity:0"><ellipse cx="100" cy="121" rx="9" ry="7"/></g></g>'
          '<defs><linearGradient id="skin"><stop offset="0" stop-color="#e3ad78"/></linearGradient></defs></svg>')


def t_svg_images(ctx):
    """SVG and code images: pasted or uploaded SVG kept as it is but cleaned of anything that could run, tags, rigged
    characters recognised, served with a no-scripts policy, and usable as a story item's picture."""
    bad = '<svg xmlns="http://www.w3.org/2000/svg"><script>alert(1)</script><rect onclick="x()" width="5" height="5" fill="url(http://evil.example/x)"/><a href="javascript:alert(2)"><text>x</text></a><foreignObject><div>x</div></foreignObject></svg>'
    for b in ({"name": "", "svg": RIGGED}, {"name": "x", "svg": "<html></html>"}, {"name": "x", "svg": RIGGED, "tags": ["a" * 31]}, {"name": "x", "svg": RIGGED, "tags": [str(i) for i in range(13)]}):
        assert call("POST", "/api/images/code", b)[0] == 400, b
    d = ok("/api/images/code", {"name": "Bad one", "svg": bad, "tags": "Thing,  prop , thing"})
    text = (ctx["data"] / d["file"]).read_text()
    for gone in ("<script", "onclick", "javascript:", "evil.example", "foreignObject"):
        assert gone not in text, (gone, text)
    assert d["kind"] == "svg" and d["tags"] == ["thing", "prop"] and not d.get("rig") and d["file"].startswith("media/images/library/") and d["file"].endswith(".svg"), d
    r = urllib.request.urlopen(f"{B}/user-data/{d['file']}")
    assert r.headers["Content-Type"] == "image/svg+xml" and "default-src 'none'" in r.headers["Content-Security-Policy"]
    # (code review 2026-12-08 #2) a processing instruction or CDATA block can't carry a tag through, nor a handler after a "/"
    pi = ('<svg xmlns="http://www.w3.org/2000/svg"><?x a="><img src=&quot;x&quot;/onerror=document.body.dataset.pwned=1>"?>'
          '<style><![CDATA[rect{fill:red} </style><img src=x onerror=alert(3)>]]></style><rect/onload=alert(4) width="5" height="5"/></svg>')
    t = (ctx["data"] / ok("/api/images/code", {"name": "PI one", "svg": pi})["file"]).read_text()
    for gone in ("<?", "<img", "onerror", "onload", "CDATA"):
        assert gone not in t, (gone, t)
    assert "rect{fill:red}" in t and "&lt;img" in t and "<rect" in t, t
    c = ok("/api/images/code", {"name": "Rigged one", "svg": RIGGED, "tags": ["character", "rigged"]})
    assert c["rig"] == ["leg-l", "head", "eyes", "mouth-closed", "mouth-open"], c
    kept = (ctx["data"] / c["file"]).read_text()
    assert 'data-pivot="100 146"' in kept and "url(#skin)" in kept and 'style="opacity:0"' in kept, kept
    ok(f"/api/images/{c['id']}", {"tags": "character, kid"})
    assert next(x for x in state()["images"] if x["id"] == c["id"])["tags"] == ["character", "kid"]   # the "rigged" tag is given when it's added; the owner may take it off
    # an uploaded .svg file is kept as SVG (never turned into a JPEG)
    st_, up = call("POST", "/api/images/upload?name=Up&tags=place", raw=RIGGED.encode(), headers={"X-Filename": "up.svg"})
    assert st_ == 200 and up["file"].endswith(".svg") and up["tags"] == ["place", "rigged"] and up["rig"], up
    # a story item takes one of your images as its picture (an SVG stays an SVG)
    p = ok("/api/projects", {"name": "SVG story", "topic": "t", "site": "kling", "format": "vertical"})
    rr = ok("/api/reels", {"project_id": p["id"], "title": "S", "prompts": [{"visual": "x", "characters": ["Meera"]}]})
    item = reel(rr["id"])["images"][0]
    assert call("POST", f"/api/reels/{rr['id']}/images/{item['id']}/image?from_image=nope", {})[0] == 400
    ok(f"/api/reels/{rr['id']}/images/{item['id']}/image?from_image={c['id']}", {})
    pic = reel(rr["id"])["images"][0]["image"]
    assert pic.endswith(".svg") and "ps-mouth-open" in (ctx["data"] / pic).read_text(), pic
    # a scene's own pictures (Clip tab → Pictures in this scene): checked, used by its template check and its spec
    cid = reel(rr["id"])["clips"][0]["id"]
    base = f"/api/reels/{rr['id']}/clips/{cid}"
    for bad in ({"images": {"place": "img-nope"}}, {"images": {"characters": "x"}}, {"images": {"sky": c["id"]}},
                {"images": {"characters": [c["id"]] * 21}}, {"images": {"things": ["img-nope"]}}, {"images": "x"}):
        assert call("POST", base, bad)[0] == 400, bad
    own_for(base, pics=[up["id"], c["id"], d["id"]])
    ok(base, {"template": "Talking character", "images": {"place": up["id"], "characters": [c["id"]], "things": [d["id"]]}})
    cl = reel(rr["id"])["clips"][0]
    assert cl["images"] == {"place": up["id"], "characters": [c["id"]], "things": [d["id"]]} and cl["template_check"] == [], cl
    spec = ok(base + "/template-spec", method="GET")["scene"]
    assert spec["characters"][0]["name"] == "Rigged one" and spec["places"][0]["picture"].endswith(".svg") and spec["things"][0]["name"] == "Bad one", spec
    # a thing's own size in this scene (50–200 %); all 100 = as the template says, so not kept
    for bad in ({"thing_sizes": [40]}, {"thing_sizes": [100] * 31}, {"thing_sizes": "big"}, {"thing_sizes": ["x"]}):
        assert call("POST", base, {"images": {"things": [d["id"]], **bad}})[0] == 400, bad
    assert call("POST", base, {"images": {"things": [d["id"]] * 31}})[0] == 400   # at most 30 things (spread out as best they fit)
    ok(base, {"images": {"things": [d["id"]] * 10, "thing_sizes": [100, 80, 80, 80, 120, 90, 90, 90, 90, 90]}})
    ok(base, {"images": {"things": [d["id"]], "thing_sizes": [150]}})
    assert reel(rr["id"])["clips"][0]["images"] == {"things": [d["id"]], "thing_sizes": [150]}
    ok(base, {"images": {"thing_sizes": [100, 100, 100]}})
    assert "images" not in reel(rr["id"])["clips"][0]
    ok(base, {"images": {"thing_sizes": [100, 125]}})   # with the story's things
    assert reel(rr["id"])["clips"][0]["images"] == {"thing_sizes": [100, 125]}
    # where an image's drawing really is (measured by the page), kept with it; checked; null takes it away
    for bad in ({"x": -0.1, "y": 0, "w": 0.5, "h": 0.5, "ar": 1}, {"x": 0.8, "y": 0, "w": 0.5, "h": 0.5, "ar": 1}, {"x": 0, "y": 0, "w": 0, "h": 0.5, "ar": 1}, {"x": 0, "y": 0, "w": 0.5, "h": 0.5, "ar": 0}):
        assert call("POST", f"/api/images/{d['id']}", {"fit": bad})[0] == 400, bad
    ok(f"/api/images/{d['id']}", {"fit": {"x": 0.1, "y": 0.2, "w": 0.6, "h": 0.5, "ar": 1.5, "v": 1}})
    assert next(x for x in state()["images"] if x["id"] == d["id"])["fit"] == {"x": 0.1, "y": 0.2, "w": 0.6, "h": 0.5, "ar": 1.5, "v": 1}
    ok(f"/api/images/{d['id']}", {"fit": None})
    assert "fit" not in next(x for x in state()["images"] if x["id"] == d["id"])
    ok(base, {"images": {}})
    assert "images" not in reel(rr["id"])["clips"][0]
    ok(base, {"pictures": {"thing_sizes": [100, 90]}})   # the older name still works
    assert reel(rr["id"])["clips"][0]["images"] == {"thing_sizes": [100, 90]} and "pictures" not in reel(rr["id"])["clips"][0]
    ok(base, {"images": {}})
    ok(f"/api/reels/{rr['id']}", method="DELETE")
    ok(f"/api/projects/{p['id']}", method="DELETE")
    for x in (d, c, up):
        ok(f"/api/images/{x['id']}", method="DELETE")
    assert not (ctx["data"] / c["file"]).exists()
    # the built-in character blocks that move a rigged character
    BL = {b["id"]: b for b in state()["templates"]["blocks"]}
    assert {"talking", "wave-hello", "walk-in"} <= set(BL) and all(BL[k]["instruction"] for k in ("talking", "wave-hello", "walk-in"))
    assert any(t["id"] == "talking-character" for t in state()["templates"]["templates"])


def t_videos(ctx):
    """Catalog → Videos: uploads and Commons videos kept at the quality asked for (short side), without sound, only the
    part kept, with a still; Commons' smallest good-enough copy is downloaded; project and video Videos lists; a scene's
    bg (video, start, motion) checked; export/import by name; delete asks when used, then Recently deleted."""
    wide = ctx["videos"]["wide"]
    assert call("POST", "/api/videos/upload?quality=999", raw=wide.read_bytes(), headers={"X-Filename": "w.mp4"})[0] == 400
    assert call("POST", "/api/videos/upload?quality=480&length=9999", raw=wide.read_bytes(), headers={"X-Filename": "w.mp4"})[0] == 400
    assert call("POST", "/api/videos/upload", raw=b"not a video", headers={"X-Filename": "w.txt"})[0] == 400
    v = ok_raw("/api/videos/upload?name=Waves&quality=360&start=0.5&length=1.5&tags=sea", wide)
    assert v["id"].startswith("vid-") and v["quality"] == "360" and v["height"] == 360 and v["width"] == 640, v
    assert abs(v["duration"] - 1.5) < 0.2 and v["tags"] == ["sea"] and v["source"] == "upload" and v["poster_url"].endswith(".jpg"), v
    f = ctx["data"] / v["file"].replace("media/", "media/", 1)
    assert f.is_file() and probe(f, "stream=codec_type") == "video", probe(f, "stream=codec_type")   # no sound kept
    assert call("GET", "/" + urllib.parse.quote(v["url"]))[0] == 200 and call("GET", "/" + urllib.parse.quote(v["poster_url"]))[0] == 200
    full = ok_raw("/api/videos/upload?name=Waves%20full&quality=original", wide)
    assert full["height"] == 720 and abs(full["duration"] - 3) < 0.3, full
    assert {x["id"] for x in state()["videos"]} >= {v["id"], full["id"]} and state()["video_qualities"][0] == "original"
    ok(f"/api/videos/{v['id']}", {"name": "Sea waves", "tags": "sea, calm"})
    assert next(x for x in state()["videos"] if x["id"] == v["id"])["tags"] == ["sea", "calm"]
    # Commons videos: searched as videos, saved at a quality (its 360p copy is downloaded, not the 720p original)
    d = ok("/api/commons/search?q=clouds&type=video", method="GET")
    names = [x["title"] for x in d["results"]]
    assert names == ["File:Clouds timelapse.webm"] and d["hidden"] == 1, d   # share-alike only when asked
    x = d["results"][0]
    assert x["duration"] == 3.0 and x["sizes"] == [360, 480, 720], x
    FakeCommons.SEEN.clear()
    cv = ok("/api/videos/commons", {"title": x["title"], "quality": "360", "length": 2})["video"]
    assert any(p.endswith(".360p.vp9.webm") for p in FakeCommons.SEEN) and not any(p.endswith("Clouds_timelapse.webm") for p in FakeCommons.SEEN), FakeCommons.SEEN
    assert cv["license"] == "cc0" and cv["height"] == 360 and cv["source"] == "commons" and "wikimedia commons" not in cv["tags"] and abs(cv["duration"] - 2) < 0.2, cv
    assert ok("/api/videos/commons", {"title": x["title"], "quality": "360", "length": 2})["existing"] is True
    FakeCommons.SEEN.clear()
    ok("/api/videos/commons", {"title": x["title"], "quality": "1080"})   # more than it has: its biggest copy, not the original
    assert any(p.endswith(".720p.vp9.webm") for p in FakeCommons.SEEN), FakeCommons.SEEN
    assert call("POST", "/api/videos/commons", {"title": "File:Share sea.webm"})[0] == 400   # share-alike asks first
    assert call("POST", "/api/videos/commons", {"title": x["title"], "quality": "4k"})[0] == 400
    # a project's and a video's Videos lists; a scene's background
    p = ok("/api/projects", {"name": "Bg project", "topic": "t", "site": "kling", "format": "vertical", "videos": [v["id"]]})
    assert [x["video"] for x in p["videos"]] == [v["id"]] and p["videos"][0]["id"].startswith("v-"), p["videos"]   # a list of ids becomes video cards
    assert call("POST", "/api/projects", {"id": p["id"], "videos": ["vid-nope"]})[0] == 400
    r = new_reel(p["id"], "Bg video", ("a", "b"))
    ok(f"/api/reels/{r['id']}", {"videos": [cv["id"]]})
    assert [x["video"] for x in reel(r["id"])["videos"]] == [cv["id"]]
    c0 = r["clips"][0]["id"]
    for bad in ({"video": "vid-nope"}, {"motion": "spin"}, {"motion": ["snow", "spin"]}, {"motion": ["snow", "rain", "fog", "stars", "dust", "rays", "glow"]}, {"start": -1}, {"colour": 1}, "x"):
        assert call("POST", f"/api/reels/{r['id']}/clips/{c0}", {"bg": bad})[0] == 400, bad
    c = ok(f"/api/reels/{r['id']}/clips/{c0}", {"bg": {"video": v["id"], "start": 0.25}})
    assert c["bg"] == {"video": v["id"], "start": 0.25}, c
    c1 = r["clips"][1]["id"]
    assert ok(f"/api/reels/{r['id']}/clips/{c1}", {"bg": {"motion": "particles"}})["bg"] == {"motion": ["particles"]}   # one, or several at once
    assert ok(f"/api/reels/{r['id']}/clips/{c1}", {"bg": {"motion": ["snow", "fireflies", "parallax", "snow"]}})["bg"] == {"motion": ["snow", "fireflies", "parallax"]}
    assert "bg" not in ok(f"/api/reels/{r['id']}/clips/{c1}", {"bg": {}})
    # export names them; import takes names
    ex = ok(f"/api/reels/{r['id']}/export", method="GET")
    assert [x["video"] for x in ex["videos"]] == [cv["id"]] and ex["scenes"][0]["bg"]["video"] == "Sea waves", ex["videos"]   # cards; two saved at two qualities share a name: by id
    doc = {"videos": ["Sea waves", "No such video"], "scenes": [{"id": c0, "bg": {"video": "Waves full", "start": 1}}, {"id": c1, "bg": {"motion": "clouds"}}]}
    imp = ok(f"/api/reels/{r['id']}/import", {"doc": doc, "apply": True})
    assert any("No such video" in i["where"] for i in imp["issues"]), imp["issues"]
    rr = reel(r["id"])
    # (2026-12-01) a scene only uses the video's or project's own videos: "Waves full" was asked about and added (the default)
    assert any(i["id"] == "scenes[0].bg.video.own" and i["chosen"] == "add" for i in imp["issues"]), imp["issues"]
    assert [x["video"] for x in rr["videos"]] == [v["id"], full["id"]] and rr["clips"][0]["bg"] == {"video": full["id"], "start": 1} and rr["clips"][1]["bg"] == {"motion": ["clouds"]}, rr["clips"]
    # deleting a video that's used asks first; then it goes to Recently deleted and can come back
    st_, d = call("DELETE", f"/api/videos/{v['id']}")
    assert st_ == 409 and "Bg project" in d["error"], d
    ok(f"/api/videos/{v['id']}?force=1", method="DELETE")
    assert v["id"] not in {x["id"] for x in state()["videos"]} and not f.exists()
    item = next(x for x in ok("/api/bin", method="GET")["items"] if x["meta"].get("id") == v["id"])
    assert item["kind"] == "catalog-video"
    ok("/api/bin/restore", {"ids": [item["id"]]})
    assert v["id"] in {x["id"] for x in state()["videos"]} and f.is_file()

def t_failed_builds(ctx):
    """The Compiling page's Failed part: a compile that stopped says where (its step) and why; ✕ forgets it."""
    p = ok("/api/projects", {"name": "Fail project", "topic": "t", "site": "kling", "format": "vertical"})
    r = new_reel(p["id"], "Fail video", ("a",))
    steps = [{"label": "Generate “Moon”", "state": "done"}, {"label": "Generate “Sea”", "state": "now"}, {"label": "Join the scenes", "state": "waiting"}]
    ok(f"/api/reels/{r['id']}/progress", {"state": "failed", "error": "No try passed for “Sea”", "steps": steps})
    f = next(x for x in ok("/api/builds", method="GET")["failed"] if x["video"] == r["id"])
    assert f["step"] == "Generate “Sea”" and "No try passed" in f["error"] and f["title"] == "Fail video", f
    ok(f"/api/builds/failed/{r['id']}", method="DELETE")
    assert r["id"] not in [x["video"] for x in ok("/api/builds", method="GET")["failed"]]


def t_media_details(ctx):
    """Catalog details for pictures, sounds and videos: description, source, aliases (a search saved from adds one; old
    source tags taken off); Remove background (a local model at once, a website waited for or added by hand) kept as a
    hidden picture; Accuracy score (a local scorer, or a website's pasted answer); sample instructions; the agents guide."""
    import socket
    def free_port():
        with socket.socket() as so:
            so.bind(("127.0.0.1", 0)); return so.getsockname()[1]
    pic = ctx["data"].parent / "md.jpg"
    subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", "color=c=green:s=200x150", "-frames:v", "1", str(pic)], check=True)
    im = ok_raw("/api/images/upload?name=Green%20field", pic)
    for bad in ({"description": "x" * 2001}, {"aliases": ["y" * 101]}, {"aliases": [f"a{i}" for i in range(31)]}, {"source": "z" * 121}):
        assert call("POST", f"/api/images/{im['id']}", bad)[0] == 400, bad
    d = ok(f"/api/images/{im['id']}", {"description": "A plain green field", "source": "my camera", "aliases": "meadow, grass\nMeadow"})
    assert d["description"] == "A plain green field" and d["source"] == "my camera" and d["aliases"] == ["meadow", "grass"], d
    au = ok_raw("/api/audio/upload?name=Beep", ctx["data"].parent / "ov.mp3") if (ctx["data"].parent / "ov.mp3").exists() else None
    if au:
        assert ok(f"/api/audio/{au['id']}", {"description": "a beep", "aliases": ["tone"]})["aliases"] == ["tone"]
    vid = ok_raw("/api/videos/upload?name=Clip&quality=360", ctx["videos"]["wide"])
    assert ok(f"/api/videos/{vid['id']}", {"description": "test bars", "aliases": ["bars"]})["description"] == "test bars"
    # a search it was saved from becomes an alias; the source is a field, not a tag
    sv = ok("/api/commons/save", {"title": "File:Moon drawing.svg", "q": "full moon"})["image"]
    assert sv["aliases"] == ["full moon"] and sv["source"] == "commons" and "wikimedia commons" not in sv["tags"], sv
    idx = json.loads((ctx["data"] / "media" / "image-index.json").read_text())
    assert next(x for x in idx["images"] if x["id"] == sv["id"])["aliases"] == ["full moon"]
    # Remove background with a model on this Mac: kept as a hidden picture beside it
    folder = ctx["data"] / "models" / "stand-in-md"
    folder.mkdir(parents=True, exist_ok=True)
    (folder / "serve.py").write_text(STAND_IN_HOST)
    base = {"type": "service", "start": f"{sys.executable} serve.py --port {{port}}", "health": "/health", "idle_minutes": 10, "start_timeout": 30, "folder": "stand-in-md"}
    cut = ok("/api/local-models", {**base, "name": "Stand-in remover", "role": "cutout", "port": free_port()})
    assert call("POST", f"/api/images/{im['id']}/cutout", {"via": "nope"})[0] == 400
    cd = ok(f"/api/images/{im['id']}/cutout", {"via": cut["id"]})   # (2026-12-03) kept as its variant "No background"
    c = next(v for v in cd["image"]["variants"] if v["id"] == cd["variant"])
    assert cd["image"]["id"] == im["id"] and c["name"] == "No background" and c["transparent"] is True and c["cutout_by"] == cut["id"] and c["source"] == "background removal: Stand-in remover", c
    assert not [x for x in state()["images"] if x.get("parent") == im["id"]]   # no separate hidden picture
    # with a website: it waits for the next picture from it, or one added by hand
    site = next(x for x in state()["sites"] if x["kind"] == "background-removal" and x.get("type") == "website" and not x.get("local"))
    w = ok(f"/api/images/{im['id']}/cutout", {"via": site["id"]})
    assert w["waiting"] is True and w["url"].startswith("http") and w["image"]["cutout_wait"]["site"] == site["id"], w
    png = ctx["data"].parent / "md.png"
    subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", "color=c=black@0.0:s=60x60,format=rgba", "-frames:v", "1", str(png)], check=True)
    st_, up = call("POST", f"/api/images/{im['id']}/cutout/upload", raw=png.read_bytes(), headers={"X-Filename": "cut.png"})
    upv = next(v for v in up["image"]["variants"] if v["id"] == up["variant"]) if st_ == 200 else up
    assert st_ == 200 and upv["name"] == "No background 2" and upv["source"] == "background removal: " + site["name"], up
    assert "cutout_wait" not in next(x for x in state()["images"] if x["id"] == im["id"])
    # Accuracy score: a scorer on this Mac, then a website's answer pasted in
    sc = ok("/api/local-models", {**base, "name": "Stand-in scorer", "role": "score", "port": free_port()})
    r = ok(f"/api/images/{im['id']}/score", {"via": sc["id"]})
    assert r["score"]["score"] == 0.73 and r["score"]["sent"] == {"title": "Green field", "description": "A plain green field"} and "words" in r["score"]["output"], r
    ws = next(x for x in state()["sites"] if x["kind"] == "scoring" and not x.get("local") and "video" in x["media"])   # a scorer for videos
    assert call("POST", f"/api/videos/{vid['id']}/score", {"via": ws["id"]})[0] == 400   # paste what it said
    r = ok(f"/api/videos/{vid['id']}/score", {"via": ws["id"], "output": "CLIP score: 31.4"})
    assert r["score"]["score"] == 31.4 and r["accuracy"][0]["by_name"] == ws["name"], r
    assert call("POST", f"/api/images/{im['id']}/score", {"via": cut["id"]})[0] == 400   # not a scorer
    assert len(next(x for x in state()["images"] if x["id"] == im["id"])["accuracy"]) == 1
    for m in (cut, sc):
        ok(f"/api/local-models/{m['id']}/stop"); ok(f"/api/local-models/{m['id']}", method="DELETE")
    # what scorers and removers work on (Connections → Video / Image / Audio based): from the line's name, its note, or the owner's choice
    sites = {x["name"]: x for x in state()["sites"]}
    assert sites["CLIPScore"]["media"] == ["image"] and sites["VBench Leaderboard"]["media"] == ["video"] and sites["Audiobox Aesthetics"]["media"] == ["audio"], [sites[n]["media"] for n in ("CLIPScore", "VBench Leaderboard", "Audiobox Aesthetics")]
    assert sites["Hugging Face Spaces API"]["media"] == ["image", "video", "audio"] and sites["remove.bg"]["media"] == ["image"]
    vr = [x for x in state()["sites"] if x["kind"] == "background-removal" and x["media"] == ["video"]]
    assert vr, "video background removers"
    assert call("POST", f"/api/images/{im['id']}/cutout", {"via": vr[0]["id"]})[0] == 400   # a video remover, not for pictures
    assert call("POST", f"/api/images/{im['id']}/score", {"via": sites["VBench Leaderboard"]["id"], "output": "1"})[0] == 400   # scores videos, not pictures
    assert ok(f"/api/images/{im['id']}/score", {"via": sites["Hugging Face Spaces API"]["id"], "output": "0.5"})["score"]["score"] == 0.5
    own = ok("/api/sites", {"name": "TEST my audio scorer (delete me)", "url": "https://example.org/score", "kind": "scoring", "media": "audio"})
    assert own["media"] == ["audio"] and next(x for x in state()["sites"] if x["id"] == own["id"])["media"] == ["audio"]
    assert call("POST", "/api/sites", {"name": "TEST bad (delete me)", "url": "https://example.org/x", "kind": "scoring", "media": "smell"})[0] == 400
    ok(f"/api/sites/{own['id']}", method="DELETE")
    lmv = ok("/api/local-models", {**base, "name": "Stand-in video remover", "role": "cutout", "port": free_port(), "media": ["video"]})
    assert lmv["media"] == ["video"] and next(x for x in state()["sites"] if x["id"] == lmv["id"])["media"] == ["video"]
    assert call("POST", f"/api/images/{im['id']}/cutout", {"via": lmv["id"]})[0] == 400
    ok(f"/api/local-models/{lmv['id']}", method="DELETE")
    # hidden: pictures, sounds and videos alike
    for kind, item in (("images", im), ("videos", vid)) + ((("audio", au),) if au else ()):
        assert ok(f"/api/{kind}/{item['id']}", {"hidden": True})["hidden"] is True
        assert "hidden" not in ok(f"/api/{kind}/{item['id']}", {"hidden": False})
    # sample instructions and the agents guide (the agents/ folder, main.md first)
    smp = ok("/api/instructions/samples", method="GET")["samples"]
    assert len(smp) >= 20 and all(x["title"] and x["text"] and x["group"] for x in smp), smp[:2]
    ok("/api/instructions", {"title": smp[0]["title"], "text": smp[0]["text"], "group": smp[0]["group"], "by": "sample"})
    assert next(x for x in ok("/api/instructions/samples", method="GET")["samples"] if x["title"] == smp[0]["title"])["have"] is True
    g = ok("/api/docs/agents", method="GET")
    assert g["files"][:3] == ["main.md", "user-instructions.md", "rules.md"] and g["text"].startswith("# Pixel Studios: guide for AI agents (start here)"), g["files"]
    assert "sample-user-instructions.md" in g["files"] and "## Rules" in g["text"]


def t_generate(ctx):
    """Cards got from a prompt (card.gen): a picture card (a video's or project's character, place or thing) or a video
    card; a search's results tried in order, scored by a scorer on this Mac (kept only at or above the threshold), the
    background removed for a thing, the last one kept or a stop when none passes; kept in the Catalog (description =
    prompt, tagged auto generated, its source not a tag) and linked to the card; a video's gen_due lists what to make."""
    import socket
    def free_port():
        with socket.socket() as so:
            so.bind(("127.0.0.1", 0)); return so.getsockname()[1]
    folder = ctx["data"] / "models" / "stand-in-gen"
    folder.mkdir(parents=True, exist_ok=True)
    (folder / "serve.py").write_text(STAND_IN_HOST)
    base = {"type": "service", "start": f"{sys.executable} serve.py --port {{port}}", "health": "/health", "idle_minutes": 10, "start_timeout": 30, "folder": "stand-in-gen"}
    sc = ok("/api/local-models", {**base, "name": "Gen scorer", "role": "score", "port": free_port()})   # always 0.73
    vsc = ok("/api/local-models", {**base, "name": "Gen video scorer", "role": "score", "port": free_port(), "media": ["video"]})
    cut = ok("/api/local-models", {**base, "name": "Gen remover", "role": "cutout", "port": free_port()})
    gens = {g["id"]: g for g in state()["generators"]}
    assert {"wikimedia-commons", "openverse-images", "lottiefiles", "wikimedia-commons-videos"} <= set(gens) and gens["wikimedia-commons-videos"]["medium"] == "video", gens
    p = ok("/api/projects", {"name": "Gen project", "topic": "t", "site": "kling", "format": "vertical"})
    r = new_reel(p["id"], "Gen video", ("a", "b"))
    imgs = f"/api/reels/{r['id']}/images"
    place = ok(imgs, {"kind": "place", "name": "The moon", "notes": ""})   # a card with no picture yet
    for bad in ({"prompt": "", "via": "wikimedia-commons"}, {"prompt": "moon", "via": "kling"}, {"prompt": "moon", "via": "wikimedia-commons-videos"}, {"prompt": "moon", "via": "lottiefiles"},
                {"prompt": "moon", "via": "wikimedia-commons", "tries": 9}, {"prompt": "moon", "via": "wikimedia-commons", "score": {"via": cut["id"], "threshold": 1}},
                {"prompt": "moon", "via": "wikimedia-commons", "cutout": {"via": cut["id"]}}):
        assert call("POST", imgs, {"id": place["id"], "gen": bad})[0] == 400, bad
    # a scene names the card before it has its picture
    cid = r["clips"][0]["id"]
    assert ok(f"/api/reels/{r['id']}/clips/{cid}", {"images": {"place": place["id"]}})["images"]["place"] == place["id"]
    assert call("POST", f"/api/reels/{r['id']}/clips/{cid}", {"images": {"place": "s-nope"}})[0] == 400
    # none passes and it must: a stop
    g = {"prompt": "moon", "via": "wikimedia-commons", "tries": 2, "on_fail": "fail", "score": {"via": sc["id"], "threshold": 0.9}}
    x = ok(imgs, {"id": place["id"], "gen": g})
    assert x["gen_due"] is True and x["gen"]["tries"] == 2, x
    assert [d["id"] for d in reel(r["id"])["gen_due"]] == [place["id"]]
    st_, d = call("POST", f"{imgs}/{place['id']}/generate")
    assert st_ == 422 and "No try passed" in d["error"], d
    # none passes, keep the last
    g["on_fail"] = "last"
    ok(imgs, {"id": place["id"], "gen": g})
    d = ok(f"{imgs}/{place['id']}/generate")
    assert d["passed"] is False and len(d["attempts"]) == 2 and all(a["score"] == 0.73 and not a["ok"] for a in d["attempts"]), d
    # it passes: the first result is kept, the card gets its picture
    g["score"]["threshold"] = 0.5
    ok(imgs, {"id": place["id"], "gen": g})
    d = ok(f"{imgs}/{place['id']}/generate")
    assert d["passed"] is True and len(d["attempts"]) == 1, d
    im = next(y for y in state()["images"] if y["id"] == d["id"])
    assert im["description"] == "moon" and "auto generated" in im["tags"] and "place" in im["tags"] and "moon" in im["aliases"] and im["source"] == "commons" and "wikimedia commons" not in im["tags"], im
    card = next(y for y in reel(r["id"])["images"] if y["id"] == place["id"])
    assert card["library"] == d["id"] and card["image"] and card["gen"]["result"]["id"] == d["id"], card
    assert reel(r["id"])["gen_due"] == []
    g["prompt"] = "full moon"
    ok(imgs, {"id": place["id"], "gen": g})
    assert [x["id"] for x in reel(r["id"])["gen_due"]] == [place["id"]]   # changed: made again at the next Compile
    # each source's own options (as its search pop-up has them), checked, kept and used: Commons' kind of file
    assert gens["wikimedia-commons"]["options"] and any(o["key"] == "type" for o in gens["wikimedia-commons"]["options"]), gens["wikimedia-commons"]
    for bad in ({"type": "gif"}, {"nope": 1}, {"minw": "wide"}, {"transparent": "yes"}):
        assert call("POST", imgs, {"kind": "thing", "name": "Bad", "gen": {"prompt": "x", "via": "wikimedia-commons", "options": bad}})[0] == 400, bad
    rk = ok(imgs, {"kind": "thing", "name": "Rocket", "gen": {"prompt": "rocket", "via": "wikimedia-commons", "options": {"type": "png", "minw": "100", "transparent": False}}})
    assert rk["gen"]["options"]["type"] == "png", rk
    FakeCommons.BUSY = 1   # Commons says "too many searches" once: the studio waits and asks again, and the card is made
    d = ok(f"{imgs}/{rk['id']}/generate")
    assert FakeCommons.BUSY == 0
    assert next(y for y in state()["images"] if y["id"] == d["id"])["file"].endswith(".png"), d   # only PNGs were searched
    # generated only when the card has none: a picture picked by hand is kept, never made again (even after a change)
    hand = ok(imgs, {"kind": "thing", "name": "Hand-picked"})
    ok(f"{imgs}/{hand['id']}/image?from_image={d['id']}")
    hand = ok(imgs, {"id": hand["id"], "gen": {"prompt": "something else", "via": "wikimedia-commons"}})
    assert hand["image"] and hand["gen_due"] is False and hand["id"] not in [x["id"] for x in reel(r["id"])["gen_due"]], hand
    # a project's thing: its background removed first (a photo), the cut-out linked; due for a video only once a scene names it
    pimgs = f"/api/projects/{p['id']}/images"
    th = ok(pimgs, {"kind": "thing", "name": "Planet", "notes": "", "gen": {"prompt": "planet", "via": "openverse-images", "cutout": {"via": cut["id"]}}})
    assert th["id"] not in [x["id"] for x in reel(r["id"])["gen_due"]]
    ok(f"/api/reels/{r['id']}/clips/{cid}", {"images": {"place": place["id"], "things": [th["id"]]}})
    due = {x["id"]: x for x in reel(r["id"])["gen_due"]}
    assert due[th["id"]]["owner"] == "project" and due[th["id"]]["list"] == "images", due
    d = ok(f"{pimgs}/{th['id']}/generate")
    cutimg = next(y for y in state()["images"] if y["id"] == d["id"])   # (2026-12-03) the found picture, with its variant without a background
    pcard = next(y for y in next(q for q in state()["projects"] if q["id"] == p["id"])["images"] if y["id"] == th["id"])
    cv = next(v for v in cutimg["variants"] if v["id"] == pcard["variant"])
    assert pcard["library"] == d["id"] and cv["transparent"] is True and cv["cutout_by"] and cv["source"].startswith("background removal"), (pcard, cutimg)
    # a video card, kept small and short; a scene's background names the card
    vc = ok(f"/api/reels/{r['id']}/videos", {"name": "Clouds", "gen": {"prompt": "clouds", "via": "wikimedia-commons-videos", "score": {"via": vsc["id"], "threshold": 0.5}}})
    assert vc["id"].startswith("v-") and vc["video"] == "" and vc["gen_due"] is True, vc
    assert call("POST", f"/api/reels/{r['id']}/videos", {"name": "Bad", "gen": {"prompt": "x", "via": "wikimedia-commons"}})[0] == 400   # a picture search for a video
    assert ok(f"/api/reels/{r['id']}/clips/{cid}", {"bg": {"video": vc["id"]}})["bg"] == {"video": vc["id"]}
    d = ok(f"/api/reels/{r['id']}/videos/{vc['id']}/generate")
    v = next(y for y in state()["videos"] if y["id"] == d["id"])
    assert v["quality"] == "480" and v["duration"] <= 30.5 and "auto generated" in v["tags"] and v["source"] == "commons", v
    assert next(y for y in reel(r["id"])["videos"] if y["id"] == vc["id"])["video"] == d["id"]
    ok(f"/api/reels/{r['id']}/videos/{vc['id']}", method="DELETE")
    assert vc["id"] not in [y["id"] for y in reel(r["id"])["videos"]]
    assert call("POST", f"{imgs}/s-nope/generate")[0] == 404
    for m in (sc, vsc, cut):
        ok(f"/api/local-models/{m['id']}/stop"); ok(f"/api/local-models/{m['id']}", method="DELETE")

def t_commons(ctx):
    """Wikimedia Commons: search by kind of file and shape, only free-to-use licences (share-alike only when asked),
    save an SVG as its cleaned code and a picture as a picture, with licence and credit; the image index lists them."""
    assert call("GET", "/api/commons/search?q=")[0] == 400
    d = ok("/api/commons/search?q=moon&type=svg", method="GET")
    assert [x["title"] for x in d["results"]] == ["File:Moon drawing.svg"] and d["hidden"] == 3 and d["next"] == 40, d   # BY-SA, GFDL and a trademarked logo left out
    assert any("filemime%3Aimage%2Fsvg%2Bxml" in u or "filemime:image/svg+xml" in urllib.parse.unquote(u) for u in FakeCommons.SEEN), FakeCommons.SEEN[-1]
    d = ok("/api/commons/search?q=moon&type=svg&sa=1", method="GET")
    assert {x["title"] for x in d["results"]} == {"File:Moon drawing.svg", "File:Share tree.svg"} and next(x for x in d["results"] if x["license"] == "by-sa")["safe"] is False
    FakeCommons.FILES["File:Old ROCKET logo.png"] = ("cc0", "CC0", "image/png", 300, 400, "rocket.png")   # a logo Commons didn't mark
    assert not any("logo" in x["title"] for x in ok("/api/commons/search?q=rocket&type=png", method="GET")["results"])   # hidden unless asked
    lg = next(x for x in ok("/api/commons/search?q=rocket&type=png&sa=1", method="GET")["results"] if "logo" in x["title"])
    assert lg["safe"] is False and "logo" in lg["warning"], lg
    assert call("POST", "/api/commons/save", {"title": "File:Old ROCKET logo.png"})[0] == 400   # asks first
    del FakeCommons.FILES["File:Old ROCKET logo.png"]
    # the licence filter: no credit needed, one licence, or all with share-alike
    names = lambda q: sorted(x["title"] for x in ok("/api/commons/search?q=x&type=any&" + q, method="GET")["results"])
    assert names("license=nocredit") == ["File:Moon drawing.svg", "File:Wide sea.jpg"]
    assert names("license=by") == ["File:Red rocket.png"] and names("license=by-sa") == ["File:Share tree.svg"] and names("license=pd") == ["File:Wide sea.jpg"]
    assert "File:Share tree.svg" in names("license=all") and "File:Share tree.svg" not in names("license=free")
    # the narrower filters go to Commons' own search as its words (quality, size, category, depicts, words left out)
    d = ok("/api/commons/search?q=moon&type=svg&quality=quality&minh=1900&cat=Moon%20drawings&depicts=q146&plain=1&not=clipart", method="GET")
    sent = urllib.parse.unquote_plus(FakeCommons.SEEN[-1])
    for w in ("incategory:Quality_images", "fileh:>1899", 'incategory:"Moon_drawings"', "haswbstatement:P180=Q146", "-diagram", "-logo", "-clipart"):
        assert w in sent, (w, sent)
    assert "fileh:>1899" in d["searched"] and d["note"] == ""
    d = ok("/api/commons/search?q=moon&type=svg&cat=Astronomy&deep=1", method="GET")   # too big a tree: the category alone
    assert 'incategory:"Astronomy"' in urllib.parse.unquote_plus(FakeCommons.SEEN[-1]) and "too many" in d["note"], d["note"]
    for bad in ("minh=tall", "depicts=cat", "cat=" + urllib.parse.quote("a|b"), "not=" + urllib.parse.quote("two words")):
        assert call("GET", "/api/commons/search?q=moon&" + bad)[0] == 400, bad
    assert ok("/api/commons/depicts?q=cat", method="GET")["results"][0]["id"] == "Q146"
    assert "categories" in d["results"][0] and "description" in d["results"][0]
    d = ok("/api/commons/search?q=x&type=any&shape=wide", method="GET")
    assert [x["title"] for x in d["results"]] == ["File:Wide sea.jpg"], d
    m = ok("/api/commons/search?q=moon&type=svg", method="GET")["results"][0]
    assert m["license"] == "cc0" and m["creator"] == "Ana Painter" and "via Wikimedia Commons" in m["credit"], m
    for bad in ({"title": "Moon.svg"}, {"title": "File:Gfdl thing.svg"}, {"title": "File:Share tree.svg"}, {"title": "File:Moon drawing.svg", "tags": ["x" * 31]}):
        assert call("POST", "/api/commons/save", bad)[0] == 400, bad
    sv = ok("/api/commons/save", {"title": "File:Moon drawing.svg", "tags": "thing, space"})["image"]
    text = (ctx["data"] / sv["file"]).read_text()
    assert sv["kind"] == "svg" and sv["tags"] == ["thing", "space"] and sv["license"] == "cc0" and sv["source"] == "commons" and "<script" not in text and "onclick" not in text, (sv, text)
    assert ok("/api/commons/save", {"title": "File:Moon drawing.svg"})["existing"] is True
    pic = ok("/api/commons/save", {"title": "File:Red rocket.png"})["image"]
    assert pic["kind"] == "picture" and pic["file"].endswith(".png") and pic["license"] == "by" and "Ana Painter" in pic["credit"], pic
    sa = ok("/api/commons/save", {"title": "File:Share tree.svg", "allow": True})["image"]
    assert sa["license"] == "by-sa" and sa["license_warning"], sa
    idx = json.loads((ctx["data"] / "media" / "image-index.json").read_text())
    byid = {x["id"]: x for x in idx["images"]}
    assert idx["count"] == len(idx["images"]) and sv["id"] in byid and byid[sv["id"]]["kind"] == "svg" and byid[pic["id"]]["license"] == "by" and byid[sv["id"]]["url"].startswith("/user-data/"), idx
    for x in (sv, pic, sa):
        ok(f"/api/images/{x['id']}", method="DELETE")
    idx = json.loads((ctx["data"] / "media" / "image-index.json").read_text())
    assert sv["id"] not in {x["id"] for x in idx["images"]}


def t_lottie(ctx):
    """LottieFiles: search leaves out user-interface animations, brands and big files unless asked; save keeps a still
    picture plus the animation file (served only from images/lottie/), with licence and credit; refused when its pictures
    are kept outside it; the image index lists it as an animation; deleting it takes both files to Recently deleted."""
    assert call("GET", "/api/lottie/search?q=")[0] == 400
    d = ok("/api/lottie/search?q=tiger", method="GET")
    assert [x["name"] for x in d["results"]] == ["Cute tiger", "Outside pictures owl"] and d["hidden"] == 3 and d["next"] == "YXJyYXk6NA==", d
    t = d["results"][0]
    assert t["license"] == "lottie" and t["license_name"] == "Lottie Simple License" and "by Ana Painter" in t["credit"] and "via LottieFiles" in t["credit"] and t["safe"], t
    assert FakeLottie.SEEN[-1]["variables"]["q"] == "tiger"
    names = lambda q: [x["name"] for x in ok("/api/lottie/search?q=x&" + q, method="GET")["results"]]
    # worked out by the studio: the largest file, the smoothest, one animator's
    assert names("maxkb=8") == ["Outside pictures owl"]   # 7 KB kept, the 9 KB tiger left out
    assert names("minfps=60") == [] and names("minfps=24") == ["Cute tiger", "Outside pictures owl"]
    assert names("creator=ana") == ["Cute tiger", "Outside pictures owl"] and names("creator=bob") == []
    assert t["creator_username"] == "ana", t
    for bad in ("maxkb=big", "creator=" + urllib.parse.quote("a b")):
        assert call("GET", "/api/lottie/search?q=x&" + bad)[0] == 400, bad
    assert "Loading spinner" in names("ui=1") and "Mickey dance" not in names("ui=1")
    mk = next(x for x in ok("/api/lottie/search?q=x&brands=1", method="GET")["results"] if x["name"] == "Mickey dance")
    assert mk["safe"] is False and "brand" in mk["warning"], mk
    assert names("sort=downloads&ui=1&brands=1") == ["Outside pictures owl", "Mickey dance", "Loading spinner", "Cute tiger"]   # the 5 MB one never
    ok("/api/lottie/search?q=x&after=YXJyYXk6NA==", method="GET")
    assert FakeLottie.SEEN[-1]["variables"]["after"] == "YXJyYXk6NA=="
    for bad in ({}, {"id": 3}, {"id": 5}, {"id": 99}, {"id": 1, "tags": ["x" * 31]}):
        assert call("POST", "/api/lottie/save", bad)[0] in (400, 404), bad
    im = ok("/api/lottie/save", {"id": 1, "tags": "thing, animal"})["image"]
    assert im["kind"] == "lottie" and im["tags"] == ["thing", "animal", "animated"] and im["source"] == "lottiefiles" and im["file"].endswith(".png"), im
    assert im["lottie"].startswith("media/images/lottie/") and im["lottie_url"] == "user-data/" + im["lottie"] and im["lottie_info"]["seconds"] == 2.0 and im["license_name"] == "Lottie Simple License", im
    assert (ctx["data"] / im["lottie"]).is_file() and (ctx["data"] / im["file"]).is_file()
    assert ok("/api/lottie/save", {"id": 1})["existing"] is True
    br = ok("/api/lottie/save", {"id": 3, "allow": True})["image"]
    assert br["license_warning"], br
    st, body = call("GET", "/" + urllib.parse.quote(im["lottie_url"]))
    assert st == 200 and body["fr"] == 30, (st, body)
    assert call("GET", "/user-data/media/image-index.json")[0] == 403   # other JSON is never served
    idx = {x["id"]: x for x in json.loads((ctx["data"] / "media" / "image-index.json").read_text())["images"]}
    assert idx[im["id"]]["kind"] == "lottie" and idx[im["id"]]["lottie"] == im["lottie"], idx[im["id"]]
    ok(f"/api/images/{im['id']}", method="DELETE")
    assert not (ctx["data"] / im["lottie"]).exists()
    item = next(x for x in ok("/api/bin", method="GET")["items"] if x["meta"].get("id") == im["id"])
    assert any(f.endswith(".json") and "lottie" in f for f in item["files"]), item
    ok("/api/bin/restore", {"ids": [item["id"]]})
    assert (ctx["data"] / im["lottie"]).is_file() and any(x["id"] == im["id"] and x["kind"] == "lottie" for x in state()["images"])
    for x in (im, br):
        ok(f"/api/images/{x['id']}", method="DELETE")


def t_instructions(ctx):
    """Concepts → User's instructions: cards the owner turns on and off; the ones that are on are in one Markdown file."""
    for bad in ({"title": "", "text": "x"}, {"title": "x", "text": ""}, {"title": "x", "text": "y", "group": "x" * 41}, {"title": "x" * 101, "text": "y"}):
        assert call("POST", "/api/instructions", bad)[0] == 400, bad
    a = ok("/api/instructions", {"title": "Hinglish narration", "text": "Write narration in Hinglish.", "group": "Language & voice"})
    b = ok("/api/instructions", {"title": "No paid APIs", "text": "Use free tools only.", "group": "Tools & models", "enabled": False, "by": "Claude"})
    assert a["enabled"] is True and a["id"].startswith("ui-") and b["enabled"] is False and b["by"] == "Claude"
    md = (ctx["data"] / "work" / "user-instructions.md").read_text()
    assert "Hinglish narration" in md and "No paid APIs" not in md and "## Language & voice" in md, md
    ok(f"/api/instructions/{b['id']}", {"enabled": True})
    g = ok("/api/instructions", method="GET")
    assert "No paid APIs" in g["enabled_text"] and g["file"] == "work/user-instructions.md" and len(g["instructions"]) == 2
    assert [x["group"] for x in state()["instructions"]] == ["Language & voice", "Tools & models"]   # by topic
    ok(f"/api/instructions/{a['id']}", {"enabled": False})
    assert "Hinglish narration" not in (ctx["data"] / "work" / "user-instructions.md").read_text()
    assert call("POST", "/api/instructions/ui-nope", {"enabled": True})[0] == 404
    # topics of your own (folders for cards): added, used, renamed (cards follow), removed (cards move to Other)
    assert call("POST", "/api/instructions/topics", {"name": ""})[0] == 400 and call("POST", "/api/instructions/topics", {"name": "Other"})[0] == 400
    ok("/api/instructions/topics", {"name": "Mythology"})
    assert state()["instruction_topics"][-1] == "Mythology"
    ok(f"/api/instructions/{a['id']}", {"group": "Mythology", "enabled": True})
    ok("/api/instructions/topics/rename", {"from": "Mythology", "to": "Myths"})
    assert next(x for x in state()["instructions"] if x["id"] == a["id"])["group"] == "Myths" and "## Myths" in (ctx["data"] / "work" / "user-instructions.md").read_text()
    assert call("POST", "/api/instructions/topics/rename", {"from": "Other", "to": "X"})[0] == 400   # built-in topics stay
    ok("/api/instructions/topics/remove", {"name": "Myths"})
    assert next(x for x in state()["instructions"] if x["id"] == a["id"])["group"] == "Other" and "Myths" not in state()["instruction_topics"]
    ok(f"/api/instructions/{a['id']}", {"enabled": False})
    for x in (a, b):
        ok(f"/api/instructions/{x['id']}", method="DELETE")
    assert "(None are on right now.)" in (ctx["data"] / "work" / "user-instructions.md").read_text() and not state()["instructions"]
    # project folders inside folders: a folder is written Parent/Child; its parents are kept too
    p = ok("/api/projects", {"name": "Nested", "topic": "t", "site": "kling"})
    lay = {"folders": ["Space/Rockets"], "items": [{"id": p["id"], "folder": "Space/Rockets"}]}
    d = ok("/api/projects/layout", lay)
    assert "Space" in d["folders"] and "Space/Rockets" in d["folders"] and next(x for x in state()["projects"] if x["id"] == p["id"])["folder"] == "Space/Rockets", d
    for bad in (["Space//Rockets"], ["x" * 61 + "/a"], ["/Space"]):
        assert call("POST", "/api/projects/layout", {"folders": bad, "items": []})[0] == 400, bad
    ok("/api/projects/layout", {"folders": [], "items": [{"id": p["id"], "folder": ""}]})
    ok(f"/api/projects/{p['id']}", method="DELETE")


def t_bin(ctx):
    """Recently deleted: what's deleted moves into work/bin/ with its files; restore puts it back (and the studio reads
    it again), delete for good removes it; many at once; a video can't come back before its project."""
    data = ctx["data"]
    bin_ = lambda: ok("/api/bin", method="GET")
    start = {x["id"] for x in bin_()["items"]}
    new = lambda: [x for x in bin_()["items"] if x["id"] not in start]
    img = ok("/api/images/code", {"name": "Bin test", "svg": RIGGED, "tags": ["thing"]})
    ok(f"/api/images/{img['id']}", method="DELETE")
    assert not (data / img["file"]).exists() and img["id"] not in {x["id"] for x in state()["images"]}
    [it] = new()
    assert it["kind"] == "image" and it["name"] == "Bin test" and it["bytes"] > 0 and img["file"] in it["files"], it
    assert (data / "work" / "bin" / it["id"] / "files" / img["file"]).exists()
    assert img["id"] not in (data / "media" / "image-index.json").read_text()
    r = ok("/api/bin/restore", {"ids": [it["id"]]})
    assert r["done"] == [it["id"]] and not r["failed"] and (data / img["file"]).exists() and not new()
    assert img["id"] in {x["id"] for x in state()["images"]} and img["id"] in (data / "media" / "image-index.json").read_text()
    # a project, its video and one of its scenes: restored together in the right order (asked in any order)
    pr = ok("/api/projects", {"name": "Bin project", "topic": "t", "site": "kling", "format": "vertical"})
    rr = new_reel(pr["id"], "Bin video", ["one", "two"])
    c0 = rr["clips"][0]["id"]
    ok(f"/api/reels/{rr['id']}/clips/{c0}", method="DELETE")
    assert [c["id"] for c in reel(rr["id"])["clips"]] == [rr["clips"][1]["id"]]
    ok(f"/api/reels/{rr['id']}", method="DELETE")
    ok(f"/api/projects/{pr['id']}", method="DELETE")
    xs = {x["kind"]: x for x in new()}
    assert set(xs) == {"clip", "video", "project"} and xs["project"]["name"] == "Bin project" and xs["video"]["name"] == "Bin video", xs
    r = ok("/api/bin/restore", {"ids": [xs["video"]["id"]]})   # its project is still deleted
    assert not r["done"] and "project" in r["failed"][0]["error"], r
    r = ok("/api/bin/restore", {"ids": [xs["clip"]["id"], xs["video"]["id"], xs["project"]["id"], "d-00000000"]})
    assert len(r["done"]) == 3 and [f["id"] for f in r["failed"]] == ["d-00000000"], r
    assert pr["id"] in {x["id"] for x in state()["projects"]} and [c["id"] for c in reel(rr["id"])["clips"]] == [c0, rr["clips"][1]["id"]]
    # deleted for good: gone from the bin and from the Mac
    ins = ok("/api/instructions", {"title": "Bin rule", "text": "x"})
    ok(f"/api/instructions/{ins['id']}", method="DELETE")
    ok(f"/api/images/{img['id']}", method="DELETE")
    ids = [x["id"] for x in new()]
    assert len(ids) == 2
    r = ok("/api/bin/delete", {"ids": ids})
    assert sorted(r["done"]) == sorted(ids) and not new() and not any((data / "work" / "bin" / i).exists() for i in ids) and not (data / img["file"]).exists()
    ok(f"/api/reels/{rr['id']}", method="DELETE"); ok(f"/api/projects/{pr['id']}", method="DELETE")
    ok("/api/bin/delete", {"ids": [x["id"] for x in new()]})
    assert call("POST", "/api/bin/restore", {"ids": ["../x"]})[1]["failed"]


def t_template_spec(ctx):
    """A scene's full instructions for its template (blocks, values, filled instructions), and its own tweaks."""
    T = state()["templates"]
    assert all(b.get("instruction") for b in T["blocks"]), [b["id"] for b in T["blocks"] if not b.get("instruction")]
    sc = next(t for t in T["templates"] if t["id"] == "story-card")
    assert "from 100% to 112%" in sc["instructions"] and "{" not in sc["instructions"], sc["instructions"]
    p = ok("/api/projects", {"name": "Spec", "topic": "t", "site": "kling", "format": "vertical", "template": "story-card"})
    assert p.get("subtitles") is None
    r = ok("/api/reels", {"project_id": p["id"], "title": "S", "prompts": [{"visual": "a cat", "narration": "Hello cat", "on_screen_text": "CAT"}]})
    cid = r["clips"][0]["id"]
    assert r["setup"]["subtitles"] is None   # nothing decided unless chosen
    base = f"/api/reels/{r['id']}/clips/{cid}"
    spec = ok(base + "/template-spec", method="GET")
    assert spec["template"]["id"] == "story-card" and spec["frame"] == {"width": 1080, "height": 1920, "fps": 30}
    assert spec["slots"]["background"]["values"]["to"] == 112 and spec["scene"]["narration"] == "Hello cat" and "Hello cat" not in spec["instructions"]
    for bad in ({"template_settings": {"background": {"to": 999}}}, {"template_settings": {"wings": {}}}, {"template_settings": {"camera": {"to": 5}}}, {"template_settings": "x"}):
        assert call("POST", base, bad)[0] == 400, bad
    ok(base, {"template_settings": {"background": {"to": 130, "duration": 3}}, "overrides": {"camera": "shake"}})
    spec = ok(base + "/template-spec", method="GET")
    assert spec["slots"]["background"]["values"]["to"] == 130 and "from 100% to 130% of its size over 3 seconds" in spec["instructions"], spec["instructions"]
    assert spec["slots"]["camera"]["block"] == "shake" and spec["slots"]["camera"]["values"]["strength"] == 2
    ok(base, {"template_settings": {}})
    assert "template_settings" not in reel(r["id"])["clips"][0]
    ok(f"/api/reels/{r['id']}", method="DELETE")
    ok(f"/api/projects/{p['id']}", method="DELETE")



def t_import(ctx):
    """A whole video as JSON: export it, check a document (every problem listed, with fixes to choose), import it, and
    the progress of a build."""
    SQ = '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 10 10"><rect width="10" height="10" fill="#c33"/></svg>'
    mira = ok("/api/images/code", {"name": "Imp Mira", "svg": SQ, "tags": "character"})
    ball = ok("/api/images/code", {"name": "Imp Ball", "svg": SQ, "tags": "thing"})
    r = new_reel("cinematic-nature", "Import me", ("first idea", "second idea", "third idea"))
    d = ok(f"/api/reels/{r['id']}/export", method="GET")
    assert d["format"] == "pixel-studios-video" and d["version"] == 1 and len(d["scenes"]) == 3 and d["scenes"][0]["prompt"] == "first idea", d
    doc = {
        "format": "pixel-studios-video", "version": 1, "title": "Imported", "script": "Hello there.",
        "setup": {"language": "hinglish", "subtitles": "on", "template": "Story crd", "colour": "red"},
        "templates": ["Talking character", "No such template"],
        "images": [{"name": "Mira", "kind": "character", "notes": "red scarf", "picture": "imp mira"},
                   {"name": "Ghost", "kind": "ghost", "picture": "Nothing like it"}],
        "background_music": {"track": "No such song", "volume": 10},
        "scenes": [
            {"id": r["clips"][1]["id"], "prompt": "second, changed", "narration": "Namaste", "image_refs": ["Mira", "Stranger"], "length": 9999},
            {"narration": "A ball", "images": {"things": ["Imp Ball", "imp-ball", "Missing pic"] + ["Imp Ball"] * 29}, "sparkle": True},
            "a new scene, just its idea",
            7,
        ],
        "wat": 1,
    }
    st_, bad = call("POST", f"/api/reels/{r['id']}/import", {"doc": "{not json"})
    assert st_ == 400 and "JSON" in bad["error"], bad
    assert call("POST", f"/api/reels/{r['id']}/import", {"doc": [1, 2]})[0] == 400
    c = ok(f"/api/reels/{r['id']}/import", {"doc": doc})
    assert c["applied"] is False and reel(r["id"])["title"] == "Import me"   # a check changes nothing
    by = {x["id"]: x for x in c["issues"]}
    for want in ("unknown:wat", "setup.colour", "setup.template", "templates[1]", "images[1].kind", "images[1].picture", "background_music",
                 "scenes[0].length", "scenes[0].image_refs[1]", "scenes[1].sparkle", "scenes[1].images.things[2]", "scenes[1].images.things.max", "scenes[3]"):
        assert want in by, (want, sorted(by))
    assert by["setup.template"]["chosen"] == "use:story-card", by["setup.template"]
    assert by["images[1].picture"]["chosen"] == "none" and by["scenes[0].image_refs[1]"]["chosen"] == "add"
    s = c["summary"]
    assert s["scenes_updated"] == 3 and s["scenes_new"] == 0 and "language" in s["settings"] and "subtitles" in s["settings"], s
    # import, choosing to leave the stranger out
    a = ok(f"/api/reels/{r['id']}/import", {"doc": doc, "apply": True, "choices": {"scenes[0].image_refs[1]": "skip"}})
    assert a["applied"] and not [x for x in a["issues"] if x["id"].startswith("apply:")], [x for x in a["issues"] if x["id"].startswith("apply:")]
    full = reel(r["id"])
    assert full["title"] == "Imported" and full["language"] == "hinglish" and full["subtitles"] is True and full["template"] == "story-card", full
    assert full["templates"] == ["talking-character"] and "background_music" not in full
    names = {x["name"]: x for x in full["images"]}
    assert names["Mira"]["library"] == mira["id"] and names["Mira"]["notes"] == "red scarf" and names["Ghost"]["kind"] == "thing" and not names["Ghost"]["image"], names
    assert "Imp Ball" in names and names["Imp Ball"]["library"] == ball["id"]   # a picture a scene uses joins the video's images
    cl = full["clips"]
    assert cl[0]["prompt"] == "second, changed" and cl[0]["narration"] == "Namaste" and cl[0]["images"]["characters"] == [names["Mira"]["id"]] and "image_refs" not in cl[0] and "length" not in cl[0], cl[0]
    assert cl[1]["images"]["things"] == [ball["id"]] * 30, cl[1]["images"]
    assert cl[2]["prompt"] == "a new scene, just its idea" and len(cl) == 3, [x["prompt"] for x in cl]
    # add after, and remove the scenes a document doesn't have
    ok(f"/api/reels/{r['id']}/import", {"doc": {"scenes": ["extra one"]}, "apply": True, "mode": "append"})
    assert [x["prompt"] for x in reel(r["id"])["clips"]][-1] == "extra one" and len(reel(r["id"])["clips"]) == 4
    keep = reel(r["id"])["clips"][0]["id"]
    ok(f"/api/reels/{r['id']}/import", {"doc": {"scenes": [{"id": keep}]}, "apply": True, "remove_extra": True})
    assert [x["id"] for x in reel(r["id"])["clips"]] == [keep]
    # an export imported again gives the same video back
    d2 = ok(f"/api/reels/{r['id']}/export", method="GET")
    again = ok(f"/api/reels/{r['id']}/import", {"doc": json.dumps(d2)})
    assert not [x for x in again["issues"] if x["id"] != "unknown:project"], again["issues"]
    # progress: nothing yet, then a build that can't start says why
    assert ok(f"/api/reels/{r['id']}/progress", method="GET")["state"] == "idle"
    assert call("POST", f"/api/reels/{r['id']}/build")[0] == 400
    p = ok(f"/api/reels/{r['id']}/progress", method="GET")
    assert p["state"] == "failed" and "No ready clips" in p["error"] and p["steps"][0]["state"] == "left out", p
    ok(f"/api/reels/{r['id']}", method="DELETE")
    for im in (mira, ball):
        ok(f"/api/images/{im['id']}", method="DELETE")




def t_queue(ctx):
    """The build queue: Compile puts a video in line and answers at once; one builder builds them in order, outside the
    studio's lock (the studio answers meanwhile); a waiting one and a running one can be cancelled (the old video
    stays); a video edited while it built is marked out of date."""
    big = make_video(ctx["data"].parent / "q-long.mp4", 1080, 1920, secs=20)
    a = new_reel("cinematic-nature", "Queue A", ("a",))
    b = new_reel("cinematic-nature", "Queue B", ("b",))
    import_and_wait(a, 0, big)
    import_and_wait(b, 0, make_video(ctx["data"].parent / "q-short.mp4", 540, 960, secs=2))
    pa = ok(f"/api/reels/{a['id']}/build")
    pb = ok(f"/api/reels/{b['id']}/build")
    assert pa["queued"] and pb["queued"] and pb["position"] == 2, (pa, pb)
    assert ok(f"/api/reels/{b['id']}/build")["already"] is True                 # in line once
    jobs = ok("/api/builds", method="GET")["jobs"]
    assert [j["video"] for j in jobs] == [a["id"], b["id"]] and jobs[1]["state"] == "queued", jobs
    assert (ctx["data"] / "work" / "builds" / "queued" / f"{b['id']}.json").exists()
    assert ok(f"/api/reels/{b['id']}/progress", method="GET")["state"] == "queued"
    # the studio answers while A builds, and an edit made meanwhile marks A's build out of date
    wait(lambda: ok(f"/api/reels/{a['id']}/progress", method="GET")["state"] == "running", "A building", timeout=20)
    assert (ctx["data"] / "work" / "builds" / "building" / f"{a['id']}.json").exists()   # moved, not deleted, while it builds
    t0 = time.time()
    ok(f"/api/reels/{a['id']}/clips/{a['clips'][0]['id']}", {"edit": {"start": 0.5}})
    assert time.time() - t0 < 2, "the studio waited for the build"
    ok(f"/api/builds/{b['id']}", method="DELETE")                                # cancel the waiting one
    assert ok(f"/api/reels/{b['id']}/progress", method="GET")["state"] == "cancelled" and not (ctx["data"] / "work" / "builds" / "queued" / f"{b['id']}.json").exists()
    wait(lambda: ok(f"/api/reels/{a['id']}/progress", method="GET")["state"] == "done", "A built", timeout=120)
    ra = reel(a["id"])
    assert ra["final"] and ra["final_stale"] is True and ra["build"]["state"] == "done", ra.get("build")   # edited while it built
    assert not reel(b["id"])["final"] and not list((ctx["data"] / "work" / "builds" / "building").glob("*.json"))
    # cancel a running build: the video stays as it was
    was = ra["final_built"]
    ok(f"/api/reels/{a['id']}/build")
    wait(lambda: ok(f"/api/reels/{a['id']}/progress", method="GET")["state"] == "running", "A building again", timeout=20)
    ok(f"/api/builds/{a['id']}", method="DELETE")
    wait(lambda: ok(f"/api/reels/{a['id']}/progress", method="GET")["state"] == "cancelled", "A cancelled", timeout=30)
    assert reel(a["id"])["final_built"] == was and not list(Path(ctx["data"] / reel(a["id"])["final"]).parent.glob("*.building.mp4"))
    assert call("DELETE", f"/api/builds/{a['id']}")[0] == 404
    # ?wait=1 waits for the build, as Build did before
    d = ok(f"/api/reels/{b['id']}/build?wait=1")
    assert d["final"] and d["final_stale"] is False and ok("/api/builds", method="GET")["jobs"] == []
    for x in (a, b):
        ok(f"/api/reels/{x['id']}", method="DELETE")



def t_project_import(ctx):
    """A whole new project from JSON: checked (every problem with a fix), then made with its images and videos."""
    SQ = '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 10 10"><circle cx="5" cy="5" r="4" fill="#3a3"/></svg>'
    hero = ok("/api/images/code", {"name": "Pimp Hero", "svg": SQ, "tags": "character"})
    doc = {
        "format": "pixel-studios-project", "version": 1,
        "project": {"name": "Imported project", "site": "kling", "language": "hinglish", "subtitles": "on", "templates": ["Story card", "Nope tpl"],
                    "format": "square", "yt_privacy": "secret", "mood": "x"},
        "images": [{"name": "Hero", "kind": "character", "picture": "pimp hero"}, {"name": "Ghost", "picture": "no such pic"}],
        "videos": [
            {"title": "First", "scenes": [{"narration": "Ek", "image_refs": ["Hero"], "images": {"characters": ["Hero"]}}, "second idea"]},
            {"title": "Parked", "stage": "script", "script": "Just a script", "scenes": [{"length": -3, "narration": "Do"}]},
            "not a video",
        ],
    }
    assert call("POST", "/api/projects/import", {"doc": {"videos": []}})[0] == 400   # no project settings
    assert call("POST", "/api/projects/import", {"doc": {"format": "pixel-studios-video", "project": {}}})[0] == 400   # a video, not a project
    before = len(state()["projects"])
    c = ok("/api/projects/import", {"doc": doc})
    assert c["applied"] is False and len(state()["projects"]) == before
    by = {x["id"]: x for x in c["issues"]}
    for want in ("project.templates[1]", "project.format", "project.yt_privacy", "project.mood", "project.images[1].picture", "videos[1].scenes[0].length", "videos[2]"):
        assert want in by, (want, sorted(by))
    assert not any(k.startswith("videos[0].") for k in by), [k for k in by if k.startswith("videos[0].")]   # the project's own image resolves
    s = c["summary"]
    assert s["project"] == "Imported project" and s["videos"] == 2 and s["scenes"] == 3 and s["images_added"] == 2, s
    assert call("POST", "/api/projects/import", {"doc": {"project": {"name": "", "site": "kling"}}})[1].get("blocked")
    # a site by name, or a near one to choose
    near = ok("/api/projects/import", {"doc": {"project": {"name": "X", "site": "Klingg"}}})
    assert {x["id"]: x for x in near["issues"]}["project.site"]["chosen"] == "kling"
    a = ok("/api/projects/import", {"doc": doc, "apply": True})
    pid = a["project"]["id"]
    p = next(x for x in state()["projects"] if x["id"] == pid)
    assert p["name"] == "Imported project" and p["site"] == "kling" and p["language"] == "hinglish" and p["subtitles"] is True and p["format"] == "vertical", p
    assert p["templates"] == ["story-card"] and "yt_privacy" not in p or p.get("yt_privacy") != "secret"
    pimgs = {x["name"]: x for x in p["images"]}
    assert pimgs["Hero"]["library"] == hero["id"] and not pimgs["Ghost"]["image"], pimgs
    reels = [r for r in state()["reels"] if r["project"] == pid]
    assert sorted(r["title"] for r in reels) == ["First", "Parked"], [r["title"] for r in reels]
    first = reel(next(r["id"] for r in reels if r["title"] == "First"))
    assert [x["prompt"] for x in first["clips"]] == ["", "second idea"] and first["clips"][0]["narration"] == "Ek", first["clips"]
    assert "image_refs" not in first["clips"][0] and first["clips"][0]["images"]["characters"] == [pimgs["Hero"]["id"]], first["clips"][0]   # a name that's a card names the card (it has the Hero picture)
    parked = reel(next(r["id"] for r in reels if r["title"] == "Parked"))
    assert parked["stage"] == "script" and parked["script"] == "Just a script" and "length" not in parked["clips"][0]
    for r in reels:
        ok(f"/api/reels/{r['id']}", method="DELETE")
    ok(f"/api/projects/{pid}", method="DELETE")
    ok(f"/api/images/{hero['id']}", method="DELETE")



def t_morphs(ctx):
    """A scene's pictures' morphs (how each looks: darken, soften, tint, flip, focus…): checked, kept with the pictures,
    in the export and import; and a Compile's getting-ready progress, reported by the page."""
    SQ = '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 10 10"><rect width="10" height="10" fill="#36c"/></svg>'
    im = ok("/api/images/code", {"name": "Morph Pic", "svg": SQ, "tags": "place"})
    r = new_reel("cinematic-nature", "Morphs", ("a",))
    base = f"/api/reels/{r['id']}/clips/{r['clips'][0]['id']}"
    good = {"place": {"brightness": -35, "blur": 3, "preset": "readable", "focus_x": 30, "focus_y": 60, "vignette": 40}, "things.0": {"flip": True, "tint": "#4a6cf7", "tint_amount": 35}}
    for bad in ({"place": {"brightness": -90}}, {"things.123": {"blur": 1}}, {"place": {"sparkle": 1}}, {"place": {"tint": "blue"}}, {"place": {"flip": "yes"}}, {"place": "dark"}, "x"):
        assert call("POST", base, {"images": {"place": im["id"], "morphs": bad}})[0] == 400, bad
    own_for(base, pics=[im["id"]])
    ok(base, {"images": {"place": im["id"], "things": [im["id"]], "morphs": {**good, "characters.0": {}}}})
    cl = reel(r["id"])["clips"][0]
    assert cl["images"]["morphs"] == good, cl["images"]   # empty ones left out
    d = ok(f"/api/reels/{r['id']}/export", method="GET")
    assert d["scenes"][0]["images"]["morphs"] == good
    c = ok(f"/api/reels/{r['id']}/import", {"doc": {"scenes": [{"images": {"place": "Morph Pic", "morphs": {"place": {"blur": 99}}}}]}})
    assert "scenes[0].images.morphs" in {x["id"] for x in c["issues"]}
    # Compile getting ready (the page makes voices and scenes first): shown by the studio and the Compiling page
    assert call("POST", f"/api/reels/{r['id']}/progress", {"state": "nope"})[0] == 400
    ok(f"/api/reels/{r['id']}/progress", {"state": "preparing", "now": "Rendering scene 1 of 1…", "percent": 40, "steps": [{"label": "Scene 1: scene", "state": "now", "detail": "not made yet"}]})
    pg = ok(f"/api/reels/{r['id']}/progress", method="GET")
    assert pg["state"] == "preparing" and pg["percent"] == 40 and pg["steps"][0]["state"] == "now", pg
    jobs = ok("/api/builds", method="GET")["jobs"]
    assert jobs and jobs[0]["video"] == r["id"] and jobs[0]["state"] == "preparing", jobs
    assert reel(r["id"])["build"]["state"] == "preparing"
    ok(f"/api/reels/{r['id']}/progress", {"state": "cancelled"})
    assert ok(f"/api/reels/{r['id']}/progress", method="GET")["state"] == "cancelled" and ok("/api/builds", method="GET")["jobs"] == []
    ok(f"/api/reels/{r['id']}", method="DELETE")
    ok(f"/api/images/{im['id']}", method="DELETE")



def t_voice_more(ctx):
    """2026-12-08 (Ayan, item 10): a scene's voice pieces after its voice (voice_more): each one of your audios, starting
    after the one before (a gap) or at a moment plus seconds, with what it says (its words timed once and kept while its
    audio and text stay); the scene's automatic length grows to fit; the page's times for them (voice_times, beside the
    SFX times) are checked; Duplicate copies the pieces (not their times); export names their audio and import finds it."""
    tone = ctx["data"].parent / "vm-tone.mp3"
    subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", "sine=f=300:duration=1.2", str(tone)], check=True)
    st_, a = call("POST", "/api/audio/upload?kind=voice&name=TEST%20voice%20piece", raw=tone.read_bytes(), headers={"X-Filename": "piece.mp3"})
    assert st_ == 200 and a["kind"] == "voice", a
    r = new_reel("cinematic-nature", "TEST voice more (delete me)", ("one",))
    rid, cid = r["id"], r["clips"][0]["id"]
    vm = f"/api/reels/{rid}/clips/{cid}/voice-more"
    clip = lambda: next(c for c in reel(rid)["clips"] if c["id"] == cid)
    r2 = None
    try:
        d = ok(vm, {"pieces": [{"audio": a["id"], "start": "after", "offset": 0.3, "text": "hello there"}]})
        p0 = d["voice_more"][0]
        assert p0["audio"] == a["id"] and p0["start"] == "after" and p0["offset"] == 0.3 and 1.1 < p0["duration"] < 1.3, p0
        assert [w["word"] for w in p0["words"]] == ["hello", "there"] and all(0 <= w["start"] <= w["end"] <= p0["duration"] + 0.01 for w in p0["words"]), p0["words"]
        assert d.get("length_auto") and abs(d["length"] - round(0.3 + p0["duration"] + 0.65, 1)) < 0.11, (d.get("length"), p0["duration"])
        # the same audio and text keep their words; a second piece at a moment plus seconds
        d = ok(vm, {"pieces": [{"audio": a["id"], "start": "after", "offset": 0.5, "text": "hello there"}, {"audio": a["id"], "start": "word:first", "offset": -1}]})
        assert d["voice_more"][0]["words"] == p0["words"] and d["voice_more"][1]["start"] == "word:first" and d["voice_more"][1]["offset"] == -1 and "words" not in d["voice_more"][1], d["voice_more"]
        for bad in ({"audio": "aud-nope", "start": "after"}, {"audio": a["id"], "start": "middle"}, {"audio": a["id"], "start": "after", "offset": -1},
                    {"audio": a["id"], "start": "after", "offset": 31}, {"audio": a["id"], "start": "word:first", "offset": -6},
                    {"audio": a["id"], "start": "after", "text": "x" * 601}, {"audio": a["id"], "start": "after", "words": []}, {"audio": a["id"], "start": "after", "loud": 1}):
            st_, e = call("POST", vm, {"pieces": [bad]})
            assert st_ == 400, (bad, st_, e)
        assert call("POST", vm, {"pieces": [{"audio": a["id"], "start": "after"}] * 6})[0] == 400
        # the page's times for them, beside the SFX times
        ok(f"/api/reels/{rid}/sfx-times", {"clips": {}, "voices": {cid: [{"audio": a["id"], "at": 2.4}, {"audio": a["id"], "at": 0.5}]}})
        assert clip()["voice_times"] == [{"audio": a["id"], "at": 2.4}, {"audio": a["id"], "at": 0.5}], clip().get("voice_times")
        for bad in ({cid: [{"audio": a["id"], "at": -1}]}, {cid: [{"audio": "aud-nope", "at": 1}]}, {"c-nope": []}, {cid: [{"audio": a["id"], "at": 1}] * 6}):
            assert call("POST", f"/api/reels/{rid}/sfx-times", {"clips": {}, "voices": bad})[0] == 400, bad
        # Duplicate copies the pieces, not their times
        dup = ok(f"/api/reels/{rid}/clips/{cid}/duplicate")
        assert dup["voice_more"] == clip()["voice_more"] and not dup.get("voice_times"), dup
        # export names the audio; import into another video finds it again (words and all)
        doc = ok(f"/api/reels/{rid}/export", method="GET")
        sc = doc["scenes"][0]
        assert [x["audio"] for x in sc["voice_more"]] == ["TEST voice piece", "TEST voice piece"], sc.get("voice_more")
        r2 = new_reel("cinematic-nature", "TEST voice more import (delete me)", ("x",))
        res = ok(f"/api/reels/{r2['id']}/import", {"doc": doc, "apply": True})
        got = [c for c in reel(r2["id"])["clips"] if c.get("voice_more")]
        assert got and got[0]["voice_more"][0]["audio"] == a["id"] and got[0]["voice_more"][0]["words"] == p0["words"], (res.get("issues"), got)
        # (code review 2026-12-08 #3) a new first voice (uploaded here; made or recorded the same way) keeps the pieces after
        # it in the scene's automatic length, instead of the voice alone + 0.8 s that cut them off
        d = ok(vm, {"pieces": [{"audio": a["id"], "start": "after", "offset": 0.3, "text": "hello there"}]})
        fv = _tmpdir("ps-vm3-") / "v.wav"
        subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", "sine=frequency=250:duration=2", str(fv)], check=True)
        st_, up = call("POST", f"/api/reels/{rid}/clips/{cid}/voice/upload", raw=fv.read_bytes(), headers={"X-Filename": "v.wav"})
        assert st_ == 200, up
        own = up["clip"]["voice"]["duration"]
        want = round(own + 0.15 + 0.3 + d["voice_more"][0]["duration"] + 0.65, 1)
        assert up["clip"].get("length_auto") and abs(up["clip"]["length"] - want) < 0.11 and up["clip"]["length"] > round(own + 0.8, 1) + 1, (up["clip"].get("length"), want, own)
        # an empty list takes them off, with their times
        d = ok(vm, {"pieces": []})
        assert "voice_more" not in d and "voice_times" not in clip(), d
    finally:
        for x in (rid, r2["id"] if r2 else None):
            if x:
                call("DELETE", f"/api/reels/{x}")
        call("DELETE", f"/api/audio/{a['id']}")


def t_member_delete(ctx):
    """2026-12-08 (Ayan: delete a character or thing in Staging → Layers, and nothing left pointing at it): the page
    renumbers and sends the cast without it; on Save the studio makes anything still naming a character or thing the
    cast doesn't have (or an action it doesn't have) start when the scene starts (its seconds kept), for a template's
    actions, sounds and camera and a scene's own ones and voice pieces; a scene's layers, looks and variants of one
    that's gone are dropped. Moments naming ones that are there stay as they were."""
    mv = "m-head-bob"
    cast = {"characters": [{"actions": [{"move": mv, "when": "in:characters.1", "offset": 0.4}, {"move": mv, "when": "exit:things.4"}]},
                           {"actions": [{"move": mv, "when": "action:characters.0.0"}, {"move": mv, "when": "actionend:characters.0.5", "offset": 0.2}]}],
            "things": {"count": 2, "items": [{"actions": [{"move": mv, "when": "in:characters.2", "offset": 1}]}]}}
    t = ok("/api/templates", {"name": "TEST member delete (delete me)", "from": "story-card"})
    r = rp = aid = None
    try:
        x = ok("/api/templates", {"id": t["id"], "cast": cast})
        c0, c1 = x["cast"]["characters"]
        assert [a["when"] for a in c0["actions"]] == ["in:characters.1", "start"], c0   # things.4: only 2 things
        assert c0["actions"][0]["offset"] == 0.4
        assert [a["when"] for a in c1["actions"]] == ["action:characters.0.0", "start"] and c1["actions"][1]["offset"] == 0.2, c1   # its action 6 isn't there
        assert x["cast"]["things"]["items"][0]["actions"][0] == {"move": mv, "when": "start", "offset": 1}, x["cast"]["things"]   # only 2 characters
        # a scene of a video with that template: its own cast with one character, its sounds and voice pieces
        rp = ok("/api/projects", {"name": "TEST member delete p", "topic": "t", "site": "kling", "format": "vertical", "template": t["id"]})
        r = ok("/api/reels", {"project_id": rp["id"], "title": "TEST member delete v", "prompts": ["a"]})
        cid = r["clips"][0]["id"]
        base = f"/api/reels/{r['id']}/clips/{cid}"
        tone = ctx["data"].parent / "md-tone.mp3"
        subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", "sine=f=500:duration=0.6", str(tone)], check=True)
        st_, au = call("POST", "/api/audio/upload?kind=voice&name=TEST%20member%20delete%20sound", raw=tone.read_bytes(), headers={"X-Filename": "md.mp3"})
        assert st_ == 200, au
        aid = au["id"]
        body = {"cast": {"characters": [{"actions": [{"move": mv, "when": "in:characters.1"}]}], "things": {"count": 1}},
                "images": {"layers": {"characters.0": {"x": 20}, "characters.1": {"x": 70}, "things.0": {"x": 40}, "things.1": {"x": 60}}},
                "template_settings": {}}
        if aid:
            body["sfx"] = [{"audio": aid, "when": "in:characters.0"}, {"audio": aid, "when": "enter:things.1", "offset": 0.5}]
        ok(base, body)
        c = next(x for x in reel(r["id"])["clips"] if x["id"] == cid)
        assert c["cast"]["characters"][0]["actions"][0]["when"] == "start", c["cast"]
        assert c["images"]["layers"] == {"characters.0": {"x": 20}, "things.0": {"x": 40}}, c["images"]
        if aid:
            assert [x["when"] for x in c["sfx"]] == ["in:characters.0", "start"] and c["sfx"][1]["offset"] == 0.5, c["sfx"]
        # a scene with its template's cast (no own cast): a voice piece naming a third character starts at the start
        ok(base, {"cast": None})
        if aid:
            vm = [{"audio": aid, "start": "in:characters.2", "offset": 0.3, "duration": 1.0}, {"audio": aid, "start": "in:characters.1", "duration": 1.0}]
            ok(base, {"voice_more": vm})
            got = next(x for x in reel(r["id"])["clips"] if x["id"] == cid)["voice_more"]
            assert [x["start"] for x in got] == ["start", "in:characters.1"] and got[0]["offset"] == 0.3, got
    finally:
        if r:
            call("DELETE", f"/api/reels/{r['id']}")
        if rp:
            call("DELETE", f"/api/projects/{rp['id']}")
        call("DELETE", f"/api/templates/{t['id']}")
        if aid:
            call("DELETE", f"/api/audio/{aid}")


def t_step_names(ctx):
    """2026-12-08 (Ayan, item 9): each step of a movement can be named ("wind up"); the name is kept and shown in the
    Step dropdown. A blank name, a non-text name or one over 40 characters is refused; steps without a name play as before."""
    m = ok("/api/movements", {"name": "TEST step names", "steps": [{"name": "wind up", "part": "head", "kind": "nod"}, {"part": "head", "kind": "nod"}]})
    try:
        assert m["steps"][0]["name"] == "wind up" and "name" not in m["steps"][1], m["steps"]
        got = {x["id"]: x for x in ok("/api/movements", method="GET")["movements"]}[m["id"]]
        assert got["steps"][0]["name"] == "wind up", got
        for bad in ("", "   ", "x" * 41, 7):
            st_, d = call("POST", "/api/movements", {"id": m["id"], "steps": [{"name": bad, "part": "head", "kind": "nod"}]})
            assert st_ == 400 and "name is 1 to 40" in d["error"], (bad, st_, d)
        ok("/api/movements", {"id": m["id"], "steps": [{"name": "x" * 40, "part": "head", "kind": "nod"}]})
    finally:
        ok(f"/api/movements/{m['id']}", method="DELETE")


def t_to_project(ctx):
    """(2026-12-08, Ayan) ⇪ Add to project on a video's own card (images, videos, BG elements): it moves to the project,
    keeps its id so the video's scenes still use it (an image card's own picture moves into the project's folder); a name
    the project already has is asked about: 409 until clash is "use" (scenes switch to the project's) or "both" ("Name (2)")."""
    SQ = b'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 10 10"><rect width="10" height="10" fill="#c63"/></svg>'
    r = new_reel("cinematic-nature", "TEST to project (delete me)", ("one", "two"))
    rid, pid = r["id"], r["project"]
    c1, c2 = [c["id"] for c in r["clips"]]
    proj = lambda: next(x for x in state()["projects"] if x["id"] == pid)
    els_before = proj().get("elements") or []
    def card(name):
        x = ok(f"/api/reels/{rid}/images", {"kind": "thing", "name": name})
        st_, d = call("POST", f"/api/reels/{rid}/images/{x['id']}/image", raw=SQ, headers={"X-Filename": "lamp.svg"})
        assert st_ == 200, d
        return x["id"]
    a = card("TEST Lamp")
    ok(f"/api/reels/{rid}/clips/{c1}", {"images": {"things": [a]}})
    moved = ok(f"/api/reels/{rid}/to-project", {"kind": "images", "id": a})
    assert moved["name"] == "TEST Lamp" and not moved["used"], moved
    pa = next(x for x in proj()["images"] if x["id"] == a)
    assert pa["image"].startswith(f"media/images/project-images/{pid}/") and (ctx["data"] / pa["image"]).is_file(), pa
    assert not any(x["id"] == a for x in reel(rid).get("images", [])) and reel(rid)["clips"][0]["images"]["things"] == [a]   # the scene still uses it
    # the same name again: asked, nothing changes until answered
    b = card("TEST Lamp")
    ok(f"/api/reels/{rid}/clips/{c2}", {"images": {"things": [b]}})
    st_, d = call("POST", f"/api/reels/{rid}/to-project", {"kind": "images", "id": b})
    assert st_ == 409 and d["clash"] and d["project_card"] == a and d["name"] == "TEST Lamp", (st_, d)
    assert any(x["id"] == b for x in reel(rid)["images"])
    both = ok(f"/api/reels/{rid}/to-project", {"kind": "images", "id": b, "clash": "both"})
    assert both["name"] == "TEST Lamp (2)" and [x["name"] for x in proj()["images"] if x["name"].startswith("TEST Lamp")] == ["TEST Lamp", "TEST Lamp (2)"], both
    c = card("test lamp")   # names match whatever the case
    ok(f"/api/reels/{rid}/clips/{c2}", {"images": {"things": [c]}})
    use = ok(f"/api/reels/{rid}/to-project", {"kind": "images", "id": c, "clash": "use"})
    assert use["used"] == "TEST Lamp" and reel(rid)["clips"][1]["images"]["things"] == [a] and not any(x["id"] == c for x in reel(rid).get("images", [])), use
    assert not any(x["id"] == c for x in proj()["images"])
    # video cards and BG elements
    v = ok(f"/api/reels/{rid}/videos", {"name": "TEST Sea"})
    ok(f"/api/reels/{rid}/to-project", {"kind": "videos", "id": v["id"]})
    assert any(x["id"] == v["id"] for x in proj()["videos"]) and not any(x["id"] == v["id"] for x in reel(rid).get("videos", []))
    v2 = ok(f"/api/reels/{rid}/videos", {"name": "TEST Sea"})
    assert call("POST", f"/api/reels/{rid}/to-project", {"kind": "videos", "id": v2["id"]})[0] == 409
    ok(f"/api/reels/{rid}/to-project", {"kind": "videos", "id": v2["id"], "clash": "both"})
    ok(f"/api/reels/{rid}", {"elements": [{"name": "TEST stars", "element": "el-twinkle"}]})
    ok(f"/api/reels/{rid}/to-project", {"kind": "elements", "index": 0})
    assert [e["name"] for e in proj()["elements"]][-1] == "TEST stars" and not reel(rid).get("elements"), proj()["elements"]
    # what's refused
    for bad, code in (({"kind": "places", "id": a}, 400), ({"kind": "images", "id": "s-nope"}, 404), ({"kind": "elements", "index": 5}, 404), ({"kind": "images", "id": a, "clash": "maybe"}, 400)):
        assert call("POST", f"/api/reels/{rid}/to-project", bad)[0] == code, bad
    # tidy: the project as it was
    for x in proj()["images"]:
        if x["name"].startswith("TEST Lamp"): ok(f"/api/projects/{pid}/images/{x['id']}", method="DELETE")
    for x in proj()["videos"]:
        if x["name"] == "TEST Sea": ok(f"/api/projects/{pid}/videos/{x['id']}", method="DELETE")
    ok("/api/projects", {"id": pid, "elements": els_before})
    ok(f"/api/reels/{rid}", method="DELETE")


def t_clips_dec8(ctx):
    """(2026-12-08, Ayan) Clips keep their names when moved; Duplicate copies the whole scene (its template's own
    settings, cast sizes, layers, SFX, elements); the video's JSON export and import keep them; the one-time naming."""
    SQ = '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 10 10"><rect width="10" height="10" fill="#c63"/></svg>'
    im = ok("/api/images/code", {"name": "Dup Pic", "svg": SQ, "tags": "character"})
    r = new_reel("cinematic-nature", "TEST clips dec8 (delete me)", ("one", "two", "three"))
    rid, ids = r["id"], [c["id"] for c in r["clips"]]
    assert [c["name"] for c in r["clips"]] == ["Clip 1", "Clip 2", "Clip 3"], r["clips"]
    # moving clips never renames them
    ok(f"/api/reels/{rid}/order", {"clip_ids": [ids[2], ids[0], ids[1]]})
    assert [c["name"] for c in reel(rid)["clips"]] == ["Clip 3", "Clip 1", "Clip 2"]
    n4 = ok(f"/api/reels/{rid}/clips", {"prompt": "four"})
    assert n4["name"] == "Clip 4", n4
    ok(f"/api/reels/{rid}/clips/{ids[0]}", {"name": "The hook"})
    ok(f"/api/reels/{rid}/clips/{ids[1]}", {"name": ""})   # cleared: a Clip <n> name again, never another clip's
    names = [c["name"] for c in reel(rid)["clips"]]
    assert "The hook" in names and len(set(names)) == 4 and all(n for n in names), names
    # duplicate: everything that says what it shows
    base = f"/api/reels/{rid}/clips/{ids[0]}"
    own_for(base, pics=[im["id"]])
    card = next(x for x in reel(rid)["images"] if x["name"] == f"own {im['id']}")
    tpl = reel(rid)["clips"][1].get("template_effective") or reel(rid)["clips"][1].get("template")
    cast = {"characters": [{"size": 72, "x": 30, "lift": 4, "faces": "left"}], "things": {"count": 1}}
    ok(base, {"images": {"characters": [card["id"]], "layers": {"characters.0": {"x": 40, "size": 70}}, "morphs": {"characters.0": {"blur": 2}}},
              "cast": cast, "sfx": [], "narration": "Hello there", "on_screen_text": "Big", "description": "note", "voice_pick": "same"})
    src = next(c for c in reel(rid)["clips"] if c["id"] == ids[0])
    d = ok(f"{base}/duplicate")
    clips = reel(rid)["clips"]
    at = [c["id"] for c in clips].index(ids[0])
    assert clips[at + 1]["id"] == d["id"] and d["name"] == "The hook (copy)", (d["name"], [c["id"] for c in clips])
    for k in ("images", "cast", "sfx", "narration", "on_screen_text", "description", "voice_pick", "template", "prompt"):
        assert d.get(k) == src.get(k), (k, d.get(k), src.get(k))
    assert d["cast"]["characters"][0]["size"] == 72 and d["images"]["layers"]["characters.0"]["size"] == 70
    assert not d.get("original") and d["status"] == "new" and not d.get("rendered") and not d.get("voice")
    assert call("GET", f"{base}/duplicate")[0] in (404, 405)
    # the video's JSON export, imported into a new video, keeps the template-level settings
    doc = ok(f"/api/reels/{rid}/export", method="GET")
    sc = next(s for s in doc["scenes"] if s.get("name") == "The hook")
    assert sc["cast"] == src["cast"] and sc["images"]["layers"] == src["images"]["layers"] and sc["images"]["morphs"] == src["images"]["morphs"], sc
    r2 = new_reel("cinematic-nature", "TEST clips dec8 import (delete me)", ("x",))
    res = ok(f"/api/reels/{r2['id']}/import", {"doc": doc, "apply": True})
    got = reel(r2["id"])["clips"]
    hook = next((c for c in got if c.get("name") == "The hook"), None)
    assert hook and hook["cast"] == src["cast"] and hook["images"]["layers"] == src["images"]["layers"], (res.get("issues"), hook)
    for x in (rid, r2["id"]):
        ok(f"/api/reels/{x}", method="DELETE")
    ok(f"/api/images/{im['id']}", method="DELETE")
    # the one-time naming at start: clips saved without a name keep the label they showed (a second studio on its own data)
    mk = ctx["data"] / "work" / "migrations" / "clip-names-2026-12-08.done"
    assert mk.is_file(), "the start writes its marker"


def t_import_gen(ctx):
    """A video document whose cards are got at Compile (gen on images and videos cards), its scenes naming those cards
    by name or by the document's own ids before they have files; kept on export and on a second import."""
    gen = {"prompt": "ripe banana", "via": "wikimedia-commons", "tries": 2, "on_fail": "last", "options": {"type": "svg"}}
    doc = {"title": "Banana market", "images": [
              {"id": "s-banmkt", "name": "Banana market", "kind": "place", "notes": "a busy fruit market", "gen": {"prompt": "fruit market", "via": "wikimedia-commons"}},
              {"name": "Banana", "kind": "thing", "gen": gen},
              {"name": "Bad gen", "kind": "thing", "gen": {"prompt": "x", "via": "kling"}}],
           "videos": [{"id": "v-sky", "name": "Sky", "gen": {"prompt": "clouds", "via": "wikimedia-commons-videos"}}],
           "scenes": [{"prompt": "the market", "images": {"place": "s-banmkt", "things": ["Banana"]}, "bg": {"video": "v-sky"}},
                      {"prompt": "close up", "images": {"things": ["banana"]}, "bg": {"video": "Sky"}}]}
    c = ok("/api/reels/import", {"project_id": "cinematic-nature", "doc": doc})
    by = {x["id"]: x for x in c["issues"]}
    assert set(by) == {"images[2].gen"}, by   # only the bad gen: the scenes find the document's cards while checking
    a = ok("/api/reels/import", {"project_id": "cinematic-nature", "doc": doc, "apply": True})
    r = reel(a["reel"]["id"])
    cards = {x["name"]: x for x in r["images"]}
    assert cards["Banana"]["gen"]["options"] == {"type": "svg"} and cards["Banana market"]["gen"]["prompt"] == "fruit market" and "gen" not in cards["Bad gen"], cards
    sky = next(v for v in r["videos"] if v["name"] == "Sky")
    assert sky["gen"]["via"] == "wikimedia-commons-videos" and sky["gen_due"] is True, sky
    c0, c1 = r["clips"]
    assert c0["images"] == {"place": cards["Banana market"]["id"], "things": [cards["Banana"]["id"]]} and c0["bg"] == {"video": sky["id"]}, c0
    assert c1["images"]["things"] == [cards["Banana"]["id"]] and c1["bg"] == {"video": sky["id"]}, c1
    assert {d["id"] for d in r["gen_due"]} == {cards["Banana market"]["id"], cards["Banana"]["id"], sky["id"]}, r["gen_due"]   # Compile makes them first
    # exported: cards with their gen (not what they made), scenes naming cards by name; imported again: the same cards
    st_, ex = call("GET", f"/api/reels/{r['id']}/export")
    assert st_ == 200, ex
    if True:
        ei = {x["name"]: x for x in ex["images"]}
        assert ei["Banana"]["gen"]["prompt"] == "ripe banana" and "result" not in ei["Banana"]["gen"], ei
        assert ex["videos"][0]["gen"]["prompt"] == "clouds" and ex["scenes"][0]["images"]["things"] == ["Banana"] and ex["scenes"][0]["bg"]["video"] == "Sky", ex["scenes"][0]
        ok(f"/api/reels/{r['id']}/import", {"doc": ex, "apply": True})
        r2 = reel(r["id"])
        assert [v["id"] for v in r2["videos"]] == [sky["id"]] and r2["clips"][0]["bg"] == {"video": sky["id"]}, r2["videos"]
        assert r2["clips"][0]["images"]["things"] == [cards["Banana"]["id"]], r2["clips"][0]
    ok(f"/api/reels/{r['id']}", method="DELETE")
    # a project document's common cards keep their gen too, and its videos' scenes name them
    pdoc = {"format": "pixel-studios-project", "version": 1, "project": {"name": "Gen import project", "site": "kling"},
            "images": [{"name": "Lab", "kind": "place", "gen": {"prompt": "laboratory", "via": "wikimedia-commons"}}, {"name": "Bad", "kind": "thing", "gen": {"prompt": "x", "via": "kling"}}],
            "videos": [{"title": "One", "scenes": [{"prompt": "in the lab", "images": {"place": "Lab"}}]}]}
    pc = ok("/api/projects/import", {"doc": pdoc})
    assert "project.images[1].gen" in {x["id"] for x in pc["issues"]}, pc["issues"]
    pa = ok("/api/projects/import", {"doc": pdoc, "apply": True})
    pj = next(x for x in state()["projects"] if x["id"] == pa["project"]["id"])
    lab = next(x for x in pj["images"] if x["name"] == "Lab")
    assert lab["gen"]["prompt"] == "laboratory" and "gen" not in next(x for x in pj["images"] if x["name"] == "Bad"), pj["images"]
    one = reel(next(x["id"] for x in state()["reels"] if x["project"] == pj["id"]))
    assert one["clips"][0]["images"]["place"] == lab["id"] and [d["id"] for d in one["gen_due"]] == [lab["id"]], (one["clips"][0], one["gen_due"])


def t_round_1130(ctx):
    """2026-11-30: rigged drawings tagged "rigged" by themselves; a rigged picture's Movements; Catalog → Images tabs;
    a template's What it needs set by the owner; a project's own user instructions (its own file); posted by hand."""
    rig = '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 10 10"><g id="ps-head"><circle cx="5" cy="3" r="2"/></g><g id="ps-tail"><rect width="1" height="3"/></g></svg>'
    im = ok("/api/images/code", {"name": "TEST rigged fox", "svg": rig, "tags": "fox"})
    assert im["rig"] == ["head", "tail"] and im["tags"] == ["fox", "rigged"], im
    im = ok(f"/api/images/{im['id']}", {"tags": "fox, animal"})   # the tag is given when it's added; taking it off is the owner's choice
    assert im["tags"] == ["fox", "animal"], im
    plain = ok("/api/images/code", {"name": "TEST plain", "svg": '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 2 2"><rect width="2" height="2"/></svg>'})
    assert "rigged" not in plain["tags"] and "rig" not in plain
    st_, d = call("POST", f"/api/images/{plain['id']}", {"tags": "rigged"})   # marked rigged by hand: its drawing is checked
    assert st_ == 400 and "no named parts" in d["error"], d
    assert "rigged" in ok(f"/api/images/{im['id']}", {"tags": "fox, rigged"})["tags"]   # one with parts can have it back
    # Movements
    mv = {"moves": {"wave": {"speed": 2, "note": "big wave"}, "blink": {"on": False}}, "custom": [{"name": "Tail wag", "part": "tail", "kind": "swing", "when": "always", "amount": 1.5}]}
    for bad in ({"moves": {"dance": {}}}, {"moves": {"wave": {"speed": 9}}}, {"custom": [{"name": "x", "part": "tail", "kind": "fly"}]}, {"custom": [{"name": "", "part": "tail", "kind": "swing"}]}, {"other": 1}):
        assert call("POST", f"/api/images/{im['id']}", {"moves": bad})[0] == 400, bad
    im = ok(f"/api/images/{im['id']}", {"moves": mv})
    assert im["moves"]["custom"][0]["kind"] == "swing" and im["moves"]["moves"]["blink"]["on"] is False, im
    idx = json.loads((ctx["data"] / "media" / "image-index.json").read_text())
    assert next(x for x in idx["images"] if x["id"] == im["id"])["moves"]["moves"]["wave"]["speed"] == 2   # agents read it there
    assert "moves" not in ok(f"/api/images/{im['id']}", {"moves": None})
    # Catalog → Images tabs
    assert call("POST", "/api/images/tabs", {"tabs": [{"name": ""}]})[0] == 400
    assert call("POST", "/api/images/tabs", {"tabs": [{"name": "x", "kind": "gif"}]})[0] == 400
    tabs = ok("/api/images/tabs", {"tabs": [{"name": "Rigged", "tags": ["Rigged"]}, {"name": "Space", "tags": ["space", "planet"], "any": True, "q": "moon", "kind": "svg"}]})["tabs"]
    assert tabs[0]["id"].startswith("it-") and tabs[0]["tags"] == ["rigged"] and tabs[1]["any"] is True and state()["image_tabs"] == tabs, tabs
    ok("/api/images/tabs", {"tabs": []})
    # a template's What it needs
    t = ok("/api/templates", {"name": "TEST needs", "from": "story-card"})
    assert call("POST", "/api/templates", {"id": t["id"], "needs_own": {"characters": 21}})[0] == 400
    assert call("POST", "/api/templates", {"id": t["id"], "needs_own": {"place": "maybe"}})[0] == 400
    t2 = ok("/api/templates", {"id": t["id"], "needs_own": {"characters": 2, "text": "required"}})
    assert t2["needs"]["characters"] == 2 and t2["needs"]["text"] == "required" and t2["needs_own"] == {"characters": 2, "text": "required"}, t2
    assert "needs_own" not in ok("/api/templates", {"id": t["id"], "needs_own": {}}) and ok("/api/templates", {"id": t["id"]})["needs"] == t["needs"]
    ok(f"/api/templates/{t['id']}", method="DELETE")
    # a project's own user instructions
    p = ok("/api/projects", {"name": "TEST instr project", "topic": "t", "site": "kling", "format": "vertical"})
    assert call("POST", "/api/instructions", {"title": "x", "text": "y", "project": "nope"})[0] == 400
    u = ok("/api/instructions", {"title": "English here", "text": "Narration in English only.", "project": p["id"]})
    g = ok(f"/api/instructions?project={p['id']}", method="GET")
    assert g["file"] == f"work/project-instructions/{p['id']}.md" and [x["id"] for x in g["instructions"]] == [u["id"]] and "English here" in g["enabled_text"], g
    assert "English here" in (ctx["data"] / g["file"]).read_text() and "English here" not in ok("/api/instructions", method="GET")["enabled_text"]
    assert "project-instructions" in (ctx["data"] / "work" / "user-instructions.md").read_text()   # the owner's file points agents there
    ok(f"/api/instructions/{u['id']}", method="DELETE")
    assert not (ctx["data"] / g["file"]).exists()   # no cards left: its file goes
    # posted by hand: the video itself, and on one account
    r = new_reel(p["id"], "TEST posted", ("a",))
    assert call("POST", f"/api/reels/{r['id']}", {"posted": {"url": "ftp://x"}})[0] == 400
    x = ok(f"/api/reels/{r['id']}", {"posted": {"where": "TikTok", "url": "https://example.com/v/1"}})
    assert x["posted"]["where"] == "TikTok" and x["posted"]["at"], x
    assert "posted" not in ok(f"/api/reels/{r['id']}", {"posted": None})
    acc = ig_account("TEST hand", "555001")
    ok("/api/projects", {"id": p["id"], "accounts": {"instagram": [acc["id"]], "youtube": []}})
    base = f"/api/reels/{r['id']}/publish/instagram/{acc['id']}/mark"
    assert call("POST", base, {"posted": "yes"})[0] == 400
    d = ok(base, {"posted": True, "url": "https://www.instagram.com/reel/X/"})
    rec = d["publish"]["instagram"][acc["id"]]
    assert rec["state"] == "posted" and rec["manual"] is True and rec["permalink"].endswith("/X/"), rec
    d = ok(base, {"posted": False})
    assert d["publish"]["instagram"][acc["id"]]["state"] != "posted"
    ok(f"/api/accounts/instagram/{acc['id']}", method="DELETE")
    ok(f"/api/reels/{r['id']}", method="DELETE")
    for x in (im, plain):
        ok(f"/api/images/{x['id']}", method="DELETE")


def t_round_1130b(ctx):
    """2026-11-30 (later): the Movements catalog (built-in, yours, complex ones of several steps) and pictures using it;
    Audios and Videos tabs; a project's audio (Components → Audio); a scene keeping the scene before's background;
    a block of your own with a movement of its own."""
    st_ = state()
    ids = {m["id"] for m in st_["movements"]}
    assert {"talk", "blink", "nod", "wave", "walk", "idle", "m-tail-wag", "m-excited"} <= ids, ids
    assert len(next(m for m in st_["movements"] if m["id"] == "m-excited")["steps"]) == 4
    for bad in ({"name": "", "steps": [{"part": "head", "kind": "bob"}]}, {"name": "X", "steps": []}, {"name": "X", "steps": [{"part": "Head!", "kind": "bob"}]},
                {"name": "X", "steps": [{"part": "head", "kind": "fly"}]}, {"name": "X", "steps": [{"part": "head", "kind": "bob", "amount": 9}]}, {"name": "Talk", "steps": [{"part": "head", "kind": "bob"}]},
                {"name": "X", "steps": [{"part": "head", "kind": "bob"}], "when": "sometimes"}, {"from": "talk"}):
        assert call("POST", "/api/movements", bad)[0] == 400, bad
    m = ok("/api/movements", {"name": "TEST hop", "description": "Head bobs and pulses, arms swing", "tags": "happy, test", "when": "talking",
                               "steps": [{"part": "head", "kind": "bob"}, {"part": "head", "kind": "pulse", "amount": 0.5}, {"part": "arm-l", "kind": "swing"}, {"part": "arm-r", "kind": "swing", "mirror": True}]})
    assert m["id"].startswith("mv-") and len(m["steps"]) == 4 and m["tags"] == ["happy", "test"] and m["builtin"] is False, m
    assert call("POST", "/api/movements", {"name": "TEST hop", "steps": [{"part": "head", "kind": "bob"}]})[0] == 400   # names are unique
    cp = ok("/api/movements", {"from": "m-tail-wag"})
    assert cp["name"] == "Tail wag (mine)" and cp["steps"][0]["part"] == "tail", cp
    assert call("POST", "/api/movements", {"id": "m-tail-wag", "name": "x"})[0] == 400   # built-in ones don't change
    m = ok("/api/movements", {"id": m["id"], "description": "changed"})
    assert m["description"] == "changed" and len(m["steps"]) == 4
    # a picture picks movements from the catalog
    rig = '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 10 10"><g id="ps-head"><circle cx="5" cy="3" r="2"/></g><g id="ps-arm-l"><rect width="1" height="3"/></g></svg>'
    im = ok("/api/images/code", {"name": "TEST hopper", "svg": rig})
    assert call("POST", f"/api/images/{im['id']}", {"moves": {"custom": [{"movement": "mv-nope"}]}})[0] == 400
    assert call("POST", f"/api/images/{im['id']}", {"moves": {"custom": [{"movement": "talk"}]}})[0] == 400   # built-in actions are set in moves
    im = ok(f"/api/images/{im['id']}", {"moves": {"moves": {"talk": {"speed": 1.5}}, "custom": [{"movement": m["id"], "speed": 2, "when": "always", "note": "big"}, {"movement": "m-head-bob", "on": False}]}})
    assert [c["movement"] for c in im["moves"]["custom"]] == [m["id"], "m-head-bob"], im
    assert call("DELETE", f"/api/movements/{m['id']}")[0] == 400   # in use
    assert call("DELETE", "/api/movements/talk")[0] == 400
    ok(f"/api/images/{im['id']}", {"moves": None})
    ok(f"/api/movements/{m['id']}", method="DELETE"); ok(f"/api/movements/{cp['id']}", method="DELETE")
    assert m["id"] not in {x["id"] for x in state()["movements"]}
    ok(f"/api/images/{im['id']}", method="DELETE")
    # Audios and Videos tabs
    assert call("POST", "/api/audio/tabs", {"tabs": [{"name": "x", "kind": "svg"}]})[0] == 400
    assert call("POST", "/api/videos/tabs", {"tabs": [{"name": "x", "kind": "music"}]})[0] == 400
    at = ok("/api/audio/tabs", {"tabs": [{"name": "Calm", "kind": "music", "tags": ["Calm"]}]})["tabs"]
    vt = ok("/api/videos/tabs", {"tabs": [{"name": "Sky", "q": "cloud"}]})["tabs"]
    assert state()["audio_tabs"] == at and state()["video_tabs"] == vt and at[0]["tags"] == ["calm"], (at, vt)
    ok("/api/audio/tabs", {"tabs": []}); ok("/api/videos/tabs", {"tabs": []})
    # a project's audio (Components → Audio)
    p = ok("/api/projects", {"name": "TEST comp project", "topic": "t", "site": "kling", "format": "vertical"})
    assert call("POST", "/api/projects", {"id": p["id"], "audios": ["aud-nope"]})[0] == 400
    a_id = state()["audio"][0]["id"] if state()["audio"] else None
    if a_id:
        p2 = ok("/api/projects", {"id": p["id"], "audios": [a_id, a_id]})
        assert next(x for x in state()["projects"] if x["id"] == p["id"])["audios"] == [a_id], p2
    # a scene keeping the scene before's background
    r = new_reel(p["id"], "TEST same bg", ("a", "b"))
    c1 = r["clips"][1]["id"]
    assert call("POST", f"/api/reels/{r['id']}/clips/{c1}", {"bg": {"same": "yes"}})[0] == 400
    x = ok(f"/api/reels/{r['id']}/clips/{c1}", {"bg": {"same": True, "motion": ["snow"]}})
    assert x["bg"] == {"same": True}, x   # only that: the rest comes from the scene before
    assert ok(f"/api/reels/{r['id']}/clips/{c1}", {"bg": {}}).get("bg") in (None, {})
    ok(f"/api/reels/{r['id']}", method="DELETE")
    # a block of your own with a movement of its own
    base = next(b for b in state()["templates"]["blocks"] if b["kind"] == "things" and b["builtin"])
    for bad in ({"keyframes": "from{opacity:0}to{opacity:1}"}, {"keyframes": "from{color:red}", "duration": 1}, {"keyframes": "from{opacity:0", "duration": 1},
                {"keyframes": "<script>", "duration": 1}, {"keyframes": "from{opacity:0}to{opacity:1}", "duration": 1, "easing": "bouncy"}):
        assert call("POST", "/api/templates/blocks", {"from": base["id"], "name": "TEST bad", "custom": bad})[0] == 400, bad
    assert call("POST", "/api/templates/blocks", {"from": next(b["id"] for b in state()["templates"]["blocks"] if b["kind"] == "layout"), "name": "TEST layout", "custom": {"keyframes": "from{opacity:0}to{opacity:1}", "duration": 1}})[0] == 400
    b = ok("/api/templates/blocks", {"from": base["id"], "name": "TEST swing things", "custom": {"keyframes": "0%,100%{rotate:-4deg}50%{rotate:4deg}", "duration": 1.2, "loop": True}})
    assert b["custom"]["loop"] is True and "its own movement on the things" in b["instruction"], b
    b2 = ok("/api/templates/blocks", {"from": b["id"], "name": "TEST swing copy"})
    assert b2["custom"]["keyframes"] == b["custom"]["keyframes"]   # a copy keeps it
    assert "custom" not in ok("/api/templates/blocks", {"id": b2["id"], "custom": None})
    for x in (b, b2):
        ok(f"/api/templates/blocks/{x['id']}", method="DELETE")


def t_round_1130c(ctx):
    """2026-11-30 (night): Movable aspects (the parts drawings can have); movements' ways for kinds of picture (on
    built-in ones too) and a picture's own way (an override); a template's cast (up to 3 characters, things)."""
    asp = {a["id"]: a for a in state()["aspects"]}
    assert {"head", "mouth", "arm-l", "tail", "wing-l", "glow"} <= set(asp) and [p["id"] for p in asp["mouth"]["positions"]][:2] == ["closed", "open"], list(asp)   # (more since 2026-12-01: faces)
    for bad in ({"id": "Bad Id", "name": "x", "tags": ["thing"]}, {"id": "trunk", "name": "", "tags": ["thing"]}, {"id": "trunk", "name": "Trunk", "tags": ["animal"]},
                {"id": "trunk", "name": "Trunk", "tags": ["character"], "pivot": "middle"}, {"id": "trunk", "name": "Trunk", "tags": ["character"], "positions": [{"id": "up", "name": "Up"}]}):
        assert call("POST", "/api/aspects", bad)[0] == 400, bad
    tr = ok("/api/aspects", {"id": "ps-trunk", "name": "Trunk", "description": "An elephant's trunk", "tags": ["character", "animal"], "pivot": "top",
                              "positions": [{"id": "down", "name": "Down"}, {"id": "up", "name": "Up", "note": "raised"}]})
    assert tr["id"] == "trunk" and tr["builtin"] is False and len(tr["positions"]) == 2 and "trunk" in {a["id"] for a in state()["aspects"]}, tr
    assert call("DELETE", "/api/aspects/head")[0] == 400
    ok("/api/aspects/trunk", method="DELETE")
    # ways for kinds of picture: on a built-in movement (only its ways), and on yours
    assert call("POST", "/api/movements", {"id": "walk", "name": "x"})[0] == 400
    assert call("POST", "/api/movements", {"id": "walk", "variants": [{"tags": [], "steps": [{"part": "leg-l", "kind": "swing"}]}]})[0] == 400
    w = ok("/api/movements", {"id": "walk", "variants": [{"tags": ["animal"], "steps": [{"part": "leg-l", "kind": "swing"}, {"part": "leg-r", "kind": "swing", "mirror": True}]}]})
    assert w["variants"][0]["tags"] == ["animal"] and w["action"] == "walk" and w["builtin"] is True, w
    assert next(m for m in state()["movements"] if m["id"] == "walk")["variants"] == w["variants"]
    assert "variants" not in ok("/api/movements", {"id": "walk", "variants": []})
    m = ok("/api/movements", {"name": "TEST waddle", "steps": [{"part": "leg-l", "kind": "swing"}], "variants": [{"tags": ["bird"], "steps": [{"part": "wing-l", "kind": "swing"}], "when": "talking"}]})
    assert m["variants"][0]["when"] == "talking"
    # a picture's own way (overrides the catalog's), on a movement and on a built-in action
    rig = '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 10 10"><g id="ps-head"><circle cx="5" cy="3" r="2"/></g><g id="ps-leg-l"><rect width="1" height="3"/></g></svg>'
    im = ok("/api/images/code", {"name": "TEST waddler", "svg": rig, "tags": "bird"})
    assert call("POST", f"/api/images/{im['id']}", {"moves": {"custom": [{"movement": m["id"], "steps": [{"part": "head", "kind": "fly"}]}]}})[0] == 400
    im = ok(f"/api/images/{im['id']}", {"moves": {"moves": {"walk": {"steps": [{"part": "leg-l", "kind": "bob"}]}}, "custom": [{"movement": m["id"], "steps": [{"part": "head", "kind": "pulse"}, {"part": "head", "kind": "swing"}]}]}})
    assert im["moves"]["custom"][0]["steps"][1]["kind"] == "swing" and im["moves"]["moves"]["walk"]["steps"][0]["kind"] == "bob", im
    ok(f"/api/images/{im['id']}", method="DELETE"); ok(f"/api/movements/{m['id']}", method="DELETE")
    # a template's cast
    t = ok("/api/templates", {"name": "TEST cast", "from": "story-card"})
    for bad in ({"characters": [{}] * 21}, {"characters": [{"x": 251}]}, {"characters": [{"block": "no-such"}]}, {"characters": [{"block": "slow-zoom-in"}]}, {"things": {"size": 5}}, {"crowd": 1}):
        assert call("POST", "/api/templates", {"id": t["id"], "cast": bad})[0] == 400, bad
    t2 = ok("/api/templates", {"id": t["id"], "cast": {"characters": [{"x": 20}, {"faces": "left"}, {"size": 40, "lift": 10, "delay": 1.5}], "things": {"size": 150, "max": 2}}})
    assert t2["needs"]["characters"] == 3 and t2["cast"]["things"]["max"] == 2 and t2["cast"]["characters"][2]["lift"] == 10, t2
    assert "cast" not in ok("/api/templates", {"id": t["id"], "cast": None})
    ok(f"/api/templates/{t['id']}", method="DELETE")


def t_round_1130d(ctx):
    """2026-11-30 (late night): renderers apart from generators; built-in movable aspects changed and put back; a
    template's characters and things each with their own settings, and its own instructions; project documents with
    audios and instructions."""
    import socket
    with socket.socket() as so:
        so.bind(("127.0.0.1", 0)); port = so.getsockname()[1]
    (ctx["data"] / "models" / "test-render").mkdir(parents=True, exist_ok=True)
    rm = ok("/api/local-models", {"name": "TEST renderer", "role": "render", "type": "service", "start": "true", "port": port, "health": "/health", "folder": "test-render"})
    site = next(x for x in state()["sites"] if x["id"] == rm["id"])
    assert site["kind"] == "render" and rm["show_in"] == "render", (site, rm)
    p = ok("/api/projects", {"name": "TEST on a renderer", "site": rm["id"], "format": "vertical"})   # a project can still be made on it
    assert p["site"] == rm["id"]
    ok(f"/api/projects/{p['id']}", method="DELETE"); ok(f"/api/local-models/{rm['id']}", method="DELETE")
    # a built-in movable aspect, changed and put back
    h = ok("/api/aspects", {"id": "head", "name": "Head (mine)", "description": "x", "tags": ["character", "animal"], "pivot": "centre"})
    assert h["builtin"] is True and h["edited"] is True and h["name"] == "Head (mine)", h
    assert next(a for a in state()["aspects"] if a["id"] == "head")["pivot"] == "centre"
    d = ok("/api/aspects/head", method="DELETE")
    assert d["aspect"]["name"] == "Head" and "edited" not in d["aspect"], d
    assert call("DELETE", "/api/aspects/head")[0] == 400
    # each character and thing its own; the template's own instructions
    t = ok("/api/templates", {"name": "TEST each", "from": "story-card"})
    for bad in ({"characters": [{"moves": ["talk"]}]}, {"characters": [{"moves": ["no-such"]}]}, {"characters": [{"settings": "fast"}]}, {"things": {"items": [{"move": "fly"}]}}, {"things": {"items": [{"x": 260}]}}):   # (x -150–250 since 2026-12-01)
        assert call("POST", "/api/templates", {"id": t["id"], "cast": bad})[0] == 400, bad
    t2 = ok("/api/templates", {"id": t["id"], "cast": {"characters": [{"settings": {"enter": 1.2}, "moves": ["m-head-bob"]}], "things": {"items": [{"x": 30, "y": 70, "size": 20, "move": "spin", "delay": 2}, {}]}},
                               "instructions_own": "A calm explainer: the host talks, one prop spins."})
    assert t2["cast"]["characters"][0]["moves"] == ["m-head-bob"] and t2["cast"]["things"]["items"][0]["move"] == "spin", t2
    assert t2["instructions"].startswith("A calm explainer") and t2["instructions_own"].startswith("A calm explainer")
    assert call("POST", "/api/templates", {"id": t["id"], "instructions_own": "x" * 6001})[0] == 400
    assert "instructions_own" not in ok("/api/templates", {"id": t["id"], "instructions_own": ""})
    ok(f"/api/templates/{t['id']}", method="DELETE")
    # a project document: its audio and its own instructions
    aud = state()["audio"][0] if state()["audio"] else None
    doc = {"format": "pixel-studios-project", "version": 1, "project": {"name": "TEST doc project", "site": "kling", **({"audios": [aud["name"], "No such sound"]} if aud else {}),
           "instructions": [{"title": "Hindi only", "text": "Narration in Hindi for this project."}, {"title": ""}]}}
    c = ok("/api/projects/import", {"doc": doc})
    ids = {x["id"] for x in c["issues"]}
    assert "project.instructions[1]" in ids and (not aud or "project.audios[1]" in ids), ids
    a = ok("/api/projects/import", {"doc": doc, "apply": True})
    pid = a["project"]["id"]
    g = ok(f"/api/instructions?project={pid}", method="GET")
    assert [x["title"] for x in g["instructions"]] == ["Hindi only"], g
    if aud:
        assert next(x for x in state()["projects"] if x["id"] == pid)["audios"] == [aud["id"]]
    ok(f"/api/instructions/{g['instructions'][0]['id']}", method="DELETE")


def t_round_1130e(ctx):
    """2026-11-30 (latest): a project's named voices and a scene's pick (or the scene before's); a cast member's way in,
    way out and path; how many things a template shows."""
    p = ok("/api/projects", {"name": "TEST voices", "topic": "t", "site": "kling", "format": "vertical"})
    for bad in ([{"name": ""}], [{"name": "A", "model": "lm-nope"}], [{"name": "A", "style": "shouty"}], [{"name": "A", "speed": 5}], [{"name": "A", "default": True}, {"name": "B", "default": True}], [{"name": "A", "colour": "red"}]):
        assert call("POST", "/api/projects", {"id": p["id"], "voices": bad})[0] == 400, bad
    p2 = ok("/api/projects", {"id": p["id"], "voices": [{"name": "Narrator", "voice": "hf_alpha", "speed": 1.1, "default": True}, {"name": "Kid", "style": "expressive", "language": "hi"}]})
    vs = next(x for x in state()["projects"] if x["id"] == p["id"])["voices"]
    assert [v["name"] for v in vs] == ["Narrator", "Kid"] and all(v["id"].startswith("pv-") for v in vs) and vs[0]["default"] is True, vs
    r = new_reel(p["id"], "TEST who speaks", ("a", "b"))
    c0, c1 = r["clips"][0]["id"], r["clips"][1]["id"]
    assert call("POST", f"/api/reels/{r['id']}/clips/{c0}", {"voice_pick": "pv-nope"})[0] == 400
    ok(f"/api/reels/{r['id']}/clips/{c0}", {"voice_pick": vs[1]["id"], "narration": "Hello"})
    x = ok(f"/api/reels/{r['id']}/clips/{c1}", {"voice_pick": "same"})
    assert x["voice_pick"] == "same"
    assert "voice_pick" not in ok(f"/api/reels/{r['id']}/clips/{c1}", {"voice_pick": ""})
    ok(f"/api/reels/{r['id']}", method="DELETE")
    assert "voices" not in ok("/api/projects", {"id": p["id"], "voices": []})
    # a cast member's way in, way out and path; how many things
    t = ok("/api/templates", {"name": "TEST motion", "from": "story-card"})
    for bad in ({"characters": [{"enter": {"style": "teleport"}}]}, {"characters": [{"exit": {"style": "fade", "at": 99}}]}, {"characters": [{"path": {"points": [{"x": 1, "y": 1}], "duration": 2}}]},
                {"characters": [{"path": {"points": [{"x": 1, "y": 1}, {"x": 2, "y": 2}], "duration": 2, "mode": "bounce"}}]}, {"things": {"count": 31}}, {"things": {"items": [{"enter": {"style": "fade", "duration": 20}}]}}):
        assert call("POST", "/api/templates", {"id": t["id"], "cast": bad})[0] == 400, bad
    t2 = ok("/api/templates", {"id": t["id"], "cast": {"characters": [{"enter": {"style": "from-left", "duration": 1}, "exit": {"style": "fade", "at": 0.5}, "path": {"points": [{"x": 10, "y": 0}, {"x": 90, "y": 0}], "duration": 4, "mode": "pingpong"}}],
                                                       "things": {"count": 2, "items": [{"path": {"points": [{"x": 20, "y": 30}, {"x": 80, "y": 30}], "duration": 3, "mode": "loop"}, "enter": {"style": "pop"}}]}}})
    assert t2["cast"]["characters"][0]["path"]["mode"] == "pingpong" and t2["cast"]["things"]["count"] == 2, t2["cast"]
    # movements only while it comes in, goes out or moves across
    mvid = next(m["id"] for m in state()["movements"] if not m.get("action"))
    for bad in ({"characters": [{"enter": {"style": "fade", "moves": ["mv-nope"]}}]}, {"characters": [{"exit": {"style": "fade", "moves": "x"}}]}, {"things": {"items": [{"path": {"points": [{"x": 1, "y": 1}, {"x": 2, "y": 2}], "duration": 2, "moves": [mvid] * 5}}]}}):
        assert call("POST", "/api/templates", {"id": t["id"], "cast": bad})[0] == 400, bad
    t3 = ok("/api/templates", {"id": t["id"], "cast": {"characters": [{"enter": {"style": "block", "moves": [mvid]}, "exit": {"style": "fade", "moves": [mvid]}, "path": {"points": [{"x": 10, "y": 0}, {"x": 90, "y": 0}], "duration": 4, "moves": [mvid]}}]}})
    assert t3["cast"]["characters"][0]["enter"]["moves"] == [mvid] and t3["cast"]["characters"][0]["path"]["moves"] == [mvid], t3["cast"]
    ok(f"/api/templates/{t['id']}", method="DELETE")
    ok(f"/api/projects/{p['id']}", method="DELETE")


def t_round_1130f(ctx):
    """2026-11-30 (Ayan's 4 points): any number of characters and things; Creation style (styles under headers, a
    project's picks, what agents read); a scene's layers (place, size, turn, see-through, front/back, hidden)."""
    # any number of characters and things (up to 20 and 30)
    t = ok("/api/templates", {"name": "TEST crowd", "from": "story-card"})
    t2 = ok("/api/templates", {"id": t["id"], "cast": {"characters": [{} for _ in range(7)], "things": {"count": 25, "items": [{"x": 10}] * 25}}, "needs_own": {"characters": 7}})
    assert len(t2["cast"]["characters"]) == 7 and t2["cast"]["things"]["count"] == 25, t2["cast"]
    assert call("POST", "/api/templates", {"id": t["id"], "needs_own": {"characters": 21}})[0] == 400
    ok(f"/api/templates/{t['id']}", method="DELETE")
    # creation style: headers, cards, samples, a project's picks
    st = state()
    assert "Visual style" in st["style_headers"] and isinstance(st["styles"], list), st.get("style_headers")
    sm = ok("/api/styles/samples", method="GET")["samples"]
    assert len(sm) >= 12 and {"header", "title", "text", "have"} <= set(sm[0]), sm[:1]
    for bad in ({"header": "Visual style", "title": "", "text": "x"}, {"header": "Visual style", "title": "A", "text": ""}, {"header": "", "title": "A", "text": "x"}):
        assert call("POST", "/api/styles", bad)[0] == 400, bad
    a = ok("/api/styles", {"header": "Visual style", "title": "TEST cel", "text": "Flat cel colours, crisp outlines."})
    b = ok("/api/styles", {"header": "Narration & tone", "title": "TEST warm", "text": "Like a grandparent telling a story."})
    assert a["id"].startswith("cs-") and a["by"] == "you", a
    h = ok("/api/styles/headers", {"name": "TEST lettering"})["headers"]
    assert h[-1] == "TEST lettering" and call("POST", "/api/styles/headers", {"name": "TEST lettering"})[0] == 400
    assert call("POST", "/api/styles/headers/rename", {"from": "Visual style", "to": "x"})[0] == 400   # built in
    lt = ok("/api/styles", {"header": "TEST lettering", "title": "TEST brush", "text": "Brush lettering."})
    assert call("POST", "/api/styles/headers/remove", {"name": "TEST lettering"})[0] == 400   # not while it has styles
    p = ok("/api/projects", {"name": "TEST styled", "topic": "t", "site": "kling", "format": "vertical"})
    for bad in ({"Visual style": "cs-nope"}, {"Visual style": b["id"]}, "x"):
        assert call("POST", "/api/projects", {"id": p["id"], "styles": bad})[0] == 400, bad
    ok("/api/projects", {"id": p["id"], "styles": {"Visual style": a["id"], "Narration & tone": b["id"], "TEST lettering": lt["id"]}})
    txt = ok(f"/api/instructions?project={p['id']}", method="GET")["enabled_text"]
    assert "## Creation style" in txt and "Visual style: TEST cel" in txt and "Flat cel colours" in txt, txt
    lib = (ctx["data"] / "work" / "creation-styles.md").read_text()
    assert "TEST cel" in lib and "## Narration & tone" in lib, lib[:300]
    ok("/api/styles/headers/rename", {"from": "TEST lettering", "to": "TEST letters"})   # a header renamed: the project's pick follows
    pr = next(x for x in state()["projects"] if x["id"] == p["id"])
    assert pr["styles"].get("TEST letters") == lt["id"] and "TEST lettering" not in pr["styles"], pr["styles"]
    assert call("POST", f"/api/styles/{a['id']}", {"header": "Colour & light"})[0] == 400   # picked under Visual style: can't move
    ok(f"/api/styles/{a['id']}", {"text": "Flat cel colours, thick outlines."})
    assert "thick outlines" in ok(f"/api/instructions?project={p['id']}", method="GET")["enabled_text"]
    ok(f"/api/styles/{a['id']}", method="DELETE")   # deleted: the project's pick goes too
    pr = next(x for x in state()["projects"] if x["id"] == p["id"])
    assert "Visual style" not in pr["styles"], pr["styles"]
    for x in (b, lt):
        ok(f"/api/styles/{x['id']}", method="DELETE")
    assert "styles" not in next(x for x in state()["projects"] if x["id"] == p["id"])
    ok("/api/styles/headers/remove", {"name": "TEST letters"})
    # a scene's layers, and more characters than its template shows
    r = new_reel(p["id"], "TEST layers", ("a",))
    cid = r["clips"][0]["id"]
    base = f"/api/reels/{r['id']}/clips/{cid}"
    for bad in ({"layers": {"characters.0": {"rotate": 200}}}, {"layers": {"things.0": {"opacity": 0}}}, {"layers": {"sky": {}}}, {"layers": {"characters.0": {"spin": 1}}},
                {"layers": {"characters.0": {"y": 90}}}, {"layers": {"things.0": {"hide": "yes"}}}, {"layers": {"things.0": {"z": 120}}}, {"layers": "x"}):
        assert call("POST", base, {"images": bad})[0] == 400, bad
    lay = {"characters.0": {"x": 30, "y": 5, "size": 70, "rotate": -10, "opacity": 80, "z": 2}, "things.12": {"hide": True, "z": 1}, "things.1": {}}
    x = ok(base, {"images": {"layers": lay}})
    assert x["images"]["layers"] == {"characters.0": lay["characters.0"], "things.12": lay["things.12"]}, x["images"]   # empty ones left out
    ok(base, {"images": {"morphs": {"characters.11": {"flip": True}}}})   # morphs for more than 3 characters / 10 things too
    ok(f"/api/reels/{r['id']}", method="DELETE")
    ok(f"/api/projects/{p['id']}", method="DELETE")


def t_round_1130g(ctx):
    """2026-11-30 (Ayan's 3 points): each cast member's own turn, see-through and order (the template's Layers), a thing's
    own block settings, more ways in and out, how they speed up, facing the way it goes."""
    t = ok("/api/templates", {"name": "TEST each", "from": "story-card"})
    for bad in ({"characters": [{"rotate": 200}]}, {"characters": [{"opacity": 0}]}, {"characters": [{"z": "front"}]}, {"things": {"items": [{"settings": {"size": 50}}]}},
                {"things": {"items": [{"settings": "x"}]}}, {"characters": [{"enter": {"style": "teleport"}}]}, {"characters": [{"enter": {"style": "bounce", "ease": "wobbly"}}]},
                {"characters": [{"path": {"points": [{"x": 1, "y": 1}, {"x": 9, "y": 1}], "duration": 2, "face": "yes"}}]}):
        assert call("POST", "/api/templates", {"id": t["id"], "cast": bad})[0] == 400, bad
    cast = {"characters": [{"x": 30, "lift": 5, "rotate": -12, "opacity": 80, "z": 3, "enter": {"style": "bounce", "ease": "springy"}, "exit": {"style": "fall", "at": 0.5, "duration": 0.8, "ease": "snappy"},
                            "path": {"points": [{"x": 10, "y": 0}, {"x": 90, "y": 0}, {"x": 40, "y": 0}], "duration": 4, "mode": "pingpong", "ease": "linear", "face": True}}],
            "things": {"count": 2, "items": [{"rotate": 15, "z": 1, "settings": {"enter": "fade", "backing": "card", "backing_colour": "#ffeeaa", "amount": 6}, "enter": {"style": "wipe"}, "exit": {"style": "pop-out"}}]}}
    t2 = ok("/api/templates", {"id": t["id"], "cast": cast})
    assert t2["cast"] == cast, t2["cast"]
    ok(f"/api/templates/{t['id']}", method="DELETE")


def t_round_1130h(ctx):
    """2026-11-30 (round 9): importing a scene with more than 3 characters and its layers; a project's creation style in
    the project format (a style of yours by title, or a new one made from {title, text})."""
    man = ok("/api/images/code", {"name": "TEST imp man", "tags": "character", "svg": '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 10 20"><rect width="10" height="20" fill="#a3242a"/></svg>'})
    p = ok("/api/projects", {"name": "TEST imp crowd", "topic": "t", "site": "kling", "format": "vertical"})
    r = new_reel(p["id"], "TEST imp crowd", ("a",))
    doc = {"scenes": [{"narration": "Chalo", "images": {"characters": [man["name"]] * 6, "layers": {"characters.5": {"x": 20, "rotate": -8}}}},
                      {"narration": "Bad", "images": {"characters": [man["name"]], "layers": {"characters.0": {"rotate": 999}}}}]}
    c = ok(f"/api/reels/{r['id']}/import", {"doc": doc})
    by = {x["id"]: x for x in c["issues"]}
    assert not any(k.endswith("images.characters.max") for k in by), sorted(by)   # 6 is fine now (up to 20)
    assert any(k.endswith("images.layers") for k in by), sorted(by)   # the bad layers are noted
    ok(f"/api/reels/{r['id']}/import", {"doc": doc, "apply": True})
    cl = reel(r["id"])["clips"]
    assert len(cl[0]["images"]["characters"]) == 6 and cl[0]["images"]["layers"] == {"characters.5": {"x": 20, "rotate": -8}}, cl[0]["images"]
    assert "layers" not in cl[1].get("images", {}), cl[1]
    # a scene's voice pick by the voice's name; a project's voices in the project format
    ok("/api/projects", {"id": p["id"], "voices": [{"name": "Narrator", "default": True}, {"name": "Dadaji", "speed": 0.9}]})
    dad = next(v for v in next(x for x in state()["projects"] if x["id"] == p["id"])["voices"] if v["name"] == "Dadaji")
    c = ok(f"/api/reels/{r['id']}/import", {"doc": {"scenes": [{"id": cl[0]["id"], "voice_pick": "dadaji"}, {"id": cl[1]["id"], "voice_pick": "Nobody"}]}})
    assert any(x["id"].endswith("voice_pick") for x in c["issues"]), c["issues"]
    ok(f"/api/reels/{r['id']}/import", {"doc": {"scenes": [{"id": cl[0]["id"], "voice_pick": "dadaji"}, {"id": cl[1]["id"], "voice_pick": "same"}]}, "apply": True})
    cl = reel(r["id"])["clips"]
    assert cl[0]["voice_pick"] == dad["id"] and cl[1]["voice_pick"] == "same", (cl[0].get("voice_pick"), cl[1].get("voice_pick"))
    ok(f"/api/reels/{r['id']}", method="DELETE")
    ok(f"/api/projects/{p['id']}", method="DELETE")
    pv = ok("/api/projects/import", {"doc": {"project": {"name": "TEST imp voices", "site": "kling", "voices": [{"name": "Narrator", "default": True}]}, "videos": [{"title": "V", "scenes": [{"narration": "Hi", "voice_pick": "Narrator"}]}]}, "apply": True})
    pr = next(x for x in state()["projects"] if x["id"] == pv["project"]["id"])
    v0 = reel(pv["summary"]["video_ids"][0])["clips"][0]
    assert pr["voices"][0]["name"] == "Narrator" and v0["voice_pick"] == pr["voices"][0]["id"], (pr.get("voices"), v0.get("voice_pick"))
    ok(f"/api/reels/{pv['summary']['video_ids'][0]}", method="DELETE")
    ok(f"/api/projects/{pr['id']}", method="DELETE")
    # a project's creation style in the project format
    mine = ok("/api/styles", {"header": "Visual style", "title": "TEST imp flat", "text": "Flat colours."})
    pdoc = {"format": "pixel-studios-project", "project": {"name": "TEST imp styled", "site": "kling", "styles": {
        "Visual style": "test imp flat", "Narration & tone": {"title": "TEST imp warm", "text": "Warm and slow."}, "Colour & light": "TEST nope"}}}
    c = ok("/api/projects/import", {"doc": pdoc})
    by = {x["id"]: x for x in c["issues"]}
    assert "project.styles.Colour & light" in by and "project.styles.Narration & tone.new" in by and c["summary"]["styles"] == 2, (sorted(by), c["summary"])
    a = ok("/api/projects/import", {"doc": pdoc, "apply": True})
    pr = next(x for x in state()["projects"] if x["id"] == a["project"]["id"])
    warm = next(x for x in state()["styles"] if x["title"] == "TEST imp warm")
    assert pr["styles"] == {"Visual style": mine["id"], "Narration & tone": warm["id"]} and warm["by"] == "import", (pr.get("styles"), warm)
    assert "TEST imp warm" in ok(f"/api/instructions?project={pr['id']}", method="GET")["enabled_text"]
    ok(f"/api/projects/{pr['id']}", method="DELETE")
    for x in (mine, warm):
        ok(f"/api/styles/{x['id']}", method="DELETE")
    ok(f"/api/images/{man['id']}", method="DELETE")


def t_round_1130i(ctx):
    """2026-11-30 (round 10): SFX (sound effects pinned to moments) on a template and a scene; a scene's own cast; the page's
    sound times kept per scene and given in its spec."""
    tone = ctx["data"].parent / "pop.mp3"
    subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", "sine=f=880:duration=0.3", str(tone)], check=True)
    st_, pop = call("POST", "/api/audio/upload?kind=effect&name=TEST%20pop", raw=tone.read_bytes(), headers={"X-Filename": "pop.mp3"})
    assert st_ == 200, pop
    t = ok("/api/templates", {"name": "TEST sfx", "from": "story-card"})
    for bad in ([{"audio": "nope", "when": "start"}], [{"audio": pop["id"], "when": "noon"}], [{"audio": pop["id"], "when": "enter:characters.x"}],
                [{"audio": pop["id"], "when": "start", "offset": 99}], [{"audio": pop["id"], "when": "start", "loud": 1}], [{"audio": pop["id"], "when": "start"}] * 13, "x"):
        assert call("POST", "/api/templates", {"id": t["id"], "sfx": bad})[0] == 400, bad
    sfx = [{"audio": pop["id"], "when": "enter:things.0", "offset": 0.1}, {"audio": pop["id"], "when": "word:last", "volume": 60}, {"audio": pop["id"], "when": "exit:characters.1"}]
    assert ok("/api/templates", {"id": t["id"], "sfx": sfx})["sfx"] == sfx
    p = ok("/api/projects", {"name": "TEST sfx p", "topic": "t", "site": "kling", "format": "vertical"})
    r = new_reel(p["id"], "TEST sfx v", ("a", "b"))
    c0, c1 = r["clips"][0]["id"], r["clips"][1]["id"]
    base = f"/api/reels/{r['id']}/clips/{c0}"
    ok(base, {"template": t["id"], "narration": "one two three"})
    spec = ok(base + "/template-spec", method="GET")
    assert spec["sfx"] == sfx, spec.get("sfx")
    # a scene's own cast and sounds (its template pop-up): checked, kept, and given in its spec instead of the template's
    for bad in ({"cast": {"characters": [{"rotate": 999}]}}, {"sfx": [{"audio": pop["id"], "when": "never"}]}):
        assert call("POST", base, bad)[0] == 400, bad
    own = [{"audio": pop["id"], "when": "word:2"}]
    x = ok(base, {"cast": {"characters": [{"x": 20}, {"x": 80}]}, "sfx": own})
    assert x["cast"]["characters"][1]["x"] == 80 and x["sfx"] == own, x
    spec = ok(base + "/template-spec", method="GET")
    assert spec["sfx"] == own and spec["cast"]["characters"][0]["x"] == 20 and spec["needs"]["characters"] == 2, spec
    x = ok(base, {"cast": None, "sfx": None})   # back to the template's
    assert "cast" not in x and "sfx" not in x, x
    assert ok(base, {"sfx": []})["sfx"] == []   # none in this scene
    # the page's sound times: checked, kept per scene, cleared with an empty list
    for bad in ({"clips": {"nope": []}}, {"clips": {c0: [{"audio": "nope", "at": 1}]}}, {"clips": {c0: [{"audio": pop["id"], "at": -1}]}}, {"clips": {c0: "x"}}):
        assert call("POST", f"/api/reels/{r['id']}/sfx-times", bad)[0] == 400, bad
    ok(f"/api/reels/{r['id']}/sfx-times", {"clips": {c0: [{"audio": pop["id"], "at": 1.25, "volume": 80}], c1: []}})
    cl = reel(r["id"])["clips"]
    assert cl[0]["sfx_times"] == [{"audio": pop["id"], "at": 1.25, "volume": 80}] and "sfx_times" not in cl[1], cl[0].get("sfx_times")
    assert ok(base + "/template-spec", method="GET")["sfx_times"][0]["at"] == 1.25
    ok(f"/api/reels/{r['id']}/sfx-times", {"clips": {c0: []}})
    assert "sfx_times" not in reel(r["id"])["clips"][0]
    # a scene's own cast and sounds in a video document: sounds by name; export gives them back by name
    doc = {"scenes": [{"id": c0, "cast": {"characters": [{"x": 30}]}, "sfx": [{"audio": "TEST pop", "when": "start", "volume": 50}, {"audio": "No such sound", "when": "end"}]}]}
    c = ok(f"/api/reels/{r['id']}/import", {"doc": doc})
    assert any(".sfx[1].audio" in x["id"] for x in c["issues"]), c["issues"]
    ok(f"/api/reels/{r['id']}/import", {"doc": doc, "apply": True})
    cl0 = reel(r["id"])["clips"][0]
    assert cl0["cast"]["characters"][0]["x"] == 30 and cl0["sfx"] == [{"audio": pop["id"], "when": "start", "volume": 50}], (cl0.get("cast"), cl0.get("sfx"))
    ex = ok(f"/api/reels/{r['id']}/export", method="GET")
    assert ex["scenes"][0]["sfx"][0]["audio"] == "TEST pop" and ex["scenes"][0]["cast"]["characters"][0]["x"] == 30, ex["scenes"][0]
    # the build mixes each scene's sounds in at their times: a beep 0.5 s into the second scene is heard there, not elsewhere
    for k in (0, 1):
        import_and_wait(r, k, make_video(ctx["data"].parent / f"sfx{k}.mp4", 1080, 1920, secs=3, audio=False))
    ok(f"/api/reels/{r['id']}/sfx-times", {"clips": {c1: [{"audio": pop["id"], "at": 0.5, "volume": 100}]}})
    b = built(r)
    loud = lambda t0: float(re.search(r"max_volume: (-?[\d.]+|-inf)", subprocess.run(["ffmpeg", "-v", "info", "-ss", str(t0), "-t", "0.25", "-i", str(ctx["data"] / b["final"]), "-af", "volumedetect", "-f", "null", "-"], capture_output=True, text=True).stderr).group(1).replace("-inf", "-200"))
    beep, quiet = loud(3.55), loud(1.4)
    assert beep > -30 and quiet < -50, (beep, quiet)
    ok(f"/api/reels/{r['id']}", method="DELETE")
    ok(f"/api/projects/{p['id']}", method="DELETE")
    ok(f"/api/templates/{t['id']}", method="DELETE")


def t_cleanup(ctx):
    """2026-12-01, the design clean-up: behaviour that must hold after shared code replaced repeated code. A deleted card
    and its own picture go to Recently deleted and come back."""
    p = ok("/api/projects", {"name": "TEST cleanup", "topic": "t", "site": "kling", "format": "vertical"})
    r = new_reel(p["id"], "TEST cleanup v", ("a",))
    card = ok(f"/api/reels/{r['id']}/images", {"kind": "character", "name": "TEST Binned", "notes": "red scarf"})
    pic = ctx["data"].parent / "binned.png"
    subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", "color=c=red:s=64x64", "-frames:v", "1", str(pic)], check=True)
    st_, d = call("POST", f"/api/reels/{r['id']}/images/{card['id']}/image", raw=pic.read_bytes(), headers={"X-Filename": "binned.png"})
    assert st_ == 200, d
    file = next(x for x in reel(r["id"])["images"] if x["id"] == card["id"])["image"]
    assert (ctx["data"] / file).exists()
    ok(f"/api/reels/{r['id']}/images/{card['id']}", method="DELETE")
    assert not (ctx["data"] / file).exists() and not any(x["id"] == card["id"] for x in reel(r["id"])["images"])
    item = next(x for x in ok("/api/bin", method="GET")["items"] if x["kind"] == "card" and x["name"] == "TEST Binned")
    ok("/api/bin/restore", {"ids": [item["id"]]})
    back = next(x for x in reel(r["id"])["images"] if x["id"] == card["id"])
    assert back["image"] == file and back["notes"] == "red scarf" and (ctx["data"] / file).exists(), back
    # one set of placement ranges: a template's cast takes what a scene's layers take (and refuses the same)
    t = ok("/api/templates", {"name": "TEST ranges", "from": "story-card"})
    ok("/api/templates", {"id": t["id"], "cast": {"characters": [{"x": -150, "lift": 60, "size": 150}], "things": {"count": 1, "items": [{"x": 250, "y": -150, "size": 2}]}}})   # (off screen allowed since 2026-12-01)
    for bad in ({"characters": [{"x": -151}]}, {"characters": [{"size": 151}]}, {"things": {"items": [{"y": 251}]}}, {"things": {"items": [{"size": 1}]}}):
        assert call("POST", "/api/templates", {"id": t["id"], "cast": bad})[0] == 400, bad
    ok(f"/api/templates/{t['id']}", method="DELETE")
    # a card with no picture of its own still comes back
    bare = ok(f"/api/reels/{r['id']}/images", {"kind": "thing", "name": "TEST Bare"})
    ok(f"/api/reels/{r['id']}/images/{bare['id']}", method="DELETE")
    item = next(x for x in ok("/api/bin", method="GET")["items"] if x["kind"] == "card" and x["name"] == "TEST Bare")
    ok("/api/bin/restore", {"ids": [item["id"]]})
    assert any(x["id"] == bare["id"] for x in reel(r["id"])["images"])
    ok(f"/api/reels/{r['id']}", method="DELETE")
    ok(f"/api/projects/{p['id']}", method="DELETE")


def t_route_limits(ctx):
    """2026-12-01: the limits ⤓ Import always had now hold on the normal routes too (video title and script, a scene's
    prompt and description, a project's name and text settings); a Catalog item is renamed the same way everywhere."""
    p = ok("/api/projects", {"name": "TEST limits", "topic": "t", "site": "kling", "format": "vertical"})
    for bad in ({"name": "x" * 81}, {"topic": "x" * 5001}, {"description": 5}, {"yt_tags": "x" * 5001}):
        assert call("POST", "/api/projects", {"id": p["id"], **bad})[0] == 400, bad
    assert call("POST", "/api/projects", {"name": "x" * 81, "topic": "t", "site": "kling"})[0] == 400
    assert ok("/api/projects", {"id": p["id"], "name": "x" * 80, "topic": "y" * 5000})["topic"] == "y" * 5000
    # a video's title (1 to 200) and script (at most 100,000)
    assert call("POST", "/api/reels", {"project_id": p["id"], "title": "x" * 201, "prompts": ["a"]})[0] == 400
    assert call("POST", "/api/reels", {"project_id": p["id"], "title": "t", "script": "x" * 100_001, "prompts": ["a"]})[0] == 400
    assert call("POST", "/api/reels", {"project_id": p["id"], "title": "t", "prompts": ["x" * 2001]})[0] == 400
    assert call("POST", "/api/reels", {"project_id": p["id"], "title": "t", "scenes": [{"prompt": "x" * 2001}]})[0] == 400
    r = new_reel(p["id"], "", ("a",))   # a new one may be left untitled
    assert reel(r["id"])["title"] == "Untitled reel"
    for bad in ({"title": "x" * 201}, {"title": "  "}, {"title": 7}, {"script": "x" * 100_001}, {"script": 3}):
        assert call("POST", f"/api/reels/{r['id']}", bad)[0] == 400, bad
    assert ok(f"/api/reels/{r['id']}", {"title": "x" * 200, "script": "s" * 1000})["title"] == "x" * 200
    # a scene's prompt (2000) and description (500), added or changed
    for bad in ({"prompt": "x" * 2001}, {"description": "x" * 501}):
        assert call("POST", f"/api/reels/{r['id']}/clips", bad)[0] == 400, bad
    cid = reel(r["id"])["clips"][0]["id"]
    for bad in ({"prompt": "x" * 2001}, {"description": "x" * 501}):
        assert call("POST", f"/api/reels/{r['id']}/clips/{cid}", bad)[0] == 400, bad
    ok(f"/api/reels/{r['id']}/clips/{cid}", {"prompt": "x" * 2000, "description": "d" * 500})
    # Catalog rename, the same for images, audio and videos: only when a name is sent and isn't blank; at most 80
    im = ok("/api/images/code", {"name": "TEST rename", "svg": '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 10 10"><rect width="10" height="10"/></svg>'})
    au = ok_raw("/api/audio/upload?name=TEST%20rename", ctx["data"].parent / "ov.mp3")
    vd = ok_raw("/api/videos/upload?name=TEST%20rename&quality=360", ctx["videos"]["wide"])
    for kind, x in (("images", im), ("audio", au), ("videos", vd)):
        base = f"/api/{kind}/{x['id']}"
        assert call("POST", base, {"name": "n" * 81})[0] == 400, kind
        assert ok(base, {"name": "  "})["name"] == "TEST rename", kind
        assert ok(base, {"description": "kept"})["name"] == "TEST rename", kind
        assert ok(base, {"name": " New name "})["name"] == "New name", kind
        assert call("POST", base, {"tags": ["x" * 31]})[0] == 400, kind
        ok(base, method="DELETE")   # into Recently deleted, under its new name
        assert x["id"] not in {y["id"] for y in state()[{"images": "images", "audio": "audio", "videos": "videos"}[kind]]}, kind
        assert any(b["meta"].get("id") == x["id"] and b["name"] == "New name" for b in ok("/api/bin", method="GET")["items"]), kind


def t_video_import(ctx):
    """New video → Import from JSON: a whole video in a project from one document, checked against the project first."""
    doc = {"title": "Imported video", "setup": {"language": "hi", "template": "Story crd"}, "images": [{"name": "Moon", "kind": "place"}],
           "scenes": [{"narration": "Ek", "image_refs": ["Moon"]}, "second idea", {"length": 9999}], "stage": "script"}
    assert call("POST", "/api/reels/import", {"project_id": "nope", "doc": doc})[0] == 400
    assert call("POST", "/api/reels/import", {"project_id": "cinematic-nature", "doc": {"format": "pixel-studios-project", "project": {}}})[0] == 400
    before = len(state()["reels"])
    c = ok("/api/reels/import", {"project_id": "cinematic-nature", "doc": doc})
    assert c["applied"] is False and len(state()["reels"]) == before
    s = c["summary"]
    assert s["video"] == "Imported video" and s["scenes_new"] == 3 and s["images_added"] == 1, s
    by = {x["id"]: x for x in c["issues"]}
    assert by["setup.template"]["chosen"] == "use:story-card" and "scenes[2].length" in by and "unknown:stage" not in by, sorted(by)
    a = ok("/api/reels/import", {"project_id": "cinematic-nature", "doc": doc, "apply": True})
    r = reel(a["reel"]["id"])
    assert r["title"] == "Imported video" and r["project"] == "cinematic-nature" and r["stage"] == "script" and r["language"] == "hi" and r["template"] == "story-card", r
    assert [x["prompt"] for x in r["clips"]] == ["", "second idea", ""] and r["images"][0]["id"] in json.dumps(r["clips"][0]["images"]) and "image_refs" not in r["clips"][0], r["clips"]
    assert a["issues"] == []
    ok(f"/api/reels/{r['id']}", method="DELETE")



def t_transparency(ctx):
    """No background (for props): search results marked transparent true | false | null; transparent=1 checks them
    and keeps only the background-less ones; checks are kept; saved pictures record it."""
    d = ok("/api/commons/search?q=thing&type=any&logos=1", method="GET")
    by = {x["title"]: x["transparent"] for x in d["results"]}
    assert by["File:Moon drawing.svg"] is True and by["File:Wide sea.jpg"] is False and by["File:Red rocket.png"] is None, by   # unknown until checked
    d = ok("/api/commons/search?q=thing&type=any&logos=1&transparent=1", method="GET")
    assert d["results"] and all(x["transparent"] is True for x in d["results"]) and "File:Red rocket.png" not in {x["title"] for x in d["results"]}, d["results"]
    assert d["hidden"] >= 2 and "with a background" in d["note"], d
    d = ok("/api/commons/search?q=thing&type=any&logos=1", method="GET")
    assert {x["title"]: x["transparent"] for x in d["results"]}["File:Red rocket.png"] is False   # the check was kept
    assert json.loads((ctx["data"] / "media" / "transparency.json").read_text())["commons:File:Red rocket.png"] is False
    o = ok("/api/openverse/images/search?q=planet&transparent=1", method="GET")
    assert o["results"] == [] and o["hidden"] == 1, o
    # saved pictures record it
    clear, solid = ctx["data"].parent / "clear.png", ctx["data"].parent / "solid.png"
    subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", "color=c=black@0.0:s=100x100,format=rgba", "-vf", "drawbox=x=30:y=30:w=40:h=40:color=red@1:t=fill", "-frames:v", "1", str(clear)], check=True)
    subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", "color=c=red:s=100x100", "-frames:v", "1", str(solid)], check=True)
    cwebp = ctx["data"].parent / "clear.webp"   # a WebP without a background stays without one (kept as a PNG, not a JPEG)
    subprocess.run(["ffmpeg", "-y", "-v", "error", "-i", str(clear), "-c:v", "libwebp", "-lossless", "1", str(cwebp)], check=True)
    w = ok_raw("/api/images/upload?name=Clear%20webp", cwebp)
    assert w["file"].endswith(".png") and w["transparent"] is True, w
    ok(f"/api/images/{w['id']}", method="DELETE")
    a = ok_raw("/api/images/upload?name=Clear%20prop", clear)
    b = ok_raw("/api/images/upload?name=Solid%20pic", solid)
    imgs = {x["id"]: x for x in state()["images"]}
    assert imgs[a["id"]]["transparent"] is True and imgs[b["id"]]["transparent"] is False, (imgs[a["id"]], imgs[b["id"]])
    idx = lambda: {x["id"]: x for x in json.loads((ctx["data"] / "media" / "image-index.json").read_text())["images"]}
    wait(lambda: a["id"] in idx(), "the image index", 20)   # written a moment after a change
    assert idx()[a["id"]]["transparent"] is True
    for x in (a, b):
        ok(f"/api/images/{x['id']}", method="DELETE")







# ---------------------------------------------------------------- golden: New/Edit project and JSON import (2026-11-30 refactor F2)

_GF2_HEX = re.compile(r"-([0-9a-f]{4}|[0-9a-f]{6})(?![0-9a-z])")
_GF2_TIME = re.compile(r"\d{4}-\d\d-\d\dT\d\d:\d\d:\d\d(?:\.\d+)?(?:[+-]\d\d:\d\d|Z)?")


def _gf2_norm(obj, named):
    """An answer without what changes run to run: ids (named fixtures by name, the rest numbered as they first appear),
    timestamps, and random hex in file names."""
    seen = dict(named)
    def collect(o):
        if isinstance(o, dict):
            for k, v in o.items():
                if k == "id" and isinstance(v, str) and _GF2_HEX.search(v) and v not in seen:
                    seen[v] = f"<id{len(seen) - len(named) + 1}>"
                collect(v)
        elif isinstance(o, (list, tuple)):
            for v in o:
                collect(v)
    collect(obj)
    keys = sorted(seen, key=len, reverse=True)
    def fix(s):
        s = _GF2_TIME.sub("<time>", s)
        for k in keys:
            if k in s:
                s = s.replace(k, seen[k])
        # a random ending: one with a digit, or (2026-12-03) any 6 after a folder's "--", letters only too ("parked--bbcbcc")
        return _GF2_HEX.sub(lambda m: "-<hex>" if any(ch.isdigit() for ch in m.group(1)) or (len(m.group(1)) == 6 and ((m.start() > 0 and s[m.start() - 1] == "-") or s[m.end():m.end() + 1] == ".")) else m.group(0), s)   # (or a file's: "twins-daecba.svg")
    def walk(o):
        if isinstance(o, dict):
            return {fix(k): walk(v) for k, v in o.items()}
        if isinstance(o, (list, tuple)):
            return [walk(v) for v in o]
        return fix(o) if isinstance(o, str) else o
    return walk(obj)


def _gf2_diff(a, b, path="$"):
    """Where two JSON values first differ (key order counts)."""
    if type(a) is not type(b):
        return f"{path}: {json.dumps(a, ensure_ascii=False)[:300]} != {json.dumps(b, ensure_ascii=False)[:300]}"
    if isinstance(a, dict):
        if list(a) != list(b):
            return f"{path}: keys {list(a)} != {list(b)}"
        for k in a:
            d = _gf2_diff(a[k], b[k], f"{path}.{k}")
            if d:
                return d
        return None
    if isinstance(a, list):
        if len(a) != len(b):
            return f"{path}: {len(a)} items != {len(b)}: {json.dumps(a, ensure_ascii=False)[:600]} != {json.dumps(b, ensure_ascii=False)[:600]}"
        for i, (x, y) in enumerate(zip(a, b)):
            d = _gf2_diff(x, y, f"{path}[{i}]")
            if d:
                return d
        return None
    return None if a == b else f"{path}: {json.dumps(a, ensure_ascii=False)[:300]} != {json.dumps(b, ensure_ascii=False)[:300]}"


def t_move_sfx_elements(ctx):
    """2026-12-01: sounds on a rigged picture's movements (checked, kept); more sound times per scene; background
    elements: BG elements blocks, a template's and a scene's elements (checked, names made ids, in the spec and the
    instructions), a block in use can't be deleted."""
    tone = ctx["data"].parent / "step.mp3"
    subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", "sine=f=440:duration=0.2", str(tone)], check=True)
    st_, au = call("POST", "/api/audio/upload?kind=effect&name=TEST%20step", raw=tone.read_bytes(), headers={"X-Filename": "step.mp3"})
    assert st_ == 200, au
    RIG = ('<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 10 10"><g id="ps-leg-l"><rect width="2" height="5"/></g>'
           '<g id="ps-leg-r"><rect x="4" width="2" height="5"/></g><g id="ps-eyes"><rect y="8" width="3" height="1"/></g></svg>')
    im = ok("/api/images/code", {"name": "TEST walker", "svg": RIG, "tags": "character"})
    snd = [{"audio": au["id"], "when": "each", "every": 2, "offset": 0.05, "volume": 80}, {"audio": au["id"], "when": "end"}]
    x = ok(f"/api/images/{im['id']}", {"moves": {"moves": {"walk": {"sfx": snd}, "blink": {"sfx": [{"audio": au["id"], "when": "start"}]}}}})
    assert x["moves"]["moves"]["walk"]["sfx"] == snd, x["moves"]
    x = ok(f"/api/images/{im['id']}", {"moves": {"custom": [{"movement": "m-head-bob", "sfx": [{"audio": au["id"], "when": "each"}]}]}})
    assert x["moves"]["custom"][0]["sfx"] == [{"audio": au["id"], "when": "each"}], x["moves"]
    for bad in ([{"audio": "nope", "when": "start"}], [{"audio": au["id"], "when": "noon"}], [{"audio": au["id"], "when": "each", "every": 0}],
                [{"audio": au["id"], "when": "each", "every": 1.5}], [{"audio": au["id"], "when": "start", "offset": 31}], [{"audio": au["id"], "when": "start", "volume": 301}],
                [{"audio": au["id"], "when": "start", "loud": 1}], [{"audio": au["id"], "when": "start"}] * 5, "x"):
        assert call("POST", f"/api/images/{im['id']}", {"moves": {"moves": {"walk": {"sfx": bad}}}})[0] == 400, bad
    # sound times: up to 48 a scene (a template's 12 and its pictures' movements')
    p = ok("/api/projects", {"name": "TEST el p", "topic": "t", "site": "kling", "format": "vertical"})
    r = new_reel(p["id"], "TEST el v", ("a", "b"))
    c0 = r["clips"][0]["id"]
    ok(f"/api/reels/{r['id']}/sfx-times", {"clips": {c0: [{"audio": au["id"], "at": k * 0.2} for k in range(48)]}})
    assert call("POST", f"/api/reels/{r['id']}/sfx-times", {"clips": {c0: [{"audio": au["id"], "at": 1}] * 49}})[0] == 400
    # BG elements blocks: built in, with settings and instructions; your own copy
    T = state()["templates"]
    els = [b for b in T["blocks"] if b["kind"] == "bg_element"]
    assert {b["id"] for b in els} >= {"el-fly", "el-drift", "el-twinkle", "el-shine", "el-fall", "el-rise", "el-float", "el-sway", "el-spin", "el-flicker"}, [b["id"] for b in els]
    assert all(b["builtin"] and b.get("instruction") and b["settings"] for b in els)
    mine = ok("/api/templates/blocks", {"from": "el-fly", "name": "TEST crows", "values": {"count": 5, "direction": "right to left"}})
    assert mine["kind"] == "bg_element" and next(x for x in mine["settings"] if x["key"] == "count")["default"] == 5, mine
    assert call("POST", "/api/templates/blocks", {"from": "el-fly", "name": "TEST bad", "values": {"count": 99}})[0] == 400
    assert any(b["id"] == mine["id"] for b in state()["templates"]["blocks"])
    # a template's elements: checked, names made ids, in its instructions
    t = ok("/api/templates", {"name": "TEST elements", "from": "story-card"})
    for bad in ("x", [{"element": "nope"}], [{"element": "slow-zoom-in"}], [{"element": "el-fly", "image": "nope"}], [{"element": "el-fly", "settings": {"count": 0}}],
                [{"element": "el-fly", "settings": {"wings": 2}}], [{"element": "el-fly", "colour": "x"}], [{"element": "el-fly"}] * 9):
        assert call("POST", "/api/templates", {"id": t["id"], "elements": bad})[0] == 400, bad
    x = ok("/api/templates", {"id": t["id"], "elements": [{"element": "Twinkling", "image": im["id"], "settings": {"count": 20}}, {"element": mine["id"]}]})
    assert x["elements"] == [{"element": "el-twinkle", "image": im["id"], "settings": {"count": 20}}, {"element": mine["id"]}], x["elements"]
    assert "20 cop(ies)" in x["instructions"] and "TEST walker" in x["instructions"] and "No picture is set yet" in x["instructions"], x["instructions"][-400:]
    # in use: the block can't be deleted
    assert call("DELETE", f"/api/templates/blocks/{mine['id']}")[0] == 400
    # a scene's own (its template pop-up): checked, kept, in its spec; null = the template's, [] = none
    base = f"/api/reels/{r['id']}/clips/{c0}"
    ok(base, {"template": t["id"]})
    spec = ok(base + "/template-spec", method="GET")
    assert [e["element"] for e in spec["elements"]] == ["el-twinkle", mine["id"]] and spec["elements"][0]["picture"]["name"] == "TEST walker", spec.get("elements")
    assert spec["elements"][0]["values"]["count"] == 20 and "Background element" in spec["instructions"], spec["elements"][0]
    assert call("POST", base, {"elements": [{"element": "nope"}]})[0] == 400
    own_for(base, els=[{"element": "el-shine"}])
    c = ok(base, {"elements": [{"element": "el-shine", "settings": {"glow": "#ff0000"}}]})
    assert c["elements"] == [{"element": "el-shine", "settings": {"glow": "#ff0000"}}], c.get("elements")
    assert [e["element"] for e in ok(base + "/template-spec", method="GET")["elements"]] == ["el-shine"]
    assert ok(base, {"elements": []})["elements"] == []
    assert "elements" not in ok(base + "/template-spec", method="GET")
    assert "elements" not in ok(base, {"elements": None})
    # cleaning up: the template off, then the block can go
    ok("/api/templates", {"id": t["id"], "elements": None})
    assert "elements" not in next(x for x in state()["templates"]["templates"] if x["id"] == t["id"])
    ok(base, {"template": ""})
    ok(f"/api/templates/{t['id']}", method="DELETE")
    ok(f"/api/templates/blocks/{mine['id']}", method="DELETE")
    ok(f"/api/reels/{r['id']}", method="DELETE")
    ok(f"/api/images/{im['id']}", method="DELETE")


def t_elements_components(ctx):
    """2026-12-01: Components → Elements for a project and a video (named, checked, kept, in use keeps the block); a
    rigged element's movements; elements in video documents (the video's own and a scene's, by name, back again) and in
    project documents."""
    RIG = ('<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 20 10"><g id="ps-wing-l"><rect width="8" height="3"/></g>'
           '<g id="ps-wing-r"><rect x="12" width="8" height="3"/></g><rect x="8" width="4" height="6"/></svg>')
    bird = ok("/api/images/code", {"name": "TEST el bird", "svg": RIG, "tags": "thing"})
    star = ok("/api/images/code", {"name": "TEST el star", "svg": '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 10 10"><circle cx="5" cy="5" r="4"/></svg>'})
    crows = {"name": "Crows", "element": "el-fly", "image": bird["id"], "settings": {"count": 5}, "moves": [{"movement": "m-wing-flap", "speed": 1.5}]}
    # a project's: checked (a name; moves: a movement from the catalog, speed and amount in range, at most 4)
    p = ok("/api/projects", {"name": "TEST el comp", "topic": "t", "site": "kling", "format": "vertical"})
    for bad in ([{"element": "el-fly"}], [{"name": "", "element": "el-fly"}], [{"name": "x" * 81, "element": "el-fly"}], [{"name": "A", "element": "nope"}],
                [{"name": "A", "element": "el-fly", "moves": [{"movement": "nope"}]}], [{"name": "A", "element": "el-fly", "moves": [{"movement": "m-wing-flap", "speed": 9}]}],
                [{"name": "A", "element": "el-fly", "moves": [{"movement": "m-wing-flap", "fast": 1}]}], [{"name": "A", "element": "el-fly", "moves": [{"movement": "m-wing-flap"}] * 5}],
                [{"name": "A", "element": "el-fly", "moves": "x"}], [{"name": "A", "element": "el-fly"}] * 41, "x"):
        assert call("POST", "/api/projects", {"id": p["id"], "elements": bad})[0] == 400, bad
    ok("/api/projects", {"id": p["id"], "elements": [crows, {"name": "Stars", "element": "Twinkling", "image": star["id"]}]})
    pj = next(x for x in state()["projects"] if x["id"] == p["id"])
    assert pj["elements"] == [crows, {"name": "Stars", "element": "el-twinkle", "image": star["id"]}], pj["elements"]
    # a video's own; a block in use (by a project's or a video's elements) can't be deleted
    r = new_reel(p["id"], "TEST el comp v", ("a", "b"))
    mine = ok("/api/templates/blocks", {"from": "el-drift", "name": "TEST el clouds"})
    ok(f"/api/reels/{r['id']}", {"elements": [{"name": "Clouds", "element": mine["id"], "image": star["id"], "moves": [{"movement": "m-wing-flap", "amount": 1}]}]})
    assert reel(r["id"])["elements"] == [{"name": "Clouds", "element": mine["id"], "image": star["id"], "moves": [{"movement": "m-wing-flap"}]}], reel(r["id"])["elements"]   # 1 = as built: left out
    assert call("DELETE", f"/api/templates/blocks/{mine['id']}")[0] == 400
    assert call("POST", f"/api/reels/{r['id']}", {"elements": [{"element": "el-fly"}]})[0] == 400   # a name is needed here
    # a scene's own elements with moves: in its spec, by name, with the movement
    c0, c1 = [c["id"] for c in reel(r["id"])["clips"]]
    base = f"/api/reels/{r['id']}/clips/{c0}"
    ok(base, {"template": "story-card", "elements": [{"element": "el-fly", "image": bird["id"], "moves": [{"movement": "m-wing-flap", "speed": 2}]}]})
    spec = ok(base + "/template-spec", method="GET")
    assert spec["elements"][0]["moves"] == [{"movement": "m-wing-flap", "name": "Wing flap", "speed": 2}], spec["elements"][0]
    assert "Wing flap" in spec["elements"][0]["instruction"], spec["elements"][0]["instruction"]
    assert call("POST", base, {"elements": [{"element": "el-fly", "moves": [{"movement": "nope"}]}]})[0] == 400
    # video documents: the video's elements and a scene's, by name; back into another video, ids again
    doc = ok(f"/api/reels/{r['id']}/export", method="GET")
    assert doc["elements"] == [{"name": "Clouds", "element": "TEST el clouds", "image": "TEST el star", "moves": [{"movement": "Wing flap"}]}], doc["elements"]
    s0 = next(x for x in doc["scenes"] if x["id"] == c0)
    assert s0["elements"] == [{"element": "Flying across", "image": "TEST el bird", "moves": [{"movement": "Wing flap", "speed": 2}]}], s0.get("elements")
    assert "elements" not in next(x for x in doc["scenes"] if x["id"] == c1)
    r2 = new_reel(p["id"], "TEST el comp v2", ("a", "b"))
    doc2 = {"elements": doc["elements"] + [{"name": "Bad", "element": "nope"}, {"name": "No pic", "element": "el-shine", "picture": "nothing like this"}],
            "scenes": [{"narration": "one", "template": "story-card", "elements": s0["elements"]}, {"narration": "two", "elements": [{"element": "el-fall", "moves": [{"movement": "nope"}]}]}]}
    chk = ok(f"/api/reels/{r2['id']}/import", {"doc": doc2})
    assert chk["applied"] is False and any("no BG elements action “nope”" in x.get("problem", x.get("text", "")) or "nope" in str(x) for x in chk["issues"]), chk["issues"]
    imp = ok(f"/api/reels/{r2['id']}/import", {"doc": doc2, "apply": True})
    v2 = reel(r2["id"])
    # (2026-12-01) scene 2's element wasn't one of the video's or project's ready ones: added to the video's (the default)
    assert v2["elements"] == [{"name": "Clouds", "element": mine["id"], "image": star["id"], "moves": [{"movement": "m-wing-flap"}]}, {"name": "No pic", "element": "el-shine"}, {"name": "Falling", "element": "el-fall"}], v2["elements"]
    assert v2["clips"][0]["elements"] == [{"element": "el-fly", "image": bird["id"], "moves": [{"movement": "m-wing-flap", "speed": 2}]}], v2["clips"][0].get("elements")
    assert v2["clips"][1]["elements"] == [{"element": "el-fall"}], v2["clips"][1].get("elements")   # the unknown movement left out, the element kept
    # a project document's elements
    pa = ok("/api/projects/import", {"doc": {"project": {"name": "TEST el pdoc", "site": "kling", "elements": [{"name": "Crows", "element": "Flying across", "image": "TEST el bird", "moves": [{"movement": "Wing flap"}]}, {"name": "Bad", "element": "nope"}]}}, "apply": True})
    pj2 = next(x for x in state()["projects"] if x["id"] == pa["project"]["id"])
    assert pj2["elements"] == [{"name": "Crows", "element": "el-fly", "image": bird["id"], "moves": [{"movement": "m-wing-flap"}]}], pj2.get("elements")
    # the formats say so
    vf = call("GET", "/video-format.json")[1]
    assert "elements" in vf["properties"] and "elements" in vf["properties"]["scenes"]["items"]["properties"], list(vf["properties"])
    pf = call("GET", "/project-format.json")[1]
    assert "elements" in pf["properties"]["project"]["properties"]
    # cleaning up
    for rid in (r["id"], r2["id"]):
        ok(f"/api/reels/{rid}", method="DELETE")
    ok("/api/projects", {"id": p["id"], "elements": []})
    assert "elements" not in next(x for x in state()["projects"] if x["id"] == p["id"])
    ok(f"/api/templates/blocks/{mine['id']}", method="DELETE")
    for pid in (p["id"], pj2["id"]):
        ok(f"/api/projects/{pid}", method="DELETE")
    for im in (bird, star):
        ok(f"/api/images/{im['id']}", method="DELETE")


def t_keys_actions(ctx):
    """2026-12-01: jointed characters: keys steps (own keyframes, turn to ±360°, move x/y), a step's phase and delay, part
    "whole"; cast actions (a movement once at a moment, reactions to another's action); SFX on an action."""
    strike = [{"at": 0}, {"at": 0.35, "deg": -50, "ease": "out"}, {"at": 0.5, "deg": -60, "ease": "snap"}, {"at": 0.6, "deg": 170, "ease": "out"}, {"at": 1}]
    m = ok("/api/movements", {"name": "TEST chop", "steps": [{"part": "arm-r", "kind": "keys", "keys": strike, "duration": 0.9},
                                                            {"part": "forearm-r", "kind": "keys", "keys": strike, "duration": 0.9, "phase": 0.1},
                                                            {"part": "whole", "kind": "keys", "keys": [{"at": 0}, {"at": 0.5, "y": 3, "x": -2}, {"at": 1}], "delay": 0.2},
                                                            {"part": "shin-l", "kind": "swing", "phase": 0.25}]})
    assert m["steps"][0]["keys"] == strike and m["steps"][1]["phase"] == 0.1 and m["steps"][2]["part"] == "whole" and m["steps"][3]["phase"] == 0.25, m["steps"]
    # plays once (2026-12-01): on the movement, and a picture's own choice
    assert "once" not in m
    m = ok("/api/movements", {"id": m["id"], "once": True})
    assert m["once"] is True and m["steps"][0]["keys"] == strike, m
    assert "once" not in ok("/api/movements", {"id": m["id"], "once": False})
    assert call("POST", "/api/movements", {"id": m["id"], "once": "yes"})[0] == 400
    ok("/api/movements", {"id": m["id"], "once": True})
    RIG = '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 10 10"><g id="ps-arm-r"><rect width="2" height="5"/></g></svg>'
    im = ok("/api/images/code", {"name": "TEST once arm", "svg": RIG, "tags": "character"})
    x = ok(f"/api/images/{im['id']}", {"moves": {"custom": [{"movement": m["id"], "once": False}]}})
    assert x["moves"]["custom"][0]["once"] is False, x["moves"]
    assert call("POST", f"/api/images/{im['id']}", {"moves": {"custom": [{"movement": m["id"], "once": 1}]}})[0] == 400
    ok(f"/api/images/{im['id']}", method="DELETE")
    for bad in ({"part": "arm-r", "kind": "keys"}, {"part": "arm-r", "kind": "keys", "keys": [{"at": 0}]}, {"part": "arm-r", "kind": "keys", "keys": [{"at": 0.5}, {"at": 0.2}]},
                {"part": "arm-r", "kind": "keys", "keys": [{"at": 0}, {"at": 1, "deg": 400}]}, {"part": "arm-r", "kind": "keys", "keys": [{"at": 0}, {"at": 1, "x": 101}]},
                {"part": "arm-r", "kind": "keys", "keys": [{"at": 0}, {"at": 1, "ease": "wobbly"}]}, {"part": "arm-r", "kind": "keys", "keys": [{"at": 0}, {"at": 1, "z": 1}]},
                {"part": "arm-r", "kind": "keys", "keys": [{"at": 0}, {"at": 1.2}]}, {"part": "arm-r", "kind": "swing", "keys": strike},
                {"part": "arm-r", "kind": "swing", "phase": 1.5}, {"part": "arm-r", "kind": "swing", "delay": 31}, {"part": "arm-r", "kind": "keys", "keys": strike, "duration": 0}):
        assert call("POST", "/api/movements", {"name": "TEST bad keys", "steps": [bad]})[0] == 400, bad
    # cast actions: checked; reactions to another's action; a sound on an action
    t = ok("/api/templates", {"name": "TEST duel", "from": "story-card"})
    acts = {"characters": [{"actions": [{"move": m["id"], "when": "word:2", "offset": 0.1}]}, {"actions": [{"move": "m-head-bob", "when": "action:characters.0.0", "offset": 0.3}]}],
            "things": {"items": [{"actions": [{"move": m["id"], "when": "start"}]}]}}
    x = ok("/api/templates", {"id": t["id"], "cast": acts})
    assert x["cast"]["characters"][1]["actions"][0]["when"] == "action:characters.0.0", x["cast"]
    for bad in ([{"move": "nope", "when": "start"}], [{"move": "talk", "when": "start"}], [{"move": m["id"], "when": "noon"}], [{"move": m["id"], "when": "start", "offset": 31}],
                [{"move": m["id"], "when": "start", "fast": 1}], [{"move": m["id"], "when": "start"}] * 7, "x"):
        assert call("POST", "/api/templates", {"id": t["id"], "cast": {"characters": [{"actions": bad}]}})[0] == 400, bad
    ok("/api/templates", {"id": t["id"], "sfx": []})
    tone = ctx["data"].parent / "clang.mp3"
    subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", "sine=f=880:duration=0.2", str(tone)], check=True)
    st_, au = call("POST", "/api/audio/upload?kind=effect&name=TEST%20clang", raw=tone.read_bytes(), headers={"X-Filename": "clang.mp3"})
    assert st_ == 200, au
    ok("/api/templates", {"id": t["id"], "sfx": [{"audio": au["id"], "when": "action:characters.0.0", "offset": 0.45}]})
    assert call("POST", "/api/templates", {"id": t["id"], "sfx": [{"audio": au["id"], "when": "action:characters"}]})[0] == 400
    # (2026-12-08, Ayan: "after the previous action of this element", "when some action ... ends") an action after its
    # previous one ends or starts, or when another's action ends; a sound when an action ends; prev: only for actions
    chain = {"characters": [{"actions": [{"move": m["id"], "when": "start"}, {"move": m["id"], "when": "prev:end"}, {"move": m["id"], "when": "prev:start", "offset": 0.2}]},
                            {"actions": [{"move": "m-head-bob", "when": "actionend:characters.0.1"}]}]}
    x = ok("/api/templates", {"id": t["id"], "cast": chain})
    assert [a["when"] for a in x["cast"]["characters"][0]["actions"]] == ["start", "prev:end", "prev:start"] and x["cast"]["characters"][1]["actions"][0]["when"] == "actionend:characters.0.1", x["cast"]
    ok("/api/templates", {"id": t["id"], "sfx": [{"audio": au["id"], "when": "actionend:characters.0.0"}]})
    assert call("POST", "/api/templates", {"id": t["id"], "sfx": [{"audio": au["id"], "when": "prev:end"}]})[0] == 400   # a sound has no previous action
    for bad in ("prev:middle", "prev:end:1", "actionend:characters.0"):
        assert call("POST", "/api/templates", {"id": t["id"], "cast": {"characters": [{"actions": [{"move": m["id"], "when": bad}]}]}})[0] == 400, bad
    ok(f"/api/templates/{t['id']}", method="DELETE")
    ok(f"/api/movements/{m['id']}", method="DELETE")


def t_compile_stall(ctx):
    """2026-12-01: a video getting ready for Compile (made in a page): its run's heartbeat; stalled when its page goes
    quiet (shown in the queue and the video); cancelled from anywhere (the run can't come back; its page is told);
    resumed by a new run."""
    p = ok("/api/projects", {"name": "TEST stall p", "topic": "t", "site": "kling", "format": "vertical"})
    r = new_reel(p["id"], "TEST stall v", ("a",))
    prog = f"/api/reels/{r['id']}/progress"
    x = ok(prog, {"state": "preparing", "now": "Making the voice of Scene 1 (1 of 1)…", "percent": 10, "steps": [{"label": "Scene 1: voice", "state": "now"}], "run": "runA"})
    assert x["state"] == "preparing" and "run" in x and "beat_ms" not in x, x
    job = lambda: next((j for j in ok("/api/builds", method="GET")["jobs"] if j["video"] == r["id"]), None)
    assert job()["state"] == "preparing"
    assert ok(prog, {"state": "beat", "run": "runA"})["state"] == "preparing"
    time.sleep(2.2)   # quiet longer than the stall time (1.5 s in tests, a minute for real)
    st = ok(prog, method="GET")
    assert st["state"] == "stalled" and "Making the voice of Scene 1" in st["now"] and "closed or reloaded" in st["now"], st
    assert job()["state"] == "stalled" and "position" not in job()
    assert reel(r["id"])["build"]["state"] == "stalled", reel(r["id"]).get("build")
    assert ok(prog, {"state": "beat", "run": "runA"})["state"] == "preparing"   # its page was only slow: back
    # cancelled from anywhere: the run is told at its next word, and can't start again
    ok(f"/api/builds/{r['id']}", method="DELETE")
    assert ok(prog, {"state": "beat", "run": "runA"})["state"] == "cancelled"
    assert ok(prog, {"state": "preparing", "now": "x", "percent": 20, "steps": [], "run": "runA"})["state"] == "cancelled"
    assert job() is None
    st_, e = call("POST", f"/api/reels/{r['id']}/build", {"run": "runA"})   # its page can't put it in line after
    assert st_ == 409 and "Cancelled" in e.get("error", ""), (st_, e)
    # a new run (Compile again, or Resume here) starts it again
    assert ok(prog, {"state": "preparing", "now": "Resuming", "percent": 0, "steps": [], "run": "runB"})["state"] == "preparing"
    time.sleep(2.2)
    assert ok(prog, method="GET")["state"] == "stalled"
    assert ok(prog, {"state": "preparing", "now": "Resumed", "percent": 5, "steps": [], "run": "runC"})["state"] == "preparing"   # taken over
    assert ok(prog, {"state": "cancelled", "run": "runC"})["state"] == "cancelled"
    assert call("DELETE", f"/api/builds/{r['id']}")[0] == 404   # nothing to cancel now
    assert call("POST", prog, {"state": "nap"})[0] == 400
    ok(f"/api/reels/{r['id']}", method="DELETE")
    ok(f"/api/projects/{p['id']}", method="DELETE")


def t_compile_stuck(ctx):
    """2026-12-01: a compile that's stuck fails by itself, saying why: getting ready with its page there but nothing
    moving (5 s in tests, 15 min for real), or stalled and not resumed (7 s in tests, 15 min for real). Its run can't come
    back; the Compiling page's Failed list marks it stuck; Compile again (a new run) starts afresh."""
    p = ok("/api/projects", {"name": "TEST stuck p", "topic": "t", "site": "kling", "format": "vertical"})
    r = new_reel(p["id"], "TEST stuck v", ("a",))
    prog = f"/api/reels/{r['id']}/progress"
    say = lambda run, now, pc: ok(prog, {"state": "preparing", "now": now, "percent": pc, "steps": [{"label": "Scene 1", "state": "now"}], "run": run})
    # moving along: never stuck, however long it takes
    say("runA", "Making Scene 1…", 10)
    for k in range(6):
        time.sleep(1); say("runA", "Making Scene 1…", 11 + k)
    assert ok(prog, method="GET")["state"] == "preparing"
    # its page is there (beats, and says the same thing again) but nothing moves: failed as stuck
    for _ in range(9):
        time.sleep(1)
        x = ok(prog, {"state": "beat", "run": "runA"}) if _ % 2 else say("runA", "Making Scene 1…", 16)
        if x["state"] == "failed": break
    assert x["state"] == "failed" and x.get("stuck") and "no progress for" in x["error"] and "Making Scene 1" in x["error"], x
    assert say("runA", "Making Scene 2…", 40)["state"] == "failed"   # that run can't come back
    assert call("POST", f"/api/reels/{r['id']}/build", {"run": "runA"})[0] == 409
    ok(prog, {"state": "failed", "error": "whatever the page says after", "steps": [], "run": "runA"})
    f = next(x for x in ok("/api/builds", method="GET")["failed"] if x["video"] == r["id"])
    assert f["stuck"] and "no progress for" in f["error"], f
    # Compile again: a new run; its page goes away and nobody resumes it: stalled, then failed as stuck
    assert say("runB", "Making the voice…", 5)["state"] == "preparing"
    assert not any(x["video"] == r["id"] for x in ok("/api/builds", method="GET")["failed"])
    time.sleep(2.5)
    assert ok(prog, method="GET")["state"] == "stalled"
    for _ in range(12):
        time.sleep(1)
        if ok(prog, method="GET")["state"] == "failed": break
    x = ok(prog, method="GET")
    assert x["state"] == "failed" and x.get("stuck") and "closed or reloaded" in x["error"] and "nobody resumed it" in x["error"], x
    assert ok(prog, {"state": "beat", "run": "runB"})["state"] == "failed"
    ok(f"/api/builds/failed/{r['id']}", method="DELETE")
    ok(f"/api/reels/{r['id']}", method="DELETE")
    ok(f"/api/projects/{p['id']}", method="DELETE")


def t_faces(ctx):
    """2026-12-01: faces that change. Movable aspects: eyes, brows and mouth have expression positions (the first is
    the rest); a movement's show step shows one (validated); built-in face movements (Laugh, Angry…); a character can
    have its own movement of show steps and play it as an action."""
    asp = {a["id"]: a for a in ok("/api/aspects", method="GET")["aspects"]}
    assert [p["id"] for p in asp["mouth"]["positions"]][:2] == ["closed", "open"] and "laugh" in [p["id"] for p in asp["mouth"]["positions"]], asp["mouth"]
    assert [p["id"] for p in asp["eyes"]["positions"]][0] == "open" and {"wide", "narrow", "happy", "closed"} <= {p["id"] for p in asp["eyes"]["positions"]}
    assert [p["id"] for p in asp["brows"]["positions"]] == ["rest", "raised", "angry", "worried"] and "character" in asp["brows"]["tags"]
    mine = ok("/api/aspects", {"id": "test-visor", "name": "TEST visor", "tags": "character", "positions": [{"id": f"p{k}", "name": f"P{k}"} for k in range(12)]})
    assert len(mine["positions"]) == 12
    assert call("POST", "/api/aspects", {"id": "test-visor", "positions": [{"id": f"p{k}", "name": f"P{k}"} for k in range(13)]})[0] == 400
    ok("/api/aspects/test-visor", method="DELETE")
    mv = {m["id"]: m for m in ok("/api/movements", method="GET")["movements"]}
    for k in ("m-face-laugh", "m-face-smile", "m-face-angry", "m-face-shout", "m-face-surprised", "m-face-worried", "m-face-wince"):
        assert any(st["kind"] == "show" for st in mv[k]["steps"]), mv[k]
    assert {"part": "mouth", "kind": "show", "position": "laugh", "duration": 2} in mv["m-face-laugh"]["steps"]
    # a show step names its position; position only with show
    m = ok("/api/movements", {"name": "TEST grin", "steps": [{"part": "mouth", "kind": "show", "position": "grin", "duration": 1.2}, {"part": "brows", "kind": "show", "position": "raised"}]})
    assert m["steps"][0]["position"] == "grin"
    for bad in ([{"part": "mouth", "kind": "show"}], [{"part": "mouth", "kind": "show", "position": "Big Grin"}], [{"part": "head", "kind": "bob", "position": "up"}], [{"part": "mouth", "kind": "show", "position": "grin", "duration": 40}]):
        assert call("POST", "/api/movements", {"name": "TEST bad face", "steps": bad})[0] == 400, bad
    # played as an action and as a cast member's own movement
    t = ok("/api/templates", {"name": "TEST faces tpl", "from": "story-card"})
    t2 = ok("/api/templates", {"id": t["id"], "cast": {"characters": [{"x": 50, "moves": [m["id"]], "actions": [{"move": "m-face-laugh", "when": "start", "offset": 1}]}]}})
    t2 = t2.get("template", t2)
    assert [a["move"] for a in t2["cast"]["characters"][0]["actions"]] == ["m-face-laugh"], t2.get("cast")
    ok(f"/api/templates/{t['id']}", method="DELETE")
    ok(f"/api/movements/{m['id']}", method="DELETE")


def t_desk_edit(ctx):
    """2026-12-01: Edit → Drawing desk: an SVG in Catalog → Images gets a new drawing (POST /images/<id>/svg): a new
    file, the one before kept in media/images/originals/ (edited {previous, at, times}), its parts read again, its
    measurements and crop dropped; undo puts the one before back; only library SVGs; bad SVG refused."""
    v1 = '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 200 400"><g id="ps-head" data-pivot="100 146"><circle cx="100" cy="92" r="46" fill="#e3ad78"/><g id="ps-eyes"><circle cx="83" cy="95" r="5"/></g></g></svg>'
    v2 = '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 200 400"><g id="ps-head" data-pivot="100 146"><circle cx="100" cy="92" r="46" fill="#e3ad78"/><g id="ps-eyes"><circle cx="83" cy="95" r="5"/></g><g id="ps-brows-rest"><path d="M74 80 H92"/></g><g id="ps-brows-angry" style="opacity:0"><path d="M74 76 L92 83"/></g></g></svg>'
    im = ok("/api/images/code", {"name": "TEST desk " + "x" * 50, "svg": v1, "tags": "character"})
    ok(f"/api/images/{im['id']}", {"fit": {"x": 0.2, "y": 0.1, "w": 0.6, "h": 0.8, "ar": 0.5, "v": 6}})
    first = im["file"]
    e = ok(f"/api/images/{im['id']}/svg", {"svg": v2})
    assert e["file"] != first and "brows-angry" in e["rig"] and "fit" not in e and e["edited"]["times"] == 1, e
    prev = ctx["data"] / e["edited"]["previous"]
    assert e["edited"]["previous"].startswith("media/images/originals/") and "(before " in prev.name and prev.read_text().count("ps-brows") == 0, prev
    assert not (ctx["data"] / first).exists() and (ctx["data"] / e["file"]).read_text().count("ps-brows") == 2
    u = ok(f"/api/images/{im['id']}/svg", {"undo": True})
    assert "brows-angry" not in u["rig"] and u["edited"]["times"] == 2 and "ps-brows" not in (ctx["data"] / u["file"]).read_text()
    assert call("POST", f"/api/images/{im['id']}/svg", {"svg": "<html>no</html>"})[0] == 400
    assert call("POST", "/api/images/img-nope/svg", {"svg": v1})[0] == 404
    pic = rgba_png(ctx["data"].parent / "desk.png", 20, 20, (2, 2, 10, 10))
    st_, p = call("POST", "/api/images/upload?name=TEST%20desk%20png", raw=pic.read_bytes(), headers={"X-Filename": "desk.png"})
    assert st_ == 200 and call("POST", f"/api/images/{p['id']}/svg", {"svg": v1})[0] == 400   # only an SVG
    nothing = ok("/api/images/code", {"name": "TEST desk fresh", "svg": v1})
    assert call("POST", f"/api/images/{nothing['id']}/svg", {"undo": True})[0] == 400   # nothing to go back to
    for one in (im, p, nothing):
        ok(f"/api/images/{one['id']}", method="DELETE")


def t_carry(ctx):
    """2026-12-01: a character's loops across a cut: a scene's images.layers["characters.<n>"].carry is place (the
    default, left out), any or never; only on characters; kept with the scene (the page draws it)."""
    pr = ok("/api/projects", {"name": "TEST carry p", "topic": "t", "site": "kling", "format": "vertical"})
    r = new_reel(pr["id"], "TEST carry v", ("a", "b"))
    cid = r["clips"][1]["id"]
    ok(f"/api/reels/{r['id']}/clips/{cid}", {"images": {"layers": {"characters.0": {"carry": "any"}, "characters.1": {"carry": "never", "x": 60}}}})
    ly = reel(r["id"])["clips"][1]["images"]["layers"]
    assert ly["characters.0"]["carry"] == "any" and ly["characters.1"] == {"carry": "never", "x": 60}, ly
    for bad in ({"characters.0": {"carry": "always"}}, {"things.0": {"carry": "any"}}, {"characters.0": {"carry": 1}}):
        assert call("POST", f"/api/reels/{r['id']}/clips/{cid}", {"images": {"layers": bad}})[0] == 400, bad
    ok(f"/api/reels/{r['id']}", method="DELETE")
    ok(f"/api/projects/{pr['id']}", method="DELETE")


def t_camera_when(ctx):
    """2026-12-01: a moving camera (push, pull, pan, zoom-on-face, shake) can start at a moment of the scene:
    settings camera.when (like a sound's) + offset; "" = at its seconds. The page notes when the moment wasn't there."""
    p = ok("/api/projects", {"name": "TEST camwhen", "topic": "t", "site": "kling", "format": "vertical", "template": "story-card"})
    r = ok("/api/reels", {"project_id": p["id"], "title": "CW", "prompts": [{"visual": "a cat", "narration": "Hello cat", "on_screen_text": "CAT"}]})
    cid = r["clips"][0]["id"]
    base = f"/api/reels/{r['id']}/clips/{cid}"
    ok(base, {"overrides": {"camera": "shake"}, "template_settings": {"camera": {"when": "word:1", "offset": 0.25}}})
    assert reel(r["id"])["clips"][0]["template_settings"]["camera"] == {"when": "word:1", "offset": 0.25}
    ok(base, {"overrides": {"camera": "shake"}, "template_settings": {"camera": {"when": "action:characters.0.0"}}})
    ok(base, {"overrides": {"camera": "push-in"}, "template_settings": {"camera": {"when": ""}}})
    for bad in ({"camera": {"when": "word:seven"}}, {"camera": {"offset": 99}}, {"camera": {"offset": "1"}}):
        assert call("POST", base, {"overrides": {"camera": "shake"}, "template_settings": bad})[0] == 400, bad
    assert call("POST", base, {"overrides": {"camera": "camera-still"}, "template_settings": {"camera": {"when": "start"}}})[0] == 400   # a still camera has no start
    # the page's note (a moment that wasn't there): kept on the scene, "" clears it
    ok(f"/api/reels/{r['id']}/sfx-times", {"clips": {}, "camera_notes": {cid: "The camera's moment “word:7” isn't in this scene"}})
    assert "word:7" in reel(r["id"])["clips"][0]["camera_note"]
    ok(f"/api/reels/{r['id']}/sfx-times", {"clips": {}, "camera_notes": {cid: ""}})
    assert "camera_note" not in reel(r["id"])["clips"][0]
    assert call("POST", f"/api/reels/{r['id']}/sfx-times", {"clips": {}, "camera_notes": {cid: 5}})[0] == 400
    ok(f"/api/reels/{r['id']}", method="DELETE")
    ok(f"/api/projects/{p['id']}", method="DELETE")


def t_library_tags(ctx):
    """2026-12-01: hashtag sets and captions have tags like other cards (lower-cased, at most 12 of 30 characters);
    an edit without tags keeps them, [] clears them."""
    x = ok("/api/library", {"kind": "hashtags", "name": "TEST tags", "text": "#a #b", "tags": ["Nature", "reels", "nature"]})
    assert x["tags"] == ["nature", "reels"], x
    x = ok("/api/library", {"id": x["id"], "text": "#a #b #c"})
    assert x["tags"] == ["nature", "reels"] and x["text"] == "#a #b #c", x
    x = ok("/api/library", {"id": x["id"], "tags": []})
    assert "tags" not in x, x
    assert call("POST", "/api/library", {"kind": "caption", "name": "TEST t2", "text": "hi", "tags": ["x" * 31]})[0] == 400
    ok(f"/api/library/{x['id']}", method="DELETE")


def t_scene_elements(ctx):
    """2026-12-01: a scene picture's moving elements: parts named e1-wing-l… are its rig; its moves can belong to an
    element, and its timeline gives them a from, a to (or none: till the end) and an after."""
    svg = ('<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 540 960"><rect width="540" height="960" fill="#7ab"/>'
           '<g data-el="e1" data-name="Crow"><g id="ps-e1"><g id="ps-e1-wing-l"><path d="M1 1h9v9z"/></g><g id="ps-e1-tail"><path d="M1 1h5v5z"/></g></g></g></svg>')
    d = ok("/api/images/code", {"name": "TEST scene elements", "svg": svg, "tags": "place"})
    assert d["rig"] == ["e1", "e1-wing-l", "e1-tail"], d.get("rig")
    mv = movement_id = ok("/api/movements", {"name": "TEST flap el", "steps": [{"part": "wing-l", "kind": "swing"}]})["id"]
    good = {"custom": [{"movement": mv, "element": "e1", "speed": 1.2},
                       {"movement": mv, "element": "e1", "from": 1, "to": 4},
                       {"movement": mv, "element": "e1", "from": 0, "after": 1}]}
    x = ok(f"/api/images/{d['id']}", {"moves": good})
    assert x["moves"]["custom"][2] == {"movement": mv, "element": "e1", "from": 0, "after": 1}, x["moves"]
    for bad in ({"custom": [{"movement": mv, "element": "elephant"}]}, {"custom": [{"movement": mv, "from": 3, "to": 2}]},
                {"custom": [{"movement": mv, "to": 2}]}, {"custom": [{"movement": mv, "from": 0, "after": 1.5}]},
                {"moves": {"idle": {"element": "e1"}}}):
        assert call("POST", f"/api/images/{d['id']}", {"moves": bad})[0] == 400, bad
    ok(f"/api/images/{d['id']}", method="DELETE")
    ok(f"/api/movements/{movement_id}", method="DELETE")


def t_element_carry(ctx):
    """2026-12-01: a scene's background element can say how it goes on across a cut: carry place (default, left out),
    any or never; kept with the scene (the page draws it)."""
    pr = ok("/api/projects", {"name": "TEST elcarry p", "topic": "t", "site": "kling", "format": "vertical", "template": "story-card"})
    r = new_reel(pr["id"], "TEST elcarry v", ("a", "b"))
    cid = r["clips"][1]["id"]
    own_for(f"/api/reels/{r['id']}/clips/{cid}", els=[{"element": "el-drift"}])
    ok(f"/api/reels/{r['id']}/clips/{cid}", {"elements": [{"element": "el-drift", "carry": "any"}, {"element": "el-drift", "carry": "never"}]})
    els = reel(r["id"])["clips"][1]["elements"]
    assert [e.get("carry") for e in els] == ["any", "never"], els
    assert call("POST", f"/api/reels/{r['id']}/clips/{cid}", {"elements": [{"element": "el-drift", "carry": "always"}]})[0] == 400
    ok(f"/api/reels/{r['id']}", method="DELETE")
    ok(f"/api/projects/{pr['id']}", method="DELETE")


def t_own_only(ctx):
    """2026-12-01: a scene only uses the video's or its project's own pictures, background videos and ready background
    elements (or its template's elements). The API refuses others; a JSON import asks (add it to the video, or leave it out)."""
    SQ = '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 10 10"><rect width="10" height="10" fill="#c93"/></svg>'
    a = ok("/api/images/code", {"name": "TEST own A", "svg": SQ, "tags": "thing"})
    b = ok("/api/images/code", {"name": "TEST own B", "svg": SQ, "tags": "thing"})
    pr = ok("/api/projects", {"name": "TEST own p", "topic": "t", "site": "kling", "format": "vertical", "template": "story-card"})
    r = new_reel(pr["id"], "TEST own v", ("a", "b"))
    base = f"/api/reels/{r['id']}/clips/{r['clips'][0]['id']}"
    st, d = call("POST", base, {"images": {"things": [a["id"]]}})
    assert st == 400 and "isn't one of this video's or its project's images" in d["error"], d
    own_for(base, pics=[a["id"]])
    ok(base, {"images": {"things": [a["id"]]}})   # a Catalog picture one of its cards uses: fine
    st, d = call("POST", base, {"elements": [{"element": "el-drift", "image": b["id"]}]})
    assert st == 400 and "ready elements" in d["error"], d
    own_for(base, els=[{"element": "el-drift", "image": b["id"]}])
    ok(base, {"elements": [{"element": "el-drift", "image": b["id"], "settings": {"count": 2}}]})
    # an import naming one of your images that isn't the video's: asked; "skip" leaves it out, the default adds it
    doc = {"scenes": [{"id": r["clips"][1]["id"], "images": {"things": ["TEST own B"]}}]}
    chk = ok(f"/api/reels/{r['id']}/import", {"doc": doc})
    iss = [i for i in chk["issues"] if i["id"].endswith(".own")]
    assert len(iss) == 1 and iss[0]["chosen"] == "add" and [c["value"] for c in iss[0]["choices"]] == ["add", "skip"], chk["issues"]
    ok(f"/api/reels/{r['id']}/import", {"doc": doc, "apply": True, "choices": {iss[0]["id"]: "skip"}})
    c1 = lambda: next(c for c in reel(r["id"])["clips"] if c["id"] == r["clips"][1]["id"])
    assert not (c1().get("images") or {}).get("things"), c1()
    ok(f"/api/reels/{r['id']}/import", {"doc": doc, "apply": True})
    rr = reel(r["id"])
    assert c1()["images"]["things"] == [b["id"]] and any(x.get("library") == b["id"] for x in rr["images"]), c1()
    ok(f"/api/reels/{r['id']}", method="DELETE")
    ok(f"/api/projects/{pr['id']}", method="DELETE")
    for x in (a, b):
        ok(f"/api/images/{x['id']}", method="DELETE")


def t_off_screen(ctx):
    """2026-12-01: paths, cast places and layers may be fully off screen (x -150–250 %, a thing's y and path y too), so
    a picture as wide as the frame can come in from, and go out to, fully outside."""
    pr = ok("/api/projects", {"name": "TEST off p", "topic": "t", "site": "kling", "format": "vertical", "template": "story-card"})
    r = new_reel(pr["id"], "TEST off v", ("a",))
    base = f"/api/reels/{r['id']}/clips/{r['clips'][0]['id']}"
    cast = {"characters": [{"x": -120, "path": {"points": [{"x": -100, "y": 0}, {"x": 230, "y": 0}], "duration": 4}}],
            "things": {"count": 1, "items": [{"x": 240, "y": -140}]}}
    ok(base, {"cast": cast})
    assert reel(r["id"])["clips"][0]["cast"]["characters"][0]["path"]["points"][0]["x"] == -100
    for bad in ({"characters": [{"path": {"points": [{"x": -160, "y": 0}, {"x": 50, "y": 0}], "duration": 4}}]}, {"characters": [{"x": 260}]}):
        assert call("POST", base, {"cast": bad})[0] == 400, bad
    ok(base, {"images": {"layers": {"characters.0": {"x": -130}, "things.0": {"x": 245, "y": 200}}}})
    assert call("POST", base, {"images": {"layers": {"characters.0": {"x": -151}}}})[0] == 400
    ok(f"/api/reels/{r['id']}", method="DELETE")
    ok(f"/api/projects/{pr['id']}", method="DELETE")


def t_cast_hide(ctx):
    """2026-12-01: a cast member (character or thing) can hide parts of its picture (its Visibility tab): hide = [part
    names]; kept by templates, a scene's own cast and imports; bad ones refused."""
    t = ok("/api/templates", {"name": "TEST hide", "from": "story-card"})
    cast = {"characters": [{"hide": ["leg-l", "leg-r", "shin-l", "shin-r"]}], "things": {"count": 1, "items": [{"hide": ["tail"]}]}}
    ok("/api/templates", {"id": t["id"], "cast": cast})
    got = next(x for x in state()["templates"]["templates"] if x["id"] == t["id"])["cast"]
    assert got["characters"][0]["hide"] == ["leg-l", "leg-r", "shin-l", "shin-r"] and got["things"]["items"][0]["hide"] == ["tail"], got
    for bad in ({"characters": [{"hide": "leg-l"}]}, {"characters": [{"hide": ["Leg L"]}]}, {"things": {"items": [{"hide": ["x"] * 41}]}}):
        assert call("POST", "/api/templates", {"id": t["id"], "cast": bad})[0] == 400, bad
    pr = ok("/api/projects", {"name": "TEST hide p", "topic": "t", "site": "kling", "format": "vertical", "template": "story-card"})
    r = new_reel(pr["id"], "TEST hide v", ("a",))
    cid = r["clips"][0]["id"]
    ok(f"/api/reels/{r['id']}/import", {"doc": {"scenes": [{"id": cid, "template": "story-card", "cast": {"characters": [{"hide": ["leg-l"]}]}}]}, "apply": True})
    assert reel(r["id"])["clips"][0]["cast"]["characters"][0]["hide"] == ["leg-l"], reel(r["id"])["clips"][0].get("cast")
    ok(f"/api/reels/{r['id']}", method="DELETE")
    ok(f"/api/projects/{pr['id']}", method="DELETE")
    ok(f"/api/templates/{t['id']}", method="DELETE")


def t_guides(ctx):
    """2026-12-01: User's instructions → Guides: how-to knowledge for every project (title, topic, when to read it, the
    text). Listed with "read it when" in user-instructions.md; full texts in guides.md; deleted ones go to the bin."""
    g = ok("/api/guides", {"title": "TEST guide joints", "group": "Characters & rigs", "when": "drawing a character whose arms bend", "text": "1. Joints.\n2. Pivots."})
    assert g["id"].startswith("gd-") and g["when"] == "drawing a character whose arms bend", g
    assert any(x["id"] == g["id"] for x in state()["guides"]) and "Characters & rigs" in state()["guide_topics"]
    for bad in ({"title": "", "text": "x"}, {"title": "x", "text": ""}, {"title": "x", "text": "y", "when": "z" * 301}):
        assert call("POST", "/api/guides", bad)[0] == 400, bad
    work = next(p for p in Path(ctx["data"]).rglob("guides.md") if "versions" not in p.parts).parent
    assert "TEST guide joints" in (work / "guides.md").read_text() and "2. Pivots." in (work / "guides.md").read_text()
    ui = (work / "user-instructions.md").read_text()
    assert "## Guides" in ui and f"**TEST guide joints** ({g['id']}): read it when drawing a character whose arms bend" in ui and "2. Pivots." not in ui, ui[-400:]
    ok(f"/api/guides/{g['id']}", {"when": "bending arms"})
    assert "read it when bending arms" in (work / "user-instructions.md").read_text()
    ok(f"/api/guides/{g['id']}", method="DELETE")
    assert not any(x["id"] == g["id"] for x in state()["guides"]) and "TEST guide joints" not in (work / "guides.md").read_text()


def rgba_png(path, w, h, box):
    """A see-through PNG with a red rectangle at box = (x0, y0, x1, y1) in pixels."""
    import struct, zlib
    rows = b"".join(b"\x00" + b"".join((b"\xff\x00\x00\xff" if box[0] <= x < box[2] and box[1] <= y < box[3] else b"\x00\x00\x00\x00") for x in range(w)) for y in range(h))
    chunk = lambda t, d: struct.pack(">I", len(d)) + t + d + struct.pack(">I", zlib.crc32(t + d) & 0xffffffff)
    path.write_bytes(b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", w, h, 8, 6, 0, 0, 0)) + chunk(b"IDAT", zlib.compress(rows)) + chunk(b"IEND", b""))
    return path


def t_overlaps_crop(ctx):
    """2026-12-01: see-through pictures cropped to their drawing (SVG viewBox, PNG pixels; the original kept; rigged,
    places and backgrounds refused); a rigged picture's reach kept with its fit; the import check's overlaps (move
    apart, smaller, keep; overlap_ok)."""
    # an SVG: a new viewBox, the drawing untouched, the original kept
    im = ok("/api/images/code", {"name": "TEST crop star", "svg": '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 100 100" width="100" height="100"><rect x="30" y="20" width="40" height="60" fill="red"/></svg>', "tags": "thing"})
    for bad in ({"x": 0.3}, {"x": -0.1, "y": 0, "w": 0.5, "h": 0.5}, {"x": 0.6, "y": 0, "w": 0.5, "h": 0.5}, {"x": 0, "y": 0, "w": 0.01, "h": 0.5}):
        assert call("POST", f"/api/images/{im['id']}/crop", bad)[0] == 400, bad
    c = ok(f"/api/images/{im['id']}/crop", {"x": 0.29, "y": 0.19, "w": 0.42, "h": 0.62})
    svg = (ctx["data"] / c["file"]).read_text()
    assert 'viewBox="29 19 42 62"' in svg and 'width="42"' in svg and '<rect x="30" y="20"' in svg, svg[:200]
    assert c["cropped"]["box"] == {"x": 0.29, "y": 0.19, "w": 0.42, "h": 0.62}, c["cropped"]
    assert c["cropped"]["original"].startswith("media/images/originals/") and (ctx["data"] / c["cropped"]["original"]).exists() and "fit" not in c, c
    assert 'viewBox="0 0 100 100"' in (ctx["data"] / c["cropped"]["original"]).read_text()
    c2 = ok(f"/api/images/{im['id']}/crop", {"x": 0, "y": 0, "w": 1, "h": 0.5})   # again: the first original stays
    assert c2["cropped"]["times"] == 2 and 'viewBox="0 0 100 100"' in (ctx["data"] / c2["cropped"]["original"]).read_text()
    # a PNG: cut to the box
    pic = rgba_png(ctx["data"].parent / "crop.png", 100, 80, (20, 10, 60, 70))
    st_, p = call("POST", "/api/images/upload?name=TEST%20crop%20png", raw=pic.read_bytes(), headers={"X-Filename": "crop.png"})
    assert st_ == 200, p
    pc = ok(f"/api/images/{p['id']}/crop", {"x": 0.2, "y": 0.125, "w": 0.4, "h": 0.75})
    w, h = map(int, probe(ctx["data"] / pc["file"], "stream=width,height").split(","))
    assert (w, h) == (40, 60), (w, h)
    # not cropped: rigged (measured instead), places and backgrounds
    rig = ok("/api/images/code", {"name": "TEST crop rig", "svg": '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 200 400"><g id="ps-arm-r" data-pivot="145 162"><rect x="137" y="156" width="17" height="98"/></g><rect x="62" y="148" width="76" height="108"/></svg>', "tags": "character"})
    assert call("POST", f"/api/images/{rig['id']}/crop", {"x": 0.2, "y": 0.3, "w": 0.6, "h": 0.6})[0] == 400
    place = ok("/api/images/code", {"name": "TEST crop place", "svg": '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 90 160"><rect x="10" y="10" width="20" height="20"/></svg>', "tags": "place"})
    assert call("POST", f"/api/images/{place['id']}/crop", {"x": 0.1, "y": 0.1, "w": 0.3, "h": 0.2})[0] == 400
    comp = ok("/api/images/code", {"name": "TEST crop hat", "svg": '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 200 400"><rect x="60" y="20" width="80" height="40"/></svg>', "tags": "component"})
    assert call("POST", f"/api/images/{comp['id']}/crop", {"x": 0.3, "y": 0.05, "w": 0.4, "h": 0.1})[0] == 400
    ok(f"/api/images/{comp['id']}", method="DELETE")
    # a rigged picture's reach, kept with its fit (one out of range is dropped)
    x = ok(f"/api/images/{rig['id']}", {"fit": {"x": 0.31, "y": 0.39, "w": 0.46, "h": 0.25, "ar": 0.5, "v": 5, "reach": {"x": 0.2, "y": -0.1, "w": 0.9, "h": 0.6}}})
    assert x["fit"]["reach"] == {"x": 0.2, "y": -0.1, "w": 0.9, "h": 0.6}, x["fit"]
    x = ok(f"/api/images/{rig['id']}", {"fit": {"x": 0.31, "y": 0.39, "w": 0.46, "h": 0.25, "ar": 0.5, "v": 5, "reach": {"x": 0, "y": 0, "w": 9, "h": 1}}})
    assert "reach" not in x["fit"], x["fit"]
    # the import check: two characters standing in each other
    rig2 = ok("/api/images/code", {"name": "TEST crop rig two", "svg": '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 200 400"><g id="ps-arm-l" data-pivot="55 162"><rect x="46" y="156" width="17" height="98"/></g><rect x="40" y="148" width="120" height="250"/></svg>', "tags": "character"})
    for one in (rig, rig2):
        ok(f"/api/images/{one['id']}", {"fit": {"x": 0.1, "y": 0.05, "w": 0.8, "h": 0.95, "ar": 0.5, "v": 5}})
    t = ok("/api/templates", {"name": "TEST overlap tpl", "from": "story-card"})
    ok("/api/templates", {"id": t["id"], "cast": {"characters": [{"x": 44, "size": 55}, {"x": 56, "size": 55}]}})
    pr = ok("/api/projects", {"name": "TEST overlap p", "topic": "t", "site": "kling", "format": "vertical"})
    r = new_reel(pr["id"], "TEST overlap v", ("a",))
    doc = {"scenes": [{"id": r["clips"][0]["id"], "template": t["id"], "images": {"characters": [rig["id"], rig2["id"]]}}]}
    chk = ok(f"/api/reels/{r['id']}/import", {"doc": doc})
    ov = [i for i in chk["issues"] if ".overlap[" in i["id"]]
    assert len(ov) == 1 and "characters.0 (TEST crop rig) overlaps characters.1 (TEST crop rig two)" in ov[0]["problem"] and ov[0]["chosen"] == "apart", chk["issues"]
    assert [c["value"] for c in ov[0]["choices"]] == ["apart", "smaller", "keep"]
    # a rigged picture's reach (a swung sword) isn't counted: only the body as it stands
    ok(f"/api/images/{rig['id']}", {"fit": {"x": 0.1, "y": 0.05, "w": 0.8, "h": 0.95, "ar": 0.5, "v": 6, "reach": {"x": -1, "y": 0, "w": 3, "h": 1}}})
    far = {"scenes": [{**doc["scenes"][0], "cast": {"characters": [{"x": 30, "size": 42}, {"x": 70, "size": 42}]}}]}
    assert not [i for i in ok(f"/api/reels/{r['id']}/import", {"doc": far})["issues"] if ".overlap[" in i["id"]]
    # a check of a document that adds its own images (a new video) measures the pictures they'll have, as the import does
    r2 = new_reel(pr["id"], "TEST overlap new", ("a",))
    nd = {"images": [{"name": "TEST Fighter A", "picture": rig["id"]}, {"name": "TEST Fighter B", "picture": rig2["id"]}],
          "scenes": [{"id": r2["clips"][0]["id"], "template": t["id"], "images": {"characters": ["TEST Fighter A", "TEST Fighter B"]}}]}
    o2 = [i for i in ok(f"/api/reels/{r2['id']}/import", {"doc": nd})["issues"] if ".overlap[" in i["id"]]
    assert len(o2) == 1 and o2[0]["chosen"] == "apart", o2
    # no room to move them apart inside the frame: smaller is the default, and apart leaves them where they are
    big = {**nd, "scenes": [{**nd["scenes"][0], "cast": {"characters": [{"x": 12, "size": 80}, {"x": 30, "size": 80}]}}]}
    o3 = [i for i in ok(f"/api/reels/{r2['id']}/import", {"doc": big})["issues"] if ".overlap[" in i["id"]]
    assert len(o3) == 1 and o3[0]["chosen"] == "smaller", o3
    ok(f"/api/reels/{r2['id']}/import", {"doc": big, "apply": True, "choices": {o3[0]["id"]: "apart"}})
    assert not (reel(r2["id"])["clips"][0].get("images") or {}).get("layers"), reel(r2["id"])["clips"][0].get("images")
    ok(f"/api/reels/{r2['id']}/import", {"doc": {**nd, "scenes": [{**nd["scenes"][0], "cast": {"characters": [{"x": 44, "size": 55}, {"x": 56, "size": 55, "overlap_ok": True}]}}]}, "apply": True})
    assert reel(r2["id"])["clips"][0]["cast"]["characters"][1]["overlap_ok"] is True   # kept with the scene's cast
    ok(f"/api/reels/{r2['id']}", method="DELETE")
    ok(f"/api/images/{rig['id']}", {"fit": {"x": 0.1, "y": 0.05, "w": 0.8, "h": 0.95, "ar": 0.5, "v": 6}})
    ok(f"/api/reels/{r['id']}/import", {"doc": doc, "apply": True})
    ly = reel(r["id"])["clips"][0]["images"]["layers"]
    assert ly["characters.0"]["x"] < 44 and ly["characters.1"]["x"] > 56, ly
    assert not [i for i in ok(f"/api/reels/{r['id']}/import", {"doc": {"scenes": [{"id": r["clips"][0]["id"]}]}})["issues"] if ".overlap[" in i["id"]]   # apart now
    ok(f"/api/reels/{r['id']}/import", {"doc": {**doc, "scenes": [{**doc["scenes"][0], "images": {**doc["scenes"][0]["images"], "layers": {}}}]}, "apply": True, "choices": {ov[0]["id"]: "smaller"}})
    ly = reel(r["id"])["clips"][0]["images"]["layers"]
    assert ly["characters.0"]["size"] < 55 and ly["characters.1"]["size"] < 55 and "x" not in ly["characters.0"], ly
    # meant: overlap_ok on the cast member (or a layer) leaves it out
    ok("/api/templates", {"id": t["id"], "cast": {"characters": [{"x": 44, "size": 55, "overlap_ok": True}, {"x": 56, "size": 55}]}})
    doc2 = {"scenes": [{"id": r["clips"][0]["id"], "images": {"characters": [rig["id"], rig2["id"]], "layers": {}}}]}
    assert not [i for i in ok(f"/api/reels/{r['id']}/import", {"doc": doc2})["issues"] if ".overlap[" in i["id"]]
    assert call("POST", "/api/templates", {"id": t["id"], "cast": {"characters": [{"overlap_ok": "yes"}]}})[0] == 400
    assert call("POST", f"/api/reels/{r['id']}/clips/{r['clips'][0]['id']}", {"images": {"layers": {"characters.0": {"overlap_ok": 1}}}})[0] == 400
    ok(f"/api/reels/{r['id']}", method="DELETE")
    ok(f"/api/projects/{pr['id']}", method="DELETE")
    ok(f"/api/templates/{t['id']}", method="DELETE")
    for one in (im, p, rig, rig2, place):
        ok(f"/api/images/{one['id']}", method="DELETE")


def t_card_lengths(ctx):
    """2026-12-01: User's instructions and Creation style cards have no length limit (an empty one is still refused)."""
    long = "Step. " * 5000   # 30,000 characters
    st = ok("/api/styles", {"header": "TEST long", "title": "TEST long style", "text": long})
    assert len(st["text"]) == len(long.strip()), len(st["text"])
    ui = ok("/api/instructions", {"title": "TEST long instruction", "text": long})
    assert len(ui["text"]) == len(long.strip())
    assert call("POST", "/api/styles", {"header": "TEST long", "title": "TEST empty", "text": "  "})[0] == 400
    assert call("POST", "/api/instructions", {"title": "TEST empty", "text": ""})[0] == 400
    ok(f"/api/styles/{st['id']}", method="DELETE")
    ok(f"/api/instructions/{ui['id']}", method="DELETE")


def t_fit_fields(ctx):
    """2026-12-01: a picture's fit keeps an animation's blank, best and steady part (seg); bad ones are left out."""
    SQ = '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 10 10"><rect width="10" height="10" fill="#c93"/></svg>'
    im = ok("/api/images/code", {"name": "Fit fields", "svg": SQ, "tags": "thing"})
    f = ok(f"/api/images/{im['id']}", {"fit": {"x": 0.1, "y": 0.1, "w": 0.8, "h": 0.8, "ar": 1, "v": 4, "blank": 0.06, "best": 0.8125, "seg": [0.1875, 0.875]}})["fit"]
    assert f["blank"] == 0.06 and f["best"] == 0.8125 and f["seg"] == [0.1875, 0.875] and f["v"] == 4, f
    f = ok(f"/api/images/{im['id']}", {"fit": {"x": 0.1, "y": 0.1, "w": 0.8, "h": 0.8, "ar": 1, "v": 4, "blank": 3, "best": "x", "seg": [0.9, 0.2]}})["fit"]
    assert "blank" not in f and "best" not in f and "seg" not in f, f
    ok(f"/api/images/{im['id']}", method="DELETE")


def t_import_fixes(ctx):
    """2026-12-01: a video card with no name and no video is left out with a note (was a 500)."""
    doc = {"title": "Fix card", "videos": [{"notes": "nameless"}, {"name": "Kept card"}], "scenes": [{"narration": "Hi"}]}
    c = ok("/api/reels/import", {"project_id": "cinematic-nature", "doc": doc})
    assert any("needs a name" in json.dumps(x) for x in c.get("notes", []) + c.get("issues", [])), c
    a = ok("/api/reels/import", {"project_id": "cinematic-nature", "doc": doc, "apply": True})
    r = a.get("reel") or a
    full = ok(f"/api/reels/{r['id']}", method="GET")
    names = [v["name"] for v in full.get("videos", [])]
    assert names == ["Kept card"], names
    ok(f"/api/reels/{r['id']}", method="DELETE")


def t_golden_f2(ctx):
    """Golden answers, captured from the code before the F2 refactor: POST /api/projects (a rich new project, every
    check's 400 message, an edit that freezes an existing video's settings) and the JSON imports (a video's, a new
    video's and a new project's: summaries, every issue with its choices, and what an import makes). Any change is a
    regression. Set PS_GOLDEN_CAPTURE=<file> to write the answers instead of checking them."""
    got = {}
    SQ = '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 10 10"><rect width="10" height="10" fill="#c93"/></svg>'
    hero = ok("/api/images/code", {"name": "Gf2 Hero", "svg": SQ, "tags": "character"})
    prop = ok("/api/images/code", {"name": "Gf2 Prop", "svg": SQ, "tags": "thing"})
    scape = ok("/api/images/code", {"name": "Gf2 Scape", "svg": SQ, "tags": "place"})
    twin1 = ok("/api/images/code", {"name": "Gf2 Twin", "svg": SQ, "tags": "thing"})
    twin2 = ok("/api/images/code", {"name": "Gf2 Twin", "svg": SQ, "tags": "thing"})
    snd = ctx["data"].parent / "ov.mp3"
    tune = ok_raw("/api/audio/upload?kind=music&name=Gf2%20Tune", snd)
    pop = ok_raw("/api/audio/upload?kind=effect&name=Gf2%20Pop", snd)
    sky = ok_raw("/api/videos/upload?name=Gf2%20Sky&quality=360", ctx["videos"]["wide"])
    mark = ok("/api/watermarks", {"name": "Gf2 Handle", "kind": "text", "text": "@gf2", "color": "#ff3366"})
    style = ok("/api/styles", {"header": "Gf2 Tone", "title": "Gf2 Calm", "text": "Speak calmly."})
    named = {hero["id"]: "<hero>", prop["id"]: "<prop>", scape["id"]: "<scape>", twin1["id"]: "<twin1>", twin2["id"]: "<twin2>",
             tune["id"]: "<tune>", pop["id"]: "<pop>", sky["id"]: "<sky>", mark["id"]: "<mark>", style["id"]: "<style>"}
    norm = lambda d: _gf2_norm(d, named)
    sites = state()["sites"]
    cap_site = next(s["id"] for s in sites if s["kind"] == "captions")
    other_site = next(s["id"] for s in sites if s["kind"] not in ("video", "clipping", "render", "captions"))

    # ---- (a) POST /api/projects
    rich = {"name": "Gf2 Rich project", "topic": "golden things", "description": "A project with everything", "folder": "Gf2 Folder/Sub",
            "site": "kling", "source_url": "https://example.com/src", "credit": "Gf2 credit", "clip_length": 6, "format": "vertical",
            "prompt_prefix": "cinematic, ", "prompt_suffix": ", 4k", "caption_template": "{title} #gf2", "color": "#33aa77",
            "crop": {"top": 5, "bottom": 5, "left": 0, "right": 0},
            "crops": [{"shape": "square", "preset": "ig-post-square", "top": 2, "bottom": 2}, {"shape": "custom", "width": 1000, "height": 500, "name": "Gf2 wide", "id": "gf2-wide", "lock": True},
                      {"shape": "pin", "name": ""}],
            "brand": {"mark": mark["id"], "x": 85, "y": 90, "size": 20, "opacity": 100},
            "yt_thumb_style": {"color": "#ffcc00", "place": "top", "auto": True}, "times": [{"from": 0, "to": 0.5}, {"from": 1, "to": 0, "end": True}],
            "audio": {"mode": "music", "pool": [tune["id"]], "volume": 80, "fade_in": 0.5, "fade_out": 0.5, "loop": True},
            "caption_site": cap_site, "thumb_mode": "pool", "thumb_pool": [hero["id"], prop["id"]],
            "yt_title_template": "{title} | Gf2", "yt_description_template": "About {title}", "yt_tags": "gf2, golden", "yt_privacy": "unlisted",
            "yt_category": "22", "yt_made_for_kids": False, "yt_synthetic": True, "accounts": {"instagram": [], "youtube": []},
            "language": "hinglish", "subtitles": True, "template": "story-card", "voice_style": "plain",
            "templates": ["Talking character"], "voices": [{"name": "Narrator", "voice": "hf_alpha", "speed": 1.1, "default": True}, {"name": "Kid", "style": "expressive", "language": "hi"}],
            "audios": [tune["id"], pop["id"], tune["id"]], "videos": [sky["id"]], "styles": {"Gf2 Tone": style["id"]},
            "emotions": {"hopeful": {"speed": 1.04, "pitch": 1, "pause": 0.3}}}
    st_, made = call("POST", "/api/projects", rich)
    assert st_ == 200, made
    pid = made["id"]
    named[pid] = "<rich-project>"
    got["project_new"] = norm(made)
    got["project_new_state"] = norm(next(x for x in state()["projects"] if x["id"] == pid))
    bad_bodies = [
        {"name": "x" * 81}, {"name": 5}, {"topic": 12}, {"credit": "y" * 5001}, {"site": "nope-site"}, {"site": other_site},
        {"format": "square"}, {"crop": {"top": "x"}}, {"crop": {"top": 95}}, {"crop": {"top": 50, "bottom": 50}},
        {"brand": {"mark": "nope"}}, {"brand": {"mark": mark["id"], "opacity": 150}}, {"audio": {"mode": "loud"}}, {"audio": {"pool": ["nope"]}},
        {"times": [{"from": 1, "to": "x"}]}, {"times": "x"}, {"trim": {"start": 20, "end": 0}}, {"trim": {"start": -1}},
        {"language": "klingon"}, {"subtitles": "maybe"}, {"template": "No such tpl"}, {"voice_style": "loud"},
        {"emotions": {"Bad Name": {}}}, {"emotions": {"x": {"speed": 5}}}, {"emotions": "x"},
        {"templates": ["No such tpl"]}, {"templates": "x"}, {"voices": [{"name": ""}]}, {"voices": "x"}, {"styles": {"Gf2 Tone": "nope"}}, {"styles": "x"},
        {"audios": ["nope"]}, {"audios": "x"}, {"videos": ["nope"]},
        {"caption_site": "kling"}, {"thumb_mode": "auto"}, {"thumb_pool": ["nope"]},
        {"crops": [{"shape": "custom", "width": 99999, "height": 400}]}, {"crops": [{"shape": "blob"}]}, {"crops": [{"shape": "pin", "preset": "Bad Preset!"}]},
        {"crops": [{"shape": "pin", "name": "n" * 41}]}, {"crops": [{"shape": "pin", "top": 95}]}, {"crops": [{"shape": "square", "name": "Sq", "left": 60, "right": 40}]},
        {"crops": [{"shape": "pin"}] * 5},
        {"yt_privacy": "secret"}, {"accounts": {"instagram": ["nope"]}}, {"accounts": {"youtube": ["nope2"]}},
        # several problems at once: the first check's message
        {"name": "x" * 81, "site": "nope-site", "format": "square"}, {"format": "square", "brand": {"mark": "nope"}, "yt_privacy": "x"},
        {"thumb_mode": "auto", "crops": [{"shape": "blob"}], "yt_privacy": "x", "accounts": {"instagram": ["nope"]}},
        {"trim": {"start": 20}, "language": "klingon", "templates": ["No such tpl"]},
    ]
    errs = []
    for b in bad_bodies:
        for extra in ({"id": pid}, {"name": "Gf2 bad", "site": "kling"}):
            body = {**extra, **b}
            st_, d = call("POST", "/api/projects", body)
            errs.append([st_, d])
    st_, d = call("POST", "/api/projects", {"name": "Gf2 no site"})
    errs.append([st_, d])
    got["project_errors"] = norm(errs)
    # an edit of a project with a video: the video keeps what it had
    r = new_reel(pid, "Gf2 frozen", ("one", "two"))
    named[r["id"]] = "<frozen-reel>"
    edit = {"id": pid, "name": "Gf2 Rich project 2", "format": "landscape", "crop": {"top": 10, "bottom": 0, "left": 3, "right": 3},
            "brand": {"off": True}, "language": "en", "subtitles": False, "voice_style": "expressive", "template": "talking-character",
            "templates": ["Story card"], "voices": [], "emotions": None, "thumb_mode": "none", "yt_thumb_style": {"color": "#000000", "place": "bottom"},
            "trim": {"start": 1, "end": 2}, "folder": "Gf2 Other", "audios": [], "styles": {}, "crops": []}
    got["project_edit"] = norm(ok("/api/projects", edit))
    got["project_edit_reel"] = norm(reel(r["id"]))
    got["project_edit_trim_only"] = norm(ok("/api/projects", {"id": pid, "trim": {"start": 2, "end": 3}, "thumb_mode": "template"}))
    got["project_edit_noop"] = norm(ok("/api/projects", {"id": pid}))
    # a new project with only a name and a site (its site's crop and trims), and with an all-zero crop
    for nm, b in (("project_min", {"name": "Gf2 Min", "site": "kling", "format": "landscape"}),
                  ("project_zero_crop", {"name": "Gf2 Zero", "site": "kling", "crop": {"top": 0, "bottom": 0, "left": 0, "right": 0}, "trim": {"start": 1, "end": 1}})):
        d = ok("/api/projects", b)
        named[d["id"]] = f"<{nm}>"
        got[nm] = norm(d)
        ok(f"/api/projects/{d['id']}", method="DELETE")

    # ---- (b) importing a video into an existing one (check only, then apply)
    ok("/api/projects", {"id": pid, "voices": [{"name": "Narrator", "voice": "hf_alpha", "default": True}, {"name": "Kid", "style": "expressive"}]})
    pimg = ok(f"/api/projects/{pid}/images", {"kind": "character", "name": "Gf2 Common", "notes": "the project's own"})
    named[pimg["id"]] = "<common>"
    voices = next(x for x in state()["projects"] if x["id"] == pid)["voices"]
    for v in voices:
        named[v["id"]] = f"<voice:{v['name']}>"
    rv = new_reel(pid, "Gf2 target", ("first", "second", "third"))
    named[rv["id"]] = "<target-reel>"
    for i, c in enumerate(rv["clips"]):
        named[c["id"]] = f"<clip{i}>"
    vdoc = {
        "format": "something-else", "version": 9, "title": "Gf2 Imported", "script": "Hello there.", "stage": "script", "project": "x", "wat": 1, "voice": "hf_beta",
        "setup": {"language": "hinglish", "subtitles": "on", "template": "Story crd", "colour": "red", "sound": "No such block", "music_mood": 7},
        "templates": ["Talking character", "Story card", "Storry card", "Zzqx nothing", "talking-character"],
        "videos": [{"name": "Gf2 Sky card", "notes": "the sky", "video": "Gf2 Sky", "gen": {"prompt": "x", "via": "kling"}},
                   {"name": "Gf2 Gen card", "gen": {"prompt": "clouds", "via": "wikimedia-commons-videos"}, "id": "v-doc1"},
                   {"name": "Gf2 Lost card", "video": "No such clip"}, {"video": "Gf2 Sky"},
                   "Gf2 Sky", "No such clip", sky["id"]],
        "captions": "loud", "crop": {"top": 95}, "brand": {"mark": "nope"},
        "background_music": {"track": "Gf2 Tun", "volume": 10},
        "audio": {"clip_volume": 50, "tracks": [{"track": "Gf2 Pop", "volume": 80}, {"track": "No such sound"}] + [{"id": tune["id"]}] * 8},
        "images": [
            {"name": "Mira", "kind": "character", "notes": "red scarf", "picture": "gf2 hero"},
            {"name": "Ghost", "kind": "ghost", "picture": "Nothing like it"},
            {"name": "Twins", "kind": "thing", "picture": "Gf2 Twin"},
            {"name": "Skip me", "picture": "Zzqx nothing"},
            "Just a name", 7, {"name": "  "}, {"name": "L" * 70, "kind": "place", "notes": "n" * 1100},
            {"id": "s-docplace", "name": "Doc place", "kind": "place", "picture": "Gf2 Scape", "gen": {"prompt": "a hill", "via": "wikimedia-commons"}},
            {"name": "Bad gen", "kind": "thing", "gen": {"prompt": "x", "via": "kling"}},
            {"name": "Gf2 Common", "kind": "character", "picture": hero["id"]},
        ],
        "scenes": [
            {"id": rv["clips"][2]["id"], "visual": "third, changed", "narration": "Namaste", "in_scene": ["Mira", "Stranger", "Gf2 Common"], "length": 9999,
             "name": "N" * 200, "description": 5, "sparkle": True, "template": "Talkng character", "overrides": {"nope-slot": "nope-block"},
             "template_settings": {"zz": 1}, "edit": {"start": 5, "end": 1}, "crop": "x", "brand": {"mark": "nope"},
             "cast": {"characters": "x"}, "sfx": [{"audio": "Gf2 Pop", "when": "start"}, {"audio": "No such fx", "when": "end"}],
             "voice_pick": "Kid", "emotion": "sad", "intensity": 9},
            {"id": "c-nothere", "prompt": "x" * 5000, "images": {"place": "Doc place", "characters": ["Mira", "s-docplace", "Gf2 Hero"], "things": ["Gf2 Prop", "Gf2 Twin", "Missing pic"] + ["Gf2 Prop"] * 29,
                                                                  "thing_sizes": [10, 300, "x", 100], "morphs": {"place": {"blur": 99}}, "layers": {"sky": {}}, "sparkles": 1},
             "bg": {"video": "Gf2 Gen card", "start": 1}, "voice_pick": "same", "sfx": "x", "cast": None, "characters": ["Gf2 Common"], "places": "Doc place"},
            {"images": {"place": hero["id"], "characters": "Mira", "layers": {"characters.0": {"x": 20, "rotate": -8}}, "morphs": {"place": {"brightness": -35, "blur": 3}}},
             "bg": {"video": "No such clip", "start": 2}, "voice_pick": "Nobody", "overrides": "x", "template": "story-card", "edit": {"start": 0.5}, "crop": {"top": 3},
             "brand": {"off": True}, "sfx": None, "prompt": None, "lines": "x"},
            {"images": "x", "bg": "x", "pictures": None, "voice_pick": None, "story_refs": "Mira", "idea": "an idea", "note": "a note"},
            {"bg": {"video": "Gf2 Sky card"}, "images": {"place": "Gf2 Scape", "things": "Gf2 Prop"}},
            "a new scene, just its idea",
            7,
            {"bg": None, "images": None, "template": "", "name": "Short"},
        ],
    }
    got["video_check"] = norm(ok(f"/api/reels/{rv['id']}/import", {"doc": vdoc}))
    got["video_check_choices"] = norm(ok(f"/api/reels/{rv['id']}/import", {"doc": vdoc, "choices": {
        "setup.template": "skip", "templates[2]": "skip", "images[1].picture": "skip-item", "images[2].picture": twin2["id"],
        "scenes[0].image_refs[1]": "skip", "scenes[0].template": "skip", "background_music": tune["id"], "nonsense": "x", "images[3].picture": "nope-choice"}}))
    got["video_check_append"] = norm(ok(f"/api/reels/{rv['id']}/import", {"doc": vdoc, "mode": "append", "remove_extra": True}))
    got["video_check_text"] = norm(ok(f"/api/reels/{rv['id']}/import", {"doc": json.dumps({"title": 5, "script": ["x"], "setup": "x", "templates": "x", "videos": "x",
                                                                                         "background_music": 3, "audio": "x", "images": "x", "scenes": "x", "crop": None, "captions": None})}))
    got["video_check_more"] = norm(ok(f"/api/reels/{rv['id']}/import", {"doc": {"title": "  ", "script": "s" * 100001, "background_music": None, "audio": None,
                                                                              "brand": None, "captions": "site", "images": [], "scenes": [{}] * 201}}))
    got["video_check_errors"] = norm([call("POST", f"/api/reels/{rv['id']}/import", b) for b in
                                      ({"doc": "{not json"}, {"doc": [1, 2]}, {"doc": {}, "mode": "replace"}, {"doc": "x" * 2_000_001}, {})])
    # apply: the video as the import leaves it
    a1 = ok(f"/api/reels/{rv['id']}/import", {"doc": vdoc, "apply": True, "choices": {"scenes[0].image_refs[1]": "skip", "images[2].picture": twin2["id"]}})
    for x in reel(rv["id"])["images"]:
        named.setdefault(x["id"], f"<img:{x['name']}>")
    for x in reel(rv["id"])["videos"]:
        named.setdefault(x["id"], f"<vcard:{x['name']}>")
    for i, c in enumerate(reel(rv["id"])["clips"]):
        named.setdefault(c["id"], f"<newclip{i}>")
    got["video_apply"] = norm(a1)
    got["video_apply_reel"] = norm(reel(rv["id"]))
    got["video_apply_export"] = norm(ok(f"/api/reels/{rv['id']}/export", method="GET"))
    a2 = ok(f"/api/reels/{rv['id']}/import", {"doc": {"scenes": [{"id": reel(rv["id"])["clips"][1]["id"], "prompt": "kept"}, "extra one"]}, "apply": True, "remove_extra": True})
    for i, c in enumerate(reel(rv["id"])["clips"]):
        named.setdefault(c["id"], f"<newclip-b{i}>")
    got["video_apply_remove"] = norm(a2)
    a3 = ok(f"/api/reels/{rv['id']}/import", {"doc": {"scenes": ["appended"], "title": "Gf2 Appended"}, "apply": True, "mode": "append"})
    for i, c in enumerate(reel(rv["id"])["clips"]):
        named.setdefault(c["id"], f"<newclip-c{i}>")
    got["video_apply_append"] = norm(a3)

    # ---- (b) a new video from JSON (POST /api/reels/import)
    ndoc = {k: v for k, v in vdoc.items() if k != "scenes"}
    ndoc["scenes"] = vdoc["scenes"][1:]
    got["new_video_check"] = norm(ok("/api/reels/import", {"project_id": pid, "doc": ndoc}))
    got["new_video_errors"] = norm([call("POST", "/api/reels/import", b) for b in
                                    ({"doc": {}}, {"project_id": pid, "doc": "{x"}, {"project_id": pid, "doc": 3}, {"project_id": pid, "doc": {"format": "pixel-studios-project"}})])
    nv = ok("/api/reels/import", {"project_id": pid, "doc": ndoc, "apply": True})
    named[nv["reel"]["id"]] = "<new-video>"
    for x in reel(nv["reel"]["id"])["images"]:
        named.setdefault(x["id"], f"<nimg:{x['name']}>")
    for x in reel(nv["reel"]["id"])["videos"]:
        named.setdefault(x["id"], f"<nvcard:{x['name']}>")
    for i, c in enumerate(reel(nv["reel"]["id"])["clips"]):
        named.setdefault(c["id"], f"<nclip{i}>")
    got["new_video_apply"] = norm(nv)

    # ---- (b) a new project from JSON (POST /api/projects/import)
    pdoc = {
        "format": "pixel-studios-projectx", "version": 1, "extra": True,
        "project": {"name": "Gf2 Imported project " + "p" * 70, "site": "Klingg", "language": "hinglish", "subtitles": "on", "templates": ["Story card", "Nope tpl", "Storry card"],
                    "format": "square", "yt_privacy": "secret", "mood": "x", "topic": 5, "description": "d", "color": "blue", "clip_length": "6", "crop": {"top": 95},
                    "brand": {"mark": "nope"}, "audio": {"mode": "loud"}, "times": "x", "crops": [{}] * 5, "caption_site": "No caption site",
                    "thumb_mode": "auto", "thumb_pool": ["Gf2 Hero", "Gf2 Twin", "Missing pic"], "yt_category": 22, "yt_made_for_kids": "no", "yt_synthetic": True,
                    "yt_thumb_style": {"color": "#ffffff"}, "accounts": {"instagram": ["nope"], "youtube": []}, "template": "Talkng character", "voice_style": "loud",
                    "videos": ["Gf2 Sky", "No such clip", sky["id"]], "audios": ["Gf2 Tune", "Nope sound", tune["id"]],
                    "instructions": [{"title": "Gf2 Rule", "text": "Be kind."}, {"title": "", "text": "x"}],
                    "voices": [{"name": "Narrator", "default": True}], "styles": {"Gf2 Tone": "Gf2 Calm", "Gf2 New": {"title": "Gf2 Bright", "text": "Shine."}, "Gf2 Other": "Nope", "": "x", "Gf2 Bad": {"title": "", "text": ""}},
                    "emotions": {"x": {"speed": 5}}},
        "images": [{"name": "Hero", "kind": "character", "picture": "gf2 hero"}, {"name": "Ghost", "picture": "no such pic"}, "Plain", 5, {"name": ""},
                   {"name": "Wrong kind", "kind": "alien"}, {"name": "Twin pic", "picture": "Gf2 Twin"}, {"name": "Bad gen", "gen": {"prompt": "x", "via": "kling"}},
                   {"name": "Skipped", "picture": "Zzqx none"}],
        "videos": [
            {"title": "First", "scenes": [{"narration": "Ek", "image_refs": ["Hero", "Nobody"], "images": {"characters": ["Hero", "Plain"], "place": "Gf2 Scape"}, "voice_pick": "Narrator"}, "second idea"]},
            {"title": "Parked", "stage": "script", "script": "Just a script", "scenes": [{"length": -3, "narration": "Do"}], "images": ["Hero"]},
            "not a video",
            {"scenes": "x", "templates": ["Zzqx"]},
        ],
    }
    got["project_import_check"] = norm(ok("/api/projects/import", {"doc": pdoc}))
    got["project_import_choices"] = norm(ok("/api/projects/import", {"doc": pdoc, "choices": {"project.site": "kling", "project.images[1].picture": "skip-item",
                                                                                           "videos[0].scenes[0].image_refs[1]": "skip", "project.templates[2]": "skip"}}))
    got["project_import_small"] = [norm(call("POST", "/api/projects/import", b)) for b in (
        {"doc": {"videos": []}}, {"doc": {"format": "pixel-studios-video", "project": {}}}, {"doc": "{x"}, {"doc": [1]},
        {"doc": {"project": {"name": "", "site": "kling"}}}, {"doc": {"project": {"name": "X", "site": ""}}}, {"doc": {"project": {"name": "X", "site": "Klingg"}}},
        {"doc": {"project": {"name": "X", "site": "kling"}, "images": "x", "videos": "x"}}, {"doc": {"project": {"name": "X", "site": "kling"}, "videos": [{}] * 201}})]
    pa = ok("/api/projects/import", {"doc": pdoc, "apply": True, "choices": {"project.site": "kling"}})
    ppid = pa["project"]["id"]
    named[ppid] = "<imported-project>"
    pj = next(x for x in state()["projects"] if x["id"] == ppid)
    for x in pj.get("images", []):
        named.setdefault(x["id"], f"<pimg:{x['name']}>")
    preels = [x for x in state()["reels"] if x["project"] == ppid]
    for i, x in enumerate(preels):
        named.setdefault(x["id"], f"<preel{i}>")
        for j, c in enumerate(reel(x["id"])["clips"]):
            named.setdefault(c["id"], f"<preel{i}clip{j}>")
    for s in ok("/api/styles", method="GET")["styles"]:
        if s["header"] == "Gf2 New":
            named.setdefault(s["id"], "<new-style>")
    got["project_import_apply"] = norm(pa)
    got["project_import_project"] = norm(pj)
    got["project_import_reels"] = [norm(reel(x["id"])) for x in preels]

    # clean up
    for x in preels + [x for x in state()["reels"] if x["project"] == pid]:
        ok(f"/api/reels/{x['id']}", method="DELETE")
    for p_ in (pid, ppid):
        ok(f"/api/projects/{p_}", method="DELETE")
    for s in ok("/api/styles", method="GET")["styles"]:
        if s["header"].startswith("Gf2"):
            call("DELETE", f"/api/styles/{s['id']}")
    for im in (hero, prop, scape, twin1, twin2):
        call("DELETE", f"/api/images/{im['id']}")
    for au in (tune, pop):
        call("DELETE", f"/api/audio/{au['id']}")
    call("DELETE", f"/api/videos/{sky['id']}?force=1")
    call("DELETE", f"/api/watermarks/{mark['id']}")

    out = os.environ.get("PS_GOLDEN_CAPTURE")
    if out:
        Path(out).write_text("\n".join(f"{json.dumps(k)}: {json.dumps(v, ensure_ascii=False)}," for k, v in got.items()))
        return
    assert list(got) == list(GOLDEN_F2), (list(got), list(GOLDEN_F2))
    bad = [f"{k}: {_gf2_diff(got[k], GOLDEN_F2[k])}" for k in got if _gf2_diff(got[k], GOLDEN_F2[k])]
    assert not bad, "golden answers changed:\n" + "\n".join(bad)


GOLDEN_F2 = json.loads("{" + r"""
"project_new": {"id": "<rich-project>", "created": "<time>", "format": "vertical", "voice_style": "plain", "crop": {"top": 5, "bottom": 5, "left": 0, "right": 0}, "trim": {"start": 0.0, "end": 0.0}, "times": [{"from": 0.0, "to": 0.5, "end": false}, {"from": 1.0, "to": 0.0, "end": true}], "name": "Gf2 Rich project", "topic": "golden things", "description": "A project with everything", "folder": "Gf2 Folder/Sub", "site": "kling", "source_url": "https://example.com/src", "credit": "Gf2 credit", "clip_length": 6, "prompt_prefix": "cinematic, ", "prompt_suffix": ", 4k", "caption_template": "{title} #gf2", "color": "#33aa77", "crops": [{"id": "<id1>", "name": "Square 1:1", "shape": "square", "preset": "ig-post-square", "lock": false, "top": 2.0, "bottom": 2.0, "left": 0.0, "right": 0.0}, {"id": "gf2-wide", "name": "Gf2 wide", "shape": "custom", "preset": "", "lock": true, "top": 0.0, "bottom": 0.0, "left": 0.0, "right": 0.0, "width": 1000, "height": 500}, {"id": "<id2>", "name": "Tall 2:3", "shape": "pin", "preset": "", "lock": false, "top": 0.0, "bottom": 0.0, "left": 0.0, "right": 0.0}], "brand": {"mark": "<mark>", "x": 85, "y": 90, "size": 20, "opacity": 100}, "audio": {"mode": "music", "pool": ["<tune>"], "volume": 80, "fade_in": 0.5, "fade_out": 0.5, "loop": true}, "caption_site": "capcut-captions", "thumb_mode": "pool", "thumb_pool": ["<hero>", "<prop>"], "yt_title_template": "{title} | Gf2", "yt_description_template": "About {title}", "yt_tags": "gf2, golden", "yt_privacy": "unlisted", "yt_category": "22", "yt_made_for_kids": false, "yt_synthetic": true, "accounts": {"instagram": [], "youtube": []}, "language": "hinglish", "subtitles": true, "template": "story-card", "emotions": {"hopeful": {"speed": 1.04, "pitch": 1.0, "volume": 0.0, "reverb": 0.0, "pause": 0.3}}, "videos": [{"id": "<id3>", "name": "Gf2 Sky", "notes": "", "video": "<sky>", "created": "<time>"}], "voices": [{"name": "Narrator", "voice": "hf_alpha", "speed": 1.1, "default": true, "id": "<id4>"}, {"name": "Kid", "style": "expressive", "language": "hi", "id": "<id5>"}], "styles": {"Gf2 Tone": "<style>"}, "audios": ["<tune>", "<pop>"], "templates": ["story-card", "talking-character"], "yt_thumb": {"color": "#ffcc00", "place": "top", "auto": false}, "recropping": false, "videos_kept": 0},
"project_new_state": {"id": "<rich-project>", "created": "<time>", "format": "vertical", "voice_style": "plain", "crop": {"top": 5, "bottom": 5, "left": 0, "right": 0}, "trim": {"start": 0.0, "end": 0.0}, "times": [{"from": 0.0, "to": 0.5, "end": false}, {"from": 1.0, "to": 0.0, "end": true}], "name": "Gf2 Rich project", "topic": "golden things", "description": "A project with everything", "folder": "Gf2 Folder/Sub", "site": "kling", "source_url": "https://example.com/src", "credit": "Gf2 credit", "clip_length": 6, "prompt_prefix": "cinematic, ", "prompt_suffix": ", 4k", "caption_template": "{title} #gf2", "color": "#33aa77", "crops": [{"id": "<id1>", "name": "Square 1:1", "shape": "square", "preset": "ig-post-square", "lock": false, "top": 2.0, "bottom": 2.0, "left": 0.0, "right": 0.0}, {"id": "gf2-wide", "name": "Gf2 wide", "shape": "custom", "preset": "", "lock": true, "top": 0.0, "bottom": 0.0, "left": 0.0, "right": 0.0, "width": 1000, "height": 500}, {"id": "<id2>", "name": "Tall 2:3", "shape": "pin", "preset": "", "lock": false, "top": 0.0, "bottom": 0.0, "left": 0.0, "right": 0.0}], "brand": {"mark": "<mark>", "x": 85, "y": 90, "size": 20, "opacity": 100}, "audio": {"mode": "music", "pool": ["<tune>"], "volume": 80, "fade_in": 0.5, "fade_out": 0.5, "loop": true}, "caption_site": "capcut-captions", "thumb_mode": "pool", "thumb_pool": ["<hero>", "<prop>"], "yt_title_template": "{title} | Gf2", "yt_description_template": "About {title}", "yt_tags": "gf2, golden", "yt_privacy": "unlisted", "yt_category": "22", "yt_made_for_kids": false, "yt_synthetic": true, "accounts": {"instagram": [], "youtube": []}, "language": "hinglish", "subtitles": true, "template": "story-card", "emotions": {"hopeful": {"speed": 1.04, "pitch": 1.0, "volume": 0.0, "reverb": 0.0, "pause": 0.3}}, "videos": [{"id": "<id3>", "name": "Gf2 Sky", "notes": "", "video": "<sky>", "created": "<time>"}], "voices": [{"name": "Narrator", "voice": "hf_alpha", "speed": 1.1, "default": true, "id": "<id4>"}, {"name": "Kid", "style": "expressive", "language": "hi", "id": "<id5>"}], "styles": {"Gf2 Tone": "<style>"}, "audios": ["<tune>", "<pop>"], "templates": ["story-card", "talking-character"], "yt_thumb": {"color": "#ffcc00", "place": "top", "auto": false}},
"project_errors": [[400, {"error": "Names are at most 80 characters."}], [400, {"error": "Names are at most 80 characters."}], [400, {"error": "Names are at most 80 characters."}], [400, {"error": "Names are at most 80 characters."}], [400, {"error": "topic must be text (at most 5,000 characters)."}], [400, {"error": "topic must be text (at most 5,000 characters)."}], [400, {"error": "credit must be text (at most 5,000 characters)."}], [400, {"error": "credit must be text (at most 5,000 characters)."}], [400, {"error": "Unknown site 'nope-site'."}], [400, {"error": "Unknown site 'nope-site'."}], [400, {"error": "A project is made on a video generation or clipping site; caption, audio and image sites are used on the finished video."}], [400, {"error": "A project is made on a video generation or clipping site; caption, audio and image sites are used on the finished video."}], [400, {"error": "format must be 'vertical' or 'landscape'"}], [400, {"error": "format must be 'vertical' or 'landscape'"}], [400, {"error": "Crop: top must be a number"}], [400, {"error": "Crop: top must be a number"}], [400, {"error": "Crop: top must be 0 to 90 %"}], [400, {"error": "Crop: top must be 0 to 90 %"}], [400, {"error": "Crop: at least 10% of the picture must stay"}], [400, {"error": "Crop: at least 10% of the picture must stay"}], [400, {"error": "Watermark: there's no saved watermark 'nope'"}], [400, {"error": "Watermark: there's no saved watermark 'nope'"}], [400, {"error": "Watermark: opacity must be 0 to 100"}], [400, {"error": "Watermark: opacity must be 0 to 100"}], [400, {"error": "Sound: mode must be clips, music or mix"}], [400, {"error": "Sound: mode must be clips, music or mix"}], [400, {"error": "Sound: there's no audio 'nope' in Connections"}], [400, {"error": "Sound: there's no audio 'nope' in Connections"}], [400, {"error": "Timed marks: each mark needs an end at least 0.1 s after its start"}], [400, {"error": "Timed marks: each mark needs an end at least 0.1 s after its start"}], [400, {"error": "Timed marks: timed marks must be a list of at most 8"}], [400, {"error": "Timed marks: timed marks must be a list of at most 8"}], [400, {"error": "Trims are 0 to 15 seconds."}], [400, {"error": "Trims are 0 to 15 seconds."}], [400, {"error": "Trims are 0 to 15 seconds."}], [400, {"error": "Trims are 0 to 15 seconds."}], [400, {"error": "language must be en, hi or hinglish"}], [400, {"error": "language must be en, hi or hinglish"}], [400, {"error": "subtitles must be true or false"}], [400, {"error": "subtitles must be true or false"}], [400, {"error": "No template called “No such tpl” (Catalog → Templates)"}], [400, {"error": "No template called “No such tpl” (Catalog → Templates)"}], [400, {"error": "voice_style must be plain or expressive"}], [400, {"error": "voice_style must be plain or expressive"}], [400, {"error": "emotion names are lower-case words (at most 30 characters): 'Bad Name'"}], [400, {"error": "emotion names are lower-case words (at most 30 characters): 'Bad Name'"}], [400, {"error": "emotion 'x': speed is 0.5 to 2.0"}], [400, {"error": "emotion 'x': speed is 0.5 to 2.0"}], [400, {"error": "emotions must be {name: {speed, pitch, volume, reverb, pause}}"}], [400, {"error": "emotions must be {name: {speed, pitch, volume, reverb, pause}}"}], [400, {"error": "No template called “No such tpl”"}], [400, {"error": "No template called “No such tpl”"}], [400, {"error": "templates must be a list of template ids or names"}], [400, {"error": "templates must be a list of template ids or names"}], [400, {"error": "each voice needs a name of at most 40 characters"}], [400, {"error": "each voice needs a name of at most 40 characters"}], [400, {"error": "voices must be a list of at most 12 {name, model, voice, style, speed, language}"}], [400, {"error": "voices must be a list of at most 12 {name, model, voice, style, speed, language}"}], [400, {"error": "no creation style 'nope'"}], [400, {"error": "no creation style 'nope'"}], [400, {"error": "styles is {header: style id}"}], [400, {"error": "styles is {header: style id}"}], [400, {"error": "there's no audio 'nope' in Catalog → Audios"}], [400, {"error": "there's no audio 'nope' in Catalog → Audios"}], [400, {"error": "audios must be a list of at most 60 ids from Catalog → Audios"}], [400, {"error": "audios must be a list of at most 60 ids from Catalog → Audios"}], [400, {"error": "no video 'nope' in Catalog → Videos"}], [400, {"error": "no video 'nope' in Catalog → Videos"}], [400, {"error": "caption_site must be one of Connections → Captions, or \"none\" (no captions)."}], [400, {"error": "caption_site must be one of Connections → Captions, or \"none\" (no captions)."}], [400, {"error": "thumb_mode must be template, pool or none."}], [400, {"error": "thumb_mode must be template, pool or none."}], [400, {"error": "There's no picture 'nope' in Catalog → Images."}], [400, {"error": "There's no picture 'nope' in Catalog → Images."}], [400, {"error": "Custom size: width and height must be 64 to 4096 pixels."}], [400, {"error": "Custom size: width and height must be 64 to 4096 pixels."}], [400, {"error": "A crop version's shape must be one of classic, landscape, pin, portrait, square, vertical."}], [400, {"error": "A crop version's shape must be one of classic, landscape, pin, portrait, square, vertical."}], [400, {"error": "Bad preset."}], [400, {"error": "Bad preset."}], [400, {"error": "Crop version names are at most 40 characters."}], [400, {"error": "Crop version names are at most 40 characters."}], [400, {"error": "Tall 2:3: top must be 0 to 90 %"}], [400, {"error": "Tall 2:3: top must be 0 to 90 %"}], [400, {"error": "Sq: at least 10% of the picture must stay"}], [400, {"error": "Sq: at least 10% of the picture must stay"}], [400, {"error": "At most 4 extra crop versions."}], [400, {"error": "At most 4 extra crop versions."}], [400, {"error": "yt_privacy must be public, unlisted or private"}], [400, {"error": "yt_privacy must be public, unlisted or private"}], [400, {"error": "Unknown Instagram account: nope"}], [400, {"error": "Unknown Instagram account: nope"}], [400, {"error": "Unknown YouTube account: nope2"}], [400, {"error": "Unknown YouTube account: nope2"}], [400, {"error": "Names are at most 80 characters."}], [400, {"error": "Names are at most 80 characters."}], [400, {"error": "format must be 'vertical' or 'landscape'"}], [400, {"error": "format must be 'vertical' or 'landscape'"}], [400, {"error": "thumb_mode must be template, pool or none."}], [400, {"error": "thumb_mode must be template, pool or none."}], [400, {"error": "Trims are 0 to 15 seconds."}], [400, {"error": "Trims are 0 to 15 seconds."}], [400, {"error": "Pick a site."}]],
"project_edit": {"id": "<rich-project>", "created": "<time>", "format": "landscape", "voice_style": "expressive", "crop": {"top": 10, "bottom": 0, "left": 3, "right": 3}, "trim": {"start": 1, "end": 2}, "times": [{"from": 0.0, "to": 1.0, "end": false}, {"from": 2.0, "to": 0.0, "end": true}], "name": "Gf2 Rich project 2", "topic": "golden things", "description": "A project with everything", "folder": "Gf2 Other", "site": "kling", "source_url": "https://example.com/src", "credit": "Gf2 credit", "clip_length": 6, "prompt_prefix": "cinematic, ", "prompt_suffix": ", 4k", "caption_template": "{title} #gf2", "color": "#33aa77", "crops": [], "brand": {"off": true}, "audio": {"mode": "music", "pool": ["<tune>"], "volume": 80, "fade_in": 0.5, "fade_out": 0.5, "loop": true}, "caption_site": "capcut-captions", "thumb_mode": "none", "thumb_pool": ["<hero>", "<prop>"], "yt_title_template": "{title} | Gf2", "yt_description_template": "About {title}", "yt_tags": "gf2, golden", "yt_privacy": "unlisted", "yt_category": "22", "yt_made_for_kids": false, "yt_synthetic": true, "accounts": {"instagram": [], "youtube": []}, "language": "en", "subtitles": false, "template": "talking-character", "videos": [{"id": "<id1>", "name": "Gf2 Sky", "notes": "", "video": "<sky>", "created": "<time>"}], "templates": ["talking-character", "story-card"], "yt_thumb": {"color": "#000000", "place": "bottom", "auto": false}, "rr": {"audio": 1, "thumb": 1}, "recropping": false, "videos_kept": 1},
"project_edit_reel": {"id": "<frozen-reel>", "folder": "gf2-frozen--<hex>", "project": "<rich-project>", "title": "Gf2 frozen", "stage": "making", "created": "<time>", "final": "", "script": "", "audio_pick": "<tune>", "thumb_pick": "<hero>", "frozen": {"format": {"v": "vertical"}, "crop": {"v": {"top": 5, "bottom": 5, "left": 0, "right": 0}}, "crops": {"v": [{"id": "<id1>", "name": "Square 1:1", "shape": "square", "preset": "ig-post-square", "lock": false, "top": 2.0, "bottom": 2.0, "left": 0.0, "right": 0.0}, {"id": "gf2-wide", "name": "Gf2 wide", "shape": "custom", "preset": "", "lock": true, "top": 0.0, "bottom": 0.0, "left": 0.0, "right": 0.0, "width": 1000, "height": 500}, {"id": "<id2>", "name": "Tall 2:3", "shape": "pin", "preset": "", "lock": false, "top": 0.0, "bottom": 0.0, "left": 0.0, "right": 0.0}]}, "brand": {"v": {"mark": "<mark>", "x": 85, "y": 90, "size": 20, "opacity": 100}}, "trim": {"v": {"start": 0.0, "end": 0.0}}, "times": {"v": [{"from": 0.0, "to": 0.5, "end": false}, {"from": 1.0, "to": 0.0, "end": true}]}, "thumb_mode": {"v": "pool"}, "yt_thumb": {"v": {"color": "#ffcc00", "place": "top", "auto": false}}, "templates": {"v": ["story-card", "talking-character"]}, "language": {"v": "hinglish"}, "subtitles": {"v": true}, "template": {"v": "story-card"}}, "phase": "in progress", "kind": "generation", "project_id": "<rich-project>", "gen_due": [], "format": "vertical", "clips": [{"id": "<id3>", "prompt": "one", "status": "new", "original": "", "error": "", "name": "Clip 1", "maker_effective": "site", "camera_effective": "", "template_effective": "story-card", "sound_effective": "soft-devotional", "template_check": ["needs 1 character, has 0", "needs a place"], "full_prompt": "cinematic, one, 4k", "file": "", "original_file": ""}, {"id": "<id4>", "prompt": "two", "status": "new", "original": "", "error": "", "name": "Clip 2", "maker_effective": "site", "camera_effective": "", "template_effective": "story-card", "sound_effective": "soft-devotional", "template_check": ["needs 1 character, has 0", "needs a place"], "full_prompt": "cinematic, two, 4k", "file": "", "original_file": ""}], "final_file": "", "audio_effective": {"clip_volume": 100.0, "tracks": [{"id": "<tune>", "volume": 80.0, "start": 0.0, "offset": 0.0, "loop": true, "fade_in": 0.5, "fade_out": 0.5}], "from_project": true}, "captions_off": false, "setup": {"language": "hinglish", "voice": "", "subtitles": true, "template": "story-card", "music_mood": "", "maker": "site", "camera": "", "voice_style": "expressive", "voice_model": "", "voice_volume": 100.0, "loudness": "off"}, "final_versions": [], "versions_missing": [], "downloads_folder": "downloads/kling/gf2-frozen--<hex>", "publish": {"instagram": {}, "youtube": {}}, "youtube_kind": "short"},
"project_edit_trim_only": {"id": "<rich-project>", "created": "<time>", "format": "landscape", "voice_style": "expressive", "crop": {"top": 10, "bottom": 0, "left": 3, "right": 3}, "trim": {"start": 2, "end": 3}, "times": [{"from": 0.0, "to": 2.0, "end": false}, {"from": 3.0, "to": 0.0, "end": true}], "name": "Gf2 Rich project 2", "topic": "golden things", "description": "A project with everything", "folder": "Gf2 Other", "site": "kling", "source_url": "https://example.com/src", "credit": "Gf2 credit", "clip_length": 6, "prompt_prefix": "cinematic, ", "prompt_suffix": ", 4k", "caption_template": "{title} #gf2", "color": "#33aa77", "crops": [], "brand": {"off": true}, "audio": {"mode": "music", "pool": ["<tune>"], "volume": 80, "fade_in": 0.5, "fade_out": 0.5, "loop": true}, "caption_site": "capcut-captions", "thumb_mode": "template", "thumb_pool": ["<hero>", "<prop>"], "yt_title_template": "{title} | Gf2", "yt_description_template": "About {title}", "yt_tags": "gf2, golden", "yt_privacy": "unlisted", "yt_category": "22", "yt_made_for_kids": false, "yt_synthetic": true, "accounts": {"instagram": [], "youtube": []}, "language": "en", "subtitles": false, "template": "talking-character", "videos": [{"id": "<id1>", "name": "Gf2 Sky", "notes": "", "video": "<sky>", "created": "<time>"}], "templates": ["talking-character", "story-card"], "yt_thumb": {"color": "#000000", "place": "bottom", "auto": true}, "rr": {"audio": 1, "thumb": 1}, "recropping": false, "videos_kept": 0},
"project_edit_noop": {"id": "<rich-project>", "created": "<time>", "format": "landscape", "voice_style": "expressive", "crop": {"top": 10, "bottom": 0, "left": 3, "right": 3}, "trim": {"start": 2, "end": 3}, "times": [{"from": 0.0, "to": 2.0, "end": false}, {"from": 3.0, "to": 0.0, "end": true}], "name": "Gf2 Rich project 2", "topic": "golden things", "description": "A project with everything", "folder": "Gf2 Other", "site": "kling", "source_url": "https://example.com/src", "credit": "Gf2 credit", "clip_length": 6, "prompt_prefix": "cinematic, ", "prompt_suffix": ", 4k", "caption_template": "{title} #gf2", "color": "#33aa77", "crops": [], "brand": {"off": true}, "audio": {"mode": "music", "pool": ["<tune>"], "volume": 80, "fade_in": 0.5, "fade_out": 0.5, "loop": true}, "caption_site": "capcut-captions", "thumb_mode": "template", "thumb_pool": ["<hero>", "<prop>"], "yt_title_template": "{title} | Gf2", "yt_description_template": "About {title}", "yt_tags": "gf2, golden", "yt_privacy": "unlisted", "yt_category": "22", "yt_made_for_kids": false, "yt_synthetic": true, "accounts": {"instagram": [], "youtube": []}, "language": "en", "subtitles": false, "template": "talking-character", "videos": [{"id": "<id1>", "name": "Gf2 Sky", "notes": "", "video": "<sky>", "created": "<time>"}], "templates": ["talking-character", "story-card"], "yt_thumb": {"color": "#000000", "place": "bottom", "auto": true}, "rr": {"audio": 1, "thumb": 1}, "recropping": false, "videos_kept": 0},
"project_min": {"id": "<project_min>", "created": "<time>", "format": "landscape", "voice_style": "expressive", "crop": {"top": 0.0, "bottom": 5.0, "left": 0.0, "right": 0.0, "lock": false}, "trim": {"start": 0.0, "end": 0.0}, "times": [], "name": "Gf2 Min", "site": "kling", "recropping": false, "videos_kept": 0},
"project_zero_crop": {"id": "<project_zero_crop>", "created": "<time>", "format": "vertical", "voice_style": "expressive", "crop": {"top": 0.0, "bottom": 5.0, "left": 0.0, "right": 0.0, "lock": false}, "trim": {"start": 1, "end": 1}, "times": [{"from": 0.0, "to": 1.0, "end": false}, {"from": 1.0, "to": 0.0, "end": true}], "name": "Gf2 Zero", "site": "kling", "recropping": false, "videos_kept": 0},
"video_check": {"ok": true, "applied": false, "summary": {"settings": ["title", "script", "voice", "language", "subtitles", "template", "templates", "videos", "audio"], "images_added": 10, "images_updated": 0, "scenes_new": 4, "scenes_updated": 3, "scenes_kept": 0}, "issues": [{"id": "format", "where": "format", "problem": "It says it's “something-else”, not a Pixel Studios video (pixel-studios-video): it's read as one anyway.", "choices": [], "chosen": "ok"}, {"id": "version", "where": "version", "problem": "It was written for a newer version of the format (9): parts this studio doesn't know are left out.", "choices": [], "chosen": "ok"}, {"id": "unknown:wat", "where": "wat", "problem": "Not a part of a video, so it's left out (the format lists what a video has).", "choices": [], "chosen": "ok"}, {"id": "setup.colour", "where": "setup → colour", "problem": "Not a setting of a video (language, voice, subtitles, template, music_mood, maker, camera, voice_style, voice_model, voice_volume, loudness, sound): left out.", "choices": [], "chosen": "ok"}, {"id": "setup.template", "where": "setup → template", "problem": "No template called “Story crd” (Catalog → Templates).", "choices": [{"value": "use:story-card", "label": "Use “Story card”"}, {"value": "skip", "label": "Leave it out (the project's template)"}], "chosen": "use:story-card"}, {"id": "setup.sound", "where": "setup → sound", "problem": "sound must be a Sound block: left out.", "choices": [], "chosen": "ok"}, {"id": "setup.music_mood", "where": "setup → music_mood", "problem": "music_mood must be text: left out.", "choices": [], "chosen": "ok"}, {"id": "templates[2]", "where": "templates → Storry card", "problem": "No template called “Storry card”.", "choices": [{"value": "use:story-card", "label": "Use “Story card”"}, {"value": "skip", "label": "Leave it out"}], "chosen": "use:story-card"}, {"id": "templates[3]", "where": "templates → Zzqx nothing", "problem": "No template called “Zzqx nothing”.", "choices": [{"value": "skip", "label": "Leave it out"}], "chosen": "skip"}, {"id": "videos[0].gen", "where": "videos → Gf2 Sky card", "problem": "Generate: pick what gets it (a video search): kept without it.", "choices": [], "chosen": "ok"}, {"id": "videos[2].video", "where": "videos → Gf2 Lost card", "problem": "No video called “No such clip” in Catalog → Videos: the card is kept without one (generate it, or link one later).", "choices": [], "chosen": "ok"}, {"id": "videos[5]", "where": "videos → No such clip", "problem": "No video called “No such clip” in Catalog → Videos (add it there first): left out.", "choices": [], "chosen": "ok"}, {"id": "captions", "where": "captions", "problem": "captions must be \"none\", \"site\" or null: left out.", "choices": [], "chosen": "ok"}, {"id": "crop", "where": "crop", "problem": "Crop: top must be 0 to 90 %: left out (the project's crop).", "choices": [], "chosen": "ok"}, {"id": "brand", "where": "brand", "problem": "Watermark: there's no saved watermark 'nope': left out (the project's watermark).", "choices": [], "chosen": "ok"}, {"id": "background_music", "where": "background music", "problem": "There's no sound “Gf2 Tun” in your audio (Catalog → Audios).", "choices": [{"value": "<tune>", "label": "Use “Gf2 Tune”"}, {"value": "skip", "label": "Leave it out"}], "chosen": "skip"}, {"id": "audio.tracks[1]", "where": "audio → sound 2", "problem": "There's no sound “No such sound” in your audio (Catalog → Audios).", "choices": [{"value": "skip", "label": "Leave it out"}], "chosen": "skip"}, {"id": "audio.tracks.max", "where": "audio → tracks", "problem": "A video has at most 8 sounds: the ones after the 8th are left out.", "choices": [], "chosen": "ok"}, {"id": "images[1].kind", "where": "Ghost", "problem": "Its kind “ghost” isn't character, place or thing: it's a thing (change it in its card).", "choices": [], "chosen": "ok"}, {"id": "images[1].picture", "where": "Ghost", "problem": "There's no picture “Nothing like it” in your images (Catalog → Images).", "choices": [{"value": "none", "label": "Add it without a picture (pick or make one later)"}, {"value": "skip-item", "label": "Leave this image out"}], "chosen": "none"}, {"id": "images[2].picture", "where": "Twins", "problem": "Several of your images are called “Gf2 Twin”: the first is used unless you pick another.", "choices": [{"value": "<twin1>", "label": "Use “Gf2 Twin”"}, {"value": "<twin2>", "label": "Use “Gf2 Twin”"}, {"value": "none", "label": "Add it without a picture (pick or make one later)"}, {"value": "skip-item", "label": "Leave this image out"}], "chosen": "<twin1>"}, {"id": "images[3].picture", "where": "Skip me", "problem": "There's no picture “Zzqx nothing” in your images (Catalog → Images).", "choices": [{"value": "none", "label": "Add it without a picture (pick or make one later)"}, {"value": "skip-item", "label": "Leave this image out"}], "chosen": "none"}, {"id": "images[5]", "where": "images[5]", "problem": "An image must be {name, kind, notes, picture} (or just a name): left out.", "choices": [], "chosen": "ok"}, {"id": "images[6]", "where": "images[6]", "problem": "An image needs a name: left out.", "choices": [], "chosen": "ok"}, {"id": "images[7].name", "where": "images[7] → LLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLL", "problem": "Names are at most 60 characters: cut to 60.", "choices": [], "chosen": "ok"}, {"id": "images[7].notes", "where": "LLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLL", "problem": "Its notes are over 1,000 characters: cut to 1,000.", "choices": [], "chosen": "ok"}, {"id": "images[9].gen", "where": "Bad gen", "problem": "Generate: pick what gets it (a picture search or a picture model on this Mac): kept without it.", "choices": [], "chosen": "ok"}, {"id": "scenes[0].sparkle", "where": "scene 1 → sparkle", "problem": "Not a part of a scene, so it's left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[0].name", "where": "scene 1", "problem": "A scene's name is at most 60 characters: cut to 60.", "choices": [], "chosen": "ok"}, {"id": "scenes[0].description", "where": "scene 1 → description", "problem": "description must be text: left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[0].length", "where": "scene 1 → length", "problem": "length must be 0.5 to 600 seconds: left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[0].intensity", "where": "scene 1 → intensity", "problem": "intensity is 0 to 1: left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[0].template", "where": "scene 1 → template", "problem": "No template called “Talkng character”.", "choices": [{"value": "use:talking-character", "label": "Use “Talking character”"}, {"value": "skip", "label": "Leave it out (the video's template)"}], "chosen": "use:talking-character"}, {"id": "scenes[0].overrides.nope-slot", "where": "scene 1 → nope-slot", "problem": "overrides: no slot nope-slot (slots: [layout, background, character, things, big_text, captions, camera, transition, sound]): left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[0].template_settings", "where": "scene 1 → template_settings", "problem": "template_settings: no slot zz: left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[0].image_refs[1]", "where": "scene 1 → Stranger", "problem": "“Stranger” isn't one of this video's or project's images.", "choices": [{"value": "add", "label": "Add it as a new character (no picture yet)"}, {"value": "skip", "label": "Leave it out"}], "chosen": "add"}, {"id": "scenes[0].edit", "where": "scene 1 → edit", "problem": "Its trim: the end must be at least 0.3 s after the start: left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[0].crop", "where": "scene 1 → crop", "problem": "Crop: crop must be an object: left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[0].brand", "where": "scene 1 → brand", "problem": "Watermark: there's no saved watermark 'nope': left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[0].cast", "where": "scene 1 → cast", "problem": "Its cast: cast.characters is a list of 0 to 20: left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[0].sfx[1].audio", "where": "scene 1 → sfx → No such fx", "problem": "There's no sound “No such fx” in your audio (Catalog → Audios).", "choices": [{"value": "skip", "label": "Leave it out"}], "chosen": "skip"}, {"id": "scenes[1].id", "where": "scene 2", "problem": "No scene “c-nothere” in this video: it's put in the next scene in order (or added).", "choices": [], "chosen": "ok"}, {"id": "scenes[1].prompt", "where": "scene 2 → prompt", "problem": "Over 2000 characters: cut to 2000.", "choices": [], "chosen": "ok"}, {"id": "scenes[1].images.sparkles", "where": "scene 2 → images → sparkles", "problem": "Not a part of a scene's images (place, characters, things, thing_sizes, morphs, layers, variants): left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[1].images.layers", "where": "scene 2 → layers", "problem": "Layers: layers: no picture 'sky' (characters.<n>, things.<n>, text or captions): left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[1].images.morphs", "where": "scene 2 → morphs", "problem": "Morphs: morphs → place → blur must be 0 to 20: left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[1].images.things[0].own", "where": "scene 2 → Gf2 Prop", "problem": "“Gf2 Prop” is one of your images (Catalog → Images), not this video's or its project's: a scene only shows the video's and project's own images.", "choices": [{"value": "add", "label": "Add it to this video's images"}, {"value": "skip", "label": "Leave it out of this scene"}], "chosen": "add"}, {"id": "scenes[1].images.things[1]", "where": "scene 2 → Gf2 Twin", "problem": "Several of your images are called “Gf2 Twin”: the first is used unless you pick another.", "choices": [{"value": "<twin1>", "label": "Use “Gf2 Twin”"}, {"value": "<twin2>", "label": "Use “Gf2 Twin”"}, {"value": "skip", "label": "Leave it out"}], "chosen": "<twin1>"}, {"id": "scenes[1].images.things[2]", "where": "scene 2 → Missing pic", "problem": "There's no picture “Missing pic” in your images (Catalog → Images).", "choices": [{"value": "skip", "label": "Leave it out"}], "chosen": "skip"}, {"id": "scenes[1].images.things.max", "where": "scene 2 → things", "problem": "A scene has at most 30 things: the ones after are left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[1].images.thing_sizes", "where": "scene 2 → thing_sizes", "problem": "Thing sizes are 50 to 200 (%), at most 30: changed to fit.", "choices": [], "chosen": "ok"}, {"id": "scenes[1].sfx", "where": "scene 2 → sfx", "problem": "sfx must be a list of {audio, when, offset?, volume?}: left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[2].lines", "where": "scene 3 → lines", "problem": "lines must be a list of at most 60 {text, emotion?, intensity?, speed?, pause_after?}: left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[2].overrides", "where": "scene 3 → overrides", "problem": "overrides must be {slot: block}: left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[2].bg.video", "where": "scene 3 → bg → video", "problem": "No video called “No such clip” in Catalog → Videos: the background stays a picture.", "choices": [], "chosen": "ok"}, {"id": "scenes[2].voice_pick", "where": "scene 3 → voice_pick", "problem": "Neither the video nor its project has a voice called “Nobody” (the video's Setup → Voice, or the project's page → Default settings → Voice): it speaks with the default voice.", "choices": [], "chosen": "ok"}, {"id": "scenes[3].pictures", "where": "scene 4 → pictures", "problem": "Not a part of a scene, so it's left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[3].images", "where": "scene 4 → images", "problem": "images must be {place, characters, things, thing_sizes}: left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[3].bg", "where": "scene 4 → bg", "problem": "bg must be {video, start, motion}: left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[6]", "where": "scene 7", "problem": "A scene must be an object (or the idea as text): left out.", "choices": [], "chosen": "ok"}]},
"video_check_choices": {"ok": true, "applied": false, "summary": {"settings": ["title", "script", "voice", "language", "subtitles", "templates", "videos", "background music", "audio"], "images_added": 10, "images_updated": 0, "scenes_new": 4, "scenes_updated": 3, "scenes_kept": 0}, "issues": [{"id": "format", "where": "format", "problem": "It says it's “something-else”, not a Pixel Studios video (pixel-studios-video): it's read as one anyway.", "choices": [], "chosen": "ok"}, {"id": "version", "where": "version", "problem": "It was written for a newer version of the format (9): parts this studio doesn't know are left out.", "choices": [], "chosen": "ok"}, {"id": "unknown:wat", "where": "wat", "problem": "Not a part of a video, so it's left out (the format lists what a video has).", "choices": [], "chosen": "ok"}, {"id": "setup.colour", "where": "setup → colour", "problem": "Not a setting of a video (language, voice, subtitles, template, music_mood, maker, camera, voice_style, voice_model, voice_volume, loudness, sound): left out.", "choices": [], "chosen": "ok"}, {"id": "setup.template", "where": "setup → template", "problem": "No template called “Story crd” (Catalog → Templates).", "choices": [{"value": "use:story-card", "label": "Use “Story card”"}, {"value": "skip", "label": "Leave it out (the project's template)"}], "chosen": "skip"}, {"id": "setup.sound", "where": "setup → sound", "problem": "sound must be a Sound block: left out.", "choices": [], "chosen": "ok"}, {"id": "setup.music_mood", "where": "setup → music_mood", "problem": "music_mood must be text: left out.", "choices": [], "chosen": "ok"}, {"id": "templates[2]", "where": "templates → Storry card", "problem": "No template called “Storry card”.", "choices": [{"value": "use:story-card", "label": "Use “Story card”"}, {"value": "skip", "label": "Leave it out"}], "chosen": "skip"}, {"id": "templates[3]", "where": "templates → Zzqx nothing", "problem": "No template called “Zzqx nothing”.", "choices": [{"value": "skip", "label": "Leave it out"}], "chosen": "skip"}, {"id": "videos[0].gen", "where": "videos → Gf2 Sky card", "problem": "Generate: pick what gets it (a video search): kept without it.", "choices": [], "chosen": "ok"}, {"id": "videos[2].video", "where": "videos → Gf2 Lost card", "problem": "No video called “No such clip” in Catalog → Videos: the card is kept without one (generate it, or link one later).", "choices": [], "chosen": "ok"}, {"id": "videos[5]", "where": "videos → No such clip", "problem": "No video called “No such clip” in Catalog → Videos (add it there first): left out.", "choices": [], "chosen": "ok"}, {"id": "captions", "where": "captions", "problem": "captions must be \"none\", \"site\" or null: left out.", "choices": [], "chosen": "ok"}, {"id": "crop", "where": "crop", "problem": "Crop: top must be 0 to 90 %: left out (the project's crop).", "choices": [], "chosen": "ok"}, {"id": "brand", "where": "brand", "problem": "Watermark: there's no saved watermark 'nope': left out (the project's watermark).", "choices": [], "chosen": "ok"}, {"id": "background_music", "where": "background music", "problem": "There's no sound “Gf2 Tun” in your audio (Catalog → Audios).", "choices": [{"value": "<tune>", "label": "Use “Gf2 Tune”"}, {"value": "skip", "label": "Leave it out"}], "chosen": "<tune>"}, {"id": "audio.tracks[1]", "where": "audio → sound 2", "problem": "There's no sound “No such sound” in your audio (Catalog → Audios).", "choices": [{"value": "skip", "label": "Leave it out"}], "chosen": "skip"}, {"id": "audio.tracks.max", "where": "audio → tracks", "problem": "A video has at most 8 sounds: the ones after the 8th are left out.", "choices": [], "chosen": "ok"}, {"id": "images[1].kind", "where": "Ghost", "problem": "Its kind “ghost” isn't character, place or thing: it's a thing (change it in its card).", "choices": [], "chosen": "ok"}, {"id": "images[1].picture", "where": "Ghost", "problem": "There's no picture “Nothing like it” in your images (Catalog → Images).", "choices": [{"value": "none", "label": "Add it without a picture (pick or make one later)"}, {"value": "skip-item", "label": "Leave this image out"}], "chosen": "skip-item"}, {"id": "images[2].picture", "where": "Twins", "problem": "Several of your images are called “Gf2 Twin”: the first is used unless you pick another.", "choices": [{"value": "<twin1>", "label": "Use “Gf2 Twin”"}, {"value": "<twin2>", "label": "Use “Gf2 Twin”"}, {"value": "none", "label": "Add it without a picture (pick or make one later)"}, {"value": "skip-item", "label": "Leave this image out"}], "chosen": "<twin2>"}, {"id": "images[3].picture", "where": "Skip me", "problem": "There's no picture “Zzqx nothing” in your images (Catalog → Images).", "choices": [{"value": "none", "label": "Add it without a picture (pick or make one later)"}, {"value": "skip-item", "label": "Leave this image out"}], "chosen": "none"}, {"id": "images[5]", "where": "images[5]", "problem": "An image must be {name, kind, notes, picture} (or just a name): left out.", "choices": [], "chosen": "ok"}, {"id": "images[6]", "where": "images[6]", "problem": "An image needs a name: left out.", "choices": [], "chosen": "ok"}, {"id": "images[7].name", "where": "images[7] → LLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLL", "problem": "Names are at most 60 characters: cut to 60.", "choices": [], "chosen": "ok"}, {"id": "images[7].notes", "where": "LLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLL", "problem": "Its notes are over 1,000 characters: cut to 1,000.", "choices": [], "chosen": "ok"}, {"id": "images[9].gen", "where": "Bad gen", "problem": "Generate: pick what gets it (a picture search or a picture model on this Mac): kept without it.", "choices": [], "chosen": "ok"}, {"id": "scenes[0].sparkle", "where": "scene 1 → sparkle", "problem": "Not a part of a scene, so it's left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[0].name", "where": "scene 1", "problem": "A scene's name is at most 60 characters: cut to 60.", "choices": [], "chosen": "ok"}, {"id": "scenes[0].description", "where": "scene 1 → description", "problem": "description must be text: left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[0].length", "where": "scene 1 → length", "problem": "length must be 0.5 to 600 seconds: left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[0].intensity", "where": "scene 1 → intensity", "problem": "intensity is 0 to 1: left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[0].template", "where": "scene 1 → template", "problem": "No template called “Talkng character”.", "choices": [{"value": "use:talking-character", "label": "Use “Talking character”"}, {"value": "skip", "label": "Leave it out (the video's template)"}], "chosen": "skip"}, {"id": "scenes[0].overrides.nope-slot", "where": "scene 1 → nope-slot", "problem": "overrides: no slot nope-slot (slots: [layout, background, character, things, big_text, captions, camera, transition, sound]): left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[0].template_settings", "where": "scene 1 → template_settings", "problem": "template_settings: no slot zz: left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[0].image_refs[1]", "where": "scene 1 → Stranger", "problem": "“Stranger” isn't one of this video's or project's images.", "choices": [{"value": "add", "label": "Add it as a new character (no picture yet)"}, {"value": "skip", "label": "Leave it out"}], "chosen": "skip"}, {"id": "scenes[0].edit", "where": "scene 1 → edit", "problem": "Its trim: the end must be at least 0.3 s after the start: left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[0].crop", "where": "scene 1 → crop", "problem": "Crop: crop must be an object: left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[0].brand", "where": "scene 1 → brand", "problem": "Watermark: there's no saved watermark 'nope': left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[0].cast", "where": "scene 1 → cast", "problem": "Its cast: cast.characters is a list of 0 to 20: left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[0].sfx[1].audio", "where": "scene 1 → sfx → No such fx", "problem": "There's no sound “No such fx” in your audio (Catalog → Audios).", "choices": [{"value": "skip", "label": "Leave it out"}], "chosen": "skip"}, {"id": "scenes[1].id", "where": "scene 2", "problem": "No scene “c-nothere” in this video: it's put in the next scene in order (or added).", "choices": [], "chosen": "ok"}, {"id": "scenes[1].prompt", "where": "scene 2 → prompt", "problem": "Over 2000 characters: cut to 2000.", "choices": [], "chosen": "ok"}, {"id": "scenes[1].images.sparkles", "where": "scene 2 → images → sparkles", "problem": "Not a part of a scene's images (place, characters, things, thing_sizes, morphs, layers, variants): left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[1].images.layers", "where": "scene 2 → layers", "problem": "Layers: layers: no picture 'sky' (characters.<n>, things.<n>, text or captions): left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[1].images.morphs", "where": "scene 2 → morphs", "problem": "Morphs: morphs → place → blur must be 0 to 20: left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[1].images.things[0].own", "where": "scene 2 → Gf2 Prop", "problem": "“Gf2 Prop” is one of your images (Catalog → Images), not this video's or its project's: a scene only shows the video's and project's own images.", "choices": [{"value": "add", "label": "Add it to this video's images"}, {"value": "skip", "label": "Leave it out of this scene"}], "chosen": "add"}, {"id": "scenes[1].images.things[1]", "where": "scene 2 → Gf2 Twin", "problem": "Several of your images are called “Gf2 Twin”: the first is used unless you pick another.", "choices": [{"value": "<twin1>", "label": "Use “Gf2 Twin”"}, {"value": "<twin2>", "label": "Use “Gf2 Twin”"}, {"value": "skip", "label": "Leave it out"}], "chosen": "<twin1>"}, {"id": "scenes[1].images.things[1].own", "where": "scene 2 → Gf2 Twin", "problem": "“Gf2 Twin” is one of your images (Catalog → Images), not this video's or its project's: a scene only shows the video's and project's own images.", "choices": [{"value": "add", "label": "Add it to this video's images"}, {"value": "skip", "label": "Leave it out of this scene"}], "chosen": "add"}, {"id": "scenes[1].images.things[2]", "where": "scene 2 → Missing pic", "problem": "There's no picture “Missing pic” in your images (Catalog → Images).", "choices": [{"value": "skip", "label": "Leave it out"}], "chosen": "skip"}, {"id": "scenes[1].images.things.max", "where": "scene 2 → things", "problem": "A scene has at most 30 things: the ones after are left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[1].images.thing_sizes", "where": "scene 2 → thing_sizes", "problem": "Thing sizes are 50 to 200 (%), at most 30: changed to fit.", "choices": [], "chosen": "ok"}, {"id": "scenes[1].sfx", "where": "scene 2 → sfx", "problem": "sfx must be a list of {audio, when, offset?, volume?}: left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[2].lines", "where": "scene 3 → lines", "problem": "lines must be a list of at most 60 {text, emotion?, intensity?, speed?, pause_after?}: left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[2].overrides", "where": "scene 3 → overrides", "problem": "overrides must be {slot: block}: left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[2].bg.video", "where": "scene 3 → bg → video", "problem": "No video called “No such clip” in Catalog → Videos: the background stays a picture.", "choices": [], "chosen": "ok"}, {"id": "scenes[2].voice_pick", "where": "scene 3 → voice_pick", "problem": "Neither the video nor its project has a voice called “Nobody” (the video's Setup → Voice, or the project's page → Default settings → Voice): it speaks with the default voice.", "choices": [], "chosen": "ok"}, {"id": "scenes[3].pictures", "where": "scene 4 → pictures", "problem": "Not a part of a scene, so it's left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[3].images", "where": "scene 4 → images", "problem": "images must be {place, characters, things, thing_sizes}: left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[3].bg", "where": "scene 4 → bg", "problem": "bg must be {video, start, motion}: left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[6]", "where": "scene 7", "problem": "A scene must be an object (or the idea as text): left out.", "choices": [], "chosen": "ok"}]},
"video_check_append": {"ok": true, "applied": false, "summary": {"settings": ["title", "script", "voice", "language", "subtitles", "template", "templates", "videos", "audio"], "images_added": 10, "images_updated": 0, "scenes_new": 7, "scenes_updated": 0, "scenes_removed": 0}, "issues": [{"id": "format", "where": "format", "problem": "It says it's “something-else”, not a Pixel Studios video (pixel-studios-video): it's read as one anyway.", "choices": [], "chosen": "ok"}, {"id": "version", "where": "version", "problem": "It was written for a newer version of the format (9): parts this studio doesn't know are left out.", "choices": [], "chosen": "ok"}, {"id": "unknown:wat", "where": "wat", "problem": "Not a part of a video, so it's left out (the format lists what a video has).", "choices": [], "chosen": "ok"}, {"id": "setup.colour", "where": "setup → colour", "problem": "Not a setting of a video (language, voice, subtitles, template, music_mood, maker, camera, voice_style, voice_model, voice_volume, loudness, sound): left out.", "choices": [], "chosen": "ok"}, {"id": "setup.template", "where": "setup → template", "problem": "No template called “Story crd” (Catalog → Templates).", "choices": [{"value": "use:story-card", "label": "Use “Story card”"}, {"value": "skip", "label": "Leave it out (the project's template)"}], "chosen": "use:story-card"}, {"id": "setup.sound", "where": "setup → sound", "problem": "sound must be a Sound block: left out.", "choices": [], "chosen": "ok"}, {"id": "setup.music_mood", "where": "setup → music_mood", "problem": "music_mood must be text: left out.", "choices": [], "chosen": "ok"}, {"id": "templates[2]", "where": "templates → Storry card", "problem": "No template called “Storry card”.", "choices": [{"value": "use:story-card", "label": "Use “Story card”"}, {"value": "skip", "label": "Leave it out"}], "chosen": "use:story-card"}, {"id": "templates[3]", "where": "templates → Zzqx nothing", "problem": "No template called “Zzqx nothing”.", "choices": [{"value": "skip", "label": "Leave it out"}], "chosen": "skip"}, {"id": "videos[0].gen", "where": "videos → Gf2 Sky card", "problem": "Generate: pick what gets it (a video search): kept without it.", "choices": [], "chosen": "ok"}, {"id": "videos[2].video", "where": "videos → Gf2 Lost card", "problem": "No video called “No such clip” in Catalog → Videos: the card is kept without one (generate it, or link one later).", "choices": [], "chosen": "ok"}, {"id": "videos[5]", "where": "videos → No such clip", "problem": "No video called “No such clip” in Catalog → Videos (add it there first): left out.", "choices": [], "chosen": "ok"}, {"id": "captions", "where": "captions", "problem": "captions must be \"none\", \"site\" or null: left out.", "choices": [], "chosen": "ok"}, {"id": "crop", "where": "crop", "problem": "Crop: top must be 0 to 90 %: left out (the project's crop).", "choices": [], "chosen": "ok"}, {"id": "brand", "where": "brand", "problem": "Watermark: there's no saved watermark 'nope': left out (the project's watermark).", "choices": [], "chosen": "ok"}, {"id": "background_music", "where": "background music", "problem": "There's no sound “Gf2 Tun” in your audio (Catalog → Audios).", "choices": [{"value": "<tune>", "label": "Use “Gf2 Tune”"}, {"value": "skip", "label": "Leave it out"}], "chosen": "skip"}, {"id": "audio.tracks[1]", "where": "audio → sound 2", "problem": "There's no sound “No such sound” in your audio (Catalog → Audios).", "choices": [{"value": "skip", "label": "Leave it out"}], "chosen": "skip"}, {"id": "audio.tracks.max", "where": "audio → tracks", "problem": "A video has at most 8 sounds: the ones after the 8th are left out.", "choices": [], "chosen": "ok"}, {"id": "images[1].kind", "where": "Ghost", "problem": "Its kind “ghost” isn't character, place or thing: it's a thing (change it in its card).", "choices": [], "chosen": "ok"}, {"id": "images[1].picture", "where": "Ghost", "problem": "There's no picture “Nothing like it” in your images (Catalog → Images).", "choices": [{"value": "none", "label": "Add it without a picture (pick or make one later)"}, {"value": "skip-item", "label": "Leave this image out"}], "chosen": "none"}, {"id": "images[2].picture", "where": "Twins", "problem": "Several of your images are called “Gf2 Twin”: the first is used unless you pick another.", "choices": [{"value": "<twin1>", "label": "Use “Gf2 Twin”"}, {"value": "<twin2>", "label": "Use “Gf2 Twin”"}, {"value": "none", "label": "Add it without a picture (pick or make one later)"}, {"value": "skip-item", "label": "Leave this image out"}], "chosen": "<twin1>"}, {"id": "images[3].picture", "where": "Skip me", "problem": "There's no picture “Zzqx nothing” in your images (Catalog → Images).", "choices": [{"value": "none", "label": "Add it without a picture (pick or make one later)"}, {"value": "skip-item", "label": "Leave this image out"}], "chosen": "none"}, {"id": "images[5]", "where": "images[5]", "problem": "An image must be {name, kind, notes, picture} (or just a name): left out.", "choices": [], "chosen": "ok"}, {"id": "images[6]", "where": "images[6]", "problem": "An image needs a name: left out.", "choices": [], "chosen": "ok"}, {"id": "images[7].name", "where": "images[7] → LLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLL", "problem": "Names are at most 60 characters: cut to 60.", "choices": [], "chosen": "ok"}, {"id": "images[7].notes", "where": "LLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLL", "problem": "Its notes are over 1,000 characters: cut to 1,000.", "choices": [], "chosen": "ok"}, {"id": "images[9].gen", "where": "Bad gen", "problem": "Generate: pick what gets it (a picture search or a picture model on this Mac): kept without it.", "choices": [], "chosen": "ok"}, {"id": "scenes[0].sparkle", "where": "scene 1 → sparkle", "problem": "Not a part of a scene, so it's left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[0].name", "where": "scene 1", "problem": "A scene's name is at most 60 characters: cut to 60.", "choices": [], "chosen": "ok"}, {"id": "scenes[0].description", "where": "scene 1 → description", "problem": "description must be text: left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[0].length", "where": "scene 1 → length", "problem": "length must be 0.5 to 600 seconds: left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[0].intensity", "where": "scene 1 → intensity", "problem": "intensity is 0 to 1: left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[0].template", "where": "scene 1 → template", "problem": "No template called “Talkng character”.", "choices": [{"value": "use:talking-character", "label": "Use “Talking character”"}, {"value": "skip", "label": "Leave it out (the video's template)"}], "chosen": "use:talking-character"}, {"id": "scenes[0].overrides.nope-slot", "where": "scene 1 → nope-slot", "problem": "overrides: no slot nope-slot (slots: [layout, background, character, things, big_text, captions, camera, transition, sound]): left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[0].template_settings", "where": "scene 1 → template_settings", "problem": "template_settings: no slot zz: left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[0].image_refs[1]", "where": "scene 1 → Stranger", "problem": "“Stranger” isn't one of this video's or project's images.", "choices": [{"value": "add", "label": "Add it as a new character (no picture yet)"}, {"value": "skip", "label": "Leave it out"}], "chosen": "add"}, {"id": "scenes[0].edit", "where": "scene 1 → edit", "problem": "Its trim: the end must be at least 0.3 s after the start: left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[0].crop", "where": "scene 1 → crop", "problem": "Crop: crop must be an object: left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[0].brand", "where": "scene 1 → brand", "problem": "Watermark: there's no saved watermark 'nope': left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[0].cast", "where": "scene 1 → cast", "problem": "Its cast: cast.characters is a list of 0 to 20: left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[0].sfx[1].audio", "where": "scene 1 → sfx → No such fx", "problem": "There's no sound “No such fx” in your audio (Catalog → Audios).", "choices": [{"value": "skip", "label": "Leave it out"}], "chosen": "skip"}, {"id": "scenes[1].prompt", "where": "scene 2 → prompt", "problem": "Over 2000 characters: cut to 2000.", "choices": [], "chosen": "ok"}, {"id": "scenes[1].images.sparkles", "where": "scene 2 → images → sparkles", "problem": "Not a part of a scene's images (place, characters, things, thing_sizes, morphs, layers, variants): left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[1].images.layers", "where": "scene 2 → layers", "problem": "Layers: layers: no picture 'sky' (characters.<n>, things.<n>, text or captions): left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[1].images.morphs", "where": "scene 2 → morphs", "problem": "Morphs: morphs → place → blur must be 0 to 20: left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[1].images.things[0].own", "where": "scene 2 → Gf2 Prop", "problem": "“Gf2 Prop” is one of your images (Catalog → Images), not this video's or its project's: a scene only shows the video's and project's own images.", "choices": [{"value": "add", "label": "Add it to this video's images"}, {"value": "skip", "label": "Leave it out of this scene"}], "chosen": "add"}, {"id": "scenes[1].images.things[1]", "where": "scene 2 → Gf2 Twin", "problem": "Several of your images are called “Gf2 Twin”: the first is used unless you pick another.", "choices": [{"value": "<twin1>", "label": "Use “Gf2 Twin”"}, {"value": "<twin2>", "label": "Use “Gf2 Twin”"}, {"value": "skip", "label": "Leave it out"}], "chosen": "<twin1>"}, {"id": "scenes[1].images.things[2]", "where": "scene 2 → Missing pic", "problem": "There's no picture “Missing pic” in your images (Catalog → Images).", "choices": [{"value": "skip", "label": "Leave it out"}], "chosen": "skip"}, {"id": "scenes[1].images.things.max", "where": "scene 2 → things", "problem": "A scene has at most 30 things: the ones after are left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[1].images.thing_sizes", "where": "scene 2 → thing_sizes", "problem": "Thing sizes are 50 to 200 (%), at most 30: changed to fit.", "choices": [], "chosen": "ok"}, {"id": "scenes[1].sfx", "where": "scene 2 → sfx", "problem": "sfx must be a list of {audio, when, offset?, volume?}: left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[2].lines", "where": "scene 3 → lines", "problem": "lines must be a list of at most 60 {text, emotion?, intensity?, speed?, pause_after?}: left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[2].overrides", "where": "scene 3 → overrides", "problem": "overrides must be {slot: block}: left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[2].bg.video", "where": "scene 3 → bg → video", "problem": "No video called “No such clip” in Catalog → Videos: the background stays a picture.", "choices": [], "chosen": "ok"}, {"id": "scenes[2].voice_pick", "where": "scene 3 → voice_pick", "problem": "Neither the video nor its project has a voice called “Nobody” (the video's Setup → Voice, or the project's page → Default settings → Voice): it speaks with the default voice.", "choices": [], "chosen": "ok"}, {"id": "scenes[3].pictures", "where": "scene 4 → pictures", "problem": "Not a part of a scene, so it's left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[3].images", "where": "scene 4 → images", "problem": "images must be {place, characters, things, thing_sizes}: left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[3].bg", "where": "scene 4 → bg", "problem": "bg must be {video, start, motion}: left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[6]", "where": "scene 7", "problem": "A scene must be an object (or the idea as text): left out.", "choices": [], "chosen": "ok"}]},
"video_check_text": {"ok": true, "applied": false, "summary": {"settings": ["captions", "crop"]}, "issues": [{"id": "title", "where": "title", "problem": "The title must be text of 1 to 200 characters: the video keeps its own.", "choices": [], "chosen": "ok"}, {"id": "script", "where": "script", "problem": "The script must be text: left out.", "choices": [], "chosen": "ok"}, {"id": "setup", "where": "setup", "problem": "setup must be an object: left out.", "choices": [], "chosen": "ok"}, {"id": "templates", "where": "templates", "problem": "templates must be a list of template names: left out.", "choices": [], "chosen": "ok"}, {"id": "videos", "where": "videos", "problem": "videos must be a list of names from Catalog → Videos: left out.", "choices": [], "chosen": "ok"}, {"id": "background_music", "where": "background_music", "problem": "background_music must be {track, volume, fade_in, fade_out}: left out.", "choices": [], "chosen": "ok"}, {"id": "audio", "where": "audio", "problem": "audio must be {clip_volume, tracks}: left out.", "choices": [], "chosen": "ok"}, {"id": "images", "where": "images", "problem": "images must be a list of {name, kind, notes, picture}: left out.", "choices": [], "chosen": "ok"}, {"id": "scenes", "where": "scenes", "problem": "scenes must be a list: left out.", "choices": [], "chosen": "ok"}]},
"video_check_more": {"ok": true, "applied": false, "summary": {"settings": ["captions", "watermark", "background music", "audio"], "images_added": 0, "images_updated": 0, "scenes_new": 197, "scenes_updated": 3, "scenes_kept": 0}, "issues": [{"id": "title", "where": "title", "problem": "The title must be text of 1 to 200 characters: the video keeps its own.", "choices": [], "chosen": "ok"}, {"id": "script", "where": "script", "problem": "The script is over 100,000 characters: left out.", "choices": [], "chosen": "ok"}, {"id": "scenes.max", "where": "scenes", "problem": "A video has at most 200 scenes: 1 of this file's are left out.", "choices": [], "chosen": "ok"}]},
"video_check_errors": [[400, {"error": "That isn't JSON: Expected key at 1"}], [400, {"error": "doc must be a JSON object: a video (see the format: /video-format.json)"}], [400, {"error": "mode must be update or append"}], [400, {"error": "That's too long to be a video (over 2 MB)."}], [400, {"error": "doc must be a JSON object: a video (see the format: /video-format.json)"}]],
"video_apply": {"ok": true, "applied": true, "summary": {"settings": ["title", "script", "voice", "language", "subtitles", "template", "templates", "videos", "audio"], "images_added": 11, "images_updated": 0, "scenes_new": 4, "scenes_updated": 3, "scenes_kept": 0}, "issues": [{"id": "format", "where": "format", "problem": "It says it's “something-else”, not a Pixel Studios video (pixel-studios-video): it's read as one anyway.", "choices": [], "chosen": "ok"}, {"id": "version", "where": "version", "problem": "It was written for a newer version of the format (9): parts this studio doesn't know are left out.", "choices": [], "chosen": "ok"}, {"id": "unknown:wat", "where": "wat", "problem": "Not a part of a video, so it's left out (the format lists what a video has).", "choices": [], "chosen": "ok"}, {"id": "setup.colour", "where": "setup → colour", "problem": "Not a setting of a video (language, voice, subtitles, template, music_mood, maker, camera, voice_style, voice_model, voice_volume, loudness, sound): left out.", "choices": [], "chosen": "ok"}, {"id": "setup.template", "where": "setup → template", "problem": "No template called “Story crd” (Catalog → Templates).", "choices": [{"value": "use:story-card", "label": "Use “Story card”"}, {"value": "skip", "label": "Leave it out (the project's template)"}], "chosen": "use:story-card"}, {"id": "setup.sound", "where": "setup → sound", "problem": "sound must be a Sound block: left out.", "choices": [], "chosen": "ok"}, {"id": "setup.music_mood", "where": "setup → music_mood", "problem": "music_mood must be text: left out.", "choices": [], "chosen": "ok"}, {"id": "templates[2]", "where": "templates → Storry card", "problem": "No template called “Storry card”.", "choices": [{"value": "use:story-card", "label": "Use “Story card”"}, {"value": "skip", "label": "Leave it out"}], "chosen": "use:story-card"}, {"id": "templates[3]", "where": "templates → Zzqx nothing", "problem": "No template called “Zzqx nothing”.", "choices": [{"value": "skip", "label": "Leave it out"}], "chosen": "skip"}, {"id": "videos[0].gen", "where": "videos → Gf2 Sky card", "problem": "Generate: pick what gets it (a video search): kept without it.", "choices": [], "chosen": "ok"}, {"id": "videos[2].video", "where": "videos → Gf2 Lost card", "problem": "No video called “No such clip” in Catalog → Videos: the card is kept without one (generate it, or link one later).", "choices": [], "chosen": "ok"}, {"id": "videos[5]", "where": "videos → No such clip", "problem": "No video called “No such clip” in Catalog → Videos (add it there first): left out.", "choices": [], "chosen": "ok"}, {"id": "captions", "where": "captions", "problem": "captions must be \"none\", \"site\" or null: left out.", "choices": [], "chosen": "ok"}, {"id": "crop", "where": "crop", "problem": "Crop: top must be 0 to 90 %: left out (the project's crop).", "choices": [], "chosen": "ok"}, {"id": "brand", "where": "brand", "problem": "Watermark: there's no saved watermark 'nope': left out (the project's watermark).", "choices": [], "chosen": "ok"}, {"id": "background_music", "where": "background music", "problem": "There's no sound “Gf2 Tun” in your audio (Catalog → Audios).", "choices": [{"value": "<tune>", "label": "Use “Gf2 Tune”"}, {"value": "skip", "label": "Leave it out"}], "chosen": "skip"}, {"id": "audio.tracks[1]", "where": "audio → sound 2", "problem": "There's no sound “No such sound” in your audio (Catalog → Audios).", "choices": [{"value": "skip", "label": "Leave it out"}], "chosen": "skip"}, {"id": "audio.tracks.max", "where": "audio → tracks", "problem": "A video has at most 8 sounds: the ones after the 8th are left out.", "choices": [], "chosen": "ok"}, {"id": "images[1].kind", "where": "Ghost", "problem": "Its kind “ghost” isn't character, place or thing: it's a thing (change it in its card).", "choices": [], "chosen": "ok"}, {"id": "images[1].picture", "where": "Ghost", "problem": "There's no picture “Nothing like it” in your images (Catalog → Images).", "choices": [{"value": "none", "label": "Add it without a picture (pick or make one later)"}, {"value": "skip-item", "label": "Leave this image out"}], "chosen": "none"}, {"id": "images[2].picture", "where": "Twins", "problem": "Several of your images are called “Gf2 Twin”: the first is used unless you pick another.", "choices": [{"value": "<twin1>", "label": "Use “Gf2 Twin”"}, {"value": "<twin2>", "label": "Use “Gf2 Twin”"}, {"value": "none", "label": "Add it without a picture (pick or make one later)"}, {"value": "skip-item", "label": "Leave this image out"}], "chosen": "<twin2>"}, {"id": "images[3].picture", "where": "Skip me", "problem": "There's no picture “Zzqx nothing” in your images (Catalog → Images).", "choices": [{"value": "none", "label": "Add it without a picture (pick or make one later)"}, {"value": "skip-item", "label": "Leave this image out"}], "chosen": "none"}, {"id": "images[5]", "where": "images[5]", "problem": "An image must be {name, kind, notes, picture} (or just a name): left out.", "choices": [], "chosen": "ok"}, {"id": "images[6]", "where": "images[6]", "problem": "An image needs a name: left out.", "choices": [], "chosen": "ok"}, {"id": "images[7].name", "where": "images[7] → LLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLL", "problem": "Names are at most 60 characters: cut to 60.", "choices": [], "chosen": "ok"}, {"id": "images[7].notes", "where": "LLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLL", "problem": "Its notes are over 1,000 characters: cut to 1,000.", "choices": [], "chosen": "ok"}, {"id": "images[9].gen", "where": "Bad gen", "problem": "Generate: pick what gets it (a picture search or a picture model on this Mac): kept without it.", "choices": [], "chosen": "ok"}, {"id": "scenes[0].sparkle", "where": "scene 1 → sparkle", "problem": "Not a part of a scene, so it's left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[0].name", "where": "scene 1", "problem": "A scene's name is at most 60 characters: cut to 60.", "choices": [], "chosen": "ok"}, {"id": "scenes[0].description", "where": "scene 1 → description", "problem": "description must be text: left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[0].length", "where": "scene 1 → length", "problem": "length must be 0.5 to 600 seconds: left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[0].intensity", "where": "scene 1 → intensity", "problem": "intensity is 0 to 1: left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[0].template", "where": "scene 1 → template", "problem": "No template called “Talkng character”.", "choices": [{"value": "use:talking-character", "label": "Use “Talking character”"}, {"value": "skip", "label": "Leave it out (the video's template)"}], "chosen": "use:talking-character"}, {"id": "scenes[0].overrides.nope-slot", "where": "scene 1 → nope-slot", "problem": "overrides: no slot nope-slot (slots: [layout, background, character, things, big_text, captions, camera, transition, sound]): left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[0].template_settings", "where": "scene 1 → template_settings", "problem": "template_settings: no slot zz: left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[0].image_refs[1]", "where": "scene 1 → Stranger", "problem": "“Stranger” isn't one of this video's or project's images.", "choices": [{"value": "add", "label": "Add it as a new character (no picture yet)"}, {"value": "skip", "label": "Leave it out"}], "chosen": "skip"}, {"id": "scenes[0].edit", "where": "scene 1 → edit", "problem": "Its trim: the end must be at least 0.3 s after the start: left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[0].crop", "where": "scene 1 → crop", "problem": "Crop: crop must be an object: left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[0].brand", "where": "scene 1 → brand", "problem": "Watermark: there's no saved watermark 'nope': left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[0].cast", "where": "scene 1 → cast", "problem": "Its cast: cast.characters is a list of 0 to 20: left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[0].sfx[1].audio", "where": "scene 1 → sfx → No such fx", "problem": "There's no sound “No such fx” in your audio (Catalog → Audios).", "choices": [{"value": "skip", "label": "Leave it out"}], "chosen": "skip"}, {"id": "scenes[1].id", "where": "scene 2", "problem": "No scene “c-nothere” in this video: it's put in the next scene in order (or added).", "choices": [], "chosen": "ok"}, {"id": "scenes[1].prompt", "where": "scene 2 → prompt", "problem": "Over 2000 characters: cut to 2000.", "choices": [], "chosen": "ok"}, {"id": "scenes[1].images.sparkles", "where": "scene 2 → images → sparkles", "problem": "Not a part of a scene's images (place, characters, things, thing_sizes, morphs, layers, variants): left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[1].images.layers", "where": "scene 2 → layers", "problem": "Layers: layers: no picture 'sky' (characters.<n>, things.<n>, text or captions): left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[1].images.morphs", "where": "scene 2 → morphs", "problem": "Morphs: morphs → place → blur must be 0 to 20: left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[1].images.things[0].own", "where": "scene 2 → Gf2 Prop", "problem": "“Gf2 Prop” is one of your images (Catalog → Images), not this video's or its project's: a scene only shows the video's and project's own images.", "choices": [{"value": "add", "label": "Add it to this video's images"}, {"value": "skip", "label": "Leave it out of this scene"}], "chosen": "add"}, {"id": "scenes[1].images.things[1]", "where": "scene 2 → Gf2 Twin", "problem": "Several of your images are called “Gf2 Twin”: the first is used unless you pick another.", "choices": [{"value": "<twin1>", "label": "Use “Gf2 Twin”"}, {"value": "<twin2>", "label": "Use “Gf2 Twin”"}, {"value": "skip", "label": "Leave it out"}], "chosen": "<twin1>"}, {"id": "scenes[1].images.things[1].own", "where": "scene 2 → Gf2 Twin", "problem": "“Gf2 Twin” is one of your images (Catalog → Images), not this video's or its project's: a scene only shows the video's and project's own images.", "choices": [{"value": "add", "label": "Add it to this video's images"}, {"value": "skip", "label": "Leave it out of this scene"}], "chosen": "add"}, {"id": "scenes[1].images.things[2]", "where": "scene 2 → Missing pic", "problem": "There's no picture “Missing pic” in your images (Catalog → Images).", "choices": [{"value": "skip", "label": "Leave it out"}], "chosen": "skip"}, {"id": "scenes[1].images.things.max", "where": "scene 2 → things", "problem": "A scene has at most 30 things: the ones after are left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[1].images.thing_sizes", "where": "scene 2 → thing_sizes", "problem": "Thing sizes are 50 to 200 (%), at most 30: changed to fit.", "choices": [], "chosen": "ok"}, {"id": "scenes[1].sfx", "where": "scene 2 → sfx", "problem": "sfx must be a list of {audio, when, offset?, volume?}: left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[2].lines", "where": "scene 3 → lines", "problem": "lines must be a list of at most 60 {text, emotion?, intensity?, speed?, pause_after?}: left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[2].overrides", "where": "scene 3 → overrides", "problem": "overrides must be {slot: block}: left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[2].bg.video", "where": "scene 3 → bg → video", "problem": "No video called “No such clip” in Catalog → Videos: the background stays a picture.", "choices": [], "chosen": "ok"}, {"id": "scenes[2].voice_pick", "where": "scene 3 → voice_pick", "problem": "Neither the video nor its project has a voice called “Nobody” (the video's Setup → Voice, or the project's page → Default settings → Voice): it speaks with the default voice.", "choices": [], "chosen": "ok"}, {"id": "scenes[3].pictures", "where": "scene 4 → pictures", "problem": "Not a part of a scene, so it's left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[3].images", "where": "scene 4 → images", "problem": "images must be {place, characters, things, thing_sizes}: left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[3].bg", "where": "scene 4 → bg", "problem": "bg must be {video, start, motion}: left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[6]", "where": "scene 7", "problem": "A scene must be an object (or the idea as text): left out.", "choices": [], "chosen": "ok"}], "reel": {"id": "<target-reel>", "folder": "gf2-target--<hex>", "project": "<rich-project>", "title": "Gf2 Imported", "stage": "making", "created": "<time>", "final": "", "script": "Hello there.", "audio_pick": "<tune>", "language": "hinglish", "voice": "hf_beta", "subtitles": true, "template": "story-card", "videos": [{"id": "<vcard:Gf2 Sky card>", "created": "<time>", "name": "Gf2 Sky card", "notes": "the sky", "video": "<sky>"}, {"id": "<vcard:Gf2 Gen card>", "created": "<time>", "name": "Gf2 Gen card", "notes": "", "video": "", "gen": {"prompt": "clouds", "via": "wikimedia-commons-videos", "tries": 2, "on_fail": "last"}, "gen_due": true}, {"id": "<vcard:Gf2 Lost card>", "created": "<time>", "name": "Gf2 Lost card", "notes": "", "video": ""}, {"id": "<vcard:Gf2 Sky>", "created": "<time>", "name": "Gf2 Sky", "notes": "", "video": "<sky>"}, {"id": "<vcard:Gf2 Sky>", "name": "Gf2 Sky", "notes": "", "video": "<sky>", "created": "<time>"}], "templates": ["talking-character", "story-card"], "audio": {"clip_volume": 50, "tracks": [{"volume": 80, "id": "<pop>"}, {"id": "<tune>"}, {"id": "<tune>"}, {"id": "<tune>"}, {"id": "<tune>"}, {"id": "<tune>"}, {"id": "<tune>"}, {"id": "<tune>"}]}, "images": [{"id": "<img:Mira>", "created": "<time>", "image": "work/reels/gf2-target--<hex>/images/mira-<hex>.svg", "kind": "character", "name": "Mira", "notes": "red scarf", "library": "<hero>", "file": "user-data/work/reels/gf2-target--<hex>/images/mira-<hex>.svg"}, {"id": "<img:Ghost>", "created": "<time>", "image": "", "kind": "thing", "name": "Ghost", "notes": "", "file": ""}, {"id": "<img:Twins>", "created": "<time>", "image": "work/reels/gf2-target--<hex>/images/twins-<hex>.svg", "kind": "thing", "name": "Twins", "notes": "", "library": "<twin2>", "file": "user-data/work/reels/gf2-target--<hex>/images/twins-<hex>.svg"}, {"id": "<img:Skip me>", "created": "<time>", "image": "", "kind": "character", "name": "Skip me", "notes": "", "file": ""}, {"id": "<img:Just a name>", "created": "<time>", "image": "", "kind": "character", "name": "Just a name", "notes": "", "file": ""}, {"id": "<img:LLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLL>", "created": "<time>", "image": "", "kind": "place", "name": "LLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLL", "notes": "nnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnn", "file": ""}, {"id": "<img:Doc place>", "created": "<time>", "image": "work/reels/gf2-target--<hex>/images/doc-place-<hex>.svg", "kind": "place", "name": "Doc place", "notes": "", "gen": {"prompt": "a hill", "via": "wikimedia-commons", "tries": 2, "on_fail": "last"}, "library": "<scape>", "file": "user-data/work/reels/gf2-target--<hex>/images/doc-place-<hex>.svg", "gen_due": false}, {"id": "<img:Bad gen>", "created": "<time>", "image": "", "kind": "thing", "name": "Bad gen", "notes": "", "file": ""}, {"id": "<img:Gf2 Common>", "created": "<time>", "image": "work/reels/gf2-target--<hex>/images/gf2-common-<hex>.svg", "kind": "character", "name": "Gf2 Common", "notes": "", "library": "<hero>", "file": "user-data/work/reels/gf2-target--<hex>/images/gf2-common-<hex>.svg"}, {"id": "<img:Gf2 Prop>", "created": "<time>", "image": "work/reels/gf2-target--<hex>/images/gf2-prop-<hex>.svg", "kind": "thing", "name": "Gf2 Prop", "notes": "", "library": "<prop>", "file": "user-data/work/reels/gf2-target--<hex>/images/gf2-prop-<hex>.svg"}, {"id": "<img:Gf2 Twin>", "created": "<time>", "image": "work/reels/gf2-target--<hex>/images/gf2-twin-<hex>.svg", "kind": "thing", "name": "Gf2 Twin", "notes": "", "library": "<twin1>", "file": "user-data/work/reels/gf2-target--<hex>/images/gf2-twin-<hex>.svg"}], "final_stale": false, "phase": "in progress", "kind": "generation", "project_id": "<rich-project>", "gen_due": [{"owner": "reel", "list": "videos", "id": "<vcard:Gf2 Gen card>", "name": "Gf2 Gen card"}], "format": "landscape", "clips": [{"id": "<clip2>", "prompt": "third, changed", "status": "new", "original": "", "error": "", "name": "NNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNN", "narration": "Namaste", "emotion": "sad", "sfx": [{"audio": "<pop>", "when": "start"}], "template": "talking-character", "voice_pick": "<voice:Kid>", "images": {"characters": ["<img:Mira>", "<img:Gf2 Common>"]}, "maker_effective": "site", "camera_effective": "", "template_effective": "talking-character", "sound_effective": "soft-devotional", "template_check": ["shows only 1 character (2 ticked)", "needs a place"], "full_prompt": "cinematic, third, changed, 4k. Keep these consistent: Mira (character): red scarf; Gf2 Common (character)", "file": "", "original_file": ""}, {"id": "<clip0>", "prompt": "xxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxx", "status": "new", "original": "", "error": "", "name": "Clip 1", "voice_pick": "same", "images": {"place": "<img:Doc place>", "characters": ["<img:Mira>", "<img:Doc place>", "<hero>", "<img:Gf2 Common>"], "things": ["<prop>", "<twin1>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>"], "thing_sizes": [50, 200, 100, 100]}, "bg": {"video": "<vcard:Gf2 Gen card>", "start": 1.0}, "maker_effective": "site", "camera_effective": "", "template_effective": "story-card", "sound_effective": "soft-devotional", "template_check": ["shows only 1 character (4 ticked)"], "full_prompt": "cinematic, xxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxx, 4k. Keep these consistent: Doc place (place); Mira (character): red scarf; Doc place (place); Gf2 Common (character)", "file": "", "original_file": ""}, {"id": "<clip1>", "prompt": "", "status": "new", "original": "", "error": "", "name": "Clip 2", "template": "story-card", "crop": {"top": 3}, "brand": {"off": true}, "edit": {"start": 0.5}, "images": {"place": "<hero>", "characters": ["<img:Mira>"], "morphs": {"place": {"brightness": -35, "blur": 3}}, "layers": {"characters.0": {"x": 20, "rotate": -8}}}, "maker_effective": "site", "camera_effective": "", "template_effective": "story-card", "sound_effective": "soft-devotional", "template_check": [], "full_prompt": "cinematic, 4k. Keep these consistent: Mira (character): red scarf", "file": "", "original_file": ""}, {"id": "<newclip3>", "prompt": "an idea", "status": "new", "original": "", "error": "", "name": "Clip 4", "description": "a note", "images": {"characters": ["<img:Mira>"]}, "maker_effective": "site", "camera_effective": "", "template_effective": "story-card", "sound_effective": "soft-devotional", "template_check": ["needs a place"], "full_prompt": "cinematic, an idea, 4k. Keep these consistent: Mira (character): red scarf", "file": "", "original_file": ""}, {"id": "<newclip4>", "prompt": "", "status": "new", "original": "", "error": "", "name": "Clip 5", "images": {"place": "<scape>", "things": ["<prop>"]}, "bg": {"video": "<vcard:Gf2 Sky card>"}, "maker_effective": "site", "camera_effective": "", "template_effective": "story-card", "sound_effective": "soft-devotional", "template_check": ["needs 1 character, has 0"], "full_prompt": "cinematic, 4k", "file": "", "original_file": ""}, {"id": "<newclip5>", "prompt": "a new scene, just its idea", "status": "new", "original": "", "error": "", "name": "Clip 6", "maker_effective": "site", "camera_effective": "", "template_effective": "story-card", "sound_effective": "soft-devotional", "template_check": ["needs 1 character, has 0", "needs a place"], "full_prompt": "cinematic, a new scene, just its idea, 4k", "file": "", "original_file": ""}, {"id": "<newclip6>", "prompt": "", "status": "new", "original": "", "error": "", "name": "Short", "maker_effective": "site", "camera_effective": "", "template_effective": "story-card", "sound_effective": "soft-devotional", "template_check": ["needs 1 character, has 0", "needs a place"], "full_prompt": "cinematic, 4k", "file": "", "original_file": ""}], "final_file": "", "audio_effective": {"clip_volume": 50, "tracks": [{"volume": 80, "id": "<pop>"}, {"id": "<tune>"}, {"id": "<tune>"}, {"id": "<tune>"}, {"id": "<tune>"}, {"id": "<tune>"}, {"id": "<tune>"}, {"id": "<tune>"}]}, "captions_off": false, "setup": {"language": "hinglish", "voice": "hf_beta", "subtitles": true, "template": "story-card", "music_mood": "", "maker": "site", "camera": "", "voice_style": "expressive", "voice_model": "", "voice_volume": 100.0, "loudness": "off"}, "final_versions": [], "versions_missing": [], "downloads_folder": "downloads/kling/gf2-target--<hex>", "publish": {"instagram": {}, "youtube": {}}, "youtube_kind": "short"}},
"video_apply_reel": {"id": "<target-reel>", "folder": "gf2-target--<hex>", "project": "<rich-project>", "title": "Gf2 Imported", "stage": "making", "created": "<time>", "final": "", "script": "Hello there.", "audio_pick": "<tune>", "language": "hinglish", "voice": "hf_beta", "subtitles": true, "template": "story-card", "videos": [{"id": "<vcard:Gf2 Sky card>", "created": "<time>", "name": "Gf2 Sky card", "notes": "the sky", "video": "<sky>"}, {"id": "<vcard:Gf2 Gen card>", "created": "<time>", "name": "Gf2 Gen card", "notes": "", "video": "", "gen": {"prompt": "clouds", "via": "wikimedia-commons-videos", "tries": 2, "on_fail": "last"}, "gen_due": true}, {"id": "<vcard:Gf2 Lost card>", "created": "<time>", "name": "Gf2 Lost card", "notes": "", "video": ""}, {"id": "<vcard:Gf2 Sky>", "created": "<time>", "name": "Gf2 Sky", "notes": "", "video": "<sky>"}, {"id": "<vcard:Gf2 Sky>", "name": "Gf2 Sky", "notes": "", "video": "<sky>", "created": "<time>"}], "templates": ["talking-character", "story-card"], "audio": {"clip_volume": 50, "tracks": [{"volume": 80, "id": "<pop>"}, {"id": "<tune>"}, {"id": "<tune>"}, {"id": "<tune>"}, {"id": "<tune>"}, {"id": "<tune>"}, {"id": "<tune>"}, {"id": "<tune>"}]}, "images": [{"id": "<img:Mira>", "created": "<time>", "image": "work/reels/gf2-target--<hex>/images/mira-<hex>.svg", "kind": "character", "name": "Mira", "notes": "red scarf", "library": "<hero>", "file": "user-data/work/reels/gf2-target--<hex>/images/mira-<hex>.svg"}, {"id": "<img:Ghost>", "created": "<time>", "image": "", "kind": "thing", "name": "Ghost", "notes": "", "file": ""}, {"id": "<img:Twins>", "created": "<time>", "image": "work/reels/gf2-target--<hex>/images/twins-<hex>.svg", "kind": "thing", "name": "Twins", "notes": "", "library": "<twin2>", "file": "user-data/work/reels/gf2-target--<hex>/images/twins-<hex>.svg"}, {"id": "<img:Skip me>", "created": "<time>", "image": "", "kind": "character", "name": "Skip me", "notes": "", "file": ""}, {"id": "<img:Just a name>", "created": "<time>", "image": "", "kind": "character", "name": "Just a name", "notes": "", "file": ""}, {"id": "<img:LLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLL>", "created": "<time>", "image": "", "kind": "place", "name": "LLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLL", "notes": "nnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnn", "file": ""}, {"id": "<img:Doc place>", "created": "<time>", "image": "work/reels/gf2-target--<hex>/images/doc-place-<hex>.svg", "kind": "place", "name": "Doc place", "notes": "", "gen": {"prompt": "a hill", "via": "wikimedia-commons", "tries": 2, "on_fail": "last"}, "library": "<scape>", "file": "user-data/work/reels/gf2-target--<hex>/images/doc-place-<hex>.svg", "gen_due": false}, {"id": "<img:Bad gen>", "created": "<time>", "image": "", "kind": "thing", "name": "Bad gen", "notes": "", "file": ""}, {"id": "<img:Gf2 Common>", "created": "<time>", "image": "work/reels/gf2-target--<hex>/images/gf2-common-<hex>.svg", "kind": "character", "name": "Gf2 Common", "notes": "", "library": "<hero>", "file": "user-data/work/reels/gf2-target--<hex>/images/gf2-common-<hex>.svg"}, {"id": "<img:Gf2 Prop>", "created": "<time>", "image": "work/reels/gf2-target--<hex>/images/gf2-prop-<hex>.svg", "kind": "thing", "name": "Gf2 Prop", "notes": "", "library": "<prop>", "file": "user-data/work/reels/gf2-target--<hex>/images/gf2-prop-<hex>.svg"}, {"id": "<img:Gf2 Twin>", "created": "<time>", "image": "work/reels/gf2-target--<hex>/images/gf2-twin-<hex>.svg", "kind": "thing", "name": "Gf2 Twin", "notes": "", "library": "<twin1>", "file": "user-data/work/reels/gf2-target--<hex>/images/gf2-twin-<hex>.svg"}], "final_stale": false, "phase": "in progress", "kind": "generation", "project_id": "<rich-project>", "gen_due": [{"owner": "reel", "list": "videos", "id": "<vcard:Gf2 Gen card>", "name": "Gf2 Gen card"}], "format": "landscape", "clips": [{"id": "<clip2>", "prompt": "third, changed", "status": "new", "original": "", "error": "", "name": "NNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNN", "narration": "Namaste", "emotion": "sad", "sfx": [{"audio": "<pop>", "when": "start"}], "template": "talking-character", "voice_pick": "<voice:Kid>", "images": {"characters": ["<img:Mira>", "<img:Gf2 Common>"]}, "maker_effective": "site", "camera_effective": "", "template_effective": "talking-character", "sound_effective": "soft-devotional", "template_check": ["shows only 1 character (2 ticked)", "needs a place"], "full_prompt": "cinematic, third, changed, 4k. Keep these consistent: Mira (character): red scarf; Gf2 Common (character)", "file": "", "original_file": ""}, {"id": "<clip0>", "prompt": "xxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxx", "status": "new", "original": "", "error": "", "name": "Clip 1", "voice_pick": "same", "images": {"place": "<img:Doc place>", "characters": ["<img:Mira>", "<img:Doc place>", "<hero>", "<img:Gf2 Common>"], "things": ["<prop>", "<twin1>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>"], "thing_sizes": [50, 200, 100, 100]}, "bg": {"video": "<vcard:Gf2 Gen card>", "start": 1.0}, "maker_effective": "site", "camera_effective": "", "template_effective": "story-card", "sound_effective": "soft-devotional", "template_check": ["shows only 1 character (4 ticked)"], "full_prompt": "cinematic, xxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxx, 4k. Keep these consistent: Doc place (place); Mira (character): red scarf; Doc place (place); Gf2 Common (character)", "file": "", "original_file": ""}, {"id": "<clip1>", "prompt": "", "status": "new", "original": "", "error": "", "name": "Clip 2", "template": "story-card", "crop": {"top": 3}, "brand": {"off": true}, "edit": {"start": 0.5}, "images": {"place": "<hero>", "characters": ["<img:Mira>"], "morphs": {"place": {"brightness": -35, "blur": 3}}, "layers": {"characters.0": {"x": 20, "rotate": -8}}}, "maker_effective": "site", "camera_effective": "", "template_effective": "story-card", "sound_effective": "soft-devotional", "template_check": [], "full_prompt": "cinematic, 4k. Keep these consistent: Mira (character): red scarf", "file": "", "original_file": ""}, {"id": "<newclip3>", "prompt": "an idea", "status": "new", "original": "", "error": "", "name": "Clip 4", "description": "a note", "images": {"characters": ["<img:Mira>"]}, "maker_effective": "site", "camera_effective": "", "template_effective": "story-card", "sound_effective": "soft-devotional", "template_check": ["needs a place"], "full_prompt": "cinematic, an idea, 4k. Keep these consistent: Mira (character): red scarf", "file": "", "original_file": ""}, {"id": "<newclip4>", "prompt": "", "status": "new", "original": "", "error": "", "name": "Clip 5", "images": {"place": "<scape>", "things": ["<prop>"]}, "bg": {"video": "<vcard:Gf2 Sky card>"}, "maker_effective": "site", "camera_effective": "", "template_effective": "story-card", "sound_effective": "soft-devotional", "template_check": ["needs 1 character, has 0"], "full_prompt": "cinematic, 4k", "file": "", "original_file": ""}, {"id": "<newclip5>", "prompt": "a new scene, just its idea", "status": "new", "original": "", "error": "", "name": "Clip 6", "maker_effective": "site", "camera_effective": "", "template_effective": "story-card", "sound_effective": "soft-devotional", "template_check": ["needs 1 character, has 0", "needs a place"], "full_prompt": "cinematic, a new scene, just its idea, 4k", "file": "", "original_file": ""}, {"id": "<newclip6>", "prompt": "", "status": "new", "original": "", "error": "", "name": "Short", "maker_effective": "site", "camera_effective": "", "template_effective": "story-card", "sound_effective": "soft-devotional", "template_check": ["needs 1 character, has 0", "needs a place"], "full_prompt": "cinematic, 4k", "file": "", "original_file": ""}], "final_file": "", "audio_effective": {"clip_volume": 50, "tracks": [{"volume": 80, "id": "<pop>"}, {"id": "<tune>"}, {"id": "<tune>"}, {"id": "<tune>"}, {"id": "<tune>"}, {"id": "<tune>"}, {"id": "<tune>"}, {"id": "<tune>"}]}, "captions_off": false, "setup": {"language": "hinglish", "voice": "hf_beta", "subtitles": true, "template": "story-card", "music_mood": "", "maker": "site", "camera": "", "voice_style": "expressive", "voice_model": "", "voice_volume": 100.0, "loudness": "off"}, "final_versions": [], "versions_missing": [], "downloads_folder": "downloads/kling/gf2-target--<hex>", "publish": {"instagram": {}, "youtube": {}}, "youtube_kind": "short"},
"video_apply_export": {"format": "pixel-studios-video", "version": 1, "exported": "<time>", "title": "Gf2 Imported", "script": "Hello there.", "setup": {"language": "hinglish", "voice": "hf_beta", "subtitles": true, "template": "Story card"}, "templates": ["Talking character", "Story card"], "videos": [{"name": "Gf2 Sky card", "notes": "the sky", "video": "Gf2 Sky"}, {"name": "Gf2 Gen card", "gen": {"prompt": "clouds", "via": "wikimedia-commons-videos", "tries": 2, "on_fail": "last"}}, {"name": "Gf2 Lost card"}, {"name": "Gf2 Sky", "video": "Gf2 Sky"}, {"name": "Gf2 Sky", "video": "Gf2 Sky"}], "audio": {"clip_volume": 50, "tracks": [{"volume": 80, "track": "Gf2 Pop"}, {"track": "Gf2 Tune"}, {"track": "Gf2 Tune"}, {"track": "Gf2 Tune"}, {"track": "Gf2 Tune"}, {"track": "Gf2 Tune"}, {"track": "Gf2 Tune"}, {"track": "Gf2 Tune"}]}, "images": [{"name": "Mira", "kind": "character", "notes": "red scarf", "picture": "Gf2 Hero"}, {"name": "Ghost", "kind": "thing", "notes": ""}, {"name": "Twins", "kind": "thing", "notes": "", "picture": "<twin2>"}, {"name": "Skip me", "kind": "character", "notes": ""}, {"name": "Just a name", "kind": "character", "notes": ""}, {"name": "LLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLL", "kind": "place", "notes": "nnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnn"}, {"name": "Doc place", "kind": "place", "notes": "", "picture": "Gf2 Scape", "gen": {"prompt": "a hill", "via": "wikimedia-commons", "tries": 2, "on_fail": "last"}}, {"name": "Bad gen", "kind": "thing", "notes": ""}, {"name": "Gf2 Common", "kind": "character", "notes": "", "picture": "Gf2 Hero"}, {"name": "Gf2 Prop", "kind": "thing", "notes": "", "picture": "Gf2 Prop"}, {"name": "Gf2 Twin", "kind": "thing", "notes": "", "picture": "<twin1>"}], "scenes": [{"id": "<clip2>", "name": "NNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNN", "prompt": "third, changed", "template": "Talking character", "images": {"characters": ["Mira", "Gf2 Common"]}, "voice_pick": "<voice:Kid>", "sfx": [{"audio": "Gf2 Pop", "when": "start"}], "narration": "Namaste", "emotion": "sad"}, {"id": "<clip0>", "name": "Clip 1", "prompt": "xxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxx", "images": {"place": "Doc place", "characters": ["Mira", "Doc place", "Gf2 Hero", "Gf2 Common"], "things": ["Gf2 Prop", "<twin1>", "Gf2 Prop", "Gf2 Prop", "Gf2 Prop", "Gf2 Prop", "Gf2 Prop", "Gf2 Prop", "Gf2 Prop", "Gf2 Prop", "Gf2 Prop", "Gf2 Prop", "Gf2 Prop", "Gf2 Prop", "Gf2 Prop", "Gf2 Prop", "Gf2 Prop", "Gf2 Prop", "Gf2 Prop", "Gf2 Prop", "Gf2 Prop", "Gf2 Prop", "Gf2 Prop", "Gf2 Prop", "Gf2 Prop", "Gf2 Prop", "Gf2 Prop", "Gf2 Prop", "Gf2 Prop", "Gf2 Prop"], "thing_sizes": [50, 200, 100, 100]}, "bg": {"video": "Gf2 Gen card", "start": 1.0}, "voice_pick": "same"}, {"id": "<clip1>", "name": "Clip 2", "template": "Story card", "images": {"place": "Gf2 Hero", "characters": ["Mira"], "morphs": {"place": {"brightness": -35, "blur": 3}}, "layers": {"characters.0": {"x": 20, "rotate": -8}}}, "edit": {"start": 0.5}, "crop": {"top": 3}, "brand": {"off": true}}, {"id": "<newclip3>", "name": "Clip 4", "prompt": "an idea", "description": "a note", "images": {"characters": ["Mira"]}}, {"id": "<newclip4>", "name": "Clip 5", "images": {"place": "Gf2 Scape", "things": ["Gf2 Prop"]}, "bg": {"video": "Gf2 Sky card"}}, {"id": "<newclip5>", "name": "Clip 6", "prompt": "a new scene, just its idea"}, {"id": "<newclip6>", "name": "Short"}], "project": "Gf2 Rich project 2"},
"video_apply_remove": {"ok": true, "applied": true, "summary": {"settings": [], "images_added": 0, "images_updated": 0, "scenes_new": 0, "scenes_updated": 2, "scenes_removed": 5}, "issues": [], "reel": {"id": "<target-reel>", "folder": "gf2-target--<hex>", "project": "<rich-project>", "title": "Gf2 Imported", "stage": "making", "created": "<time>", "final": "", "script": "Hello there.", "audio_pick": "<tune>", "language": "hinglish", "voice": "hf_beta", "subtitles": true, "template": "story-card", "videos": [{"id": "<vcard:Gf2 Sky card>", "created": "<time>", "name": "Gf2 Sky card", "notes": "the sky", "video": "<sky>"}, {"id": "<vcard:Gf2 Gen card>", "created": "<time>", "name": "Gf2 Gen card", "notes": "", "video": "", "gen": {"prompt": "clouds", "via": "wikimedia-commons-videos", "tries": 2, "on_fail": "last"}, "gen_due": true}, {"id": "<vcard:Gf2 Lost card>", "created": "<time>", "name": "Gf2 Lost card", "notes": "", "video": ""}, {"id": "<vcard:Gf2 Sky>", "created": "<time>", "name": "Gf2 Sky", "notes": "", "video": "<sky>"}, {"id": "<vcard:Gf2 Sky>", "name": "Gf2 Sky", "notes": "", "video": "<sky>", "created": "<time>"}], "templates": ["talking-character", "story-card"], "audio": {"clip_volume": 50, "tracks": [{"volume": 80, "id": "<pop>"}, {"id": "<tune>"}, {"id": "<tune>"}, {"id": "<tune>"}, {"id": "<tune>"}, {"id": "<tune>"}, {"id": "<tune>"}, {"id": "<tune>"}]}, "images": [{"id": "<img:Mira>", "created": "<time>", "image": "work/reels/gf2-target--<hex>/images/mira-<hex>.svg", "kind": "character", "name": "Mira", "notes": "red scarf", "library": "<hero>", "file": "user-data/work/reels/gf2-target--<hex>/images/mira-<hex>.svg"}, {"id": "<img:Ghost>", "created": "<time>", "image": "", "kind": "thing", "name": "Ghost", "notes": "", "file": ""}, {"id": "<img:Twins>", "created": "<time>", "image": "work/reels/gf2-target--<hex>/images/twins-<hex>.svg", "kind": "thing", "name": "Twins", "notes": "", "library": "<twin2>", "file": "user-data/work/reels/gf2-target--<hex>/images/twins-<hex>.svg"}, {"id": "<img:Skip me>", "created": "<time>", "image": "", "kind": "character", "name": "Skip me", "notes": "", "file": ""}, {"id": "<img:Just a name>", "created": "<time>", "image": "", "kind": "character", "name": "Just a name", "notes": "", "file": ""}, {"id": "<img:LLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLL>", "created": "<time>", "image": "", "kind": "place", "name": "LLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLL", "notes": "nnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnn", "file": ""}, {"id": "<img:Doc place>", "created": "<time>", "image": "work/reels/gf2-target--<hex>/images/doc-place-<hex>.svg", "kind": "place", "name": "Doc place", "notes": "", "gen": {"prompt": "a hill", "via": "wikimedia-commons", "tries": 2, "on_fail": "last"}, "library": "<scape>", "file": "user-data/work/reels/gf2-target--<hex>/images/doc-place-<hex>.svg", "gen_due": false}, {"id": "<img:Bad gen>", "created": "<time>", "image": "", "kind": "thing", "name": "Bad gen", "notes": "", "file": ""}, {"id": "<img:Gf2 Common>", "created": "<time>", "image": "work/reels/gf2-target--<hex>/images/gf2-common-<hex>.svg", "kind": "character", "name": "Gf2 Common", "notes": "", "library": "<hero>", "file": "user-data/work/reels/gf2-target--<hex>/images/gf2-common-<hex>.svg"}, {"id": "<img:Gf2 Prop>", "created": "<time>", "image": "work/reels/gf2-target--<hex>/images/gf2-prop-<hex>.svg", "kind": "thing", "name": "Gf2 Prop", "notes": "", "library": "<prop>", "file": "user-data/work/reels/gf2-target--<hex>/images/gf2-prop-<hex>.svg"}, {"id": "<img:Gf2 Twin>", "created": "<time>", "image": "work/reels/gf2-target--<hex>/images/gf2-twin-<hex>.svg", "kind": "thing", "name": "Gf2 Twin", "notes": "", "library": "<twin1>", "file": "user-data/work/reels/gf2-target--<hex>/images/gf2-twin-<hex>.svg"}], "final_stale": false, "phase": "in progress", "kind": "generation", "project_id": "<rich-project>", "gen_due": [{"owner": "reel", "list": "videos", "id": "<vcard:Gf2 Gen card>", "name": "Gf2 Gen card"}], "format": "landscape", "clips": [{"id": "<clip0>", "prompt": "kept", "status": "new", "original": "", "error": "", "name": "Clip 1", "voice_pick": "same", "images": {"place": "<img:Doc place>", "characters": ["<img:Mira>", "<img:Doc place>", "<hero>", "<img:Gf2 Common>"], "things": ["<prop>", "<twin1>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>"], "thing_sizes": [50, 200, 100, 100]}, "bg": {"video": "<vcard:Gf2 Gen card>", "start": 1.0}, "maker_effective": "site", "camera_effective": "", "template_effective": "story-card", "sound_effective": "soft-devotional", "template_check": ["shows only 1 character (4 ticked)"], "full_prompt": "cinematic, kept, 4k. Keep these consistent: Doc place (place); Mira (character): red scarf; Doc place (place); Gf2 Common (character)", "file": "", "original_file": ""}, {"id": "<clip2>", "prompt": "extra one", "status": "new", "original": "", "error": "", "name": "NNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNN", "narration": "Namaste", "emotion": "sad", "sfx": [{"audio": "<pop>", "when": "start"}], "template": "talking-character", "voice_pick": "<voice:Kid>", "images": {"characters": ["<img:Mira>", "<img:Gf2 Common>"]}, "maker_effective": "site", "camera_effective": "", "template_effective": "talking-character", "sound_effective": "soft-devotional", "template_check": ["shows only 1 character (2 ticked)", "needs a place"], "full_prompt": "cinematic, extra one, 4k. Keep these consistent: Mira (character): red scarf; Gf2 Common (character)", "file": "", "original_file": ""}], "final_file": "", "audio_effective": {"clip_volume": 50, "tracks": [{"volume": 80, "id": "<pop>"}, {"id": "<tune>"}, {"id": "<tune>"}, {"id": "<tune>"}, {"id": "<tune>"}, {"id": "<tune>"}, {"id": "<tune>"}, {"id": "<tune>"}]}, "captions_off": false, "setup": {"language": "hinglish", "voice": "hf_beta", "subtitles": true, "template": "story-card", "music_mood": "", "maker": "site", "camera": "", "voice_style": "expressive", "voice_model": "", "voice_volume": 100.0, "loudness": "off"}, "final_versions": [], "versions_missing": [], "downloads_folder": "downloads/kling/gf2-target--<hex>", "publish": {"instagram": {}, "youtube": {}}, "youtube_kind": "short"}},
"video_apply_append": {"ok": true, "applied": true, "summary": {"settings": ["title"], "images_added": 0, "images_updated": 0, "scenes_new": 1, "scenes_updated": 0, "scenes_kept": 0}, "issues": [], "reel": {"id": "<target-reel>", "folder": "gf2-target--<hex>", "project": "<rich-project>", "title": "Gf2 Appended", "stage": "making", "created": "<time>", "final": "", "script": "Hello there.", "audio_pick": "<tune>", "language": "hinglish", "voice": "hf_beta", "subtitles": true, "template": "story-card", "videos": [{"id": "<vcard:Gf2 Sky card>", "created": "<time>", "name": "Gf2 Sky card", "notes": "the sky", "video": "<sky>"}, {"id": "<vcard:Gf2 Gen card>", "created": "<time>", "name": "Gf2 Gen card", "notes": "", "video": "", "gen": {"prompt": "clouds", "via": "wikimedia-commons-videos", "tries": 2, "on_fail": "last"}, "gen_due": true}, {"id": "<vcard:Gf2 Lost card>", "created": "<time>", "name": "Gf2 Lost card", "notes": "", "video": ""}, {"id": "<vcard:Gf2 Sky>", "created": "<time>", "name": "Gf2 Sky", "notes": "", "video": "<sky>"}, {"id": "<vcard:Gf2 Sky>", "name": "Gf2 Sky", "notes": "", "video": "<sky>", "created": "<time>"}], "templates": ["talking-character", "story-card"], "audio": {"clip_volume": 50, "tracks": [{"volume": 80, "id": "<pop>"}, {"id": "<tune>"}, {"id": "<tune>"}, {"id": "<tune>"}, {"id": "<tune>"}, {"id": "<tune>"}, {"id": "<tune>"}, {"id": "<tune>"}]}, "images": [{"id": "<img:Mira>", "created": "<time>", "image": "work/reels/gf2-target--<hex>/images/mira-<hex>.svg", "kind": "character", "name": "Mira", "notes": "red scarf", "library": "<hero>", "file": "user-data/work/reels/gf2-target--<hex>/images/mira-<hex>.svg"}, {"id": "<img:Ghost>", "created": "<time>", "image": "", "kind": "thing", "name": "Ghost", "notes": "", "file": ""}, {"id": "<img:Twins>", "created": "<time>", "image": "work/reels/gf2-target--<hex>/images/twins-<hex>.svg", "kind": "thing", "name": "Twins", "notes": "", "library": "<twin2>", "file": "user-data/work/reels/gf2-target--<hex>/images/twins-<hex>.svg"}, {"id": "<img:Skip me>", "created": "<time>", "image": "", "kind": "character", "name": "Skip me", "notes": "", "file": ""}, {"id": "<img:Just a name>", "created": "<time>", "image": "", "kind": "character", "name": "Just a name", "notes": "", "file": ""}, {"id": "<img:LLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLL>", "created": "<time>", "image": "", "kind": "place", "name": "LLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLL", "notes": "nnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnn", "file": ""}, {"id": "<img:Doc place>", "created": "<time>", "image": "work/reels/gf2-target--<hex>/images/doc-place-<hex>.svg", "kind": "place", "name": "Doc place", "notes": "", "gen": {"prompt": "a hill", "via": "wikimedia-commons", "tries": 2, "on_fail": "last"}, "library": "<scape>", "file": "user-data/work/reels/gf2-target--<hex>/images/doc-place-<hex>.svg", "gen_due": false}, {"id": "<img:Bad gen>", "created": "<time>", "image": "", "kind": "thing", "name": "Bad gen", "notes": "", "file": ""}, {"id": "<img:Gf2 Common>", "created": "<time>", "image": "work/reels/gf2-target--<hex>/images/gf2-common-<hex>.svg", "kind": "character", "name": "Gf2 Common", "notes": "", "library": "<hero>", "file": "user-data/work/reels/gf2-target--<hex>/images/gf2-common-<hex>.svg"}, {"id": "<img:Gf2 Prop>", "created": "<time>", "image": "work/reels/gf2-target--<hex>/images/gf2-prop-<hex>.svg", "kind": "thing", "name": "Gf2 Prop", "notes": "", "library": "<prop>", "file": "user-data/work/reels/gf2-target--<hex>/images/gf2-prop-<hex>.svg"}, {"id": "<img:Gf2 Twin>", "created": "<time>", "image": "work/reels/gf2-target--<hex>/images/gf2-twin-<hex>.svg", "kind": "thing", "name": "Gf2 Twin", "notes": "", "library": "<twin1>", "file": "user-data/work/reels/gf2-target--<hex>/images/gf2-twin-<hex>.svg"}], "final_stale": false, "phase": "in progress", "kind": "generation", "project_id": "<rich-project>", "gen_due": [{"owner": "reel", "list": "videos", "id": "<vcard:Gf2 Gen card>", "name": "Gf2 Gen card"}], "format": "landscape", "clips": [{"id": "<clip0>", "prompt": "kept", "status": "new", "original": "", "error": "", "name": "Clip 1", "voice_pick": "same", "images": {"place": "<img:Doc place>", "characters": ["<img:Mira>", "<img:Doc place>", "<hero>", "<img:Gf2 Common>"], "things": ["<prop>", "<twin1>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>"], "thing_sizes": [50, 200, 100, 100]}, "bg": {"video": "<vcard:Gf2 Gen card>", "start": 1.0}, "maker_effective": "site", "camera_effective": "", "template_effective": "story-card", "sound_effective": "soft-devotional", "template_check": ["shows only 1 character (4 ticked)"], "full_prompt": "cinematic, kept, 4k. Keep these consistent: Doc place (place); Mira (character): red scarf; Doc place (place); Gf2 Common (character)", "file": "", "original_file": ""}, {"id": "<clip2>", "prompt": "extra one", "status": "new", "original": "", "error": "", "name": "NNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNN", "narration": "Namaste", "emotion": "sad", "sfx": [{"audio": "<pop>", "when": "start"}], "template": "talking-character", "voice_pick": "<voice:Kid>", "images": {"characters": ["<img:Mira>", "<img:Gf2 Common>"]}, "maker_effective": "site", "camera_effective": "", "template_effective": "talking-character", "sound_effective": "soft-devotional", "template_check": ["shows only 1 character (2 ticked)", "needs a place"], "full_prompt": "cinematic, extra one, 4k. Keep these consistent: Mira (character): red scarf; Gf2 Common (character)", "file": "", "original_file": ""}, {"id": "<newclip-c2>", "prompt": "appended", "status": "new", "original": "", "error": "", "name": "Clip 3", "maker_effective": "site", "camera_effective": "", "template_effective": "story-card", "sound_effective": "soft-devotional", "template_check": ["needs 1 character, has 0", "needs a place"], "full_prompt": "cinematic, appended, 4k", "file": "", "original_file": ""}], "final_file": "", "audio_effective": {"clip_volume": 50, "tracks": [{"volume": 80, "id": "<pop>"}, {"id": "<tune>"}, {"id": "<tune>"}, {"id": "<tune>"}, {"id": "<tune>"}, {"id": "<tune>"}, {"id": "<tune>"}, {"id": "<tune>"}]}, "captions_off": false, "setup": {"language": "hinglish", "voice": "hf_beta", "subtitles": true, "template": "story-card", "music_mood": "", "maker": "site", "camera": "", "voice_style": "expressive", "voice_model": "", "voice_volume": 100.0, "loudness": "off"}, "final_versions": [], "versions_missing": [], "downloads_folder": "downloads/kling/gf2-target--<hex>", "publish": {"instagram": {}, "youtube": {}}, "youtube_kind": "short"}},
"new_video_check": {"ok": true, "applied": false, "summary": {"settings": ["title", "script", "voice", "language", "subtitles", "template", "templates", "videos", "audio"], "images_added": 10, "images_updated": 0, "scenes_new": 6, "scenes_updated": 0, "scenes_kept": 0, "video": "Gf2 Imported"}, "issues": [{"id": "format", "where": "format", "problem": "It says it's “something-else”, not a Pixel Studios video (pixel-studios-video): it's read as one anyway.", "choices": [], "chosen": "ok"}, {"id": "version", "where": "version", "problem": "It was written for a newer version of the format (9): parts this studio doesn't know are left out.", "choices": [], "chosen": "ok"}, {"id": "unknown:wat", "where": "wat", "problem": "Not a part of a video, so it's left out (the format lists what a video has).", "choices": [], "chosen": "ok"}, {"id": "setup.colour", "where": "setup → colour", "problem": "Not a setting of a video (language, voice, subtitles, template, music_mood, maker, camera, voice_style, voice_model, voice_volume, loudness, sound): left out.", "choices": [], "chosen": "ok"}, {"id": "setup.template", "where": "setup → template", "problem": "No template called “Story crd” (Catalog → Templates).", "choices": [{"value": "use:story-card", "label": "Use “Story card”"}, {"value": "skip", "label": "Leave it out (the project's template)"}], "chosen": "use:story-card"}, {"id": "setup.sound", "where": "setup → sound", "problem": "sound must be a Sound block: left out.", "choices": [], "chosen": "ok"}, {"id": "setup.music_mood", "where": "setup → music_mood", "problem": "music_mood must be text: left out.", "choices": [], "chosen": "ok"}, {"id": "templates[2]", "where": "templates → Storry card", "problem": "No template called “Storry card”.", "choices": [{"value": "use:story-card", "label": "Use “Story card”"}, {"value": "skip", "label": "Leave it out"}], "chosen": "use:story-card"}, {"id": "templates[3]", "where": "templates → Zzqx nothing", "problem": "No template called “Zzqx nothing”.", "choices": [{"value": "skip", "label": "Leave it out"}], "chosen": "skip"}, {"id": "videos[0].gen", "where": "videos → Gf2 Sky card", "problem": "Generate: pick what gets it (a video search): kept without it.", "choices": [], "chosen": "ok"}, {"id": "videos[2].video", "where": "videos → Gf2 Lost card", "problem": "No video called “No such clip” in Catalog → Videos: the card is kept without one (generate it, or link one later).", "choices": [], "chosen": "ok"}, {"id": "videos[5]", "where": "videos → No such clip", "problem": "No video called “No such clip” in Catalog → Videos (add it there first): left out.", "choices": [], "chosen": "ok"}, {"id": "captions", "where": "captions", "problem": "captions must be \"none\", \"site\" or null: left out.", "choices": [], "chosen": "ok"}, {"id": "crop", "where": "crop", "problem": "Crop: top must be 0 to 90 %: left out (the project's crop).", "choices": [], "chosen": "ok"}, {"id": "brand", "where": "brand", "problem": "Watermark: there's no saved watermark 'nope': left out (the project's watermark).", "choices": [], "chosen": "ok"}, {"id": "background_music", "where": "background music", "problem": "There's no sound “Gf2 Tun” in your audio (Catalog → Audios).", "choices": [{"value": "<tune>", "label": "Use “Gf2 Tune”"}, {"value": "skip", "label": "Leave it out"}], "chosen": "skip"}, {"id": "audio.tracks[1]", "where": "audio → sound 2", "problem": "There's no sound “No such sound” in your audio (Catalog → Audios).", "choices": [{"value": "skip", "label": "Leave it out"}], "chosen": "skip"}, {"id": "audio.tracks.max", "where": "audio → tracks", "problem": "A video has at most 8 sounds: the ones after the 8th are left out.", "choices": [], "chosen": "ok"}, {"id": "images[1].kind", "where": "Ghost", "problem": "Its kind “ghost” isn't character, place or thing: it's a thing (change it in its card).", "choices": [], "chosen": "ok"}, {"id": "images[1].picture", "where": "Ghost", "problem": "There's no picture “Nothing like it” in your images (Catalog → Images).", "choices": [{"value": "none", "label": "Add it without a picture (pick or make one later)"}, {"value": "skip-item", "label": "Leave this image out"}], "chosen": "none"}, {"id": "images[2].picture", "where": "Twins", "problem": "Several of your images are called “Gf2 Twin”: the first is used unless you pick another.", "choices": [{"value": "<twin1>", "label": "Use “Gf2 Twin”"}, {"value": "<twin2>", "label": "Use “Gf2 Twin”"}, {"value": "none", "label": "Add it without a picture (pick or make one later)"}, {"value": "skip-item", "label": "Leave this image out"}], "chosen": "<twin1>"}, {"id": "images[3].picture", "where": "Skip me", "problem": "There's no picture “Zzqx nothing” in your images (Catalog → Images).", "choices": [{"value": "none", "label": "Add it without a picture (pick or make one later)"}, {"value": "skip-item", "label": "Leave this image out"}], "chosen": "none"}, {"id": "images[5]", "where": "images[5]", "problem": "An image must be {name, kind, notes, picture} (or just a name): left out.", "choices": [], "chosen": "ok"}, {"id": "images[6]", "where": "images[6]", "problem": "An image needs a name: left out.", "choices": [], "chosen": "ok"}, {"id": "images[7].name", "where": "images[7] → LLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLL", "problem": "Names are at most 60 characters: cut to 60.", "choices": [], "chosen": "ok"}, {"id": "images[7].notes", "where": "LLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLL", "problem": "Its notes are over 1,000 characters: cut to 1,000.", "choices": [], "chosen": "ok"}, {"id": "images[9].gen", "where": "Bad gen", "problem": "Generate: pick what gets it (a picture search or a picture model on this Mac): kept without it.", "choices": [], "chosen": "ok"}, {"id": "scenes[0].prompt", "where": "scene 1 → prompt", "problem": "Over 2000 characters: cut to 2000.", "choices": [], "chosen": "ok"}, {"id": "scenes[0].images.sparkles", "where": "scene 1 → images → sparkles", "problem": "Not a part of a scene's images (place, characters, things, thing_sizes, morphs, layers, variants): left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[0].images.layers", "where": "scene 1 → layers", "problem": "Layers: layers: no picture 'sky' (characters.<n>, things.<n>, text or captions): left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[0].images.morphs", "where": "scene 1 → morphs", "problem": "Morphs: morphs → place → blur must be 0 to 20: left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[0].images.things[0].own", "where": "scene 1 → Gf2 Prop", "problem": "“Gf2 Prop” is one of your images (Catalog → Images), not this video's or its project's: a scene only shows the video's and project's own images.", "choices": [{"value": "add", "label": "Add it to this video's images"}, {"value": "skip", "label": "Leave it out of this scene"}], "chosen": "add"}, {"id": "scenes[0].images.things[1]", "where": "scene 1 → Gf2 Twin", "problem": "Several of your images are called “Gf2 Twin”: the first is used unless you pick another.", "choices": [{"value": "<twin1>", "label": "Use “Gf2 Twin”"}, {"value": "<twin2>", "label": "Use “Gf2 Twin”"}, {"value": "skip", "label": "Leave it out"}], "chosen": "<twin1>"}, {"id": "scenes[0].images.things[2]", "where": "scene 1 → Missing pic", "problem": "There's no picture “Missing pic” in your images (Catalog → Images).", "choices": [{"value": "skip", "label": "Leave it out"}], "chosen": "skip"}, {"id": "scenes[0].images.things.max", "where": "scene 1 → things", "problem": "A scene has at most 30 things: the ones after are left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[0].images.thing_sizes", "where": "scene 1 → thing_sizes", "problem": "Thing sizes are 50 to 200 (%), at most 30: changed to fit.", "choices": [], "chosen": "ok"}, {"id": "scenes[0].sfx", "where": "scene 1 → sfx", "problem": "sfx must be a list of {audio, when, offset?, volume?}: left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[1].lines", "where": "scene 2 → lines", "problem": "lines must be a list of at most 60 {text, emotion?, intensity?, speed?, pause_after?}: left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[1].overrides", "where": "scene 2 → overrides", "problem": "overrides must be {slot: block}: left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[1].bg.video", "where": "scene 2 → bg → video", "problem": "No video called “No such clip” in Catalog → Videos: the background stays a picture.", "choices": [], "chosen": "ok"}, {"id": "scenes[1].voice_pick", "where": "scene 2 → voice_pick", "problem": "Neither the video nor its project has a voice called “Nobody” (the video's Setup → Voice, or the project's page → Default settings → Voice): it speaks with the default voice.", "choices": [], "chosen": "ok"}, {"id": "scenes[2].pictures", "where": "scene 3 → pictures", "problem": "Not a part of a scene, so it's left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[2].images", "where": "scene 3 → images", "problem": "images must be {place, characters, things, thing_sizes}: left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[2].bg", "where": "scene 3 → bg", "problem": "bg must be {video, start, motion}: left out.", "choices": [], "chosen": "ok"}, {"id": "scenes[5]", "where": "scene 6", "problem": "A scene must be an object (or the idea as text): left out.", "choices": [], "chosen": "ok"}]},
"new_video_errors": [[400, {"error": "Pick the project it goes in (project_id)."}], [400, {"error": "That isn't JSON: Expected key at 1"}], [400, {"error": "doc must be a JSON object: a video (see the format: /video-format.json)"}], [400, {"error": "That's a whole project, not a video: use New project → Import from JSON."}]],
"new_video_apply": {"ok": true, "applied": true, "summary": {"settings": ["title", "script", "voice", "language", "subtitles", "template", "templates", "videos", "audio"], "images_added": 10, "images_updated": 0, "scenes_new": 6, "scenes_updated": 0, "scenes_kept": 0}, "issues": [], "reel": {"id": "<new-video>", "folder": "gf2-imported--<hex>", "project": "<rich-project>", "title": "Gf2 Imported", "stage": "script", "created": "<time>", "final": "", "script": "Hello there.", "audio_pick": "<tune>", "language": "hinglish", "voice": "hf_beta", "subtitles": true, "template": "story-card", "videos": [{"id": "<nvcard:Gf2 Sky card>", "created": "<time>", "name": "Gf2 Sky card", "notes": "the sky", "video": "<sky>"}, {"id": "<nvcard:Gf2 Gen card>", "created": "<time>", "name": "Gf2 Gen card", "notes": "", "video": "", "gen": {"prompt": "clouds", "via": "wikimedia-commons-videos", "tries": 2, "on_fail": "last"}, "gen_due": true}, {"id": "<nvcard:Gf2 Lost card>", "created": "<time>", "name": "Gf2 Lost card", "notes": "", "video": ""}, {"id": "<nvcard:Gf2 Sky>", "created": "<time>", "name": "Gf2 Sky", "notes": "", "video": "<sky>"}, {"id": "<nvcard:Gf2 Sky>", "name": "Gf2 Sky", "notes": "", "video": "<sky>", "created": "<time>"}], "templates": ["talking-character", "story-card"], "audio": {"clip_volume": 50, "tracks": [{"volume": 80, "id": "<pop>"}, {"id": "<tune>"}, {"id": "<tune>"}, {"id": "<tune>"}, {"id": "<tune>"}, {"id": "<tune>"}, {"id": "<tune>"}, {"id": "<tune>"}]}, "images": [{"id": "<nimg:Mira>", "created": "<time>", "image": "work/reels/gf2-imported--<hex>/images/mira-<hex>.svg", "kind": "character", "name": "Mira", "notes": "red scarf", "library": "<hero>", "file": "user-data/work/reels/gf2-imported--<hex>/images/mira-<hex>.svg"}, {"id": "<nimg:Ghost>", "created": "<time>", "image": "", "kind": "thing", "name": "Ghost", "notes": "", "file": ""}, {"id": "<nimg:Twins>", "created": "<time>", "image": "work/reels/gf2-imported--<hex>/images/twins-<hex>.svg", "kind": "thing", "name": "Twins", "notes": "", "library": "<twin1>", "file": "user-data/work/reels/gf2-imported--<hex>/images/twins-<hex>.svg"}, {"id": "<nimg:Skip me>", "created": "<time>", "image": "", "kind": "character", "name": "Skip me", "notes": "", "file": ""}, {"id": "<nimg:Just a name>", "created": "<time>", "image": "", "kind": "character", "name": "Just a name", "notes": "", "file": ""}, {"id": "<nimg:LLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLL>", "created": "<time>", "image": "", "kind": "place", "name": "LLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLLL", "notes": "nnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnn", "file": ""}, {"id": "<nimg:Doc place>", "created": "<time>", "image": "work/reels/gf2-imported--<hex>/images/doc-place-<hex>.svg", "kind": "place", "name": "Doc place", "notes": "", "gen": {"prompt": "a hill", "via": "wikimedia-commons", "tries": 2, "on_fail": "last"}, "library": "<scape>", "file": "user-data/work/reels/gf2-imported--<hex>/images/doc-place-<hex>.svg", "gen_due": false}, {"id": "<nimg:Bad gen>", "created": "<time>", "image": "", "kind": "thing", "name": "Bad gen", "notes": "", "file": ""}, {"id": "<nimg:Gf2 Common>", "created": "<time>", "image": "work/reels/gf2-imported--<hex>/images/gf2-common-<hex>.svg", "kind": "character", "name": "Gf2 Common", "notes": "", "library": "<hero>", "file": "user-data/work/reels/gf2-imported--<hex>/images/gf2-common-<hex>.svg"}, {"id": "<nimg:Gf2 Prop>", "created": "<time>", "image": "work/reels/gf2-imported--<hex>/images/gf2-prop-<hex>.svg", "kind": "thing", "name": "Gf2 Prop", "notes": "", "library": "<prop>", "file": "user-data/work/reels/gf2-imported--<hex>/images/gf2-prop-<hex>.svg"}], "phase": "script", "kind": "generation", "project_id": "<rich-project>", "gen_due": [{"owner": "reel", "list": "videos", "id": "<nvcard:Gf2 Gen card>", "name": "Gf2 Gen card"}], "format": "landscape", "clips": [{"id": "<nclip0>", "prompt": "xxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxx", "status": "new", "original": "", "error": "", "name": "Clip 1", "voice_pick": "same", "images": {"place": "<nimg:Doc place>", "characters": ["<nimg:Mira>", "<nimg:Doc place>", "<hero>", "<nimg:Gf2 Common>"], "things": ["<prop>", "<twin1>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>", "<prop>"], "thing_sizes": [50, 200, 100, 100]}, "bg": {"video": "<nvcard:Gf2 Gen card>", "start": 1.0}, "maker_effective": "site", "camera_effective": "", "template_effective": "story-card", "sound_effective": "soft-devotional", "template_check": ["shows only 1 character (4 ticked)"], "full_prompt": "cinematic, xxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxx, 4k. Keep these consistent: Doc place (place); Mira (character): red scarf; Doc place (place); Gf2 Common (character)", "file": "", "original_file": ""}, {"id": "<nclip1>", "prompt": "", "status": "new", "original": "", "error": "", "name": "Clip 2", "template": "story-card", "crop": {"top": 3}, "brand": {"off": true}, "edit": {"start": 0.5}, "images": {"place": "<hero>", "characters": ["<nimg:Mira>"], "morphs": {"place": {"brightness": -35, "blur": 3}}, "layers": {"characters.0": {"x": 20, "rotate": -8}}}, "maker_effective": "site", "camera_effective": "", "template_effective": "story-card", "sound_effective": "soft-devotional", "template_check": [], "full_prompt": "cinematic, 4k. Keep these consistent: Mira (character): red scarf", "file": "", "original_file": ""}, {"id": "<nclip2>", "prompt": "an idea", "status": "new", "original": "", "error": "", "name": "Clip 3", "description": "a note", "images": {"characters": ["<nimg:Mira>"]}, "maker_effective": "site", "camera_effective": "", "template_effective": "story-card", "sound_effective": "soft-devotional", "template_check": ["needs a place"], "full_prompt": "cinematic, an idea, 4k. Keep these consistent: Mira (character): red scarf", "file": "", "original_file": ""}, {"id": "<nclip3>", "prompt": "", "status": "new", "original": "", "error": "", "name": "Clip 4", "images": {"place": "<scape>", "things": ["<prop>"]}, "bg": {"video": "<nvcard:Gf2 Sky card>"}, "maker_effective": "site", "camera_effective": "", "template_effective": "story-card", "sound_effective": "soft-devotional", "template_check": ["needs 1 character, has 0"], "full_prompt": "cinematic, 4k", "file": "", "original_file": ""}, {"id": "<nclip4>", "prompt": "a new scene, just its idea", "status": "new", "original": "", "error": "", "name": "Clip 5", "maker_effective": "site", "camera_effective": "", "template_effective": "story-card", "sound_effective": "soft-devotional", "template_check": ["needs 1 character, has 0", "needs a place"], "full_prompt": "cinematic, a new scene, just its idea, 4k", "file": "", "original_file": ""}, {"id": "<nclip5>", "prompt": "", "status": "new", "original": "", "error": "", "name": "Short", "maker_effective": "site", "camera_effective": "", "template_effective": "story-card", "sound_effective": "soft-devotional", "template_check": ["needs 1 character, has 0", "needs a place"], "full_prompt": "cinematic, 4k", "file": "", "original_file": ""}], "final_file": "", "audio_effective": {"clip_volume": 50, "tracks": [{"volume": 80, "id": "<pop>"}, {"id": "<tune>"}, {"id": "<tune>"}, {"id": "<tune>"}, {"id": "<tune>"}, {"id": "<tune>"}, {"id": "<tune>"}, {"id": "<tune>"}]}, "captions_off": false, "setup": {"language": "hinglish", "voice": "hf_beta", "subtitles": true, "template": "story-card", "music_mood": "", "maker": "site", "camera": "", "voice_style": "expressive", "voice_model": "", "voice_volume": 100.0, "loudness": "off"}, "final_versions": [], "versions_missing": [], "downloads_folder": "downloads/kling/gf2-imported--<hex>", "publish": {"instagram": {}, "youtube": {}}, "youtube_kind": "short"}},
"project_import_check": {"ok": true, "applied": false, "summary": {"project": "Gf2 Imported project ppppppppppppppppppppppppppppppppppppppppppppppppppppppppppp", "images_added": 7, "instructions": 1, "styles": 2, "videos": 3, "scenes": 3}, "issues": [{"id": "format", "where": "format", "problem": "It says it's “pixel-studios-projectx”, not a Pixel Studios project (pixel-studios-project): it's read as one anyway.", "choices": [], "chosen": "ok"}, {"id": "unknown:extra", "where": "extra", "problem": "Not a part of a project (project, images, videos), so it's left out.", "choices": [], "chosen": "ok"}, {"id": "project.mood", "where": "project → mood", "problem": "Not a setting of a project, so it's left out.", "choices": [], "chosen": "ok"}, {"id": "project.name.long", "where": "project → name", "problem": "Names are at most 80 characters: cut to 80.", "choices": [], "chosen": "ok"}, {"id": "project.site", "where": "project → site", "problem": "No video or clipping site called “Klingg” in Connections.", "choices": [{"value": "kling", "label": "Use Kling"}], "chosen": "kling"}, {"id": "project.topic", "where": "project → topic", "problem": "topic must be text (at most 5,000 characters): left out.", "choices": [], "chosen": "ok"}, {"id": "project.format", "where": "project → format", "problem": "format must be vertical or landscape: it's vertical.", "choices": [], "chosen": "ok"}, {"id": "project.color", "where": "project → color", "problem": "color must be like #6aa8ff: left out.", "choices": [], "chosen": "ok"}, {"id": "project.clip_length", "where": "project → clip_length", "problem": "clip_length must be a number: left out.", "choices": [], "chosen": "ok"}, {"id": "project.crop", "where": "project → crop", "problem": "Crop: top must be 0 to 90 %: its site's crop is used.", "choices": [], "chosen": "ok"}, {"id": "project.brand", "where": "project → brand", "problem": "Watermark: there's no saved watermark 'nope': left out.", "choices": [], "chosen": "ok"}, {"id": "project.audio", "where": "project → audio", "problem": "Sound: mode must be clips, music or mix: left out.", "choices": [], "chosen": "ok"}, {"id": "project.times", "where": "project → times", "problem": "Timed marks: timed marks must be a list of at most 8: its site's are used.", "choices": [], "chosen": "ok"}, {"id": "project.crops", "where": "project → crops", "problem": "Crop versions: A crop version's shape must be one of classic, landscape, pin, portrait, square, vertical. Left out.", "choices": [], "chosen": "ok"}, {"id": "project.caption_site", "where": "project → caption_site", "problem": "No caption site called “No caption site” in Connections → Captions: left out.", "choices": [], "chosen": "ok"}, {"id": "project.thumb_mode", "where": "project → thumb_mode", "problem": "thumb_mode must be template, pool or none: left out.", "choices": [], "chosen": "ok"}, {"id": "project.thumb_pool[1]", "where": "project → thumbnail pictures → Gf2 Twin", "problem": "Several of your images are called “Gf2 Twin”: the first is used unless you pick another.", "choices": [{"value": "<twin1>", "label": "Use “Gf2 Twin”"}, {"value": "<twin2>", "label": "Use “Gf2 Twin”"}, {"value": "skip", "label": "Leave it out"}], "chosen": "<twin1>"}, {"id": "project.thumb_pool[2]", "where": "project → thumbnail pictures → Missing pic", "problem": "There's no picture “Missing pic” in your images (Catalog → Images).", "choices": [{"value": "skip", "label": "Leave it out"}], "chosen": "skip"}, {"id": "project.yt_privacy", "where": "project → yt_privacy", "problem": "yt_privacy must be public, unlisted or private: left out.", "choices": [], "chosen": "ok"}, {"id": "project.yt_made_for_kids", "where": "project → yt_made_for_kids", "problem": "yt_made_for_kids must be true or false: left out.", "choices": [], "chosen": "ok"}, {"id": "project.accounts.instagram.nope", "where": "project → accounts", "problem": "No Instagram account “nope”: left out (connect it, then add it in Edit project).", "choices": [], "chosen": "ok"}, {"id": "project.template", "where": "project → template", "problem": "No template called “Talkng character” (Catalog → Templates).", "choices": [{"value": "use:talking-character", "label": "Use “Talking character”"}, {"value": "skip", "label": "Leave it out"}], "chosen": "use:talking-character"}, {"id": "project.voice_style", "where": "project → voice_style", "problem": "voice_style must be plain or expressive: left out.", "choices": [], "chosen": "ok"}, {"id": "project.templates[1]", "where": "project → templates → Nope tpl", "problem": "No template called “Nope tpl”.", "choices": [{"value": "skip", "label": "Leave it out"}], "chosen": "skip"}, {"id": "project.templates[2]", "where": "project → templates → Storry card", "problem": "No template called “Storry card”.", "choices": [{"value": "use:story-card", "label": "Use “Story card”"}, {"value": "skip", "label": "Leave it out"}], "chosen": "use:story-card"}, {"id": "project.videos[1]", "where": "project → videos → No such clip", "problem": "No video called “No such clip” in Catalog → Videos (add it there first): left out.", "choices": [], "chosen": "ok"}, {"id": "project.audios[1]", "where": "project → audios → Nope sound", "problem": "No sound called “Nope sound” in Catalog → Audios (add it there first): left out.", "choices": [], "chosen": "ok"}, {"id": "project.instructions[1]", "where": "project → instructions", "problem": "Give it a title of at most 100 characters. Left out.", "choices": [], "chosen": "ok"}, {"id": "project.styles.Gf2 New.new", "where": "project → styles → Gf2 New", "problem": "“Gf2 Bright” isn't one of your styles yet: it's added to User's instructions → Creation style.", "choices": [], "chosen": "ok"}, {"id": "project.styles.Gf2 Other", "where": "project → styles → Gf2 Other", "problem": "You have no Gf2 Other style called “Nope” (give {title, text} to add one): left out.", "choices": [], "chosen": "ok"}, {"id": "project.styles.", "where": "project → styles → ", "problem": "A header's name is 1 to 40 characters: left out.", "choices": [], "chosen": "ok"}, {"id": "project.styles.Gf2 Bad", "where": "project → styles → Gf2 Bad", "problem": "Give it a title of at most 100 characters. Left out.", "choices": [], "chosen": "ok"}, {"id": "project.emotions", "where": "project → emotions", "problem": "emotion 'x': speed is 0.5 to 2.0: left out.", "choices": [], "chosen": "ok"}, {"id": "project.images[3]", "where": "project → images[3]", "problem": "An image needs a name: left out.", "choices": [], "chosen": "ok"}, {"id": "project.images[4]", "where": "project → images[4]", "problem": "An image needs a name: left out.", "choices": [], "chosen": "ok"}, {"id": "project.images[5].kind", "where": "project → Wrong kind", "problem": "Its kind isn't character, place or thing: it's a thing.", "choices": [], "chosen": "ok"}, {"id": "project.images[7].gen", "where": "project → Bad gen", "problem": "Generate: pick what gets it (a picture search or a picture model on this Mac): kept without it.", "choices": [], "chosen": "ok"}, {"id": "project.images[1].picture", "where": "project → Ghost", "problem": "There's no picture “no such pic” in your images (Catalog → Images).", "choices": [{"value": "none", "label": "Add it without a picture (pick or make one later)"}, {"value": "skip-item", "label": "Leave this image out"}], "chosen": "none"}, {"id": "project.images[6].picture", "where": "project → Twin pic", "problem": "Several of your images are called “Gf2 Twin”: the first is used unless you pick another.", "choices": [{"value": "<twin1>", "label": "Use “Gf2 Twin”"}, {"value": "<twin2>", "label": "Use “Gf2 Twin”"}, {"value": "none", "label": "Add it without a picture (pick or make one later)"}, {"value": "skip-item", "label": "Leave this image out"}], "chosen": "<twin1>"}, {"id": "project.images[8].picture", "where": "project → Skipped", "problem": "There's no picture “Zzqx none” in your images (Catalog → Images).", "choices": [{"value": "none", "label": "Add it without a picture (pick or make one later)"}, {"value": "skip-item", "label": "Leave this image out"}], "chosen": "none"}, {"id": "videos[0].scenes[0].image_refs[1]", "where": "video 1 (First) → scene 1 → Nobody", "problem": "“Nobody” isn't one of this video's or project's images.", "choices": [{"value": "add", "label": "Add it as a new character (no picture yet)"}, {"value": "skip", "label": "Leave it out"}], "chosen": "add"}, {"id": "videos[0].scenes[0].images.place.own", "where": "video 1 (First) → scene 1 → place", "problem": "“Gf2 Scape” is one of your images (Catalog → Images), not this video's or its project's: a scene only shows the video's and project's own images.", "choices": [{"value": "add", "label": "Add it to this video's images"}, {"value": "skip", "label": "Leave it out of this scene"}], "chosen": "add"}, {"id": "videos[1].scenes[0].length", "where": "video 2 (Parked) → scene 1 → length", "problem": "length must be 0.5 to 600 seconds: left out.", "choices": [], "chosen": "ok"}, {"id": "videos[2]", "where": "video 3", "problem": "A video must be an object (the video format): left out.", "choices": [], "chosen": "ok"}, {"id": "videos[3].templates[0]", "where": "video 4 → templates → Zzqx", "problem": "No template called “Zzqx”.", "choices": [{"value": "skip", "label": "Leave it out"}], "chosen": "skip"}, {"id": "videos[3].scenes", "where": "video 4 → scenes", "problem": "scenes must be a list: left out.", "choices": [], "chosen": "ok"}]},
"project_import_choices": {"ok": true, "applied": false, "summary": {"project": "Gf2 Imported project ppppppppppppppppppppppppppppppppppppppppppppppppppppppppppp", "images_added": 6, "instructions": 1, "styles": 2, "videos": 3, "scenes": 3}, "issues": [{"id": "format", "where": "format", "problem": "It says it's “pixel-studios-projectx”, not a Pixel Studios project (pixel-studios-project): it's read as one anyway.", "choices": [], "chosen": "ok"}, {"id": "unknown:extra", "where": "extra", "problem": "Not a part of a project (project, images, videos), so it's left out.", "choices": [], "chosen": "ok"}, {"id": "project.mood", "where": "project → mood", "problem": "Not a setting of a project, so it's left out.", "choices": [], "chosen": "ok"}, {"id": "project.name.long", "where": "project → name", "problem": "Names are at most 80 characters: cut to 80.", "choices": [], "chosen": "ok"}, {"id": "project.site", "where": "project → site", "problem": "No video or clipping site called “Klingg” in Connections.", "choices": [{"value": "kling", "label": "Use Kling"}], "chosen": "kling"}, {"id": "project.topic", "where": "project → topic", "problem": "topic must be text (at most 5,000 characters): left out.", "choices": [], "chosen": "ok"}, {"id": "project.format", "where": "project → format", "problem": "format must be vertical or landscape: it's vertical.", "choices": [], "chosen": "ok"}, {"id": "project.color", "where": "project → color", "problem": "color must be like #6aa8ff: left out.", "choices": [], "chosen": "ok"}, {"id": "project.clip_length", "where": "project → clip_length", "problem": "clip_length must be a number: left out.", "choices": [], "chosen": "ok"}, {"id": "project.crop", "where": "project → crop", "problem": "Crop: top must be 0 to 90 %: its site's crop is used.", "choices": [], "chosen": "ok"}, {"id": "project.brand", "where": "project → brand", "problem": "Watermark: there's no saved watermark 'nope': left out.", "choices": [], "chosen": "ok"}, {"id": "project.audio", "where": "project → audio", "problem": "Sound: mode must be clips, music or mix: left out.", "choices": [], "chosen": "ok"}, {"id": "project.times", "where": "project → times", "problem": "Timed marks: timed marks must be a list of at most 8: its site's are used.", "choices": [], "chosen": "ok"}, {"id": "project.crops", "where": "project → crops", "problem": "Crop versions: A crop version's shape must be one of classic, landscape, pin, portrait, square, vertical. Left out.", "choices": [], "chosen": "ok"}, {"id": "project.caption_site", "where": "project → caption_site", "problem": "No caption site called “No caption site” in Connections → Captions: left out.", "choices": [], "chosen": "ok"}, {"id": "project.thumb_mode", "where": "project → thumb_mode", "problem": "thumb_mode must be template, pool or none: left out.", "choices": [], "chosen": "ok"}, {"id": "project.thumb_pool[1]", "where": "project → thumbnail pictures → Gf2 Twin", "problem": "Several of your images are called “Gf2 Twin”: the first is used unless you pick another.", "choices": [{"value": "<twin1>", "label": "Use “Gf2 Twin”"}, {"value": "<twin2>", "label": "Use “Gf2 Twin”"}, {"value": "skip", "label": "Leave it out"}], "chosen": "<twin1>"}, {"id": "project.thumb_pool[2]", "where": "project → thumbnail pictures → Missing pic", "problem": "There's no picture “Missing pic” in your images (Catalog → Images).", "choices": [{"value": "skip", "label": "Leave it out"}], "chosen": "skip"}, {"id": "project.yt_privacy", "where": "project → yt_privacy", "problem": "yt_privacy must be public, unlisted or private: left out.", "choices": [], "chosen": "ok"}, {"id": "project.yt_made_for_kids", "where": "project → yt_made_for_kids", "problem": "yt_made_for_kids must be true or false: left out.", "choices": [], "chosen": "ok"}, {"id": "project.accounts.instagram.nope", "where": "project → accounts", "problem": "No Instagram account “nope”: left out (connect it, then add it in Edit project).", "choices": [], "chosen": "ok"}, {"id": "project.template", "where": "project → template", "problem": "No template called “Talkng character” (Catalog → Templates).", "choices": [{"value": "use:talking-character", "label": "Use “Talking character”"}, {"value": "skip", "label": "Leave it out"}], "chosen": "use:talking-character"}, {"id": "project.voice_style", "where": "project → voice_style", "problem": "voice_style must be plain or expressive: left out.", "choices": [], "chosen": "ok"}, {"id": "project.templates[1]", "where": "project → templates → Nope tpl", "problem": "No template called “Nope tpl”.", "choices": [{"value": "skip", "label": "Leave it out"}], "chosen": "skip"}, {"id": "project.templates[2]", "where": "project → templates → Storry card", "problem": "No template called “Storry card”.", "choices": [{"value": "use:story-card", "label": "Use “Story card”"}, {"value": "skip", "label": "Leave it out"}], "chosen": "skip"}, {"id": "project.videos[1]", "where": "project → videos → No such clip", "problem": "No video called “No such clip” in Catalog → Videos (add it there first): left out.", "choices": [], "chosen": "ok"}, {"id": "project.audios[1]", "where": "project → audios → Nope sound", "problem": "No sound called “Nope sound” in Catalog → Audios (add it there first): left out.", "choices": [], "chosen": "ok"}, {"id": "project.instructions[1]", "where": "project → instructions", "problem": "Give it a title of at most 100 characters. Left out.", "choices": [], "chosen": "ok"}, {"id": "project.styles.Gf2 New.new", "where": "project → styles → Gf2 New", "problem": "“Gf2 Bright” isn't one of your styles yet: it's added to User's instructions → Creation style.", "choices": [], "chosen": "ok"}, {"id": "project.styles.Gf2 Other", "where": "project → styles → Gf2 Other", "problem": "You have no Gf2 Other style called “Nope” (give {title, text} to add one): left out.", "choices": [], "chosen": "ok"}, {"id": "project.styles.", "where": "project → styles → ", "problem": "A header's name is 1 to 40 characters: left out.", "choices": [], "chosen": "ok"}, {"id": "project.styles.Gf2 Bad", "where": "project → styles → Gf2 Bad", "problem": "Give it a title of at most 100 characters. Left out.", "choices": [], "chosen": "ok"}, {"id": "project.emotions", "where": "project → emotions", "problem": "emotion 'x': speed is 0.5 to 2.0: left out.", "choices": [], "chosen": "ok"}, {"id": "project.images[3]", "where": "project → images[3]", "problem": "An image needs a name: left out.", "choices": [], "chosen": "ok"}, {"id": "project.images[4]", "where": "project → images[4]", "problem": "An image needs a name: left out.", "choices": [], "chosen": "ok"}, {"id": "project.images[5].kind", "where": "project → Wrong kind", "problem": "Its kind isn't character, place or thing: it's a thing.", "choices": [], "chosen": "ok"}, {"id": "project.images[7].gen", "where": "project → Bad gen", "problem": "Generate: pick what gets it (a picture search or a picture model on this Mac): kept without it.", "choices": [], "chosen": "ok"}, {"id": "project.images[1].picture", "where": "project → Ghost", "problem": "There's no picture “no such pic” in your images (Catalog → Images).", "choices": [{"value": "none", "label": "Add it without a picture (pick or make one later)"}, {"value": "skip-item", "label": "Leave this image out"}], "chosen": "skip-item"}, {"id": "project.images[6].picture", "where": "project → Twin pic", "problem": "Several of your images are called “Gf2 Twin”: the first is used unless you pick another.", "choices": [{"value": "<twin1>", "label": "Use “Gf2 Twin”"}, {"value": "<twin2>", "label": "Use “Gf2 Twin”"}, {"value": "none", "label": "Add it without a picture (pick or make one later)"}, {"value": "skip-item", "label": "Leave this image out"}], "chosen": "<twin1>"}, {"id": "project.images[8].picture", "where": "project → Skipped", "problem": "There's no picture “Zzqx none” in your images (Catalog → Images).", "choices": [{"value": "none", "label": "Add it without a picture (pick or make one later)"}, {"value": "skip-item", "label": "Leave this image out"}], "chosen": "none"}, {"id": "videos[0].scenes[0].image_refs[1]", "where": "video 1 (First) → scene 1 → Nobody", "problem": "“Nobody” isn't one of this video's or project's images.", "choices": [{"value": "add", "label": "Add it as a new character (no picture yet)"}, {"value": "skip", "label": "Leave it out"}], "chosen": "skip"}, {"id": "videos[0].scenes[0].images.place.own", "where": "video 1 (First) → scene 1 → place", "problem": "“Gf2 Scape” is one of your images (Catalog → Images), not this video's or its project's: a scene only shows the video's and project's own images.", "choices": [{"value": "add", "label": "Add it to this video's images"}, {"value": "skip", "label": "Leave it out of this scene"}], "chosen": "add"}, {"id": "videos[1].scenes[0].length", "where": "video 2 (Parked) → scene 1 → length", "problem": "length must be 0.5 to 600 seconds: left out.", "choices": [], "chosen": "ok"}, {"id": "videos[2]", "where": "video 3", "problem": "A video must be an object (the video format): left out.", "choices": [], "chosen": "ok"}, {"id": "videos[3].templates[0]", "where": "video 4 → templates → Zzqx", "problem": "No template called “Zzqx”.", "choices": [{"value": "skip", "label": "Leave it out"}], "chosen": "skip"}, {"id": "videos[3].scenes", "where": "video 4 → scenes", "problem": "scenes must be a list: left out.", "choices": [], "chosen": "ok"}]},
"project_import_small": [[400, {"error": "A project needs its settings in \"project\": {name, site, …} (see the format: /project-format.json)."}], [400, {"error": "That's one video, not a project: import it in a video's editor (⤓ Import), or put it in a project's videos list."}], [400, {"error": "That isn't JSON: Expected key at 1"}], [400, {"error": "doc must be a JSON object: a project (see the format: /project-format.json)"}], [200, {"ok": true, "applied": false, "summary": {}, "issues": [{"id": "project.name", "where": "project → name", "problem": "A project needs a name.", "choices": [], "chosen": "ok"}], "blocked": "The project needs a name and a site."}], [200, {"ok": true, "applied": false, "summary": {"project": "X", "images_added": 0, "instructions": 0, "styles": 0, "videos": 0, "scenes": 0}, "issues": [{"id": "project.site", "where": "project → site", "problem": "A project needs its video site (or clipping site): pick one.", "choices": [{"value": "kling", "label": "Use Kling"}, {"value": "seedance-dreamina", "label": "Use Seedance (Dreamina)"}, {"value": "pixverse", "label": "Use PixVerse"}, {"value": "hailuo-minimax", "label": "Use Hailuo (MiniMax)"}, {"value": "google-flow-veo", "label": "Use Google Flow (Veo)"}, {"value": "google-vids", "label": "Use Google Vids"}], "chosen": "kling"}]}], [200, {"ok": true, "applied": false, "summary": {"project": "X", "images_added": 0, "instructions": 0, "styles": 0, "videos": 0, "scenes": 0}, "issues": [{"id": "project.site", "where": "project → site", "problem": "No video or clipping site called “Klingg” in Connections.", "choices": [{"value": "kling", "label": "Use Kling"}], "chosen": "kling"}]}], [200, {"ok": true, "applied": false, "summary": {"project": "X", "images_added": 0, "instructions": 0, "styles": 0, "videos": 0, "scenes": 0}, "issues": [{"id": "images", "where": "images", "problem": "images must be a list of {name, kind, notes, picture}: left out.", "choices": [], "chosen": "ok"}, {"id": "videos", "where": "videos", "problem": "videos must be a list of videos (each in the video format): left out.", "choices": [], "chosen": "ok"}]}], [200, {"ok": true, "applied": false, "summary": {"project": "X", "images_added": 0, "instructions": 0, "styles": 0, "videos": 200, "scenes": 0}, "issues": [{"id": "videos.max", "where": "videos", "problem": "At most 200 videos at once: the ones after the 200th are left out.", "choices": [], "chosen": "ok"}]}]],
"project_import_apply": {"ok": true, "applied": true, "summary": {"project": "Gf2 Imported project ppppppppppppppppppppppppppppppppppppppppppppppppppppppppppp", "images_added": 7, "instructions": 1, "styles": 2, "videos": 3, "video_ids": ["<preel0>", "<preel1>", "<preel2>"]}, "issues": [{"id": "format", "where": "format", "problem": "It says it's “pixel-studios-projectx”, not a Pixel Studios project (pixel-studios-project): it's read as one anyway.", "choices": [], "chosen": "ok"}, {"id": "unknown:extra", "where": "extra", "problem": "Not a part of a project (project, images, videos), so it's left out.", "choices": [], "chosen": "ok"}, {"id": "project.mood", "where": "project → mood", "problem": "Not a setting of a project, so it's left out.", "choices": [], "chosen": "ok"}, {"id": "project.name.long", "where": "project → name", "problem": "Names are at most 80 characters: cut to 80.", "choices": [], "chosen": "ok"}, {"id": "project.site", "where": "project → site", "problem": "No video or clipping site called “Klingg” in Connections.", "choices": [{"value": "kling", "label": "Use Kling"}], "chosen": "kling"}, {"id": "project.topic", "where": "project → topic", "problem": "topic must be text (at most 5,000 characters): left out.", "choices": [], "chosen": "ok"}, {"id": "project.format", "where": "project → format", "problem": "format must be vertical or landscape: it's vertical.", "choices": [], "chosen": "ok"}, {"id": "project.color", "where": "project → color", "problem": "color must be like #6aa8ff: left out.", "choices": [], "chosen": "ok"}, {"id": "project.clip_length", "where": "project → clip_length", "problem": "clip_length must be a number: left out.", "choices": [], "chosen": "ok"}, {"id": "project.crop", "where": "project → crop", "problem": "Crop: top must be 0 to 90 %: its site's crop is used.", "choices": [], "chosen": "ok"}, {"id": "project.brand", "where": "project → brand", "problem": "Watermark: there's no saved watermark 'nope': left out.", "choices": [], "chosen": "ok"}, {"id": "project.audio", "where": "project → audio", "problem": "Sound: mode must be clips, music or mix: left out.", "choices": [], "chosen": "ok"}, {"id": "project.times", "where": "project → times", "problem": "Timed marks: timed marks must be a list of at most 8: its site's are used.", "choices": [], "chosen": "ok"}, {"id": "project.crops", "where": "project → crops", "problem": "Crop versions: A crop version's shape must be one of classic, landscape, pin, portrait, square, vertical. Left out.", "choices": [], "chosen": "ok"}, {"id": "project.caption_site", "where": "project → caption_site", "problem": "No caption site called “No caption site” in Connections → Captions: left out.", "choices": [], "chosen": "ok"}, {"id": "project.thumb_mode", "where": "project → thumb_mode", "problem": "thumb_mode must be template, pool or none: left out.", "choices": [], "chosen": "ok"}, {"id": "project.thumb_pool[1]", "where": "project → thumbnail pictures → Gf2 Twin", "problem": "Several of your images are called “Gf2 Twin”: the first is used unless you pick another.", "choices": [{"value": "<twin1>", "label": "Use “Gf2 Twin”"}, {"value": "<twin2>", "label": "Use “Gf2 Twin”"}, {"value": "skip", "label": "Leave it out"}], "chosen": "<twin1>"}, {"id": "project.thumb_pool[2]", "where": "project → thumbnail pictures → Missing pic", "problem": "There's no picture “Missing pic” in your images (Catalog → Images).", "choices": [{"value": "skip", "label": "Leave it out"}], "chosen": "skip"}, {"id": "project.yt_privacy", "where": "project → yt_privacy", "problem": "yt_privacy must be public, unlisted or private: left out.", "choices": [], "chosen": "ok"}, {"id": "project.yt_made_for_kids", "where": "project → yt_made_for_kids", "problem": "yt_made_for_kids must be true or false: left out.", "choices": [], "chosen": "ok"}, {"id": "project.accounts.instagram.nope", "where": "project → accounts", "problem": "No Instagram account “nope”: left out (connect it, then add it in Edit project).", "choices": [], "chosen": "ok"}, {"id": "project.template", "where": "project → template", "problem": "No template called “Talkng character” (Catalog → Templates).", "choices": [{"value": "use:talking-character", "label": "Use “Talking character”"}, {"value": "skip", "label": "Leave it out"}], "chosen": "use:talking-character"}, {"id": "project.voice_style", "where": "project → voice_style", "problem": "voice_style must be plain or expressive: left out.", "choices": [], "chosen": "ok"}, {"id": "project.templates[1]", "where": "project → templates → Nope tpl", "problem": "No template called “Nope tpl”.", "choices": [{"value": "skip", "label": "Leave it out"}], "chosen": "skip"}, {"id": "project.templates[2]", "where": "project → templates → Storry card", "problem": "No template called “Storry card”.", "choices": [{"value": "use:story-card", "label": "Use “Story card”"}, {"value": "skip", "label": "Leave it out"}], "chosen": "use:story-card"}, {"id": "project.videos[1]", "where": "project → videos → No such clip", "problem": "No video called “No such clip” in Catalog → Videos (add it there first): left out.", "choices": [], "chosen": "ok"}, {"id": "project.audios[1]", "where": "project → audios → Nope sound", "problem": "No sound called “Nope sound” in Catalog → Audios (add it there first): left out.", "choices": [], "chosen": "ok"}, {"id": "project.instructions[1]", "where": "project → instructions", "problem": "Give it a title of at most 100 characters. Left out.", "choices": [], "chosen": "ok"}, {"id": "project.styles.Gf2 New.new", "where": "project → styles → Gf2 New", "problem": "“Gf2 Bright” isn't one of your styles yet: it's added to User's instructions → Creation style.", "choices": [], "chosen": "ok"}, {"id": "project.styles.Gf2 Other", "where": "project → styles → Gf2 Other", "problem": "You have no Gf2 Other style called “Nope” (give {title, text} to add one): left out.", "choices": [], "chosen": "ok"}, {"id": "project.styles.", "where": "project → styles → ", "problem": "A header's name is 1 to 40 characters: left out.", "choices": [], "chosen": "ok"}, {"id": "project.styles.Gf2 Bad", "where": "project → styles → Gf2 Bad", "problem": "Give it a title of at most 100 characters. Left out.", "choices": [], "chosen": "ok"}, {"id": "project.emotions", "where": "project → emotions", "problem": "emotion 'x': speed is 0.5 to 2.0: left out.", "choices": [], "chosen": "ok"}, {"id": "project.images[3]", "where": "project → images[3]", "problem": "An image needs a name: left out.", "choices": [], "chosen": "ok"}, {"id": "project.images[4]", "where": "project → images[4]", "problem": "An image needs a name: left out.", "choices": [], "chosen": "ok"}, {"id": "project.images[5].kind", "where": "project → Wrong kind", "problem": "Its kind isn't character, place or thing: it's a thing.", "choices": [], "chosen": "ok"}, {"id": "project.images[7].gen", "where": "project → Bad gen", "problem": "Generate: pick what gets it (a picture search or a picture model on this Mac): kept without it.", "choices": [], "chosen": "ok"}, {"id": "project.images[1].picture", "where": "project → Ghost", "problem": "There's no picture “no such pic” in your images (Catalog → Images).", "choices": [{"value": "none", "label": "Add it without a picture (pick or make one later)"}, {"value": "skip-item", "label": "Leave this image out"}], "chosen": "none"}, {"id": "project.images[6].picture", "where": "project → Twin pic", "problem": "Several of your images are called “Gf2 Twin”: the first is used unless you pick another.", "choices": [{"value": "<twin1>", "label": "Use “Gf2 Twin”"}, {"value": "<twin2>", "label": "Use “Gf2 Twin”"}, {"value": "none", "label": "Add it without a picture (pick or make one later)"}, {"value": "skip-item", "label": "Leave this image out"}], "chosen": "<twin1>"}, {"id": "project.images[8].picture", "where": "project → Skipped", "problem": "There's no picture “Zzqx none” in your images (Catalog → Images).", "choices": [{"value": "none", "label": "Add it without a picture (pick or make one later)"}, {"value": "skip-item", "label": "Leave this image out"}], "chosen": "none"}, {"id": "videos[2]", "where": "video 3", "problem": "A video must be an object (the video format): left out.", "choices": [], "chosen": "ok"}], "project": {"id": "<imported-project>", "created": "<time>", "format": "vertical", "voice_style": "expressive", "crop": {"top": 0.0, "bottom": 5.0, "left": 0.0, "right": 0.0, "lock": false}, "trim": {"start": 0.0, "end": 0.0}, "times": [], "name": "Gf2 Imported project ppppppppppppppppppppppppppppppppppppppppppppppppppppppppppp", "description": "d", "site": "kling", "thumb_pool": ["<hero>", "<twin1>"], "yt_category": "22", "yt_synthetic": true, "accounts": {"instagram": [], "youtube": []}, "language": "hinglish", "subtitles": true, "template": "talking-character", "videos": [{"id": "<id1>", "name": "Gf2 Sky", "notes": "", "video": "<sky>", "created": "<time>"}], "voices": [{"name": "Narrator", "default": true, "id": "<id2>"}], "audios": ["<tune>"], "templates": ["talking-character", "story-card"], "yt_thumb": {"color": "#ffffff"}, "styles": {"Gf2 Tone": "<style>", "Gf2 New": "<new-style>"}, "images": [{"id": "<pimg:Hero>", "created": "<time>", "image": "media/images/project-images/<imported-project>/hero-<hex>.svg", "kind": "character", "name": "Hero", "notes": "", "library": "<hero>"}, {"id": "<pimg:Ghost>", "created": "<time>", "image": "", "kind": "character", "name": "Ghost", "notes": ""}, {"id": "<pimg:Plain>", "created": "<time>", "image": "", "kind": "character", "name": "Plain", "notes": ""}, {"id": "<pimg:Wrong kind>", "created": "<time>", "image": "", "kind": "thing", "name": "Wrong kind", "notes": ""}, {"id": "<pimg:Twin pic>", "created": "<time>", "image": "media/images/project-images/<imported-project>/twin-pic-<hex>.svg", "kind": "character", "name": "Twin pic", "notes": "", "library": "<twin1>"}, {"id": "<pimg:Bad gen>", "created": "<time>", "image": "", "kind": "character", "name": "Bad gen", "notes": ""}, {"id": "<pimg:Skipped>", "created": "<time>", "image": "", "kind": "character", "name": "Skipped", "notes": ""}]}},
"project_import_project": {"id": "<imported-project>", "created": "<time>", "format": "vertical", "voice_style": "expressive", "crop": {"top": 0.0, "bottom": 5.0, "left": 0.0, "right": 0.0, "lock": false}, "trim": {"start": 0.0, "end": 0.0}, "times": [], "name": "Gf2 Imported project ppppppppppppppppppppppppppppppppppppppppppppppppppppppppppp", "description": "d", "site": "kling", "thumb_pool": ["<hero>", "<twin1>"], "yt_category": "22", "yt_synthetic": true, "accounts": {"instagram": [], "youtube": []}, "language": "hinglish", "subtitles": true, "template": "talking-character", "videos": [{"id": "<id1>", "name": "Gf2 Sky", "notes": "", "video": "<sky>", "created": "<time>"}], "voices": [{"name": "Narrator", "default": true, "id": "<id2>"}], "audios": ["<tune>"], "templates": ["talking-character", "story-card"], "yt_thumb": {"color": "#ffffff"}, "styles": {"Gf2 Tone": "<style>", "Gf2 New": "<new-style>"}, "images": [{"id": "<pimg:Hero>", "created": "<time>", "image": "media/images/project-images/<imported-project>/hero-<hex>.svg", "kind": "character", "name": "Hero", "notes": "", "library": "<hero>", "file": "user-data/media/images/project-images/<imported-project>/hero-<hex>.svg"}, {"id": "<pimg:Ghost>", "created": "<time>", "image": "", "kind": "character", "name": "Ghost", "notes": "", "file": ""}, {"id": "<pimg:Plain>", "created": "<time>", "image": "", "kind": "character", "name": "Plain", "notes": "", "file": ""}, {"id": "<pimg:Wrong kind>", "created": "<time>", "image": "", "kind": "thing", "name": "Wrong kind", "notes": "", "file": ""}, {"id": "<pimg:Twin pic>", "created": "<time>", "image": "media/images/project-images/<imported-project>/twin-pic-<hex>.svg", "kind": "character", "name": "Twin pic", "notes": "", "library": "<twin1>", "file": "user-data/media/images/project-images/<imported-project>/twin-pic-<hex>.svg"}, {"id": "<pimg:Bad gen>", "created": "<time>", "image": "", "kind": "character", "name": "Bad gen", "notes": "", "file": ""}, {"id": "<pimg:Skipped>", "created": "<time>", "image": "", "kind": "character", "name": "Skipped", "notes": "", "file": ""}]},
"project_import_reels": [{"id": "<preel0>", "folder": "first--<hex>", "project": "<imported-project>", "title": "First", "stage": "making", "created": "<time>", "final": "", "script": "", "images": [{"id": "<id1>", "created": "<time>", "image": "", "kind": "character", "name": "Nobody", "notes": "", "file": ""}, {"id": "<id2>", "created": "<time>", "image": "work/reels/first--<hex>/images/gf2-scape-<hex>.svg", "kind": "place", "name": "Gf2 Scape", "notes": "", "library": "<scape>", "file": "user-data/work/reels/first--<hex>/images/gf2-scape-<hex>.svg"}], "phase": "in progress", "kind": "generation", "project_id": "<imported-project>", "gen_due": [], "format": "vertical", "clips": [{"id": "<preel0clip0>", "prompt": "", "status": "new", "original": "", "error": "", "name": "Clip 1", "narration": "Ek", "voice_pick": "pv-<hex>", "images": {"place": "<scape>", "characters": ["<pimg:Hero>", "<pimg:Plain>", "<id1>"]}, "maker_effective": "site", "camera_effective": "", "template_effective": "talking-character", "sound_effective": "soft-devotional", "template_check": ["shows only 1 character (3 ticked)", "Plain has no picture yet", "Nobody has no picture yet"], "full_prompt": ". Keep these consistent: Hero (character); Plain (character); Nobody (character)", "file": "", "original_file": ""}, {"id": "<preel0clip1>", "prompt": "second idea", "status": "new", "original": "", "error": "", "name": "Clip 2", "maker_effective": "site", "camera_effective": "", "template_effective": "talking-character", "sound_effective": "soft-devotional", "template_check": ["needs 1 character, has 0", "needs a place"], "full_prompt": "second idea", "file": "", "original_file": ""}], "final_file": "", "audio_effective": null, "captions_off": false, "setup": {"language": "hinglish", "voice": "", "subtitles": true, "template": "talking-character", "music_mood": "", "maker": "site", "camera": "", "voice_style": "expressive", "voice_model": "", "voice_volume": 100.0, "loudness": "off"}, "final_versions": [], "versions_missing": [], "downloads_folder": "downloads/kling/first--<hex>", "publish": {"instagram": {}, "youtube": {}}, "youtube_kind": "short"}, {"id": "<preel1>", "folder": "parked--<hex>", "project": "<imported-project>", "title": "Parked", "stage": "script", "created": "<time>", "final": "", "script": "Just a script", "images": [{"id": "<id1>", "created": "<time>", "image": "", "kind": "character", "name": "Hero", "notes": "", "file": ""}], "phase": "script", "kind": "generation", "project_id": "<imported-project>", "gen_due": [], "format": "vertical", "clips": [{"id": "<preel1clip0>", "prompt": "", "status": "new", "original": "", "error": "", "name": "Clip 1", "narration": "Do", "maker_effective": "site", "camera_effective": "", "template_effective": "talking-character", "sound_effective": "soft-devotional", "template_check": ["needs 1 character, has 0", "needs a place"], "full_prompt": "", "file": "", "original_file": ""}], "final_file": "", "audio_effective": null, "captions_off": false, "setup": {"language": "hinglish", "voice": "", "subtitles": true, "template": "talking-character", "music_mood": "", "maker": "site", "camera": "", "voice_style": "expressive", "voice_model": "", "voice_volume": 100.0, "loudness": "off"}, "final_versions": [], "versions_missing": [], "downloads_folder": "downloads/kling/parked--<hex>", "publish": {"instagram": {}, "youtube": {}}, "youtube_kind": "short"}, {"id": "<preel2>", "folder": "video-4--<hex>", "project": "<imported-project>", "title": "Video 4", "stage": "making", "created": "<time>", "final": "", "script": "", "phase": "in progress", "kind": "generation", "project_id": "<imported-project>", "gen_due": [], "format": "vertical", "clips": [], "final_file": "", "audio_effective": null, "captions_off": false, "setup": {"language": "hinglish", "voice": "", "subtitles": true, "template": "talking-character", "music_mood": "", "maker": "site", "camera": "", "voice_style": "expressive", "voice_model": "", "voice_volume": 100.0, "loudness": "off"}, "final_versions": [], "versions_missing": [], "downloads_folder": "downloads/kling/video-4--<hex>", "publish": {"instagram": {}, "youtube": {}}, "youtube_kind": "short"}],
""".strip().rstrip(",") + "}")


def t_review_fixes(ctx):
    """Code review 2026-12-02, fixes 2, 4 and 8: a cast member's own settings are checked (a colour is #rrggbb); a
    refused template save changes nothing; caption cards, video cards, local model entries and a clip's replaced video
    go to Recently deleted (and come back)."""
    t = ok("/api/templates", {"name": "TEST rv tpl", "from": "story-card"})
    # 2: a thing's backing colour with markup, a character's setting out of range: refused
    st, d = call("POST", "/api/templates", {"id": t["id"], "cast": {"things": {"count": 1, "items": [{"settings": {"backing": "card", "backing_colour": 'red"><img src=x onerror=alert(1)>'}}]}}})
    assert st == 400 and "colour" in d["error"], d
    st, d = call("POST", "/api/templates", {"id": t["id"], "cast": {"things": {"count": 1, "items": [{"settings": {"amount": -5}}]}}})
    assert st == 400 and "number" in d["error"], d
    st, d = call("POST", "/api/templates", {"id": t["id"], "cast": {"characters": [{"settings": {"bob": 999}}]}})
    assert st == 400 and "number" in d["error"], d
    st, d = call("POST", "/api/templates", {"id": t["id"], "cast": {"characters": [{"settings": {"nonsense": 1}}]}})
    assert st == 400, d
    good = ok("/api/templates", {"id": t["id"], "cast": {"characters": [{"settings": {"bob": 3}}], "things": {"count": 1, "items": [{"settings": {"backing": "card", "backing_colour": "#ffcc00", "amount": 5}}]}}})
    assert good["cast"]["things"]["items"][0]["settings"]["backing_colour"] == "#ffcc00", good["cast"]
    # 4: a refused save leaves the template as it was (it used to be renamed anyway)
    st, d = call("POST", "/api/templates", {"id": t["id"], "name": "TEST rv renamed", "cast": {"characters": [{"x": 999}]}})
    assert st == 400, d
    now = next(x for x in state()["templates"]["templates"] if x["id"] == t["id"])
    assert now["name"] == "TEST rv tpl" and now["cast"] == good["cast"], now
    ok(f"/api/templates/{t['id']}", method="DELETE")
    bin_of = lambda kind, name: next((x for x in ok("/api/bin", method="GET")["items"] if x["kind"] == kind and x["name"] == name), None)
    # 8: a caption card goes to Recently deleted and comes back
    cap = ok("/api/library", {"kind": "caption", "name": "TEST rv caption", "text": "Follow for more"})
    ok(f"/api/library/{cap['id']}", method="DELETE")
    it = bin_of("library", "TEST rv caption")
    assert it and not any(x["id"] == cap["id"] for x in state()["library"]), it
    ok("/api/bin/restore", {"ids": [it["id"]]})
    assert any(x["id"] == cap["id"] for x in state()["library"])
    ok(f"/api/library/{cap['id']}", method="DELETE")
    # 8: a local model entry
    (Path(ctx["data"]) / "models" / "rv-model").mkdir(parents=True, exist_ok=True)
    lm = ok("/api/local-models", {"folder": "rv-model", "name": "TEST rv model", "role": "voice", "type": "service", "start": "true", "port": 8461, "health": "/health", "idle_minutes": 10, "start_timeout": 30, "languages": ["en"], "voices": []})
    ok(f"/api/local-models/{lm['id']}", method="DELETE")
    it = bin_of("local-model", "TEST rv model")
    assert it, "local model entry not in Recently deleted"
    ok("/api/bin/restore", {"ids": [it["id"]]})
    assert any(x["id"] == lm["id"] for x in state()["local_models"])
    ok(f"/api/local-models/{lm['id']}", method="DELETE")
    # 8: a video card: kept, and the scene showing it as its background stops naming it
    pr = ok("/api/projects", {"name": "TEST rv p", "topic": "t", "site": "kling", "format": "vertical", "template": "story-card"})
    r = new_reel(pr["id"], "TEST rv v", ("a",))
    cid = r["clips"][0]["id"]
    cat = next((v for v in state()["videos"]), None)
    vc = ok(f"/api/reels/{r['id']}/videos", {"name": "TEST rv card", **({"video": cat["id"]} if cat else {})})
    if cat:
        ok(f"/api/reels/{r['id']}/clips/{cid}", {"bg": {"video": vc["id"], "start": 0.5}})
    ok(f"/api/reels/{r['id']}/videos/{vc['id']}", method="DELETE")
    it = bin_of("video-card", "TEST rv card")
    assert it, "video card not in Recently deleted"
    c = next(x for x in reel(r["id"])["clips"] if x["id"] == cid)
    assert (c.get("bg") or {}).get("video") != vc["id"], c.get("bg")
    if cat:
        assert c["bg"] == {"start": 0.5}, c["bg"]
        ok(f"/api/reels/{r['id']}/clips/{cid}", {"bg": {"start": 0.25}})   # its next BG save works (it used to be refused)
    ok("/api/bin/restore", {"ids": [it["id"]]})
    assert any(x["id"] == vc["id"] for x in reel(r["id"])["videos"])
    # 8: a clip's video replaced: the old one goes to Recently deleted, after the new one is in
    tmp = Path(ctx["data"]).parent
    first, second = make_video(tmp / "rv-a.mp4", 360, 640, 1), make_video(tmp / "rv-b.mp4", 360, 640, 2)
    import_and_wait(r, 0, first)
    old = next(x for x in reel(r["id"])["clips"] if x["id"] == cid)["original"]
    import_and_wait(r, 0, second)
    new = next(x for x in reel(r["id"])["clips"] if x["id"] == cid)["original"]
    assert (Path(ctx["data"]) / new).exists() and not (Path(ctx["data"]) / old).exists() or old == new, (old, new)
    it = next((x for x in ok("/api/bin", method="GET")["items"] if x["kind"] == "file" and old in x["files"]), None)
    assert it, "the replaced video isn't in Recently deleted"
    ok(f"/api/reels/{r['id']}", method="DELETE")
    ok(f"/api/projects/{pr['id']}", method="DELETE")


def t_examples_kept(ctx):
    """Code review 2026-12-02, fix 1: the example projects are put in once, into an empty projects folder; a restart
    keeps your changes to them (it used to write them back as shipped on every start)."""
    port = 8789
    if call_on(port, "GET", "/api/state")[0] != 0:
        raise AssertionError(f"port {port} is busy")
    data = Path(ctx["data"]).parent / "examples-data"
    env = {**os.environ, "PIXEL_STUDIOS_DATA": str(data), "PIXEL_STUDIOS_PORT": str(port), "PIXEL_STUDIOS_SETTINGS": str(Path(ctx["data"]).parent / "settings.txt")}

    def run(fn):
        log = open(data.parent / "examples-server.log", "a")
        proc = subprocess.Popen(SERVERS["java"], cwd=ROOT, env=env, stdout=log, stderr=subprocess.STDOUT, start_new_session=True)
        try:
            wait(lambda: call_on(port, "GET", "/api/state")[0] == 200 or proc.poll() is not None, "second server start", 120)
            return fn()
        finally:
            os.killpg(proc.pid, signal.SIGTERM)
            proc.wait(15)
            log.close()

    def first():
        st, s = call_on(port, "GET", "/api/state")
        ids = {p["id"] for p in s["projects"]}
        assert {"anime-shorts", "cinematic-nature", "funny-animals"} <= ids, ids
        st, d = call_on(port, "POST", "/api/projects", {"id": "anime-shorts", "description": "TEST mine now"})
        assert st == 200, d
        st, d = call_on(port, "DELETE", "/api/projects/funny-animals")
        assert st == 200, d
    run(first)
    settings = json.loads(next(data.rglob("settings.json")).read_text())
    assert settings.get("project_examples") is True, settings

    def second():
        st, s = call_on(port, "GET", "/api/state")
        ps = {p["id"]: p for p in s["projects"]}
        assert ps["anime-shorts"].get("description") == "TEST mine now", ps["anime-shorts"].get("description")
        assert "funny-animals" not in ps, "a deleted example project came back"
    run(second)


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


def t_review_fixes_2(ctx):
    """Code review 2026-12-02, fixes 9, 10, 12 and 16: only web links from Openverse; only the studio's own page (its
    port too) and JSON sent as JSON; ids that name files are plain; a title cut at an emoji still makes files."""
    # 9: links that aren't web addresses are dropped
    res = ok("/api/openverse/images/search?q=jslink", method="GET")["results"][0]
    assert res["landing"] == "" and res["license_url"] == "" and res["creator_url"] == "", res
    # 10: a page from another port on this Mac is not the studio; a body that isn't sent as JSON is refused
    assert call("POST", "/api/library", {"kind": "caption", "name": "TEST rv2 a", "text": "x"}, {"Origin": "http://localhost:9999"})[0] == 403
    assert call("POST", "/api/library", {"kind": "caption", "name": "TEST rv2 b", "text": "x"}, {"Origin": "http://evil.example"})[0] == 403
    own = call("POST", "/api/library", {"kind": "caption", "name": "TEST rv2 c", "text": "x"}, {"Origin": f"http://127.0.0.1:{PORT}"})
    assert own[0] == 200, own
    ok(f"/api/library/{own[1]['id']}", method="DELETE")
    req = urllib.request.Request(B + "/api/library", data=json.dumps({"kind": "caption", "name": "TEST rv2 d", "text": "x"}).encode(),
                                 headers={"Content-Type": "text/plain; x=json"}, method="POST")
    try:
        urllib.request.urlopen(req, timeout=10); st = 200
    except urllib.error.HTTPError as e:
        st = e.code
    assert st == 415, st
    assert not any(x["name"] == "TEST rv2 d" for x in state()["library"])
    # 12: ids that name files: letters, digits, - and _ only
    st, d = call("POST", "/api/sites", {"id": "../../rv2-site", "name": "RV2", "url": "https://example.org/x"})
    assert st == 400, d
    st, d = call("POST", "/api/projects", {"id": "../rv2", "name": "RV2", "topic": "t", "site": "kling", "format": "vertical"})
    assert st == 400, d
    assert not (Path(ctx["data"]) / "rv2-site.json").exists() and not any(Path(ctx["data"]).rglob("rv2.json"))
    # 16: a title whose 60th character is half of an emoji: its clip's file is still made
    pr = ok("/api/projects", {"name": "TEST rv2 p", "topic": "t", "site": "kling", "format": "vertical"})
    title = "a" * 59 + "\U0001F406 part 2"
    r = new_reel(pr["id"], title, ("a",))
    c = import_and_wait(r, 0, ctx["videos"]["tall"])
    assert (Path(ctx["data"]) / c["original"]).exists(), c["original"]
    ok(f"/api/reels/{r['id']}", method="DELETE")
    ok(f"/api/projects/{pr['id']}", method="DELETE")


def t_damaged_scene(ctx):
    """Code review 2026-12-02, fix 15: a scene file that can't be read comes back from its latest saved version; with no
    version that reads, its id stays in the video's order, so a later save doesn't drop it."""
    port = 8788
    if call_on(port, "GET", "/api/state")[0] != 0:
        raise AssertionError(f"port {port} is busy")
    data = Path(ctx["data"]).parent / "damaged-data"
    env = {**os.environ, "PIXEL_STUDIOS_DATA": str(data), "PIXEL_STUDIOS_PORT": str(port), "PIXEL_STUDIOS_SETTINGS": str(Path(ctx["data"]).parent / "settings.txt")}

    def run(fn):
        log = open(data.parent / "damaged-server.log", "a")
        proc = subprocess.Popen(SERVERS["java"], cwd=ROOT, env=env, stdout=log, stderr=subprocess.STDOUT, start_new_session=True)
        try:
            wait(lambda: call_on(port, "GET", "/api/state")[0] == 200 or proc.poll() is not None, "second server start", 120)
            return fn()
        finally:
            os.killpg(proc.pid, signal.SIGTERM)
            proc.wait(15)
            log.close()

    made = {}

    def first():
        st, r = call_on(port, "POST", "/api/reels", {"project_id": "anime-shorts", "title": "TEST damaged", "prompts": [{"visual": "a"}, {"visual": "b"}, {"visual": "c"}]})
        assert st == 200, r
        made["rid"], made["ids"] = r["id"], [c["id"] for c in r["clips"]]
        for word in ("first words", "second words"):   # two saves: the file's earlier copy goes to versions/
            st, d = call_on(port, "POST", f"/api/reels/{r['id']}/clips/{made['ids'][1]}", {"narration": word})
            assert st == 200, d
        call_on(port, "POST", "/api/save", {})
    run(first)
    clip_file = lambda cid: next(p for p in data.rglob(f"clips/{cid}.json") if "versions" not in p.parts)
    clip_file(made["ids"][1]).write_text("{ broken")   # scene 2: damaged, a version reads
    clip_file(made["ids"][2]).write_text("{ broken")   # scene 3: damaged, no version
    for v in data.rglob(f"versions/**/clips/{made['ids'][2]}.json/*"):
        v.unlink()

    def second():
        st, r = call_on(port, "GET", f"/api/reels/{made['rid']}")
        ids = [c["id"] for c in r["clips"]]
        assert ids == made["ids"][:2], ids   # scene 2 back from its version; scene 3 can't be shown
        assert r["clips"][1]["narration"] == "first words", r["clips"][1].get("narration")
        st, d = call_on(port, "POST", f"/api/reels/{made['rid']}", {"title": "TEST damaged, saved again"})
        assert st == 200, d
        call_on(port, "POST", "/api/save", {})
    run(second)
    order = json.loads(next(p for p in data.rglob("reel.json") if "versions" not in p.parts and made["rid"][2:] in str(p)).read_text())["clip_order"]
    assert made["ids"][2] in order, order   # still in the video, for when its file is fixed


def t_review_fixes_3(ctx):
    """Code review 2026-12-02, fixes 17, 19, 20 (a, b, d, e, h), 21, 22, 23: one getting-ready run per video; the format's
    layer rules match the server's; imports check what they apply; own pictures in block settings; movements in use stay;
    card titles are one line."""
    SQ = '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 10 10"><rect width="10" height="10" fill="#39c"/></svg>'
    pr = ok("/api/projects", {"name": "TEST rv3 p", "topic": "t", "site": "kling", "format": "vertical", "template": "story-card"})
    r = new_reel(pr["id"], "TEST rv3 v", ("a", "b"))
    c0, c1 = r["clips"][0]["id"], r["clips"][1]["id"]
    # 17: a second run can't take over while the first page is still there
    prog = f"/api/reels/{r['id']}/progress"
    assert ok(prog, {"state": "preparing", "now": "x", "percent": 1, "steps": [], "run": "runA"})["state"] == "preparing"
    st, d = call("POST", prog, {"state": "preparing", "now": "y", "percent": 1, "steps": [], "run": "runB"})
    assert st == 409, (st, d)
    assert ok(prog, {"state": "preparing", "now": "x2", "percent": 2, "steps": [], "run": "runA"})["now"] == "x2"   # its own run goes on
    ok(prog, {"state": "cancelled", "run": "runA"})
    # 19: the format's layer limits are the server's
    fmt = json.loads((ROOT / "static" / "video-format.json").read_text())
    pat = fmt["properties"]["scenes"]["items"]["properties"]["images"]["properties"]["layers"]["patternProperties"]
    ch, th = pat["^characters\\.\\d{1,2}$"]["properties"], pat["^things\\.\\d{1,2}$"]["properties"]
    base = f"/api/reels/{r['id']}/clips/{c0}"
    for key, props in (("characters.0", ch), ("things.0", th)):
        for f in ("x", "y", "size"):
            lo, hi = props[f]["minimum"], props[f]["maximum"]
            assert call("POST", base, {"images": {"layers": {key: {f: lo}}}})[0] == 200, (key, f, lo)
            assert call("POST", base, {"images": {"layers": {key: {f: hi}}}})[0] == 200, (key, f, hi)
            assert call("POST", base, {"images": {"layers": {key: {f: lo - 1}}}})[0] == 400, (key, f, lo - 1)
            assert call("POST", base, {"images": {"layers": {key: {f: hi + 1}}}})[0] == 400, (key, f, hi + 1)
    assert "carry" in ch and "carry" not in th and "overlap_ok" in th
    assert call("POST", base, {"images": {"layers": {"characters.0": {"carry": "any", "overlap_ok": True}}}})[0] == 200
    ok(base, {"images": {}})
    # 20a: a scene id named twice: the second goes to the next scene, the import still applies
    doc = {"scenes": [{"id": c0, "narration": "one"}, {"id": c0, "narration": "two"}]}
    chk = ok(f"/api/reels/{r['id']}/import", {"doc": doc})
    assert any("named twice" in i["problem"] for i in chk["issues"]), chk["issues"]
    ok(f"/api/reels/{r['id']}/import", {"doc": doc, "apply": True})
    got = {c["id"]: c.get("narration") for c in reel(r["id"])["clips"]}
    assert got[c0] == "one" and got[c1] == "two", got
    # 20e: thing sizes given as whole numbers: no "changed to fit"; more than 10 kept (up to 30)
    chk = ok(f"/api/reels/{r['id']}/import", {"doc": {"scenes": [{"id": c0, "images": {"thing_sizes": [100] * 12}}]}})
    assert not [i for i in chk["issues"] if "thing_sizes" in i["id"]], chk["issues"]
    # 20d: two video cards with one name: the second is left out
    chk = ok(f"/api/reels/{r['id']}/import", {"doc": {"videos": [{"name": "Waves"}, {"name": "waves"}]}})
    assert any("second video card" in i["problem"] for i in chk["issues"]), chk["issues"]
    assert call("POST", f"/api/reels/{r['id']}", {"videos": [{"name": "x" * 61}]})[0] == 400
    # 20h: appending past 200 scenes: the rest are left out, with a note
    chk = ok(f"/api/reels/{r['id']}/import", {"doc": {"scenes": ["s"] * 199}, "mode": "append"})
    assert any(i["id"] == "scenes.max" for i in chk["issues"]), chk["issues"]
    # 20b: characters named for a scene: more than 3 kept, added to the ones it has
    cards = [ok(f"/api/reels/{r['id']}/images", {"kind": "character", "name": f"TEST rv3 c{k}"}) for k in range(5)]
    ok(base, {"images": {"characters": [cards[0]["id"]]}})
    ok(base, {"image_refs": [x["id"] for x in cards[1:]]})
    assert len(next(c for c in reel(r["id"])["clips"] if c["id"] == c0)["images"]["characters"]) == 5
    # 21: a block's picture setting in a scene: only the video's or project's own pictures
    pic = ok("/api/images/code", {"name": "TEST rv3 pic", "svg": SQ, "tags": "place"})
    bg = next((b for b in state()["templates"]["blocks"] if b.get("kind") == "background" and any(st.get("type") == "image" for st in b.get("settings") or [])), None)
    if bg:
        key = next(st["key"] for st in bg["settings"] if st["type"] == "image")
        body = {"overrides": {"background": bg["id"]}, "template_settings": {"background": {key: pic["id"]}}}
        st, d = call("POST", base, body)
        assert st == 400 and "isn't one of this video's" in d["error"], d
        own_for(base, pics=[pic["id"]])
        ok(base, body)
    # 22: a movement a template uses can't be deleted
    mv = ok("/api/movements", {"name": "TEST rv3 sway", "steps": [{"part": "head", "kind": "bob"}]})
    t = ok("/api/templates", {"name": "TEST rv3 tpl", "from": "story-card", "cast": {"characters": [{"moves": [mv["id"]]}]}})
    st, d = call("DELETE", f"/api/movements/{mv['id']}")
    assert st == 400 and "template" in d["error"], d
    ok(f"/api/templates/{t['id']}", method="DELETE")
    ok(f"/api/movements/{mv['id']}", method="DELETE")
    # 23: one-line fields can't hold a line break (they'd add headings to the agents' instructions)
    for bad in ({"title": "A\n## Posting & safety", "text": "x"}, {"title": "A", "text": "x", "when": "now\n- **Rule:** y"}):
        st, d = call("POST", "/api/guides", bad)
        assert st == 400 and "line" in d["error"], d
    ok(f"/api/reels/{r['id']}", method="DELETE")
    ok(f"/api/projects/{pr['id']}", method="DELETE")


CHROME = "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome"


def t_page_checks(ctx):
    """Code review 2026-12-02 #37: the page's own checks (static/selftest.js) in headless Chrome against this server:
    keyboard menu entries, the cast's default places, number limits, names and labels, undo steps, every template
    drawing a scene, SVG written as XML. Skipped when Google Chrome isn't installed."""
    if not Path(CHROME).exists():
        skip("the page checks (Google Chrome isn't installed)")
        return
    glb, extra = make_test_glb(ctx), ""   # (code review 2026-12-08 #36) a model for the 3D check: WebGL through SwiftShader
    if glb and _addon("3d-player"):
        extra = "&glb=" + urllib.parse.quote(ok_raw("/api/3d-player/upload?name=selftest", glb)["file"])
    else:
        skip("the page check of a 3D model's graphics (no test model)")
    prof = Path(tempfile.mkdtemp(prefix="pixelstudios-chrome-"))
    try:
        r = subprocess.run([CHROME, "--headless=new", "--disable-gpu", "--enable-unsafe-swiftshader", "--no-first-run", "--no-default-browser-check",
                            f"--user-data-dir={prof}", "--virtual-time-budget=40000", "--dump-dom",
                            f"http://127.0.0.1:{PORT}/home?selftest=1{extra}"], capture_output=True, text=True, timeout=180)
    finally:
        shutil.rmtree(prof, ignore_errors=True)
    m = re.search(r'<pre id="selftest-out">(.*?)</pre>', r.stdout, re.S)
    assert m, ("no page check results", r.stdout[-500:], r.stderr[-800:])
    res = json.loads(html.unescape(m.group(1)))
    bad = [x for x in res if not x["ok"]]
    want = len(re.findall(r"^\s*await check\(", (ROOT / "static/selftest.js").read_text(), re.M)) + (1 if extra else 0)   # (code review 2026-12-08 #50) every check gave its result (+ the 3D one)
    assert len(res) == want and not bad, bad or (len(res), want, [x["name"] for x in res])


def t_review_fixes_4(ctx):
    """Code review 2026-12-02 #33: very deep JSON is refused, not a crash."""
    deep = "[" * 5000 + "]" * 5000
    st, d = call("POST", "/api/settings", raw=deep.encode(), headers={"Content-Type": "application/json"})
    assert st == 400 and d.get("error") == "Bad JSON", (st, d)
    assert ok("/api/watcher", method="GET")["scans"] >= 0


def t_studio_requests_dec2(ctx):
    """2026-12-02 (Ayan's eight): a project's word-timing model; a video's own voice cards; a template's motion on top
    and a scene's own (none kept); the big text and captions in Layers; the Custom layout."""
    pr = ok("/api/projects", {"name": "TEST dec2 p", "topic": "t", "site": "kling", "format": "vertical", "template": "story-card"})
    # word timing: "" (the first), "none", or a word-timing model
    assert ok("/api/projects", {"id": pr["id"], "timing_model": "none"})["timing_model"] == "none"
    st, d = call("POST", "/api/projects", {"id": pr["id"], "timing_model": "no-such-model"})
    assert st == 400 and "timing_model" in d["error"], d
    ok("/api/projects", {"id": pr["id"], "timing_model": ""})
    r = new_reel(pr["id"], "TEST dec2 v", ("one", "two"))
    c0 = r["clips"][0]["id"]
    base = f"/api/reels/{r['id']}/clips/{c0}"
    # a video's own voices: its scenes can pick them
    v = ok(f"/api/reels/{r['id']}", {"voices": [{"name": "Kid", "default": True}]})
    vid = v["voices"][0]["id"]
    assert ok(base, {"voice_pick": vid})["voice_pick"] == vid
    st, d = call("POST", base, {"voice_pick": "pv-nope"})
    assert st == 400 and "video's or project's" in d["error"], d
    ok(base, {"voice_pick": ""})
    # a template's motion on top; a bad one refused
    t = ok("/api/templates", {"name": "TEST dec2 tpl", "from": "story-card", "bg_motion": ["snow", "rain"]})
    assert t["bg_motion"] == ["snow", "rain"], t
    st, d = call("POST", "/api/templates", {"id": t["id"], "bg_motion": ["lava"]})
    assert st == 400 and "bg_motion" in d["error"], d
    assert "bg_motion" not in ok("/api/templates", {"id": t["id"], "bg_motion": []})
    # a scene's own "no motion" is kept (over its template's)
    got = ok(base, {"bg": {"motion": []}})
    assert next(c for c in reel(r["id"])["clips"] if c["id"] == c0)["bg"] == {"motion": []}, got
    # the big text and captions in Layers: their order or hidden, nothing else
    ok(base, {"images": {"layers": {"text": {"z": 2}, "captions": {"hide": True}}}})
    st, d = call("POST", base, {"images": {"layers": {"text": {"size": 5}}}})
    assert st == 400 and "only x, y" in d["error"], d
    assert ok("/api/templates", {"id": t["id"], "cast": {"characters": [{"z": 5}], "layers": {"text": {"z": 1}}}})["cast"]["layers"] == {"text": {"z": 1}}
    st, d = call("POST", "/api/templates", {"id": t["id"], "cast": {"layers": {"title": {"z": 1}}}})
    assert st == 400 and "text and captions" in d["error"], d
    # the Custom layout: as many characters as the cast has
    blk = next(b for b in state()["templates"]["blocks"] if b["id"] == "custom-cast")
    assert blk["kind"] == "layout" and blk["motion"] == "custom"
    t2 = ok("/api/templates", {"id": t["id"], "slots": {"layout": "custom-cast"}, "cast": {"characters": [{}, {}, {"x": 80}]}})
    assert t2["needs"]["characters"] == 3, t2["needs"]
    ok(f"/api/templates/{t['id']}", method="DELETE")
    ok(f"/api/reels/{r['id']}", method="DELETE")
    ok(f"/api/projects/{pr['id']}", method="DELETE")


def t_variants(ctx):
    """2026-12-03 (Ayan): an image's variants: named versions of one picture, each a file; a rigged image's keep its
    parts; the default can be named and changed; a variant may have its own movements; cards and scenes pick them
    (scenes also switch at moments); video JSON names them; Recently deleted keeps a deleted one."""
    hero = ok("/api/images/code", {"name": "TEST var hero", "svg": RIGGED, "tags": ["character"]})
    hid = hero["id"]
    armour = RIGGED.replace("#e3ad78", "#888888")
    lacking = RIGGED.replace('<g id="ps-leg-l" data-pivot="89 252"><rect x="79" y="248" width="20" height="130"/></g>', "")
    st, d = call("POST", f"/api/images/{hid}/variants", {"name": "Armour", "svg": lacking})
    assert st == 400 and "leg-l" in d["error"], d   # a rigged picture's variant keeps its parts
    png = ctx["data"].parent / "var.png"
    subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", "color=c=red:s=40x40", "-frames:v", "1", str(png)], check=True)
    st, d = call("POST", f"/api/images/{hid}/variants/upload?name=Photo", raw=png.read_bytes(), headers={"X-Filename": "p.png"})
    assert st == 400 and "SVG" in d["error"], d
    im = ok(f"/api/images/{hid}/variants", {"name": "Armour", "svg": armour})
    av = im["variants"][0]
    assert av["name"] == "Armour" and av["rig"] == hero["rig"] and av["url"].endswith(".svg") and im["variant_id"].startswith("v-") and "missing" not in av, im
    assert call("POST", f"/api/images/{hid}/variants", {"name": "armour", "svg": armour})[0] == 400   # names are its own (any case)
    assert call("POST", f"/api/images/{hid}/variants/default", {"name": "Armour"})[0] == 400
    im = ok(f"/api/images/{hid}/variants/default", {"name": "Royal"})   # the default named
    assert im["variant_name"] == "Royal", im
    # (2026-12-03) each variant's own description and tags, for agents (the default's too); they go with it when it becomes the default
    assert call("POST", f"/api/images/{hid}/variants/{av['id']}", {"description": "x" * 1001})[0] == 400
    assert call("POST", f"/api/images/{hid}/variants/{av['id']}", {"tags": ["t%d" % k for k in range(13)]})[0] == 400
    ok(f"/api/images/{hid}/variants/{av['id']}", {"description": "Steel armour, a red plume", "tags": "Armour, war"})
    im = ok(f"/api/images/{hid}/variants/default", {"description": "Gold crown, silk robes", "tags": ["royal"]})
    assert im["variant_description"] == "Gold crown, silk robes" and im["variant_tags"] == ["royal"] and im["variants"][0]["tags"] == ["armour", "war"], im
    idx = json.loads((ctx["data"] / "media" / "image-index.json").read_text())
    ie = next(x for x in idx["images"] if x["id"] == hid)
    assert ie["variant_description"] == "Gold crown, silk robes" and ie["variants"][0]["description"] == "Steel armour, a red plume" and ie["variants"][0]["tags"] == ["armour", "war"], ie
    # its own movements (only that variant); null: the picture's again
    assert call("POST", f"/api/images/{hid}/variants/{av['id']}", {"moves": {"moves": {"talk": {"speed": 9}}}})[0] == 400
    im = ok(f"/api/images/{hid}/variants/{av['id']}", {"moves": {"moves": {"blink": {"on": False}}}})
    assert im["variants"][0]["moves"] == {"moves": {"blink": {"on": False}}}, im["variants"][0]
    # the default changed: drawings, names and ids change places; its own movements become the picture's
    was_file, was_id = im["file"], im["variant_id"]
    im = ok(f"/api/images/{hid}/variants/{av['id']}/default")
    assert im["variant_id"] == av["id"] and im["variant_name"] == "Armour" and im["file"] == av["file"] and im["moves"] == {"moves": {"blink": {"on": False}}}, im
    old = im["variants"][0]
    assert old["id"] == was_id and old["name"] == "Royal" and old["file"] == was_file and "moves" not in old, old
    assert im["variant_description"] == "Steel armour, a red plume" and im["variant_tags"] == ["armour", "war"] and old["description"] == "Gold crown, silk robes" and old["tags"] == ["royal"], (im, old)
    idx = json.loads((ctx["data"] / "media" / "image-index.json").read_text())
    assert [v["name"] for v in next(x for x in idx["images"] if x["id"] == hid)["variants"]] == ["Royal"]
    # a card shows a variant (its picture a copy of it); a bad one is refused, naming the ones it has
    pr = ok("/api/projects", {"name": "TEST var p", "topic": "t", "site": "kling", "format": "vertical", "template": "story-card"})
    r = new_reel(pr["id"], "TEST var v", ("a", "b"))
    card = ok(f"/api/reels/{r['id']}/images", {"kind": "character", "name": "Hero", "notes": ""})
    st, d = call("POST", f"/api/reels/{r['id']}/images/{card['id']}/image?from_image={hid}&variant=Nope")
    assert st == 400 and "Royal" in d["error"], d
    cc = ok(f"/api/reels/{r['id']}/images/{card['id']}/image?from_image={hid}&variant=royal")
    assert cc["variant"] == was_id and cc["library"] == hid, cc
    # a scene: shows one, and changes to another at a moment
    cid = r["clips"][0]["id"]
    good = {"characters": [card["id"]], "variants": {"characters.0": {"use": av["id"], "switch": [{"to": was_id, "when": "word:first", "offset": 0.5}]}}}
    ok(f"/api/reels/{r['id']}/clips/{cid}", {"images": good})
    for bad in ({"characters.0": {"use": "v-nope"}}, {"characters.5": {"use": av["id"]}}, {"characters.0": {"switch": [{"to": av["id"], "when": "soon"}]}},
                {"characters.0": {"use": av["id"], "colour": 1}}, {"place": {"use": av["id"]}}):
        st, d = call("POST", f"/api/reels/{r['id']}/clips/{cid}", {"images": {"characters": [card["id"]], "variants": bad}})
        assert st == 400 and "variant" in d["error"], (bad, d)
    # (2026-12-03) a change's style and length; the whole scene's changes by name; a change is a moment others follow
    styled = {"characters": [card["id"]], "variants": {"characters.0": {"switch": [{"to": av["id"], "when": "word:first", "style": "fade", "duration": 1.2}]},
                                                      "all": {"switch": [{"to": "Night", "when": "end", "offset": -2, "style": "flash"}]}}}
    ok(f"/api/reels/{r['id']}/clips/{cid}", {"images": styled})
    for bad in ({"characters.0": {"switch": [{"to": av["id"], "when": "start", "style": "wipe"}]}}, {"characters.0": {"switch": [{"to": av["id"], "when": "start", "duration": 9}]}},
                {"all": {"use": "Night"}}, {"all": {"switch": [{"to": "", "when": "start"}]}}):
        st, d = call("POST", f"/api/reels/{r['id']}/clips/{cid}", {"images": {"characters": [card["id"]], "variants": bad}})
        assert st == 400 and "variant" in d["error"], (bad, d)
    aud = state()["audio"][0]["id"] if state()["audio"] else None
    if aud:   # a sound pinned to a variant change
        ok(f"/api/reels/{r['id']}/clips/{cid}", {"sfx": [{"audio": aud, "when": "variant:characters.0.0"}, {"audio": aud, "when": "variant:all.0", "offset": 0.1}]})
        assert call("POST", f"/api/reels/{r['id']}/clips/{cid}", {"sfx": [{"audio": aud, "when": "variant:hat.0"}]})[0] == 400
        ok(f"/api/reels/{r['id']}/clips/{cid}", {"sfx": []})
    exp2 = ok(f"/api/reels/{r['id']}/export", method="GET")["scenes"][0]["images"]["variants"]
    assert exp2["all"] == {"switch": [{"to": "Night", "when": "end", "offset": -2, "style": "flash"}]} and exp2["characters.0"]["switch"][0]["style"] == "fade", exp2
    ok(f"/api/reels/{r['id']}/clips/{cid}", {"images": good})
    # video JSON: by name, out and in; an unknown name is an issue with its variants to choose from
    exp = ok(f"/api/reels/{r['id']}/export", method="GET")
    assert exp["images"][0]["variant"] == "Royal" and exp["scenes"][0]["images"]["variants"] == {"characters.0": {"use": "Armour", "switch": [{"to": "Royal", "when": "word:first", "offset": 0.5}]}}, (exp["images"], exp["scenes"][0]["images"])
    doc = {"scenes": [{"id": cid, "images": {"characters": ["Hero"], "variants": {"characters.0": "Royal"}}}, {"id": r["clips"][1]["id"], "images": {"characters": ["Hero"], "variants": {"characters.0": "Nightgown"}}}]}
    chk = ok(f"/api/reels/{r['id']}/import", {"doc": doc})
    iss = {i["id"]: i for i in chk["issues"]}
    k = next(k for k in iss if "variants" in k and "Nightgown" in iss[k]["problem"])
    assert iss[k]["chosen"] == "default" and any(c["value"] == "use:" + was_id for c in iss[k]["choices"]), iss[k]   # (Armour is the default now)
    ok(f"/api/reels/{r['id']}/import", {"doc": doc, "apply": True, "choices": {k: "use:" + was_id}})
    rr = reel(r["id"])
    assert rr["clips"][0]["images"]["variants"] == {"characters.0": {"use": was_id}} and rr["clips"][1]["images"]["variants"] == {"characters.0": {"use": was_id}}, [c.get("images") for c in rr["clips"]]
    # deleted: into Recently deleted, back again; the default can't be deleted
    assert call("DELETE", f"/api/images/{hid}/variants/{av['id']}")[0] == 400
    st_, d_ = call("DELETE", f"/api/images/{hid}/variants/{was_id}")
    assert st_ == 400 and "TEST var v" in d_["error"], (st_, d_)   # the video's scenes use it (code review #10)
    ok(f"/api/reels/{r['id']}", method="DELETE")
    ok(f"/api/images/{hid}/variants/{was_id}", method="DELETE")
    assert "variants" not in next(x for x in state()["images"] if x["id"] == hid)
    item = next(x for x in ok("/api/bin", method="GET")["items"] if x["kind"] == "variant" and x["meta"]["image"] == hid)
    ok("/api/bin/restore", {"ids": [item["id"]]})
    back = next(x for x in state()["images"] if x["id"] == hid)["variants"][0]
    assert back["id"] == was_id and back["name"] == "Royal" and call("GET", "/" + back["url"])[0] == 200, back
    # a picture's variants go with it into Recently deleted
    ok(f"/api/projects/{pr['id']}", method="DELETE")
    ok(f"/api/images/{hid}", method="DELETE")
    item = next(x for x in ok("/api/bin", method="GET")["items"] if x["kind"] == "image" and x["meta"].get("id") == hid)
    assert any(f.endswith(back["file"].split("/")[-1]) for f in item["files"]), item["files"]


def t_variants_migrate(ctx):
    """2026-12-03: a picture without its background made before (a hidden picture of its own, {parent}) becomes its
    picture's variant on start; a card that used it uses the picture with that variant."""
    port = 8786
    if call_on(port, "GET", "/api/state")[0] != 0:
        raise AssertionError(f"port {port} is busy")
    data = Path(ctx["data"]).parent / "variants-data"
    env = {**os.environ, "PIXEL_STUDIOS_DATA": str(data), "PIXEL_STUDIOS_PORT": str(port), "PIXEL_STUDIOS_SETTINGS": str(Path(ctx["data"]).parent / "settings.txt")}

    def run(fn):
        log = open(data.parent / "variants-server.log", "a")
        proc = subprocess.Popen(SERVERS["java"], cwd=ROOT, env=env, stdout=log, stderr=subprocess.STDOUT, start_new_session=True)
        try:
            wait(lambda: call_on(port, "GET", "/api/state")[0] == 200 or proc.poll() is not None, "variants server start", 120)
            return fn()
        finally:
            os.killpg(proc.pid, signal.SIGTERM)
            proc.wait(15)
            log.close()

    made = {}

    def first():
        st, a = call_on(port, "POST", "/api/images/code", {"name": "Old lamp", "svg": RIGGED.replace("ps-", "x-"), "tags": ["thing"]})
        st2, b = call_on(port, "POST", "/api/images/code", {"name": "Old lamp", "svg": RIGGED.replace("ps-", "y-"), "tags": ["thing"]})
        st3, pr = call_on(port, "POST", "/api/projects", {"name": "Mig", "topic": "t", "site": "kling", "format": "vertical"})
        st4, c = call_on(port, "POST", f"/api/projects/{pr['id']}/images", {"kind": "thing", "name": "Lamp", "notes": ""})
        st5, _ = call_on(port, "POST", f"/api/projects/{pr['id']}/images/{c['id']}/image?from_image={b['id']}")
        assert {st, st2, st3, st4, st5} == {200}, (a, b, pr, c)
        made.update(parent=a["id"], cut=b["id"], project=pr["id"], card=c["id"])
    run(first)
    lib = next(data.rglob(f"{made['cut']}.json"))   # made into an old cut-out of the first, as before 2026-12-03
    rec = json.loads(lib.read_text())
    rec.update(hidden=True, parent=made["parent"], cutout_by="stand-in", transparent=True, source="background removal: Stand-in")
    lib.write_text(json.dumps(rec))

    def second():
        st, s2 = call_on(port, "GET", "/api/state")
        imgs = {x["id"]: x for x in s2["images"]}
        assert made["cut"] not in imgs and not lib.exists(), "the old cut-out is still a picture of its own"
        v = imgs[made["parent"]]["variants"][0]
        assert v["name"] == "No background" and v["was"] == made["cut"] and v["cutout_by"] == "stand-in" and v["file"] == rec["file"], v
        card = next(x for x in next(q for q in s2["projects"] if q["id"] == made["project"])["images"] if x["id"] == made["card"])
        assert card["library"] == made["parent"] and card["variant"] == v["id"], card
    run(second)


def t_faces(ctx):
    """2026-12-03 (Ayan, through the script session): no picture is turned by its place in the cast. faces (left |
    right | as drawn) on cast members and a scene's layers, talks on characters, drawn_facing on pictures; an old
    document's flip is a note and left out."""
    pr = ok("/api/projects", {"name": "TEST faces p", "topic": "t", "site": "kling", "format": "vertical", "template": "story-card"})
    t = ok("/api/templates", {"name": "TEST faces tpl", "from": "two-characters"})
    st, d = call("POST", "/api/templates", {"id": t["id"], "cast": {"characters": [{}, {"flip": True}]}})
    assert st == 400 and "faces" in d["error"], d
    for bad in ({"characters": [{"faces": "up"}]}, {"characters": [{"talks": "yes"}]}, {"things": {"items": [{"flip": True}]}}, {"things": {"items": [{"faces": "back"}]}}):
        assert call("POST", "/api/templates", {"id": t["id"], "cast": bad})[0] == 400, bad
    t2 = ok("/api/templates", {"id": t["id"], "cast": {"characters": [{"faces": "right", "talks": False}, {"faces": "left", "talks": True}], "things": {"items": [{"faces": "as drawn"}]}}})
    assert t2["cast"]["characters"][1] == {"faces": "left", "talks": True}, t2["cast"]
    r = new_reel(pr["id"], "TEST faces v", ("a",))
    a = ok(f"/api/reels/{r['id']}/images", {"kind": "character", "name": "A", "notes": ""})
    b = ok(f"/api/reels/{r['id']}/images", {"kind": "character", "name": "B", "notes": ""})
    cid = r["clips"][0]["id"]
    ok(f"/api/reels/{r['id']}/clips/{cid}", {"images": {"characters": [a["id"], b["id"]], "layers": {"characters.1": {"faces": "as drawn", "talks": True}, "characters.0": {"talks": False}}}})
    for bad in ({"characters.0": {"faces": "north"}}, {"things.0": {"talks": True}}):
        assert call("POST", f"/api/reels/{r['id']}/clips/{cid}", {"images": {"characters": [a["id"], b["id"]], "layers": bad}})[0] == 400, bad
    # a picture says which way it's drawn looking
    im = ok("/api/images/code", {"name": "TEST faces pic", "svg": RIGGED, "tags": ["character"]})
    assert call("POST", f"/api/images/{im['id']}", {"drawn_facing": "up"})[0] == 400
    assert ok(f"/api/images/{im['id']}", {"drawn_facing": "left"})["drawn_facing"] == "left"
    assert "drawn_facing" not in ok(f"/api/images/{im['id']}", {"drawn_facing": ""})
    # an old document's flip: a note, left out (the rest of its cast kept)
    chk = ok(f"/api/reels/{r['id']}/import", {"doc": {"scenes": [{"id": cid, "cast": {"characters": [{"x": 30}, {"flip": True}]}}]}})
    assert any(i["id"].endswith("characters[1].flip") for i in chk["issues"]), chk["issues"]
    ok(f"/api/reels/{r['id']}/import", {"doc": {"scenes": [{"id": cid, "cast": {"characters": [{"x": 30}, {"flip": True, "faces": "left"}]}}]}, "apply": True})
    assert reel(r["id"])["clips"][0]["cast"]["characters"] == [{"x": 30}, {"faces": "left"}], reel(r["id"])["clips"][0].get("cast")
    ok(f"/api/images/{im['id']}", method="DELETE")
    ok(f"/api/templates/{t['id']}", method="DELETE")
    ok(f"/api/reels/{r['id']}", method="DELETE")
    ok(f"/api/projects/{pr['id']}", method="DELETE")


def t_faces_migrate(ctx):
    """2026-12-03: the old rule (the second character mirrored unless the layout is Custom; flip = the other way) is
    written out once on start, so no scene turns: a scene with two characters and no cast entry gets its layer's
    faces; an own cast's flip becomes faces (or nothing, when it cancelled the turn); a template's cast too."""
    port = 8785
    if call_on(port, "GET", "/api/state")[0] != 0:
        raise AssertionError(f"port {port} is busy")
    data = Path(ctx["data"]).parent / "faces-data"
    env = {**os.environ, "PIXEL_STUDIOS_DATA": str(data), "PIXEL_STUDIOS_PORT": str(port), "PIXEL_STUDIOS_SETTINGS": str(Path(ctx["data"]).parent / "settings.txt")}

    def run(fn):
        log = open(data.parent / "faces-server.log", "a")
        proc = subprocess.Popen(SERVERS["java"], cwd=ROOT, env=env, stdout=log, stderr=subprocess.STDOUT, start_new_session=True)
        try:
            wait(lambda: call_on(port, "GET", "/api/state")[0] == 200 or proc.poll() is not None, "faces server start", 120)
            return fn()
        finally:
            os.killpg(proc.pid, signal.SIGTERM)
            proc.wait(15)
            log.close()

    made = {}

    def first():
        def c(m, path, body=None):
            st, d = call_on(port, m, path, body)
            assert st == 200, (path, d)
            return d
        pr = c("POST", "/api/projects", {"name": "Faces", "topic": "t", "site": "kling", "format": "vertical", "template": "two-characters"})
        r = c("POST", "/api/reels", {"project_id": pr["id"], "title": "Faces v", "prompts": [{"visual": "a"}, {"visual": "b"}, {"visual": "c"}]})
        a = c("POST", f"/api/reels/{r['id']}/images", {"kind": "character", "name": "A", "notes": ""})
        b = c("POST", f"/api/reels/{r['id']}/images", {"kind": "character", "name": "B", "notes": ""})
        for cl in r["clips"]:
            c("POST", f"/api/reels/{r['id']}/clips/{cl['id']}", {"images": {"characters": [a["id"], b["id"]]}})
        t = c("POST", "/api/templates", {"name": "Faces tpl", "from": "two-characters", "cast": {"characters": [{"x": 20}, {"x": 80}]}})
        made.update(rid=r["id"], clips=[x["id"] for x in r["clips"]], tpl=t["id"])
    run(first)
    (data / "work" / "migrations" / "faces-2026-12-03.done").unlink()   # as a studio from before 2026-12-03 (its first start converts)
    tf = next(x for x in data.rglob(f"{made['tpl']}.json") if x.is_file() and "versions" not in x.parts)
    tj = json.loads(tf.read_text()); tj["cast"]["characters"][1].pop("faces", None); tf.write_text(json.dumps(tj))   # an old template: no faces yet
    # as before 2026-12-03: scene 2 has its own cast that flipped the second one (cancelling the turn); scene 3 flips the first
    for k, cast in ((1, {"characters": [{}, {"flip": True}]}), (2, {"characters": [{"flip": True}, {}]})):
        f = next(x for x in data.rglob(f"{made['clips'][k]}.json") if x.is_file() and "versions" not in x.parts)
        j = json.loads(f.read_text()); j["cast"] = cast; f.write_text(json.dumps(j))

    def second():
        st, rr = call_on(port, "GET", f"/api/reels/{made['rid']}")
        c1, c2, c3 = rr["clips"]
        assert c1["images"]["layers"]["characters.1"]["faces"] == "left", c1["images"]   # turned by the old rule: written out
        assert c2["cast"]["characters"][1] == {} and "faces" not in (c2["images"].get("layers") or {}).get("characters.1", {}), (c2.get("cast"), c2["images"])   # its flip cancelled the turn: as drawn
        assert c3["cast"]["characters"][0] == {"faces": "left"} and c3["cast"]["characters"][1] == {"faces": "left"}, c3.get("cast")   # first flipped: left; second turned by the rule: left
        st, ts = call_on(port, "GET", "/api/state")
        tp = next(x for x in ts["templates"] if x["id"] == made["tpl"]) if isinstance(ts["templates"], list) else None
        assert tp is None or tp["cast"]["characters"][1].get("faces") == "left", tp and tp.get("cast")
        assert (data / "work" / "migrations" / "faces-2026-12-03.done").exists()
    run(second)


def one_open_api_alone(ctx):
    """Each open API, and each of its functionalities, can go on its own: here only Wikimedia Commons' videos stay (with
    the folders they sit in), and the studio builds (run.sh) and runs."""
    base = Path(ctx["data"]).parent / "one-api"
    addons, app = base / "addons", base / "app"
    real = ROOT / "user-additional-features" / "open apis"
    api = Path("user-accessible-apis") / "wikimedia commons api"
    for outer in (Path("."), api):   # each outer folder's own files
        (addons / "open apis" / outer).mkdir(parents=True, exist_ok=True)
        for x in (real / outer).iterdir():
            if x.name in ("addon.json", "settings.txt"): shutil.copy(x, addons / "open apis" / outer / x.name)
            elif x.name in ("server", "page", "logos"): shutil.copytree(x, addons / "open apis" / outer / x.name)
    videos = api / "user-accessible-api-functionalities" / "videos"
    shutil.copytree(real / videos, addons / "open apis" / videos)
    app.mkdir(parents=True)
    shutil.copytree(ROOT / "src", app / "src")
    shutil.copy(ROOT / "run.sh", app / "run.sh")
    port = 8783
    env = {**os.environ, "PIXEL_STUDIOS_CLASSES": str(app / "build/classes"), "PIXEL_STUDIOS_ADDONS": str(addons), "PIXEL_STUDIOS_APP": str(ROOT), "PIXEL_STUDIOS_DATA": str(base / "data"),
           "PIXEL_STUDIOS_PORT": str(port), "PIXEL_STUDIOS_SETTINGS": str(Path(ctx["data"]).parent / "settings.txt")}

    def run(check):
        subprocess.run([str(app / "run.sh"), "--build-only"], env=env, check=True, capture_output=True, timeout=300)
        log = open(base / "server.log", "a")
        proc = subprocess.Popen(["java", "-cp", str(app / "build/classes"), "pixelstudios.Main"], cwd=ROOT, env=env, stdout=log, stderr=subprocess.STDOUT, start_new_session=True)
        try:
            wait(lambda: call_on(port, "GET", "/api/state")[0] == 200 or proc.poll() is not None, "one open API server start", 120)
            check(call_on(port, "GET", "/api/state")[1])
        finally:
            os.killpg(proc.pid, signal.SIGTERM)
            proc.wait(15)
            log.close()

    def videos_only(s):
        assert [g["id"] for g in s["generators"] if g["kind"] == "search"] == ["wikimedia-commons-videos"], s["generators"]
        assert call_on(port, "GET", "/api/commons/search?q=clouds&type=video")[0] == 200
        assert call_on(port, "GET", "/api/commons/search?q=moon")[0] == 404 and call_on(port, "GET", "/api/openverse/search?q=flute")[0] == 404
        mine = {x["id"] for x in s["sites"]} & {"wikimedia-commons", "wikimedia-commons-videos", "openverse", "openverse-images", "lottiefiles"}
        assert mine == {"wikimedia-commons-videos"}, mine
    run(videos_only)
    # misplaced folders are ignored, by the loader and the build: an API inside another add-on, a functionality outside
    # its holding folder (its Java would not even compile there without its API)
    other = addons / "other tool"
    other.mkdir()
    (other / "addon.json").write_text('{"id": "other-tool", "name": "Other tool"}')
    shutil.copytree(real / "user-accessible-apis" / "openverse api", other / "user-accessible-apis" / "openverse api")
    shutil.copytree(real / "user-accessible-apis" / "openverse api" / "user-accessible-api-functionalities" / "sounds", addons / "open apis" / "sounds")

    def ignored(s):
        assert {a["id"] for a in s["addons"]} == {"open-apis-search", "wikimedia-commons-api", "wikimedia-commons-videos", "other-tool"}, [a["id"] for a in s["addons"]]
        videos_only(s)
    run(ignored)


def t_addons(ctx):
    """2026-12-03 (Ayan): bigger tools are add-ons in user-additional-features/ (the voice studio). Installed: listed in
    the state, its page files served (never its server code). Absent: its routes say how to get it, voice cards keep
    their effects (checked, not applied), and the studio works."""
    st = state()
    apis = {a["id"]: a for a in st.get("addons", []) if a["folder"] == "open apis" or a["folder"].startswith("open apis/")}
    assert set(apis) == {"open-apis-search", "wikimedia-commons-api", "wikimedia-commons-pictures", "wikimedia-commons-videos", "openverse-api", "openverse-pictures", "openverse-sounds", "lottiefiles-api", "lottiefiles-animations",
                         "huggingface-spaces-api", "huggingface-spaces-scoring", "huggingface-spaces-picture-removal", "huggingface-spaces-video-removal", "renderer-apis"} and not any(a.get("problem") for a in apis.values()), st.get("addons")
    assert apis["openverse-sounds"]["folder"] == "open apis/user-accessible-apis/openverse api/user-accessible-api-functionalities/sounds", apis["openverse-sounds"]["folder"]
    for bad in ("open-apis-search/user-accessible-apis/openverse api/server/Openverse.java", "openverse-api/user-accessible-api-functionalities/sounds/server/OpenverseSounds.java"):
        try: urllib.request.urlopen(f"http://127.0.0.1:{PORT}/addons/{urllib.parse.quote(bad)}"); raise AssertionError("served " + bad)   # (an inner add-on's server code, asked through an outer one)
        except urllib.error.HTTPError as e: assert e.code in (404, 403), (bad, e.code)
    icons = {x["id"]: x["icon"] for x in st["sites"]}
    for i in ("wikimedia-commons", "wikimedia-commons-videos", "openverse", "openverse-images", "lottiefiles"):
        assert icons[i].startswith("/addons/") and urllib.request.urlopen(f"http://127.0.0.1:{PORT}{icons[i]}").status == 200, (i, icons.get(i))
    assert not any(w in (ROOT / "settings.txt").read_text() for w in ("commonsApi", "openverseApi", "lottieApi", "wikidataApi", "Openverse |", "LottieFiles |")), "an open API's line is back in settings.txt"
    # (2026-12-10, Ayan: "make sure all open apis codes are only saved there") no built-in open API is listed outside the add-on
    assert not re.search(r"(?m)^\w*api\s*=", (ROOT / "settings.txt").read_text()), "an open API's line is back in settings.txt"
    by_name = {x["name"]: x for x in st["sites"]}
    for n, kind in (("Hugging Face Spaces API", "scoring"), ("RemBG", "background-removal"), ("MatAnyone", "background-removal"), ("Shotstack API", "render")):
        assert by_name[n]["kind"] == kind and by_name[n]["type"] == "api", (n, by_name.get(n))
    one_open_api_alone(ctx)
    assert [g["id"] for g in st["generators"] if g["kind"] == "search"] == ["wikimedia-commons", "openverse-images", "lottiefiles", "wikimedia-commons-videos"], st["generators"]
    vs = next((a for a in st.get("addons", []) if a["id"] == "voice-studio"), None)
    assert vs and vs["scripts"] == ["/addons/voice-studio/page/voice-studio.js"] and not vs.get("problem"), st.get("addons")
    base = f"http://127.0.0.1:{PORT}"
    assert urllib.request.urlopen(base + vs["scripts"][0]).status == 200
    for bad in ("/addons/voice-studio/server/VoiceStudio.java", "/addons/voice-studio/../../run.sh", "/addons/nope/page/x.js"):
        try: urllib.request.urlopen(base + bad); raise AssertionError("served " + bad)
        except urllib.error.HTTPError as e: assert e.code == 404, (bad, e.code)
    dd = next((a for a in st.get("addons", []) if a["id"] == "drawing-desk"), None)   # the drawing desk: page only
    assert dd and dd["scripts"] == ["/addons/drawing-desk/page/drawing-desk.js"] and not dd.get("problem"), st.get("addons")
    assert urllib.request.urlopen(base + dd["scripts"][0]).status == 200 and "desk-parts" not in urllib.request.urlopen(base + "/").read().decode()
    # its ready-made shapes: packs in its folder (user-readymade-shapes/<pack>.json), read each time the desk opens
    pk = call("GET", "/api/drawing-desk/packs")[1]
    assert not pk["problems"], pk["problems"]
    byname = {p["file"]: p for p in pk["packs"]}   # one file per pack (Ayan, 2026-12-03)
    assert set(byname) >= {"characters.json", "backgrounds.json", "objects.json", "animals.json"}, list(byname)
    cats = lambda f: [c["name"] for c in byname[f]["categories"]]
    assert "Skies" in cats("backgrounds.json") and "Ground and water" in cats("backgrounds.json") and "Expressions" in cats("characters.json"), (cats("backgrounds.json"), cats("characters.json"))
    assert byname["animals.json"]["for"] == ["character", "object"] and byname["backgrounds.json"]["for"] == ["scene"]
    sh = byname["characters.json"]["categories"][0]["shapes"][0]
    assert sh["svg"].startswith("<svg") and "data-desk-layer" in sh["svg"], sh
    assert sum(len(c["shapes"]) for p in pk["packs"] for c in p["categories"]) >= 160
    # (2026-12-09, Ayan: "add index files with each pack") an index per pack, kept beside it, not itself a pack; shapes by
    # name; a character put together from pieces on the rig, jointed, recoloured, face under the hair
    ix = call("GET", "/api/drawing-desk/packs/index")[1]["packs"]   # every pack, names only: one short answer
    assert {p["pack"] + ".json" for p in ix} == set(byname) and len(json.dumps(ix)) < 12000, [p["pack"] for p in ix]
    assert "Bun" in next(c for c in next(p for p in ix if p["pack"] == "characters")["categories"] if c["name"] == "Hair")["shapes"]
    one = call("GET", "/api/drawing-desk/packs/index?pack=characters")[1]   # one pack: layers and colours
    hair = next(c for c in one["categories"] if c["name"] == "Hair")
    assert any(s["name"] == "Bun" and s["layers"] and s["colors"] for s in hair["shapes"]), hair
    assert call("GET", "/api/drawing-desk/packs/index?pack=nope")[0] == 404
    assert (ROOT / "user-additional-features/drawing desk/user-readymade-shapes/characters.index.json").is_file()
    assert "characters.index.json" not in {p["file"] for p in call("GET", "/api/drawing-desk/packs")[1]["packs"]}, "an index isn't a pack"
    got = call("GET", "/api/drawing-desk/shapes?pack=characters&category=Hair&names=" + urllib.parse.quote("Bun|Nope"))[1]
    assert [x["name"] for x in got["shapes"]] == ["Bun"] and got["missing"] == ["Nope"] and "<svg" in got["shapes"][0]["svg"], got
    bad = call("GET", "/api/drawing-desk/shapes?pack=characters&category=Hair&names=Nope")
    assert bad[0] == 404 and "Ponytail" in json.dumps(bad[1]), "a wrong name gets the real names"
    pcs = [{"pack": "characters", "category": c, "shape": n} for c, n in (("Hair", "Bun"), ("Faces", "Round"), ("Eyes", "Shiny"), ("Mouths (closed)", "Smile"),
           ("Mouths (open, talking)", "Open"), ("Bodies", "Kurta"), ("Arms (both)", "Long sleeves"), ("Legs (both)", "Trousers"), ("Held items (right hand)", "Book"))]
    pcs[0]["colors"] = {"#b9b9b9": "#b8b8b8"}
    cm = call("POST", "/api/drawing-desk/compose", {"kind": "character", "name": "x", "jointed": True, "save": False, "pieces": pcs})[1]
    svg = cm["svg"]
    for part in ("ps-head", "ps-eyes", "ps-mouth-closed", "ps-mouth-open", "ps-arm-l", "ps-forearm-l", "ps-arm-r", "ps-forearm-r", "ps-held", "ps-leg-l", "ps-shin-l", "ps-leg-r", "ps-shin-r"):
        assert f'id="{part}"' in svg, part
    assert "#b8b8b8" in svg and svg.index('fill="#e3ad78"') < svg.index("#b8b8b8"), "recoloured, the face under the hair"
    assert svg.index('id="ps-forearm-r"') < svg.index('id="ps-held"') < svg.index('id="ps-head"'), "the held item rides on the forearm"
    assert call("POST", "/api/drawing-desk/compose", {"kind": "character", "pieces": [{"pack": "characters", "category": "Hair", "shape": "Nope"}]})[0] == 400
    half = call("POST", "/api/drawing-desk/compose", {"kind": "character", "pieces": pcs[:2] + [{"pack": "characters", "category": "Hair", "shape": "Nope"}]})
    assert half[0] == 400 and "Nothing saved" in json.dumps(half[1]), "a wrong piece isn't left out quietly"
    sc = call("POST", "/api/drawing-desk/compose", {"kind": "scene", "name": "AP compose place", "pieces": [{"pack": "backgrounds", "category": "Skies", "shape": "Day sky"}, {"pack": "backgrounds", "category": "Ground and water", "shape": "Grass"}]})
    assert sc[0] == 200 and sc[1]["id"].startswith("img-") and "place" in sc[1]["tags"], sc
    call("DELETE", f"/api/images/{sc[1]['id']}")
    # an add-on's page script declares nothing the studio's page already does (one page, one global scope)
    top = lambda t: set(re.findall(r"^(?:const|let|var|function|async function|class)\s+([A-Za-z_$][\w$]*)", t, re.M))
    core = top(page_source())
    pages = list((ROOT / "user-additional-features").glob("**/page/*.js"))
    assert "ai-scripts.js" in {f.name for f in pages}
    assert {"search.js", "openverse-sounds.js", "openverse-pictures.js", "lottiefiles-animations.js", "commons-pictures.js", "commons-videos.js", "commons-shared.js"} <= {f.name for f in pages}
    for f in pages:
        assert not (top(f.read_text()) & core), (f.name, top(f.read_text()) & core)
    # a studio without it (its folder absent): the same build, another add-ons folder
    port = 8783
    if call_on(port, "GET", "/api/state")[0] != 0:
        raise AssertionError(f"port {port} is busy")
    data, empty = Path(ctx["data"]).parent / "noaddons-data", Path(ctx["data"]).parent / "no-addons"
    empty.mkdir(exist_ok=True)
    env = {**os.environ, "PIXEL_STUDIOS_DATA": str(data), "PIXEL_STUDIOS_PORT": str(port), "PIXEL_STUDIOS_ADDONS": str(empty),
           "PIXEL_STUDIOS_SETTINGS": str(Path(ctx["data"]).parent / "settings.txt")}
    log = open(data.parent / "noaddons-server.log", "a")
    proc = subprocess.Popen(["java", "-cp", classes(), "pixelstudios.Main"], cwd=ROOT, env=env, stdout=log, stderr=subprocess.STDOUT, start_new_session=True)
    try:
        wait(lambda: call_on(port, "GET", "/api/state")[0] == 200 or proc.poll() is not None, "no-add-ons server start", 120)
        st2, s2 = call_on(port, "GET", "/api/state")
        assert s2["addons"] == [], s2["addons"]
        stc, d = call_on(port, "POST", "/api/voice-studio/render", {"pieces": []})
        d = json.loads(d) if isinstance(d, str) else d
        assert stc == 404 and "isn't installed" in d["error"], (stc, d)
        for method, path in (("GET", "/api/commons/search?q=moon"), ("GET", "/api/openverse/search?q=flute"), ("GET", "/api/lottie/search?q=cat"), ("POST", "/api/videos/commons")):
            stc, d = call_on(port, method, path, {} if method == "POST" else None)
            d = json.loads(d) if isinstance(d, str) else d
            assert stc == 404, (path, stc, d)
        assert not [g for g in s2["generators"] if g["kind"] == "search"], s2["generators"]
        assert not {x["id"] for x in s2["sites"]} & {"wikimedia-commons", "wikimedia-commons-videos", "openverse", "openverse-images", "lottiefiles"}, "a removed open API keeps its Connections card"
        anim = data / "media" / "images" / "lottie"   # a saved animation is still served without its open API
        anim.mkdir(parents=True, exist_ok=True)
        (anim / "kept.json").write_text("{}")
        assert urllib.request.urlopen(f"http://127.0.0.1:{port}/user-data/media/images/lottie/kept.json").status == 200
        for method, path in (("POST", "/api/agent-scripts"), ("POST", "/api/agent-scripts/refresh")):
            stc, d = call_on(port, method, path, {"title": "x"})
            d = json.loads(d) if isinstance(d, str) else d
            assert stc == 404 and d["error"].startswith("Agent autopilot cannot connect.") and d["error"].endswith("Ask the administrator."), (path, stc, d)
        assert "agent_scripts" not in s2["config"], s2["config"]
        for path in ("/api/docs/agents", "/api/agent-scripts"):
            stc, d = call_on(port, "GET", path)
            d = json.loads(d) if isinstance(d, str) else d
            assert stc == 404 and d["error"].startswith("Agent autopilot cannot connect.") and d["error"].endswith("Ask the administrator."), (stc, d)
        for path in ("/api/instructions/samples", "/api/styles/samples"):
            stc, d = call_on(port, "GET", path)
            assert stc == 200 and (json.loads(d) if isinstance(d, str) else d)["samples"] == [], (path, stc, d)
        stc, pr = call_on(port, "POST", "/api/projects", {"name": "No add-ons", "topic": "t", "site": "kling", "format": "vertical"})
        stc, d = call_on(port, "POST", "/api/projects", {"id": pr["id"], "voices": [{"name": "Deep", "effects": {"voice": {"pitch": 40}}}]})
        d = json.loads(d) if isinstance(d, str) else d
        assert stc == 400 and "pitch" in d["error"], d   # still checked
        stc, d = call_on(port, "POST", "/api/projects", {"id": pr["id"], "voices": [{"name": "Deep", "effects": {"voice": {"pitch": -3, "echo": "room"}}}]})
        assert stc == 200 and d["voices"][0]["effects"] == {"voice": {"pitch": -3, "echo": "room"}}, d   # kept
    finally:
        os.killpg(proc.pid, signal.SIGTERM)
        proc.wait(15)
        log.close()


NO_PUBLISH = "Publishing cannot connect. Ask the administrator."


def publishing_variant(ctx, name, platforms, seed, check):
    """The studio built (run.sh) with only these publishing platforms (None: no publishing folder at all), beside the agent
    autopilot, on a copy of the seeded data; check(port, data, state) while it runs."""
    base = Path(ctx["data"]).parent / ("publishing-" + name)
    addons, app, data = base / "addons", base / "app", base / "data"
    real = ROOT / "user-additional-features"
    shutil.copytree(real / "agent autopilot", addons / "agent autopilot")
    if platforms is not None:
        shutil.copytree(real / "publishing", addons / "publishing", ignore=shutil.ignore_patterns("user-accessible-dashboards"))
        for p in platforms:
            shutil.copytree(real / "publishing" / "user-accessible-dashboards" / p, addons / "publishing" / "user-accessible-dashboards" / p)
    app.mkdir(parents=True)
    shutil.copytree(ROOT / "src", app / "src")
    shutil.copy(ROOT / "run.sh", app / "run.sh")
    shutil.copytree(seed, data)
    port = 8781
    if call_on(port, "GET", "/api/state")[0] != 0:
        raise AssertionError(f"port {port} is busy")
    env = {**os.environ, "PIXEL_STUDIOS_CLASSES": str(app / "build/classes"), "PIXEL_STUDIOS_ADDONS": str(addons), "PIXEL_STUDIOS_APP": str(ROOT), "PIXEL_STUDIOS_DATA": str(data),
           "PIXEL_STUDIOS_PORT": str(port), "PIXEL_STUDIOS_SETTINGS": str(Path(ctx["data"]).parent / "settings.txt"), "PIXEL_STUDIOS_FAST_SCHEDULE": "1"}
    subprocess.run([str(app / "run.sh"), "--build-only"], env=env, check=True, capture_output=True, timeout=300)
    log = open(base / "server.log", "w")
    proc = subprocess.Popen(["java", "-cp", str(app / "build/classes"), "pixelstudios.Main"], cwd=ROOT, env=env, stdout=log, stderr=subprocess.STDOUT, start_new_session=True)
    try:
        wait(lambda: call_on(port, "GET", "/api/state")[0] == 200 or proc.poll() is not None, name + " publishing server start", 120)
        check(port, data, call_on(port, "GET", "/api/state")[1])
    finally:
        os.killpg(proc.pid, signal.SIGTERM)
        proc.wait(15)
        log.close()
    shutil.rmtree(app, ignore_errors=True)


def page_text(port, path):
    """A page as headless Chrome draws it (its DOM), or None without Google Chrome."""
    if not Path(CHROME).exists():
        skip("pages drawn in Chrome (Google Chrome isn't installed)")
        return None
    prof = Path(tempfile.mkdtemp(prefix="pixelstudios-chrome-"))
    try:
        r = subprocess.run([CHROME, "--headless=new", "--disable-gpu", "--no-first-run", "--no-default-browser-check",
                            f"--user-data-dir={prof}", "--virtual-time-budget=8000", "--dump-dom", f"http://127.0.0.1:{port}{path}"],
                           capture_output=True, text=True, timeout=120)
    finally:
        shutil.rmtree(prof, ignore_errors=True)
    return r.stdout


def t_publishing_addon(ctx):
    """2026-12-04 (Ayan): all publishing is an add-on (publishing/, a folder per platform). Absent, or with one platform
    only: it still builds; the missing places and routes say so; schedules that come due are marked failed; Mark as
    posted, thumbnails and posting history keep working; sign-ins stay untouched."""
    real = ROOT / "user-additional-features" / "publishing"
    root_settings = (ROOT / "settings.txt").read_text()
    for folder, keys in (("instagram", ("graphApi", "graphUpload", "graphVersion")), ("youtube", ("googleAuth", "googleToken", "googleRevoke", "youtubeScopes", "youtubeApi", "youtubeUpload", "youtubeThumbnail", "youtubeWatchUrl", "youtubeShortsUrl"))):
        own = (real / "user-accessible-dashboards" / folder / "settings.txt").read_text()
        for k in keys:
            assert re.search(rf"^{k} = ", own, re.M) and not re.search(rf"^{k} *=", root_settings, re.M), k
    ids = {a["id"] for a in state()["addons"] if not a.get("problem")}
    assert {"publishing", "publishing-instagram", "publishing-youtube"} <= ids, ids
    # data as the whole studio leaves it: an account on each, a video posted on Instagram, one scheduled on YouTube
    ig = ig_account("Addon page", "4242")["id"]
    yt_signin("GOODCODE")
    yt = next(c for c in state()["accounts"]["youtube"] if c["channel_title"] == "Test Channel")["id"]
    p = ok("/api/projects", {"name": "Addon publishing", "site": "kling", "accounts": {"instagram": [ig], "youtube": [yt]},
                             "caption_template": "{title} #addon", "yt_title_template": "T {title}", "yt_privacy": "unlisted"})
    r = new_reel(p["id"], "Addon video", ("a",))
    import_and_wait(r, 0, ctx["videos"]["tall"])
    built(r)
    ok(f"/api/reels/{r['id']}/publish/instagram/{ig}/upload")
    assert posted(r["id"], "instagram", ig)["state"] == "posted"
    ok(f"/api/reels/{r['id']}/publish/youtube/{yt}/schedule", {"at": (datetime.datetime.now().astimezone() + datetime.timedelta(hours=2)).isoformat(timespec="seconds")})
    r2 = new_reel(p["id"], "Addon second", ("a",))
    import_and_wait(r2, 0, ctx["videos"]["tall"])
    built(r2)
    ok(f"/api/reels/{r2['id']}/publish/instagram/{ig}/schedule", {"at": (datetime.datetime.now().astimezone() + datetime.timedelta(hours=2)).isoformat(timespec="seconds")})
    folder, folder2 = reel(r["id"])["folder"], reel(r2["id"])["folder"]
    seed = Path(ctx["data"]).parent / "publishing-seed"
    shutil.copytree(ctx["data"], seed, ignore=shutil.ignore_patterns("versions", "bin", "exports", "*.tmp"))
    for rid in (r["id"], r2["id"]):
        ok(f"/api/reels/{rid}", method="DELETE")
    ok(f"/api/projects/{p['id']}", method="DELETE")
    for pl, aid in (("instagram", ig), ("youtube", yt)):
        if pl == "instagram":
            ok(f"/api/accounts/{pl}/{aid}", method="DELETE")
    # both schedules are an hour overdue in the copy (an add-on that's there says "wasn't running"; it never uploads late)
    for f, pl, aid in ((folder, "youtube", yt), (folder2, "instagram", ig)):
        rec = seed / "work" / "reels" / f / "publish" / pl / f"{aid}.json"
        d = json.loads(rec.read_text())
        d["schedule"]["at"] = (datetime.datetime.now().astimezone() - datetime.timedelta(hours=1)).isoformat(timespec="seconds")
        rec.write_text(json.dumps(d))
    signins = {f.relative_to(seed): f.read_bytes() for f in list((seed / "accounts").rglob("*.json")) + [seed / "youtube-client.json"]}

    def parsed(res):
        return res[0], json.loads(res[1]) if isinstance(res[1], str) and res[1].startswith("{") else res[1]

    def gone(port, *routes):
        for method, path, body in routes:
            st, d = parsed(call_on(port, method, path, body))
            assert st == 404 and d == {"error": NO_PUBLISH}, (method, path, st, d)

    def routes(pl, aid, rid):
        base = f"/api/reels/{rid}/publish/{pl}/{aid}"
        out = [("POST", base, {"caption": "x"}), ("POST", base + "/upload", {}), ("POST", base + "/schedule", {"at": "2027-01-01T10:00:00+05:30"}),
               ("POST", base + "/forget", {}), ("POST", base + "/stats", {}), ("POST", f"/api/publish/{pl}/stats", {}),
               ("POST", f"/api/publish/{pl}/{aid}/stats", {}), ("POST", f"/api/accounts/{pl}", {"name": "x"}),
               ("POST", f"/api/accounts/{pl}/{aid}", {"name": "x"}), ("POST", f"/api/accounts/{pl}/{aid}/test", {}), ("DELETE", f"/api/accounts/{pl}/{aid}", None)]
        if pl == "youtube":
            out += [("POST", "/api/youtube/client", {"client_id": "x"}), ("POST", f"/api/accounts/youtube/{aid}/signin", {})]
        else:
            out += [("GET", "/api/docs/instagram", None)]
        return out

    def record(port, rid, pl, aid):
        return parsed(call_on(port, "GET", f"/api/reels/{rid}"))[1]["publish"][pl][aid]

    def came_due(port, rid, pl, aid, words):
        x = wait(lambda: (lambda x: x if not x.get("schedule") else None)(record(port, rid, pl, aid)), "the overdue schedule", 30)
        assert x["state"] == "failed" and words in x["error"] and x["error"].startswith("Scheduled for "), x

    def unchanged(data, platform=""):   # (the platform whose files must be as they were; "" = every sign-in)
        for rel, b in signins.items():
            if platform in str(rel):
                assert (data / rel).read_bytes() == b, f"a sign-in file changed: {rel.parts[0]}"

    def history_and_marking(port, data, s):
        x = record(port, r["id"], "instagram", ig)
        assert x["state"] == "posted" and x["media_id"] == "MEDIA42" and x["sent"]["caption"] == "Addon video #addon", x
        assert next(a for a in s["accounts"]["instagram"] if a["id"] == ig)["label"] == "Addon page"
        base = f"/api/reels/{r['id']}/publish/youtube/{yt}/mark"
        st, d = parsed(call_on(port, "POST", base, {"posted": True, "url": "https://www.youtube.com/watch?v=BYHAND"}))
        assert st == 200 and d["publish"]["youtube"][yt]["state"] == "posted" and d["publish"]["youtube"][yt]["manual"] is True, (st, d)
        assert "error" not in d["publish"]["youtube"][yt]
        st, d = parsed(call_on(port, "POST", base, {"posted": False}))
        assert st == 200 and d["publish"]["youtube"][yt]["state"] == "ready", (st, d)
        st, d = parsed(call_on(port, "POST", f"/api/reels/{r['id']}", {"posted": {"where": "elsewhere"}}))
        assert st == 200 and d["posted"]["where"] == "elsewhere", (st, d)
        st, d = parsed(call_on(port, "POST", f"/api/reels/{r['id']}/thumbnail", {"frame": 0.5}))
        assert st == 200 and (data / d["thumb"]["file"]).exists(), (st, d)

    def absent(port, data, s):
        assert [a["id"] for a in s["addons"] if not a["id"].startswith("autopilot-")] == ["agent-autopilot"] and "youtube_client" not in s, s["addons"]
        came_due(port, r["id"], "youtube", yt, NO_PUBLISH)
        came_due(port, r2["id"], "instagram", ig, NO_PUBLISH)
        on_disk = json.loads((data / "work" / "reels" / folder / "publish" / "youtube" / f"{yt}.json").read_text())
        assert on_disk["status"] == "error" and NO_PUBLISH in on_disk["error"] and "schedule" not in on_disk, on_disk
        v = parsed(call_on(port, "GET", f"/api/reels/{r['id']}"))[1]
        assert "youtube_kind" not in v and "details" not in v["publish"]["instagram"][ig], v["publish"]
        assert call_on(port, "GET", "/api/outline")[0] == 200
        gone(port, *routes("instagram", ig, r["id"]), *routes("youtube", yt, r["id"]), ("POST", "/api/connections/check", {}))
        st, page = call_on(port, "GET", "/?state=x&code=y")
        assert st == 404 and NO_PUBLISH in str(page), (st, page)
        assert call_on(port, "GET", "/addons/publishing/page/publishing.js")[0] == 404
        history_and_marking(port, data, s)
        # a project saved meanwhile keeps its publishing settings and accounts
        st, d = parsed(call_on(port, "POST", "/api/projects", {"id": p["id"], "name": "Renamed", "yt_privacy": "nonsense"}))
        assert st == 200 and d["yt_privacy"] == "unlisted" and d["caption_template"] == "{title} #addon" and d["accounts"] == {"instagram": [ig], "youtube": [yt]}, (st, d)
        # an agent's script still makes its video, and its captions wait in the records
        st, d = parsed(call_on(port, "POST", "/api/agent-scripts", {"title": "Addon script", "project": p["id"], "caption": "kept caption", "youtube_title": "Kept title"}))
        assert st == 200, (st, d)
        st, made = parsed(call_on(port, "POST", f"/api/agent-scripts/{d['name']}/create", {}))
        assert st == 200, (st, made)
        kept = data / "work" / "reels" / made["folder"] / "publish"
        assert json.loads((kept / "instagram" / f"{ig}.json").read_text())["caption"] == "kept caption"
        assert json.loads((kept / "youtube" / f"{yt}.json").read_text())["title"] == "Kept title"
        for path in ("/dash-instagram", "/dash-youtube", "/help-instagram"):
            html_ = page_text(port, path)
            if html_ is not None:
                assert NO_PUBLISH in html_ and "Publishing sends your finished videos" in html_ and 'data-nav="dash-instagram"' in html_ and 'data-nav="dash-youtube"' in html_, path
        unchanged(data)

    def only(here, there, here_id, there_id, here_rid, there_rid):
        def check(port, data, s):
            on = {a["id"] for a in s["addons"] if not a.get("problem")}
            assert {x for x in on if not x.startswith("autopilot-")} == {"agent-autopilot", "publishing", "publishing-" + here}, on
            assert ("youtube_client" in s) == (here == "youtube")
            assert "connected" in next(a for a in s["accounts"][here] if a["id"] == here_id)
            assert "connected" not in next(a for a in s["accounts"][there] if a["id"] == there_id)
            came_due(port, there_rid, there, there_id, NO_PUBLISH)
            came_due(port, here_rid, here, here_id, "wasn't running")
            gone(port, *routes(there, there_id, r["id"]))
            st, d = parsed(call_on(port, "POST", f"/api/accounts/{here}/{here_id}/test", {}))
            assert st == 200, (st, d)
            st, d = parsed(call_on(port, "POST", "/api/connections/check", {}))
            assert st == 200 and here_id in d["result"] and there_id not in d["result"], (st, d)
            st, d = parsed(call_on(port, "POST", f"/api/reels/{here_rid}/publish/{here}/{here_id}", {"reset": True}))
            assert st == 200 and d["publish"][here][here_id]["details"], (st, d)
            if here == "instagram":
                st, d = parsed(call_on(port, "GET", "/api/docs/instagram"))
                assert st == 200 and "instagram_business_account" in d["text"], st
            history_and_marking(port, data, s)
            shown, hidden = page_text(port, f"/dash-{here}"), page_text(port, f"/dash-{there}")
            if shown is not None:
                assert NO_PUBLISH not in shown.split('<main id="main">')[1].split("</main>")[0] and 'id="acct-add"' in shown, here
                assert NO_PUBLISH in hidden and 'id="acct-add"' not in hidden, there
            unchanged(data, there)
        return check

    publishing_variant(ctx, "none", None, seed, absent)
    publishing_variant(ctx, "youtube", ["youtube"], seed, only("youtube", "instagram", yt, ig, r["id"], r2["id"]))
    publishing_variant(ctx, "instagram", ["instagram"], seed, only("instagram", "youtube", ig, yt, r2["id"], r["id"]))
    shutil.rmtree(seed, ignore_errors=True)


NO_WATERMARKS = "Watermarks cannot connect. Ask the administrator."


def watermarks_variant(ctx, name, there, data, check):
    """The studio built (run.sh) beside the agent autopilot, with or without the watermarks add-on, on this data folder."""
    base = Path(ctx["data"]).parent / ("watermarks-" + name)
    addons, app = base / "addons", base / "app"
    real = ROOT / "user-additional-features"
    shutil.copytree(real / "agent autopilot", addons / "agent autopilot")
    if there:
        shutil.copytree(real / "watermarks", addons / "watermarks")
    app.mkdir(parents=True)
    shutil.copytree(ROOT / "src", app / "src")
    shutil.copy(ROOT / "run.sh", app / "run.sh")
    port = 8781
    if call_on(port, "GET", "/api/state")[0] != 0:
        raise AssertionError(f"port {port} is busy")
    env = {**os.environ, "PIXEL_STUDIOS_CLASSES": str(app / "build/classes"), "PIXEL_STUDIOS_ADDONS": str(addons), "PIXEL_STUDIOS_APP": str(ROOT), "PIXEL_STUDIOS_DATA": str(data),
           "PIXEL_STUDIOS_PORT": str(port), "PIXEL_STUDIOS_SETTINGS": str(Path(ctx["data"]).parent / "settings.txt")}
    subprocess.run([str(app / "run.sh"), "--build-only"], env=env, check=True, capture_output=True, timeout=300)
    log = open(base / "server.log", "w")
    proc = subprocess.Popen(["java", "-cp", str(app / "build/classes"), "pixelstudios.Main"], cwd=ROOT, env=env, stdout=log, stderr=subprocess.STDOUT, start_new_session=True)
    try:
        wait(lambda: call_on(port, "GET", "/api/state")[0] == 200 or proc.poll() is not None, name + " watermarks server start", 120)
        check(port, data, call_on(port, "GET", "/api/state")[1])
    finally:
        os.killpg(proc.pid, signal.SIGTERM)
        proc.wait(15)
        log.close()
    shutil.rmtree(app, ignore_errors=True)


def t_watermarks_addon(ctx):
    """2026-12-04 (Ayan): the owner's own watermarks are an add-on (watermarks/). Present: stamped on, no warning. Absent:
    its routes say so, saved watermarks and settings stay as they are, a video set to carry some is built without them and
    says so until it's built with them or set to carry none, a waiting watermark keeps waiting. Back again: that video
    needs a rebuild."""
    assert any(a["id"] == "watermarks" and not a.get("problem") for a in state()["addons"]), state()["addons"]
    site = ok("/api/sites", {"name": "Mark maker", "url": "https://marks.example.org/make", "kind": "images"})["id"]
    mark = ok("/api/watermarks", {"name": "Addon handle", "kind": "text", "text": "@addon", "color": "#ff0000", "place": {"x": 50, "y": 50, "size": 8, "opacity": 100}})["id"]
    waiting = ok("/api/watermarks", {"name": "Addon waiting", "kind": "picture"})["id"]
    ok(f"/api/watermarks/{waiting}/await", {"site": site})
    ok("/api/watermarks/folders", {"name": "Addon folder"})
    setting = {"marks": [{"mark": mark}]}
    p = ok("/api/projects", {"name": "Addon marks", "topic": "t", "site": "kling", "format": "vertical", "brand": setting})
    marked, plain = new_reel(p["id"], "Marked", ("a",)), new_reel(p["id"], "Plain", ("a",))
    ok(f"/api/reels/{plain['id']}", {"brand": {"off": True}})
    for r in (marked, plain):
        import_and_wait(r, 0, ctx["videos"]["tall"])
    cid = reel(marked["id"])["clips"][0]["id"]
    ok(f"/api/reels/{marked['id']}/clips/{cid}", {"brand": setting})
    for r in (marked, plain):
        b = built(r)
        assert "no_watermark" not in b and "final_unmarked" not in b and "warning" not in b["build"], b["build"]
    area = lambda data, rid: region(data / "work" / "reels" / reel_folder[rid] / "final.mp4", 340, 900, 400, 120)
    reel_folder = {r["id"]: reel(r["id"])["folder"] for r in (marked, plain)}
    stamped = area(ctx["data"], marked["id"])
    assert stamped != area(ctx["data"], plain["id"]), "the watermark should be stamped with the add-on"
    ex = ok(f"/api/reels/{marked['id']}/export", {"what": "clip:" + cid, "quiet": True})
    assert "warning" not in ex, ex

    data = Path(ctx["data"]).parent / "watermarks-data"
    shutil.copytree(ctx["data"], data, ignore=shutil.ignore_patterns("versions", "bin", "exports", "*.tmp"))
    for r in (marked, plain):
        ok(f"/api/reels/{r['id']}", method="DELETE")
    ok(f"/api/projects/{p['id']}", method="DELETE")
    for w in (mark, waiting):
        ok(f"/api/watermarks/{w}", method="DELETE")
    ok("/api/watermarks/folders/Addon%20folder", method="DELETE")
    ok(f"/api/sites/{site}", method="DELETE")

    def parsed(res):
        return res[0], json.loads(res[1]) if isinstance(res[1], str) and res[1].startswith("{") else res[1]

    def on(port, path, body=None, method=None):
        st, d = parsed(call_on(port, method or ("GET" if body is None else "POST"), path, body))
        assert st == 200, (path, st, d)
        return d

    def compile_(port, rid):
        on(port, f"/api/reels/{rid}/build", {})
        wait(lambda: on(port, f"/api/reels/{rid}/progress")["state"] in ("done", "failed"), "the build", 120)
        pg = on(port, f"/api/reels/{rid}/progress")
        assert pg["state"] == "done", pg
        return pg, on(port, f"/api/reels/{rid}")

    def saved_files():
        d = data / "branding"
        return {f.relative_to(d): f.read_bytes() for f in d.rglob("*") if f.is_file() and "watermark" in str(f.relative_to(d))}

    def record(rid, *more):
        d = data / "work" / "reels" / reel_folder[rid]
        return json.loads((d.joinpath(*more) if more else d / "reel.json").read_text())

    def absent(port, data, s):
        assert [a["id"] for a in s["addons"] if not a["id"].startswith("autopilot-")] == ["agent-autopilot"], s["addons"]
        assert {mark, waiting} <= {w["id"] for w in s["watermarks"]} and s["watermark_folders"] == [] and s["watermark_fonts"], s["watermarks"]
        before = saved_files()
        for method, path, body in (("GET", "/api/watermarks", None), ("POST", "/api/watermarks", {"name": "x"}), ("POST", f"/api/watermarks/{mark}", {}),
                                   ("DELETE", f"/api/watermarks/{mark}", None), ("POST", f"/api/watermarks/{waiting}/await", {"site": site}),
                                   ("POST", f"/api/watermarks/{waiting}/cancel", {}), ("POST", "/api/watermarks/folders", {"name": "x"}),
                                   ("DELETE", "/api/watermarks/folders/Addon%20folder", None)):
            st, d = parsed(call_on(port, method, path, body))
            assert st == 404 and d == {"error": NO_WATERMARKS}, (method, path, st, d)
        req = urllib.request.Request(f"http://127.0.0.1:{port}/api/watermarks/{waiting}/image", data=b"\x89PNG", method="POST",
                                     headers={"Content-Type": "image/png", "X-Filename": "a.png", "Host": f"127.0.0.1:{port}"})
        try:
            urllib.request.urlopen(req, timeout=5)
            raise AssertionError("the picture upload was answered")
        except urllib.error.HTTPError as e:
            assert e.code == 404 and json.loads(e.read()) == {"error": NO_WATERMARKS}
        assert call_on(port, "GET", "/addons/watermarks/page/watermarks.js")[0] == 404
        # a picture downloaded from the site a watermark waits on: it keeps waiting
        inbox = data / "downloads"
        shutil.copy(FAKE_PNG(), inbox / "for-the-mark.png")
        tag(inbox / "for-the-mark.png", "https://marks.example.org/x.png", "https://marks.example.org/make")
        scans = on(port, "/api/watcher")["scans"]
        wait(lambda: on(port, "/api/watcher")["scans"] >= scans + 4, "the watcher", 60)
        w = next(w for w in on(port, "/api/state")["watermarks"] if w["id"] == waiting)
        assert w["waiting"]["site"] == site and not w["image"] and (inbox / "for-the-mark.png").exists(), w
        # settings saved meanwhile stay
        assert on(port, "/api/projects", {"id": p["id"], "name": "Addon marks renamed"})["brand"] == setting
        assert on(port, f"/api/reels/{marked['id']}", {"title": "Marked renamed"}).get("brand") is None
        assert on(port, f"/api/reels/{marked['id']}/clips/{cid}", {"name": "Hook"})["brand"] == setting
        assert on(port, f"/api/reels/{plain['id']}", {"title": "Plain renamed"})["brand"] == {"off": True}
        doc = on(port, f"/api/reels/{marked['id']}/export")
        assert doc["scenes"][0]["brand"] == setting, doc["scenes"][0]
        copy = on(port, "/api/reels", {"project_id": p["id"], "title": "Imported", "prompts": ["a"]})
        got = on(port, f"/api/reels/{copy['id']}/import", {"doc": {"format": doc["format"], "version": doc["version"], "brand": setting}, "apply": True})
        assert on(port, f"/api/reels/{copy['id']}")["brand"] == setting, got
        # built anyway, without the watermark, and said so
        pg, v = compile_(port, marked["id"])
        assert pg["warning"] == v["no_watermark"] == v["build"]["warning"] and NO_WATERMARKS in v["no_watermark"] and "no watermark" in v["no_watermark"], (pg, v.get("no_watermark"))
        assert v["phase"] == "ready" and not v["final_stale"] and record(marked["id"])["final_unmarked"] is True, v["phase"]
        assert area(data, marked["id"]) != stamped, "nothing is stamped without the add-on"
        light = next(r for r in on(port, "/api/outline")["reels"] if r["id"] == marked["id"])
        assert light["no_watermark"] == v["no_watermark"], light
        for what in ("final", "clip:" + cid):
            ex = on(port, f"/api/reels/{marked['id']}/export", {"what": what, "quiet": True})
            assert NO_WATERMARKS in ex["warning"] and (data / ex["file"]).exists(), ex
        pg, v = compile_(port, plain["id"])
        assert "warning" not in pg and "no_watermark" not in v and "final_unmarked" not in record(plain["id"]), v
        pcid = v["clips"][0]["id"]
        for what in ("final", "clip:" + pcid):
            assert "warning" not in on(port, f"/api/reels/{plain['id']}/export", {"what": what, "quiet": True})
        for path, sees in (("/watermarks", (NO_WATERMARKS, "stamped on your videos", 'href="/watermarks"')), (f"/{p['id']}/{marked['id']}", ("This build has no watermark",))):
            shown = page_text(port, path)
            if shown is not None:
                for words in sees:
                    assert words in shown, (path, words)
        # set to carry none: the warning goes; set again: it's back until the video is built with them
        on(port, f"/api/reels/{marked['id']}/clips/{cid}", {"brand": {"off": True}})
        v = on(port, f"/api/reels/{marked['id']}", {"brand": {"off": True}})
        assert "no_watermark" not in v and v["final_stale"] is True, v.get("no_watermark")
        on(port, f"/api/reels/{marked['id']}/clips/{cid}", {"brand": setting})
        assert "no_watermark" in on(port, f"/api/reels/{marked['id']}")
        pg, v = compile_(port, marked["id"])
        assert "no_watermark" in v and not v["final_stale"]
        assert saved_files() == before, "saved watermarks changed without the add-on"
        z = on(port, "/api/backup/export", {"projects": [p["id"]], "media": False})
        import zipfile
        assert f"branding/watermarks/{mark}.json" in zipfile.ZipFile(data / z["file"]).namelist()
        (inbox / "for-the-mark.png").unlink()

    def back(port, data, s):
        assert {"watermarks", "agent-autopilot"} == {a["id"] for a in s["addons"] if not a.get("problem") and not a["id"].startswith("autopilot-")} and "Addon folder" in s["watermark_folders"], s["addons"]
        v = on(port, f"/api/reels/{marked['id']}")
        assert v["final_stale"] is True and v["phase"] == "in progress" and "Rebuild" in v["no_watermark"], (v["phase"], v.get("no_watermark"))
        assert on(port, f"/api/reels/{plain['id']}")["phase"] == "ready"
        st, d = parsed(call_on(port, "POST", f"/api/reels/{marked['id']}/export", {"what": "final", "quiet": True}))
        assert st == 400 and "Rebuild" in d["error"], (st, d)
        pg, v = compile_(port, marked["id"])
        assert "warning" not in pg and "no_watermark" not in v and v["phase"] == "ready" and "final_unmarked" not in record(marked["id"]), v.get("no_watermark")
        assert area(data, marked["id"]) != area(data, plain["id"]), "stamped again"
        inbox = data / "downloads"
        shutil.copy(FAKE_PNG(), inbox / "for-the-mark-2.png")
        tag(inbox / "for-the-mark-2.png", "https://marks.example.org/y.png", "https://marks.example.org/make")
        wait(lambda: next(w for w in on(port, "/api/state")["watermarks"] if w["id"] == waiting)["image"], "the waiting watermark's picture", 60)

    def FAKE_PNG():
        f = Path(ctx["data"]).parent / "mark-picture.png"
        if not f.exists():
            f.write_bytes(FakeCommons.PNG)
        return f

    watermarks_variant(ctx, "absent", False, data, absent)
    watermarks_variant(ctx, "back", True, data, back)
    shutil.rmtree(data, ignore_errors=True)


def make_test_glb(ctx):
    """The 3D player's test model (needs Python 3 with numpy: left out, with a note, when this Python hasn't got it)."""
    out = Path(ctx["data"]).parent / "box-man.glb"
    if subprocess.run(["python3", "-I", "-c", "import numpy"], capture_output=True).returncode != 0:
        skip("its 3D model checks (python3 has no numpy)")
        return None
    subprocess.run(["python3", "-I", str(ROOT / "user-additional-features" / "3d player" / "tools" / "make-test-model.py"), str(out)], check=True, capture_output=True)
    return out


def t_addons_3d(ctx):
    """2026-12-03: the 3D player and 3D characters add-ons: a model is kept as a picture (poster) with its .glb, served,
    replaced in place, listed; the characters builder bakes a spec into a .glb (cached by its hash) and keeps the spec."""
    st = state()
    by = {a["id"]: a for a in st.get("addons", [])}
    assert {"3d-player", "3d-characters"} <= set(by) and not by["3d-player"].get("problem") and not by["3d-characters"].get("problem"), st.get("addons")
    assert by["3d-player"]["scripts"] == ["/addons/3d-player/page/ps3d.js", "/addons/3d-player/page/3d-player.js", "/addons/3d-player/page/prop-form.js", "/addons/3d-player/page/prop-draw.js"], by["3d-player"]["scripts"]
    base = f"http://127.0.0.1:{PORT}"
    for u in by["3d-player"]["scripts"] + by["3d-characters"]["scripts"] + ["/addons/3d-player/page/vendor/three.module.js", "/addons/3d-player/page/vendor/GLTFLoader.js", "/addons/3d-player/page/vendor/BufferGeometryUtils.js"]:
        assert urllib.request.urlopen(base + u).status == 200, u
    for bad in ("/addons/3d-player/server/Player3dAddOn.java", "/addons/3d-characters/user-data/makehuman-source/makehuman-master/LICENSE.md"):
        try: urllib.request.urlopen(base + bad); raise AssertionError("served " + bad)   # (its server code and its MakeHuman data are never served)
        except urllib.error.HTTPError as e: assert e.code in (404, 403), (bad, e.code)
    glb = make_test_glb(ctx)
    if not glb:
        return
    ctx["glb3d"] = glb
    # (2026-12-03) the 3D player brings ready movements to the catalog; they can't be changed or have their names taken
    mv = {m["id"]: m for m in state()["movements"]}
    assert {"m3d-walk-right", "m3d-run-left", "m3d-bow", "m3d-fist", "m3d-wink"} <= set(mv) and mv["m3d-walk-right"]["builtin"], list(mv)
    assert any(s["part"] == "body" for s in mv["m3d-walk-right"]["steps"]) and mv["m3d-bow"]["once"]
    # (2026-12-03) gestures, faces and body moves; only the three named ones move the chest, seat or pelvis (the player plays those
    # on a character built grown up and on nobody else)
    assert {"m3d-nod-yes", "m3d-shake-no", "m3d-smile", "m3d-explain", "m3d-namaste", "m3d-clap", "m3d-salute", "m3d-kick", "m3d-kneel", "m3d-dance",
            "m3d-pec-bounce", "m3d-pelvic", "m3d-walk-pretty"} <= set(mv), sorted(i for i in mv if i.startswith("m3d"))
    soft = re.compile(r"^(breast-[lr]|seat-[lr]|pelvis)$")
    assert {i for i, m in mv.items() if any(soft.match(s["part"]) for s in m.get("steps", []))} == {"m3d-pec-bounce", "m3d-pelvic", "m3d-walk-pretty"}
    assert {"breast-l", "seat-r", "pelvis"} <= {a["id"] for a in state()["aspects"]}
    assert "&& !grown) continue;" in (ROOT / "user-additional-features/3d player/page/ps3d.js").read_text()   # (the drawing loop: needs a screen to run)
    node = shutil.which("node")
    if node:   # the player's rules run for real: who is grown up, walking in, sounds
        with tempfile.NamedTemporaryFile("w", suffix=".json", delete=False) as f:
            json.dump(state()["movements"], f)
        r = subprocess.run([node, str(ROOT / "tests/p3_plan.js"), f.name], capture_output=True, text=True, timeout=60)
        os.unlink(f.name)
        assert r.returncode == 0, r.stderr[-1500:]
    else:
        skip("the 3D player's rules (no node)")
    # (2026-12-04) a movement may have 24 steps, so every built-in one can be duplicated to change
    for m in [m for m in mv.values() if m["id"].startswith("m3d-")]:
        copy = ok("/api/movements", {"from": m["id"], "name": "TEST copy", "type": "3d", "steps": m["steps"], "when": m["when"]})
        ok("/api/movements/" + copy["id"], method="DELETE")
    assert call("POST", "/api/movements", {"name": "TEST long", "steps": [{"part": "head", "kind": "nod"}] * 25})[0] == 400
    assert call("DELETE", "/api/movements/m3d-bow")[0] == 400
    assert call("POST", "/api/movements", {"name": "Bow", "steps": [{"part": "head", "kind": "nod"}]})[0] == 400
    keyed = {"name": "TEST 3d swing", "steps": [{"part": "index-l", "kind": "keys", "keys": [{"at": 0, "swing": -20}, {"at": 1, "twist": 15}]}]}
    own = ok("/api/movements", keyed)   # keys may carry swing and twist
    assert own["steps"][0]["keys"][0]["swing"] == -20, own
    assert call("POST", "/api/movements", {"name": "TEST bad", "steps": [{"part": "head", "kind": "keys", "keys": [{"at": 0, "swing": 900}, {"at": 1}]}]})[0] == 400
    ok("/api/movements/" + own["id"], method="DELETE")
    # upload: only a model, only a real one
    assert call("POST", "/api/3d-player/upload", raw=b"hello", headers={"X-Filename": "notes.txt"})[0] == 400
    assert call("POST", "/api/3d-player/upload", raw=b"not really a model file", headers={"X-Filename": "fake.glb"})[0] == 400
    ext = b'{"asset":{"version":"2.0"},"buffers":[{"uri":"model.bin","byteLength":4}]}'
    st_, d = call("POST", "/api/3d-player/upload", raw=ext, headers={"X-Filename": "outside.gltf"})
    assert st_ == 400 and "one .glb" in d["error"], d
    up = ok_raw("/api/3d-player/upload?name=Box%20man", glb)
    assert up["file"].startswith("media/images/models/box-man-") and up["file"].endswith(".glb") and up["bytes"] == glb.stat().st_size, up
    assert urllib.request.urlopen(base + "/user-data/" + up["file"]).read(4) == b"glTF"   # served, nothing else in that folder
    # a model is a picture: its poster; one more field, model
    png = "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg=="
    for bad in ({"name": "", "file": up["file"], "poster": png}, {"name": "X", "file": "media/images/models/../../../settings.txt", "poster": png},
                {"name": "X", "file": up["file"], "poster": "data:image/png;base64,AAAA"}, {"name": "X", "file": up["file"], "poster": "nope"}):
        assert call("POST", "/api/3d-player/models", bad)[0] == 400, bad
    im = ok("/api/3d-player/models", {"name": "Box man", "file": up["file"], "poster": png, "meta": {"joints": ["head"], "aspect": 0.6}})
    assert im["model"] == up["file"] and im["kind"] == "picture" and im["url"].endswith(".png") and "3d" in im["tags"] and im["model_meta"]["aspect"] == 0.6, im
    assert urllib.request.urlopen(base + "/" + im["url"]).read(4) == b"\x89PNG"
    assert [m["id"] for m in ok("/api/3d-player/models", method="GET")["models"]] == [im["id"]]
    # made again (✎ Edit): the same picture, new files; the old ones are gone
    up2 = ok_raw("/api/3d-player/upload?name=Box%20man%202", glb)
    im2 = ok("/api/3d-player/models", {"id": im["id"], "name": "Renamed", "file": up2["file"], "poster": png, "rename": True})
    assert im2["id"] == im["id"] and im2["model"] == up2["file"] and im2["name"] == "Renamed" and im2["url"] != im["url"], im2
    for gone in ("/user-data/" + up["file"], "/" + im["url"]):
        try: urllib.request.urlopen(base + gone); raise AssertionError("still there: " + gone)
        except urllib.error.HTTPError as e: assert e.code in (404, 403), (gone, e.code)
    assert call("POST", "/api/3d-player/models", {"id": "img-nope", "name": "X", "file": up2["file"], "poster": png})[0] == 404
    # (2026-12-03) another view angle: the same .glb with a new poster keeps the model's file, and the angle is kept
    turned = ok("/api/3d-player/models", {"id": im["id"], "name": "Renamed", "file": up2["file"], "poster": png, "meta": {"view": {"turn": 35, "tilt": 20, "spin": 8}, "aspect": 1.4}})
    assert turned["model"] == up2["file"] and turned["model_meta"]["view"] == {"turn": 35, "tilt": 20, "spin": 8} and turned["url"] != im2["url"], turned
    # (2026-12-10) agents look at a model from any angle: look.html is served, and look.mjs saves the picture (Chrome and node)
    assert urllib.request.urlopen(f"http://127.0.0.1:{PORT}/addons/3d-player/page/look.html").status == 200
    node = shutil.which("node")
    if node and Path(CHROME).exists():
        shot = Path(tempfile.mkdtemp()) / "look.png"
        look = lambda *a: subprocess.run([node, str(ROOT / "user-additional-features/3d player/tools/look.mjs"), *a], env={**os.environ, "PIXEL_STUDIOS_PORT": str(PORT)}, capture_output=True, text=True, timeout=150)
        r = look(turned["id"], "front,top,45:-30", str(shot))
        assert r.returncode == 0 and shot.read_bytes()[:4] == b"\x89PNG" and shot.stat().st_size > 2000, (r.stdout + r.stderr)[-800:]
        r = look(turned["id"], "sideways", str(shot))
        assert r.returncode == 1 and "isn't a view" in r.stderr, (r.returncode, r.stdout + r.stderr)
        shutil.rmtree(shot.parent)
    else:
        skip("looking at a model from an angle (no Google Chrome or node)")
    assert urllib.request.urlopen(base + "/user-data/" + up2["file"]).read(4) == b"glTF"
    ids = {m["id"] for m in state()["movements"]}
    assert {"m3d-obj-spin", "m3d-obj-bob", "m3d-obj-pulse", "m3d-obj-shake"} <= ids, sorted(i for i in ids if i.startswith("m3d"))
    # the characters builder: the sliders, then a body baked from a spec (the same spec twice: the same file). It needs
    # MakeHuman's data (downloaded once into the add-on's user-data, which a scratch copy leaves out): skipped, said, without it
    spec = {"name": "Test", "sliders": {"gender": 1, "age": 30, "height": 0.6}, "colors": {"skin": "#c68642"}, "pieces": [{"piece": "crown", "color": "#e8b923"}]}
    if (ROOT / "user-additional-features" / "3d player" / "user-accessible-features" / "3d characters" / "user-data" / "makehuman-source").is_dir():
        cat = ok("/api/3d-characters/catalog", method="GET")
        assert len(cat["details"]) > 150 and {"belt", "crown"} <= set(cat["pieces"]) and not any(d["group"] == "genitals" for d in cat["details"]), len(cat["details"])
        assert call("POST", "/api/3d-characters/build", {})[0] == 400
        b1 = ok("/api/3d-characters/build", {"spec": spec})
        assert b1["file"].startswith("media/images/models/previews/") and b1["bytes"] > 500_000, b1
        assert urllib.request.urlopen(base + "/user-data/" + b1["file"]).read(4) == b"glTF"
        raw = urllib.request.urlopen(base + "/user-data/" + b1["file"]).read()
        gl = json.loads(raw[20:20 + struct.unpack("<I", raw[12:16])[0]])
        names = gl["meshes"][0]["extras"]["targetNames"]
        if len(names) > 6:   # the packs' data is there: every face shape by itself, kept sparse
            assert {"blink", "mouthOpen", "f-eye-closure-l", "f-eyebrows-up-r", "f-mouth-pursing"} <= set(names) and len(names) >= 38, names
            assert "sparse" in gl["accessors"][gl["meshes"][0]["primitives"][0]["targets"][0]["POSITION"]]
        assert ok("/api/3d-characters/build", {"spec": spec})["file"] == b1["file"]
        assert ok("/api/3d-characters/build", {"spec": {**spec, "sliders": {**spec["sliders"], "gender": 0}}})["file"] != b1["file"]
    else:
        skip("the 3D characters builder (no MakeHuman data in user-additional-features/3d player/user-accessible-features/3d characters/user-data/makehuman-source)")
    sp = ok("/api/3d-characters/spec", {"id": im["id"], "spec": spec})
    assert sp["character_spec"]["sliders"]["age"] == 30 and "3d character" in sp["tags"], sp
    assert call("POST", "/api/3d-characters/spec", {"id": "img-nope", "spec": spec})[0] == 404
    assert sp["source"] == "3d characters", sp   # (2026-12-03) a built character says where it came from
    # a variant of a 3D character: its own model and spec; as the default it takes them along; deleted, its model goes
    up3 = ok_raw("/api/3d-player/upload?name=Armoured", glb)
    vim = ok("/api/3d-player/models", {"id": im["id"], "variant": "new", "name": "Armoured", "file": up3["file"], "poster": png})
    v = next(x for x in vim["variants"] if x["name"] == "Armoured")
    assert v["model"] == up3["file"] and vim["model"] == up2["file"], vim
    vim = ok("/api/3d-characters/spec", {"id": im["id"], "variant": v["id"], "spec": {**spec, "name": "Armoured"}})
    v = next(x for x in vim["variants"] if x["id"] == v["id"])
    assert v["character_spec"]["name"] == "Armoured" and v["source"] == "3d characters", v
    assert call("POST", "/api/3d-player/models", {"id": im["id"], "variant": "v-nope", "name": "X", "file": up3["file"], "poster": png})[0] == 404
    swapped = ok(f"/api/images/{im['id']}/variants/{v['id']}/default")
    assert swapped["model"] == up3["file"] and swapped["character_spec"]["name"] == "Armoured", swapped
    other = swapped["variants"][0]
    assert other["model"] == up2["file"] and other["character_spec"]["name"] == "Test", other
    back = ok(f"/api/images/{im['id']}/variants/{other['id']}/default")
    assert back["model"] == up2["file"], back
    arm = back["variants"][0]
    ok(f"/api/images/{im['id']}/variants/{arm['id']}", method="DELETE")
    try: urllib.request.urlopen(base + "/user-data/" + up3["file"]); raise AssertionError("a deleted variant's model is still there")
    except urllib.error.HTTPError as e: assert e.code in (404, 403), e.code
    ok(f"/api/images/{im['id']}", method="DELETE")
    try: urllib.request.urlopen(base + "/user-data/" + up2["file"]); raise AssertionError("the deleted picture's model is still there")   # its .glb goes with it
    except urllib.error.HTTPError as e: assert e.code in (404, 403), e.code
    x = next(i for i in ok("/api/bin", method="GET")["items"] if i["meta"].get("id") == im["id"])
    ok("/api/bin/restore", {"ids": [x["id"]]})
    assert urllib.request.urlopen(base + "/user-data/" + up2["file"]).read(4) == b"glTF"   # and comes back with it
    ok(f"/api/images/{im['id']}", method="DELETE")


def player_variant(ctx, name, keep, check):
    """The studio built (run.sh) with the 3D player, and of its nested add-ons only the ones named in keep, on fresh data;
    check(port, state) while it runs. (2026-12-09: each nested add-on must drop out cleanly when its folder is gone.)"""
    base = Path(ctx["data"]).parent / ("player-" + name)
    addons, app, data = base / "addons", base / "app", base / "data"
    real = ROOT / "user-additional-features" / "3d player"
    shutil.copytree(real, addons / "3d player", ignore=shutil.ignore_patterns("user-accessible-features", "user-data"))
    for k in keep:
        shutil.copytree(real / "user-accessible-features" / k, addons / "3d player" / "user-accessible-features" / k, ignore=shutil.ignore_patterns("user-data"))
    app.mkdir(parents=True)
    shutil.copytree(ROOT / "src", app / "src")
    shutil.copy(ROOT / "run.sh", app / "run.sh")
    data.mkdir()
    port = 8781
    if call_on(port, "GET", "/api/state")[0] != 0:
        raise AssertionError(f"port {port} is busy")
    env = {**os.environ, "PIXEL_STUDIOS_CLASSES": str(app / "build/classes"), "PIXEL_STUDIOS_ADDONS": str(addons), "PIXEL_STUDIOS_APP": str(ROOT), "PIXEL_STUDIOS_DATA": str(data),
           "PIXEL_STUDIOS_PORT": str(port), "PIXEL_STUDIOS_SETTINGS": str(Path(ctx["data"]).parent / "settings.txt")}
    subprocess.run([str(app / "run.sh"), "--build-only"], env=env, check=True, capture_output=True, timeout=300)
    log = open(base / "server.log", "w")
    proc = subprocess.Popen(["java", "-cp", str(app / "build/classes"), "pixelstudios.Main"], cwd=ROOT, env=env, stdout=log, stderr=subprocess.STDOUT, start_new_session=True)
    try:
        wait(lambda: call_on(port, "GET", "/api/state")[0] == 200 or proc.poll() is not None, name + " 3D player server start", 120)
        check(port, call_on(port, "GET", "/api/state")[1])
    finally:
        os.killpg(proc.pid, signal.SIGTERM)
        proc.wait(15)
        log.close()
    log_text = (base / "server.log").read_text()
    assert "Exception" not in log_text, log_text[-1500:]
    shutil.rmtree(app, ignore_errors=True)


def t_movement_maker(ctx):
    """2026-12-09: the 3D player's Movement maker (user-accessible-features/movement maker, BoneDry in the page): a nested add-on,
    its files served (not its server code), eight built-in clip movements, the importer and the maker run for real (node), and
    without its folder there are no clips and no scripts."""
    st = state()
    by = {a["id"]: a for a in st.get("addons", [])}
    assert "movement-maker" in by and not by["movement-maker"].get("problem"), list(by)
    assert by["movement-maker"]["scripts"] == ["/addons/movement-maker/page/clip-retarget.js", "/addons/movement-maker/page/bonedry-web.js", "/addons/movement-maker/page/movement-maker.js"], by["movement-maker"]["scripts"]
    base = f"http://127.0.0.1:{PORT}"
    for u in by["movement-maker"]["scripts"] + ["/addons/movement-maker/wasm/bonedry.wasm", "/addons/movement-maker/clips/starter-clips.json"]:
        assert urllib.request.urlopen(base + u).status == 200, u
    for bad in ("/addons/movement-maker/server/MovementMakerAddOn.java", "/addons/movement-maker/user-data/x"):
        try: urllib.request.urlopen(base + bad); raise AssertionError("served " + bad)
        except urllib.error.HTTPError as e: assert e.code in (404, 403), (bad, e.code)
    mv = {m["id"]: m for m in st["movements"]}
    clip_ids = {"m3d-clip-" + n for n in ("run", "jump", "dodge-roll", "crouch-walk", "sword-swing", "hit-react", "idle-breathe", "gentle-walk")}
    assert clip_ids <= set(mv) and all(mv[i]["builtin"] and mv[i]["type"] == "3d" and "clip" in mv[i]["tags"] for i in clip_ids), sorted(clip_ids - set(mv))
    assert all(mv[i].get("once") for i in ("m3d-clip-jump", "m3d-clip-dodge-roll", "m3d-clip-sword-swing", "m3d-clip-hit-react")) and not any(mv[i].get("once") for i in ("m3d-clip-run", "m3d-clip-crouch-walk", "m3d-clip-idle-breathe", "m3d-clip-gentle-walk"))
    assert call("DELETE", "/api/movements/m3d-clip-run")[0] == 400
    node = shutil.which("node")
    if node:
        r = subprocess.run([node, str(ROOT / "user-additional-features/3d player/user-accessible-features/movement maker/tests/movement_maker_test.mjs")], capture_output=True, text=True, timeout=180)
        assert r.returncode == 0, (r.stdout + r.stderr)[-1500:]
    else:
        skip("the movement maker's importer and generators (no node)")

    def alone(port, state_):
        ids = {a["id"] for a in state_.get("addons", [])}
        assert "3d-player" in ids and not ids & {"movement-maker", "prop-maker", "sculta-prop-maker"}, ids
        assert not any(m["id"].startswith("m3d-clip-") for m in state_["movements"]) and any(m["id"] == "m3d-walk-right" for m in state_["movements"])
        scripts = next(a for a in state_["addons"] if a["id"] == "3d-player")["scripts"]
        assert not any("movement" in x for x in scripts), scripts
    player_variant(ctx, "alone", [], alone)



def t_prop_maker(ctx):
    """2026-12-09: the 3D player's Prop maker (user-accessible-features/prop maker: our own generator, recipes as data): a nested add-on,
    its page and recipes served (not its server code), the recipes route, every recipe built for real (node); without its folder there
    is no route and no script, and the player's page is still there."""
    st = state()
    by = {a["id"]: a for a in st.get("addons", [])}
    assert "prop-maker" in by and not by["prop-maker"].get("problem"), list(by)
    assert by["prop-maker"]["scripts"] == ["/addons/prop-maker/page/prop-engine.js"], by["prop-maker"]["scripts"]
    assert "/addons/3d-player/page/prop-form.js" in by["3d-player"]["scripts"], by["3d-player"]["scripts"]
    base = f"http://127.0.0.1:{PORT}"
    assert urllib.request.urlopen(base + "/addons/prop-maker/page/prop-engine.js").status == 200
    for bad in ("/addons/prop-maker/server/PropMakerAddOn.java", "/addons/prop-maker/user-data/x"):
        try: urllib.request.urlopen(base + bad); raise AssertionError("served " + bad)
        except urllib.error.HTTPError as e: assert e.code in (404, 403), (bad, e.code)
    code, body = call("GET", "/api/prop-maker/recipes")
    assert code == 200 and {"sword", "shield", "bow", "spear", "mace", "gada", "wheel", "pillar", "throne", "crown", "lamp"} <= {r["id"] for r in body["recipes"]}, body
    assert all(r["params"] and r["parts"] for r in body["recipes"])
    # (2026-12-10) Draw a prop: a drawn recipe is kept in the studio's user data and listed with the others; a broken one is refused
    mine = {"id": "drawn", "name": "My Pot!", "what": "Drawn from scratch.", "params": [{"key": "size", "label": "Size", "type": "number", "min": 0.25, "max": 3, "step": 0.05, "def": 1}],
            "materials": {"m0": {"color": "#aa0000"}}, "parts": [{"shape": "box", "size": [1, 1, 1], "mat": "m0"}]}
    first, second = ok("/api/prop-maker/recipes", {"recipe": mine})["recipe"], ok("/api/prop-maker/recipes", {"recipe": mine})["recipe"]
    assert (first["id"], second["id"]) == ("my-my-pot", "my-my-pot-2"), (first["id"], second["id"])
    assert {"my-my-pot", "my-my-pot-2", "sword"} <= {r["id"] for r in call("GET", "/api/prop-maker/recipes")[1]["recipes"]}
    for bad in ({}, {**mine, "parts": []}, {**mine, "name": ""}, {**mine, "name": "../../x" * 20}):
        st, e = call("POST", "/api/prop-maker/recipes", {"recipe": bad})
        assert st == 400, (bad, st, e)
    node = shutil.which("node")
    if node:
        r = subprocess.run([node, str(ROOT / "user-additional-features/3d player/user-accessible-features/prop maker/tests/prop_maker_test.mjs")], capture_output=True, text=True, timeout=300)
        assert r.returncode == 0, (r.stdout + r.stderr)[-1500:]
    else:
        skip("the prop maker's generator (no node)")

    def only_this(port, state_):
        ids = {a["id"] for a in state_.get("addons", [])}
        assert {"3d-player", "prop-maker"} <= ids and not ids & {"movement-maker", "sculta-prop-maker"}, ids
        assert call_on(port, "GET", "/api/prop-maker/recipes")[0] == 200 and call_on(port, "GET", "/api/sculta-prop-maker/recipes")[0] != 200
    player_variant(ctx, "props", ["prop maker"], only_this)


def t_sculta_prop_maker(ctx):
    """2026-12-09: the 3D player's Sculta prop maker (GPL-3.0, optional, its own folder): listed, its page, Sculta's files and licence
    served (not its server code), recipes route, every recipe made with the real wasm (node); the GPL note and the licence are in
    its folder; nothing outside it mentions Sculta's files; without the folder there's no engine."""
    st = state()
    by = {a["id"]: a for a in st.get("addons", [])}
    assert "sculta-prop-maker" in by and not by["sculta-prop-maker"].get("problem"), list(by)
    assert by["sculta-prop-maker"]["scripts"] == ["/addons/sculta-prop-maker/page/sculta-engine.js"], by["sculta-prop-maker"]["scripts"]
    base = f"http://127.0.0.1:{PORT}"
    for u in ("/addons/sculta-prop-maker/page/sculta-engine.js", "/addons/sculta-prop-maker/sculta/edge.js", "/addons/sculta-prop-maker/sculta/sculta.wasm", "/addons/sculta-prop-maker/sculta/LICENSE"):
        assert urllib.request.urlopen(base + u).status == 200, u
    try: urllib.request.urlopen(base + "/addons/sculta-prop-maker/server/ScultaPropMakerAddOn.java"); raise AssertionError("served its server code")
    except urllib.error.HTTPError as e: assert e.code in (404, 403), e.code
    code, body = call("GET", "/api/sculta-prop-maker/recipes")
    assert code == 200 and {"goblet", "cogwheel", "arch-window", "trident", "vase"} <= {r["id"] for r in body["recipes"]}, body
    mine = {"id": "drawn", "name": "My Cup", "params": [{"key": "size", "label": "Size", "type": "number", "min": 0.25, "max": 3, "step": 0.05, "def": 1}], "script": ["s1 = box({size},{size},{size})"]}
    assert ok("/api/sculta-prop-maker/recipes", {"recipe": mine})["recipe"]["id"] == "my-my-cup"
    assert "my-my-cup" in {r["id"] for r in call("GET", "/api/sculta-prop-maker/recipes")[1]["recipes"]}
    st, e = call("POST", "/api/sculta-prop-maker/recipes", {"recipe": {**mine, "script": []}})
    assert st == 400, (st, e)
    folder = ROOT / "user-additional-features/3d player/user-accessible-features/sculta prop maker"
    assert "GNU GENERAL PUBLIC LICENSE" in (folder / "sculta/LICENSE").read_text() and "GPL" in (folder / "README.md").read_text()
    # the licence stays contained: no other file of the studio reads Sculta's files (the one place is its own folder)
    for f in list(ROOT.glob("src/**/*.java")) + list(ROOT.glob("static/*.js")) + list((ROOT / "user-additional-features").glob("*/page/*.js")) + list((ROOT / "user-additional-features").glob("*/server/*.java")) \
            + list((ROOT / "user-additional-features/3d player/user-accessible-features/movement maker").glob("page/*.js")) + list((ROOT / "user-additional-features/3d player/user-accessible-features/prop maker").glob("page/*.js")):
        assert "sculta/edge" not in f.read_text(errors="ignore") and "sculta.wasm" not in f.read_text(errors="ignore"), "Sculta's files are used outside its folder: " + str(f)
    node = shutil.which("node")
    if node:
        r = subprocess.run([node, str(folder / "tests/sculta_prop_maker_test.mjs")], capture_output=True, text=True, timeout=600)
        assert r.returncode == 0, (r.stdout + r.stderr)[-1500:]
    else:
        skip("the Sculta prop maker's recipes (no node)")

    def only_this(port, state_):
        ids = {a["id"] for a in state_.get("addons", [])}
        assert {"3d-player", "sculta-prop-maker"} <= ids and not ids & {"movement-maker", "prop-maker"}, ids
        assert call_on(port, "GET", "/api/sculta-prop-maker/recipes")[0] == 200 and call_on(port, "GET", "/api/prop-maker/recipes")[0] != 200
    player_variant(ctx, "sculta", ["sculta prop maker"], only_this)


def t_movement_types(ctx):
    """2026-12-03 (Ayan): movements and movable aspects are 2D ("rigged-2d") or 3D; a picture takes only its own type, a
    picture with no named parts none; mismatches made before are taken off once on start, listed in a marker file."""
    mv = {m["id"]: m for m in state()["movements"]}
    assert mv["m-head-bob"]["type"] == "rigged-2d" and mv["talk"]["type"] == "rigged-2d" and mv["m3d-bow"]["type"] == "3d", [(k, v.get("type")) for k, v in mv.items()][:5]
    asp = {a["id"]: a for a in ok("/api/aspects", method="GET")["aspects"]}
    assert asp["head"]["type"] == "rigged-2d" and asp["index-l"]["type"] == "3d" and asp["body"]["type"] == "3d" and asp["f-mouth-open"]["type"] == "3d" and asp["f-eye-closure-r"]["type"] == "3d", list(asp)[:5]
    assert call("POST", "/api/aspects", {"id": "head", "type": "3d"})[0] == 400
    own = ok("/api/movements", {"name": "TEST type own", "steps": [{"part": "head", "kind": "nod"}]})
    assert own["type"] == "rigged-2d", own
    three = ok("/api/movements", {"name": "TEST type three", "type": "3d", "steps": [{"part": "head", "kind": "nod"}]})
    assert three["type"] == "3d" and call("POST", "/api/movements", {"id": three["id"], "type": "rigged-2d"})[0] == 400
    assert call("POST", "/api/movements", {"name": "TEST type bad", "type": "4d", "steps": [{"part": "head", "kind": "nod"}]})[0] == 400
    rigged = ok("/api/images/code", {"name": "TEST type rigged", "svg": RIGGED, "tags": ["thing"]})
    plain = ok("/api/images/code", {"name": "TEST type plain", "svg": RIGGED.replace("ps-", "q-"), "tags": ["thing"]})
    ok(f"/api/images/{rigged['id']}", {"moves": {"custom": [{"movement": own["id"]}]}})
    for img, m, why in ((rigged, "m3d-bow", "3D objects"), (rigged, three["id"], "3D objects"), (plain, own["id"], "no named parts")):
        st_, d = call("POST", f"/api/images/{img['id']}", {"moves": {"custom": [{"movement": m}]}})
        assert st_ == 400 and why in d["error"], (img["name"], m, st_, d)
    glb = make_test_glb(ctx)
    if glb:
        up = ok_raw("/api/3d-player/upload?name=Typed", glb)
        png = "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg=="
        im = ok("/api/3d-player/models", {"name": "TEST type 3d", "file": up["file"], "poster": png})
        ok(f"/api/images/{im['id']}", {"moves": {"custom": [{"movement": "m3d-bow"}, {"movement": three["id"]}]}})
        st_, d = call("POST", f"/api/images/{im['id']}", {"moves": {"custom": [{"movement": "m-head-bob"}]}})
        assert st_ == 400 and "drawn (2D)" in d["error"], d
        ok(f"/api/images/{im['id']}?force=1", method="DELETE")
    # a studio from before: a drawn picture carrying a 3D movement loses it once on start, and says so
    port = 8789
    if call_on(port, "GET", "/api/state")[0] != 0:
        raise AssertionError(f"port {port} is busy")
    data = Path(ctx["data"]).parent / "types-data"
    env = {**os.environ, "PIXEL_STUDIOS_DATA": str(data), "PIXEL_STUDIOS_PORT": str(port), "PIXEL_STUDIOS_SETTINGS": str(Path(ctx["data"]).parent / "settings.txt")}

    def run(fn):
        log = open(data.parent / "types-server.log", "a")
        proc = subprocess.Popen(["java", "-cp", classes(), "pixelstudios.Main"], cwd=ROOT, env=env, stdout=log, stderr=subprocess.STDOUT, start_new_session=True)
        try:
            wait(lambda: call_on(port, "GET", "/api/state")[0] == 200 or proc.poll() is not None, "types server start", 120)
            return fn()
        finally:
            os.killpg(proc.pid, signal.SIGTERM)
            proc.wait(15)
            log.close()

    made = {}

    def first():
        st_, a = call_on(port, "POST", "/api/images/code", {"name": "Old bird", "svg": RIGGED, "tags": ["thing"]})
        assert st_ == 200, a
        made["id"] = a["id"]
    run(first)
    rec = next(data.rglob(f"{made['id']}.json"))
    r = json.loads(rec.read_text())
    r["moves"] = {"custom": [{"movement": "m3d-bow", "speed": 2}, {"movement": "m-head-bob"}]}
    rec.write_text(json.dumps(r))
    marker = data / "settings" / "movement-types.json"
    assert marker.exists()
    marker.unlink()   # as a studio from before this change

    def second():
        img = next(x for x in call_on(port, "GET", "/api/state")[1]["images"] if x["id"] == made["id"])
        assert img["moves"]["custom"] == [{"movement": "m-head-bob"}], img["moves"]
        m = json.loads(marker.read_text())
        assert m["removed"][0]["name"] == "Bow" and m["removed"][0]["was"] == {"movement": "m3d-bow", "speed": 2}, m
    run(second)
    for i in (rigged, plain):
        ok(f"/api/images/{i['id']}?force=1", method="DELETE")
    for m in (own, three):
        ok("/api/movements/" + m["id"], method="DELETE")


def t_tool_only(ctx):
    """2026-12-03 (Ayan): an add-on on its own (start.sh: PIXEL_STUDIOS_TOOL) keeps only what it uses in its user-data/:
    settings at start; a saved voice adds media/ and versions/; no example projects, captions, guides or downloads/."""
    port = 8784
    if call_on(port, "GET", "/api/state")[0] != 0:
        raise AssertionError(f"port {port} is busy")
    data = Path(ctx["data"]).parent / "tool-data"
    env = {**os.environ, "PIXEL_STUDIOS_DATA": str(data), "PIXEL_STUDIOS_PORT": str(port), "PIXEL_STUDIOS_TOOL": "voice-studio",
           "PIXEL_STUDIOS_SETTINGS": str(Path(ctx["data"]).parent / "settings.txt")}
    log = open(data.parent / "tool-server.log", "a")
    proc = subprocess.Popen(["java", "-cp", classes(), "pixelstudios.Main"], cwd=ROOT, env=env, stdout=log, stderr=subprocess.STDOUT, start_new_session=True)
    try:
        wait(lambda: call_on(port, "GET", "/api/state")[0] == 200 or proc.poll() is not None, "tool-only server start", 120)
        assert sorted(p.name for p in data.iterdir()) == ["settings"], sorted(p.name for p in data.iterdir())
        wav = data.parent / "tool-tone.wav"
        subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-f", "lavfi", "-i", "sine=frequency=220:duration=1", str(wav)], check=True)
        req = urllib.request.Request(f"http://127.0.0.1:{port}/api/voice-studio/piece", data=wav.read_bytes(), method="POST", headers={"X-Filename": "tone.wav"})
        piece = json.loads(urllib.request.urlopen(req).read())
        stc, d = call_on(port, "POST", "/api/voice-studio/save", {"plan": {"pieces": [{"piece": piece["id"]}]}, "name": "Tone", "tags": []})
        assert stc == 200 and d["audio"]["name"] == "Tone", (stc, d)
        assert sorted(p.name for p in data.iterdir()) == ["media", "settings", "versions"], sorted(p.name for p in data.iterdir())
        assert not list((data / "media").glob(".uploads/*")), "an upload part was left"
    finally:
        os.killpg(proc.pid, signal.SIGTERM)
        proc.wait(15)
        log.close()

def t_film_editor(ctx):
    """2026-12-08 (Ayan: a film editor add-on, post production from the Final video): its edit list round trip, checks,
    an export where a voice runs past a scene's cut (heard after the cut), two exports the same, the edited video as
    the Final video and back, Compile again, a scene changed after the edit, and its own projects of any files.
    Later 2026-12-08: Overlay above the scenes, a new scene pointed out once, captions following the Final video, the
    edit's files in a backup and in Recently deleted with the video."""
    import hashlib
    import zipfile
    tmp = ctx["data"].parent
    def vol(path, a, b):   # mean loudness (dB) of a stretch of the export's sound
        r = subprocess.run(["ffmpeg", "-v", "info", "-ss", str(a), "-t", str(b - a), "-i", str(path), "-af", "volumedetect", "-f", "null", "-"], capture_output=True, text=True)
        m = re.search(r"mean_volume: (-?[\d.]+|-inf) dB", r.stderr)
        return -200.0 if not m or m.group(1) == "-inf" else float(m.group(1))
    def frames(path):   # what it shows and sounds like, frame by frame (not the file's dates)
        r = subprocess.run(["ffmpeg", "-v", "error", "-i", str(path), "-f", "framemd5", "-"], capture_output=True, text=True)
        return hashlib.sha256("\n".join(l for l in r.stdout.splitlines() if not l.startswith("#")).encode()).hexdigest()
    tone = tmp / "fe-voice.wav"
    subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", "sine=f=880:duration=2.5", str(tone)], check=True)
    st_, au = call("POST", "/api/audio/upload?kind=voice&name=FE%20voice", raw=tone.read_bytes(), headers={"X-Filename": "fe-voice.wav"})
    assert st_ == 200, au
    aid = (au.get("audio") or au)["id"]
    p = ok("/api/projects", {"name": "TEST film editor", "topic": "t", "site": "kling", "format": "vertical"})
    r = new_reel(p["id"], "TEST film editor v", prompts=("a", "b"))
    rid = r["id"]
    try:
        for i in (0, 1):
            import_and_wait(r, i, ctx["videos"]["tall"])
        built(r)
        compiled = reel(rid)["final"]
        d = ok(f"/api/film-editor/reel/{rid}", method="GET")
        assert not d["saved"] and len(d["scenes"]) == 2, d
        doc = d["doc"]
        scenes = [x for x in doc["items"] if x["src"].get("scene")]
        assert [x["track"] for x in scenes] == ["v1", "v1"] and scenes[0]["at"] == 0 and abs(scenes[1]["at"] - scenes[0]["len"]) < 0.01, scenes
        cut = scenes[1]["at"]
        # the scenes' own sound off, and a voice from 1 s before the cut to 1 s after it
        for x in scenes:
            x["mute"] = True
        doc["items"].append({"id": "it-voice1", "track": "a1", "src": {"audio": aid}, "name": "Voice over the cut", "at": round(cut - 1, 3), "in": 0, "len": 2.0, "speed": 1, "volume": 100, "fade_in": 0, "fade_out": 0})
        doc["end_fade"] = 0
        # checks
        bad = json.loads(json.dumps(doc)); bad["items"][-1]["track"] = "v1"
        st_, e = call("POST", f"/api/film-editor/reel/{rid}", {"doc": bad}); assert st_ == 400 and "sound track" in e["error"], e
        bad = json.loads(json.dumps(doc)); bad["items"][-1]["speed"] = 9
        st_, e = call("POST", f"/api/film-editor/reel/{rid}", {"doc": bad}); assert st_ == 400 and "speed" in e["error"], e
        bad = json.loads(json.dumps(doc)); bad["items"][-1]["src"] = {"media": "m-000000"}
        st_, e = call("POST", f"/api/film-editor/reel/{rid}", {"doc": bad}); assert st_ == 400, e
        # round trip
        ok(f"/api/film-editor/reel/{rid}", {"doc": doc})
        d2 = ok(f"/api/film-editor/reel/{rid}", method="GET")
        assert d2["saved"] and d2["doc"]["items"] == doc["items"] and d2["doc"]["tracks"] == doc["tracks"], (d2["doc"]["items"], doc["items"])
        # export: it becomes the Final video, the compiled one kept
        x = ok(f"/api/film-editor/reel/{rid}/export")
        rr = reel(rid)
        assert rr["final"] == rr["post"]["file"] and rr["post"]["use"] and rr["final_compiled"]["file"] == compiled, rr
        out = ctx["data"] / rr["final"]
        assert abs(rr["final_duration"] - (scenes[1]["at"] + scenes[1]["len"])) < 0.15, rr["final_duration"]
        check_spec(out, 1080, 1920)
        # the voice is heard before and after the cut, nothing before it starts or after it ends
        assert vol(out, 0.2, cut - 1.3) < -60, vol(out, 0.2, cut - 1.3)
        assert vol(out, cut - 0.8, cut - 0.2) > -30, vol(out, cut - 0.8, cut - 0.2)
        assert vol(out, cut + 0.2, cut + 0.8) > -30, vol(out, cut + 0.2, cut + 0.8)
        assert vol(out, cut + 1.3, cut + 2.4) < -60, vol(out, cut + 1.3, cut + 2.4)
        first = frames(out)
        ok(f"/api/film-editor/reel/{rid}/export")
        assert frames(ctx["data"] / reel(rid)["final"]) == first, "two exports of the same edit differ"
        # the Final video back to the compiled one, and to the edit again
        ok(f"/api/film-editor/reel/{rid}/use", {"edited": False})
        rr = reel(rid)
        assert rr["final"] == compiled and not rr.get("final_compiled") and rr["post"]["use"] is False, rr
        ok(f"/api/film-editor/reel/{rid}/use", {"edited": True})
        assert reel(rid)["final"] == reel(rid)["post"]["file"]
        # Compile again: the compiled video is the Final video; the edit is kept, out of date
        built(r)
        rr = reel(rid)
        assert rr["final"] == compiled and rr["post"]["use"] is False and rr["post"]["stale"] and not rr.get("final_compiled"), rr
        # a scene trimmed after the edit: its piece keeps its place, its length fits
        c1 = rr["clips"][1]["id"]
        ok(f"/api/reels/{rid}/clips/{c1}", {"edit": {"start": 0, "end": 1.5}})
        d3 = ok(f"/api/film-editor/reel/{rid}", method="GET")
        s1 = next(x for x in d3["doc"]["items"] if x["src"].get("scene") == c1)
        assert s1["changed"] and s1["len"] <= 1.52 and abs(s1["at"] - cut) < 0.01 and d3["notes"], (s1, d3["notes"])
        # a still of a scene, served
        fr = ok("/api/film-editor/frame", {"reel": rid, "src": {"scene": c1}, "t": 0.5})
        st_, _ = call("GET", "/" + fr["url"]); assert st_ == 200, st_
        # forget the edit: laid out as Compile joins it again
        ok(f"/api/film-editor/reel/{rid}", method="DELETE")
        d4 = ok(f"/api/film-editor/reel/{rid}", method="GET")
        assert not d4["saved"], d4
        # (later 2026-12-08) Overlay is above the scenes (the list is top to bottom), and every scene is known
        assert [t["id"] for t in d4["doc"]["tracks"]][:2] == ["v2", "v1"] and sorted(d4["doc"]["scenes_seen"]) == sorted(c["id"] for c in rr["clips"]), d4["doc"]
        # a scene the edit hasn't seen yet is pointed out once, and never put in by itself
        c0 = rr["clips"][0]["id"]
        doc4 = d4["doc"]; doc4["items"] = [x for x in doc4["items"] if x["src"].get("scene") != c1]; doc4["scenes_seen"] = [c0]
        ok(f"/api/film-editor/reel/{rid}", {"doc": doc4})
        d5 = ok(f"/api/film-editor/reel/{rid}", method="GET")
        assert any("New in the video" in n for n in d5["notes"]) and not any(x["src"].get("scene") == c1 for x in d5["doc"]["items"]), d5["notes"]
        assert not any("New in the video" in n for n in ok(f"/api/film-editor/reel/{rid}", method="GET")["notes"])
        # a captioned version follows the Final video it was made from
        ok(f"/api/film-editor/reel/{rid}/export")
        ok(f"/api/reels/{rid}", {"captions": "site"})
        cap = ctx["data"] / reel(rid)["final"]
        st_, cr = call("POST", f"/api/reels/{rid}/captions/upload", raw=cap.read_bytes(), headers={"X-Filename": "captioned.mp4"})
        assert st_ == 200 and cr["captioned"]["status"] == "ready" and not cr["captioned"]["stale"] and cr["captioned"]["from"].startswith(reel(rid)["final"] + "|"), cr.get("captioned")
        assert ok(f"/api/film-editor/reel/{rid}/use", {"edited": False})["reel"]["captioned"]["stale"]
        assert not ok(f"/api/film-editor/reel/{rid}/use", {"edited": True})["reel"]["captioned"]["stale"]
        # the edit's own files (a still) go into a backup with the video, and into Recently deleted with it and back
        bk = ok("/api/backup/export", {"projects": [p["id"]], "media": True})
        with zipfile.ZipFile(ctx["data"] / bk["file"]) as z:
            man = json.loads(z.read("backup.json"))
            own = [n for n in man["files"] if n.startswith(f"film-editor/video-{rid}/")]
            assert own and all(man["files"][n] == f"reel:{rid}" for n in own) and all(n in z.namelist() for n in own), own
        (ctx["data"] / bk["file"]).unlink()
        ok(f"/api/reels/{rid}", method="DELETE")
        assert not (ctx["data"] / f"film-editor/video-{rid}").exists()
        item = next(x for x in ok("/api/bin", method="GET")["items"] if x.get("meta", {}).get("id") == rid)
        assert f"film-editor/video-{rid}" in item["files"], item
        ok("/api/bin/restore", {"ids": [item["id"]]})
        st_, _ = call("GET", "/" + fr["url"]); assert st_ == 200, st_
    finally:
        call("DELETE", f"/api/reels/{rid}")
        call("DELETE", f"/api/projects/{p['id']}")
    # its own projects: any files from the Mac
    fp = ok("/api/film-editor/projects", {"name": "TEST film", "ratio": "landscape"})
    pid = fp["id"]
    st_, e = call("POST", "/api/film-editor/projects", {"name": "x", "ratio": "round"}); assert st_ == 400
    st_, m = call("POST", f"/api/film-editor/media?project={pid}", raw=ctx["videos"]["wide"].read_bytes(), headers={"X-Filename": "wide.mp4"})
    assert st_ == 200 and m["media"]["kind"] == "video" and m["media"]["duration"] > 2, m
    st_, e = call("POST", f"/api/film-editor/media?project={pid}", raw=b"nope", headers={"X-Filename": "notes.txt"}); assert st_ == 400
    st_, _ = call("GET", "/" + m["url"]); assert st_ == 200, st_
    doc = ok(f"/api/film-editor/projects/{pid}", method="GET")["doc"]
    doc["media"] = [m["media"]]
    doc["items"] = [{"id": "it-a", "track": "v1", "src": {"media": m["media"]["id"]}, "name": "Wide", "at": 0, "in": 0.5, "len": 1.5, "speed": 1, "volume": 100},
                    {"id": "it-b", "track": "v1", "src": {"media": m["media"]["id"]}, "name": "Wide fast", "at": 1.5, "in": 0, "len": 1.0, "speed": 2, "volume": 100, "fade_out": 0.3}]
    ok(f"/api/film-editor/projects/{pid}", {"doc": doc})
    assert any(x["id"] == pid for x in ok("/api/film-editor/projects", method="GET")["projects"])
    ex = ok(f"/api/film-editor/projects/{pid}/export", {})
    assert abs(ex["duration"] - 2.5) < 0.15, ex
    check_spec(ctx["data"] / ex["file"], 1920, 1080)
    ok(f"/api/film-editor/projects/{pid}", method="DELETE")
    st_, _ = call("GET", f"/api/film-editor/projects/{pid}"); assert st_ == 404


def t_music_beds(ctx):
    """2026-12-09 (Ayan): music beds in the voice studio: quiet music made by code from a fixed seed (the same settings,
    the same track), moods and instruments, checked settings, saved in Catalog → Audios as kind "music" with the settings
    kept to make it again; the page and the docs say so."""
    import hashlib, io, wave
    cat = ok("/api/voice-studio/music/moods", method="GET")
    assert [m["id"] for m in cat["moods"]] == ["calm", "tense", "epic", "playful", "devotional"], cat["moods"]
    assert cat["instruments"] == ["tanpura", "pad", "flute", "tabla", "bass", "piano"] and cat["limits"]["length"] == [5, 120], cat
    def made(settings):
        d = ok("/api/voice-studio/music/render", {"settings": settings})
        st, raw = call("GET", "/" + d["url"])
        assert st == 200 and raw[:4] == b"RIFF", (st, d)
        return d, raw
    d1, a = made({"mood": "calm", "length": 6, "seed": 5})
    d2, b = made({"mood": "calm", "length": 6, "seed": 5})
    assert hashlib.md5(a).hexdigest() == hashlib.md5(b).hexdigest(), "the same settings give the same track"
    _, c = made({"mood": "calm", "length": 6, "seed": 6})
    assert hashlib.md5(a).hexdigest() != hashlib.md5(c).hexdigest(), "another seed, other notes"
    w = wave.open(io.BytesIO(a))
    assert (w.getframerate(), w.getnchannels(), w.getsampwidth(), w.getnframes()) == (48000, 1, 2, 6 * 48000), w.getparams()
    pcm = w.readframes(w.getnframes())
    import array
    xs = array.array("h"); xs.frombytes(pcm)
    assert 0.6 < max(abs(x) for x in xs) / 32768 < 0.72, "its peak is about -3 dB"
    assert d1["settings"] == {"mood": "calm", "key": "C", "tempo": 60, "length": 6, "instruments": ["tanpura", "pad"], "seed": 5}, d1["settings"]
    # every mood and instrument makes a track; an instrument added changes it
    for m in ("tense", "epic", "playful", "devotional"):
        d, raw = made({"mood": m, "length": 5, "seed": 1})
        assert d["settings"]["mood"] == m and abs(d["duration"] - 5) < 0.01
    _, with_flute = made({"mood": "calm", "length": 10, "seed": 5, "instruments": ["tanpura", "pad", "flute"]})
    _, without = made({"mood": "calm", "length": 10, "seed": 5})
    assert with_flute != without
    # a seed left out is drawn and given back
    assert isinstance(ok("/api/voice-studio/music/render", {"settings": {"length": 5}})["settings"]["seed"], int)
    for bad, why in (({"mood": "jazz"}, "mood is"), ({"key": "H"}, "key is"), ({"tempo": 10}, "tempo is"), ({"length": 4}, "length is"), ({"length": 500}, "length is"),
                     ({"instruments": []}, "instruments is"), ({"instruments": ["kazoo"]}, "instrument is"), ({"seed": -1}, "seed is"), ({"seed": 1.5}, "seed is"), ({"colour": 1}, "not")):
        st, e = call("POST", "/api/voice-studio/music/render", {"settings": bad})
        assert st == 400 and why in e["error"], (bad, st, e)
    # saved in Catalog → Audios, its settings kept
    saved = ok("/api/voice-studio/music/save", {"settings": {"mood": "devotional", "length": 8, "seed": 11}, "name": "TEST bed", "tags": ["temple"]})["audio"]
    try:
        assert saved["kind"] == "music" and saved["music"]["mood"] == "devotional" and saved["music"]["seed"] == 11 and abs(saved["duration"] - 8) < 0.1, saved
        assert saved["tags"][:2] == ["music bed", "devotional"] and "temple" in saved["tags"], saved["tags"]
        assert next(x for x in state()["audio"] if x["id"] == saved["id"])["music"]["key"] == "F"
        for body in ({"settings": {}, "name": ""}, {"settings": {"mood": "x"}, "name": "TEST bad"}, {"settings": {}, "name": "x" * 81}, {"settings": {}, "name": "TEST bad", "tags": ["x" * 80]}):
            assert call("POST", "/api/voice-studio/music/save", body)[0] == 400, body
    finally:
        ok(f"/api/audio/{saved['id']}", method="DELETE")
    # the page and the docs
    vs = (ROOT / "user-additional-features" / "voice studio" / "page" / "voice-studio.js").read_text()
    for part in ("async function musicBed(", "voice-studio/music/render", "voice-studio/music/save", "mb-hear", "vsp-music", "music: musicBed"):
        assert part in vs, part
    app = page_source()
    assert '["music", "🎼 Music bed"]' in app and "au-bed" in app
    assert "MusicBeds" in (ROOT / "user-additional-features" / "voice studio" / "server" / "VoiceStudio.java").read_text()


def t_sound_recipes(ctx):
    """2026-12-09 (Ayan: "an option to add code pieces ... to create sound effects", he chose recipes): a sound effect is
    a list of layers of plain settings, checked and rendered by the studio (nothing pasted ever runs); the same recipe
    gives the same sound; saved as an effect with its recipe kept; the page and the docs say so."""
    import array, hashlib, io, wave
    cat = ok("/api/voice-studio/sfx/starters", method="GET")
    assert [x["id"] for x in cat["starters"]] == ["bell", "whoosh", "drum", "impact", "zap", "ding", "wind", "heartbeat"], cat["starters"]
    assert cat["sources"][0] == "sine" and cat["filters"] == ["low", "high", "band"] and cat["limits"]["layers"] == 8, cat
    def made(recipe):
        d = ok("/api/voice-studio/sfx/render", {"recipe": recipe})
        st, raw = call("GET", "/" + d["url"])
        assert st == 200 and raw[:4] == b"RIFF", (st, d)
        return d, raw
    for x in cat["starters"]:
        d, raw = made(x["recipe"])
        w = wave.open(io.BytesIO(raw))
        assert (w.getframerate(), w.getnchannels(), w.getsampwidth()) == (48000, 1, 2) and abs(d["duration"] - x["recipe"]["length"]) < 0.01, x["id"]
        xs = array.array("h"); xs.frombytes(w.readframes(w.getnframes()))
        assert 0.6 < max(abs(v) for v in xs) / 32768 < 0.72, (x["id"], "its peak is about -3 dB")
    rec = {"length": 1, "seed": 4, "layers": [{"source": "noise-white", "decay": 0.2}]}
    _, a = made(rec)
    _, b = made(rec)
    _, c = made({**rec, "seed": 5})
    assert hashlib.md5(a).hexdigest() == hashlib.md5(b).hexdigest() and hashlib.md5(a).hexdigest() != hashlib.md5(c).hexdigest(), "same recipe, same sound; another seed, other noise"
    full = ok("/api/voice-studio/sfx/render", {"recipe": {"length": 1, "layers": [{"source": "sine", "freq": 300, "freq_end": 100}]}})["recipe"]["layers"][0]
    assert full["source"] == "sine" and full["freq"] == 300 and full["freq_end"] == 100 and full["attack"] == 0.005 and full["gain"] == 80, full
    two = lambda **k: {"length": 1, "layers": [{"source": "sine", **k}]}
    for bad, why in (({"layers": []}, "1 to 8 layers"), ({"layers": [{}] * 9}, "1 to 8 layers"), ({"length": 20, "layers": [{}]}, "length is"), ({"layers": [{"source": "violin"}]}, "layer 1: source is"),
                     ({"layers": [{"freq": 5}]}, "layer 1: freq is"), (two(filter={"type": "wobble", "freq": 100}), "filter type is"), (two(filter={"type": "low", "freq": 100, "cutoff": 3}), "A filter has"),
                     (two(echo={"delay": 5}), "delay is"), (two(repeat={"count": 99}), "count is"), (two(colour=1), "A layer has"), ({"layers": [{}, {"gain": 500}]}, "layer 2: gain is"),
                     ({"layers": [{}], "code": "x"}, "A recipe has"), ({"layers": ["os.system('x')"]}, "layer 1 is a group"), ({"seed": -1, "layers": [{}]}, "seed is")):
        st, e = call("POST", "/api/voice-studio/sfx/render", {"recipe": bad})
        assert st == 400 and why in e["error"], (bad, st, e)
    # saved as an effect, its recipe kept
    saved = ok("/api/voice-studio/sfx/save", {"recipe": cat["starters"][0]["recipe"], "name": "TEST bell", "tags": ["magic"]})["audio"]
    try:
        assert saved["kind"] == "effect" and saved["recipe"]["length"] == 3.5 and len(saved["recipe"]["layers"]) == 4 and abs(saved["duration"] - 3.5) < 0.1, saved
        assert saved["tags"][:2] == ["sound effect", "made from a recipe"] and "magic" in saved["tags"], saved["tags"]
        assert next(x for x in state()["audio"] if x["id"] == saved["id"])["recipe"]["seed"] == 1
        for body in ({"recipe": cat["starters"][0]["recipe"], "name": ""}, {"recipe": {"layers": []}, "name": "TEST bad"}, {"recipe": cat["starters"][0]["recipe"], "name": "x" * 81}):
            assert call("POST", "/api/voice-studio/sfx/save", body)[0] == 400, body
    finally:
        ok(f"/api/audio/{saved['id']}", method="DELETE")
    vs = (ROOT / "user-additional-features" / "voice studio" / "page" / "voice-studio.js").read_text()
    for part in ("async function soundMaker(", "voice-studio/sfx/render", "voice-studio/sfx/save", "sx-hear", "vsp-sfx", "sfx: soundMaker"):
        assert part in vs, part
    app = page_source()
    assert '["sfx", "🔊 Sound effect"]' in app and "au-recipe" in app
    assert "SoundRecipes" in (ROOT / "user-additional-features" / "voice studio" / "server" / "VoiceStudio.java").read_text()


def t_abc_tunes(ctx):
    """2026-12-09 (Ayan: ABC notation, the standard text format for melodies, for music beds): a tune written in ABC is read
    strictly (key, tempo, repeats, chord symbols, ties, tuplets; anything unknown refused with its line), its notes play at the
    right pitches as flute or piano, its chord symbols drive the pad and bass, nothing in it runs; saved beds keep the text."""
    import array, hashlib, io, wave, math
    B = "/api/voice-studio/music/"
    abc = 'X:1\nT:Twinkle\nM:4/4\nL:1/4\nQ:1/4=120\nK:C\n"C"CCGG|"F"AAG2|\n'
    d = ok(B + "abc", {"abc": abc})
    assert (d["title"], d["tonic"], d["tempo"], d["notes"], d["voices"], d["chords"], d["beats"]) == ("Twinkle", "C", 120, 7, 1, 2, 8.0), d
    def samples(settings):
        r = ok(B + "render", {"settings": settings})
        st, raw = call("GET", "/" + r["url"])
        assert st == 200 and raw[:4] == b"RIFF", st
        w = wave.open(io.BytesIO(raw)); xs = array.array("h"); xs.frombytes(w.readframes(w.getnframes()))
        return r, raw, xs
    def freq(xs, t0, t1):   # the pitch (Hz) of a stretch of the melody alone, by autocorrelation (the first strong repeat)
        seg = [v / 32768 for v in xs[int(t0 * 48000):int(t1 * 48000)]][:2400]
        n = len(seg) - 330
        cor = {lag: sum(seg[i] * seg[i + lag] for i in range(0, n, 2)) for lag in range(48, 330)}
        best = max(cor.values())
        lag = next(l for l in range(48, 330) if cor[l] > 0.9 * best and cor[l] >= cor.get(l - 1, 0) and cor[l] >= cor.get(l + 1, 0))
        return 48000 / lag
    for mel in ("flute", "piano"):
        r, raw, xs = samples({"abc": abc, "melody": mel, "instruments": [], "length": 6, "seed": 1})
        assert r["settings"]["tempo"] == 120 and r["settings"]["key"] == "C" and r["settings"]["abc"] == abc and r["settings"]["melody"] == mel, r["settings"]
        assert max(abs(v) for v in xs) / 32768 > 0.5, mel
        for i, hz in enumerate((261.6, 261.6, 392, 392, 440, 440, 392)):   # a note every half second at 120 quarter notes a minute
            got = freq(xs, i * 0.5 + 0.12, i * 0.5 + 0.42)
            assert abs(got - hz) / hz < 0.06, (mel, i, got, hz)
    a = ok(B + "render", {"settings": {"abc": abc, "seed": 4}})
    h = lambda r: hashlib.md5(call("GET", "/" + r["url"])[1]).hexdigest()
    assert h(a) == h(ok(B + "render", {"settings": {"abc": abc, "seed": 4}})), "same tune, same seed, same track"
    assert "flute" not in a["settings"]["instruments"] and "piano" not in a["settings"]["instruments"], a["settings"]["instruments"]
    ok(B + "render", {"settings": {"abc": 'X:1\nL:1/8\nK:Am\nA2 c e a2 e c|', "length": 12}})   # no chord symbols: the key note and its fifth
    for good, notes in (("X:1\nL:1/4\nK:C\n(3CDE F2|", 4), ("X:1\nL:1/4\nK:C\n|:CD:|EF|", 6), ("X:1\nL:1/4\nK:C\nC-C D|", 2), ("X:1\nL:1/4\nK:C\nV:1\nCD\nV:2\nEF", 4),
                        ("X:1\nL:1/8\nK:G\nF G f ^F =F|F2 F/2 F3/2|", 8), ("X:1\nK:Dmix\n!trill!C {B}c [CEG]2|", 3)):
        assert ok(B + "abc", {"abc": good})["notes"] == notes, good
    for bad, why in (("", "empty"), ("X:1\nCDE", "header line"), ("X:1\nK:C\nC `", "isn't understood"), ("X:1\nK:C\n[K:G]C", "inline fields"), ("X:1\nK:C\nC|1 D :|2 E", "numbered endings"),
                     ("X:1\nK:C\n\"foo\"C", "isn't a chord"), ("X:1\nM:3\nK:C\nC", "fraction"), ("X:1\nK:Hx\nC", "K: is a key"), ("X:1\nK:C\nz", "no notes"),
                     ("X:1\nK:C\nV:1\nV:2\nV:3\nV:4\nC", "at most 3 voices"), ("X:1\nK:C\n" + "C" * 2100, "more than 2000 notes"), ("X:1\nK:C\n" + "C" * 9000, "at most 8000"),
                     ("X:1\nK:C\nC\nK:G\nD", "changes inside the tune"), ("X:1\nK:C\nC & D", "isn't understood"), ("X:1\nL:1/4\nQ:abc\nK:C\nC", "Q:")):
        st, e = call("POST", B + "abc", {"abc": bad})
        assert st == 400 and why.lower() in e["error"].lower() or (bad == "" and st == 400), (bad[:30], st, e)
    assert "line 3" in call("POST", B + "abc", {"abc": "X:1\nK:C\nC `"})[1]["error"], "the line is named"
    for bad in ({"abc": 5}, {"melody": "flute"}, {"abc": abc, "melody": "tuba"}, {"abc": "X:1\nQ:1/4=300\nK:C\nC"}):
        assert call("POST", B + "render", {"settings": bad})[0] == 400, bad
    assert call("POST", B + "abc", {"abc": 5})[0] == 400
    s = ok(B + "save", {"settings": {"abc": abc, "melody": "piano"}, "name": "TEST tune"})["audio"]
    try:
        assert s["music"]["abc"] == abc and s["music"]["melody"] == "piano" and s["kind"] == "music", s
    finally:
        ok(f"/api/audio/{s['id']}", method="DELETE")
    vs = (ROOT / "user-additional-features" / "voice studio" / "page" / "voice-studio.js").read_text()
    for part in ("mb-abc", "music/abc", "abcCheck", "Write the tune (ABC notation)"):
        assert part in vs, part
    assert "AbcNotation" in (ROOT / "user-additional-features" / "voice studio" / "server" / "MusicBeds.java").read_text()


def t_sfxr_text(ctx):
    """2026-12-09 (Ayan: a code-based generator in a strict, existing format): sounds written as sfxr / jsfxr text, a fixed
    list of named numbers the studio checks and renders itself (nothing pasted runs); random ones drawn by kind on a seed;
    saved as an effect with its text kept; the page and the docs say so."""
    import array, hashlib, io, wave
    cat = ok("/api/voice-studio/sfxr/presets", method="GET")
    assert [x["id"] for x in cat["presets"]] == ["coin", "laser", "explosion", "powerup", "hit", "jump", "blip"], cat["presets"]
    assert len(cat["parameters"]) == 24 and cat["parameters"][0]["name"] == "wave_type", len(cat["parameters"])
    def made(params):
        d = ok("/api/voice-studio/sfxr/render", {"params": params})
        st, raw = call("GET", "/" + d["url"])
        assert st == 200 and raw[:4] == b"RIFF", (st, d)
        return d, raw
    for x in cat["presets"]:
        a = ok("/api/voice-studio/sfxr/make", {"preset": x["id"], "seed": 3})
        assert a == ok("/api/voice-studio/sfxr/make", {"preset": x["id"], "seed": 3}), "the same seed draws the same sound"
        assert a["params"] != ok("/api/voice-studio/sfxr/make", {"preset": x["id"], "seed": 4})["params"], x["id"]
        d, raw = made(a["params"])
        w = wave.open(io.BytesIO(raw))
        assert (w.getframerate(), w.getnchannels(), w.getsampwidth()) == (48000, 1, 2) and 0.02 < d["duration"] < 8, (x["id"], d)
        xs = array.array("h"); xs.frombytes(w.readframes(w.getnframes()))
        assert max(abs(v) for v in xs) / 32768 > 0.3 and all(abs(v) < 32768 for v in xs), x["id"]
    _, one = made({"wave_type": 2, "p_base_freq": 0.5, "p_env_decay": 0.3})
    _, two = made({"wave_type": 2, "p_base_freq": 0.5, "p_env_decay": 0.3})
    assert hashlib.md5(one).hexdigest() == hashlib.md5(two).hexdigest(), "the same text, the same sound"
    assert ok("/api/voice-studio/sfxr/render", {"params": {}})["params"]["p_env_sustain"] == 0.3, "anything left out is neutral"
    ok("/api/voice-studio/sfxr/render", {"params": {"oldParams": True, "sample_rate": 44100, "sample_size": 8, "wave_type": 3}})   # as jsfxr writes it
    for bad, why in (({"os": 1}, "isn't a sfxr parameter"), ({"p_base_freq": 2}, "p_base_freq is 0 to 1"), ({"p_freq_ramp": -2}, "p_freq_ramp is -1 to 1"), ({"wave_type": 4}, "wave_type is"),
                     ({"wave_type": 1.5}, "wave_type is"), ({"p_env_decay": "x"}, "p_env_decay is"), ({"sample_rate": 1234}, "sample_rate is"), ({"sample_size": 12}, "sample_size is"),
                     ({"oldParams": "yes"}, "oldParams is")):
        st, e = call("POST", "/api/voice-studio/sfxr/render", {"params": bad})
        assert st == 400 and why in e["error"], (bad, st, e)
    assert call("POST", "/api/voice-studio/sfxr/make", {"preset": "kazoo"})[0] == 400 and call("POST", "/api/voice-studio/sfxr/make", {"preset": "coin", "seed": -1})[0] == 400
    saved = ok("/api/voice-studio/sfxr/save", {"params": {"wave_type": 0, "p_base_freq": 0.6, "p_env_decay": 0.25}, "name": "TEST coin", "tags": ["game"]})["audio"]
    try:
        assert saved["kind"] == "effect" and saved["sfxr"]["p_base_freq"] == 0.6 and saved["tags"][:2] == ["sound effect", "sfxr"] and "game" in saved["tags"], saved
        for body in ({"params": {}, "name": ""}, {"params": {"bad": 1}, "name": "TEST bad"}, {"params": {}, "name": "x" * 81}):
            assert call("POST", "/api/voice-studio/sfxr/save", body)[0] == 400, body
    finally:
        ok(f"/api/audio/{saved['id']}", method="DELETE")
    vs = (ROOT / "user-additional-features" / "voice studio" / "page" / "voice-studio.js").read_text()
    for part in ("async function sfxrMaker(", "voice-studio/sfxr/render", "voice-studio/sfxr/save", "sf-hear", "vsp-sfxr", "sfxr: sfxrMaker"):
        assert part in vs, part
    assert "au-sfxr" in page_source()
    assert "SfxrSounds" in (ROOT / "user-additional-features" / "voice studio" / "server" / "VoiceStudio.java").read_text()


def t_voice_studio_dec8(ctx):
    """2026-12-08 (Ayan): the voice studio's own voices (named Voice and Clean settings, in the Voice tab's dropdown:
    added, renamed, changed, deleted, checked like a voice card's effects) and lyrics on a voice not for a scene (kept on
    the audio and its studio plan, each word timed; a scene's voice takes its words from the scene instead)."""
    tmp = _tmpdir("ps-vs8-")
    out = tmp / "a.wav"
    subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", "sine=frequency=220:duration=3", "-ar", "44100", str(out)], check=True)
    st, a = call("POST", "/api/voice-studio/piece", raw=out.read_bytes(), headers={"X-Filename": "take-1.wav"})
    assert st == 200, a
    before = {v["id"] for v in ok("/api/voice-studio/voices", method="GET")["voices"]}
    made, saved = [], []
    try:
        d = ok("/api/voice-studio/voices", {"name": "TEST My narrator", "voice": {"pitch": -2, "bass": 3, "echo": "room"}, "clean": {"denoise": "light", "normalize": True}})
        v = d["voice"]; made.append(v["id"])
        assert v["id"].startswith("vv-") and v["voice"] == {"pitch": -2, "bass": 3, "echo": "room"} and v["clean"] == {"denoise": "light", "normalize": True}, v
        assert any(x["id"] == v["id"] for x in ok("/api/voice-studio/voices", method="GET")["voices"])
        # names: unique (any case), 1-40 characters; settings checked like a voice card's effects; only these fields
        assert call("POST", "/api/voice-studio/voices", {"name": "test my NARRATOR"})[0] == 409
        assert call("POST", "/api/voice-studio/voices", {"name": ""})[0] == 400
        assert call("POST", "/api/voice-studio/voices", {"name": "x" * 41})[0] == 400
        assert call("POST", "/api/voice-studio/voices", {"name": "TEST bad", "voice": {"pitch": 30}})[0] == 400
        assert call("POST", "/api/voice-studio/voices", {"name": "TEST bad", "clean": {"denoise": "max"}})[0] == 400
        assert call("POST", "/api/voice-studio/voices", {"name": "TEST bad", "colour": "red"})[0] == 400
        # renamed: its settings stay; changed: its name stays
        r1 = ok("/api/voice-studio/voices", {"id": v["id"], "name": "TEST Deep narrator"})["voice"]
        assert r1["name"] == "TEST Deep narrator" and r1["voice"] == v["voice"] and r1["clean"] == v["clean"], r1
        r2 = ok("/api/voice-studio/voices", {"id": v["id"], "voice": {"pitch": -4}, "clean": {}})["voice"]
        assert r2["name"] == "TEST Deep narrator" and r2["voice"] == {"pitch": -4} and r2["clean"] == {}, r2
        assert call("POST", "/api/voice-studio/voices", {"id": "vv-nothere", "name": "x"})[0] == 404
        # the settings work as a take's in a render
        assert ok("/api/voice-studio/render", {"pieces": [{"piece": a["id"], "voice": r2["voice"], "clean": r2["clean"]}]})["duration"] > 2
        # lyrics: kept and timed on a voice saved to Catalog → Audios
        lyr = "Hello there my friend\nthis is a song"
        sv = ok("/api/voice-studio/save", {"plan": {"pieces": [{"piece": a["id"]}]}, "name": "TEST vs lyrics", "tags": [], "lyrics": lyr})
        au = sv["audio"]; saved.append(au["id"])
        assert au["lyrics"] == lyr and [w["word"] for w in au["words"]] == lyr.split(), au.get("words")
        assert all(0 <= w["start"] <= w["end"] <= 3.2 for w in au["words"]) and au["words"][-1]["end"] > au["words"][0]["start"], au["words"]
        kept = next(x for x in state()["audio"] if x["id"] == au["id"])
        assert kept["studio"]["lyrics"] == lyr and kept["lyrics"] == lyr, kept.get("studio")
        assert call("POST", "/api/voice-studio/save", {"plan": {"pieces": [{"piece": a["id"]}]}, "name": "TEST vs long", "tags": [], "lyrics": "x" * 4001})[0] == 400
        plain = ok("/api/voice-studio/save", {"plan": {"pieces": [{"piece": a["id"]}]}, "name": "TEST vs no lyrics", "tags": []})["audio"]; saved.append(plain["id"])
        assert "lyrics" not in plain and "words" not in plain, plain
        # deleted: gone from the list; what used its settings keeps them
        assert v["id"] not in {x["id"] for x in ok(f"/api/voice-studio/voices/{v['id']}", method="DELETE")["voices"]}
        made.remove(v["id"])
        assert call("DELETE", f"/api/voice-studio/voices/{v['id']}")[0] == 404
        assert {x["id"] for x in ok("/api/voice-studio/voices", method="GET")["voices"]} == before
    finally:
        for i in made:
            call("DELETE", f"/api/voice-studio/voices/{i}")
        for i in saved:
            call("DELETE", f"/api/audio/{i}")



def t_film_editor_review(ctx):
    """2026-12-08 (Ayan's review of the film editor): every voice of the video in the editor (a scene's own voice and the
    pieces after it, and ones added after the edit was made), never two pieces at once on a track, a piece placed,
    sized, cropped and cut into a shape on the frame (checked in the export's pixels), 💾 saved versions (kept, newest
    first, the Final video unchanged; deleted into Recently deleted and back), and a voice piece's words spoken."""
    tmp = ctx["data"].parent
    def px(path, t, fx, fy):   # the colour (r, g, b) at a share of the frame, t seconds in
        w, h = 1080, 1920
        r = subprocess.run(["ffmpeg", "-v", "error", "-ss", str(t), "-i", str(path), "-frames:v", "1", "-f", "rawvideo", "-pix_fmt", "rgb24", "-"], capture_output=True)
        i = (int(fy * h) * w + int(fx * w)) * 3
        return tuple(r.stdout[i:i + 3])
    def tone(name, f, d):
        x = tmp / name
        subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", f"sine=f={f}:duration={d}", str(x)], check=True)
        return x
    p = ok("/api/projects", {"name": "TEST fe review", "topic": "t", "site": "kling", "format": "vertical"})
    r = new_reel(p["id"], "TEST fe review v", prompts=("a", "b"))
    rid = r["id"]
    try:
        for i in (0, 1):
            import_and_wait(r, i, ctx["videos"]["tall"])
        c0 = r["clips"][0]["id"]
        st_, v = call("POST", f"/api/reels/{rid}/clips/{c0}/voice/upload", raw=tone("rv1.wav", 500, 1.5).read_bytes(), headers={"X-Filename": "rv1.wav"})
        assert st_ == 200, v
        main_voice = v["clip"]["voice"]["audio"]
        st_, a2 = call("POST", "/api/audio/upload?kind=voice&name=Piece%20two", raw=tone("rv2.wav", 700, 1.0).read_bytes(), headers={"X-Filename": "rv2.wav"})
        assert st_ == 200, a2
        piece = (a2.get("audio") or a2)["id"]
        # a piece at the scene's start: it overlaps the scene's own voice, so it goes on a voice track of its own
        ok(f"/api/reels/{rid}/clips/{c0}/voice-more", {"pieces": [{"audio": piece, "start": "start", "offset": 0.3}]})
        d = ok(f"/api/film-editor/reel/{rid}", method="GET")
        voices = [x for x in d["doc"]["items"] if x["src"].get("audio")]
        assert {x["src"]["audio"] for x in voices} == {main_voice, piece}, voices
        assert len({x["track"] for x in voices}) == 2, voices   # never two at once on one track
        names = {t["id"]: t["name"] for t in d["doc"]["tracks"]}
        assert all("Voices" in names[x["track"]] for x in voices), (voices, names)   # on voice tracks (not Sound effects)
        assert {x["audio"] for x in d["voices"]} == {main_voice, piece} and len(d["doc"]["voices_seen"]) == 2, d["voices"]
        # saved; then a voice piece added after: put in once, with a note
        ok(f"/api/film-editor/reel/{rid}", {"doc": d["doc"]})
        st_, a3 = call("POST", "/api/audio/upload?kind=voice&name=Piece%20three", raw=tone("rv3.wav", 900, 0.6).read_bytes(), headers={"X-Filename": "rv3.wav"})
        third = (a3.get("audio") or a3)["id"]
        ok(f"/api/reels/{rid}/clips/{c0}/voice-more", {"pieces": [{"audio": piece, "start": "start", "offset": 0.3}, {"audio": third, "start": "after", "offset": 0.1}]})
        d2 = ok(f"/api/film-editor/reel/{rid}", method="GET")
        assert any(x["src"].get("audio") == third for x in d2["doc"]["items"]) and any("wasn't in your edit" in n for n in d2["notes"]), d2["notes"]
        d3 = ok(f"/api/film-editor/reel/{rid}", method="GET")
        assert sum(1 for x in d3["doc"]["items"] if x["src"].get("audio") == third) == 1 and not any("wasn't in your edit" in n for n in d3["notes"]), d3["notes"]
        # a piece that starts after its scene ends (the voice before it is longer than the scene): listed in 🎙 Voices,
        # marked, not put on the timeline (Compile leaves it out); once it's inside the scene it's put in
        st_, a4 = call("POST", "/api/audio/upload?kind=voice&name=Piece%20four", raw=tone("rv4.wav", 800, 0.5).read_bytes(), headers={"X-Filename": "rv4.wav"})
        fourth = (a4.get("audio") or a4)["id"]
        two = [{"audio": piece, "start": "start", "offset": 0.3}, {"audio": third, "start": "after", "offset": 0.1}]
        ok(f"/api/reels/{rid}/clips/{c0}/voice-more", {"pieces": two + [{"audio": fourth, "start": "after", "offset": 25}]})
        d5 = ok(f"/api/film-editor/reel/{rid}", method="GET")
        v4 = [x for x in d5["voices"] if x["audio"] == fourth]
        assert len(v4) == 1 and v4[0].get("outside") == "after" and not any(x["src"].get("audio") == fourth for x in d5["doc"]["items"]), v4
        ok(f"/api/reels/{rid}/clips/{c0}/voice-more", {"pieces": two + [{"audio": fourth, "start": "after", "offset": 0.1}]})
        d3 = ok(f"/api/film-editor/reel/{rid}", method="GET")
        assert sum(1 for x in d3["doc"]["items"] if x["src"].get("audio") == fourth) == 1 and not any(x.get("outside") for x in d3["voices"]), d3["voices"]
        # two pieces at once on one track (sent anyway): the later one goes on another track
        doc = d3["doc"]
        sc = [x for x in doc["items"] if x["src"].get("scene")]
        sc[1]["at"] = round(sc[0]["at"] + 0.5, 3)
        ok(f"/api/film-editor/reel/{rid}", {"doc": doc})
        d4 = ok(f"/api/film-editor/reel/{rid}", method="GET")
        s4 = [x for x in d4["doc"]["items"] if x["src"].get("scene")]
        assert s4[0]["track"] != s4[1]["track"] and len(d4["doc"]["tracks"]) == len(doc["tracks"]), d4["doc"]["tracks"]   # onto the free track above (Overlay)
        v2 = next(t for t in d4["doc"]["tracks"] if t["id"] == s4[1]["track"])
        assert v2["kind"] == "video" and [t["id"] for t in d4["doc"]["tracks"]].index(v2["id"]) < [t["id"] for t in d4["doc"]["tracks"]].index(s4[0]["track"]), d4["doc"]["tracks"]   # above it
        # with Overlay taken there too, a new video track is added above
        doc = d4["doc"]
        s5 = [x for x in doc["items"] if x["src"].get("scene")]
        doc["items"].append({**s5[1], "id": "it-third", "track": s5[0]["track"], "at": round(s5[0]["at"] + 0.7, 3)})
        ok(f"/api/film-editor/reel/{rid}", {"doc": doc})
        d5 = ok(f"/api/film-editor/reel/{rid}", method="GET")["doc"]
        assert len(d5["tracks"]) == len(doc["tracks"]) + 1 and [t["kind"] for t in d5["tracks"]][:3] == ["video"] * 3, d5["tracks"]
        ids = [t["id"] for t in d5["tracks"]]
        for t in ids:   # nothing at once on any track
            on = sorted((x["at"], x["at"] + x["len"]) for x in d5["items"] if x["track"] == t)
            assert all(a[1] <= b[0] + 0.011 for a, b in zip(on, on[1:])), (t, on)
        ok(f"/api/film-editor/reel/{rid}", method="DELETE")   # back to as Compile joins it
        # place, size, crop and shape: checked, then drawn in the export as the page draws it
        doc = ok(f"/api/film-editor/reel/{rid}", method="GET")["doc"]
        pic = tmp / "fe-red.png"
        subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", "color=c=red:s=400x400", "-frames:v", "1", str(pic)], check=True)
        im = ok_raw("/api/images/upload?name=FE%20red", pic)
        imid = (im.get("image") or im)["id"]
        for x in doc["items"]:
            if x["src"].get("scene"): x["mute"] = True
        red = {"id": "it-red1", "track": "v2", "src": {"image": imid}, "name": "Red", "at": 0.2, "in": 0, "len": 2.0, "speed": 1, "volume": 100, "fade_in": 0, "fade_out": 0, "fit": "fill",
               "box": {"x": 0.5, "y": 0.5, "w": 0.4, "h": 0.4 * 1080 / 1920}, "shape": "circle"}
        for bad in ({"box": {"x": 0, "y": 0, "w": 0, "h": 1}}, {"crop": {"l": 0.6, "r": 0.6}}, {"shape": "blob"}, {"round": 2}):
            b = json.loads(json.dumps(doc)); b["items"].append({**red, **bad})
            st_, e = call("POST", f"/api/film-editor/reel/{rid}", {"doc": b}); assert st_ == 400, (bad, e)
        b = json.loads(json.dumps(doc)); b["items"].append({**red, "track": "a1", "src": {"audio": piece}})
        st_, e = call("POST", f"/api/film-editor/reel/{rid}", {"doc": b}); assert st_ == 400 and "video track" in e["error"], e
        doc["items"].append(red)
        doc["end_fade"] = 0
        ok(f"/api/film-editor/reel/{rid}", {"doc": doc})
        final_before = reel(rid).get("final")
        # 💾 saved versions: kept, newest first, the Final video unchanged
        s1 = ok(f"/api/film-editor/reel/{rid}/save", {"name": "Cut A"})["save"]
        s2 = ok(f"/api/film-editor/reel/{rid}/save", {"name": ""})["save"]
        rr = reel(rid)
        assert [x["id"] for x in rr["post_saves"]] == [s2["id"], s1["id"]] and s1["name"] == "Cut A" and s2["name"] == "Version 2", rr["post_saves"]
        assert rr.get("final") == final_before and not (rr.get("post") or {}).get("file"), rr.get("post")
        out = ctx["data"] / s1["file"]
        assert out.is_file() and abs(s1["duration"] - rr["post_saves"][0]["duration"]) < 0.05
        cx, cy = 0.7, 0.5 + 0.2 * 1080 / 1920   # the circle's middle (its box: x 0.5–0.9)
        mid, corner, out_of = px(out, 1.0, cx, cy), px(out, 1.0, 0.505, 0.505), px(out, 1.0, 0.3, 0.3)
        assert mid[0] > 200 and mid[1] < 60 and mid[2] < 60, mid   # red inside the circle
        isred = lambda c: c[0] > 200 and c[1] < 60 and c[2] < 60   # (the test video is magenta and green)
        assert not isred(corner), corner   # its box's corner is outside the circle
        assert not isred(out_of), out_of   # outside its box
        assert not isred(px(out, 2.6, cx, cy)), px(out, 2.6, cx, cy)   # after it ends
        # deleted into Recently deleted, and back
        ok(f"/api/film-editor/reel/{rid}/saves/{s1['id']}", method="DELETE")
        assert [x["id"] for x in reel(rid)["post_saves"]] == [s2["id"]] and not out.exists()
        item = next(x for x in ok("/api/bin", method="GET")["items"] if x["kind"] == "post-save" and x["meta"].get("reel") == rid)
        ok("/api/bin/restore", {"ids": [item["id"]]})
        assert [x["id"] for x in reel(rid)["post_saves"]] == [s2["id"], s1["id"]] and out.is_file()
        # a voice piece's words spoken: needs its words
        st_, e = call("POST", f"/api/reels/{rid}/clips/{c0}/voice-more/speak", {"text": ""}); assert st_ == 400 and "Write" in e["error"], e
        st_, e = call("POST", f"/api/reels/{rid}/clips/{c0}/voice-more/speak", {"text": "hi", "pick": "nope"}); assert st_ == 400, e
    finally:
        call("DELETE", f"/api/reels/{rid}")
        call("DELETE", f"/api/projects/{p['id']}")


def t_film_editor_tracks(ctx):
    """2026-12-08 (Ayan's track functions): a track's volume, opacity, colour, height and sync lock are checked and kept
    (100 % left out, as before), and the export uses them: a video track at 50 % opacity draws its picture half
    see-through, a sound track at 0 % is silent and at 100 % is heard."""
    tmp = ctx["data"].parent
    def px(path, t, fx, fy):
        w, h = 1080, 1920
        r = subprocess.run(["ffmpeg", "-v", "error", "-ss", str(t), "-i", str(path), "-frames:v", "1", "-f", "rawvideo", "-pix_fmt", "rgb24", "-"], capture_output=True)
        i = (int(fy * h) * w + int(fx * w)) * 3
        return tuple(r.stdout[i:i + 3])
    def loudest(path, t0, d):
        r = subprocess.run(["ffmpeg", "-v", "info", "-ss", str(t0), "-t", str(d), "-i", str(path), "-af", "volumedetect", "-f", "null", "-"], capture_output=True, text=True)
        m = re.search(r"max_volume: (-?[\d.]+|-inf) dB", r.stderr)
        return -999.0 if not m or m.group(1) == "-inf" else float(m.group(1))
    p = ok("/api/projects", {"name": "TEST fe tracks", "topic": "t", "site": "kling", "format": "vertical"})
    r = new_reel(p["id"], "TEST fe tracks v", prompts=("a",))
    rid = r["id"]
    try:
        import_and_wait(r, 0, ctx["videos"]["tall"])
        doc = ok(f"/api/film-editor/reel/{rid}", method="GET")["doc"]
        tr = {t["id"]: t for t in doc["tracks"]}
        for bad in ({"id": "a3", "volume": 250}, {"id": "a3", "opacity": 50}, {"id": "v2", "color": "beige"}, {"id": "v2", "size": "huge"}, {"id": "v2", "opacity": 120}):
            b = json.loads(json.dumps(doc))
            next(t for t in b["tracks"] if t["id"] == bad["id"]).update({k: v for k, v in bad.items() if k != "id"})
            st_, e = call("POST", f"/api/film-editor/reel/{rid}", {"doc": b}); assert st_ == 400, (bad, e)
        pic = tmp / "fe-red2.png"
        subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", "color=c=red:s=400x400", "-frames:v", "1", str(pic)], check=True)
        imid = (lambda im: (im.get("image") or im)["id"])(ok_raw("/api/images/upload?name=FE%20red%20two", pic))
        tone = tmp / "fe-tone2.wav"
        subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", "sine=f=600:duration=2", str(tone)], check=True)
        st_, a = call("POST", "/api/audio/upload?name=FE%20tone%20two", raw=tone.read_bytes(), headers={"X-Filename": "fe-tone2.wav"})
        aid = (a.get("audio") or a)["id"]
        for x in doc["items"]:
            if x["src"].get("scene"): x["mute"] = True
        tr["v1"]["hide"] = True   # black under the picture
        tr["v2"].update({"opacity": 50, "color": "blue", "size": "big", "sync": True})
        tr["a1"]["volume"] = 100
        tr["a2"]["volume"] = 0
        doc["items"] += [{"id": "it-red2", "track": "v2", "src": {"image": imid}, "name": "Red", "at": 0.2, "in": 0, "len": 2.0, "speed": 1, "volume": 100, "fade_in": 0, "fade_out": 0, "fit": "fill"},
                         {"id": "it-tone2", "track": "a2", "src": {"audio": aid}, "name": "Tone", "at": 0.2, "in": 0, "len": 1.8, "speed": 1, "volume": 100, "fade_in": 0, "fade_out": 0}]
        doc["items"] = [x for x in doc["items"] if x["track"] != "a1" or x["id"] == "it-tone2"]   # no voices
        doc["end_fade"] = 0
        ok(f"/api/film-editor/reel/{rid}", {"doc": doc})
        got = {t["id"]: t for t in ok(f"/api/film-editor/reel/{rid}", method="GET")["doc"]["tracks"]}
        assert got["v2"].get("opacity") == 50 and got["v2"].get("color") == "blue" and got["v2"].get("size") == "big" and got["v2"].get("sync") is True, got["v2"]
        assert "volume" not in got["a1"] and got["a2"].get("volume") == 0, (got["a1"], got["a2"])
        s1 = ok(f"/api/film-editor/reel/{rid}/save", {"name": "half"})["save"]
        out = ctx["data"] / s1["file"]
        c = px(out, 1.0, 0.5, 0.5)
        assert 90 < c[0] < 170 and c[1] < 40 and c[2] < 40, c   # red at half over black
        assert loudest(out, 0.4, 1.2) < -60, loudest(out, 0.4, 1.2)   # the sound track at 0 %
        doc = ok(f"/api/film-editor/reel/{rid}", method="GET")["doc"]
        for t in doc["tracks"]:
            t.pop("volume", None); t.pop("opacity", None)
        ok(f"/api/film-editor/reel/{rid}", {"doc": doc})
        s2 = ok(f"/api/film-editor/reel/{rid}/save", {"name": "full"})["save"]
        out2 = ctx["data"] / s2["file"]
        c2 = px(out2, 1.0, 0.5, 0.5)
        assert c2[0] > 220 and c2[1] < 40, c2   # the whole red
        assert loudest(out2, 0.4, 1.2) > -40, loudest(out2, 0.4, 1.2)   # heard (silence is below -60)
    finally:
        call("DELETE", f"/api/reels/{rid}")
        call("DELETE", f"/api/projects/{p['id']}")

def t_video_doc_voices(ctx):
    """2026-12-02: a video document's top-level voices (its own cards, with studio effects): checked, applied, exported;
    a scene's voice_pick may name one of them."""
    pr = ok("/api/projects", {"name": "TEST docv p", "topic": "t", "site": "kling", "format": "vertical", "template": "story-card"})
    r = new_reel(pr["id"], "TEST docv v", ("a",))
    doc = {"voices": [{"name": "Hero", "default": True, "effects": {"voice": {"pitch": -2, "autotune": "soft", "key": "auto", "scale": "auto"}}}],
           "scenes": [{"id": r["clips"][0]["id"], "narration": "hello", "voice_pick": "Hero"}]}
    chk = ok(f"/api/reels/{r['id']}/import", {"doc": doc})
    assert not [i for i in chk["issues"] if "voice" in i["id"]], chk["issues"]
    ok(f"/api/reels/{r['id']}/import", {"doc": doc, "apply": True})
    rr = reel(r["id"])
    hero = rr["voices"][0]
    assert hero["name"] == "Hero" and hero["effects"]["voice"]["pitch"] == -2 and rr["clips"][0]["voice_pick"] == hero["id"], rr["voices"]
    exp = ok(f"/api/reels/{r['id']}/export", method="GET")
    assert exp["voices"][0]["effects"]["voice"]["autotune"] == "soft", exp.get("voices")
    bad = ok(f"/api/reels/{r['id']}/import", {"doc": {"voices": [{"name": "X", "effects": {"voice": {"echo": "space"}}}]}})
    assert any(i["id"] == "voices" for i in bad["issues"]), bad["issues"]
    ok(f"/api/reels/{r['id']}", method="DELETE")
    ok(f"/api/projects/{pr['id']}", method="DELETE")


def t_voice_studio(ctx):
    """2026-12-02 (Ayan): a scene's voice uploaded or recorded in the voice studio: takes in, a plan rendered (trimmed,
    joined, cleaned, pitched, echoed, an effect mixed in, faded), saved to Catalog → Audios tagged "user recording", and
    as a scene's voice; a voice file uploaded for a scene ("uploaded voice"); text and captions moved in Layers."""
    tmp = _tmpdir("ps-vs-")
    def tone(name, f, d):
        out = tmp / name
        subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", f"sine=frequency={f}:duration={d}", "-ar", "44100", str(out)], check=True)
        return out.read_bytes()
    pr = ok("/api/projects", {"name": "TEST vs p", "topic": "t", "site": "kling", "format": "vertical", "template": "story-card"})
    r = new_reel(pr["id"], "TEST vs v", ("Hello there friend", "two"))
    c0 = r["clips"][0]["id"]
    # two takes in (any audio file: a browser's take is WebM or M4A; here WAV and MP3)
    st, a = call("POST", "/api/voice-studio/piece", raw=tone("a.wav", 220, 2), headers={"X-Filename": "take-1.wav"})
    assert st == 200 and abs(a["duration"] - 2) < 0.2 and a["id"].startswith("piece-"), (st, a)
    st, b = call("POST", "/api/voice-studio/piece", raw=tone("b.mp3", 330, 1.5), headers={"X-Filename": "take-2.mp3"})
    assert st == 200, b
    st, bad = call("POST", "/api/voice-studio/piece", raw=b"not audio at all", headers={"X-Filename": "x.webm"})
    assert st in (400, 502), (st, bad)
    # an effect from Catalog → Audios
    st, fx = call("POST", "/api/audio/upload?kind=effect&name=TEST%20vs%20ding&tags=bell,test", raw=tone("fx.wav", 880, 0.4), headers={"X-Filename": "ding.wav"})
    assert st == 200 and fx["tags"] == ["bell", "test"], fx
    plan = {"pieces": [{"piece": a["id"], "from": 0.2, "to": 1.6, "gap": 0.3}, {"piece": b["id"], "volume": 80}],
            "clean": {"denoise": "light", "rumble": True, "deess": True, "compress": True, "normalize": True},
            "voice": {"pitch": -3, "speed": 1.1, "echo": "room", "look": "radio", "bass": 2},
            "finish": {"fade_in": 0.1, "fade_out": 0.3, "gain": -1}, "sfx": [{"audio": fx["id"], "at": 0.5, "volume": 60}]}
    rnd = ok("/api/voice-studio/render", plan)
    assert 2.0 < rnd["duration"] < 3.6, rnd   # (1.4 + 0.3 + 1.5) s, a little faster
    assert call("GET", "/" + rnd["url"])[0] == 200
    for wrong in ({"pieces": []}, {"pieces": [{"piece": "piece-000000000000"}]}, {"pieces": [{"piece": a["id"]}], "voice": {"pitch": 30}},
                  {"pieces": [{"piece": a["id"]}], "clean": {"denoise": "max"}}, {"pieces": [{"piece": "../../x"}]}):
        assert call("POST", "/api/voice-studio/render", wrong)[0] == 400, wrong
    # saved to Catalog → Audios: a voiceover tagged "user recording"
    sv = ok("/api/voice-studio/save", {"plan": plan, "name": "TEST vs catalog", "tags": ["hero"]})
    assert sv["audio"]["kind"] == "voice" and sv["audio"]["tags"][:2] == ["user recording", "hero"], sv
    assert next(a for a in state()["audio"] if a["id"] == sv["audio"]["id"]).get("source") == "voice studio"   # (2026-12-03) where it came from
    # saved as the scene's voice: each take with its own settings (one split in two), kept to open again
    per = {"pieces": [{"piece": a["id"], "to": 1.0, "name": "Take 1 a", "clean": {"normalize": True}, "voice": {"pitch": 2}},
                      {"piece": a["id"], "from": 1.0, "name": "Take 1 b", "clean": {"denoise": "strong"}, "voice": {"look": "robot"}}],
           "finish": {"fade_out": 0.2}}
    assert 1.8 < ok("/api/voice-studio/render", per)["duration"] < 2.2
    assert call("POST", "/api/voice-studio/render", {"pieces": [{"piece": a["id"], "voice": {"echo": "space"}}]})[0] == 400
    sc = ok("/api/voice-studio/save", {"plan": per, "name": "TEST vs scene", "tags": [], "reel": r["id"], "clip": c0})
    v = sc["clip"]["voice"]
    assert v["source"] == "recording" and v["audio"] == sc["audio"]["id"] and "user recording" in sc["audio"]["tags"], sc
    kept = next(x for x in state()["audio"] if x["id"] == sc["audio"]["id"])["studio"]
    ks = [x["piece"] for x in kept["pieces"]]
    assert ks[0] == ks[1] and ks[0].startswith("kept-") and kept["pieces"][1]["voice"] == {"look": "robot"}, kept   # one recording kept once
    assert call("GET", "/" + kept["pieces"][0]["url"])[0] == 200
    assert 1.8 < ok("/api/voice-studio/render", {"pieces": kept["pieces"]})["duration"] < 2.2   # it plays again from what was kept
    # a file uploaded for the scene: the recording before goes to Recently deleted
    st, up = call("POST", f"/api/reels/{r['id']}/clips/{c0}/voice/upload?name=TEST%20vs%20up", raw=tone("u.m4a", 260, 1.2), headers={"X-Filename": "mine.m4a"})
    assert st == 200 and up["clip"]["voice"]["source"] == "upload" and up["audio"]["tags"] == ["uploaded voice"], up
    assert not any(x["id"] == sc["audio"]["id"] for x in state()["audio"])
    st, d = call("POST", f"/api/reels/{r['id']}/clips/{c0}/voice/upload", raw=b"x", headers={"X-Filename": "notes.txt"})
    assert st == 400, d
    # (2026-12-02) autotune: a 225 Hz tone (between A 220 and A♯ 233) comes out on A (hard, chromatic)
    st, t225 = call("POST", "/api/voice-studio/piece", raw=tone("t.wav", 225, 1.5), headers={"X-Filename": "t.wav"})
    tuned = ok("/api/voice-studio/render", {"pieces": [{"piece": t225["id"], "voice": {"autotune": "hard", "key": "A", "scale": "chromatic"}}]})
    raw = subprocess.run(["ffmpeg", "-v", "error", "-ss", "0.4", "-t", "0.8", "-i", str(ctx["data"] / tuned["url"].removeprefix("user-data/")), "-f", "s16le", "-ac", "1", "-ar", "48000", "-"], capture_output=True).stdout
    smp = [int.from_bytes(raw[k:k + 2], "little", signed=True) for k in range(0, len(raw) - 1, 2)]
    hz = sum(1 for k in range(1, len(smp)) if smp[k - 1] < 0 <= smp[k]) / 0.8
    assert 214 < hz < 226, hz
    assert call("POST", "/api/voice-studio/render", {"pieces": [{"piece": t225["id"], "voice": {"autotune": "max"}}]})[0] == 400
    # (2026-12-02) the key found from the take: a tune in A minor (A, C, E, D, B, G♯, leaning on A and E)
    notes = [(220, .6), (261.63, .3), (329.63, .4), (293.66, .3), (220, .5), (246.94, .3), (207.65, .3), (220, .6), (329.63, .4), (261.63, .3), (220, .6)]
    mel = tmp / "mel.wav"
    subprocess.run(["ffmpeg", "-y", "-v", "error", *sum((["-f", "lavfi", "-i", f"sine=frequency={f * 1.01}:duration={d}"] for f, d in notes), []),
                    "-filter_complex", "".join(f"[{k}:a]" for k in range(len(notes))) + f"concat=n={len(notes)}:v=0:a=1", "-ar", "44100", str(mel)], check=True)
    st, mp = call("POST", "/api/voice-studio/piece", raw=mel.read_bytes(), headers={"X-Filename": "mel.wav"})
    found = ok("/api/voice-studio/render", {"pieces": [{"piece": mp["id"], "name": "Tune", "voice": {"autotune": "soft", "key": "auto", "scale": "auto"}}]})["keys"]
    assert found == ["Tune: A minor"], found
    fm = ok("/api/voice-studio/render", {"pieces": [{"piece": mp["id"], "name": "Tune", "voice": {"autotune": "soft", "key": "auto", "scale": "major"}}]})["keys"]
    assert len(fm) == 1 and fm[0].endswith(" major"), fm   # told major: the best major key
    assert ok("/api/voice-studio/render", {"pieces": [{"piece": mp["id"], "name": "Tune", "voice": {"autotune": "soft", "key": "D", "scale": "auto"}}]})["keys"][0] in ("Tune: D major", "Tune: D minor")
    assert ok("/api/voice-studio/render", {"pieces": [{"piece": mp["id"], "voice": {"autotune": "hard", "key": "A", "scale": "chromatic"}}]})["keys"] == []
    # (2026-12-02) a voice edited from a Catalog audio keeps its own copy of it, so it opens again later
    kept2 = ok("/api/voice-studio/save", {"plan": {"pieces": [{"audio": sv["audio"]["id"], "name": "Orig"}], "voice": {}}, "name": "TEST vs edited", "tags": []})
    kp = next(x for x in state()["audio"] if x["id"] == kept2["audio"]["id"])["studio"]["pieces"][0]
    assert kp["piece"].startswith("kept-") and "audio" not in kp and call("GET", "/" + kp["url"])[0] == 200, kp
    ok(f"/api/audio/{kept2['audio']['id']}", method="DELETE")
    # text and captions moved in Layers (their centre), nothing out of range
    base = f"/api/reels/{r['id']}/clips/{c0}"
    ok(base, {"images": {"layers": {"text": {"x": 30, "y": 70}, "captions": {"y": 20, "z": 3}}}})
    assert call("POST", base, {"images": {"layers": {"text": {"x": 130}}}})[0] == 400
    ok(f"/api/audio/{fx['id']}", method="DELETE")
    ok(f"/api/audio/{sv['audio']['id']}", method="DELETE")
    ok(f"/api/reels/{r['id']}", method="DELETE")
    ok(f"/api/projects/{pr['id']}", method="DELETE")
    shutil.rmtree(tmp, ignore_errors=True)


# ------------------------------------------------------------ code review 2026-12-08, findings 7-27 (one group each,
# so each can be seen failing on the code before its fix)

def _png(path, colour="red", size="64x64"):
    subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", f"color=c={colour}:s={size}", "-frames:v", "1", str(path)], check=True)
    return path


def _addon(aid):
    there = any(a["id"] == aid and not a.get("problem") for a in state()["addons"])
    if not there:
        skip(f"the {aid} add-on's checks (it isn't installed)")
    return there


def _bin_item(pred):
    return next((x for x in ok("/api/bin", method="GET")["items"] if pred(x)), None)


def _stand_in(ctx, folder_name, role, extra=None):
    """A stand-in model on this Mac (STAND_IN_HOST) in models/<folder_name>, registered with this role."""
    import socket
    with socket.socket() as so:
        so.bind(("127.0.0.1", 0)); port = so.getsockname()[1]
    folder = ctx["data"] / "models" / folder_name
    folder.mkdir(parents=True, exist_ok=True)
    (folder / "serve.py").write_text(STAND_IN_HOST)
    m = ok("/api/local-models", {"name": f"TEST {folder_name}", "role": role, "type": "service", "start": f"{sys.executable} serve.py --port {{port}}",
                                  "port": port, "health": "/health", "idle_minutes": 10, "start_timeout": 30, "folder": folder_name, **(extra or {})})
    return m, folder


def t_rv7(ctx):
    """Code review 2026-12-08 #7: removing your own website or open API, and one of the voice studio's own voices, moves
    it to Recently deleted, from where it comes back as it was."""
    s = ok("/api/sites", {"name": "TEST rv7 api", "url": "https://api.example.org/rv7", "kind": "images", "type": "api"})
    ok(f"/api/sites/{s['id']}", method="DELETE")
    assert s["id"] not in {x["id"] for x in state()["sites"]}
    it = _bin_item(lambda x: x["kind"] == "site" and x["meta"].get("id") == s["id"])
    assert it, "the site isn't in Recently deleted"
    ok("/api/bin/restore", {"ids": [it["id"]]})
    back = next((x for x in state()["sites"] if x["id"] == s["id"]), None)
    assert back and back["name"] == "TEST rv7 api" and back["url"] == "https://api.example.org/rv7", back
    ok(f"/api/sites/{s['id']}", method="DELETE")
    if _addon("voice-studio"):
        v = ok("/api/voice-studio/voices", {"name": "TEST rv7 voice", "voice": {"pitch": -2}})["voice"]
        ok(f"/api/voice-studio/voices/{v['id']}", method="DELETE")
        vit = _bin_item(lambda x: x["kind"] == "voice-preset" and x["meta"].get("voice", {}).get("id") == v["id"])
        assert vit, "the voice isn't in Recently deleted"
        ok("/api/bin/restore", {"ids": [vit["id"]]})
        vb = next((x for x in ok("/api/voice-studio/voices", method="GET")["voices"] if x["id"] == v["id"]), None)
        assert vb and vb["voice"] == {"pitch": -2}, vb
        ok(f"/api/voice-studio/voices/{v['id']}", method="DELETE")


def t_rv8(ctx):
    """Code review 2026-12-08 #8: a replaced thumbnail goes to Recently deleted (the answer names it: thumb_was), so ↶
    brings the old one back instead of leaving the video with none."""
    p = ok("/api/projects", {"name": "TEST rv8", "topic": "t", "site": "kling", "format": "vertical"})
    r = new_reel(p["id"], "TEST rv8 v")
    try:
        tmp = ctx["data"].parent
        st_, a = call("POST", f"/api/reels/{r['id']}/thumbnail/upload", raw=_png(tmp / "rv8a.png", "red").read_bytes(), headers={"X-Filename": "a.png"})
        assert st_ == 200, a
        first = reel(r["id"])["thumb"]["file"]
        st_, b = call("POST", f"/api/reels/{r['id']}/thumbnail/upload", raw=_png(tmp / "rv8b.png", "blue").read_bytes(), headers={"X-Filename": "b.png"})
        assert st_ == 200 and b.get("thumb_was"), b
        assert reel(r["id"])["thumb"]["file"] != first
        ok("/api/bin/restore", {"ids": [b["thumb_was"]]})
        t = reel(r["id"])["thumb"]
        assert t["file"] == first and (ctx["data"] / first).exists(), t
    finally:
        ok(f"/api/reels/{r['id']}", method="DELETE")
        ok(f"/api/projects/{p['id']}", method="DELETE")


def t_rv9(ctx):
    """Code review 2026-12-08 #9: removing a video card answers its Recently deleted entry (bin), and restoring that
    brings back the same card (same id), used again by the scenes that had it as their background."""
    p = ok("/api/projects", {"name": "TEST rv9", "topic": "t", "site": "kling", "format": "vertical"})
    r = new_reel(p["id"], "TEST rv9 v", ("a", "b"))
    try:
        vc = ok(f"/api/reels/{r['id']}/videos", {"name": "Clouds"})
        cid = r["clips"][0]["id"]
        assert ok(f"/api/reels/{r['id']}/clips/{cid}", {"bg": {"video": vc["id"]}})["bg"] == {"video": vc["id"]}
        d = ok(f"/api/reels/{r['id']}/videos/{vc['id']}", method="DELETE")
        assert d.get("bin"), d
        ok("/api/bin/restore", {"ids": [d["bin"]]})
        rr = reel(r["id"])
        assert [x["id"] for x in rr["videos"] if x["name"] == "Clouds"] == [vc["id"]], rr["videos"]
        assert next(c for c in rr["clips"] if c["id"] == cid).get("bg", {}).get("video") == vc["id"], rr["clips"][0]
    finally:
        ok(f"/api/reels/{r['id']}", method="DELETE")
        ok(f"/api/projects/{p['id']}", method="DELETE")


def t_rv10(ctx):
    """Code review 2026-12-08 #10: a Catalog sound or picture (or a variant) that something uses can't be deleted; the
    answer says where it's used. Once nothing uses it, it can."""
    tmp = ctx["data"].parent
    subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", "sine=f=440:duration=0.5", str(tmp / "rv10.wav")], check=True)
    st_, a = call("POST", "/api/audio/upload?kind=effect&name=TEST%20rv10%20ding", raw=(tmp / "rv10.wav").read_bytes(), headers={"X-Filename": "rv10.wav"})
    assert st_ == 200, a
    aid = (a.get("audio") or a)["id"]
    SQ = '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 10 10"><rect width="10" height="10" fill="#3c9"/></svg>'
    im = ok("/api/images/code", {"name": "TEST rv10 pic", "svg": SQ, "tags": "thing"})
    var = ok(f"/api/images/{im['id']}/variants", {"name": "Other", "svg": SQ.replace("#3c9", "#93c")})
    vid = next(v["id"] for v in var["variants"] if v["name"] == "Other")
    p = ok("/api/projects", {"name": "TEST rv10", "topic": "t", "site": "kling", "format": "vertical"})
    r = new_reel(p["id"], "TEST rv10 v")
    try:
        ok(f"/api/reels/{r['id']}", {"audios": [aid]})
        st_, d = call("DELETE", f"/api/audio/{aid}")
        assert st_ == 400 and "TEST rv10 v" in d["error"], (st_, d)
        card = ok(f"/api/reels/{r['id']}/images", {"kind": "thing", "name": "rv10 thing"})
        ok(f"/api/reels/{r['id']}/images/{card['id']}/image?from_image={im['id']}", {})
        st_, d = call("DELETE", f"/api/images/{im['id']}")
        assert st_ == 400 and "TEST rv10 v" in d["error"], (st_, d)
        ok(f"/api/reels/{r['id']}/images/{card['id']}/image?from_image={im['id']}&variant={vid}", {})   # the card shows that variant
        st_, d = call("DELETE", f"/api/images/{im['id']}/variants/{vid}")
        assert st_ == 400 and "TEST rv10 v" in d["error"], (st_, d)
    finally:
        ok(f"/api/reels/{r['id']}", method="DELETE")
        ok(f"/api/projects/{p['id']}", method="DELETE")
    ok(f"/api/audio/{aid}", method="DELETE")   # nothing uses them now
    ok(f"/api/images/{im['id']}/variants/{vid}", method="DELETE")
    ok(f"/api/images/{im['id']}", method="DELETE")


def _slow_race(ctx, role, path, body):
    """Start a slow call to a stand-in (it waits while models/<folder>/slow exists), delete the picture meanwhile."""
    import threading
    m, folder = _stand_in(ctx, f"rv11-{role}", role)
    tmp = ctx["data"].parent
    st_, im = call("POST", "/api/images/upload?name=TEST%20rv11", raw=_png(tmp / "rv11.png", "green", "200x200").read_bytes(), headers={"X-Filename": "rv11.png"})
    assert st_ == 200, im
    im = im.get("image") or im
    (folder / "slow").write_text("x")
    got = {}
    th = threading.Thread(target=lambda: got.update(r=call("POST", path.format(id=im["id"]), {**body, "via": m["id"]}, timeout=60)))
    th.start()
    time.sleep(2.5)
    ok(f"/api/images/{im['id']}", method="DELETE")
    th.join(60)
    (folder / "slow").unlink()
    return im, got["r"], m


def t_rv11(ctx):
    """Code review 2026-12-08 #11: a picture deleted while its background is being removed, or while it's scored, isn't
    written back (409), and stays deleted."""
    for role, path in (("cutout", "/api/images/{id}/cutout"), ("score", "/api/images/{id}/score")):
        im, (st_, d), m = _slow_race(ctx, role, path, {})
        assert st_ == 409, (role, st_, d)
        assert im["id"] not in {x["id"] for x in state()["images"]}, role
        assert not (ctx["data"] / "media" / "images" / f"{im['id']}.json").exists(), role
        it = _bin_item(lambda x: x["meta"].get("id") == im["id"])
        if it: ok("/api/bin/restore", {"ids": [it["id"]]}); ok(f"/api/images/{im['id']}", method="DELETE")
        ok(f"/api/local-models/{m['id']}", method="DELETE")


def t_rv12(ctx):
    """Code review 2026-12-08 #12: a refused video edit changes nothing (it used to change what passed its check and
    save it with the next edit); a left-menu layout naming an unknown project moves nothing."""
    p = ok("/api/projects", {"name": "TEST rv12", "topic": "t", "site": "kling", "format": "vertical"})
    r = new_reel(p["id"], "TEST rv12 v")
    try:
        before = reel(r["id"]).get("voice_volume")
        assert call("POST", f"/api/reels/{r['id']}", {"voice_volume": 150, "captions": "auto"})[0] == 400
        assert call("POST", f"/api/reels/{r['id']}", {"voice_volume": 150, "posted": {"where": "x" * 61}})[0] == 400
        ok(f"/api/reels/{r['id']}", {"title": "TEST rv12 v2"})
        assert reel(r["id"]).get("voice_volume") == before, reel(r["id"]).get("voice_volume")
        assert call("POST", "/api/projects/layout", {"folders": [], "items": [{"id": p["id"], "folder": "TEST rv12 folder"}, {"id": "nope", "folder": ""}]})[0] == 400
        assert next(x for x in state()["projects"] if x["id"] == p["id"]).get("folder", "") == ""
    finally:
        ok(f"/api/reels/{r['id']}", method="DELETE")
        ok(f"/api/projects/{p['id']}", method="DELETE")


def _fe_reel(ctx, name, n=2):
    p = ok("/api/projects", {"name": f"TEST {name}", "topic": "t", "site": "kling", "format": "vertical"})
    r = new_reel(p["id"], f"TEST {name} v", prompts=tuple("abcd"[:n]))
    for i in range(n):
        import_and_wait(r, i, ctx["videos"]["tall"])
    return p, r


def t_rv15(ctx):
    """Code review 2026-12-08 #15: ❄ Freeze frame works on a file brought into a studio video (it read an empty edit,
    so it always said the file wasn't there)."""
    if not _addon("film-editor"):
        return
    p, r = _fe_reel(ctx, "rv15", 1)
    try:
        tmp = ctx["data"].parent
        st_, m = call("POST", f"/api/film-editor/media?reel={r['id']}", raw=make_video(tmp / "rv15.mp4", 320, 240, secs=2).read_bytes(), headers={"X-Filename": "rv15.mp4"})
        assert st_ == 200, m
        media = m["media"]
        d = ok(f"/api/film-editor/reel/{r['id']}", method="GET")
        doc = d["doc"]; doc["media"] = (doc.get("media") or []) + [media]
        ok(f"/api/film-editor/reel/{r['id']}", {"doc": doc})
        fr = ok("/api/film-editor/frame", {"reel": r["id"], "src": {"media": media["id"]}, "t": 0.5})
        assert fr["frame"].startswith("fr-") and fr["url"], fr
    finally:
        ok(f"/api/reels/{r['id']}", method="DELETE")
        ok(f"/api/projects/{p['id']}", method="DELETE")


def _fe_px(path, t, fx, fy, w=1080, h=1920):
    r = subprocess.run(["ffmpeg", "-v", "error", "-ss", str(t), "-i", str(path), "-frames:v", "1", "-f", "rawvideo", "-pix_fmt", "rgb24", "-"], capture_output=True)
    i = (int(fy * h) * w + int(fx * w)) * 3
    return tuple(r.stdout[i:i + 3])


def _fe_place(ctx, r, media, item):
    d = ok(f"/api/film-editor/reel/{r['id']}", method="GET")
    doc = d["doc"]
    doc["media"] = (doc.get("media") or []) + [media]
    top = next(t["id"] for t in doc["tracks"] if t["kind"] == "video" and not any(x["track"] == t["id"] for x in doc["items"]))
    doc["items"].append({"id": "it-rvtest", "track": top, "src": {"media": media["id"]}, "name": "rv", "at": 0.0, "in": 0.0, "len": 1.5, "speed": 1, "volume": 0,
                         "fade_in": 0, "fade_out": 0, **item})
    ok(f"/api/film-editor/reel/{r['id']}", {"doc": doc})
    e = ok(f"/api/film-editor/reel/{r['id']}/export", {})
    return ctx["data"] / e["file"] if "file" in e else ctx["data"] / reel(r["id"])["post"]["file"]


def t_rv17(ctx):
    """Code review 2026-12-08 #17: Corners at 0 % are square in the export, as in the preview (it was 12 % rounded)."""
    if not _addon("film-editor"):
        return
    p, r = _fe_reel(ctx, "rv17", 1)
    try:
        tmp = ctx["data"].parent
        st_, m = call("POST", f"/api/film-editor/media?reel={r['id']}", raw=_png(tmp / "rv17.png", "red", "400x400").read_bytes(), headers={"X-Filename": "rv17.png"})
        assert st_ == 200, m
        out = _fe_place(ctx, r, m["media"], {"box": {"x": 0.2, "y": 0.2, "w": 0.6, "h": 0.6}, "shape": "rounded", "round": 0, "fit": "fill"})
        px = _fe_px(out, 0.5, 0.203, 0.2015)   # just inside the box's top-left corner: red when square
        assert px[0] > 180 and px[1] < 80 and px[2] < 80, px
    finally:
        ok(f"/api/reels/{r['id']}", method="DELETE")
        ok(f"/api/projects/{p['id']}", method="DELETE")


def t_rv18(ctx):
    """Code review 2026-12-08 #18: a phone video stored on its side with a rotation tag is cropped as it's shown (ffmpeg
    turns its frames): here its right half (blue, as shown) is cut off, so only red is left."""
    if not _addon("film-editor"):
        return
    p, r = _fe_reel(ctx, "rv18", 1)
    try:
        tmp = ctx["data"].parent
        shown = tmp / "rv18-shown.mp4"   # portrait as shown: left half red, right half blue
        subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", "color=c=red:s=180x320:d=2", "-f", "lavfi", "-i", "color=c=blue:s=180x320:d=2",
                        "-filter_complex", "[0][1]hstack,crop=180:320:90:0[v]", "-map", "[v]", "-pix_fmt", "yuv420p", str(shown)], check=True)
        side = tmp / "rv18-side.mp4"   # stored on its side, with a tag that turns it back
        subprocess.run(["ffmpeg", "-y", "-v", "error", "-i", str(shown), "-vf", "transpose=1", "-pix_fmt", "yuv420p", str(tmp / "rv18-t.mp4")], check=True)
        subprocess.run(["ffmpeg", "-y", "-v", "error", "-display_rotation", "90", "-i", str(tmp / "rv18-t.mp4"), "-c", "copy", str(side)], check=True)
        chk = subprocess.run(["ffmpeg", "-v", "error", "-i", str(side), "-frames:v", "1", "-f", "rawvideo", "-pix_fmt", "rgb24", "-"], capture_output=True).stdout
        assert len(chk) == 180 * 320 * 3 and chk[0] > 180 and chk[(160 * 180 + 170) * 3 + 2] > 180, "the test file isn't shown as expected"
        st_, m = call("POST", f"/api/film-editor/media?reel={r['id']}", raw=side.read_bytes(), headers={"X-Filename": "rv18.mp4"})
        assert st_ == 200, m
        out = _fe_place(ctx, r, m["media"], {"box": {"x": 0.25, "y": 0.25, "w": 0.5, "h": 0.5}, "crop": {"l": 0, "t": 0, "r": 0.5, "b": 0}, "fit": "fill"})
        for fx in (0.3, 0.5, 0.7):
            px = _fe_px(out, 0.5, fx, 0.5)
            assert px[0] > 150 and px[2] < 100, (fx, px)
    finally:
        ok(f"/api/reels/{r['id']}", method="DELETE")
        ok(f"/api/projects/{p['id']}", method="DELETE")


def t_rv19(ctx):
    """Code review 2026-12-08 #19: a scene remade while the film editor is open: ⬇ Export says the video changed (it
    used to export something other than the preview, silently)."""
    if not _addon("film-editor"):
        return
    p, r = _fe_reel(ctx, "rv19", 2)
    try:
        d = ok(f"/api/film-editor/reel/{r['id']}", method="GET")
        ok(f"/api/film-editor/reel/{r['id']}", {"doc": d["doc"]})
        import_and_wait(r, 0, make_video(ctx["data"].parent / "rv19.mp4", 540, 960, secs=1, audio=False))   # scene 1 is now another length
        st_, e = call("POST", f"/api/film-editor/reel/{r['id']}/export", {})
        assert st_ == 409 and "changed" in e["error"], (st_, e)
        ok(f"/api/film-editor/reel/{r['id']}", method="GET")   # reopened: it follows the scene
        ok(f"/api/film-editor/reel/{r['id']}/export", {})
    finally:
        ok(f"/api/reels/{r['id']}", method="DELETE")
        ok(f"/api/projects/{p['id']}", method="DELETE")


def t_rv21(ctx):
    """Code review 2026-12-08 #21: scenes set to "same voice as the scene before" get Needs remake when that voice changes."""
    m, _ = _stand_in(ctx, "rv21", "voice", {"languages": ["en"], "voices": ["v1", "v2"]})
    p = ok("/api/projects", {"name": "TEST rv21", "topic": "t", "site": "kling", "format": "vertical", "voice_model": m["id"]})
    p = ok("/api/projects", {"id": p["id"], "voices": [{"name": "A", "voice": "v1", "default": True}, {"name": "B", "voice": "v2"}]})
    vs = next(x for x in state()["projects"] if x["id"] == p["id"])["voices"]
    r = new_reel(p["id"], "TEST rv21 v", ("a", "b", "c"))
    c0, c1, c2 = (c["id"] for c in r["clips"])
    try:
        ok(f"/api/reels/{r['id']}/clips/{c0}", {"narration": "One two.", "voice_pick": vs[0]["id"]})
        ok(f"/api/reels/{r['id']}/clips/{c1}", {"narration": "Three four.", "voice_pick": "same"})
        ok(f"/api/reels/{r['id']}/clips/{c2}", {"narration": "Five six.", "voice_pick": "same"})
        for c in (c0, c1, c2):
            ok(f"/api/reels/{r['id']}/clips/{c}/voice", {})
        assert not any(c.get("voice_remake") for c in reel(r["id"])["clips"])
        ok(f"/api/reels/{r['id']}/clips/{c0}", {"voice_pick": vs[1]["id"]})
        cs = {c["id"]: c for c in reel(r["id"])["clips"]}
        assert cs[c0].get("voice_remake") and cs[c1].get("voice_remake") and cs[c2].get("voice_remake"), [(k, v.get("voice_remake")) for k, v in cs.items()]
    finally:
        ok(f"/api/reels/{r['id']}", method="DELETE")
        ok(f"/api/projects/{p['id']}", method="DELETE")
        ok(f"/api/local-models/{m['id']}", method="DELETE")


def t_rv22(ctx):
    """Code review 2026-12-08 #22: a voice piece taken off leaves its time behind no more (it still played); a missing
    piece is named in the build's refusal, which says to give that piece another audio."""
    tmp = ctx["data"].parent
    ids = []
    for n, f in (("A", 500), ("B", 700)):
        subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", f"sine=f={f}:duration=0.6", str(tmp / f"rv22{n}.wav")], check=True)
        st_, a = call("POST", f"/api/audio/upload?kind=voice&name=TEST%20rv22%20{n}", raw=(tmp / f"rv22{n}.wav").read_bytes(), headers={"X-Filename": f"{n}.wav"})
        ids.append((a.get("audio") or a)["id"])
    p, r = _fe_reel(ctx, "rv22", 1)
    cid = r["clips"][0]["id"]
    try:
        st_, v = call("POST", f"/api/reels/{r['id']}/clips/{cid}/voice/upload", raw=(tmp / "rv22A.wav").read_bytes(), headers={"X-Filename": "v.wav"})
        assert st_ == 200, v
        ok(f"/api/reels/{r['id']}/clips/{cid}", {"voice_more": [{"audio": ids[0], "start": "after", "offset": 0.2}]})
        ok(f"/api/reels/{r['id']}/sfx-times", {"clips": {}, "voices": {cid: [{"audio": ids[0], "at": 0.8}]}})
        ok(f"/api/reels/{r['id']}/clips/{cid}", {"voice_more": [{"audio": ids[1], "start": "after", "offset": 0.2}]})
        assert all(x["audio"] != ids[0] for x in next(c for c in reel(r["id"])["clips"] if c["id"] == cid).get("voice_times") or []), "the old piece's time is kept"
        gone = next(x for x in state()["audio"] if x["id"] == ids[1])
        (ctx["data"] / gone["file"]).unlink()   # its file gone (a piece in use can't be deleted any more)
        st_, d = call("POST", f"/api/reels/{r['id']}/build", {})
        msg = json.dumps(d)
        assert st_ != 200 and "voice 2 of scene 1" in msg, (st_, d)
    finally:
        ok(f"/api/reels/{r['id']}", method="DELETE")
        ok(f"/api/projects/{p['id']}", method="DELETE")
        for i in ids: call("DELETE", f"/api/audio/{i}")


def t_rv24(ctx):
    """Code review 2026-12-08 #24: an import's check sees the file's own video settings (here its Components →
    Elements), as the import puts them on before the scenes: no "isn't one of this video's ready elements" for them."""
    SQ = '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 10 10"><rect width="10" height="10" fill="#39c"/></svg>'
    b = ok("/api/images/code", {"name": "TEST rv24 leaf", "svg": SQ, "tags": "thing"})
    pr = ok("/api/projects", {"name": "TEST rv24", "topic": "t", "site": "kling", "format": "vertical", "template": "story-card"})
    r = new_reel(pr["id"], "TEST rv24 v", ("a",))
    try:
        doc = {"elements": [{"name": "Leaves", "element": "el-drift", "image": b["id"]}],
               "scenes": [{"id": r["clips"][0]["id"], "elements": [{"element": "el-drift", "image": b["id"]}]}]}
        chk = ok(f"/api/reels/{r['id']}/import", {"doc": doc})
        assert not [i for i in chk["issues"] if ".elements[" in i["id"]], chk["issues"]
        ok(f"/api/reels/{r['id']}/import", {"doc": doc, "apply": True})
        assert [e["element"] for e in reel(r["id"])["clips"][0].get("elements") or []] == ["el-drift"]
    finally:
        ok(f"/api/reels/{r['id']}", method="DELETE")
        ok(f"/api/projects/{pr['id']}", method="DELETE")
        ok(f"/api/images/{b['id']}", method="DELETE")


def t_rv25(ctx):
    """Code review 2026-12-08 #25: a sound named in Hindi isn't taken for another with no Latin letters (every such name
    came out empty, so they all matched)."""
    tmp = ctx["data"].parent
    subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", "sine=f=300:duration=0.5", str(tmp / "rv25.wav")], check=True)
    st_, a = call("POST", "/api/audio/upload?kind=music&name=" + urllib.parse.quote("बारिश"), raw=(tmp / "rv25.wav").read_bytes(), headers={"X-Filename": "rv25.wav"})
    aid = (a.get("audio") or a)["id"]
    pr = ok("/api/projects", {"name": "TEST rv25", "topic": "t", "site": "kling", "format": "vertical"})
    r = new_reel(pr["id"], "TEST rv25 v", ("a",))
    try:
        chk = ok(f"/api/reels/{r['id']}/import", {"doc": {"audio": {"tracks": [{"track": "महल"}]}}})
        assert any("महल" in i.get("message", json.dumps(i, ensure_ascii=False)) for i in chk["issues"]), chk
        chk2 = ok(f"/api/reels/{r['id']}/import", {"doc": {"audio": {"tracks": [{"track": "बारिश"}]}}})
        assert not [i for i in chk2["issues"] if "tracks" in i["id"]], chk2["issues"]
    finally:
        ok(f"/api/reels/{r['id']}", method="DELETE")
        ok(f"/api/projects/{pr['id']}", method="DELETE")
        call("DELETE", f"/api/audio/{aid}")


def t_rv26(ctx):
    """Code review 2026-12-08 #26: an import with more than 40 video cards keeps the first 40 (with a note) and the
    rest of the video's settings; it used to lose them all."""
    pr = ok("/api/projects", {"name": "TEST rv26", "topic": "t", "site": "kling", "format": "vertical"})
    r = new_reel(pr["id"], "TEST rv26 v", ("a",))
    try:
        doc = {"title": "TEST rv26 imported", "videos": [{"name": f"Card {i}"} for i in range(41)]}
        chk = ok(f"/api/reels/{r['id']}/import", {"doc": doc})
        assert any(i["id"] == "videos.max" for i in chk["issues"]), chk["issues"]
        ok(f"/api/reels/{r['id']}/import", {"doc": doc, "apply": True})
        rr = reel(r["id"])
        assert rr["title"] == "TEST rv26 imported" and len(rr["videos"]) == 40, (rr["title"], len(rr["videos"]))
    finally:
        ok(f"/api/reels/{r['id']}", method="DELETE")
        ok(f"/api/projects/{pr['id']}", method="DELETE")


def t_rv27(ctx):
    """Code review 2026-12-08 #27: copying a template through the API (POST /templates {from}) keeps the parts the body
    leaves out (its instructions, motion on top, …), as ⧉ Duplicate does."""
    t = ok("/api/templates", {"name": "TEST rv27 (delete me)", "from": "story-card", "instructions_own": "Slow and calm.", "bg_motion": ["rain"]})
    c = None
    try:
        c = ok("/api/templates", {"name": "TEST rv27 copy (delete me)", "from": t["id"]})
        assert c.get("instructions_own") == "Slow and calm." and c.get("bg_motion") == ["rain"], c
        c2 = ok("/api/templates", {"name": "TEST rv27 copy 2 (delete me)", "from": t["id"], "bg_motion": []})
        assert not c2.get("bg_motion") and c2.get("instructions_own") == "Slow and calm.", c2   # what the body sends wins
        ok(f"/api/templates/{c2['id']}", method="DELETE")
    finally:
        if c: ok(f"/api/templates/{c['id']}", method="DELETE")
        ok(f"/api/templates/{t['id']}", method="DELETE")




# ---------------------------------------------------------------- Auto-pilot (2026-12-08): the agent autopilot add-on's chats
AP_LOCAL = free_port()   # (2026-12-09) ports the system picks: fixed ones clashed when two sessions ran the suite at once
AP_REMOTE = next(p for p in iter(free_port, None) if p != AP_LOCAL)   # stand-in models: one "on this Mac", one acting as a paid online provider (PIXEL_STUDIOS_AUTOPILOT_REMOTE_PORTS)


class FakeLlm(_Base):
    """A stand-in AI provider answering in the OpenAI, Anthropic and Gemini shapes. Each server's queue holds the next
    answers: {text?, calls?: [{name, args}], status?, headers?}; with nothing queued it says OK. Every request is kept."""
    QUEUES, LOGS = {AP_LOCAL: [], AP_REMOTE: []}, {AP_LOCAL: [], AP_REMOTE: []}

    def do_GET(self):
        if self.path.endswith("/models"):
            return self.send({"data": [{"id": "fake-small"}, {"id": "fake-big"}], "models": [{"name": "models/fake-gem", "supportedGenerationMethods": ["generateContent"]}]})
        self.send({"error": "no"}, 404)

    def do_POST(self):
        port = self.server.server_address[1]
        body = json.loads(self.body() or b"{}")
        FakeLlm.LOGS[port].append({"path": self.path, "headers": {k.lower(): v for k, v in self.headers.items()}, "body": body})
        q = FakeLlm.QUEUES[port]
        r = q.pop(0) if q else {"text": "OK"}
        if r.get("status"):
            return self.send(r.get("body", {"error": {"message": "scripted error"}}), r["status"], r.get("headers"))
        calls, n = r.get("calls", []), len(FakeLlm.LOGS[port])
        if self.path.endswith("/chat/completions"):
            msg = {"role": "assistant", "content": r.get("text", "")}
            if calls:
                msg["tool_calls"] = [{"id": f"call_{n}_{i}", "type": "function", "function": {"name": c["name"], "arguments": json.dumps(c.get("args", {}))}} for i, c in enumerate(calls)]
            return self.send({"choices": [{"message": msg}], "usage": {"prompt_tokens": 100, "completion_tokens": 10}}, 200, r.get("headers"))
        if self.path.endswith("/messages"):
            content = [{"type": "thinking", "thinking": "", "signature": "sig"}] + ([{"type": "text", "text": r["text"]}] if r.get("text") else [])
            content += [{"type": "tool_use", "id": f"toolu_{n}_{i}", "name": c["name"], "input": c.get("args", {})} for i, c in enumerate(calls)]
            return self.send({"content": content, "stop_reason": "tool_use" if calls else "end_turn", "usage": {"input_tokens": 90, "output_tokens": 9}}, 200, r.get("headers"))
        if ":generateContent" in self.path:
            parts = ([{"text": r["text"]}] if r.get("text") else []) + [{"functionCall": {"name": c["name"], "args": c.get("args", {})}} for c in calls]
            return self.send({"candidates": [{"content": {"role": "model", "parts": parts}}], "usageMetadata": {"promptTokenCount": 80, "candidatesTokenCount": 8}}, 200, r.get("headers"))
        self.send({"error": "no route"}, 404)


def _ap_script(port, replies):
    FakeLlm.QUEUES[port][:] = replies
    FakeLlm.LOGS[port].clear()


def _ap_wait(cid, done=("done", "waiting", "stopped", "failed")):
    return wait(lambda: (lambda c: c if c["state"] in done and not c.get("running") and not c.get("queued") else None)(ok(f"/api/autopilot/chats/{cid}", method="GET")), f"chat {cid}", 30)


def _ap_open(c):
    return [a for a in c["approvals"] if a["state"] == "open"]


def t_autopilot(ctx):
    """Auto-pilot (2026-12-08): providers (keys go in, never out), Test and model lists, the tool loop in all three API
    shapes, a limit moving to the next model with a note, the paid-model question, Ask me / Never permissions, caps,
    drafts → a made video, a build handed to an open page (claimed once), a denied delete, Revert, rename and delete."""
    if not _addon("agent-autopilot"):
        return
    for port in (AP_LOCAL, AP_REMOTE):
        if not getattr(FakeLlm, f"up{port}", False):
            threading.Thread(target=ThreadingHTTPServer(("127.0.0.1", port), FakeLlm).serve_forever, daemon=True).start()
            setattr(FakeLlm, f"up{port}", True)
    st0 = ok("/api/autopilot", method="GET")
    assert st0["presets"] and all(p["url"].startswith(("https://", "http://127.0.0.1")) for p in st0["presets"]), st0["presets"]
    allowed = ["reading", "guides", "pictures", "drafting", "creating", "scenes", "images", "drawing", "templates", "movements", "voices", "sounds", "film", "watermarks", "characters3d", "ideas", "reviews", "props3d", "look3d"]
    assert {g["id"]: g["default"] for g in st0["groups"]} == {**{k: "allowed" for k in allowed}, "building": "ask", "localmodels": "ask", "instructions": "ask", "deleting": "ask",
                                                             "publishing": "never", "settings": "never"}, st0["groups"]
    # (2026-12-09) each group's tools come from its own folder (user-accessible-functionalities/…): every group but settings has
    # one (settings, sign-ins and backups stay the owner's: the page says to contact the app administrator), and every tool
    # belongs to an installed group
    have = {g["id"] for g in st0["groups"] if g["installed"]}
    assert have == {g["id"] for g in st0["groups"]} - {"settings"}, have
    assert all(g["what"] for g in st0["groups"]), "every group says what it lets Auto-pilot do (its ? on the page)"
    names = [t["name"] for t in st0["tools"]]
    assert {t["group"] for t in st0["tools"] if t["name"] != "load_tools"} <= have and len(names) == len(set(names)) and len(names) >= 100, names
    assert "load_tools" in names, "a chat loads the groups it needs (2026-12-09)"
    assert all(t["description"] for t in st0["tools"]), "every tool has its ? text"
    assert st0["hidden_page"]["on"] is True, st0["hidden_page"]
    ok("/api/autopilot/settings", {"hidden_page": False})   # the tests hand page jobs over themselves: no hidden Chrome
    assert "not_yet" not in st0
    assert str(ctx["data"]) in st0["data"], "Auto-pilot keeps its files in the test's data folder"
    # bad providers are refused
    for bad in ({"name": "", "style": "openai", "url": "https://x.test/v1"}, {"name": "X", "style": "cobol", "url": "https://x.test/v1"}, {"name": "X", "style": "openai", "url": "http://x.test/v1"}):
        assert call("POST", "/api/autopilot/providers", bad)[0] == 400, bad
    # a local one (no key, never paid) and a "paid online" one in the Anthropic shape
    loc = ok("/api/autopilot/providers", {"name": "Here", "style": "openai", "url": f"http://127.0.0.1:{AP_LOCAL}/v1", "plan": "paid", "models": [{"id": "fake-small"}]})["provider"]
    assert loc["plan"] == "local", loc
    t = ok(f"/api/autopilot/providers/{loc['id']}/test", {})
    assert t["ok"] and t["preview"] == "OK", t
    assert ok(f"/api/autopilot/providers/{loc['id']}/models", {})["models"] == ["fake-small", "fake-big"]
    paid = ok("/api/autopilot/providers", {"name": "Far", "style": "anthropic", "url": f"http://127.0.0.1:{AP_REMOTE}/v1", "plan": "paid", "models": [{"id": "fake-c"}]})["provider"]
    assert paid["plan"] == "paid", paid
    assert call("POST", f"/api/autopilot/providers/{paid['id']}/test", {})[0] == 400, "no key yet: Test says to paste one"
    ok(f"/api/autopilot/providers/{paid['id']}/key", {"key": "sk-test-SECRET-123"})
    # a provider that echoes the key in its error: the key never reaches the page, the chat or the saved test
    _ap_script(AP_REMOTE, [{"status": 401, "body": {"error": {"message": "Incorrect API key provided: sk-test-SECRET-123 (Bearer sk-test-SECRET-123)"}}}])
    t = ok(f"/api/autopilot/providers/{paid['id']}/test", {})
    assert not t["ok"] and "SECRET" not in json.dumps(t) and "Incorrect API key" in t["error"] and "•••" in t["error"], t
    full = json.dumps(ok("/api/autopilot", method="GET"))
    assert "SECRET" not in full and '"has_key": true' in full, "the key is never sent back"
    keys = next(Path(ok("/api/autopilot", method="GET")["data"]).glob("keys.json"))
    assert oct(keys.stat().st_mode & 0o777) == "0o600", oct(keys.stat().st_mode)
    gem = ok("/api/autopilot/providers", {"name": "Gem", "style": "gemini", "url": f"http://127.0.0.1:{AP_LOCAL}/v1beta", "models": [{"id": "fake-gem"}]})["provider"]
    ok("/api/autopilot/settings", {"jobs": {"talking": [f"{loc['id']}/fake-small", f"{paid['id']}/fake-c"], "writing": [f"{loc['id']}/fake-small"]}})
    assert call("POST", "/api/autopilot/settings", {"permissions": {"nonsense": "allowed"}})[0] == 400
    assert call("POST", "/api/autopilot/settings", {"permissions": {"reading": "maybe"}})[0] == 400

    # 1. a tool, then an answer (OpenAI shape): the tool's result goes back to the model
    _ap_script(AP_LOCAL, [{"calls": [{"name": "studio_overview", "args": {}}]}, {"text": "Three projects."}])
    c = _ap_wait(ok("/api/autopilot/chats", {"text": "What's in my studio?"})["id"])
    c_first = c["id"]   # (its tool calls were made by an OpenAI-shape model)
    cid = c["id"]
    log = FakeLlm.LOGS[AP_LOCAL]
    assert c["state"] == "done" and len(log) == 2 and log[1]["body"]["messages"][-1]["role"] == "tool", (c, len(log))
    assert any(x["kind"] == "step" and x["tool"] == "studio_overview" and x["ok"] for x in c["log"]) and c["log"][-1]["text"] == "Three projects."
    assert "authorization" not in log[0]["headers"] or "SECRET" not in log[0]["headers"]["authorization"], "the paid key never goes to another provider"
    assert "- building" in json.dumps(log[0]["body"]) and any(t["function"]["name"] == "load_tools" for t in log[0]["body"]["tools"]), "Ask me groups can be loaded (More tools)"
    since = c["log_n"]
    assert ok(f"/api/autopilot/chats/{cid}?since={since}", method="GET")["log"] == [], "since: only newer entries"

    # 2. a limit on the local one: it rests, the next is paid → asked first; allowed once → answered with the key
    # (a rest longer than the router's short wait, 11 min, so "paid: Never" below stops instead of waiting)
    _ap_script(AP_LOCAL, [{"status": 429, "headers": {"retry-after": "900"}}])
    _ap_script(AP_REMOTE, [{"text": "From far away."}])
    ok(f"/api/autopilot/chats/{cid}/message", {"text": "hello"})
    c = _ap_wait(cid)
    assert c["state"] == "waiting" and _ap_open(c)[0]["kind"] == "paid", c
    ok(f"/api/autopilot/chats/{cid}/answer", {"approval": _ap_open(c)[0]["id"], "how": "once"})
    c = _ap_wait(cid)
    far = FakeLlm.LOGS[AP_REMOTE]
    assert c["log"][-1]["text"] == "From far away." and far[0]["headers"]["x-api-key"] == "sk-test-SECRET-123" and far[0]["path"].endswith("/messages"), (c["log"][-3:], far)
    out = next(o for o in ok("/api/autopilot/usage", method="GET")["outlook"] if o["pm"] == f"{loc['id']}/fake-small")
    assert out.get("resting_until"), out
    # paid: Never → no paid model, the chat stops saying so
    ok("/api/autopilot/settings", {"paid": "never"})
    ok(f"/api/autopilot/chats/{cid}/message", {"text": "again"})
    c = _ap_wait(cid)
    assert c["state"] in ("failed", "stopped") and not FakeLlm.LOGS[AP_REMOTE][1:], c["log"][-2:]
    ok("/api/autopilot/settings", {"paid": "ask"})
    # several keys per provider: added, counted (never shown), one removed by its number; the router uses them in turn
    kb = f"/api/autopilot/providers/{paid['id']}/key"
    r = ok(kb, {"key": "sk-test-SECOND-456", "add": True}); assert r["key_count"] == 2, r
    assert ok(kb, {"key": "sk-test-SECOND-456", "add": True})["key_count"] == 2, "the same key twice is one"
    st = ok("/api/autopilot", method="GET"); pv = next(x for x in st["providers"] if x["id"] == paid["id"])
    assert pv["key_count"] == 2 and "SECOND" not in json.dumps(st), "keys are counted, never sent"
    _ap_script(AP_REMOTE, [{"status": 429, "headers": {"retry-after": "900"}}, {"text": "From the second key."}])
    t = ok(f"/api/autopilot/providers/{paid['id']}/test", {})
    assert t["ok"] and FakeLlm.LOGS[AP_REMOTE][1]["headers"]["x-api-key"] == "sk-test-SECOND-456", "a limited key hands over to the next"
    assert ok(kb, {"remove": 1})["key_count"] == 1
    # order by recent success: a setting; learned "can't use tools" rests a model for jobs that need tools
    assert ok("/api/autopilot/settings", {"auto_rank": True})["settings"]["auto_rank"] is True
    ok("/api/autopilot/settings", {"auto_rank": False})

    # 3. Gemini shape on a fresh chat (the local one still rests: its own job list)
    ok("/api/autopilot/settings", {"jobs": {"talking": [f"{gem['id']}/fake-gem"], "writing": [f"{gem['id']}/fake-gem"]}})
    _ap_script(AP_LOCAL, [{"calls": [{"name": "search_catalog", "args": {"query": "cat"}}]}, {"text": "No cats."}])
    c = _ap_wait(ok("/api/autopilot/chats", {"text": "Any cats?"})["id"])
    g = FakeLlm.LOGS[AP_LOCAL]
    assert c["log"][-1]["text"] == "No cats." and ":generateContent" in g[0]["path"] and any("functionResponse" in p for m in g[1]["body"]["contents"] for p in m["parts"]), g[-1]["body"]["contents"][-1]
    # (2026-12-09, found testing Google AI Studio) a chat moving to a Gemini model sends the earlier model's calls with the
    # placeholder thought signature Google documents (else: "Function call is missing a thought_signature")
    _ap_script(AP_LOCAL, [{"text": "Still here."}])
    ok(f"/api/autopilot/chats/{c_first}/message", {"text": "and now?"})
    _ap_wait(c_first)
    calls = [p for m in FakeLlm.LOGS[AP_LOCAL][0]["body"]["contents"] for p in m["parts"] if "functionCall" in p]
    assert calls and calls[0].get("thoughtSignature") == "skip_thought_signature_validator", calls[:2]

    # 4. write → create → build (Ask me → a page job, claimed once) → delete denied → revert
    cv = {"way": "layout", "size": {"w": 1080, "h": 1920, "preset": "yt-shorts"}, "title": "Sunrise", "layout": {"bg": "frame", "dim": 30, "title": {"x": 50, "y": 20, "w": 80, "size": 10, "color": "#ffffff", "outline": "#000000", "caps": True}, "chars": []}}
    doc = {"title": "Autopilot sunrise", "cover": cv, "covers": [{**cv, "name": "Instagram post", "size": {"w": 1080, "h": 1080, "preset": "ig-post"}}], "scenes": [{"prompt": "a sunrise over hills"}, {"prompt": "birds fly"}]}
    _ap_script(AP_LOCAL, [{"calls": [{"name": "write_video_document", "args": {"project_id": "cinematic-nature", "brief": "sunrise"}}]},
                          {"text": "```json\n" + json.dumps(doc) + "\n```"}, {"text": "Drafted."}])
    c = _ap_wait(ok("/api/autopilot/chats", {"text": "Make a sunrise video"})["id"])
    cid = c["id"]
    assert len(c["drafts"]) == 1 and "2 scenes" in next(x for x in c["log"] if x.get("tool") == "write_video_document")["detail"], c["log"]
    # 4a (2026-12-09, Ayan) the project's own instructions reach the writing model and open_project; the owner's guides go
    #    as an index only, and the writing model gets a guide's text when it asks for it (need_guides)
    gd = ok("/api/guides", {"title": "AP story beats", "group": "Story writing", "when": "writing a short story video", "text": "ZZ-GUIDE-BODY: hook, turn, payoff."})
    pin = ok("/api/instructions", {"title": "AP nature rule", "text": "ZZ-PROJECT-RULE: always end on a sunset.", "project": "cinematic-nature"})
    _ap_script(AP_LOCAL, [{"calls": [{"name": "open_project", "args": {"project_id": "cinematic-nature"}}]},
                          {"calls": [{"name": "write_video_document", "args": {"project_id": "cinematic-nature", "brief": "dusk"}}]},
                          {"text": json.dumps({"need_guides": [gd["id"], "gd-nope00"]})}, {"text": json.dumps(doc)}, {"text": "Drafted again."}])
    c2 = _ap_wait(ok("/api/autopilot/chats", {"text": "Write a dusk short"})["id"])
    g = [json.dumps(x["body"]) for x in FakeLlm.LOGS[AP_LOCAL]]
    assert gd["id"] in g[0] and "ZZ-GUIDE-BODY" not in g[0], "the chat model gets the guides' index, not their text"
    assert "ZZ-PROJECT-RULE" in g[1], "open_project carries the project's own instructions"
    assert "ZZ-PROJECT-RULE" in g[2] and gd["id"] in g[2] and "ZZ-GUIDE-BODY" not in g[2], "the writing model: the project's rules and the index"
    assert "Use the whole studio" in g[2] and "story-card" in g[2] and "templates.md" in g[2], "the writing model: the studio's resources and the format guides it may ask for"
    assert "ZZ-GUIDE-BODY" in g[3], "the writing model is given the guide it asked for"
    w = next(x for x in c2["log"] if x.get("tool") == "write_video_document")["detail"]
    assert gd["id"] in w and "project's own instructions" in w and "gd-nope00" not in w and len(c2["drafts"]) == 1, w
    ok(f"/api/autopilot/chats/{c2['id']}", method="DELETE"); ok(f"/api/guides/{gd['id']}", method="DELETE"); ok(f"/api/instructions/{pin['id']}", method="DELETE")

    # 4b (2026-12-09, Ayan: "all functionalities that the website provides") the route tools: a drawing, a template, a
    #    movement, a watermark given that picture (sent as an upload), an idea, a scene changed and copied, a voice preset,
    #    a film project; an id with a slash is refused before any route; the writing model gets the studio's resources
    ok("/api/autopilot/settings", {"permissions": {"deleting": "allowed"}})
    rv = ok("/api/reels", {"project_id": "cinematic-nature", "title": "AP routes", "prompts": ["Hills", "River"]})
    sv = '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 10 10"><circle cx="5" cy="5" r="4" fill="gold"/></svg>'
    wm0 = ok("/api/watermarks", {"name": "AP mark", "kind": "text", "text": "@ap"})
    _ap_script(AP_LOCAL, [{"calls": [{"name": "draw_picture", "args": {"name": "AP sun", "svg": sv, "description": "A test drawing made by the Auto-pilot test, used to check the details.", "tags": ["thing", "sun"]}}]},
                          {"calls": [{"name": "save_template", "args": {"fields": {"from": "story-card", "name": "AP card"}}}]},
                          {"calls": [{"name": "save_movement", "args": {"fields": {"name": "AP bob", "steps": [{"part": "body", "kind": "bob", "amount": 0.3}]}}}]},
                          {"calls": [{"name": "add_idea", "args": {"fields": {"title": "AP idea"}}}]},
                          {"calls": [{"name": "change_scene", "args": {"video_id": rv["id"], "scene_id": rv["clips"][0]["id"], "fields": {"narration": "ZZ said."}}}]},
                          {"calls": [{"name": "duplicate_scene", "args": {"video_id": rv["id"], "scene_id": rv["clips"][0]["id"]}}]},
                          {"calls": [{"name": "save_voice_preset", "args": {"fields": {"name": "AP deep", "voice": {"pitch": -3}}}}]},
                          {"calls": [{"name": "new_film_project", "args": {"name": "AP cut", "ratio": "vertical"}}]},
                          {"calls": [{"name": "set_video_settings", "args": {"video_id": "../x", "fields": {"title": "no"}}}]},
                          {"calls": [{"name": "studio_resources", "args": {"project_id": "cinematic-nature"}}]},
                          {"text": "Done."}])
    c3 = _ap_wait(ok("/api/autopilot/chats", {"text": "Use the tools"})["id"])
    steps = {x["tool"]: x for x in c3["log"] if x.get("kind") == "step"}
    assert all(steps[t]["ok"] for t in ["draw_picture", "save_template", "save_movement", "add_idea", "change_scene", "duplicate_scene", "save_voice_preset", "new_film_project", "studio_resources"]), [(k, v["ok"], v.get("detail", "")[:120]) for k, v in steps.items()]
    assert not steps["set_video_settings"]["ok"] and "must be an id" in steps["set_video_settings"]["detail"]
    sent = json.dumps([x["body"] for x in FakeLlm.LOGS[AP_LOCAL]])
    assert "story-card" in steps["studio_resources"]["detail"] and "AP sun" in sent, "studio_resources lists the templates and the new picture"
    # (2026-12-09, found testing on FreeLLMAPI) a chat is offered the everyday tools and load_tools, not all of them; the
    # "More tools" list names the rest
    first = json.dumps(FakeLlm.LOGS[AP_LOCAL][0]["body"])
    assert '"load_tools"' in first and '"draw_picture"' not in first and "More tools" in first and "templates:" in first, first[:400]
    sun = next(i for i in ok("/api/state", method="GET")["images"] if i["name"] == "AP sun")
    rv2 = ok(f"/api/reels/{rv['id']}", method="GET")
    assert rv2["clips"][0]["narration"] == "ZZ said." and len(rv2["clips"]) == 3, rv2["clips"]
    assert {m["kind"] for m in c3["made"]} >= {"image", "template", "movement", "idea", "video"}, c3["made"]
    _ap_script(AP_LOCAL, [{"calls": [{"name": "watermark_from_picture", "args": {"watermark_id": wm0["id"], "from_image": sun["id"]}}]},
                          {"calls": [{"name": "delete_scene", "args": {"video_id": rv["id"], "scene_id": rv2["clips"][-1]["id"]}}]}, {"text": "Done."}])
    ok(f"/api/autopilot/chats/{c3['id']}/message", {"text": "more"})
    c3 = _ap_wait(c3["id"])
    steps = {x["tool"]: x for x in c3["log"] if x.get("kind") == "step"}
    assert steps["watermark_from_picture"]["ok"] and steps["delete_scene"]["ok"], [(k, v.get("detail", "")[:160]) for k, v in steps.items()]
    assert next(w for w in ok("/api/state", method="GET")["watermarks"] if w["id"] == wm0["id"])["image"].endswith(".svg")
    assert len(ok(f"/api/reels/{rv['id']}", method="GET")["clips"]) == 2
    # load_tools adds a group for the rest of the chat; drawing a character needs the owner's drawing guide read first;
    # read_drawing gives a drawing's SVG; search matches any word, best first
    gch = ok("/api/guides", {"title": "AP jointed", "group": "Characters & rigs", "when": "drawing a jointed character", "text": "ZZ-RIG-GUIDE"})
    _ap_script(AP_LOCAL, [{"calls": [{"name": "load_tools", "args": {"groups": ["drawing", "nope"]}}]},
                          {"calls": [{"name": "draw_picture", "args": {"name": "AP kid", "svg": sv, "description": "A test drawing made by the Auto-pilot test, used to check the details.", "tags": ["character", "kid"]}}]},
                          {"calls": [{"name": "read_guide", "args": {"name": gch["id"]}}]},
                          {"calls": [{"name": "draw_picture", "args": {"name": "AP kid", "svg": sv, "description": "A test drawing made by the Auto-pilot test, used to check the details.", "tags": ["character", "kid"]}}]},
                          {"calls": [{"name": "read_drawing", "args": {"image_id": sun["id"]}}]},
                          {"calls": [{"name": "search_catalog", "args": {"query": "zzqq AP sun"}}]},
                          {"calls": [{"name": "draw_picture", "args": {"name": "ap KID", "svg": sv, "description": "A test drawing made by the Auto-pilot test, used to check the details.", "tags": ["character", "kid"]}}]},
                          {"calls": [{"name": "look_at_picture", "args": {"image_id": sun["id"], "question": "ok?"}}]},
                          {"calls": [{"name": "try_3d_character", "args": {"spec": {"saree": True, "sliders": {"age": 70}}}}]},
                          {"calls": [{"name": "wait_for_page_jobs", "args": {}}]},
                          {"calls": [{"name": "compose_from_shapes", "args": {"name": "AP composed", "kind": "object", "description": "A test drawing made by the Auto-pilot test, used to check the details.", "tags": ["thing", "ball"],
                                      "pieces": json.dumps([{"pack": "objects", "category": "Things", "shape": "Ball"}])}}]}, {"text": "Done."}])
    ok(f"/api/autopilot/chats/{c3['id']}/message", {"text": "draw a kid"})
    c3 = _ap_wait(c3["id"])
    st4 = [x for x in c3["log"] if x.get("kind") == "step"][-11:]
    assert st4[10]["ok"] and "img-" in st4[10]["detail"], ("pieces sent as JSON text are read as a list", st4[10])
    assert not st4[8]["ok"] and "saree" in st4[8]["detail"] and "sliders" in st4[8]["detail"], ("a spec the builder doesn't know is refused, with the format", st4[8])
    assert st4[9]["ok"] and "no page jobs" in st4[9]["detail"], st4[9]
    assert "Only PNG" not in st4[7]["detail"] and "couldn't be drawn" not in st4[7]["detail"], ("an SVG is drawn as a picture to look at", st4[7])
    assert not st4[6]["ok"] and "already in the Catalog" in st4[6]["detail"] and "change_drawing" in st4[6]["detail"], "one name, one picture"
    # older long tool answers and long call arguments are shortened in what is sent next (slim)
    last = json.dumps(FakeLlm.LOGS[AP_LOCAL][-1]["body"])
    assert "an older answer, shortened" in last or len(last) < 60000, len(last)
    assert st4[0]["ok"] and "drawing" in st4[0]["detail"] and "nope" in st4[0]["detail"], st4[0]
    assert not st4[1]["ok"] and gch["id"] in st4[1]["detail"] and "Nothing saved" in st4[1]["detail"], st4[1]
    assert st4[3]["ok"] and "look_at_picture" in st4[3]["detail"], st4[3]
    assert st4[4]["ok"] and "<svg" in st4[4]["detail"], st4[4]
    assert st4[5]["ok"] and "AP sun" in st4[5]["detail"], "any word finds it"
    assert '"draw_picture"' in json.dumps(FakeLlm.LOGS[AP_LOCAL][-1]["body"]), "the loaded group's tools are offered from then on"
    for i in ok("/api/state", method="GET")["images"]:
        if i["name"] == "AP composed": call("DELETE", f"/api/images/{i['id']}")
    kid = [i for i in ok("/api/state", method="GET")["images"] if i["name"] == "AP kid"]
    assert len(kid) == 1, kid
    call("DELETE", f"/api/images/{kid[0]['id']}"); ok(f"/api/guides/{gch['id']}", method="DELETE")
    ok("/api/autopilot/settings", {"permissions": {"deleting": "ask"}})
    ok(f"/api/autopilot/chats/{c3['id']}", method="DELETE")
    for m in c3["made"]:
        if m["kind"] == "template": call("DELETE", f"/api/templates/{m['id']}")
        if m["kind"] == "movement": call("DELETE", f"/api/movements/{m['id']}")
        if m["kind"] == "idea": call("DELETE", f"/api/ideas/{m['id']}")
    call("DELETE", f"/api/watermarks/{wm0['id']}"); call("DELETE", f"/api/reels/{rv['id']}"); call("DELETE", f"/api/images/{sun['id']}")

    _ap_script(AP_LOCAL, [{"calls": [{"name": "create_video", "args": {"draft_id": c["drafts"][0], "project_id": "cinematic-nature"}}]}, {"text": "Made."}])
    ok(f"/api/autopilot/chats/{cid}/message", {"text": "make it"})
    c = _ap_wait(cid)
    rid = next(m["id"] for m in c["made"] if m["kind"] == "video")
    assert ok(f"/api/reels/{rid}", method="GET")["title"] == "Autopilot sunrise"
    _ap_script(AP_LOCAL, [{"calls": [{"name": "build_video", "args": {"video_id": rid}}]}, {"text": "Queued."}])
    ok(f"/api/autopilot/chats/{cid}/message", {"text": "build it"})
    c = _ap_wait(cid)
    assert c["state"] == "waiting" and _ap_open(c)[0]["tool"] == "build_video", c
    assert call("POST", f"/api/autopilot/chats/{cid}/answer", {"approval": "ap-nope", "how": "once"})[0] in (400, 404, 409)
    ok(f"/api/autopilot/chats/{cid}/answer", {"approval": _ap_open(c)[0]["id"], "how": "chat"})
    c = _ap_wait(cid)
    j = ok("/api/autopilot/jobs", method="GET")["jobs"]
    assert len(j) == 1 and j[0]["video"] == rid, j
    jp = f"/api/autopilot/chats/{cid}/jobs/{j[0]['id']}"
    ok(jp, {"state": "taken"})
    assert call("POST", jp, {"state": "taken"})[0] == 409, "a build is taken by one page only"
    assert ok("/api/autopilot/jobs", method="GET")["jobs"] == []
    _ap_script(AP_LOCAL, [{"text": "Built."}])
    ok(jp, {"state": "done", "report": {"made": ["c1", "c2"], "failed": [], "built": True}})
    c = _ap_wait(cid)
    assert any("made 2 scene(s), compiled" in x["text"] for x in c["log"]), c["log"][-3:]
    # allowed for this chat: a second build doesn't ask
    _ap_script(AP_LOCAL, [{"calls": [{"name": "build_video", "args": {"video_id": rid}}]}, {"text": "Queued again."}])
    ok(f"/api/autopilot/chats/{cid}/message", {"text": "again"})
    c = _ap_wait(cid)
    assert not _ap_open(c) and c["state"] == "done", c["state"]
    ok(f"/api/autopilot/chats/{cid}/jobs/{ok('/api/autopilot/jobs', method='GET')['jobs'][0]['id']}", {"state": "failed", "report": {"failed": ["stopped"]}})
    _ap_script(AP_LOCAL, [{"calls": [{"name": "delete_video", "args": {"video_id": rid}}]}, {"text": "Kept."}])
    ok(f"/api/autopilot/chats/{cid}/message", {"text": "delete it"})
    c = _ap_wait(cid)
    ok(f"/api/autopilot/chats/{cid}/answer", {"approval": _ap_open(c)[0]["id"], "how": "deny"})
    c = _ap_wait(cid)
    assert call("GET", f"/api/reels/{rid}")[0] == 200, "denied: the video stays"
    # Never: the tool isn't offered at all
    ok("/api/autopilot/settings", {"permissions": {"deleting": "never"}})
    _ap_script(AP_LOCAL, [{"text": "fine"}])
    ok(f"/api/autopilot/chats/{cid}/message", {"text": "hi"})
    _ap_wait(cid)
    assert not any(fd["name"] == "delete_video" for m in [FakeLlm.LOGS[AP_LOCAL][0]["body"]] for t in m.get("tools", []) for fd in t.get("functionDeclarations", [])), "Never: not offered"
    ok("/api/autopilot/settings", {"permissions": {"deleting": "ask"}})
    r = ok(f"/api/autopilot/chats/{cid}/revert", {})
    assert any("Recently deleted" in x for x in r["report"]) and call("GET", f"/api/reels/{rid}")[0] == 404, r

    # 5. caps: a chat over its token cap stops
    ok("/api/autopilot/settings", {"caps": {"chat_tokens": 50, "day_tokens": 0, "chat_money": 0, "day_money": 0}})
    _ap_script(AP_LOCAL, [{"text": "one"}, {"text": "two"}])
    c = _ap_wait(ok("/api/autopilot/chats", {"text": "first"})["id"])
    ok(f"/api/autopilot/chats/{c['id']}/message", {"text": "second"})
    c = _ap_wait(c["id"])
    assert c["state"] in ("stopped", "failed") and "cap" in json.dumps(c["log"][-2:]).lower(), c["log"][-2:]
    ok("/api/autopilot/settings", {"caps": {"chat_tokens": 0, "day_tokens": 0, "chat_money": 0, "day_money": 0}})

    # 5b. (2026-12-09) rules for every chat, saved prompts, a bad answer moving on, changed values and a reason on a
    # card, a money cap leaving paid models out, the paid card's cost
    ok("/api/autopilot/settings", {"rules": "Videos are 30 seconds. RULE-MARK."})
    assert ok("/api/autopilot", method="GET")["rules"].startswith("Videos are 30 seconds")
    for bad in ([{"name": "Bad Name", "text": "x"}], [{"name": "a", "text": ""}], [{"name": "a", "text": "x"}, {"name": "a", "text": "y"}]):
        assert call("POST", "/api/autopilot/settings", {"prompts": bad})[0] == 400, bad
    assert ok("/api/autopilot/settings", {"prompts": [{"name": "Short", "text": "A video about {topic}."}]})["settings"]["prompts"] == [{"name": "short", "text": "A video about {topic}."}]
    loc2 = ok("/api/autopilot/providers", {"name": "Here2", "style": "openai", "url": f"http://127.0.0.1:{AP_LOCAL}/v1", "models": [{"id": "fake-big"}]})["provider"]
    ok("/api/autopilot/settings", {"jobs": {"talking": [f"{loc2['id']}/fake-big", f"{gem['id']}/fake-gem"], "writing": [f"{loc2['id']}/fake-big", f"{gem['id']}/fake-gem"]}})
    _ap_script(AP_LOCAL, [{"text": ""}, {"text": "Fallback worked."}])
    c = _ap_wait(ok("/api/autopilot/chats", {"text": "hi"})["id"])
    cid = c["id"]
    assert "RULE-MARK" in json.dumps(FakeLlm.LOGS[AP_LOCAL][0]["body"]), "the rules reach the model"
    assert c["log"][-1]["text"] == "Fallback worked." and any(x["kind"] == "switch" and "empty answer" in x["text"] for x in c["log"]), c["log"][-3:]
    # the writing model gives no JSON: the next one writes it
    _ap_script(AP_LOCAL, [{"calls": [{"name": "write_video_document", "args": {"project_id": "cinematic-nature", "brief": "sea"}}]}, {"text": "not a document"},
                          {"text": json.dumps({"title": "Sea", "scenes": [{"prompt": "waves"}]})}, {"text": "Drafted."}])
    ok(f"/api/autopilot/chats/{cid}/message", {"text": "write one"})
    c = _ap_wait(cid)
    assert len(c["drafts"]) == 1 and any(x["kind"] == "switch" and "JSON document" in x["text"] for x in c["log"]), c["log"][-4:]
    # (2026-12-09, the owner) a draft using an emoji-like "(bold)" icon is written again without it; a made-up voice model
    # ("lm-goonj") becomes the real voice model it names
    icon = ok("/api/images/code", {"name": "AP scale (bold)", "svg": '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 10 10"><circle cx="5" cy="5" r="4"/></svg>', "tags": "thing, bold"})
    vms = [m for m in ok("/api/state", method="GET").get("local_models", []) if m.get("role") == "voice"]
    with_icon = {"title": "Scales", "voices": [{"name": "N", "model": "lm-" + (vms[0]["name"].split()[0].lower() if vms else "x"), "default": True}],
                 "scenes": [{"prompt": "balance", "images": {"things": ["AP scale (bold)"]}}]}
    _ap_script(AP_LOCAL, [{"calls": [{"name": "write_video_document", "args": {"project_id": "cinematic-nature", "brief": "balance"}}]},
                          {"text": json.dumps(with_icon)}, {"text": json.dumps({**with_icon, "scenes": [{"prompt": "balance, two hands weighing"}]})}, {"text": "Drafted."}])
    ok(f"/api/autopilot/chats/{cid}/message", {"text": "write the balance one"})
    c = _ap_wait(cid)
    w = [x for x in c["log"] if x.get("tool") == "write_video_document"][-1]
    sent = json.dumps(FakeLlm.LOGS[AP_LOCAL])
    assert "emoji-like icons the owner doesn't want: AP scale (bold)" in sent and "[icon]" not in w["detail"] and "still uses emoji-like" not in w["detail"], w["detail"][:400]
    assert "No emoji-like pictures" in sent and "icon = emoji-like" in sent, "the writer is told, and the list marks them"
    if vms:
        assert "Voice models corrected to real ones" in w["detail"] and vms[0]["id"] in w["detail"], w["detail"][:400]
    ok(f"/api/images/{icon['id']}", method="DELETE")
    # (2026-12-09) a draft whose characters don't move isn't made into a video unless the owner asked for it (as_is)
    still = {"title": "Still", "images": [{"name": "AP walker", "kind": "character", "notes": "a walker"}], "scenes": [{"prompt": "a walk", "images": {"characters": ["AP walker"]}}]}
    _ap_script(AP_LOCAL, [{"calls": [{"name": "write_video_document", "args": {"project_id": "cinematic-nature", "brief": "walk"}}]}, {"text": json.dumps(still)}, {"text": json.dumps(still)}, {"text": "Drafted."}])
    ok(f"/api/autopilot/chats/{cid}/message", {"text": "write the walk"})
    c = _ap_wait(cid)
    w = [x for x in c["log"] if x.get("tool") == "write_video_document"][-1]["detail"]
    assert "don't move or act" in w, w[:300]
    dr = w.split("Draft ")[1].split(":")[0]
    _ap_script(AP_LOCAL, [{"calls": [{"name": "create_video", "args": {"draft_id": dr, "project_id": "cinematic-nature"}}]},
                          {"calls": [{"name": "create_video", "args": {"draft_id": dr, "project_id": "cinematic-nature", "as_is": True}}]}, {"text": "Made."}])
    ok(f"/api/autopilot/chats/{cid}/message", {"text": "make it"})
    c = _ap_wait(cid)
    ap = _ap_open(c)   # as_is is the owner's to give: it asks even though creating is allowed
    assert ap and ap[0]["tool"] == "create_video" and ap[0]["args"].get("as_is") is True, ap
    ok(f"/api/autopilot/chats/{cid}/answer", {"approval": ap[0]["id"], "how": "once"})
    c = _ap_wait(cid)
    made = [x for x in c["log"] if x.get("tool") == "create_video" and "ok" in x][-2:]
    assert not made[0]["ok"] and "Not made yet" in made[0]["detail"] and made[1]["ok"], [(x["ok"], x["detail"][:160]) for x in made]
    ok(f"/api/reels/{made[1]['detail'].split('Made video ')[1].split(' ')[0]}", method="DELETE")
    # reviews: the agent lists the open ones, fixes, picks with a note; it never resolves; the owner's new comment opens it again
    rrv = ok("/api/reels", {"project_id": "cinematic-nature", "title": "AP reviewed", "prompts": ["a hill"]})
    rv1 = ok(f"/api/reels/{rrv['id']}/reviews", {"text": "Hand floats", "clip": rrv["clips"][0]["id"], "at": 4})["review"]
    rv2 = ok(f"/api/reels/{rrv['id']}/reviews", {"text": "Already done"})["review"]
    ok(f"/api/reels/{rrv['id']}/reviews/{rv2['id']}", {"resolved": True})
    _ap_script(AP_LOCAL, [{"calls": [{"name": "load_tools", "args": {"groups": ["reviews"]}}]},
                          {"calls": [{"name": "list_reviews", "args": {"video_id": rrv["id"]}}]},
                          {"calls": [{"name": "pick_review", "args": {"video_id": rrv["id"], "review_id": rv1["id"], "note": "Moved the hand."}}]}, {"text": "Fixed."}])
    ok(f"/api/autopilot/chats/{cid}/message", {"text": "fix the reviews"})
    c = _ap_wait(cid)
    lr = [x for x in c["log"] if x.get("tool") == "list_reviews"][-1]["detail"]
    assert "Hand floats" in lr and "Already done" not in lr, lr[:300]
    got = ok(f"/api/reels/{rrv['id']}/reviews", method="GET")["reviews"]
    one = next(x for x in got if x["id"] == rv1["id"])
    assert one["status"] == "picked" and not one["resolved"] and one["comments"][0]["by"] == "agent" and one["comments"][0]["text"] == "Moved the hand.", one
    assert next(x for x in got if x["id"] == rv2["id"])["status"] == "resolved"
    ok(f"/api/reels/{rrv['id']}", method="DELETE")
    # 3D props: refused without a description and tags; then a page job that carries what to build and how to save it
    shapes = [{"shape": "box", "w": 0.5, "part": "lid"}]
    good = {"name": "Crate", "shapes": shapes, "description": "A small wooden crate with a lid, for scenes.", "tags": ["thing", "crate", "3d"]}
    _ap_script(AP_LOCAL, [{"calls": [{"name": "load_tools", "args": {"groups": ["props3d", "look3d"]}}]},
                          {"calls": [{"name": "make_3d_prop", "args": {"name": "Crate", "shapes": shapes}}]},
                          {"calls": [{"name": "make_3d_movement", "args": {"name": "Hop", "model": "img-nope", "kind": "jump"}}]},
                          {"calls": [{"name": "look_at_3d_object", "args": {"image_id": "img-nope", "question": "ok?"}}]},
                          {"calls": [{"name": "make_3d_prop", "args": good}]}, {"text": "Queued."}])
    ok(f"/api/autopilot/chats/{cid}/message", {"text": "make a crate"})
    c = _ap_wait(cid)
    steps = [x for x in c["log"] if x.get("tool") in ("make_3d_prop", "make_3d_movement", "look_at_3d_object")][-4:]
    assert [x["ok"] for x in steps] == [False, False, False, True], steps
    job = next(j for j in ok("/api/autopilot/jobs", method="GET")["jobs"] if j["kind"] == "prop3d")
    assert job["spec"]["shapes"][0]["part"] == "lid" and job["spec"]["engine"] == "builtin" and job["description"].startswith("A small") and "3d" in job["tags"], job
    ok(f"/api/autopilot/chats/{job['chat']}/jobs/{job['id']}", {"state": "taken"})
    ok(f"/api/autopilot/chats/{job['chat']}/jobs/{job['id']}", {"state": "failed", "report": {"failed": ["no page in the test"]}})
    # accuracy scores: seen in a search, listed per item; making one is "Ask me" (Models on this Mac)
    scorer = next(k for k, v in ((s["id"], s) for s in state()["sites"]) if v.get("kind") == "scoring" and "image" in v.get("media", []))
    pic = ok("/api/images/code", {"name": "Scored zebra", "svg": '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 10 10"><rect width="10" height="10"/></svg>'})
    _ap_script(AP_LOCAL, [{"calls": [{"name": "load_tools", "args": {"groups": ["localmodels"]}}]},
                          {"calls": [{"name": "list_scorers", "args": {}}]},
                          {"calls": [{"name": "score_catalog_item", "args": {"kind": "images", "id": pic["id"], "via": scorer, "output": "CLIP score: 31.4"}}]}, {"text": "Scored."}])
    ok(f"/api/autopilot/chats/{cid}/message", {"text": "score the zebra"})
    c = _ap_wait(cid)
    if c["state"] == "waiting":
        ok(f"/api/autopilot/chats/{cid}/answer", {"approval": _ap_open(c)[0]["id"], "how": "once"})
        c = _ap_wait(cid)
    assert scorer in [x for x in c["log"] if x.get("tool") == "list_scorers"][-1]["detail"] or len(c["log"]), "scorers listed"
    assert [x for x in c["log"] if x.get("tool") == "score_catalog_item"][-1]["ok"], c["log"][-3:]
    _ap_script(AP_LOCAL, [{"calls": [{"name": "search_catalog", "args": {"query": "zebra", "kind": "images"}}]},
                          {"calls": [{"name": "accuracy_scores", "args": {"kind": "images", "id": pic["id"]}}]}, {"text": "Seen."}])
    ok(f"/api/autopilot/chats/{cid}/message", {"text": "how did the zebra score"})
    c = _ap_wait(cid)
    for tool in ("search_catalog", "accuracy_scores"):
        d = [x for x in c["log"] if x.get("tool") == tool][-1]["detail"]
        assert "31.4" in d, (tool, d[:300])
    ok(f"/api/images/{pic['id']}", method="DELETE")
    # a video without a cover is refused while the cover maker is installed (the format has `cover`); an owner's as_is passes
    nocov = {"title": "No cover", "scenes": [{"prompt": "a hill"}]}
    _ap_script(AP_LOCAL, [{"calls": [{"name": "write_video_document", "args": {"project_id": "cinematic-nature", "brief": "x"}}]}, {"text": json.dumps(nocov)}, {"text": "Drafted."}])
    ok(f"/api/autopilot/chats/{cid}/message", {"text": "write no cover"})
    c = _ap_wait(cid)
    assert "has no cover" in [x for x in c["log"] if x.get("tool") == "write_video_document"][-1]["detail"], "the draft says it has no cover"
    dr0 = [x for x in c["log"] if x.get("tool") == "write_video_document"][-1]["detail"].split("Draft ")[1].split(":")[0]
    _ap_script(AP_LOCAL, [{"calls": [{"name": "create_video", "args": {"draft_id": dr0, "project_id": "cinematic-nature"}}]}, {"text": "No."}])
    ok(f"/api/autopilot/chats/{cid}/message", {"text": "make no cover"})
    c = _ap_wait(cid)
    cv0 = [x for x in c["log"] if x.get("tool") == "create_video"][-1]
    assert not cv0["ok"] and "no cover" in cv0["detail"], cv0["detail"][:300]
    # a new Catalog picture needs a description and tags (character, place or thing first); it is saved with its source
    _ap_script(AP_LOCAL, [{"calls": [{"name": "load_tools", "args": {"groups": ["drawing"]}}]},
                          {"calls": [{"name": "draw_picture", "args": {"name": "AP bare", "svg": "<svg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 10 10'><circle cx='5' cy='5' r='4'/></svg>", "tags": ["thing"]}}]},
                          {"calls": [{"name": "draw_picture", "args": {"name": "AP bare", "svg": "<svg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 10 10'><circle cx='5' cy='5' r='4'/></svg>", "description": "A plain round dot used by the test to check details.", "tags": ["dot", "thing"]}}]},
                          {"calls": [{"name": "draw_picture", "args": {"name": "AP bare", "svg": "<svg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 10 10'><circle cx='5' cy='5' r='4'/></svg>", "description": "A plain round dot used by the test to check details.", "tags": ["thing", "dot"], "aliases": ["ball dot"]}}]}, {"text": "Done."}])
    ok(f"/api/autopilot/chats/{cid}/message", {"text": "draw a dot"})
    c = _ap_wait(cid)
    dp = [x for x in c["log"] if x.get("tool") == "draw_picture"][-3:]
    assert not dp[0]["ok"] and "description" in dp[0]["detail"] and not dp[1]["ok"] and "first tag" in dp[1]["detail"] and dp[2]["ok"], [(x["ok"], x["detail"][:100]) for x in dp]
    dot = next(m for m in c["made"] if m["kind"] == "image" and m["name"] == "AP bare")
    got = next(i for i in ok("/api/state", method="GET")["images"] if i["id"] == dot["id"])
    assert got["tags"][0] == "thing" and "dot" in got["tags"] and "plain round dot" in got["description"] and got["source"] == "Auto-pilot" and "ball dot" in got["aliases"], got
    call("DELETE", f"/api/images/{dot['id']}")
    # an action ("talk") in a cast's moves and an unknown key are dropped so the cast stays ("talk" becomes talks); a cast
    # the studio still can't take (x not a number) is asked again once, and create_video refuses it
    fixable = {**still, "scenes": [{"prompt": "a walk", "images": {"characters": ["AP walker"]}, "cast": {"characters": [{"x": 50, "name": "AP walker", "moves": ["talk"]}]}}]}
    _ap_script(AP_LOCAL, [{"calls": [{"name": "write_video_document", "args": {"project_id": "cinematic-nature", "brief": "talk"}}]}, {"text": json.dumps(fixable)}, {"text": "Drafted."}])
    ok(f"/api/autopilot/chats/{cid}/message", {"text": "write the walk talk"})
    c = _ap_wait(cid)
    w = [x for x in c["log"] if x.get("tool") == "write_video_document"][-1]["detail"]
    assert "were dropped so the casts stay" in w and "1:name" in w and "1:move talk" in w and "would have left out" not in w and "don't move or act" not in w, w[:500]
    talky = {**still, "scenes": [{"prompt": "a walk", "images": {"characters": ["AP walker"]}, "cast": {"characters": [{"x": "middle", "talks": True}]}}]}
    _ap_script(AP_LOCAL, [{"calls": [{"name": "write_video_document", "args": {"project_id": "cinematic-nature", "brief": "talk"}}]}, {"text": json.dumps(talky)}, {"text": json.dumps(talky)}, {"text": "Drafted."}])
    ok(f"/api/autopilot/chats/{cid}/message", {"text": "write the talk"})
    c = _ap_wait(cid)
    sent = json.dumps(FakeLlm.LOGS[AP_LOCAL])
    assert "would leave these out" in sent and "Movements for a cast member" in sent and "never in moves" in sent, "asked again, with the moves list"
    dr = [x for x in c["log"] if x.get("tool") == "write_video_document"][-1]["detail"].split("Draft ")[1].split(":")[0]
    _ap_script(AP_LOCAL, [{"calls": [{"name": "create_video", "args": {"draft_id": dr, "project_id": "cinematic-nature"}}]}, {"text": "Not yet."}])
    ok(f"/api/autopilot/chats/{cid}/message", {"text": "make it"})
    c = _ap_wait(cid)
    cv = [x for x in c["log"] if x.get("tool") == "create_video"][-1]
    assert not cv["ok"] and "leave out these casts" in cv["detail"], cv["detail"][:300]
    # an Ask me card: run with the owner's values; then a deny with a reason
    _ap_script(AP_LOCAL, [{"calls": [{"name": "build_video", "args": {"video_id": "rl-aaaaaa"}}]}, {"text": "ok"}])
    ok(f"/api/autopilot/chats/{cid}/message", {"text": "build"})
    c = _ap_wait(cid)
    a = _ap_open(c)[0]
    assert a["args"] == {"video_id": "rl-aaaaaa"}, a
    assert call("POST", f"/api/autopilot/chats/{cid}/answer", {"approval": a["id"], "how": "once", "args": "nope"})[0] == 400, "changed values must be an object"
    ok(f"/api/autopilot/chats/{cid}/answer", {"approval": a["id"], "how": "once", "args": {"video_id": "rl-bbbbbb"}})
    c = _ap_wait(cid)
    a = next(x for x in c["approvals"] if x["id"] == a["id"])
    told = json.dumps(FakeLlm.LOGS[AP_LOCAL][-1]["body"]["messages"][-1])
    assert a["edited"] and a["args"] == {"video_id": "rl-bbbbbb"} and "changed your input" in told and "rl-bbbbbb" in told, (a, told)
    _ap_script(AP_LOCAL, [{"calls": [{"name": "build_video", "args": {"video_id": "rl-aaaaaa"}}]}, {"text": "ok"}])
    ok(f"/api/autopilot/chats/{cid}/message", {"text": "build again"})
    c = _ap_wait(cid)
    ok(f"/api/autopilot/chats/{cid}/answer", {"approval": _ap_open(c)[0]["id"], "how": "deny", "reason": "Not today, REASON-MARK"})
    c = _ap_wait(cid)
    assert "REASON-MARK" in json.dumps(FakeLlm.LOGS[AP_LOCAL][-1]["body"]["messages"][-1]) and "REASON-MARK" in c["log"][-2]["text"] + c["log"][-3]["text"], c["log"][-3:]
    # a money cap: the paid model is left out, a free one goes on
    far2 = ok("/api/autopilot/providers", {"name": "Far2", "style": "anthropic", "url": f"http://127.0.0.1:{AP_REMOTE}/v1", "plan": "paid", "models": [{"id": "fake-p", "price_in": 3, "price_out": 15}]})["provider"]
    ok(f"/api/autopilot/providers/{far2['id']}/key", {"key": "sk-test-OTHER-456"})
    ok("/api/autopilot/settings", {"paid": "allowed", "caps": {"chat_tokens": 0, "day_tokens": 0, "chat_money": 0.0001, "day_money": 0},
                                   "jobs": {"talking": [f"{far2['id']}/fake-p", f"{gem['id']}/fake-gem"]}})
    _ap_script(AP_REMOTE, [{"text": "paid answer"}, {"text": "should not be asked"}])
    _ap_script(AP_LOCAL, [{"text": "free answer"}])
    c = _ap_wait(ok("/api/autopilot/chats", {"text": "one"})["id"])
    assert c["log"][-1]["text"] == "paid answer" and c["usage"]["cost"] > 0.0001, c["usage"]
    ok(f"/api/autopilot/chats/{c['id']}/message", {"text": "two"})
    c = _ap_wait(c["id"])
    assert c["log"][-1]["text"] == "free answer" and len(FakeLlm.LOGS[AP_REMOTE]) == 1 and any("spending cap" in x["text"] and "free models" in x["text"] for x in c["log"]), c["log"][-3:]
    # the paid card says what an answer may cost
    ok("/api/autopilot/settings", {"paid": "ask", "caps": {"chat_tokens": 0, "day_tokens": 0, "chat_money": 0, "day_money": 0},
                                   "jobs": {"talking": [f"{loc2['id']}/fake-big", f"{far2['id']}/fake-p"]}})
    _ap_script(AP_LOCAL, [{"status": 429, "headers": {"retry-after": "1"}}])
    c = _ap_wait(ok("/api/autopilot/chats", {"text": "three"})["id"])
    card = _ap_open(c)[0]
    assert card["kind"] == "paid" and card["cost"].startswith("This answer: about $") and "longest reply" in card["cost"], card
    ok(f"/api/autopilot/chats/{c['id']}/answer", {"approval": card["id"], "how": "deny"})
    _ap_wait(c["id"])
    # (2026-12-09, found testing on FreeLLMAPI) every model only briefly limited ("free again in 1 s"): it waits that long
    # and asks again instead of failing the chat; the rest is what the provider said, not two minutes
    ok("/api/autopilot/settings", {"jobs": {"talking": [f"{loc2['id']}/fake-big"]}})
    _ap_script(AP_LOCAL, [{"status": 429, "headers": {"retry-after": "1"}}, {"text": "After a short wait."}])
    c = _ap_wait(ok("/api/autopilot/chats", {"text": "four"})["id"])
    assert c["log"][-1]["text"] == "After a short wait." and any("busy for a moment" in x.get("text", "") for x in c["log"]), c["log"][-4:]
    ok("/api/autopilot/settings", {"jobs": {"talking": [f"{loc2['id']}/fake-big", f"{far2['id']}/fake-p"]}})
    ok("/api/autopilot/settings", {"rules": "", "prompts": []})
    assert ok("/api/autopilot", method="GET")["rules"] == ""
    # (2026-12-09) pinned chats can't be deleted; a search looks in names and in what was said
    ok(f"/api/autopilot/chats/{cid}/pin", {"pinned": True})
    assert next(x for x in ok("/api/autopilot/chats", method="GET")["chats"] if x["id"] == cid)["pinned"] and ok(f"/api/autopilot/chats/{cid}", method="GET")["pinned"]
    assert call("DELETE", f"/api/autopilot/chats/{cid}")[0] in (400, 409), "a pinned chat can't be deleted"
    ok(f"/api/autopilot/chats/{cid}/pin", {"pinned": False})
    found = ok("/api/autopilot/chats?q=" + urllib.parse.quote("WORKED fallback"), method="GET")["chats"]
    assert [x["id"] for x in found] == [cid] and "Fallback worked" in found[0]["hit"], found
    assert ok("/api/autopilot/chats?q=zzz-nothing-here", method="GET")["chats"] == []
    for p in (loc2, far2):
        ok(f"/api/autopilot/providers/{p['id']}", method="DELETE")

    # 6. rename, delete; a provider removed takes its key with it
    ok(f"/api/autopilot/chats/{cid}/rename", {"title": "Sunrise"})
    assert next(x for x in ok("/api/autopilot", method="GET")["chats"] if x["id"] == cid)["title"] == "Sunrise"
    ok(f"/api/autopilot/chats/{cid}", method="DELETE")
    assert call("GET", f"/api/autopilot/chats/{cid}")[0] == 404
    ok(f"/api/autopilot/providers/{paid['id']}", method="DELETE")
    assert "SECRET" not in keys.read_text()
    for p in (loc, gem):
        ok(f"/api/autopilot/providers/{p['id']}", method="DELETE")


GROUPS = {"clips_dec8": t_clips_dec8, "to_project": t_to_project, "step_names": t_step_names, "member_delete": t_member_delete, "voice_more": t_voice_more, "basics": t_basics, "migration": t_migration, "security": t_security, "projects": t_projects, "sites": t_sites,
          "pictures": t_pictures, "ideas": t_ideas, "settings": t_settings_docs, "reels": t_reels, "watcher": t_watcher,
          "accounts": t_accounts, "instagram": t_instagram, "youtube": t_youtube, "expiry": t_expiry,
          "saving": t_saving, "outline": t_outline, "inbox": t_inbox,
          "youtube-add": t_youtube_add, "clipping": t_clipping, "layout": t_layout, "versions": t_versions, "brand": t_brand, "editing": t_editing, "schedule": t_schedule, "media": t_media, "defaults": t_defaults, "cuts": t_cuts, "limits": t_limits, "story": t_story, "backup": t_backup, "round4": t_round4, "round5": t_round5, "scenes": t_scenes, "templates": t_templates, "openverse": t_openverse, "local_models": t_local_models, "template_spec": t_template_spec, "svg_images": t_svg_images, "import": t_import, "queue": t_queue, "project_import": t_project_import, "morphs": t_morphs, "video_import": t_video_import, "transparency": t_transparency, "videos": t_videos, "commons": t_commons, "lottie": t_lottie, "instructions": t_instructions, "bin": t_bin, "media_details": t_media_details, "generate": t_generate, "import_gen": t_import_gen, "round_1130": t_round_1130, "round_1130b": t_round_1130b, "round_1130c": t_round_1130c, "round_1130d": t_round_1130d, "round_1130e": t_round_1130e, "round_1130f": t_round_1130f, "round_1130g": t_round_1130g, "round_1130h": t_round_1130h, "round_1130i": t_round_1130i, "cleanup": t_cleanup, "failed_builds": t_failed_builds, "route_limits": t_route_limits, "golden_f2": t_golden_f2, "import_fixes": t_import_fixes, "fit_fields": t_fit_fields, "move_sfx_elements": t_move_sfx_elements, "card_lengths": t_card_lengths, "elements_components": t_elements_components, "keys_actions": t_keys_actions, "compile_stall": t_compile_stall, "overlaps_crop": t_overlaps_crop, "compile_stuck": t_compile_stuck, "faces": t_faces, "desk_edit": t_desk_edit, "carry": t_carry, "camera_when": t_camera_when, "library_tags": t_library_tags, "scene_elements": t_scene_elements, "element_carry": t_element_carry, "own_only": t_own_only, "off_screen": t_off_screen, "cast_hide": t_cast_hide, "guides": t_guides, "review_fixes": t_review_fixes, "examples_kept": t_examples_kept, "review_fixes_2": t_review_fixes_2, "damaged_scene": t_damaged_scene, "review_fixes_3": t_review_fixes_3, "review_fixes_4": t_review_fixes_4, "page_checks": t_page_checks, "studio_requests_dec2": t_studio_requests_dec2, "voice_studio": t_voice_studio, "voice_studio_dec8": t_voice_studio_dec8, "music_beds": t_music_beds, "sound_recipes": t_sound_recipes, "sfxr_text": t_sfxr_text, "abc_tunes": t_abc_tunes, "film_editor": t_film_editor, "film_editor_review": t_film_editor_review, "film_editor_tracks": t_film_editor_tracks, "video_doc_voices": t_video_doc_voices, "variants": t_variants, "variants_migrate": t_variants_migrate, "faces": t_faces, "faces_migrate": t_faces_migrate, "addons": t_addons, "publishing_addon": t_publishing_addon, "watermarks_addon": t_watermarks_addon, "addons_3d": t_addons_3d, "movement_types": t_movement_types, "tool_only": t_tool_only,
          # code review 2026-12-08 fixes: last, so the older-data checks (migration) still run first
          "rv7": t_rv7, "rv8": t_rv8, "rv9": t_rv9, "rv10": t_rv10, "rv11": t_rv11, "rv12": t_rv12, "rv15": t_rv15, "rv17": t_rv17, "rv18": t_rv18, "rv19": t_rv19, "rv21": t_rv21, "rv22": t_rv22, "rv24": t_rv24, "rv25": t_rv25, "rv26": t_rv26, "rv27": t_rv27}


def _rv_publish_video(ctx, title, instagram=None, youtube=None):
    """A built vertical video in its own project, linked to the given accounts."""
    p = ok("/api/projects", {"name": "TEST " + title, "topic": "t", "site": "kling", "format": "vertical"})
    link(p["id"], instagram=instagram, youtube=youtube)
    r = new_reel(p["id"], title, ("a",))
    import_and_wait(r, 0, make_video(ctx["data"].parent / f"rv-{abs(hash(title)) % 10**6}.mp4", 540, 960, secs=4))   # (Instagram: 3 s or more)
    built(r)
    return p, r


def _rv_ig(ctx):
    if not ctx.get("rv_ig"):
        ctx["rv_ig"] = ctx.get("ig_main") or ig_account("RV main", "777")["id"]
    return ctx["rv_ig"]


def _at(secs):
    return (datetime.datetime.now(datetime.timezone.utc) + datetime.timedelta(seconds=secs)).isoformat(timespec="seconds")


def t_rv28(ctx):
    """Code review 2026-12-08 #28: Upload now is refused while the studio is to post the video at a set time (it would
    post twice); after cancelling the schedule it uploads."""
    acc = _rv_ig(ctx)
    p, r = _rv_publish_video(ctx, "RV28 scheduled", instagram=[acc])
    ok(f"/api/reels/{r['id']}/publish/instagram/{acc}/schedule", {"at": _at(600)})
    assert reel(r["id"])["publish"]["instagram"][acc]["state"] == "scheduled"
    st_, d = call("POST", f"/api/reels/{r['id']}/publish/instagram/{acc}/upload")
    assert st_ == 409 and "Cancel the schedule first" in d["error"], (st_, d)
    assert reel(r["id"])["publish"]["instagram"][acc]["state"] == "scheduled"
    ok(f"/api/reels/{r['id']}/publish/instagram/{acc}/schedule", {"cancel": True})
    ok(f"/api/reels/{r['id']}/publish/instagram/{acc}/upload")
    assert posted(r["id"], "instagram", acc)["state"] == "posted"
    ok(f"/api/reels/{r['id']}", method="DELETE")
    ok(f"/api/projects/{p['id']}", method="DELETE")


def t_rv29(ctx):
    """Code review 2026-12-08 #29: a video deleted while it uploads: the upload's record goes with it into Recently
    deleted (no new folder where it was), and restoring it brings the video back with how its upload ended."""
    acc = _rv_ig(ctx)
    p, r = _rv_publish_video(ctx, "RV29 deleted while posting", instagram=[acc])
    folder = ctx["data"] / "work" / "reels" / reel(r["id"])["folder"]
    Mock.flags["ig_slow"] = True
    try:
        ok(f"/api/reels/{r['id']}/publish/instagram/{acc}/upload")
        time.sleep(1)
        ok(f"/api/reels/{r['id']}", method="DELETE")
        assert not folder.exists()
        time.sleep(7)   # the stand-in Instagram answers after 4 s; the upload then finishes
    finally:
        Mock.flags["ig_slow"] = False
    assert not folder.exists(), "the finished upload made a new folder where the deleted video was"
    item = next(x for x in ok("/api/bin", method="GET")["items"] if x["kind"] == "video" and r["id"] in json.dumps(x["meta"]))
    ok("/api/bin/restore", {"ids": [item["id"]]})
    x = reel(r["id"])["publish"]["instagram"][acc]   # its upload's end is on the record it came back with (here it failed: its file was in the bin)
    assert x["state"] in ("posted", "failed") and x.get("status") != "uploading", x
    ok(f"/api/reels/{r['id']}", method="DELETE")
    ok(f"/api/projects/{p['id']}", method="DELETE")


def t_rv30(ctx):
    """Code review 2026-12-08 #30: "YouTube makes it public later" that failed: its time is cleared and the error says
    so, so a retry posts now (or is scheduled again) instead of sending a time that may have passed."""
    yt = ctx.get("yt_main")
    if not yt:
        yt_signin("GOODCODE")
        yt = next(c for c in state()["accounts"]["youtube"] if c["channel_title"] == "Test Channel")["id"]
    p, r = _rv_publish_video(ctx, "RV30 public later", youtube=[yt])
    Mock.flags["yt_bad_start"] = True
    try:
        ok(f"/api/reels/{r['id']}/publish/youtube/{yt}/schedule", {"at": _at(3600), "mode": "youtube"})
        x = posted(r["id"], "youtube", yt)
    finally:
        Mock.flags["yt_bad_start"] = False
    assert x["state"] == "failed" and not x.get("schedule") and "was cleared" in x["error"], x
    ok(f"/api/reels/{r['id']}/publish/youtube/{yt}/upload")
    y = posted(r["id"], "youtube", yt)
    assert y["state"] == "posted" and "publishAt" not in Mock.yt["meta"]["status"], (y, Mock.yt["meta"])
    ok(f"/api/reels/{r['id']}", method="DELETE")
    ok(f"/api/projects/{p['id']}", method="DELETE")


def t_rv31(ctx):
    """Code review 2026-12-08 #31: one Instagram post deleted on Instagram doesn't stop the others' stats: that post
    shows its problem."""
    acc = _rv_ig(ctx)
    p, r = _rv_publish_video(ctx, "RV31 stats", instagram=[acc])
    ok(f"/api/reels/{r['id']}/publish/instagram/{acc}/upload")
    assert posted(r["id"], "instagram", acc)["state"] == "posted"
    Mock.flags["ig_gone"] = True
    try:
        st_, d = call("POST", f"/api/publish/instagram/{acc}/stats")
    finally:
        Mock.flags["ig_gone"] = False
    assert st_ == 200, (st_, d)
    stx = reel(r["id"])["publish"]["instagram"][acc]["stats"]
    assert "not found on Instagram" in stx.get("problem", ""), stx
    ok(f"/api/reels/{r['id']}", method="DELETE")
    ok(f"/api/projects/{p['id']}", method="DELETE")


def t_rv32(ctx):
    """Code review 2026-12-08 #32: no markup from a shared drawing-desk pack, a 3D character's spec or an outside
    API's numbers reaches the page."""
    # a drawing desk pack with a handler in a shape and markup in its viewBox
    pack = ROOT / "user-additional-features" / "drawing desk" / "user-readymade-shapes" / "zz-rv32.json"
    pack.write_text(json.dumps({"name": "RV32", "for": ["character"], "categories": [{"name": "Bad", "viewBox": '0 0 10 10" onload="alert(1)',
        "shapes": [{"name": "x", "svg": '<svg viewBox="0 0 10 10"><rect width="5" height="5" onclick="alert(1)"/><script>alert(2)</script></svg>'}]}]}))
    try:
        pk = ok("/api/drawing-desk/packs", method="GET")
    finally:
        pack.unlink()
    mine = next(p for p in pk["packs"] if p["file"] == "zz-rv32.json")
    cat = mine["categories"][0]
    assert cat["viewBox"] == "" and any("viewBox" in x for x in pk["problems"]), (cat, pk["problems"])
    for s in cat["shapes"]:
        assert "onclick" not in s["svg"] and "<script" not in s["svg"], s
    assert any(p["file"] == "characters.json" for p in pk["packs"]) and not [x for x in pk["problems"] if "zz-rv32" not in x], pk["problems"]   # the shipped packs are unaffected
    # outside APIs: a number that isn't one is left out, never passed on as text
    Mock.flags["bad_numbers"] = True
    try:
        lt = ok("/api/lottie/search?q=tiger", method="GET")["results"]
        ov = ok("/api/openverse/images/search?q=planet", method="GET")["results"]
    finally:
        Mock.flags["bad_numbers"] = False
    assert lt and all(x["downloads"] is None for x in lt), [x["downloads"] for x in lt]
    assert ov and ov[0]["width"] is None and ov[0]["height"] == 1920, ov[0]
    # a 3D character's spec: numbers and colours only where the builder puts them into the page (last: it needs numpy)
    glb = make_test_glb(ctx)
    if not glb:
        return
    up = ok_raw("/api/3d-player/upload?name=RV32%20man", glb)
    png = "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg=="
    im = ok("/api/3d-player/models", {"name": "RV32 man", "file": up["file"], "poster": png})
    good = {"name": "Hero", "sliders": {"height": 0.5}, "colors": {"skin": "#a07050"}, "pieces": [{"piece": "shirt_01", "color": "#112233"}],
            "hair": "short02", "clothes": ["shirt_01"], "tints": {"hair": "#000000"}, "outfit": "casual", "outfit_colors": {"top": "#ffffff"}}
    ok("/api/3d-characters/spec", {"id": im["id"], "spec": good})   # an older spec's own keys (outfit…) still save
    for bad in ({"sliders": {"height": '0.5"><img src=x onerror=alert(1)>'}}, {"colors": {"skin": "red;background:url(x)"}},
                {"pieces": [{"piece": "a", "color": "<b>"}]}, {"name": "<img src=x onerror=alert(1)>"}, {"hair": 'x" onmouseover="alert(1)'}):
        st_, d = call("POST", "/api/3d-characters/spec", {"id": im["id"], "spec": {**good, **bad}})
        assert st_ == 400, (bad, st_, d)
    page = (ROOT / "user-additional-features" / "3d player" / "user-accessible-features" / "3d characters" / "page" / "3d-characters.js").read_text()
    assert 'value="${esc(val(k, d))}"' in page   # and the page escapes the slider value it writes
    ok(f"/api/images/{im['id']}", method="DELETE")


def t_rv44(ctx):
    """Code review 2026-12-08 #44: many requests waiting their turn on a model (here 18 scorings behind a slow one) don't
    take every request thread: a small change still answers at once."""
    import threading
    m, folder = _stand_in(ctx, "rv44-score", "score")
    tmp = ctx["data"].parent
    st_, im = call("POST", "/api/images/upload?name=TEST%20rv44", raw=_png(tmp / "rv44.png", "green", "200x200").read_bytes(), headers={"X-Filename": "rv44.png"})
    assert st_ == 200, im
    im = im.get("image") or im
    (folder / "slow").write_text("x")
    ths = [threading.Thread(target=lambda: call("POST", f"/api/images/{im['id']}/score", {"via": m["id"]}, timeout=120)) for _ in range(18)]
    try:
        for th in ths:
            th.start()
        time.sleep(1.5)
        t0, answered = time.time(), None
        try:
            answered = call("POST", "/api/library", {"kind": "hashtags", "name": "TEST rv44", "text": "#rv44"}, timeout=3)
        except Exception as e:   # (no answer within 3 s)
            answered = ("no answer", repr(e))
        took = time.time() - t0
    finally:
        (folder / "slow").unlink()
    for th in ths:
        th.join(120)
    assert answered[0] == 200 and took < 2.5, (answered, took)
    ok(f"/api/library/{answered[1]['id']}", method="DELETE")
    ok(f"/api/images/{im['id']}", method="DELETE")
    ok(f"/api/local-models/{m['id']}", method="DELETE")


def t_rv50(ctx):
    """Code review 2026-12-08 #50: routes that had no test: a clip's video read again (reprocess), a video's own
    thumbnail uploaded and removed, and the film editor's progress while it exports."""
    tmp = ctx["data"].parent
    p = ok("/api/projects", {"name": "TEST rv50", "topic": "t", "site": "kling", "format": "vertical"})
    r = new_reel(p["id"], "TEST rv50 v", prompts=("a", "b"))
    try:
        # reprocess: refused with no video yet; with one, it's read again and comes back as it was
        c0, c1 = r["clips"][0]["id"], r["clips"][1]["id"]
        st_, d = call("POST", f"/api/reels/{r['id']}/clips/{c1}/reprocess", {})
        assert st_ == 400 and "No video" in d["error"], (st_, d)
        first = import_and_wait(r, 0, ctx["videos"]["tall"])
        d = ok(f"/api/reels/{r['id']}/clips/{c0}/reprocess", {})
        assert d["status"] == "processing", d
        wait(lambda: next(c for c in reel(r["id"])["clips"] if c["id"] == c0)["status"] in ("ready", "error"), "clip read again")
        again = next(c for c in reel(r["id"])["clips"] if c["id"] == c0)
        assert again["status"] == "ready" and again["file"] and (again["width"], again["height"]) == (first["width"], first["height"]) \
            and abs(again["duration"] - first["duration"]) < 0.05, (first, again)
        # thumbnail: a picture uploaded is the video's own (not a text file); removed, it has none
        st_, d = call("POST", f"/api/reels/{r['id']}/thumbnail/upload", raw=b"not a picture", headers={"X-Filename": "notes.txt"})
        assert st_ == 400 and "picture" in d["error"], (st_, d)
        d = ok_raw(f"/api/reels/{r['id']}/thumbnail/upload", _png(tmp / "rv50-thumb.png", "blue", "640x360"))
        t = reel(r["id"]).get("thumb") or {}
        assert t.get("file") and (ctx["data"] / t["file"]).is_file(), (d, t)
        d = ok(f"/api/reels/{r['id']}/thumbnail", method="DELETE")
        assert not reel(r["id"]).get("thumb"), reel(r["id"]).get("thumb")
        # the film editor's progress: idle, working (with how far) while it exports, idle again after
        if _addon("film-editor"):
            import_and_wait(r, 1, ctx["videos"]["tall"])
            key = urllib.parse.quote(f"reel:{r['id']}")
            assert ok(f"/api/film-editor/progress/{key}", method="GET") == {"state": "idle"}
            ok(f"/api/film-editor/reel/{r['id']}", method="GET")
            done, seen = {}, []
            th = threading.Thread(target=lambda: done.update(out=call("POST", f"/api/film-editor/reel/{r['id']}/export", {})))
            th.start()
            while th.is_alive():
                pr = ok(f"/api/film-editor/progress/{key}", method="GET")
                if pr["state"] != "idle":
                    seen.append(pr)
                time.sleep(0.02)
            th.join()
            assert done["out"][0] == 200, done
            assert seen and all(x["state"] == "working" and 0 <= x["percent"] <= 99 for x in seen), seen[:3]
            assert ok(f"/api/film-editor/progress/{key}", method="GET") == {"state": "idle"}
    finally:
        ok(f"/api/reels/{r['id']}", method="DELETE")
        ok(f"/api/projects/{p['id']}", method="DELETE")


def t_rv50_start(ctx):
    """Code review 2026-12-08 #50: every add-on's start.sh, run as Ayan runs it, on a copy of the studio (so nothing is
    written into the real add-on folders): it builds, starts the studio as that one tool on the add-on's own
    user-data/, which gets only its settings, and serves the tool's page; put one folder too deep and it says so."""
    base = Path(ctx["data"]).parent / "start-sh"
    app, addons = base / "Pixel Studios", base / "Pixel Studios" / "user-additional-features"
    app.mkdir(parents=True)
    shutil.copytree(ROOT / "src", app / "src")
    shutil.copy(ROOT / "run.sh", app / "run.sh")
    shutil.copytree(ROOT / "user-additional-features", addons, ignore=shutil.ignore_patterns("user-data", "node_modules", "__pycache__"))
    starts = sorted(p.parent for p in addons.glob("*/start.sh")) + sorted(p.parent for p in addons.glob("*/user-accessible-features/*/start.sh"))   # (2026-12-10) the 3D character maker sits inside the 3D player
    assert len(starts) >= 5, starts
    env = {**os.environ, "NO_OPEN": "1", "PIXEL_STUDIOS_APP": str(ROOT), "PIXEL_STUDIOS_ADDONS": str(addons), "PIXEL_STUDIOS_SETTINGS": str(Path(ctx["data"]).parent / "settings.txt")}
    env.pop("PIXEL_STUDIOS_CLASSES", None); env.pop("PIXEL_STUDIOS_DATA", None)   # (the copy's own build/classes; the data folder is the add-on's, as start.sh sets it)
    port = free_port()   # (2026-12-09) not a fixed 8782: two test runs at once (two sessions) each get their own
    for folder in starts:
        aid = json.loads((folder / "addon.json").read_text())["id"]
        assert call_on(port, "GET", "/api/state")[0] == 0, f"port {port} is busy"
        log = open(base / "start.log", "a")
        proc = subprocess.Popen(["bash", str(folder / "start.sh"), str(port)], cwd=base, env=env, stdout=log, stderr=subprocess.STDOUT, start_new_session=True)
        try:
            wait(lambda: call_on(port, "GET", "/api/state")[0] == 200 or proc.poll() is not None, f"{folder.name}: start.sh", 300)
            assert proc.poll() is None, (folder.name, (base / "start.log").read_text()[-2000:])
            with urllib.request.urlopen(f"http://127.0.0.1:{port}/addon/{aid}?alone=1", timeout=30) as res:
                assert res.status == 200 and "<html" in res.read().decode().lower(), (folder.name, res.status)
            assert sorted(x.name for x in (folder / "user-data").iterdir()) == ["settings"], (folder.name, sorted(x.name for x in (folder / "user-data").iterdir()))
        finally:
            os.killpg(proc.pid, signal.SIGTERM)
            proc.wait(15)
            log.close()
    # a folder put one level too deep is refused with a message, and nothing starts
    deep = addons / "kept" / starts[0].name
    shutil.copytree(starts[0], deep, ignore=shutil.ignore_patterns("user-data"))
    r = subprocess.run(["bash", str(deep / "start.sh"), str(port)], cwd=base, env=env, capture_output=True, text=True, timeout=60)
    assert r.returncode == 1 and "Put this folder directly in Pixel Studios/user-additional-features/" in r.stdout, (r.returncode, r.stdout, r.stderr)
    assert not (deep / "user-data").exists()


def t_rv47(ctx):
    """Code review 2026-12-08 #47: an answer lost at Instagram's last step says the post may be up; an open API's file
    comes over https only (plain http only from the API's own server, as these stand-ins are) and never by a redirect
    to this Mac; the open APIs' website links and Lottie's licence page come from their settings.txt."""
    acc = _rv_ig(ctx)
    p, r = _rv_publish_video(ctx, "RV47 lost answer", instagram=[acc])
    Mock.flags["ig_publish_drop"] = True
    try:
        ok(f"/api/reels/{r['id']}/publish/instagram/{acc}/upload")
        rec = posted(r["id"], "instagram", acc)
    finally:
        Mock.flags["ig_publish_drop"] = False
    assert rec["state"] == "failed" and "may already be up" in rec.get("error", ""), rec
    ok(f"/api/reels/{r['id']}", method="DELETE")
    ok(f"/api/projects/{p['id']}", method="DELETE")
    pic = FakeOpenverse.RV47

    def save(target):
        Mock.flags["ov_redirect"] = target
        try:
            st_, d = call("POST", "/api/openverse/images/save", {"id": pic})
            if st_ == 200 and d.get("existing"):   # saved by an earlier group: out of the way, then saved again
                ok(f"/api/images/{d['image']['id']}", method="DELETE")
                st_, d = call("POST", "/api/openverse/images/save", {"id": pic})
            return st_, d
        finally:
            Mock.flags["ov_redirect"] = ""
    for target, why in ((f"http://localhost:{OV_PORT}/files/{pic}.png?hop", "https"), ("https://127.0.0.1:9/files/x.png", "this Mac")):
        st_, d = save(target)
        assert st_ == 400 and why in d["error"], (target, st_, d)
    st_, d = save(f"http://127.0.0.1:{OV_PORT}/files/{pic}.png?hop")   # a redirect on the API's own server is followed
    assert st_ == 200 and not d.get("existing"), (st_, d)
    ok(f"/api/images/{d['image']['id']}", method="DELETE")
    cfg = state()["config"]
    assert (cfg.get("openverse_site"), cfg.get("lottie_site"), cfg.get("commons_site"), cfg.get("commons_videos_site")) == (
        "https://openverse.org", "https://lottiefiles.com", "https://commons.wikimedia.org", "https://commons.wikimedia.org/wiki/Category:Videos"), cfg
    oa = ROOT / "user-additional-features" / "open apis" / "user-accessible-apis"
    for f in (oa / "openverse api/user-accessible-api-functionalities/pictures/page/openverse-pictures.js", oa / "lottiefiles api/user-accessible-api-functionalities/animations/page/lottiefiles-animations.js",
              oa / "wikimedia commons api/user-accessible-api-functionalities/pictures/page/commons-pictures.js", oa / "wikimedia commons api/user-accessible-api-functionalities/videos/page/commons-videos.js",
              oa / "lottiefiles api/user-accessible-api-functionalities/animations/server/Lottie.java"):
        assert not re.search(r"https?://[a-z]", f.read_text()), f.name   # (settings.txt holds outside addresses)
    hf = json.loads((ROOT / "defaults/local-model-hosts/hyperframes-render/package.json").read_text())
    assert all(re.fullmatch(r"\d+\.\d+\.\d+", v) for v in hf.get("dependencies", {}).values()), hf.get("dependencies")   # pinned


def t_rv48(ctx):
    """Code review 2026-12-08 #48: Cancel on a video that is building and queued again stops both; a project import's
    left-out video entry shifts no later video's place; a 3D model saved from a builder's preview gets its own copy,
    and an add refused because its model or variant is gone leaves no uploaded .glb behind."""
    big = make_video(ctx["data"].parent / "rv48-long.mp4", 1080, 1920, secs=20)
    a = new_reel("cinematic-nature", "RV48 build", ("a",))
    import_and_wait(a, 0, big)
    try:
        ok(f"/api/reels/{a['id']}/build")
        wait(lambda: ok(f"/api/reels/{a['id']}/progress", method="GET")["state"] == "running", "building", timeout=20)
        assert ok(f"/api/reels/{a['id']}/build")["already"] is False   # in line again while it builds
        ok(f"/api/builds/{a['id']}", method="DELETE")
        wait(lambda: ok(f"/api/reels/{a['id']}/progress", method="GET")["state"] in ("cancelled", "done", "failed"), "stopped", timeout=120)
        assert ok(f"/api/reels/{a['id']}/progress", method="GET")["state"] == "cancelled" and not reel(a["id"])["final"], reel(a["id"]).get("build")
        assert all(j["video"] != a["id"] for j in ok("/api/builds", method="GET")["jobs"])
    finally:
        ok(f"/api/reels/{a['id']}", method="DELETE")
    # a project import: video 2 of the document stays video 2 when video 1 is left out
    doc = {"format": "pixel-studios-project", "version": 1, "project": {"name": "RV48 import", "site": "kling"},
           "videos": ["not a video", {"scenes": [{"narration": "Do"}]}]}
    c = ok("/api/projects/import", {"doc": doc})
    assert "videos[0]" in {x["id"] for x in c["issues"]}, c["issues"]
    pa = ok("/api/projects/import", {"doc": doc, "apply": True})
    pid = pa["project"]["id"]
    made = [r for r in state()["reels"] if r["project"] == pid]
    assert [r["title"] for r in made] == ["Video 2"], [r["title"] for r in made]
    for r in made:
        ok(f"/api/reels/{r['id']}", method="DELETE")
    ok(f"/api/projects/{pid}", method="DELETE")
    # 3D: a preview's copy, and nothing left by a refused add
    glb = make_test_glb(ctx)
    if not glb:
        return
    pv = ctx["data"] / "media" / "images" / "models" / "previews"
    pv.mkdir(parents=True, exist_ok=True)
    shutil.copy(glb, pv / "rv48preview.glb")
    png = "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg=="
    im = ok("/api/3d-player/models", {"name": "RV48 from preview", "file": "media/images/models/previews/rv48preview.glb", "poster": png})
    assert not im["model"].startswith("media/images/models/previews/") and (ctx["data"] / im["model"]).is_file(), im["model"]
    ok(f"/api/images/{im['id']}", method="DELETE")
    # a model or variant that's gone: its upload can't be used, so it goes; a fixable refusal (no name, a bad poster)
    # keeps it, so the same upload can be sent again
    up = ok_raw("/api/3d-player/upload?name=RV48", glb)
    st_, d = call("POST", "/api/3d-player/models", {"name": "RV48 none", "poster": png, "id": "no-such-image", "file": up["file"]})
    assert st_ == 404 and not (ctx["data"] / up["file"]).exists(), (st_, d)
    up = ok_raw("/api/3d-player/upload?name=RV48", glb)
    assert call("POST", "/api/3d-player/models", {"name": "", "poster": png, "file": up["file"]})[0] == 400 and (ctx["data"] / up["file"]).exists()
    im = ok("/api/3d-player/models", {"name": "RV48 again", "poster": png, "file": up["file"]})
    up2 = ok_raw("/api/3d-player/upload?name=RV48", glb)
    st_, d = call("POST", "/api/3d-player/models", {"id": im["id"], "variant": "v-nope", "name": "X", "poster": png, "file": up2["file"]})
    assert st_ == 404 and not (ctx["data"] / up2["file"]).exists() and (ctx["data"] / im["model"]).exists(), (st_, d)


def t_rv49(ctx):
    """Code review 2026-12-08 #49: a still is taken only of the editor's own stills (a path anywhere else is refused),
    and an export that leaves out a piece whose file is gone says so."""
    if not _addon("film-editor"):
        return
    tmp = ctx["data"].parent
    p, r = _fe_reel(ctx, "rv49", 1)
    try:
        outside = _png(tmp / "rv49-outside.png", "green", "64x64")
        for bad in (str(outside), "../../../../rv49-outside.png", "fr-zzzz.png"):
            st_, d = call("POST", "/api/film-editor/frame", {"reel": r["id"], "src": {"frame": bad}, "t": 0})
            assert st_ == 404, (bad, st_, d)
        st_, m = call("POST", f"/api/film-editor/media?reel={r['id']}", raw=_png(tmp / "rv49.png", "red", "400x400").read_bytes(), headers={"X-Filename": "rv49.png"})
        assert st_ == 200, m
        d = ok(f"/api/film-editor/reel/{r['id']}", method="GET")
        doc = d["doc"]
        doc["media"] = (doc.get("media") or []) + [m["media"]]
        top = next(t["id"] for t in doc["tracks"] if t["kind"] == "video" and not any(x["track"] == t["id"] for x in doc["items"]))
        doc["items"].append({"id": "it-rv49", "track": top, "src": {"media": m["media"]["id"]}, "name": "RV49 gone", "at": 0.0, "in": 0.0, "len": 1.0, "speed": 1, "volume": 0, "fade_in": 0, "fade_out": 0})
        ok(f"/api/film-editor/reel/{r['id']}", {"doc": doc})
        e = ok(f"/api/film-editor/reel/{r['id']}/export", {})
        assert "warning" not in e, e.get("warning")
        gone = [f for f in ctx["data"].rglob(m["media"]["file"])]
        assert len(gone) == 1, gone
        gone[0].unlink()
        e = ok(f"/api/film-editor/reel/{r['id']}/export", {})
        assert "RV49 gone" in e.get("warning", "") and "1 piece" in e["warning"], e.get("warning")
    finally:
        ok(f"/api/reels/{r['id']}", method="DELETE")
        ok(f"/api/projects/{p['id']}", method="DELETE")


def t_rv51(ctx):
    """(code review 2026-12-08 #51) A name cut to length never ends half-way through an emoji: an idea's bin name."""
    a = ok("/api/ideas", {"title": "x" * 79 + "\U0001F406 tail", "text": "words"})
    ok(f"/api/ideas/{a['id']}", method="DELETE")
    item = next(x for x in ok("/api/bin", method="GET")["items"] if x["meta"].get("id") == a["id"])
    assert item["name"] == "x" * 79 + "\u2026", ascii(item["name"])


def _bin_named(label_part):
    return next((x for x in ok("/api/bin", method="GET")["items"] if label_part in x["name"]), None)


def t_rv_more(ctx):
    """Code review 2026-12-08: the fixes first checked only by reading. #7: a watermark's replaced picture, the film
    editor's Start over and a remade 3D model go to Recently deleted and come back from there; #13: one export at a
    time per video, and opening the editor meanwhile leaves the export's progress alone."""
    import threading
    tmp = ctx["data"].parent
    if _addon("watermarks"):
        wm = ok("/api/watermarks", {"name": "RVM mark", "kind": "picture"})
        pics = []
        for c in ("red", "blue"):
            st_, d = call("POST", f"/api/watermarks/{wm['id']}/image", raw=_png(tmp / f"rvm-{c}.png", c, "120x60").read_bytes(), headers={"X-Filename": "m.png"})
            assert st_ == 200, d
            pics.append(d["image"])
        assert not (ctx["data"] / pics[0]).exists() and (ctx["data"] / pics[1]).exists()
        it = _bin_named("Earlier picture of the watermark “RVM mark”")
        assert it, [x["name"] for x in ok("/api/bin", method="GET")["items"]][:8]
        ok("/api/bin/restore", {"ids": [it["id"]]})
        assert (ctx["data"] / pics[0]).exists(), pics[0]
        ok(f"/api/watermarks/{wm['id']}", method="DELETE")
    if _addon("film-editor"):
        p, r = _fe_reel(ctx, "rvm", 2)
        try:
            d = ok(f"/api/film-editor/reel/{r['id']}", method="GET")
            doc = d["doc"]; doc["name"] = "RVM edit kept"
            ok(f"/api/film-editor/reel/{r['id']}", {"doc": doc})
            ok(f"/api/film-editor/reel/{r['id']}", method="DELETE")   # ↺ Start over
            assert ok(f"/api/film-editor/reel/{r['id']}", method="GET")["doc"].get("name") != "RVM edit kept"
            it = _bin_named("Post production edit of “TEST rvm v”")
            assert it, [x["name"] for x in ok("/api/bin", method="GET")["items"]][:8]
            ok("/api/bin/restore", {"ids": [it["id"]]})
            assert ok(f"/api/film-editor/reel/{r['id']}", method="GET")["doc"].get("name") == "RVM edit kept"
            # #13: a second export (or a save) while one runs is refused; opening the editor leaves its progress
            got = {}
            th = threading.Thread(target=lambda: got.update(first=call("POST", f"/api/film-editor/reel/{r['id']}/export", {})))
            th.start()
            key = urllib.parse.quote(f"reel:{r['id']}")
            wait(lambda: ok(f"/api/film-editor/progress/{key}", method="GET").get("state", "idle") != "idle" or not th.is_alive(), "export under way", 60)
            assert th.is_alive(), ("the export ended before it could be checked", got)
            st2, d2 = call("POST", f"/api/film-editor/reel/{r['id']}/export", {})
            st3, d3 = call("POST", f"/api/film-editor/reel/{r['id']}/save", {"name": "RVM save"})
            ok(f"/api/film-editor/reel/{r['id']}", method="GET")
            still = ok(f"/api/film-editor/progress/{key}", method="GET").get("state", "idle")
            th.join(180)
            assert st2 == 409 and st3 == 409, (st2, d2, st3, d3)
            assert still != "idle" or got["first"][0] == 200, still
            assert got["first"][0] == 200, got["first"]
        finally:
            ok(f"/api/reels/{r['id']}", method="DELETE")
            ok(f"/api/projects/{p['id']}", method="DELETE")
    glb = make_test_glb(ctx)
    if glb and _addon("3d-player"):
        png = "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg=="
        up = ok_raw("/api/3d-player/upload?name=RVM", glb)
        im = ok("/api/3d-player/models", {"name": "RVM model", "file": up["file"], "poster": png})
        up2 = ok_raw("/api/3d-player/upload?name=RVM2", glb)
        im2 = ok("/api/3d-player/models", {"id": im["id"], "name": "RVM model", "file": up2["file"], "poster": png})
        assert im2["model"] == up2["file"] and not (ctx["data"] / up["file"]).exists() and not (ctx["data"] / im["url"]).exists()
        it = _bin_named("Earlier 3D model of “RVM model”")
        assert it and len(it["files"]) == 2, it
        ok(f"/api/images/{im['id']}", method="DELETE")


def t_rv_intro(ctx):
    """Code review 2026-12-08 #43: the welcome page's clips have their controls, and with reduced motion asked for they
    don't loop or load ahead (and aren't started: the page's script skips play() then)."""
    if not Path(CHROME).exists():
        skip("the welcome page check (Google Chrome isn't installed)")
        return
    def dom(*flags):
        prof = Path(tempfile.mkdtemp(prefix="pixelstudios-chrome-"))
        try:
            r = subprocess.run([CHROME, "--headless=new", "--disable-gpu", "--no-first-run", "--no-default-browser-check", *flags, f"--user-data-dir={prof}",
                                "--virtual-time-budget=3000", "--dump-dom", f"http://127.0.0.1:{PORT}/intro.html"], capture_output=True, text=True, timeout=60)
        finally:
            shutil.rmtree(prof, ignore_errors=True)
        return re.findall(r"<video[^>]*>", r.stdout)
    still, moving = dom("--force-prefers-reduced-motion"), dom()
    assert len(still) == len(moving) == 3, (still, moving)
    assert all(" controls" in v and " loop" not in v and 'preload="metadata"' in v and "autoplay" not in v for v in still), still
    assert all(" controls" in v and " loop" in v for v in moving), moving


def t_rv_previews(ctx):
    """Code review 2026-12-08 #48: 3D builder previews not asked for in a day go when the studio starts; newer ones stay."""
    if not _addon("3d-characters"):
        return
    port = 8788
    assert call_on(port, "GET", "/api/state")[0] == 0, f"port {port} is busy"
    data = Path(ctx["data"]).parent / "previews-data"
    pv = data / "media" / "images" / "models" / "previews"
    pv.mkdir(parents=True)
    (pv / "old.glb").write_bytes(b"glTF old"); (pv / "new.glb").write_bytes(b"glTF new")
    two_days = time.time() - 2 * 86400
    os.utime(pv / "old.glb", (two_days, two_days))
    env = {**os.environ, "PIXEL_STUDIOS_DATA": str(data), "PIXEL_STUDIOS_PORT": str(port), "PIXEL_STUDIOS_SETTINGS": str(Path(ctx["data"]).parent / "settings.txt")}
    log = open(data.parent / "previews-server.log", "a")
    proc = subprocess.Popen(SERVERS["java"], cwd=ROOT, env=env, stdout=log, stderr=subprocess.STDOUT, start_new_session=True)
    try:
        wait(lambda: call_on(port, "GET", "/api/state")[0] == 200 or proc.poll() is not None, "previews server start", 120)
        assert not (pv / "old.glb").exists() and (pv / "new.glb").exists(), sorted(x.name for x in pv.iterdir())
    finally:
        os.killpg(proc.pid, signal.SIGTERM)
        proc.wait(15)
        log.close()


GROUPS.update({"rv28": t_rv28, "rv29": t_rv29, "rv30": t_rv30, "rv31": t_rv31, "rv32": t_rv32, "rv44": t_rv44, "rv47": t_rv47, "rv48": t_rv48, "rv49": t_rv49, "rv50": t_rv50, "rv50_start": t_rv50_start, "rv51": t_rv51, "rv_more": t_rv_more, "rv_previews": t_rv_previews, "rv_intro": t_rv_intro})   # (defined after GROUPS; run last)


def t_test_map(ctx):
    """The test map (tests/test-map.json, which --changed picks groups from) names every group and covers every file."""
    if os.environ.get("PIXEL_STUDIOS_TEST_TRACE"):
        return   # the map is being rebuilt right now
    import testmap
    problems = testmap.check(testmap.load_map(), list(GROUPS))
    assert not problems, "the test map is out of date (rebuild it with tests/make_test_map.py):\n  " + "\n  ".join(problems[:20])
    # the saved trace (2026-12-10): a rebuild re-runs only stale groups and merges them into the saved lines
    raw = "a\tX.java\t5\t1\na\tX.java\t6\t1\n_s\tX.java\t9\t1\n_s\tY.java\t3\t1\nb\tY.java\t3,4\t1\n"
    old = testmap.read_trace(raw)
    assert old == {("a", "X.java"): {5, 6}, ("_s", "X.java"): {9}, ("_s", "Y.java"): {3}, ("b", "Y.java"): {3, 4}}, old
    stamp = {"groups": {"a": "h1", "b": "h2"}, "java": {"X.java": "x1", "Y.java": "y1"}}
    assert testmap.stale_groups(old, stamp, ["a", "b"], {"a": "h1", "b": "h2"}, {"X.java": "x1", "Y.java": "y1"}) == ([], set())
    assert testmap.stale_groups(old, stamp, ["a", "b"], {"a": "h1", "b": "h2"}, {"X.java": "x2", "Y.java": "y1"}) == (["a"], {"X.java"})   # a ran X
    assert testmap.stale_groups(old, stamp, ["a", "b", "c"], {"a": "hX", "b": "h2", "c": "h3"}, {"X.java": "x1", "Y.java": "y1"})[0] == ["a", "c"]   # changed test code; a new group
    new = testmap.read_trace("a\tX.java\t7\t1\n_s\tX.java\t11\t1\n_s\tY.java\t99\t1\nb\tY.java\t77\t1\n")
    merged = testmap.merge_trace(old, new, {"a"}, {"X.java"}, {"a", "b"})
    assert merged == {("a", "X.java"): {7}, ("_s", "X.java"): {11}, ("_s", "Y.java"): {3}, ("b", "Y.java"): {3, 4}}, merged   # b and Y's start-up lines kept
    assert ("b", "Y.java") not in testmap.merge_trace(old, {}, set(), set(), {"a"})   # a removed group is dropped


def t_one_file(ctx):
    """Export as one file (2026-12-09): a project, or one video with its project's settings, as a backup zip; brought back
    into a project that's already here, only its missing videos are added. Sign-ins never go in."""
    import io, zipfile
    data = ctx["data"]
    p = ok("/api/projects", {"name": "One File Test", "site": "kling"})
    r1, r2 = new_reel(p["id"], "First of two", ("a fox",)), new_reel(p["id"], "Second of two", ("a hen",))
    for body in ({"videos": []}, {"videos": "x"}, {"videos": ["no-such-video"]}, {"videos": [r1["id"]], "projects": [p["id"]]},
                 {"videos": [r1["id"]], "connections": True, "passphrase": "correct horse 123"}):
        st, e = call("POST", "/api/backup/export", body)
        assert st == 400, (body, st, e)
    d = ok("/api/backup/export", {"videos": [r1["id"]], "label": "First / of two", "connections": False})
    assert d["name"].startswith("Pixel Studios – First of two ") and d["name"].endswith(".zip") and "/" not in d["name"], d
    assert d["projects"] == 1 and d["videos"] == 1 and d["connections"] == 0, d
    zipbytes = (data / d["file"]).read_bytes()
    z = zipfile.ZipFile(io.BytesIO(zipbytes))
    man, names = json.loads(z.read("backup.json")), z.namelist()
    assert man["scope"] == "videos" and man["videos"] == [r1["id"]] and man["projects"] == [p["id"]], man
    assert f"work/projects/{p['id']}.json" in names and f"work/reels/{r1['folder']}/reel.json" in names, names
    assert not any(n.startswith(f"work/reels/{r2['folder']}/") for n in names), names
    assert "connections.enc" not in names and not any(n.startswith("accounts/") or n == "youtube-client.json" for n in names)
    whole = ok("/api/backup/export", {"projects": [p["id"]], "label": "One File Test"})
    assert whole["name"].startswith("Pixel Studios – One File Test ") and whole["videos"] == 2, whole
    assert "scope" not in json.loads(zipfile.ZipFile(data / whole["file"]).read("backup.json"))
    st, ins = call("POST", "/api/backup/inspect", raw=zipbytes, headers={"X-Filename": "one.zip"})
    assert st == 200 and ins["scope"] == "videos", ins
    assert ins["projects"] == [{"id": p["id"], "name": "One File Test", "exists": True, "videos": 1, "new_videos": 0}], ins
    ok(f"/api/reels/{r1['id']}", method="DELETE")   # gone from this Mac: the file brings it back into the project still here
    st, ins = call("POST", "/api/backup/inspect", raw=zipbytes, headers={"X-Filename": "one.zip"})
    assert ins["projects"][0]["new_videos"] == 1, ins
    got = ok("/api/backup/import", {"token": ins["token"], "projects": [p["id"]]})
    assert got["added"]["projects"] == 0 and got["added"]["videos"] == 1, got
    back = [x for x in state()["reels"] if x["id"] == r1["id"]]
    assert back and back[0]["title"] == "First of two" and back[0]["project"] == p["id"], back
    assert sum(1 for x in state()["reels"] if x["project"] == p["id"]) == 2
    ok(f"/api/reels/{r1['id']}", method="DELETE"); ok(f"/api/reels/{r2['id']}", method="DELETE"); ok(f"/api/projects/{p['id']}", method="DELETE")


def t_poses(ctx):
    """Catalog → Templates → Poses (2026-12-09): ready joint angles (built-in 2D, the 3D player's 3D, your own), picked by a
    picture (moves.pose, of its own type) or a template's character (pose); in use, not deleted; deleted into Recently deleted."""
    got = ok("/api/poses", method="GET")["poses"]
    ids = {q["id"]: q for q in got}
    for k in ("pose-sit", "pose-run", "pose-point", "pose-pray", "pose-fight"):
        assert ids[k]["type"] == "rigged-2d" and ids[k]["builtin"] and ids[k]["joints"], ids.get(k)
    assert ids["p3d-pray"]["type"] == "3d" and any(j["part"] == "forearm-l" and "twist" in j for j in ids["p3d-pray"]["joints"]), ids.get("p3d-pray")
    assert [q["id"] for q in state()["poses"]] == [q["id"] for q in got]
    for bad in ({"name": "TEST pose", "joints": [{"part": "arm-l", "swing": 10}]},   # swing is 3D only
                {"name": "TEST pose", "joints": [{"part": "Arm L", "deg": 10}]}, {"name": "TEST pose", "joints": []},
                {"name": "TEST pose", "joints": [{"part": "arm-l", "deg": 10}, {"part": "arm-l", "deg": 5}]},
                {"name": "TEST pose", "joints": [{"part": "arm-l", "deg": 400}]}, {"name": "TEST pose", "joints": [{"part": "whole", "y": 101}]},
                {"name": "TEST pose", "joints": [{"part": "arm-l", "bend": 3}]}, {"name": "sit", "joints": [{"part": "arm-l", "deg": 3}]},
                {"name": "TEST pose", "type": "4d", "joints": [{"part": "arm-l", "deg": 3}]}, {"name": "", "joints": [{"part": "arm-l", "deg": 3}]},
                {"id": "pose-sit", "name": "Mine now"}, {"name": "TEST pose", "joints": [{"part": "arm-l"}], "steps": []}):
        st_, e = call("POST", "/api/poses", bad)
        assert st_ == 400, (bad, st_, e)
    mine = ok("/api/poses", {"name": "TEST salute", "tags": ["Gesture"], "joints": [{"part": "arm-r", "deg": -120}, {"part": "forearm-r", "deg": 70}, {"part": "whole", "y": 2}]})
    assert mine["id"].startswith("ps-") and mine["type"] == "rigged-2d" and not mine["builtin"] and mine["tags"] == ["gesture"], mine
    assert call("POST", "/api/poses", {"id": mine["id"], "type": "3d"})[0] == 400
    ed = ok("/api/poses", {"id": mine["id"], "description": "A hand to the brow."})
    assert ed["description"] == "A hand to the brow." and ed["joints"] == mine["joints"], ed
    dup = ok("/api/poses", {"from": "pose-run"})
    assert dup["name"] == "Run (mine)" and dup["joints"] == ids["pose-run"]["joints"], dup
    three = ok("/api/poses", {"name": "TEST lean 3D", "type": "3d", "joints": [{"part": "spine", "swing": 20, "twist": -10}, {"part": "body", "deg": 30}]})
    # a picture picks one of its own type; a template's character takes one too
    rigged = ok("/api/images/code", {"name": "TEST pose rigged", "svg": RIGGED, "tags": ["thing"]})
    plain = ok("/api/images/code", {"name": "TEST pose plain", "svg": RIGGED.replace("ps-", "q-"), "tags": ["thing"]})
    d = ok(f"/api/images/{rigged['id']}", {"moves": {"pose": mine["id"], "custom": [{"movement": "m-head-bob"}]}})
    assert d["moves"]["pose"] == mine["id"], d.get("moves")
    d = ok(f"/api/images/{rigged['id']}", {"moves": {"pose": "pose-pray"}})   # a pose alone is kept
    assert d["moves"] == {"pose": "pose-pray"} and next(i for i in state()["images"] if i["id"] == rigged["id"])["moves"] == {"pose": "pose-pray"}, d.get("moves")
    d = ok(f"/api/images/{rigged['id']}", {"moves": {"pose": mine["id"], "custom": [{"movement": "m-head-bob"}]}})
    for img, pose, why in ((rigged, three["id"], "3D objects"), (rigged, "no-such-pose", "no pose"), (plain, "pose-sit", "isn't rigged"), (rigged, 3, "pose is the id")):
        st_, e = call("POST", f"/api/images/{img['id']}", {"moves": {"pose": pose}})
        assert st_ == 400 and why in e["error"], (img["name"], pose, st_, e)
    t = ok("/api/templates", {"name": "TEST posed", "from": "story-card"})
    assert call("POST", "/api/templates", {"id": t["id"], "cast": {"characters": [{"pose": "no-such-pose"}]}})[0] == 400
    t2 = ok("/api/templates", {"id": t["id"], "cast": {"characters": [{"pose": dup["id"], "moves": ["m-head-bob"]}]}})
    assert t2["cast"]["characters"][0]["pose"] == dup["id"], t2.get("cast")
    # in use: not deleted; built in: never
    for pid, why in ((mine["id"], "TEST pose rigged"), (dup["id"], "TEST posed"), ("pose-sit", "Built-in")):
        st_, e = call("DELETE", f"/api/poses/{pid}")
        assert st_ == 400 and why in e["error"], (pid, st_, e)
    ok(f"/api/images/{rigged['id']}", {"moves": None})
    ok("/api/templates", {"id": t["id"], "cast": {"characters": [{}]}})
    ok(f"/api/poses/{mine['id']}", method="DELETE")
    assert mine["id"] not in {q["id"] for q in state()["poses"]}
    item = next(x for x in ok("/api/bin", method="GET")["items"] if x["kind"] == "pose" and x["meta"].get("id") == mine["id"])
    ok("/api/bin/restore", {"ids": [item["id"]]})
    back = {q["id"]: q for q in state()["poses"]}
    assert back[mine["id"]]["name"] == "TEST salute", back.get(mine["id"])
    for pid in (mine["id"], dup["id"], three["id"]):
        ok(f"/api/poses/{pid}", method="DELETE")
    for img in (rigged, plain):
        ok(f"/api/images/{img['id']}?force=1", method="DELETE")


def t_cover_maker(ctx):
    """The cover maker add-on (2026-12-09): cover templates (built in, yours, into Recently deleted and back), its page files
    served, the button in a video's YouTube thumbnail panel, and a cover saved through the thumbnail route as an undoable step."""
    tp = ok("/api/cover-maker/templates", method="GET")["templates"]
    ids = {t["id"]: t for t in tp}
    assert {"cv-big-title", "cv-hero", "cv-face-off", "cv-band", "cv-trio"} <= set(ids) and all(ids[k]["builtin"] for k in ("cv-big-title", "cv-hero", "cv-face-off", "cv-band", "cv-trio")), list(ids)
    lay = json.loads(json.dumps(ids["cv-hero"]["layout"]))
    for bad in ({"name": "TEST cover", "layout": {**lay, "bg": "sky"}}, {"name": "TEST cover", "layout": {**lay, "dim": 90}},
                {"name": "TEST cover", "layout": {**lay, "chars": [{"x": 1, "y": 2, "h": 50}] * 4}},
                {"name": "TEST cover", "layout": {**lay, "title": {**lay["title"], "color": "red"}}},
                {"name": "TEST cover", "layout": {**lay, "title": {**lay["title"], "size": 50}}},
                {"name": "TEST cover", "layout": {**lay, "chars": [{"x": 1, "y": 2, "h": 50, "turn": 3}]}},
                {"name": "Big title", "layout": lay}, {"name": "", "layout": lay}, {"id": "cv-hero", "name": "Mine"}, {"name": "TEST cover", "layout": lay, "x": 1}):
        st_, e = call("POST", "/api/cover-maker/templates", bad)
        assert st_ == 400, (bad, st_, e)
    # (2026-12-09, Ayan: "allow specifying a rotation angle") a character place may be turned: rot, -180 to 180 degrees
    c0 = lay["chars"][0]
    for badrot in (181, -181, "30", True):
        st_, e = call("POST", "/api/cover-maker/templates", {"name": "TEST rot", "layout": {**lay, "chars": [{**c0, "rot": badrot}]}})
        assert st_ == 400 and "rot" in e["error"], (badrot, st_, e)
    turned = ok("/api/cover-maker/templates", {"name": "TEST rot", "layout": {**lay, "chars": [{**c0, "rot": -25}] + lay["chars"][1:]}})
    assert turned["layout"]["chars"][0]["rot"] == -25, turned
    ok(f"/api/cover-maker/templates/{turned['id']}", method="DELETE")
    mine = ok("/api/cover-maker/templates", {"name": "TEST cover", "layout": {**lay, "dim": 55}})
    assert mine["id"].startswith("cv-") and mine["layout"]["dim"] == 55 and not mine["builtin"], mine
    dup = ok("/api/cover-maker/templates", {"from": "cv-face-off"})
    assert dup["name"] == "Face-off (mine)" and dup["layout"] == ids["cv-face-off"]["layout"], dup
    assert (ctx["data"] / "cover-maker" / "templates" / f"{mine['id']}.json").is_file()
    assert call("DELETE", "/api/cover-maker/templates/cv-hero")[0] == 400
    ok(f"/api/cover-maker/templates/{mine['id']}", method="DELETE")
    assert mine["id"] not in {t["id"] for t in ok("/api/cover-maker/templates", method="GET")["templates"]}
    item = next(x for x in ok("/api/bin", method="GET")["items"] if x["kind"] == "cover-template" and x["meta"].get("id") == mine["id"])
    ok("/api/bin/restore", {"ids": [item["id"]]})
    assert mine["id"] in {t["id"] for t in ok("/api/cover-maker/templates", method="GET")["templates"]}
    for t in (mine, dup):
        ok(f"/api/cover-maker/templates/{t['id']}", method="DELETE")
    # its page part is served and loaded; the studio's thumbnail panel opens it (or says who to ask)
    st_, js = call("GET", "/addons/cover-maker/page/cover-maker.js")
    assert st_ == 200 and 'ADDONS["cover-maker"]' in (js if isinstance(js, str) else js.decode()), st_
    assert any(a["id"] == "cover-maker" for a in state()["addons"])
    app = page_source()
    assert 'id="th-cover"' in app and 'needAddOn("cover-maker")?.open(r)' in app and '"cover-maker": { name: "Cover maker"' in app
    cmjs = (ROOT / "user-additional-features" / "cover maker" / "page" / "cover-maker.js").read_text()   # (2026-12-09, "allow both") the second way: a still of a scene, drawn by sceneDoc
    for part in ("const segBar =", 'data-pane="tpl"', 'data-pane="chars"', 'data-pane="title"', 'data-pane="bg"', "styleTitle(st.layout)", "restyle(root, st.layout)"):   # (2026-12-09) the pop-ups in tabs and cards
        assert part in cmjs, part
    assert ".cvm-card" in (ROOT / "user-additional-features" / "cover maker" / "page" / "cover-maker.css").read_text()
    for part in ('class="cvm-who"', "const rotField =", "slot.rot", "wireRot(root", "ed.onPick"):   # (2026-12-09) one character's form at a time, and a turn angle
        assert part in cmjs, part
    assert 'data-way="scene"' in cmjs and "async function sceneStill(" in cmjs and "sceneDoc(parts.slots" in cmjs and "subtitles: false" in cmjs and 'class="cvm-fit"' in cmjs, "scene way"
    # a cover saved as the thumbnail: the second one says which it replaced (undo brings that back)
    p = ok("/api/projects", {"name": "Cover Test", "site": "kling"})
    r = new_reel(p["id"], "A cover for this", ("a fox",))
    png = base64.b64decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg==")
    st_, a = call("POST", f"/api/reels/{r['id']}/thumbnail/upload", raw=png, headers={"X-Filename": "cover.png"})
    assert st_ == 200 and not a.get("thumb_was"), (st_, a)
    st_, b = call("POST", f"/api/reels/{r['id']}/thumbnail/upload", raw=png, headers={"X-Filename": "cover.png"})
    assert st_ == 200 and b.get("thumb_was"), (st_, b)
    ok(f"/api/reels/{r['id']}", method="DELETE"); ok(f"/api/projects/{p['id']}", method="DELETE")


def t_cover_field(ctx):
    """(2026-12-09, Ayan: cover sizes, drag and drop, "make sure these settings are also present in import/export/duplicate…",
    a Thumbnails tab, a character's variant and pose) Cover templates with a size, a background box and posed characters; a
    video's cover design (its cover field) checked, kept, exported with names and scene numbers, and brought back on import
    (a copy of the video included); wrong ones refused or left out with a note; the Thumbnails tab and the page's parts."""
    pose2 = next(q for q in ok("/api/poses", method="GET")["poses"] if q.get("type", "rigged-2d") == "rigged-2d")
    lay = ok("/api/cover-maker/templates", method="GET")["templates"]
    lay = json.loads(json.dumps(next(t for t in lay if t["id"] == "cv-face-off")["layout"]))
    tall = {**lay, "bgbox": {"x": -10, "y": 0, "w": 120, "h": 100}, "chars": [{**lay["chars"][0], "pose": pose2["id"]}, lay["chars"][1]]}
    mine = ok("/api/cover-maker/templates", {"name": "TEST tall cover", "size": {"w": 1080, "h": 1920}, "layout": tall})
    assert mine["size"] == {"w": 1080, "h": 1920} and mine["layout"]["chars"][0]["pose"] == pose2["id"] and mine["layout"]["bgbox"]["w"] == 120, mine
    for bad, why in (({"size": {"w": 100, "h": 720}}, "width"), ({"size": {"w": 1280.5, "h": 720}}, "whole number"), ({"size": {"w": 1280, "h": 720, "x": 1}}, "size has"),
                     ({"layout": {**lay, "chars": [{**lay["chars"][0], "pic": "img-1"}]}}, "template keeps no picture"),
                     ({"layout": {**lay, "chars": [{**lay["chars"][0], "pose": "no-such-pose"}]}}, "no pose"),
                     ({"layout": {**lay, "bgbox": {"x": 0, "y": 0, "w": 5, "h": 100}}}, "background's w"), ({"layout": {**lay, "fit": "zoom"}}, "fit is")):
        st_, e = call("POST", "/api/cover-maker/templates", {"name": "TEST bad cover", "layout": lay, **bad})
        assert st_ == 400 and why in e["error"], (bad, st_, e)
    dup = ok("/api/cover-maker/templates", {"from": mine["id"], "name": "TEST tall copy"})
    assert dup["size"] == mine["size"] and dup["layout"] == mine["layout"], dup
    # a video's cover design: checked, kept, null takes it off
    p = ok("/api/projects", {"name": "Cover Field Test", "site": "kling"})
    r = new_reel(p["id"], "The fox and the lantern", ("a fox", "the woods"))
    rid = r["id"]
    fox = ok(f"/api/reels/{rid}/images", {"kind": "character", "name": "Fox"})
    clips = reel(rid)["clips"]
    cover = {"way": "scene", "template": "cv-face-off", "size": {"w": 1080, "h": 1350, "preset": "ig-portrait"},
             "layout": {**lay, "chars": [{**lay["chars"][0], "pic": fox["id"], "pose": pose2["id"]}, lay["chars"][1]]},
             "title": "Lantern night", "frame": 2.5, "scene": {"clip": clips[1]["id"], "at": 1.2, "fit": "whole"}}
    for bad, why in (({**cover, "way": "film"}, "cover.way"), ({**cover, "colour": 1}, "unknown part 'colour'"), ({**cover, "size": {"w": 9000, "h": 720}}, "cover.size"),
                     ({**cover, "scene": {"clip": clips[0]["id"], "at": 900}}, "cover.scene.at"), ({**cover, "title": "x" * 121}, "cover.title"),
                     ({**cover, "layout": {**cover["layout"], "dim": 99}}, "cover.layout"), ({**cover, "frame": -1}, "cover.frame"),
                     ({k: v for k, v in cover.items() if k != "scene"}, "which scene")):
        st_, e = call("POST", f"/api/reels/{rid}", {"cover": bad})
        assert st_ == 400 and why in e["error"], (why, st_, e)
    assert "cover" not in reel(rid)
    ok(f"/api/reels/{rid}", {"cover": cover})
    assert reel(rid)["cover"] == cover, reel(rid).get("cover")
    # more covers of the same video: named, at most 10, kept, exported and read back
    short = {k: v for k, v in cover.items() if k not in ("scene", "template")}
    short = {**short, "way": "layout", "size": {"w": 1080, "h": 1920, "preset": "yt-shorts"}, "name": "Shorts"}
    for bad, why in (([{**short, "name": ""}], "needs a name"), ([short] * 11, "at most 10"), ([{**short, "way": "film"}], "covers[1]"), ("x", "list")):
        st_, e = call("POST", f"/api/reels/{rid}", {"covers": bad})
        assert st_ == 400 and why in e["error"], (why, st_, e)
    ok(f"/api/reels/{rid}", {"covers": [short]})
    assert reel(rid)["covers"] == [short], reel(rid).get("covers")
    # exported with the picture's name and the scene's number; read back into a copy of the video (Another video's way)
    doc = ok(f"/api/reels/{rid}/export", method="GET")
    assert doc["cover"]["layout"]["chars"][0]["pic"] == "Fox" and doc["cover"]["scene"]["clip"] == 2 and doc["cover"]["size"]["preset"] == "ig-portrait", doc["cover"]
    copy = json.loads(json.dumps(doc))
    for x in copy.get("scenes") or []: x.pop("id", None)
    chk = ok("/api/reels/import", {"doc": copy, "project_id": p["id"], "apply": False})
    assert not [i for i in chk.get("issues", []) if i.get("where") == "cover"], chk.get("issues")
    made = ok("/api/reels/import", {"doc": copy, "project_id": p["id"], "apply": True})
    nid = made.get("id") or made.get("reel", {}).get("id")
    got = reel(nid)
    fox2 = next(x for x in got["images"] if x["name"] == "Fox")
    assert got["covers"][0]["name"] == "Shorts" and got["covers"][0]["layout"]["chars"][0]["pic"] == fox2["id"], got.get("covers")
    assert got["cover"]["layout"]["chars"][0]["pic"] == fox2["id"] and got["cover"]["scene"]["clip"] == got["clips"][1]["id"] and got["cover"]["title"] == "Lantern night", got.get("cover")
    # a document's wrong cover: a note, the video keeps what it had
    bad = {**doc, "cover": {**doc["cover"], "way": "film"}}
    res = ok(f"/api/reels/{rid}/import", {"doc": bad, "apply": True})
    assert any(i.get("where") == "cover" and "cover.way" in i.get("problem", "") for i in res.get("issues", [])), res.get("issues")
    assert reel(rid)["cover"] == cover
    gone = {**doc, "cover": {**doc["cover"], "layout": {**doc["cover"]["layout"], "chars": [{**doc["cover"]["layout"]["chars"][0], "pic": "Nobody"}]}}}
    res = ok(f"/api/reels/{rid}/import", {"doc": gone, "apply": True})
    assert any(i.get("where") == "cover" and "Nobody" in i.get("problem", "") for i in res.get("issues", [])) and "pic" not in reel(rid)["cover"]["layout"]["chars"][0], res.get("issues")
    ok(f"/api/reels/{rid}", {"cover": None, "covers": None})
    assert "cover" not in reel(rid) and "covers" not in reel(rid)
    # the format and the agents' docs say what it is
    fmt = json.loads((ROOT / "static" / "video-format.json").read_text())
    assert "cover" in fmt["properties"] and "ig-portrait" in fmt["properties"]["cover"]["description"]
    agents = ROOT / "user-additional-features" / "agent autopilot" / "agents"
    assert "cover" in (agents / "video-json.md").read_text() and "cover?" in (agents / "api.md").read_text()
    # Branding → Thumbnails: the tab, its icon, ADDON_ASK without the add-on; the page's sizes, drag, variant and pose
    app = page_source()
    assert '["thumbnails", "Thumbnails", "thumbnails"' in app and "function renderThumbnails()" in app and "ADDON_ASK" in app.split("function renderThumbnails()")[1][:900]
    assert (ROOT / "static" / "icons" / "thumbnails.svg").is_file()
    cmjs = (ROOT / "user-additional-features" / "cover maker" / "page" / "cover-maker.js").read_text()
    for part in ('"yt-shorts", "YouTube Shorts / Reels cover", 1080, 1920', '"ig-post", "Instagram post", 1080, 1080', '"ig-portrait", "Instagram portrait", 1080, 1350',
                 '"fb-link", "Facebook / X link", 1200, 630', '"pin", "Pinterest pin", 1000, 1500', "function wireDrag(", "class=\"cvm-var\"", "class=\"cvm-pose\"",
                 "async function posed2d(", "async function posed3d(", "async function thumbs(", "body.cover = d", "cvm-cover-add"):
        assert part in cmjs, part
    for x in (mine, dup):
        ok(f"/api/cover-maker/templates/{x['id']}", method="DELETE")
    for x in (rid, nid):
        ok(f"/api/reels/{x}", method="DELETE")
    ok(f"/api/projects/{p['id']}", method="DELETE")
    # the drawing desk's character sheet (Happy, Sad, Angry as the face's own parts; only the Side view a variant): its button, the wiring and the pieces
    desk = (ROOT / "user-additional-features" / "drawing desk" / "page" / "drawing-desk.js").read_text()
    for part in ("dk-sheet", "async function characterSheet(", "function setFace(", "function sideView(", '["Happy"', '["Sad"', '["Angry"', 'SHEET_VIEW = ["Side view"'):
        assert part in desk, part
    assert "wireDeskPanel(pane, x, (msg) => again(msg))" in app


def t_turn_axis(ctx):
    """A whole character turning about an axis (2026-12-09, Ayan: "rotate a charater slowly around some axis", then
    "Coin turn for 2D too"): axis round / forward / sideways on a spin or keys step of the whole or body, once (a spin turns
    round one time), hold (keys stay at their last key); a drawn movement or picture can't tip forward."""
    k2 = [{"at": 0}, {"at": 1, "deg": 90}]
    good = ok("/api/movements", {"name": "TEST slow turn", "type": "rigged-2d", "steps": [
        {"part": "whole", "kind": "keys", "axis": "round", "hold": True, "duration": 6, "keys": k2},
        {"part": "whole", "kind": "spin", "axis": "sideways", "once": True}]})
    assert good["steps"][0]["axis"] == "round" and good["steps"][0]["hold"] is True and good["steps"][1]["once"] is True, good["steps"]
    three = ok("/api/movements", {"name": "TEST tip 3D", "type": "3d", "steps": [
        {"part": "body", "kind": "keys", "axis": "forward", "keys": [{"at": 0}, {"at": 1, "deg": 20, "twist": 10}]},
        {"part": "body", "kind": "spin", "axis": "round", "once": True, "speed": 0.5}]})
    assert three["steps"][0]["axis"] == "forward", three["steps"]
    for bad, why in (({"part": "whole", "kind": "keys", "axis": "upside", "keys": k2}, "axis is one of"),
                     ({"part": "head", "kind": "keys", "axis": "round", "keys": k2}, "whole character"),
                     ({"part": "whole", "kind": "swing", "axis": "round"}, "spin or keys"),
                     ({"part": "whole", "kind": "keys", "once": True, "keys": k2}, "spin step"),
                     ({"part": "whole", "kind": "spin", "hold": True}, "keys step"),
                     ({"part": "whole", "kind": "spin", "once": "yes"}, "spin step"),
                     ({"part": "whole", "kind": "keys", "axis": "forward", "keys": k2}, "can't tip forward")):
        st_, e = call("POST", "/api/movements", {"name": "TEST bad turn", "type": "rigged-2d", "steps": [bad]})
        assert st_ == 400 and why in e["error"], (bad, st_, e)
    # a drawn picture's own way of a movement: forward refused, round kept
    rigged = ok("/api/images/code", {"name": "TEST turn rigged", "svg": RIGGED, "tags": ["thing"]})
    st_, e = call("POST", f"/api/images/{rigged['id']}", {"moves": {"custom": [{"movement": good["id"], "steps": [{"part": "whole", "kind": "keys", "axis": "forward", "keys": k2}]}]}})
    assert st_ == 400 and "can't tip forward" in e["error"], (st_, e)
    d = ok(f"/api/images/{rigged['id']}", {"moves": {"custom": [{"movement": good["id"], "steps": [{"part": "whole", "kind": "spin", "axis": "round", "once": True}]}]}})
    assert d["moves"]["custom"][0]["steps"][0]["axis"] == "round", d.get("moves")
    # both players and the form know it
    app, p3 = page_source(), (ROOT / "user-additional-features" / "3d player" / "page" / "ps3d.js").read_text()
    assert "function coinFrames(" in app and 'class="mf-axis"' in app and "keyValAt(st.keys, u, \"deg\", st.hold)" in app, "page"
    assert 'st.axis === "sideways") roll += turnBy' in p3 and "mover.rotation.z = -roll" in p3 and "keyAt(st.keys, p, \"deg\", st.hold)" in p3, "3D player"
    ok(f"/api/images/{rigged['id']}?force=1", method="DELETE")
    for m in (good, three):
        ok(f"/api/movements/{m['id']}", method="DELETE")


GROUPS["turn_axis"] = t_turn_axis


def t_video_reviews(ctx):
    """Reviews (2026-12-09): notes pinned to a time on a video or one scene; the agent picks them (with a note in the thread),
    the owner resolves them; the owner's new comment opens a thread for the agent again; resolving covers the thread."""
    r = ok("/api/reels", {"project_id": "cinematic-nature", "title": "TEST reviews", "prompts": ["a hill", "a bird"]})
    rid, c0 = r["id"], r["clips"][0]["id"]
    base = f"/api/reels/{rid}/reviews"
    for bad in ({}, {"text": ""}, {"text": "x" * 2001}, {"text": "x", "clip": "c-nope"}, {"text": "x", "at": -1}, {"text": "x", "at": "soon"}, {"text": "x", "colour": 1}):
        st, d = call("POST", base, bad); assert st == 400, (bad, st, d)
    assert call("GET", "/api/reels/r-nope/reviews")[0] == 404
    a = ok(base, {"text": "Hand floats here", "clip": c0, "at": 12})["review"]
    b = ok(base, {"text": "Title is too small"})["review"]
    assert a["status"] == "open" and a["at"] == 12 and a["clip"] == c0 and b["clip"] == "" and b["at"] is None and not a["picked"] and not a["resolved"], (a, b)
    assert next(x for x in state()["reels"] if x["id"] == rid)["reviews"][0]["text"] == "Hand floats here"   # the page has them
    # a name (at most 60) and a version (empty = the Final video, else a saved post-production video that exists)
    for bad in ({"text": "x", "name": "n" * 61}, {"text": "x", "version": "ps-nope"}):
        st, d = call("POST", base, bad); assert st == 400, (bad, st, d)
    rv = ok(f"{base}/{a['id']}", {"name": "Hand", "version": ""})["review"]
    assert rv["name"] == "Hand" and rv["version"] == "", rv
    assert call("POST", f"{base}/{a['id']}", {"version": "ps-nope"})[0] == 400
    # the agent picks one up: a comment in the thread (its own, already picked), then picked
    rv = ok(f"{base}/{a['id']}/comments", {"text": "Moved the hand to the arm."})["review"]
    assert rv["comments"][0]["by"] == "agent" and rv["comments"][0]["picked"] and rv["status"] == "open", rv
    rv = ok(f"{base}/{a['id']}", {"picked": True})["review"]
    assert rv["status"] == "picked" and rv["picked"] and rv["picked_at"], rv
    assert [x["id"] for x in ok(base + "?open=1", method="GET")["reviews"]] == [b["id"]], "only the open one is for the agent"
    # the owner's follow-up in the same thread opens it again (an owner's comment waits for the agent)
    rv = ok(f"{base}/{a['id']}/comments", {"text": "Still floating at 0:12", "by": "owner"})["review"]
    assert rv["status"] == "open" and rv["comments"][1]["by"] == "owner" and not rv["comments"][1]["picked"], rv
    rv = ok(f"{base}/{a['id']}", {"picked": True})["review"]   # picking takes up the whole thread
    assert rv["status"] == "picked" and all(c["picked"] for c in rv["comments"]), rv
    # the owner resolves: the thread's comments too; the agent never sees it again; reopening sends it back
    rv = ok(f"{base}/{a['id']}", {"resolved": True})["review"]
    assert rv["status"] == "resolved" and all(c["resolved"] for c in rv["comments"]), rv
    assert [x["id"] for x in ok(base + "?open=1", method="GET")["reviews"]] == [b["id"]]
    rv = ok(f"{base}/{a['id']}", {"resolved": False})["review"]
    assert rv["status"] == "open" and not rv["picked"], rv
    # a comment can be picked and resolved by itself; a time and text can change; no time = null
    cid = rv["comments"][1]["id"]
    rv = ok(f"{base}/{a['id']}/comments/{cid}", {"picked": True, "resolved": True})["review"]
    assert rv["comments"][1]["picked"] and rv["comments"][1]["resolved"], rv
    rv = ok(f"{base}/{a['id']}", {"text": "Hand floats here (right hand)", "at": 3.5})["review"]
    assert rv["at"] == 3.5 and "right hand" in rv["text"], rv
    rv = ok(f"{base}/{a['id']}", {"at": None})["review"]
    assert rv["at"] is None, rv
    rv = ok(f"{base}/{a['id']}/comments/{cid}", method="DELETE")["review"]
    assert len(rv["comments"]) == 1, rv
    ok(f"{base}/{b['id']}", method="DELETE")
    assert [x["id"] for x in ok(base, method="GET")["reviews"]] == [a["id"]]
    # a scene that goes away can't be pinned to any more
    assert call("POST", base, {"text": "x", "clip": "c-gone"})[0] == 400
    ok(f"/api/reels/{rid}", method="DELETE")
GROUPS["video_reviews"] = t_video_reviews
GROUPS["cover_field"] = t_cover_field
GROUPS["one_file"] = t_one_file
GROUPS["poses"] = t_poses
GROUPS["cover_maker"] = t_cover_maker
GROUPS["movement_maker"] = t_movement_maker
GROUPS["prop_maker"] = t_prop_maker
GROUPS["sculta_prop_maker"] = t_sculta_prop_maker
GROUPS["autopilot"] = t_autopilot
def t_autopilot_missing_group(ctx):
    """(2026-12-09) Auto-pilot's tool groups are folders (user-accessible-functionalities/…). With one removed (deleting),
    the studio still starts with no add-on problem, that group shows not installed, none of its tools are offered, and a
    chat that asks for it is told plainly it isn't installed (and a call to one of its tools that there's no such tool)."""
    if not _addon("agent-autopilot"):
        return
    for port in (AP_LOCAL, AP_REMOTE):
        if not getattr(FakeLlm, f"up{port}", False):
            threading.Thread(target=ThreadingHTTPServer(("127.0.0.1", port), FakeLlm).serve_forever, daemon=True).start()
            setattr(FakeLlm, f"up{port}", True)
    base = Path(ctx["data"]).parent / "autopilot-no-deleting"
    addons, app, data = base / "addons", base / "app", base / "data"
    shutil.copytree(ROOT / "user-additional-features" / "agent autopilot", addons / "agent autopilot",
                    ignore=lambda d, names: [n for n in names if n == "user-data" or (n == "deleting" and d.endswith("user-accessible-functionalities"))])
    assert not (addons / "agent autopilot" / "user-accessible-functionalities" / "deleting").exists()
    app.mkdir(parents=True)
    data.mkdir(parents=True)
    shutil.copytree(ROOT / "src", app / "src")
    shutil.copy(ROOT / "run.sh", app / "run.sh")
    port = free_port()   # (2026-12-09) not a fixed 8782: two test runs at once (two sessions) each get their own
    if call_on(port, "GET", "/api/state")[0] != 0:
        raise AssertionError(f"port {port} is busy")
    env = {**os.environ, "PIXEL_STUDIOS_CLASSES": str(app / "build/classes"), "PIXEL_STUDIOS_ADDONS": str(addons), "PIXEL_STUDIOS_APP": str(ROOT), "PIXEL_STUDIOS_DATA": str(data),
           "PIXEL_STUDIOS_PORT": str(port), "PIXEL_STUDIOS_SETTINGS": str(Path(ctx["data"]).parent / "settings.txt"), "PIXEL_STUDIOS_AUTOPILOT_REMOTE_PORTS": str(AP_REMOTE)}
    subprocess.run([str(app / "run.sh"), "--build-only"], env=env, check=True, capture_output=True, timeout=300)
    log = open(base / "server.log", "w")
    proc = subprocess.Popen(["java", "-cp", str(app / "build/classes"), "pixelstudios.Main"], cwd=ROOT, env=env, stdout=log, stderr=subprocess.STDOUT, start_new_session=True)

    def get(path, body=None, method=None):
        st, d = call_on(port, method or ("POST" if body is not None else "GET"), path, body)
        d = json.loads(d) if isinstance(d, (str, bytes)) and str(d[:1] if isinstance(d, str) else d[:1].decode()) == "{" else d
        assert st == 200, (path, st, d)
        return d
    try:
        wait(lambda: call_on(port, "GET", "/api/state")[0] == 200 or proc.poll() is not None, "studio without the deleting group", 120)
        assert proc.poll() is None, (base / "server.log").read_text()[-2000:]
        s = get("/api/state")
        mine = [a for a in s.get("addons", []) if a.get("folder", "").startswith("agent autopilot")]
        assert mine and not [a for a in mine if a.get("problem")], [(a.get("folder"), a.get("problem")) for a in mine]
        assert not any("deleting" in a.get("folder", "") for a in mine), [a.get("folder") for a in mine]
        ap = get("/api/autopilot")
        groups = {g["id"]: g for g in ap["groups"]}
        assert groups["deleting"]["installed"] is False and groups["reading"]["installed"] is True, groups["deleting"]
        assert not [t for t in ap["tools"] if t["group"] == "deleting"] and "delete_video" not in {t["name"] for t in ap["tools"]}
        get("/api/autopilot/settings", {"hidden_page": False})
        loc = get("/api/autopilot/providers", {"name": "Here", "style": "openai", "url": f"http://127.0.0.1:{AP_LOCAL}/v1", "models": [{"id": "fake-small"}]})["provider"]
        get("/api/autopilot/settings", {"jobs": {"talking": [f"{loc['id']}/fake-small"], "writing": [f"{loc['id']}/fake-small"]}})
        _ap_script(AP_LOCAL, [{"calls": [{"name": "load_tools", "args": {"groups": ["deleting"]}}]},
                              {"calls": [{"name": "delete_video", "args": {"video_id": "r-nope"}}]}, {"text": "Deleting isn't installed here."}])
        cid = get("/api/autopilot/chats", {"text": "Delete my old video"})["id"]
        c = wait(lambda: (lambda c: c if c["state"] in ("done", "waiting", "stopped", "failed") and not c.get("running") and not c.get("queued") else None)(get(f"/api/autopilot/chats/{cid}")), "chat without deleting", 30)
        assert c["state"] == "done", (c["state"], c.get("status"))
        steps = [x for x in c["log"] if x.get("kind") == "step"]
        lt = next(x for x in steps if x["tool"] == "load_tools")
        assert not lt["ok"] and "not installed" in lt["detail"] and "Deleting" in lt["detail"], lt["detail"]
        dv = next(x for x in steps if x["tool"] == "delete_video")
        assert not dv["ok"] and "no tool delete_video" in dv["detail"], dv["detail"]
        offered = json.dumps(FakeLlm.LOGS[AP_LOCAL][0]["body"].get("tools", []))
        assert '"delete_video"' not in offered and "- deleting" not in json.dumps(FakeLlm.LOGS[AP_LOCAL][0]["body"]), "a missing group isn't offered, not even under More tools"
        text = (base / "server.log").read_text()
        assert "Exception" not in text and "SEVERE" not in text, text[-2000:]
    finally:
        os.killpg(proc.pid, signal.SIGTERM)
        proc.wait(15)
        log.close()
    shutil.rmtree(app, ignore_errors=True)


GROUPS["autopilot_missing_group"] = t_autopilot_missing_group
GROUPS["test_map"] = t_test_map


# ---------- temp folders (Ayan, 2026-12-09: the disk filled up with old test folders) ----------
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


atexit.register(_remove_mine)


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


def _pick(a):
    """--changed / --files: the groups that run the changed code (tests/test-map.json), with the reasons printed."""
    import testmap
    stamp = testmap.read_stamp()
    if a.files:
        paths = _files_of(a.files)
    elif stamp is None:
        print("No record of a passing run yet (build/test-stamp.json), so everything runs this once; later --changed runs only what changed.")
        return list(GROUPS)
    else:
        paths = testmap.changed_since(stamp)
    if not paths:
        print("Nothing changed since the last passing run.")
        return []
    due = testmap.full_due(stamp) if (a.changed and stamp) else None
    if due:
        print(f"{len(paths)} changed file{'s' if len(paths) != 1 else ''}; the whole suite is due ({due}), so everything runs.")
        return list(GROUPS)
    try:
        m = testmap.load_map()
    except (OSError, ValueError):
        print("No test map (tests/test-map.json), so everything runs. Build it with tests/make_test_map.py.")
        return list(GROUPS)
    problems = testmap.check(m, list(GROUPS))
    picked, why, by_hand = testmap.pick(m, paths, stamp)
    print(f"{len(paths)} changed file{'s' if len(paths) != 1 else ''}:")
    for p, what, reason in why:
        print(f"  {p}\n      -> {what}" + (f"  ({reason})" if reason else ""))
    if problems:
        print("The test map is out of date, so everything runs (rebuild it with tests/make_test_map.py):\n  " + "\n  ".join(problems[:10]))
        return list(GROUPS)
    if picked == testmap.ALL:
        print("So everything runs.")
        return list(GROUPS)
    groups = [g for g in GROUPS if g in picked]
    print(f"So {len(groups)} of {len(GROUPS)} groups run: {' '.join(groups) or '(none)'}")
    if by_hand:
        print("No test reaches " + ", ".join(by_hand) + ": check those by hand.")
    return groups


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


def _trace(msg):
    """Only while tests/make_test_map.py builds the map: tells its tracer (tests/MapTracer.java) which group starts now."""
    spec = os.environ.get("PIXEL_STUDIOS_TEST_TRACE")
    if not spec:
        return
    with socket.create_connection(("127.0.0.1", int(spec.split(",")[1])), timeout=30) as s:
        s.sendall((msg + "\n").encode())
        s.recv(16)


def main():
    if os.environ.get("PIXEL_STUDIOS_TEST_TRACE"):   # every java the tests start dials in to the map maker's tracer
        os.environ["JDK_JAVA_OPTIONS"] = ("-agentlib:jdwp=transport=dt_socket,server=n,suspend=y,address=127.0.0.1:"
                                          + os.environ["PIXEL_STUDIOS_TEST_TRACE"].split(",")[0])
    ap = argparse.ArgumentParser()
    ap.add_argument("--server", default="java", choices=SERVERS)
    ap.add_argument("--keep", action="store_true", help="keep the temp folder")
    ap.add_argument("--changed", action="store_true", help="run only the groups that run what changed since the last passing run")
    ap.add_argument("--files", nargs="+", metavar="FILE", help="run only the groups that run these files")
    ap.add_argument("--list", action="store_true", help="with --changed or --files: only say which groups would run")
    ap.add_argument("--full", action="store_true", help="run the whole suite (what --changed does by itself every 7 days or 10 runs)")
    ap.add_argument("groups", nargs="*")
    a = ap.parse_args()
    import testmap
    full = a.full or not (a.changed or a.files or a.groups)
    before = testmap.make_stamp(testmap.tracked()) if (full or a.changed) else None   # what this run tests, if it passes
    if a.files and not a.full:
        before = testmap.make_stamp(_files_of(a.files), testmap.read_stamp())
    groups = list(GROUPS) if a.full else _pick(a) if (a.changed or a.files) else (a.groups or list(GROUPS))
    if a.list or not groups:
        if not groups and before and not a.list:
            _save_stamp(before, False, False)
        sys.exit(0)
    _sweep_old_temp()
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
                 "youtubeUpload": f"http://127.0.0.1:{G_PORT}/upload", "youtubeThumbnail": f"http://127.0.0.1:{G_PORT}/thumb", "openverseApi": f"http://127.0.0.1:{OV_PORT}/v1",
                 "commonsApi": f"http://127.0.0.1:{CM_PORT}/w/api.php", "wikidataApi": f"http://127.0.0.1:{CM_PORT}/wikidata", "lottieApi": f"http://127.0.0.1:{LT_PORT}/graphql"}.items():
        found = any(line.split("=")[0].strip() == k for line in settings.splitlines())
        settings = "\n".join(f"{k} = {v}" if line.split("=")[0].strip() == k else line for line in settings.splitlines())
        if not found:   # an add-on's own address (the open APIs'): a line here wins over its folder's, so no test goes outside
            settings += f"\n{k} = {v}"
    (tmp / "settings.txt").write_text(settings)
    videos = {"tall": make_video(tmp / "tall.mp4", 720, 1280, 3, audio=True, rate=24),
              "wide": make_video(tmp / "wide.mp4", 1280, 720, 3, audio=False, rate=25)}
    Mock.reset()
    snd = tmp / "ov.mp3"
    subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", "sine=frequency=440:duration=2", "-c:a", "libmp3lame", str(snd)], check=True)
    FakeOpenverse.SOUND = snd.read_bytes()
    aif = tmp / "ov.aif"
    subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", "sine=frequency=660:duration=2", str(aif)], check=True)
    FakeOpenverse.AIFF = aif.read_bytes()
    png = tmp / "cm.png"
    subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", "color=c=red:s=300x400", "-frames:v", "1", str(png)], check=True)
    FakeCommons.PNG = png.read_bytes()
    FakeCommons.VIDEO = videos["wide"].read_bytes()
    FakeLottie.PNG = FakeCommons.PNG
    for port, h in ((IG_PORT, FakeInstagram), (G_PORT, FakeGoogle), (OV_PORT, FakeOpenverse), (CM_PORT, FakeCommons), (LT_PORT, FakeLottie)):
        threading.Thread(target=ThreadingHTTPServer(("127.0.0.1", port), h).serve_forever, daemon=True).start()
    built = Path(tempfile.mkdtemp(prefix="pixelstudios-test-classes-"))
    atexit.register(shutil.rmtree, built, True)   # gone even after Ctrl+C
    os.environ["PIXEL_STUDIOS_CLASSES"] = str(built / "classes")   # (code review 2026-12-08 #4) never the real build/classes
    env = {**os.environ, "PIXEL_STUDIOS_DATA": str(data), "PIXEL_STUDIOS_PORT": str(PORT), "PIXEL_STUDIOS_AUTOPILOT_REMOTE_PORTS": str(AP_REMOTE),   # (test-only: that stand-in counts as a paid online provider)
           "PIXEL_STUDIOS_SETTINGS": str(tmp / "settings.txt"), "PIXEL_STUDIOS_CHUNK": str(CHUNK), "PIXEL_STUDIOS_FAST_SCHEDULE": "1", "PIXEL_STUDIOS_RATE_WAIT": "1", "PIXEL_STUDIOS_STALL_MS": "1500", "PIXEL_STUDIOS_PREP_STUCK_MS": "5000", "PIXEL_STUDIOS_STALLED_FAIL_MS": "7000"}
    log = open(tmp / "server.log", "w")
    proc = subprocess.Popen(SERVERS[a.server], cwd=ROOT, env=env, stdout=log, stderr=subprocess.STDOUT, start_new_session=True)
    passed, failed = [], []
    try:
        if os.environ.get("PIXEL_STUDIOS_TEST_TRACE"):   # building the map: start-up ends when the port opens (server.start() is the last step)
            wait(lambda: _listening() or proc.poll() is not None, "server port", 300)
            _trace("GROUP _ready")
        wait(lambda: _up() or proc.poll() is not None, "server start", 120)
        if proc.poll() is not None:
            raise SystemExit("The server stopped while starting:\n" + (tmp / "server.log").read_text()[-3000:])
        ctx = {"data": data.resolve(), "videos": videos, "extra_watch": extra}
        for g in groups:
            t0 = time.time()
            RUNNING[0], had = g, len(SKIPPED)
            _trace("GROUP " + g)
            try:
                GROUPS[g](ctx)
                passed.append(g)
                left = len(SKIPPED) - had
                print(f"  PASS  {g}  ({time.time() - t0:.1f}s" + (f", {left} part{'s' if left > 1 else ''} skipped)" if left else ")"))
            except Exception:  # noqa: BLE001
                failed.append(g)
                print(f"  FAIL  {g}\n" + "".join("        " + l for l in traceback.format_exc().splitlines(True)))
    finally:
        _trace("GROUP _shutdown")
        try:
            os.killpg(proc.pid, signal.SIGTERM)
        except (ProcessLookupError, PermissionError):
            pass   # it already stopped (for example a build error, shown in the log below)
        proc.wait(10)
        log.close()
        _trace("END")
        if failed:
            print("\n--- server log (last 40 lines) ---\n" + "\n".join((tmp / "server.log").read_text().splitlines()[-40:]))
        shutil.rmtree(built, ignore_errors=True)
        _remove_mine()
        if not a.keep and not failed:
            shutil.rmtree(tmp, ignore_errors=True)
        else:
            print(f"(test files kept in {tmp})")
    if before and not failed:   # --changed compares against this
        _save_stamp(before, set(passed) >= set(GROUPS), a.changed)
    skipped = SKIPPED
    print(f"\n{a.server}: {len(passed)} passed, {len(failed)} failed" + (f", {len(skipped)} part{'s' if len(skipped) > 1 else ''} skipped:\n" + "\n".join("  - " + x for x in skipped) if skipped else ""))
    sys.exit(1 if failed else 0)


def _save_stamp(st, was_full, counted):
    """The stamp, with when the whole suite last passed and how many --changed runs since (for "once in a while")."""
    import testmap
    old = testmap.read_stamp() or {}
    st["last_full"] = time.time() if was_full else old.get("last_full")
    st["changed_runs"] = 0 if was_full else old.get("changed_runs", 0) + (1 if counted else 0)
    testmap.write_stamp(st)


def _files_of(names):
    out = []
    for f in names:
        p = Path(f).resolve() if Path(f).exists() else ROOT / f
        try:
            out.append(p.resolve().relative_to(ROOT).as_posix())
        except ValueError:
            out.append(f)
    return out


def _listening():
    try:
        socket.create_connection(("127.0.0.1", PORT), timeout=1).close()
        return True
    except OSError:
        return False


def _up():
    try:
        return call("GET", "/api/state", timeout=2)[0] == 200
    except Exception:  # noqa: BLE001
        return False


if __name__ == "__main__":
    main()
