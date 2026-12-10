"""Test groups: backup."""
import json
import subprocess

from helpers.base import call, new_reel, ok, state
from helpers.shared_2 import _tmpdir, import_and_wait


# run in this order: migration reads the old data before later groups change it
def t_backup(ctx):
    """Back up projects (videos, pictures, extras, sealed sign-ins) as one zip, and bring them back without replacing anything."""
    import io, zipfile
    data = ctx["data"]
    p = ok("/api/projects", {"name": "Backup Test", "site": "kling"})
    r = new_reel(p["id"], "Kept safe", ("a fox",))
    import_and_wait(r, 0, ctx["videos"]["tall"])
    # (code review 2026-12-08 #1) a voice and a sound effect: Catalog entries the backup must carry
    bk_wav = _tmpdir("ps-bk-") / "v.wav"
    subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", "sine=frequency=300:duration=1", str(bk_wav)], check=True)
    cid0 = r["clips"][0]["id"]
    st, vo = call("POST", f"/api/reels/{r['id']}/clips/{cid0}/voice/upload", raw=bk_wav.read_bytes(), headers={"X-Filename": "v.wav"})
    assert st == 200, vo
    voice_id = vo["clip"]["voice"]["audio"]
    st, fx = call("POST", "/api/audio/upload?kind=effect&name=TEST%20backup%20sound", raw=bk_wav.read_bytes(), headers={"X-Filename": "fx.wav"})
    assert st == 200, fx
    ok(f"/api/reels/{r['id']}/clips/{cid0}", {"sfx": [{"audio": fx["id"], "when": "start"}]})
    catalog = {a["id"]: a for a in state()["audio"] if a["id"] in (voice_id, fx["id"])}
    assert len(catalog) == 2, catalog
    # obviously fake sign-ins, only in this throwaway folder
    fakes = {data / "accounts" / "instagram" / "ig-abc123.json":
             json.dumps({"_v": 1, "id": "ig-abc123", "name": "Fake", "ig_user_id": "111", "access_token": "test-not-real"}).encode(),
             data / "accounts" / "youtube" / "yt-def456.json":
             json.dumps({"_v": 1, "id": "yt-def456", "refresh_token": "test-not-real-refresh", "access_token": "test-not-real"}).encode()}
    client = data / "youtube-client.json"
    if not client.exists():
        fakes[client] = json.dumps({"_v": 1, "client_id": "test-not-real.apps.googleusercontent.com", "client_secret": "test-not-real"}).encode()
    for f, b in fakes.items():
        f.parent.mkdir(parents=True, exist_ok=True)
        f.write_bytes(b)
    try:
        n_ig = len(list((data / "accounts" / "instagram").glob("*.json")))
        n_yt = len(list((data / "accounts" / "youtube").glob("*.json")))
        for body in ({"projects": [p["id"]], "connections": True}, {"projects": [p["id"]], "connections": True, "passphrase": "short"},
                     {"projects": ["no-such-project"]}, {}):
            st, d = call("POST", "/api/backup/export", body)
            assert st == 400, (body, st, d)
        d = ok("/api/backup/export", {"projects": [p["id"]], "connections": True, "passphrase": "correct horse 123"})
        assert d["name"].startswith("Pixel Studios backup ") and d["name"].endswith(".zip") and d["file"] == "work/exports/" + d["name"], d
        assert d["projects"] == 1 and d["videos"] == 1 and d["connections"] == n_ig + n_yt and d["size"] > 1000, d
        zipbytes = (data / d["file"]).read_bytes()
        assert b"test-not-real" not in zipbytes, "a sign-in left the studio unsealed"
        z = zipfile.ZipFile(io.BytesIO(zipbytes))
        names = z.namelist()
        man = json.loads(z.read("backup.json"))
        assert b"test-not-real" not in z.read("backup.json")
        assert man["app"] == "Pixel Studios" and man["_v"] == 1 and man["projects"] == [p["id"]] and man["videos"] == [r["id"]], man
        assert man["connections"] is True and man["connections_count"] == {"instagram": n_ig, "youtube": n_yt, "google_app": True}, man
        assert man["connections_crypto"]["iterations"] == 210000 and man["connections_crypto"]["cipher"] == "AES-256-GCM"
        assert "connections.enc" in names and f"work/projects/{p['id']}.json" in names and f"work/reels/{r['folder']}/reel.json" in names
        assert any(n.endswith(".mp4") and n.startswith(f"downloads/kling/{r['folder']}/") for n in names), names
        assert not any(n.startswith("accounts/") or n == "youtube-client.json" for n in names), names
        assert not any(n.endswith(".tmp") for n in names)
        for a in catalog.values():   # the voice and the sound: entry and file
            assert f"media/audio/{a['id']}.json" in names and a["url"][len("user-data/"):] in names, (a, names)
            assert p["id"] in man["catalog_users"][a["id"]], man["catalog_users"]
        lite = ok("/api/backup/export", {"projects": [p["id"]], "media": False})   # only the JSON and scripts
        assert lite["name"] != d["name"] and lite["connections"] == 0
        lz = zipfile.ZipFile(data / lite["file"])
        assert not any(n.endswith(".mp4") for n in lz.namelist()) and "connections.enc" not in lz.namelist()
        assert f"work/reels/{r['folder']}/reel.json" in lz.namelist() and json.loads(lz.read("backup.json"))["media"] is False

        # everything goes: the video, the project, its voice and sound, the sign-ins
        ok(f"/api/reels/{r['id']}", method="DELETE")
        ok(f"/api/projects/{p['id']}", method="DELETE")
        for a in catalog.values():
            ok(f"/api/audio/{a['id']}", method="DELETE")
            assert not (data / a["url"][len("user-data/"):]).exists()
        for f in fakes:
            f.unlink()
        assert not any(x["id"] == p["id"] for x in state()["projects"])
        st, _ = call("POST", "/api/backup/inspect", raw=b"not a zip", headers={"X-Filename": "x.zip"})
        assert st == 400
        st, ins = call("POST", "/api/backup/inspect", raw=zipbytes, headers={"X-Filename": "backup.zip"})
        assert st == 200 and ins["projects"] == [{"id": p["id"], "name": "Backup Test", "exists": False, "videos": 1, "new_videos": 1}] and ins["scope"] == "projects" and ins["videos"] == 1, ins
        assert ins["connections"] is True and ins["connections_count"]["instagram"] == n_ig and (data / "work" / "exports" / ".incoming" / f"{ins['token']}.zip").exists()
        st, e = call("POST", "/api/backup/import", {"token": ins["token"], "connections": True, "passphrase": "wrong horse 123"})
        assert st == 400 and e["error"] == "That passphrase doesn't open the sign-ins.", e
        assert not any(x["id"] == p["id"] for x in state()["projects"]), "a wrong passphrase must change nothing"
        st, _ = call("POST", "/api/backup/import", {"token": "0123456789abcdef"})
        assert st == 400
        got = ok("/api/backup/import", {"token": ins["token"], "connections": True, "passphrase": "correct horse 123"})
        assert got["added"]["projects"] == 1 and got["added"]["videos"] == 1 and got["added"]["connections"] == len(fakes), got
        s = state()
        assert any(x["id"] == p["id"] and x["name"] == "Backup Test" for x in s["projects"])
        back = next(x for x in s["reels"] if x["id"] == r["id"])
        assert back["title"] == "Kept safe" and back["clips"][0]["status"] == "ready" and (data / back["clips"][0]["original"]).exists(), back
        for f, b in fakes.items():
            assert f.read_bytes() == b, f
            assert oct(f.stat().st_mode & 0o777) == "0o600", f
        assert any(a["id"] == "ig-abc123" for a in s["accounts"]["instagram"])
        assert got["added"]["catalog"] == 2, got
        back_audio = {a["id"]: a for a in s["audio"]}
        for a in catalog.values():   # the voice and the sound are back in the Catalog, with their files
            assert a["id"] in back_audio and (data / back_audio[a["id"]]["url"][len("user-data/"):]).exists(), a
        assert back["clips"][0]["voice"]["audio"] == voice_id
        again = ok("/api/backup/import", {"token": ins["token"], "connections": True, "passphrase": "correct horse 123"})
        assert all(v == 0 for v in again["added"].values()), again
        kinds = {(x["kind"], x["id"]) for x in again["skipped"]}
        assert ("project", p["id"]) in kinds and ("video", r["id"]) in kinds and ("account", "ig-abc123") in kinds, again

        # a zip with a file outside the studio's folders is refused whole
        bad = io.BytesIO()
        with zipfile.ZipFile(bad, "w") as zb:
            zb.writestr("backup.json", json.dumps({"_v": 1, "app": "Pixel Studios", "projects": [], "videos": [], "files": {"../evil.txt": "extra"}}))
            zb.writestr("../evil.txt", "nope")
        st, ins2 = call("POST", "/api/backup/inspect", raw=bad.getvalue(), headers={"X-Filename": "bad.zip"})
        assert st == 200, ins2
        st, e = call("POST", "/api/backup/import", {"token": ins2["token"]})
        assert st == 400 and not (data.parent / "evil.txt").exists(), e
    finally:
        for f in fakes:
            if f.exists():
                f.unlink()
