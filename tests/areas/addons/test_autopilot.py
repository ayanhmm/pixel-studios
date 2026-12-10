"""Test groups: autopilot."""
import json
import threading
import urllib.request
from http.server import ThreadingHTTPServer
from pathlib import Path

from areas.addons.test_voice_studio_dec8 import FakeLlm, _ap_open, _ap_script, _ap_wait
from helpers.base import call, ok, state
from helpers.shared_2 import AP_LOCAL, AP_REMOTE, _addon
from areas.addons.autopilot_making import making_a_video
from areas.addons.autopilot_rules import rules_and_reviews
from areas.addons.autopilot_catalog import catalog_and_drafts
from areas.addons.autopilot_limits import cards_and_limits


def t_autopilot(ctx):
    """Auto-pilot (2026-12-08): providers (keys go in, never out), Test and model lists, the tool loop in all three API
    shapes, a limit moving to the next model with a note, the paid-model question, Ask me / Never permissions, caps,
    drafts → a made video, a build handed to an open page (claimed once), a denied delete, Revert, rename and delete."""
    if not _addon("agent-autopilot"):
        return
    for port in (AP_LOCAL, AP_REMOTE):
        if not getattr(FakeLlm, f"up{port}", False):
            threading.Thread(target=ThreadingHTTPServer(("127.0.0.1", port), FakeLlm).serve_forever, daemon=True).start()
            setattr(FakeLlm, f"up{port}", True)
    st0 = ok("/api/autopilot", method="GET")
    assert st0["presets"] and all(p["url"].startswith(("https://", "http://127.0.0.1")) for p in st0["presets"]), st0["presets"]
    allowed = ["reading", "guides", "pictures", "drafting", "creating", "scenes", "images", "drawing", "templates", "movements", "voices", "sounds", "film", "watermarks", "characters3d", "ideas", "reviews", "props3d", "look3d"]
    assert {g["id"]: g["default"] for g in st0["groups"]} == {**{k: "allowed" for k in allowed}, "building": "ask", "localmodels": "ask", "instructions": "ask", "deleting": "ask",
                                                             "publishing": "never", "settings": "never"}, st0["groups"]
    # (2026-12-09) each group's tools come from its own folder (user-accessible-functionalities/…): every group but settings has
    # one (settings, sign-ins and backups stay the owner's: the page says to contact the app administrator), and every tool
    # belongs to an installed group
    have = {g["id"] for g in st0["groups"] if g["installed"]}
    assert have == {g["id"] for g in st0["groups"]} - {"settings"}, have
    assert all(g["what"] for g in st0["groups"]), "every group says what it lets Auto-pilot do (its ? on the page)"
    names = [t["name"] for t in st0["tools"]]
    assert {t["group"] for t in st0["tools"] if t["name"] != "load_tools"} <= have and len(names) == len(set(names)) and len(names) >= 100, names
    assert "load_tools" in names, "a chat loads the groups it needs (2026-12-09)"
    assert all(t["description"] for t in st0["tools"]), "every tool has its ? text"
    assert st0["hidden_page"]["on"] is True, st0["hidden_page"]
    ok("/api/autopilot/settings", {"hidden_page": False})   # the tests hand page jobs over themselves: no hidden Chrome
    assert "not_yet" not in st0
    assert str(ctx["data"]) in st0["data"], "Auto-pilot keeps its files in the test's data folder"
    # bad providers are refused
    for bad in ({"name": "", "style": "openai", "url": "https://x.test/v1"}, {"name": "X", "style": "cobol", "url": "https://x.test/v1"}, {"name": "X", "style": "openai", "url": "http://x.test/v1"}):
        assert call("POST", "/api/autopilot/providers", bad)[0] == 400, bad
    # a local one (no key, never paid) and a "paid online" one in the Anthropic shape
    loc = ok("/api/autopilot/providers", {"name": "Here", "style": "openai", "url": f"http://127.0.0.1:{AP_LOCAL}/v1", "plan": "paid", "models": [{"id": "fake-small"}]})["provider"]
    assert loc["plan"] == "local", loc
    t = ok(f"/api/autopilot/providers/{loc['id']}/test", {})
    assert t["ok"] and t["preview"] == "OK", t
    assert ok(f"/api/autopilot/providers/{loc['id']}/models", {})["models"] == ["fake-small", "fake-big"]
    paid = ok("/api/autopilot/providers", {"name": "Far", "style": "anthropic", "url": f"http://127.0.0.1:{AP_REMOTE}/v1", "plan": "paid", "models": [{"id": "fake-c"}]})["provider"]
    assert paid["plan"] == "paid", paid
    assert call("POST", f"/api/autopilot/providers/{paid['id']}/test", {})[0] == 400, "no key yet: Test says to paste one"
    ok(f"/api/autopilot/providers/{paid['id']}/key", {"key": "sk-test-SECRET-123"})
    # a provider that echoes the key in its error: the key never reaches the page, the chat or the saved test
    _ap_script(AP_REMOTE, [{"status": 401, "body": {"error": {"message": "Incorrect API key provided: sk-test-SECRET-123 (Bearer sk-test-SECRET-123)"}}}])
    t = ok(f"/api/autopilot/providers/{paid['id']}/test", {})
    assert not t["ok"] and "SECRET" not in json.dumps(t) and "Incorrect API key" in t["error"] and "•••" in t["error"], t
    full = json.dumps(ok("/api/autopilot", method="GET"))
    assert "SECRET" not in full and '"has_key": true' in full, "the key is never sent back"
    keys = next(Path(ok("/api/autopilot", method="GET")["data"]).glob("keys.json"))
    assert oct(keys.stat().st_mode & 0o777) == "0o600", oct(keys.stat().st_mode)
    gem = ok("/api/autopilot/providers", {"name": "Gem", "style": "gemini", "url": f"http://127.0.0.1:{AP_LOCAL}/v1beta", "models": [{"id": "fake-gem"}]})["provider"]
    ok("/api/autopilot/settings", {"jobs": {"talking": [f"{loc['id']}/fake-small", f"{paid['id']}/fake-c"], "writing": [f"{loc['id']}/fake-small"]}})
    assert call("POST", "/api/autopilot/settings", {"permissions": {"nonsense": "allowed"}})[0] == 400
    assert call("POST", "/api/autopilot/settings", {"permissions": {"reading": "maybe"}})[0] == 400

    # 1. a tool, then an answer (OpenAI shape): the tool's result goes back to the model
    _ap_script(AP_LOCAL, [{"calls": [{"name": "studio_overview", "args": {}}]}, {"text": "Three projects."}])
    c = _ap_wait(ok("/api/autopilot/chats", {"text": "What's in my studio?"})["id"])
    c_first = c["id"]   # (its tool calls were made by an OpenAI-shape model)
    cid = c["id"]
    log = FakeLlm.LOGS[AP_LOCAL]
    assert c["state"] == "done" and len(log) == 2 and log[1]["body"]["messages"][-1]["role"] == "tool", (c, len(log))
    assert any(x["kind"] == "step" and x["tool"] == "studio_overview" and x["ok"] for x in c["log"]) and c["log"][-1]["text"] == "Three projects."
    assert "authorization" not in log[0]["headers"] or "SECRET" not in log[0]["headers"]["authorization"], "the paid key never goes to another provider"
    assert "- building" in json.dumps(log[0]["body"]) and any(t["function"]["name"] == "load_tools" for t in log[0]["body"]["tools"]), "Ask me groups can be loaded (More tools)"
    since = c["log_n"]
    assert ok(f"/api/autopilot/chats/{cid}?since={since}", method="GET")["log"] == [], "since: only newer entries"

    # 2. a limit on the local one: it rests, the next is paid → asked first; allowed once → answered with the key
    # (a rest longer than the router's short wait, 11 min, so "paid: Never" below stops instead of waiting)
    _ap_script(AP_LOCAL, [{"status": 429, "headers": {"retry-after": "900"}}])
    _ap_script(AP_REMOTE, [{"text": "From far away."}])
    ok(f"/api/autopilot/chats/{cid}/message", {"text": "hello"})
    c = _ap_wait(cid)
    assert c["state"] == "waiting" and _ap_open(c)[0]["kind"] == "paid", c
    ok(f"/api/autopilot/chats/{cid}/answer", {"approval": _ap_open(c)[0]["id"], "how": "once"})
    c = _ap_wait(cid)
    far = FakeLlm.LOGS[AP_REMOTE]
    assert c["log"][-1]["text"] == "From far away." and far[0]["headers"]["x-api-key"] == "sk-test-SECRET-123" and far[0]["path"].endswith("/messages"), (c["log"][-3:], far)
    out = next(o for o in ok("/api/autopilot/usage", method="GET")["outlook"] if o["pm"] == f"{loc['id']}/fake-small")
    assert out.get("resting_until"), out
    # paid: Never → no paid model, the chat stops saying so
    ok("/api/autopilot/settings", {"paid": "never"})
    ok(f"/api/autopilot/chats/{cid}/message", {"text": "again"})
    c = _ap_wait(cid)
    assert c["state"] in ("failed", "stopped") and not FakeLlm.LOGS[AP_REMOTE][1:], c["log"][-2:]
    ok("/api/autopilot/settings", {"paid": "ask"})
    # several keys per provider: added, counted (never shown), one removed by its number; the router uses them in turn
    kb = f"/api/autopilot/providers/{paid['id']}/key"
    r = ok(kb, {"key": "sk-test-SECOND-456", "add": True}); assert r["key_count"] == 2, r
    assert ok(kb, {"key": "sk-test-SECOND-456", "add": True})["key_count"] == 2, "the same key twice is one"
    st = ok("/api/autopilot", method="GET"); pv = next(x for x in st["providers"] if x["id"] == paid["id"])
    assert pv["key_count"] == 2 and "SECOND" not in json.dumps(st), "keys are counted, never sent"
    _ap_script(AP_REMOTE, [{"status": 429, "headers": {"retry-after": "900"}}, {"text": "From the second key."}])
    t = ok(f"/api/autopilot/providers/{paid['id']}/test", {})
    assert t["ok"] and FakeLlm.LOGS[AP_REMOTE][1]["headers"]["x-api-key"] == "sk-test-SECOND-456", "a limited key hands over to the next"
    assert ok(kb, {"remove": 1})["key_count"] == 1
    # order by recent success: a setting; learned "can't use tools" rests a model for jobs that need tools
    assert ok("/api/autopilot/settings", {"auto_rank": True})["settings"]["auto_rank"] is True
    ok("/api/autopilot/settings", {"auto_rank": False})

    # 3. Gemini shape on a fresh chat (the local one still rests: its own job list)
    ok("/api/autopilot/settings", {"jobs": {"talking": [f"{gem['id']}/fake-gem"], "writing": [f"{gem['id']}/fake-gem"]}})
    _ap_script(AP_LOCAL, [{"calls": [{"name": "search_catalog", "args": {"query": "cat"}}]}, {"text": "No cats."}])
    c = _ap_wait(ok("/api/autopilot/chats", {"text": "Any cats?"})["id"])
    g = FakeLlm.LOGS[AP_LOCAL]
    assert c["log"][-1]["text"] == "No cats." and ":generateContent" in g[0]["path"] and any("functionResponse" in p for m in g[1]["body"]["contents"] for p in m["parts"]), g[-1]["body"]["contents"][-1]
    # (2026-12-09, found testing Google AI Studio) a chat moving to a Gemini model sends the earlier model's calls with the
    # placeholder thought signature Google documents (else: "Function call is missing a thought_signature")
    _ap_script(AP_LOCAL, [{"text": "Still here."}])
    ok(f"/api/autopilot/chats/{c_first}/message", {"text": "and now?"})
    _ap_wait(c_first)
    calls = [p for m in FakeLlm.LOGS[AP_LOCAL][0]["body"]["contents"] for p in m["parts"] if "functionCall" in p]
    assert calls and calls[0].get("thoughtSignature") == "skip_thought_signature_validator", calls[:2]

    c, cid, cv, rv2, sent, steps, w = making_a_video(c, cid, g, r)
    c, cid, dr, gem, got, loc2, sent, still, w = rules_and_reviews(bad, c, cid, gem, rv2, sent, w)
    c, cid = catalog_and_drafts(c, cid, cv, dr, got, sent, steps, still, w)
    cards_and_limits(c, cid, gem, keys, loc, loc2, paid)
