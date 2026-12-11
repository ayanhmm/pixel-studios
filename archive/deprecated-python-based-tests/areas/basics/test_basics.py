"""Test groups: basics, security, settings, migration, saving, outline, layout, versions, cleanup, route_limits."""
import html
import json
import subprocess
import urllib.request

from helpers.base import B, call, make_video, new_reel, ok, probe, reel, state, wait
from helpers.shared_2 import built, check_spec, import_and_wait, ok_raw, outline, page_scripts


def t_basics(ctx):
    s = state()
    assert len([x for x in s["sites"] if x["kind"] == "video" and x.get("type") != "api" and not x.get("local")]) == 17 and [x["name"] for x in s["sites"] if x["kind"] == "video" and x.get("type") == "api"] == ["Wikimedia Commons videos"] and len([x for x in s["sites"] if x["kind"] == "clipping"]) == 6
    assert {"kling", "pixverse", "seedance-dreamina", "opusclip", "vizard"} <= {x["id"] for x in s["sites"]}
    assert sorted(p["id"] for p in s["projects"]) == ["anime-shorts", "cinematic-nature", "funny-animals"]
    assert set(s["accounts"]) == {"instagram", "youtube"} and "redirect_uri" in s["youtube_client"]
    assert "access_token" not in json.dumps(s) and "refresh_token" not in json.dumps(s) and "client_secret" not in json.dumps(s)
    assert s["config"]["inbox"].endswith("downloads") and s["config"]["user_data"] == str(ctx["data"])
    kling = next(x for x in s["sites"] if x["id"] == "kling")
    assert kling["match_domains"] == ["klingai.com"] and kling["plan"] == "free + paid" and kling["custom"] is False
    st, html = call("GET", "/")
    assert st == 200 and b"Pixel Studios" in html
    scripts = [call("GET", p) for p in page_scripts()]
    assert scripts and all(st == 200 for st, _ in scripts) and any(b"function render" in js for _, js in scripts)
    assert (ctx["data"] / "work" / "projects" / "cinematic-nature.json").exists() and (ctx["data"] / "settings" / "settings.json").exists()
    f = json.loads((ctx["data"] / "settings" / "settings.json").read_text())
    assert f["_v"] == 1 and "_at" in f and f["watch_folders"] == []
    assert next(p for p in s["projects"] if p["id"] == "cinematic-nature")["format"] == "vertical"


def t_security(ctx):
    # other websites can't use the API (DNS rebinding / CSRF)
    req = urllib.request.Request(B + "/api/state", headers={"Host": "evil.example"})
    try:
        urllib.request.urlopen(req)
        raise AssertionError("evil host allowed")
    except urllib.error.HTTPError as e:
        assert e.code == 403
    st, _ = call("POST", "/api/settings", {"watch_folders": []}, headers={"Origin": "https://evil.example"})
    assert st == 403
    # files: only videos inside reels/ and downloads/, nothing else, no escaping the folders
    for path in ("/user-data/settings/settings.json", "/user-data/settings.json", "/user-data/instagram.json", "/../settings.txt", "/%2e%2e/server.py",
                 "/user-data/../settings.txt"):
        out = subprocess.run(["curl", "-s", "-o", "/dev/null", "-w", "%{http_code}", "--path-as-is", B + path],
                             capture_output=True, text=True).stdout
        assert out in ("403", "404"), (path, out)
    st, d = call("GET", "/api/nope")
    assert st == 404 and "error" in d
    # the studio's own names work (pixelstudios.localhost too), and pages have clean addresses
    st, page = call("GET", "/inbox", headers={"Host": "pixelstudios.localhost:8799"})
    assert st == 200 and b"<title>Pixel Studios</title>" in page
    for path in ("/home", "/cinematic-nature/r-123456", "/help-instagram"):
        st, page = call("GET", path)
        assert st == 200 and all(f'src="{p}"'.encode() in page for p in page_scripts()), path
    st, page = call("GET", "/intro")
    assert st == 200 and b"Start creating" in page
    for old, new in (("/intro.html", "/intro"), ("/index.html", "/")):
        out = subprocess.run(["curl", "-s", "-o", "/dev/null", "-w", "%{http_code} %{redirect_url}", B + old], capture_output=True, text=True).stdout
        assert out.startswith("301") and out.endswith(new), (old, out)
    st, _ = call("GET", "/nope.css")
    assert st == 404
    req = urllib.request.Request(B + "/home", headers={"Host": "evil.example"})
    try:
        urllib.request.urlopen(req)
        raise AssertionError("evil host got a page")
    except urllib.error.HTTPError as e:
        assert e.code == 403
    st, d = call("POST", "/api/settings", raw=b"{bad", headers={"Content-Type": "application/json"})
    assert st == 400


