"""Test groups: examples_kept, page_checks, tool_only, test_map, one_file."""
import html
import json
import os
import re
import shutil
import signal
import subprocess
import tempfile
import urllib.request
from pathlib import Path

from helpers.base import PORT, ROOT, SERVERS, call, classes, new_reel, ok, skip, state, wait
from helpers.shared_2 import CHROME, _addon, call_on, make_test_glb, ok_raw


def t_examples_kept(ctx):
    """Code review 2026-12-02, fix 1: the example projects are put in once, into an empty projects folder; a restart
    keeps your changes to them (it used to write them back as shipped on every start)."""
    port = 8789
    if call_on(port, "GET", "/api/state")[0] != 0:
        raise AssertionError(f"port {port} is busy")
    data = Path(ctx["data"]).parent / "examples-data"
    env = {**os.environ, "PIXEL_STUDIOS_DATA": str(data), "PIXEL_STUDIOS_PORT": str(port), "PIXEL_STUDIOS_SETTINGS": str(Path(ctx["data"]).parent / "settings.txt")}

    def run(fn):
        log = open(data.parent / "examples-server.log", "a")
        proc = subprocess.Popen(SERVERS["java"], cwd=ROOT, env=env, stdout=log, stderr=subprocess.STDOUT, start_new_session=True)
        try:
            wait(lambda: call_on(port, "GET", "/api/state")[0] == 200 or proc.poll() is not None, "second server start", 120)
            return fn()
        finally:
            os.killpg(proc.pid, signal.SIGTERM)
            proc.wait(15)
            log.close()

    def first():
        st, s = call_on(port, "GET", "/api/state")
        ids = {p["id"] for p in s["projects"]}
        assert {"anime-shorts", "cinematic-nature", "funny-animals"} <= ids, ids
        st, d = call_on(port, "POST", "/api/projects", {"id": "anime-shorts", "description": "TEST mine now"})
        assert st == 200, d
        st, d = call_on(port, "DELETE", "/api/projects/funny-animals")
        assert st == 200, d
    run(first)
    settings = json.loads(next(data.rglob("settings.json")).read_text())
    assert settings.get("project_examples") is True, settings

    def second():
        st, s = call_on(port, "GET", "/api/state")
        ps = {p["id"]: p for p in s["projects"]}
        assert ps["anime-shorts"].get("description") == "TEST mine now", ps["anime-shorts"].get("description")
        assert "funny-animals" not in ps, "a deleted example project came back"
    run(second)


def t_page_checks(ctx):
    """Code review 2026-12-02 #37: the page's own checks (static/selftest/) in headless Chrome against this server:
    keyboard menu entries, the cast's default places, number limits, names and labels, undo steps, every template
    drawing a scene, SVG written as XML. Skipped when Google Chrome isn't installed."""
    if not Path(CHROME).exists():
        skip("the page checks (Google Chrome isn't installed)")
        return
    glb, extra = make_test_glb(ctx), ""   # (code review 2026-12-08 #36) a model for the 3D check: WebGL through SwiftShader
    if glb and _addon("3d-player"):
        extra = "&glb=" + urllib.parse.quote(ok_raw("/api/3d-player/upload?name=selftest", glb)["file"])
    else:
        skip("the page check of a 3D model's graphics (no test model)")
    prof = Path(tempfile.mkdtemp(prefix="pixelstudios-chrome-"))
    try:
        r = subprocess.run([CHROME, "--headless=new", "--disable-gpu", "--enable-unsafe-swiftshader", "--no-first-run", "--no-default-browser-check",
                            f"--user-data-dir={prof}", "--virtual-time-budget=40000", "--dump-dom",
                            f"http://127.0.0.1:{PORT}/home?selftest=1{extra}"], capture_output=True, text=True, timeout=180)
    finally:
        shutil.rmtree(prof, ignore_errors=True)
    m = re.search(r'<pre id="selftest-out">(.*?)</pre>', r.stdout, re.S)
    assert m, ("no page check results", r.stdout[-500:], r.stderr[-800:])
    res = json.loads(html.unescape(m.group(1)))
    bad = [x for x in res if not x["ok"]]
    want = len(re.findall(r"^\s*await check\(", "\n".join(p.read_text() for p in sorted((ROOT / "static/selftest").glob("*.js"))), re.M)) + (1 if extra else 0)   # (code review 2026-12-08 #50) every check gave its result (+ the 3D one)
    assert len(res) == want and not bad, bad or (len(res), want, [x["name"] for x in res])


