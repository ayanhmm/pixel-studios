#!/usr/bin/env python3
"""Sets up one of the models that come with the app: its packages and its exact download, into the model's own folder
(user-data/models/<name>/). The one place the steps are: the studio's Set up button runs this, and each README names it.

  python3 setup.py                     lists the models: what each needs and whether it is set up (--json: for the studio)
  python3 setup.py kokoro-voice        sets one up; anything already there and right is left as it is
  python3 setup.py whisper-timing --with small      also its optional part
  python3 setup.py kokoro-voice --to <folder>       into another folder

What to fetch is in each model's pixel-host.json ("setup"): one exact version of everything, and a checksum for each file.
A file whose checksum is wrong is deleted, never used. Python's standard library, and curl for the downloads.
"""
import argparse, hashlib, json, os, platform, shutil, subprocess, sys, time, zipfile
from pathlib import Path

HOSTS = Path(__file__).resolve().parent
WINDOWS = os.name == "nt"
OS = "windows" if WINDOWS else "mac" if sys.platform == "darwin" else "linux"
if not WINDOWS:   # started from Finder, the studio has a short PATH
    os.environ["PATH"] = os.environ.get("PATH", "") + ":/opt/homebrew/bin:/usr/local/bin:/usr/bin:/bin"


class Problem(Exception):
    """Something the person has to put right; said as it is."""


def say(text):
    print(text, flush=True)


def mine(part):
    """Whether this part of a setup is for this kind of computer."""
    return part.get("os", OS) == OS


def read(name):
    f = HOSTS / name / "pixel-host.json"
    if Path(name).name != name or not f.is_file():
        raise Problem(f"No model called {name} comes with the app.")
    host = json.loads(f.read_text(encoding="utf-8"))
    if "setup" not in host:
        raise Problem(f"{name} has no setup.")
    return host


# ------------------------------------------------------------ programs
def works(command, test):
    try:
        return subprocess.run(command + test, capture_output=True, timeout=20).returncode == 0
    except (OSError, subprocess.SubprocessError):
        return False


def python_for(version):
    """The command for that exact Python (3.11, 3.12), or None."""
    own = [["py", "-" + version]] if WINDOWS else [["python" + version], [f"/Library/Frameworks/Python.framework/Versions/{version}/bin/python{version}"]]
    test = ["-c", f"import sys; sys.exit('%d.%d' % sys.version_info[:2] != '{version}')"]
    return next((c for c in own + [["python3"], ["python"]] if works(c, test)), None)


def use_node():
    """Puts Node 22 or newer first on the PATH (nvm's newest too); False when there is none."""
    test = ["-e", "process.exit(+process.versions.node.split('.')[0] >= 22 ? 0 : 1)"]
    number = lambda p: [int(x) if x.isdigit() else 0 for x in p.parts[-3].lstrip("v").split(".")]
    nvm = sorted((Path.home() / ".nvm/versions/node").glob("v*/bin/node"), key=number, reverse=True)
    for node in [shutil.which("node")] + [str(p) for p in nvm]:
        if node and works([node], test):
            os.environ["PATH"] = str(Path(node).parent) + os.pathsep + os.environ["PATH"]
            return True
    return False


INSTALL = {
    "python": ("Python {0}", "from python.org, or: brew install python@{0}", "winget install Python.Python.{0}"),
    "node": ("Node 22 or newer", "brew install node", "winget install OpenJS.NodeJS.LTS"),
    "ffmpeg": ("ffmpeg", "brew install ffmpeg", "winget install ffmpeg"),
    "git": ("git", "xcode-select --install", "winget install Git.Git"),
    "cmake": ("cmake", "brew install cmake", "winget install Kitware.CMake"),
    "swiftc": ("Apple's command line tools", "xcode-select --install", ""),
    "draw-things-cli": ("draw-things-cli", "brew install draw-things-cli", ""),
}


def missing(s):
    """The programs this setup needs that aren't here: [{name, how}]."""
    out = []
    for need in [n for part in s.get("needs", []) if mine(part) for n in part["programs"]] + (["python"] if s.get("python") else []):
        there = python_for(s["python"]) if need == "python" else use_node() if need == "node" else shutil.which(need)
        if not there:
            name, mac, windows = INSTALL[need]
            out.append({"name": name.format(s.get("python")), "how": (windows if WINDOWS else mac).format(s.get("python"))})
    return out


def cannot(s):
    """Why this computer can't run it at all, or an empty text."""
    only = s.get("only")
    if only == "mac" and OS != "mac":
        return "It runs on a Mac only."
    if only == "mac-or-windows" and OS not in ("mac", "windows"):
        return "It runs on a Mac or on Windows only."
    if only == "apple-silicon" and (OS != "mac" or platform.machine() != "arm64"):
        return "It runs on a Mac with Apple silicon only (M1 or newer)."
    return ""


