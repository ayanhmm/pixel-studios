"""Test groups: addons, addons_3d, movement_maker."""
import json
import os
import re
import shutil
import signal
import struct
import subprocess
import tempfile
import urllib.request
from pathlib import Path

from helpers.base import PORT, ROOT, call, classes, ok, skip, state, wait
from helpers.shared_2 import CHROME, call_on, make_test_glb, ok_raw, page_source


def one_open_api_alone(ctx):
    """Each open API, and each of its functionalities, can go on its own: here only Wikimedia Commons' videos stay (with
    the folders they sit in), and the studio builds (run.sh) and runs."""
    base = Path(ctx["data"]).parent / "one-api"
    addons, app = base / "addons", base / "app"
    real = ROOT / "user-additional-features" / "open apis"
    api = Path("user-accessible-apis") / "wikimedia commons api"
    for outer in (Path("."), api):   # each outer folder's own files
        (addons / "open apis" / outer).mkdir(parents=True, exist_ok=True)
        for x in (real / outer).iterdir():
            if x.name in ("addon.json", "settings.txt"): shutil.copy(x, addons / "open apis" / outer / x.name)
            elif x.name in ("server", "page", "logos"): shutil.copytree(x, addons / "open apis" / outer / x.name)
    videos = api / "user-accessible-api-functionalities" / "videos"
    shutil.copytree(real / videos, addons / "open apis" / videos)
    app.mkdir(parents=True)
    shutil.copytree(ROOT / "src", app / "src")
    shutil.copy(ROOT / "run.sh", app / "run.sh")
    port = 8783
    env = {**os.environ, "PIXEL_STUDIOS_CLASSES": str(app / "build/classes"), "PIXEL_STUDIOS_ADDONS": str(addons), "PIXEL_STUDIOS_APP": str(ROOT), "PIXEL_STUDIOS_DATA": str(base / "data"),
           "PIXEL_STUDIOS_PORT": str(port), "PIXEL_STUDIOS_SETTINGS": str(Path(ctx["data"]).parent / "settings.txt")}

    def run(check):
        subprocess.run([str(app / "run.sh"), "--build-only"], env=env, check=True, capture_output=True, timeout=300)
        log = open(base / "server.log", "a")
        proc = subprocess.Popen(["java", "-cp", str(app / "build/classes"), "pixelstudios.Main"], cwd=ROOT, env=env, stdout=log, stderr=subprocess.STDOUT, start_new_session=True)
        try:
            wait(lambda: call_on(port, "GET", "/api/state")[0] == 200 or proc.poll() is not None, "one open API server start", 120)
            check(call_on(port, "GET", "/api/state")[1])
        finally:
            os.killpg(proc.pid, signal.SIGTERM)
            proc.wait(15)
            log.close()

    def videos_only(s):
        assert [g["id"] for g in s["generators"] if g["kind"] == "search"] == ["wikimedia-commons-videos"], s["generators"]
        assert call_on(port, "GET", "/api/commons/search?q=clouds&type=video")[0] == 200
        assert call_on(port, "GET", "/api/commons/search?q=moon")[0] == 404 and call_on(port, "GET", "/api/openverse/search?q=flute")[0] == 404
        mine = {x["id"] for x in s["sites"]} & {"wikimedia-commons", "wikimedia-commons-videos", "openverse", "openverse-images", "lottiefiles"}
        assert mine == {"wikimedia-commons-videos"}, mine
    run(videos_only)
    # misplaced folders are ignored, by the loader and the build: an API inside another add-on, a functionality outside
    # its holding folder (its Java would not even compile there without its API)
    other = addons / "other tool"
    other.mkdir()
    (other / "addon.json").write_text('{"id": "other-tool", "name": "Other tool"}')
    shutil.copytree(real / "user-accessible-apis" / "openverse api", other / "user-accessible-apis" / "openverse api")
    shutil.copytree(real / "user-accessible-apis" / "openverse api" / "user-accessible-api-functionalities" / "sounds", addons / "open apis" / "sounds")

    def ignored(s):
        assert {a["id"] for a in s["addons"]} == {"open-apis-search", "wikimedia-commons-api", "wikimedia-commons-videos", "other-tool"}, [a["id"] for a in s["addons"]]
        videos_only(s)
    run(ignored)