def t_settings_docs(ctx):
    c = ok("/api/settings", {"watch_folders": [str(ctx["extra_watch"]), " "], "accept_unknown_source": False, "ffmpeg_threads": 99})
    assert c["watch_folders"] == [str(ctx["extra_watch"])] and c["accept_unknown_source"] is False and c["ffmpeg_threads"] == 8
    ok("/api/settings", {"watch_folders": [], "accept_unknown_source": True, "ffmpeg_threads": 2})
    for kind, needle in (("human", "# Pixel Studios"), ("agents", "guide for AI agents"), ("instagram", "instagram_business_account")):
        d = ok(f"/api/docs/{kind}", method="GET")
        assert needle in d["text"] and d["name"].endswith(".md") and d["updated"]
    st, _ = call("GET", "/api/docs/secret")
    assert st == 404


def t_migration(ctx):
    """Older data: one Instagram/YouTube connection each, and one publish record per platform, become accounts."""
    s = state()
    igs = s["accounts"]["instagram"]
    assert len(igs) == 1 and igs[0]["connected"] and igs[0]["username"] == "old_user", igs
    ig = igs[0]["id"]
    assert s["youtube_client"]["has_client"] and s["youtube_client"]["client_id"].startswith("123-")
    yts = s["accounts"]["youtube"]
    assert len(yts) == 1 and yts[0]["name"] == "Earlier posts" and not yts[0]["connected"], yts
    for p in s["projects"]:   # the old single connection applied to every project
        assert p["accounts"]["instagram"] == [ig], p
    r = next(r for r in s["reels"] if r["id"] == "r-aaaaaa")
    x = r["publish"]["instagram"][ig]
    assert x["state"] == "posted" and x["media_id"] == "MEDIA9" and x["details"]["caption"] == "Old caption" and x["stats"]["likes"] == 3
    r2 = next(r for r in s["reels"] if r["id"] == "r-bbbbbb")
    y = r2["publish"]["youtube"][yts[0]["id"]]
    assert y["state"] == "posted" and y["video_id"] == "VIDOLD" and y["linked"] is False
    d = ctx["data"]
    for gone in ("instagram.json", "youtube.json", "work/reels/old-one--aaaaaa/publish/instagram.json", "work/reels/old-one--aaaaaa/stats.json",
                 "work/reels/old-two--bbbbbb/publish/youtube.json"):
        assert not (d / gone).exists(), gone
    assert (d / "work" / "reels" / "old-one--aaaaaa" / "publish" / "instagram" / f"{ig}.json").exists()
    assert "post_status" not in json.loads((d / "work" / "reels" / "old-one--aaaaaa" / "reel.json").read_text())
    assert (d / "work" / "projects").exists() and not (d / "styles").exists() and not (d / "projects").exists()
    # the older flat user-data/ moved into folders, and the paths stored in its files with it (only real paths)
    for old in ("reels", "ideas", "images", "settings.json"):
        assert not (d / old).exists(), old
    idea = json.loads((d / "work" / "ideas" / "i-oldidea.json").read_text())
    assert idea["images"][0]["file"] == "media/images/ideas/old.jpg" and (d / idea["images"][0]["file"]).exists(), idea
    assert idea["mime"] == "audio/wav" and idea["kind_test"] == "audio" and idea["gone"] == "images/ideas/missing.jpg", idea
    assert (d / "versions" / "work" / "reels").exists() or not (d / "versions" / "reels").exists()
    # layout 3: folders and fields named as the screen names them; files keep their names, records point to them
    assert "story" not in r2 and r2["images"][0]["image"] == "work/reels/old-two--bbbbbb/images/hero.png" and (d / r2["images"][0]["image"]).exists(), r2
    c1 = r2["clips"][0]
    assert "image_refs" not in c1 and c1["images"] == {"thing_sizes": [120], "characters": ["s-aaa"]} and "pictures" not in c1 and "story_refs" not in c1, c1
    on_disk = json.loads((d / "work" / "reels" / "old-two--bbbbbb" / "clips" / "c-old1.json").read_text())
    assert "images" in on_disk and "pictures" not in on_disk, on_disk
    assert (d / "catalog" / "tags.json").exists() and not (d / "templates").exists() and (d / "connections" / "sites" / "old-pics.json").exists()
    assert next(x for x in s["sites"] if x["id"] == "old-pics")["kind"] == "images"
    assert json.loads((d / "connections" / "sites" / "old-pics.json").read_text())["kind"] == "images"
    assert json.loads((d / "settings" / "layout.json").read_text())["layout"] == 3


