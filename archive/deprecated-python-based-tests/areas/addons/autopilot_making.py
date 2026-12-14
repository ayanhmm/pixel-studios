"""Part of the autopilot test group (test_autopilot.py runs it): writing, creating and building a video; the route tools; asking first and revert."""
import json
import threading
import urllib.request
from http.server import ThreadingHTTPServer
from pathlib import Path
from areas.addons.test_voice_studio_dec8 import FakeLlm, _ap_open, _ap_script, _ap_wait
from helpers.base import call, ok, state
from helpers.shared_2 import AP_LOCAL, AP_REMOTE, _addon


def making_a_video(c, cid, g, r):
    # 4. write → create → build (Ask me → a page job, claimed once) → delete denied → revert
    cv = {"way": "layout", "size": {"w": 1080, "h": 1920, "preset": "yt-shorts"}, "title": "Sunrise", "layout": {"bg": "frame", "dim": 30, "title": {"x": 50, "y": 20, "w": 80, "size": 10, "color": "#ffffff", "outline": "#000000", "caps": True}, "chars": []}}
    doc = {"title": "Autopilot sunrise", "cover": cv, "covers": [{**cv, "name": "Instagram post", "size": {"w": 1080, "h": 1080, "preset": "ig-post"}}], "scenes": [{"prompt": "a sunrise over hills"}, {"prompt": "birds fly"}]}
    _ap_script(AP_LOCAL, [{"calls": [{"name": "write_video_document", "args": {"project_id": "cinematic-nature", "brief": "sunrise"}}]},
                          {"text": "```json\n" + json.dumps(doc) + "\n```"}, {"text": "Drafted."}])
    c = _ap_wait(ok("/api/autopilot/chats", {"text": "Make a sunrise video"})["id"])
    cid = c["id"]
    assert len(c["drafts"]) == 1 and "2 scenes" in next(x for x in c["log"] if x.get("tool") == "write_video_document")["detail"], c["log"]
    # 4a (2026-12-09, owner) the project's own instructions reach the writing model and open_project; the owner's guides go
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

    # 4b (2026-12-09, owner: "all functionalities that the website provides") the route tools: a drawing, a template, a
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
    return c, cid, cv, rv2, sent, steps, w
