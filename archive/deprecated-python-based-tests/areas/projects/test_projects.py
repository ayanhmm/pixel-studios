"""Test groups: projects, defaults, project_import, member_delete, step_names, to_project."""
import subprocess

from helpers.base import call, make_video, new_reel, ok, reel, state
from helpers.shared_2 import built, check_spec, import_and_wait, ok_raw


def t_projects(ctx):
    st, d = call("POST", "/api/projects", {"name": "X", "site": "nope"})
    assert st == 400
    st, d = call("POST", "/api/projects", {"name": "X", "site": "kling", "format": "square"})
    assert st == 400
    st, d = call("POST", "/api/projects", {"name": "X", "site": "kling", "yt_privacy": "secret"})
    assert st == 400
    p = ok("/api/projects", {"name": "Space Facts", "site": "vidu", "topic": "space", "prompt_prefix": "epic space scene,",
                            "prompt_suffix": "vertical 9:16", "yt_tags": "space, ai video"})
    # a new project's crop starts by cutting away its site's watermark areas (Vidu: bottom-right), its trims from the site's marks
    assert p["id"].startswith("space-facts-") and p["format"] == "vertical" and p["crop"] == {"top": 0, "bottom": 7, "left": 0, "right": 0, "lock": False}, p["crop"]
    assert p["trim"] == {"start": 0, "end": 0}, p["trim"]
    assert p["voice_style"] == "expressive", p.get("voice_style")   # new projects speak expressively; the 3 older ones keep plain
    p2 = ok("/api/projects", {"id": p["id"], "topic": "the universe"})
    assert p2["topic"] == "the universe" and p2["name"] == "Space Facts" and p2["recropping"] is False
    assert any(x["id"] == p["id"] for x in state()["projects"])
    r = new_reel(p["id"], "Mars")
    st, d = call("DELETE", f"/api/projects/{p['id']}")
    assert st == 400
    ok(f"/api/reels/{r['id']}", method="DELETE")
    ok(f"/api/projects/{p['id']}", method="DELETE")
    assert not (ctx["data"] / "work" / "projects" / f"{p['id']}.json").exists()


def t_defaults(ctx):
    """A project's defaults: trims, sound (with tracks given out in turn), caption site and thumbnails, inherited by its videos."""
    mk = lambda name, f: (subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", f"sine=f={f}:duration=2", str(ctx["data"].parent / name)], check=True),
                          ok_raw(f"/api/audio/upload?kind=music&name={name}", ctx["data"].parent / name))[1]
    a1, a2 = mk("one.mp3", 300), mk("two.mp3", 500)
    pic = ctx["data"].parent / "dp.png"
    subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", "color=c=red:s=640x360", "-frames:v", "1", str(pic)], check=True)
    im = ok_raw("/api/images/upload?name=Red", pic)
    cap = next(x["id"] for x in state()["sites"] if x["kind"] == "captions")
    for bad in ({"audio": {"mode": "loud"}}, {"audio": {"pool": ["nope"]}}, {"caption_site": "kling"}, {"thumb_mode": "x"}, {"trim": {"start": 20}}, {"thumb_pool": ["nope"]}):
        st_, _ = call("POST", "/api/projects", {"name": "D bad", "topic": "t", "site": "kling", **bad})
        assert st_ == 400, bad
    p = ok("/api/projects", {"name": "Defaults", "topic": "t", "site": "kling", "format": "vertical", "trim": {"start": 0.5, "end": 1},
                             "audio": {"mode": "music", "pool": [a1["id"], a2["id"]], "volume": 80, "fade_in": 0.5, "fade_out": 0.5, "loop": True},
                             "caption_site": cap, "thumb_mode": "pool", "thumb_pool": [im["id"]]})
    rs = [new_reel(p["id"], f"D{i}", ("a",)) for i in range(3)]
    picks = [reel(r["id"]).get("audio_pick") for r in rs]
    assert picks == [a1["id"], a2["id"], a1["id"]], picks   # round robin
    assert all(reel(r["id"]).get("thumb_pick") == im["id"] for r in rs)
    eff = reel(rs[1]["id"])["audio_effective"]
    assert eff["tracks"][0]["id"] == a2["id"] and eff["tracks"][0]["volume"] == 80 and eff["from_project"], eff
    # a clip arriving: the project's trims, and muted because the project uses music instead
    c = import_and_wait(rs[0], 0, make_video(ctx["data"].parent / "d.mp4", 540, 960, secs=4))
    assert c["edit"]["start"] == 0.5 and abs(c["edit"]["end"] - (c["duration"] - 1)) < 0.05 and c["edit"]["mute"] is True, c["edit"]
    b = built(rs[0])
    assert 2.3 < b["final_duration"] < 2.7, b["final_duration"]
    # a video's own sound wins; sounds have an end time and fades
    st_, _ = call("POST", f"/api/reels/{rs[0]['id']}", {"audio": {"tracks": [{"id": a1["id"], "start": 1, "end": 0.5}]}})
    assert st_ == 400
    ok(f"/api/reels/{rs[0]['id']}", {"audio": {"clip_volume": 100, "tracks": [{"id": a1["id"], "volume": 100, "start": 0.2, "end": 1.5, "fade_in": 0.3, "fade_out": 0.3},
                                                                        {"id": a2["id"], "volume": 50, "start": 1, "loop": True}]}})
    assert reel(rs[0]["id"])["audio_effective"]["tracks"][0]["end"] == 1.5
    b = built(rs[0])
    check_spec(ctx["data"] / b["final"], 1080, 1920)
    ok(f"/api/reels/{rs[0]['id']}", {"audio": None})
    assert reel(rs[0]["id"])["audio_effective"]["from_project"]
    for r in rs:
        ok(f"/api/reels/{r['id']}", method="DELETE")
    ok(f"/api/projects/{p['id']}", method="DELETE")
    for x in (a1, a2):
        ok(f"/api/audio/{x['id']}", method="DELETE")
    ok(f"/api/images/{im['id']}", method="DELETE")


