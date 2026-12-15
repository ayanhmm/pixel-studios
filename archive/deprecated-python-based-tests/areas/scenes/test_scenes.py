"""Test groups: scenes, move_sfx_elements, elements_components, keys_actions, faces, desk_edit, carry, camera_when, scene_elements, element_carry."""
import subprocess

from helpers.base import call, new_reel, ok, own_for, reel, state
from helpers.shared_2 import rgba_png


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
    # (2026-12-08, owner: "after the previous action of this element", "when some action ... ends") an action after its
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
