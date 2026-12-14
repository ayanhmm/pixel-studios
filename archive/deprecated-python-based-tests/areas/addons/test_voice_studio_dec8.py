"""Test groups: voice_studio_dec8, film_editor_review, film_editor_tracks, voice_studio."""
import json
import re
import shutil
import subprocess

from helpers.base import _Base, call, new_reel, ok, reel, state, wait
from helpers.shared_2 import AP_LOCAL, AP_REMOTE, _tmpdir, import_and_wait, ok_raw


def t_voice_studio_dec8(ctx):
    """2026-12-08 (owner): the voice studio's own voices (named Voice and Clean settings, in the Voice tab's dropdown:
    added, renamed, changed, deleted, checked like a voice card's effects) and lyrics on a voice not for a scene (kept on
    the audio and its studio plan, each word timed; a scene's voice takes its words from the scene instead)."""
    tmp = _tmpdir("ps-vs8-")
    out = tmp / "a.wav"
    subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", "sine=frequency=220:duration=3", "-ar", "44100", str(out)], check=True)
    st, a = call("POST", "/api/voice-studio/piece", raw=out.read_bytes(), headers={"X-Filename": "take-1.wav"})
    assert st == 200, a
    before = {v["id"] for v in ok("/api/voice-studio/voices", method="GET")["voices"]}
    made, saved = [], []
    try:
        d = ok("/api/voice-studio/voices", {"name": "TEST My narrator", "voice": {"pitch": -2, "bass": 3, "echo": "room"}, "clean": {"denoise": "light", "normalize": True}})
        v = d["voice"]; made.append(v["id"])
        assert v["id"].startswith("vv-") and v["voice"] == {"pitch": -2, "bass": 3, "echo": "room"} and v["clean"] == {"denoise": "light", "normalize": True}, v
        assert any(x["id"] == v["id"] for x in ok("/api/voice-studio/voices", method="GET")["voices"])
        # names: unique (any case), 1-40 characters; settings checked like a voice card's effects; only these fields
        assert call("POST", "/api/voice-studio/voices", {"name": "test my NARRATOR"})[0] == 409
        assert call("POST", "/api/voice-studio/voices", {"name": ""})[0] == 400
        assert call("POST", "/api/voice-studio/voices", {"name": "x" * 41})[0] == 400
        assert call("POST", "/api/voice-studio/voices", {"name": "TEST bad", "voice": {"pitch": 30}})[0] == 400
        assert call("POST", "/api/voice-studio/voices", {"name": "TEST bad", "clean": {"denoise": "max"}})[0] == 400
        assert call("POST", "/api/voice-studio/voices", {"name": "TEST bad", "colour": "red"})[0] == 400
        # renamed: its settings stay; changed: its name stays
        r1 = ok("/api/voice-studio/voices", {"id": v["id"], "name": "TEST Deep narrator"})["voice"]
        assert r1["name"] == "TEST Deep narrator" and r1["voice"] == v["voice"] and r1["clean"] == v["clean"], r1
        r2 = ok("/api/voice-studio/voices", {"id": v["id"], "voice": {"pitch": -4}, "clean": {}})["voice"]
        assert r2["name"] == "TEST Deep narrator" and r2["voice"] == {"pitch": -4} and r2["clean"] == {}, r2
        assert call("POST", "/api/voice-studio/voices", {"id": "vv-nothere", "name": "x"})[0] == 404
        # the settings work as a take's in a render
        assert ok("/api/voice-studio/render", {"pieces": [{"piece": a["id"], "voice": r2["voice"], "clean": r2["clean"]}]})["duration"] > 2
        # lyrics: kept and timed on a voice saved to Catalog → Audios
        lyr = "Hello there my friend\nthis is a song"
        sv = ok("/api/voice-studio/save", {"plan": {"pieces": [{"piece": a["id"]}]}, "name": "TEST vs lyrics", "tags": [], "lyrics": lyr})
        au = sv["audio"]; saved.append(au["id"])
        assert au["lyrics"] == lyr and [w["word"] for w in au["words"]] == lyr.split(), au.get("words")
        assert all(0 <= w["start"] <= w["end"] <= 3.2 for w in au["words"]) and au["words"][-1]["end"] > au["words"][0]["start"], au["words"]
        kept = next(x for x in state()["audio"] if x["id"] == au["id"])
        assert kept["studio"]["lyrics"] == lyr and kept["lyrics"] == lyr, kept.get("studio")
        assert call("POST", "/api/voice-studio/save", {"plan": {"pieces": [{"piece": a["id"]}]}, "name": "TEST vs long", "tags": [], "lyrics": "x" * 4001})[0] == 400
        plain = ok("/api/voice-studio/save", {"plan": {"pieces": [{"piece": a["id"]}]}, "name": "TEST vs no lyrics", "tags": []})["audio"]; saved.append(plain["id"])
        assert "lyrics" not in plain and "words" not in plain, plain
        # deleted: gone from the list; what used its settings keeps them
        assert v["id"] not in {x["id"] for x in ok(f"/api/voice-studio/voices/{v['id']}", method="DELETE")["voices"]}
        made.remove(v["id"])
        assert call("DELETE", f"/api/voice-studio/voices/{v['id']}")[0] == 404
        assert {x["id"] for x in ok("/api/voice-studio/voices", method="GET")["voices"]} == before
    finally:
        for i in made:
            call("DELETE", f"/api/voice-studio/voices/{i}")
        for i in saved:
            call("DELETE", f"/api/audio/{i}")


