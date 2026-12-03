"""3D characters: the things a body wears and carries (2026-12-03): clothes, hair, eyebrows, eyelashes, teeth, tongue, eyes,
lighter proxy bodies and skin textures, from MakeHuman's CC0 packs in user-data/makehuman-source/packs/.

OUR OWN CODE (MakeHuman's AGPL program was never copied or translated). The fitting files (.mhclo, .proxy) say, for each point of
a mesh, which one point of the base mesh it sits on, or which three with what weights plus an offset that grows with the body
(x_scale a b r: the offset is multiplied by |x(a) - x(b)| / r). The same weights carry the skin weights and the face shapes over,
so everything moves with the body.
"""
import hashlib
import io
import os

import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
PACKS = os.path.join(HERE, "..", "user-data", "makehuman-source", "packs")
KINDS = ("clothes", "hair", "eyebrows", "eyelashes", "teeth", "tongue", "proxymeshes", "skins")


def scan(packs=PACKS):
    """{kind: {id: its fitting file (.mhclo / .proxy), or a skin's .mhmat}}, and "eyes": {colour: texture}."""
    found = {k: {} for k in KINDS}
    found["eyes"] = {}
    if not os.path.isdir(packs):
        return found
    for pack in sorted(os.listdir(packs)):
        for kind in KINDS:
            d = os.path.join(packs, pack, kind)
            if not os.path.isdir(d):
                continue
            for item in sorted(os.listdir(d)):
                want = ".mhmat" if kind == "skins" else ".proxy" if kind == "proxymeshes" else ".mhclo"
                f = [n for n in sorted(os.listdir(os.path.join(d, item))) if n.endswith(want)]
                if f:
                    found[kind][item] = os.path.join(d, item, f[0])
        eyes = os.path.join(packs, pack, "eyes", "materials")
        if os.path.isdir(eyes):
            for n in sorted(os.listdir(eyes)):
                if n.endswith("_eye.png"):
                    found["eyes"][n[:-8]] = os.path.join(eyes, n)
    return found


def cover(item):
    """What a piece of clothing covers: full, top, bottom, shoes or hat."""
    n = item.lower()
    if n.startswith("shoes"):
        return "shoes"
    if "fedora" in n or "hat" in n.split("_"):
        return "hat"
    if any(w in n for w in ("suit", "dress", "tunic", "kimono")):
        return "full"
    if "shirt" in n or "top" in n or "sweater" in n:
        return "top"
    return "bottom"


def read_fit(path):
    head, scales, rows, delete, mode = {}, {}, [], set(), None
    with open(path, encoding="utf-8", errors="replace") as f:
        for line in f:
            t = line.split()
            if not t or t[0].startswith("#"):
                continue
            if t[0] == "verts":
                mode = "v"
                continue
            if t[0] == "delete_verts":
                mode = "d"
                t = t[1:]
                if not t:
                    continue
            if mode == "v":
                if t[0].isdigit() and len(t) == 1:
                    rows.append((int(t[0]),) * 3 + (1.0, 0.0, 0.0, 0.0, 0.0, 0.0))
                    continue
                if t[0].isdigit() and len(t) >= 9:
                    rows.append(tuple(int(x) for x in t[:3]) + tuple(float(x) for x in t[3:9]))
                    continue
                # (some files put a header line, e.g. material, between "verts 0" and the points: the list goes on)
            if mode == "d":
                if t[0].isdigit():
                    i = 0
                    while i < len(t):
                        if i + 2 < len(t) and t[i + 1] == "-":
                            delete.update(range(int(t[i]), int(t[i + 2]) + 1)); i += 3
                        else:
                            delete.add(int(t[i])); i += 1
                    continue
                mode = None
            if t[0] in ("x_scale", "y_scale", "z_scale"):
                scales["xyz".index(t[0][0])] = (int(t[1]), int(t[2]), float(t[3]))
            else:
                head[t[0]] = " ".join(t[1:])
    a = np.array(rows, "f8").reshape(-1, 9)
    return {"head": head, "scales": scales, "refs": a[:, :3].astype("i4"), "w": a[:, 3:6], "off": a[:, 6:9], "delete": delete, "dir": os.path.dirname(path), "path": path}


