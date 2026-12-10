"""Test groups: pictures, ideas, openverse, svg_images, videos, media_details."""
import json
import socket
import subprocess
import sys
import urllib.request

from helpers.base import B, FakeCommons, FakeOpenverse, call, free_port, new_reel, ok, own_for, probe, reel, state
from helpers.shared_2 import RIGGED, STAND_IN_HOST, image_size, ok_raw


def make_image(path, w, h):
    subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", f"testsrc2=size={w}x{h}", "-frames:v", "1", str(path)], check=True)
    return path


def t_pictures(ctx):
    tmp = ctx["data"].parent
    big = make_image(tmp / "photo.jpg", 1200, 900)
    logo = make_image(tmp / "logo.png", 600, 600)
    p = ok("/api/projects", {"name": "Pic Test", "site": "kling"})
    st, d = call("POST", f"/api/projects/{p['id']}/picture", raw=big.read_bytes(), headers={"X-Filename": "photo.jpg"})
    assert st == 200 and d["picture"].startswith("media/images/projects/pic-test-") and d["picture"].endswith(".jpg"), d
    first = ctx["data"] / d["picture"]
    assert first.exists() and max(image_size(first)) == 320, image_size(first)
    assert next(x for x in state()["projects"] if x["id"] == p["id"])["picture"] == d["picture"]
    st, body = call("GET", "/user-data/" + d["picture"])
    assert st == 200 and body[:3] == b"\xff\xd8\xff", "a JPEG should be served"
    # replacing keeps PNGs as PNG and removes the old file
    st, d2 = call("POST", f"/api/projects/{p['id']}/picture", raw=logo.read_bytes(), headers={"X-Filename": "logo.png"})
    assert st == 200 and d2["picture"].endswith(".png") and not first.exists() and (ctx["data"] / d2["picture"]).exists()
    # not a picture
    st, d3 = call("POST", f"/api/projects/{p['id']}/picture", raw=b"hello", headers={"X-Filename": "notes.txt"})
    assert st == 400
    st, d3 = call("POST", f"/api/projects/{p['id']}/picture", raw=b"not really", headers={"X-Filename": "fake.jpg"})
    assert st == 400 and "picture" in d3["error"]
    st, _ = call("POST", "/api/projects/nope/picture", raw=logo.read_bytes(), headers={"X-Filename": "logo.png"})
    assert st == 404
    # only pictures inside images/ are served
    for path in ("/user-data/media/images/../../settings/settings.json", "/user-data/work/projects/" + p["id"] + ".json"):
        out = subprocess.run(["curl", "-s", "-o", "/dev/null", "-w", "%{http_code}", "--path-as-is", B + path], capture_output=True, text=True).stdout
        assert out in ("403", "404"), (path, out)
    # remove; and deleting a project removes its picture
    d4 = ok(f"/api/projects/{p['id']}/picture", method="DELETE")
    assert "picture" not in d4 and not (ctx["data"] / d2["picture"]).exists()
    st, d6 = call("POST", f"/api/projects/{p['id']}/picture", raw=logo.read_bytes(), headers={"X-Filename": "logo.png"})
    pic = ctx["data"] / d6["picture"]
    ok(f"/api/projects/{p['id']}", method="DELETE")
    assert not pic.exists()


