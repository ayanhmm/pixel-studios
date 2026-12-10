"""Test groups: prop_maker, sculta_prop_maker, film_editor, music_beds, sound_recipes, abc_tunes, sfxr_text."""
import hashlib
import json
import re
import shutil
import subprocess
import urllib.request

from areas.addons.test_addons import player_variant
from helpers.base import B, PORT, ROOT, call, new_reel, ok, reel, skip, state
from helpers.shared_2 import built, call_on, check_spec, import_and_wait, page_source


def t_prop_maker(ctx):
    """2026-12-09: the 3D player's Prop maker (user-accessible-features/prop maker: our own generator, recipes as data): a nested add-on,
    its page and recipes served (not its server code), the recipes route, every recipe built for real (node); without its folder there
    is no route and no script, and the player's page is still there."""
    st = state()
    by = {a["id"]: a for a in st.get("addons", [])}
    assert "prop-maker" in by and not by["prop-maker"].get("problem"), list(by)
    assert by["prop-maker"]["scripts"] == ["/addons/prop-maker/page/prop-engine.js"], by["prop-maker"]["scripts"]
    assert "/addons/3d-player/page/prop-form.js" in by["3d-player"]["scripts"], by["3d-player"]["scripts"]
    base = f"http://127.0.0.1:{PORT}"
    assert urllib.request.urlopen(base + "/addons/prop-maker/page/prop-engine.js").status == 200
    for bad in ("/addons/prop-maker/server/PropMakerAddOn.java", "/addons/prop-maker/user-data/x"):
        try: urllib.request.urlopen(base + bad); raise AssertionError("served " + bad)
        except urllib.error.HTTPError as e: assert e.code in (404, 403), (bad, e.code)
    code, body = call("GET", "/api/prop-maker/recipes")
    assert code == 200 and {"sword", "shield", "bow", "spear", "mace", "gada", "wheel", "pillar", "throne", "crown", "lamp"} <= {r["id"] for r in body["recipes"]}, body
    assert all(r["params"] and r["parts"] for r in body["recipes"])
    # (2026-12-10) Draw a prop: a drawn recipe is kept in the studio's user data and listed with the others; a broken one is refused
    mine = {"id": "drawn", "name": "My Pot!", "what": "Drawn from scratch.", "params": [{"key": "size", "label": "Size", "type": "number", "min": 0.25, "max": 3, "step": 0.05, "def": 1}],
            "materials": {"m0": {"color": "#aa0000"}}, "parts": [{"shape": "box", "size": [1, 1, 1], "mat": "m0"}]}
    first, second = ok("/api/prop-maker/recipes", {"recipe": mine})["recipe"], ok("/api/prop-maker/recipes", {"recipe": mine})["recipe"]
    assert (first["id"], second["id"]) == ("my-my-pot", "my-my-pot-2"), (first["id"], second["id"])
    assert {"my-my-pot", "my-my-pot-2", "sword"} <= {r["id"] for r in call("GET", "/api/prop-maker/recipes")[1]["recipes"]}
    for bad in ({}, {**mine, "parts": []}, {**mine, "name": ""}, {**mine, "name": "../../x" * 20}):
        st, e = call("POST", "/api/prop-maker/recipes", {"recipe": bad})
        assert st == 400, (bad, st, e)
    node = shutil.which("node")
    if node:
        r = subprocess.run([node, str(ROOT / "user-additional-features/3d player/user-accessible-features/prop maker/tests/prop_maker_test.mjs")], capture_output=True, text=True, timeout=300)
        assert r.returncode == 0, (r.stdout + r.stderr)[-1500:]
    else:
        skip("the prop maker's generator (no node)")

    def only_this(port, state_):
        ids = {a["id"] for a in state_.get("addons", [])}
        assert {"3d-player", "prop-maker"} <= ids and not ids & {"movement-maker", "sculta-prop-maker"}, ids
        assert call_on(port, "GET", "/api/prop-maker/recipes")[0] == 200 and call_on(port, "GET", "/api/sculta-prop-maker/recipes")[0] != 200
    player_variant(ctx, "props", ["prop maker"], only_this)


