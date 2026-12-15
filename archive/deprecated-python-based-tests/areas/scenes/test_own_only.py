"""Test groups: own_only, off_screen, cast_hide, damaged_scene, faces, faces_migrate, turn_axis."""
import json
import os
import signal
import subprocess
from pathlib import Path

from helpers.base import ROOT, SERVERS, call, new_reel, ok, own_for, reel, state, wait
from helpers.shared_2 import RIGGED, call_on, page_source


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


def t_faces(ctx):
    """2026-12-03 (owner, through the script session): no picture is turned by its place in the cast. faces (left |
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


def t_turn_axis(ctx):
    """A whole character turning about an axis (2026-12-09, owner: "rotate a charater slowly around some axis", then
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
    app, p3 = page_source(), "".join(p.read_text() for p in sorted((ROOT / "user-additional-features" / "3d player" / "page" / "runtime").glob("*.js")))
    assert "function coinFrames(" in app and 'class="mf-axis"' in app and "keyValAt(st.keys, u, \"deg\", st.hold)" in app, "page"
    assert 'st.axis === "sideways") roll += turnBy' in p3 and "mover.rotation.z = -roll" in p3 and "keyAt(st.keys, p, \"deg\", st.hold)" in p3, "3D player"
    ok(f"/api/images/{rigged['id']}?force=1", method="DELETE")
    for m in (good, three):
        ok(f"/api/movements/{m['id']}", method="DELETE")