# ------------------------------------------------------------ what is there
def venv_python(s, to):
    v = to / s.get("venv", ".venv")
    return v / "Scripts" / "python.exe" if WINDOWS else v / "bin" / "python"


def has_packages(s, to):
    if not s.get("python"):
        return True
    v = to / s.get("venv", ".venv")
    spots = [v / "Lib" / "site-packages"] if WINDOWS else list(v.glob("lib/python*/site-packages"))
    return venv_python(s, to).exists() and any((p / s["package"]).is_dir() for p in spots)


def right_packages(python, wanted):
    """Whether every package in requirements.txt is there in its exact version: then there is nothing to install."""
    look = ("import re, sys\nfrom importlib.metadata import version\n"
            "for l in open(sys.argv[1], encoding='utf-8'):\n"
            "    m = re.match(r'([\\w.-]+)(?:\\[.*?\\])?\\s*(==|@)\\s*(\\S+)', l)\n"
            "    if m and version(m[1]) != m[3] and (m[2] == '==' or not m[3]): sys.exit(1)\n")
    return python.exists() and works([str(python)], ["-c", look, str(wanted)])


def groups(s, extra=()):
    return [g for g in s.get("files", []) if mine(g) and (not g.get("with") or g["with"] in extra)]


def is_there(s, to):
    """Whether everything the setup makes is in the folder (its files by name, not read through); never on a computer that can't run it."""
    return (not cannot(s) and has_packages(s, to) and all((to / g["to"]).is_dir() if g.get("unpack") else (to / g["to"] / Path(f).name).is_file() for g in groups(s) for f in g["sha256"])
            and all(made(r, to) for r in s.get("run", []) if mine(r)) and not by_hand(s, to))


def made(r, to):
    """Whether a step's own files are all there (the last ones it writes, so a broken-off step doesn't count)."""
    return all((to / f).exists() for f in r["makes"])


def by_hand(s, to):
    """What only the person can put there, when it isn't there yet."""
    h = s.get("by_hand")
    return h["what"] if h and mine(h) and not any(any(to.glob(p)) for p in h["files"]) else ""


def about(name):
    host = read(name)
    s, to = host["setup"], folder_of(name)
    spot = to
    while not spot.exists():
        spot = spot.parent
    return {"name": name, "title": host["name"], "role": host["role"], "media": host.get("media", []), "logo": host.get("logo", ""), "use": use_of(host), "version": s["version"], "licence": s["licence"], "from": s.get("from", []),
            "disk_gb": s["disk_gb"], "needs_gb": host.get("needs_gb", s.get("memory_gb", 0)), "free_gb": round(shutil.disk_usage(spot).free / 1e9, 1), "folder": str(to),
            "there": is_there(s, to), "missing": missing(s), "cannot": cannot(s), "by_hand": by_hand(s, to)}


def use_of(host):
    """What it is for, in a sentence: its first usage note."""
    notes = host.get("usage_notes") or [host.get("note", "")]
    said = notes[0].replace("Use it for: ", "", 1)
    return said[:1].upper() + said[1:]


def folder_of(name):
    """The studio says where its models are (PS_MODELS); by hand it is the app's own user-data/models/."""
    return Path(os.environ.get("PS_MODELS") or HOSTS.parents[2] / "user-data" / "models") / name


# ------------------------------------------------------------ doing it
def checksum(f):
    h = hashlib.sha256()
    with open(f, "rb") as r:
        for b in iter(lambda: r.read(1 << 20), b""):
            h.update(b)
    return h.hexdigest()


def fetch(url, f, want):
    """One file, beside its place until it is whole and its checksum is right. A broken-off one goes on where it was."""
    if f.is_file() and checksum(f) == want:
        return say(f"   {f.name}: already here")
    part = f.with_name(f.name + ".part")
    if part.is_file() and checksum(part) == want:   # stopped just before its last step
        part.replace(f)
        return say(f"   {f.name}: downloaded and checked")
    p = subprocess.Popen(["curl", "-sSfL", "--retry", "3", "-C", "-", "-o", str(part), url])
    try:
        last = time.time()
        while p.poll() is None:
            time.sleep(0.2)
            if time.time() - last > 3 and part.exists():
                last = time.time()
                say(f"   {f.name}: {part.stat().st_size // 1_000_000} MB so far")
    finally:
        if p.poll() is None:
            p.kill()
    if p.returncode != 0:
        raise Problem(f"{f.name} couldn't be downloaded (curl said {p.returncode}). Check the internet, then set it up again: it goes on from where it stopped.")
    if checksum(part) != want:
        part.unlink()
        raise Problem(f"{f.name} isn't the version this app was tested with (its checksum is wrong), so it was deleted.")
    part.replace(f)
    say(f"   {f.name}: downloaded and checked")


