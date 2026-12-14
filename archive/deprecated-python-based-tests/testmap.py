"""The test map: which test groups to run for which changed files (used by tests/api_test.py --changed / --files,
written by tests/make_test_map.py).

tests/test-map.json says, for every studio file, which groups run its code, built from what each group actually ran
(a traced run of the whole suite) and, for files that are not Java, from who reads them. Java files are mapped down to
each method: a change inside one method runs only the groups that ran that method. build/test-stamp.json keeps a hash
of every file (and of every Java method) from the last passing run; "--changed" compares against it, no git needed.
"""
import fnmatch
import hashlib
import json
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
MAP = ROOT / "tests" / "test-map.json"
METHODS = ROOT / "tests" / "test-map-methods.json"
STAMP = ROOT / "build" / "test-stamp.json"
SKIP_DIRS = {".git", "build", "user-data", "node_modules", "__pycache__", "models", ".claude"}
ALL = "ALL"   # pick() answers this when everything has to run
# Mostly the mapped groups, the whole suite once in a while (owner, 2026-12-09): --changed runs everything by itself
# when the last full pass is older than this many days, or this many --changed runs have passed since, whichever first.
FULL_SUITE_EVERY = {"days": 7, "runs": 10}
BODY = "(class body)"   # a Java file's fields, initialisers and class lines: everything outside its methods


def tracked():
    """Every studio file the map has to cover, as paths from the app folder (what rsync copies for a test run)."""
    out = []
    for p in ROOT.rglob("*"):
        rel = p.relative_to(ROOT)
        if any(part in SKIP_DIRS for part in rel.parts[:-1]) or not p.is_file():
            continue
        if p.name == ".DS_Store" or p.suffix == ".pyc" or p.name.endswith(".index.json") or rel.parts[0] in SKIP_DIRS:   # .index.json: the drawing desk writes them beside its packs
            continue
        out.append(rel.as_posix())
    return sorted(out)


def file_hash(path):
    return hashlib.sha1((ROOT / path).read_bytes()).hexdigest()[:16]


# ---------- Java: split a file into its methods ----------

_KEYWORDS = {"if", "for", "while", "switch", "catch", "synchronized", "try", "do", "else", "return", "new", "throw", "finally"}


def _blank(text, keep_strings):
    """The text with comments (and, unless keep_strings, string and char literals) turned into spaces; lines kept."""
    out, i, n = [], 0, len(text)
    while i < n:
        c = text[i]
        if text.startswith("//", i):
            j = text.find("\n", i)
            j = n if j < 0 else j
            out.append(" " * (j - i)); i = j
        elif text.startswith("/*", i):
            j = text.find("*/", i + 2)
            j = n if j < 0 else j + 2
            out.append(re.sub(r"[^\n]", " ", text[i:j])); i = j
        elif text.startswith('"""', i):
            j = text.find('"""', i + 3)
            j = n if j < 0 else j + 3
            out.append(text[i:j] if keep_strings else re.sub(r"[^\n]", " ", text[i:j])); i = j
        elif c in "\"'":
            j = i + 1
            while j < n and text[j] != c and text[j] != "\n":
                j += 2 if text[j] == "\\" else 1
            j = min(j + 1, n)
            out.append(text[i:j] if keep_strings else " " * (j - i)); i = j
        else:
            out.append(c); i += 1
    return "".join(out)


def java_methods(text):
    """{key: (first line, last line, hash)} for every method and constructor, plus BODY: (0, 0, hash of the rest).
    A key is Class.method (Outer.Inner.method for nested classes), with #2, #3 … for overloads; comments never count,
    and neither do the import lines (a method that uses a new import changes too)."""
    code, skel = _blank(text, True), _blank(text, False)
    line_at = [0] * (len(skel) + 1)
    ln = 1
    for i, ch in enumerate(skel):
        line_at[i] = ln
        if ch == "\n":
            ln += 1
    line_at[len(skel)] = ln
    stack, spans, last, seen = [], [], 0, {}
    for i, ch in enumerate(skel):
        if ch in ";}":
            if ch == "}" and stack:
                kind, name, start = stack.pop()
                if kind == "method":
                    spans.append((name, start, i + 1))
            last = i + 1
        elif ch == "{":
            header = skel[last:i]
            top = stack[-1][0] if stack else "class"
            kind, name = "block", None
            if top == "class":
                h = re.sub(r"@\w+(\([^()]*\))?", " ", header).strip()
                m = re.search(r"\b(class|interface|enum|record)\s+(\w+)", h)
                if m and "=" not in h[:m.start()] and "new " not in h[:m.start()]:
                    kind, name = "class", m.group(2)
                else:
                    m = re.search(r"(\w+)\s*\([^()]*(?:\([^()]*\)[^()]*)*\)\s*(throws\s[\w\s.,<>]+)?$", h)
                    cls = [f[1] for f in stack if f[0] == "class"]
                    if m and m.group(1) not in _KEYWORDS and "=" not in h[:m.start()] and "new " not in h[:m.start()] \
                            and (re.search(r"[\w>\]?]\s+$", h[:m.start()]) or (cls and m.group(1) == cls[-1])):
                        kind, name = "method", ".".join(cls + [m.group(1)])
            elif top in ("method", "block"):
                kind = "block"
            start = last + len(header) - len(header.lstrip())
            stack.append((kind, name, start))
            if kind != "method":
                last = i + 1
    out, outside, pos = {}, [], 0
    for name, a, b in sorted(spans, key=lambda s: s[1]):
        seen[name] = seen.get(name, 0) + 1
        key = name if seen[name] == 1 else f"{name}#{seen[name]}"
        body = "\n".join(l.rstrip() for l in code[a:b].splitlines())
        out[key] = (line_at[a], line_at[b - 1], hashlib.sha1(body.encode()).hexdigest()[:16])
        outside.append(code[pos:a]); pos = b
    outside.append(code[pos:])
    rest = "\n".join(l.rstrip() for l in "".join(outside).splitlines() if l.strip() and not re.match(r"\s*(import|package)\s", l))
    out[BODY] = (0, 0, hashlib.sha1(rest.encode()).hexdigest()[:16])
    return out


