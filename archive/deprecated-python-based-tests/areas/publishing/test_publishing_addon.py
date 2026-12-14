"""Test groups: publishing_addon, watermarks_addon."""
import datetime
import json
import os
import re
import shutil
import signal
import subprocess
import urllib.request
from pathlib import Path

from areas.publishing.test_youtube_add import NO_PUBLISH, page_text, publishing_variant
from helpers.base import FakeCommons, ROOT, new_reel, ok, reel, state, tag, wait
from helpers.shared_2 import built, call_on, ig_account, import_and_wait, posted, region, yt_signin


def t_publishing_addon(ctx):
    """2026-12-04 (owner): all publishing is an add-on (publishing/, a folder per platform). Absent, or with one platform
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
    """2026-12-04 (owner): the owner's own watermarks are an add-on (watermarks/). Present: stamped on, no warning. Absent:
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