def t_ideas(ctx):
    tmp = ctx["data"].parent
    photo = make_image(tmp / "mood.jpg", 2400, 1600)
    sketch = make_image(tmp / "sketch.png", 500, 500)
    st, d = call("POST", "/api/ideas", {"title": "", "text": "  "})
    assert st == 400
    a = ok("/api/ideas", {"title": "Octopus facts", "text": "They have three hearts.\nhttps://example.com/octopus", "color": "#d6609a"})
    assert a["id"].startswith("i-") and a["pinned"] is False and a["images"] == [] and (ctx["data"] / "work" / "ideas" / f"{a['id']}.json").exists()
    # formatted notes: the plain copy is worked out when only html is sent; plain text replaces formatting
    h = ok("/api/ideas", {"title": "Fonts", "html": '<div><span style="font-family: Georgia">Big</span> <b>idea</b></div><ul><li>one</li><li>two &amp; three</li></ul>'})
    assert h["html"].startswith("<div>") and h["text"] == "Big idea\n• one\n• two & three", repr(h["text"])
    h2 = ok(f"/api/ideas/{h['id']}", {"html": "<script>evil()</script><style>p{}</style>safe <b>text</b>"})
    assert h2["text"] == "safe text", repr(h2["text"])
    h = ok(f"/api/ideas/{h['id']}", {"text": "just words"})
    assert "html" not in h and h["text"] == "just words"
    ok(f"/api/ideas/{h['id']}", method="DELETE")
    st, _ = call("POST", "/api/ideas", {"title": "x", "html": "a" * 300_001})
    assert st == 400
    st, _ = call("POST", "/api/ideas", {"title": "x", "color": "pink"})
    assert st == 400
    st, _ = call("POST", "/api/ideas", {"title": "x", "project_id": "nope"})
    assert st == 400
    # an idea that starts as pictures only
    b = ok("/api/ideas", {"expect_pictures": True, "project_id": "cinematic-nature"})
    st, b = call("POST", f"/api/ideas/{b['id']}/images", raw=photo.read_bytes(), headers={"X-Filename": "mood.jpg"})
    assert st == 200 and len(b["images"]) == 1
    st, b = call("POST", f"/api/ideas/{b['id']}/images", raw=sketch.read_bytes(), headers={"X-Filename": "sketch.png"})
    pics = b["images"]
    assert [p["file"].rsplit(".", 1)[1] for p in pics] == ["jpg", "png"] and all(p["file"].startswith("media/images/ideas/") for p in pics)
    assert max(image_size(ctx["data"] / pics[0]["file"])) == 1600
    assert image_size(ctx["data"] / pics[1]["file"]) == (500, 500), "small pictures must not be enlarged"
    st, body = call("GET", "/user-data/" + pics[1]["file"])
    assert st == 200 and body[:4] == b"\x89PNG"
    st, _ = call("POST", f"/api/ideas/{b['id']}/images", raw=b"nope", headers={"X-Filename": "x.jpg"})
    assert st == 400
    b = ok(f"/api/ideas/{b['id']}/images/{pics[0]['id']}", {"caption": "colour mood"})
    assert b["images"][0]["caption"] == "colour mood"
    b = ok(f"/api/ideas/{b['id']}/images/{pics[0]['id']}", method="DELETE")
    assert len(b["images"]) == 1 and not (ctx["data"] / pics[0]["file"]).exists()
    # (code review 2026-12-08 #6) it went to Recently deleted, and restoring it puts it back in the idea (caption and all)
    it = next(x for x in ok("/api/bin", method="GET")["items"] if x["kind"] == "idea-picture" and x["meta"]["idea"] == b["id"])
    assert it["files"] == [pics[0]["file"]] and it["meta"]["picture"]["caption"] == "colour mood" and "colour mood" in it["name"], it
    ok("/api/bin/restore", {"ids": [it["id"]]})
    back = next(i for i in state()["ideas"] if i["id"] == b["id"])
    assert [x["id"] for x in back["images"]] == [pics[1]["id"], pics[0]["id"]] and back["images"][1]["caption"] == "colour mood" and (ctx["data"] / pics[0]["file"]).exists(), back["images"]
    b = ok(f"/api/ideas/{b['id']}/images/{pics[0]['id']}", method="DELETE")   # and off again, for what follows
    assert len(b["images"]) == 1 and not (ctx["data"] / pics[0]["file"]).exists()
    # edit and pin; pinned ideas come first
    b = ok(f"/api/ideas/{b['id']}", {"title": "Snow leopard series", "text": "Three parts: hunt, cubs, winter.", "pinned": True})
    order = [i["id"] for i in state()["ideas"]]
    assert order.index(b["id"]) < order.index(a["id"])
    # turn into a script-only video
    st, d = call("POST", f"/api/ideas/{a['id']}/to-video", {})
    assert st == 400   # no project chosen, none linked
    r = ok(f"/api/ideas/{b['id']}/to-video", {"prompts": ["cub in the snow"]})
    assert r["phase"] == "script" and r["project_id"] == "cinematic-nature" and r["title"] == "Snow leopard series"
    assert r["script"] == "Three parts: hunt, cubs, winter." and [c["prompt"] for c in r["clips"]] == ["cub in the snow"]
    assert next(i for i in state()["ideas"] if i["id"] == b["id"])["videos"] == [r["id"]]
    ok(f"/api/reels/{r['id']}", method="DELETE")
    # delete removes the idea's file and pictures
    left = ctx["data"] / b["images"][0]["file"]
    ok(f"/api/ideas/{b['id']}", method="DELETE")
    assert not left.exists() and not (ctx["data"] / "work" / "ideas" / f"{b['id']}.json").exists()
    st, _ = call("POST", f"/api/ideas/{b['id']}", {"title": "x"})
    assert st == 404
    ok(f"/api/ideas/{a['id']}", method="DELETE")


