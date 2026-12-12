"""Test groups: youtube-add, accounts, instagram, youtube, expiry, brand, schedule."""
import datetime
import json
import os
import shutil
import signal
import subprocess
import tempfile
import urllib.request
from pathlib import Path

from helpers.base import Mock, PORT, ROOT, call, make_video, new_reel, ok, reel, skip, state, wait
from helpers.shared_2 import (
    CHROME,
    account,
    built,
    call_on,
    check_spec,
    ig_account,
    image_size,
    import_and_wait,
    link,
    posted,
    region,
    yt_signin)


def t_youtube_add(ctx):
    """A YouTube channel is saved only after Google's sign-in works; failures and swaps save nothing."""
    n = len(state()["accounts"]["youtube"])
    page, _ = yt_signin("BADCODE", name="Never")
    assert b"Nothing was changed" in page or b"invalid_grant" in page, page[:300]
    d = ok("/api/accounts/youtube", {"name": "Abandoned"})   # sign-in started, never finished
    assert "auth_url" in d and len(state()["accounts"]["youtube"]) == n
    page, _ = yt_signin("GOODCODE", name="First")
    yts = state()["accounts"]["youtube"]
    uc1 = next(a for a in yts if a["channel_id"] == "UC1")
    cnt = len(yts)
    # signing UC1's card in with another channel is refused, and nothing changes
    page, _ = yt_signin("GOODCODE2", account=uc1["id"])
    assert b"Nothing was changed" in page, page[:400]
    after = state()["accounts"]["youtube"]
    assert len(after) == cnt and next(a for a in after if a["id"] == uc1["id"])["channel_id"] == "UC1"
    # the same channel again updates it instead of adding a second one
    yt_signin("GOODCODE")
    assert len(state()["accounts"]["youtube"]) == cnt