def t_film_editor_review(ctx):
    """2026-12-08 (owner's review of the film editor): every voice of the video in the editor (a scene's own voice and the
    pieces after it, and ones added after the edit was made), never two pieces at once on a track, a piece placed,
    sized, cropped and cut into a shape on the frame (checked in the export's pixels), 💾 saved versions (kept, newest
    first, the Final video unchanged; deleted into Recently deleted and back), and a voice piece's words spoken."""
    tmp = ctx["data"].parent
    def px(path, t, fx, fy):   # the colour (r, g, b) at a share of the frame, t seconds in
        w, h = 1080, 1920
        r = subprocess.run(["ffmpeg", "-v", "error", "-ss", str(t), "-i", str(path), "-frames:v", "1", "-f", "rawvideo", "-pix_fmt", "rgb24", "-"], capture_output=True)
        i = (int(fy * h) * w + int(fx * w)) * 3
        return tuple(r.stdout[i:i + 3])
    def tone(name, f, d):
        x = tmp / name
        subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", f"sine=f={f}:duration={d}", str(x)], check=True)
        return x
    p = ok("/api/projects", {"name": "TEST fe review", "topic": "t", "site": "kling", "format": "vertical"})
    r = new_reel(p["id"], "TEST fe review v", prompts=("a", "b"))
    rid = r["id"]
    try:
        for i in (0, 1):
            import_and_wait(r, i, ctx["videos"]["tall"])
        c0 = r["clips"][0]["id"]
        st_, v = call("POST", f"/api/reels/{rid}/clips/{c0}/voice/upload", raw=tone("rv1.wav", 500, 1.5).read_bytes(), headers={"X-Filename": "rv1.wav"})
        assert st_ == 200, v
        main_voice = v["clip"]["voice"]["audio"]
        st_, a2 = call("POST", "/api/audio/upload?kind=voice&name=Piece%20two", raw=tone("rv2.wav", 700, 1.0).read_bytes(), headers={"X-Filename": "rv2.wav"})
        assert st_ == 200, a2
        piece = (a2.get("audio") or a2)["id"]
        # a piece at the scene's start: it overlaps the scene's own voice, so it goes on a voice track of its own
        ok(f"/api/reels/{rid}/clips/{c0}/voice-more", {"pieces": [{"audio": piece, "start": "start", "offset": 0.3}]})
        d = ok(f"/api/film-editor/reel/{rid}", method="GET")
        voices = [x for x in d["doc"]["items"] if x["src"].get("audio")]
        assert {x["src"]["audio"] for x in voices} == {main_voice, piece}, voices
        assert len({x["track"] for x in voices}) == 2, voices   # never two at once on one track
        names = {t["id"]: t["name"] for t in d["doc"]["tracks"]}
        assert all("Voices" in names[x["track"]] for x in voices), (voices, names)   # on voice tracks (not Sound effects)
        assert {x["audio"] for x in d["voices"]} == {main_voice, piece} and len(d["doc"]["voices_seen"]) == 2, d["voices"]
        # saved; then a voice piece added after: put in once, with a note
        ok(f"/api/film-editor/reel/{rid}", {"doc": d["doc"]})
        st_, a3 = call("POST", "/api/audio/upload?kind=voice&name=Piece%20three", raw=tone("rv3.wav", 900, 0.6).read_bytes(), headers={"X-Filename": "rv3.wav"})
        third = (a3.get("audio") or a3)["id"]
        ok(f"/api/reels/{rid}/clips/{c0}/voice-more", {"pieces": [{"audio": piece, "start": "start", "offset": 0.3}, {"audio": third, "start": "after", "offset": 0.1}]})
        d2 = ok(f"/api/film-editor/reel/{rid}", method="GET")
        assert any(x["src"].get("audio") == third for x in d2["doc"]["items"]) and any("wasn't in your edit" in n for n in d2["notes"]), d2["notes"]
        d3 = ok(f"/api/film-editor/reel/{rid}", method="GET")
        assert sum(1 for x in d3["doc"]["items"] if x["src"].get("audio") == third) == 1 and not any("wasn't in your edit" in n for n in d3["notes"]), d3["notes"]
        # a piece that starts after its scene ends (the voice before it is longer than the scene): listed in 🎙 Voices,
        # marked, not put on the timeline (Compile leaves it out); once it's inside the scene it's put in
        st_, a4 = call("POST", "/api/audio/upload?kind=voice&name=Piece%20four", raw=tone("rv4.wav", 800, 0.5).read_bytes(), headers={"X-Filename": "rv4.wav"})
        fourth = (a4.get("audio") or a4)["id"]
        two = [{"audio": piece, "start": "start", "offset": 0.3}, {"audio": third, "start": "after", "offset": 0.1}]
        ok(f"/api/reels/{rid}/clips/{c0}/voice-more", {"pieces": two + [{"audio": fourth, "start": "after", "offset": 25}]})
        d5 = ok(f"/api/film-editor/reel/{rid}", method="GET")
        v4 = [x for x in d5["voices"] if x["audio"] == fourth]
        assert len(v4) == 1 and v4[0].get("outside") == "after" and not any(x["src"].get("audio") == fourth for x in d5["doc"]["items"]), v4
        ok(f"/api/reels/{rid}/clips/{c0}/voice-more", {"pieces": two + [{"audio": fourth, "start": "after", "offset": 0.1}]})
        d3 = ok(f"/api/film-editor/reel/{rid}", method="GET")
        assert sum(1 for x in d3["doc"]["items"] if x["src"].get("audio") == fourth) == 1 and not any(x.get("outside") for x in d3["voices"]), d3["voices"]
        # two pieces at once on one track (sent anyway): the later one goes on another track
        doc = d3["doc"]
        sc = [x for x in doc["items"] if x["src"].get("scene")]
        sc[1]["at"] = round(sc[0]["at"] + 0.5, 3)
        ok(f"/api/film-editor/reel/{rid}", {"doc": doc})
        d4 = ok(f"/api/film-editor/reel/{rid}", method="GET")
        s4 = [x for x in d4["doc"]["items"] if x["src"].get("scene")]
        assert s4[0]["track"] != s4[1]["track"] and len(d4["doc"]["tracks"]) == len(doc["tracks"]), d4["doc"]["tracks"]   # onto the free track above (Overlay)
        v2 = next(t for t in d4["doc"]["tracks"] if t["id"] == s4[1]["track"])
        assert v2["kind"] == "video" and [t["id"] for t in d4["doc"]["tracks"]].index(v2["id"]) < [t["id"] for t in d4["doc"]["tracks"]].index(s4[0]["track"]), d4["doc"]["tracks"]   # above it
        # with Overlay taken there too, a new video track is added above
        doc = d4["doc"]
        s5 = [x for x in doc["items"] if x["src"].get("scene")]
        doc["items"].append({**s5[1], "id": "it-third", "track": s5[0]["track"], "at": round(s5[0]["at"] + 0.7, 3)})
        ok(f"/api/film-editor/reel/{rid}", {"doc": doc})
        d5 = ok(f"/api/film-editor/reel/{rid}", method="GET")["doc"]
        assert len(d5["tracks"]) == len(doc["tracks"]) + 1 and [t["kind"] for t in d5["tracks"]][:3] == ["video"] * 3, d5["tracks"]
        ids = [t["id"] for t in d5["tracks"]]
        for t in ids:   # nothing at once on any track
            on = sorted((x["at"], x["at"] + x["len"]) for x in d5["items"] if x["track"] == t)
            assert all(a[1] <= b[0] + 0.011 for a, b in zip(on, on[1:])), (t, on)
        ok(f"/api/film-editor/reel/{rid}", method="DELETE")   # back to as Compile joins it
        # place, size, crop and shape: checked, then drawn in the export as the page draws it
        doc = ok(f"/api/film-editor/reel/{rid}", method="GET")["doc"]
        pic = tmp / "fe-red.png"
        subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", "color=c=red:s=400x400", "-frames:v", "1", str(pic)], check=True)
        im = ok_raw("/api/images/upload?name=FE%20red", pic)
        imid = (im.get("image") or im)["id"]
        for x in doc["items"]:
            if x["src"].get("scene"): x["mute"] = True
        red = {"id": "it-red1", "track": "v2", "src": {"image": imid}, "name": "Red", "at": 0.2, "in": 0, "len": 2.0, "speed": 1, "volume": 100, "fade_in": 0, "fade_out": 0, "fit": "fill",
               "box": {"x": 0.5, "y": 0.5, "w": 0.4, "h": 0.4 * 1080 / 1920}, "shape": "circle"}
        for bad in ({"box": {"x": 0, "y": 0, "w": 0, "h": 1}}, {"crop": {"l": 0.6, "r": 0.6}}, {"shape": "blob"}, {"round": 2}):
            b = json.loads(json.dumps(doc)); b["items"].append({**red, **bad})
            st_, e = call("POST", f"/api/film-editor/reel/{rid}", {"doc": b}); assert st_ == 400, (bad, e)
        b = json.loads(json.dumps(doc)); b["items"].append({**red, "track": "a1", "src": {"audio": piece}})
        st_, e = call("POST", f"/api/film-editor/reel/{rid}", {"doc": b}); assert st_ == 400 and "video track" in e["error"], e
        doc["items"].append(red)
        doc["end_fade"] = 0
        ok(f"/api/film-editor/reel/{rid}", {"doc": doc})
        final_before = reel(rid).get("final")
        # 💾 saved versions: kept, newest first, the Final video unchanged
        s1 = ok(f"/api/film-editor/reel/{rid}/save", {"name": "Cut A"})["save"]
        s2 = ok(f"/api/film-editor/reel/{rid}/save", {"name": ""})["save"]
        rr = reel(rid)
        assert [x["id"] for x in rr["post_saves"]] == [s2["id"], s1["id"]] and s1["name"] == "Cut A" and s2["name"] == "Version 2", rr["post_saves"]
        assert rr.get("final") == final_before and not (rr.get("post") or {}).get("file"), rr.get("post")
        out = ctx["data"] / s1["file"]
        assert out.is_file() and abs(s1["duration"] - rr["post_saves"][0]["duration"]) < 0.05
        cx, cy = 0.7, 0.5 + 0.2 * 1080 / 1920   # the circle's middle (its box: x 0.5–0.9)
        mid, corner, out_of = px(out, 1.0, cx, cy), px(out, 1.0, 0.505, 0.505), px(out, 1.0, 0.3, 0.3)
        assert mid[0] > 200 and mid[1] < 60 and mid[2] < 60, mid   # red inside the circle
        isred = lambda c: c[0] > 200 and c[1] < 60 and c[2] < 60   # (the test video is magenta and green)
        assert not isred(corner), corner   # its box's corner is outside the circle
        assert not isred(out_of), out_of   # outside its box
        assert not isred(px(out, 2.6, cx, cy)), px(out, 2.6, cx, cy)   # after it ends
        # deleted into Recently deleted, and back
        ok(f"/api/film-editor/reel/{rid}/saves/{s1['id']}", method="DELETE")
        assert [x["id"] for x in reel(rid)["post_saves"]] == [s2["id"]] and not out.exists()
        item = next(x for x in ok("/api/bin", method="GET")["items"] if x["kind"] == "post-save" and x["meta"].get("reel") == rid)
        ok("/api/bin/restore", {"ids": [item["id"]]})
        assert [x["id"] for x in reel(rid)["post_saves"]] == [s2["id"], s1["id"]] and out.is_file()
        # a voice piece's words spoken: needs its words
        st_, e = call("POST", f"/api/reels/{rid}/clips/{c0}/voice-more/speak", {"text": ""}); assert st_ == 400 and "Write" in e["error"], e
        st_, e = call("POST", f"/api/reels/{rid}/clips/{c0}/voice-more/speak", {"text": "hi", "pick": "nope"}); assert st_ == 400, e
    finally:
        call("DELETE", f"/api/reels/{rid}")
        call("DELETE", f"/api/projects/{p['id']}")