def t_openverse(ctx):
    """Openverse: searching (safe licences by default), saving into Connections → Audio with licence and credit, once;
    a licence with limits only when allowed; and audio and pictures as template settings."""
    assert call("GET", "/api/openverse/search?q=")[0] == 400
    d = ok("/api/openverse/search?q=flute&category=music", method="GET")
    assert [x["title"] for x in d["results"]] == ["Calm Flute"] and d["results"][0]["safe"] and d["results"][0]["duration"] == 2.0, d
    assert any("license=cc0,pdm,by" in u and "category=music" in u for u in FakeOpenverse.SEEN), FakeOpenverse.SEEN
    ok("/api/openverse/search?q=flute&source=jamendo,ccmixter&extension=mp3&license_type=commercial,modification", method="GET")
    assert "source=jamendo%2Cccmixter" in FakeOpenverse.SEEN[-1] and "extension=mp3" in FakeOpenverse.SEEN[-1] and "license_type=commercial,modification" in FakeOpenverse.SEEN[-1], FakeOpenverse.SEEN[-1]
    assert "extension=mp3,mp32" in FakeOpenverse.SEEN[-1]   # Jamendo's MP3s are "mp32" on Openverse
    ok("/api/openverse/search?q=whoosh&category=sound_effect&source=freesound", method="GET")
    assert "category=" not in FakeOpenverse.SEEN[-1] and "source=freesound" in FakeOpenverse.SEEN[-1], FakeOpenverse.SEEN[-1]   # Freesound has no categories there
    for ours, theirs in (("short", "length=shortest"), ("medium", "length=short"), ("long", "length=medium,long")):   # Openverse's own groups (2026-12-01)
        ok(f"/api/openverse/search?q=rain&source=freesound&length={ours}", method="GET")
        assert theirs in FakeOpenverse.SEEN[-1] and (ours != "short" or "length=short&" not in FakeOpenverse.SEEN[-1] + "&"), (ours, FakeOpenverse.SEEN[-1])
    for bad in ("source=" + urllib.parse.quote("a b"), "license_type=free", "extension=" + urllib.parse.quote("m p3")):
        assert call("GET", "/api/openverse/search?q=flute&" + bad)[0] == 400, bad
    # pictures: searched with their own filters, saved into your images with licence, credit and tags
    d = ok("/api/openverse/images/search?q=planet&category=illustration&aspect_ratio=tall&size=large&extension=png", method="GET")
    u = FakeOpenverse.SEEN[-1]
    assert u.startswith("/v1/images/?") and all(w in u for w in ("category=illustration", "aspect_ratio=tall", "size=large", "license=cc0,pdm,by", "mature=false")), u
    pic = d["results"][0]
    assert pic["width"] == 1080 and pic["height"] == 1920 and {"name": "blue", "accuracy": 0.91} in pic["tags"] and pic["safe"], pic
    im = ok("/api/openverse/images/save", {"id": pic["id"], "tags": "planet, place"})
    assert not im["existing"] and im["image"]["license"] == "by" and im["image"]["source"] == "openverse" and "openverse" not in im["image"]["tags"] and "planet" in im["image"]["tags"] and "Pic Maker" in im["image"]["credit"], im
    assert ok("/api/openverse/images/save", {"id": pic["id"]})["existing"]
    assert call("POST", "/api/openverse/images/save", {"id": "../x"})[0] == 400
    assert ok("/api/openverse/related?kind=images&id=" + pic["id"], method="GET")["results"][0]["id"] == pic["id"]
    assert ok("/api/openverse/related?kind=audio&id=aaaaaaaa-1111-2222-3333-444444444444", method="GET")["results"][0]["title"] == "Calm Flute"
    ok(f"/api/images/{im['image']['id']}", method="DELETE")
    d = ok("/api/openverse/search?q=flute&all=1", method="GET")
    nc = next(x for x in d["results"] if x["license"] == "by-nc")
    assert not nc["safe"] and "Non-commercial" in nc["warning"]
    assert call("POST", "/api/openverse/save", {"id": "../../etc"})[0] == 400
    assert call("POST", "/api/openverse/save", {"id": nc["id"]})[0] == 400   # limits: only when allowed
    a = ok("/api/openverse/save", {"id": "aaaaaaaa-1111-2222-3333-444444444444"})
    au = a["audio"]
    assert au.get("tags") == [] and au["source"] == "openverse", au   # where it came from is its source, not a tag
    assert not a["existing"] and au["license"] == "by" and au["source"] == "openverse" and "Test Artist" in au["credit"] and au["duration"] > 1.5, au
    assert call("GET", "/" + urllib.parse.quote(au["url"]))[0] == 200
    assert ok("/api/openverse/save", {"id": "aaaaaaaa-1111-2222-3333-444444444444"})["existing"]   # once only
    b = ok("/api/openverse/save", {"id": nc["id"], "allow": True, "kind": "effect"})["audio"]
    assert b["kind"] == "effect" and "Non-commercial" in b["license_warning"]
    assert au["file"].endswith(".mp3")   # Openverse called it "mp32"
    c = ok("/api/openverse/save", {"id": "cccccccc-1111-2222-3333-444444444444"})["audio"]   # an AIFF: made into an MP3
    assert c["file"].endswith(".mp3") and c["duration"] > 1.5 and c["license"] == "cc0", c
    ok(f"/api/audio/{c['id']}", method="DELETE")
    assert sum(1 for x in state()["audio"] if x.get("openverse_id")) == 2
    # a template's Sound block plays one of your tracks; a background shows one of your pictures
    pic = ctx["data"].parent / "bgpic.png"
    subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", "color=c=purple:s=90x160", "-frames:v", "1", str(pic)], check=True)
    st_, im = call("POST", "/api/images/upload?name=Backdrop", raw=pic.read_bytes(), headers={"X-Filename": "bgpic.png"})
    assert st_ == 200, im
    assert call("POST", "/api/templates", {"from": "story-card", "name": "Bad track", "settings": {"sound": {"track": "aud-nope"}}})[0] == 400
    assert call("POST", "/api/templates", {"from": "story-card", "name": "Bad pic", "settings": {"background": {"picture": "img-nope"}}})[0] == 400
    t = ok("/api/templates", {"from": "story-card", "name": "With my media", "settings": {"sound": {"track": au["id"]}, "background": {"picture": im["id"]}}})
    assert t["settings"]["sound"]["track"] == au["id"] and t["settings"]["background"]["picture"] == im["id"]
    ok(f"/api/templates/{t['id']}", method="DELETE")
    for x in (au, b):
        ok(f"/api/audio/{x['id']}", method="DELETE")
    ok(f"/api/images/{im['id']}", method="DELETE")
    assert any(s_["id"] == "openverse" and s_["kind"] == "audio" and not (s_.get("limit") or {}).get("count") for s_ in state()["sites"])