def t_accounts(ctx):
    """Several Instagram accounts and YouTube channels; each project publishes only to the accounts linked to it."""
    a = ig_account("Main page", "111")
    assert a["label"] == "Main page" and a["connected"] and a["username"] == "test_account" and a["id"].startswith("ig-")
    b = ig_account("Second page", "222")
    assert oct((ctx["data"] / "accounts" / "instagram" / f"{a['id']}.json").stat().st_mode & 0o777) == "0o600"
    st, d = call("POST", "/api/accounts/instagram", {"ig_user_id": "111", "access_token": "IGTOKEN"})
    assert st == 400 and "already here" in d["error"]
    st, d = call("POST", "/api/accounts/instagram", {"ig_user_id": "333"})
    assert st == 400
    # a new account is saved only when its ID and token work, so failed tries don't pile up
    n = len(state()["accounts"]["instagram"])
    st, d = call("POST", "/api/accounts/instagram", {"name": "Broken", "ig_user_id": "444", "access_token": "WRONG"})
    assert st == 400 and "190" in d["error"] and "Nothing was saved" in d["error"]
    st, d = call("POST", "/api/accounts/instagram", {"name": "Page", "ig_user_id": "990001", "access_token": "IGTOKEN"})
    assert st == 400 and "Facebook Page" in d["error"] and "instagram_business_account" in d["error"], d
    st, d = call("POST", "/api/accounts/instagram", {"name": "Me", "ig_user_id": "990002", "access_token": "IGTOKEN"})
    assert st == 400 and "Facebook user" in d["error"], d
    # (2026-12-02 #31) an id is a number; an error that repeats the address never shows the token
    st, d = call("POST", "/api/accounts/instagram", {"name": "Odd", "ig_user_id": "12 34?x=1", "access_token": "IGTOKEN"})
    assert st == 400 and "is a number" in d["error"], d
    st, d = call("POST", "/api/accounts/instagram", {"name": "Echo", "ig_user_id": "990003", "access_token": "IGTOKEN"})
    assert st == 400 and "access_token=" in d["error"] and "IGTOKEN" not in d["error"], d
    assert len(state()["accounts"]["instagram"]) == n
    assert ok(f"/api/accounts/instagram/{b['id']}", {"name": "Second"})["account"]["label"] == "Second"
    # a project linked to one account only
    p = ok("/api/projects", {"name": "Linked", "site": "kling", "accounts": {"instagram": [b["id"]], "youtube": []}})
    assert p["accounts"] == {"instagram": [b["id"]], "youtube": []}
    st, _ = call("POST", "/api/projects", {"id": p["id"], "accounts": {"instagram": ["ig-000000"]}})
    assert st == 400
    r = new_reel(p["id"], "Only second")
    import_and_wait(r, 0, ctx["videos"]["tall"])
    rr = built(r)
    assert list(rr["publish"]["instagram"]) == [b["id"]] and rr["publish"]["youtube"] == {}
    st, d = call("POST", f"/api/reels/{r['id']}/publish/instagram/{a['id']}/upload")
    assert st == 400 and "isn't linked" in d["error"]
    ok(f"/api/reels/{r['id']}/publish/instagram/{b['id']}/upload")
    x = posted(r["id"], "instagram", b["id"])
    assert x["state"] == "posted" and x["account"] == b["id"], x
    assert a["id"] not in reel(r["id"])["publish"]["instagram"]
    # two YouTube channels; signing the same channel in again updates it instead of adding a copy
    page, _ = yt_signin("GOODCODE", name="Nature channel")
    assert b"Test Channel" in page
    page, _ = yt_signin("GOODCODE2")
    assert b"Second Channel" in page
    page, _ = yt_signin("GOODCODE")
    yts = state()["accounts"]["youtube"]
    assert sorted(c["channel_title"] for c in yts if c["connected"]) == ["Second Channel", "Test Channel"], yts
    c1 = next(c for c in yts if c["channel_title"] == "Test Channel")
    c2 = next(c for c in yts if c["channel_title"] == "Second Channel")
    assert c1["label"] == "Nature channel" and c2["label"] == "Second Channel"
    assert (ctx["data"] / "youtube-client.json").exists() and state()["youtube_client"]["has_client"]
    link(p["id"], youtube=[c2["id"]])
    assert list(reel(r["id"])["publish"]["youtube"]) == [c2["id"]]
    ok(f"/api/reels/{r['id']}/publish/youtube/{c2['id']}/upload")
    y = posted(r["id"], "youtube", c2["id"])
    assert y["state"] == "posted", y
    st, d = call("POST", f"/api/reels/{r['id']}/publish/youtube/{c1['id']}/upload")
    assert st == 400 and "isn't linked" in d["error"]
    # stats per account
    assert ok(f"/api/publish/youtube/{c2['id']}/stats")["updated"] == 1
    # removing an account unlinks it; the video keeps its record (history)
    ok(f"/api/accounts/instagram/{b['id']}", method="DELETE")
    assert next(x for x in state()["projects"] if x["id"] == p["id"])["accounts"]["instagram"] == []
    assert reel(r["id"])["publish"]["instagram"][b["id"]]["state"] == "posted"
    ok(f"/api/accounts/youtube/{c2['id']}", method="DELETE")
    assert ("revoke", "RT2") in Mock.log
    ok(f"/api/reels/{r['id']}", method="DELETE")
    ok(f"/api/projects/{p['id']}", method="DELETE")
    ctx["ig_main"], ctx["yt_main"] = a["id"], c1["id"]


def t_instagram(ctx):
    vr = ctx.get("vertical_reel") or _quick_vertical(ctx)
    acc = ctx.get("ig_main") or ig_account("Main page", "111")["id"]
    link("cinematic-nature", instagram=[acc])
    r = ok(f"/api/reels/{vr}/publish/instagram/{acc}", {"caption": "Custom caption #test"})
    assert r["publish"]["instagram"][acc]["details"]["caption"] == "Custom caption #test"
    r = ok(f"/api/reels/{vr}/publish/instagram/{acc}/upload")
    assert r["publish"]["instagram"][acc]["state"] == "uploading"
    st, d = call("POST", f"/api/reels/{vr}/publish/instagram/{acc}/upload")
    assert st == 400
    x = posted(vr, "instagram", acc)
    assert x["state"] == "posted" and x["media_id"] == "MEDIA42" and x["permalink"].endswith("/FAKE/"), x
    assert ("ig media", "REELS", "resumable", "Custom caption #test") in Mock.log and any(e[0] == "ig upload" and e[2] for e in Mock.log)
    st, d = call("POST", f"/api/reels/{vr}/publish/instagram/{acc}/upload")
    assert st == 400 and "Already" in d["error"]
    if ctx.get("landscape_reel"):
        lp = reel(ctx["landscape_reel"])["project_id"]
        link(lp, instagram=[acc])
        st, d = call("POST", f"/api/reels/{ctx['landscape_reel']}/publish/instagram/{acc}/upload")
        assert st == 400 and "Landscape" in d["error"]
    ok("/api/publish/instagram/stats")
    stx = reel(vr)["publish"]["instagram"][acc]["stats"]
    assert stx["likes"] == 88 and stx["views"] == 1234 and stx["reach"] == 900 and stx["fetched"]
    ok(f"/api/reels/{vr}/publish/instagram/{acc}/stats")
    pj = json.loads((ctx["data"] / "work" / "reels" / reel(vr)["folder"] / "publish" / "instagram" / f"{acc}.json").read_text())
    assert pj["status"] == "posted" and pj["sent"]["caption"] == "Custom caption #test"
    f = ok(f"/api/reels/{vr}/publish/instagram/{acc}/forget")
    assert f["publish"]["instagram"][acc]["state"] == "ready" and f["publish"]["instagram"][acc]["details"]["caption"] == "Custom caption #test"
    r = ok(f"/api/reels/{vr}/publish/instagram/{acc}", {"reset": True})
    assert r["publish"]["instagram"][acc]["details"]["caption"].startswith(reel(vr)["title"])
    assert ok(f"/api/accounts/instagram/{acc}/test")["account"]["username"] == "test_account"


