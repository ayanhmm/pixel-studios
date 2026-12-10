"""Test groups: golden_f2."""
import json
import os
from pathlib import Path

from areas.imports.test_import import _gf2_diff, _gf2_norm
from helpers.base import ROOT, call, new_reel, ok, reel, state
from helpers.shared_2 import ok_raw


def t_golden_f2(ctx):
    """Golden answers, captured from the code before the F2 refactor: POST /api/projects (a rich new project, every
    check's 400 message, an edit that freezes an existing video's settings) and the JSON imports (a video's, a new
    video's and a new project's: summaries, every issue with its choices, and what an import makes). Any change is a
    regression. Set PS_GOLDEN_CAPTURE=<file> to write the answers instead of checking them."""
    got = {}
    SQ = '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 10 10"><rect width="10" height="10" fill="#c93"/></svg>'
    hero = ok("/api/images/code", {"name": "Gf2 Hero", "svg": SQ, "tags": "character"})
    prop = ok("/api/images/code", {"name": "Gf2 Prop", "svg": SQ, "tags": "thing"})
    scape = ok("/api/images/code", {"name": "Gf2 Scape", "svg": SQ, "tags": "place"})
    twin1 = ok("/api/images/code", {"name": "Gf2 Twin", "svg": SQ, "tags": "thing"})
    twin2 = ok("/api/images/code", {"name": "Gf2 Twin", "svg": SQ, "tags": "thing"})
    snd = ctx["data"].parent / "ov.mp3"
    tune = ok_raw("/api/audio/upload?kind=music&name=Gf2%20Tune", snd)
    pop = ok_raw("/api/audio/upload?kind=effect&name=Gf2%20Pop", snd)
    sky = ok_raw("/api/videos/upload?name=Gf2%20Sky&quality=360", ctx["videos"]["wide"])
    mark = ok("/api/watermarks", {"name": "Gf2 Handle", "kind": "text", "text": "@gf2", "color": "#ff3366"})
    style = ok("/api/styles", {"header": "Gf2 Tone", "title": "Gf2 Calm", "text": "Speak calmly."})
    named = {hero["id"]: "<hero>", prop["id"]: "<prop>", scape["id"]: "<scape>", twin1["id"]: "<twin1>", twin2["id"]: "<twin2>",
             tune["id"]: "<tune>", pop["id"]: "<pop>", sky["id"]: "<sky>", mark["id"]: "<mark>", style["id"]: "<style>"}
    norm = lambda d: _gf2_norm(d, named)
    sites = state()["sites"]
    cap_site = next(s["id"] for s in sites if s["kind"] == "captions")
    other_site = next(s["id"] for s in sites if s["kind"] not in ("video", "clipping", "render", "captions"))

    # ---- (a) POST /api/projects
    rich = {"name": "Gf2 Rich project", "topic": "golden things", "description": "A project with everything", "folder": "Gf2 Folder/Sub",
            "site": "kling", "source_url": "https://example.com/src", "credit": "Gf2 credit", "clip_length": 6, "format": "vertical",
            "prompt_prefix": "cinematic, ", "prompt_suffix": ", 4k", "caption_template": "{title} #gf2", "color": "#33aa77",
            "crop": {"top": 5, "bottom": 5, "left": 0, "right": 0},
            "crops": [{"shape": "square", "preset": "ig-post-square", "top": 2, "bottom": 2}, {"shape": "custom", "width": 1000, "height": 500, "name": "Gf2 wide", "id": "gf2-wide", "lock": True},
                      {"shape": "pin", "name": ""}],
            "brand": {"mark": mark["id"], "x": 85, "y": 90, "size": 20, "opacity": 100},
            "yt_thumb_style": {"color": "#ffcc00", "place": "top", "auto": True}, "times": [{"from": 0, "to": 0.5}, {"from": 1, "to": 0, "end": True}],
            "audio": {"mode": "music", "pool": [tune["id"]], "volume": 80, "fade_in": 0.5, "fade_out": 0.5, "loop": True},
            "caption_site": cap_site, "thumb_mode": "pool", "thumb_pool": [hero["id"], prop["id"]],
            "yt_title_template": "{title} | Gf2", "yt_description_template": "About {title}", "yt_tags": "gf2, golden", "yt_privacy": "unlisted",
            "yt_category": "22", "yt_made_for_kids": False, "yt_synthetic": True, "accounts": {"instagram": [], "youtube": []},
            "language": "hinglish", "subtitles": True, "template": "story-card", "voice_style": "plain",
            "templates": ["Talking character"], "voices": [{"name": "Narrator", "voice": "hf_alpha", "speed": 1.1, "default": True}, {"name": "Kid", "style": "expressive", "language": "hi"}],
            "audios": [tune["id"], pop["id"], tune["id"]], "videos": [sky["id"]], "styles": {"Gf2 Tone": style["id"]},
            "emotions": {"hopeful": {"speed": 1.04, "pitch": 1, "pause": 0.3}}}
    st_, made = call("POST", "/api/projects", rich)
    assert st_ == 200, made
    pid = made["id"]
    named[pid] = "<rich-project>"
    got["project_new"] = norm(made)
    got["project_new_state"] = norm(next(x for x in state()["projects"] if x["id"] == pid))
    bad_bodies = [
        {"name": "x" * 81}, {"name": 5}, {"topic": 12}, {"credit": "y" * 5001}, {"site": "nope-site"}, {"site": other_site},
        {"format": "square"}, {"crop": {"top": "x"}}, {"crop": {"top": 95}}, {"crop": {"top": 50, "bottom": 50}},
        {"brand": {"mark": "nope"}}, {"brand": {"mark": mark["id"], "opacity": 150}}, {"audio": {"mode": "loud"}}, {"audio": {"pool": ["nope"]}},
        {"times": [{"from": 1, "to": "x"}]}, {"times": "x"}, {"trim": {"start": 20, "end": 0}}, {"trim": {"start": -1}},
        {"language": "klingon"}, {"subtitles": "maybe"}, {"template": "No such tpl"}, {"voice_style": "loud"},
        {"emotions": {"Bad Name": {}}}, {"emotions": {"x": {"speed": 5}}}, {"emotions": "x"},
        {"templates": ["No such tpl"]}, {"templates": "x"}, {"voices": [{"name": ""}]}, {"voices": "x"}, {"styles": {"Gf2 Tone": "nope"}}, {"styles": "x"},
        {"audios": ["nope"]}, {"audios": "x"}, {"videos": ["nope"]},
        {"caption_site": "kling"}, {"thumb_mode": "auto"}, {"thumb_pool": ["nope"]},
        {"crops": [{"shape": "custom", "width": 99999, "height": 400}]}, {"crops": [{"shape": "blob"}]}, {"crops": [{"shape": "pin", "preset": "Bad Preset!"}]},
        {"crops": [{"shape": "pin", "name": "n" * 41}]}, {"crops": [{"shape": "pin", "top": 95}]}, {"crops": [{"shape": "square", "name": "Sq", "left": 60, "right": 40}]},
        {"crops": [{"shape": "pin"}] * 5},
        {"yt_privacy": "secret"}, {"accounts": {"instagram": ["nope"]}}, {"accounts": {"youtube": ["nope2"]}},
        # several problems at once: the first check's message
        {"name": "x" * 81, "site": "nope-site", "format": "square"}, {"format": "square", "brand": {"mark": "nope"}, "yt_privacy": "x"},
        {"thumb_mode": "auto", "crops": [{"shape": "blob"}], "yt_privacy": "x", "accounts": {"instagram": ["nope"]}},
        {"trim": {"start": 20}, "language": "klingon", "templates": ["No such tpl"]},
    ]
    errs = []
    for b in bad_bodies:
        for extra in ({"id": pid}, {"name": "Gf2 bad", "site": "kling"}):
            body = {**extra, **b}
            st_, d = call("POST", "/api/projects", body)
            errs.append([st_, d])
    st_, d = call("POST", "/api/projects", {"name": "Gf2 no site"})
    errs.append([st_, d])
    got["project_errors"] = norm(errs)
    # an edit of a project with a video: the video keeps what it had
    r = new_reel(pid, "Gf2 frozen", ("one", "two"))
    named[r["id"]] = "<frozen-reel>"
    edit = {"id": pid, "name": "Gf2 Rich project 2", "format": "landscape", "crop": {"top": 10, "bottom": 0, "left": 3, "right": 3},
            "brand": {"off": True}, "language": "en", "subtitles": False, "voice_style": "expressive", "template": "talking-character",
            "templates": ["Story card"], "voices": [], "emotions": None, "thumb_mode": "none", "yt_thumb_style": {"color": "#000000", "place": "bottom"},
            "trim": {"start": 1, "end": 2}, "folder": "Gf2 Other", "audios": [], "styles": {}, "crops": []}
    got["project_edit"] = norm(ok("/api/projects", edit))
    got["project_edit_reel"] = norm(reel(r["id"]))
    got["project_edit_trim_only"] = norm(ok("/api/projects", {"id": pid, "trim": {"start": 2, "end": 3}, "thumb_mode": "template"}))
    got["project_edit_noop"] = norm(ok("/api/projects", {"id": pid}))
    # a new project with only a name and a site (its site's crop and trims), and with an all-zero crop
    for nm, b in (("project_min", {"name": "Gf2 Min", "site": "kling", "format": "landscape"}),
                  ("project_zero_crop", {"name": "Gf2 Zero", "site": "kling", "crop": {"top": 0, "bottom": 0, "left": 0, "right": 0}, "trim": {"start": 1, "end": 1}})):
        d = ok("/api/projects", b)
        named[d["id"]] = f"<{nm}>"
        got[nm] = norm(d)
        ok(f"/api/projects/{d['id']}", method="DELETE")

    # ---- (b) importing a video into an existing one (check only, then apply)
    ok("/api/projects", {"id": pid, "voices": [{"name": "Narrator", "voice": "hf_alpha", "default": True}, {"name": "Kid", "style": "expressive"}]})
    pimg = ok(f"/api/projects/{pid}/images", {"kind": "character", "name": "Gf2 Common", "notes": "the project's own"})
    named[pimg["id"]] = "<common>"
    voices = next(x for x in state()["projects"] if x["id"] == pid)["voices"]
    for v in voices:
        named[v["id"]] = f"<voice:{v['name']}>"
    rv = new_reel(pid, "Gf2 target", ("first", "second", "third"))
    named[rv["id"]] = "<target-reel>"
    for i, c in enumerate(rv["clips"]):
        named[c["id"]] = f"<clip{i}>"
    vdoc = {
        "format": "something-else", "version": 9, "title": "Gf2 Imported", "script": "Hello there.", "stage": "script", "project": "x", "wat": 1, "voice": "hf_beta",
        "setup": {"language": "hinglish", "subtitles": "on", "template": "Story crd", "colour": "red", "sound": "No such block", "music_mood": 7},
        "templates": ["Talking character", "Story card", "Storry card", "Zzqx nothing", "talking-character"],
        "videos": [{"name": "Gf2 Sky card", "notes": "the sky", "video": "Gf2 Sky", "gen": {"prompt": "x", "via": "kling"}},
                   {"name": "Gf2 Gen card", "gen": {"prompt": "clouds", "via": "wikimedia-commons-videos"}, "id": "v-doc1"},
                   {"name": "Gf2 Lost card", "video": "No such clip"}, {"video": "Gf2 Sky"},
                   "Gf2 Sky", "No such clip", sky["id"]],
        "captions": "loud", "crop": {"top": 95}, "brand": {"mark": "nope"},
        "background_music": {"track": "Gf2 Tun", "volume": 10},
        "audio": {"clip_volume": 50, "tracks": [{"track": "Gf2 Pop", "volume": 80}, {"track": "No such sound"}] + [{"id": tune["id"]}] * 8},
        "images": [
            {"name": "Mira", "kind": "character", "notes": "red scarf", "picture": "gf2 hero"},
            {"name": "Ghost", "kind": "ghost", "picture": "Nothing like it"},
            {"name": "Twins", "kind": "thing", "picture": "Gf2 Twin"},
            {"name": "Skip me", "picture": "Zzqx nothing"},
            "Just a name", 7, {"name": "  "}, {"name": "L" * 70, "kind": "place", "notes": "n" * 1100},
            {"id": "s-docplace", "name": "Doc place", "kind": "place", "picture": "Gf2 Scape", "gen": {"prompt": "a hill", "via": "wikimedia-commons"}},
            {"name": "Bad gen", "kind": "thing", "gen": {"prompt": "x", "via": "kling"}},
            {"name": "Gf2 Common", "kind": "character", "picture": hero["id"]},
        ],
        "scenes": [
            {"id": rv["clips"][2]["id"], "visual": "third, changed", "narration": "Namaste", "in_scene": ["Mira", "Stranger", "Gf2 Common"], "length": 9999,
             "name": "N" * 200, "description": 5, "sparkle": True, "template": "Talkng character", "overrides": {"nope-slot": "nope-block"},
             "template_settings": {"zz": 1}, "edit": {"start": 5, "end": 1}, "crop": "x", "brand": {"mark": "nope"},
             "cast": {"characters": "x"}, "sfx": [{"audio": "Gf2 Pop", "when": "start"}, {"audio": "No such fx", "when": "end"}],
             "voice_pick": "Kid", "emotion": "sad", "intensity": 9},
            {"id": "c-nothere", "prompt": "x" * 5000, "images": {"place": "Doc place", "characters": ["Mira", "s-docplace", "Gf2 Hero"], "things": ["Gf2 Prop", "Gf2 Twin", "Missing pic"] + ["Gf2 Prop"] * 29,
                                                                  "thing_sizes": [10, 300, "x", 100], "morphs": {"place": {"blur": 99}}, "layers": {"sky": {}}, "sparkles": 1},
             "bg": {"video": "Gf2 Gen card", "start": 1}, "voice_pick": "same", "sfx": "x", "cast": None, "characters": ["Gf2 Common"], "places": "Doc place"},
            {"images": {"place": hero["id"], "characters": "Mira", "layers": {"characters.0": {"x": 20, "rotate": -8}}, "morphs": {"place": {"brightness": -35, "blur": 3}}},
             "bg": {"video": "No such clip", "start": 2}, "voice_pick": "Nobody", "overrides": "x", "template": "story-card", "edit": {"start": 0.5}, "crop": {"top": 3},
             "brand": {"off": True}, "sfx": None, "prompt": None, "lines": "x"},
            {"images": "x", "bg": "x", "pictures": None, "voice_pick": None, "story_refs": "Mira", "idea": "an idea", "note": "a note"},
            {"bg": {"video": "Gf2 Sky card"}, "images": {"place": "Gf2 Scape", "things": "Gf2 Prop"}},
            "a new scene, just its idea",
            7,
            {"bg": None, "images": None, "template": "", "name": "Short"},
        ],
    }
    got["video_check"] = norm(ok(f"/api/reels/{rv['id']}/import", {"doc": vdoc}))
    got["video_check_choices"] = norm(ok(f"/api/reels/{rv['id']}/import", {"doc": vdoc, "choices": {
        "setup.template": "skip", "templates[2]": "skip", "images[1].picture": "skip-item", "images[2].picture": twin2["id"],
        "scenes[0].image_refs[1]": "skip", "scenes[0].template": "skip", "background_music": tune["id"], "nonsense": "x", "images[3].picture": "nope-choice"}}))
    got["video_check_append"] = norm(ok(f"/api/reels/{rv['id']}/import", {"doc": vdoc, "mode": "append", "remove_extra": True}))
    got["video_check_text"] = norm(ok(f"/api/reels/{rv['id']}/import", {"doc": json.dumps({"title": 5, "script": ["x"], "setup": "x", "templates": "x", "videos": "x",
                                                                                         "background_music": 3, "audio": "x", "images": "x", "scenes": "x", "crop": None, "captions": None})}))
    got["video_check_more"] = norm(ok(f"/api/reels/{rv['id']}/import", {"doc": {"title": "  ", "script": "s" * 100001, "background_music": None, "audio": None,
                                                                              "brand": None, "captions": "site", "images": [], "scenes": [{}] * 201}}))
    got["video_check_errors"] = norm([call("POST", f"/api/reels/{rv['id']}/import", b) for b in
                                      ({"doc": "{not json"}, {"doc": [1, 2]}, {"doc": {}, "mode": "replace"}, {"doc": "x" * 2_000_001}, {})])
    # apply: the video as the import leaves it
    a1 = ok(f"/api/reels/{rv['id']}/import", {"doc": vdoc, "apply": True, "choices": {"scenes[0].image_refs[1]": "skip", "images[2].picture": twin2["id"]}})
    for x in reel(rv["id"])["images"]:
        named.setdefault(x["id"], f"<img:{x['name']}>")
    for x in reel(rv["id"])["videos"]:
        named.setdefault(x["id"], f"<vcard:{x['name']}>")
    for i, c in enumerate(reel(rv["id"])["clips"]):
        named.setdefault(c["id"], f"<newclip{i}>")
    got["video_apply"] = norm(a1)
    got["video_apply_reel"] = norm(reel(rv["id"]))
    got["video_apply_export"] = norm(ok(f"/api/reels/{rv['id']}/export", method="GET"))
    a2 = ok(f"/api/reels/{rv['id']}/import", {"doc": {"scenes": [{"id": reel(rv["id"])["clips"][1]["id"], "prompt": "kept"}, "extra one"]}, "apply": True, "remove_extra": True})
    for i, c in enumerate(reel(rv["id"])["clips"]):
        named.setdefault(c["id"], f"<newclip-b{i}>")
    got["video_apply_remove"] = norm(a2)
    a3 = ok(f"/api/reels/{rv['id']}/import", {"doc": {"scenes": ["appended"], "title": "Gf2 Appended"}, "apply": True, "mode": "append"})
    for i, c in enumerate(reel(rv["id"])["clips"]):
        named.setdefault(c["id"], f"<newclip-c{i}>")
    got["video_apply_append"] = norm(a3)

    # ---- (b) a new video from JSON (POST /api/reels/import)
    ndoc = {k: v for k, v in vdoc.items() if k != "scenes"}
    ndoc["scenes"] = vdoc["scenes"][1:]
    got["new_video_check"] = norm(ok("/api/reels/import", {"project_id": pid, "doc": ndoc}))
    got["new_video_errors"] = norm([call("POST", "/api/reels/import", b) for b in
                                    ({"doc": {}}, {"project_id": pid, "doc": "{x"}, {"project_id": pid, "doc": 3}, {"project_id": pid, "doc": {"format": "pixel-studios-project"}})])
    nv = ok("/api/reels/import", {"project_id": pid, "doc": ndoc, "apply": True})
    named[nv["reel"]["id"]] = "<new-video>"
    for x in reel(nv["reel"]["id"])["images"]:
        named.setdefault(x["id"], f"<nimg:{x['name']}>")
    for x in reel(nv["reel"]["id"])["videos"]:
        named.setdefault(x["id"], f"<nvcard:{x['name']}>")
    for i, c in enumerate(reel(nv["reel"]["id"])["clips"]):
        named.setdefault(c["id"], f"<nclip{i}>")
    got["new_video_apply"] = norm(nv)

    # ---- (b) a new project from JSON (POST /api/projects/import)
    pdoc = {
        "format": "pixel-studios-projectx", "version": 1, "extra": True,
        "project": {"name": "Gf2 Imported project " + "p" * 70, "site": "Klingg", "language": "hinglish", "subtitles": "on", "templates": ["Story card", "Nope tpl", "Storry card"],
                    "format": "square", "yt_privacy": "secret", "mood": "x", "topic": 5, "description": "d", "color": "blue", "clip_length": "6", "crop": {"top": 95},
                    "brand": {"mark": "nope"}, "audio": {"mode": "loud"}, "times": "x", "crops": [{}] * 5, "caption_site": "No caption site",
                    "thumb_mode": "auto", "thumb_pool": ["Gf2 Hero", "Gf2 Twin", "Missing pic"], "yt_category": 22, "yt_made_for_kids": "no", "yt_synthetic": True,
                    "yt_thumb_style": {"color": "#ffffff"}, "accounts": {"instagram": ["nope"], "youtube": []}, "template": "Talkng character", "voice_style": "loud",
                    "videos": ["Gf2 Sky", "No such clip", sky["id"]], "audios": ["Gf2 Tune", "Nope sound", tune["id"]],
                    "instructions": [{"title": "Gf2 Rule", "text": "Be kind."}, {"title": "", "text": "x"}],
                    "voices": [{"name": "Narrator", "default": True}], "styles": {"Gf2 Tone": "Gf2 Calm", "Gf2 New": {"title": "Gf2 Bright", "text": "Shine."}, "Gf2 Other": "Nope", "": "x", "Gf2 Bad": {"title": "", "text": ""}},
                    "emotions": {"x": {"speed": 5}}},
        "images": [{"name": "Hero", "kind": "character", "picture": "gf2 hero"}, {"name": "Ghost", "picture": "no such pic"}, "Plain", 5, {"name": ""},
                   {"name": "Wrong kind", "kind": "alien"}, {"name": "Twin pic", "picture": "Gf2 Twin"}, {"name": "Bad gen", "gen": {"prompt": "x", "via": "kling"}},
                   {"name": "Skipped", "picture": "Zzqx none"}],
        "videos": [
            {"title": "First", "scenes": [{"narration": "Ek", "image_refs": ["Hero", "Nobody"], "images": {"characters": ["Hero", "Plain"], "place": "Gf2 Scape"}, "voice_pick": "Narrator"}, "second idea"]},
            {"title": "Parked", "stage": "script", "script": "Just a script", "scenes": [{"length": -3, "narration": "Do"}], "images": ["Hero"]},
            "not a video",
            {"scenes": "x", "templates": ["Zzqx"]},
        ],
    }
    got["project_import_check"] = norm(ok("/api/projects/import", {"doc": pdoc}))
    got["project_import_choices"] = norm(ok("/api/projects/import", {"doc": pdoc, "choices": {"project.site": "kling", "project.images[1].picture": "skip-item",
                                                                                           "videos[0].scenes[0].image_refs[1]": "skip", "project.templates[2]": "skip"}}))
    got["project_import_small"] = [norm(call("POST", "/api/projects/import", b)) for b in (
        {"doc": {"videos": []}}, {"doc": {"format": "pixel-studios-video", "project": {}}}, {"doc": "{x"}, {"doc": [1]},
        {"doc": {"project": {"name": "", "site": "kling"}}}, {"doc": {"project": {"name": "X", "site": ""}}}, {"doc": {"project": {"name": "X", "site": "Klingg"}}},
        {"doc": {"project": {"name": "X", "site": "kling"}, "images": "x", "videos": "x"}}, {"doc": {"project": {"name": "X", "site": "kling"}, "videos": [{}] * 201}})]
    pa = ok("/api/projects/import", {"doc": pdoc, "apply": True, "choices": {"project.site": "kling"}})
    ppid = pa["project"]["id"]
    named[ppid] = "<imported-project>"
    pj = next(x for x in state()["projects"] if x["id"] == ppid)
    for x in pj.get("images", []):
        named.setdefault(x["id"], f"<pimg:{x['name']}>")
    preels = [x for x in state()["reels"] if x["project"] == ppid]
    for i, x in enumerate(preels):
        named.setdefault(x["id"], f"<preel{i}>")
        for j, c in enumerate(reel(x["id"])["clips"]):
            named.setdefault(c["id"], f"<preel{i}clip{j}>")
    for s in ok("/api/styles", method="GET")["styles"]:
        if s["header"] == "Gf2 New":
            named.setdefault(s["id"], "<new-style>")
    got["project_import_apply"] = norm(pa)
    got["project_import_project"] = norm(pj)
    got["project_import_reels"] = [norm(reel(x["id"])) for x in preels]

    # clean up
    for x in preels + [x for x in state()["reels"] if x["project"] == pid]:
        ok(f"/api/reels/{x['id']}", method="DELETE")
    for p_ in (pid, ppid):
        ok(f"/api/projects/{p_}", method="DELETE")
    for s in ok("/api/styles", method="GET")["styles"]:
        if s["header"].startswith("Gf2"):
            call("DELETE", f"/api/styles/{s['id']}")
    for im in (hero, prop, scape, twin1, twin2):
        call("DELETE", f"/api/images/{im['id']}")
    for au in (tune, pop):
        call("DELETE", f"/api/audio/{au['id']}")
    call("DELETE", f"/api/videos/{sky['id']}?force=1")
    call("DELETE", f"/api/watermarks/{mark['id']}")

    out = os.environ.get("PS_GOLDEN_CAPTURE")
    if out:
        Path(out).write_text("\n".join(f"{json.dumps(k)}: {json.dumps(v, ensure_ascii=False)}," for k, v in got.items()))
        return
    assert list(got) == list(GOLDEN_F2), (list(got), list(GOLDEN_F2))
    bad = [f"{k}: {_gf2_diff(got[k], GOLDEN_F2[k])}" for k in got if _gf2_diff(got[k], GOLDEN_F2[k])]
    assert not bad, "golden answers changed:\n" + "\n".join(bad)


# what each import of golden_f2 must still give (data/golden_f2.json)
GOLDEN_F2 = json.loads((ROOT / "tests" / "data" / "golden_f2.json").read_text())
