"""Test groups: cover_maker, autopilot_missing_group."""
import base64
import json
import os
import shutil
import signal
import subprocess
import threading
from http.server import ThreadingHTTPServer
from pathlib import Path

from areas.addons.test_voice_studio_dec8 import FakeLlm, _ap_script
from helpers.base import ROOT, call, free_port, new_reel, ok, state, wait
from helpers.shared_2 import AP_LOCAL, AP_REMOTE, _addon, call_on, page_source


def t_cover_maker(ctx):
    """The cover maker add-on (2026-12-09): cover templates (built in, yours, into Recently deleted and back), its page files
    served, the button in a video's YouTube thumbnail panel, and a cover saved through the thumbnail route as an undoable step."""
    tp = ok("/api/cover-maker/templates", method="GET")["templates"]
    ids = {t["id"]: t for t in tp}
    assert {"cv-big-title", "cv-hero", "cv-face-off", "cv-band", "cv-trio"} <= set(ids) and all(ids[k]["builtin"] for k in ("cv-big-title", "cv-hero", "cv-face-off", "cv-band", "cv-trio")), list(ids)
    lay = json.loads(json.dumps(ids["cv-hero"]["layout"]))
    for bad in ({"name": "TEST cover", "layout": {**lay, "bg": "sky"}}, {"name": "TEST cover", "layout": {**lay, "dim": 90}},
                {"name": "TEST cover", "layout": {**lay, "chars": [{"x": 1, "y": 2, "h": 50}] * 4}},
                {"name": "TEST cover", "layout": {**lay, "title": {**lay["title"], "color": "red"}}},
                {"name": "TEST cover", "layout": {**lay, "title": {**lay["title"], "size": 50}}},
                {"name": "TEST cover", "layout": {**lay, "chars": [{"x": 1, "y": 2, "h": 50, "turn": 3}]}},
                {"name": "Big title", "layout": lay}, {"name": "", "layout": lay}, {"id": "cv-hero", "name": "Mine"}, {"name": "TEST cover", "layout": lay, "x": 1}):
        st_, e = call("POST", "/api/cover-maker/templates", bad)
        assert st_ == 400, (bad, st_, e)
    # (2026-12-09, Ayan: "allow specifying a rotation angle") a character place may be turned: rot, -180 to 180 degrees
    c0 = lay["chars"][0]
    for badrot in (181, -181, "30", True):
        st_, e = call("POST", "/api/cover-maker/templates", {"name": "TEST rot", "layout": {**lay, "chars": [{**c0, "rot": badrot}]}})
        assert st_ == 400 and "rot" in e["error"], (badrot, st_, e)
    turned = ok("/api/cover-maker/templates", {"name": "TEST rot", "layout": {**lay, "chars": [{**c0, "rot": -25}] + lay["chars"][1:]}})
    assert turned["layout"]["chars"][0]["rot"] == -25, turned
    ok(f"/api/cover-maker/templates/{turned['id']}", method="DELETE")
    mine = ok("/api/cover-maker/templates", {"name": "TEST cover", "layout": {**lay, "dim": 55}})
    assert mine["id"].startswith("cv-") and mine["layout"]["dim"] == 55 and not mine["builtin"], mine
    dup = ok("/api/cover-maker/templates", {"from": "cv-face-off"})
    assert dup["name"] == "Face-off (mine)" and dup["layout"] == ids["cv-face-off"]["layout"], dup
    assert (ctx["data"] / "cover-maker" / "templates" / f"{mine['id']}.json").is_file()
    assert call("DELETE", "/api/cover-maker/templates/cv-hero")[0] == 400
    ok(f"/api/cover-maker/templates/{mine['id']}", method="DELETE")
    assert mine["id"] not in {t["id"] for t in ok("/api/cover-maker/templates", method="GET")["templates"]}
    item = next(x for x in ok("/api/bin", method="GET")["items"] if x["kind"] == "cover-template" and x["meta"].get("id") == mine["id"])
    ok("/api/bin/restore", {"ids": [item["id"]]})
    assert mine["id"] in {t["id"] for t in ok("/api/cover-maker/templates", method="GET")["templates"]}
    for t in (mine, dup):
        ok(f"/api/cover-maker/templates/{t['id']}", method="DELETE")
    # its page part is served and loaded; the studio's thumbnail panel opens it (or says who to ask)
    st_, js = call("GET", "/addons/cover-maker/page/cover-maker.js")
    assert st_ == 200 and 'ADDONS["cover-maker"]' in (js if isinstance(js, str) else js.decode()), st_
    assert any(a["id"] == "cover-maker" for a in state()["addons"])
    app = page_source()
    assert 'id="th-cover"' in app and 'needAddOn("cover-maker")?.open(r)' in app and '"cover-maker": { name: "Cover maker"' in app
    cmjs = (ROOT / "user-additional-features" / "cover maker" / "page" / "cover-maker.js").read_text()   # (2026-12-09, "allow both") the second way: a still of a scene, drawn by sceneDoc
    for part in ("const segBar =", 'data-pane="tpl"', 'data-pane="chars"', 'data-pane="title"', 'data-pane="bg"', "styleTitle(st.layout)", "restyle(root, st.layout)"):   # (2026-12-09) the pop-ups in tabs and cards
        assert part in cmjs, part
    assert ".cvm-card" in (ROOT / "user-additional-features" / "cover maker" / "page" / "cover-maker.css").read_text()
    for part in ('class="cvm-who"', "const rotField =", "slot.rot", "wireRot(root", "ed.onPick"):   # (2026-12-09) one character's form at a time, and a turn angle
        assert part in cmjs, part
    assert 'data-way="scene"' in cmjs and "async function sceneStill(" in cmjs and "sceneDoc(parts.slots" in cmjs and "subtitles: false" in cmjs and 'class="cvm-fit"' in cmjs, "scene way"
    # a cover saved as the thumbnail: the second one says which it replaced (undo brings that back)
    p = ok("/api/projects", {"name": "Cover Test", "site": "kling"})
    r = new_reel(p["id"], "A cover for this", ("a fox",))
    png = base64.b64decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg==")
    st_, a = call("POST", f"/api/reels/{r['id']}/thumbnail/upload", raw=png, headers={"X-Filename": "cover.png"})
    assert st_ == 200 and not a.get("thumb_was"), (st_, a)
    st_, b = call("POST", f"/api/reels/{r['id']}/thumbnail/upload", raw=png, headers={"X-Filename": "cover.png"})
    assert st_ == 200 and b.get("thumb_was"), (st_, b)
    ok(f"/api/reels/{r['id']}", method="DELETE"); ok(f"/api/projects/{p['id']}", method="DELETE")