def t_project_import(ctx):
    """A whole new project from JSON: checked (every problem with a fix), then made with its images and videos."""
    SQ = '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 10 10"><circle cx="5" cy="5" r="4" fill="#3a3"/></svg>'
    hero = ok("/api/images/code", {"name": "Pimp Hero", "svg": SQ, "tags": "character"})
    doc = {
        "format": "pixel-studios-project", "version": 1,
        "project": {"name": "Imported project", "site": "kling", "language": "hinglish", "subtitles": "on", "templates": ["Story card", "Nope tpl"],
                    "format": "square", "yt_privacy": "secret", "mood": "x"},
        "images": [{"name": "Hero", "kind": "character", "picture": "pimp hero"}, {"name": "Ghost", "picture": "no such pic"}],
        "videos": [
            {"title": "First", "scenes": [{"narration": "Ek", "image_refs": ["Hero"], "images": {"characters": ["Hero"]}}, "second idea"]},
            {"title": "Parked", "stage": "script", "script": "Just a script", "scenes": [{"length": -3, "narration": "Do"}]},
            "not a video",
        ],
    }
    assert call("POST", "/api/projects/import", {"doc": {"videos": []}})[0] == 400   # no project settings
    assert call("POST", "/api/projects/import", {"doc": {"format": "pixel-studios-video", "project": {}}})[0] == 400   # a video, not a project
    before = len(state()["projects"])
    c = ok("/api/projects/import", {"doc": doc})
    assert c["applied"] is False and len(state()["projects"]) == before
    by = {x["id"]: x for x in c["issues"]}
    for want in ("project.templates[1]", "project.format", "project.yt_privacy", "project.mood", "project.images[1].picture", "videos[1].scenes[0].length", "videos[2]"):
        assert want in by, (want, sorted(by))
    assert not any(k.startswith("videos[0].") for k in by), [k for k in by if k.startswith("videos[0].")]   # the project's own image resolves
    s = c["summary"]
    assert s["project"] == "Imported project" and s["videos"] == 2 and s["scenes"] == 3 and s["images_added"] == 2, s
    assert call("POST", "/api/projects/import", {"doc": {"project": {"name": "", "site": "kling"}}})[1].get("blocked")
    # a site by name, or a near one to choose
    near = ok("/api/projects/import", {"doc": {"project": {"name": "X", "site": "Klingg"}}})
    assert {x["id"]: x for x in near["issues"]}["project.site"]["chosen"] == "kling"
    a = ok("/api/projects/import", {"doc": doc, "apply": True})
    pid = a["project"]["id"]
    p = next(x for x in state()["projects"] if x["id"] == pid)
    assert p["name"] == "Imported project" and p["site"] == "kling" and p["language"] == "hinglish" and p["subtitles"] is True and p["format"] == "vertical", p
    assert p["templates"] == ["story-card"] and "yt_privacy" not in p or p.get("yt_privacy") != "secret"
    pimgs = {x["name"]: x for x in p["images"]}
    assert pimgs["Hero"]["library"] == hero["id"] and not pimgs["Ghost"]["image"], pimgs
    reels = [r for r in state()["reels"] if r["project"] == pid]
    assert sorted(r["title"] for r in reels) == ["First", "Parked"], [r["title"] for r in reels]
    first = reel(next(r["id"] for r in reels if r["title"] == "First"))
    assert [x["prompt"] for x in first["clips"]] == ["", "second idea"] and first["clips"][0]["narration"] == "Ek", first["clips"]
    assert "image_refs" not in first["clips"][0] and first["clips"][0]["images"]["characters"] == [pimgs["Hero"]["id"]], first["clips"][0]   # a name that's a card names the card (it has the Hero picture)
    parked = reel(next(r["id"] for r in reels if r["title"] == "Parked"))
    assert parked["stage"] == "script" and parked["script"] == "Just a script" and "length" not in parked["clips"][0]
    for r in reels:
        ok(f"/api/reels/{r['id']}", method="DELETE")
    ok(f"/api/projects/{pid}", method="DELETE")
    ok(f"/api/images/{hero['id']}", method="DELETE")