def t_sculta_prop_maker(ctx):
    """2026-12-09: the 3D player's Sculta prop maker (GPL-3.0, optional, its own folder): listed, its page, Sculta's files and licence
    served (not its server code), recipes route, every recipe made with the real wasm (node); the GPL note and the licence are in
    its folder; nothing outside it mentions Sculta's files; without the folder there's no engine."""
    st = state()
    by = {a["id"]: a for a in st.get("addons", [])}
    assert "sculta-prop-maker" in by and not by["sculta-prop-maker"].get("problem"), list(by)
    assert by["sculta-prop-maker"]["scripts"] == ["/addons/sculta-prop-maker/page/sculta-engine.js"], by["sculta-prop-maker"]["scripts"]
    base = f"http://127.0.0.1:{PORT}"
    for u in ("/addons/sculta-prop-maker/page/sculta-engine.js", "/addons/sculta-prop-maker/sculta/edge.js", "/addons/sculta-prop-maker/sculta/sculta.wasm", "/addons/sculta-prop-maker/sculta/LICENSE"):
        assert urllib.request.urlopen(base + u).status == 200, u
    try: urllib.request.urlopen(base + "/addons/sculta-prop-maker/server/ScultaPropMakerAddOn.java"); raise AssertionError("served its server code")
    except urllib.error.HTTPError as e: assert e.code in (404, 403), e.code
    code, body = call("GET", "/api/sculta-prop-maker/recipes")
    assert code == 200 and {"goblet", "cogwheel", "arch-window", "trident", "vase"} <= {r["id"] for r in body["recipes"]}, body
    mine = {"id": "drawn", "name": "My Cup", "params": [{"key": "size", "label": "Size", "type": "number", "min": 0.25, "max": 3, "step": 0.05, "def": 1}], "script": ["s1 = box({size},{size},{size})"]}
    assert ok("/api/sculta-prop-maker/recipes", {"recipe": mine})["recipe"]["id"] == "my-my-cup"
    assert "my-my-cup" in {r["id"] for r in call("GET", "/api/sculta-prop-maker/recipes")[1]["recipes"]}
    st, e = call("POST", "/api/sculta-prop-maker/recipes", {"recipe": {**mine, "script": []}})
    assert st == 400, (st, e)
    folder = ROOT / "user-additional-features/3d player/user-accessible-features/sculta prop maker"
    assert "GNU GENERAL PUBLIC LICENSE" in (folder / "sculta/LICENSE").read_text() and "GPL" in (folder / "README.md").read_text()
    # the licence stays contained: no other file of the studio reads Sculta's files (the one place is its own folder)
    for f in list(ROOT.glob("src/**/*.java")) + list(ROOT.glob("static/*.js")) + list((ROOT / "user-additional-features").glob("*/page/*.js")) + list((ROOT / "user-additional-features").glob("*/server/*.java")) \
            + list((ROOT / "user-additional-features/3d player/user-accessible-features/movement maker").glob("page/*.js")) + list((ROOT / "user-additional-features/3d player/user-accessible-features/prop maker").glob("page/*.js")):
        assert "sculta/edge" not in f.read_text(errors="ignore") and "sculta.wasm" not in f.read_text(errors="ignore"), "Sculta's files are used outside its folder: " + str(f)
    node = shutil.which("node")
    if node:
        r = subprocess.run([node, str(folder / "tests/sculta_prop_maker_test.mjs")], capture_output=True, text=True, timeout=600)
        assert r.returncode == 0, (r.stdout + r.stderr)[-1500:]
    else:
        skip("the Sculta prop maker's recipes (no node)")

    def only_this(port, state_):
        ids = {a["id"] for a in state_.get("addons", [])}
        assert {"3d-player", "sculta-prop-maker"} <= ids and not ids & {"movement-maker", "prop-maker"}, ids
        assert call_on(port, "GET", "/api/sculta-prop-maker/recipes")[0] == 200 and call_on(port, "GET", "/api/prop-maker/recipes")[0] != 200
    player_variant(ctx, "sculta", ["sculta prop maker"], only_this)