DEFER = {"X-Defer": "1"}


def t_saving(ctx):
    """Page edits wait for Save, autosave or the next real action; everything else writes at once."""
    ok("/api/settings", {"autosave": 0})
    r = new_reel("cinematic-nature", "Save test", ("a", "b"))
    folder = ctx["data"] / "work" / "reels" / r["folder"]
    title_on_disk = lambda: json.loads((folder / "reel.json").read_text())["title"]
    versions = ctx["data"] / "versions" / "work" / "reels" / r["folder"] / "reel.json"
    nver = lambda: len(list(versions.glob("*"))) if versions.exists() else 0
    before = nver()
    # an edit sent the way the page sends it changes the model, not the file
    st, d = call("POST", f"/api/reels/{r['id']}", {"title": "Waiting"}, headers=DEFER)
    assert st == 200 and reel(r["id"])["title"] == "Waiting" and title_on_disk() == "Save test"
    call("POST", f"/api/reels/{r['id']}", {"title": "Waiting 2"}, headers=DEFER)
    assert outline()["config"]["unsaved"] == 1 and title_on_disk() == "Save test"
    # Save writes it once, keeping one earlier version
    d = ok("/api/save")
    assert d["saved"] == 1 and d["saved_at"] and title_on_disk() == "Waiting 2" and nver() == before + 1
    assert outline()["config"]["unsaved"] == 0 and ok("/api/save")["saved"] == 0
    # a real action (adding a clip without the header) saves everything that was waiting first
    call("POST", f"/api/reels/{r['id']}", {"script": "Hook: waiting"}, headers=DEFER)
    assert (folder / "script.md").read_text() == ""
    c = r["clips"][0]["id"]
    call("POST", f"/api/reels/{r['id']}/clips/{c}", {"prompt": "changed idea"}, headers=DEFER)
    ok(f"/api/reels/{r['id']}/clips", {"prompt": "c"})
    assert (folder / "script.md").read_text() == "Hook: waiting"
    assert json.loads((folder / "clips" / f"{c}.json").read_text())["prompt"] == "changed idea"
    # a waiting edit never brings back a deleted video
    gone = new_reel("cinematic-nature", "Delete me")
    call("POST", f"/api/reels/{gone['id']}", {"title": "Edited then deleted"}, headers=DEFER)
    ok(f"/api/reels/{gone['id']}", method="DELETE")
    ok("/api/save")
    assert not (ctx["data"] / "work" / "reels" / gone["folder"]).exists()
    # autosave: after the set number of seconds
    assert ok("/api/settings", {"autosave": 1})["autosave"] == 1
    call("POST", f"/api/reels/{r['id']}", {"title": "Autosaved"}, headers=DEFER)
    wait(lambda: title_on_disk() == "Autosaved", "autosave", timeout=8)
    assert ok("/api/settings", {"autosave": 99999})["autosave"] == 3600
    ok("/api/settings", {"autosave": 60})
    # private files and calls without the header are never held back
    ok(f"/api/reels/{r['id']}", {"title": "At once"})
    assert title_on_disk() == "At once"
    ok(f"/api/reels/{r['id']}", method="DELETE")


