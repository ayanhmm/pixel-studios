"""3D characters: the body maker (2026-12-03). Turns a character spec (sliders) into one skinned, rigged .glb that the
3D player plays: python3 make-body.py spec.json out.glb [--data=DIR] [--props=props.json].   python3 make-body.py --catalog  (the sliders, as JSON).

OUR OWN CODE. It reads MakeHuman's *data* (CC0: base mesh, targets, skeleton, skin weights, modifier lists, eyes; see
user-data/makehuman-source/ and its LICENSE.ASSETS.md) and does the arithmetic itself. MakeHuman's program (AGPL) was never copied or
translated: the formats were understood from the data files and their names.

The spec: {"sliders": {"gender": 0..1 (0 female, 1 male), "age": years (1..90), "muscle": 0..1, "weight": 0..1, "height": 0..1,
  "proportions": 0..1, "african": w, "asian": w, "caucasian": w (blended), ...detail sliders by key: -1..1 or 0..1},
 "colors": {"skin": "#rrggbb", "eyes": "#rrggbb"}, "pieces": [{"piece": "crown", "color": "#e8b923"}, ...], "name": "...",
 "ornaments": [saved 3D props put on the body: see body_ornaments.py]}
Everything is in metres, facing +z, y up; the character's left (".L" bones) is at +x.
"""
import hashlib
import json
import math
import os
import sys

import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.join(HERE, "..", "..", "..", "tools"))   # the 3D player's (this add-on sits in its user-accessible-features/)
from glbwrite import Glb, translate  # noqa: E402
sys.path.insert(0, HERE)
import wear  # noqa: E402
import body_ornaments  # noqa: E402

from body_data import DEFAULT_DATA, CACHE, SCALE, Data, apply, hexrgb, srgb2lin, normals  # noqa: E402,F401
from body_sliders import AGES, three, macro_weights, macro_targets, detail_catalog, detail_targets, FACE_SHAPES, face_units, catalog  # noqa: E402,F401
from body_pieces import ring, crown, skinned, GARMENTS, garment, pieces  # noqa: E402,F401


def build(spec, data, out, props=None):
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
        return j.astype("u2"), wear.per_row(w).astype("f4")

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
    surfaces = []   # every mesh's points and their strongest bones (ornaments are fitted to what is seen)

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
        attrs = skinned(g, P, N, J, W)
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
        surfaces.append((name, np.asarray(P), np.asarray(J)[:, 0]))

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
    scene = root + list(range(first, len(nodes)))
    # ---- ornaments: saved props, each hung on a bone
    samplers = [{"magFilter": 9729, "minFilter": 9987}] if images else []
    into = {"nodes": nodes, "meshes": meshes, "materials": materials, "images": images, "textures": textures, "samplers": samplers, "used": set(), "required": set()}
    worn_on = []
    if spec.get("ornaments"):
        parents = {n: bones[n]["parent"] for n in order}
        shape = body_ornaments.Body((pos, J[:, 0]), surfaces, order, parents, head, math.degrees(down), max(on_head, default=None))
        worn_on = body_ornaments.add(spec, props or {}, shape, g, into, index)
    gltf = {"scene": 0, "scenes": [{"nodes": scene}], "nodes": nodes, "meshes": meshes, "materials": materials,
            "skins": [{"joints": list(range(len(order))), "inverseBindMatrices": ibm, "skeleton": root[0]}],
            "extras": {"pixelstudios": {"maker": "3d-characters", "name": spec.get("name", ""), "spec": spec}}}
    for key, found in (("images", images), ("textures", textures), ("samplers", samplers)):
        if found:
            gltf[key] = found
    for key, found in (("extensionsUsed", into["used"]), ("extensionsRequired", into["required"])):
        if found:
            gltf[key] = sorted(found)
    g.save(out, gltf)
    return {"vertices": int(sum(1 for _ in src)), "bones": len(order), "morphs": list(shapes), "meshes": [m["name"] for m in meshes], "skin": skin if skin_tex else "plain", "ornaments": worn_on}


def main():
    a = [x for x in sys.argv[1:] if not x.startswith("--")]
    opts = {x.split("=")[0]: (x.split("=", 1)[1] if "=" in x else True) for x in sys.argv[1:] if x.startswith("--")}
    data = Data(opts.get("--data") or DEFAULT_DATA)
    if "--catalog" in opts:
        print(json.dumps(catalog(data)))
        return
    spec = json.load(open(a[0]))
    # --props=file.json: {prop id: its .glb}, for the spec's ornaments (the studio writes it; a spec never names files itself)
    props = json.load(open(opts["--props"])) if "--props" in opts else None
    print(json.dumps(build(spec, data, a[1], props)))


if __name__ == "__main__":
    main()