def t_member_delete(ctx):
    """2026-12-08 (owner: delete a character or thing in Staging → Layers, and nothing left pointing at it): the page
    renumbers and sends the cast without it; on Save the studio makes anything still naming a character or thing the
    cast doesn't have (or an action it doesn't have) start when the scene starts (its seconds kept), for a template's
    actions, sounds and camera and a scene's own ones and voice pieces; a scene's layers, looks and variants of one
    that's gone are dropped. Moments naming ones that are there stay as they were."""
    mv = "m-head-bob"
    cast = {"characters": [{"actions": [{"move": mv, "when": "in:characters.1", "offset": 0.4}, {"move": mv, "when": "exit:things.4"}]},
                           {"actions": [{"move": mv, "when": "action:characters.0.0"}, {"move": mv, "when": "actionend:characters.0.5", "offset": 0.2}]}],
            "things": {"count": 2, "items": [{"actions": [{"move": mv, "when": "in:characters.2", "offset": 1}]}]}}
    t = ok("/api/templates", {"name": "TEST member delete (delete me)", "from": "story-card"})
    r = rp = aid = None
    try:
        x = ok("/api/templates", {"id": t["id"], "cast": cast})
        c0, c1 = x["cast"]["characters"]
        assert [a["when"] for a in c0["actions"]] == ["in:characters.1", "start"], c0   # things.4: only 2 things
        assert c0["actions"][0]["offset"] == 0.4
        assert [a["when"] for a in c1["actions"]] == ["action:characters.0.0", "start"] and c1["actions"][1]["offset"] == 0.2, c1   # its action 6 isn't there
        assert x["cast"]["things"]["items"][0]["actions"][0] == {"move": mv, "when": "start", "offset": 1}, x["cast"]["things"]   # only 2 characters
        # a scene of a video with that template: its own cast with one character, its sounds and voice pieces
        rp = ok("/api/projects", {"name": "TEST member delete p", "topic": "t", "site": "kling", "format": "vertical", "template": t["id"]})
        r = ok("/api/reels", {"project_id": rp["id"], "title": "TEST member delete v", "prompts": ["a"]})
        cid = r["clips"][0]["id"]
        base = f"/api/reels/{r['id']}/clips/{cid}"
        tone = ctx["data"].parent / "md-tone.mp3"
        subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", "sine=f=500:duration=0.6", str(tone)], check=True)
        st_, au = call("POST", "/api/audio/upload?kind=voice&name=TEST%20member%20delete%20sound", raw=tone.read_bytes(), headers={"X-Filename": "md.mp3"})
        assert st_ == 200, au
        aid = au["id"]
        body = {"cast": {"characters": [{"actions": [{"move": mv, "when": "in:characters.1"}]}], "things": {"count": 1}},
                "images": {"layers": {"characters.0": {"x": 20}, "characters.1": {"x": 70}, "things.0": {"x": 40}, "things.1": {"x": 60}}},
                "template_settings": {}}
        if aid:
            body["sfx"] = [{"audio": aid, "when": "in:characters.0"}, {"audio": aid, "when": "enter:things.1", "offset": 0.5}]
        ok(base, body)
        c = next(x for x in reel(r["id"])["clips"] if x["id"] == cid)
        assert c["cast"]["characters"][0]["actions"][0]["when"] == "start", c["cast"]
        assert c["images"]["layers"] == {"characters.0": {"x": 20}, "things.0": {"x": 40}}, c["images"]
        if aid:
            assert [x["when"] for x in c["sfx"]] == ["in:characters.0", "start"] and c["sfx"][1]["offset"] == 0.5, c["sfx"]
        # a scene with its template's cast (no own cast): a voice piece naming a third character starts at the start
        ok(base, {"cast": None})
        if aid:
            vm = [{"audio": aid, "start": "in:characters.2", "offset": 0.3, "duration": 1.0}, {"audio": aid, "start": "in:characters.1", "duration": 1.0}]
            ok(base, {"voice_more": vm})
            got = next(x for x in reel(r["id"])["clips"] if x["id"] == cid)["voice_more"]
            assert [x["start"] for x in got] == ["start", "in:characters.1"] and got[0]["offset"] == 0.3, got
    finally:
        if r:
            call("DELETE", f"/api/reels/{r['id']}")
        if rp:
            call("DELETE", f"/api/projects/{rp['id']}")
        call("DELETE", f"/api/templates/{t['id']}")
        if aid:
            call("DELETE", f"/api/audio/{aid}")


