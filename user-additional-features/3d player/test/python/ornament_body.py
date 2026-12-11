"""Test part of the `ornaments` group: python3 ornament_body.py <folder>. Writes three tiny props (ring.glb, disc.glb,
rod.glb) and body.glb, a stick figure with MakeHuman's bone names wearing them on every spot, through the real converter
(body_ornaments.py). Needs numpy, not MakeHuman's data. ornament_follow.mjs then moves the bones."""
import math
import os
import sys

import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
PLAYER = os.path.join(HERE, "..", "..")
sys.path.insert(0, os.path.join(PLAYER, "tools"))
sys.path.insert(0, os.path.join(PLAYER, "user-accessible-features", "3d characters", "tools"))
from glbwrite import Glb  # noqa: E402
import body_ornaments  # noqa: E402
import glb_merge  # noqa: E402

out = sys.argv[1]


def prop(name, points, triangles):
    g = Glb()
    attrs = {"POSITION": g.accessor(points, "VEC3", "f4", 34962, True), "NORMAL": g.accessor(np.tile([0, 0, 1], (len(points), 1)), "VEC3", "f4", 34962)}
    prim = {"attributes": attrs, "indices": g.accessor(np.asarray(triangles).reshape(-1), "SCALAR", "u4", 34963), "material": 0}
    # a drawn prop's named part: the ornament must not keep it (the player would pull it off the bone)
    g.save(os.path.join(out, name), {"scene": 0, "scenes": [{"nodes": [0]}], "nodes": [{"name": "head", "mesh": 0, "extras": {"psPart": "lid"}}],
                                     "meshes": [{"primitives": [prim]}], "materials": [{"pbrMetallicRoughness": {"baseColorFactor": [1, 0, 0, 1]}}]})
    return os.path.join(out, name)


# a flat ring (a band you can see through), a flat solid disc, a long rod
n = 16
ring = [[r * math.cos(2 * math.pi * i / n), y, r * math.sin(2 * math.pi * i / n)] for i in range(n) for r, y in ((0.4, 0), (0.5, 0.08))]
ring_t = [t for i in range(n) for a, b in [(2 * i, 2 * ((i + 1) % n))] for t in ([a, b, a + 1], [b, b + 1, a + 1])]
disc = [[0, 0, 0]] + [[0.5 * math.cos(2 * math.pi * i / n), 0.5 * math.sin(2 * math.pi * i / n), 0.04] for i in range(n)]
disc_t = [[0, 1 + i, 1 + (i + 1) % n] for i in range(n)]
rod = [[x, y, z] for y in (0, 1.0) for x, z in ((-0.03, -0.03), (0.03, -0.03), (0.03, 0.03), (-0.03, 0.03))]
rod_t = [t for i in range(4) for a, b in [(i, (i + 1) % 4)] for t in ([a, b, a + 4], [b, b + 4, a + 4])]
props = {"ring": prop("ring.glb", ring, ring_t), "disc": prop("disc.glb", disc, disc_t), "rod": prop("rod.glb", rod, rod_t)}
for name, holed in (("ring", True), ("disc", False), ("rod", False)):
    doc, buffers = glb_merge.read(props[name])
    lo, hi = glb_merge.bounds(doc)
    assert (body_ornaments.hole(doc, buffers, lo, hi) is not None) == holed, f"{name}: a ring is what you can see through"

# the stick figure: bone → (parent, where its joint is, how thick the body is there)
bones = {"root": (None, [0, 0.95, 0], 0.13), "spine05": ("root", [0, 1.0, 0], 0.12), "spine02": ("spine05", [0, 1.2, 0], 0.13), "spine01": ("spine02", [0, 1.33, 0], 0.12),
         "neck01": ("spine01", [0, 1.45, 0], 0.05), "head": ("neck01", [0, 1.55, 0], 0.09), "eye.L": ("head", [0.03, 1.62, 0.07], 0.01)}
