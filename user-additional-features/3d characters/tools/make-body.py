"""3D characters: the body maker (2026-12-03). Turns a character spec (sliders) into one skinned, rigged .glb that the
3D player plays: python3 make-body.py spec.json out.glb [--data DIR].   python3 make-body.py --catalog  (the sliders, as JSON).

OUR OWN CODE. It reads MakeHuman's *data* (CC0: base mesh, targets, skeleton, skin weights, modifier lists, eyes; see
user-data/makehuman-source/ and its LICENSE.ASSETS.md) and does the arithmetic itself. MakeHuman's program (AGPL) was never copied or
translated: the formats were understood from the data files and their names.

The spec: {"sliders": {"gender": 0..1 (0 female, 1 male), "age": years (1..90), "muscle": 0..1, "weight": 0..1, "height": 0..1,
  "proportions": 0..1, "african": w, "asian": w, "caucasian": w (blended), ...detail sliders by key: -1..1 or 0..1},
 "colors": {"skin": "#rrggbb", "eyes": "#rrggbb"}, "pieces": [{"piece": "crown", "color": "#e8b923"}, ...], "name": "..."}
Everything is in metres, facing +z, y up; the character's left (".L" bones) is at +x.
"""
import hashlib
import json
import math
import os
import sys

import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.join(HERE, "..", "..", "3d player", "tools"))
from glbwrite import Glb, translate  # noqa: E402
sys.path.insert(0, HERE)
import wear  # noqa: E402

DEFAULT_DATA = os.path.join(HERE, "..", "user-data", "makehuman-source", "makehuman-master", "makehuman", "data")
CACHE = os.path.join(HERE, "..", "user-data", "cache")
SCALE = 0.1   # the data's unit is a decimetre


class Data:
    def __init__(self, root):
        self.root = root
        self.tcache = {}
        os.makedirs(os.path.join(CACHE, "targets"), exist_ok=True)

    def path(self, *p):
        return os.path.join(self.root, *p)

    # ---- the base mesh (an .obj with groups)
    def base(self):
        v, vt, faces, groups, cur = [], [], [], {}, None
        with open(self.path("3dobjs", "base.obj")) as f:
            for line in f:
                t = line.split()
                if not t:
                    continue
                if t[0] == "v":
                    v.append([float(x) for x in t[1:4]])
                elif t[0] == "vt":
                    vt.append([float(x) for x in t[1:3]])
                elif t[0] == "g":
                    cur = t[1]
                elif t[0] == "f":
                    c = [tuple(int(i) - 1 if i else -1 for i in (w.split("/") + ["", ""])[:2]) for w in t[1:]]
                    faces.append((cur, c))
        return np.array(v, "f8"), np.array(vt, "f8"), faces

    def target(self, rel):
        """A target file: (indices, offsets), or None. Parsed once and kept as an .npz in this add-on's user-data/cache/."""
        if rel in self.tcache:
            return self.tcache[rel]
        src = self.path("targets", rel)
        if not os.path.isfile(src):
            self.tcache[rel] = None
            return None
        key = os.path.join(CACHE, "targets", hashlib.md5(rel.encode()).hexdigest() + ".npz")
        if os.path.isfile(key) and os.path.getmtime(key) >= os.path.getmtime(src):
            z = np.load(key)
            r = (z["i"], z["d"])
        else:
            idx, d = [], []
            with open(src) as f:
                for line in f:
                    if line.startswith("#") or not line.strip():
                        continue
                    t = line.split()
                    if len(t) >= 4:
                        idx.append(int(t[0])); d.append([float(t[1]), float(t[2]), float(t[3])])
            r = (np.array(idx, "i4"), np.array(d, "f8").reshape(-1, 3))
            np.savez(key, i=r[0], d=r[1])
        self.tcache[rel] = r
        return r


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


def apply(verts, targets, data):
    out = verts.copy()
    for rel, w in targets:
        t = data.target(rel)
        if t is None or not w:
            continue
        out[t[0]] += t[1] * w
    return out


def hexrgb(h, default):
    try:
        h = h.lstrip("#")
        return [int(h[i:i + 2], 16) / 255 for i in (0, 2, 4)]
    except Exception:
        return default


def srgb2lin(c):
    return [((x + 0.055) / 1.055) ** 2.4 if x > 0.04045 else x / 12.92 for x in c]


