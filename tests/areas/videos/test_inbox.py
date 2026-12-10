"""Test groups: inbox, clips_dec8, card_lengths, fit_fields, cover_field, video_reviews."""
import json
import time

from helpers.base import ROOT, call, new_reel, ok, own_for, reel, state
from helpers.shared_2 import outline, page_source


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