for S, x in (("L", 1), ("R", -1)):
    bones.update({f"upperarm01.{S}": ("spine01", [0.17 * x, 1.4, 0], 0.045), f"lowerarm01.{S}": (f"upperarm01.{S}", [0.37 * x, 1.2, 0], 0.035),
                  f"lowerarm02.{S}": (f"lowerarm01.{S}", [0.46 * x, 1.11, 0], 0.03), f"wrist.{S}": (f"lowerarm02.{S}", [0.54 * x, 1.03, 0], 0.025),
                  f"finger3-1.{S}": (f"wrist.{S}", [0.6 * x, 0.97, 0], 0.012),
                  f"upperleg01.{S}": ("root", [0.1 * x, 0.9, 0], 0.07), f"lowerleg01.{S}": (f"upperleg01.{S}", [0.1 * x, 0.5, 0], 0.05),
                  f"lowerleg02.{S}": (f"lowerleg01.{S}", [0.1 * x, 0.3, 0], 0.04), f"foot.{S}": (f"lowerleg02.{S}", [0.1 * x, 0.08, 0], 0.04)})
order = list(bones)
index = {name: i for i, name in enumerate(order)}
head = {name: np.array(bones[name][1], "f8") for name in order}
points, of = [], []
for name in order:
    kids = [k for k in order if bones[k][0] == name]
    end = head[kids[0]] if kids else head[name] + [0, 0.12 if name == "head" else 0.01, 0]
    for t in np.linspace(0, 1, 40):
        for i in range(16):
            a = 2 * math.pi * i / 16
            points.append(head[name] + (end - head[name]) * t + np.array([math.cos(a), 0, math.sin(a)]) * bones[name][2])
            of.append(index[name])
body = body_ornaments.Body((np.array(points), np.array(of)), [], order, {k: v[0] for k, v in bones.items()}, head, 24.0, None)

worn = [{"prop": "disc", "at": "head"}, {"prop": "disc", "at": "face"}, {"prop": "ring", "at": "neck"}, {"prop": "disc", "at": "neck"}, {"prop": "disc", "at": "chest"},
        {"prop": "rod", "at": "back"}, {"prop": "ring", "at": "waist"}]
worn += [{"prop": p, "at": at, "side": side} for p, at in (("ring", "wrist"), ("rod", "hand"), ("ring", "ankle")) for side in "lr"]
assert len(worn) <= 13
nodes = [{"name": name, "translation": [float(v) for v in head[name] - (head[bones[name][0]] if bones[name][0] else 0)]} for name in order]
for S, sign in (("L", -1), ("R", 1)):
    down = math.radians(24)
    nodes[index[f"upperarm01.{S}"]]["rotation"] = [0.0, 0.0, math.sin(sign * down / 2), math.cos(down / 2)]
for name in order:
    if bones[name][0]:
        nodes[index[bones[name][0]]].setdefault("children", []).append(index[name])
g = Glb()
into = {"nodes": nodes, "meshes": [], "materials": [], "images": [], "textures": [], "samplers": [], "used": set(), "required": set()}
said = body_ornaments.add({"ornaments": worn[:12]}, props, body, g, into, index)
assert all(s.get("on") for s in said) and len(said) == 12, said
more = body_ornaments.add({"ornaments": [worn[12], {"prop": "gone", "at": "head"}, {"prop": "ring", "at": "nose"}]}, props, body, g, into, index)
assert more[0].get("on") and "isn't saved" in more[1]["why"] and "one of" in more[2]["why"], more
extras = [n["extras"] for n in nodes if "extras" in n]
assert len(extras) == 13 and all(list(e) == ["psOrnament"] for e in extras), "only the ornaments' own extras come along"
# (the second call numbered its ornament 0 again: give it the 13th number, as one call would have)
extras[-1]["psOrnament"]["i"] = 12
g.save(os.path.join(out, "body.glb"), {"scene": 0, "scenes": [{"nodes": [0]}], "nodes": nodes, "meshes": into["meshes"], "materials": into["materials"],
                                       "extras": {"pixelstudios": {"spec": {"ornaments": worn}}}})
print("ornament body ok")
