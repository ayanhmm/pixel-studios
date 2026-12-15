"""Test groups: voice_more, video_doc_voices."""
import subprocess

from helpers.base import call, new_reel, ok, reel
from helpers.shared_2 import _tmpdir


def t_voice_more(ctx):
    """2026-12-08 (owner, item 10): a scene's voice pieces after its voice (voice_more): each one of your audios, starting
    after the one before (a gap) or at a moment plus seconds, with what it says (its words timed once and kept while its
    audio and text stay); the scene's automatic length grows to fit; the page's times for them (voice_times, beside the
    SFX times) are checked; Duplicate copies the pieces (not their times); export names their audio and import finds it."""
    tone = ctx["data"].parent / "vm-tone.mp3"
    subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", "sine=f=300:duration=1.2", str(tone)], check=True)
    st_, a = call("POST", "/api/audio/upload?kind=voice&name=TEST%20voice%20piece", raw=tone.read_bytes(), headers={"X-Filename": "piece.mp3"})
    assert st_ == 200 and a["kind"] == "voice", a
    r = new_reel("cinematic-nature", "TEST voice more (delete me)", ("one",))
    rid, cid = r["id"], r["clips"][0]["id"]
    vm = f"/api/reels/{rid}/clips/{cid}/voice-more"
    clip = lambda: next(c for c in reel(rid)["clips"] if c["id"] == cid)
    r2 = None
    try:
        d = ok(vm, {"pieces": [{"audio": a["id"], "start": "after", "offset": 0.3, "text": "hello there"}]})
        p0 = d["voice_more"][0]
        assert p0["audio"] == a["id"] and p0["start"] == "after" and p0["offset"] == 0.3 and 1.1 < p0["duration"] < 1.3, p0
        assert [w["word"] for w in p0["words"]] == ["hello", "there"] and all(0 <= w["start"] <= w["end"] <= p0["duration"] + 0.01 for w in p0["words"]), p0["words"]
        assert d.get("length_auto") and abs(d["length"] - round(0.3 + p0["duration"] + 0.65, 1)) < 0.11, (d.get("length"), p0["duration"])
        # the same audio and text keep their words; a second piece at a moment plus seconds
        d = ok(vm, {"pieces": [{"audio": a["id"], "start": "after", "offset": 0.5, "text": "hello there"}, {"audio": a["id"], "start": "word:first", "offset": -1}]})
        assert d["voice_more"][0]["words"] == p0["words"] and d["voice_more"][1]["start"] == "word:first" and d["voice_more"][1]["offset"] == -1 and "words" not in d["voice_more"][1], d["voice_more"]
        for bad in ({"audio": "aud-nope", "start": "after"}, {"audio": a["id"], "start": "middle"}, {"audio": a["id"], "start": "after", "offset": -1},
                    {"audio": a["id"], "start": "after", "offset": 31}, {"audio": a["id"], "start": "word:first", "offset": -6},
                    {"audio": a["id"], "start": "after", "text": "x" * 601}, {"audio": a["id"], "start": "after", "words": []}, {"audio": a["id"], "start": "after", "loud": 1}):
            st_, e = call("POST", vm, {"pieces": [bad]})
            assert st_ == 400, (bad, st_, e)
        assert call("POST", vm, {"pieces": [{"audio": a["id"], "start": "after"}] * 6})[0] == 400
        # the page's times for them, beside the SFX times
        ok(f"/api/reels/{rid}/sfx-times", {"clips": {}, "voices": {cid: [{"audio": a["id"], "at": 2.4}, {"audio": a["id"], "at": 0.5}]}})
        assert clip()["voice_times"] == [{"audio": a["id"], "at": 2.4}, {"audio": a["id"], "at": 0.5}], clip().get("voice_times")
        for bad in ({cid: [{"audio": a["id"], "at": -1}]}, {cid: [{"audio": "aud-nope", "at": 1}]}, {"c-nope": []}, {cid: [{"audio": a["id"], "at": 1}] * 6}):
            assert call("POST", f"/api/reels/{rid}/sfx-times", {"clips": {}, "voices": bad})[0] == 400, bad
        # Duplicate copies the pieces, not their times
        dup = ok(f"/api/reels/{rid}/clips/{cid}/duplicate")
        assert dup["voice_more"] == clip()["voice_more"] and not dup.get("voice_times"), dup
        # export names the audio; import into another video finds it again (words and all)
        doc = ok(f"/api/reels/{rid}/export", method="GET")
        sc = doc["scenes"][0]
        assert [x["audio"] for x in sc["voice_more"]] == ["TEST voice piece", "TEST voice piece"], sc.get("voice_more")
        r2 = new_reel("cinematic-nature", "TEST voice more import (delete me)", ("x",))
        res = ok(f"/api/reels/{r2['id']}/import", {"doc": doc, "apply": True})
        got = [c for c in reel(r2["id"])["clips"] if c.get("voice_more")]
        assert got and got[0]["voice_more"][0]["audio"] == a["id"] and got[0]["voice_more"][0]["words"] == p0["words"], (res.get("issues"), got)
        # (code review 2026-12-08 #3) a new first voice (uploaded here; made or recorded the same way) keeps the pieces after
        # it in the scene's automatic length, instead of the voice alone + 0.8 s that cut them off
        d = ok(vm, {"pieces": [{"audio": a["id"], "start": "after", "offset": 0.3, "text": "hello there"}]})
        fv = _tmpdir("ps-vm3-") / "v.wav"
        subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", "sine=frequency=250:duration=2", str(fv)], check=True)
        st_, up = call("POST", f"/api/reels/{rid}/clips/{cid}/voice/upload", raw=fv.read_bytes(), headers={"X-Filename": "v.wav"})
        assert st_ == 200, up
        own = up["clip"]["voice"]["duration"]
        want = round(own + 0.15 + 0.3 + d["voice_more"][0]["duration"] + 0.65, 1)
        assert up["clip"].get("length_auto") and abs(up["clip"]["length"] - want) < 0.11 and up["clip"]["length"] > round(own + 0.8, 1) + 1, (up["clip"].get("length"), want, own)
        # an empty list takes them off, with their times
        d = ok(vm, {"pieces": []})
        assert "voice_more" not in d and "voice_times" not in clip(), d
    finally:
        for x in (rid, r2["id"] if r2 else None):
            if x:
                call("DELETE", f"/api/reels/{x}")
        call("DELETE", f"/api/audio/{a['id']}")


