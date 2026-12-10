"""Test groups: rv10, rv11, rv12, rv15, rv17, rv18, rv19, rv21, rv22, rv24, rv25, rv26, rv27, rv28, rv29, rv30, rv31."""
import datetime
import json
import subprocess
import threading
import time
import urllib.request

from areas.review_fixes.test_round_1130h import _bin_item, _png, _stand_in
from helpers.base import Mock, call, make_video, new_reel, ok, reel, state
from helpers.shared_2 import _addon, built, ig_account, import_and_wait, link, posted, yt_signin


def t_rv10(ctx):
    """Code review 2026-12-08 #10: a Catalog sound or picture (or a variant) that something uses can't be deleted; the
    answer says where it's used. Once nothing uses it, it can."""
    tmp = ctx["data"].parent
    subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", "sine=f=440:duration=0.5", str(tmp / "rv10.wav")], check=True)
    st_, a = call("POST", "/api/audio/upload?kind=effect&name=TEST%20rv10%20ding", raw=(tmp / "rv10.wav").read_bytes(), headers={"X-Filename": "rv10.wav"})
    assert st_ == 200, a
    aid = (a.get("audio") or a)["id"]
    SQ = '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 10 10"><rect width="10" height="10" fill="#3c9"/></svg>'
    im = ok("/api/images/code", {"name": "TEST rv10 pic", "svg": SQ, "tags": "thing"})
    var = ok(f"/api/images/{im['id']}/variants", {"name": "Other", "svg": SQ.replace("#3c9", "#93c")})
    vid = next(v["id"] for v in var["variants"] if v["name"] == "Other")
    p = ok("/api/projects", {"name": "TEST rv10", "topic": "t", "site": "kling", "format": "vertical"})
    r = new_reel(p["id"], "TEST rv10 v")
    try:
        ok(f"/api/reels/{r['id']}", {"audios": [aid]})
        st_, d = call("DELETE", f"/api/audio/{aid}")
        assert st_ == 400 and "TEST rv10 v" in d["error"], (st_, d)
        card = ok(f"/api/reels/{r['id']}/images", {"kind": "thing", "name": "rv10 thing"})
        ok(f"/api/reels/{r['id']}/images/{card['id']}/image?from_image={im['id']}", {})
        st_, d = call("DELETE", f"/api/images/{im['id']}")
        assert st_ == 400 and "TEST rv10 v" in d["error"], (st_, d)
        ok(f"/api/reels/{r['id']}/images/{card['id']}/image?from_image={im['id']}&variant={vid}", {})   # the card shows that variant
        st_, d = call("DELETE", f"/api/images/{im['id']}/variants/{vid}")
        assert st_ == 400 and "TEST rv10 v" in d["error"], (st_, d)
    finally:
        ok(f"/api/reels/{r['id']}", method="DELETE")
        ok(f"/api/projects/{p['id']}", method="DELETE")
    ok(f"/api/audio/{aid}", method="DELETE")   # nothing uses them now
    ok(f"/api/images/{im['id']}/variants/{vid}", method="DELETE")
    ok(f"/api/images/{im['id']}", method="DELETE")


def _slow_race(ctx, role, path, body):
    """Start a slow call to a stand-in (it waits while models/<folder>/slow exists), delete the picture meanwhile."""
    import threading
    m, folder = _stand_in(ctx, f"rv11-{role}", role)
    tmp = ctx["data"].parent
    st_, im = call("POST", "/api/images/upload?name=TEST%20rv11", raw=_png(tmp / "rv11.png", "green", "200x200").read_bytes(), headers={"X-Filename": "rv11.png"})
    assert st_ == 200, im
    im = im.get("image") or im
    (folder / "slow").write_text("x")
    got = {}
    th = threading.Thread(target=lambda: got.update(r=call("POST", path.format(id=im["id"]), {**body, "via": m["id"]}, timeout=60)))
    th.start()
    time.sleep(2.5)
    ok(f"/api/images/{im['id']}", method="DELETE")
    th.join(60)
    (folder / "slow").unlink()
    return im, got["r"], m


