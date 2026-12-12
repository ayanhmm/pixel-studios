#!/usr/bin/env python3
"""Black-box tests for Pixel Studios's HTTP API.

They start the studio on a throwaway data folder and port, with stand-in Instagram and Google/YouTube servers
that behave the way Meta's and Google's docs describe, and check every feature through the API and the files.
They were written against the original Python backend and prove the Java rewrite behaves the same.

    python3 tests/api_test.py                     # every group
    python3 tests/api_test.py basics projects     # only some groups

Needs: Python 3.9+ (standard library), ffmpeg/ffprobe, macOS xattr. Never touches user-data/ or real accounts.
"""
import argparse
import atexit
import os
import shutil
import signal
import socket
import subprocess
import sys
import tempfile
import threading
import time
import traceback
from http.server import ThreadingHTTPServer
from pathlib import Path

from helpers.base import (
    CHUNK,
    CM_PORT,
    FakeCommons,
    FakeGoogle,
    FakeInstagram,
    FakeLottie,
    FakeOpenverse,
    G_PORT,
    IG_PORT,
    LT_PORT,
    Mock,
    OV_PORT,
    PORT,
    ROOT,
    RUNNING,
    SERVERS,
    SKIPPED,
    call,
    make_video,
    wait)
from helpers.shared_2 import AP_REMOTE, _remove_mine, _sweep_old_temp, built, seed_old_layout
from order import GROUPS


atexit.register(_remove_mine)


def _pick(a):
    """--changed / --files: the groups that run the changed code (tests/test-map.json), with the reasons printed."""
    import testmap
    stamp = testmap.read_stamp()
    if a.files:
        paths = _files_of(a.files)
    elif stamp is None:
        print("No record of a passing run yet (build/test-stamp.json), so everything runs this once; later --changed runs only what changed.")
        return list(GROUPS)
    else:
        paths = testmap.changed_since(stamp)
    if not paths:
        print("Nothing changed since the last passing run.")
        return []
    due = testmap.full_due(stamp) if (a.changed and stamp) else None
    if due:
        print(f"{len(paths)} changed file{'s' if len(paths) != 1 else ''}; the whole suite is due ({due}), so everything runs.")
        return list(GROUPS)
    try:
        m = testmap.load_map()
    except (OSError, ValueError):
        print("No test map (tests/test-map.json), so everything runs. Build it with tests/make_test_map.py.")
        return list(GROUPS)
    problems = testmap.check(m, list(GROUPS))
    picked, why, by_hand = testmap.pick(m, paths, stamp)
    print(f"{len(paths)} changed file{'s' if len(paths) != 1 else ''}:")
    for p, what, reason in why:
        print(f"  {p}\n      -> {what}" + (f"  ({reason})" if reason else ""))
    if problems:
        print("The test map is out of date, so everything runs (rebuild it with tests/make_test_map.py):\n  " + "\n  ".join(problems[:10]))
        return list(GROUPS)
    if picked == testmap.ALL:
        print("So everything runs.")
        return list(GROUPS)
    groups = [g for g in GROUPS if g in picked]
    print(f"So {len(groups)} of {len(GROUPS)} groups run: {' '.join(groups) or '(none)'}")
    if by_hand:
        print("No test reaches " + ", ".join(by_hand) + ": check those by hand.")
    return groups


def _trace(msg):
    """Only while tests/make_test_map.py builds the map: tells its tracer (tests/MapTracer.java) which group starts now."""
    spec = os.environ.get("PIXEL_STUDIOS_TEST_TRACE")
    if not spec:
        return
    with socket.create_connection(("127.0.0.1", int(spec.split(",")[1])), timeout=30) as s:
        s.sendall((msg + "\n").encode())
        s.recv(16)