def t_addons(ctx):
    """2026-12-03 (owner): bigger tools are add-ons in user-additional-features/ (the voice studio). Installed: listed in
    the state, its page files served (never its server code). Absent: its routes say how to get it, voice cards keep
    their effects (checked, not applied), and the studio works."""
    st = state()
    apis = {a["id"]: a for a in st.get("addons", []) if a["folder"] == "open apis" or a["folder"].startswith("open apis/")}
    assert set(apis) == {"open-apis-search", "wikimedia-commons-api", "wikimedia-commons-pictures", "wikimedia-commons-videos", "openverse-api", "openverse-pictures", "openverse-sounds", "lottiefiles-api", "lottiefiles-animations",
                         "huggingface-spaces-api", "huggingface-spaces-scoring", "huggingface-spaces-picture-removal", "huggingface-spaces-video-removal", "renderer-apis"} and not any(a.get("problem") for a in apis.values()), st.get("addons")
    assert apis["openverse-sounds"]["folder"] == "open apis/user-accessible-apis/openverse api/user-accessible-api-functionalities/sounds", apis["openverse-sounds"]["folder"]
    for bad in ("open-apis-search/user-accessible-apis/openverse api/server/Openverse.java", "openverse-api/user-accessible-api-functionalities/sounds/server/OpenverseSounds.java"):
        try: urllib.request.urlopen(f"http://127.0.0.1:{PORT}/addons/{urllib.parse.quote(bad)}"); raise AssertionError("served " + bad)   # (an inner add-on's server code, asked through an outer one)
        except urllib.error.HTTPError as e: assert e.code in (404, 403), (bad, e.code)
    icons = {x["id"]: x["icon"] for x in st["sites"]}
    for i in ("wikimedia-commons", "wikimedia-commons-videos", "openverse", "openverse-images", "lottiefiles"):
        assert icons[i].startswith("/addons/") and urllib.request.urlopen(f"http://127.0.0.1:{PORT}{icons[i]}").status == 200, (i, icons.get(i))
    assert not any(w in (ROOT / "settings.txt").read_text() for w in ("commonsApi", "openverseApi", "lottieApi", "wikidataApi", "Openverse |", "LottieFiles |")), "an open API's line is back in settings.txt"
    # (2026-12-10, owner: "make sure all open apis codes are only saved there") no built-in open API is listed outside the add-on
    assert not re.search(r"(?m)^\w*api\s*=", (ROOT / "settings.txt").read_text()), "an open API's line is back in settings.txt"
    by_name = {x["name"]: x for x in st["sites"]}
    for n, kind in (("Hugging Face Spaces API", "scoring"), ("RemBG", "background-removal"), ("MatAnyone", "background-removal"), ("Shotstack API", "render")):
        assert by_name[n]["kind"] == kind and by_name[n]["type"] == "api", (n, by_name.get(n))
    one_open_api_alone(ctx)
    assert [g["id"] for g in st["generators"] if g["kind"] == "search"] == ["wikimedia-commons", "openverse-images", "lottiefiles", "wikimedia-commons-videos"], st["generators"]
    vs = next((a for a in st.get("addons", []) if a["id"] == "voice-studio"), None)
    assert vs and vs["scripts"][0] == "/addons/voice-studio/page/studio/open.js" and not vs.get("problem"), st.get("addons")
    base = f"http://127.0.0.1:{PORT}"
    assert urllib.request.urlopen(base + vs["scripts"][0]).status == 200
    for bad in ("/addons/voice-studio/server/VoiceStudio.java", "/addons/voice-studio/../../run.sh", "/addons/nope/page/x.js"):
        try: urllib.request.urlopen(base + bad); raise AssertionError("served " + bad)
        except urllib.error.HTTPError as e: assert e.code == 404, (bad, e.code)
    dd = next((a for a in st.get("addons", []) if a["id"] == "drawing-desk"), None)   # the drawing desk: page only
    assert dd and dd["scripts"][0] == "/addons/drawing-desk/page/character-builder/parts.js" and not dd.get("problem"), st.get("addons")
    assert urllib.request.urlopen(base + dd["scripts"][0]).status == 200 and "desk-parts" not in urllib.request.urlopen(base + "/").read().decode()
    # its ready-made shapes: packs in its folder (user-readymade-shapes/<pack>.json), read each time the desk opens
    pk = call("GET", "/api/drawing-desk/packs")[1]
    assert not pk["problems"], pk["problems"]
    byname = {p["file"]: p for p in pk["packs"]}   # one file per pack (owner, 2026-12-03)
    assert set(byname) >= {"characters.json", "backgrounds.json", "objects.json", "animals.json"}, list(byname)
    cats = lambda f: [c["name"] for c in byname[f]["categories"]]
    assert "Skies" in cats("backgrounds.json") and "Ground and water" in cats("backgrounds.json") and "Expressions" in cats("characters.json"), (cats("backgrounds.json"), cats("characters.json"))
    assert byname["animals.json"]["for"] == ["character", "object"] and byname["backgrounds.json"]["for"] == ["scene"]
    sh = byname["characters.json"]["categories"][0]["shapes"][0]
    assert sh["svg"].startswith("<svg") and "data-desk-layer" in sh["svg"], sh
    assert sum(len(c["shapes"]) for p in pk["packs"] for c in p["categories"]) >= 160
    # (2026-12-09, owner: "add index files with each pack") an index per pack, kept beside it, not itself a pack; shapes by
    # name; a character put together from pieces on the rig, jointed, recoloured, face under the hair
    ix = call("GET", "/api/drawing-desk/packs/index")[1]["packs"]   # every pack, names only: one short answer
    assert {p["pack"] + ".json" for p in ix} == set(byname) and len(json.dumps(ix)) < 12000, [p["pack"] for p in ix]
    assert "Bun" in next(c for c in next(p for p in ix if p["pack"] == "characters")["categories"] if c["name"] == "Hair")["shapes"]
    one = call("GET", "/api/drawing-desk/packs/index?pack=characters")[1]   # one pack: layers and colours
    hair = next(c for c in one["categories"] if c["name"] == "Hair")
    assert any(s["name"] == "Bun" and s["layers"] and s["colors"] for s in hair["shapes"]), hair
    assert call("GET", "/api/drawing-desk/packs/index?pack=nope")[0] == 404
    assert (ROOT / "user-additional-features/drawing desk/user-readymade-shapes/characters.index.json").is_file()
    assert "characters.index.json" not in {p["file"] for p in call("GET", "/api/drawing-desk/packs")[1]["packs"]}, "an index isn't a pack"
    got = call("GET", "/api/drawing-desk/shapes?pack=characters&category=Hair&names=" + urllib.parse.quote("Bun|Nope"))[1]
    assert [x["name"] for x in got["shapes"]] == ["Bun"] and got["missing"] == ["Nope"] and "<svg" in got["shapes"][0]["svg"], got
    bad = call("GET", "/api/drawing-desk/shapes?pack=characters&category=Hair&names=Nope")
    assert bad[0] == 404 and "Ponytail" in json.dumps(bad[1]), "a wrong name gets the real names"
    pcs = [{"pack": "characters", "category": c, "shape": n} for c, n in (("Hair", "Bun"), ("Faces", "Round"), ("Eyes", "Shiny"), ("Mouths (closed)", "Smile"),
           ("Mouths (open, talking)", "Open"), ("Bodies", "Kurta"), ("Arms (both)", "Long sleeves"), ("Legs (both)", "Trousers"), ("Held items (right hand)", "Book"))]
    pcs[0]["colors"] = {"#b9b9b9": "#b8b8b8"}
    cm = call("POST", "/api/drawing-desk/compose", {"kind": "character", "name": "x", "jointed": True, "save": False, "pieces": pcs})[1]
    svg = cm["svg"]
    for part in ("ps-head", "ps-eyes", "ps-mouth-closed", "ps-mouth-open", "ps-arm-l", "ps-forearm-l", "ps-arm-r", "ps-forearm-r", "ps-held", "ps-leg-l", "ps-shin-l", "ps-leg-r", "ps-shin-r"):
        assert f'id="{part}"' in svg, part
    assert "#b8b8b8" in svg and svg.index('fill="#e3ad78"') < svg.index("#b8b8b8"), "recoloured, the face under the hair"
    assert svg.index('id="ps-forearm-r"') < svg.index('id="ps-held"') < svg.index('id="ps-head"'), "the held item rides on the forearm"
    assert call("POST", "/api/drawing-desk/compose", {"kind": "character", "pieces": [{"pack": "characters", "category": "Hair", "shape": "Nope"}]})[0] == 400
    half = call("POST", "/api/drawing-desk/compose", {"kind": "character", "pieces": pcs[:2] + [{"pack": "characters", "category": "Hair", "shape": "Nope"}]})
    assert half[0] == 400 and "Nothing saved" in json.dumps(half[1]), "a wrong piece isn't left out quietly"
    sc = call("POST", "/api/drawing-desk/compose", {"kind": "scene", "name": "AP compose place", "pieces": [{"pack": "backgrounds", "category": "Skies", "shape": "Day sky"}, {"pack": "backgrounds", "category": "Ground and water", "shape": "Grass"}]})
    assert sc[0] == 200 and sc[1]["id"].startswith("img-") and "place" in sc[1]["tags"], sc
    call("DELETE", f"/api/images/{sc[1]['id']}")
    # an add-on's page script declares nothing the studio's page already does (one page, one global scope)
    top = lambda t: set(re.findall(r"^(?:const|let|var|function|async function|class)\s+([A-Za-z_$][\w$]*)", t, re.M))
    core = top(page_source())
    pages = list((ROOT / "user-additional-features").glob("**/page/*.js"))
    assert "ai-scripts.js" in {f.name for f in pages}
    assert {"search.js", "openverse-sounds.js", "openverse-pictures.js", "lottiefiles-animations.js", "commons-pictures.js", "commons-videos.js", "commons-shared.js"} <= {f.name for f in pages}
    for f in pages:
        assert not (top(f.read_text()) & core), (f.name, top(f.read_text()) & core)
    # a studio without it (its folder absent): the same build, another add-ons folder
    port = 8783
    if call_on(port, "GET", "/api/state")[0] != 0:
        raise AssertionError(f"port {port} is busy")
    data, empty = Path(ctx["data"]).parent / "noaddons-data", Path(ctx["data"]).parent / "no-addons"
    empty.mkdir(exist_ok=True)
    env = {**os.environ, "PIXEL_STUDIOS_DATA": str(data), "PIXEL_STUDIOS_PORT": str(port), "PIXEL_STUDIOS_ADDONS": str(empty),
           "PIXEL_STUDIOS_SETTINGS": str(Path(ctx["data"]).parent / "settings.txt")}
    log = open(data.parent / "noaddons-server.log", "a")
    proc = subprocess.Popen(["java", "-cp", classes(), "pixelstudios.Main"], cwd=ROOT, env=env, stdout=log, stderr=subprocess.STDOUT, start_new_session=True)
    try:
        wait(lambda: call_on(port, "GET", "/api/state")[0] == 200 or proc.poll() is not None, "no-add-ons server start", 120)
        st2, s2 = call_on(port, "GET", "/api/state")
        assert s2["addons"] == [], s2["addons"]
        stc, d = call_on(port, "POST", "/api/voice-studio/render", {"pieces": []})
        d = json.loads(d) if isinstance(d, str) else d
        assert stc == 404 and "isn't installed" in d["error"], (stc, d)
        for method, path in (("GET", "/api/commons/search?q=moon"), ("GET", "/api/openverse/search?q=flute"), ("GET", "/api/lottie/search?q=cat"), ("POST", "/api/videos/commons")):
            stc, d = call_on(port, method, path, {} if method == "POST" else None)
            d = json.loads(d) if isinstance(d, str) else d
            assert stc == 404, (path, stc, d)
        assert not [g for g in s2["generators"] if g["kind"] == "search"], s2["generators"]
        assert not {x["id"] for x in s2["sites"]} & {"wikimedia-commons", "wikimedia-commons-videos", "openverse", "openverse-images", "lottiefiles"}, "a removed open API keeps its Connections card"
        anim = data / "media" / "images" / "lottie"   # a saved animation is still served without its open API
        anim.mkdir(parents=True, exist_ok=True)
        (anim / "kept.json").write_text("{}")
        assert urllib.request.urlopen(f"http://127.0.0.1:{port}/user-data/media/images/lottie/kept.json").status == 200
        for method, path in (("POST", "/api/agent-scripts"), ("POST", "/api/agent-scripts/refresh")):
            stc, d = call_on(port, method, path, {"title": "x"})
            d = json.loads(d) if isinstance(d, str) else d
            assert stc == 404 and d["error"].startswith("Agent autopilot cannot connect.") and d["error"].endswith("Ask the administrator."), (path, stc, d)
        assert "agent_scripts" not in s2["config"], s2["config"]
        for path in ("/api/docs/agents", "/api/agent-scripts"):
            stc, d = call_on(port, "GET", path)
            d = json.loads(d) if isinstance(d, str) else d
            assert stc == 404 and d["error"].startswith("Agent autopilot cannot connect.") and d["error"].endswith("Ask the administrator."), (stc, d)
        for path in ("/api/instructions/samples", "/api/styles/samples"):
            stc, d = call_on(port, "GET", path)
            assert stc == 200 and (json.loads(d) if isinstance(d, str) else d)["samples"] == [], (path, stc, d)
        stc, pr = call_on(port, "POST", "/api/projects", {"name": "No add-ons", "topic": "t", "site": "kling", "format": "vertical"})
        stc, d = call_on(port, "POST", "/api/projects", {"id": pr["id"], "voices": [{"name": "Deep", "effects": {"voice": {"pitch": 40}}}]})
        d = json.loads(d) if isinstance(d, str) else d
        assert stc == 400 and "pitch" in d["error"], d   # still checked
        stc, d = call_on(port, "POST", "/api/projects", {"id": pr["id"], "voices": [{"name": "Deep", "effects": {"voice": {"pitch": -3, "echo": "room"}}}]})
        assert stc == 200 and d["voices"][0]["effects"] == {"voice": {"pitch": -3, "echo": "room"}}, d   # kept
    finally:
        os.killpg(proc.pid, signal.SIGTERM)
        proc.wait(15)
        log.close()