def t_youtube(ctx):
    vr = ctx.get("vertical_reel") or _quick_vertical(ctx)
    st, d = call("POST", "/api/youtube/client", {"client_id": "nope", "client_secret": "x"})
    assert st == 400
    page, q = yt_signin("GOODCODE")
    assert q["redirect_uri"] == f"http://127.0.0.1:{PORT}" and q["response_type"] == "code" and q["code_challenge_method"] == "S256"
    assert q["access_type"] == "offline" and "consent" in q["prompt"] and "youtube.upload" in q["scope"] and len(q["code_challenge"]) == 43
    assert b"YouTube connected" in page and b"Test Channel" in page, page[:300]
    st, page = call("GET", f"/?state={urllib.parse.quote(q['state'])}&code=GOODCODE")
    assert b"failed" in page, "a sign-in link must work only once"
    st, page = call("GET", "/?state=WRONG&code=GOODCODE")
    assert b"failed" in page
    st, page = call("GET", "/?state=X&error=access_denied")
    assert b"access_denied" in page
    acc = next(c for c in state()["accounts"]["youtube"] if c["channel_title"] == "Test Channel")["id"]
    assert oct((ctx["data"] / "accounts" / "youtube" / f"{acc}.json").stat().st_mode & 0o777) == "0o600"
    link("cinematic-nature", youtube=[acc])
    yd = reel(vr)["publish"]["youtube"][acc]["details"]
    assert yd["title"] == "Leopard dawn" and yd["category"] == "15" and yd["privacy"] == "public" and yd["synthetic"] is True, yd
    st, _ = call("POST", f"/api/reels/{vr}/publish/youtube/{acc}", {"privacy": "secret"})
    assert st == 400
    r = ok(f"/api/reels/{vr}/publish/youtube/{acc}", {"privacy": "unlisted", "tags": "leopard, big cats, ai video", "title": "x" * 150})
    assert r["publish"]["youtube"][acc]["details"]["privacy"] == "unlisted" and len(r["publish"]["youtube"][acc]["details"]["title"]) == 100
    ok(f"/api/reels/{vr}/publish/youtube/{acc}", {"title": "Leopard <b>dawn</b>"})
    assert r["publish"]["youtube"][acc]["kind"] == "short"
    ok(f"/api/reels/{vr}/publish/youtube/{acc}/upload")
    x = posted(vr, "youtube", acc)
    assert x["state"] == "posted" and x["video_id"].startswith("VID") and x["url"].endswith("/shorts/" + x["video_id"]) and x["kind"] == "short", x
    assert Mock.yt["meta"]["snippet"]["title"] == "Leopard bdawn/b" and Mock.yt["meta"]["snippet"]["tags"] == ["leopard", "big cats", "ai video"]
    assert Mock.yt["meta"]["status"] == {"privacyStatus": "unlisted", "selfDeclaredMadeForKids": False, "containsSyntheticMedia": True}
    assert any(e[0] == "yt 503" for e in Mock.log) and any(e[0] == "yt status query" for e in Mock.log)
    assert Mock.yt["got"] == Mock.yt["total"] == (ctx["data"] / reel(vr)["final"]).stat().st_size
    if ctx.get("landscape_reel"):
        lr = ctx["landscape_reel"]
        link(reel(lr)["project_id"], youtube=[acc])
        ok(f"/api/reels/{lr}/publish/youtube/{acc}/upload")
        y = posted(lr, "youtube", acc)
        assert y["state"] == "posted" and y["kind"] == "video" and "watch?v=" in y["url"], y
    ok("/api/publish/youtube/stats")
    s = reel(vr)["publish"]["youtube"][acc]["stats"]
    assert s["views"] == 5000 and s["likes"] == 300 and s["comments"] == 12 and s["privacy"] == "public"
    assert ok(f"/api/accounts/youtube/{acc}/test")["result"]["channel_title"] == "Test Channel"
    ctx["yt_main"] = acc


