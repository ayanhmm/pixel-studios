#!/usr/bin/env python3
"""Reel Studio: a small local web app for making AI videos from free sites and publishing them
to Instagram (Reels) and YouTube (Shorts and normal videos).

Run:  python3 server.py [--open]      then open http://127.0.0.1:<port from settings.txt>
Needs only Python 3.9+ and ffmpeg/ffprobe (Homebrew). No pip packages.

App files (this folder):  server.py, static/, defaults/, settings.txt, README.md, AGENTS.md
User data (ONLY here):     user-data/   (see README "Where your data lives")
"""
import base64
import datetime
import hashlib
import http.client
import json
import mimetypes
import os
import plistlib
import re
import secrets
import shutil
import subprocess
import sys
import threading
import time
import urllib.error
import urllib.parse
import urllib.request
import webbrowser
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

APP = Path(__file__).resolve().parent
STATIC = APP / "static"
DEFAULTS = APP / "defaults"
SETTINGS_TXT = Path(os.environ.get("REEL_STUDIO_SETTINGS") or APP / "settings.txt")   # override only for tests
UD = Path(os.environ.get("REEL_STUDIO_DATA", APP / "user-data")).resolve()

FORMAT = 1                 # version of the user-data layout, written into every JSON file as "_v"
KEEP_VERSIONS = 20         # earlier versions kept per JSON file in user-data/versions/
VIDEO_EXT = {".mp4", ".mov", ".webm", ".m4v"}
PLATFORMS = ("instagram", "youtube")
SIZES = {"vertical": (1080, 1920), "landscape": (1920, 1080)}
LOCK = threading.RLock()


# ================================================================ settings.txt (app config, outside addresses)

def slug(text, fallback="item"):
    s = re.sub(r"[^a-z0-9]+", "-", str(text).lower()).strip("-")
    return s[:40] or fallback


def base_domain(host):
    """app.klingai.com -> klingai.com (good enough to tell the video sites apart)."""
    parts = (host or "").lower().strip(".").split(".")
    return ".".join(parts[-2:]) if len(parts) >= 2 else ""


def split_domains(text):
    out = []
    for d in re.split(r"[,\s]+", text or ""):
        d = d.strip().lower()
        if d:
            d = urllib.parse.urlparse(d).hostname if "://" in d else d
            if base_domain(d) and base_domain(d) not in out:
                out.append(base_domain(d))
    return out


SETTING_KEYS = ("graphApi", "graphUpload", "graphVersion", "googleAuth", "googleToken", "googleRevoke",
                "youtubeScopes", "youtubeApi", "youtubeUpload", "youtubeWatchUrl", "youtubeShortsUrl")


def read_settings_txt():
    """Every outside address lives in settings.txt, never in code."""
    cfg = {"sites": []}
    if not SETTINGS_TXT.exists():
        raise SystemExit(f"Missing {SETTINGS_TXT}")
    for n, line in enumerate(SETTINGS_TXT.read_text().splitlines(), 1):
        line = line.strip()
        if not line or line.startswith("#"):
            continue
        key, sep, val = line.partition("=")
        if not sep:
            raise SystemExit(f"settings.txt line {n}: expected 'name = value'")
        key, val = key.strip(), val.strip()
        if key == "site":
            parts = [p.strip() for p in val.split("|")]
            if len(parts) < 2 or not parts[1].startswith("https://"):
                raise SystemExit(f"settings.txt line {n}: site = Name | https://address | note | extra download domains | plan")
            cfg["sites"].append({"id": slug(parts[0]), "name": parts[0], "url": parts[1],
                                 "note": parts[2] if len(parts) > 2 else "",
                                 "domains": split_domains(parts[3] if len(parts) > 3 else ""),
                                 "plan": parts[4] if len(parts) > 4 and parts[4] else "free + paid", "custom": False})
        else:
            cfg[key] = val
    for k in SETTING_KEYS:
        cfg.setdefault(k, "")
    cfg["port"] = int(os.environ.get("REEL_STUDIO_PORT") or cfg.get("port") or 8765)
    return cfg


SET = read_settings_txt()
BUILTIN_SITES = {s["id"]: s for s in SET["sites"]}
CUSTOM_SITES = {}   # the user's own sites: user-data/sites/<id>.json


def all_sites():
    return {**BUILTIN_SITES, **CUSTOM_SITES}


def site_domains(site):
    """Domains a download from this site can come from: the site's own plus any listed extras."""
    own = base_domain(urllib.parse.urlparse(site["url"]).hostname)
    return {own, *site.get("domains", [])} - {""}


def redirect_uri():
    """Where Google sends the browser back after YouTube sign-in (a 'Desktop app' loopback address)."""
    return f"http://127.0.0.1:{SET['port']}"


# ================================================================ user-data files

def stamp():
    return datetime.datetime.now().astimezone().isoformat(timespec="seconds")


def new_id(prefix):
    return f"{prefix}-{secrets.token_hex(3)}"


def ud_rel(path):
    return Path(path).resolve().relative_to(UD).as_posix()


def read_json(path, default=None):
    try:
        return json.loads(Path(path).read_text())
    except (FileNotFoundError, json.JSONDecodeError):
        return default


def _keep_version(path, suffix):
    vdir = UD / "versions" / ud_rel(path)
    vdir.mkdir(parents=True, exist_ok=True)
    shutil.copy2(path, vdir / f"{time.strftime('%Y%m%d-%H%M%S')}-{secrets.token_hex(2)}{suffix}")
    for extra in sorted(vdir.iterdir())[:-KEEP_VERSIONS]:
        extra.unlink(missing_ok=True)


def write_json(path, obj, private=False):
    """Atomic write with a stamp; the previous version goes to user-data/versions/ (never for private files)."""
    path = Path(path)
    body = {k: v for k, v in obj.items() if not k.startswith("_")}
    old = read_json(path)
    if old is not None and {k: v for k, v in old.items() if not k.startswith("_")} == body:
        return  # nothing changed, don't write or version
    if old is not None and not private:
        _keep_version(path, ".json")
    body = {"_v": FORMAT, "_at": stamp(), **body}
    path.parent.mkdir(parents=True, exist_ok=True)
    tmp = path.with_name(path.name + ".tmp")
    tmp.write_text(json.dumps(body, indent=2, ensure_ascii=False) + "\n")
    if private:
        os.chmod(tmp, 0o600)
    tmp.replace(path)


def write_text(path, text):
    """Plain-text twin of write_json: atomic, previous version kept in user-data/versions/."""
    path = Path(path)
    if path.exists():
        if path.read_text() == text:
            return
        _keep_version(path, path.suffix)
    path.parent.mkdir(parents=True, exist_ok=True)
    tmp = path.with_name(path.name + ".tmp")
    tmp.write_text(text)
    tmp.replace(path)


def clean(d):
    return {k: v for k, v in d.items() if not k.startswith("_")}


# Layout (see README):
#   user-data/settings.json                    general choices
#   user-data/instagram.json, youtube.json     connections (private: tokens)
#   user-data/projects/<project-id>.json
#   user-data/sites/<site-id>.json             the user's own video sites
#   user-data/reels/<reel-folder>/reel.json, script.md, clips/<clip-id>.json, cropped/<clip-id>.mp4, final.mp4,
#                                 publish/instagram.json, publish/youtube.json
#   user-data/downloads/                       inbox (the browser saves here)
#   user-data/downloads/<site>/<reel-folder>/  originals
#   user-data/versions/<path>/<time>.json      earlier versions of each file

def settings_path():
    return UD / "settings.json"


def connection_path(platform):
    return UD / f"{platform}.json"


def project_path(pid):
    return UD / "projects" / f"{pid}.json"


def custom_site_path(site_id):
    return UD / "sites" / f"{site_id}.json"


def reel_dir(reel):
    return UD / "reels" / reel["folder"]


def clip_path(reel, cid):
    return reel_dir(reel) / "clips" / f"{cid}.json"


def publish_path(reel, platform):
    return reel_dir(reel) / "publish" / f"{platform}.json"


def reel_site_id(reel):
    return PROJECTS.get(reel["project"], {}).get("site") or "unknown-site"


def downloads_dir(reel=None):
    """Inbox = user-data/downloads/; a reel's originals = user-data/downloads/<site>/<reel-folder>/."""
    return UD / "downloads" / reel_site_id(reel) / reel["folder"] if reel else UD / "downloads"


DEFAULT_SETTINGS = {"watch_folders": [], "ffmpeg_threads": 2, "accept_unknown_source": True}


def load_settings():
    s = dict(DEFAULT_SETTINGS)
    s.update(clean(read_json(settings_path(), {})))
    return s


