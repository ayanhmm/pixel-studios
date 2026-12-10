"""The sliders and face shapes: which of MakeHuman's targets they mix. (Part of make-body.py.)"""
import sys
import json
import os

import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import wear  # noqa: E402


# ---- the sliders -----------------------------------------------------------------------------------------------------
AGES = [(1, "baby"), (11, "child"), (25, "young"), (90, "old")]


def three(x, names):
    """A 0..1 slider as weights of three: low, average, high."""
    x = min(1.0, max(0.0, x))
    return {names[0]: max(0.0, 1 - 2 * x), names[1]: 1 - abs(2 * x - 1), names[2]: max(0.0, 2 * x - 1)}


def macro_weights(s):
    g = min(1.0, max(0.0, s.get("gender", 0.5)))
    gw = {"female": 1 - g, "male": g}
    a = min(90.0, max(1.0, s.get("age", 25)))
    aw = {n: 0.0 for _, n in AGES}
    for (y0, n0), (y1, n1) in zip(AGES, AGES[1:]):
        if y0 <= a <= y1:
            f = (a - y0) / (y1 - y0)
            aw[n0] += 1 - f; aw[n1] += f
            break
    mw = three(s.get("muscle", 0.5), ("minmuscle", "averagemuscle", "maxmuscle"))
    ww = three(s.get("weight", 0.5), ("minweight", "averageweight", "maxweight"))
    h = min(1.0, max(0.0, s.get("height", 0.5)))
    hw = {"minheight": max(0.0, 1 - 2 * h), "maxheight": max(0.0, 2 * h - 1)}
    p = min(1.0, max(0.0, s.get("proportions", 0.5)))
    pw = {"uncommonproportions": max(0.0, 1 - 2 * p), "idealproportions": max(0.0, 2 * p - 1)}
    eth = {k: max(0.0, float(s.get(k, 1.0))) for k in ("african", "asian", "caucasian")}
    tot = sum(eth.values()) or 1.0
    eth = {k: v / tot for k, v in eth.items()}
    return gw, aw, mw, ww, hw, pw, eth


def macro_targets(s):
    gw, aw, mw, ww, hw, pw, eth = macro_weights(s)
    out = []
    for g, gv in gw.items():
        for a, av in aw.items():
            if gv * av <= 0:
                continue
            for e, ev in eth.items():
                out.append((f"macrodetails/{e}-{g}-{a}.target", gv * av * ev))
            for m, mv in mw.items():
                for w, wv in ww.items():
                    k = gv * av * mv * wv
                    if k <= 0:
                        continue
                    out.append((f"macrodetails/universal-{g}-{a}-{m}-{w}.target", k))
                    for hh, hv in hw.items():
                        out.append((f"macrodetails/height/{g}-{a}-{m}-{w}-{hh}.target", k * hv))
                    for pp, pv in pw.items():
                        out.append((f"macrodetails/proportions/{g}-{a}-{m}-{w}-{pp}.target", k * pv))
    return [(r, w) for r, w in out if w > 1e-6]


def detail_catalog(data):
    """The detail sliders: [{key, group, label, kind: range|single, min?, max?}], from the modifier lists (only those whose files exist)."""
    cat = []
    for fn in ("modeling_modifiers.json", "bodyshapes_modifiers.json"):
        p = data.path("modifiers", fn)
        if not os.path.isfile(p):
            continue
        for grp in json.load(open(p)):
            g = grp["group"]
            for m in grp["modifiers"]:
                if "target" not in m:
                    continue
                t = m["target"]
                if "min" in m:
                    files = (f"{g}/{t}-{m['min']}.target", f"{g}/{t}-{m['max']}.target")
                    if all(os.path.isfile(data.path("targets", f)) for f in files):
                        cat.append({"key": f"{g}/{t}-{m['min']}|{m['max']}", "group": g, "label": f"{t.replace('-', ' ')}: {m['min']} ↔ {m['max']}", "kind": "range", "min": m["min"], "max": m["max"], "files": list(files)})
                else:
                    f = f"{g}/{t}.target"
                    if os.path.isfile(data.path("targets", f)):
                        cat.append({"key": f"{g}/{t}", "group": g, "label": t.replace("-", " "), "kind": "single", "files": [f]})
    return [c for c in cat if c["group"] != "genitals"]


def detail_targets(data, s, cat):
    by = {c["key"]: c for c in cat}
    out = []
    for k, v in s.items():
        c = by.get(k)
        if not c:
            continue
        v = float(v)
        if c["kind"] == "range":
            if v < 0:
                out.append((c["files"][0], -min(1.0, -v)))
            elif v > 0:
                out.append((c["files"][1], min(1.0, v)))
        elif v > 0:
            out.append((c["files"][0], min(1.0, v)))
    return out


# ---- faces: the shapes a face can take, as morph targets ---------------------------------------------------------------------
FACE_SHAPES = {   # name → [(target file under expression/units/<ethnic>/, weight)]
    "blink": [("eye-left-closure", 1), ("eye-right-closure", 1)],
    "mouthOpen": [("mouth-open", 1)],
    "smile": [("mouth-elevation", 0.7), ("mouth-corner-puller", 0.8)],
    "angry": [("eyebrows-left-down", 1), ("eyebrows-right-down", 1), ("mouth-compression", 0.7), ("eye-left-slit", 0.4), ("eye-right-slit", 0.4)],
    "surprised": [("eyebrows-left-up", 1), ("eyebrows-right-up", 1), ("eye-left-opened-up", 1), ("eye-right-opened-up", 1), ("mouth-open", 0.6)],
    "worried": [("eyebrows-left-inner-up", 1), ("eyebrows-right-inner-up", 1), ("mouth-depression", 0.5)],
}


def face_units(data, eth, shape):
    """Every face shape of the data on its own, as "f-<name>"; a left or right one is named by the screen's side (the
    data's "left" is the character's own, so it is on the screen's right: "-r")."""
    out = {}
    folder = data.path("targets", "expression", "units", eth)
    for fn in sorted(os.listdir(folder)) if os.path.isdir(folder) else []:
        if not fn.endswith(".target"):
            continue
        name = fn[:-7]
        for word, side in (("-left", "-r"), ("-right", "-l")):
            if word + "-" in name:
                name = name.replace(word + "-", "-") + side
        t = data.target(f"expression/units/{eth}/{fn}")
        if t is not None:
            d = np.zeros(shape)
            d[t[0]] = t[1]
            if np.abs(d).max() > 0:
                out[("f-" + name)[:31]] = d
    return out


def catalog(data):
    """What the builder offers: the detail sliders, and what's downloaded to wear."""
    have = wear.scan()
    nice = lambda n: n.replace("toigo_", "").replace("elvs_", "").replace("wdg_", "").replace("mindfront_", "").replace("_", " ").replace("0", " ").replace("  ", " ").strip()
    return {"details": detail_catalog(data),
            "pieces": ["crown", "armband-l", "armband-r", "belt"],
            "clothes": [{"id": i, "label": nice(i), "covers": wear.cover(i)} for i in have["clothes"]],
            "hair": list(have["hair"]), "eyebrows": list(have["eyebrows"]), "eyelashes": list(have["eyelashes"]),
            "skins": list(have["skins"]), "eyes": list(have["eyes"]),
            "bodies": ["detailed"] + (["light", "muscle"] if have["proxymeshes"] else [])}
