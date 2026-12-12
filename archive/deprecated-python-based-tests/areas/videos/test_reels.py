"""Test groups: reels, watcher, clipping, editing, media, cuts, limits, story."""
import json
import re
import shutil
import subprocess
import time

from helpers.base import call, make_video, new_reel, ok, reel, state, tag, wait
from helpers.shared_2 import built, check_spec, import_and_wait


def t_reels(ctx):
    v = ctx["videos"]
    # script only
    r = new_reel("cinematic-nature", "Leopard <dawn>", ("stalking on a ridge", "close-up"), script="Hook: they can't roar.", stage="script")
    assert r["phase"] == "script" and r["stage"] == "script" and r["script"] == "Hook: they can't roar."
    folder = ctx["data"] / "work" / "reels" / r["folder"]
    assert (folder / "script.md").read_text() == "Hook: they can't roar." and (folder / "reel.json").exists()
    assert r["clips"][0]["full_prompt"].startswith("Cinematic documentary shot") and ", stalking on a ridge, photorealistic" in r["clips"][0]["full_prompt"]
    st, d = call("POST", f"/api/reels/{r['id']}", {"stage": "later"})
    assert st == 400
    r = ok(f"/api/reels/{r['id']}", {"stage": "making", "script": "Hook v2"})
    assert r["phase"] == "in progress" and (folder / "script.md").read_text() == "Hook v2"
    assert any((ctx["data"] / "versions").rglob("script.md/*"))
    # clips: edit, import (copy), upload, order, delete
    c0 = r["clips"][0]
    c = ok(f"/api/reels/{r['id']}/clips/{c0['id']}", {"prompt": "leaping"})
    assert c["prompt"] == "leaping" and ", leaping," in c["full_prompt"]
    import_and_wait(r, 0, v["wide"])
    assert v["wide"].exists(), "import must copy, not move"
    c1 = r["clips"][1]
    st, d = call("POST", f"/api/reels/{r['id']}/clips/{c1['id']}/upload", raw=v["tall"].read_bytes(),
                 headers={"X-Filename": "my%20clip.mp4"})
    assert st == 200 and d["source_manual"] is True, d
    wait(lambda: reel(r["id"])["clips"][1]["status"] == "ready", "uploaded clip")
    rr = reel(r["id"])
    for cl in rr["clips"]:   # kept only as downloaded: no cropped copy; the crop is applied at Build
        assert cl["original"].startswith(f"downloads/kling/{r['folder']}/") and cl["file"] == "user-data/" + cl["original"]
        assert "cropped" not in cl and cl["width"] > 0 and cl["height"] > 0 and cl["duration"] > 0
    assert not (folder / "cropped").exists()
    st, _ = call("POST", f"/api/reels/{r['id']}/clips/{c1['id']}/upload", raw=b"x", headers={"X-Filename": "notes.txt"})
    assert st == 400
    st, _ = call("POST", f"/api/reels/{r['id']}/clips/{c1['id']}/import", {"path": "/etc/passwd"})
    assert st == 400
    # build
    b = built(r)
    assert b["phase"] == "ready" and b["final_format"] == "vertical" and 5.5 < b["final_duration"] < 6.6, b["final_duration"]
    check_spec(ctx["data"] / b["final"], 1080, 1920)
    st, vid = call("GET", "/" + b["final_file"], headers={"Range": "bytes=0-99"})
    assert st == 206 and len(vid) == 100
    # reorder makes the build stale; bad order refused
    ids = [x["id"] for x in b["clips"]]
    st, _ = call("POST", f"/api/reels/{r['id']}/order", {"clip_ids": ids[:1]})
    assert st == 400
    o = ok(f"/api/reels/{r['id']}/order", {"clip_ids": ids[::-1]})
    assert [x["id"] for x in o["clips"]] == ids[::-1] and o["final_stale"] is True and o["phase"] == "in progress"
    assert all(x["state"] == "not ready" for x in o["publish"]["instagram"].values())
    built(r)
    # add / delete clip
    nc = ok(f"/api/reels/{r['id']}/clips", {"prompt": "extra"})
    assert len(reel(r["id"])["clips"]) == 3
    ok(f"/api/reels/{r['id']}/clips/{nc['id']}", method="DELETE")
    assert len(reel(r["id"])["clips"]) == 2 and reel(r["id"])["final_stale"] is True
    built(r)
    rj = json.loads((folder / "reel.json").read_text())
    assert rj["clip_order"] == ids[::-1] and "publish" not in rj and "clips" not in rj
    ctx["vertical_reel"] = r["id"]
    # landscape: changing the project's shape is for its new videos; one already made keeps its shape (and isn't stale)
    p = ok("/api/projects", {"name": "Wide", "site": "pixverse"})
    old = new_reel(p["id"], "Wide one")
    import_and_wait(old, 0, v["tall"])
    built(old)
    pp = ok("/api/projects", {"id": p["id"], "format": "landscape", "prompt_suffix": "wide shot"})
    assert pp["videos_kept"] == 1 and pp["recropping"] is False
    ro = reel(old["id"])
    assert ro["format"] == "vertical" and ro["final_stale"] is False and ro["frozen"]["format"] == {"v": "vertical"}, ro
    assert "wide shot" not in ro["clips"][0]["full_prompt"]   # its prompts keep the style words it had
    assert built(old)["final_format"] == "vertical"
    w = new_reel(p["id"], "Wide two")   # a new video gets the new shape
    assert reel(w["id"])["format"] == "landscape" and "frozen" not in reel(w["id"]) and "wide shot" in reel(w["id"])["clips"][0]["full_prompt"]
    import_and_wait(w, 0, v["tall"])
    # a clip's own crop wins over the project's, and makes the build stale
    wc = reel(w["id"])["clips"][0]
    st, _ = call("POST", f"/api/reels/{w['id']}/clips/{wc['id']}", {"crop": {"top": 95}})
    assert st == 400
    assert ok(f"/api/reels/{w['id']}/clips/{wc['id']}", {"crop": {"top": 10, "bottom": 10, "left": 0, "right": 0}})["crop"]["top"] == 10
    assert "crop" not in ok(f"/api/reels/{w['id']}/clips/{wc['id']}", {"crop": None})
    wb = built(w)
    assert wb["final_format"] == "landscape" and wb["format"] == "landscape"
    check_spec(ctx["data"] / wb["final"], 1920, 1080)
    assert wb["youtube_kind"] == "video"
    for x in wb["publish"]["instagram"].values():
        assert x["state"] == "not suitable" and "Landscape" in x["why_not"]
    ctx["landscape_reel"] = w["id"]
    # deleting a reel removes its folder and its downloads
    d = new_reel("anime-shorts", "Temp")
    import_and_wait(d, 0, v["tall"])
    dl = ctx["data"] / "downloads" / "seedance-dreamina" / d["folder"]
    assert dl.exists()
    ok(f"/api/reels/{d['id']}", method="DELETE")
    assert not (ctx["data"] / "work" / "reels" / d["folder"]).exists() and not dl.exists() and not dl.parent.exists()