def t_autopilot_missing_group(ctx):
    """(2026-12-09) Auto-pilot's tool groups are folders (user-accessible-functionalities/…). With one removed (deleting),
    the studio still starts with no add-on problem, that group shows not installed, none of its tools are offered, and a
    chat that asks for it is told plainly it isn't installed (and a call to one of its tools that there's no such tool)."""
    if not _addon("agent-autopilot"):
        return
    for port in (AP_LOCAL, AP_REMOTE):
        if not getattr(FakeLlm, f"up{port}", False):
            threading.Thread(target=ThreadingHTTPServer(("127.0.0.1", port), FakeLlm).serve_forever, daemon=True).start()
            setattr(FakeLlm, f"up{port}", True)
    base = Path(ctx["data"]).parent / "autopilot-no-deleting"
    addons, app, data = base / "addons", base / "app", base / "data"
    shutil.copytree(ROOT / "user-additional-features" / "agent autopilot", addons / "agent autopilot",
                    ignore=lambda d, names: [n for n in names if n == "user-data" or (n == "deleting" and d.endswith("user-accessible-functionalities"))])
    assert not (addons / "agent autopilot" / "user-accessible-functionalities" / "deleting").exists()
    app.mkdir(parents=True)
    data.mkdir(parents=True)
    shutil.copytree(ROOT / "src", app / "src")
    shutil.copy(ROOT / "run.sh", app / "run.sh")
    port = free_port()   # (2026-12-09) not a fixed 8782: two test runs at once (two sessions) each get their own
    if call_on(port, "GET", "/api/state")[0] != 0:
        raise AssertionError(f"port {port} is busy")
    env = {**os.environ, "PIXEL_STUDIOS_CLASSES": str(app / "build/classes"), "PIXEL_STUDIOS_ADDONS": str(addons), "PIXEL_STUDIOS_APP": str(ROOT), "PIXEL_STUDIOS_DATA": str(data),
           "PIXEL_STUDIOS_PORT": str(port), "PIXEL_STUDIOS_SETTINGS": str(Path(ctx["data"]).parent / "settings.txt"), "PIXEL_STUDIOS_AUTOPILOT_REMOTE_PORTS": str(AP_REMOTE)}
    subprocess.run([str(app / "run.sh"), "--build-only"], env=env, check=True, capture_output=True, timeout=300)
    log = open(base / "server.log", "w")
    proc = subprocess.Popen(["java", "-cp", str(app / "build/classes"), "pixelstudios.Main"], cwd=ROOT, env=env, stdout=log, stderr=subprocess.STDOUT, start_new_session=True)

    def get(path, body=None, method=None):
        st, d = call_on(port, method or ("POST" if body is not None else "GET"), path, body)
        d = json.loads(d) if isinstance(d, (str, bytes)) and str(d[:1] if isinstance(d, str) else d[:1].decode()) == "{" else d
        assert st == 200, (path, st, d)
        return d
    try:
        wait(lambda: call_on(port, "GET", "/api/state")[0] == 200 or proc.poll() is not None, "studio without the deleting group", 120)
        assert proc.poll() is None, (base / "server.log").read_text()[-2000:]
        s = get("/api/state")
        mine = [a for a in s.get("addons", []) if a.get("folder", "").startswith("agent autopilot")]
        assert mine and not [a for a in mine if a.get("problem")], [(a.get("folder"), a.get("problem")) for a in mine]
        assert not any("deleting" in a.get("folder", "") for a in mine), [a.get("folder") for a in mine]
        ap = get("/api/autopilot")
        groups = {g["id"]: g for g in ap["groups"]}
        assert groups["deleting"]["installed"] is False and groups["reading"]["installed"] is True, groups["deleting"]
        assert not [t for t in ap["tools"] if t["group"] == "deleting"] and "delete_video" not in {t["name"] for t in ap["tools"]}
        get("/api/autopilot/settings", {"hidden_page": False})
        loc = get("/api/autopilot/providers", {"name": "Here", "style": "openai", "url": f"http://127.0.0.1:{AP_LOCAL}/v1", "models": [{"id": "fake-small"}]})["provider"]
        get("/api/autopilot/settings", {"jobs": {"talking": [f"{loc['id']}/fake-small"], "writing": [f"{loc['id']}/fake-small"]}})
        _ap_script(AP_LOCAL, [{"calls": [{"name": "load_tools", "args": {"groups": ["deleting"]}}]},
                              {"calls": [{"name": "delete_video", "args": {"video_id": "r-nope"}}]}, {"text": "Deleting isn't installed here."}])
        cid = get("/api/autopilot/chats", {"text": "Delete my old video"})["id"]
        c = wait(lambda: (lambda c: c if c["state"] in ("done", "waiting", "stopped", "failed") and not c.get("running") and not c.get("queued") else None)(get(f"/api/autopilot/chats/{cid}")), "chat without deleting", 30)
        assert c["state"] == "done", (c["state"], c.get("status"))
        steps = [x for x in c["log"] if x.get("kind") == "step"]
        lt = next(x for x in steps if x["tool"] == "load_tools")
        assert not lt["ok"] and "not installed" in lt["detail"] and "Deleting" in lt["detail"], lt["detail"]
        dv = next(x for x in steps if x["tool"] == "delete_video")
        assert not dv["ok"] and "no tool delete_video" in dv["detail"], dv["detail"]
        offered = json.dumps(FakeLlm.LOGS[AP_LOCAL][0]["body"].get("tools", []))
        assert '"delete_video"' not in offered and "- deleting" not in json.dumps(FakeLlm.LOGS[AP_LOCAL][0]["body"]), "a missing group isn't offered, not even under More tools"
        text = (base / "server.log").read_text()
        assert "Exception" not in text and "SEVERE" not in text, text[-2000:]
    finally:
        os.killpg(proc.pid, signal.SIGTERM)
        proc.wait(15)
        log.close()
    shutil.rmtree(app, ignore_errors=True)
