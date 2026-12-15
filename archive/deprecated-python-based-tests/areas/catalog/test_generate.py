"""Test groups: generate, commons, lottie, bin, transparency, library_tags, variants, variants_migrate."""
import json
import os
import signal
import socket
import subprocess
import sys
import urllib.request
from pathlib import Path

from helpers.base import FakeCommons, FakeLottie, ROOT, SERVERS, call, free_port, new_reel, ok, reel, state, wait
from helpers.shared_2 import RIGGED, STAND_IN_HOST, call_on, ok_raw


def t_generate(ctx):
    """Cards got from a prompt (card.gen): a picture card (a video's or project's character, place or thing) or a video
    card; a search's results tried in order, scored by a scorer on this Mac (kept only at or above the threshold), the
    background removed for a thing, the last one kept or a stop when none passes; kept in the Catalog (description =
    prompt, tagged auto generated, its source not a tag) and linked to the card; a video's gen_due lists what to make."""
    import socket
    def free_port():
        with socket.socket() as so:
            so.bind(("127.0.0.1", 0)); return so.getsockname()[1]
    folder = ctx["data"] / "models" / "stand-in-gen"
    folder.mkdir(parents=True, exist_ok=True)
    (folder / "serve.py").write_text(STAND_IN_HOST)
    base = {"type": "service", "start": f"{sys.executable} serve.py --port {{port}}", "health": "/health", "idle_minutes": 10, "start_timeout": 30, "folder": "stand-in-gen"}
    sc = ok("/api/local-models", {**base, "name": "Gen scorer", "role": "score", "port": free_port()})   # always 0.73
    vsc = ok("/api/local-models", {**base, "name": "Gen video scorer", "role": "score", "port": free_port(), "media": ["video"]})
    cut = ok("/api/local-models", {**base, "name": "Gen remover", "role": "cutout", "port": free_port()})
    gens = {g["id"]: g for g in state()["generators"]}
    assert {"wikimedia-commons", "openverse-images", "lottiefiles", "wikimedia-commons-videos"} <= set(gens) and gens["wikimedia-commons-videos"]["medium"] == "video", gens
    p = ok("/api/projects", {"name": "Gen project", "topic": "t", "site": "kling", "format": "vertical"})
    r = new_reel(p["id"], "Gen video", ("a", "b"))
    imgs = f"/api/reels/{r['id']}/images"
    place = ok(imgs, {"kind": "place", "name": "The moon", "notes": ""})   # a card with no picture yet
    for bad in ({"prompt": "", "via": "wikimedia-commons"}, {"prompt": "moon", "via": "kling"}, {"prompt": "moon", "via": "wikimedia-commons-videos"}, {"prompt": "moon", "via": "lottiefiles"},
                {"prompt": "moon", "via": "wikimedia-commons", "tries": 9}, {"prompt": "moon", "via": "wikimedia-commons", "score": {"via": cut["id"], "threshold": 1}},
                {"prompt": "moon", "via": "wikimedia-commons", "cutout": {"via": cut["id"]}}):
        assert call("POST", imgs, {"id": place["id"], "gen": bad})[0] == 400, bad
    # a scene names the card before it has its picture
    cid = r["clips"][0]["id"]
    assert ok(f"/api/reels/{r['id']}/clips/{cid}", {"images": {"place": place["id"]}})["images"]["place"] == place["id"]
    assert call("POST", f"/api/reels/{r['id']}/clips/{cid}", {"images": {"place": "s-nope"}})[0] == 400
    # none passes and it must: a stop
    g = {"prompt": "moon", "via": "wikimedia-commons", "tries": 2, "on_fail": "fail", "score": {"via": sc["id"], "threshold": 0.9}}
    x = ok(imgs, {"id": place["id"], "gen": g})
    assert x["gen_due"] is True and x["gen"]["tries"] == 2, x
    assert [d["id"] for d in reel(r["id"])["gen_due"]] == [place["id"]]
    st_, d = call("POST", f"{imgs}/{place['id']}/generate")
    assert st_ == 422 and "No try passed" in d["error"], d
    # none passes, keep the last
    g["on_fail"] = "last"
    ok(imgs, {"id": place["id"], "gen": g})
    d = ok(f"{imgs}/{place['id']}/generate")
    assert d["passed"] is False and len(d["attempts"]) == 2 and all(a["score"] == 0.73 and not a["ok"] for a in d["attempts"]), d
    # it passes: the first result is kept, the card gets its picture
    g["score"]["threshold"] = 0.5
    ok(imgs, {"id": place["id"], "gen": g})
    d = ok(f"{imgs}/{place['id']}/generate")
    assert d["passed"] is True and len(d["attempts"]) == 1, d
    im = next(y for y in state()["images"] if y["id"] == d["id"])
    assert im["description"] == "moon" and "auto generated" in im["tags"] and "place" in im["tags"] and "moon" in im["aliases"] and im["source"] == "commons" and "wikimedia commons" not in im["tags"], im
    card = next(y for y in reel(r["id"])["images"] if y["id"] == place["id"])
    assert card["library"] == d["id"] and card["image"] and card["gen"]["result"]["id"] == d["id"], card
    assert reel(r["id"])["gen_due"] == []
    g["prompt"] = "full moon"
    ok(imgs, {"id": place["id"], "gen": g})
    assert [x["id"] for x in reel(r["id"])["gen_due"]] == [place["id"]]   # changed: made again at the next Compile
    # each source's own options (as its search pop-up has them), checked, kept and used: Commons' kind of file
    assert gens["wikimedia-commons"]["options"] and any(o["key"] == "type" for o in gens["wikimedia-commons"]["options"]), gens["wikimedia-commons"]
    for bad in ({"type": "gif"}, {"nope": 1}, {"minw": "wide"}, {"transparent": "yes"}):
        assert call("POST", imgs, {"kind": "thing", "name": "Bad", "gen": {"prompt": "x", "via": "wikimedia-commons", "options": bad}})[0] == 400, bad
    rk = ok(imgs, {"kind": "thing", "name": "Rocket", "gen": {"prompt": "rocket", "via": "wikimedia-commons", "options": {"type": "png", "minw": "100", "transparent": False}}})
    assert rk["gen"]["options"]["type"] == "png", rk
    FakeCommons.BUSY = 1   # Commons says "too many searches" once: the studio waits and asks again, and the card is made
    d = ok(f"{imgs}/{rk['id']}/generate")
    assert FakeCommons.BUSY == 0
    assert next(y for y in state()["images"] if y["id"] == d["id"])["file"].endswith(".png"), d   # only PNGs were searched
    # generated only when the card has none: a picture picked by hand is kept, never made again (even after a change)
    hand = ok(imgs, {"kind": "thing", "name": "Hand-picked"})
    ok(f"{imgs}/{hand['id']}/image?from_image={d['id']}")
    hand = ok(imgs, {"id": hand["id"], "gen": {"prompt": "something else", "via": "wikimedia-commons"}})
    assert hand["image"] and hand["gen_due"] is False and hand["id"] not in [x["id"] for x in reel(r["id"])["gen_due"]], hand
    # a project's thing: its background removed first (a photo), the cut-out linked; due for a video only once a scene names it
    pimgs = f"/api/projects/{p['id']}/images"
    th = ok(pimgs, {"kind": "thing", "name": "Planet", "notes": "", "gen": {"prompt": "planet", "via": "openverse-images", "cutout": {"via": cut["id"]}}})
    assert th["id"] not in [x["id"] for x in reel(r["id"])["gen_due"]]
    ok(f"/api/reels/{r['id']}/clips/{cid}", {"images": {"place": place["id"], "things": [th["id"]]}})
    due = {x["id"]: x for x in reel(r["id"])["gen_due"]}
    assert due[th["id"]]["owner"] == "project" and due[th["id"]]["list"] == "images", due
    d = ok(f"{pimgs}/{th['id']}/generate")
    cutimg = next(y for y in state()["images"] if y["id"] == d["id"])   # (2026-12-03) the found picture, with its variant without a background
    pcard = next(y for y in next(q for q in state()["projects"] if q["id"] == p["id"])["images"] if y["id"] == th["id"])
    cv = next(v for v in cutimg["variants"] if v["id"] == pcard["variant"])
    assert pcard["library"] == d["id"] and cv["transparent"] is True and cv["cutout_by"] and cv["source"].startswith("background removal"), (pcard, cutimg)
    # a video card, kept small and short; a scene's background names the card
    vc = ok(f"/api/reels/{r['id']}/videos", {"name": "Clouds", "gen": {"prompt": "clouds", "via": "wikimedia-commons-videos", "score": {"via": vsc["id"], "threshold": 0.5}}})
    assert vc["id"].startswith("v-") and vc["video"] == "" and vc["gen_due"] is True, vc
    assert call("POST", f"/api/reels/{r['id']}/videos", {"name": "Bad", "gen": {"prompt": "x", "via": "wikimedia-commons"}})[0] == 400   # a picture search for a video
    assert ok(f"/api/reels/{r['id']}/clips/{cid}", {"bg": {"video": vc["id"]}})["bg"] == {"video": vc["id"]}
    d = ok(f"/api/reels/{r['id']}/videos/{vc['id']}/generate")
    v = next(y for y in state()["videos"] if y["id"] == d["id"])
    assert v["quality"] == "480" and v["duration"] <= 30.5 and "auto generated" in v["tags"] and v["source"] == "commons", v
    assert next(y for y in reel(r["id"])["videos"] if y["id"] == vc["id"])["video"] == d["id"]
    ok(f"/api/reels/{r['id']}/videos/{vc['id']}", method="DELETE")
    assert vc["id"] not in [y["id"] for y in reel(r["id"])["videos"]]
    assert call("POST", f"{imgs}/s-nope/generate")[0] == 404
    for m in (sc, vsc, cut):
        ok(f"/api/local-models/{m['id']}/stop"); ok(f"/api/local-models/{m['id']}", method="DELETE")