def t_addons_3d(ctx):
    """2026-12-03: the 3D player and 3D characters add-ons: a model is kept as a picture (poster) with its .glb, served,
    replaced in place, listed; the characters builder bakes a spec into a .glb (cached by its hash) and keeps the spec."""
    st = state()
    by = {a["id"]: a for a in st.get("addons", [])}
    assert {"3d-player", "3d-characters"} <= set(by) and not by["3d-player"].get("problem") and not by["3d-characters"].get("problem"), st.get("addons")
    assert by["3d-player"]["scripts"] == ["/addons/3d-player/page/runtime/three-loader.js", "/addons/3d-player/page/runtime/skeleton-names.js", "/addons/3d-player/page/runtime/face-and-keys.js", "/addons/3d-player/page/runtime/wearables.js", "/addons/3d-player/page/runtime/model.js", "/addons/3d-player/page/runtime/orbit.js", "/addons/3d-player/page/runtime/scene-driver.js", "/addons/3d-player/page/3d-player.js", "/addons/3d-player/page/prop-form.js", "/addons/3d-player/page/prop-draw.js"], by["3d-player"]["scripts"]
    base = f"http://127.0.0.1:{PORT}"
    for u in by["3d-player"]["scripts"] + by["3d-characters"]["scripts"] + ["/addons/3d-player/page/vendor/three.module.js", "/addons/3d-player/page/vendor/GLTFLoader.js", "/addons/3d-player/page/vendor/BufferGeometryUtils.js"]:
        assert urllib.request.urlopen(base + u).status == 200, u
    for bad in ("/addons/3d-player/server/Player3dAddOn.java", "/addons/3d-characters/user-data/makehuman-source/makehuman-master/LICENSE.md"):
        try: urllib.request.urlopen(base + bad); raise AssertionError("served " + bad)   # (its server code and its MakeHuman data are never served)
        except urllib.error.HTTPError as e: assert e.code in (404, 403), (bad, e.code)
    glb = make_test_glb(ctx)
    if not glb:
        return
    ctx["glb3d"] = glb
    # (2026-12-03) the 3D player brings ready movements to the catalog; they can't be changed or have their names taken
    mv = {m["id"]: m for m in state()["movements"]}
    assert {"m3d-walk-right", "m3d-run-left", "m3d-bow", "m3d-fist", "m3d-wink"} <= set(mv) and mv["m3d-walk-right"]["builtin"], list(mv)
    assert any(s["part"] == "body" for s in mv["m3d-walk-right"]["steps"]) and mv["m3d-bow"]["once"]
    # (2026-12-03) gestures, faces and body moves; only the three named ones move the chest, seat or pelvis (the player plays those
    # on a character built grown up and on nobody else)
    assert {"m3d-nod-yes", "m3d-shake-no", "m3d-smile", "m3d-explain", "m3d-namaste", "m3d-clap", "m3d-salute", "m3d-kick", "m3d-kneel", "m3d-dance",
            "m3d-pec-bounce", "m3d-pelvic", "m3d-walk-pretty"} <= set(mv), sorted(i for i in mv if i.startswith("m3d"))
    soft = re.compile(r"^(breast-[lr]|seat-[lr]|pelvis)$")
    assert {i for i, m in mv.items() if any(soft.match(s["part"]) for s in m.get("steps", []))} == {"m3d-pec-bounce", "m3d-pelvic", "m3d-walk-pretty"}
    assert {"breast-l", "seat-r", "pelvis"} <= {a["id"] for a in state()["aspects"]}
    assert "&& !grown) continue;" in "".join(p.read_text() for p in sorted((ROOT / "user-additional-features" / "3d player" / "page" / "runtime").glob("*.js")))   # (the drawing loop: needs a screen to run)
    node = shutil.which("node")
    if node:   # the player's rules run for real: who is grown up, walking in, sounds
        with tempfile.NamedTemporaryFile("w", suffix=".json", delete=False) as f:
            json.dump(state()["movements"], f)
        r = subprocess.run([node, str(ROOT / "tests/p3_plan.js"), f.name], capture_output=True, text=True, timeout=60)
        os.unlink(f.name)
        assert r.returncode == 0, r.stderr[-1500:]
    else:
        skip("the 3D player's rules (no node)")
    # (2026-12-04) a movement may have 24 steps, so every built-in one can be duplicated to change
    for m in [m for m in mv.values() if m["id"].startswith("m3d-")]:
        copy = ok("/api/movements", {"from": m["id"], "name": "TEST copy", "type": "3d", "steps": m["steps"], "when": m["when"]})
        ok("/api/movements/" + copy["id"], method="DELETE")
    assert call("POST", "/api/movements", {"name": "TEST long", "steps": [{"part": "head", "kind": "nod"}] * 25})[0] == 400
    assert call("DELETE", "/api/movements/m3d-bow")[0] == 400
    assert call("POST", "/api/movements", {"name": "Bow", "steps": [{"part": "head", "kind": "nod"}]})[0] == 400
    keyed = {"name": "TEST 3d swing", "steps": [{"part": "index-l", "kind": "keys", "keys": [{"at": 0, "swing": -20}, {"at": 1, "twist": 15}]}]}
    own = ok("/api/movements", keyed)   # keys may carry swing and twist
    assert own["steps"][0]["keys"][0]["swing"] == -20, own
    assert call("POST", "/api/movements", {"name": "TEST bad", "steps": [{"part": "head", "kind": "keys", "keys": [{"at": 0, "swing": 900}, {"at": 1}]}]})[0] == 400
    ok("/api/movements/" + own["id"], method="DELETE")
    # upload: only a model, only a real one
    assert call("POST", "/api/3d-player/upload", raw=b"hello", headers={"X-Filename": "notes.txt"})[0] == 400
    assert call("POST", "/api/3d-player/upload", raw=b"not really a model file", headers={"X-Filename": "fake.glb"})[0] == 400
    ext = b'{"asset":{"version":"2.0"},"buffers":[{"uri":"model.bin","byteLength":4}]}'
    st_, d = call("POST", "/api/3d-player/upload", raw=ext, headers={"X-Filename": "outside.gltf"})
    assert st_ == 400 and "one .glb" in d["error"], d
    up = ok_raw("/api/3d-player/upload?name=Box%20man", glb)
    assert up["file"].startswith("media/images/models/box-man-") and up["file"].endswith(".glb") and up["bytes"] == glb.stat().st_size, up
    assert urllib.request.urlopen(base + "/user-data/" + up["file"]).read(4) == b"glTF"   # served, nothing else in that folder
    # a model is a picture: its poster; one more field, model
    png = "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg=="
    for bad in ({"name": "", "file": up["file"], "poster": png}, {"name": "X", "file": "media/images/models/../../../settings.txt", "poster": png},
                {"name": "X", "file": up["file"], "poster": "data:image/png;base64,AAAA"}, {"name": "X", "file": up["file"], "poster": "nope"}):
        assert call("POST", "/api/3d-player/models", bad)[0] == 400, bad
    im = ok("/api/3d-player/models", {"name": "Box man", "file": up["file"], "poster": png, "meta": {"joints": ["head"], "aspect": 0.6}})
    assert im["model"] == up["file"] and im["kind"] == "picture" and im["url"].endswith(".png") and "3d" in im["tags"] and im["model_meta"]["aspect"] == 0.6, im
    assert urllib.request.urlopen(base + "/" + im["url"]).read(4) == b"\x89PNG"
    assert [m["id"] for m in ok("/api/3d-player/models", method="GET")["models"]] == [im["id"]]
    # made again (✎ Edit): the same picture, new files; the old ones are gone
    up2 = ok_raw("/api/3d-player/upload?name=Box%20man%202", glb)
    im2 = ok("/api/3d-player/models", {"id": im["id"], "name": "Renamed", "file": up2["file"], "poster": png, "rename": True})
    assert im2["id"] == im["id"] and im2["model"] == up2["file"] and im2["name"] == "Renamed" and im2["url"] != im["url"], im2
    for gone in ("/user-data/" + up["file"], "/" + im["url"]):
        try: urllib.request.urlopen(base + gone); raise AssertionError("still there: " + gone)
        except urllib.error.HTTPError as e: assert e.code in (404, 403), (gone, e.code)
    assert call("POST", "/api/3d-player/models", {"id": "img-nope", "name": "X", "file": up2["file"], "poster": png})[0] == 404
    # (2026-12-03) another view angle: the same .glb with a new poster keeps the model's file, and the angle is kept
    turned = ok("/api/3d-player/models", {"id": im["id"], "name": "Renamed", "file": up2["file"], "poster": png, "meta": {"view": {"turn": 35, "tilt": 20, "spin": 8}, "aspect": 1.4}})
    assert turned["model"] == up2["file"] and turned["model_meta"]["view"] == {"turn": 35, "tilt": 20, "spin": 8} and turned["url"] != im2["url"], turned
    # (2026-12-10) agents look at a model from any angle: look.html is served, and look.mjs saves the picture (Chrome and node)
    assert urllib.request.urlopen(f"http://127.0.0.1:{PORT}/addons/3d-player/page/look.html").status == 200
    node = shutil.which("node")
    if node and Path(CHROME).exists():
        shot = Path(tempfile.mkdtemp()) / "look.png"
        look = lambda *a: subprocess.run([node, str(ROOT / "user-additional-features/3d player/tools/look.mjs"), *a], env={**os.environ, "PIXEL_STUDIOS_PORT": str(PORT)}, capture_output=True, text=True, timeout=150)
        r = look(turned["id"], "front,top,45:-30", str(shot))
        assert r.returncode == 0 and shot.read_bytes()[:4] == b"\x89PNG" and shot.stat().st_size > 2000, (r.stdout + r.stderr)[-800:]
        r = look(turned["id"], "sideways", str(shot))
        assert r.returncode == 1 and "isn't a view" in r.stderr, (r.returncode, r.stdout + r.stderr)
        shutil.rmtree(shot.parent)
    else:
        skip("looking at a model from an angle (no Google Chrome or node)")
    assert urllib.request.urlopen(base + "/user-data/" + up2["file"]).read(4) == b"glTF"
    ids = {m["id"] for m in state()["movements"]}
    assert {"m3d-obj-spin", "m3d-obj-bob", "m3d-obj-pulse", "m3d-obj-shake"} <= ids, sorted(i for i in ids if i.startswith("m3d"))
    # the characters builder: the sliders, then a body baked from a spec (the same spec twice: the same file). It needs
    # MakeHuman's data (downloaded once into the add-on's user-data, which a scratch copy leaves out): skipped, said, without it
    spec = {"name": "Test", "sliders": {"gender": 1, "age": 30, "height": 0.6}, "colors": {"skin": "#c68642"}, "pieces": [{"piece": "crown", "color": "#e8b923"}]}
    if (ROOT / "user-additional-features" / "3d player" / "user-accessible-features" / "3d characters" / "user-data" / "makehuman-source").is_dir():
        cat = ok("/api/3d-characters/catalog", method="GET")
        assert len(cat["details"]) > 150 and {"belt", "crown"} <= set(cat["pieces"]) and not any(d["group"] == "genitals" for d in cat["details"]), len(cat["details"])
        assert call("POST", "/api/3d-characters/build", {})[0] == 400
        b1 = ok("/api/3d-characters/build", {"spec": spec})
        assert b1["file"].startswith("media/images/models/previews/") and b1["bytes"] > 500_000, b1
        assert urllib.request.urlopen(base + "/user-data/" + b1["file"]).read(4) == b"glTF"
        raw = urllib.request.urlopen(base + "/user-data/" + b1["file"]).read()
        gl = json.loads(raw[20:20 + struct.unpack("<I", raw[12:16])[0]])
        names = gl["meshes"][0]["extras"]["targetNames"]
        if len(names) > 6:   # the packs' data is there: every face shape by itself, kept sparse
            assert {"blink", "mouthOpen", "f-eye-closure-l", "f-eyebrows-up-r", "f-mouth-pursing"} <= set(names) and len(names) >= 38, names
            assert "sparse" in gl["accessors"][gl["meshes"][0]["primitives"][0]["targets"][0]["POSITION"]]
        assert ok("/api/3d-characters/build", {"spec": spec})["file"] == b1["file"]
        assert ok("/api/3d-characters/build", {"spec": {**spec, "sliders": {**spec["sliders"], "gender": 0}}})["file"] != b1["file"]
    else:
        skip("the 3D characters builder (no MakeHuman data in user-additional-features/3d player/user-accessible-features/3d characters/user-data/makehuman-source)")
    sp = ok("/api/3d-characters/spec", {"id": im["id"], "spec": spec})
    assert sp["character_spec"]["sliders"]["age"] == 30 and "3d character" in sp["tags"], sp
    assert call("POST", "/api/3d-characters/spec", {"id": "img-nope", "spec": spec})[0] == 404
    assert sp["source"] == "3d characters", sp   # (2026-12-03) a built character says where it came from
    # a variant of a 3D character: its own model and spec; as the default it takes them along; deleted, its model goes
    up3 = ok_raw("/api/3d-player/upload?name=Armoured", glb)
    vim = ok("/api/3d-player/models", {"id": im["id"], "variant": "new", "name": "Armoured", "file": up3["file"], "poster": png})
    v = next(x for x in vim["variants"] if x["name"] == "Armoured")
    assert v["model"] == up3["file"] and vim["model"] == up2["file"], vim
    vim = ok("/api/3d-characters/spec", {"id": im["id"], "variant": v["id"], "spec": {**spec, "name": "Armoured"}})
    v = next(x for x in vim["variants"] if x["id"] == v["id"])
    assert v["character_spec"]["name"] == "Armoured" and v["source"] == "3d characters", v
    assert call("POST", "/api/3d-player/models", {"id": im["id"], "variant": "v-nope", "name": "X", "file": up3["file"], "poster": png})[0] == 404
    swapped = ok(f"/api/images/{im['id']}/variants/{v['id']}/default")
    assert swapped["model"] == up3["file"] and swapped["character_spec"]["name"] == "Armoured", swapped
    other = swapped["variants"][0]
    assert other["model"] == up2["file"] and other["character_spec"]["name"] == "Test", other
    back = ok(f"/api/images/{im['id']}/variants/{other['id']}/default")
    assert back["model"] == up2["file"], back
    arm = back["variants"][0]
    ok(f"/api/images/{im['id']}/variants/{arm['id']}", method="DELETE")
    try: urllib.request.urlopen(base + "/user-data/" + up3["file"]); raise AssertionError("a deleted variant's model is still there")
    except urllib.error.HTTPError as e: assert e.code in (404, 403), e.code
    ok(f"/api/images/{im['id']}", method="DELETE")
    try: urllib.request.urlopen(base + "/user-data/" + up2["file"]); raise AssertionError("the deleted picture's model is still there")   # its .glb goes with it
    except urllib.error.HTTPError as e: assert e.code in (404, 403), e.code
    x = next(i for i in ok("/api/bin", method="GET")["items"] if i["meta"].get("id") == im["id"])
    ok("/api/bin/restore", {"ids": [x["id"]]})
    assert urllib.request.urlopen(base + "/user-data/" + up2["file"]).read(4) == b"glTF"   # and comes back with it
    ok(f"/api/images/{im['id']}", method="DELETE")