def normals(pos, tris):
    n = np.zeros_like(pos)
    a, b, c = pos[tris[:, 0]], pos[tris[:, 1]], pos[tris[:, 2]]
    fn = np.cross(b - a, c - a)
    for k in range(3):
        np.add.at(n, tris[:, k], fn)
    ln = np.linalg.norm(n, axis=1, keepdims=True)
    return n / np.where(ln == 0, 1, ln)


# ---- pieces: outfit parts made from simple shapes on a bone ---------------------------------------------------------------------
def ring(center, axis_u, axis_v, radius, tube, n=24, m=8):
    """A tube bent into a ring (positions, triangles) in the plane spanned by u, v."""
    pos, tri = [], []
    for i in range(n):
        a = 2 * math.pi * i / n
        d = axis_u * math.cos(a) + axis_v * math.sin(a)
        up = np.cross(axis_u, axis_v)
        for j in range(m):
            b = 2 * math.pi * j / m
            pos.append(center + d * (radius + tube * math.cos(b)) + up * tube * math.sin(b))
    for i in range(n):
        for j in range(m):
            a0, a1, b0, b1 = i, (i + 1) % n, j, (j + 1) % m
            p00, p01, p10, p11 = a0 * m + b0, a0 * m + b1, a1 * m + b0, a1 * m + b1
            tri += [[p00, p10, p11], [p00, p11, p01]]
    return np.array(pos, "f8"), np.array(tri, "i4")


def crown(center, radius, height, points=7):
    pos, tri = [], []
    n = points * 2
    for i in range(n):
        a = 2 * math.pi * i / n
        r = radius * (1.0 if i % 2 == 0 else 0.97)
        top = height * (1.0 if i % 2 == 0 else 0.45)
        pos.append(center + np.array([math.cos(a) * r, 0, math.sin(a) * r]))
        pos.append(center + np.array([math.cos(a) * r, top, math.sin(a) * r]))
    for i in range(n):
        j = (i + 1) % n
        b0, t0, b1, t1 = 2 * i, 2 * i + 1, 2 * j, 2 * j + 1
        tri += [[b0, b1, t1], [b0, t1, t0], [b0, t1, b1], [b0, t0, t1]]
    return np.array(pos, "f8"), np.array(tri, "i4")


