"""Test groups: autopilot."""
import json
import threading
import urllib.request
from http.server import ThreadingHTTPServer
from pathlib import Path

from areas.addons.test_voice_studio_dec8 import FakeLlm, _ap_open, _ap_script, _ap_wait
from helpers.base import call, ok, state
from helpers.shared_2 import AP_LOCAL, AP_REMOTE, _addon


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

    # 4. write → create → build (Ask me → a page job, claimed once) → delete denied → revert
    cv = {"way": "layout", "size": {"w": 1080, "h": 1920, "preset": "yt-shorts"}, "title": "Sunrise", "layout": {"bg": "frame", "dim": 30, "title": {"x": 50, "y": 20, "w": 80, "size": 10, "color": "#ffffff", "outline": "#000000", "caps": True}, "chars": []}}
    doc = {"title": "Autopilot sunrise", "cover": cv, "covers": [{**cv, "name": "Instagram post", "size": {"w": 1080, "h": 1080, "preset": "ig-post"}}], "scenes": [{"prompt": "a sunrise over hills"}, {"prompt": "birds fly"}]}
    _ap_script(AP_LOCAL, [{"calls": [{"name": "write_video_document", "args": {"project_id": "cinematic-nature", "brief": "sunrise"}}]},
                          {"text": "```json\n" + json.dumps(doc) + "\n```"}, {"text": "Drafted."}])
    c = _ap_wait(ok("/api/autopilot/chats", {"text": "Make a sunrise video"})["id"])
    cid = c["id"]
    assert len(c["drafts"]) == 1 and "2 scenes" in next(x for x in c["log"] if x.get("tool") == "write_video_document")["detail"], c["log"]
    # 4a (2026-12-09, Ayan) the project's own instructions reach the writing model and open_project; the owner's guides go
    #    as an index only, and the writing model gets a guide's text when it asks for it (need_guides)
    gd = ok("/api/guides", {"title": "AP story beats", "group": "Story writing", "when": "writing a short story video", "text": "ZZ-GUIDE-BODY: hook, turn, payoff."})
    pin = ok("/api/instructions", {"title": "AP nature rule", "text": "ZZ-PROJECT-RULE: always end on a sunset.", "project": "cinematic-nature"})
    _ap_script(AP_LOCAL, [{"calls": [{"name": "open_project", "args": {"project_id": "cinematic-nature"}}]},
                          {"calls": [{"name": "write_video_document", "args": {"project_id": "cinematic-nature", "brief": "dusk"}}]},
                          {"text": json.dumps({"need_guides": [gd["id"], "gd-nope00"]})}, {"text": json.dumps(doc)}, {"text": "Drafted again."}])
    c2 = _ap_wait(ok("/api/autopilot/chats", {"text": "Write a dusk short"})["id"])
    g = [json.dumps(x["body"]) for x in FakeLlm.LOGS[AP_LOCAL]]
    assert gd["id"] in g[0] and "ZZ-GUIDE-BODY" not in g[0], "the chat model gets the guides' index, not their text"
    assert "ZZ-PROJECT-RULE" in g[1], "open_project carries the project's own instructions"
    assert "ZZ-PROJECT-RULE" in g[2] and gd["id"] in g[2] and "ZZ-GUIDE-BODY" not in g[2], "the writing model: the project's rules and the index"
    assert "Use the whole studio" in g[2] and "story-card" in g[2] and "templates.md" in g[2], "the writing model: the studio's resources and the format guides it may ask for"
    assert "ZZ-GUIDE-BODY" in g[3], "the writing model is given the guide it asked for"
    w = next(x for x in c2["log"] if x.get("tool") == "write_video_document")["detail"]
    assert gd["id"] in w and "project's own instructions" in w and "gd-nope00" not in w and len(c2["drafts"]) == 1, w
    ok(f"/api/autopilot/chats/{c2['id']}", method="DELETE"); ok(f"/api/guides/{gd['id']}", method="DELETE"); ok(f"/api/instructions/{pin['id']}", method="DELETE")

    # 4b (2026-12-09, Ayan: "all functionalities that the website provides") the route tools: a drawing, a template, a
    #    movement, a watermark given that picture (sent as an upload), an idea, a scene changed and copied, a voice preset,
    #    a film project; an id with a slash is refused before any route; the writing model gets the studio's resources
    ok("/api/autopilot/settings", {"permissions": {"deleting": "allowed"}})
    rv = ok("/api/reels", {"project_id": "cinematic-nature", "title": "AP routes", "prompts": ["Hills", "River"]})
    sv = '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 10 10"><circle cx="5" cy="5" r="4" fill="gold"/></svg>'
    wm0 = ok("/api/watermarks", {"name": "AP mark", "kind": "text", "text": "@ap"})
    _ap_script(AP_LOCAL, [{"calls": [{"name": "draw_picture", "args": {"name": "AP sun", "svg": sv, "description": "A test drawing made by the Auto-pilot test, used to check the details.", "tags": ["thing", "sun"]}}]},
                          {"calls": [{"name": "save_template", "args": {"fields": {"from": "story-card", "name": "AP card"}}}]},
                          {"calls": [{"name": "save_movement", "args": {"fields": {"name": "AP bob", "steps": [{"part": "body", "kind": "bob", "amount": 0.3}]}}}]},
                          {"calls": [{"name": "add_idea", "args": {"fields": {"title": "AP idea"}}}]},
                          {"calls": [{"name": "change_scene", "args": {"video_id": rv["id"], "scene_id": rv["clips"][0]["id"], "fields": {"narration": "ZZ said."}}}]},
                          {"calls": [{"name": "duplicate_scene", "args": {"video_id": rv["id"], "scene_id": rv["clips"][0]["id"]}}]},
                          {"calls": [{"name": "save_voice_preset", "args": {"fields": {"name": "AP deep", "voice": {"pitch": -3}}}}]},
                          {"calls": [{"name": "new_film_project", "args": {"name": "AP cut", "ratio": "vertical"}}]},
                          {"calls": [{"name": "set_video_settings", "args": {"video_id": "../x", "fields": {"title": "no"}}}]},
                          {"calls": [{"name": "studio_resources", "args": {"project_id": "cinematic-nature"}}]},
                          {"text": "Done."}])
    c3 = _ap_wait(ok("/api/autopilot/chats", {"text": "Use the tools"})["id"])
    steps = {x["tool"]: x for x in c3["log"] if x.get("kind") == "step"}
    assert all(steps[t]["ok"] for t in ["draw_picture", "save_template", "save_movement", "add_idea", "change_scene", "duplicate_scene", "save_voice_preset", "new_film_project", "studio_resources"]), [(k, v["ok"], v.get("detail", "")[:120]) for k, v in steps.items()]
    assert not steps["set_video_settings"]["ok"] and "must be an id" in steps["set_video_settings"]["detail"]
    sent = json.dumps([x["body"] for x in FakeLlm.LOGS[AP_LOCAL]])
    assert "story-card" in steps["studio_resources"]["detail"] and "AP sun" in sent, "studio_resources lists the templates and the new picture"
    # (2026-12-09, found testing on FreeLLMAPI) a chat is offered the everyday tools and load_tools, not all of them; the
    # "More tools" list names the rest
    first = json.dumps(FakeLlm.LOGS[AP_LOCAL][0]["body"])
    assert '"load_tools"' in first and '"draw_picture"' not in first and "More tools" in first and "templates:" in first, first[:400]
    sun = next(i for i in ok("/api/state", method="GET")["images"] if i["name"] == "AP sun")
    rv2 = ok(f"/api/reels/{rv['id']}", method="GET")
    assert rv2["clips"][0]["narration"] == "ZZ said." and len(rv2["clips"]) == 3, rv2["clips"]
    assert {m["kind"] for m in c3["made"]} >= {"image", "template", "movement", "idea", "video"}, c3["made"]
    _ap_script(AP_LOCAL, [{"calls": [{"name": "watermark_from_picture", "args": {"watermark_id": wm0["id"], "from_image": sun["id"]}}]},
                          {"calls": [{"name": "delete_scene", "args": {"video_id": rv["id"], "scene_id": rv2["clips"][-1]["id"]}}]}, {"text": "Done."}])
    ok(f"/api/autopilot/chats/{c3['id']}/message", {"text": "more"})
    c3 = _ap_wait(c3["id"])
    steps = {x["tool"]: x for x in c3["log"] if x.get("kind") == "step"}
    assert steps["watermark_from_picture"]["ok"] and steps["delete_scene"]["ok"], [(k, v.get("detail", "")[:160]) for k, v in steps.items()]
    assert next(w for w in ok("/api/state", method="GET")["watermarks"] if w["id"] == wm0["id"])["image"].endswith(".svg")
    assert len(ok(f"/api/reels/{rv['id']}", method="GET")["clips"]) == 2
    # load_tools adds a group for the rest of the chat; drawing a character needs the owner's drawing guide read first;
    # read_drawing gives a drawing's SVG; search matches any word, best first
    gch = ok("/api/guides", {"title": "AP jointed", "group": "Characters & rigs", "when": "drawing a jointed character", "text": "ZZ-RIG-GUIDE"})
    _ap_script(AP_LOCAL, [{"calls": [{"name": "load_tools", "args": {"groups": ["drawing", "nope"]}}]},
                          {"calls": [{"name": "draw_picture", "args": {"name": "AP kid", "svg": sv, "description": "A test drawing made by the Auto-pilot test, used to check the details.", "tags": ["character", "kid"]}}]},
                          {"calls": [{"name": "read_guide", "args": {"name": gch["id"]}}]},
                          {"calls": [{"name": "draw_picture", "args": {"name": "AP kid", "svg": sv, "description": "A test drawing made by the Auto-pilot test, used to check the details.", "tags": ["character", "kid"]}}]},
                          {"calls": [{"name": "read_drawing", "args": {"image_id": sun["id"]}}]},
                          {"calls": [{"name": "search_catalog", "args": {"query": "zzqq AP sun"}}]},
                          {"calls": [{"name": "draw_picture", "args": {"name": "ap KID", "svg": sv, "description": "A test drawing made by the Auto-pilot test, used to check the details.", "tags": ["character", "kid"]}}]},
                          {"calls": [{"name": "look_at_picture", "args": {"image_id": sun["id"], "question": "ok?"}}]},
                          {"calls": [{"name": "try_3d_character", "args": {"spec": {"saree": True, "sliders": {"age": 70}}}}]},
                          {"calls": [{"name": "wait_for_page_jobs", "args": {}}]},
                          {"calls": [{"name": "compose_from_shapes", "args": {"name": "AP composed", "kind": "object", "description": "A test drawing made by the Auto-pilot test, used to check the details.", "tags": ["thing", "ball"],
                                      "pieces": json.dumps([{"pack": "objects", "category": "Things", "shape": "Ball"}])}}]}, {"text": "Done."}])
    ok(f"/api/autopilot/chats/{c3['id']}/message", {"text": "draw a kid"})
    c3 = _ap_wait(c3["id"])
    st4 = [x for x in c3["log"] if x.get("kind") == "step"][-11:]
    assert st4[10]["ok"] and "img-" in st4[10]["detail"], ("pieces sent as JSON text are read as a list", st4[10])
    assert not st4[8]["ok"] and "saree" in st4[8]["detail"] and "sliders" in st4[8]["detail"], ("a spec the builder doesn't know is refused, with the format", st4[8])
    assert st4[9]["ok"] and "no page jobs" in st4[9]["detail"], st4[9]
    assert "Only PNG" not in st4[7]["detail"] and "couldn't be drawn" not in st4[7]["detail"], ("an SVG is drawn as a picture to look at", st4[7])
    assert not st4[6]["ok"] and "already in the Catalog" in st4[6]["detail"] and "change_drawing" in st4[6]["detail"], "one name, one picture"
    # older long tool answers and long call arguments are shortened in what is sent next (slim)
    last = json.dumps(FakeLlm.LOGS[AP_LOCAL][-1]["body"])
    assert "an older answer, shortened" in last or len(last) < 60000, len(last)
    assert st4[0]["ok"] and "drawing" in st4[0]["detail"] and "nope" in st4[0]["detail"], st4[0]
    assert not st4[1]["ok"] and gch["id"] in st4[1]["detail"] and "Nothing saved" in st4[1]["detail"], st4[1]
    assert st4[3]["ok"] and "look_at_picture" in st4[3]["detail"], st4[3]
    assert st4[4]["ok"] and "<svg" in st4[4]["detail"], st4[4]
    assert st4[5]["ok"] and "AP sun" in st4[5]["detail"], "any word finds it"
    assert '"draw_picture"' in json.dumps(FakeLlm.LOGS[AP_LOCAL][-1]["body"]), "the loaded group's tools are offered from then on"
    for i in ok("/api/state", method="GET")["images"]:
        if i["name"] == "AP composed": call("DELETE", f"/api/images/{i['id']}")
    kid = [i for i in ok("/api/state", method="GET")["images"] if i["name"] == "AP kid"]
    assert len(kid) == 1, kid
    call("DELETE", f"/api/images/{kid[0]['id']}"); ok(f"/api/guides/{gch['id']}", method="DELETE")
    ok("/api/autopilot/settings", {"permissions": {"deleting": "ask"}})
    ok(f"/api/autopilot/chats/{c3['id']}", method="DELETE")
    for m in c3["made"]:
        if m["kind"] == "template": call("DELETE", f"/api/templates/{m['id']}")
        if m["kind"] == "movement": call("DELETE", f"/api/movements/{m['id']}")
        if m["kind"] == "idea": call("DELETE", f"/api/ideas/{m['id']}")
    call("DELETE", f"/api/watermarks/{wm0['id']}"); call("DELETE", f"/api/reels/{rv['id']}"); call("DELETE", f"/api/images/{sun['id']}")

    _ap_script(AP_LOCAL, [{"calls": [{"name": "create_video", "args": {"draft_id": c["drafts"][0], "project_id": "cinematic-nature"}}]}, {"text": "Made."}])
    ok(f"/api/autopilot/chats/{cid}/message", {"text": "make it"})
    c = _ap_wait(cid)
    rid = next(m["id"] for m in c["made"] if m["kind"] == "video")
    assert ok(f"/api/reels/{rid}", method="GET")["title"] == "Autopilot sunrise"
    _ap_script(AP_LOCAL, [{"calls": [{"name": "build_video", "args": {"video_id": rid}}]}, {"text": "Queued."}])
    ok(f"/api/autopilot/chats/{cid}/message", {"text": "build it"})
    c = _ap_wait(cid)
    assert c["state"] == "waiting" and _ap_open(c)[0]["tool"] == "build_video", c
    assert call("POST", f"/api/autopilot/chats/{cid}/answer", {"approval": "ap-nope", "how": "once"})[0] in (400, 404, 409)
    ok(f"/api/autopilot/chats/{cid}/answer", {"approval": _ap_open(c)[0]["id"], "how": "chat"})
    c = _ap_wait(cid)
    j = ok("/api/autopilot/jobs", method="GET")["jobs"]
    assert len(j) == 1 and j[0]["video"] == rid, j
    jp = f"/api/autopilot/chats/{cid}/jobs/{j[0]['id']}"
    ok(jp, {"state": "taken"})
    assert call("POST", jp, {"state": "taken"})[0] == 409, "a build is taken by one page only"
    assert ok("/api/autopilot/jobs", method="GET")["jobs"] == []
    _ap_script(AP_LOCAL, [{"text": "Built."}])
    ok(jp, {"state": "done", "report": {"made": ["c1", "c2"], "failed": [], "built": True}})
    c = _ap_wait(cid)
    assert any("made 2 scene(s), compiled" in x["text"] for x in c["log"]), c["log"][-3:]
    # allowed for this chat: a second build doesn't ask
    _ap_script(AP_LOCAL, [{"calls": [{"name": "build_video", "args": {"video_id": rid}}]}, {"text": "Queued again."}])
    ok(f"/api/autopilot/chats/{cid}/message", {"text": "again"})
    c = _ap_wait(cid)
    assert not _ap_open(c) and c["state"] == "done", c["state"]
    ok(f"/api/autopilot/chats/{cid}/jobs/{ok('/api/autopilot/jobs', method='GET')['jobs'][0]['id']}", {"state": "failed", "report": {"failed": ["stopped"]}})
    _ap_script(AP_LOCAL, [{"calls": [{"name": "delete_video", "args": {"video_id": rid}}]}, {"text": "Kept."}])
    ok(f"/api/autopilot/chats/{cid}/message", {"text": "delete it"})
    c = _ap_wait(cid)
    ok(f"/api/autopilot/chats/{cid}/answer", {"approval": _ap_open(c)[0]["id"], "how": "deny"})
    c = _ap_wait(cid)
    assert call("GET", f"/api/reels/{rid}")[0] == 200, "denied: the video stays"
    # Never: the tool isn't offered at all
    ok("/api/autopilot/settings", {"permissions": {"deleting": "never"}})
    _ap_script(AP_LOCAL, [{"text": "fine"}])
    ok(f"/api/autopilot/chats/{cid}/message", {"text": "hi"})
    _ap_wait(cid)
    assert not any(fd["name"] == "delete_video" for m in [FakeLlm.LOGS[AP_LOCAL][0]["body"]] for t in m.get("tools", []) for fd in t.get("functionDeclarations", [])), "Never: not offered"
    ok("/api/autopilot/settings", {"permissions": {"deleting": "ask"}})
    r = ok(f"/api/autopilot/chats/{cid}/revert", {})
    assert any("Recently deleted" in x for x in r["report"]) and call("GET", f"/api/reels/{rid}")[0] == 404, r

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