def t_film_editor_tracks(ctx):
    """2026-12-08 (owner's track functions): a track's volume, opacity, colour, height and sync lock are checked and kept
    (100 % left out, as before), and the export uses them: a video track at 50 % opacity draws its picture half
    see-through, a sound track at 0 % is silent and at 100 % is heard."""
    tmp = ctx["data"].parent
    def px(path, t, fx, fy):
        w, h = 1080, 1920
        r = subprocess.run(["ffmpeg", "-v", "error", "-ss", str(t), "-i", str(path), "-frames:v", "1", "-f", "rawvideo", "-pix_fmt", "rgb24", "-"], capture_output=True)
        i = (int(fy * h) * w + int(fx * w)) * 3
        return tuple(r.stdout[i:i + 3])
    def loudest(path, t0, d):
        r = subprocess.run(["ffmpeg", "-v", "info", "-ss", str(t0), "-t", str(d), "-i", str(path), "-af", "volumedetect", "-f", "null", "-"], capture_output=True, text=True)
        m = re.search(r"max_volume: (-?[\d.]+|-inf) dB", r.stderr)
        return -999.0 if not m or m.group(1) == "-inf" else float(m.group(1))
    p = ok("/api/projects", {"name": "TEST fe tracks", "topic": "t", "site": "kling", "format": "vertical"})
    r = new_reel(p["id"], "TEST fe tracks v", prompts=("a",))
    rid = r["id"]
    try:
        import_and_wait(r, 0, ctx["videos"]["tall"])
        doc = ok(f"/api/film-editor/reel/{rid}", method="GET")["doc"]
        tr = {t["id"]: t for t in doc["tracks"]}
        for bad in ({"id": "a3", "volume": 250}, {"id": "a3", "opacity": 50}, {"id": "v2", "color": "beige"}, {"id": "v2", "size": "huge"}, {"id": "v2", "opacity": 120}):
            b = json.loads(json.dumps(doc))
            next(t for t in b["tracks"] if t["id"] == bad["id"]).update({k: v for k, v in bad.items() if k != "id"})
            st_, e = call("POST", f"/api/film-editor/reel/{rid}", {"doc": b}); assert st_ == 400, (bad, e)
        pic = tmp / "fe-red2.png"
        subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", "color=c=red:s=400x400", "-frames:v", "1", str(pic)], check=True)
        imid = (lambda im: (im.get("image") or im)["id"])(ok_raw("/api/images/upload?name=FE%20red%20two", pic))
        tone = tmp / "fe-tone2.wav"
        subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", "sine=f=600:duration=2", str(tone)], check=True)
        st_, a = call("POST", "/api/audio/upload?name=FE%20tone%20two", raw=tone.read_bytes(), headers={"X-Filename": "fe-tone2.wav"})
        aid = (a.get("audio") or a)["id"]
        for x in doc["items"]:
            if x["src"].get("scene"): x["mute"] = True
        tr["v1"]["hide"] = True   # black under the picture
        tr["v2"].update({"opacity": 50, "color": "blue", "size": "big", "sync": True})
        tr["a1"]["volume"] = 100
        tr["a2"]["volume"] = 0
        doc["items"] += [{"id": "it-red2", "track": "v2", "src": {"image": imid}, "name": "Red", "at": 0.2, "in": 0, "len": 2.0, "speed": 1, "volume": 100, "fade_in": 0, "fade_out": 0, "fit": "fill"},
                         {"id": "it-tone2", "track": "a2", "src": {"audio": aid}, "name": "Tone", "at": 0.2, "in": 0, "len": 1.8, "speed": 1, "volume": 100, "fade_in": 0, "fade_out": 0}]
        doc["items"] = [x for x in doc["items"] if x["track"] != "a1" or x["id"] == "it-tone2"]   # no voices
        doc["end_fade"] = 0
        ok(f"/api/film-editor/reel/{rid}", {"doc": doc})
        got = {t["id"]: t for t in ok(f"/api/film-editor/reel/{rid}", method="GET")["doc"]["tracks"]}
        assert got["v2"].get("opacity") == 50 and got["v2"].get("color") == "blue" and got["v2"].get("size") == "big" and got["v2"].get("sync") is True, got["v2"]
        assert "volume" not in got["a1"] and got["a2"].get("volume") == 0, (got["a1"], got["a2"])
        s1 = ok(f"/api/film-editor/reel/{rid}/save", {"name": "half"})["save"]
        out = ctx["data"] / s1["file"]
        c = px(out, 1.0, 0.5, 0.5)
        assert 90 < c[0] < 170 and c[1] < 40 and c[2] < 40, c   # red at half over black
        assert loudest(out, 0.4, 1.2) < -60, loudest(out, 0.4, 1.2)   # the sound track at 0 %
        doc = ok(f"/api/film-editor/reel/{rid}", method="GET")["doc"]
        for t in doc["tracks"]:
            t.pop("volume", None); t.pop("opacity", None)
        ok(f"/api/film-editor/reel/{rid}", {"doc": doc})
        s2 = ok(f"/api/film-editor/reel/{rid}/save", {"name": "full"})["save"]
        out2 = ctx["data"] / s2["file"]
        c2 = px(out2, 1.0, 0.5, 0.5)
        assert c2[0] > 220 and c2[1] < 40, c2   # the whole red
        assert loudest(out2, 0.4, 1.2) > -40, loudest(out2, 0.4, 1.2)   # heard (silence is below -60)
    finally:
        call("DELETE", f"/api/reels/{rid}")
        call("DELETE", f"/api/projects/{p['id']}")