def build(spec, data, out):
    s = spec.get("sliders", {})
    cat = detail_catalog(data)
    v0, vt, faces = data.base()
    body_faces = [c for g, c in faces if g == "body"]
    verts = apply(v0, macro_targets(s) + detail_targets(data, s, cat), data)
    have = wear.scan()
    female = s.get("gender", 0.5) < 0.5
    age = s.get("age", 25)
    eth = max(("caucasian", "african", "asian"), key=lambda e: s.get(e, 1.0 if e == "caucasian" else 0.0))
    colors = spec.get("colors", {})
    tints = spec.get("tints", {})
    # ---- the skeleton: each joint where the shaped mesh puts it
    sk = json.load(open(data.path("rigs", "default.mhskel")))
    joint_pos = {n: verts[np.array(ix)].mean(axis=0) * SCALE for n, ix in sk["joints"].items()}
    bones = sk["bones"]
    order, seen = [], set()

    def add(n):
        if n in seen:
            return
        seen.add(n)
        if bones[n]["parent"]:
            add(bones[n]["parent"])
        order.append(n)
    for n in bones:
        add(n)
    index = {n: i for i, n in enumerate(order)}
    head = {n: joint_pos[bones[n]["head"]] for n in order}
    # the base mesh's skin weights, as one table (point x bone): everything worn takes its weights from it
    base_w = np.zeros((len(v0), len(order)), "f4")
    for bn, lst in json.load(open(data.path("rigs", "default_weights.mhw")))["weights"].items():
        if bn in index:
            for vo, wt in lst:
                base_w[vo, index[bn]] += wt
    base_w[base_w.sum(axis=1) == 0, index["spine05"]] = 1

    def strongest(table):   # the 4 strongest bones of each point
        j = np.argsort(-table, axis=1)[:, :4]
        w = np.take_along_axis(table, j, axis=1)
        w = w / np.where(w.sum(axis=1, keepdims=True) == 0, 1, w.sum(axis=1, keepdims=True))
        return j.astype("u2"), w.astype("f4")

    shapes = {}   # face shapes, as offsets of the base mesh's points
    for name, parts in FACE_SHAPES.items():
        d = np.zeros_like(verts)
        for f, wt in parts:
            t = data.target(f"expression/units/{eth}/{f}.target")
            if t is not None:
                d[t[0]] += t[1] * wt
        if np.abs(d).max() > 0:
            shapes[name] = d
    shapes.update(face_units(data, eth, v0.shape))   # …and every small face shape by itself

    g = Glb()
    materials, meshes, mesh_nodes, images, textures, tex_at = [], [], [], [], [], {}

    def texture(path, side):
        if (path, side) not in tex_at:
            raw, mime, alpha = wear.picture(path, side, CACHE)
            images.append({"bufferView": g.image(raw), "mimeType": mime})
            textures.append({"source": len(images) - 1, "sampler": 0})
            tex_at[(path, side)] = (len(textures) - 1, alpha)
        return tex_at[(path, side)]

    def material(name, color="#ffffff", tex=None, side=1024, rough=0.8, metal=0.0, cut=None, double=False, soft=False):
        m = {"name": name, "pbrMetallicRoughness": {"baseColorFactor": srgb2lin(hexrgb(color, [1, 1, 1])) + [1], "metallicFactor": metal, "roughnessFactor": rough}}
        if tex:
            at, alpha = texture(tex, side)
            m["pbrMetallicRoughness"]["baseColorTexture"] = {"index": at}
            if alpha and soft:
                m["alphaMode"] = "BLEND"   # brows and lashes: soft edges
            elif alpha and cut is not None:
                m["alphaMode"], m["alphaCutoff"] = "MASK", cut
        if double:
            m["doubleSided"] = True
        materials.append(m)
        return len(materials) - 1

    def mesh(name, P, N, tris, J, W, mat, uv=None, morphs=None):
        attrs = {"POSITION": g.accessor(P, "VEC3", "f4", 34962, True), "NORMAL": g.accessor(N, "VEC3", "f4", 34962),
                 "JOINTS_0": g.accessor(J, "VEC4", "u2", 34962), "WEIGHTS_0": g.accessor(W, "VEC4", "f4", 34962)}
        if uv is not None:
            attrs["TEXCOORD_0"] = g.accessor(uv * [1, -1] + [0, 1], "VEC2", "f4", 34962)
        prim = {"attributes": attrs, "indices": g.accessor(tris.reshape(-1), "SCALAR", "u4", 34963), "material": mat}
        m = {"name": name, "primitives": [prim]}
        moving = {k: d for k, d in (morphs or {}).items() if np.abs(d).max() > 1e-6}
        if moving:
            prim["targets"] = [{"POSITION": g.sparse(d)} for d in moving.values()]
            m["weights"], m["extras"] = [0.0] * len(moving), {"targetNames": list(moving)}
        meshes.append(m)
        mesh_nodes.append({"name": name, "mesh": len(meshes) - 1, "skin": 0})

    tops = []   # how high things on the head reach (a crown sits above the hair)

    def worn(name, path, mat_args, hidden=None):
        """A fitted mesh (.mhclo / .proxy) on this body."""
        info = wear.read_fit(path)
        ov, ovt, ofaces = wear.read_obj(os.path.join(info["dir"], info["head"].get("obj_file", "")))
        if len(ov) != len(info["refs"]):
            raise ValueError(f"{name}: its fitting file has {len(info['refs'])} points, its mesh {len(ov)}")
        P = wear.fit(info, verts) * SCALE
        if hidden:   # (a proxy body) faces whose points all sit on hidden skin
            gone = np.array([all(int(r) in hidden for r in info["refs"][i]) for i in range(len(ov))])
            ofaces = [c for c in ofaces if not all(gone[v] for v, _ in c)]
        src, uv, tris = wear.split(ofaces, ovt)
        full = np.zeros((len(ov), 3), "i4")
        _, _, plain = wear.split([[(v, -1) for v, _ in c] for c in ofaces], [])
        psrc = wear.split([[(v, -1) for v, _ in c] for c in ofaces], [])[0]
        nrm_u = np.zeros((len(ov), 3)); nrm_u[psrc] = normals(P[psrc], plain)
        J, W = strongest(wear.carry(info, base_w))
        morphs = {k: (wear.carry(info, d) * SCALE)[src] for k, d in shapes.items()}
        mm = wear.material_file(os.path.join(info["dir"], info["head"].get("material", "")))
        kw = dict(mat_args)
        kw.setdefault("tex", mm["texture"])
        mesh(name, P[src], nrm_u[src], tris, J[src], W[src], material(name, **kw), uv, morphs)
        tops.append((name, float(P[:, 1].max())))
        return info

    # ---- what's chosen
    default_clothes = (["female_casualsuit01"] if female else ["male_casualsuit01"]) + ["shoes01"]
    clothes = [c for c in spec.get("clothes", default_clothes) if c in have["clothes"]]
    hair = spec.get("hair", "long01" if female else "short02")
    brows = spec.get("eyebrows", "eyebrow001")
    lashes = spec.get("eyelashes", "eyelashes01")
    hidden = set()
    for c in clothes:
        hidden |= wear.read_fit(have["clothes"][c])["delete"]
    # ---- the body: the full mesh, or a lighter proxy of it
    skin = spec.get("skin", "auto")
    if skin == "auto":
        skin = f"{'young' if age < 40 else 'middleage' if age < 65 else 'old'}_{eth}_{'female' if female else 'male'}"
    skin_tex = wear.material_file(have["skins"].get(skin))["texture"] if skin in have["skins"] else None
    skin_args = {"tex": skin_tex, "side": 1024, "color": tints.get("skin", "#ffffff"), "rough": 0.7} if skin_tex else {"color": colors.get("skin", "#e0ac8c"), "rough": 0.75}
    body = spec.get("body", "detailed")
    proxy = {"light": "female_generic" if female else "male_generic", "muscle": "female_muscle_13442" if female else "male_muscle_13290"}.get(body)
    src, uv, tris = wear.split(body_faces, list(vt))
    nrm_all = np.zeros_like(verts)
    plain_src, _, plain_tris = wear.split([[(v, -1) for v, _ in c] for c in body_faces], [])
    nrm_all[plain_src] = normals(verts[plain_src], plain_tris)
    pos = verts[src] * SCALE
    J, W = strongest(base_w[src])
    if proxy and proxy in have["proxymeshes"]:
        worn("Body", have["proxymeshes"][proxy], skin_args, hidden)
    else:
        shown = [c for c in body_faces if not all(v in hidden for v, _ in c)]
        s2, uv2, t2 = wear.split(shown, list(vt))
        J2, W2 = strongest(base_w[s2])
        mesh("Body", verts[s2] * SCALE, nrm_all[s2], t2, J2, W2, material("skin", **skin_args), uv2, {k: d[s2] * SCALE for k, d in shapes.items()})
    # ---- eyes, teeth, tongue, brows, lashes, hair, clothes
    eyes = spec.get("eyes", "brown" if eth != "caucasian" else "blue")
    eye_tex = have["eyes"].get(eyes) or data.path("eyes", "materials", "brown_eye.png")
    worn("Eyes", data.path("eyes", "low-poly", "low-poly.mhclo"), {"tex": eye_tex, "side": 512, "rough": 0.25, "color": "#ffffff"})
    for kind, name in (("teeth", "teeth_base"), ("tongue", "tongue01")):
        if name in have[kind]:
            worn(kind.title(), have[kind][name], {"side": 512, "rough": 0.5, "cut": 0.5})
    hair_color = colors.get("hair", "#ffffff")
    if brows in have["eyebrows"]:
        worn("Eyebrows", have["eyebrows"][brows], {"side": 512, "soft": True, "double": True, "color": hair_color})
    if lashes in have["eyelashes"]:
        worn("Eyelashes", have["eyelashes"][lashes], {"side": 512, "soft": True, "double": True, "color": "#222222"})
    if hair in have["hair"]:
        worn("Hair", have["hair"][hair], {"side": 768, "cut": 0.35, "double": True, "color": hair_color, "rough": 0.65})
    for c in clothes:
        worn(c, have["clothes"][c], {"side": 768, "cut": 0.5, "double": True, "color": tints.get(c, "#ffffff"), "rough": 0.85})
    # ---- never bare: where no clothing was chosen (or none is downloaded), a plain one cut from the body's own skin
    covered = {wear.cover(c) for c in clothes}
    plain = []
    if "full" not in covered:
        if "top" not in covered and (female or "bottom" not in covered):
            plain.append({"piece": "shirt", "color": spec.get("outfit_colors", {}).get("shirt", "#c0392b")})
        if "bottom" not in covered:
            plain.append({"piece": "shorts", "color": spec.get("outfit_colors", {}).get("shorts", "#2c3e75")})
    # ---- pieces (crown, armbands, belt) and the plain garments
    on_head = [y for n, y in tops if n in ("Hair", "Body") or wear.cover(n) == "hat"]
    wanted = plain + [p for p in spec.get("pieces", []) if p.get("piece") not in {x["piece"] for x in plain}]
    for pm in pieces(wanted, verts * SCALE, src, pos, nrm_all[src], tris, J, W, order, index, head, g, materials, max(on_head, default=None)):
        meshes.append(pm); mesh_nodes.append({"name": pm["name"], "mesh": len(meshes) - 1, "skin": 0})
    # ---- the nodes: bones, then meshes. The arms stand lowered (the mesh is bound with them out).
    nodes = []
    for n in order:
        p = bones[n]["parent"]
        nodes.append({"name": n, "translation": [float(x) for x in head[n] - (head[p] if p else 0)]})
    down = math.radians(float(spec.get("arms_down", 24)))
    for side, sign in (("L", -1), ("R", 1)):
        nodes[index[f"upperarm01.{side}"]]["rotation"] = [0.0, 0.0, math.sin(sign * down / 2), math.cos(down / 2)]
    for n in order:
        if bones[n]["parent"]:
            nodes[index[bones[n]["parent"]]].setdefault("children", []).append(index[n])
    root = [i for i, n in enumerate(order) if not bones[n]["parent"]]
    ibm = g.accessor([translate(-head[n]) for n in order], "MAT4", "f4")
    first = len(nodes)
    nodes += mesh_nodes
    gltf = {"scene": 0, "scenes": [{"nodes": root + list(range(first, len(nodes)))}], "nodes": nodes, "meshes": meshes, "materials": materials,
            "skins": [{"joints": list(range(len(order))), "inverseBindMatrices": ibm, "skeleton": root[0]}],
            "extras": {"pixelstudios": {"maker": "3d-characters", "name": spec.get("name", ""), "spec": spec}}}
    if images:
        gltf["images"], gltf["textures"], gltf["samplers"] = images, textures, [{"magFilter": 9729, "minFilter": 9987}]
    g.save(out, gltf)
    return {"vertices": int(sum(1 for _ in src)), "bones": len(order), "morphs": list(shapes), "meshes": [m["name"] for m in meshes], "skin": skin if skin_tex else "plain"}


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