def load_connection(platform):
    return clean(read_json(connection_path(platform), {}))


def save_connection(platform, data):
    write_json(connection_path(platform), data, private=True)


# ---------------------------------------------------------------- in-memory model (loaded from the files)

PROJECTS = {}   # id -> project
REELS = {}      # id -> reel (reel["clips"] = list of clip dicts in order; reel["publish"] = {platform: record})


def load_all():
    PROJECTS.clear()
    REELS.clear()
    CUSTOM_SITES.clear()
    for f in sorted((UD / "sites").glob("*.json")):
        s = read_json(f)
        if s and s.get("id") and s["id"] not in BUILTIN_SITES:
            CUSTOM_SITES[s["id"]] = {**clean(s), "custom": True}
    for f in sorted((UD / "projects").glob("*.json")):
        p = read_json(f)
        if p and p.get("id"):
            PROJECTS[p["id"]] = clean(p)
    for f in sorted((UD / "reels").glob("*/reel.json")):
        r = read_json(f)
        if not r or not r.get("id"):
            continue
        r = clean(r)
        r["folder"] = f.parent.name
        r["project"] = r.get("project") or r.pop("style", "")   # older files said "style"
        r["clips"] = [clean(c) for c in (read_json(f.parent / "clips" / f"{cid}.json") for cid in r.get("clip_order", [])) if c]
        try:
            r["script"] = (f.parent / "script.md").read_text()
        except FileNotFoundError:
            r["script"] = ""
        r.setdefault("stage", "making")
        r["publish"] = {p: clean(read_json(f.parent / "publish" / f"{p}.json", {})) for p in PLATFORMS}
        _migrate_old_instagram(r, f.parent)
        REELS[r["id"]] = r


def _migrate_old_instagram(r, folder):
    """Before 2026-11-26 the Instagram post state sat in reel.json (+ stats.json). Move it to publish/instagram.json."""
    old_keys = ("caption", "post_status", "post_error", "ig_media_id", "ig_permalink", "posted_at")
    if not any(k in r for k in old_keys) and not (folder / "stats.json").exists():
        return
    rec = r["publish"]["instagram"]
    if r.get("caption"):
        rec.setdefault("caption", r["caption"])
    status = r.get("post_status") or ""
    rec.setdefault("status", "posted" if status == "posted" else "error" if status else "")
    for old, new in (("post_error", "error"), ("ig_media_id", "media_id"), ("ig_permalink", "permalink"), ("posted_at", "posted_at")):
        if r.get(old):
            rec.setdefault(new, r[old])
    stats = clean(read_json(folder / "stats.json", {}))
    if stats:
        rec.setdefault("stats", stats)
    for k in old_keys:
        r.pop(k, None)
    write_json(folder / "publish" / "instagram.json", rec)
    save_reel(r)
    (folder / "stats.json").unlink(missing_ok=True)


def save_project(p):
    write_json(project_path(p["id"]), p)


def save_script(reel):
    write_text(reel_dir(reel) / "script.md", reel.get("script", ""))


def save_reel(reel):
    body = {k: v for k, v in reel.items() if k not in ("clips", "folder", "script", "publish")}
    body["clip_order"] = [c["id"] for c in reel["clips"]]
    write_json(reel_dir(reel) / "reel.json", body)


def save_clip(reel, clip):
    write_json(clip_path(reel, clip["id"]), clip)


def save_publish(reel, platform):
    write_json(publish_path(reel, platform), reel["publish"][platform])


def seed_defaults():
    """First run: create user-data/ with the example projects."""
    if (UD / "styles").is_dir() and not (UD / "projects").exists():   # "styles" were renamed "projects"
        (UD / "styles").rename(UD / "projects")
    for d in ("projects", "sites", "reels", "downloads", "versions"):
        (UD / d).mkdir(parents=True, exist_ok=True)
    if not settings_path().exists():
        write_json(settings_path(), DEFAULT_SETTINGS)
    if not any((UD / "projects").glob("*.json")):
        for f in sorted((DEFAULTS / "projects").glob("*.json")):
            p = read_json(f)
            if p:
                write_json(project_path(p["id"]), clean(p))


# ================================================================ helpers

def full_prompt(project, prompt):
    parts = [project.get("prompt_prefix", ""), prompt, project.get("prompt_suffix", "")]
    return ", ".join(p.strip().strip(",").strip() for p in parts if p.strip().strip(","))


def project_format(project):
    return project.get("format") if project.get("format") in SIZES else "vertical"


def clip_out(reel, clip):
    project = PROJECTS.get(reel["project"], {})
    out = dict(clip)
    out["full_prompt"] = full_prompt(project, clip.get("prompt", ""))
    out["file"] = f"user-data/{clip['cropped']}" if clip.get("cropped") else ""
    out["original_file"] = f"user-data/{clip['original']}" if clip.get("original") else ""
    return out


def phase(reel):
    """Where the video itself is: script, in progress (clips being made / not built), ready (built and current)."""
    if reel.get("stage") == "script":
        return "script"
    if reel.get("final") and not reel.get("final_stale"):
        return "ready"
    return "in progress"


def fill(template, reel):
    return (template or "").replace("{title}", reel.get("title", "")).replace("{script}", reel.get("script", "").strip())


def yt_clean(text, limit_bytes=None, limit_chars=None):
    text = re.sub(r"[<>]", "", text or "")
    if limit_chars:
        text = text[:limit_chars]
    if limit_bytes:
        while len(text.encode()) > limit_bytes:
            text = text[:-1]
    return text


def yt_tags(text):
    """Comma-separated tags, kept within YouTube's 500-character total (a tag with spaces counts 2 extra)."""
    out, total = [], 0
    for t in (x.strip() for x in re.sub(r"[<>]", "", text or "").split(",")):
        if not t:
            continue
        cost = len(t) + (2 if " " in t else 0) + (1 if out else 0)
        if total + cost > 500:
            break
        out.append(t)
        total += cost
    return out


def publish_details(reel, platform):
    """The text that will be sent: the reel's own edits, else the project's templates."""
    project = PROJECTS.get(reel["project"], {})
    rec = reel["publish"][platform]
    if platform == "instagram":
        return {"caption": rec.get("caption") if rec.get("caption") is not None
                else fill(project.get("caption_template", "{title}"), reel)}
    return {
        "title": yt_clean(rec.get("title") if rec.get("title") is not None
                          else fill(project.get("yt_title_template") or "{title}", reel), limit_chars=100) or reel["title"][:100],
        "description": yt_clean(rec.get("description") if rec.get("description") is not None
                                else fill(project.get("yt_description_template", ""), reel), limit_bytes=5000),
        "tags": rec.get("tags") if rec.get("tags") is not None else project.get("yt_tags", ""),
        "privacy": rec.get("privacy") or project.get("yt_privacy") or "public",
        "category": str(rec.get("category") or project.get("yt_category") or "22"),
        "made_for_kids": bool(rec.get("made_for_kids", project.get("yt_made_for_kids", False))),
        "synthetic": bool(rec.get("synthetic", project.get("yt_synthetic", True))),
    }


UPLOADING = ("queued", "creating container", "uploading video", "instagram is processing", "publishing", "starting upload")


def youtube_kind(reel):
    """YouTube files a square/vertical video of up to 3 minutes as a Short; anything else is a normal video."""
    return "short" if reel.get("final_format", "vertical") == "vertical" and (reel.get("final_duration") or 0) <= 180 else "video"


def unsuitable(reel, platform):
    """Why this built video can't go to this platform, or ''."""
    if not reel.get("final"):
        return ""
    d = reel.get("final_duration") or 0
    size = (UD / reel["final"]).stat().st_size if (UD / reel["final"]).exists() else 0
    if platform == "instagram":
        if reel.get("final_format") == "landscape":
            return "Landscape (16:9) videos aren't suited to Reels. Use YouTube for this one."
        if not 3 <= d <= 900:
            return f"Instagram Reels must be 3 seconds to 15 minutes long; this one is {d} s."
        if size > 300 * 1024 * 1024:
            return "Instagram Reels must be 300 MB or smaller."
    return ""


def platform_state(reel, platform):
    """not ready, ready, not suitable, uploading, failed, posted."""
    rec = reel["publish"][platform]
    st = rec.get("status") or ""
    if st == "posted":
        return "posted"
    if st in UPLOADING or st.startswith("uploading"):
        return "uploading"
    if phase(reel) != "ready":
        return "failed" if st == "error" else "not ready"
    if unsuitable(reel, platform):
        return "not suitable"
    return "failed" if st == "error" else "ready"


