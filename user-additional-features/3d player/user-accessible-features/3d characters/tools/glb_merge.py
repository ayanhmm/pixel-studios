"""Copies a saved 3D prop (.glb, or a self-contained .gltf) into the .glb being made. (Part of make-body.py: ornaments.)

Only what a still ornament needs comes along: its shapes, materials and pictures, and how its pieces sit in each other.
Left behind: animations, skins, face shapes, cameras, lights and the nodes' extras (a drawn prop's named parts: the player
would pull them off the bone to move them on their own)."""
import base64
import copy
import json
import struct

import numpy as np

CANT = ("KHR_draco_mesh_compression", "EXT_meshopt_compression", "KHR_texture_basisu")   # need a decoder the player hasn't got


def read(path):
    """(the glTF dict, its buffers as bytes)."""
    raw = open(path, "rb").read()
    blob = b""
    if raw[:4] == b"glTF":
        at, doc = 12, None
        while at + 8 <= len(raw):
            size, kind = struct.unpack_from("<I4s", raw, at)
            chunk = raw[at + 8: at + 8 + size]
            if kind == b"JSON":
                doc = json.loads(chunk)
            elif kind == b"BIN\0":
                blob = chunk
            at += 8 + size
        if doc is None:
            raise ValueError("it has no description inside")
    else:
        doc = json.loads(raw)
    bad = [x for x in doc.get("extensionsRequired", []) if x in CANT]
    if bad:
        raise ValueError(f"it is packed in a way the studio can't read ({bad[0]})")
    buffers = []
    for b in doc.get("buffers", []):
        uri = b.get("uri")
        if uri is None:
            buffers.append(blob)
        elif uri.startswith("data:"):
            buffers.append(base64.b64decode(uri.split(",", 1)[1]))
        else:
            raise ValueError("it points at another file")
    return doc, buffers


def matrix(node):
    """A node's own 4x4 (row major)."""
    if "matrix" in node:
        return np.array(node["matrix"], "f8").reshape(4, 4).T
    x, y, z, w = node.get("rotation", [0, 0, 0, 1])
    r = np.array([[1 - 2 * (y * y + z * z), 2 * (x * y - z * w), 2 * (x * z + y * w)],
                  [2 * (x * y + z * w), 1 - 2 * (x * x + z * z), 2 * (y * z - x * w)],
                  [2 * (x * z - y * w), 2 * (y * z + x * w), 1 - 2 * (x * x + y * y)]])
    m = np.eye(4)
    m[:3, :3] = r * np.array(node.get("scale", [1, 1, 1]))
    m[:3, 3] = node.get("translation", [0, 0, 0])
    return m


def roots(doc):
    scenes = doc.get("scenes") or [{}]
    top = scenes[doc.get("scene", 0)].get("nodes")
    if top is None:
        held = {c for n in doc.get("nodes", []) for c in n.get("children", [])}
        top = [i for i in range(len(doc.get("nodes", []))) if i not in held]
    return top


def drawn(doc):
    """Every primitive it draws, with the matrix that places it: [(primitive, 4x4)]."""
    out = []

    def walk(i, parent, depth):
        n = doc["nodes"][i]
        m = parent @ matrix(n)
        if "mesh" in n:
            out.extend((p, m) for p in doc["meshes"][n["mesh"]]["primitives"])
        if depth < 60:
            for c in n.get("children", []):
                walk(c, m, depth + 1)
    for r in roots(doc):
        walk(r, np.eye(4), 0)
    return out


def bounds(doc):
    """The box round everything it draws: (lowest corner, highest corner)."""
    pts = []
    for p, m in drawn(doc):
        a = doc["accessors"][p["attributes"]["POSITION"]]
        if "min" in a and "max" in a:
            lo, hi = a["min"], a["max"]
            for k in range(8):
                c = [hi[j] if k >> j & 1 else lo[j] for j in range(3)]
                pts.append((m @ np.array(c + [1.0]))[:3])
    if not pts:
        raise ValueError("it has nothing to draw")
    pts = np.array(pts)
    return pts.min(axis=0), pts.max(axis=0)


def numbers(doc, buffers, i, width):
    """An accessor as an array (count x width), or None for the rarer kinds (packed or sparse)."""
    a = doc["accessors"][i]
    kind = {5126: "<f4", 5125: "<u4", 5123: "<u2", 5121: "u1"}.get(a["componentType"])
    if kind is None or "sparse" in a or "bufferView" not in a:
        return None
    v = doc["bufferViews"][a["bufferView"]]
    size = np.dtype(kind).itemsize * width
    step = v.get("byteStride", size)
    at = v.get("byteOffset", 0) + a.get("byteOffset", 0)
    raw = np.frombuffer(buffers[v.get("buffer", 0)], "u1", (a["count"] - 1) * step + size, at)
    rows = raw[(np.arange(a["count"])[:, None] * step + np.arange(size)[None, :])]
    return np.frombuffer(rows.tobytes(), kind).reshape(a["count"], width)