def t_watcher(ctx):
    v, inbox = ctx["videos"], ctx["data"] / "downloads"
    k = new_reel("cinematic-nature", "K reel")       # kling
    p = new_reel("funny-animals", "P reel")          # pixverse
    a = new_reel("anime-shorts", "U reel")           # seedance, gets the untagged one
    for r in (k, p, a):
        ok(f"/api/reels/{r['id']}/clips/{r['clips'][0]['id']}/await")
    time.sleep(1.1)

    def drop(name, src, *urls):
        f = inbox / name
        shutil.copy(src, f)
        if urls:
            tag(f, *urls)
        return f
    drop("a_pix.mp4", v["tall"], "https://media.pixverse.ai/v/1.mp4", "https://app.pixverse.ai/create")
    drop("b_canva.mp4", v["tall"], "https://export-download.canva.com/x.mp4", "https://www.canva.com/")
    drop("c_kling.mp4", v["tall"], "blob:https://app.klingai.com/abc")
    wait(lambda: all(reel(r["id"])["clips"][0]["status"] == "ready" for r in (k, p)), "kling and pixverse pick-up")
    kc, pc = reel(k["id"])["clips"][0], reel(p["id"])["clips"][0]
    assert kc["source_site"] == "kling" and kc["original"] == f"downloads/kling/{k['folder']}/K reel - clip 1.mp4", kc
    assert kc["source_name"] == "c_kling.mp4"
    # a clip and a project can carry a description (a note; never part of the prompt)
    d = ok(f"/api/reels/{k['id']}/clips/{kc['id']}", {"description": "hook shot"})
    assert d["description"] == "hook shot" and "hook shot" not in d["full_prompt"], d
    assert ok("/api/projects", {"id": "cinematic-nature", "description": "Wildlife facts"})["description"] == "Wildlife facts"
    # files keep their names: renaming the video or reordering its clips only changes the records
    ok(f"/api/reels/{k['id']}/clips", {"prompt": "second"})
    ok(f"/api/reels/{k['id']}", {"title": "K reel renamed"})
    k2 = reel(k["id"])
    ok(f"/api/reels/{k['id']}/order", {"clip_ids": [k2["clips"][1]["id"], kc["id"]]})
    moved = next(c for c in reel(k["id"])["clips"] if c["id"] == kc["id"])
    assert moved["original"] == kc["original"], moved
    assert (ctx["data"] / kc["original"]).exists() and reel(k["id"])["folder"] == k["folder"]
    ok(f"/api/reels/{k['id']}/clips/{k2['clips'][1]['id']}", method="DELETE")
    assert pc["source_site"] == "pixverse" and pc["source_page"] == "https://app.pixverse.ai/create" and pc["source_manual"] is False
    assert (inbox / "b_canva.mp4").exists(), "a download from an unused site must be left alone"
    assert reel(a["id"])["clips"][0]["status"] == "waiting"
    drop("d_untagged.mp4", v["tall"])
    wait(lambda: reel(a["id"])["clips"][0]["status"] == "ready", "untagged pick-up")
    ac = reel(a["id"])["clips"][0]
    assert ac["source_site"] == "" and ac["original"].startswith(f"downloads/seedance-dreamina/{a['folder']}/")
    # untagged files are skipped when the setting is off; cancel stops waiting
    ok("/api/settings", {"accept_unknown_source": False})
    ok(f"/api/reels/{a['id']}/clips/{ac['id']}/await")
    time.sleep(1.1)
    drop("e_untagged.mp4", v["tall"])
    scans_past(3)   # a download is taken after two scans see its size settle: three finished scans prove it wasn't
    assert (inbox / "e_untagged.mp4").exists() and reel(a["id"])["clips"][0]["status"] == "waiting"
    c = ok(f"/api/reels/{a['id']}/clips/{ac['id']}/cancel")
    assert c["status"] == "ready"
    ok("/api/settings", {"accept_unknown_source": True})
    # an extra watched folder works too
    ok("/api/settings", {"watch_folders": [str(ctx["extra_watch"])]})
    ok(f"/api/reels/{k['id']}/clips/{kc['id']}/await")
    time.sleep(1.1)
    f = ctx["extra_watch"] / "k2.mp4"
    shutil.copy(v["wide"], f)
    tag(f, "https://cdn.klingai.com/x.mp4")
    wait(lambda: reel(k["id"])["clips"][0]["source_name"] == "k2.mp4" and reel(k["id"])["clips"][0]["status"] == "ready", "extra folder pick-up")
    assert not f.exists()
    ok("/api/settings", {"watch_folders": []})