def t_commons(ctx):
    """Wikimedia Commons: search by kind of file and shape, only free-to-use licences (share-alike only when asked),
    save an SVG as its cleaned code and a picture as a picture, with licence and credit; the image index lists them."""
    assert call("GET", "/api/commons/search?q=")[0] == 400
    d = ok("/api/commons/search?q=moon&type=svg", method="GET")
    assert [x["title"] for x in d["results"]] == ["File:Moon drawing.svg"] and d["hidden"] == 3 and d["next"] == 40, d   # BY-SA, GFDL and a trademarked logo left out
    assert any("filemime%3Aimage%2Fsvg%2Bxml" in u or "filemime:image/svg+xml" in urllib.parse.unquote(u) for u in FakeCommons.SEEN), FakeCommons.SEEN[-1]
    d = ok("/api/commons/search?q=moon&type=svg&sa=1", method="GET")
    assert {x["title"] for x in d["results"]} == {"File:Moon drawing.svg", "File:Share tree.svg"} and next(x for x in d["results"] if x["license"] == "by-sa")["safe"] is False
    FakeCommons.FILES["File:Old ROCKET logo.png"] = ("cc0", "CC0", "image/png", 300, 400, "rocket.png")   # a logo Commons didn't mark
    assert not any("logo" in x["title"] for x in ok("/api/commons/search?q=rocket&type=png", method="GET")["results"])   # hidden unless asked
    lg = next(x for x in ok("/api/commons/search?q=rocket&type=png&sa=1", method="GET")["results"] if "logo" in x["title"])
    assert lg["safe"] is False and "logo" in lg["warning"], lg
    assert call("POST", "/api/commons/save", {"title": "File:Old ROCKET logo.png"})[0] == 400   # asks first
    del FakeCommons.FILES["File:Old ROCKET logo.png"]
    # the licence filter: no credit needed, one licence, or all with share-alike
    names = lambda q: sorted(x["title"] for x in ok("/api/commons/search?q=x&type=any&" + q, method="GET")["results"])
    assert names("license=nocredit") == ["File:Moon drawing.svg", "File:Wide sea.jpg"]
    assert names("license=by") == ["File:Red rocket.png"] and names("license=by-sa") == ["File:Share tree.svg"] and names("license=pd") == ["File:Wide sea.jpg"]
    assert "File:Share tree.svg" in names("license=all") and "File:Share tree.svg" not in names("license=free")
    # the narrower filters go to Commons' own search as its words (quality, size, category, depicts, words left out)
    d = ok("/api/commons/search?q=moon&type=svg&quality=quality&minh=1900&cat=Moon%20drawings&depicts=q146&plain=1&not=clipart", method="GET")
    sent = urllib.parse.unquote_plus(FakeCommons.SEEN[-1])
    for w in ("incategory:Quality_images", "fileh:>1899", 'incategory:"Moon_drawings"', "haswbstatement:P180=Q146", "-diagram", "-logo", "-clipart"):
        assert w in sent, (w, sent)
    assert "fileh:>1899" in d["searched"] and d["note"] == ""
    d = ok("/api/commons/search?q=moon&type=svg&cat=Astronomy&deep=1", method="GET")   # too big a tree: the category alone
    assert 'incategory:"Astronomy"' in urllib.parse.unquote_plus(FakeCommons.SEEN[-1]) and "too many" in d["note"], d["note"]
    for bad in ("minh=tall", "depicts=cat", "cat=" + urllib.parse.quote("a|b"), "not=" + urllib.parse.quote("two words")):
        assert call("GET", "/api/commons/search?q=moon&" + bad)[0] == 400, bad
    assert ok("/api/commons/depicts?q=cat", method="GET")["results"][0]["id"] == "Q146"
    assert "categories" in d["results"][0] and "description" in d["results"][0]
    d = ok("/api/commons/search?q=x&type=any&shape=wide", method="GET")
    assert [x["title"] for x in d["results"]] == ["File:Wide sea.jpg"], d
    m = ok("/api/commons/search?q=moon&type=svg", method="GET")["results"][0]
    assert m["license"] == "cc0" and m["creator"] == "Ana Painter" and "via Wikimedia Commons" in m["credit"], m
    for bad in ({"title": "Moon.svg"}, {"title": "File:Gfdl thing.svg"}, {"title": "File:Share tree.svg"}, {"title": "File:Moon drawing.svg", "tags": ["x" * 31]}):
        assert call("POST", "/api/commons/save", bad)[0] == 400, bad
    sv = ok("/api/commons/save", {"title": "File:Moon drawing.svg", "tags": "thing, space"})["image"]
    text = (ctx["data"] / sv["file"]).read_text()
    assert sv["kind"] == "svg" and sv["tags"] == ["thing", "space"] and sv["license"] == "cc0" and sv["source"] == "commons" and "<script" not in text and "onclick" not in text, (sv, text)
    assert ok("/api/commons/save", {"title": "File:Moon drawing.svg"})["existing"] is True
    pic = ok("/api/commons/save", {"title": "File:Red rocket.png"})["image"]
    assert pic["kind"] == "picture" and pic["file"].endswith(".png") and pic["license"] == "by" and "Ana Painter" in pic["credit"], pic
    sa = ok("/api/commons/save", {"title": "File:Share tree.svg", "allow": True})["image"]
    assert sa["license"] == "by-sa" and sa["license_warning"], sa
    idx = json.loads((ctx["data"] / "media" / "image-index.json").read_text())
    byid = {x["id"]: x for x in idx["images"]}
    assert idx["count"] == len(idx["images"]) and sv["id"] in byid and byid[sv["id"]]["kind"] == "svg" and byid[pic["id"]]["license"] == "by" and byid[sv["id"]]["url"].startswith("/user-data/"), idx
    for x in (sv, pic, sa):
        ok(f"/api/images/{x['id']}", method="DELETE")
    idx = json.loads((ctx["data"] / "media" / "image-index.json").read_text())
    assert sv["id"] not in {x["id"] for x in idx["images"]}