def method_at(parts, line):
    """The key of the method a line is in (BODY when it is in none)."""
    for key, (a, b, _) in parts.items():
        if key != BODY and a <= line <= b:
            return key
    return BODY


# ---------- stamps ----------

def make_stamp(paths, old=None):
    """Hashes of these files (and their Java methods), on top of an older stamp."""
    st = old or {"files": {}, "java": {}}
    for p in paths:
        if (ROOT / p).is_file():
            st["files"][p] = file_hash(p)
            if p.endswith(".java"):
                st["java"][p] = {k: v[2] for k, v in java_methods((ROOT / p).read_text(errors="replace")).items()}
        else:
            st["files"].pop(p, None)
            st["java"].pop(p, None)
    return st


def read_stamp():
    try:
        return json.loads(STAMP.read_text())
    except (OSError, ValueError):
        return None


def write_stamp(st):
    STAMP.parent.mkdir(parents=True, exist_ok=True)
    STAMP.write_text(json.dumps(st, indent=0, sort_keys=True))


def full_due(stamp):
    """Why the whole suite is due (None when it isn't)."""
    import time
    last, runs = stamp.get("last_full"), stamp.get("changed_runs", 0)
    if not last:
        return "no full pass on record yet"
    days = (time.time() - last) / 86400
    if days >= FULL_SUITE_EVERY["days"]:
        return f"the last full pass was {days:.0f} days ago (every {FULL_SUITE_EVERY['days']} days)"
    if runs >= FULL_SUITE_EVERY["runs"]:
        return f"{runs} --changed runs since the last full pass (every {FULL_SUITE_EVERY['runs']} runs)"
    return None


def changed_since(stamp):
    """Files added, changed or deleted since the stamp."""
    now = tracked()
    out = [p for p in now if stamp["files"].get(p) != file_hash(p)]
    out += [p for p in stamp["files"] if p not in set(now)]
    return sorted(out)


# ---------- picking ----------

def load_map():
    m = json.loads(MAP.read_text())
    try:
        m["methods"] = json.loads(METHODS.read_text())
    except (OSError, ValueError):
        m["methods"] = {}
    return m


def entry_for(m, path):
    """The map's entry for a path: its own line, else the first pattern that matches it."""
    if path in m["files"]:
        return m["files"][path]
    for pat, e in m.get("patterns", {}).items():
        if fnmatch.fnmatch(path, pat):
            return e
    return None


def pick(m, paths, stamp):
    """(groups to run or ALL, [(path, what it picks, why)], [paths no test reaches])."""
    picked, why, by_hand = set(), [], []
    every = False
    for p in paths:
        if p in m["run_everything"]:
            every = True; why.append((p, "everything", "the test runner, the map or run.sh")); continue
        e = entry_for(m, p)
        if e is None:
            every = True; why.append((p, "everything", "not in the test map (a new file?)")); continue
        groups = e.get("groups", [])
        if e["how"] == "everything":
            every = True; why.append((p, "everything", e.get("why", "start-up code or data"))); continue
        if e["how"] == "smoke":   # a shared core file: the smoke set, plus the groups that run its changed methods
            picked.update(groups)
            extra, note = set(), ""
            if (ROOT / p).is_file() and stamp and p in stamp.get("java", {}) and p in m["methods"]:
                old, new = stamp["java"][p], {k: v[2] for k, v in java_methods((ROOT / p).read_text(errors="replace")).items()}
                for k in (k for k in set(old) | set(new) if old.get(k) != new.get(k)):
                    g = m["methods"][p].get(k)
                    if g and g != ALL:
                        extra.update(g)
                note = f", plus {len(extra - set(groups))} groups that run its changed methods" if extra - set(groups) else ""
                picked.update(extra)
            why.append((p, "the smoke set" + note, "a shared core file; the whole suite catches the rest once in a while"))
            continue
        if e["how"] == "none":
            by_hand.append(p); why.append((p, "nothing", e.get("why", "no test reaches it") + ": check it by hand")); continue
        if p.endswith(".java") and (ROOT / p).is_file() and stamp and p in stamp.get("java", {}) and p in m["methods"]:
            old, new = stamp["java"][p], {k: v[2] for k, v in java_methods((ROOT / p).read_text(errors="replace")).items()}
            diff = sorted(k for k in set(old) | set(new) if old.get(k) != new.get(k))
            if not diff:
                why.append((p, "nothing", "only comments, blank space or imports changed")); continue
            per = m["methods"][p]
            for k in diff:
                g = per.get(k)
                if g == ALL:
                    every = True; why.append((p, "everything", f"{k} runs while the studio starts"))
                elif g:
                    picked.update(g); why.append((p, ", ".join(g), f"the groups that run {k}"))
                else:
                    picked.update(groups); why.append((p, ", ".join(groups) or "nothing", f"{k} is new or no test ran it, so every group that runs this file"))
            continue
        picked.update(groups)
        why.append((p, ", ".join(groups) or "nothing", e.get("why", "")))
    return (ALL if every else picked), why, by_hand


