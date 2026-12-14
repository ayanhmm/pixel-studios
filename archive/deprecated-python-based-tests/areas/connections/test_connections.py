"""Test groups: sites, local_models."""
import json
import os
import re
import socket
import subprocess
import sys
import threading
import time
import urllib.request
from pathlib import Path

from helpers.base import call, free_port, make_video, new_reel, ok, reel, state, tag, wait
from helpers.shared_2 import STAND_IN_HOST, _tmpdir, built, import_and_wait, make_test_glb, ok_raw, region


def t_sites(ctx):
    s = ok("/api/sites", {"name": "My Gen", "url": "https://studio.mygen.example/create", "plan": "paid",
                          "note": "$10", "domains": "cdn.mygencdn.net, https://x.othercdn.io/v"})
    assert s["id"] == "my-gen" and s["custom"] is True and s["plan"] == "paid" and s["domains"] == ["mygencdn.net", "othercdn.io"]
    site = next(x for x in state()["sites"] if x["id"] == "my-gen")
    assert site["match_domains"] == ["mygen.example", "mygencdn.net", "othercdn.io"]
    assert (ctx["data"] / "connections" / "sites" / "my-gen.json").exists()
    for bad in ({"name": "Kling", "url": "https://x.example"}, {"name": "Bad", "url": "javascript:alert(1)"},
                {"name": "Cheap", "url": "https://c.example", "plan": "cheap"}, {"name": "My Gen", "url": "https://y.example"}):
        st, d = call("POST", "/api/sites", bad)
        assert st == 400, bad
    # open APIs: a type of their own, with a Test (here an address nothing answers, so no outside network is used)
    api = ok("/api/sites", {"name": "My API", "url": "https://api.example.org/docs", "kind": "images", "type": "api", "test": "http://127.0.0.1:9/nothing"})
    assert api["type"] == "api" and api["kind"] == "images" and api["test"] == "http://127.0.0.1:9/nothing", api
    assert call("POST", "/api/sites", {"name": "Bad test", "url": "https://a.example", "type": "api", "test": "ftp://x"})[0] == 400
    assert call("POST", "/api/sites/my-gen/test")[0] == 400        # a website has no Test
    assert call("POST", "/api/sites/nope/test")[0] == 404
    t = ok("/api/sites/my-api/test")
    assert t["ok"] is False and t["error"] and t["address"] == "http://127.0.0.1:9/nothing" and t["ms"] >= 0, t
    assert next(x for x in state()["sites"] if x["id"] == "my-api")["last_test"]["ok"] is False
    assert {x["id"]: x for x in state()["sites"]}["openverse-images"]["type"] == "api" and {x["id"]: x for x in state()["sites"]}["lottiefiles"]["test_body"].startswith("{")
    ok("/api/sites/my-api", method="DELETE")
    p = ok("/api/projects", {"name": "Mine", "site": "my-gen"})
    st, d = call("DELETE", "/api/sites/my-gen")
    assert st == 400 and "project" in d["error"]
    st, d = call("DELETE", "/api/sites/kling")
    assert st == 400
    ok(f"/api/projects/{p['id']}", method="DELETE")
    ok("/api/sites/my-gen", method="DELETE")
    assert not any(x["id"] == "my-gen" for x in state()["sites"])