def t_svg_images(ctx):
    """SVG and code images: pasted or uploaded SVG kept as it is but cleaned of anything that could run, tags, rigged
    characters recognised, served with a no-scripts policy, and usable as a story item's picture."""
    bad = '<svg xmlns="http://www.w3.org/2000/svg"><script>alert(1)</script><rect onclick="x()" width="5" height="5" fill="url(http://evil.example/x)"/><a href="javascript:alert(2)"><text>x</text></a><foreignObject><div>x</div></foreignObject></svg>'
    for b in ({"name": "", "svg": RIGGED}, {"name": "x", "svg": "<html></html>"}, {"name": "x", "svg": RIGGED, "tags": ["a" * 31]}, {"name": "x", "svg": RIGGED, "tags": [str(i) for i in range(13)]}):
        assert call("POST", "/api/images/code", b)[0] == 400, b
    d = ok("/api/images/code", {"name": "Bad one", "svg": bad, "tags": "Thing,  prop , thing"})
    text = (ctx["data"] / d["file"]).read_text()
    for gone in ("<script", "onclick", "javascript:", "evil.example", "foreignObject"):
        assert gone not in text, (gone, text)
    assert d["kind"] == "svg" and d["tags"] == ["thing", "prop"] and not d.get("rig") and d["file"].startswith("media/images/library/") and d["file"].endswith(".svg"), d
    r = urllib.request.urlopen(f"{B}/user-data/{d['file']}")
    assert r.headers["Content-Type"] == "image/svg+xml" and "default-src 'none'" in r.headers["Content-Security-Policy"]
    # (code review 2026-12-08 #2) a processing instruction or CDATA block can't carry a tag through, nor a handler after a "/"
    pi = ('<svg xmlns="http://www.w3.org/2000/svg"><?x a="><img src=&quot;x&quot;/onerror=document.body.dataset.pwned=1>"?>'
          '<style><![CDATA[rect{fill:red} </style><img src=x onerror=alert(3)>]]></style><rect/onload=alert(4) width="5" height="5"/></svg>')
    t = (ctx["data"] / ok("/api/images/code", {"name": "PI one", "svg": pi})["file"]).read_text()
    for gone in ("<?", "<img", "onerror", "onload", "CDATA"):
        assert gone not in t, (gone, t)
    assert "rect{fill:red}" in t and "&lt;img" in t and "<rect" in t, t
    c = ok("/api/images/code", {"name": "Rigged one", "svg": RIGGED, "tags": ["character", "rigged"]})
    assert c["rig"] == ["leg-l", "head", "eyes", "mouth-closed", "mouth-open"], c
    kept = (ctx["data"] / c["file"]).read_text()
    assert 'data-pivot="100 146"' in kept and "url(#skin)" in kept and 'style="opacity:0"' in kept, kept
    ok(f"/api/images/{c['id']}", {"tags": "character, kid"})
    assert next(x for x in state()["images"] if x["id"] == c["id"])["tags"] == ["character", "kid"]   # the "rigged" tag is given when it's added; the owner may take it off
    # an uploaded .svg file is kept as SVG (never turned into a JPEG)
    st_, up = call("POST", "/api/images/upload?name=Up&tags=place", raw=RIGGED.encode(), headers={"X-Filename": "up.svg"})
    assert st_ == 200 and up["file"].endswith(".svg") and up["tags"] == ["place", "rigged"] and up["rig"], up
    # a story item takes one of your images as its picture (an SVG stays an SVG)
    p = ok("/api/projects", {"name": "SVG story", "topic": "t", "site": "kling", "format": "vertical"})
    rr = ok("/api/reels", {"project_id": p["id"], "title": "S", "prompts": [{"visual": "x", "characters": ["Meera"]}]})
    item = reel(rr["id"])["images"][0]
    assert call("POST", f"/api/reels/{rr['id']}/images/{item['id']}/image?from_image=nope", {})[0] == 400
    ok(f"/api/reels/{rr['id']}/images/{item['id']}/image?from_image={c['id']}", {})
    pic = reel(rr["id"])["images"][0]["image"]
    assert pic.endswith(".svg") and "ps-mouth-open" in (ctx["data"] / pic).read_text(), pic
    # a scene's own pictures (Clip tab → Pictures in this scene): checked, used by its template check and its spec
    cid = reel(rr["id"])["clips"][0]["id"]
    base = f"/api/reels/{rr['id']}/clips/{cid}"
    for bad in ({"images": {"place": "img-nope"}}, {"images": {"characters": "x"}}, {"images": {"sky": c["id"]}},
                {"images": {"characters": [c["id"]] * 21}}, {"images": {"things": ["img-nope"]}}, {"images": "x"}):
        assert call("POST", base, bad)[0] == 400, bad
    own_for(base, pics=[up["id"], c["id"], d["id"]])
    ok(base, {"template": "Talking character", "images": {"place": up["id"], "characters": [c["id"]], "things": [d["id"]]}})
    cl = reel(rr["id"])["clips"][0]
    assert cl["images"] == {"place": up["id"], "characters": [c["id"]], "things": [d["id"]]} and cl["template_check"] == [], cl
    spec = ok(base + "/template-spec", method="GET")["scene"]
    assert spec["characters"][0]["name"] == "Rigged one" and spec["places"][0]["picture"].endswith(".svg") and spec["things"][0]["name"] == "Bad one", spec
    # a thing's own size in this scene (50–200 %); all 100 = as the template says, so not kept
    for bad in ({"thing_sizes": [40]}, {"thing_sizes": [100] * 31}, {"thing_sizes": "big"}, {"thing_sizes": ["x"]}):
        assert call("POST", base, {"images": {"things": [d["id"]], **bad}})[0] == 400, bad
    assert call("POST", base, {"images": {"things": [d["id"]] * 31}})[0] == 400   # at most 30 things (spread out as best they fit)
    ok(base, {"images": {"things": [d["id"]] * 10, "thing_sizes": [100, 80, 80, 80, 120, 90, 90, 90, 90, 90]}})
    ok(base, {"images": {"things": [d["id"]], "thing_sizes": [150]}})
    assert reel(rr["id"])["clips"][0]["images"] == {"things": [d["id"]], "thing_sizes": [150]}
    ok(base, {"images": {"thing_sizes": [100, 100, 100]}})
    assert "images" not in reel(rr["id"])["clips"][0]
    ok(base, {"images": {"thing_sizes": [100, 125]}})   # with the story's things
    assert reel(rr["id"])["clips"][0]["images"] == {"thing_sizes": [100, 125]}
    # where an image's drawing really is (measured by the page), kept with it; checked; null takes it away
    for bad in ({"x": -0.1, "y": 0, "w": 0.5, "h": 0.5, "ar": 1}, {"x": 0.8, "y": 0, "w": 0.5, "h": 0.5, "ar": 1}, {"x": 0, "y": 0, "w": 0, "h": 0.5, "ar": 1}, {"x": 0, "y": 0, "w": 0.5, "h": 0.5, "ar": 0}):
        assert call("POST", f"/api/images/{d['id']}", {"fit": bad})[0] == 400, bad
    ok(f"/api/images/{d['id']}", {"fit": {"x": 0.1, "y": 0.2, "w": 0.6, "h": 0.5, "ar": 1.5, "v": 1}})
    assert next(x for x in state()["images"] if x["id"] == d["id"])["fit"] == {"x": 0.1, "y": 0.2, "w": 0.6, "h": 0.5, "ar": 1.5, "v": 1}
    ok(f"/api/images/{d['id']}", {"fit": None})
    assert "fit" not in next(x for x in state()["images"] if x["id"] == d["id"])
    ok(base, {"images": {}})
    assert "images" not in reel(rr["id"])["clips"][0]
    ok(base, {"pictures": {"thing_sizes": [100, 90]}})   # the older name still works
    assert reel(rr["id"])["clips"][0]["images"] == {"thing_sizes": [100, 90]} and "pictures" not in reel(rr["id"])["clips"][0]
    ok(base, {"images": {}})
    ok(f"/api/reels/{rr['id']}", method="DELETE")
    ok(f"/api/projects/{p['id']}", method="DELETE")
    for x in (d, c, up):
        ok(f"/api/images/{x['id']}", method="DELETE")
    assert not (ctx["data"] / c["file"]).exists()
    # the built-in character blocks that move a rigged character
    BL = {b["id"]: b for b in state()["templates"]["blocks"]}
    assert {"talking", "wave-hello", "walk-in"} <= set(BL) and all(BL[k]["instruction"] for k in ("talking", "wave-hello", "walk-in"))
    assert any(t["id"] == "talking-character" for t in state()["templates"]["templates"])