def scans_past(n, limit=60):
    """Wait until the download watcher has finished n more scans (code review 2026-12-02 #37)."""
    start = ok("/api/watcher", method="GET")["scans"]
    t0 = time.time()
    while ok("/api/watcher", method="GET")["scans"] < start + n:
        assert time.time() - t0 < limit, "the watcher stopped scanning"
        time.sleep(0.2)


def t_clipping(ctx):
    """Clipping sites and projects: the long video's link, the moment to cut, and the credit line."""
    sites = {x["id"]: x for x in state()["sites"]}
    assert sites["opusclip"]["kind"] == "clipping" and sites["kling"]["kind"] == "video"
    mine = ok("/api/sites", {"name": "My Clipper", "url": "https://clipper.example.com", "kind": "clipping"})
    assert mine["kind"] == "clipping" and mine["custom"]
    p = ok("/api/projects", {"name": "Space Moments", "topic": "NASA launches", "site": "opusclip", "format": "vertical", "folder": "Clipping",
                             "source_url": "https://www.nasa.gov/nasa-plus/", "credit": "Footage: NASA (public domain)", "clip_length": 40,
                             "caption_template": "{title}\n\n{credit}"})
    assert p["folder"] == "Clipping" and p["credit"].startswith("Footage") and p["clip_length"] == 40
    r = new_reel(p["id"], "Booster catch", ("about 12:30-13:05: the booster is caught",), source_url="https://example.org/long-video",
                 credit="Footage: NASA")
    assert r["kind"] == "clipping" and r["source_url"] == "https://example.org/long-video"
    fp = r["clips"][0]["full_prompt"]
    assert "Source video: https://example.org/long-video" in fp and "Moment to cut: about 12:30-13:05" in fp and "about 40 seconds" in fp, fp
    ok(f"/api/reels/{r['id']}", {"source_url": "https://example.org/other"})
    assert "https://example.org/other" in reel(r["id"])["clips"][0]["full_prompt"]
    # generation projects are unchanged
    g = new_reel("cinematic-nature", "Gen check", ("a fox",))
    assert g["kind"] == "generation" and "a fox" in g["clips"][0]["full_prompt"] and "Source video" not in g["clips"][0]["full_prompt"]
    for x in (r, g):
        ok(f"/api/reels/{x['id']}", method="DELETE")
    ok(f"/api/projects/{p['id']}", method="DELETE")
    ok(f"/api/sites/{mine['id']}", method="DELETE")