def t_tool_only(ctx):
    """2026-12-03 (owner): an add-on on its own (start.sh: PIXEL_STUDIOS_TOOL) keeps only what it uses in its user-data/:
    settings at start; a saved voice adds media/ and versions/; no example projects, captions, guides or downloads/."""
    port = 8784
    if call_on(port, "GET", "/api/state")[0] != 0:
        raise AssertionError(f"port {port} is busy")
    data = Path(ctx["data"]).parent / "tool-data"
    env = {**os.environ, "PIXEL_STUDIOS_DATA": str(data), "PIXEL_STUDIOS_PORT": str(port), "PIXEL_STUDIOS_TOOL": "voice-studio",
           "PIXEL_STUDIOS_SETTINGS": str(Path(ctx["data"]).parent / "settings.txt")}
    log = open(data.parent / "tool-server.log", "a")
    proc = subprocess.Popen(["java", "-cp", classes(), "pixelstudios.Main"], cwd=ROOT, env=env, stdout=log, stderr=subprocess.STDOUT, start_new_session=True)
    try:
        wait(lambda: call_on(port, "GET", "/api/state")[0] == 200 or proc.poll() is not None, "tool-only server start", 120)
        assert sorted(p.name for p in data.iterdir()) == ["settings"], sorted(p.name for p in data.iterdir())
        wav = data.parent / "tool-tone.wav"
        subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-f", "lavfi", "-i", "sine=frequency=220:duration=1", str(wav)], check=True)
        req = urllib.request.Request(f"http://127.0.0.1:{port}/api/voice-studio/piece", data=wav.read_bytes(), method="POST", headers={"X-Filename": "tone.wav"})
        piece = json.loads(urllib.request.urlopen(req).read())
        stc, d = call_on(port, "POST", "/api/voice-studio/save", {"plan": {"pieces": [{"piece": piece["id"]}]}, "name": "Tone", "tags": []})
        assert stc == 200 and d["audio"]["name"] == "Tone", (stc, d)
        assert sorted(p.name for p in data.iterdir()) == ["media", "settings", "versions"], sorted(p.name for p in data.iterdir())
        assert not list((data / "media").glob(".uploads/*")), "an upload part was left"
    finally:
        os.killpg(proc.pid, signal.SIGTERM)
        proc.wait(15)
        log.close()


def t_test_map(ctx):
    """The test map (tests/test-map.json, which --changed picks groups from) names every group and covers every file."""
    if os.environ.get("PIXEL_STUDIOS_TEST_TRACE"):
        return   # the map is being rebuilt right now
    import testmap
    from order import GROUPS
    problems = testmap.check(testmap.load_map(), list(GROUPS))
    assert not problems, "the test map is out of date (rebuild it with tests/make_test_map.py):\n  " + "\n  ".join(problems[:20])
    # the saved trace (2026-12-10): a rebuild re-runs only stale groups and merges them into the saved lines
    raw = "a\tX.java\t5\t1\na\tX.java\t6\t1\n_s\tX.java\t9\t1\n_s\tY.java\t3\t1\nb\tY.java\t3,4\t1\n"
    old = testmap.read_trace(raw)
    assert old == {("a", "X.java"): {5, 6}, ("_s", "X.java"): {9}, ("_s", "Y.java"): {3}, ("b", "Y.java"): {3, 4}}, old
    stamp = {"groups": {"a": "h1", "b": "h2"}, "java": {"X.java": "x1", "Y.java": "y1"}}
    assert testmap.stale_groups(old, stamp, ["a", "b"], {"a": "h1", "b": "h2"}, {"X.java": "x1", "Y.java": "y1"}) == ([], set())
    assert testmap.stale_groups(old, stamp, ["a", "b"], {"a": "h1", "b": "h2"}, {"X.java": "x2", "Y.java": "y1"}) == (["a"], {"X.java"})   # a ran X
    assert testmap.stale_groups(old, stamp, ["a", "b", "c"], {"a": "hX", "b": "h2", "c": "h3"}, {"X.java": "x1", "Y.java": "y1"})[0] == ["a", "c"]   # changed test code; a new group
    new = testmap.read_trace("a\tX.java\t7\t1\n_s\tX.java\t11\t1\n_s\tY.java\t99\t1\nb\tY.java\t77\t1\n")
    merged = testmap.merge_trace(old, new, {"a"}, {"X.java"}, {"a", "b"})
    assert merged == {("a", "X.java"): {7}, ("_s", "X.java"): {11}, ("_s", "Y.java"): {3}, ("b", "Y.java"): {3, 4}}, merged   # b and Y's start-up lines kept
    assert ("b", "Y.java") not in testmap.merge_trace(old, {}, set(), set(), {"a"})   # a removed group is dropped