def t_lottie(ctx):
    """LottieFiles: search leaves out user-interface animations, brands and big files unless asked; save keeps a still
    picture plus the animation file (served only from images/lottie/), with licence and credit; refused when its pictures
    are kept outside it; the image index lists it as an animation; deleting it takes both files to Recently deleted."""
    assert call("GET", "/api/lottie/search?q=")[0] == 400
    d = ok("/api/lottie/search?q=tiger", method="GET")
    assert [x["name"] for x in d["results"]] == ["Cute tiger", "Outside pictures owl"] and d["hidden"] == 3 and d["next"] == "YXJyYXk6NA==", d
    t = d["results"][0]
    assert t["license"] == "lottie" and t["license_name"] == "Lottie Simple License" and "by Ana Painter" in t["credit"] and "via LottieFiles" in t["credit"] and t["safe"], t
    assert FakeLottie.SEEN[-1]["variables"]["q"] == "tiger"
    names = lambda q: [x["name"] for x in ok("/api/lottie/search?q=x&" + q, method="GET")["results"]]
    # worked out by the studio: the largest file, the smoothest, one animator's
    assert names("maxkb=8") == ["Outside pictures owl"]   # 7 KB kept, the 9 KB tiger left out
    assert names("minfps=60") == [] and names("minfps=24") == ["Cute tiger", "Outside pictures owl"]
    assert names("creator=ana") == ["Cute tiger", "Outside pictures owl"] and names("creator=bob") == []
    assert t["creator_username"] == "ana", t
    for bad in ("maxkb=big", "creator=" + urllib.parse.quote("a b")):
        assert call("GET", "/api/lottie/search?q=x&" + bad)[0] == 400, bad
    assert "Loading spinner" in names("ui=1") and "Mickey dance" not in names("ui=1")
    mk = next(x for x in ok("/api/lottie/search?q=x&brands=1", method="GET")["results"] if x["name"] == "Mickey dance")
    assert mk["safe"] is False and "brand" in mk["warning"], mk
    assert names("sort=downloads&ui=1&brands=1") == ["Outside pictures owl", "Mickey dance", "Loading spinner", "Cute tiger"]   # the 5 MB one never
    ok("/api/lottie/search?q=x&after=YXJyYXk6NA==", method="GET")
    assert FakeLottie.SEEN[-1]["variables"]["after"] == "YXJyYXk6NA=="
    for bad in ({}, {"id": 3}, {"id": 5}, {"id": 99}, {"id": 1, "tags": ["x" * 31]}):
        assert call("POST", "/api/lottie/save", bad)[0] in (400, 404), bad
    im = ok("/api/lottie/save", {"id": 1, "tags": "thing, animal"})["image"]
    assert im["kind"] == "lottie" and im["tags"] == ["thing", "animal", "animated"] and im["source"] == "lottiefiles" and im["file"].endswith(".png"), im
    assert im["lottie"].startswith("media/images/lottie/") and im["lottie_url"] == "user-data/" + im["lottie"] and im["lottie_info"]["seconds"] == 2.0 and im["license_name"] == "Lottie Simple License", im
    assert (ctx["data"] / im["lottie"]).is_file() and (ctx["data"] / im["file"]).is_file()
    assert ok("/api/lottie/save", {"id": 1})["existing"] is True
    br = ok("/api/lottie/save", {"id": 3, "allow": True})["image"]
    assert br["license_warning"], br
    st, body = call("GET", "/" + urllib.parse.quote(im["lottie_url"]))
    assert st == 200 and body["fr"] == 30, (st, body)
    assert call("GET", "/user-data/media/image-index.json")[0] == 403   # other JSON is never served
    idx = {x["id"]: x for x in json.loads((ctx["data"] / "media" / "image-index.json").read_text())["images"]}
    assert idx[im["id"]]["kind"] == "lottie" and idx[im["id"]]["lottie"] == im["lottie"], idx[im["id"]]
    ok(f"/api/images/{im['id']}", method="DELETE")
    assert not (ctx["data"] / im["lottie"]).exists()
    item = next(x for x in ok("/api/bin", method="GET")["items"] if x["meta"].get("id") == im["id"])
    assert any(f.endswith(".json") and "lottie" in f for f in item["files"]), item
    ok("/api/bin/restore", {"ids": [item["id"]]})
    assert (ctx["data"] / im["lottie"]).is_file() and any(x["id"] == im["id"] and x["kind"] == "lottie" for x in state()["images"])
    for x in (im, br):
        ok(f"/api/images/{x['id']}", method="DELETE")