def t_outline(ctx):
    """GET /api/outline: light lists, "nothing changed" answers, only changed videos, details per item."""
    a = new_reel("cinematic-nature", "Outline A", ("first idea", "second idea"), script="A long script " * 50)
    b = new_reel("cinematic-nature", "Outline B")
    o = outline()
    assert o["full"] is True and o["rev"] and a["id"] in o["reel_ids"] and b["id"] in o["reel_ids"]
    la = next(x for x in o["reels"] if x["id"] == a["id"])
    assert la["light"] is True and "script" not in la and la["has_script"] is True
    assert all(set(c) == {"id", "status"} for c in la["clips"]) and len(la["clips"]) == 2
    # nothing changed
    again = outline(o["rev"])
    assert again == {"same": True, "rev": o["rev"]}
    # one video changed: only that one comes back, the id list still has all
    ok(f"/api/reels/{a['id']}", {"title": "Outline A2"})
    d = outline(o["rev"])
    assert d["full"] is False and [x["id"] for x in d["reels"]] == [a["id"]] and d["reels"][0]["title"] == "Outline A2"
    assert b["id"] in d["reel_ids"] and d["rev"] > o["rev"]
    # a project change can change every video's publish state: everything again
    ok("/api/projects", {"id": "cinematic-nature", "topic": "Nature, changed"})
    assert outline(d["rev"])["full"] is True
    # a page from an earlier run (unknown rev) gets everything
    assert outline(1)["full"] is True
    # a video in full
    fa = ok(f"/api/reels/{a['id']}", method="GET")
    assert fa["script"].startswith("A long script") and fa["clips"][0]["prompt"] == "first idea" and "full_prompt" in fa["clips"][0]
    for pl, recs in fa["publish"].items():
        for rec in recs.values():
            assert "details" in rec and (pl != "youtube" or "title" in rec["details"])
    st, _ = call("GET", "/api/reels/nope")
    assert st == 404
    # ideas: short plain preview in the list, full notes per idea, search over the full notes
    long_text = "Start of the note. " + "filler words " * 40 + "the hidden-word at the end"
    i = ok("/api/ideas", {"title": "Long note", "text": long_text})
    f = ok("/api/ideas", {"title": "Formatted", "html": "<b>bold</b> idea"})
    li = next(x for x in outline()["ideas"] if x["id"] == i["id"])
    assert len(li["text"]) == 280 and li["more"] is True and "html" not in li
    lf = next(x for x in outline()["ideas"] if x["id"] == f["id"])
    assert lf["more"] is True and lf["text"] == "bold idea"
    assert ok(f"/api/ideas/{i['id']}", method="GET")["text"] == long_text
    assert ok(f"/api/ideas/{f['id']}", method="GET")["html"].startswith("<b>")
    assert ok("/api/ideas?q=HIDDEN-WORD", method="GET")["ids"] == [i["id"]]
    # a deleted video drops out of reel_ids
    rev = outline()["rev"]
    ok(f"/api/reels/{b['id']}", method="DELETE")
    assert b["id"] not in outline(rev)["reel_ids"]
    for x in (a, ):
        ok(f"/api/reels/{x['id']}", method="DELETE")
    for x in (i, f):
        ok(f"/api/ideas/{x['id']}", method="DELETE")


def t_layout(ctx):
    """The left menu's layout: project order, moving in and out of folders, empty folders, renaming."""
    a = ok("/api/projects", {"name": "Layout A", "topic": "t", "site": "kling"})
    b = ok("/api/projects", {"name": "Layout B", "topic": "t", "site": "kling", "folder": "Typed Folder"})
    assert "Typed Folder" in state()["folders"]          # a folder typed in Edit project is kept in the list
    ids = [p["id"] for p in state()["projects"]]
    rest = [i for i in ids if i not in (a["id"], b["id"])]
    lay = {"folders": ["Empty One", "Typed Folder"],
           "items": [{"id": b["id"], "folder": ""}, {"id": a["id"], "folder": "Typed Folder"}] + [{"id": i, "folder": ""} for i in rest]}
    ok("/api/projects/layout", lay)
    st = state()
    order = [p["id"] for p in st["projects"]]
    assert order[:2] == [b["id"], a["id"]], order
    by = {p["id"]: p for p in st["projects"]}
    assert by[b["id"]]["folder"] == "" and by[a["id"]]["folder"] == "Typed Folder"
    assert st["folders"][:2] == ["Empty One", "Typed Folder"], st["folders"]   # empty folders stay, in order
    # rename = send the projects with the new name; remove = leave it out
    lay["folders"] = ["Renamed"]
    lay["items"][1]["folder"] = "Renamed"
    ok("/api/projects/layout", lay)
    st = state()
    assert "Empty One" not in st["folders"] and "Typed Folder" not in st["folders"] and "Renamed" in st["folders"]
    assert next(p for p in st["projects"] if p["id"] == a["id"])["folder"] == "Renamed"
    st_, d = call("POST", "/api/projects/layout", {"folders": [], "items": [{"id": "nope", "folder": ""}]})
    assert st_ == 400
    st_, d = call("POST", "/api/projects/layout", {"folders": ["x" * 61], "items": []})
    assert st_ == 400
    for p in (a, b):
        ok(f"/api/projects/{p['id']}", method="DELETE")