def t_one_file(ctx):
    """Export as one file (2026-12-09): a project, or one video with its project's settings, as a backup zip; brought back
    into a project that's already here, only its missing videos are added. Sign-ins never go in."""
    import io, zipfile
    data = ctx["data"]
    p = ok("/api/projects", {"name": "One File Test", "site": "kling"})
    r1, r2 = new_reel(p["id"], "First of two", ("a fox",)), new_reel(p["id"], "Second of two", ("a hen",))
    for body in ({"videos": []}, {"videos": "x"}, {"videos": ["no-such-video"]}, {"videos": [r1["id"]], "projects": [p["id"]]},
                 {"videos": [r1["id"]], "connections": True, "passphrase": "correct horse 123"}):
        st, e = call("POST", "/api/backup/export", body)
        assert st == 400, (body, st, e)
    d = ok("/api/backup/export", {"videos": [r1["id"]], "label": "First / of two", "connections": False})
    assert d["name"].startswith("Pixel Studios – First of two ") and d["name"].endswith(".zip") and "/" not in d["name"], d
    assert d["projects"] == 1 and d["videos"] == 1 and d["connections"] == 0, d
    zipbytes = (data / d["file"]).read_bytes()
    z = zipfile.ZipFile(io.BytesIO(zipbytes))
    man, names = json.loads(z.read("backup.json")), z.namelist()
    assert man["scope"] == "videos" and man["videos"] == [r1["id"]] and man["projects"] == [p["id"]], man
    assert f"work/projects/{p['id']}.json" in names and f"work/reels/{r1['folder']}/reel.json" in names, names
    assert not any(n.startswith(f"work/reels/{r2['folder']}/") for n in names), names
    assert "connections.enc" not in names and not any(n.startswith("accounts/") or n == "youtube-client.json" for n in names)
    whole = ok("/api/backup/export", {"projects": [p["id"]], "label": "One File Test"})
    assert whole["name"].startswith("Pixel Studios – One File Test ") and whole["videos"] == 2, whole
    assert "scope" not in json.loads(zipfile.ZipFile(data / whole["file"]).read("backup.json"))
    st, ins = call("POST", "/api/backup/inspect", raw=zipbytes, headers={"X-Filename": "one.zip"})
    assert st == 200 and ins["scope"] == "videos", ins
    assert ins["projects"] == [{"id": p["id"], "name": "One File Test", "exists": True, "videos": 1, "new_videos": 0}], ins
    ok(f"/api/reels/{r1['id']}", method="DELETE")   # gone from this Mac: the file brings it back into the project still here
    st, ins = call("POST", "/api/backup/inspect", raw=zipbytes, headers={"X-Filename": "one.zip"})
    assert ins["projects"][0]["new_videos"] == 1, ins
    got = ok("/api/backup/import", {"token": ins["token"], "projects": [p["id"]]})
    assert got["added"]["projects"] == 0 and got["added"]["videos"] == 1, got
    back = [x for x in state()["reels"] if x["id"] == r1["id"]]
    assert back and back[0]["title"] == "First of two" and back[0]["project"] == p["id"], back
    assert sum(1 for x in state()["reels"] if x["project"] == p["id"]) == 2
    ok(f"/api/reels/{r1['id']}", method="DELETE"); ok(f"/api/reels/{r2['id']}", method="DELETE"); ok(f"/api/projects/{p['id']}", method="DELETE")