def t_bin(ctx):
    """Recently deleted: what's deleted moves into work/bin/ with its files; restore puts it back (and the studio reads
    it again), delete for good removes it; many at once; a video can't come back before its project."""
    data = ctx["data"]
    bin_ = lambda: ok("/api/bin", method="GET")
    start = {x["id"] for x in bin_()["items"]}
    new = lambda: [x for x in bin_()["items"] if x["id"] not in start]
    img = ok("/api/images/code", {"name": "Bin test", "svg": RIGGED, "tags": ["thing"]})
    ok(f"/api/images/{img['id']}", method="DELETE")
    assert not (data / img["file"]).exists() and img["id"] not in {x["id"] for x in state()["images"]}
    [it] = new()
    assert it["kind"] == "image" and it["name"] == "Bin test" and it["bytes"] > 0 and img["file"] in it["files"], it
    assert (data / "work" / "bin" / it["id"] / "files" / img["file"]).exists()
    assert img["id"] not in (data / "media" / "image-index.json").read_text()
    r = ok("/api/bin/restore", {"ids": [it["id"]]})
    assert r["done"] == [it["id"]] and not r["failed"] and (data / img["file"]).exists() and not new()
    assert img["id"] in {x["id"] for x in state()["images"]} and img["id"] in (data / "media" / "image-index.json").read_text()
    # a project, its video and one of its scenes: restored together in the right order (asked in any order)
    pr = ok("/api/projects", {"name": "Bin project", "topic": "t", "site": "kling", "format": "vertical"})
    rr = new_reel(pr["id"], "Bin video", ["one", "two"])
    c0 = rr["clips"][0]["id"]
    ok(f"/api/reels/{rr['id']}/clips/{c0}", method="DELETE")
    assert [c["id"] for c in reel(rr["id"])["clips"]] == [rr["clips"][1]["id"]]
    ok(f"/api/reels/{rr['id']}", method="DELETE")
    ok(f"/api/projects/{pr['id']}", method="DELETE")
    xs = {x["kind"]: x for x in new()}
    assert set(xs) == {"clip", "video", "project"} and xs["project"]["name"] == "Bin project" and xs["video"]["name"] == "Bin video", xs
    r = ok("/api/bin/restore", {"ids": [xs["video"]["id"]]})   # its project is still deleted
    assert not r["done"] and "project" in r["failed"][0]["error"], r
    r = ok("/api/bin/restore", {"ids": [xs["clip"]["id"], xs["video"]["id"], xs["project"]["id"], "d-00000000"]})
    assert len(r["done"]) == 3 and [f["id"] for f in r["failed"]] == ["d-00000000"], r
    assert pr["id"] in {x["id"] for x in state()["projects"]} and [c["id"] for c in reel(rr["id"])["clips"]] == [c0, rr["clips"][1]["id"]]
    # deleted for good: gone from the bin and from the Mac
    ins = ok("/api/instructions", {"title": "Bin rule", "text": "x"})
    ok(f"/api/instructions/{ins['id']}", method="DELETE")
    ok(f"/api/images/{img['id']}", method="DELETE")
    ids = [x["id"] for x in new()]
    assert len(ids) == 2
    r = ok("/api/bin/delete", {"ids": ids})
    assert sorted(r["done"]) == sorted(ids) and not new() and not any((data / "work" / "bin" / i).exists() for i in ids) and not (data / img["file"]).exists()
    ok(f"/api/reels/{rr['id']}", method="DELETE"); ok(f"/api/projects/{pr['id']}", method="DELETE")
    ok("/api/bin/delete", {"ids": [x["id"] for x in new()]})
    assert call("POST", "/api/bin/restore", {"ids": ["../x"]})[1]["failed"]


