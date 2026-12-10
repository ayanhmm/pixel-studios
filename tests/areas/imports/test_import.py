"""Test groups: import, import_gen, video_import, import_fixes."""
import json
import re

from helpers.base import call, new_reel, ok, reel, state


def t_import(ctx):
    """A whole video as JSON: export it, check a document (every problem listed, with fixes to choose), import it, and
    the progress of a build."""
    SQ = '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 10 10"><rect width="10" height="10" fill="#c33"/></svg>'
    mira = ok("/api/images/code", {"name": "Imp Mira", "svg": SQ, "tags": "character"})
    ball = ok("/api/images/code", {"name": "Imp Ball", "svg": SQ, "tags": "thing"})
    r = new_reel("cinematic-nature", "Import me", ("first idea", "second idea", "third idea"))
    d = ok(f"/api/reels/{r['id']}/export", method="GET")
    assert d["format"] == "pixel-studios-video" and d["version"] == 1 and len(d["scenes"]) == 3 and d["scenes"][0]["prompt"] == "first idea", d
    doc = {
        "format": "pixel-studios-video", "version": 1, "title": "Imported", "script": "Hello there.",
        "setup": {"language": "hinglish", "subtitles": "on", "template": "Story crd", "colour": "red"},
        "templates": ["Talking character", "No such template"],
        "images": [{"name": "Mira", "kind": "character", "notes": "red scarf", "picture": "imp mira"},
                   {"name": "Ghost", "kind": "ghost", "picture": "Nothing like it"}],
        "background_music": {"track": "No such song", "volume": 10},
        "scenes": [
            {"id": r["clips"][1]["id"], "prompt": "second, changed", "narration": "Namaste", "image_refs": ["Mira", "Stranger"], "length": 9999},
            {"narration": "A ball", "images": {"things": ["Imp Ball", "imp-ball", "Missing pic"] + ["Imp Ball"] * 29}, "sparkle": True},
            "a new scene, just its idea",
            7,
        ],
        "wat": 1,
    }
    st_, bad = call("POST", f"/api/reels/{r['id']}/import", {"doc": "{not json"})
    assert st_ == 400 and "JSON" in bad["error"], bad
    assert call("POST", f"/api/reels/{r['id']}/import", {"doc": [1, 2]})[0] == 400
    c = ok(f"/api/reels/{r['id']}/import", {"doc": doc})
    assert c["applied"] is False and reel(r["id"])["title"] == "Import me"   # a check changes nothing
    by = {x["id"]: x for x in c["issues"]}
    for want in ("unknown:wat", "setup.colour", "setup.template", "templates[1]", "images[1].kind", "images[1].picture", "background_music",
                 "scenes[0].length", "scenes[0].image_refs[1]", "scenes[1].sparkle", "scenes[1].images.things[2]", "scenes[1].images.things.max", "scenes[3]"):
        assert want in by, (want, sorted(by))
    assert by["setup.template"]["chosen"] == "use:story-card", by["setup.template"]
    assert by["images[1].picture"]["chosen"] == "none" and by["scenes[0].image_refs[1]"]["chosen"] == "add"
    s = c["summary"]
    assert s["scenes_updated"] == 3 and s["scenes_new"] == 0 and "language" in s["settings"] and "subtitles" in s["settings"], s
    # import, choosing to leave the stranger out
    a = ok(f"/api/reels/{r['id']}/import", {"doc": doc, "apply": True, "choices": {"scenes[0].image_refs[1]": "skip"}})
    assert a["applied"] and not [x for x in a["issues"] if x["id"].startswith("apply:")], [x for x in a["issues"] if x["id"].startswith("apply:")]
    full = reel(r["id"])
    assert full["title"] == "Imported" and full["language"] == "hinglish" and full["subtitles"] is True and full["template"] == "story-card", full
    assert full["templates"] == ["talking-character"] and "background_music" not in full
    names = {x["name"]: x for x in full["images"]}
    assert names["Mira"]["library"] == mira["id"] and names["Mira"]["notes"] == "red scarf" and names["Ghost"]["kind"] == "thing" and not names["Ghost"]["image"], names
    assert "Imp Ball" in names and names["Imp Ball"]["library"] == ball["id"]   # a picture a scene uses joins the video's images
    cl = full["clips"]
    assert cl[0]["prompt"] == "second, changed" and cl[0]["narration"] == "Namaste" and cl[0]["images"]["characters"] == [names["Mira"]["id"]] and "image_refs" not in cl[0] and "length" not in cl[0], cl[0]
    assert cl[1]["images"]["things"] == [ball["id"]] * 30, cl[1]["images"]
    assert cl[2]["prompt"] == "a new scene, just its idea" and len(cl) == 3, [x["prompt"] for x in cl]
    # add after, and remove the scenes a document doesn't have
    ok(f"/api/reels/{r['id']}/import", {"doc": {"scenes": ["extra one"]}, "apply": True, "mode": "append"})
    assert [x["prompt"] for x in reel(r["id"])["clips"]][-1] == "extra one" and len(reel(r["id"])["clips"]) == 4
    keep = reel(r["id"])["clips"][0]["id"]
    ok(f"/api/reels/{r['id']}/import", {"doc": {"scenes": [{"id": keep}]}, "apply": True, "remove_extra": True})
    assert [x["id"] for x in reel(r["id"])["clips"]] == [keep]
    # an export imported again gives the same video back
    d2 = ok(f"/api/reels/{r['id']}/export", method="GET")
    again = ok(f"/api/reels/{r['id']}/import", {"doc": json.dumps(d2)})
    assert not [x for x in again["issues"] if x["id"] != "unknown:project"], again["issues"]
    # progress: nothing yet, then a build that can't start says why
    assert ok(f"/api/reels/{r['id']}/progress", method="GET")["state"] == "idle"
    assert call("POST", f"/api/reels/{r['id']}/build")[0] == 400
    p = ok(f"/api/reels/{r['id']}/progress", method="GET")
    assert p["state"] == "failed" and "No ready clips" in p["error"] and p["steps"][0]["state"] == "left out", p
    ok(f"/api/reels/{r['id']}", method="DELETE")
    for im in (mira, ball):
        ok(f"/api/images/{im['id']}", method="DELETE")