def reset_len(c):
    return c["duration"]


def t_editing(ctx):
    """Basic editing before joining: trim, speed, mute, leave out; sites' start/end marks trimmed off new clips by default."""
    p = ok("/api/projects", {"name": "Edit test", "topic": "t", "site": "capcut", "format": "vertical"})
    r = new_reel(p["id"], "Edit check", ("a", "b", "c"))
    src = make_video(ctx["data"].parent / "e-tall.mp4", 540, 960, secs=4)
    cs = [import_and_wait(r, i, src) for i in range(3)]
    # CapCut puts an end card on its videos: its default end trim (2 s) is set on new clips
    assert cs[0]["edit"]["start"] == 0 and abs(cs[0]["edit"]["end"] - 2.0) < 0.15 and cs[0]["edit"]["from_site"], cs[0].get("edit")
    for bad in ({"speed": 3}, {"start": -1}, {"start": 2, "end": 2.1}, {"end": "x"}):
        st_, _ = call("POST", f"/api/reels/{r['id']}/clips/{cs[0]['id']}", {"edit": bad})
        assert st_ == 400, bad
    ok(f"/api/reels/{r['id']}/clips/{cs[0]['id']}", {"edit": {"start": 0.5, "end": 3.5, "speed": 2}})   # 3 s at double speed = 1.5 s
    ok(f"/api/reels/{r['id']}/clips/{cs[1]['id']}", {"edit": {"start": 0, "end": 0, "mute": True}})      # whole clip, no sound = 4 s
    ok(f"/api/reels/{r['id']}/clips/{cs[2]['id']}", {"edit": {"skip": True}})                            # left out
    b = built(r)
    assert 5.2 < b["final_duration"] < 5.9, b["final_duration"]
    check_spec(ctx["data"] / b["final"], 1080, 1920)
    for c in cs:
        ok(f"/api/reels/{r['id']}/clips/{c['id']}", {"edit": {"skip": True}})
    st_, d = call("POST", f"/api/reels/{r['id']}/build")
    assert st_ == 400 and "left out" in d["error"]
    reset = ok(f"/api/reels/{r['id']}/clips/{cs[0]['id']}", {"edit": None})["edit"]   # no edit = the whole clip, its end saved
    assert reset["start"] == 0 and abs(reset["end"] - reset_len(cs[0])) < 0.01, reset
    # a site's start/end marks are set in Connections (with its watermark areas)
    ok("/api/sites/kling/watermarks", {"trim_start": 1.5, "trim_end": 0})
    k = next(x for x in state()["sites"] if x["id"] == "kling")
    assert k["trim_start"] == 1.5 and k["trim_end"] == 0 and k["trim_own"] and k["watermarks"], k
    st_, _ = call("POST", "/api/sites/kling/watermarks", {"trim_start": 40})
    assert st_ == 400
    ok("/api/sites/kling/watermarks", {"reset": True})
    assert next(x for x in state()["sites"] if x["id"] == "kling")["trim_start"] == 0
    ok(f"/api/reels/{r['id']}", method="DELETE")
    ok(f"/api/projects/{p['id']}", method="DELETE")


