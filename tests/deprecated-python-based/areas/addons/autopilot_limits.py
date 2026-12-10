"""Part of the autopilot test group (test_autopilot.py runs it): approval cards, money caps, rate limits, pinned chats, removing a provider."""
import json
import threading
import urllib.request
from http.server import ThreadingHTTPServer
from pathlib import Path
from areas.addons.test_voice_studio_dec8 import FakeLlm, _ap_open, _ap_script, _ap_wait
from helpers.base import call, ok, state
from helpers.shared_2 import AP_LOCAL, AP_REMOTE, _addon


def cards_and_limits(c, cid, gem, keys, loc, loc2, paid):
    # an Ask me card: run with the owner's values; then a deny with a reason
    _ap_script(AP_LOCAL, [{"calls": [{"name": "build_video", "args": {"video_id": "rl-aaaaaa"}}]}, {"text": "ok"}])
    ok(f"/api/autopilot/chats/{cid}/message", {"text": "build"})
    c = _ap_wait(cid)
    a = _ap_open(c)[0]
    assert a["args"] == {"video_id": "rl-aaaaaa"}, a
    assert call("POST", f"/api/autopilot/chats/{cid}/answer", {"approval": a["id"], "how": "once", "args": "nope"})[0] == 400, "changed values must be an object"
    ok(f"/api/autopilot/chats/{cid}/answer", {"approval": a["id"], "how": "once", "args": {"video_id": "rl-bbbbbb"}})
    c = _ap_wait(cid)
    a = next(x for x in c["approvals"] if x["id"] == a["id"])
    told = json.dumps(FakeLlm.LOGS[AP_LOCAL][-1]["body"]["messages"][-1])
    assert a["edited"] and a["args"] == {"video_id": "rl-bbbbbb"} and "changed your input" in told and "rl-bbbbbb" in told, (a, told)
    _ap_script(AP_LOCAL, [{"calls": [{"name": "build_video", "args": {"video_id": "rl-aaaaaa"}}]}, {"text": "ok"}])
    ok(f"/api/autopilot/chats/{cid}/message", {"text": "build again"})
    c = _ap_wait(cid)
    ok(f"/api/autopilot/chats/{cid}/answer", {"approval": _ap_open(c)[0]["id"], "how": "deny", "reason": "Not today, REASON-MARK"})
    c = _ap_wait(cid)
    assert "REASON-MARK" in json.dumps(FakeLlm.LOGS[AP_LOCAL][-1]["body"]["messages"][-1]) and "REASON-MARK" in c["log"][-2]["text"] + c["log"][-3]["text"], c["log"][-3:]
    # a money cap: the paid model is left out, a free one goes on
    far2 = ok("/api/autopilot/providers", {"name": "Far2", "style": "anthropic", "url": f"http://127.0.0.1:{AP_REMOTE}/v1", "plan": "paid", "models": [{"id": "fake-p", "price_in": 3, "price_out": 15}]})["provider"]
    ok(f"/api/autopilot/providers/{far2['id']}/key", {"key": "sk-test-OTHER-456"})
    ok("/api/autopilot/settings", {"paid": "allowed", "caps": {"chat_tokens": 0, "day_tokens": 0, "chat_money": 0.0001, "day_money": 0},
                                   "jobs": {"talking": [f"{far2['id']}/fake-p", f"{gem['id']}/fake-gem"]}})
    _ap_script(AP_REMOTE, [{"text": "paid answer"}, {"text": "should not be asked"}])
    _ap_script(AP_LOCAL, [{"text": "free answer"}])
    c = _ap_wait(ok("/api/autopilot/chats", {"text": "one"})["id"])
    assert c["log"][-1]["text"] == "paid answer" and c["usage"]["cost"] > 0.0001, c["usage"]
    ok(f"/api/autopilot/chats/{c['id']}/message", {"text": "two"})
    c = _ap_wait(c["id"])
    assert c["log"][-1]["text"] == "free answer" and len(FakeLlm.LOGS[AP_REMOTE]) == 1 and any("spending cap" in x["text"] and "free models" in x["text"] for x in c["log"]), c["log"][-3:]
    # the paid card says what an answer may cost
    ok("/api/autopilot/settings", {"paid": "ask", "caps": {"chat_tokens": 0, "day_tokens": 0, "chat_money": 0, "day_money": 0},
                                   "jobs": {"talking": [f"{loc2['id']}/fake-big", f"{far2['id']}/fake-p"]}})
    _ap_script(AP_LOCAL, [{"status": 429, "headers": {"retry-after": "1"}}])
    c = _ap_wait(ok("/api/autopilot/chats", {"text": "three"})["id"])
    card = _ap_open(c)[0]
    assert card["kind"] == "paid" and card["cost"].startswith("This answer: about $") and "longest reply" in card["cost"], card
    ok(f"/api/autopilot/chats/{c['id']}/answer", {"approval": card["id"], "how": "deny"})
    _ap_wait(c["id"])
    # (2026-12-09, found testing on FreeLLMAPI) every model only briefly limited ("free again in 1 s"): it waits that long
    # and asks again instead of failing the chat; the rest is what the provider said, not two minutes
    ok("/api/autopilot/settings", {"jobs": {"talking": [f"{loc2['id']}/fake-big"]}})
    _ap_script(AP_LOCAL, [{"status": 429, "headers": {"retry-after": "1"}}, {"text": "After a short wait."}])
    c = _ap_wait(ok("/api/autopilot/chats", {"text": "four"})["id"])
    assert c["log"][-1]["text"] == "After a short wait." and any("busy for a moment" in x.get("text", "") for x in c["log"]), c["log"][-4:]
    ok("/api/autopilot/settings", {"jobs": {"talking": [f"{loc2['id']}/fake-big", f"{far2['id']}/fake-p"]}})
    ok("/api/autopilot/settings", {"rules": "", "prompts": []})
    assert ok("/api/autopilot", method="GET")["rules"] == ""
    # (2026-12-09) pinned chats can't be deleted; a search looks in names and in what was said
    ok(f"/api/autopilot/chats/{cid}/pin", {"pinned": True})
    assert next(x for x in ok("/api/autopilot/chats", method="GET")["chats"] if x["id"] == cid)["pinned"] and ok(f"/api/autopilot/chats/{cid}", method="GET")["pinned"]
    assert call("DELETE", f"/api/autopilot/chats/{cid}")[0] in (400, 409), "a pinned chat can't be deleted"
    ok(f"/api/autopilot/chats/{cid}/pin", {"pinned": False})
    found = ok("/api/autopilot/chats?q=" + urllib.parse.quote("WORKED fallback"), method="GET")["chats"]
    assert [x["id"] for x in found] == [cid] and "Fallback worked" in found[0]["hit"], found
    assert ok("/api/autopilot/chats?q=zzz-nothing-here", method="GET")["chats"] == []
    for p in (loc2, far2):
        ok(f"/api/autopilot/providers/{p['id']}", method="DELETE")

    # 6. rename, delete; a provider removed takes its key with it
    ok(f"/api/autopilot/chats/{cid}/rename", {"title": "Sunrise"})
    assert next(x for x in ok("/api/autopilot", method="GET")["chats"] if x["id"] == cid)["title"] == "Sunrise"
    ok(f"/api/autopilot/chats/{cid}", method="DELETE")
    assert call("GET", f"/api/autopilot/chats/{cid}")[0] == 404
    ok(f"/api/autopilot/providers/{paid['id']}", method="DELETE")
    assert "SECRET" not in keys.read_text()
    for p in (loc, gem):
        ok(f"/api/autopilot/providers/{p['id']}", method="DELETE")