def t_videos(ctx):
    """Catalog → Videos: uploads and Commons videos kept at the quality asked for (short side), without sound, only the
    part kept, with a still; Commons' smallest good-enough copy is downloaded; project and video Videos lists; a scene's
    bg (video, start, motion) checked; export/import by name; delete asks when used, then Recently deleted."""
    wide = ctx["videos"]["wide"]
    assert call("POST", "/api/videos/upload?quality=999", raw=wide.read_bytes(), headers={"X-Filename": "w.mp4"})[0] == 400
    assert call("POST", "/api/videos/upload?quality=480&length=9999", raw=wide.read_bytes(), headers={"X-Filename": "w.mp4"})[0] == 400
    assert call("POST", "/api/videos/upload", raw=b"not a video", headers={"X-Filename": "w.txt"})[0] == 400
    v = ok_raw("/api/videos/upload?name=Waves&quality=360&start=0.5&length=1.5&tags=sea", wide)
    assert v["id"].startswith("vid-") and v["quality"] == "360" and v["height"] == 360 and v["width"] == 640, v
    assert abs(v["duration"] - 1.5) < 0.2 and v["tags"] == ["sea"] and v["source"] == "upload" and v["poster_url"].endswith(".jpg"), v
    f = ctx["data"] / v["file"].replace("media/", "media/", 1)
    assert f.is_file() and probe(f, "stream=codec_type") == "video", probe(f, "stream=codec_type")   # no sound kept
    assert call("GET", "/" + urllib.parse.quote(v["url"]))[0] == 200 and call("GET", "/" + urllib.parse.quote(v["poster_url"]))[0] == 200
    full = ok_raw("/api/videos/upload?name=Waves%20full&quality=original", wide)
    assert full["height"] == 720 and abs(full["duration"] - 3) < 0.3, full
    assert {x["id"] for x in state()["videos"]} >= {v["id"], full["id"]} and state()["video_qualities"][0] == "original"
    ok(f"/api/videos/{v['id']}", {"name": "Sea waves", "tags": "sea, calm"})
    assert next(x for x in state()["videos"] if x["id"] == v["id"])["tags"] == ["sea", "calm"]
    # Commons videos: searched as videos, saved at a quality (its 360p copy is downloaded, not the 720p original)
    d = ok("/api/commons/search?q=clouds&type=video", method="GET")
    names = [x["title"] for x in d["results"]]
    assert names == ["File:Clouds timelapse.webm"] and d["hidden"] == 1, d   # share-alike only when asked
    x = d["results"][0]
    assert x["duration"] == 3.0 and x["sizes"] == [360, 480, 720], x
    FakeCommons.SEEN.clear()
    cv = ok("/api/videos/commons", {"title": x["title"], "quality": "360", "length": 2})["video"]
    assert any(p.endswith(".360p.vp9.webm") for p in FakeCommons.SEEN) and not any(p.endswith("Clouds_timelapse.webm") for p in FakeCommons.SEEN), FakeCommons.SEEN
    assert cv["license"] == "cc0" and cv["height"] == 360 and cv["source"] == "commons" and "wikimedia commons" not in cv["tags"] and abs(cv["duration"] - 2) < 0.2, cv
    assert ok("/api/videos/commons", {"title": x["title"], "quality": "360", "length": 2})["existing"] is True
    FakeCommons.SEEN.clear()
    ok("/api/videos/commons", {"title": x["title"], "quality": "1080"})   # more than it has: its biggest copy, not the original
    assert any(p.endswith(".720p.vp9.webm") for p in FakeCommons.SEEN), FakeCommons.SEEN
    assert call("POST", "/api/videos/commons", {"title": "File:Share sea.webm"})[0] == 400   # share-alike asks first
    assert call("POST", "/api/videos/commons", {"title": x["title"], "quality": "4k"})[0] == 400
    # a project's and a video's Videos lists; a scene's background
    p = ok("/api/projects", {"name": "Bg project", "topic": "t", "site": "kling", "format": "vertical", "videos": [v["id"]]})
    assert [x["video"] for x in p["videos"]] == [v["id"]] and p["videos"][0]["id"].startswith("v-"), p["videos"]   # a list of ids becomes video cards
    assert call("POST", "/api/projects", {"id": p["id"], "videos": ["vid-nope"]})[0] == 400
    r = new_reel(p["id"], "Bg video", ("a", "b"))
    ok(f"/api/reels/{r['id']}", {"videos": [cv["id"]]})
    assert [x["video"] for x in reel(r["id"])["videos"]] == [cv["id"]]
    c0 = r["clips"][0]["id"]
    for bad in ({"video": "vid-nope"}, {"motion": "spin"}, {"motion": ["snow", "spin"]}, {"motion": ["snow", "rain", "fog", "stars", "dust", "rays", "glow"]}, {"start": -1}, {"colour": 1}, "x"):
        assert call("POST", f"/api/reels/{r['id']}/clips/{c0}", {"bg": bad})[0] == 400, bad
    c = ok(f"/api/reels/{r['id']}/clips/{c0}", {"bg": {"video": v["id"], "start": 0.25}})
    assert c["bg"] == {"video": v["id"], "start": 0.25}, c
    c1 = r["clips"][1]["id"]
    assert ok(f"/api/reels/{r['id']}/clips/{c1}", {"bg": {"motion": "particles"}})["bg"] == {"motion": ["particles"]}   # one, or several at once
    assert ok(f"/api/reels/{r['id']}/clips/{c1}", {"bg": {"motion": ["snow", "fireflies", "parallax", "snow"]}})["bg"] == {"motion": ["snow", "fireflies", "parallax"]}
    assert "bg" not in ok(f"/api/reels/{r['id']}/clips/{c1}", {"bg": {}})
    # export names them; import takes names
    ex = ok(f"/api/reels/{r['id']}/export", method="GET")
    assert [x["video"] for x in ex["videos"]] == [cv["id"]] and ex["scenes"][0]["bg"]["video"] == "Sea waves", ex["videos"]   # cards; two saved at two qualities share a name: by id
    doc = {"videos": ["Sea waves", "No such video"], "scenes": [{"id": c0, "bg": {"video": "Waves full", "start": 1}}, {"id": c1, "bg": {"motion": "clouds"}}]}
    imp = ok(f"/api/reels/{r['id']}/import", {"doc": doc, "apply": True})
    assert any("No such video" in i["where"] for i in imp["issues"]), imp["issues"]
    rr = reel(r["id"])
    # (2026-12-01) a scene only uses the video's or project's own videos: "Waves full" was asked about and added (the default)
    assert any(i["id"] == "scenes[0].bg.video.own" and i["chosen"] == "add" for i in imp["issues"]), imp["issues"]
    assert [x["video"] for x in rr["videos"]] == [v["id"], full["id"]] and rr["clips"][0]["bg"] == {"video": full["id"], "start": 1} and rr["clips"][1]["bg"] == {"motion": ["clouds"]}, rr["clips"]
    # deleting a video that's used asks first; then it goes to Recently deleted and can come back
    st_, d = call("DELETE", f"/api/videos/{v['id']}")
    assert st_ == 409 and "Bg project" in d["error"], d
    ok(f"/api/videos/{v['id']}?force=1", method="DELETE")
    assert v["id"] not in {x["id"] for x in state()["videos"]} and not f.exists()
    item = next(x for x in ok("/api/bin", method="GET")["items"] if x["meta"].get("id") == v["id"])
    assert item["kind"] == "catalog-video"
    ok("/api/bin/restore", {"ids": [item["id"]]})
    assert v["id"] in {x["id"] for x in state()["videos"]} and f.is_file()