def t_expiry(ctx):
    """Expired or revoked sign-ins are noticed per account, block uploads with a clear message, and clear on reconnecting."""
    vr = ctx.get("vertical_reel") or _quick_vertical(ctx)
    ig = ig_account("Expiry test", "777")["id"]
    link("cinematic-nature", instagram=[ig])
    c = account("instagram", ig)
    assert c["problem"] is None and c["token_saved"] and c["token_age_days"] == 0 and c["expires_soon"] is False
    Mock.flags["ig_expired"] = True
    r = ok("/api/connections/check")
    assert r["result"][ig] == "expired", r
    p = account("instagram", ig)["problem"]
    assert p["kind"] == "expired" and "sign-in" in p["message"] and "190" in p["detail"], p
    st, d = call("POST", f"/api/reels/{vr}/publish/instagram/{ig}/upload")
    assert st == 409 and "needs reconnecting" in d["error"], d
    Mock.flags["ig_expired"] = False
    ok(f"/api/accounts/instagram/{ig}", {"access_token": "IGTOKEN"})   # pasting a token again clears it
    assert account("instagram", ig)["problem"] is None
    ok(f"/api/reels/{vr}/publish/instagram/{ig}/upload")
    Mock.flags["ig_expired"] = True
    x = posted(vr, "instagram", ig, 30)
    Mock.flags["ig_expired"] = False
    if x["state"] == "failed":
        assert "sign-in expired" in x["error"] and account("instagram", ig)["problem"], x
        ok(f"/api/accounts/instagram/{ig}/test")
        assert account("instagram", ig)["problem"] is None
    f = ctx["data"] / "accounts" / "instagram" / f"{ig}.json"
    data = json.loads(f.read_text())
    old = (datetime.datetime.now().astimezone() - datetime.timedelta(days=55)).isoformat(timespec="seconds")
    f.write_text(json.dumps({**data, "token_saved": old}))
    c = account("instagram", ig)
    assert c["expires_soon"] is True and c["token_age_days"] == 55, c
    ok(f"/api/accounts/instagram/{ig}", method="DELETE")
    # YouTube: a revoked sign-in on one channel
    yt = ctx.get("yt_main") or next(c for c in state()["accounts"]["youtube"] if c["connected"])["id"] if any(
        c["connected"] for c in state()["accounts"]["youtube"]) else None
    if not yt:
        yt_signin("GOODCODE")
        yt = next(c for c in state()["accounts"]["youtube"] if c["channel_title"] == "Test Channel")["id"]
    link("cinematic-nature", youtube=[yt])
    ok(f"/api/reels/{vr}/publish/youtube/{yt}/forget")
    Mock.flags["yt_revoked"] = True
    f = ctx["data"] / "accounts" / "youtube" / f"{yt}.json"
    f.write_text(json.dumps({**json.loads(f.read_text()), "access_expires": 0}))   # make it ask Google for a new access token
    r = ok("/api/connections/check")
    assert r["result"][yt] == "expired", r
    p = account("youtube", yt)["problem"]
    assert p and "sign-in" in p["message"] and "Testing" in p["message"]
    st, d = call("POST", f"/api/reels/{vr}/publish/youtube/{yt}/upload")
    assert st == 409 and "needs reconnecting" in d["error"]
    Mock.flags["yt_revoked"] = False
    page, _ = yt_signin("GOODCODE", account=yt)   # sign that channel in again
    assert b"YouTube connected" in page and account("youtube", yt)["problem"] is None