def t_rv11(ctx):
    """Code review 2026-12-08 #11: a picture deleted while its background is being removed, or while it's scored, isn't
    written back (409), and stays deleted."""
    for role, path in (("cutout", "/api/images/{id}/cutout"), ("score", "/api/images/{id}/score")):
        im, (st_, d), m = _slow_race(ctx, role, path, {})
        assert st_ == 409, (role, st_, d)
        assert im["id"] not in {x["id"] for x in state()["images"]}, role
        assert not (ctx["data"] / "media" / "images" / f"{im['id']}.json").exists(), role
        it = _bin_item(lambda x: x["meta"].get("id") == im["id"])
        if it: ok("/api/bin/restore", {"ids": [it["id"]]}); ok(f"/api/images/{im['id']}", method="DELETE")
        ok(f"/api/local-models/{m['id']}", method="DELETE")


def t_rv12(ctx):
    """Code review 2026-12-08 #12: a refused video edit changes nothing (it used to change what passed its check and
    save it with the next edit); a left-menu layout naming an unknown project moves nothing."""
    p = ok("/api/projects", {"name": "TEST rv12", "topic": "t", "site": "kling", "format": "vertical"})
    r = new_reel(p["id"], "TEST rv12 v")
    try:
        before = reel(r["id"]).get("voice_volume")
        assert call("POST", f"/api/reels/{r['id']}", {"voice_volume": 150, "captions": "auto"})[0] == 400
        assert call("POST", f"/api/reels/{r['id']}", {"voice_volume": 150, "posted": {"where": "x" * 61}})[0] == 400
        ok(f"/api/reels/{r['id']}", {"title": "TEST rv12 v2"})
        assert reel(r["id"]).get("voice_volume") == before, reel(r["id"]).get("voice_volume")
        assert call("POST", "/api/projects/layout", {"folders": [], "items": [{"id": p["id"], "folder": "TEST rv12 folder"}, {"id": "nope", "folder": ""}]})[0] == 400
        assert next(x for x in state()["projects"] if x["id"] == p["id"]).get("folder", "") == ""
    finally:
        ok(f"/api/reels/{r['id']}", method="DELETE")
        ok(f"/api/projects/{p['id']}", method="DELETE")


def _fe_reel(ctx, name, n=2):
    p = ok("/api/projects", {"name": f"TEST {name}", "topic": "t", "site": "kling", "format": "vertical"})
    r = new_reel(p["id"], f"TEST {name} v", prompts=tuple("abcd"[:n]))
    for i in range(n):
        import_and_wait(r, i, ctx["videos"]["tall"])
    return p, r


def t_rv15(ctx):
    """Code review 2026-12-08 #15: ❄ Freeze frame works on a file brought into a studio video (it read an empty edit,
    so it always said the file wasn't there)."""
    if not _addon("film-editor"):
        return
    p, r = _fe_reel(ctx, "rv15", 1)
    try:
        tmp = ctx["data"].parent
        st_, m = call("POST", f"/api/film-editor/media?reel={r['id']}", raw=make_video(tmp / "rv15.mp4", 320, 240, secs=2).read_bytes(), headers={"X-Filename": "rv15.mp4"})
        assert st_ == 200, m
        media = m["media"]
        d = ok(f"/api/film-editor/reel/{r['id']}", method="GET")
        doc = d["doc"]; doc["media"] = (doc.get("media") or []) + [media]
        ok(f"/api/film-editor/reel/{r['id']}", {"doc": doc})
        fr = ok("/api/film-editor/frame", {"reel": r["id"], "src": {"media": media["id"]}, "t": 0.5})
        assert fr["frame"].startswith("fr-") and fr["url"], fr
    finally:
        ok(f"/api/reels/{r['id']}", method="DELETE")
        ok(f"/api/projects/{p['id']}", method="DELETE")


def _fe_px(path, t, fx, fy, w=1080, h=1920):
    r = subprocess.run(["ffmpeg", "-v", "error", "-ss", str(t), "-i", str(path), "-frames:v", "1", "-f", "rawvideo", "-pix_fmt", "rgb24", "-"], capture_output=True)
    i = (int(fy * h) * w + int(fx * w)) * 3
    return tuple(r.stdout[i:i + 3])