def t_voice_studio(ctx):
    """2026-12-02 (owner): a scene's voice uploaded or recorded in the voice studio: takes in, a plan rendered (trimmed,
    joined, cleaned, pitched, echoed, an effect mixed in, faded), saved to Catalog → Audios tagged "user recording", and
    as a scene's voice; a voice file uploaded for a scene ("uploaded voice"); text and captions moved in Layers."""
    tmp = _tmpdir("ps-vs-")
    def tone(name, f, d):
        out = tmp / name
        subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", f"sine=frequency={f}:duration={d}", "-ar", "44100", str(out)], check=True)
        return out.read_bytes()
    pr = ok("/api/projects", {"name": "TEST vs p", "topic": "t", "site": "kling", "format": "vertical", "template": "story-card"})
    r = new_reel(pr["id"], "TEST vs v", ("Hello there friend", "two"))
    c0 = r["clips"][0]["id"]
    # two takes in (any audio file: a browser's take is WebM or M4A; here WAV and MP3)
    st, a = call("POST", "/api/voice-studio/piece", raw=tone("a.wav", 220, 2), headers={"X-Filename": "take-1.wav"})
    assert st == 200 and abs(a["duration"] - 2) < 0.2 and a["id"].startswith("piece-"), (st, a)
    st, b = call("POST", "/api/voice-studio/piece", raw=tone("b.mp3", 330, 1.5), headers={"X-Filename": "take-2.mp3"})
    assert st == 200, b
    st, bad = call("POST", "/api/voice-studio/piece", raw=b"not audio at all", headers={"X-Filename": "x.webm"})
    assert st in (400, 502), (st, bad)
    # an effect from Catalog → Audios
    st, fx = call("POST", "/api/audio/upload?kind=effect&name=TEST%20vs%20ding&tags=bell,test", raw=tone("fx.wav", 880, 0.4), headers={"X-Filename": "ding.wav"})
    assert st == 200 and fx["tags"] == ["bell", "test"], fx
    plan = {"pieces": [{"piece": a["id"], "from": 0.2, "to": 1.6, "gap": 0.3}, {"piece": b["id"], "volume": 80}],
            "clean": {"denoise": "light", "rumble": True, "deess": True, "compress": True, "normalize": True},
            "voice": {"pitch": -3, "speed": 1.1, "echo": "room", "look": "radio", "bass": 2},
            "finish": {"fade_in": 0.1, "fade_out": 0.3, "gain": -1}, "sfx": [{"audio": fx["id"], "at": 0.5, "volume": 60}]}
    rnd = ok("/api/voice-studio/render", plan)
    assert 2.0 < rnd["duration"] < 3.6, rnd   # (1.4 + 0.3 + 1.5) s, a little faster
    assert call("GET", "/" + rnd["url"])[0] == 200
    for wrong in ({"pieces": []}, {"pieces": [{"piece": "piece-000000000000"}]}, {"pieces": [{"piece": a["id"]}], "voice": {"pitch": 30}},
                  {"pieces": [{"piece": a["id"]}], "clean": {"denoise": "max"}}, {"pieces": [{"piece": "../../x"}]}):
        assert call("POST", "/api/voice-studio/render", wrong)[0] == 400, wrong
    # saved to Catalog → Audios: a voiceover tagged "user recording"
    sv = ok("/api/voice-studio/save", {"plan": plan, "name": "TEST vs catalog", "tags": ["hero"]})
    assert sv["audio"]["kind"] == "voice" and sv["audio"]["tags"][:2] == ["user recording", "hero"], sv
    assert next(a for a in state()["audio"] if a["id"] == sv["audio"]["id"]).get("source") == "voice studio"   # (2026-12-03) where it came from
    # saved as the scene's voice: each take with its own settings (one split in two), kept to open again
    per = {"pieces": [{"piece": a["id"], "to": 1.0, "name": "Take 1 a", "clean": {"normalize": True}, "voice": {"pitch": 2}},
                      {"piece": a["id"], "from": 1.0, "name": "Take 1 b", "clean": {"denoise": "strong"}, "voice": {"look": "robot"}}],
           "finish": {"fade_out": 0.2}}
    assert 1.8 < ok("/api/voice-studio/render", per)["duration"] < 2.2
    assert call("POST", "/api/voice-studio/render", {"pieces": [{"piece": a["id"], "voice": {"echo": "space"}}]})[0] == 400
    sc = ok("/api/voice-studio/save", {"plan": per, "name": "TEST vs scene", "tags": [], "reel": r["id"], "clip": c0})
    v = sc["clip"]["voice"]
    assert v["source"] == "recording" and v["audio"] == sc["audio"]["id"] and "user recording" in sc["audio"]["tags"], sc
    kept = next(x for x in state()["audio"] if x["id"] == sc["audio"]["id"])["studio"]
    ks = [x["piece"] for x in kept["pieces"]]
    assert ks[0] == ks[1] and ks[0].startswith("kept-") and kept["pieces"][1]["voice"] == {"look": "robot"}, kept   # one recording kept once
    assert call("GET", "/" + kept["pieces"][0]["url"])[0] == 200
    assert 1.8 < ok("/api/voice-studio/render", {"pieces": kept["pieces"]})["duration"] < 2.2   # it plays again from what was kept
    # a file uploaded for the scene: the recording before goes to Recently deleted
    st, up = call("POST", f"/api/reels/{r['id']}/clips/{c0}/voice/upload?name=TEST%20vs%20up", raw=tone("u.m4a", 260, 1.2), headers={"X-Filename": "mine.m4a"})
    assert st == 200 and up["clip"]["voice"]["source"] == "upload" and up["audio"]["tags"] == ["uploaded voice"], up
    assert not any(x["id"] == sc["audio"]["id"] for x in state()["audio"])
    st, d = call("POST", f"/api/reels/{r['id']}/clips/{c0}/voice/upload", raw=b"x", headers={"X-Filename": "notes.txt"})
    assert st == 400, d
    # (2026-12-02) autotune: a 225 Hz tone (between A 220 and A♯ 233) comes out on A (hard, chromatic)
    st, t225 = call("POST", "/api/voice-studio/piece", raw=tone("t.wav", 225, 1.5), headers={"X-Filename": "t.wav"})
    tuned = ok("/api/voice-studio/render", {"pieces": [{"piece": t225["id"], "voice": {"autotune": "hard", "key": "A", "scale": "chromatic"}}]})
    raw = subprocess.run(["ffmpeg", "-v", "error", "-ss", "0.4", "-t", "0.8", "-i", str(ctx["data"] / tuned["url"].removeprefix("user-data/")), "-f", "s16le", "-ac", "1", "-ar", "48000", "-"], capture_output=True).stdout
    smp = [int.from_bytes(raw[k:k + 2], "little", signed=True) for k in range(0, len(raw) - 1, 2)]
    hz = sum(1 for k in range(1, len(smp)) if smp[k - 1] < 0 <= smp[k]) / 0.8
    assert 214 < hz < 226, hz
    assert call("POST", "/api/voice-studio/render", {"pieces": [{"piece": t225["id"], "voice": {"autotune": "max"}}]})[0] == 400
    # (2026-12-02) the key found from the take: a tune in A minor (A, C, E, D, B, G♯, leaning on A and E)
    notes = [(220, .6), (261.63, .3), (329.63, .4), (293.66, .3), (220, .5), (246.94, .3), (207.65, .3), (220, .6), (329.63, .4), (261.63, .3), (220, .6)]
    mel = tmp / "mel.wav"
    subprocess.run(["ffmpeg", "-y", "-v", "error", *sum((["-f", "lavfi", "-i", f"sine=frequency={f * 1.01}:duration={d}"] for f, d in notes), []),
                    "-filter_complex", "".join(f"[{k}:a]" for k in range(len(notes))) + f"concat=n={len(notes)}:v=0:a=1", "-ar", "44100", str(mel)], check=True)
    st, mp = call("POST", "/api/voice-studio/piece", raw=mel.read_bytes(), headers={"X-Filename": "mel.wav"})
    found = ok("/api/voice-studio/render", {"pieces": [{"piece": mp["id"], "name": "Tune", "voice": {"autotune": "soft", "key": "auto", "scale": "auto"}}]})["keys"]
    assert found == ["Tune: A minor"], found
    fm = ok("/api/voice-studio/render", {"pieces": [{"piece": mp["id"], "name": "Tune", "voice": {"autotune": "soft", "key": "auto", "scale": "major"}}]})["keys"]
    assert len(fm) == 1 and fm[0].endswith(" major"), fm   # told major: the best major key
    assert ok("/api/voice-studio/render", {"pieces": [{"piece": mp["id"], "name": "Tune", "voice": {"autotune": "soft", "key": "D", "scale": "auto"}}]})["keys"][0] in ("Tune: D major", "Tune: D minor")
    assert ok("/api/voice-studio/render", {"pieces": [{"piece": mp["id"], "voice": {"autotune": "hard", "key": "A", "scale": "chromatic"}}]})["keys"] == []
    # (2026-12-02) a voice edited from a Catalog audio keeps its own copy of it, so it opens again later
    kept2 = ok("/api/voice-studio/save", {"plan": {"pieces": [{"audio": sv["audio"]["id"], "name": "Orig"}], "voice": {}}, "name": "TEST vs edited", "tags": []})
    kp = next(x for x in state()["audio"] if x["id"] == kept2["audio"]["id"])["studio"]["pieces"][0]
    assert kp["piece"].startswith("kept-") and "audio" not in kp and call("GET", "/" + kp["url"])[0] == 200, kp
    ok(f"/api/audio/{kept2['audio']['id']}", method="DELETE")
    # text and captions moved in Layers (their centre), nothing out of range
    base = f"/api/reels/{r['id']}/clips/{c0}"
    ok(base, {"images": {"layers": {"text": {"x": 30, "y": 70}, "captions": {"y": 20, "z": 3}}}})
    assert call("POST", base, {"images": {"layers": {"text": {"x": 130}}}})[0] == 400
    ok(f"/api/audio/{fx['id']}", method="DELETE")
    ok(f"/api/audio/{sv['audio']['id']}", method="DELETE")
    ok(f"/api/reels/{r['id']}", method="DELETE")
    ok(f"/api/projects/{pr['id']}", method="DELETE")
    shutil.rmtree(tmp, ignore_errors=True)


