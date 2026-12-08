"""Builds tests/test-map.json (and test-map-methods.json): which test groups to run for which changed file.

    python3 tests/make_test_map.py              # runs the whole suite once with the tracer, then writes the map
    python3 tests/make_test_map.py --trace F    # writes the map from a trace made earlier

Run it on a copy of the app, like the tests (the suite takes about as long as a full run, a little more). Rebuild the
map after adding a test group or a source file; tests/api_test.py --changed says when the map is out of date.

How the map is built (nothing is guessed from names alone):
  - Java: tests/MapTracer.java watches the test servers (the main one and the ones some groups start) through the JDK's
    own debugger interface and notes, per group, every method that ran. A method that runs while the studio starts
    (or stops) maps to everything; so does a Java file no group ran.
  - Other files go to the groups that read them: the groups whose test code names them, the groups that ran a Java
    method that names them, the add-on's own groups for an add-on's files, page_checks for page files (only the page
    checks run the page's JavaScript). Start-up data (defaults/, templates/, settings.txt) maps to everything; the
    local model hosts no test runs (the tests use a stand-in host) map to "check by hand".
"""
import argparse
import inspect
import json
import os
import re
import socket
import subprocess
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import testmap  # noqa: E402
from testmap import ALL, BODY, ROOT  # noqa: E402

CORE_JAVA = ["src/main/java/pixelstudios/" + f + ".java" for f in ("Api", "Main", "Store", "Json", "U", "Config", "Layout", "AddOns")]
CORE = ["run.sh", "tests/api_test.py", "tests/testmap.py", "tests/test-map.json", "tests/test-map-methods.json"]   # these run everything
# A shared core file runs this broad smoke set (the core routes and one group per add-on, about 2½ minutes) plus the groups
# that run its changed methods; the whole suite, run once in a while by --changed, catches the rest.
SMOKE = ["basics", "security", "projects", "sites", "ideas", "settings", "reels", "saving", "editing", "media", "backup",
         "templates", "scenes", "generate", "page_checks", "addons", "publishing_addon", "watermarks_addon", "addons_3d",
         "voice_studio", "film_editor", "openverse", "commons", "lottie", "instagram", "youtube", "test_map"]
PATTERNS = {   # files with no line of their own (new files land here too)
    "research/**": {"how": "none", "why": "research notes, not part of the studio"},
    "defaults/local-model-hosts/**": {"how": "none", "why": "a local model host: the tests use a stand-in host, so no test runs it"},
    "defaults/**": {"how": "everything", "why": "built-in data the studio copies in or reads at start-up"},
    "templates/**": {"how": "everything", "why": "built-in templates the studio reads at start-up"},
}
NOT_TESTED = {
    ".gitignore": "git's list of files to leave out",
    "tests/MapTracer.java": "only used to build this map",
    "tests/make_test_map.py": "only used to build this map",
    "start.command": "the double-click starter (it only calls run.sh)",
}
EVERYTHING = {"settings.txt": "every test server reads it at start-up"}
DOCS = (".md", ".txt", "LICENSE")


def run_trace(out):
    """The whole suite once, with every test server reporting to the tracer."""
    jdwp, ctl = free_port(), free_port()
    env = {k: v for k, v in os.environ.items() if k != "JDK_JAVA_OPTIONS"}
    tracer = subprocess.Popen(["java", str(ROOT / "tests/MapTracer.java"), str(jdwp), str(ctl), str(out)], env=env,
                              stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True)
    if tracer.stdout.readline().strip() != "LISTENING":
        sys.exit("The tracer did not start:\n" + tracer.stdout.read())
    t0 = time.time()
    r = subprocess.run([sys.executable, str(ROOT / "tests/api_test.py")], cwd=ROOT, env={**env, "PIXEL_STUDIOS_TEST_TRACE": f"{jdwp},{ctl}"})
    tracer.wait(60)
    print(f"(traced run: {time.time() - t0:.0f}s" + (", some groups failed: their part of the map may be short)" if r.returncode else ")"))


def free_port():
    with socket.socket() as s:
        s.bind(("127.0.0.1", 0))
        return s.getsockname()[1]


