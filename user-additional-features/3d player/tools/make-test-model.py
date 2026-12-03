"""Makes a small test character (boxes on a skeleton named like MakeHuman's, with a mouth shape and a blink shape and one
animation) as a .glb:  python3 make-test-model.py out.glb. For the 3D player's tests and demos. 2026-12-03."""
import os
import sys
import numpy as np

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from glbwrite import Glb, translate  # noqa: E402

# bone: (parent, local offset)
BONES = {
    "hips": (None, (0, 0.95, 0)),
    "spine01": ("hips", (0, 0.12, 0)),
    "neck01": ("spine01", (0, 0.5, 0)),
    "head": ("neck01", (0, 0.1, 0)),
    "upperarm01.L": ("spine01", (0.22, 0.42, 0)),
    "lowerarm01.L": ("upperarm01.L", (0, -0.3, 0)),
    "upperarm01.R": ("spine01", (-0.22, 0.42, 0)),
    "lowerarm01.R": ("upperarm01.R", (0, -0.3, 0)),
    "upperleg01.L": ("hips", (0.09, -0.05, 0)),
    "lowerleg01.L": ("upperleg01.L", (0, -0.42, 0)),
    "upperleg01.R": ("hips", (-0.09, -0.05, 0)),
    "lowerleg01.R": ("upperleg01.R", (0, -0.42, 0)),
}
ORDER = list(BONES)
WORLD = {}
for n in ORDER:
    par, off = BONES[n]
    WORLD[n] = (np.array(off, "f4") if par is None else WORLD[par] + np.array(off, "f4"))

# parts: (bone, centre (world), size, colour)
PARTS = [
    ("hips", (0, 0.98, 0), (0.30, 0.18, 0.18), (0.25, 0.3, 0.55)),
    ("spine01", (0, 1.28, 0), (0.36, 0.45, 0.2), (0.7, 0.2, 0.2)),
    ("neck01", (0, 1.60, 0), (0.08, 0.1, 0.08), (0.9, 0.7, 0.55)),
    ("head", (0, 1.75, 0), (0.2, 0.22, 0.2), (0.9, 0.7, 0.55)),
    ("upperarm01.L", (0.22, 1.27, 0), (0.08, 0.3, 0.08), (0.7, 0.2, 0.2)),
    ("lowerarm01.L", (0.22, 0.97, 0), (0.07, 0.3, 0.07), (0.9, 0.7, 0.55)),
    ("upperarm01.R", (-0.22, 1.27, 0), (0.08, 0.3, 0.08), (0.7, 0.2, 0.2)),
    ("lowerarm01.R", (-0.22, 0.97, 0), (0.07, 0.3, 0.07), (0.9, 0.7, 0.55)),
    ("upperleg01.L", (0.09, 0.69, 0), (0.12, 0.42, 0.12), (0.25, 0.3, 0.55)),
    ("lowerleg01.L", (0.09, 0.27, 0), (0.1, 0.42, 0.1), (0.25, 0.3, 0.55)),
    ("upperleg01.R", (-0.09, 0.69, 0), (0.12, 0.42, 0.12), (0.25, 0.3, 0.55)),
    ("lowerleg01.R", (-0.09, 0.27, 0), (0.1, 0.42, 0.1), (0.25, 0.3, 0.55)),
    # the face: eyes (blink shape) and a mouth (mouthOpen shape) on the front of the head
    ("head", (0.05, 1.78, 0.101), (0.04, 0.03, 0.01), (0.05, 0.05, 0.05)),
    ("head", (-0.05, 1.78, 0.101), (0.04, 0.03, 0.01), (0.05, 0.05, 0.05)),
    ("head", (0, 1.70, 0.101), (0.07, 0.015, 0.01), (0.5, 0.05, 0.05)),
]
FACE = {12: "blink", 13: "blink", 14: "mouthOpen"}

CUBE = np.array([[x, y, z] for x in (-.5, .5) for y in (-.5, .5) for z in (-.5, .5)], "f4")
FACES = [([0, 1, 3, 2], (-1, 0, 0)), ([4, 6, 7, 5], (1, 0, 0)), ([0, 4, 5, 1], (0, 0, -1)), ([2, 3, 7, 6], (0, 0, 1)),
         ([0, 2, 6, 4], (0, -1, 0)), ([1, 5, 7, 3], (0, 1, 0))]