def main():
    if os.environ.get("PIXEL_STUDIOS_TEST_TRACE"):   # every java the tests start dials in to the map maker's tracer
        os.environ["JDK_JAVA_OPTIONS"] = ("-agentlib:jdwp=transport=dt_socket,server=n,suspend=y,address=127.0.0.1:"
                                          + os.environ["PIXEL_STUDIOS_TEST_TRACE"].split(",")[0])
    ap = argparse.ArgumentParser()
    ap.add_argument("--server", default="java", choices=SERVERS)
    ap.add_argument("--keep", action="store_true", help="keep the temp folder")
    ap.add_argument("--changed", action="store_true", help="run only the groups that run what changed since the last passing run")
    ap.add_argument("--files", nargs="+", metavar="FILE", help="run only the groups that run these files")
    ap.add_argument("--list", action="store_true", help="with --changed or --files: only say which groups would run")
    ap.add_argument("--full", action="store_true", help="run the whole suite (what --changed does by itself every 7 days or 10 runs)")
    ap.add_argument("groups", nargs="*")
    a = ap.parse_args()
    import testmap
    full = a.full or not (a.changed or a.files or a.groups)
    before = testmap.make_stamp(testmap.tracked()) if (full or a.changed) else None   # what this run tests, if it passes
    if a.files and not a.full:
        before = testmap.make_stamp(_files_of(a.files), testmap.read_stamp())
    groups = list(GROUPS) if a.full else _pick(a) if (a.changed or a.files) else (a.groups or list(GROUPS))
    if a.list or not groups:
        if not groups and before and not a.list:
            _save_stamp(before, False, False)
        sys.exit(0)
    _sweep_old_temp()
    if _up():   # something else is on the test port: the tests would talk to it instead of their own server
        sys.exit(f"Port {PORT} is already in use (another Pixel Studios?). Stop it, then run the tests again.")
    tmp = Path(tempfile.mkdtemp(prefix="pixelstudios-test-"))
    data, extra = tmp / "data", tmp / "watch"
    extra.mkdir()
    if "migration" in groups:
        seed_old_layout(data)
    settings = (ROOT / "settings.txt").read_text()
    for k, v in {"graphApi": f"http://127.0.0.1:{IG_PORT}", "graphUpload": f"http://127.0.0.1:{IG_PORT}/up",
                 "googleAuth": f"http://127.0.0.1:{G_PORT}/auth", "googleToken": f"http://127.0.0.1:{G_PORT}/token",
                 "googleRevoke": f"http://127.0.0.1:{G_PORT}/revoke", "youtubeApi": f"http://127.0.0.1:{G_PORT}/yt",
                 "youtubeUpload": f"http://127.0.0.1:{G_PORT}/upload", "youtubeThumbnail": f"http://127.0.0.1:{G_PORT}/thumb", "openverseApi": f"http://127.0.0.1:{OV_PORT}/v1",
                 "commonsApi": f"http://127.0.0.1:{CM_PORT}/w/api.php", "wikidataApi": f"http://127.0.0.1:{CM_PORT}/wikidata", "lottieApi": f"http://127.0.0.1:{LT_PORT}/graphql"}.items():
        found = any(line.split("=")[0].strip() == k for line in settings.splitlines())
        settings = "\n".join(f"{k} = {v}" if line.split("=")[0].strip() == k else line for line in settings.splitlines())
        if not found:   # an add-on's own address (the open APIs'): a line here wins over its folder's, so no test goes outside
            settings += f"\n{k} = {v}"
    (tmp / "settings.txt").write_text(settings)
    videos = {"tall": make_video(tmp / "tall.mp4", 720, 1280, 3, audio=True, rate=24),
              "wide": make_video(tmp / "wide.mp4", 1280, 720, 3, audio=False, rate=25)}
    Mock.reset()
    snd = tmp / "ov.mp3"
    subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", "sine=frequency=440:duration=2", "-c:a", "libmp3lame", str(snd)], check=True)
    FakeOpenverse.SOUND = snd.read_bytes()
    aif = tmp / "ov.aif"
    subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", "sine=frequency=660:duration=2", str(aif)], check=True)
    FakeOpenverse.AIFF = aif.read_bytes()
    png = tmp / "cm.png"
    subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", "color=c=red:s=300x400", "-frames:v", "1", str(png)], check=True)
    FakeCommons.PNG = png.read_bytes()
    FakeCommons.VIDEO = videos["wide"].read_bytes()
    FakeLottie.PNG = FakeCommons.PNG
    for port, h in ((IG_PORT, FakeInstagram), (G_PORT, FakeGoogle), (OV_PORT, FakeOpenverse), (CM_PORT, FakeCommons), (LT_PORT, FakeLottie)):
        threading.Thread(target=ThreadingHTTPServer(("127.0.0.1", port), h).serve_forever, daemon=True).start()
    built = Path(tempfile.mkdtemp(prefix="pixelstudios-test-classes-"))
    atexit.register(shutil.rmtree, built, True)   # gone even after Ctrl+C
    os.environ["PIXEL_STUDIOS_CLASSES"] = str(built / "classes")   # (code review 2026-12-08 #4) never the real build/classes
    env = {**os.environ, "PIXEL_STUDIOS_DATA": str(data), "PIXEL_STUDIOS_PORT": str(PORT), "PIXEL_STUDIOS_AUTOPILOT_REMOTE_PORTS": str(AP_REMOTE),   # (test-only: that stand-in counts as a paid online provider)
           "PIXEL_STUDIOS_SETTINGS": str(tmp / "settings.txt"), "PIXEL_STUDIOS_CHUNK": str(CHUNK), "PIXEL_STUDIOS_FAST_SCHEDULE": "1", "PIXEL_STUDIOS_RATE_WAIT": "1", "PIXEL_STUDIOS_STALL_MS": "1500", "PIXEL_STUDIOS_PREP_STUCK_MS": "5000", "PIXEL_STUDIOS_STALLED_FAIL_MS": "7000"}
    log = open(tmp / "server.log", "w")
    proc = subprocess.Popen(SERVERS[a.server], cwd=ROOT, env=env, stdout=log, stderr=subprocess.STDOUT, start_new_session=True)
    passed, failed = [], []
    try:
        if os.environ.get("PIXEL_STUDIOS_TEST_TRACE"):   # building the map: start-up ends when the port opens (server.start() is the last step)
            wait(lambda: _listening() or proc.poll() is not None, "server port", 300)
            _trace("GROUP _ready")
        wait(lambda: _up() or proc.poll() is not None, "server start", 120)
        if proc.poll() is not None:
            raise SystemExit("The server stopped while starting:\n" + (tmp / "server.log").read_text()[-3000:])
        ctx = {"data": data.resolve(), "videos": videos, "extra_watch": extra}
        for g in groups:
            t0 = time.time()
            RUNNING[0], had = g, len(SKIPPED)
            _trace("GROUP " + g)
            try:
                GROUPS[g](ctx)
                passed.append(g)
                left = len(SKIPPED) - had
                print(f"  PASS  {g}  ({time.time() - t0:.1f}s" + (f", {left} part{'s' if left > 1 else ''} skipped)" if left else ")"))
            except Exception:  # noqa: BLE001
                failed.append(g)
                print(f"  FAIL  {g}\n" + "".join("        " + l for l in traceback.format_exc().splitlines(True)))
    finally:
        _trace("GROUP _shutdown")
        try:
            os.killpg(proc.pid, signal.SIGTERM)
        except (ProcessLookupError, PermissionError):
            pass   # it already stopped (for example a build error, shown in the log below)
        proc.wait(10)
        log.close()
        _trace("END")
        if failed:
            print("\n--- server log (last 40 lines) ---\n" + "\n".join((tmp / "server.log").read_text().splitlines()[-40:]))
        shutil.rmtree(built, ignore_errors=True)
        _remove_mine()
        if not a.keep and not failed:
            shutil.rmtree(tmp, ignore_errors=True)
        else:
            print(f"(test files kept in {tmp})")
    if before and not failed:   # --changed compares against this
        _save_stamp(before, set(passed) >= set(GROUPS), a.changed)
    skipped = SKIPPED
    print(f"\n{a.server}: {len(passed)} passed, {len(failed)} failed" + (f", {len(skipped)} part{'s' if len(skipped) > 1 else ''} skipped:\n" + "\n".join("  - " + x for x in skipped) if skipped else ""))
    sys.exit(1 if failed else 0)


def _save_stamp(st, was_full, counted):
    """The stamp, with when the whole suite last passed and how many --changed runs since (for "once in a while")."""
    import testmap
    old = testmap.read_stamp() or {}
    st["last_full"] = time.time() if was_full else old.get("last_full")
    st["changed_runs"] = 0 if was_full else old.get("changed_runs", 0) + (1 if counted else 0)
    testmap.write_stamp(st)


def _files_of(names):
    out = []
    for f in names:
        p = Path(f).resolve() if Path(f).exists() else ROOT / f
        try:
            out.append(p.resolve().relative_to(ROOT).as_posix())
        except ValueError:
            out.append(f)
    return out


def _listening():
    try:
        socket.create_connection(("127.0.0.1", PORT), timeout=1).close()
        return True
    except OSError:
        return False


def _up():
    try:
        return call("GET", "/api/state", timeout=2)[0] == 200
    except Exception:  # noqa: BLE001
        return False


if __name__ == "__main__":
    main()