def t_film_editor(ctx):
    """2026-12-08 (Ayan: a film editor add-on, post production from the Final video): its edit list round trip, checks,
    an export where a voice runs past a scene's cut (heard after the cut), two exports the same, the edited video as
    the Final video and back, Compile again, a scene changed after the edit, and its own projects of any files.
    Later 2026-12-08: Overlay above the scenes, a new scene pointed out once, captions following the Final video, the
    edit's files in a backup and in Recently deleted with the video."""
    import hashlib
    import zipfile
    tmp = ctx["data"].parent
    def vol(path, a, b):   # mean loudness (dB) of a stretch of the export's sound
        r = subprocess.run(["ffmpeg", "-v", "info", "-ss", str(a), "-t", str(b - a), "-i", str(path), "-af", "volumedetect", "-f", "null", "-"], capture_output=True, text=True)
        m = re.search(r"mean_volume: (-?[\d.]+|-inf) dB", r.stderr)
        return -200.0 if not m or m.group(1) == "-inf" else float(m.group(1))
    def frames(path):   # what it shows and sounds like, frame by frame (not the file's dates)
        r = subprocess.run(["ffmpeg", "-v", "error", "-i", str(path), "-f", "framemd5", "-"], capture_output=True, text=True)
        return hashlib.sha256("\n".join(l for l in r.stdout.splitlines() if not l.startswith("#")).encode()).hexdigest()
    tone = tmp / "fe-voice.wav"
    subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", "sine=f=880:duration=2.5", str(tone)], check=True)
    st_, au = call("POST", "/api/audio/upload?kind=voice&name=FE%20voice", raw=tone.read_bytes(), headers={"X-Filename": "fe-voice.wav"})
    assert st_ == 200, au
    aid = (au.get("audio") or au)["id"]
    p = ok("/api/projects", {"name": "TEST film editor", "topic": "t", "site": "kling", "format": "vertical"})
    r = new_reel(p["id"], "TEST film editor v", prompts=("a", "b"))
    rid = r["id"]
    try:
        for i in (0, 1):
            import_and_wait(r, i, ctx["videos"]["tall"])
        built(r)
        compiled = reel(rid)["final"]
        d = ok(f"/api/film-editor/reel/{rid}", method="GET")
        assert not d["saved"] and len(d["scenes"]) == 2, d
        doc = d["doc"]
        scenes = [x for x in doc["items"] if x["src"].get("scene")]
        assert [x["track"] for x in scenes] == ["v1", "v1"] and scenes[0]["at"] == 0 and abs(scenes[1]["at"] - scenes[0]["len"]) < 0.01, scenes
        cut = scenes[1]["at"]
        # the scenes' own sound off, and a voice from 1 s before the cut to 1 s after it
        for x in scenes:
            x["mute"] = True
        doc["items"].append({"id": "it-voice1", "track": "a1", "src": {"audio": aid}, "name": "Voice over the cut", "at": round(cut - 1, 3), "in": 0, "len": 2.0, "speed": 1, "volume": 100, "fade_in": 0, "fade_out": 0})
        doc["end_fade"] = 0
        # checks
        bad = json.loads(json.dumps(doc)); bad["items"][-1]["track"] = "v1"
        st_, e = call("POST", f"/api/film-editor/reel/{rid}", {"doc": bad}); assert st_ == 400 and "sound track" in e["error"], e
        bad = json.loads(json.dumps(doc)); bad["items"][-1]["speed"] = 9
        st_, e = call("POST", f"/api/film-editor/reel/{rid}", {"doc": bad}); assert st_ == 400 and "speed" in e["error"], e
        bad = json.loads(json.dumps(doc)); bad["items"][-1]["src"] = {"media": "m-000000"}
        st_, e = call("POST", f"/api/film-editor/reel/{rid}", {"doc": bad}); assert st_ == 400, e
        # round trip
        ok(f"/api/film-editor/reel/{rid}", {"doc": doc})
        d2 = ok(f"/api/film-editor/reel/{rid}", method="GET")
        assert d2["saved"] and d2["doc"]["items"] == doc["items"] and d2["doc"]["tracks"] == doc["tracks"], (d2["doc"]["items"], doc["items"])
        # export: it becomes the Final video, the compiled one kept
        x = ok(f"/api/film-editor/reel/{rid}/export")
        rr = reel(rid)
        assert rr["final"] == rr["post"]["file"] and rr["post"]["use"] and rr["final_compiled"]["file"] == compiled, rr
        out = ctx["data"] / rr["final"]
        assert abs(rr["final_duration"] - (scenes[1]["at"] + scenes[1]["len"])) < 0.15, rr["final_duration"]
        check_spec(out, 1080, 1920)
        # the voice is heard before and after the cut, nothing before it starts or after it ends
        assert vol(out, 0.2, cut - 1.3) < -60, vol(out, 0.2, cut - 1.3)
        assert vol(out, cut - 0.8, cut - 0.2) > -30, vol(out, cut - 0.8, cut - 0.2)
        assert vol(out, cut + 0.2, cut + 0.8) > -30, vol(out, cut + 0.2, cut + 0.8)
        assert vol(out, cut + 1.3, cut + 2.4) < -60, vol(out, cut + 1.3, cut + 2.4)
        first = frames(out)
        ok(f"/api/film-editor/reel/{rid}/export")
        assert frames(ctx["data"] / reel(rid)["final"]) == first, "two exports of the same edit differ"
        # the Final video back to the compiled one, and to the edit again
        ok(f"/api/film-editor/reel/{rid}/use", {"edited": False})
        rr = reel(rid)
        assert rr["final"] == compiled and not rr.get("final_compiled") and rr["post"]["use"] is False, rr
        ok(f"/api/film-editor/reel/{rid}/use", {"edited": True})
        assert reel(rid)["final"] == reel(rid)["post"]["file"]
        # Compile again: the compiled video is the Final video; the edit is kept, out of date
        built(r)
        rr = reel(rid)
        assert rr["final"] == compiled and rr["post"]["use"] is False and rr["post"]["stale"] and not rr.get("final_compiled"), rr
        # a scene trimmed after the edit: its piece keeps its place, its length fits
        c1 = rr["clips"][1]["id"]
        ok(f"/api/reels/{rid}/clips/{c1}", {"edit": {"start": 0, "end": 1.5}})
        d3 = ok(f"/api/film-editor/reel/{rid}", method="GET")
        s1 = next(x for x in d3["doc"]["items"] if x["src"].get("scene") == c1)
        assert s1["changed"] and s1["len"] <= 1.52 and abs(s1["at"] - cut) < 0.01 and d3["notes"], (s1, d3["notes"])
        # a still of a scene, served
        fr = ok("/api/film-editor/frame", {"reel": rid, "src": {"scene": c1}, "t": 0.5})
        st_, _ = call("GET", "/" + fr["url"]); assert st_ == 200, st_
        # forget the edit: laid out as Compile joins it again
        ok(f"/api/film-editor/reel/{rid}", method="DELETE")
        d4 = ok(f"/api/film-editor/reel/{rid}", method="GET")
        assert not d4["saved"], d4
        # (later 2026-12-08) Overlay is above the scenes (the list is top to bottom), and every scene is known
        assert [t["id"] for t in d4["doc"]["tracks"]][:2] == ["v2", "v1"] and sorted(d4["doc"]["scenes_seen"]) == sorted(c["id"] for c in rr["clips"]), d4["doc"]
        # a scene the edit hasn't seen yet is pointed out once, and never put in by itself
        c0 = rr["clips"][0]["id"]
        doc4 = d4["doc"]; doc4["items"] = [x for x in doc4["items"] if x["src"].get("scene") != c1]; doc4["scenes_seen"] = [c0]
        ok(f"/api/film-editor/reel/{rid}", {"doc": doc4})
        d5 = ok(f"/api/film-editor/reel/{rid}", method="GET")
        assert any("New in the video" in n for n in d5["notes"]) and not any(x["src"].get("scene") == c1 for x in d5["doc"]["items"]), d5["notes"]
        assert not any("New in the video" in n for n in ok(f"/api/film-editor/reel/{rid}", method="GET")["notes"])
        # a captioned version follows the Final video it was made from
        ok(f"/api/film-editor/reel/{rid}/export")
        ok(f"/api/reels/{rid}", {"captions": "site"})
        cap = ctx["data"] / reel(rid)["final"]
        st_, cr = call("POST", f"/api/reels/{rid}/captions/upload", raw=cap.read_bytes(), headers={"X-Filename": "captioned.mp4"})
        assert st_ == 200 and cr["captioned"]["status"] == "ready" and not cr["captioned"]["stale"] and cr["captioned"]["from"].startswith(reel(rid)["final"] + "|"), cr.get("captioned")
        assert ok(f"/api/film-editor/reel/{rid}/use", {"edited": False})["reel"]["captioned"]["stale"]
        assert not ok(f"/api/film-editor/reel/{rid}/use", {"edited": True})["reel"]["captioned"]["stale"]
        # the edit's own files (a still) go into a backup with the video, and into Recently deleted with it and back
        bk = ok("/api/backup/export", {"projects": [p["id"]], "media": True})
        with zipfile.ZipFile(ctx["data"] / bk["file"]) as z:
            man = json.loads(z.read("backup.json"))
            own = [n for n in man["files"] if n.startswith(f"film-editor/video-{rid}/")]
            assert own and all(man["files"][n] == f"reel:{rid}" for n in own) and all(n in z.namelist() for n in own), own
        (ctx["data"] / bk["file"]).unlink()
        ok(f"/api/reels/{rid}", method="DELETE")
        assert not (ctx["data"] / f"film-editor/video-{rid}").exists()
        item = next(x for x in ok("/api/bin", method="GET")["items"] if x.get("meta", {}).get("id") == rid)
        assert f"film-editor/video-{rid}" in item["files"], item
        ok("/api/bin/restore", {"ids": [item["id"]]})
        st_, _ = call("GET", "/" + fr["url"]); assert st_ == 200, st_
    finally:
        call("DELETE", f"/api/reels/{rid}")
        call("DELETE", f"/api/projects/{p['id']}")
    # its own projects: any files from the Mac
    fp = ok("/api/film-editor/projects", {"name": "TEST film", "ratio": "landscape"})
    pid = fp["id"]
    st_, e = call("POST", "/api/film-editor/projects", {"name": "x", "ratio": "round"}); assert st_ == 400
    st_, m = call("POST", f"/api/film-editor/media?project={pid}", raw=ctx["videos"]["wide"].read_bytes(), headers={"X-Filename": "wide.mp4"})
    assert st_ == 200 and m["media"]["kind"] == "video" and m["media"]["duration"] > 2, m
    st_, e = call("POST", f"/api/film-editor/media?project={pid}", raw=b"nope", headers={"X-Filename": "notes.txt"}); assert st_ == 400
    st_, _ = call("GET", "/" + m["url"]); assert st_ == 200, st_
    doc = ok(f"/api/film-editor/projects/{pid}", method="GET")["doc"]
    doc["media"] = [m["media"]]
    doc["items"] = [{"id": "it-a", "track": "v1", "src": {"media": m["media"]["id"]}, "name": "Wide", "at": 0, "in": 0.5, "len": 1.5, "speed": 1, "volume": 100},
                    {"id": "it-b", "track": "v1", "src": {"media": m["media"]["id"]}, "name": "Wide fast", "at": 1.5, "in": 0, "len": 1.0, "speed": 2, "volume": 100, "fade_out": 0.3}]
    ok(f"/api/film-editor/projects/{pid}", {"doc": doc})
    assert any(x["id"] == pid for x in ok("/api/film-editor/projects", method="GET")["projects"])
    ex = ok(f"/api/film-editor/projects/{pid}/export", {})
    assert abs(ex["duration"] - 2.5) < 0.15, ex
    check_spec(ctx["data"] / ex["file"], 1920, 1080)
    ok(f"/api/film-editor/projects/{pid}", method="DELETE")
    st_, _ = call("GET", f"/api/film-editor/projects/{pid}"); assert st_ == 404