def t_media_details(ctx):
    """Catalog details for pictures, sounds and videos: description, source, aliases (a search saved from adds one; old
    source tags taken off); Remove background (a local model at once, a website waited for or added by hand) kept as a
    hidden picture; Accuracy score (a local scorer, or a website's pasted answer); sample instructions; the agents guide."""
    import socket
    def free_port():
        with socket.socket() as so:
            so.bind(("127.0.0.1", 0)); return so.getsockname()[1]
    pic = ctx["data"].parent / "md.jpg"
    subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", "color=c=green:s=200x150", "-frames:v", "1", str(pic)], check=True)
    im = ok_raw("/api/images/upload?name=Green%20field", pic)
    for bad in ({"description": "x" * 2001}, {"aliases": ["y" * 101]}, {"aliases": [f"a{i}" for i in range(31)]}, {"source": "z" * 121}):
        assert call("POST", f"/api/images/{im['id']}", bad)[0] == 400, bad
    d = ok(f"/api/images/{im['id']}", {"description": "A plain green field", "source": "my camera", "aliases": "meadow, grass\nMeadow"})
    assert d["description"] == "A plain green field" and d["source"] == "my camera" and d["aliases"] == ["meadow", "grass"], d
    au = ok_raw("/api/audio/upload?name=Beep", ctx["data"].parent / "ov.mp3") if (ctx["data"].parent / "ov.mp3").exists() else None
    if au:
        assert ok(f"/api/audio/{au['id']}", {"description": "a beep", "aliases": ["tone"]})["aliases"] == ["tone"]
    vid = ok_raw("/api/videos/upload?name=Clip&quality=360", ctx["videos"]["wide"])
    assert ok(f"/api/videos/{vid['id']}", {"description": "test bars", "aliases": ["bars"]})["description"] == "test bars"
    # a search it was saved from becomes an alias; the source is a field, not a tag
    sv = ok("/api/commons/save", {"title": "File:Moon drawing.svg", "q": "full moon"})["image"]
    assert sv["aliases"] == ["full moon"] and sv["source"] == "commons" and "wikimedia commons" not in sv["tags"], sv
    idx = json.loads((ctx["data"] / "media" / "image-index.json").read_text())
    assert next(x for x in idx["images"] if x["id"] == sv["id"])["aliases"] == ["full moon"]
    # Remove background with a model on this Mac: kept as a hidden picture beside it
    folder = ctx["data"] / "models" / "stand-in-md"
    folder.mkdir(parents=True, exist_ok=True)
    (folder / "serve.py").write_text(STAND_IN_HOST)
    base = {"type": "service", "start": f"{sys.executable} serve.py --port {{port}}", "health": "/health", "idle_minutes": 10, "start_timeout": 30, "folder": "stand-in-md"}
    cut = ok("/api/local-models", {**base, "name": "Stand-in remover", "role": "cutout", "port": free_port()})
    assert call("POST", f"/api/images/{im['id']}/cutout", {"via": "nope"})[0] == 400
    cd = ok(f"/api/images/{im['id']}/cutout", {"via": cut["id"]})   # (2026-12-03) kept as its variant "No background"
    c = next(v for v in cd["image"]["variants"] if v["id"] == cd["variant"])
    assert cd["image"]["id"] == im["id"] and c["name"] == "No background" and c["transparent"] is True and c["cutout_by"] == cut["id"] and c["source"] == "background removal: Stand-in remover", c
    assert not [x for x in state()["images"] if x.get("parent") == im["id"]]   # no separate hidden picture
    # with a website: it waits for the next picture from it, or one added by hand
    site = next(x for x in state()["sites"] if x["kind"] == "background-removal" and x.get("type") == "website" and not x.get("local"))
    w = ok(f"/api/images/{im['id']}/cutout", {"via": site["id"]})
    assert w["waiting"] is True and w["url"].startswith("http") and w["image"]["cutout_wait"]["site"] == site["id"], w
    png = ctx["data"].parent / "md.png"
    subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", "color=c=black@0.0:s=60x60,format=rgba", "-frames:v", "1", str(png)], check=True)
    st_, up = call("POST", f"/api/images/{im['id']}/cutout/upload", raw=png.read_bytes(), headers={"X-Filename": "cut.png"})
    upv = next(v for v in up["image"]["variants"] if v["id"] == up["variant"]) if st_ == 200 else up
    assert st_ == 200 and upv["name"] == "No background 2" and upv["source"] == "background removal: " + site["name"], up
    assert "cutout_wait" not in next(x for x in state()["images"] if x["id"] == im["id"])
    # Accuracy score: a scorer on this Mac, then a website's answer pasted in
    sc = ok("/api/local-models", {**base, "name": "Stand-in scorer", "role": "score", "port": free_port()})
    r = ok(f"/api/images/{im['id']}/score", {"via": sc["id"]})
    assert r["score"]["score"] == 0.73 and r["score"]["sent"] == {"title": "Green field", "description": "A plain green field"} and "words" in r["score"]["output"], r
    ws = next(x for x in state()["sites"] if x["kind"] == "scoring" and not x.get("local") and "video" in x["media"])   # a scorer for videos
    assert call("POST", f"/api/videos/{vid['id']}/score", {"via": ws["id"]})[0] == 400   # paste what it said
    r = ok(f"/api/videos/{vid['id']}/score", {"via": ws["id"], "output": "CLIP score: 31.4"})
    assert r["score"]["score"] == 31.4 and r["accuracy"][0]["by_name"] == ws["name"], r
    assert call("POST", f"/api/images/{im['id']}/score", {"via": cut["id"]})[0] == 400   # not a scorer
    assert len(next(x for x in state()["images"] if x["id"] == im["id"])["accuracy"]) == 1
    for m in (cut, sc):
        ok(f"/api/local-models/{m['id']}/stop"); ok(f"/api/local-models/{m['id']}", method="DELETE")
    # what scorers and removers work on (Connections → Video / Image / Audio based): from the line's name, its note, or the owner's choice
    sites = {x["name"]: x for x in state()["sites"]}
    assert sites["CLIPScore"]["media"] == ["image"] and sites["VBench Leaderboard"]["media"] == ["video"] and sites["Audiobox Aesthetics"]["media"] == ["audio"], [sites[n]["media"] for n in ("CLIPScore", "VBench Leaderboard", "Audiobox Aesthetics")]
    assert sites["Hugging Face Spaces API"]["media"] == ["image", "video", "audio"] and sites["remove.bg"]["media"] == ["image"]
    vr = [x for x in state()["sites"] if x["kind"] == "background-removal" and x["media"] == ["video"]]
    assert vr, "video background removers"
    assert call("POST", f"/api/images/{im['id']}/cutout", {"via": vr[0]["id"]})[0] == 400   # a video remover, not for pictures
    assert call("POST", f"/api/images/{im['id']}/score", {"via": sites["VBench Leaderboard"]["id"], "output": "1"})[0] == 400   # scores videos, not pictures
    assert ok(f"/api/images/{im['id']}/score", {"via": sites["Hugging Face Spaces API"]["id"], "output": "0.5"})["score"]["score"] == 0.5
    own = ok("/api/sites", {"name": "TEST my audio scorer (delete me)", "url": "https://example.org/score", "kind": "scoring", "media": "audio"})
    assert own["media"] == ["audio"] and next(x for x in state()["sites"] if x["id"] == own["id"])["media"] == ["audio"]
    assert call("POST", "/api/sites", {"name": "TEST bad (delete me)", "url": "https://example.org/x", "kind": "scoring", "media": "smell"})[0] == 400
    ok(f"/api/sites/{own['id']}", method="DELETE")
    lmv = ok("/api/local-models", {**base, "name": "Stand-in video remover", "role": "cutout", "port": free_port(), "media": ["video"]})
    assert lmv["media"] == ["video"] and next(x for x in state()["sites"] if x["id"] == lmv["id"])["media"] == ["video"]
    assert call("POST", f"/api/images/{im['id']}/cutout", {"via": lmv["id"]})[0] == 400
    ok(f"/api/local-models/{lmv['id']}", method="DELETE")
    # hidden: pictures, sounds and videos alike
    for kind, item in (("images", im), ("videos", vid)) + ((("audio", au),) if au else ()):
        assert ok(f"/api/{kind}/{item['id']}", {"hidden": True})["hidden"] is True
        assert "hidden" not in ok(f"/api/{kind}/{item['id']}", {"hidden": False})
    # sample instructions and the agents guide (the agents/ folder, main.md first)
    smp = ok("/api/instructions/samples", method="GET")["samples"]
    assert len(smp) >= 20 and all(x["title"] and x["text"] and x["group"] for x in smp), smp[:2]
    ok("/api/instructions", {"title": smp[0]["title"], "text": smp[0]["text"], "group": smp[0]["group"], "by": "sample"})
    assert next(x for x in ok("/api/instructions/samples", method="GET")["samples"] if x["title"] == smp[0]["title"])["have"] is True
    g = ok("/api/docs/agents", method="GET")
    assert g["files"][:3] == ["main.md", "user-instructions.md", "rules.md"] and g["text"].startswith("# Pixel Studios: guide for AI agents (start here)"), g["files"]
    assert "sample-user-instructions.md" in g["files"] and "## Rules" in g["text"]
