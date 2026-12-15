"""Test groups: rv32, rv44, rv50, rv50_start, rv47, rv48, rv49, rv51, rv_more, rv_intro, rv_previews."""
import json
import os
import re
import shutil
import signal
import subprocess
import tempfile
import threading
import time
import urllib.request
from pathlib import Path

from areas.review_fixes.test_round_1130h import _png, _stand_in
from areas.review_fixes.test_rv10 import _fe_reel, _rv_ig, _rv_publish_video
from helpers.base import (
    FakeOpenverse,
    Mock,
    OV_PORT,
    PORT,
    ROOT,
    SERVERS,
    call,
    free_port,
    make_video,
    new_reel,
    ok,
    reel,
    skip,
    state,
    wait)
from helpers.shared_2 import CHROME, _addon, call_on, import_and_wait, make_test_glb, ok_raw, posted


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
    """Code review 2026-12-08 #50: every add-on's start.sh, run as the owner runs it, on a copy of the studio (so nothing is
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
