"""Shared by the test groups: ROOT, SERVERS, classes, PORT, IG_PORT, G_PORT…."""
import base64
import hashlib
import json
import os
import plistlib
import socket
import subprocess
import time
import urllib.request
from http.server import BaseHTTPRequestHandler
from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]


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


def addon_source(folder):
    """An add-on's page code: the scripts its addon.json lists, in order."""
    f = ROOT / "user-additional-features" / folder
    return "\n".join((f / p).read_text() for p in json.loads((f / "addon.json").read_text())["scripts"])
