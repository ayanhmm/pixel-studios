"""Test groups: failed_builds, queue, compile_stall, compile_stuck, overlaps_crop."""
import time
from pathlib import Path

from helpers.base import call, make_video, new_reel, ok, probe, reel, wait
from helpers.shared_2 import import_and_wait, rgba_png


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