GARMENTS = ("shirt", "shorts", "trousers")


def garment(kind, pos, nrm, tris, J, W, order, index, head, inflate):
    """A garment: the body's own triangles in the region it covers, pushed out a little along their normals."""
    names = np.array([order[b] for b in J[:, 0]])
    starts = lambda *p: np.array([any(n.startswith(x) for x in p) for n in names])
    t_along = np.zeros(len(pos))
    for side in "LR":
        for top, bot in ((f"upperarm01.{side}", f"lowerarm01.{side}"), (f"upperleg01.{side}", f"lowerleg01.{side}")):
            a, b = head[top], head[bot]
            m = np.array([n.endswith(f".{side}") and (n.startswith("upperarm") or n.startswith("upperleg")) and n.endswith(f".{side}") and ((top.startswith("upperarm")) == n.startswith("upperarm")) for n in names])
            d = b - a
            t_along[m] = ((pos[m] - a) @ d) / (d @ d)
    hip = head["spine05"][1] if "spine05" in head else 0.9
    if kind == "shirt":
        sel = starts("spine", "clavicle", "shoulder", "breast", "upperarm") & ~starts("spine05")
        sel &= ~(starts("upperarm") & (t_along > 0.6))
        sel &= pos[:, 1] > hip + 0.03
    elif kind == "shorts":
        sel = starts("root", "pelvis", "spine05", "upperleg") & ~(starts("upperleg") & (t_along > 0.5))
        sel &= pos[:, 1] < hip + 0.09
    else:
        sel = starts("root", "pelvis", "spine05", "upperleg", "lowerleg") & (pos[:, 1] < hip + 0.09)
        low = head["foot.L"][1] + 0.05
        sel &= pos[:, 1] > low
    keep = sel[tris].all(axis=1)
    if not keep.any():
        return None
    t = tris[keep]
    used = np.unique(t)
    remap = -np.ones(len(pos), "i4"); remap[used] = np.arange(len(used))
    nr = nrm
    P = pos[used] + nr[used] * inflate
    return P, nr[used], remap[t], J[used], W[used]