def t_versions(ctx):
    """Extra crop versions: each clip and the finished video are also made in other shapes."""
    bad = [{"shape": "round"}, {"shape": "square", "top": 95}, {"shape": "square", "left": 50, "right": 45}, {"shape": "square", "name": "x" * 41}]
    for b in bad:
        st_, _ = call("POST", "/api/projects", {"name": "V bad", "topic": "t", "site": "kling", "crops": [b]})
        assert st_ == 400, b
    st_, _ = call("POST", "/api/projects", {"name": "V bad", "topic": "t", "site": "kling", "crops": [{"shape": "square"}] * 5})
    assert st_ == 400
    st_, _ = call("POST", "/api/projects", {"name": "V bad", "topic": "t", "site": "kling", "format": "square"})
    assert st_ == 400, "the project's own shape stays vertical or landscape"
    st_, _ = call("POST", "/api/projects", {"name": "V bad", "topic": "t", "site": "kling", "crops": [{"shape": "pin", "preset": "Bad Preset!"}]})
    assert st_ == 400
    pp = ok("/api/projects", {"name": "V presets", "topic": "t", "site": "kling",
                              "crops": [{"name": "", "shape": "pin", "preset": "pinterest-pin"}, {"name": "Old TV", "shape": "classic"}]})
    assert [(v["name"], v["shape"], v["preset"]) for v in pp["crops"]] == [("Tall 2:3", "pin", "pinterest-pin"), ("Old TV", "classic", "")], pp["crops"]
    ok(f"/api/projects/{pp['id']}", method="DELETE")
    # your own sizes: kept in settings; a version can be made at any even size
    for bad_size in ({"name": "x", "width": 1201, "height": 628}, {"name": "x", "width": 20, "height": 628}, {"name": "", "width": 1200, "height": 628}):
        st_, _ = call("POST", "/api/settings", {"custom_sizes": [bad_size]})
        assert st_ == 400, bad_size
    cfg = ok("/api/settings", {"custom_sizes": [{"name": "Banner", "width": 1600, "height": 400}]})
    assert cfg["custom_sizes"][0]["id"] and state()["config"]["custom_sizes"][0]["width"] == 1600
    st_, _ = call("POST", "/api/projects", {"name": "V bad", "topic": "t", "site": "kling", "crops": [{"shape": "custom", "width": 999, "height": 400}]})
    assert st_ == 400
    ok("/api/settings", {"custom_sizes": []})
    p = ok("/api/projects", {"name": "Versions", "topic": "t", "site": "kling", "format": "vertical",
                             "crop": {"top": 0, "bottom": 8, "left": 0, "right": 0, "lock": False},
                             "crops": [{"name": "", "shape": "square", "lock": True, "top": 21.9, "bottom": 21.9, "left": 0, "right": 0},
                                       {"name": "YouTube", "shape": "landscape", "lock": True, "top": 34.2, "bottom": 34.2}]})
    vs = p["crops"]
    assert [v["name"] for v in vs] == ["Square 1:1", "YouTube"] and all(v["id"] for v in vs) and vs[0]["lock"] is True
    r = new_reel(p["id"], "Version check", ("a", "b"))
    tall = make_video(ctx["data"].parent / "v-tall.mp4", 540, 960, secs=2)
    for i in (0, 1):
        c = import_and_wait(r, i, tall)
    b = built(r)
    fv = {v["id"]: v for v in b["final_versions"]}
    sq = ctx["data"] / fv[vs[0]["id"]]["file"].removeprefix("user-data/")
    assert probe(sq, "stream=width,height").splitlines()[0] == "1080,1080"
    assert set(fv) == {v["id"] for v in vs} and not b["versions_missing"], b["final_versions"]
    yt =ctx["data"] / fv[vs[1]["id"]]["file"].removeprefix("user-data/")
    check_spec(yt, 1920, 1080)
    st_, page_ = call("GET", "/" + fv[vs[0]["id"]]["file"])
    assert st_ == 200
    # a format added later is missing until the next build
    p2 = ok("/api/projects", {"id": p["id"], "crops": vs + [{"name": "Feed", "shape": "custom", "width": 1600, "height": 400, "preset": "c-s-abc"}]})
    assert p2["crops"][2]["width"] == 1600 and p2["crops"][2]["shape"] == "custom"
    new_id = p2["crops"][2]["id"]
    assert [v["id"] for v in p2["crops"][:2]] == [v["id"] for v in vs], "existing versions keep their ids"
    assert "Feed" not in reel(r["id"])["versions_missing"] and reel(r["id"])["final_stale"] is False   # the video already made keeps its formats
    first = r
    r = new_reel(p["id"], "Versions two")   # a new video gets the new format
    import_and_wait(r, 0, ctx["videos"]["tall"])
    b = built(r)
    feed = next(v for v in b["final_versions"] if v["id"] == new_id)
    check_spec(ctx["data"] / feed["file"].removeprefix("user-data/"), 1600, 400)   # a custom size is made at exactly that size
    # export: copies to user-data/exports/, never replacing an earlier one; a clip is cropped on the way out
    e1 = ok(f"/api/reels/{r['id']}/export", {"what": "final", "quiet": True})
    e2 = ok(f"/api/reels/{r['id']}/export", {"what": "final", "quiet": True})
    assert e1["file"].startswith("work/exports/") and e1["file"] != e2["file"] and (ctx["data"] / e2["file"]).exists(), (e1, e2)
    ev = ok(f"/api/reels/{r['id']}/export", {"what": new_id, "quiet": True})
    assert "Feed" in ev["name"]
    cid = reel(r["id"])["clips"][0]["id"]
    ec = ok(f"/api/reels/{r['id']}/export", {"what": "clip:" + cid, "quiet": True})
    check_spec(ctx["data"] / ec["file"], 1080, 1920)
    st_, _ = call("POST", f"/api/reels/{r['id']}/export", {"what": "nope", "quiet": True})
    assert st_ == 400
    # a faster copy (2026-12-01): shorter by the speed, sound too, same encoding, named with its speed; the video stays as built
    full = float(probe(ctx["data"] / e1["file"], "format=duration"))
    ef = ok(f"/api/reels/{r['id']}/export", {"what": "final", "speed": 2, "quiet": True})
    assert ef["name"].endswith("(2x).mp4"), ef
    check_spec(ctx["data"] / ef["file"], 1080, 1920)
    fast = float(probe(ctx["data"] / ef["file"], "format=duration"))
    assert abs(fast - full / 2) < 0.15, (full, fast)
    a_fast = float(probe(ctx["data"] / ef["file"], "stream=duration").splitlines()[1])
    assert abs(a_fast - full / 2) < 0.15, (full, a_fast)
    ec2 = ok(f"/api/reels/{r['id']}/export", {"what": "clip:" + cid, "speed": 1.5, "quiet": True})
    assert ec2["name"].endswith("(1.5x).mp4"), ec2
    check_spec(ctx["data"] / ec2["file"], 1080, 1920)
    assert abs(float(probe(ctx["data"] / ec2["file"], "format=duration")) - float(probe(ctx["data"] / ec["file"], "format=duration")) / 1.5) < 0.15
    ev2 = ok(f"/api/reels/{r['id']}/export", {"what": new_id, "speed": 3, "quiet": True})
    assert "Feed" in ev2["name"] and ev2["name"].endswith("(3x).mp4"), ev2
    assert abs(float(probe(ctx["data"] / reel(r["id"])["final"], "format=duration")) - full) < 0.05, "the video itself stays as built"
    # (2026-12-01) any speed 0.25–3, slower too: half speed is twice as long, its sound too (atempo in steps below 0.5)
    es = ok(f"/api/reels/{r['id']}/export", {"what": "final", "speed": 0.5, "quiet": True})
    assert es["name"].endswith("(0.5x).mp4"), es
    assert abs(float(probe(ctx["data"] / es["file"], "format=duration")) - full * 2) < 0.3, "half speed: twice as long"
    assert abs(float(probe(ctx["data"] / es["file"], "stream=duration").splitlines()[1]) - full * 2) < 0.3, "its sound too"
    assert ok(f"/api/reels/{r['id']}/export", {"what": "final", "speed": 1.35, "quiet": True})["name"].endswith("(1.35x).mp4")
    for bad in (0.2, 4, "2", True):
        assert call("POST", f"/api/reels/{r['id']}/export", {"what": "final", "speed": bad, "quiet": True})[0] == 400, bad
    assert not [x for x in (ctx["data"] / "work/exports").iterdir() if x.name.startswith(".")], "no half-made files left"
    # removing a format is for new videos too: one already made keeps its formats (and their files)
    ok("/api/projects", {"id": p["id"], "crops": []})
    b2 = built(r)
    assert {v["name"] for v in b2["final_versions"]} == {"Square 1:1", "YouTube", "Feed"} and sq.exists(), b2["final_versions"]
    # watermark areas per site: own areas win over the defaults; reset goes back
    st0 = {x["id"]: x for x in state()["sites"]}
    assert st0["kapwing"]["watermarks"] and not st0["kapwing"]["watermarks_own"]
    st_, _ = call("POST", "/api/sites/kapwing/watermarks", {"areas": [{"x": 90, "y": 0, "w": 20, "h": 5}]})
    assert st_ == 400
    ok("/api/sites/kapwing/watermarks", {"areas": [{"label": "logo", "x": 5, "y": 5, "w": 20, "h": 5}]})
    k = next(x for x in state()["sites"] if x["id"] == "kapwing")
    assert k["watermarks_own"] and k["watermarks"][0]["label"] == "logo" and (ctx["data"] / "connections" / "site-marks" / "kapwing.json").exists()
    ok("/api/sites/kapwing/watermarks", {"reset": True})
    assert not next(x for x in state()["sites"] if x["id"] == "kapwing")["watermarks_own"]
    ok(f"/api/reels/{r['id']}", method="DELETE")
    ok(f"/api/reels/{first['id']}", method="DELETE")
    ok(f"/api/projects/{p['id']}", method="DELETE")