def reel_out(reel):
    out = {k: v for k, v in reel.items() if k not in ("clips", "publish")}
    out["phase"] = phase(reel)
    out["project_id"] = reel["project"]
    out["format"] = project_format(PROJECTS.get(reel["project"], {}))
    out["clips"] = [clip_out(reel, c) for c in reel["clips"]]
    out["final_file"] = f"user-data/{reel['final']}" if reel.get("final") else ""
    out["downloads_folder"] = ud_rel(downloads_dir(reel))
    out["publish"] = {}
    for p in PLATFORMS:
        rec = dict(reel["publish"][p])
        rec.update(state=platform_state(reel, p), why_not=unsuitable(reel, p), details=publish_details(reel, p))
        if p == "youtube":
            rec["kind"] = youtube_kind(reel)
        out["publish"][p] = rec
    return out


def find_clip(reel, cid):
    return next((c for c in reel["clips"] if c["id"] == cid), None)


# ================================================================ ffmpeg

def probe(path, entries, stream=None):
    cmd = ["ffprobe", "-v", "error"] + (["-select_streams", stream] if stream else []) + \
          ["-show_entries", entries, "-of", "csv=p=0", str(path)]
    return subprocess.run(cmd, capture_output=True, text=True).stdout.strip()


def has_audio(path):
    return bool(probe(path, "stream=index", "a"))


def duration(path):
    try:
        return round(float(probe(path, "format=duration")), 2)
    except ValueError:
        return 0.0


def crop_filter(crop, fmt):
    w, h = SIZES[fmt]
    t, b, l, r = (float((crop or {}).get(k, 0) or 0) for k in ("top", "bottom", "left", "right"))
    return (f"crop=iw*{(100 - l - r) / 100:.4f}:ih*{(100 - t - b) / 100:.4f}:iw*{l / 100:.4f}:ih*{t / 100:.4f},"
            f"scale={w}:{h}:force_original_aspect_ratio=increase,crop={w}:{h},setsar=1,fps=30,format=yuv420p")


# One encoding that suits both platforms: MP4 with the index at the front and no edit lists, H.264 4:2:0 progressive
# closed-GOP at <=20 Mbps, 30 fps, AAC stereo 44.1 kHz (Instagram Reels spec; YouTube accepts it too).
ENCODE = ["-c:v", "libx264", "-preset", "veryfast", "-crf", "20", "-maxrate", "20M", "-bufsize", "40M",
          "-c:a", "aac", "-b:a", "128k", "-ar", "44100", "-ac", "2", "-movflags", "+faststart", "-use_editlist", "0"]


def threads():
    return ["-threads", str(load_settings().get("ffmpeg_threads", 2))]


def process_clip(src, dst, crop, fmt):
    """Cut the watermark strip and fit the clip to the project's format (1080x1920 or 1920x1080)."""
    audio = has_audio(src)
    cmd = ["ffmpeg", "-y", "-v", "error", "-i", str(src)]
    if not audio:
        cmd += ["-f", "lavfi", "-i", "anullsrc=r=44100:cl=stereo"]
    cmd += ["-vf", crop_filter(crop, fmt), "-map", "0:v:0"]
    cmd += ["-map", "0:a:0"] if audio else ["-map", "1:a:0", "-shortest"]
    cmd += ENCODE + threads() + [str(dst)]
    dst.parent.mkdir(parents=True, exist_ok=True)
    run = subprocess.run(cmd, capture_output=True, text=True)
    if run.returncode != 0:
        raise RuntimeError(run.stderr.strip()[-500:] or "ffmpeg failed")


def concat(files, dst):
    lst = dst.with_name("concat-list.txt")
    lst.write_text("".join(f"file '{Path(f).resolve()}'\n" for f in files))
    # re-encoded (not stream-copied) so the joined video has an even 30 fps and audio exactly in step
    run = subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "concat", "-safe", "0", "-i", str(lst),
                          "-vf", "fps=30,format=yuv420p", "-af", "aresample=async=1:first_pts=0"]
                         + ENCODE + threads() + [str(dst)], capture_output=True, text=True)
    lst.unlink(missing_ok=True)
    if run.returncode != 0:
        raise RuntimeError(run.stderr.strip()[-500:] or "ffmpeg concat failed")


# ================================================================ clip intake

def attach_file(reel, clip, src, move):
    """Store a video as this clip's original (user-data/downloads/<site>/<reel>/) and crop it."""
    src = Path(src)
    dest_dir = downloads_dir(reel)
    dest_dir.mkdir(parents=True, exist_ok=True)
    name = re.sub(r"[^\w.\- ]+", "_", clip.get("source_name") or src.name)[:80]
    dest = dest_dir / f"{clip['id']}--{name}"
    if clip.get("original"):
        old = UD / clip["original"]
        if old.exists() and old.resolve() != dest.resolve():
            old.unlink()
    if move:
        shutil.move(str(src), dest)
    else:
        shutil.copy2(str(src), dest)
    clip.update(original=ud_rel(dest), status="processing", error="", source_name=name)
    clip.pop("waiting_since", None)
    save_clip(reel, clip)
    threading.Thread(target=_process_worker, args=(reel["id"], clip["id"]), daemon=True).start()


def _process_worker(rid, cid):
    with LOCK:
        reel = REELS.get(rid)
        clip = reel and find_clip(reel, cid)
        if not clip or not clip.get("original"):
            return
        project = PROJECTS.get(reel["project"], {})
        crop = clip.get("crop") or project.get("crop") or {}
        fmt = project_format(project)
        src = UD / clip["original"]
        out = reel_dir(reel) / "cropped" / f"{cid}.mp4"
    try:
        process_clip(src, out, crop, fmt)
        with LOCK:
            clip.update(cropped=ud_rel(out), cropped_format=fmt, duration=duration(out), status="ready", error="")
            save_clip(reel, clip)
            if reel.get("final"):
                reel["final_stale"] = True
                save_reel(reel)
    except Exception as e:  # noqa: BLE001
        with LOCK:
            clip.update(status="error", error=str(e))
            save_clip(reel, clip)


def reprocess(reel, clip):
    clip["status"] = "processing"
    save_clip(reel, clip)
    threading.Thread(target=_process_worker, args=(reel["id"], clip["id"]), daemon=True).start()


def watched_folders():
    """The inbox user-data/downloads/ plus any folders listed in settings."""
    folders = [downloads_dir()]
    for f in load_settings().get("watch_folders", []):
        p = Path(f).expanduser()
        if p.is_dir() and p.resolve() not in [x.resolve() for x in folders]:
            folders.append(p)
    return folders


def where_from(path):
    """The addresses macOS recorded for a download (file address, then the page it came from).

    Browsers save these in the 'kMDItemWhereFroms' tag of every downloaded file. Empty if missing."""
    try:
        out = subprocess.run(["xattr", "-px", "com.apple.metadata:kMDItemWhereFroms", str(path)],
                             capture_output=True, text=True)
        if out.returncode != 0:
            return []
        urls = plistlib.loads(bytes.fromhex(re.sub(r"\s+", "", out.stdout)))
        return [u for u in urls if isinstance(u, str) and u]
    except Exception:  # noqa: BLE001
        return []


def url_domains(urls):
    out = set()
    for u in urls:
        if u.startswith("blob:"):
            u = u[5:]
        d = base_domain(urllib.parse.urlparse(u).hostname)
        if d:
            out.add(d)
    return out


def match_download(urls, waiting):
    """Pick the waiting clip this download belongs to.

    Known source: the oldest waiting clip whose site matches. Unknown source (no tag): the oldest waiting clip,
    if the settings allow it. Returns (reel, clip, site_id or "") or None when it belongs to none of them."""
    domains = url_domains(urls)
    sites = all_sites()
    if domains:
        for reel, clip in waiting:
            site = sites.get(reel_site_id(reel))
            if site and site_domains(site) & domains:
                return reel, clip, site["id"]
        return None
    if load_settings().get("accept_unknown_source", True) and waiting:
        reel, clip = waiting[0]
        return reel, clip, ""
    return None