def t_music_beds(ctx):
    """2026-12-09 (Ayan): music beds in the voice studio: quiet music made by code from a fixed seed (the same settings,
    the same track), moods and instruments, checked settings, saved in Catalog → Audios as kind "music" with the settings
    kept to make it again; the page and the docs say so."""
    import hashlib, io, wave
    cat = ok("/api/voice-studio/music/moods", method="GET")
    assert [m["id"] for m in cat["moods"]] == ["calm", "tense", "epic", "playful", "devotional"], cat["moods"]
    assert cat["instruments"] == ["tanpura", "pad", "flute", "tabla", "bass", "piano"] and cat["limits"]["length"] == [5, 120], cat
    def made(settings):
        d = ok("/api/voice-studio/music/render", {"settings": settings})
        st, raw = call("GET", "/" + d["url"])
        assert st == 200 and raw[:4] == b"RIFF", (st, d)
        return d, raw
    d1, a = made({"mood": "calm", "length": 6, "seed": 5})
    d2, b = made({"mood": "calm", "length": 6, "seed": 5})
    assert hashlib.md5(a).hexdigest() == hashlib.md5(b).hexdigest(), "the same settings give the same track"
    _, c = made({"mood": "calm", "length": 6, "seed": 6})
    assert hashlib.md5(a).hexdigest() != hashlib.md5(c).hexdigest(), "another seed, other notes"
    w = wave.open(io.BytesIO(a))
    assert (w.getframerate(), w.getnchannels(), w.getsampwidth(), w.getnframes()) == (48000, 1, 2, 6 * 48000), w.getparams()
    pcm = w.readframes(w.getnframes())
    import array
    xs = array.array("h"); xs.frombytes(pcm)
    assert 0.6 < max(abs(x) for x in xs) / 32768 < 0.72, "its peak is about -3 dB"
    assert d1["settings"] == {"mood": "calm", "key": "C", "tempo": 60, "length": 6, "instruments": ["tanpura", "pad"], "seed": 5}, d1["settings"]
    # every mood and instrument makes a track; an instrument added changes it
    for m in ("tense", "epic", "playful", "devotional"):
        d, raw = made({"mood": m, "length": 5, "seed": 1})
        assert d["settings"]["mood"] == m and abs(d["duration"] - 5) < 0.01
    _, with_flute = made({"mood": "calm", "length": 10, "seed": 5, "instruments": ["tanpura", "pad", "flute"]})
    _, without = made({"mood": "calm", "length": 10, "seed": 5})
    assert with_flute != without
    # a seed left out is drawn and given back
    assert isinstance(ok("/api/voice-studio/music/render", {"settings": {"length": 5}})["settings"]["seed"], int)
    for bad, why in (({"mood": "jazz"}, "mood is"), ({"key": "H"}, "key is"), ({"tempo": 10}, "tempo is"), ({"length": 4}, "length is"), ({"length": 500}, "length is"),
                     ({"instruments": []}, "instruments is"), ({"instruments": ["kazoo"]}, "instrument is"), ({"seed": -1}, "seed is"), ({"seed": 1.5}, "seed is"), ({"colour": 1}, "not")):
        st, e = call("POST", "/api/voice-studio/music/render", {"settings": bad})
        assert st == 400 and why in e["error"], (bad, st, e)
    # saved in Catalog → Audios, its settings kept
    saved = ok("/api/voice-studio/music/save", {"settings": {"mood": "devotional", "length": 8, "seed": 11}, "name": "TEST bed", "tags": ["temple"]})["audio"]
    try:
        assert saved["kind"] == "music" and saved["music"]["mood"] == "devotional" and saved["music"]["seed"] == 11 and abs(saved["duration"] - 8) < 0.1, saved
        assert saved["tags"][:2] == ["music bed", "devotional"] and "temple" in saved["tags"], saved["tags"]
        assert next(x for x in state()["audio"] if x["id"] == saved["id"])["music"]["key"] == "F"
        for body in ({"settings": {}, "name": ""}, {"settings": {"mood": "x"}, "name": "TEST bad"}, {"settings": {}, "name": "x" * 81}, {"settings": {}, "name": "TEST bad", "tags": ["x" * 80]}):
            assert call("POST", "/api/voice-studio/music/save", body)[0] == 400, body
    finally:
        ok(f"/api/audio/{saved['id']}", method="DELETE")
    # the page and the docs
    vs = (ROOT / "user-additional-features" / "voice studio" / "page" / "voice-studio.js").read_text()
    for part in ("async function musicBed(", "voice-studio/music/render", "voice-studio/music/save", "mb-hear", "vsp-music", "music: musicBed"):
        assert part in vs, part
    app = page_source()
    assert '["music", "🎼 Music bed"]' in app and "au-bed" in app
    assert "MusicBeds" in (ROOT / "user-additional-features" / "voice studio" / "server" / "VoiceStudio.java").read_text()