def fit(info, verts):
    """The fitted points, in the data's units, on the shaped base mesh."""
    s = np.ones(3)
    for axis, (a, b, r) in info["scales"].items():
        if r:
            s[axis] = abs(verts[a, axis] - verts[b, axis]) / r
    return (verts[info["refs"]] * info["w"][:, :, None]).sum(axis=1) + info["off"] * s


def per_row(w):
    """Rows of weights, each scaled to add up to 1 (a row of zeros stays zeros)."""
    return w / np.where(w.sum(axis=1, keepdims=True) == 0, 1, w.sum(axis=1, keepdims=True))


def carry(info, per_vertex):
    """A value of the base mesh's points (skin weights, a face shape) carried to the fitted mesh's points."""
    w = per_row(np.clip(info["w"], 0, None))
    return (per_vertex[info["refs"]] * w[:, :, None]).sum(axis=1)


def corners(words):
    """An .obj face line's corners: (point, picture coordinate), counted from 0; -1 where one isn't given."""
    return [tuple(int(i) - 1 if i else -1 for i in (w.split("/") + ["", ""])[:2]) for w in words]


def read_obj(path):
    v, vt, faces = [], [], []
    with open(path, encoding="utf-8", errors="replace") as f:
        for line in f:
            t = line.split()
            if not t:
                continue
            if t[0] == "v":
                v.append([float(x) for x in t[1:4]])
            elif t[0] == "vt":
                vt.append([float(x) for x in t[1:3]])
            elif t[0] == "f":
                faces.append(corners(t[1:]))
    return np.array(v, "f8"), vt, faces


def split(faces, vt):
    """Triangles over points split where their picture coordinates differ: (source point of each new point, uv, triangles)."""
    key, src, uv, tris = {}, [], [], []
    for c in faces:
        ids = []
        for v, t in c:
            if (v, t) not in key:
                key[(v, t)] = len(src); src.append(v); uv.append(vt[t] if t >= 0 else [0, 0])
            ids.append(key[(v, t)])
        for i in range(1, len(ids) - 1):
            tris.append([ids[0], ids[i], ids[i + 1]])
    return np.array(src, "i4"), np.array(uv, "f8"), np.array(tris, "i4")


def material_file(path):
    """A .mhmat: {texture?: path, color: [r, g, b], transparent: bool}."""
    out = {"texture": None, "color": [1.0, 1.0, 1.0], "transparent": False}
    if not path or not os.path.isfile(path):
        return out
    with open(path, encoding="utf-8", errors="replace") as f:
        for line in f:
            t = line.split()
            if len(t) < 2:
                continue
            if t[0] == "diffuseTexture":
                p = os.path.normpath(os.path.join(os.path.dirname(path), " ".join(t[1:])))
                if os.path.isfile(p):
                    out["texture"] = p
            elif t[0] == "diffuseColor" and len(t) >= 4:
                out["color"] = [float(x) for x in t[1:4]]
            elif t[0] == "transparent":
                out["transparent"] = t[1].lower() == "true"
    return out


def picture(path, side, cache):
    """A texture made small enough for the web: (bytes, mime, has see-through parts). Kept in the cache folder."""
    from PIL import Image
    key = os.path.join(cache, "tex", hashlib.md5(f"{path}:{side}:{os.path.getmtime(path)}".encode()).hexdigest())
    for ext, mime, alpha in ((".png", "image/png", True), (".jpg", "image/jpeg", False)):
        if os.path.isfile(key + ext):
            return open(key + ext, "rb").read(), mime, alpha
    im = Image.open(path)
    im = im.convert("RGBA") if im.mode in ("RGBA", "LA", "P", "PA") else im.convert("RGB")
    alpha = im.mode == "RGBA" and im.getchannel("A").getextrema()[0] < 245
    if not alpha:
        im = im.convert("RGB")
    im.thumbnail((side, side), Image.LANCZOS)
    b = io.BytesIO()
    if alpha:
        im.save(b, "PNG", optimize=True)
    else:
        im.save(b, "JPEG", quality=88)
    os.makedirs(os.path.dirname(key), exist_ok=True)
    with open(key + (".png" if alpha else ".jpg"), "wb") as f:
        f.write(b.getvalue())
    return b.getvalue(), "image/png" if alpha else "image/jpeg", alpha