def watcher():
    """Every 2 s, while a clip is waiting, take new videos from the watched folders and give each to the
    waiting clip of the site it was downloaded from."""
    sizes, skipped = {}, set()
    while True:
        time.sleep(2)
        try:
            with LOCK:
                waiting = sorted(((r, c) for r in REELS.values() for c in r["clips"] if c.get("status") == "waiting"),
                                 key=lambda rc: rc[1]["waiting_since"])
                if not waiting:
                    sizes.clear()
                    continue
                oldest = waiting[0][1]["waiting_since"]
                ready = []
                for folder in watched_folders():
                    for f in folder.iterdir():
                        if not f.is_file() or f.suffix.lower() not in VIDEO_EXT or f.name.startswith("."):
                            continue
                        st = f.stat()
                        if st.st_mtime < oldest - 1 or (f, st.st_mtime) in skipped:
                            continue
                        if sizes.get(f) == st.st_size and st.st_size > 0:   # size stopped changing = download finished
                            ready.append((st.st_mtime, f))
                        sizes[f] = st.st_size
                for mtime, f in sorted(ready):
                    if not waiting:
                        break
                    urls = where_from(f)
                    hit = match_download(urls, waiting)
                    if hit is None:   # from a site no waiting clip uses: leave the file alone
                        skipped.add((f, mtime))
                        continue
                    reel, clip, site_id = hit
                    waiting.remove((reel, clip))
                    sizes.pop(f, None)
                    clip.update(source_name=f.name, source_site=site_id, source_manual=False,
                                source_url=urls[0] if urls else "", source_page=urls[1] if len(urls) > 1 else "")
                    attach_file(reel, clip, f, move=True)
        except Exception as e:  # noqa: BLE001
            print("watcher:", e, file=sys.stderr)


# ================================================================ HTTP client (stdlib only)

class PubError(Exception):
    pass


def http_request(method, url, headers=None, body=None, timeout=120):
    """One request, no redirects followed. Returns (status, headers-lowercased, body-bytes).
    body may be bytes or an open file (sent as it is read; set Content-Length yourself)."""
    u = urllib.parse.urlsplit(url)
    conn_cls = http.client.HTTPSConnection if u.scheme == "https" else http.client.HTTPConnection
    conn = conn_cls(u.hostname, u.port, timeout=timeout)
    path = (u.path or "/") + (f"?{u.query}" if u.query else "")
    try:
        conn.request(method, path, body=body, headers=headers or {})
        resp = conn.getresponse()
        return resp.status, {k.lower(): v for k, v in resp.getheaders()}, resp.read()
    except OSError as e:
        raise PubError(f"Network error: {e}") from None
    finally:
        conn.close()


def _json_or_error(status, data, who):
    try:
        obj = json.loads(data.decode() or "{}")
    except (ValueError, UnicodeDecodeError):
        obj = {}
    if 200 <= status < 300:
        return obj
    err = obj.get("error")
    if isinstance(err, dict):
        msg = err.get("message") or json.dumps(err)
        if err.get("code") not in (None, status):   # Meta's own error code, e.g. 190 = bad or expired token
            msg = f"(code {err['code']}) {msg}"
    else:
        msg = obj.get("error_description") or err or data.decode(errors="replace")[:300]
    raise PubError(f"{who} {status}: {msg}")


# ================================================================ Instagram (official Graph API, Facebook Login)

def _graph(method, url, params=None, headers=None, body=None, timeout=60):
    headers = dict(headers or {})
    if params is not None and method == "GET":
        url += ("&" if "?" in url else "?") + urllib.parse.urlencode(params)
    elif params is not None:
        body = urllib.parse.urlencode(params).encode()
        headers["Content-Type"] = "application/x-www-form-urlencoded"
    if body is not None and "Content-Length" not in headers:
        headers["Content-Length"] = str(len(body))
    status, _, data = http_request(method, url, headers, body, timeout)
    return _json_or_error(status, data, "Instagram API")


def ig_settings():
    ig = load_connection("instagram")
    if not ig.get("ig_user_id") or not ig.get("access_token"):
        raise PubError("Instagram is not connected. Open Dashboards → Instagram and connect it.")
    if not SET["graphApi"] or not SET["graphVersion"]:
        raise PubError("graphApi and graphVersion must be set in settings.txt.")
    return ig["ig_user_id"], ig["access_token"], f"{SET['graphApi'].rstrip('/')}/{SET['graphVersion']}"


def ig_test():
    uid, token, base = ig_settings()
    me = _graph("GET", f"{base}/{uid}", {"fields": "username", "access_token": token})
    ig = load_connection("instagram")
    ig.update(username=me.get("username", ""), checked=stamp())
    save_connection("instagram", ig)
    return me


def ig_upload(reel, details, on_status):
    """Publish the reel's final.mp4 as a Reel with the resumable upload flow (no public URL needed)."""
    uid, token, base = ig_settings()
    path = UD / reel["final"]
    on_status("creating container")
    created = _graph("POST", f"{base}/{uid}/media", {
        "media_type": "REELS", "upload_type": "resumable", "caption": details["caption"], "access_token": token})
    cid = created["id"]
    upload_url = created.get("uri") or f"{SET['graphUpload'].rstrip('/')}/{SET['graphVersion']}/{cid}"
    on_status("uploading video")
    size = path.stat().st_size
    with open(path, "rb") as f:
        _graph("POST", upload_url, headers={"Authorization": f"OAuth {token}", "offset": "0", "file_size": str(size),
                                            "Content-Length": str(size)}, body=f, timeout=900)
    on_status("instagram is processing")
    # Meta asks for at most one status check a minute, for no more than 5 minutes; short reels are usually
    # ready within seconds, so check after 10 s, then every 30 s, up to about 5 minutes.
    time.sleep(10)
    for _ in range(10):
        st = _graph("GET", f"{base}/{cid}", {"fields": "status_code,status", "access_token": token})
        code = st.get("status_code")
        if code in ("FINISHED", "PUBLISHED"):
            break
        if code in ("ERROR", "EXPIRED"):
            raise PubError(f"Instagram rejected the video: {st.get('status') or code}")
        time.sleep(30)
    else:
        raise PubError("Instagram is still processing the video after 5 minutes. Nothing was posted; try again later.")
    on_status("publishing")
    media_id = _graph("POST", f"{base}/{uid}/media_publish", {"creation_id": cid, "access_token": token})["id"]
    try:
        link = _graph("GET", f"{base}/{media_id}", {"fields": "permalink", "access_token": token}).get("permalink", "")
    except PubError:
        link = ""
    return {"media_id": media_id, "permalink": link}


IG_METRICS = "views,reach,likes,comments,shares,saved,total_interactions,ig_reels_avg_watch_time"


def ig_stats(recs):
    """Numbers for posted reels. Likes/comments need only the posting permissions; views, reach, shares and saves
    need 'instagram_manage_insights' on the token as well. recs: {reel_id: record} -> {reel_id: stats}."""
    _, token, base = ig_settings()
    out = {}
    for rid, rec in recs.items():
        basic = _graph("GET", f"{base}/{rec['media_id']}", {"fields": "like_count,comments_count,permalink", "access_token": token})
        stats = {"likes": basic.get("like_count"), "comments": basic.get("comments_count"), "fetched": stamp()}
        try:
            ins = _graph("GET", f"{base}/{rec['media_id']}/insights", {"metric": IG_METRICS, "access_token": token})
            for m in ins.get("data", []):
                vals = m.get("values") or []
                stats[m["name"]] = vals[0].get("value") if vals else (m.get("total_value") or {}).get("value")
        except PubError as e:
            stats["insights_error"] = str(e)
        out[rid] = stats
    return out


# ================================================================ YouTube (YouTube Data API v3, Google sign-in)

OAUTH_PENDING = {}   # state -> {"verifier", "at"}


def yt_auth_url():
    yt = load_connection("youtube")
    if not yt.get("client_id"):
        raise PubError("Add your Google OAuth client ID and secret first.")
    verifier = secrets.token_urlsafe(64)[:96]                          # PKCE: 43-128 chars of [A-Za-z0-9-._~]
    challenge = base64.urlsafe_b64encode(hashlib.sha256(verifier.encode()).digest()).rstrip(b"=").decode()
    state = secrets.token_urlsafe(24)
    OAUTH_PENDING.clear()
    OAUTH_PENDING[state] = {"verifier": verifier, "at": time.time()}
    q = {"client_id": yt["client_id"], "redirect_uri": redirect_uri(), "response_type": "code",
         "scope": SET["youtubeScopes"], "code_challenge": challenge, "code_challenge_method": "S256",
         "state": state, "access_type": "offline", "prompt": "consent"}
    return f"{SET['googleAuth']}?{urllib.parse.urlencode(q)}"


def _google_token(form):
    body = urllib.parse.urlencode(form).encode()
    status, _, data = http_request("POST", SET["googleToken"], {
        "Content-Type": "application/x-www-form-urlencoded", "Content-Length": str(len(body))}, body, 60)
    return status, data