def run(command, to, what):
    if subprocess.run(command, cwd=to, env=dict(os.environ, PS_FOLDER=str(to))).returncode != 0:
        raise Problem(f"{what} failed: its last lines are above.")


def files(s, to, extra):
    for g in groups(s, extra):
        place = to / g["to"]
        if g.get("unpack") and place.is_dir():
            say(f"   {g['to']}: already here")
            continue
        (to if g.get("unpack") else place).mkdir(parents=True, exist_ok=True)
        for path, want in g["sha256"].items():
            f = (to if g.get("unpack") else place) / Path(path).name
            fetch(f"{g['from']}/{path}", f, want)
            if g.get("unpack"):
                new = to / (g["to"] + ".new")
                shutil.rmtree(new, ignore_errors=True)
                with zipfile.ZipFile(f) as z:
                    z.extractall(new)   # its names are made safe by zipfile, and its checksum was right
                program = next(new.rglob(g["unpack"]), None)
                if not program:
                    raise Problem(f"{f.name} has no {g['unpack']} in it.")
                shutil.move(str(program.parent), str(place))
                shutil.rmtree(new, ignore_errors=True)
                f.unlink()


def set_up(name, to, extra):
    s = read(name)["setup"]
    if cannot(s):
        raise Problem(cannot(s))
    need = missing(s)
    if need:
        raise Problem("This has to be installed first:\n" + "\n".join(f"  {n['name']}: {n['how']}" for n in need))
    to.mkdir(parents=True, exist_ok=True)
    host = HOSTS / name
    python = venv_python(s, to)
    words = {"{folder}": str(to), "{host}": str(host), "{python}": str(python)}
    if any("{sdk}" in a for r in s.get("run", []) if mine(r) for c in r["commands"] for a in c):
        words["{sdk}"] = subprocess.run(["xcrun", "--show-sdk-path"], capture_output=True, text=True).stdout.strip()
    runs = [r for r in s.get("run", []) if mine(r)]
    total = bool(s.get("python")) + bool(groups(s, extra)) + len(runs)
    n = 0
    if s.get("python"):
        n += 1
        say(f"STEP {n} of {total}: its packages")
        if right_packages(python, host / "requirements.txt"):
            say("   already here")
        elif not python.exists():
            run(python_for(s["python"]) + ["-m", "venv", str(python.parent.parent)], to, "Making its Python folder")
        if not right_packages(python, host / "requirements.txt"):
            run([str(python), "-m", "pip", "install", "--disable-pip-version-check", "--no-cache-dir", "-r", str(host / "requirements.txt")], to, "Installing its packages")
    if groups(s, extra):
        n += 1
        say(f"STEP {n} of {total}: the model")
        files(s, to, extra)
    for r in runs:
        n += 1
        say(f"STEP {n} of {total}: {r['what']}")
        if made(r, to):
            say("   already here")
            continue
        for f in r.get("copy", []):
            shutil.copyfile(host / f, to / f)
        for c in r["commands"]:
            for k, v in words.items():
                c = [a.replace(k, v) for a in c]
            c[0] = shutil.which(c[0]) or c[0]   # npm is npm.cmd on Windows
            run(c, to, r["what"])
        if not made(r, to):
            raise Problem(f"{r['what']} ended without making {' and '.join(r['makes'])}.")
    for f, want in s.get("checked", {}).items():   # what another program fetched
        if (to / f).is_file() and checksum(to / f) != want:
            say(f"NOTE: {f} is another version than the one this app was tested with. It may still work.")
    left = by_hand(s, to)
    if left:
        raise Problem("One thing is left for you: " + left)
    say(f"DONE: {s['version']} is in {to}")


if __name__ == "__main__":
    ap = argparse.ArgumentParser(description="Sets up a model that comes with the app.")
    ap.add_argument("name", nargs="?")
    ap.add_argument("--to", help="its folder (user-data/models/<name> when not said)")
    ap.add_argument("--with", dest="extra", action="append", default=[], help="an optional part, such as small")
    ap.add_argument("--json", action="store_true")
    a = ap.parse_args()
    try:
        if a.name and not a.json:
            set_up(a.name, Path(a.to or folder_of(a.name)).resolve(), a.extra)
        else:
            names = [a.name] if a.name else sorted(p.parent.name for p in HOSTS.glob("*/pixel-host.json"))
            all_of = [about(n) for n in names]
            print(json.dumps(all_of) if a.json else "\n".join(f"{m['name']:24}{'set up' if m['there'] else 'not set up':12}{m['disk_gb']:>5} GB   {m['version']}" for m in all_of))
    except Problem as e:
        say(f"PROBLEM: {e}")
        sys.exit(1)
    except KeyboardInterrupt:
        sys.exit(1)