def holed(doc, buffers, axis, middle):
    """Whether you can see through its middle along this axis (a ring, a band, a crown): no triangle covers the middle."""
    u, v = [k for k in range(3) if k != axis]
    for p, m in drawn(doc):
        if p.get("mode", 4) != 4:
            continue
        pos = numbers(doc, buffers, p["attributes"]["POSITION"], 3)
        if pos is None or pos.dtype.kind != "f":
            return False
        idx = numbers(doc, buffers, p["indices"], 1) if "indices" in p else np.arange(len(pos))[:, None]
        if idx is None:
            return False
        placed = pos @ m[:3, :3].T + m[:3, 3] - middle
        t = placed[idx.reshape(-1)[: len(idx) // 3 * 3].astype("i8")].reshape(-1, 3, 3)[:, :, [u, v]]
        # which side of each edge the middle is on: the same side of all three means inside
        e = np.roll(t, -1, axis=1) - t
        side = e[:, :, 0] * -t[:, :, 1] - e[:, :, 1] * -t[:, :, 0]
        area = np.abs(e[:, 0, 0] * e[:, 1, 1] - e[:, 0, 1] * e[:, 1, 0])
        if (((side >= -1e-12).all(axis=1) | (side <= 1e-12).all(axis=1)) & (area > 1e-10)).any():
            return False
    return True


def copy_in(doc, buffers, g, into, label):
    """Adds the prop to the glb `g` and to the lists of `into` (nodes, meshes, materials, images, textures, samplers,
    used, required). Returns the new numbers of its top nodes."""
    views, accessors = {}, {}

    def view(i):
        if i not in views:
            v = doc["bufferViews"][i]
            data = buffers[v.get("buffer", 0)][v.get("byteOffset", 0): v.get("byteOffset", 0) + v["byteLength"]]
            views[i] = g._view(data, v.get("target"))
            if "byteStride" in v:
                g.views[views[i]]["byteStride"] = v["byteStride"]
        return views[i]

    def accessor(i):
        if i not in accessors:
            a = copy.deepcopy(doc["accessors"][i])
            if "bufferView" in a:
                a["bufferView"] = view(a["bufferView"])
            for part in ("indices", "values"):
                if "sparse" in a:
                    a["sparse"][part]["bufferView"] = view(a["sparse"][part]["bufferView"])
            g.accessors.append(a)
            accessors[i] = len(g.accessors) - 1
        return accessors[i]

    first_sampler = len(into["samplers"])
    into["samplers"] += copy.deepcopy(doc.get("samplers", []))
    first_image = len(into["images"])
    for im in doc.get("images", []):
        im = dict(im)
        if "bufferView" in im:
            im["bufferView"] = view(im["bufferView"])
        elif not str(im.get("uri", "")).startswith("data:"):
            raise ValueError("a picture of it is in another file")
        into["images"].append(im)
    first_texture = len(into["textures"])
    for t in copy.deepcopy(doc.get("textures", [])):
        for holder in [t] + list(t.get("extensions", {}).values()):
            if "source" in holder:
                holder["source"] += first_image
        if "sampler" in t:
            t["sampler"] += first_sampler
        into["textures"].append(t)

    def shift(x):   # every {"…Texture": {"index": n}} in a material, extensions too
        for k, v in x.items():
            if isinstance(v, dict):
                if k.endswith("Texture") and "index" in v:
                    v["index"] += first_texture
                shift(v)
    materials = {}

    def material(i):
        if i not in materials:
            m = copy.deepcopy(doc["materials"][i])
            m.pop("extras", None)
            shift(m)
            into["materials"].append(m)
            materials[i] = len(into["materials"]) - 1
        return materials[i]

    meshes = {}

    def mesh(i):
        if i not in meshes:
            prims = []
            for p in doc["meshes"][i]["primitives"]:
                q = {"attributes": {k: accessor(v) for k, v in p["attributes"].items() if not k.startswith(("JOINTS_", "WEIGHTS_"))}}
                if "indices" in p:
                    q["indices"] = accessor(p["indices"])
                if "material" in p:
                    q["material"] = material(p["material"])
                if "mode" in p:
                    q["mode"] = p["mode"]
                prims.append(q)
            into["meshes"].append({"name": f"{label}-mesh{len(meshes)}", "primitives": prims})
            meshes[i] = len(into["meshes"]) - 1
        return meshes[i]

    done = {}

    def node(i, depth):
        if i in done or depth > 60:
            raise ValueError("its parts are nested in a loop")
        n = doc["nodes"][i]
        m = {k: n[k] for k in ("translation", "rotation", "scale", "matrix") if k in n}
        at = len(into["nodes"])
        done[i] = at
        m["name"] = f"{label}-part{len(done)}"
        into["nodes"].append(m)
        if "mesh" in n:
            m["mesh"] = mesh(n["mesh"])
        kids = [node(c, depth + 1) for c in n.get("children", [])]
        if kids:
            m["children"] = kids
        return at

    top = [node(r, 0) for r in roots(doc)]
    into["used"].update(x for x in doc.get("extensionsUsed", []) if x.startswith(("KHR_materials_", "KHR_texture_transform", "KHR_mesh_quantization", "EXT_texture_webp")))
    into["required"].update(x for x in doc.get("extensionsRequired", []) if x in into["used"])
    return top