def t_import_gen(ctx):
    """A video document whose cards are got at Compile (gen on images and videos cards), its scenes naming those cards
    by name or by the document's own ids before they have files; kept on export and on a second import."""
    gen = {"prompt": "ripe banana", "via": "wikimedia-commons", "tries": 2, "on_fail": "last", "options": {"type": "svg"}}
    doc = {"title": "Banana market", "images": [
              {"id": "s-banmkt", "name": "Banana market", "kind": "place", "notes": "a busy fruit market", "gen": {"prompt": "fruit market", "via": "wikimedia-commons"}},
              {"name": "Banana", "kind": "thing", "gen": gen},
              {"name": "Bad gen", "kind": "thing", "gen": {"prompt": "x", "via": "kling"}}],
           "videos": [{"id": "v-sky", "name": "Sky", "gen": {"prompt": "clouds", "via": "wikimedia-commons-videos"}}],
           "scenes": [{"prompt": "the market", "images": {"place": "s-banmkt", "things": ["Banana"]}, "bg": {"video": "v-sky"}},
                      {"prompt": "close up", "images": {"things": ["banana"]}, "bg": {"video": "Sky"}}]}
    c = ok("/api/reels/import", {"project_id": "cinematic-nature", "doc": doc})
    by = {x["id"]: x for x in c["issues"]}
    assert set(by) == {"images[2].gen"}, by   # only the bad gen: the scenes find the document's cards while checking
    a = ok("/api/reels/import", {"project_id": "cinematic-nature", "doc": doc, "apply": True})
    r = reel(a["reel"]["id"])
    cards = {x["name"]: x for x in r["images"]}
    assert cards["Banana"]["gen"]["options"] == {"type": "svg"} and cards["Banana market"]["gen"]["prompt"] == "fruit market" and "gen" not in cards["Bad gen"], cards
    sky = next(v for v in r["videos"] if v["name"] == "Sky")
    assert sky["gen"]["via"] == "wikimedia-commons-videos" and sky["gen_due"] is True, sky
    c0, c1 = r["clips"]
    assert c0["images"] == {"place": cards["Banana market"]["id"], "things": [cards["Banana"]["id"]]} and c0["bg"] == {"video": sky["id"]}, c0
    assert c1["images"]["things"] == [cards["Banana"]["id"]] and c1["bg"] == {"video": sky["id"]}, c1
    assert {d["id"] for d in r["gen_due"]} == {cards["Banana market"]["id"], cards["Banana"]["id"], sky["id"]}, r["gen_due"]   # Compile makes them first
    # exported: cards with their gen (not what they made), scenes naming cards by name; imported again: the same cards
    st_, ex = call("GET", f"/api/reels/{r['id']}/export")
    assert st_ == 200, ex
    if True:
        ei = {x["name"]: x for x in ex["images"]}
        assert ei["Banana"]["gen"]["prompt"] == "ripe banana" and "result" not in ei["Banana"]["gen"], ei
        assert ex["videos"][0]["gen"]["prompt"] == "clouds" and ex["scenes"][0]["images"]["things"] == ["Banana"] and ex["scenes"][0]["bg"]["video"] == "Sky", ex["scenes"][0]
        ok(f"/api/reels/{r['id']}/import", {"doc": ex, "apply": True})
        r2 = reel(r["id"])
        assert [v["id"] for v in r2["videos"]] == [sky["id"]] and r2["clips"][0]["bg"] == {"video": sky["id"]}, r2["videos"]
        assert r2["clips"][0]["images"]["things"] == [cards["Banana"]["id"]], r2["clips"][0]
    ok(f"/api/reels/{r['id']}", method="DELETE")
    # a project document's common cards keep their gen too, and its videos' scenes name them
    pdoc = {"format": "pixel-studios-project", "version": 1, "project": {"name": "Gen import project", "site": "kling"},
            "images": [{"name": "Lab", "kind": "place", "gen": {"prompt": "laboratory", "via": "wikimedia-commons"}}, {"name": "Bad", "kind": "thing", "gen": {"prompt": "x", "via": "kling"}}],
            "videos": [{"title": "One", "scenes": [{"prompt": "in the lab", "images": {"place": "Lab"}}]}]}
    pc = ok("/api/projects/import", {"doc": pdoc})
    assert "project.images[1].gen" in {x["id"] for x in pc["issues"]}, pc["issues"]
    pa = ok("/api/projects/import", {"doc": pdoc, "apply": True})
    pj = next(x for x in state()["projects"] if x["id"] == pa["project"]["id"])
    lab = next(x for x in pj["images"] if x["name"] == "Lab")
    assert lab["gen"]["prompt"] == "laboratory" and "gen" not in next(x for x in pj["images"] if x["name"] == "Bad"), pj["images"]
    one = reel(next(x["id"] for x in state()["reels"] if x["project"] == pj["id"]))
    assert one["clips"][0]["images"]["place"] == lab["id"] and [d["id"] for d in one["gen_due"]] == [lab["id"]], (one["clips"][0], one["gen_due"])