def _quick_vertical(ctx):
    r = new_reel("cinematic-nature", "Leopard <dawn>")
    import_and_wait(r, 0, ctx["videos"]["tall"])
    import_and_wait(new_reel("cinematic-nature", "unused"), 0, ctx["videos"]["tall"])
    built(r)
    ctx["vertical_reel"] = r["id"]
    return r["id"]


def t_brand(ctx):
    """Your own watermark (a picture or text) stamped at Build, per project, per video or per clip; one crop for a whole video."""
    st_, _ = call("POST", "/api/watermarks", {"name": "", "kind": "text"})
    assert st_ == 400
    st_, _ = call("POST", "/api/watermarks", {"name": "Handle", "kind": "text", "text": ""})
    assert st_ == 400
    tm = ok("/api/watermarks", {"name": "Handle", "kind": "text", "text": "@pixel.studios", "color": "#ff3366"})
    pm = ok("/api/watermarks", {"name": "Logo", "kind": "picture"})
    logo = ctx["data"].parent / "logo.png"
    subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", "color=c=red@0.9:s=200x100,format=rgba", "-frames:v", "1", str(logo)], check=True)
    st_, d = call("POST", f"/api/watermarks/{pm['id']}/image", raw=logo.read_bytes(), headers={"X-Filename": "logo.png"})
    assert st_ == 200 and d["image"].startswith("branding/watermarks/pictures/") and d["image"].endswith(".png"), d   # apart from the image catalog
    stt = state()
    marks = {w["id"]: w for w in stt["watermarks"]}
    assert set(marks) >= {tm["id"], pm["id"]} and marks[pm["id"]]["file"].startswith("user-data/branding/watermarks/pictures/")
    assert any(f["id"] == "arial-bold" for f in stt["watermark_fonts"])
    assert call("GET", "/" + marks[pm["id"]]["file"])[0] == 200   # the picture is shown in the studio
    # fonts, styles, a default place for every shape and its own place for one; folders
    for bad in ({"font": "nope"}, {"style": "glow"}, {"places": {"round": {"x": 1}}}, {"place": {"x": 150}}):
        st_, _ = call("POST", "/api/watermarks", {"id": tm["id"], **bad})
        assert st_ == 400, bad
    ok("/api/watermarks", {"id": tm["id"], "font": "impact", "style": "outline", "place": {"x": 50, "y": 10, "size": 5, "opacity": 100},
                           "places": {"landscape": {"x": 20, "y": 20, "size": 8, "opacity": 90}}})
    ok("/api/watermarks/folders", {"name": "Logos"})
    st_, _ = call("POST", "/api/watermarks/folders", {"name": "Logos"})
    assert st_ == 400
    ok("/api/watermarks", {"id": pm["id"], "folder": "Logos"})
    ok("/api/watermarks/folders", {"name": "Brand", "from": "Logos"})
    stt = state()
    assert stt["watermark_folders"] == ["Brand"] and next(w for w in stt["watermarks"] if w["id"] == pm["id"])["folder"] == "Brand"
    ok("/api/watermarks/folders/Brand", method="DELETE")
    assert next(w for w in state()["watermarks"] if w["id"] == pm["id"])["folder"] == ""
    st_, _ = call("POST", "/api/projects", {"name": "B bad", "topic": "t", "site": "kling", "brand": {"mark": "nope"}})
    assert st_ == 400
    st_, _ = call("POST", "/api/projects", {"name": "B bad", "topic": "t", "site": "kling", "brand": {"mark": pm["id"], "opacity": 150}})
    assert st_ == 400
    p = ok("/api/projects", {"name": "Branded", "topic": "t", "site": "kling", "format": "vertical",
                             "brand": {"mark": pm["id"], "x": 85, "y": 90, "size": 20, "opacity": 100}})
    r = new_reel(p["id"], "Brand check", ("a",))
    import_and_wait(r, 0, make_video(ctx["data"].parent / "b-tall.mp4", 540, 960, secs=2))
    b = built(r)
    final = ctx["data"] / b["final"]
    check_spec(final, 1080, 1920)
    stamped = region(final, 860, 1680, 60, 40)   # inside the logo (centre 85% / 90% of 1080x1920, 216 px wide)
    # the video's own watermark setting: none
    rr = ok(f"/api/reels/{r['id']}", {"brand": {"off": True}})
    assert rr["final_stale"] is True
    built(r)
    plain = region(final, 860, 1680, 60, 40)
    assert stamped != plain, "the picture watermark should change those pixels"
    # a clip's own (text) watermark wins over the video's
    cid = reel(r["id"])["clips"][0]["id"]
    st_, _ = call("POST", f"/api/reels/{r['id']}/clips/{cid}", {"brand": {"mark": "nope"}})
    assert st_ == 400
    ok(f"/api/reels/{r['id']}/clips/{cid}", {"brand": {"mark": tm["id"], "x": 50, "y": 50, "size": 6, "opacity": 100}})
    built(r)
    texted = region(final, 440, 920, 200, 80)
    ok(f"/api/reels/{r['id']}/clips/{cid}", {"brand": None})
    assert "brand" not in reel(r["id"])["clips"][0]
    built(r)
    assert texted != region(final, 440, 920, 200, 80), "the text watermark should show in the middle"
    # several watermarks on one video; one left without a place uses its own (the text's: top middle for this shape)
    st_, _ = call("POST", f"/api/reels/{r['id']}", {"brand": {"marks": [{"mark": pm["id"]}] * 7}})
    assert st_ == 400
    ok(f"/api/reels/{r['id']}", {"brand": {"marks": [{"mark": pm["id"], "x": 85, "y": 90, "size": 20, "opacity": 100}, {"mark": tm["id"]}]}})
    built(r)
    assert region(final, 860, 1680, 60, 40) != plain, "the picture should be there"
    top = region(final, 440, 150, 200, 80)
    ok(f"/api/reels/{r['id']}", {"brand": {"marks": [{"mark": pm["id"], "x": 85, "y": 90, "size": 20, "opacity": 100}]}})
    built(r)
    assert top != region(final, 440, 150, 200, 80), "the text should sit at its own place (top middle)"
    # a clip's own name
    st_, _ = call("POST", f"/api/reels/{r['id']}/clips/{cid}", {"name": "x" * 61})
    assert st_ == 400
    assert ok(f"/api/reels/{r['id']}/clips/{cid}", {"name": "  Hook shot "})["name"] == "Hook shot"
    # one crop for every clip of the video: wins over the project's, loses to a clip's own
    st_, _ = call("POST", f"/api/reels/{r['id']}", {"crop": {"top": 95}})
    assert st_ == 400
    assert ok(f"/api/reels/{r['id']}", {"crop": {"top": 10, "bottom": 10, "left": 0, "right": 0}})["crop"]["top"] == 10
    built(r)
    assert "crop" not in ok(f"/api/reels/{r['id']}", {"crop": None})
    # exporting a clip uses the same settings; a deleted watermark is simply left off
    ok(f"/api/reels/{r['id']}", {"brand": None})
    ec = ok(f"/api/reels/{r['id']}/export", {"what": "clip:" + cid, "quiet": True})
    check_spec(ctx["data"] / ec["file"], 1080, 1920)
    ok(f"/api/watermarks/{pm['id']}", method="DELETE")
    assert not (ctx["data"] / d["image"]).exists()
    built(r)
    ok(f"/api/watermarks/{tm['id']}", method="DELETE")
    ok(f"/api/reels/{r['id']}", method="DELETE")
    ok(f"/api/projects/{p['id']}", method="DELETE")