def _fe_place(ctx, r, media, item):
    d = ok(f"/api/film-editor/reel/{r['id']}", method="GET")
    doc = d["doc"]
    doc["media"] = (doc.get("media") or []) + [media]
    top = next(t["id"] for t in doc["tracks"] if t["kind"] == "video" and not any(x["track"] == t["id"] for x in doc["items"]))
    doc["items"].append({"id": "it-rvtest", "track": top, "src": {"media": media["id"]}, "name": "rv", "at": 0.0, "in": 0.0, "len": 1.5, "speed": 1, "volume": 0,
                         "fade_in": 0, "fade_out": 0, **item})
    ok(f"/api/film-editor/reel/{r['id']}", {"doc": doc})
    e = ok(f"/api/film-editor/reel/{r['id']}/export", {})
    return ctx["data"] / e["file"] if "file" in e else ctx["data"] / reel(r["id"])["post"]["file"]


def t_rv17(ctx):
    """Code review 2026-12-08 #17: Corners at 0 % are square in the export, as in the preview (it was 12 % rounded)."""
    if not _addon("film-editor"):
        return
    p, r = _fe_reel(ctx, "rv17", 1)
    try:
        tmp = ctx["data"].parent
        st_, m = call("POST", f"/api/film-editor/media?reel={r['id']}", raw=_png(tmp / "rv17.png", "red", "400x400").read_bytes(), headers={"X-Filename": "rv17.png"})
        assert st_ == 200, m
        out = _fe_place(ctx, r, m["media"], {"box": {"x": 0.2, "y": 0.2, "w": 0.6, "h": 0.6}, "shape": "rounded", "round": 0, "fit": "fill"})
        px = _fe_px(out, 0.5, 0.203, 0.2015)   # just inside the box's top-left corner: red when square
        assert px[0] > 180 and px[1] < 80 and px[2] < 80, px
    finally:
        ok(f"/api/reels/{r['id']}", method="DELETE")
        ok(f"/api/projects/{p['id']}", method="DELETE")


def t_rv18(ctx):
    """Code review 2026-12-08 #18: a phone video stored on its side with a rotation tag is cropped as it's shown (ffmpeg
    turns its frames): here its right half (blue, as shown) is cut off, so only red is left."""
    if not _addon("film-editor"):
        return
    p, r = _fe_reel(ctx, "rv18", 1)
    try:
        tmp = ctx["data"].parent
        shown = tmp / "rv18-shown.mp4"   # portrait as shown: left half red, right half blue
        subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", "color=c=red:s=180x320:d=2", "-f", "lavfi", "-i", "color=c=blue:s=180x320:d=2",
                        "-filter_complex", "[0][1]hstack,crop=180:320:90:0[v]", "-map", "[v]", "-pix_fmt", "yuv420p", str(shown)], check=True)
        side = tmp / "rv18-side.mp4"   # stored on its side, with a tag that turns it back
        subprocess.run(["ffmpeg", "-y", "-v", "error", "-i", str(shown), "-vf", "transpose=1", "-pix_fmt", "yuv420p", str(tmp / "rv18-t.mp4")], check=True)
        subprocess.run(["ffmpeg", "-y", "-v", "error", "-display_rotation", "90", "-i", str(tmp / "rv18-t.mp4"), "-c", "copy", str(side)], check=True)
        chk = subprocess.run(["ffmpeg", "-v", "error", "-i", str(side), "-frames:v", "1", "-f", "rawvideo", "-pix_fmt", "rgb24", "-"], capture_output=True).stdout
        assert len(chk) == 180 * 320 * 3 and chk[0] > 180 and chk[(160 * 180 + 170) * 3 + 2] > 180, "the test file isn't shown as expected"
        st_, m = call("POST", f"/api/film-editor/media?reel={r['id']}", raw=side.read_bytes(), headers={"X-Filename": "rv18.mp4"})
        assert st_ == 200, m
        out = _fe_place(ctx, r, m["media"], {"box": {"x": 0.25, "y": 0.25, "w": 0.5, "h": 0.5}, "crop": {"l": 0, "t": 0, "r": 0.5, "b": 0}, "fit": "fill"})
        for fx in (0.3, 0.5, 0.7):
            px = _fe_px(out, 0.5, fx, 0.5)
            assert px[0] > 150 and px[2] < 100, (fx, px)
    finally:
        ok(f"/api/reels/{r['id']}", method="DELETE")
        ok(f"/api/projects/{p['id']}", method="DELETE")