def t_video_import(ctx):
    """New video → Import from JSON: a whole video in a project from one document, checked against the project first."""
    doc = {"title": "Imported video", "setup": {"language": "hi", "template": "Story crd"}, "images": [{"name": "Moon", "kind": "place"}],
           "scenes": [{"narration": "Ek", "image_refs": ["Moon"]}, "second idea", {"length": 9999}], "stage": "script"}
    assert call("POST", "/api/reels/import", {"project_id": "nope", "doc": doc})[0] == 400
    assert call("POST", "/api/reels/import", {"project_id": "cinematic-nature", "doc": {"format": "pixel-studios-project", "project": {}}})[0] == 400
    before = len(state()["reels"])
    c = ok("/api/reels/import", {"project_id": "cinematic-nature", "doc": doc})
    assert c["applied"] is False and len(state()["reels"]) == before
    s = c["summary"]
    assert s["video"] == "Imported video" and s["scenes_new"] == 3 and s["images_added"] == 1, s
    by = {x["id"]: x for x in c["issues"]}
    assert by["setup.template"]["chosen"] == "use:story-card" and "scenes[2].length" in by and "unknown:stage" not in by, sorted(by)
    a = ok("/api/reels/import", {"project_id": "cinematic-nature", "doc": doc, "apply": True})
    r = reel(a["reel"]["id"])
    assert r["title"] == "Imported video" and r["project"] == "cinematic-nature" and r["stage"] == "script" and r["language"] == "hi" and r["template"] == "story-card", r
    assert [x["prompt"] for x in r["clips"]] == ["", "second idea", ""] and r["images"][0]["id"] in json.dumps(r["clips"][0]["images"]) and "image_refs" not in r["clips"][0], r["clips"]
    assert a["issues"] == []
    ok(f"/api/reels/{r['id']}", method="DELETE")