def t_media(ctx):
    """Connections → Captions, Audio and Images; audio mixed in at Build; a captioned version posted instead; clip lengths saved."""
    kinds = {}
    for x in state()["sites"]:
        kinds[x["kind"]] = kinds.get(x["kind"], 0) + 1
    assert kinds.get("captions", 0) >= 5 and kinds.get("audio", 0) >= 5 and kinds.get("images", 0) >= 5 and kinds.get("scoring", 0) >= 5, kinds
    assert set(kinds) <= {"video", "clipping", "captions", "audio", "images", "scoring", "background-removal", "render"} and kinds.get("background-removal", 0) >= 10 and kinds.get("render", 0) >= 10, kinds   # named as on screen; renderers apart (2026-11-30)
    cap_site = next(x["id"] for x in state()["sites"] if x["kind"] == "captions")
    st_, d = call("POST", "/api/projects", {"name": "On a caption site", "topic": "t", "site": cap_site})
    assert st_ == 400 and "finished video" in d["error"]
    assert ok("/api/sites", {"name": "My Voice Site", "url": "https://voice.example.com", "kind": "audio"})["kind"] == "audio"
    # audio: upload, mixed in at Build (the video keeps its length)
    tone = ctx["data"].parent / "tone.mp3"
    subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", "sine=f=440:duration=1.5", str(tone)], check=True)
    st_, a = call("POST", "/api/audio/upload?kind=music&name=Beep", raw=tone.read_bytes(), headers={"X-Filename": "tone.mp3"})
    assert st_ == 200 and a["kind"] == "music" and 1.3 < a["duration"] < 1.7 and a["url"].startswith("user-data/media/audio/files/"), a
    st_, _ = call("GET", "/" + a["url"])
    assert st_ == 200
    st_, _ = call("POST", "/api/audio/upload", raw=b"x", headers={"X-Filename": "notes.txt"})
    assert st_ == 400
    p = ok("/api/projects", {"name": "Media", "topic": "t", "site": "kling", "format": "vertical"})
    r = new_reel(p["id"], "Media check", ("a",))
    c = import_and_wait(r, 0, make_video(ctx["data"].parent / "m-tall.mp4", 540, 960, secs=3, audio=False))
    # the clip's length is saved, and its end defaults to it
    assert c["duration"] > 2.9 and abs(c["edit"]["end"] - c["duration"]) < 0.01 and c["edit"]["start"] == 0, c
    # a clip made again (or downloaded again) at another length: an end that was the old whole length follows the new
    # one; a trim the owner chose stays
    r2 = new_reel(p["id"], "Made again", ("a",))
    c2 = import_and_wait(r2, 0, make_video(ctx["data"].parent / "m-short.mp4", 540, 960, secs=2, audio=False))
    cid2 = c2["id"]
    clip2 = lambda: next(x for x in reel(r2["id"])["clips"] if x["id"] == cid2)
    ok(f"/api/reels/{r2['id']}/clips/{cid2}/import", {"path": str(make_video(ctx["data"].parent / "m-long.mp4", 540, 960, secs=4, audio=False))})
    wait(lambda: clip2()["status"] == "ready" and clip2()["duration"] > 3.5, "the longer video")
    assert abs(clip2()["edit"]["end"] - clip2()["duration"]) < 0.01, clip2()["edit"]
    ok(f"/api/reels/{r2['id']}/clips/{cid2}", {"edit": {"start": 0, "end": 1.5}})
    ok(f"/api/reels/{r2['id']}/clips/{cid2}/import", {"path": str(ctx["data"].parent / "m-short.mp4")})
    wait(lambda: clip2()["status"] == "ready" and clip2()["duration"] < 2.5, "the shorter video")
    assert clip2()["edit"]["end"] == 1.5, clip2()["edit"]
    ok(f"/api/reels/{r2['id']}", method="DELETE")
    st_, _ = call("POST", f"/api/reels/{r['id']}", {"audio": {"tracks": [{"id": "nope"}]}})
    assert st_ == 400
    ok(f"/api/reels/{r['id']}", {"audio": {"clip_volume": 50, "tracks": [{"id": a["id"], "volume": 80, "start": 0.5, "offset": 0, "loop": True}]}})
    b = built(r)
    pg = ok(f"/api/reels/{r['id']}/progress", method="GET")   # Compile's progress: every step done
    assert pg["state"] == "done" and pg["percent"] == 100 and pg["steps"][0]["state"] == "done" and pg["steps"][-1]["state"] == "done", pg
    final = ctx["data"] / b["final"]
    assert 2.9 < b["final_duration"] < 3.2, b["final_duration"]
    check_spec(final, 1080, 1920)
    loud = subprocess.run(["ffmpeg", "-v", "info", "-i", str(final), "-af", "volumedetect", "-f", "null", "-"], capture_output=True, text=True).stderr
    mean = float(re.search(r"mean_volume: (-?[\d.]+) dB", loud).group(1))
    assert mean > -40, f"the music should be heard (mean {mean} dB)"
    # images: upload, thumbnail from it, keep a thumbnail
    pic = ctx["data"].parent / "pic.png"
    subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", "color=c=green:s=1600x900", "-frames:v", "1", str(pic)], check=True)
    st_, im = call("POST", "/api/images/upload?name=Green", raw=pic.read_bytes(), headers={"X-Filename": "pic.png"})
    assert st_ == 200 and im["file"].startswith("media/images/library/") and im["name"] == "Green", im
    ok(f"/api/reels/{r['id']}/thumbnail", {"image": im["id"]})
    t = reel(r["id"])["thumb"]
    assert t["kind"] == "image" and (ctx["data"] / t["file"]).exists() and t["file"] != im["file"]
    kept = ok(f"/api/reels/{r['id']}/thumbnail/keep")
    assert kept["source"] == "thumbnail" and kept["id"] in {x["id"] for x in state()["images"]}
    pp = ok(f"/api/projects/{p['id']}/thumbnail-from", {"image": im["id"]})
    assert pp["yt_thumb"]["image"].startswith("media/images/thumbs/")
    # captions: wait for it from a caption site, or add the file; it's posted instead until the video is rebuilt
    st_, _ = call("POST", f"/api/reels/{r['id']}/captions", {"site": "kling"})
    assert st_ == 400
    w = ok(f"/api/reels/{r['id']}/captions", {"site": cap_site})
    assert w["captioned"]["status"] == "waiting"
    capfile = make_video(ctx["data"].parent / "captioned.mp4", 1080, 1920, secs=3)
    st_, d = call("POST", f"/api/reels/{r['id']}/captions/upload", raw=capfile.read_bytes(), headers={"X-Filename": "captioned.mp4"})
    assert st_ == 200 and d["captioned"]["status"] == "ready" and d["captioned"]["use"] is True and d["captioned"]["file"].startswith("work/reels/"), d["captioned"]
    ok(f"/api/reels/{r['id']}/captions", {"use": False})
    assert reel(r["id"])["captioned"]["use"] is False
    ok(f"/api/reels/{r['id']}/captions", {"use": True})
    built(r)
    assert reel(r["id"])["captioned"]["stale"] is True, "a rebuild makes the captioned version out of date"
    capped = ctx["data"] / reel(r["id"])["captioned"]["file"]
    ok(f"/api/reels/{r['id']}/captions", method="DELETE")
    assert not capped.exists() and "captioned" not in reel(r["id"])
    # cleaning up
    for x in state()["images"]:
        if x["id"] in (im["id"], kept["id"]):
            ok(f"/api/images/{x['id']}", method="DELETE")
    assert call("DELETE", f"/api/audio/{a['id']}")[0] == 400, "a sound a video uses can't be deleted (code review #10)"
    ok(f"/api/reels/{r['id']}", method="DELETE")
    ok(f"/api/audio/{a['id']}", method="DELETE")
    ok(f"/api/projects/{p['id']}", method="DELETE")