def yt_finish_sign_in(state, code):
    pending = OAUTH_PENDING.pop(state, None)
    if not pending or time.time() - pending["at"] > 900:
        raise PubError("This sign-in link is old or wasn't started here. Press Connect again.")
    yt = load_connection("youtube")
    status, data = _google_token({"client_id": yt["client_id"], "client_secret": yt.get("client_secret", ""),
                                  "code": code, "code_verifier": pending["verifier"],
                                  "grant_type": "authorization_code", "redirect_uri": redirect_uri()})
    tok = _json_or_error(status, data, "Google sign-in")
    if not tok.get("refresh_token"):
        raise PubError("Google didn't return a lasting sign-in (no refresh token). Press Connect again.")
    yt.update(refresh_token=tok["refresh_token"], access_token=tok.get("access_token", ""),
              access_expires=time.time() + int(tok.get("expires_in", 0)) - 60, connected=stamp())
    save_connection("youtube", yt)
    yt_channel()


def yt_access_token():
    yt = load_connection("youtube")
    if not yt.get("refresh_token"):
        raise PubError("YouTube is not connected. Open Dashboards → YouTube and connect it.")
    if yt.get("access_token") and yt.get("access_expires", 0) > time.time():
        return yt["access_token"]
    status, data = _google_token({"client_id": yt["client_id"], "client_secret": yt.get("client_secret", ""),
                                  "refresh_token": yt["refresh_token"], "grant_type": "refresh_token"})
    if status == 400 and b"invalid_grant" in data:
        raise PubError("Your YouTube sign-in has expired or was removed. Press Connect again. If this happens every "
                       "7 days, your Google Cloud app is still in Testing: publish it (README → Connect YouTube).")
    tok = _json_or_error(status, data, "Google sign-in")
    yt.update(access_token=tok["access_token"], access_expires=time.time() + int(tok.get("expires_in", 3600)) - 60)
    save_connection("youtube", yt)
    return yt["access_token"]


def _yt(method, path, params=None, body=None):
    token = yt_access_token()
    url = f"{SET['youtubeApi'].rstrip('/')}/{path}" + (f"?{urllib.parse.urlencode(params)}" if params else "")
    headers = {"Authorization": f"Bearer {token}"}
    data = None
    if body is not None:
        data = json.dumps(body).encode()
        headers.update({"Content-Type": "application/json; charset=UTF-8", "Content-Length": str(len(data))})
    status, _, resp = http_request(method, url, headers, data, 60)
    return _json_or_error(status, resp, "YouTube API")


def yt_channel():
    items = _yt("GET", "channels", {"part": "snippet", "mine": "true"}).get("items") or []
    if not items:
        raise PubError("This Google account has no YouTube channel yet. Create one on YouTube, then connect again.")
    yt = load_connection("youtube")
    yt.update(channel_id=items[0]["id"], channel_title=items[0]["snippet"].get("title", ""), checked=stamp())
    save_connection("youtube", yt)
    return {"channel_id": yt["channel_id"], "channel_title": yt["channel_title"]}


def yt_disconnect():
    yt = load_connection("youtube")
    if yt.get("refresh_token") and SET["googleRevoke"]:
        body = urllib.parse.urlencode({"token": yt["refresh_token"]}).encode()
        try:
            http_request("POST", SET["googleRevoke"], {"Content-Type": "application/x-www-form-urlencoded",
                                                       "Content-Length": str(len(body))}, body, 30)
        except PubError:
            pass   # still forget it here
    for k in ("refresh_token", "access_token", "access_expires", "channel_id", "channel_title", "connected", "checked"):
        yt.pop(k, None)
    save_connection("youtube", yt)


# A multiple of 256 KB, as YouTube requires for all but the last chunk (REEL_STUDIO_CHUNK only for tests).
CHUNK = int(os.environ.get("REEL_STUDIO_CHUNK") or 8 * 1024 * 1024)


def yt_upload(reel, details, on_status):
    """Resumable upload: start a session, send the file in 8 MB chunks, resume after errors."""
    path = UD / reel["final"]
    total = path.stat().st_size
    meta = {"snippet": {"title": details["title"], "description": details["description"],
                        "tags": yt_tags(details["tags"]), "categoryId": details["category"]},
            "status": {"privacyStatus": details["privacy"], "selfDeclaredMadeForKids": details["made_for_kids"],
                       "containsSyntheticMedia": details["synthetic"]}}
    on_status("starting upload")
    data = json.dumps(meta).encode()
    url = f"{SET['youtubeUpload']}?" + urllib.parse.urlencode({"uploadType": "resumable", "part": "snippet,status"})
    status, hdrs, resp = http_request("POST", url, {
        "Authorization": f"Bearer {yt_access_token()}", "Content-Type": "application/json; charset=UTF-8",
        "Content-Length": str(len(data)), "X-Upload-Content-Length": str(total), "X-Upload-Content-Type": "video/mp4"},
        data, 60)
    if status != 200 or not hdrs.get("location"):
        _json_or_error(status if status >= 300 else 500, resp, "YouTube upload")
    session = hdrs["location"]
    sent, failures = 0, 0
    with open(path, "rb") as f:
        while True:
            on_status(f"uploading {int(sent * 100 / total) if total else 0}%")
            f.seek(sent)
            chunk = f.read(CHUNK)
            end = sent + len(chunk) - 1
            try:
                status, hdrs, resp = http_request("PUT", session, {
                    "Authorization": f"Bearer {yt_access_token()}", "Content-Length": str(len(chunk)),
                    "Content-Type": "video/mp4", "Content-Range": f"bytes {sent}-{end}/{total}"}, chunk, 300)
            except PubError:
                status, resp = 503, b""
            if status in (200, 201):
                return json.loads(resp.decode())
            if status == 308:
                rng = hdrs.get("range", "")
                sent = int(rng.split("-")[1]) + 1 if rng else 0
                failures = 0
                continue
            if status == 404:
                raise PubError("The YouTube upload session expired. Upload again.")
            if status >= 500 and failures < 5:   # ask where it got to, then carry on from there
                failures += 1
                time.sleep(2 ** failures)
                try:
                    status, hdrs, resp = http_request("PUT", session, {
                        "Authorization": f"Bearer {yt_access_token()}", "Content-Length": "0",
                        "Content-Range": f"bytes */{total}"}, b"", 60)
                except PubError:
                    continue
                if status in (200, 201):
                    return json.loads(resp.decode())
                if status == 308:
                    rng = hdrs.get("range", "")
                    sent = int(rng.split("-")[1]) + 1 if rng else 0
                continue
            _json_or_error(status, resp, "YouTube upload")


def yt_publish(reel, details, on_status):
    video = yt_upload(reel, details, on_status)
    vid = video["id"]
    kind = youtube_kind(reel)
    tmpl = SET["youtubeShortsUrl"] if kind == "short" else SET["youtubeWatchUrl"]
    return {"video_id": vid, "url": tmpl.replace("{id}", vid), "kind": kind,
            "privacy": video.get("status", {}).get("privacyStatus", details["privacy"])}


def yt_stats(recs):
    """views, likes, comments (+ YouTube's own status) for posted videos, 50 per request."""
    out, ids = {}, {rec["video_id"]: rid for rid, rec in recs.items()}
    keys = list(ids)
    for i in range(0, len(keys), 50):
        items = _yt("GET", "videos", {"part": "statistics,status", "id": ",".join(keys[i:i + 50])}).get("items") or []
        found = set()
        for it in items:
            s, st = it.get("statistics", {}), it.get("status", {})
            found.add(it["id"])
            out[ids[it["id"]]] = {
                "views": int(s["viewCount"]) if "viewCount" in s else None,
                "likes": int(s["likeCount"]) if "likeCount" in s else None,
                "comments": int(s["commentCount"]) if "commentCount" in s else None,
                "privacy": st.get("privacyStatus"), "upload_status": st.get("uploadStatus"),
                "problem": st.get("rejectionReason") or st.get("failureReason") or "", "fetched": stamp()}
        for vid in keys[i:i + 50]:
            if vid not in found:
                out[ids[vid]] = {"problem": "not found on YouTube (deleted?)", "fetched": stamp()}
    return out


# ================================================================ publishing (both platforms)

PUBLISHERS = {"instagram": ig_upload, "youtube": yt_publish}
STATS = {"instagram": (ig_stats, "media_id"), "youtube": (yt_stats, "video_id")}