# ---------------------------------------------------------------- golden: New/Edit project and JSON import (2026-11-30 refactor F2)

_GF2_HEX = re.compile(r"-([0-9a-f]{4}|[0-9a-f]{6})(?![0-9a-z])")


_GF2_TIME = re.compile(r"\d{4}-\d\d-\d\dT\d\d:\d\d:\d\d(?:\.\d+)?(?:[+-]\d\d:\d\d|Z)?")


def _gf2_norm(obj, named):
    """An answer without what changes run to run: ids (named fixtures by name, the rest numbered as they first appear),
    timestamps, and random hex in file names."""
    seen = dict(named)
    def collect(o):
        if isinstance(o, dict):
            for k, v in o.items():
                if k == "id" and isinstance(v, str) and _GF2_HEX.search(v) and v not in seen:
                    seen[v] = f"<id{len(seen) - len(named) + 1}>"
                collect(v)
        elif isinstance(o, (list, tuple)):
            for v in o:
                collect(v)
    collect(obj)
    keys = sorted(seen, key=len, reverse=True)
    def fix(s):
        s = _GF2_TIME.sub("<time>", s)
        for k in keys:
            if k in s:
                s = s.replace(k, seen[k])
        # a random ending: one with a digit, or (2026-12-03) any 6 after a folder's "--", letters only too ("parked--bbcbcc")
        return _GF2_HEX.sub(lambda m: "-<hex>" if any(ch.isdigit() for ch in m.group(1)) or (len(m.group(1)) == 6 and ((m.start() > 0 and s[m.start() - 1] == "-") or s[m.end():m.end() + 1] == ".")) else m.group(0), s)   # (or a file's: "twins-daecba.svg")
    def walk(o):
        if isinstance(o, dict):
            return {fix(k): walk(v) for k, v in o.items()}
        if isinstance(o, (list, tuple)):
            return [walk(v) for v in o]
        return fix(o) if isinstance(o, str) else o
    return walk(obj)


def _gf2_diff(a, b, path="$"):
    """Where two JSON values first differ (key order counts)."""
    if type(a) is not type(b):
        return f"{path}: {json.dumps(a, ensure_ascii=False)[:300]} != {json.dumps(b, ensure_ascii=False)[:300]}"
    if isinstance(a, dict):
        if list(a) != list(b):
            return f"{path}: keys {list(a)} != {list(b)}"
        for k in a:
            d = _gf2_diff(a[k], b[k], f"{path}.{k}")
            if d:
                return d
        return None
    if isinstance(a, list):
        if len(a) != len(b):
            return f"{path}: {len(a)} items != {len(b)}: {json.dumps(a, ensure_ascii=False)[:600]} != {json.dumps(b, ensure_ascii=False)[:600]}"
        for i, (x, y) in enumerate(zip(a, b)):
            d = _gf2_diff(x, y, f"{path}[{i}]")
            if d:
                return d
        return None
    return None if a == b else f"{path}: {json.dumps(a, ensure_ascii=False)[:300]} != {json.dumps(b, ensure_ascii=False)[:300]}"


def t_import_fixes(ctx):
    """2026-12-01: a video card with no name and no video is left out with a note (was a 500)."""
    doc = {"title": "Fix card", "videos": [{"notes": "nameless"}, {"name": "Kept card"}], "scenes": [{"narration": "Hi"}]}
    c = ok("/api/reels/import", {"project_id": "cinematic-nature", "doc": doc})
    assert any("needs a name" in json.dumps(x) for x in c.get("notes", []) + c.get("issues", [])), c
    a = ok("/api/reels/import", {"project_id": "cinematic-nature", "doc": doc, "apply": True})
    r = a.get("reel") or a
    full = ok(f"/api/reels/{r['id']}", method="GET")
    names = [v["name"] for v in full.get("videos", [])]
    assert names == ["Kept card"], names
    ok(f"/api/reels/{r['id']}", method="DELETE")