def t_local_models(ctx):
    """Connections → Locally hosted: a model folder with pixel-host.json is read, added through the API, started by the
    studio, tested for its role (voice, word timing, renderer), stopped, and stopped when idle; bad entries refused."""
    import socket
    def free_port():
        with socket.socket() as so:
            so.bind(("127.0.0.1", 0)); return so.getsockname()[1]
    folder = ctx["data"] / "models" / "stand-in"
    folder.mkdir(parents=True, exist_ok=True)
    (folder / "serve.py").write_text(STAND_IN_HOST)
    port = free_port()
    (folder / "pixel-host.json").write_text(json.dumps({"name": "Stand-in voice", "role": "voice", "type": "service", "start": f"{sys.executable} serve.py --port {{port}}",
                                                        "port": port, "health": "/health", "idle_minutes": 10, "start_timeout": 30, "languages": ["en", "hi"], "voices": ["v1", "v2"]}))
    assert (ctx["data"] / "models").is_dir()
    assert call("POST", "/api/local-models/read-folder", {"folder": "nope"})[0] == 400
    m = ok("/api/local-models/read-folder", {"folder": "stand-in"})
    assert m["name"] == "Stand-in voice" and m["port"] == port and m["voices"] == ["v1", "v2"] and m["folder_path"].endswith("models/stand-in"), m
    base = {k: m[k] for k in ("name", "role", "type", "start", "port", "health", "idle_minutes", "start_timeout", "languages", "voices")}
    base["folder"] = "stand-in"
    for bad in ({"port": 80}, {"port": 8799}, {"role": "wizard"}, {"type": "x"}, {"folder": "missing-folder"}, {"health": "health"}, {"name": ""}, {"folder": "", "start": "python3 x.py"}):
        assert call("POST", "/api/local-models", {**base, **bad})[0] == 400, bad
    v = ok("/api/local-models", base)
    assert v["show_in"] == "audio" and v["status"] == "stopped" and not v["folder_missing"], v
    assert call("POST", "/api/local-models", {**base, "name": "Same port"})[0] == 400   # one entry per port
    assert any(x["id"] == v["id"] for x in state()["local_models"])
    # Test starts it, speaks, and keeps the result
    t = ok(f"/api/local-models/{v['id']}/test", {"text": "Hello", "language": "en", "voice": "v2"})
    assert t["kind"] == "audio" and t["duration"] > 0.9 and t["voice"] == "v2", t
    assert call("GET", "/user-data/" + t["file"])[0] == 200
    st_ = next(x for x in state()["local_models"] if x["id"] == v["id"])
    assert st_["status"] == "running" and st_["started_here"] and st_["last_test"]["ok"], st_
    assert call("POST", f"/api/local-models/{v['id']}/test", {"voice": "bad"})[0] == 502   # the host's own error is passed on
    assert "starting:" in ok(f"/api/local-models/{v['id']}/log", method="GET")["log"]   # what it printed, for when something goes wrong
    ok(f"/api/local-models/{v['id']}/stop")
    assert next(x for x in state()["local_models"] if x["id"] == v["id"])["status"] == "stopped"
    with socket.socket() as so:
        assert so.connect_ex(("127.0.0.1", port)) != 0, "the host should be stopped"
    # the same host as a word-timing service and as a renderer
    tp, rp = free_port(), free_port()
    ti = ok("/api/local-models", {**base, "name": "Stand-in timing", "role": "timing", "port": tp, "languages": [], "voices": []})
    assert ti["show_in"] == "captions"
    tt = ok(f"/api/local-models/{ti['id']}/test")
    assert tt["kind"] == "words" and tt["words"][0]["word"] == "Hello", tt
    # (2026-12-02) a voiceover's words timed by what was heard ("Hello" 0.1–0.5, "there" 0.5–0.9 from the stand-in)
    vp = ok("/api/projects", {"name": "TEST heard p", "topic": "t", "site": "kling", "format": "vertical", "template": "story-card"})
    vr = new_reel(vp["id"], "TEST heard v", ("a", "b"))
    for c_, said_ in zip(vr["clips"], ("Hello there", "Completely different words said here today")):
        ok(f"/api/reels/{vr['id']}/clips/{c_['id']}", {"narration": said_})
    wav = _tmpdir("ps-heard-") / "v.wav"
    subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", "sine=frequency=200:duration=1.2", str(wav)], check=True)
    st, same = call("POST", f"/api/reels/{vr['id']}/clips/{vr['clips'][0]['id']}/voice/upload", raw=wav.read_bytes(), headers={"X-Filename": "v.wav"})
    sv = same["clip"]["voice"]
    assert st == 200 and [w["start"] for w in sv["words"]] == [0.1, 0.5] and not sv.get("mismatch") and sv["heard"] == "Hello there", sv
    st, other = call("POST", f"/api/reels/{vr['id']}/clips/{vr['clips'][1]['id']}/voice/upload", raw=wav.read_bytes(), headers={"X-Filename": "v.wav"})
    ov = other["clip"]["voice"]
    assert ov["mismatch"] is True and 0.1 <= ov["words"][0]["start"] < ov["words"][-1]["end"] <= 0.91, ov   # follows the speech, not the whole file
    used = ok(f"/api/reels/{vr['id']}/clips/{vr['clips'][1]['id']}/voice/use-heard", {"text": "Hello there"})
    assert used["narration"] == "Hello there" and not used["voice"].get("mismatch") and [w["end"] for w in used["voice"]["words"]] == [0.5, 0.9], used
    # (2026-12-02, the owner's clip) the model heard only the first second of a voice that speaks for 4.5 s: the words follow
    # the voice's own stretches of speech (from its silences), and it isn't called "other words"
    gapped = wav.parent / "gapped.wav"
    subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", "sine=frequency=200:duration=1", "-f", "lavfi", "-i", "anullsrc=r=44100:cl=mono:d=1",
                    "-f", "lavfi", "-i", "sine=frequency=200:duration=1", "-f", "lavfi", "-i", "anullsrc=r=44100:cl=mono:d=0.5", "-f", "lavfi", "-i", "sine=frequency=200:duration=1",
                    "-filter_complex", "[0:a]aresample=44100[a];[2:a]aresample=44100[b];[4:a]aresample=44100[c];[a][1:a][b][3:a][c]concat=n=5:v=0:a=1", str(gapped)], check=True)
    vr2 = new_reel(vp["id"], "TEST gapped v", ("a",))
    ok(f"/api/reels/{vr2['id']}/clips/{vr2['clips'][0]['id']}", {"narration": "one two three four five six"})
    st, gp = call("POST", f"/api/reels/{vr2['id']}/clips/{vr2['clips'][0]['id']}/voice/upload", raw=gapped.read_bytes(), headers={"X-Filename": "g.wav"})
    gv = gp["clip"]["voice"]
    assert st == 200 and not gv.get("mismatch") and gv.get("heard_partial") and len(gv["speech"]) == 3, gv
    assert gv["words"][0]["start"] < 0.1 and gv["words"][-1]["end"] > 4.3 and not any(1.05 < w["start"] < 1.95 or 3.05 < w["start"] < 3.45 for w in gv["words"]), gv["words"]   # none starts in a silence (1–2 s, 3–3.5 s)
    ok(f"/api/reels/{vr2['id']}", method="DELETE")
    # (2026-12-02) a voice card's studio effects: checked, and put on each voice it makes
    st, d = call("POST", "/api/projects", {"id": vp["id"], "voices": [{"name": "Deep", "model": v["id"], "effects": {"voice": {"pitch": 40}}}]})
    assert st == 400 and "pitch" in d["error"], d
    st, d = call("POST", "/api/projects", {"id": vp["id"], "voices": [{"name": "Deep", "model": v["id"], "effects": {"voice": {"wobble": 1}}}]})
    assert st == 400 and "wobble" in d["error"], d
    ok("/api/projects", {"id": vp["id"], "voices": [{"name": "Deep", "model": v["id"], "default": True, "effects": {"clean": {"normalize": True}, "voice": {"pitch": -3, "echo": "room"}}}]})
    made = ok(f"/api/reels/{vr['id']}/clips/{vr['clips'][1]['id']}/voice", {})["voice"]
    assert made["effects"] == {"clean": {"normalize": True}, "voice": {"pitch": -3, "echo": "room"}} and made["duration"] > 0.5, made
    ok("/api/projects", {"id": vp["id"], "voices": []})
    # a recorded or uploaded voice isn't marked for a model to remake when the narration changes; ⟳ times it again
    c0u = ok(f"/api/reels/{vr['id']}/clips/{vr['clips'][0]['id']}", {"narration": "Hello there my friend"})
    assert not c0u.get("voice_remake") and c0u["voice_stale"] is True, c0u
    rt = ok(f"/api/reels/{vr['id']}/clips/{vr['clips'][0]['id']}/voice/retime")
    assert not rt["voice_stale"] and [w["word"] for w in rt["voice"]["words"]] == ["Hello", "there", "my", "friend"] and rt["voice"]["words"][-1]["end"] <= 0.91, rt["voice"]
    ok(f"/api/reels/{vr['id']}", method="DELETE")
    ok(f"/api/projects/{vp['id']}", method="DELETE")
    re_ = ok("/api/local-models", {**base, "name": "Stand-in renderer", "role": "render", "port": rp, "show_in": "audio"})
    assert re_["show_in"] == "render", re_   # the role decides the section (renderers apart from generators, 2026-11-30); show_in is ignored
    tr = ok(f"/api/local-models/{re_['id']}/test")
    assert tr["kind"] == "video" and abs(tr["duration"] - 2) < 0.2, tr
    assert call("GET", "/user-data/" + tr["file"])[0] == 200
    # a background remover (role cutout): in Connections → Background removal; its Test cuts the sample apple out
    cu = ok("/api/local-models", {**base, "name": "Stand-in cutout", "role": "cutout", "port": free_port()})
    assert cu["show_in"] == "background-removal", cu
    tc = ok(f"/api/local-models/{cu['id']}/test")
    assert tc["ok"] is True and tc["kind"] == "image" and tc["file"].endswith("-cutout.png"), tc
    assert call("GET", "/user-data/" + tc["file"])[0] == 200   # its result is shown in the card
    assert next(x for x in state()["sites"] if x["id"] == cu["id"])["kind"] == "background-removal"
    ok(f"/api/local-models/{cu['id']}", method="DELETE")
    # a page-type entry with no start command: started elsewhere, so the studio only checks it
    pg = ok("/api/local-models", {"name": "Some web UI", "role": "image", "type": "page", "port": rp, "start": "", "folder": "", "page_path": "/", "health": "/health"} | {"port": free_port()})
    assert call("POST", f"/api/local-models/{pg['id']}/start")[0] == 502   # nothing there, no start command
    ok(f"/api/local-models/{pg['id']}", method="DELETE")
    # a start command that fails shows its log
    bad = ok("/api/local-models", {**base, "name": "Broken", "port": free_port(), "start": "echo oops-it-broke; exit 3"})
    st_, d = call("POST", f"/api/local-models/{bad['id']}/start")
    assert st_ == 502 and "oops-it-broke" in d["error"], d
    ok(f"/api/local-models/{bad['id']}", method="DELETE")
    # stopped when idle (the watcher looks every 15 s)
    ok("/api/local-models", {"id": v["id"], "idle_minutes": 0.05})
    ok(f"/api/local-models/{v['id']}/start")
    wait(lambda: next(x for x in state()["local_models"] if x["id"] == v["id"])["status"] == "stopped", "idle stop", 60)
    # every entry is also a site of its role's kind: a project can be made on a local renderer, which then can't be removed
    sites = {x["id"]: x for x in state()["sites"]}
    assert sites[re_["id"]]["kind"] == "render" and sites[re_["id"]]["local"] and sites[ti["id"]]["kind"] == "captions" and sites[v["id"]]["kind"] == "audio"
    # a local renderer's watermark areas and marked times, like a video site's: new projects on it start cropped and trimmed
    ok(f"/api/sites/{re_['id']}/watermarks", {"areas": [{"label": "logo", "x": 80, "y": 90, "w": 20, "h": 10}], "times": [{"from": 0, "to": 0.5}]})
    rs = next(x for x in state()["sites"] if x["id"] == re_["id"])
    assert rs["watermarks_own"] and rs["watermarks"][0]["label"] == "logo" and rs["times"] and rs["trim_start"] == 0.5, rs
    lp = ok("/api/projects", {"name": "On my Mac", "topic": "t", "site": re_["id"], "format": "vertical"})
    assert lp["crop"]["bottom"] >= 10 or lp["crop"]["right"] >= 20, lp["crop"]   # cut away from the start
    assert call("POST", "/api/projects", {"name": "Voice as site", "topic": "t", "site": v["id"], "format": "vertical"})[0] == 400   # a voice doesn't make videos
    st_, d = call("DELETE", f"/api/local-models/{re_['id']}")
    assert st_ == 400 and "On my Mac" in d["error"], d
    assert call("POST", "/api/local-models", {"id": re_["id"], "role": "voice"})[0] == 400   # its role can't change while a project uses it
    # a scene made on this Mac: the page's HTML goes to the project's renderer, the MP4 becomes the clip's video
    rr = ok("/api/reels", {"project_id": lp["id"], "title": "Made here", "prompts": [{"visual": "a sea"}, {"visual": "a hill", "maker": "site:kling"}]})
    c1, c2 = rr["clips"][0]["id"], rr["clips"][1]["id"]
    scene = '<div class="ps-scene" style="position:absolute;inset:0;background:url(\'/template-samples/place.svg\') center/cover"><img src="/template-samples/character-a.svg"></div>'
    assert call("POST", f"/api/reels/{rr['id']}/clips/{c1}/render", {"html": "", "duration": 2})[0] == 400
    assert call("POST", f"/api/reels/{rr['id']}/clips/{c1}/render", {"html": scene, "duration": 0})[0] == 400
    st_, d = call("POST", f"/api/reels/{rr['id']}/clips/{c2}/render", {"html": scene, "duration": 2})
    assert st_ == 400 and "online site" in d["error"], d   # that scene is made on Kling
    d = ok(f"/api/reels/{rr['id']}/clips/{c1}/render", {"html": scene, "duration": 1.5, "sig": "abc123"})
    assert d["rendered"]["sig"] == "abc123"   # what it was drawn from: Compile makes it again when that changes
    # (2026-12-04) a template's watermark layer draws the watermarks into the scene: that file isn't stamped again at Build
    wm = ok("/api/watermarks", {"name": "In scene", "kind": "text", "text": "@in", "color": "#ff0000", "place": {"x": 50, "y": 50, "size": 20, "opacity": 100}})["id"]
    ok(f"/api/reels/{rr['id']}/clips/{c1}", {"brand": {"marks": [{"mark": wm}]}})
    red = lambda: region(ctx["data"] / "work" / "reels" / reel(rr["id"])["folder"] / "final.mp4", 160, 800, 760, 320)
    def made(**extra):
        d = ok(f"/api/reels/{rr['id']}/clips/{c1}/render", {"html": scene, "duration": 1.5, "sig": "abc123", **extra})
        ok(f"/api/reels/{rr['id']}/clips/{c2}", {"edit": {"skip": True}})
        for _ in range(60):   # (the new file is read first)
            code, said = call("POST", f"/api/reels/{rr['id']}/build?wait=1")
            if code != 409: break
            time.sleep(0.5)
        assert code == 200, said
        return d, red()
    stamped, with_stamp = made()
    assert "marked_file" not in stamped["rendered"], stamped["rendered"]
    drawn, without = made(watermarks_drawn=True, sig_plain="plain1")
    assert drawn["rendered"]["sig_plain"] == "plain1" and drawn["original_file"].endswith(drawn["rendered"]["marked_file"]), drawn["rendered"]
    assert with_stamp != without, "the watermark is stamped on a plain scene, and not a second time on one drawn with it"
    ok(f"/api/reels/{rr['id']}/clips/{c1}", {"brand": None})
    ok(f"/api/reels/{rr['id']}/clips/{c2}", {"edit": None})
    ok(f"/api/watermarks/{wm}", method="DELETE")
    tpl = ok("/api/templates", {"name": "TEST marked tpl", "from": state()["templates"]["templates"][0]["id"]})
    kept = ok("/api/templates", {"id": tpl["id"], "cast": {"layers": {"watermark": {"x": 20, "y": 30, "size": 25, "opacity": 60, "z": 3}}}})
    assert kept["cast"]["layers"]["watermark"]["z"] == 3, kept.get("cast")
    assert call("POST", "/api/templates", {"id": tpl["id"], "cast": {"layers": {"watermark": {"size": 200}}}})[0] == 400
    assert call("POST", "/api/templates", {"id": tpl["id"], "cast": {"layers": {"watermark": {"rotate": 1}}}})[0] == 400
    ok(f"/api/templates/{tpl['id']}", method="DELETE")
    # a background video (Catalog → Videos) is cut to the scene's length and sent as a file, never inside the HTML
    bv = ok_raw("/api/videos/upload?name=Render%20bg&quality=360", ctx["videos"]["wide"])
    vscene = f'<div class="ps-scene"><div class="bg"><video data-start="0" data-duration="1.5" muted playsinline src="/{urllib.parse.quote(bv["url"])}#t=0.5"></video></div></div>'
    d = ok(f"/api/reels/{rr['id']}/clips/{c1}/render", {"html": vscene, "duration": 1.5})
    assert d["rendered"]["renderer"] == re_["id"], d
    ok(f"/api/videos/{bv['id']}?force=1", method="DELETE")
    # (2026-12-03) a 3D character in a scene (the 3D player add-on): its model, the player and three.js go inside the page
    glb = make_test_glb(ctx)
    if glb:
        up = ok_raw("/api/3d-player/upload?name=Render%20model", glb)
        tscene = f'<div class="ps-scene"><div class="c"><img src="/template-samples/character-a.svg" data-ps3d="/user-data/{up["file"]}" data-ps3d-moves="[]"></div></div>'
        d3 = ok(f"/api/reels/{rr['id']}/clips/{c1}/render", {"html": tscene, "duration": 1.5})
        assert d3["rendered"]["renderer"] == re_["id"], d3
        bad3 = tscene.replace(up["file"], "media/images/models/../../../settings.txt")
        st_, d3 = call("POST", f"/api/reels/{rr['id']}/clips/{c1}/render", {"html": bad3, "duration": 1.5})
        assert st_ == 502 and ("3D model was not put inside" in d3["error"] or "pictures were not put inside" in d3["error"]), (st_, d3)   # a path outside the models folder is left alone, never read
        # (code review 2026-12-08 #35) a model too big for the renderer: a warning when it's added, a clear refusal when rendered
        big = ctx["data"].parent / "big-model.glb"
        big.write_bytes(b"glTF" + os.urandom(16_000_000))   # (random bytes don't squeeze: about 21 MB packed)
        upb = ok_raw("/api/3d-player/upload?name=Big%20model", big)
        big.unlink()
        assert "can't be made" in upb.get("warning", ""), upb
        st_, d3 = call("POST", f"/api/reels/{rr['id']}/clips/{c1}/render", {"html": tscene.replace(up["file"], upb["file"]), "duration": 1.5})
        assert st_ == 502 and "too big to render together" in d3["error"], (st_, d3)
    assert d["rendered"]["renderer"] == re_["id"] and d["rendered"]["width"] == 1080 and d["rendered"]["height"] == 1920 and not d.get("rendering"), d
    wait(lambda: reel(rr["id"])["clips"][0]["status"] == "ready", "rendered clip processed", 60)
    cl = reel(rr["id"])["clips"][0]
    assert cl["original"].startswith(f"downloads/{re_['id']}/") and abs(cl["duration"] - 1.5) < 0.2 and cl["source_site"] == re_["id"], cl
    # (2026-12-03) a scene made while a video builds waits its turn in the build queue, shows there, and can be taken out while it waits
    import threading
    qv = new_reel("cinematic-nature", "TEST scene queue", ("a",))
    import_and_wait(qv, 0, make_video(ctx["data"].parent / "sq-long.mp4", 1080, 1920, secs=20))
    ok(f"/api/reels/{qv['id']}/build")
    wait(lambda: ok(f"/api/reels/{qv['id']}/progress", method="GET")["state"] == "running", "video building", timeout=20)
    qv2 = new_reel("cinematic-nature", "TEST scene queue 2", ("a",))   # a video waiting: the scene goes ahead of it
    import_and_wait(qv2, 0, make_video(ctx["data"].parent / "sq-short.mp4", 540, 960, secs=2))
    ok(f"/api/reels/{qv2['id']}/build")
    got = {}
    def ask(tag):
        got[tag] = call("POST", f"/api/reels/{rr['id']}/clips/{c1}/render", {"html": scene, "duration": 1})
        got[tag + "-other"] = reel(qv2["id"]).get("final")   # the waiting video isn't built yet when the scene is made
    th = threading.Thread(target=ask, args=("first",)); th.start()
    key = f"{rr['id']}--{c1}"
    wait(lambda: any(j.get("kind") == "scene" for j in ok("/api/builds", method="GET")["jobs"]), "scene in line", timeout=10)
    jobs = ok("/api/builds", method="GET")["jobs"]
    sj = next(j for j in jobs if j.get("kind") == "scene")
    assert sj["state"] == "queued" and sj["position"] == 2 and sj["clip"] == c1 and sj["scene"] == "“Clip 1”" and jobs[0]["video"] == qv["id"], jobs
    assert [j["video"] for j in jobs] == [qv["id"], rr["id"], qv2["id"]] and jobs[2]["position"] == 3, jobs   # ahead of the waiting video
    assert ok(f"/api/reels/{qv2['id']}/progress", method="GET")["now"].endswith("3rd in line")
    assert "rendering" not in reel(rr["id"])["clips"][0]   # not marked as being made while it only waits
    assert ok(f"/api/reels/{qv['id']}/progress", method="GET")["state"] == "running"   # the video's own progress is untouched
    st_, d = call("POST", f"/api/reels/{rr['id']}/clips/{c1}/render", {"html": scene, "duration": 1})
    assert st_ == 409 and "already" in d["error"], d   # in line once
    ok(f"/api/builds/{key}", method="DELETE")   # taken out while it waits
    th.join(20)
    assert got["first"][0] == 409 and "Cancelled" in got["first"][1]["error"], got
    th = threading.Thread(target=ask, args=("second",)); th.start()   # asked again: made once the video has built
    wait(lambda: ok(f"/api/reels/{qv['id']}/progress", method="GET")["state"] == "done", "video built", timeout=120)
    th.join(60)
    assert got["second"][0] == 200 and got["second"][1]["rendered"]["duration"] == 1, got["second"]
    assert not got["second-other"], "the waiting video was built before the scene"
    wait(lambda: ok(f"/api/reels/{qv2['id']}/progress", method="GET")["state"] == "done", "second video built", timeout=60)
    assert ok("/api/builds", method="GET")["jobs"] == [] and not list((ctx["data"] / "work" / "builds").rglob("*--*.json"))
    ok(f"/api/reels/{qv['id']}", method="DELETE")
    ok(f"/api/reels/{qv2['id']}", method="DELETE")
    # (2026-12-08, owner: "cancel build" in a clip's details) a scene being made is stopped midway: nothing is saved
    before = next(x for x in reel(rr["id"])["clips"] if x["id"] == c1)
    def ask_stop():   # (the queue videos above are gone: only the scene's own answer)
        got["stopped"] = call("POST", f"/api/reels/{rr['id']}/clips/{c1}/render", {"html": scene, "duration": 1})
    th = threading.Thread(target=ask_stop)
    scene_was, scene = scene, scene + '<i class="slow-render"></i>'
    th.start()
    wait(lambda: next(x for x in reel(rr["id"])["clips"] if x["id"] == c1).get("rendering"), "scene being made", timeout=20)
    t0 = time.time()
    ok(f"/api/builds/{key}", method="DELETE")
    th.join(20)
    scene = scene_was
    assert got["stopped"][0] == 409 and "Cancelled" in got["stopped"][1]["error"] and time.time() - t0 < 5, got["stopped"]
    after = next(x for x in reel(rr["id"])["clips"] if x["id"] == c1)
    assert not after.get("rendering") and after.get("rendered") == before.get("rendered") and after.get("original") == before.get("original"), after
    assert ok("/api/builds", method="GET")["jobs"] == []
    assert ok(f"/api/reels/{rr['id']}/clips/{c1}/render", {"html": scene, "duration": 1})["rendered"]["duration"] == 1   # and it can be made again at once
    # a scene's voice, made here by the voice model: plain (one go) when the project or video says so; expressive (new projects) line by line with
    # emotions and pauses; word timings from the timing model; made again = the old one to Recently deleted
    assert call("POST", f"/api/reels/{rr['id']}/clips/{c1}/voice", {})[0] == 400   # no narration yet
    for bad in ({"intensity": 2}, {"speed": 3}, {"pause_after": -1}, {"emotion": 5}, {"lines": "x"}, {"lines": [{"text": ""}]}, {"lines": [{"text": "a", "speed": 9}]}):
        assert call("POST", f"/api/reels/{rr['id']}/clips/{c1}", bad)[0] == 400, bad
    ok(f"/api/reels/{rr['id']}/clips/{c1}", {"narration": "One. Two! Three [pause 0.5] four"})
    ok(f"/api/reels/{rr['id']}", {"voice_style": "plain"})   # its new project speaks expressively; this video is set to plain
    d = ok(f"/api/reels/{rr['id']}/clips/{c1}/voice", {})
    vo = d["voice"]
    assert vo["style"] == "plain" and vo["lines"] == 1 and vo["model"] == v["id"] and 0.9 < vo["duration"] < 1.2, vo
    a1 = next(x for x in state()["audio"] if x["id"] == vo["audio"])
    assert ok(f"/api/audio/{vo['audio']}", {"tags": "Banana, voice"})["tags"] == ["banana", "voice"]
    assert call("POST", f"/api/audio/{vo['audio']}", {"tags": ["x" * 31]})[0] == 400
    assert a1["kind"] == "voice" and a1["reel"] == rr["id"] and a1["clip"] == c1 and a1["name"].endswith("scene 1 voice"), a1
    # the words are the script's, whisper only times them (it heard "Hello there": 2 words for 4, so spread over 0.1–0.9 s)
    assert [w["word"] for w in vo["words"]] == ["One.", "Two!", "Three", "four"] and vo["words"][0]["start"] == 0.1 and vo["words"][-1]["end"] == 0.9, vo["words"]
    ok(f"/api/reels/{rr['id']}/clips/{c1}", {"narration": "दिल धड़कता"})   # as many words as whisper heard: each takes its time
    # (2026-12-01) Needs remake: kept until the voice is made again (any way), then off; true or false only
    assert call("POST", f"/api/reels/{rr['id']}/clips/{c1}", {"voice_remake": "yes"})[0] == 400
    ok(f"/api/reels/{rr['id']}/clips/{c1}", {"voice_remake": True})
    assert next(x for x in reel(rr["id"])["clips"] if x["id"] == c1)["voice_remake"] is True
    vw = ok(f"/api/reels/{rr['id']}/clips/{c1}/voice", {})["voice"]["words"]
    assert "voice_remake" not in next(x for x in reel(rr["id"])["clips"] if x["id"] == c1)
    # (2026-12-01) the new voice is in the scene's own file too (it used to be only in memory, and a restart brought the old one back)
    cf = next(p for p in Path(ctx["data"]).rglob(f"clips/{c1}.json") if p.is_file() and "versions" not in p.parts)
    assert json.loads(cf.read_text())["voice"]["audio"] == next(x for x in reel(rr["id"])["clips"] if x["id"] == c1)["voice"]["audio"], cf
    # a voice whose recording is gone is flagged (Compile makes it again; a build refuses until then)
    va = next(x for x in reel(rr["id"])["clips"] if x["id"] == c1)["voice"]["audio"]
    assert not next(x for x in reel(rr["id"])["clips"] if x["id"] == c1).get("voice_missing")
    st_, _ = call("DELETE", f"/api/audio/{va}?force=1")
    assert st_ == 200, st_
    assert next(x for x in reel(rr["id"])["clips"] if x["id"] == c1).get("voice_missing") is True
    ok(f"/api/reels/{rr['id']}/clips/{c1}", {"narration": "दिल धड़कता है"})   # its words changed: Needs remake turns on by itself
    assert next(x for x in reel(rr["id"])["clips"] if x["id"] == c1).get("voice_remake") is True
    ok(f"/api/reels/{rr['id']}/clips/{c1}", {"narration": "दिल धड़कता", "voice_remake": False})   # unless the edit says otherwise
    assert "voice_remake" not in next(x for x in reel(rr["id"])["clips"] if x["id"] == c1)
    assert vw == [{"word": "दिल", "start": 0.1, "end": 0.5}, {"word": "धड़कता", "start": 0.5, "end": 0.9}], vw
    # (2026-12-02) a built video has its scenes' voices mixed in: making one again marks it out of date (it used to stay
    # "built", so the finished video kept the old voice with nothing saying so)
    one = ok("/api/reels", {"project_id": lp["id"], "title": "Voice then build", "prompts": [{"visual": "a sea", "maker": "site:kling"}]})
    ok(f"/api/reels/{one['id']}/clips/{one['clips'][0]['id']}", {"narration": "One two"})
    import_and_wait(one, 0, ctx["videos"]["tall"])
    ok(f"/api/reels/{one['id']}/build?wait=1")   # (this group has its own "built" further down)
    assert not reel(one["id"]).get("final_stale"), reel(one["id"]).get("final_stale")
    ok(f"/api/reels/{one['id']}/clips/{one['clips'][0]['id']}/voice", {})
    assert reel(one["id"])["final_stale"] is True
    # (2026-12-02) the voice volume: 50–300 %, per video (else the project's); changing it marks the build out of date,
    # and the built voice is louder; "loudness" off or normal
    def mean_db(rid):
        f = Path(ctx["data"]) / reel(rid)["final"]
        out = subprocess.run(["ffmpeg", "-hide_banner", "-i", str(f), "-af", "volumedetect", "-f", "null", "-"], capture_output=True, text=True).stderr
        return float(re.search(r"mean_volume: (-?[\d.]+) dB", out).group(1))
    for bad in ({"voice_volume": 20}, {"voice_volume": 400}, {"voice_volume": "loud"}, {"loudness": "max"}):
        assert call("POST", f"/api/reels/{one['id']}", bad)[0] == 400, bad
    ok(f"/api/reels/{one['id']}", {"audio": {"clip_volume": 0}})   # only the voice, to measure it
    ok(f"/api/reels/{one['id']}/build?wait=1")
    quiet = mean_db(one["id"])
    ok(f"/api/reels/{one['id']}", {"voice_volume": 250})
    assert reel(one["id"])["final_stale"] is True
    ok(f"/api/reels/{one['id']}/build?wait=1")
    loud = mean_db(one["id"])
    assert loud > quiet + 4, (quiet, loud)
    ok(f"/api/projects", {"id": lp["id"], "voice_volume": 150, "loudness": "normal"})
    ok(f"/api/reels/{one['id']}", {"voice_volume": None})   # back to the project's
    ok(f"/api/reels/{one['id']}/build?wait=1")
    ok(f"/api/projects", {"id": lp["id"], "voice_volume": None, "loudness": None})
    ok(f"/api/reels/{one['id']}", method="DELETE")
    ok(f"/api/reels/{rr['id']}/clips/{c1}", {"narration": "One. Two! Three [pause 0.5] four"})
    assert call("POST", f"/api/reels/{rr['id']}", {"voice_style": "loud"})[0] == 400
    ok(f"/api/reels/{rr['id']}", {"voice_style": "expressive"})
    vo2 = ok(f"/api/reels/{rr['id']}/clips/{c1}/voice", {})["voice"]
    assert vo2["style"] == "expressive" and vo2["lines"] == 4 and 4.8 < vo2["duration"] < 5.3, vo2   # 4 pieces of 1 s, pauses 0.25 + 0.25 + 0.5
    assert vo["audio"] not in {x["id"] for x in state()["audio"]} and any(x["meta"].get("id") == vo["audio"] for x in ok("/api/bin", method="GET")["items"])
    ok(f"/api/reels/{rr['id']}/clips/{c1}", {"lines": [{"text": "Hi", "emotion": "sad", "pause_after": 1}, {"text": "there", "emotion": "excited", "intensity": 0.5}], "pause_after": 0.5})
    vo3 = ok(f"/api/reels/{rr['id']}/clips/{c1}/voice", {})["voice"]
    assert vo3["lines"] == 2 and 3.3 < vo3["duration"] < 3.8, vo3   # sad is slower, so a little longer; 1 s pause between, 0.5 s after
    # the scene lasts as long as its voice (+0.8 s) until its length is set by hand
    cl = reel(rr["id"])["clips"][0]
    assert cl["length"] == round(vo3["duration"] + 0.8, 1) and cl.get("length_auto") is True, cl.get("length")
    ok(f"/api/reels/{rr['id']}/clips/{c1}", {"length": cl["length"]})   # sent again unchanged: still follows the voice
    assert reel(rr["id"])["clips"][0].get("length_auto") is True
    # (code review 2026-12-08 #3) made again by the voice model with a voice piece after it: the piece stays in the
    # scene's automatic length (it used to drop to the new voice alone + 0.8 s, cutting the piece off)
    ptone = ctx["data"].parent / "lm-piece.wav"
    subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", "sine=f=350:duration=1.5", str(ptone)], check=True)
    st_, pa = call("POST", "/api/audio/upload?kind=voice&name=TEST%20lm%20piece", raw=ptone.read_bytes(), headers={"X-Filename": "piece.wav"})
    assert st_ == 200, pa
    pc = ok(f"/api/reels/{rr['id']}/clips/{c1}/voice-more", {"pieces": [{"audio": pa["id"], "start": "after", "offset": 0.2}]})["voice_more"][0]
    vo4 = ok(f"/api/reels/{rr['id']}/clips/{c1}/voice", {})["voice"]
    cl = reel(rr["id"])["clips"][0]
    want = round(vo4["duration"] + 0.15 + 0.2 + pc["duration"] + 0.65, 1)
    assert cl.get("length_auto") is True and abs(cl["length"] - want) < 0.11 and cl["length"] > round(vo4["duration"] + 0.8, 1) + 1, (cl["length"], want, vo4["duration"])
    ok(f"/api/reels/{rr['id']}/clips/{c1}/voice-more", {"pieces": []})
    ok(f"/api/reels/{rr['id']}/clips/{c1}", {"length": 9})
    ok(f"/api/reels/{rr['id']}/clips/{c1}/voice", {})
    cl = reel(rr["id"])["clips"][0]
    assert cl["length"] == 9 and not cl.get("length_auto"), cl.get("length")
    # Build mixes each scene's voice in at its scene (the clip's own sound muted here, so only the voice is heard)
    ok(f"/api/reels/{rr['id']}", {"audio": {"clip_volume": 0, "tracks": []}})
    built = ok(f"/api/reels/{rr['id']}/build?wait=1", {})
    vd = subprocess.run(["ffmpeg", "-v", "info", "-i", str(ctx["data"] / built["final"]), "-af", "volumedetect", "-f", "null", "-"], capture_output=True, text=True).stderr
    peak = float(re.search(r"max_volume: (-?[0-9.]+) dB", vd).group(1))
    assert peak > -30, vd[-400:]   # the voice is in the finished video
    # background music: one track under the whole video, looped and quiet; checked, mixed in at Build, and taken away
    bg = reel(rr["id"])["clips"][0]["voice"]["audio"]
    for bad in ({"id": "nope"}, {"id": bg, "volume": 150}, {"id": bg, "fade_in": 20}, "loud"):
        assert call("POST", f"/api/reels/{rr['id']}", {"background_music": bad})[0] == 400, bad
    ok(f"/api/reels/{rr['id']}", {"background_music": {"id": bg, "volume": 12, "fade_in": 1, "fade_out": 2}})
    assert reel(rr["id"])["background_music"]["volume"] == 12
    ok(f"/api/reels/{rr['id']}/build?wait=1", {})
    ok(f"/api/reels/{rr['id']}", {"background_music": None})
    assert "background_music" not in reel(rr["id"])
    ok(f"/api/reels/{rr['id']}", {"audio": None})
    # the project's own emotion table
    for bad in ({"emotions": {"Bad Name": {}}}, {"emotions": {"x": {"speed": 5}}}, {"emotions": "x"}):
        assert call("POST", "/api/projects", {"id": lp["id"], **bad})[0] == 400, bad
    ok("/api/projects", {"id": lp["id"], "emotions": {"hopeful": {"speed": 1.04, "pitch": 1, "pause": 0.3}}})
    pj = next(x for x in state()["projects"] if x["id"] == lp["id"])
    assert pj["emotions"]["hopeful"] == {"speed": 1.04, "pitch": 1.0, "volume": 0.0, "reverb": 0.0, "pause": 0.3} and "excited" in state()["voice_emotions"], pj["emotions"]
    ok(f"/api/reels/{rr['id']}", {"voice_style": None})
    ok(f"/api/reels/{rr['id']}", method="DELETE")
    ok(f"/api/projects/{lp['id']}", method="DELETE")
    for x in (v, ti, re_):
        ok(f"/api/local-models/{x['id']}", method="DELETE")   # stops it; its folder stays
    assert (folder / "serve.py").exists() and not state()["local_models"]