def t_cuts(ctx):
    """Cutting parts out of the middle of a clip, and sites' timed marks (several ranges) set on new clips."""
    for bad in ([{"from": 1, "to": 0.5}], [{"from": 0, "to": 1, "end": True}], [{"from": -1, "to": 1}]):
        st_, _ = call("POST", "/api/sites/kling/watermarks", {"times": bad})
        assert st_ == 400, bad
    # Kling, for this test: a logo for the first 0.5 s, a flash at 1.5–2 s, and an end card in the last 1 s
    ok("/api/sites/kling/watermarks", {"times": [{"from": 0, "to": 0.5}, {"from": 1.5, "to": 2}, {"from": 1, "to": 0, "end": True}]})
    k = next(x for x in state()["sites"] if x["id"] == "kling")
    assert len(k["times"]) == 3 and k["trim_start"] == 0.5 and k["trim_end"] == 1, k
    p = ok("/api/projects", {"name": "Cuts", "topic": "t", "site": "kling", "format": "vertical"})
    assert len(p["times"]) == 3, p.get("times")
    r = new_reel(p["id"], "Cut check", ("a", "b"))
    c = import_and_wait(r, 0, make_video(ctx["data"].parent / "c4.mp4", 540, 960, secs=4))
    e = c["edit"]
    assert e["start"] == 0.5 and abs(e["end"] - 3.0) < 0.05 and e["cuts"] == [{"from": 1.5, "to": 2.0}], e   # 0.5–3.0 without 1.5–2.0 = 2 s
    st_, _ = call("POST", f"/api/reels/{r['id']}/clips/{c['id']}", {"edit": {"start": 0, "end": 4, "cuts": [{"from": 2, "to": 1}]}})
    assert st_ == 400
    c2 = import_and_wait(r, 1, make_video(ctx["data"].parent / "c4b.mp4", 540, 960, secs=4))
    ok(f"/api/reels/{r['id']}/clips/{c2['id']}", {"edit": {"start": 0, "end": 4, "cuts": [{"from": 1, "to": 2}, {"from": 3, "to": 3.5}]}})   # 4 − 1 − 0.5 = 2.5 s
    b = built(r)
    assert 4.3 < b["final_duration"] < 4.8, b["final_duration"]   # 2 + 2.5 s
    check_spec(ctx["data"] / b["final"], 1080, 1920)
    # a project's own timed marks win over its site's
    ok("/api/projects", {"id": p["id"], "times": [{"from": 0, "to": 1}]})
    c3 = new_reel(p["id"], "Own marks", ("a",))
    e3 = import_and_wait(c3, 0, make_video(ctx["data"].parent / "c4c.mp4", 540, 960, secs=4))["edit"]
    assert e3["start"] == 1 and abs(e3["end"] - 4) < 0.05 and not e3.get("cuts"), e3
    ok("/api/sites/kling/watermarks", {"reset": True})
    for x in (r, c3):
        ok(f"/api/reels/{x['id']}", method="DELETE")
    ok(f"/api/projects/{p['id']}", method="DELETE")