def player_variant(ctx, name, keep, check):
    """The studio built (run.sh) with the 3D player, and of its nested add-ons only the ones named in keep, on fresh data;
    check(port, state) while it runs. (2026-12-09: each nested add-on must drop out cleanly when its folder is gone.)"""
    base = Path(ctx["data"]).parent / ("player-" + name)
    addons, app, data = base / "addons", base / "app", base / "data"
    real = ROOT / "user-additional-features" / "3d player"
    shutil.copytree(real, addons / "3d player", ignore=shutil.ignore_patterns("user-accessible-features", "user-data"))
    for k in keep:
        shutil.copytree(real / "user-accessible-features" / k, addons / "3d player" / "user-accessible-features" / k, ignore=shutil.ignore_patterns("user-data"))
    app.mkdir(parents=True)
    shutil.copytree(ROOT / "src", app / "src")
    shutil.copy(ROOT / "run.sh", app / "run.sh")
    data.mkdir()
    port = 8781
    if call_on(port, "GET", "/api/state")[0] != 0:
        raise AssertionError(f"port {port} is busy")
    env = {**os.environ, "PIXEL_STUDIOS_CLASSES": str(app / "build/classes"), "PIXEL_STUDIOS_ADDONS": str(addons), "PIXEL_STUDIOS_APP": str(ROOT), "PIXEL_STUDIOS_DATA": str(data),
           "PIXEL_STUDIOS_PORT": str(port), "PIXEL_STUDIOS_SETTINGS": str(Path(ctx["data"]).parent / "settings.txt")}
    subprocess.run([str(app / "run.sh"), "--build-only"], env=env, check=True, capture_output=True, timeout=300)
    log = open(base / "server.log", "w")
    proc = subprocess.Popen(["java", "-cp", str(app / "build/classes"), "pixelstudios.Main"], cwd=ROOT, env=env, stdout=log, stderr=subprocess.STDOUT, start_new_session=True)
    try:
        wait(lambda: call_on(port, "GET", "/api/state")[0] == 200 or proc.poll() is not None, name + " 3D player server start", 120)
        check(port, call_on(port, "GET", "/api/state")[1])
    finally:
        os.killpg(proc.pid, signal.SIGTERM)
        proc.wait(15)
        log.close()
    log_text = (base / "server.log").read_text()
    assert "Exception" not in log_text, log_text[-1500:]
    shutil.rmtree(app, ignore_errors=True)