def t_cleanup(ctx):
    """2026-12-01, the design clean-up: behaviour that must hold after shared code replaced repeated code. A deleted card
    and its own picture go to Recently deleted and come back."""
    p = ok("/api/projects", {"name": "TEST cleanup", "topic": "t", "site": "kling", "format": "vertical"})
    r = new_reel(p["id"], "TEST cleanup v", ("a",))
    card = ok(f"/api/reels/{r['id']}/images", {"kind": "character", "name": "TEST Binned", "notes": "red scarf"})
    pic = ctx["data"].parent / "binned.png"
    subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", "color=c=red:s=64x64", "-frames:v", "1", str(pic)], check=True)
    st_, d = call("POST", f"/api/reels/{r['id']}/images/{card['id']}/image", raw=pic.read_bytes(), headers={"X-Filename": "binned.png"})
    assert st_ == 200, d
    file = next(x for x in reel(r["id"])["images"] if x["id"] == card["id"])["image"]
    assert (ctx["data"] / file).exists()
    ok(f"/api/reels/{r['id']}/images/{card['id']}", method="DELETE")
    assert not (ctx["data"] / file).exists() and not any(x["id"] == card["id"] for x in reel(r["id"])["images"])
    item = next(x for x in ok("/api/bin", method="GET")["items"] if x["kind"] == "card" and x["name"] == "TEST Binned")
    ok("/api/bin/restore", {"ids": [item["id"]]})
    back = next(x for x in reel(r["id"])["images"] if x["id"] == card["id"])
    assert back["image"] == file and back["notes"] == "red scarf" and (ctx["data"] / file).exists(), back
    # one set of placement ranges: a template's cast takes what a scene's layers take (and refuses the same)
    t = ok("/api/templates", {"name": "TEST ranges", "from": "story-card"})
    ok("/api/templates", {"id": t["id"], "cast": {"characters": [{"x": -150, "lift": 60, "size": 150}], "things": {"count": 1, "items": [{"x": 250, "y": -150, "size": 2}]}}})   # (off screen allowed since 2026-12-01)
    for bad in ({"characters": [{"x": -151}]}, {"characters": [{"size": 151}]}, {"things": {"items": [{"y": 251}]}}, {"things": {"items": [{"size": 1}]}}):
        assert call("POST", "/api/templates", {"id": t["id"], "cast": bad})[0] == 400, bad
    ok(f"/api/templates/{t['id']}", method="DELETE")
    # a card with no picture of its own still comes back
    bare = ok(f"/api/reels/{r['id']}/images", {"kind": "thing", "name": "TEST Bare"})
    ok(f"/api/reels/{r['id']}/images/{bare['id']}", method="DELETE")
    item = next(x for x in ok("/api/bin", method="GET")["items"] if x["kind"] == "card" and x["name"] == "TEST Bare")
    ok("/api/bin/restore", {"ids": [item["id"]]})
    assert any(x["id"] == bare["id"] for x in reel(r["id"])["images"])
    ok(f"/api/reels/{r['id']}", method="DELETE")
    ok(f"/api/projects/{p['id']}", method="DELETE")


