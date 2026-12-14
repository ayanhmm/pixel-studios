"""Test groups: round_1130h, round_1130i, review_fixes, review_fixes_2, review_fixes_3, review_fixes_4, studio_requests_dec2, rv7, rv8, rv9."""
import json
import re
import socket
import subprocess
import sys
import urllib.request
from pathlib import Path

from helpers.base import B, PORT, ROOT, call, make_video, new_reel, ok, own_for, reel, state
from helpers.shared_2 import STAND_IN_HOST, _addon, built, import_and_wait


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


def t_review_fixes_4(ctx):
    """Code review 2026-12-02 #33: very deep JSON is refused, not a crash."""
    deep = "[" * 5000 + "]" * 5000
    st, d = call("POST", "/api/settings", raw=deep.encode(), headers={"Content-Type": "application/json"})
    assert st == 400 and d.get("error") == "Bad JSON", (st, d)
    assert ok("/api/watcher", method="GET")["scans"] >= 0


def t_studio_requests_dec2(ctx):
    """2026-12-02 (owner's eight): a project's word-timing model; a video's own voice cards; a template's motion on top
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


# ------------------------------------------------------------ code review 2026-12-08, findings 7-27 (one group each,
# so each can be seen failing on the code before its fix)

def _png(path, colour="red", size="64x64"):
    subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", f"color=c={colour}:s={size}", "-frames:v", "1", str(path)], check=True)
    return path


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
