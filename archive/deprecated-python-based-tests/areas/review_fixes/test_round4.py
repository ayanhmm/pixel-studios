"""Test groups: round4, round5, round_1130, round_1130b, round_1130c, round_1130d, round_1130e, round_1130f, round_1130g."""
import json
import socket
import subprocess

from helpers.base import call, new_reel, ok, reel, state
from helpers.shared_2 import ig_account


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
    """2026-11-30 (owner's 4 points): any number of characters and things; Creation style (styles under headers, a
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
    """2026-11-30 (owner's 3 points): each cast member's own turn, see-through and order (the template's Layers), a thing's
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