def t_step_names(ctx):
    """2026-12-08 (owner, item 9): each step of a movement can be named ("wind up"); the name is kept and shown in the
    Step dropdown. A blank name, a non-text name or one over 40 characters is refused; steps without a name play as before."""
    m = ok("/api/movements", {"name": "TEST step names", "steps": [{"name": "wind up", "part": "head", "kind": "nod"}, {"part": "head", "kind": "nod"}]})
    try:
        assert m["steps"][0]["name"] == "wind up" and "name" not in m["steps"][1], m["steps"]
        got = {x["id"]: x for x in ok("/api/movements", method="GET")["movements"]}[m["id"]]
        assert got["steps"][0]["name"] == "wind up", got
        for bad in ("", "   ", "x" * 41, 7):
            st_, d = call("POST", "/api/movements", {"id": m["id"], "steps": [{"name": bad, "part": "head", "kind": "nod"}]})
            assert st_ == 400 and "name is 1 to 40" in d["error"], (bad, st_, d)
        ok("/api/movements", {"id": m["id"], "steps": [{"name": "x" * 40, "part": "head", "kind": "nod"}]})
    finally:
        ok(f"/api/movements/{m['id']}", method="DELETE")


def t_to_project(ctx):
    """(2026-12-08, owner) ⇪ Add to project on a video's own card (images, videos, BG elements): it moves to the project,
    keeps its id so the video's scenes still use it (an image card's own picture moves into the project's folder); a name
    the project already has is asked about: 409 until clash is "use" (scenes switch to the project's) or "both" ("Name (2)")."""
    SQ = b'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 10 10"><rect width="10" height="10" fill="#c63"/></svg>'
    r = new_reel("cinematic-nature", "TEST to project (delete me)", ("one", "two"))
    rid, pid = r["id"], r["project"]
    c1, c2 = [c["id"] for c in r["clips"]]
    proj = lambda: next(x for x in state()["projects"] if x["id"] == pid)
    els_before = proj().get("elements") or []
    def card(name):
        x = ok(f"/api/reels/{rid}/images", {"kind": "thing", "name": name})
        st_, d = call("POST", f"/api/reels/{rid}/images/{x['id']}/image", raw=SQ, headers={"X-Filename": "lamp.svg"})
        assert st_ == 200, d
        return x["id"]
    a = card("TEST Lamp")
    ok(f"/api/reels/{rid}/clips/{c1}", {"images": {"things": [a]}})
    moved = ok(f"/api/reels/{rid}/to-project", {"kind": "images", "id": a})
    assert moved["name"] == "TEST Lamp" and not moved["used"], moved
    pa = next(x for x in proj()["images"] if x["id"] == a)
    assert pa["image"].startswith(f"media/images/project-images/{pid}/") and (ctx["data"] / pa["image"]).is_file(), pa
    assert not any(x["id"] == a for x in reel(rid).get("images", [])) and reel(rid)["clips"][0]["images"]["things"] == [a]   # the scene still uses it
    # the same name again: asked, nothing changes until answered
    b = card("TEST Lamp")
    ok(f"/api/reels/{rid}/clips/{c2}", {"images": {"things": [b]}})
    st_, d = call("POST", f"/api/reels/{rid}/to-project", {"kind": "images", "id": b})
    assert st_ == 409 and d["clash"] and d["project_card"] == a and d["name"] == "TEST Lamp", (st_, d)
    assert any(x["id"] == b for x in reel(rid)["images"])
    both = ok(f"/api/reels/{rid}/to-project", {"kind": "images", "id": b, "clash": "both"})
    assert both["name"] == "TEST Lamp (2)" and [x["name"] for x in proj()["images"] if x["name"].startswith("TEST Lamp")] == ["TEST Lamp", "TEST Lamp (2)"], both
    c = card("test lamp")   # names match whatever the case
    ok(f"/api/reels/{rid}/clips/{c2}", {"images": {"things": [c]}})
    use = ok(f"/api/reels/{rid}/to-project", {"kind": "images", "id": c, "clash": "use"})
    assert use["used"] == "TEST Lamp" and reel(rid)["clips"][1]["images"]["things"] == [a] and not any(x["id"] == c for x in reel(rid).get("images", [])), use
    assert not any(x["id"] == c for x in proj()["images"])
    # video cards and BG elements
    v = ok(f"/api/reels/{rid}/videos", {"name": "TEST Sea"})
    ok(f"/api/reels/{rid}/to-project", {"kind": "videos", "id": v["id"]})
    assert any(x["id"] == v["id"] for x in proj()["videos"]) and not any(x["id"] == v["id"] for x in reel(rid).get("videos", []))
    v2 = ok(f"/api/reels/{rid}/videos", {"name": "TEST Sea"})
    assert call("POST", f"/api/reels/{rid}/to-project", {"kind": "videos", "id": v2["id"]})[0] == 409
    ok(f"/api/reels/{rid}/to-project", {"kind": "videos", "id": v2["id"], "clash": "both"})
    ok(f"/api/reels/{rid}", {"elements": [{"name": "TEST stars", "element": "el-twinkle"}]})
    ok(f"/api/reels/{rid}/to-project", {"kind": "elements", "index": 0})
    assert [e["name"] for e in proj()["elements"]][-1] == "TEST stars" and not reel(rid).get("elements"), proj()["elements"]
    # what's refused
    for bad, code in (({"kind": "places", "id": a}, 400), ({"kind": "images", "id": "s-nope"}, 404), ({"kind": "elements", "index": 5}, 404), ({"kind": "images", "id": a, "clash": "maybe"}, 400)):
        assert call("POST", f"/api/reels/{rid}/to-project", bad)[0] == code, bad
    # tidy: the project as it was
    for x in proj()["images"]:
        if x["name"].startswith("TEST Lamp"): ok(f"/api/projects/{pid}/images/{x['id']}", method="DELETE")
    for x in proj()["videos"]:
        if x["name"] == "TEST Sea": ok(f"/api/projects/{pid}/videos/{x['id']}", method="DELETE")
    ok("/api/projects", {"id": pid, "elements": els_before})
    ok(f"/api/reels/{rid}", method="DELETE")