def t_rv19(ctx):
    """Code review 2026-12-08 #19: a scene remade while the film editor is open: ⬇ Export says the video changed (it
    used to export something other than the preview, silently)."""
    if not _addon("film-editor"):
        return
    p, r = _fe_reel(ctx, "rv19", 2)
    try:
        d = ok(f"/api/film-editor/reel/{r['id']}", method="GET")
        ok(f"/api/film-editor/reel/{r['id']}", {"doc": d["doc"]})
        import_and_wait(r, 0, make_video(ctx["data"].parent / "rv19.mp4", 540, 960, secs=1, audio=False))   # scene 1 is now another length
        st_, e = call("POST", f"/api/film-editor/reel/{r['id']}/export", {})
        assert st_ == 409 and "changed" in e["error"], (st_, e)
        ok(f"/api/film-editor/reel/{r['id']}", method="GET")   # reopened: it follows the scene
        ok(f"/api/film-editor/reel/{r['id']}/export", {})
    finally:
        ok(f"/api/reels/{r['id']}", method="DELETE")
        ok(f"/api/projects/{p['id']}", method="DELETE")


def t_rv21(ctx):
    """Code review 2026-12-08 #21: scenes set to "same voice as the scene before" get Needs remake when that voice changes."""
    m, _ = _stand_in(ctx, "rv21", "voice", {"languages": ["en"], "voices": ["v1", "v2"]})
    p = ok("/api/projects", {"name": "TEST rv21", "topic": "t", "site": "kling", "format": "vertical", "voice_model": m["id"]})
    p = ok("/api/projects", {"id": p["id"], "voices": [{"name": "A", "voice": "v1", "default": True}, {"name": "B", "voice": "v2"}]})
    vs = next(x for x in state()["projects"] if x["id"] == p["id"])["voices"]
    r = new_reel(p["id"], "TEST rv21 v", ("a", "b", "c"))
    c0, c1, c2 = (c["id"] for c in r["clips"])
    try:
        ok(f"/api/reels/{r['id']}/clips/{c0}", {"narration": "One two.", "voice_pick": vs[0]["id"]})
        ok(f"/api/reels/{r['id']}/clips/{c1}", {"narration": "Three four.", "voice_pick": "same"})
        ok(f"/api/reels/{r['id']}/clips/{c2}", {"narration": "Five six.", "voice_pick": "same"})
        for c in (c0, c1, c2):
            ok(f"/api/reels/{r['id']}/clips/{c}/voice", {})
        assert not any(c.get("voice_remake") for c in reel(r["id"])["clips"])
        ok(f"/api/reels/{r['id']}/clips/{c0}", {"voice_pick": vs[1]["id"]})
        cs = {c["id"]: c for c in reel(r["id"])["clips"]}
        assert cs[c0].get("voice_remake") and cs[c1].get("voice_remake") and cs[c2].get("voice_remake"), [(k, v.get("voice_remake")) for k, v in cs.items()]
    finally:
        ok(f"/api/reels/{r['id']}", method="DELETE")
        ok(f"/api/projects/{p['id']}", method="DELETE")
        ok(f"/api/local-models/{m['id']}", method="DELETE")