def t_movement_maker(ctx):
    """2026-12-09: the 3D player's Movement maker (user-accessible-features/movement maker, BoneDry in the page): a nested add-on,
    its files served (not its server code), eight built-in clip movements, the importer and the maker run for real (node), and
    without its folder there are no clips and no scripts."""
    st = state()
    by = {a["id"]: a for a in st.get("addons", [])}
    assert "movement-maker" in by and not by["movement-maker"].get("problem"), list(by)
    assert by["movement-maker"]["scripts"] == ["/addons/movement-maker/page/clip-retarget.js", "/addons/movement-maker/page/bonedry-web.js", "/addons/movement-maker/page/movement-maker.js"], by["movement-maker"]["scripts"]
    base = f"http://127.0.0.1:{PORT}"
    for u in by["movement-maker"]["scripts"] + ["/addons/movement-maker/wasm/bonedry.wasm", "/addons/movement-maker/clips/starter-clips.json"]:
        assert urllib.request.urlopen(base + u).status == 200, u
    for bad in ("/addons/movement-maker/server/MovementMakerAddOn.java", "/addons/movement-maker/user-data/x"):
        try: urllib.request.urlopen(base + bad); raise AssertionError("served " + bad)
        except urllib.error.HTTPError as e: assert e.code in (404, 403), (bad, e.code)
    mv = {m["id"]: m for m in st["movements"]}
    clip_ids = {"m3d-clip-" + n for n in ("run", "jump", "dodge-roll", "crouch-walk", "sword-swing", "hit-react", "idle-breathe", "gentle-walk")}
    assert clip_ids <= set(mv) and all(mv[i]["builtin"] and mv[i]["type"] == "3d" and "clip" in mv[i]["tags"] for i in clip_ids), sorted(clip_ids - set(mv))
    assert all(mv[i].get("once") for i in ("m3d-clip-jump", "m3d-clip-dodge-roll", "m3d-clip-sword-swing", "m3d-clip-hit-react")) and not any(mv[i].get("once") for i in ("m3d-clip-run", "m3d-clip-crouch-walk", "m3d-clip-idle-breathe", "m3d-clip-gentle-walk"))
    assert call("DELETE", "/api/movements/m3d-clip-run")[0] == 400
    node = shutil.which("node")
    if node:
        r = subprocess.run([node, str(ROOT / "user-additional-features/3d player/user-accessible-features/movement maker/tests/movement_maker_test.mjs")], capture_output=True, text=True, timeout=180)
        assert r.returncode == 0, (r.stdout + r.stderr)[-1500:]
    else:
        skip("the movement maker's importer and generators (no node)")

    def alone(port, state_):
        ids = {a["id"] for a in state_.get("addons", [])}
        assert "3d-player" in ids and not ids & {"movement-maker", "prop-maker", "sculta-prop-maker"}, ids
        assert not any(m["id"].startswith("m3d-clip-") for m in state_["movements"]) and any(m["id"] == "m3d-walk-right" for m in state_["movements"])
        scripts = next(a for a in state_["addons"] if a["id"] == "3d-player")["scripts"]
        assert not any("movement" in x for x in scripts), scripts
    player_variant(ctx, "alone", [], alone)