def t_transparency(ctx):
    """No background (for props): search results marked transparent true | false | null; transparent=1 checks them
    and keeps only the background-less ones; checks are kept; saved pictures record it."""
    d = ok("/api/commons/search?q=thing&type=any&logos=1", method="GET")
    by = {x["title"]: x["transparent"] for x in d["results"]}
    assert by["File:Moon drawing.svg"] is True and by["File:Wide sea.jpg"] is False and by["File:Red rocket.png"] is None, by   # unknown until checked
    d = ok("/api/commons/search?q=thing&type=any&logos=1&transparent=1", method="GET")
    assert d["results"] and all(x["transparent"] is True for x in d["results"]) and "File:Red rocket.png" not in {x["title"] for x in d["results"]}, d["results"]
    assert d["hidden"] >= 2 and "with a background" in d["note"], d
    d = ok("/api/commons/search?q=thing&type=any&logos=1", method="GET")
    assert {x["title"]: x["transparent"] for x in d["results"]}["File:Red rocket.png"] is False   # the check was kept
    assert json.loads((ctx["data"] / "media" / "transparency.json").read_text())["commons:File:Red rocket.png"] is False
    o = ok("/api/openverse/images/search?q=planet&transparent=1", method="GET")
    assert o["results"] == [] and o["hidden"] == 1, o
    # saved pictures record it
    clear, solid = ctx["data"].parent / "clear.png", ctx["data"].parent / "solid.png"
    subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", "color=c=black@0.0:s=100x100,format=rgba", "-vf", "drawbox=x=30:y=30:w=40:h=40:color=red@1:t=fill", "-frames:v", "1", str(clear)], check=True)
    subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", "color=c=red:s=100x100", "-frames:v", "1", str(solid)], check=True)
    cwebp = ctx["data"].parent / "clear.webp"   # a WebP without a background stays without one (kept as a PNG, not a JPEG)
    subprocess.run(["ffmpeg", "-y", "-v", "error", "-i", str(clear), "-c:v", "libwebp", "-lossless", "1", str(cwebp)], check=True)
    w = ok_raw("/api/images/upload?name=Clear%20webp", cwebp)
    assert w["file"].endswith(".png") and w["transparent"] is True, w
    ok(f"/api/images/{w['id']}", method="DELETE")
    a = ok_raw("/api/images/upload?name=Clear%20prop", clear)
    b = ok_raw("/api/images/upload?name=Solid%20pic", solid)
    imgs = {x["id"]: x for x in state()["images"]}
    assert imgs[a["id"]]["transparent"] is True and imgs[b["id"]]["transparent"] is False, (imgs[a["id"]], imgs[b["id"]])
    idx = lambda: {x["id"]: x for x in json.loads((ctx["data"] / "media" / "image-index.json").read_text())["images"]}
    wait(lambda: a["id"] in idx(), "the image index", 20)   # written a moment after a change
    assert idx()[a["id"]]["transparent"] is True
    for x in (a, b):
        ok(f"/api/images/{x['id']}", method="DELETE")