def t_rv22(ctx):
    """Code review 2026-12-08 #22: a voice piece taken off leaves its time behind no more (it still played); a missing
    piece is named in the build's refusal, which says to give that piece another audio."""
    tmp = ctx["data"].parent
    ids = []
    for n, f in (("A", 500), ("B", 700)):
        subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", f"sine=f={f}:duration=0.6", str(tmp / f"rv22{n}.wav")], check=True)
        st_, a = call("POST", f"/api/audio/upload?kind=voice&name=TEST%20rv22%20{n}", raw=(tmp / f"rv22{n}.wav").read_bytes(), headers={"X-Filename": f"{n}.wav"})
        ids.append((a.get("audio") or a)["id"])
    p, r = _fe_reel(ctx, "rv22", 1)
    cid = r["clips"][0]["id"]
    try:
        st_, v = call("POST", f"/api/reels/{r['id']}/clips/{cid}/voice/upload", raw=(tmp / "rv22A.wav").read_bytes(), headers={"X-Filename": "v.wav"})
        assert st_ == 200, v
        ok(f"/api/reels/{r['id']}/clips/{cid}", {"voice_more": [{"audio": ids[0], "start": "after", "offset": 0.2}]})
        ok(f"/api/reels/{r['id']}/sfx-times", {"clips": {}, "voices": {cid: [{"audio": ids[0], "at": 0.8}]}})
        ok(f"/api/reels/{r['id']}/clips/{cid}", {"voice_more": [{"audio": ids[1], "start": "after", "offset": 0.2}]})
        assert all(x["audio"] != ids[0] for x in next(c for c in reel(r["id"])["clips"] if c["id"] == cid).get("voice_times") or []), "the old piece's time is kept"
        gone = next(x for x in state()["audio"] if x["id"] == ids[1])
        (ctx["data"] / gone["file"]).unlink()   # its file gone (a piece in use can't be deleted any more)
        st_, d = call("POST", f"/api/reels/{r['id']}/build", {})
        msg = json.dumps(d)
        assert st_ != 200 and "voice 2 of scene 1" in msg, (st_, d)
    finally:
        ok(f"/api/reels/{r['id']}", method="DELETE")
        ok(f"/api/projects/{p['id']}", method="DELETE")
        for i in ids: call("DELETE", f"/api/audio/{i}")


def t_rv24(ctx):
    """Code review 2026-12-08 #24: an import's check sees the file's own video settings (here its Components →
    Elements), as the import puts them on before the scenes: no "isn't one of this video's ready elements" for them."""
    SQ = '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 10 10"><rect width="10" height="10" fill="#39c"/></svg>'
    b = ok("/api/images/code", {"name": "TEST rv24 leaf", "svg": SQ, "tags": "thing"})
    pr = ok("/api/projects", {"name": "TEST rv24", "topic": "t", "site": "kling", "format": "vertical", "template": "story-card"})
    r = new_reel(pr["id"], "TEST rv24 v", ("a",))
    try:
        doc = {"elements": [{"name": "Leaves", "element": "el-drift", "image": b["id"]}],
               "scenes": [{"id": r["clips"][0]["id"], "elements": [{"element": "el-drift", "image": b["id"]}]}]}
        chk = ok(f"/api/reels/{r['id']}/import", {"doc": doc})
        assert not [i for i in chk["issues"] if ".elements[" in i["id"]], chk["issues"]
        ok(f"/api/reels/{r['id']}/import", {"doc": doc, "apply": True})
        assert [e["element"] for e in reel(r["id"])["clips"][0].get("elements") or []] == ["el-drift"]
    finally:
        ok(f"/api/reels/{r['id']}", method="DELETE")
        ok(f"/api/projects/{pr['id']}", method="DELETE")
        ok(f"/api/images/{b['id']}", method="DELETE")


def t_rv25(ctx):
    """Code review 2026-12-08 #25: a sound named in Hindi isn't taken for another with no Latin letters (every such name
    came out empty, so they all matched)."""
    tmp = ctx["data"].parent
    subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", "sine=f=300:duration=0.5", str(tmp / "rv25.wav")], check=True)
    st_, a = call("POST", "/api/audio/upload?kind=music&name=" + urllib.parse.quote("बारिश"), raw=(tmp / "rv25.wav").read_bytes(), headers={"X-Filename": "rv25.wav"})
    aid = (a.get("audio") or a)["id"]
    pr = ok("/api/projects", {"name": "TEST rv25", "topic": "t", "site": "kling", "format": "vertical"})
    r = new_reel(pr["id"], "TEST rv25 v", ("a",))
    try:
        chk = ok(f"/api/reels/{r['id']}/import", {"doc": {"audio": {"tracks": [{"track": "महल"}]}}})
        assert any("महल" in i.get("message", json.dumps(i, ensure_ascii=False)) for i in chk["issues"]), chk
        chk2 = ok(f"/api/reels/{r['id']}/import", {"doc": {"audio": {"tracks": [{"track": "बारिश"}]}}})
        assert not [i for i in chk2["issues"] if "tracks" in i["id"]], chk2["issues"]
    finally:
        ok(f"/api/reels/{r['id']}", method="DELETE")
        ok(f"/api/projects/{pr['id']}", method="DELETE")
        call("DELETE", f"/api/audio/{aid}")


