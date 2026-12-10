"""Part of the autopilot test group (test_autopilot.py runs it): 3D props, accuracy scores, covers, picture details, fixing casts."""
import json
import threading
import urllib.request
from http.server import ThreadingHTTPServer
from pathlib import Path
from areas.addons.test_voice_studio_dec8 import FakeLlm, _ap_open, _ap_script, _ap_wait
from helpers.base import call, ok, state
from helpers.shared_2 import AP_LOCAL, AP_REMOTE, _addon


def catalog_and_drafts(c, cid, cv, dr, got, sent, steps, still, w):
    # 3D props: refused without a description and tags; then a page job that carries what to build and how to save it
    shapes = [{"shape": "box", "w": 0.5, "part": "lid"}]
    good = {"name": "Crate", "shapes": shapes, "description": "A small wooden crate with a lid, for scenes.", "tags": ["thing", "crate", "3d"]}
    _ap_script(AP_LOCAL, [{"calls": [{"name": "load_tools", "args": {"groups": ["props3d", "look3d"]}}]},
                          {"calls": [{"name": "make_3d_prop", "args": {"name": "Crate", "shapes": shapes}}]},
                          {"calls": [{"name": "make_3d_movement", "args": {"name": "Hop", "model": "img-nope", "kind": "jump"}}]},
                          {"calls": [{"name": "look_at_3d_object", "args": {"image_id": "img-nope", "question": "ok?"}}]},
                          {"calls": [{"name": "make_3d_prop", "args": good}]}, {"text": "Queued."}])
    ok(f"/api/autopilot/chats/{cid}/message", {"text": "make a crate"})
    c = _ap_wait(cid)
    steps = [x for x in c["log"] if x.get("tool") in ("make_3d_prop", "make_3d_movement", "look_at_3d_object")][-4:]
    assert [x["ok"] for x in steps] == [False, False, False, True], steps
    job = next(j for j in ok("/api/autopilot/jobs", method="GET")["jobs"] if j["kind"] == "prop3d")
    assert job["spec"]["shapes"][0]["part"] == "lid" and job["spec"]["engine"] == "builtin" and job["description"].startswith("A small") and "3d" in job["tags"], job
    ok(f"/api/autopilot/chats/{job['chat']}/jobs/{job['id']}", {"state": "taken"})
    ok(f"/api/autopilot/chats/{job['chat']}/jobs/{job['id']}", {"state": "failed", "report": {"failed": ["no page in the test"]}})
    # accuracy scores: seen in a search, listed per item; making one is "Ask me" (Models on this Mac)
    scorer = next(k for k, v in ((s["id"], s) for s in state()["sites"]) if v.get("kind") == "scoring" and "image" in v.get("media", []))
    pic = ok("/api/images/code", {"name": "Scored zebra", "svg": '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 10 10"><rect width="10" height="10"/></svg>'})
    _ap_script(AP_LOCAL, [{"calls": [{"name": "load_tools", "args": {"groups": ["localmodels"]}}]},
                          {"calls": [{"name": "list_scorers", "args": {}}]},
                          {"calls": [{"name": "score_catalog_item", "args": {"kind": "images", "id": pic["id"], "via": scorer, "output": "CLIP score: 31.4"}}]}, {"text": "Scored."}])
    ok(f"/api/autopilot/chats/{cid}/message", {"text": "score the zebra"})
    c = _ap_wait(cid)
    if c["state"] == "waiting":
        ok(f"/api/autopilot/chats/{cid}/answer", {"approval": _ap_open(c)[0]["id"], "how": "once"})
        c = _ap_wait(cid)
    assert scorer in [x for x in c["log"] if x.get("tool") == "list_scorers"][-1]["detail"] or len(c["log"]), "scorers listed"
    assert [x for x in c["log"] if x.get("tool") == "score_catalog_item"][-1]["ok"], c["log"][-3:]
    _ap_script(AP_LOCAL, [{"calls": [{"name": "search_catalog", "args": {"query": "zebra", "kind": "images"}}]},
                          {"calls": [{"name": "accuracy_scores", "args": {"kind": "images", "id": pic["id"]}}]}, {"text": "Seen."}])
    ok(f"/api/autopilot/chats/{cid}/message", {"text": "how did the zebra score"})
    c = _ap_wait(cid)
    for tool in ("search_catalog", "accuracy_scores"):
        d = [x for x in c["log"] if x.get("tool") == tool][-1]["detail"]
        assert "31.4" in d, (tool, d[:300])
    ok(f"/api/images/{pic['id']}", method="DELETE")
    # a video without a cover is refused while the cover maker is installed (the format has `cover`); an owner's as_is passes
    nocov = {"title": "No cover", "scenes": [{"prompt": "a hill"}]}
    _ap_script(AP_LOCAL, [{"calls": [{"name": "write_video_document", "args": {"project_id": "cinematic-nature", "brief": "x"}}]}, {"text": json.dumps(nocov)}, {"text": "Drafted."}])
    ok(f"/api/autopilot/chats/{cid}/message", {"text": "write no cover"})
    c = _ap_wait(cid)
    assert "has no cover" in [x for x in c["log"] if x.get("tool") == "write_video_document"][-1]["detail"], "the draft says it has no cover"
    dr0 = [x for x in c["log"] if x.get("tool") == "write_video_document"][-1]["detail"].split("Draft ")[1].split(":")[0]
    _ap_script(AP_LOCAL, [{"calls": [{"name": "create_video", "args": {"draft_id": dr0, "project_id": "cinematic-nature"}}]}, {"text": "No."}])
    ok(f"/api/autopilot/chats/{cid}/message", {"text": "make no cover"})
    c = _ap_wait(cid)
    cv0 = [x for x in c["log"] if x.get("tool") == "create_video"][-1]
    assert not cv0["ok"] and "no cover" in cv0["detail"], cv0["detail"][:300]
    # a new Catalog picture needs a description and tags (character, place or thing first); it is saved with its source
    _ap_script(AP_LOCAL, [{"calls": [{"name": "load_tools", "args": {"groups": ["drawing"]}}]},
                          {"calls": [{"name": "draw_picture", "args": {"name": "AP bare", "svg": "<svg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 10 10'><circle cx='5' cy='5' r='4'/></svg>", "tags": ["thing"]}}]},
                          {"calls": [{"name": "draw_picture", "args": {"name": "AP bare", "svg": "<svg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 10 10'><circle cx='5' cy='5' r='4'/></svg>", "description": "A plain round dot used by the test to check details.", "tags": ["dot", "thing"]}}]},
                          {"calls": [{"name": "draw_picture", "args": {"name": "AP bare", "svg": "<svg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 10 10'><circle cx='5' cy='5' r='4'/></svg>", "description": "A plain round dot used by the test to check details.", "tags": ["thing", "dot"], "aliases": ["ball dot"]}}]}, {"text": "Done."}])
    ok(f"/api/autopilot/chats/{cid}/message", {"text": "draw a dot"})
    c = _ap_wait(cid)
    dp = [x for x in c["log"] if x.get("tool") == "draw_picture"][-3:]
    assert not dp[0]["ok"] and "description" in dp[0]["detail"] and not dp[1]["ok"] and "first tag" in dp[1]["detail"] and dp[2]["ok"], [(x["ok"], x["detail"][:100]) for x in dp]
    dot = next(m for m in c["made"] if m["kind"] == "image" and m["name"] == "AP bare")
    got = next(i for i in ok("/api/state", method="GET")["images"] if i["id"] == dot["id"])
    assert got["tags"][0] == "thing" and "dot" in got["tags"] and "plain round dot" in got["description"] and got["source"] == "Auto-pilot" and "ball dot" in got["aliases"], got
    call("DELETE", f"/api/images/{dot['id']}")
    # an action ("talk") in a cast's moves and an unknown key are dropped so the cast stays ("talk" becomes talks); a cast
    # the studio still can't take (x not a number) is asked again once, and create_video refuses it
    fixable = {**still, "scenes": [{"prompt": "a walk", "images": {"characters": ["AP walker"]}, "cast": {"characters": [{"x": 50, "name": "AP walker", "moves": ["talk"]}]}}]}
    _ap_script(AP_LOCAL, [{"calls": [{"name": "write_video_document", "args": {"project_id": "cinematic-nature", "brief": "talk"}}]}, {"text": json.dumps(fixable)}, {"text": "Drafted."}])
    ok(f"/api/autopilot/chats/{cid}/message", {"text": "write the walk talk"})
    c = _ap_wait(cid)
    w = [x for x in c["log"] if x.get("tool") == "write_video_document"][-1]["detail"]
    assert "were dropped so the casts stay" in w and "1:name" in w and "1:move talk" in w and "would have left out" not in w and "don't move or act" not in w, w[:500]
    talky = {**still, "scenes": [{"prompt": "a walk", "images": {"characters": ["AP walker"]}, "cast": {"characters": [{"x": "middle", "talks": True}]}}]}
    _ap_script(AP_LOCAL, [{"calls": [{"name": "write_video_document", "args": {"project_id": "cinematic-nature", "brief": "talk"}}]}, {"text": json.dumps(talky)}, {"text": json.dumps(talky)}, {"text": "Drafted."}])
    ok(f"/api/autopilot/chats/{cid}/message", {"text": "write the talk"})
    c = _ap_wait(cid)
    sent = json.dumps(FakeLlm.LOGS[AP_LOCAL])
    assert "would leave these out" in sent and "Movements for a cast member" in sent and "never in moves" in sent, "asked again, with the moves list"
    dr = [x for x in c["log"] if x.get("tool") == "write_video_document"][-1]["detail"].split("Draft ")[1].split(":")[0]
    _ap_script(AP_LOCAL, [{"calls": [{"name": "create_video", "args": {"draft_id": dr, "project_id": "cinematic-nature"}}]}, {"text": "Not yet."}])
    ok(f"/api/autopilot/chats/{cid}/message", {"text": "make it"})
    c = _ap_wait(cid)
    cv = [x for x in c["log"] if x.get("tool") == "create_video"][-1]
    assert not cv["ok"] and "leave out these casts" in cv["detail"], cv["detail"][:300]
    return c, cid
