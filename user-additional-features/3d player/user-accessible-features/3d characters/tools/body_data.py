"""MakeHuman's data, and small helpers for points and colours. (Part of make-body.py.)"""
import sys
import hashlib
import os

import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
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
                    faces.append((cur, wear.corners(t[1:])))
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