def t_rv26(ctx):
    """Code review 2026-12-08 #26: an import with more than 40 video cards keeps the first 40 (with a note) and the
    rest of the video's settings; it used to lose them all."""
    pr = ok("/api/projects", {"name": "TEST rv26", "topic": "t", "site": "kling", "format": "vertical"})
    r = new_reel(pr["id"], "TEST rv26 v", ("a",))
    try:
        doc = {"title": "TEST rv26 imported", "videos": [{"name": f"Card {i}"} for i in range(41)]}
        chk = ok(f"/api/reels/{r['id']}/import", {"doc": doc})
        assert any(i["id"] == "videos.max" for i in chk["issues"]), chk["issues"]
        ok(f"/api/reels/{r['id']}/import", {"doc": doc, "apply": True})
        rr = reel(r["id"])
        assert rr["title"] == "TEST rv26 imported" and len(rr["videos"]) == 40, (rr["title"], len(rr["videos"]))
    finally:
        ok(f"/api/reels/{r['id']}", method="DELETE")
        ok(f"/api/projects/{pr['id']}", method="DELETE")


def t_rv27(ctx):
    """Code review 2026-12-08 #27: copying a template through the API (POST /templates {from}) keeps the parts the body
    leaves out (its instructions, motion on top, …), as ⧉ Duplicate does."""
    t = ok("/api/templates", {"name": "TEST rv27 (delete me)", "from": "story-card", "instructions_own": "Slow and calm.", "bg_motion": ["rain"]})
    c = None
    try:
        c = ok("/api/templates", {"name": "TEST rv27 copy (delete me)", "from": t["id"]})
        assert c.get("instructions_own") == "Slow and calm." and c.get("bg_motion") == ["rain"], c
        c2 = ok("/api/templates", {"name": "TEST rv27 copy 2 (delete me)", "from": t["id"], "bg_motion": []})
        assert not c2.get("bg_motion") and c2.get("instructions_own") == "Slow and calm.", c2   # what the body sends wins
        ok(f"/api/templates/{c2['id']}", method="DELETE")
    finally:
        if c: ok(f"/api/templates/{c['id']}", method="DELETE")
        ok(f"/api/templates/{t['id']}", method="DELETE")


def _rv_publish_video(ctx, title, instagram=None, youtube=None):
    """A built vertical video in its own project, linked to the given accounts."""
    p = ok("/api/projects", {"name": "TEST " + title, "topic": "t", "site": "kling", "format": "vertical"})
    link(p["id"], instagram=instagram, youtube=youtube)
    r = new_reel(p["id"], title, ("a",))
    import_and_wait(r, 0, make_video(ctx["data"].parent / f"rv-{abs(hash(title)) % 10**6}.mp4", 540, 960, secs=4))   # (Instagram: 3 s or more)
    built(r)
    return p, r


def _rv_ig(ctx):
    if not ctx.get("rv_ig"):
        ctx["rv_ig"] = ctx.get("ig_main") or ig_account("RV main", "777")["id"]
    return ctx["rv_ig"]


def _at(secs):
    return (datetime.datetime.now(datetime.timezone.utc) + datetime.timedelta(seconds=secs)).isoformat(timespec="seconds")


def t_rv28(ctx):
    """Code review 2026-12-08 #28: Upload now is refused while the studio is to post the video at a set time (it would
    post twice); after cancelling the schedule it uploads."""
    acc = _rv_ig(ctx)
    p, r = _rv_publish_video(ctx, "RV28 scheduled", instagram=[acc])
    ok(f"/api/reels/{r['id']}/publish/instagram/{acc}/schedule", {"at": _at(600)})
    assert reel(r["id"])["publish"]["instagram"][acc]["state"] == "scheduled"
    st_, d = call("POST", f"/api/reels/{r['id']}/publish/instagram/{acc}/upload")
    assert st_ == 409 and "Cancel the schedule first" in d["error"], (st_, d)
    assert reel(r["id"])["publish"]["instagram"][acc]["state"] == "scheduled"
    ok(f"/api/reels/{r['id']}/publish/instagram/{acc}/schedule", {"cancel": True})
    ok(f"/api/reels/{r['id']}/publish/instagram/{acc}/upload")
    assert posted(r["id"], "instagram", acc)["state"] == "posted"
    ok(f"/api/reels/{r['id']}", method="DELETE")
    ok(f"/api/projects/{p['id']}", method="DELETE")