def _publish_worker(rid, platform):
    with LOCK:
        reel = REELS[rid]
        details = publish_details(reel, platform)
        rec = reel["publish"][platform]

    def status(s):
        with LOCK:
            rec["status"] = s
            save_publish(reel, platform)

    try:
        result = PUBLISHERS[platform](reel, details, status)
        with LOCK:
            rec.update(result, status="posted", posted_at=stamp(), error="", sent=details)
            save_publish(reel, platform)
    except Exception as e:  # noqa: BLE001
        with LOCK:
            rec.update(status="error", error=str(e))
            save_publish(reel, platform)


def start_publish(reel, platform):
    state = platform_state(reel, platform)
    if state == "posted":
        return 400, {"error": f"Already on {platform.title()}."}
    if state == "uploading":
        return 400, {"error": "Already uploading."}
    if phase(reel) != "ready":
        return 400, {"error": "Build the video first (and rebuild if its clips changed)."}
    why = unsuitable(reel, platform)
    if why:
        return 400, {"error": why}
    if platform == "instagram":
        try:
            ig_settings()
        except PubError as e:
            return 400, {"error": str(e)}
    elif not load_connection("youtube").get("refresh_token"):
        return 400, {"error": "YouTube is not connected. Open Dashboards → YouTube and connect it."}
    reel["publish"][platform].update(status="queued", error="")
    save_publish(reel, platform)
    threading.Thread(target=_publish_worker, args=(reel["id"], platform), daemon=True).start()
    return 200, reel_out(reel)


def refresh_stats(platform, reel_ids=None):
    """Network calls happen outside the lock."""
    fn, key = STATS[platform]
    with LOCK:
        recs = {rid: dict(r["publish"][platform]) for rid, r in REELS.items()
                if r["publish"][platform].get(key) and (reel_ids is None or rid in reel_ids)}
    if not recs:
        return 400, {"error": "Nothing posted there yet."}
    try:
        stats = fn(recs)
    except PubError as e:
        return 400, {"error": str(e)}
    with LOCK:
        for rid, st in stats.items():
            if rid in REELS:
                REELS[rid]["publish"][platform]["stats"] = st
                save_publish(REELS[rid], platform)
    return 200, {"updated": len(stats)}


PUBLISH_FIELDS = {"instagram": ("caption",),
                  "youtube": ("title", "description", "tags", "privacy", "category", "made_for_kids", "synthetic")}


# ================================================================ API

PLANS = ("free", "free + paid", "paid")
PROJECT_FIELDS = ("name", "topic", "site", "format", "prompt_prefix", "prompt_suffix", "caption_template", "color", "crop",
                  "yt_title_template", "yt_description_template", "yt_tags", "yt_privacy", "yt_category",
                  "yt_made_for_kids", "yt_synthetic")


def connections_out():
    ig, yt = load_connection("instagram"), load_connection("youtube")
    return {
        "instagram": {"connected": bool(ig.get("ig_user_id") and ig.get("access_token")),
                      "ig_user_id": ig.get("ig_user_id", ""), "username": ig.get("username", ""), "checked": ig.get("checked", "")},
        "youtube": {"has_client": bool(yt.get("client_id")), "client_id": yt.get("client_id", ""),
                    "connected": bool(yt.get("refresh_token")), "channel_title": yt.get("channel_title", ""),
                    "channel_id": yt.get("channel_id", ""), "checked": yt.get("checked", ""), "redirect_uri": redirect_uri()},
    }


def public_state():
    s = load_settings()
    return {
        "sites": [{**x, "match_domains": sorted(site_domains(x))} for x in all_sites().values()],
        "projects": sorted(PROJECTS.values(), key=lambda x: x.get("created", "")),
        "reels": [reel_out(r) for r in sorted(REELS.values(), key=lambda x: x.get("created", ""), reverse=True)],
        "connections": connections_out(),
        "config": {"watch_folders": s["watch_folders"], "ffmpeg_threads": s["ffmpeg_threads"],
                   "accept_unknown_source": s.get("accept_unknown_source", True),
                   "inbox": str(downloads_dir()), "user_data": str(UD), "app_dir": str(APP)},
    }


def api(method, parts, body, raw=None, headers=None):
    with LOCK:
        result = _api_locked(method, parts, body, raw, headers)
    if result is not None:
        return result
    # ---- calls that go over the network: outside the lock
    if method == "POST" and len(parts) == 3 and parts[0] == "publish" and parts[1] in PLATFORMS and parts[2] == "stats":
        return refresh_stats(parts[1], body.get("reel_ids"))
    if method == "POST" and len(parts) == 5 and parts[0] == "reels" and parts[2] == "publish" \
            and parts[3] in PLATFORMS and parts[4] == "stats":
        return refresh_stats(parts[3], [parts[1]])
    try:
        if parts == ["instagram", "test"] and method == "POST":
            return 200, ig_test()
        if parts == ["instagram", "connect"] and method == "POST":
            ig = load_connection("instagram")
            ig["ig_user_id"] = str(body.get("ig_user_id", ig.get("ig_user_id", ""))).strip()
            if body.get("access_token"):
                ig["access_token"] = body["access_token"].strip()
            save_connection("instagram", ig)
            return 200, ig_test()
        if parts == ["youtube", "test"] and method == "POST":
            return 200, yt_channel()
        if parts == ["youtube", "disconnect"] and method == "POST":
            yt_disconnect()
            return 200, {"ok": True}
    except PubError as e:
        return 400, {"error": str(e)}
    return 404, {"error": f"No route {method} /api/{'/'.join(parts)}"}