def t_limits(ctx):
    """Site limits (defaults, the owner's own), usage counted from what arrives, and site icons (logos kept with the app)."""
    k = next(x for x in state()["sites"] if x["id"] == "kling")
    assert k["limit"]["count"] == 6 and k["limit"]["per"] == "day" and not k["limit_own"] and k["icon"] == "/site-logos/kling.png", k
    assert call("GET", "/site-logos/kling.png")[0] == 200
    for bad in ({"count": -1, "per": "day"}, {"count": 2, "per": "year"}, {"count": 1.5, "per": "day"}):
        assert call("POST", "/api/sites/kling/limit", bad)[0] == 400, bad
    d = ok("/api/sites/kling/limit", {"count": 2, "per": "hour"})
    assert d["limit"] == {"count": 2, "per": "hour"}
    u0 = d["used"]   # earlier tests may have downloaded from Kling this hour
    assert ok("/api/sites/kling/usage", {"add": 1})["used"] == u0 + 1
    assert call("POST", "/api/sites/kling/usage", {"add": 5})[0] == 400
    k = next(x for x in state()["sites"] if x["id"] == "kling")
    assert k["used"] == u0 + 1 and k["limit_own"]
    # a clip arriving from the site counts too
    p = ok("/api/projects", {"name": "Lim", "topic": "t", "site": "kling", "format": "vertical"})
    r = new_reel(p["id"], "Lim", ("a",))
    ok(f"/api/reels/{r['id']}/clips/{r['clips'][0]['id']}/await")
    time.sleep(1.1)
    f = ctx["data"] / "downloads" / "lim_kling.mp4"
    shutil.copy(make_video(ctx["data"].parent / "lim.mp4", 540, 960, secs=1), f)
    tag(f, "blob:https://app.klingai.com/x")
    wait(lambda: reel(r["id"])["clips"][0]["status"] == "ready", "kling pick-up")
    assert next(x for x in state()["sites"] if x["id"] == "kling")["used"] == u0 + 2
    ok("/api/sites/kling/usage", {"add": -1})
    ok("/api/sites/kling/limit", {"reset": True})
    assert next(x for x in state()["sites"] if x["id"] == "kling")["limit"]["count"] == 6
    # the owner's own icon, then back to the logo
    pic = ctx["data"].parent / "icon.png"
    subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", "color=c=blue:s=64x64", "-frames:v", "1", str(pic)], check=True)
    st_, d = call("POST", "/api/sites/kling/icon", raw=pic.read_bytes(), headers={"X-Filename": "icon.png"})
    assert st_ == 200 and d["icon"].startswith("/user-data/connections/site-icons/"), d
    assert call("GET", d["icon"])[0] == 200
    ok("/api/sites/kling/icon", method="DELETE")
    assert next(x for x in state()["sites"] if x["id"] == "kling")["icon"] == "/site-logos/kling.png"
    ok(f"/api/reels/{r['id']}", method="DELETE")
    ok(f"/api/projects/{p['id']}", method="DELETE")