def t_schedule(ctx):
    """Scheduled posting (the studio posts at the time; YouTube's own publishAt), thumbnails, and the caption library."""
    from datetime import datetime, timedelta, timezone
    at = lambda secs: (datetime.now(timezone.utc) + timedelta(seconds=secs)).isoformat(timespec="seconds")
    # the library
    st_, _ = call("POST", "/api/library", {"kind": "hashtags", "name": "", "text": "#a"})
    assert st_ == 400
    h = ok("/api/library", {"kind": "hashtags", "name": "Nature tags", "text": "#nature #wildlife"})
    c = ok("/api/library", {"kind": "caption", "name": "Follow line", "text": "Follow for more!"})
    assert {x["id"] for x in state()["library"]} >= {h["id"], c["id"]}
    assert ok("/api/library", {"id": h["id"], "text": "#nature #wild"})["text"] == "#nature #wild"
    ok(f"/api/library/{c['id']}", method="DELETE")
    assert c["id"] not in {x["id"] for x in state()["library"]}
    acc = ctx.get("yt_main")
    if not acc:
        return
    p = ok("/api/projects", {"name": "Sched", "topic": "t", "site": "kling", "format": "vertical"})
    link(p["id"], youtube=[acc])
    r = new_reel(p["id"], "Scheduled one", ("a",))
    import_and_wait(r, 0, make_video(ctx["data"].parent / "s-tall.mp4", 540, 960, secs=2))
    built(r)
    # thumbnails: a frame, a project template with the title written over it
    st_, _ = call("POST", f"/api/reels/{r['id']}/thumbnail", {"frame": 0.5})
    t1 = reel(r["id"])["thumb"]
    assert st_ == 200 and t1["kind"] == "frame" and (ctx["data"] / t1["file"]).exists() and t1["file"].startswith("media/images/thumbs/")
    st_, _ = call("POST", f"/api/reels/{r['id']}/thumbnail", {"project": True})
    assert st_ == 400   # no template yet
    tpl = ctx["data"].parent / "tpl.png"
    subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", "color=c=navy:s=1600x900", "-frames:v", "1", str(tpl)], check=True)
    st_, pp = call("POST", f"/api/projects/{p['id']}/thumbnail", raw=tpl.read_bytes(), headers={"X-Filename": "tpl.png"})
    assert st_ == 200 and pp["yt_thumb"]["image"] and pp["yt_thumb"]["auto"] is True
    ok("/api/projects", {"id": p["id"], "yt_thumb_style": {"color": "#ffcc00", "place": "top"}})
    assert call("POST", f"/api/reels/{r['id']}/thumbnail", {"project": True})[0] == 400   # this video was made before the template: it keeps none
    r_new = new_reel(p["id"], "Thumb later")
    ok(f"/api/reels/{r_new['id']}/thumbnail", {"project": True})
    t2 = reel(r_new["id"])["thumb"]
    assert t2["kind"] == "project" and image_size(ctx["data"] / t2["file"]) == (1280, 720)
    ok(f"/api/reels/{r_new['id']}", method="DELETE")
    # thumbnails: one setting decides (thumb_mode); the old "use it for every video" box (yt_thumb.auto) follows it.
    # An old client turning the box off while on the template means "none"; choosing the template again turns it back on.
    pp = ok("/api/projects", {"id": p["id"], "yt_thumb_style": {"color": "#ffcc00", "place": "top", "auto": False}})
    assert pp["thumb_mode"] == "none" and pp["yt_thumb"]["auto"] is False, pp
    pp = ok("/api/projects", {"id": p["id"], "thumb_mode": "template"})
    assert pp["thumb_mode"] == "template" and pp["yt_thumb"]["auto"] is True, pp
    pp = ok("/api/projects", {"id": p["id"], "thumb_mode": "pool"})
    assert pp["thumb_mode"] == "pool" and pp["yt_thumb"]["auto"] is False, pp
    pp = ok("/api/projects", {"id": p["id"], "yt_thumb_style": {"color": "#ffcc00", "place": "top"}})   # Edit project now sends no box: the mode stays
    assert pp["thumb_mode"] == "pool" and pp["yt_thumb"]["auto"] is False, pp
    pp = ok("/api/projects", {"id": p["id"], "thumb_mode": "template"})
    assert pp["thumb_mode"] == "template" and pp["yt_thumb"]["auto"] is True and pp["yt_thumb"]["image"], pp
    # schedule: bad times refused; the studio posts it when it's due
    for bad in ({"at": "tomorrow"}, {"at": at(-60)}, {"at": at(60), "mode": "youtube-ish"}):
        st_, _ = call("POST", f"/api/reels/{r['id']}/publish/youtube/{acc}/schedule", bad)
        assert st_ == 400, bad
    ok(f"/api/reels/{r['id']}/publish/youtube/{acc}/schedule", {"at": at(30)})
    assert reel(r["id"])["publish"]["youtube"][acc]["state"] == "scheduled"
    ok(f"/api/reels/{r['id']}/publish/youtube/{acc}/schedule", {"cancel": True})
    assert reel(r["id"])["publish"]["youtube"][acc]["state"] == "ready"
    ok(f"/api/reels/{r['id']}/publish/youtube/{acc}/schedule", {"at": at(3)})
    x = posted(r["id"], "youtube", acc)
    assert x["state"] == "posted" and not x.get("schedule"), x
    assert any(e[0] == "yt thumb" and e[1] == x["video_id"] and e[2] == "image/jpeg" and e[3] > 1000 for e in Mock.log), "thumbnail sent"
    # YouTube's own scheduling: uploaded now, private, public at that time
    r2 = new_reel(p["id"], "On YouTube later", ("a",))
    import_and_wait(r2, 0, make_video(ctx["data"].parent / "s2.mp4", 540, 960, secs=2))
    built(r2)
    when = at(3600)
    ok(f"/api/reels/{r2['id']}/publish/youtube/{acc}/schedule", {"at": when, "mode": "youtube"})
    y = posted(r2["id"], "youtube", acc)
    assert y["state"] == "posted" and Mock.yt["meta"]["status"]["privacyStatus"] == "private" and Mock.yt["meta"]["status"]["publishAt"].startswith(when[:16]), Mock.yt["meta"]
    st_, d = call("POST", f"/api/reels/{r2['id']}/publish/youtube/{acc}/schedule", {"cancel": True})
    assert st_ == 400 and "YouTube Studio" in d["error"]
    ok(f"/api/projects/{p['id']}/thumbnail", method="DELETE")