def _api_locked(method, parts, body, raw, headers):
    if method == "GET" and parts == ["state"]:
        return 200, public_state()
    if method == "GET" and len(parts) == 2 and parts[0] == "docs":   # the two guides, shown in Instructions
        name = {"human": "README.md", "agents": "AGENTS.md"}.get(parts[1])
        if not name:
            return 404, {"error": "No such guide"}
        f = APP / name
        return 200, {"name": name, "text": f.read_text() if f.exists() else "", "updated": stamp() if not f.exists()
                     else datetime.datetime.fromtimestamp(f.stat().st_mtime).astimezone().isoformat(timespec="seconds")}

    # ---- connections that need no network
    if parts == ["instagram", "disconnect"] and method == "POST":
        ig = load_connection("instagram")
        for k in ("access_token", "username", "checked"):
            ig.pop(k, None)
        save_connection("instagram", ig)
        return 200, {"ok": True}
    if parts == ["youtube", "client"] and method == "POST":
        cid, secret = (body.get("client_id") or "").strip(), (body.get("client_secret") or "").strip()
        if not cid.endswith(".apps.googleusercontent.com"):
            return 400, {"error": "That doesn't look like a Google OAuth client ID (it ends in .apps.googleusercontent.com)."}
        yt = load_connection("youtube")
        if yt.get("client_id") != cid:
            yt = {}   # a different app: forget the old sign-in
        yt["client_id"] = cid
        if secret:
            yt["client_secret"] = secret
        save_connection("youtube", yt)
        return 200, {"auth_url": yt_auth_url()}
    if parts == ["youtube", "connect"] and method == "POST":
        try:
            return 200, {"auth_url": yt_auth_url()}
        except PubError as e:
            return 400, {"error": str(e)}

    # ---- the user's own sites (built-in ones come from settings.txt and can't be changed here)
    if parts == ["sites"] and method == "POST":
        name = (body.get("name") or "").strip()
        url = (body.get("url") or "").strip()
        if not name or not re.match(r"^https?://[^\s/]+\.[^\s]+$", url):
            return 400, {"error": "A site needs a name and an address starting with https://"}
        sid = body.get("id") or slug(name)
        if sid in BUILTIN_SITES:
            return 400, {"error": f"'{name}' is already in the built-in catalog. Pick another name."}
        if not body.get("id") and sid in CUSTOM_SITES:
            return 400, {"error": f"You already have a site called '{name}'."}
        plan = body.get("plan") or "free + paid"
        if plan not in PLANS:
            return 400, {"error": f"plan must be one of: {', '.join(PLANS)}"}
        site = {"id": sid, "name": name, "url": url, "note": (body.get("note") or "").strip(), "plan": plan,
                "domains": split_domains(body.get("domains", ""))}
        write_json(custom_site_path(sid), site)
        CUSTOM_SITES[sid] = {**site, "custom": True}
        return 200, CUSTOM_SITES[sid]
    if len(parts) == 2 and parts[0] == "sites" and method == "DELETE":
        if parts[1] not in CUSTOM_SITES:
            return 400, {"error": "Only your own sites can be removed here; built-in ones live in settings.txt."}
        if any(p.get("site") == parts[1] for p in PROJECTS.values()):
            return 400, {"error": "A project uses this site. Change or delete that project first."}
        del CUSTOM_SITES[parts[1]]
        custom_site_path(parts[1]).unlink(missing_ok=True)
        return 200, {"ok": True}

    # ---- projects
    if parts == ["projects"] and method == "POST":
        if "site" in body and body["site"] not in all_sites():
            return 400, {"error": f"Unknown site '{body['site']}'."}
        if "format" in body and body["format"] not in SIZES:
            return 400, {"error": "format must be 'vertical' or 'landscape'"}
        if body.get("yt_privacy") not in (None, "public", "unlisted", "private"):
            return 400, {"error": "yt_privacy must be public, unlisted or private"}
        pid = body.get("id")
        p = PROJECTS.get(pid) if pid else None
        if p is None:
            if not body.get("site"):
                return 400, {"error": "Pick a site."}
            pid = pid or f"{slug(body.get('name', 'project'))}-{secrets.token_hex(2)}"
            p = {"id": pid, "created": stamp(), "format": "vertical", "crop": {"top": 0, "bottom": 0, "left": 0, "right": 0}}
        old_fmt, old_crop = project_format(p), p.get("crop")
        for k in PROJECT_FIELDS:
            if k in body:
                p[k] = body[k]
        PROJECTS[pid] = p
        save_project(p)
        if project_format(p) != old_fmt:   # the shape changed: every clip must be cropped again
            for r in REELS.values():
                if r["project"] == pid:
                    for c in r["clips"]:
                        if c.get("original"):
                            reprocess(r, c)
        return 200, {**p, "recropping": project_format(p) != old_fmt, "crop_changed": p.get("crop") != old_crop}
    if len(parts) == 2 and parts[0] == "projects" and method == "DELETE":
        if any(r["project"] == parts[1] for r in REELS.values()):
            return 400, {"error": "Delete this project's reels first."}
        if PROJECTS.pop(parts[1], None):
            project_path(parts[1]).unlink(missing_ok=True)
        return 200, {"ok": True}

    # ---- reels
    if parts == ["reels"] and method == "POST":
        project = PROJECTS.get(body.get("project_id", ""))
        if not project:
            return 400, {"error": "Unknown project_id"}
        title = (body.get("title") or "").strip() or "Untitled reel"
        rid = new_id("r")
        stage = body.get("stage", "making")
        if stage not in ("script", "making"):
            return 400, {"error": "stage must be 'script' or 'making'"}
        reel = {"id": rid, "folder": f"{slug(title, 'reel')}--{rid[2:]}", "project": project["id"], "title": title,
                "stage": stage, "created": stamp(), "clips": [], "final": "",
                "script": str(body.get("script") or ""), "publish": {p: {} for p in PLATFORMS}}
        for prompt in body.get("prompts", []):
            reel["clips"].append(_new_clip(prompt))
        REELS[rid] = reel
        for c in reel["clips"]:
            save_clip(reel, c)
        save_reel(reel)
        save_script(reel)
        return 200, reel_out(reel)

    if len(parts) >= 2 and parts[0] == "reels":
        reel = REELS.get(parts[1])
        if not reel:
            return 404, {"error": "Reel not found"}
        sub = parts[2:]
        if not sub and method == "POST":
            if body.get("stage") not in (None, "script", "making"):
                return 400, {"error": "stage must be 'script' or 'making'"}
            for k in ("title", "stage"):
                if k in body:
                    reel[k] = body[k]
            save_reel(reel)
            if "script" in body:
                reel["script"] = str(body["script"] or "")
                save_script(reel)
            return 200, reel_out(reel)
        if not sub and method == "DELETE":
            del REELS[reel["id"]]
            shutil.rmtree(reel_dir(reel), ignore_errors=True)
            for d in (UD / "downloads").glob(f"*/{reel['folder']}"):   # its originals, under whichever site
                if d.is_dir():
                    shutil.rmtree(d, ignore_errors=True)
                    if not any(d.parent.iterdir()):
                        d.parent.rmdir()   # that site has no reels left
            return 200, {"ok": True}
        if sub == ["clips"] and method == "POST":
            clip = _new_clip(body.get("prompt", ""))
            reel["clips"].append(clip)
            save_clip(reel, clip)
            save_reel(reel)
            return 200, clip_out(reel, clip)
        if sub == ["order"] and method == "POST":
            order = body.get("clip_ids", [])
            if sorted(order) != sorted(c["id"] for c in reel["clips"]):
                return 400, {"error": "clip_ids must list every clip exactly once"}
            reel["clips"].sort(key=lambda c: order.index(c["id"]))
            reel["final_stale"] = bool(reel.get("final"))
            save_reel(reel)
            return 200, reel_out(reel)
        if sub == ["build"] and method == "POST":
            fmt = project_format(PROJECTS.get(reel["project"], {}))
            ready = [c for c in reel["clips"] if c.get("status") == "ready"]
            if not ready:
                return 400, {"error": "No ready clips to build."}
            if any(c.get("cropped_format", "vertical") != fmt for c in ready):
                return 400, {"error": "Some clips are still being cropped to the project's new shape. Wait a moment."}
            out = reel_dir(reel) / "final.mp4"
            try:
                concat([UD / c["cropped"] for c in ready], out)
            except RuntimeError as e:
                return 500, {"error": str(e)}
            reel.update(final=ud_rel(out), final_duration=duration(out), final_built=stamp(), final_stale=False,
                        final_format=fmt)
            save_reel(reel)
            return 200, reel_out(reel)
        if sub == ["reveal"] and method == "POST":
            which = body.get("what", "final")
            target = {"final": UD / reel["final"] if reel.get("final") else reel_dir(reel),
                      "downloads": downloads_dir(reel), "reel": reel_dir(reel)}.get(which, reel_dir(reel))
            if which == "downloads":
                target.mkdir(parents=True, exist_ok=True)
            if target.exists():
                subprocess.run(["open", "-R", str(target)] if target.is_file() else ["open", str(target)])
            return 200, {"ok": True}

        # ---- publishing: /reels/<id>/publish/<platform>[/upload]
        if len(sub) >= 2 and sub[0] == "publish" and sub[1] in PLATFORMS:
            platform, action = sub[1], (sub[2] if len(sub) > 2 else "")
            rec = reel["publish"][platform]
            if action == "" and method == "POST":
                if platform == "youtube" and body.get("privacy") not in (None, "public", "unlisted", "private"):
                    return 400, {"error": "privacy must be public, unlisted or private"}
                for k in PUBLISH_FIELDS[platform]:
                    if k in body:
                        rec[k] = body[k]
                if body.get("reset"):   # go back to the project's templates
                    for k in PUBLISH_FIELDS[platform]:
                        rec.pop(k, None)
                save_publish(reel, platform)
                return 200, reel_out(reel)
            if action == "upload" and method == "POST":
                return start_publish(reel, platform)
            if action == "forget" and method == "POST":   # the post was deleted on the platform: allow posting again
                for k in list(rec):
                    if k not in PUBLISH_FIELDS[platform]:
                        rec.pop(k)
                save_publish(reel, platform)
                return 200, reel_out(reel)
            if action == "stats":
                return None   # network: handled outside the lock

        # ---- clips
        if len(sub) >= 2 and sub[0] == "clips":
            clip = find_clip(reel, sub[1])
            if not clip:
                return 404, {"error": "Clip not found"}
            action = sub[2] if len(sub) > 2 else ""
            base = f"{reel['id']}/{clip['id']}"
            if action == "" and method == "POST":
                for k in ("prompt", "crop"):
                    if k in body:
                        clip[k] = body[k]
                save_clip(reel, clip)
                return 200, clip_out(reel, clip)
            if action == "" and method == "DELETE":
                reel["clips"].remove(clip)
                clip_path(reel, clip["id"]).unlink(missing_ok=True)
                for key in ("original", "cropped"):
                    if clip.get(key):
                        (UD / clip[key]).unlink(missing_ok=True)
                reel["final_stale"] = bool(reel.get("final"))
                save_reel(reel)
                return 200, {"ok": True}
            if action == "await" and method == "POST":
                clip.update(status="waiting", waiting_since=time.time(), error="")
                save_clip(reel, clip)
                return 200, clip_out(reel, clip)
            if action == "cancel" and method == "POST":
                clip.pop("waiting_since", None)
                clip["status"] = "ready" if clip.get("cropped") else "new"
                save_clip(reel, clip)
                return 200, clip_out(reel, clip)
            if action == "reprocess" and method == "POST":
                if not clip.get("original"):
                    return 400, {"error": "No video in this clip yet."}
                reprocess(reel, clip)
                return 200, clip_out(reel, clip)
            if action == "upload" and method == "POST":
                name = urllib.parse.unquote((headers or {}).get("X-Filename", "upload.mp4"))
                if Path(name).suffix.lower() not in VIDEO_EXT:
                    return 400, {"error": "Not a video file."}
                tmp = downloads_dir(reel) / f".upload-{base.replace('/', '-')}{Path(name).suffix.lower()}"
                tmp.parent.mkdir(parents=True, exist_ok=True)
                tmp.write_bytes(raw or b"")
                clip.update(source_name=Path(name).name, source_site="", source_url="", source_page="", source_manual=True)
                attach_file(reel, clip, tmp, move=True)
                return 200, clip_out(reel, clip)
            if action == "import" and method == "POST":
                src = Path(body.get("path", "")).expanduser()
                if not src.is_file() or src.suffix.lower() not in VIDEO_EXT:
                    return 400, {"error": "path must be an existing video file"}
                clip.update(source_name=src.name, source_site="", source_url="", source_page="", source_manual=True)
                attach_file(reel, clip, src, move=bool(body.get("move", False)))
                return 200, clip_out(reel, clip)

    # ---- general settings
    if parts == ["settings"] and method == "POST":
        s = load_settings()
        if "watch_folders" in body:
            s["watch_folders"] = [str(x).strip() for x in body["watch_folders"] if str(x).strip()]
        if "ffmpeg_threads" in body:
            s["ffmpeg_threads"] = max(1, min(8, int(body["ffmpeg_threads"])))
        if "accept_unknown_source" in body:
            s["accept_unknown_source"] = bool(body["accept_unknown_source"])
        write_json(settings_path(), s)
        return 200, public_state()["config"]
    if parts == ["reveal-data"] and method == "POST":
        subprocess.run(["open", str(UD)])
        return 200, {"ok": True}
    return None