def t_library_tags(ctx):
    """2026-12-01: hashtag sets and captions have tags like other cards (lower-cased, at most 12 of 30 characters);
    an edit without tags keeps them, [] clears them."""
    x = ok("/api/library", {"kind": "hashtags", "name": "TEST tags", "text": "#a #b", "tags": ["Nature", "reels", "nature"]})
    assert x["tags"] == ["nature", "reels"], x
    x = ok("/api/library", {"id": x["id"], "text": "#a #b #c"})
    assert x["tags"] == ["nature", "reels"] and x["text"] == "#a #b #c", x
    x = ok("/api/library", {"id": x["id"], "tags": []})
    assert "tags" not in x, x
    assert call("POST", "/api/library", {"kind": "caption", "name": "TEST t2", "text": "hi", "tags": ["x" * 31]})[0] == 400
    ok(f"/api/library/{x['id']}", method="DELETE")


def t_variants(ctx):
    """2026-12-03 (owner): an image's variants: named versions of one picture, each a file; a rigged image's keep its
    parts; the default can be named and changed; a variant may have its own movements; cards and scenes pick them
    (scenes also switch at moments); video JSON names them; Recently deleted keeps a deleted one."""
    hero = ok("/api/images/code", {"name": "TEST var hero", "svg": RIGGED, "tags": ["character"]})
    hid = hero["id"]
    armour = RIGGED.replace("#e3ad78", "#888888")
    lacking = RIGGED.replace('<g id="ps-leg-l" data-pivot="89 252"><rect x="79" y="248" width="20" height="130"/></g>', "")
    st, d = call("POST", f"/api/images/{hid}/variants", {"name": "Armour", "svg": lacking})
    assert st == 400 and "leg-l" in d["error"], d   # a rigged picture's variant keeps its parts
    png = ctx["data"].parent / "var.png"
    subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", "color=c=red:s=40x40", "-frames:v", "1", str(png)], check=True)
    st, d = call("POST", f"/api/images/{hid}/variants/upload?name=Photo", raw=png.read_bytes(), headers={"X-Filename": "p.png"})
    assert st == 400 and "SVG" in d["error"], d
    im = ok(f"/api/images/{hid}/variants", {"name": "Armour", "svg": armour})
    av = im["variants"][0]
    assert av["name"] == "Armour" and av["rig"] == hero["rig"] and av["url"].endswith(".svg") and im["variant_id"].startswith("v-") and "missing" not in av, im
    assert call("POST", f"/api/images/{hid}/variants", {"name": "armour", "svg": armour})[0] == 400   # names are its own (any case)
    assert call("POST", f"/api/images/{hid}/variants/default", {"name": "Armour"})[0] == 400
    im = ok(f"/api/images/{hid}/variants/default", {"name": "Royal"})   # the default named
    assert im["variant_name"] == "Royal", im
    # (2026-12-03) each variant's own description and tags, for agents (the default's too); they go with it when it becomes the default
    assert call("POST", f"/api/images/{hid}/variants/{av['id']}", {"description": "x" * 1001})[0] == 400
    assert call("POST", f"/api/images/{hid}/variants/{av['id']}", {"tags": ["t%d" % k for k in range(13)]})[0] == 400
    ok(f"/api/images/{hid}/variants/{av['id']}", {"description": "Steel armour, a red plume", "tags": "Armour, war"})
    im = ok(f"/api/images/{hid}/variants/default", {"description": "Gold crown, silk robes", "tags": ["royal"]})
    assert im["variant_description"] == "Gold crown, silk robes" and im["variant_tags"] == ["royal"] and im["variants"][0]["tags"] == ["armour", "war"], im
    idx = json.loads((ctx["data"] / "media" / "image-index.json").read_text())
    ie = next(x for x in idx["images"] if x["id"] == hid)
    assert ie["variant_description"] == "Gold crown, silk robes" and ie["variants"][0]["description"] == "Steel armour, a red plume" and ie["variants"][0]["tags"] == ["armour", "war"], ie
    # its own movements (only that variant); null: the picture's again
    assert call("POST", f"/api/images/{hid}/variants/{av['id']}", {"moves": {"moves": {"talk": {"speed": 9}}}})[0] == 400
    im = ok(f"/api/images/{hid}/variants/{av['id']}", {"moves": {"moves": {"blink": {"on": False}}}})
    assert im["variants"][0]["moves"] == {"moves": {"blink": {"on": False}}}, im["variants"][0]
    # the default changed: drawings, names and ids change places; its own movements become the picture's
    was_file, was_id = im["file"], im["variant_id"]
    im = ok(f"/api/images/{hid}/variants/{av['id']}/default")
    assert im["variant_id"] == av["id"] and im["variant_name"] == "Armour" and im["file"] == av["file"] and im["moves"] == {"moves": {"blink": {"on": False}}}, im
    old = im["variants"][0]
    assert old["id"] == was_id and old["name"] == "Royal" and old["file"] == was_file and "moves" not in old, old
    assert im["variant_description"] == "Steel armour, a red plume" and im["variant_tags"] == ["armour", "war"] and old["description"] == "Gold crown, silk robes" and old["tags"] == ["royal"], (im, old)
    idx = json.loads((ctx["data"] / "media" / "image-index.json").read_text())
    assert [v["name"] for v in next(x for x in idx["images"] if x["id"] == hid)["variants"]] == ["Royal"]
    # a card shows a variant (its picture a copy of it); a bad one is refused, naming the ones it has
    pr = ok("/api/projects", {"name": "TEST var p", "topic": "t", "site": "kling", "format": "vertical", "template": "story-card"})
    r = new_reel(pr["id"], "TEST var v", ("a", "b"))
    card = ok(f"/api/reels/{r['id']}/images", {"kind": "character", "name": "Hero", "notes": ""})
    st, d = call("POST", f"/api/reels/{r['id']}/images/{card['id']}/image?from_image={hid}&variant=Nope")
    assert st == 400 and "Royal" in d["error"], d
    cc = ok(f"/api/reels/{r['id']}/images/{card['id']}/image?from_image={hid}&variant=royal")
    assert cc["variant"] == was_id and cc["library"] == hid, cc
    # a scene: shows one, and changes to another at a moment
    cid = r["clips"][0]["id"]
    good = {"characters": [card["id"]], "variants": {"characters.0": {"use": av["id"], "switch": [{"to": was_id, "when": "word:first", "offset": 0.5}]}}}
    ok(f"/api/reels/{r['id']}/clips/{cid}", {"images": good})
    for bad in ({"characters.0": {"use": "v-nope"}}, {"characters.5": {"use": av["id"]}}, {"characters.0": {"switch": [{"to": av["id"], "when": "soon"}]}},
                {"characters.0": {"use": av["id"], "colour": 1}}, {"place": {"use": av["id"]}}):
        st, d = call("POST", f"/api/reels/{r['id']}/clips/{cid}", {"images": {"characters": [card["id"]], "variants": bad}})
        assert st == 400 and "variant" in d["error"], (bad, d)
    # (2026-12-03) a change's style and length; the whole scene's changes by name; a change is a moment others follow
    styled = {"characters": [card["id"]], "variants": {"characters.0": {"switch": [{"to": av["id"], "when": "word:first", "style": "fade", "duration": 1.2}]},
                                                      "all": {"switch": [{"to": "Night", "when": "end", "offset": -2, "style": "flash"}]}}}
    ok(f"/api/reels/{r['id']}/clips/{cid}", {"images": styled})
    for bad in ({"characters.0": {"switch": [{"to": av["id"], "when": "start", "style": "wipe"}]}}, {"characters.0": {"switch": [{"to": av["id"], "when": "start", "duration": 9}]}},
                {"all": {"use": "Night"}}, {"all": {"switch": [{"to": "", "when": "start"}]}}):
        st, d = call("POST", f"/api/reels/{r['id']}/clips/{cid}", {"images": {"characters": [card["id"]], "variants": bad}})
        assert st == 400 and "variant" in d["error"], (bad, d)
    aud = state()["audio"][0]["id"] if state()["audio"] else None
    if aud:   # a sound pinned to a variant change
        ok(f"/api/reels/{r['id']}/clips/{cid}", {"sfx": [{"audio": aud, "when": "variant:characters.0.0"}, {"audio": aud, "when": "variant:all.0", "offset": 0.1}]})
        assert call("POST", f"/api/reels/{r['id']}/clips/{cid}", {"sfx": [{"audio": aud, "when": "variant:hat.0"}]})[0] == 400
        ok(f"/api/reels/{r['id']}/clips/{cid}", {"sfx": []})
    exp2 = ok(f"/api/reels/{r['id']}/export", method="GET")["scenes"][0]["images"]["variants"]
    assert exp2["all"] == {"switch": [{"to": "Night", "when": "end", "offset": -2, "style": "flash"}]} and exp2["characters.0"]["switch"][0]["style"] == "fade", exp2
    ok(f"/api/reels/{r['id']}/clips/{cid}", {"images": good})
    # video JSON: by name, out and in; an unknown name is an issue with its variants to choose from
    exp = ok(f"/api/reels/{r['id']}/export", method="GET")
    assert exp["images"][0]["variant"] == "Royal" and exp["scenes"][0]["images"]["variants"] == {"characters.0": {"use": "Armour", "switch": [{"to": "Royal", "when": "word:first", "offset": 0.5}]}}, (exp["images"], exp["scenes"][0]["images"])
    doc = {"scenes": [{"id": cid, "images": {"characters": ["Hero"], "variants": {"characters.0": "Royal"}}}, {"id": r["clips"][1]["id"], "images": {"characters": ["Hero"], "variants": {"characters.0": "Nightgown"}}}]}
    chk = ok(f"/api/reels/{r['id']}/import", {"doc": doc})
    iss = {i["id"]: i for i in chk["issues"]}
    k = next(k for k in iss if "variants" in k and "Nightgown" in iss[k]["problem"])
    assert iss[k]["chosen"] == "default" and any(c["value"] == "use:" + was_id for c in iss[k]["choices"]), iss[k]   # (Armour is the default now)
    ok(f"/api/reels/{r['id']}/import", {"doc": doc, "apply": True, "choices": {k: "use:" + was_id}})
    rr = reel(r["id"])
    assert rr["clips"][0]["images"]["variants"] == {"characters.0": {"use": was_id}} and rr["clips"][1]["images"]["variants"] == {"characters.0": {"use": was_id}}, [c.get("images") for c in rr["clips"]]
    # deleted: into Recently deleted, back again; the default can't be deleted
    assert call("DELETE", f"/api/images/{hid}/variants/{av['id']}")[0] == 400
    st_, d_ = call("DELETE", f"/api/images/{hid}/variants/{was_id}")
    assert st_ == 400 and "TEST var v" in d_["error"], (st_, d_)   # the video's scenes use it (code review #10)
    ok(f"/api/reels/{r['id']}", method="DELETE")
    ok(f"/api/images/{hid}/variants/{was_id}", method="DELETE")
    assert "variants" not in next(x for x in state()["images"] if x["id"] == hid)
    item = next(x for x in ok("/api/bin", method="GET")["items"] if x["kind"] == "variant" and x["meta"]["image"] == hid)
    ok("/api/bin/restore", {"ids": [item["id"]]})
    back = next(x for x in state()["images"] if x["id"] == hid)["variants"][0]
    assert back["id"] == was_id and back["name"] == "Royal" and call("GET", "/" + back["url"])[0] == 200, back
    # a picture's variants go with it into Recently deleted
    ok(f"/api/projects/{pr['id']}", method="DELETE")
    ok(f"/api/images/{hid}", method="DELETE")
    item = next(x for x in ok("/api/bin", method="GET")["items"] if x["kind"] == "image" and x["meta"].get("id") == hid)
    assert any(f.endswith(back["file"].split("/")[-1]) for f in item["files"]), item["files"]