def t_sound_recipes(ctx):
    """2026-12-09 (Ayan: "an option to add code pieces ... to create sound effects", he chose recipes): a sound effect is
    a list of layers of plain settings, checked and rendered by the studio (nothing pasted ever runs); the same recipe
    gives the same sound; saved as an effect with its recipe kept; the page and the docs say so."""
    import array, hashlib, io, wave
    cat = ok("/api/voice-studio/sfx/starters", method="GET")
    assert [x["id"] for x in cat["starters"]] == ["bell", "whoosh", "drum", "impact", "zap", "ding", "wind", "heartbeat"], cat["starters"]
    assert cat["sources"][0] == "sine" and cat["filters"] == ["low", "high", "band"] and cat["limits"]["layers"] == 8, cat
    def made(recipe):
        d = ok("/api/voice-studio/sfx/render", {"recipe": recipe})
        st, raw = call("GET", "/" + d["url"])
        assert st == 200 and raw[:4] == b"RIFF", (st, d)
        return d, raw
    for x in cat["starters"]:
        d, raw = made(x["recipe"])
        w = wave.open(io.BytesIO(raw))
        assert (w.getframerate(), w.getnchannels(), w.getsampwidth()) == (48000, 1, 2) and abs(d["duration"] - x["recipe"]["length"]) < 0.01, x["id"]
        xs = array.array("h"); xs.frombytes(w.readframes(w.getnframes()))
        assert 0.6 < max(abs(v) for v in xs) / 32768 < 0.72, (x["id"], "its peak is about -3 dB")
    rec = {"length": 1, "seed": 4, "layers": [{"source": "noise-white", "decay": 0.2}]}
    _, a = made(rec)
    _, b = made(rec)
    _, c = made({**rec, "seed": 5})
    assert hashlib.md5(a).hexdigest() == hashlib.md5(b).hexdigest() and hashlib.md5(a).hexdigest() != hashlib.md5(c).hexdigest(), "same recipe, same sound; another seed, other noise"
    full = ok("/api/voice-studio/sfx/render", {"recipe": {"length": 1, "layers": [{"source": "sine", "freq": 300, "freq_end": 100}]}})["recipe"]["layers"][0]
    assert full["source"] == "sine" and full["freq"] == 300 and full["freq_end"] == 100 and full["attack"] == 0.005 and full["gain"] == 80, full
    two = lambda **k: {"length": 1, "layers": [{"source": "sine", **k}]}
    for bad, why in (({"layers": []}, "1 to 8 layers"), ({"layers": [{}] * 9}, "1 to 8 layers"), ({"length": 20, "layers": [{}]}, "length is"), ({"layers": [{"source": "violin"}]}, "layer 1: source is"),
                     ({"layers": [{"freq": 5}]}, "layer 1: freq is"), (two(filter={"type": "wobble", "freq": 100}), "filter type is"), (two(filter={"type": "low", "freq": 100, "cutoff": 3}), "A filter has"),
                     (two(echo={"delay": 5}), "delay is"), (two(repeat={"count": 99}), "count is"), (two(colour=1), "A layer has"), ({"layers": [{}, {"gain": 500}]}, "layer 2: gain is"),
                     ({"layers": [{}], "code": "x"}, "A recipe has"), ({"layers": ["os.system('x')"]}, "layer 1 is a group"), ({"seed": -1, "layers": [{}]}, "seed is")):
        st, e = call("POST", "/api/voice-studio/sfx/render", {"recipe": bad})
        assert st == 400 and why in e["error"], (bad, st, e)
    # saved as an effect, its recipe kept
    saved = ok("/api/voice-studio/sfx/save", {"recipe": cat["starters"][0]["recipe"], "name": "TEST bell", "tags": ["magic"]})["audio"]
    try:
        assert saved["kind"] == "effect" and saved["recipe"]["length"] == 3.5 and len(saved["recipe"]["layers"]) == 4 and abs(saved["duration"] - 3.5) < 0.1, saved
        assert saved["tags"][:2] == ["sound effect", "made from a recipe"] and "magic" in saved["tags"], saved["tags"]
        assert next(x for x in state()["audio"] if x["id"] == saved["id"])["recipe"]["seed"] == 1
        for body in ({"recipe": cat["starters"][0]["recipe"], "name": ""}, {"recipe": {"layers": []}, "name": "TEST bad"}, {"recipe": cat["starters"][0]["recipe"], "name": "x" * 81}):
            assert call("POST", "/api/voice-studio/sfx/save", body)[0] == 400, body
    finally:
        ok(f"/api/audio/{saved['id']}", method="DELETE")
    vs = (ROOT / "user-additional-features" / "voice studio" / "page" / "voice-studio.js").read_text()
    for part in ("async function soundMaker(", "voice-studio/sfx/render", "voice-studio/sfx/save", "sx-hear", "vsp-sfx", "sfx: soundMaker"):
        assert part in vs, part
    app = page_source()
    assert '["sfx", "🔊 Sound effect"]' in app and "au-recipe" in app
    assert "SoundRecipes" in (ROOT / "user-additional-features" / "voice studio" / "server" / "VoiceStudio.java").read_text()