def main(out):
    pos, nor, col, jnt, wts, idx = [], [], [], [], [], []
    tgt = {"mouthOpen": [], "blink": []}
    base = 0
    for k, (bone, c, s, rgb) in enumerate(PARTS):
        for quad, nrm in FACES:
            for v in quad:
                p = CUBE[v] * np.array(s, "f4") + np.array(c, "f4")
                pos.append(p); nor.append(nrm); col.append(rgb + (1,))
                jnt.append([ORDER.index(bone), 0, 0, 0]); wts.append([1, 0, 0, 0])
                d = np.zeros(3, "f4")
                if FACE.get(k) == "blink" and CUBE[v][1] > 0:
                    d = np.array([0, -0.025, 0], "f4")
                if FACE.get(k) == "mouthOpen" and CUBE[v][1] < 0:
                    d = np.array([0, -0.03, 0], "f4")
                tgt["mouthOpen"].append(d if FACE.get(k) == "mouthOpen" else np.zeros(3, "f4"))
                tgt["blink"].append(d if FACE.get(k) == "blink" else np.zeros(3, "f4"))
            idx += [base, base + 1, base + 2, base, base + 2, base + 3]
            base += 4
    b = Glb()
    attrs = {
        "POSITION": b.accessor(pos, "VEC3", "f4", 34962, True),
        "NORMAL": b.accessor(nor, "VEC3", "f4", 34962),
        "COLOR_0": b.accessor(col, "VEC4", "f4", 34962),
        "JOINTS_0": b.accessor(jnt, "VEC4", "u2", 34962),
        "WEIGHTS_0": b.accessor(wts, "VEC4", "f4", 34962),
    }
    targets = [{"POSITION": b.accessor(tgt[n], "VEC3", "f4", 34962, True)} for n in ("mouthOpen", "blink")]
    ind = b.accessor(idx, "SCALAR", "u2", 34963)
    ibm = b.accessor([translate(-WORLD[n]) for n in ORDER], "MAT4", "f4")
    nodes = []
    for n in ORDER:
        par, off = BONES[n]
        nodes.append({"name": n, "translation": [float(x) for x in off]})
    for i, n in enumerate(ORDER):
        par = BONES[n][0]
        if par:
            nodes[ORDER.index(par)].setdefault("children", []).append(i)
    mesh_node = len(nodes)
    nodes.append({"name": "Body", "mesh": 0, "skin": 0})
    # one animation: the left arm sways, 2 s
    t = b.accessor([0, 1, 2], "SCALAR", "f4", bounds=True)
    q = lambda a: [0, 0, float(np.sin(a / 2)), float(np.cos(a / 2))]
    r = b.accessor([q(0), q(0.12), q(0)], "VEC4", "f4")
    gltf = {
        "scene": 0,
        "scenes": [{"nodes": [0, mesh_node]}],
        "nodes": nodes,
        "meshes": [{"name": "Body", "primitives": [{"attributes": attrs, "indices": ind, "targets": targets, "material": 0}],
                    "weights": [0, 0], "extras": {"targetNames": ["mouthOpen", "blink"]}}],
        "materials": [{"name": "boxes", "pbrMetallicRoughness": {"baseColorFactor": [1, 1, 1, 1], "metallicFactor": 0, "roughnessFactor": 0.8}}],
        "skins": [{"joints": list(range(len(ORDER))), "inverseBindMatrices": ibm, "skeleton": 0}],
        "animations": [{"name": "Idle", "samplers": [{"input": t, "output": r, "interpolation": "LINEAR"}],
                        "channels": [{"sampler": 0, "target": {"node": ORDER.index("upperarm01.L"), "path": "rotation"}}]}],
    }
    # the morph names are read from mesh.extras.targetNames (three.js's way)
    print(out, b.save(out, gltf), "bytes")


if __name__ == "__main__":
    main(sys.argv[1] if len(sys.argv) > 1 else "test-model.glb")