def _new_clip(prompt):
    return {"id": new_id("c"), "prompt": prompt, "status": "new", "original": "", "cropped": "", "error": ""}


# ================================================================ HTTP server

def oauth_page(ok, message):
    color = "#4fbf7a" if ok else "#e5604f"
    back = "<script>setTimeout(() => location.href = '/#/dash-youtube', 1500)</script>" if ok else ""
    msg = message.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
    return (f"<!doctype html><meta charset=utf-8><title>YouTube sign-in</title>"
            f"<body style='font:15px -apple-system,sans-serif;background:#111316;color:#e8eaed;padding:40px'>"
            f"<h2 style='color:{color}'>{'YouTube connected' if ok else 'YouTube sign-in failed'}</h2><p>{msg}</p>"
            f"<p><a style='color:#6aa8ff' href='/#/dash-youtube'>Back to Reel Studio</a></p>"
            f"{back}").encode()


class Handler(BaseHTTPRequestHandler):
    server_version = "ReelStudio/3"

    def log_message(self, fmt, *args):
        line = str(args[0] if args else "")
        if "/api/state" not in line and "code=" not in line:   # never log sign-in codes
            super().log_message(fmt, *args)

    def _send(self, status, payload, ctype="application/json"):
        data = payload if isinstance(payload, bytes) else json.dumps(payload).encode()
        self.send_response(status)
        self.send_header("Content-Type", ctype)
        self.send_header("Content-Length", str(len(data)))
        self.send_header("Cache-Control", "no-store")
        self.end_headers()
        self.wfile.write(data)

    def _local_only(self):
        # Refuse requests other websites could make through the browser (DNS rebinding / CSRF).
        host = (self.headers.get("Host") or "").rsplit(":", 1)[0]
        origin = self.headers.get("Origin")
        if host not in ("127.0.0.1", "localhost"):
            return False
        return not origin or urllib.parse.urlparse(origin).hostname in ("127.0.0.1", "localhost")

    def _api(self, method):
        if not self._local_only():
            return self._send(403, {"error": "Local use only."})
        length = int(self.headers.get("Content-Length") or 0)
        raw = self.rfile.read(length) if length else b""
        parts = [urllib.parse.unquote(p) for p in urllib.parse.urlparse(self.path).path.split("/") if p][1:]
        body = {}
        if raw and "json" in (self.headers.get("Content-Type") or ""):
            try:
                body = json.loads(raw)
            except json.JSONDecodeError:
                return self._send(400, {"error": "Bad JSON"})
        status, payload = api(method, parts, body, raw=raw, headers=self.headers)
        self._send(status, payload)

    def do_POST(self):
        return self._api("POST") if self.path.startswith("/api/") else self._send(404, {"error": "Not found"})

    def do_DELETE(self):
        return self._api("DELETE") if self.path.startswith("/api/") else self._send(404, {"error": "Not found"})

    def do_GET(self):
        u = urllib.parse.urlparse(self.path)
        path = urllib.parse.unquote(u.path)
        if path.startswith("/api/"):
            return self._api("GET")
        if path == "/" and u.query:   # Google sends the browser back here after YouTube sign-in
            q = urllib.parse.parse_qs(u.query)
            if "state" in q:
                if not self._local_only():
                    return self._send(403, {"error": "Local use only."})
                if "error" in q:
                    return self._send(200, oauth_page(False, f"Google said: {q['error'][0]}. Nothing was changed."), "text/html")
                try:
                    yt_finish_sign_in(q["state"][0], q.get("code", [""])[0])
                    yt = load_connection("youtube")
                    return self._send(200, oauth_page(True, f"Signed in to the channel “{yt.get('channel_title', '')}”."), "text/html")
                except PubError as e:
                    return self._send(200, oauth_page(False, str(e)), "text/html")
        if path.startswith("/user-data/"):
            # only videos inside reels/ and downloads/ are ever served; never JSON, settings or tokens
            if not self._local_only():
                return self._send(403, {"error": "Local use only."})
            target = UD / path[len("/user-data/"):]
            if target.suffix.lower() not in VIDEO_EXT:
                return self._send(403, {"error": "Forbidden"})
            return self._file(target, [UD / "reels", UD / "downloads"])
        return self._file(STATIC / ("index.html" if path == "/" else path.lstrip("/")), [STATIC])

    def _file(self, target, bases):
        try:
            target = target.resolve()
            if not any(target.is_relative_to(b.resolve()) for b in bases):
                raise ValueError
        except (ValueError, OSError):
            return self._send(403, {"error": "Forbidden"})
        if not target.is_file():
            return self._send(404, {"error": "Not found"})
        size = target.stat().st_size
        start, end = 0, size - 1
        rng = self.headers.get("Range")
        if rng and rng.startswith("bytes="):
            a, _, b = rng[6:].partition("-")
            if a:
                start, end = int(a), (int(b) if b else end)
            elif b:
                start = max(0, size - int(b))
            end = min(end, size - 1)
            self.send_response(206)
            self.send_header("Content-Range", f"bytes {start}-{end}/{size}")
        else:
            self.send_response(200)
        self.send_header("Content-Type", mimetypes.guess_type(str(target))[0] or "application/octet-stream")
        self.send_header("Accept-Ranges", "bytes")
        self.send_header("Content-Length", str(end - start + 1))
        self.send_header("Cache-Control", "no-store")
        self.end_headers()
        with open(target, "rb") as f:
            f.seek(start)
            left = end - start + 1
            while left > 0:
                chunk = f.read(min(1 << 16, left))
                if not chunk:
                    break
                try:
                    self.wfile.write(chunk)
                except (BrokenPipeError, ConnectionResetError):
                    return
                left -= len(chunk)


def main():
    for tool in ("ffmpeg", "ffprobe"):
        if not shutil.which(tool):
            raise SystemExit(f"{tool} not found. Install it with:  brew install ffmpeg")
    seed_defaults()
    load_all()
    for reel in REELS.values():
        for clip in reel["clips"]:
            if clip.get("status") == "processing" and clip.get("original"):   # interrupted last time: redo
                reprocess(reel, clip)
        for p in PLATFORMS:
            st = reel["publish"][p].get("status") or ""
            if st in UPLOADING or st.startswith("uploading"):
                reel["publish"][p].update(status="error", error=f"Reel Studio was closed while uploading. "
                                                                 f"Check {p.title()} before trying again.")
                save_publish(reel, p)
    threading.Thread(target=watcher, daemon=True).start()
    url = f"http://127.0.0.1:{SET['port']}"
    print(f"Reel Studio running at {url}   user data: {UD}   (Ctrl+C to stop)")
    server = ThreadingHTTPServer(("127.0.0.1", SET["port"]), Handler)
    if "--open" in sys.argv:
        threading.Timer(0.8, lambda: webbrowser.open(url)).start()
    server.serve_forever()


if __name__ == "__main__":
    main()