def check(m, groups, files=None):
    """What is wrong with the map: groups that no entry names, files no entry covers, groups it does not know."""
    files = tracked() if files is None else files
    named = set()
    for e in list(m["files"].values()) + list(m.get("patterns", {}).values()):
        named.update(e.get("groups", []))
    for per in m.get("methods", {}).values():
        for g in per.values():
            if g != ALL:
                named.update(g)
    problems = [f"group {g} is not in the map (a new group? run tests/make_test_map.py)" for g in groups if g not in m.get("groups", [])]
    problems += [f"no map entry names group {g}" for g in groups if g in m.get("groups", []) and g not in named and g != "test_map"]   # test_map runs no studio code: the map files themselves run everything
    problems += [f"{p} has no map entry" for p in files if p not in m["run_everything"] and entry_for(m, p) is None]
    return problems


# ---------- the saved trace (2026-12-10): a rebuild re-runs only the groups whose code changed ----------

TRACE = ROOT / "tests" / "test-trace.tsv"            # which Java lines each group ran, kept so the map can be rebuilt without a full traced run
TRACE_STAMP = ROOT / "tests" / "test-trace-stamp.json"   # what the trace was made from: each group's test code, each Java file
TRACE_FULL_EVERY = {"days": 14, "partials": 10}      # a full traced run once in a while catches what a partial one cannot (a new call between files)


def read_trace(text):
    """{(group, java file): set of lines}. Reads the tracer's raw lines (group, file, line, …) and the saved form (group, file, 1,2,3)."""
    out = {}
    for line in text.splitlines():
        g, f, ln = (line.split("\t") + ["", "", ""])[:3]
        nums = [int(x) for x in ln.split(",") if x.isdigit()]
        if g and f and nums:
            out.setdefault((g, f), set()).update(nums)
    return out


def write_trace(tr, path=None):
    (path or TRACE).write_text("".join(f"{g}\t{f}\t{','.join(map(str, sorted(v)))}\n" for (g, f), v in sorted(tr.items())))


def java_hashes(paths=None):
    """{bare file name: hash} of the studio's Java files."""
    return {p.rsplit("/", 1)[-1]: file_hash(p) for p in (paths or tracked()) if p.endswith(".java")}


def group_hashes(gsrc):
    return {g: hashlib.sha1(s.encode()).hexdigest()[:16] for g, s in gsrc.items()}


def stale_groups(trace, stamp, groups, ghash, jhash):
    """(groups to run again, Java files that changed). A group is stale when it has no trace yet, its test code changed,
    or a Java file it ran changed. Startup lines ("_…" groups) of a changed Java file are taken from the new run too."""
    changed = {f for f, h in jhash.items() if stamp["java"].get(f) != h}
    ran = {}
    for (g, f) in trace:
        ran.setdefault(g, set()).add(f)
    stale = [g for g in groups if g not in ran or stamp["groups"].get(g) != ghash[g] or ran[g] & changed]
    return stale, changed


def merge_trace(old, new, only, changed, groups):
    """The old trace with the re-run groups replaced by the new run's lines (and a changed Java file's start-up lines);
    groups that no longer exist are dropped."""
    keep = {k: v for k, v in old.items()
            if (k[0] in groups and k[0] not in only) or (k[0].startswith("_") and k[1] not in changed)}
    for k, v in new.items():
        if k[0] in only or (k[0].startswith("_") and k[1] in changed):
            keep[k] = v
    return keep


def trace_due(stamp):
    """Why a full traced run is due (None when a partial one will do)."""
    import time
    if not stamp or not TRACE.is_file():
        return "no saved trace yet"
    days = (time.time() - stamp.get("made_full", 0)) / 86400
    if days >= TRACE_FULL_EVERY["days"]:
        return f"the last full traced run was {days:.0f} days ago (every {TRACE_FULL_EVERY['days']} days)"
    if stamp.get("partials", 0) >= TRACE_FULL_EVERY["partials"]:
        return f"{stamp['partials']} partial rebuilds since the last full traced run (every {TRACE_FULL_EVERY['partials']})"
    return None
