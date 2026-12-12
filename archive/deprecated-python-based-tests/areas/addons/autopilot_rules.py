"""Part of the autopilot test group (test_autopilot.py runs it): caps, rules, saved prompts, drafts that are written again, reviews."""
import json
import threading
import urllib.request
from http.server import ThreadingHTTPServer
from pathlib import Path
from areas.addons.test_voice_studio_dec8 import FakeLlm, _ap_open, _ap_script, _ap_wait
from helpers.base import call, ok, state
from helpers.shared_2 import AP_LOCAL, AP_REMOTE, _addon


def rules_and_reviews(bad, c, cid, gem, rv2, sent, w):
    # 5. caps: a chat over its token cap stops
    ok("/api/autopilot/settings", {"caps": {"chat_tokens": 50, "day_tokens": 0, "chat_money": 0, "day_money": 0}})
    _ap_script(AP_LOCAL, [{"text": "one"}, {"text": "two"}])
    c = _ap_wait(ok("/api/autopilot/chats", {"text": "first"})["id"])
    ok(f"/api/autopilot/chats/{c['id']}/message", {"text": "second"})
    c = _ap_wait(c["id"])
    assert c["state"] in ("stopped", "failed") and "cap" in json.dumps(c["log"][-2:]).lower(), c["log"][-2:]
    ok("/api/autopilot/settings", {"caps": {"chat_tokens": 0, "day_tokens": 0, "chat_money": 0, "day_money": 0}})

    # 5b. (2026-12-09) rules for every chat, saved prompts, a bad answer moving on, changed values and a reason on a
    # card, a money cap leaving paid models out, the paid card's cost
    ok("/api/autopilot/settings", {"rules": "Videos are 30 seconds. RULE-MARK."})
    assert ok("/api/autopilot", method="GET")["rules"].startswith("Videos are 30 seconds")
    for bad in ([{"name": "Bad Name", "text": "x"}], [{"name": "a", "text": ""}], [{"name": "a", "text": "x"}, {"name": "a", "text": "y"}]):
        assert call("POST", "/api/autopilot/settings", {"prompts": bad})[0] == 400, bad
    assert ok("/api/autopilot/settings", {"prompts": [{"name": "Short", "text": "A video about {topic}."}]})["settings"]["prompts"] == [{"name": "short", "text": "A video about {topic}."}]
    loc2 = ok("/api/autopilot/providers", {"name": "Here2", "style": "openai", "url": f"http://127.0.0.1:{AP_LOCAL}/v1", "models": [{"id": "fake-big"}]})["provider"]
    ok("/api/autopilot/settings", {"jobs": {"talking": [f"{loc2['id']}/fake-big", f"{gem['id']}/fake-gem"], "writing": [f"{loc2['id']}/fake-big", f"{gem['id']}/fake-gem"]}})
    _ap_script(AP_LOCAL, [{"text": ""}, {"text": "Fallback worked."}])
    c = _ap_wait(ok("/api/autopilot/chats", {"text": "hi"})["id"])
    cid = c["id"]
    assert "RULE-MARK" in json.dumps(FakeLlm.LOGS[AP_LOCAL][0]["body"]), "the rules reach the model"
    assert c["log"][-1]["text"] == "Fallback worked." and any(x["kind"] == "switch" and "empty answer" in x["text"] for x in c["log"]), c["log"][-3:]
    # the writing model gives no JSON: the next one writes it
    _ap_script(AP_LOCAL, [{"calls": [{"name": "write_video_document", "args": {"project_id": "cinematic-nature", "brief": "sea"}}]}, {"text": "not a document"},
                          {"text": json.dumps({"title": "Sea", "scenes": [{"prompt": "waves"}]})}, {"text": "Drafted."}])
    ok(f"/api/autopilot/chats/{cid}/message", {"text": "write one"})
    c = _ap_wait(cid)
    assert len(c["drafts"]) == 1 and any(x["kind"] == "switch" and "JSON document" in x["text"] for x in c["log"]), c["log"][-4:]
    # (2026-12-09, the owner) a draft using an emoji-like "(bold)" icon is written again without it; a made-up voice model
    # ("lm-goonj") becomes the real voice model it names
    icon = ok("/api/images/code", {"name": "AP scale (bold)", "svg": '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 10 10"><circle cx="5" cy="5" r="4"/></svg>', "tags": "thing, bold"})
    vms = [m for m in ok("/api/state", method="GET").get("local_models", []) if m.get("role") == "voice"]
    with_icon = {"title": "Scales", "voices": [{"name": "N", "model": "lm-" + (vms[0]["name"].split()[0].lower() if vms else "x"), "default": True}],
                 "scenes": [{"prompt": "balance", "images": {"things": ["AP scale (bold)"]}}]}
    _ap_script(AP_LOCAL, [{"calls": [{"name": "write_video_document", "args": {"project_id": "cinematic-nature", "brief": "balance"}}]},
                          {"text": json.dumps(with_icon)}, {"text": json.dumps({**with_icon, "scenes": [{"prompt": "balance, two hands weighing"}]})}, {"text": "Drafted."}])
    ok(f"/api/autopilot/chats/{cid}/message", {"text": "write the balance one"})
    c = _ap_wait(cid)
    w = [x for x in c["log"] if x.get("tool") == "write_video_document"][-1]
    sent = json.dumps(FakeLlm.LOGS[AP_LOCAL])
    assert "emoji-like icons the owner doesn't want: AP scale (bold)" in sent and "[icon]" not in w["detail"] and "still uses emoji-like" not in w["detail"], w["detail"][:400]
    assert "No emoji-like pictures" in sent and "icon = emoji-like" in sent, "the writer is told, and the list marks them"
    if vms:
        assert "Voice models corrected to real ones" in w["detail"] and vms[0]["id"] in w["detail"], w["detail"][:400]
    ok(f"/api/images/{icon['id']}", method="DELETE")
    # (2026-12-09) a draft whose characters don't move isn't made into a video unless the owner asked for it (as_is)
    still = {"title": "Still", "images": [{"name": "AP walker", "kind": "character", "notes": "a walker"}], "scenes": [{"prompt": "a walk", "images": {"characters": ["AP walker"]}}]}
    _ap_script(AP_LOCAL, [{"calls": [{"name": "write_video_document", "args": {"project_id": "cinematic-nature", "brief": "walk"}}]}, {"text": json.dumps(still)}, {"text": json.dumps(still)}, {"text": "Drafted."}])
    ok(f"/api/autopilot/chats/{cid}/message", {"text": "write the walk"})
    c = _ap_wait(cid)
    w = [x for x in c["log"] if x.get("tool") == "write_video_document"][-1]["detail"]
    assert "don't move or act" in w, w[:300]
    dr = w.split("Draft ")[1].split(":")[0]
    _ap_script(AP_LOCAL, [{"calls": [{"name": "create_video", "args": {"draft_id": dr, "project_id": "cinematic-nature"}}]},
                          {"calls": [{"name": "create_video", "args": {"draft_id": dr, "project_id": "cinematic-nature", "as_is": True}}]}, {"text": "Made."}])
    ok(f"/api/autopilot/chats/{cid}/message", {"text": "make it"})
    c = _ap_wait(cid)
    ap = _ap_open(c)   # as_is is the owner's to give: it asks even though creating is allowed
    assert ap and ap[0]["tool"] == "create_video" and ap[0]["args"].get("as_is") is True, ap
    ok(f"/api/autopilot/chats/{cid}/answer", {"approval": ap[0]["id"], "how": "once"})
    c = _ap_wait(cid)
    made = [x for x in c["log"] if x.get("tool") == "create_video" and "ok" in x][-2:]
    assert not made[0]["ok"] and "Not made yet" in made[0]["detail"] and made[1]["ok"], [(x["ok"], x["detail"][:160]) for x in made]
    ok(f"/api/reels/{made[1]['detail'].split('Made video ')[1].split(' ')[0]}", method="DELETE")
    # reviews: the agent lists the open ones, fixes, picks with a note; it never resolves; the owner's new comment opens it again
    rrv = ok("/api/reels", {"project_id": "cinematic-nature", "title": "AP reviewed", "prompts": ["a hill"]})
    rv1 = ok(f"/api/reels/{rrv['id']}/reviews", {"text": "Hand floats", "clip": rrv["clips"][0]["id"], "at": 4})["review"]
    rv2 = ok(f"/api/reels/{rrv['id']}/reviews", {"text": "Already done"})["review"]
    ok(f"/api/reels/{rrv['id']}/reviews/{rv2['id']}", {"resolved": True})
    _ap_script(AP_LOCAL, [{"calls": [{"name": "load_tools", "args": {"groups": ["reviews"]}}]},
                          {"calls": [{"name": "list_reviews", "args": {"video_id": rrv["id"]}}]},
                          {"calls": [{"name": "pick_review", "args": {"video_id": rrv["id"], "review_id": rv1["id"], "note": "Moved the hand."}}]}, {"text": "Fixed."}])
    ok(f"/api/autopilot/chats/{cid}/message", {"text": "fix the reviews"})
    c = _ap_wait(cid)
    lr = [x for x in c["log"] if x.get("tool") == "list_reviews"][-1]["detail"]
    assert "Hand floats" in lr and "Already done" not in lr, lr[:300]
    got = ok(f"/api/reels/{rrv['id']}/reviews", method="GET")["reviews"]
    one = next(x for x in got if x["id"] == rv1["id"])
    assert one["status"] == "picked" and not one["resolved"] and one["comments"][0]["by"] == "agent" and one["comments"][0]["text"] == "Moved the hand.", one
    assert next(x for x in got if x["id"] == rv2["id"])["status"] == "resolved"
    ok(f"/api/reels/{rrv['id']}", method="DELETE")
    return c, cid, dr, gem, got, loc2, sent, still, w