def t_rv29(ctx):
    """Code review 2026-12-08 #29: a video deleted while it uploads: the upload's record goes with it into Recently
    deleted (no new folder where it was), and restoring it brings the video back with how its upload ended."""
    acc = _rv_ig(ctx)
    p, r = _rv_publish_video(ctx, "RV29 deleted while posting", instagram=[acc])
    folder = ctx["data"] / "work" / "reels" / reel(r["id"])["folder"]
    Mock.flags["ig_slow"] = True
    try:
        ok(f"/api/reels/{r['id']}/publish/instagram/{acc}/upload")
        time.sleep(1)
        ok(f"/api/reels/{r['id']}", method="DELETE")
        assert not folder.exists()
        time.sleep(7)   # the stand-in Instagram answers after 4 s; the upload then finishes
    finally:
        Mock.flags["ig_slow"] = False
    assert not folder.exists(), "the finished upload made a new folder where the deleted video was"
    item = next(x for x in ok("/api/bin", method="GET")["items"] if x["kind"] == "video" and r["id"] in json.dumps(x["meta"]))
    ok("/api/bin/restore", {"ids": [item["id"]]})
    x = reel(r["id"])["publish"]["instagram"][acc]   # its upload's end is on the record it came back with (here it failed: its file was in the bin)
    assert x["state"] in ("posted", "failed") and x.get("status") != "uploading", x
    ok(f"/api/reels/{r['id']}", method="DELETE")
    ok(f"/api/projects/{p['id']}", method="DELETE")


def t_rv30(ctx):
    """Code review 2026-12-08 #30: "YouTube makes it public later" that failed: its time is cleared and the error says
    so, so a retry posts now (or is scheduled again) instead of sending a time that may have passed."""
    yt = ctx.get("yt_main")
    if not yt:
        yt_signin("GOODCODE")
        yt = next(c for c in state()["accounts"]["youtube"] if c["channel_title"] == "Test Channel")["id"]
    p, r = _rv_publish_video(ctx, "RV30 public later", youtube=[yt])
    Mock.flags["yt_bad_start"] = True
    try:
        ok(f"/api/reels/{r['id']}/publish/youtube/{yt}/schedule", {"at": _at(3600), "mode": "youtube"})
        x = posted(r["id"], "youtube", yt)
    finally:
        Mock.flags["yt_bad_start"] = False
    assert x["state"] == "failed" and not x.get("schedule") and "was cleared" in x["error"], x
    ok(f"/api/reels/{r['id']}/publish/youtube/{yt}/upload")
    y = posted(r["id"], "youtube", yt)
    assert y["state"] == "posted" and "publishAt" not in Mock.yt["meta"]["status"], (y, Mock.yt["meta"])
    ok(f"/api/reels/{r['id']}", method="DELETE")
    ok(f"/api/projects/{p['id']}", method="DELETE")


def t_rv31(ctx):
    """Code review 2026-12-08 #31: one Instagram post deleted on Instagram doesn't stop the others' stats: that post
    shows its problem."""
    acc = _rv_ig(ctx)
    p, r = _rv_publish_video(ctx, "RV31 stats", instagram=[acc])
    ok(f"/api/reels/{r['id']}/publish/instagram/{acc}/upload")
    assert posted(r["id"], "instagram", acc)["state"] == "posted"
    Mock.flags["ig_gone"] = True
    try:
        st_, d = call("POST", f"/api/publish/instagram/{acc}/stats")
    finally:
        Mock.flags["ig_gone"] = False
    assert st_ == 200, (st_, d)
    stx = reel(r["id"])["publish"]["instagram"][acc]["stats"]
    assert "not found on Instagram" in stx.get("problem", ""), stx
    ok(f"/api/reels/{r['id']}", method="DELETE")
    ok(f"/api/projects/{p['id']}", method="DELETE")
