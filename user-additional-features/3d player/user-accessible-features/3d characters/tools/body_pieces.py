"""Garments and outfit pieces made from simple shapes. (Part of make-body.py.)"""
import math

import numpy as np

from body_data import hexrgb, normals, srgb2lin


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


def skinned(g, P, N, J, W):
    """What every skinned primitive has: its points, their normals, and which bones carry each point, how much."""
    return {"POSITION": g.accessor(P, "VEC3", "f4", 34962, True), "NORMAL": g.accessor(N, "VEC3", "f4", 34962),
            "JOINTS_0": g.accessor(J, "VEC4", "u2", 34962), "WEIGHTS_0": g.accessor(W, "VEC4", "f4", 34962)}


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
            attrs = skinned(g, gm[0], gm[1], gm[3], gm[4])
            out.append({"name": name, "primitives": [{"attributes": attrs, "indices": g.accessor(gm[2].reshape(-1), "SCALAR", "u4", 34963), "material": len(materials) - 1}]})
            continue
        if P is None:
            continue
        Wt = np.zeros((len(P), 4), "f4"); Wt[:, 0] = 1
        Jt = np.zeros((len(P), 4), "u2"); Jt[:, 0] = index[bone]
        materials.append({"name": name, "pbrMetallicRoughness": {"baseColorFactor": col + [1], "metallicFactor": 0.15, "roughnessFactor": 0.35}, "emissiveFactor": [c * 0.12 for c in col], "doubleSided": True})
        attrs = skinned(g, P, normals(P, T), Jt, Wt)
        out.append({"name": name, "primitives": [{"attributes": attrs, "indices": g.accessor(T.reshape(-1), "SCALAR", "u4", 34963), "material": len(materials) - 1}]})
    return out