def t_variants_migrate(ctx):
    """2026-12-03: a picture without its background made before (a hidden picture of its own, {parent}) becomes its
    picture's variant on start; a card that used it uses the picture with that variant."""
    port = 8786
    if call_on(port, "GET", "/api/state")[0] != 0:
        raise AssertionError(f"port {port} is busy")
    data = Path(ctx["data"]).parent / "variants-data"
    env = {**os.environ, "PIXEL_STUDIOS_DATA": str(data), "PIXEL_STUDIOS_PORT": str(port), "PIXEL_STUDIOS_SETTINGS": str(Path(ctx["data"]).parent / "settings.txt")}

    def run(fn):
        log = open(data.parent / "variants-server.log", "a")
        proc = subprocess.Popen(SERVERS["java"], cwd=ROOT, env=env, stdout=log, stderr=subprocess.STDOUT, start_new_session=True)
        try:
            wait(lambda: call_on(port, "GET", "/api/state")[0] == 200 or proc.poll() is not None, "variants server start", 120)
            return fn()
        finally:
            os.killpg(proc.pid, signal.SIGTERM)
            proc.wait(15)
            log.close()

    made = {}

    def first():
        st, a = call_on(port, "POST", "/api/images/code", {"name": "Old lamp", "svg": RIGGED.replace("ps-", "x-"), "tags": ["thing"]})
        st2, b = call_on(port, "POST", "/api/images/code", {"name": "Old lamp", "svg": RIGGED.replace("ps-", "y-"), "tags": ["thing"]})
        st3, pr = call_on(port, "POST", "/api/projects", {"name": "Mig", "topic": "t", "site": "kling", "format": "vertical"})
        st4, c = call_on(port, "POST", f"/api/projects/{pr['id']}/images", {"kind": "thing", "name": "Lamp", "notes": ""})
        st5, _ = call_on(port, "POST", f"/api/projects/{pr['id']}/images/{c['id']}/image?from_image={b['id']}")
        assert {st, st2, st3, st4, st5} == {200}, (a, b, pr, c)
        made.update(parent=a["id"], cut=b["id"], project=pr["id"], card=c["id"])
    run(first)
    lib = next(data.rglob(f"{made['cut']}.json"))   # made into an old cut-out of the first, as before 2026-12-03
    rec = json.loads(lib.read_text())
    rec.update(hidden=True, parent=made["parent"], cutout_by="stand-in", transparent=True, source="background removal: Stand-in")
    lib.write_text(json.dumps(rec))

    def second():
        st, s2 = call_on(port, "GET", "/api/state")
        imgs = {x["id"]: x for x in s2["images"]}
        assert made["cut"] not in imgs and not lib.exists(), "the old cut-out is still a picture of its own"
        v = imgs[made["parent"]]["variants"][0]
        assert v["name"] == "No background" and v["was"] == made["cut"] and v["cutout_by"] == "stand-in" and v["file"] == rec["file"], v
        card = next(x for x in next(q for q in s2["projects"] if q["id"] == made["project"])["images"] if x["id"] == made["card"])
        assert card["library"] == made["parent"] and card["variant"] == v["id"], card
    run(second)