def t_route_limits(ctx):
    """2026-12-01: the limits ⤓ Import always had now hold on the normal routes too (video title and script, a scene's
    prompt and description, a project's name and text settings); a Catalog item is renamed the same way everywhere."""
    p = ok("/api/projects", {"name": "TEST limits", "topic": "t", "site": "kling", "format": "vertical"})
    for bad in ({"name": "x" * 81}, {"topic": "x" * 5001}, {"description": 5}, {"yt_tags": "x" * 5001}):
        assert call("POST", "/api/projects", {"id": p["id"], **bad})[0] == 400, bad
    assert call("POST", "/api/projects", {"name": "x" * 81, "topic": "t", "site": "kling"})[0] == 400
    assert ok("/api/projects", {"id": p["id"], "name": "x" * 80, "topic": "y" * 5000})["topic"] == "y" * 5000
    # a video's title (1 to 200) and script (at most 100,000)
    assert call("POST", "/api/reels", {"project_id": p["id"], "title": "x" * 201, "prompts": ["a"]})[0] == 400
    assert call("POST", "/api/reels", {"project_id": p["id"], "title": "t", "script": "x" * 100_001, "prompts": ["a"]})[0] == 400
    assert call("POST", "/api/reels", {"project_id": p["id"], "title": "t", "prompts": ["x" * 2001]})[0] == 400
    assert call("POST", "/api/reels", {"project_id": p["id"], "title": "t", "scenes": [{"prompt": "x" * 2001}]})[0] == 400
    r = new_reel(p["id"], "", ("a",))   # a new one may be left untitled
    assert reel(r["id"])["title"] == "Untitled reel"
    for bad in ({"title": "x" * 201}, {"title": "  "}, {"title": 7}, {"script": "x" * 100_001}, {"script": 3}):
        assert call("POST", f"/api/reels/{r['id']}", bad)[0] == 400, bad
    assert ok(f"/api/reels/{r['id']}", {"title": "x" * 200, "script": "s" * 1000})["title"] == "x" * 200
    # a scene's prompt (2000) and description (500), added or changed
    for bad in ({"prompt": "x" * 2001}, {"description": "x" * 501}):
        assert call("POST", f"/api/reels/{r['id']}/clips", bad)[0] == 400, bad
    cid = reel(r["id"])["clips"][0]["id"]
    for bad in ({"prompt": "x" * 2001}, {"description": "x" * 501}):
        assert call("POST", f"/api/reels/{r['id']}/clips/{cid}", bad)[0] == 400, bad
    ok(f"/api/reels/{r['id']}/clips/{cid}", {"prompt": "x" * 2000, "description": "d" * 500})
    # Catalog rename, the same for images, audio and videos: only when a name is sent and isn't blank; at most 80
    im = ok("/api/images/code", {"name": "TEST rename", "svg": '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 10 10"><rect width="10" height="10"/></svg>'})
    au = ok_raw("/api/audio/upload?name=TEST%20rename", ctx["data"].parent / "ov.mp3")
    vd = ok_raw("/api/videos/upload?name=TEST%20rename&quality=360", ctx["videos"]["wide"])
    for kind, x in (("images", im), ("audio", au), ("videos", vd)):
        base = f"/api/{kind}/{x['id']}"
        assert call("POST", base, {"name": "n" * 81})[0] == 400, kind
        assert ok(base, {"name": "  "})["name"] == "TEST rename", kind
        assert ok(base, {"description": "kept"})["name"] == "TEST rename", kind
        assert ok(base, {"name": " New name "})["name"] == "New name", kind
        assert call("POST", base, {"tags": ["x" * 31]})[0] == 400, kind
        ok(base, method="DELETE")   # into Recently deleted, under its new name
        assert x["id"] not in {y["id"] for y in state()[{"images": "images", "audio": "audio", "videos": "videos"}[kind]]}, kind
        assert any(b["meta"].get("id") == x["id"] and b["name"] == "New name" for b in ok("/api/bin", method="GET")["items"]), kind