def t_abc_tunes(ctx):
    """2026-12-09 (Ayan: ABC notation, the standard text format for melodies, for music beds): a tune written in ABC is read
    strictly (key, tempo, repeats, chord symbols, ties, tuplets; anything unknown refused with its line), its notes play at the
    right pitches as flute or piano, its chord symbols drive the pad and bass, nothing in it runs; saved beds keep the text."""
    import array, hashlib, io, wave, math
    B = "/api/voice-studio/music/"
    abc = 'X:1\nT:Twinkle\nM:4/4\nL:1/4\nQ:1/4=120\nK:C\n"C"CCGG|"F"AAG2|\n'
    d = ok(B + "abc", {"abc": abc})
    assert (d["title"], d["tonic"], d["tempo"], d["notes"], d["voices"], d["chords"], d["beats"]) == ("Twinkle", "C", 120, 7, 1, 2, 8.0), d
    def samples(settings):
        r = ok(B + "render", {"settings": settings})
        st, raw = call("GET", "/" + r["url"])
        assert st == 200 and raw[:4] == b"RIFF", st
        w = wave.open(io.BytesIO(raw)); xs = array.array("h"); xs.frombytes(w.readframes(w.getnframes()))
        return r, raw, xs
    def freq(xs, t0, t1):   # the pitch (Hz) of a stretch of the melody alone, by autocorrelation (the first strong repeat)
        seg = [v / 32768 for v in xs[int(t0 * 48000):int(t1 * 48000)]][:2400]
        n = len(seg) - 330
        cor = {lag: sum(seg[i] * seg[i + lag] for i in range(0, n, 2)) for lag in range(48, 330)}
        best = max(cor.values())
        lag = next(l for l in range(48, 330) if cor[l] > 0.9 * best and cor[l] >= cor.get(l - 1, 0) and cor[l] >= cor.get(l + 1, 0))
        return 48000 / lag
    for mel in ("flute", "piano"):
        r, raw, xs = samples({"abc": abc, "melody": mel, "instruments": [], "length": 6, "seed": 1})
        assert r["settings"]["tempo"] == 120 and r["settings"]["key"] == "C" and r["settings"]["abc"] == abc and r["settings"]["melody"] == mel, r["settings"]
        assert max(abs(v) for v in xs) / 32768 > 0.5, mel
        for i, hz in enumerate((261.6, 261.6, 392, 392, 440, 440, 392)):   # a note every half second at 120 quarter notes a minute
            got = freq(xs, i * 0.5 + 0.12, i * 0.5 + 0.42)
            assert abs(got - hz) / hz < 0.06, (mel, i, got, hz)
    a = ok(B + "render", {"settings": {"abc": abc, "seed": 4}})
    h = lambda r: hashlib.md5(call("GET", "/" + r["url"])[1]).hexdigest()
    assert h(a) == h(ok(B + "render", {"settings": {"abc": abc, "seed": 4}})), "same tune, same seed, same track"
    assert "flute" not in a["settings"]["instruments"] and "piano" not in a["settings"]["instruments"], a["settings"]["instruments"]
    ok(B + "render", {"settings": {"abc": 'X:1\nL:1/8\nK:Am\nA2 c e a2 e c|', "length": 12}})   # no chord symbols: the key note and its fifth
    for good, notes in (("X:1\nL:1/4\nK:C\n(3CDE F2|", 4), ("X:1\nL:1/4\nK:C\n|:CD:|EF|", 6), ("X:1\nL:1/4\nK:C\nC-C D|", 2), ("X:1\nL:1/4\nK:C\nV:1\nCD\nV:2\nEF", 4),
                        ("X:1\nL:1/8\nK:G\nF G f ^F =F|F2 F/2 F3/2|", 8), ("X:1\nK:Dmix\n!trill!C {B}c [CEG]2|", 3)):
        assert ok(B + "abc", {"abc": good})["notes"] == notes, good
    for bad, why in (("", "empty"), ("X:1\nCDE", "header line"), ("X:1\nK:C\nC `", "isn't understood"), ("X:1\nK:C\n[K:G]C", "inline fields"), ("X:1\nK:C\nC|1 D :|2 E", "numbered endings"),
                     ("X:1\nK:C\n\"foo\"C", "isn't a chord"), ("X:1\nM:3\nK:C\nC", "fraction"), ("X:1\nK:Hx\nC", "K: is a key"), ("X:1\nK:C\nz", "no notes"),
                     ("X:1\nK:C\nV:1\nV:2\nV:3\nV:4\nC", "at most 3 voices"), ("X:1\nK:C\n" + "C" * 2100, "more than 2000 notes"), ("X:1\nK:C\n" + "C" * 9000, "at most 8000"),
                     ("X:1\nK:C\nC\nK:G\nD", "changes inside the tune"), ("X:1\nK:C\nC & D", "isn't understood"), ("X:1\nL:1/4\nQ:abc\nK:C\nC", "Q:")):
        st, e = call("POST", B + "abc", {"abc": bad})
        assert st == 400 and why.lower() in e["error"].lower() or (bad == "" and st == 400), (bad[:30], st, e)
    assert "line 3" in call("POST", B + "abc", {"abc": "X:1\nK:C\nC `"})[1]["error"], "the line is named"
    for bad in ({"abc": 5}, {"melody": "flute"}, {"abc": abc, "melody": "tuba"}, {"abc": "X:1\nQ:1/4=300\nK:C\nC"}):
        assert call("POST", B + "render", {"settings": bad})[0] == 400, bad
    assert call("POST", B + "abc", {"abc": 5})[0] == 400
    s = ok(B + "save", {"settings": {"abc": abc, "melody": "piano"}, "name": "TEST tune"})["audio"]
    try:
        assert s["music"]["abc"] == abc and s["music"]["melody"] == "piano" and s["kind"] == "music", s
    finally:
        ok(f"/api/audio/{s['id']}", method="DELETE")
    vs = (ROOT / "user-additional-features" / "voice studio" / "page" / "voice-studio.js").read_text()
    for part in ("mb-abc", "music/abc", "abcCheck", "Write the tune (ABC notation)"):
        assert part in vs, part
    assert "AbcNotation" in (ROOT / "user-additional-features" / "voice studio" / "server" / "MusicBeds.java").read_text()