def pieces(specs, vm, src, pos, nrm, tris, J, W, order, index, head, g, materials, top_y=None):
    out = []
    for sp in specs:
        name = sp.get("piece", "")
        col = srgb2lin(hexrgb(sp.get("color", "#e8b923"), [0.9, 0.7, 0.1]))
        P = T = None
        bone = "head"
        if name == "crown":
            hd = head["head"]
            hv = pos[(J[:, 0] == index["head"])]
            r = float(np.abs(hv[:, 0]).max()) * 0.95 if len(hv) else 0.08
            top = float(hv[:, 1].max()) if len(hv) else hd[1] + 0.15
            top = max(top, (top_y or top) - 0.012)
            P, T = crown(np.array([hd[0], top - 0.07, hd[2] + 0.0]), r, 0.07)
        elif name in ("armband-l", "armband-r"):
            side = "L" if name.endswith("l") else "R"
            bone = f"upperarm01.{side}"
            a, b = head[bone], head[f"lowerarm01.{side}"]
            c = a + (b - a) * 0.5
            ax = (b - a) / (np.linalg.norm(b - a) or 1)
            u = np.cross(ax, [0, 0, 1]); u /= np.linalg.norm(u) or 1
            vv = np.cross(ax, u)
            sel = pos[J[:, 0] == index[bone]]
            rad = float(np.mean(np.linalg.norm(np.cross(sel - c, ax), axis=1))) if len(sel) else 0.04
            P, T = ring(c, u, vv, rad * 1.04 + 0.002, 0.007)
        elif name == "belt":
            bone = "spine05"
            a = head["spine05"]
            sel = pos[(J[:, 0] == index["spine05"]) & (pos[:, 1] < a[1] + 0.05) & (pos[:, 1] > a[1] - 0.05)]
            rx = float(np.abs(sel[:, 0]).max()) if len(sel) else 0.15
            rz = float(np.abs(sel[:, 2]).max()) if len(sel) else 0.1
            P, T = ring(np.array([a[0], a[1], a[2]]), np.array([1.0, 0, 0]) * 1, np.array([0, 0, 1.0]), max(rx, rz) * 1.08, 0.012)
        if name in GARMENTS:   # cut from the body's own skin, a little bigger, so it moves exactly with the body
            gm = garment(name, pos, nrm, tris, J, W, order, index, head, sp.get("inflate", 0.006))
            if gm is None:
                continue
            materials.append({"name": name, "pbrMetallicRoughness": {"baseColorFactor": col + [1], "metallicFactor": 0, "roughnessFactor": 0.85}, "doubleSided": True})
            attrs = {"POSITION": g.accessor(gm[0], "VEC3", "f4", 34962, True), "NORMAL": g.accessor(gm[1], "VEC3", "f4", 34962),
                     "JOINTS_0": g.accessor(gm[3], "VEC4", "u2", 34962), "WEIGHTS_0": g.accessor(gm[4], "VEC4", "f4", 34962)}
            out.append({"name": name, "primitives": [{"attributes": attrs, "indices": g.accessor(gm[2].reshape(-1), "SCALAR", "u4", 34963), "material": len(materials) - 1}]})
            continue
        if P is None:
            continue
        Wt = np.zeros((len(P), 4), "f4"); Wt[:, 0] = 1
        Jt = np.zeros((len(P), 4), "u2"); Jt[:, 0] = index[bone]
        materials.append({"name": name, "pbrMetallicRoughness": {"baseColorFactor": col + [1], "metallicFactor": 0.15, "roughnessFactor": 0.35}, "emissiveFactor": [c * 0.12 for c in col], "doubleSided": True})
        attrs = {"POSITION": g.accessor(P, "VEC3", "f4", 34962, True), "NORMAL": g.accessor(normals(P, T), "VEC3", "f4", 34962),
                 "JOINTS_0": g.accessor(Jt, "VEC4", "u2", 34962), "WEIGHTS_0": g.accessor(Wt, "VEC4", "f4", 34962)}
        out.append({"name": name, "primitives": [{"attributes": attrs, "indices": g.accessor(T.reshape(-1), "SCALAR", "u4", 34963), "material": len(materials) - 1}]})
    return out


def main():
    a = [x for x in sys.argv[1:] if not x.startswith("--")]
    opts = {x.split("=")[0]: (x.split("=", 1)[1] if "=" in x else True) for x in sys.argv[1:] if x.startswith("--")}
    data = Data(opts.get("--data") or DEFAULT_DATA)
    if "--catalog" in opts:
        print(json.dumps(catalog(data)))
        return
    spec = json.load(open(a[0]))
    print(json.dumps(build(spec, data, a[1])))


if __name__ == "__main__":
    main()
