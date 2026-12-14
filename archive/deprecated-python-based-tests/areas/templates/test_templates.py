"""Test groups: templates, template_spec, morphs, movement_types, poses."""
import json
import os
import signal
import subprocess
from pathlib import Path

from helpers.base import ROOT, call, classes, new_reel, ok, own_for, reel, state, wait
from helpers.shared_2 import RIGGED, call_on, make_test_glb, ok_raw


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


def t_movement_types(ctx):
    """2026-12-03 (owner): movements and movable aspects are 2D ("rigged-2d") or 3D; a picture takes only its own type, a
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