def t_sfxr_text(ctx):
    """2026-12-09 (Ayan: a code-based generator in a strict, existing format): sounds written as sfxr / jsfxr text, a fixed
    list of named numbers the studio checks and renders itself (nothing pasted runs); random ones drawn by kind on a seed;
    saved as an effect with its text kept; the page and the docs say so."""
    import array, hashlib, io, wave
    cat = ok("/api/voice-studio/sfxr/presets", method="GET")
    assert [x["id"] for x in cat["presets"]] == ["coin", "laser", "explosion", "powerup", "hit", "jump", "blip"], cat["presets"]
    assert len(cat["parameters"]) == 24 and cat["parameters"][0]["name"] == "wave_type", len(cat["parameters"])
    def made(params):
        d = ok("/api/voice-studio/sfxr/render", {"params": params})
        st, raw = call("GET", "/" + d["url"])
        assert st == 200 and raw[:4] == b"RIFF", (st, d)
        return d, raw
    for x in cat["presets"]:
        a = ok("/api/voice-studio/sfxr/make", {"preset": x["id"], "seed": 3})
        assert a == ok("/api/voice-studio/sfxr/make", {"preset": x["id"], "seed": 3}), "the same seed draws the same sound"
        assert a["params"] != ok("/api/voice-studio/sfxr/make", {"preset": x["id"], "seed": 4})["params"], x["id"]
        d, raw = made(a["params"])
        w = wave.open(io.BytesIO(raw))
        assert (w.getframerate(), w.getnchannels(), w.getsampwidth()) == (48000, 1, 2) and 0.02 < d["duration"] < 8, (x["id"], d)
        xs = array.array("h"); xs.frombytes(w.readframes(w.getnframes()))
        assert max(abs(v) for v in xs) / 32768 > 0.3 and all(abs(v) < 32768 for v in xs), x["id"]
    _, one = made({"wave_type": 2, "p_base_freq": 0.5, "p_env_decay": 0.3})
    _, two = made({"wave_type": 2, "p_base_freq": 0.5, "p_env_decay": 0.3})
    assert hashlib.md5(one).hexdigest() == hashlib.md5(two).hexdigest(), "the same text, the same sound"
    assert ok("/api/voice-studio/sfxr/render", {"params": {}})["params"]["p_env_sustain"] == 0.3, "anything left out is neutral"
    ok("/api/voice-studio/sfxr/render", {"params": {"oldParams": True, "sample_rate": 44100, "sample_size": 8, "wave_type": 3}})   # as jsfxr writes it
    for bad, why in (({"os": 1}, "isn't a sfxr parameter"), ({"p_base_freq": 2}, "p_base_freq is 0 to 1"), ({"p_freq_ramp": -2}, "p_freq_ramp is -1 to 1"), ({"wave_type": 4}, "wave_type is"),
                     ({"wave_type": 1.5}, "wave_type is"), ({"p_env_decay": "x"}, "p_env_decay is"), ({"sample_rate": 1234}, "sample_rate is"), ({"sample_size": 12}, "sample_size is"),
                     ({"oldParams": "yes"}, "oldParams is")):
        st, e = call("POST", "/api/voice-studio/sfxr/render", {"params": bad})
        assert st == 400 and why in e["error"], (bad, st, e)
    assert call("POST", "/api/voice-studio/sfxr/make", {"preset": "kazoo"})[0] == 400 and call("POST", "/api/voice-studio/sfxr/make", {"preset": "coin", "seed": -1})[0] == 400
    saved = ok("/api/voice-studio/sfxr/save", {"params": {"wave_type": 0, "p_base_freq": 0.6, "p_env_decay": 0.25}, "name": "TEST coin", "tags": ["game"]})["audio"]
    try:
        assert saved["kind"] == "effect" and saved["sfxr"]["p_base_freq"] == 0.6 and saved["tags"][:2] == ["sound effect", "sfxr"] and "game" in saved["tags"], saved
        for body in ({"params": {}, "name": ""}, {"params": {"bad": 1}, "name": "TEST bad"}, {"params": {}, "name": "x" * 81}):
            assert call("POST", "/api/voice-studio/sfxr/save", body)[0] == 400, body
    finally:
        ok(f"/api/audio/{saved['id']}", method="DELETE")
    vs = (ROOT / "user-additional-features" / "voice studio" / "page" / "voice-studio.js").read_text()
    for part in ("async function sfxrMaker(", "voice-studio/sfxr/render", "voice-studio/sfxr/save", "sf-hear", "vsp-sfxr", "sfxr: sfxrMaker"):
        assert part in vs, part
    assert "au-sfxr" in page_source()
    assert "SfxrSounds" in (ROOT / "user-additional-features" / "voice studio" / "server" / "VoiceStudio.java").read_text()