class FakeLlm(_Base):
    """A stand-in AI provider answering in the OpenAI, Anthropic and Gemini shapes. Each server's queue holds the next
    answers: {text?, calls?: [{name, args}], status?, headers?}; with nothing queued it says OK. Every request is kept."""
    QUEUES, LOGS = {AP_LOCAL: [], AP_REMOTE: []}, {AP_LOCAL: [], AP_REMOTE: []}

    def do_GET(self):
        if self.path.endswith("/models"):
            return self.send({"data": [{"id": "fake-small"}, {"id": "fake-big"}], "models": [{"name": "models/fake-gem", "supportedGenerationMethods": ["generateContent"]}]})
        self.send({"error": "no"}, 404)

    def do_POST(self):
        port = self.server.server_address[1]
        body = json.loads(self.body() or b"{}")
        FakeLlm.LOGS[port].append({"path": self.path, "headers": {k.lower(): v for k, v in self.headers.items()}, "body": body})
        q = FakeLlm.QUEUES[port]
        r = q.pop(0) if q else {"text": "OK"}
        if r.get("status"):
            return self.send(r.get("body", {"error": {"message": "scripted error"}}), r["status"], r.get("headers"))
        calls, n = r.get("calls", []), len(FakeLlm.LOGS[port])
        if self.path.endswith("/chat/completions"):
            msg = {"role": "assistant", "content": r.get("text", "")}
            if calls:
                msg["tool_calls"] = [{"id": f"call_{n}_{i}", "type": "function", "function": {"name": c["name"], "arguments": json.dumps(c.get("args", {}))}} for i, c in enumerate(calls)]
            return self.send({"choices": [{"message": msg}], "usage": {"prompt_tokens": 100, "completion_tokens": 10}}, 200, r.get("headers"))
        if self.path.endswith("/messages"):
            content = [{"type": "thinking", "thinking": "", "signature": "sig"}] + ([{"type": "text", "text": r["text"]}] if r.get("text") else [])
            content += [{"type": "tool_use", "id": f"toolu_{n}_{i}", "name": c["name"], "input": c.get("args", {})} for i, c in enumerate(calls)]
            return self.send({"content": content, "stop_reason": "tool_use" if calls else "end_turn", "usage": {"input_tokens": 90, "output_tokens": 9}}, 200, r.get("headers"))
        if ":generateContent" in self.path:
            parts = ([{"text": r["text"]}] if r.get("text") else []) + [{"functionCall": {"name": c["name"], "args": c.get("args", {})}} for c in calls]
            return self.send({"candidates": [{"content": {"role": "model", "parts": parts}}], "usageMetadata": {"promptTokenCount": 80, "candidatesTokenCount": 8}}, 200, r.get("headers"))
        self.send({"error": "no route"}, 404)


def _ap_script(port, replies):
    FakeLlm.QUEUES[port][:] = replies
    FakeLlm.LOGS[port].clear()


def _ap_wait(cid, done=("done", "waiting", "stopped", "failed")):
    return wait(lambda: (lambda c: c if c["state"] in done and not c.get("running") and not c.get("queued") else None)(ok(f"/api/autopilot/chats/{cid}", method="GET")), f"chat {cid}", 30)


def _ap_open(c):
    return [a for a in c["approvals"] if a["state"] == "open"]