def group_sources():
    """Each group's test code, with the helper functions it calls (and theirs), as one text."""
    import api_test as t
    funcs = {n: f for n, f in vars(t).items() if inspect.isfunction(f) and f.__module__ == t.__name__ and n != "main"}
    src = {n: inspect.getsource(f) for n, f in funcs.items()}
    out = {}
    for g, f in t.GROUPS.items():
        todo, seen = [f.__name__], set()
        while todo:
            n = todo.pop()
            if n in seen or n not in src:
                continue
            seen.add(n)
            todo += [w for w in set(re.findall(r"\b([A-Za-z_]\w*)\s*\(", src[n])) if w in funcs]
        out[g] = "\n".join(src[n] for n in seen)
    return list(t.GROUPS), out


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--trace", help="a trace made earlier (tests/MapTracer.java's output)")
    a = ap.parse_args()
    trace = Path(a.trace) if a.trace else ROOT / "build" / "test-trace.tsv"
    if not a.trace:
        trace.parent.mkdir(exist_ok=True)
        run_trace(trace)
    groups, gsrc = group_sources()
    files = testmap.tracked()
    java = {p.rsplit("/", 1)[1]: p for p in files if p.endswith(".java")}
    parts = {p: testmap.java_methods((ROOT / p).read_text(errors="replace")) for p in java.values()}

    # Java: every method each group ran
    ran = {}   # path -> key -> set of groups (or ALL)
    for line in trace.read_text().splitlines():
        g, f, ln, _ = (line.split("\t") + ["", "", "", ""])[:4]
        if f not in java or not ln.isdigit() or g == "_ready":   # _ready: the runner's "up yet?" requests during start-up
            continue
        p = java[f]
        key = testmap.method_at(parts[p], int(ln))
        slot = ran.setdefault(p, {})
        if g.startswith("_"):
            slot[key] = ALL
        elif slot.get(key) != ALL:
            slot.setdefault(key, set()).add(g)
    entries, methods = {}, {}
    for p in java.values():
        if p in NOT_TESTED:
            entries[p] = {"how": "none", "why": NOT_TESTED[p]}
            continue
        per = ran.get(p, {})
        gs = sorted({g for v in per.values() if v != ALL for g in v}, key=groups.index)
        methods[p] = {k: (ALL if v == ALL else sorted(v, key=groups.index)) for k, v in sorted(per.items())}   # core files too: other files' "who reads it"
        if p in CORE_JAVA:
            entries[p] = {"how": "smoke", "groups": [g for g in SMOKE if g in groups], "why": "a shared core file: the smoke set"}
            continue
        entries[p] = {"how": "traced", "groups": gs} if gs else {"how": "everything", "why": "only runs while the studio starts, or no test runs it"}

    # who names a file: the groups' test code, and the Java methods that ran (for files the code reads)
    method_text = []   # (path, key, text without comments)
    for p in java.values():
        code = testmap._blank((ROOT / p).read_text(errors="replace"), True).splitlines()
        for k, (s, e, _) in parts[p].items():
            if k != BODY:
                method_text.append((p, k, "\n".join(code[s - 1:e])))
    names = {}
    for p in files:
        names.setdefault(p.rsplit("/", 1)[-1], []).append(p)

    def token(p):
        base = p.rsplit("/", 1)[-1]
        return base if len(names[base]) == 1 else "/".join(p.split("/")[-2:])

    def from_tests(tok):
        return {g for g in groups if tok in gsrc[g]}

    def from_java(tok, docs=False):
        """The groups that run the methods naming tok; ALL if one runs at start-up (for documents: only if nothing else
        names it, since a start-up method that names a document mostly just builds its path)."""
        out, startup = set(), False
        for p, k, text in method_text:
            if tok in text:
                v = methods.get(p, {}).get(k)
                if v == ALL:
                    startup = True
                else:
                    out.update(v or [])
        return ALL if startup and not (docs and out) else out

    units = sorted((Path(p).parent.as_posix() for p in files if p.endswith("addon.json")), key=len, reverse=True)

    def unit_of(p):
        return next((u for u in units if p.startswith(u + "/")), None)

    unit_groups = {}
    for u in units:
        meta = json.loads((ROOT / u / "addon.json").read_text())
        toks = {u.rsplit("/", 1)[-1], meta.get("id", "")} - {""}
        gs = {g for g in groups for t in toks if f'"{t}"' in gsrc[g] or f"/{t}/" in gsrc[g] or f"'{t}'" in gsrc[g]}
        for jp in java.values():   # its own Java code
            if jp.startswith(u + "/") and entries.get(jp, {}).get("how") == "traced":
                specific = [k for k, v in methods[jp].items() if v != ALL and len(v) < len(groups) / 3]
                for k in specific:
                    gs.update(methods[jp][k])
        unit_groups[u] = gs

    for p in files:
        if p.endswith(".java") or p in CORE:
            continue
        if p in NOT_TESTED:
            entries[p] = {"how": "none", "why": NOT_TESTED[p]}; continue
        if p in EVERYTHING:
            entries[p] = {"how": "everything", "why": EVERYTHING[p]}; continue
        if any(testmap.fnmatch.fnmatch(p, pat) for pat in PATTERNS):
            gs = from_tests(token(p))
            if gs and p.startswith("defaults/local-model-hosts/"):
                entries[p] = {"how": "named", "groups": sorted(gs, key=groups.index), "why": "the groups whose tests read it"}
            elif p.startswith("defaults/local-model-samples/"):   # read only when a model is tried, by the code that names the folder
                jg = from_java("local-model-samples")
                if jg and jg != ALL:
                    entries[p] = {"how": "named", "groups": sorted(gs | jg, key=groups.index), "why": "the groups that run the code that reads the samples"}
            continue   # otherwise the pattern covers it
        tok, why = token(p), []
        gs = set(from_tests(tok))
        if gs:
            why.append("the tests name it")
        doc = p.endswith(DOCS)
        jg = from_java(p.rsplit("/", 1)[-1], doc)   # the code names a file by its bare name (an add-on's README.md, every addon.json)
        if doc and jg != ALL and "/" in p:   # a document can be read with its whole folder (the agents' docs)
            fg = from_java(f'"{p.rsplit("/", 2)[-2]}"', True)
            jg = jg | (fg if fg != ALL else set())
        if jg == ALL:
            entries[p] = {"how": "everything", "why": "the studio reads it while it starts"}; continue
        if jg:
            gs |= jg; why.append("the groups that run the code that reads it")
        if p.endswith(".py") and "/tools/" in p:   # a tool's own helper module
            stem = Path(p).stem
            for q in files:
                if q != p and q.endswith(".py") and re.search(rf"^\s*(from|import)\s+{re.escape(stem)}\b", (ROOT / q).read_text(errors="replace"), re.M):
                    gs |= from_tests(token(q)) | (from_java(token(q)) or set()) - {ALL}
                    why.append("the groups that run " + q.rsplit("/", 1)[-1])
        if p.startswith("static/") or "/page/" in p:
            gs.add("page_checks"); why.append("page files: the page checks run them")
            if p == "static/intro.html":
                gs.add("rv_intro")
        if p.endswith("start.sh") or p.endswith("addon.json"):
            gs |= from_tests("start.sh"); why.append("the groups that start add-ons on their own")
        u = unit_of(p)
        if u and not gs and not p.endswith(DOCS):
            gs |= unit_groups[u]; why.append(f"the groups that use the {u.rsplit('/', 1)[-1]} add-on")
        if gs:
            entries[p] = {"how": "named", "groups": sorted(gs, key=groups.index), "why": "; ".join(dict.fromkeys(why))}
        elif p.endswith(DOCS) or p.endswith((".png", ".svg", ".jpg", ".ico")) and not p.startswith("static/"):
            entries[p] = {"how": "none", "why": "a document or picture no test reads"}
        else:
            entries[p] = {"how": "everything", "why": "no test or code names it, so nothing narrower is safe"}

    m = {"about": "Which test groups run for which changed file. Made by tests/make_test_map.py from a traced run of the "
                  "whole suite; read by tests/api_test.py --changed. Do not edit by hand: rebuild it.",
         "made": time.strftime("%Y-%m-%d"), "groups": groups, "run_everything": CORE, "patterns": PATTERNS,
         "files": dict(sorted(entries.items()))}
    lines = ["{"] + [f'  {json.dumps(k)}: {json.dumps(v)},' for k, v in m.items() if k != "files"] + ['  "files": {']
    fl = [f"    {json.dumps(k)}: {json.dumps(v)}" for k, v in m["files"].items()]
    lines += [",\n".join(fl), "  }", "}"]
    testmap.MAP.write_text("\n".join(lines) + "\n")
    testmap.METHODS.write_text("{\n" + ",\n".join(f"  {json.dumps(p)}: {json.dumps(v)}" for p, v in sorted(methods.items())) + "\n}\n")
    m["methods"] = methods
    problems = testmap.check(m, groups, files)
    hows = {}
    for e in entries.values():
        hows[e["how"]] = hows.get(e["how"], 0) + 1
    print(f"tests/test-map.json: {len(entries)} files ({', '.join(f'{v} {k}' for k, v in sorted(hows.items()))}), "
          f"{len(CORE)} core files run everything; {sum(len(v) for v in methods.values())} Java methods mapped.")
    for x in problems:
        print("  ! " + x)


if __name__ == "__main__":
    main()