def t_story(ctx):
    """A story video's characters and places: pictures uploaded or picked up from an image site, and added to prompts;
    a watermark made on an image site (white made see-through)."""
    p = ok("/api/projects", {"name": "Story", "topic": "t", "site": "kling", "format": "vertical", "prompt_suffix": "anime style"})
    r = new_reel(p["id"], "Tale", ("she walks in", "she sits"))
    assert call("POST", f"/api/reels/{r['id']}/images", {"kind": "hero", "name": "Mira"})[0] == 400
    assert call("POST", f"/api/reels/{r['id']}/images", {"kind": "character", "name": ""})[0] == 400
    mira = ok(f"/api/reels/{r['id']}/images", {"kind": "character", "name": "Mira", "notes": "red scarf, short black hair"})
    harbour = ok(f"/api/reels/{r['id']}/images", {"kind": "place", "name": "The harbour"})
    cid = r["clips"][0]["id"]
    assert call("POST", f"/api/reels/{r['id']}/clips/{cid}", {"image_refs": ["nope"]})[0] == 400
    c = ok(f"/api/reels/{r['id']}/clips/{cid}", {"image_refs": [mira["id"], harbour["id"]]})
    assert "Keep these consistent: The harbour (place); Mira (character): red scarf, short black hair" in c["full_prompt"], c["full_prompt"]
    assert "image_refs" not in c and c["images"]["place"] == harbour["id"] and c["images"]["characters"] == [mira["id"]], c   # ticks become its Images
    # an uploaded picture
    pic = ctx["data"].parent / "mira.png"
    subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", "color=c=red:s=120x160", "-frames:v", "1", str(pic)], check=True)
    st_, d = call("POST", f"/api/reels/{r['id']}/images/{mira['id']}/image", raw=pic.read_bytes(), headers={"X-Filename": "mira.png"})
    assert st_ == 200 and d["file"].startswith("user-data/work/reels/") and "/images/" in d["file"] and "/story/" not in d["file"], d
    assert call("GET", "/" + d["file"])[0] == 200
    # a picture made on an image site: the next picture downloaded from it
    assert call("POST", f"/api/reels/{r['id']}/images/{harbour['id']}/await", {"site": "kling"})[0] == 400   # not an image site
    w = ok(f"/api/reels/{r['id']}/images/{harbour['id']}/await", {"site": "ideogram"})
    assert "Establishing shot" in w["prompt"] and "anime style" in w["prompt"], w
    time.sleep(1.1)
    f = ctx["data"] / "downloads" / "harbour.png"
    shutil.copy(pic, f)
    tag(f, "https://ideogram.ai/api/images/x.png", "https://ideogram.ai/g/abc")
    wait(lambda: next(x for x in reel(r["id"])["images"] if x["id"] == harbour["id"]).get("image"), "story picture pick-up")
    h = next(x for x in reel(r["id"])["images"] if x["id"] == harbour["id"])
    assert "waiting" not in h and not f.exists(), h
    assert next(x for x in state()["sites"] if x["id"] == "ideogram")["used"] >= 1
    # a watermark made on an image site, white made see-through
    wm = ok("/api/watermarks", {"name": "Made", "kind": "picture"})
    ok(f"/api/watermarks/{wm['id']}/await", {"site": "ideogram", "see_through": True})
    time.sleep(1.1)
    logo = ctx["data"].parent / "wlogo.png"
    subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", "color=c=white:s=100x100", "-vf", "drawbox=x=30:y=30:w=40:h=40:color=red:t=fill", "-frames:v", "1", str(logo)], check=True)
    f2 = ctx["data"] / "downloads" / "logo.png"
    shutil.copy(logo, f2)
    tag(f2, "https://ideogram.ai/api/images/y.png")
    wait(lambda: next(x for x in state()["watermarks"] if x["id"] == wm["id"]).get("image"), "watermark picture pick-up")
    m = next(x for x in state()["watermarks"] if x["id"] == wm["id"])
    corner = subprocess.run(["ffmpeg", "-v", "error", "-i", str(ctx["data"] / m["image"]), "-vf", "crop=4:4:0:0,format=rgba", "-f", "rawvideo", "-"], capture_output=True).stdout
    assert corner[3] < 40, "white should be see-through"
    # removing an item takes it off the clips
    ok(f"/api/reels/{r['id']}/images/{harbour['id']}", method="DELETE")
    assert "place" not in reel(r["id"])["clips"][0]["images"] and reel(r["id"])["clips"][0]["images"]["characters"] == [mira["id"]]
    ok(f"/api/watermarks/{wm['id']}", method="DELETE")
    ok(f"/api/reels/{r['id']}", method="DELETE")
    ok(f"/api/projects/{p['id']}", method="DELETE")