NO_PUBLISH = "Publishing cannot connect. Ask the administrator."


def publishing_variant(ctx, name, platforms, seed, check):
    """The studio built (run.sh) with only these publishing platforms (None: no publishing folder at all), beside the agent
    autopilot, on a copy of the seeded data; check(port, data, state) while it runs."""
    base = Path(ctx["data"]).parent / ("publishing-" + name)
    addons, app, data = base / "addons", base / "app", base / "data"
    real = ROOT / "user-additional-features"
    shutil.copytree(real / "agent autopilot", addons / "agent autopilot")
    if platforms is not None:
        shutil.copytree(real / "publishing", addons / "publishing", ignore=shutil.ignore_patterns("user-accessible-dashboards"))
        for p in platforms:
            shutil.copytree(real / "publishing" / "user-accessible-dashboards" / p, addons / "publishing" / "user-accessible-dashboards" / p)
    app.mkdir(parents=True)
    shutil.copytree(ROOT / "src", app / "src")
    shutil.copy(ROOT / "run.sh", app / "run.sh")
    shutil.copytree(seed, data)
    port = 8781
    if call_on(port, "GET", "/api/state")[0] != 0:
        raise AssertionError(f"port {port} is busy")
    env = {**os.environ, "PIXEL_STUDIOS_CLASSES": str(app / "build/classes"), "PIXEL_STUDIOS_ADDONS": str(addons), "PIXEL_STUDIOS_APP": str(ROOT), "PIXEL_STUDIOS_DATA": str(data),
           "PIXEL_STUDIOS_PORT": str(port), "PIXEL_STUDIOS_SETTINGS": str(Path(ctx["data"]).parent / "settings.txt"), "PIXEL_STUDIOS_FAST_SCHEDULE": "1"}
    subprocess.run([str(app / "run.sh"), "--build-only"], env=env, check=True, capture_output=True, timeout=300)
    log = open(base / "server.log", "w")
    proc = subprocess.Popen(["java", "-cp", str(app / "build/classes"), "pixelstudios.Main"], cwd=ROOT, env=env, stdout=log, stderr=subprocess.STDOUT, start_new_session=True)
    try:
        wait(lambda: call_on(port, "GET", "/api/state")[0] == 200 or proc.poll() is not None, name + " publishing server start", 120)
        check(port, data, call_on(port, "GET", "/api/state")[1])
    finally:
        os.killpg(proc.pid, signal.SIGTERM)
        proc.wait(15)
        log.close()
    shutil.rmtree(app, ignore_errors=True)


def page_text(port, path):
    """A page as headless Chrome draws it (its DOM), or None without Google Chrome."""
    if not Path(CHROME).exists():
        skip("pages drawn in Chrome (Google Chrome isn't installed)")
        return None
    prof = Path(tempfile.mkdtemp(prefix="pixelstudios-chrome-"))
    try:
        r = subprocess.run([CHROME, "--headless=new", "--disable-gpu", "--no-first-run", "--no-default-browser-check",
                            f"--user-data-dir={prof}", "--virtual-time-budget=8000", "--dump-dom", f"http://127.0.0.1:{port}{path}"],
                           capture_output=True, text=True, timeout=120)
    finally:
        shutil.rmtree(prof, ignore_errors=True)
    return r.stdout