def t_video_doc_voices(ctx):
    """2026-12-02: a video document's top-level voices (its own cards, with studio effects): checked, applied, exported;
    a scene's voice_pick may name one of them."""
    pr = ok("/api/projects", {"name": "TEST docv p", "topic": "t", "site": "kling", "format": "vertical", "template": "story-card"})
    r = new_reel(pr["id"], "TEST docv v", ("a",))
    doc = {"voices": [{"name": "Hero", "default": True, "effects": {"voice": {"pitch": -2, "autotune": "soft", "key": "auto", "scale": "auto"}}}],
           "scenes": [{"id": r["clips"][0]["id"], "narration": "hello", "voice_pick": "Hero"}]}
    chk = ok(f"/api/reels/{r['id']}/import", {"doc": doc})
    assert not [i for i in chk["issues"] if "voice" in i["id"]], chk["issues"]
    ok(f"/api/reels/{r['id']}/import", {"doc": doc, "apply": True})
    rr = reel(r["id"])
    hero = rr["voices"][0]
    assert hero["name"] == "Hero" and hero["effects"]["voice"]["pitch"] == -2 and rr["clips"][0]["voice_pick"] == hero["id"], rr["voices"]
    exp = ok(f"/api/reels/{r['id']}/export", method="GET")
    assert exp["voices"][0]["effects"]["voice"]["autotune"] == "soft", exp.get("voices")
    bad = ok(f"/api/reels/{r['id']}/import", {"doc": {"voices": [{"name": "X", "effects": {"voice": {"echo": "space"}}}]}})
    assert any(i["id"] == "voices" for i in bad["issues"]), bad["issues"]
    ok(f"/api/reels/{r['id']}", method="DELETE")
    ok(f"/api/projects/{pr['id']}", method="DELETE")
