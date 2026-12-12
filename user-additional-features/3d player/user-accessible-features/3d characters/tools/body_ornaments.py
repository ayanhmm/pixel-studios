"""Ornaments: saved 3D props put on a character, each on one bone so it moves with the body. (Part of make-body.py.)

A spec's "ornaments": [{"prop": "img-…" (the saved prop), "name", "at": one of POINTS, "side": "l" | "r" (wrist, hand,
ankle; as in the studio, "l" is the one on the LEFT OF THE SCREEN), "x", "y", "z": moved right / up / forward, in % of the
character's height, "rx", "ry", "rz": turned, degrees, "size": 1 is the size that fits that spot}].

Where each spot is, and how big a prop is there, is measured on this body; the numbers above are changes from that. The
node that carries an ornament keeps what the builder's page needs to move it live (extras.psOrnament)."""
import math

import numpy as np

import glb_merge

POINTS = ("head", "face", "neck", "chest", "back", "waist", "wrist", "hand", "ankle")
SIDED = ("wrist", "hand", "ankle")


def rot(axis, deg):
    a = math.radians(deg)
    c, s = math.cos(a), math.sin(a)
    i, j = [(1, 2), (2, 0), (0, 1)][axis]
    m = np.eye(3)
    m[i, i] = m[j, j] = c
    m[j, i], m[i, j] = s, -s
    return m


def unit(v):
    v = np.asarray(v, "f8")
    return v / (np.linalg.norm(v) or 1)


def turn_to(a, b):
    """The smallest turn that takes direction a to direction b."""
    a, b = unit(a), unit(b)
    v, c = np.cross(a, b), float(a @ b)
    if c < -0.9999:
        other = unit(np.cross(a, [1, 0, 0] if abs(a[0]) < 0.9 else [0, 0, 1]))
        return 2 * np.outer(other, other) - np.eye(3)
    k = np.array([[0, -v[2], v[1]], [v[2], 0, -v[0]], [-v[1], v[0], 0]])
    return np.eye(3) + k + k @ k / (1 + c)


def quat(m):
    """[x, y, z, w] of a rotation matrix."""
    w = math.sqrt(max(0, 1 + m[0, 0] + m[1, 1] + m[2, 2])) / 2
    x = math.sqrt(max(0, 1 + m[0, 0] - m[1, 1] - m[2, 2])) / 2
    y = math.sqrt(max(0, 1 - m[0, 0] + m[1, 1] - m[2, 2])) / 2
    z = math.sqrt(max(0, 1 - m[0, 0] - m[1, 1] + m[2, 2])) / 2
    q = np.array([math.copysign(x, m[2, 1] - m[1, 2]), math.copysign(y, m[0, 2] - m[2, 0]), math.copysign(z, m[1, 0] - m[0, 1]), w])
    if w < 1e-6:   # half a turn: the signs come from the other elements
        q = np.array([x, math.copysign(y, m[0, 1] + m[1, 0]), math.copysign(z, m[0, 2] + m[2, 0]), 0.0])
    return q / np.linalg.norm(q)


class Body:
    """The shaped body, measured. skin: (points, bone number of each); worn: [(name, points, bone numbers)]."""

    def __init__(self, skin, worn, order, parents, head, down, top_y):
        self.order, self.head, self.down = order, head, down
        self.P, self.J = skin
        # what can be seen: the skin and what is worn over it (not hair: a thing on the back goes under it, not on top)
        seen = [(p, j) for n, p, j in worn if n not in ("Hair", "Eyebrows", "Eyelashes", "Teeth", "Tongue")]
        self.aP = np.concatenate([self.P] + [p for p, _ in seen])
        self.aJ = np.concatenate([self.J] + [j for _, j in seen])
        self.H = float(self.P[:, 1].max() - self.P[:, 1].min())
        self.top_y = top_y

        def under(n, root):
            while n:
                if n == root:
                    return True
                n = parents.get(n)
            return False
        self.on_head = np.array([under(n, "head") for n in order])
        self.on_arm = np.array([under(n, "upperarm01.L") or under(n, "upperarm01.R") for n in order])

    def bones(self, *starts, side=""):
        return np.array([n.startswith(starts) and n.endswith(side) for n in self.order])

    def front_back(self, y, half_wide, tall):
        """How far the trunk reaches forward and back at height y, near the middle."""
        trunk = ~self.on_arm[self.aJ] & ~self.on_head[self.aJ]
        for grow in (1, 2, 4):
            at = trunk & (np.abs(self.aP[:, 1] - y) < tall * grow) & (np.abs(self.aP[:, 0]) < half_wide * grow)
            if at.sum() >= 4:
                return float(self.aP[at, 2].max()), float(self.aP[at, 2].min())
        return 0.05 * self.H, -0.05 * self.H


def arm_turn(body, side):
    """How the arm hangs in the saved model (the mesh is made with the arms out, then the upper arm is turned down)."""
    return rot(2, (-body.down if side == "L" else body.down))


def hole(doc, buffers, lo, hi):
    """The axis a ring-like prop goes round (0, 1 or 2), or None: it is flatter that way and you can see through it."""
    dim = np.maximum(hi - lo, 1e-4)
    thin = int(np.argmin(dim))
    if dim[thin] < 0.75 * np.sort(dim)[1] and glb_merge.holed(doc, buffers, thin, (lo + hi) / 2):
        return thin
    return None


def place(body, at, side, lo, hi, thin=None):
    """Where a prop with the box lo..hi (thin: see hole()) goes at this spot: {bone, anchor (on the body as it was made), world (how the
    bone is turned in the saved model), turn (how the prop is turned), pivot (which point of the prop sits on the anchor),
    fit (how much it is scaled)}."""
    H, head = body.H, body.head
    dim = np.maximum(hi - lo, 1e-4)
    mid = (hi + lo) / 2
    big = float(dim.max())
    ring = thin is not None   # a ring, a band: it goes round a neck, waist, wrist or ankle
    flat_up = [rot(2, 90), np.eye(3), rot(0, -90)][thin if ring else 1]   # turns the way through it to the up line
    across = float(max(d for i, d in enumerate(dim) if i != thin))
    long_ = big > 1.8 * np.sort(dim)[1]   # a sword, a staff
    S = "L" if side == "r" else "R"   # the studio's "l" is the screen's left: the body's own right
    out = {"world": np.eye(3), "turn": np.eye(3), "pivot": mid.copy()}
    skull = body.P[body.on_head[body.J]]
    wide = float(skull[:, 0].max() - skull[:, 0].min())

    def done(bone, anchor, fit, **more):
        out.update(bone=bone, anchor=np.asarray(anchor, "f8"), fit=float(fit), **more)
        return out

    def hang(bone, spot, size, pivot_y=None):
        """It sits on the surface, its back against the body."""
        return done(bone, spot, size / big, pivot=np.array([mid[0], mid[1] if pivot_y is None else pivot_y, lo[2]]))

    if at == "head":
        eye = head.get("eye.L", head["head"])[1]
        crown = skull[skull[:, 1] > eye]
        top = float(skull[:, 1].max())
        top = max(top, (body.top_y or top) - 0.012)
        z = float(crown[:, 2].max() + crown[:, 2].min()) / 2 if len(crown) else head["head"][2]
        fit = min(wide * 1.08 / max(dim[0], dim[2]), wide * 1.8 / dim[1])
        return done("head", [0, top - wide * 0.3, z], fit, pivot=np.array([mid[0], lo[1], mid[2]]))
    if at == "face":
        eye = head.get("eye.L", head["head"])[1]
        front = body.P[body.on_head[body.J] & (np.abs(body.P[:, 1] - eye) < wide * 0.12) & (np.abs(body.P[:, 0]) < wide * 0.12)]
        z = float(front[:, 2].max()) if len(front) else float(skull[:, 2].max())
        fit = min(wide * 0.92 / dim[0], wide * 1.2 / dim[1])
        deep = min(dim[2], 0.12 * dim[0])   # a deep thing (glasses with arms) reaches back past the face
        return done("head", [0, eye, z + 0.004], fit, pivot=np.array([mid[0], mid[1], hi[2] - deep]))
    neck_y = float(head["neck01"][1])
    if at == "neck":
        y = neck_y + 0.35 * (float(head["head"][1]) - neck_y)
        round_ = body.P[body.bones("neck")[body.J] & (np.abs(body.P[:, 1] - y) < 0.012 * H)]
        if ring and len(round_) >= 4:
            lo_, hi_ = round_.min(axis=0), round_.max(axis=0)
            return done("neck01", [(lo_[0] + hi_[0]) / 2, y, (lo_[2] + hi_[2]) / 2], max(hi_[0] - lo_[0], hi_[2] - lo_[2]) * 1.28 / across, turn=rot(0, 12) @ flat_up)
        # a pendant: its top at the base of the neck, leaning out the way the chest does, so it lies on it
        y, long_down = neck_y - 0.02 * H, 0.065 * H
        top_z, _ = body.front_back(y, 0.02 * H, 0.01 * H)
        low_z, _ = body.front_back(y - long_down, 0.025 * H, 0.012 * H)
        out["turn"] = rot(0, -min(40.0, max(0.0, math.degrees(math.atan2(low_z - top_z, long_down)))))
        return hang("spine01", [0, y, top_z + 0.005], 0.075 * H, pivot_y=hi[1])
    if at in ("chest", "back"):
        y = neck_y - 0.11 * H
        front, back = body.front_back(y, 0.05 * H, 0.025 * H)
        if at == "chest":
            return hang("spine02", [0, y, front + 0.003], 0.13 * H)
        out["turn"] = rot(1, 180)   # its front faces away from the body
        return hang("spine02", [0, y - 0.02 * H, back - 0.004], min(max(big, 0.2 * H), (0.55 if long_ else 0.34) * H))
    if at == "waist":
        y = float(head["spine05"][1]) + 0.02 * H
        trunk = ~body.on_arm[body.aJ]
        round_ = body.aP[trunk & (np.abs(body.aP[:, 1] - y) < 0.015 * H) & (np.abs(body.aP[:, 0]) < 0.15 * H)]
        if ring and len(round_) >= 4:
            lo_, hi_ = round_.min(axis=0), round_.max(axis=0)
            return done("spine05", [(lo_[0] + hi_[0]) / 2, y, (lo_[2] + hi_[2]) / 2], max(hi_[0] - lo_[0], hi_[2] - lo_[2]) * 1.1 / across, turn=flat_up)
        front, _ = body.front_back(y, 0.03 * H, 0.015 * H)
        return hang("spine05", [0, y, front + 0.003], 0.1 * H)
    if at in ("wrist", "ankle"):
        if at == "wrist":
            R, bone = arm_turn(body, S), f"lowerarm02.{S}"
            near, far = head[f"wrist.{S}"], head[f"lowerarm01.{S}"]
            own = body.bones("lowerarm", "wrist", side=f".{S}")
            lift = 0.012 * H
        else:
            R, bone = np.eye(3), f"lowerleg02.{S}"
            near, far = head[f"foot.{S}"], head[f"lowerleg01.{S}"]
            own = body.bones("lowerleg", "foot", side=f".{S}")
            lift = 0.03 * H
        up = unit(far - near)   # up the limb
        c = near + up * lift
        d = body.aP - c
        along = d @ up
        off = np.linalg.norm(d - np.outer(along, up), axis=1)
        sel = own[body.aJ] & (np.abs(along) < 0.009 * H) & (off < 0.08 * H)
        radius = 0.018 * H
        if sel.sum() >= 4:
            pts = body.aP[sel]
            rel = (pts - c) - np.outer((pts - c) @ up, up)
            c = c + (rel.max(axis=0) + rel.min(axis=0)) / 2
            rel = (pts - c) - np.outer((pts - c) @ up, up)
            radius = float(np.percentile(np.linalg.norm(rel, axis=1), 90))
        out["world"] = R
        if ring:
            return done(bone, c, radius * 2.35 / across, turn=turn_to([0, 1, 0], R @ up) @ flat_up)
        outward = R @ np.array([1.0 if S == "L" else -1.0, 0, 0])
        outward = unit(outward - (R @ up) * float(outward @ (R @ up)))
        out["turn"] = turn_to([0, 0, 1], outward)
        return hang(bone, c + R.T @ outward * radius, 0.055 * H)
    if at == "hand":
        wrist = head[f"wrist.{S}"]
        knuckle = head.get(f"finger3-1.{S}", wrist)
        palm = wrist + (knuckle - wrist) * 0.85
        inward = np.array([-1.0 if S == "L" else 1.0, 0, 0])
        R = arm_turn(body, S)
        spot = palm + R.T @ inward * 0.006 * H
        if dim[1] > 2.8 * max(dim[0], dim[2]):
            # held like a rod in a fist: its height points forward (a little up), the hold a little above its bottom
            return done(f"wrist.{S}", spot, min(max(big, 0.07 * H), 0.6 * H) / big, world=R, turn=turn_to([0, 1, 0], unit([0, 0.35, 1.0])),
                        pivot=np.array([mid[0], lo[1] + 0.14 * dim[1], mid[2]]))
        # anything else (a cup, a lantern, a ball) stays upright, the hand at its middle, in front of the fingers
        fit = min(max(big, 0.05 * H), 0.2 * H) / big
        return done(f"wrist.{S}", spot, fit, world=R, pivot=np.array([mid[0], mid[1], lo[2] + 0.3 * dim[2]]))
    raise ValueError(f"an ornament's place is one of {', '.join(POINTS)}")


def number(o, key, default, lo, hi):
    try:
        v = float(o.get(key, default))
    except (TypeError, ValueError):
        v = default
    return min(hi, max(lo, v)) if math.isfinite(v) else default


def add(spec, props, body, g, into, bone_nodes):
    """Puts the spec's ornaments on. props: {prop id: its file}. into: the glTF lists (see glb_merge.copy_in);
    bone_nodes: {bone name: its node number}. Returns [{"i", "on" (true), or "why" it was left out}]."""
    said = []
    for i, o in enumerate((spec.get("ornaments") or [])[:12]):
        try:
            if not isinstance(o, dict) or o.get("prop") not in props:
                raise ValueError("that prop isn't saved any more")
            at = o.get("at", "head")
            if at not in POINTS:
                raise ValueError(f"an ornament's place is one of {', '.join(POINTS)}")
            doc, buffers = glb_merge.read(props[o["prop"]])
            lo, hi = glb_merge.bounds(doc)
            p = place(body, at, "l" if o.get("side") == "l" else "r", lo, hi, hole(doc, buffers, lo, hi))
            top = glb_merge.copy_in(doc, buffers, g, into, f"ornament{i}")
            size = number(o, "size", 1, 0.05, 20)
            back = p["world"].T   # the bone's own turn undone: the offsets below are as the owner sees them
            base = p["anchor"] - body.head[p["bone"]]
            moved = np.array([number(o, k, 0, -200, 200) for k in "xyz"]) / 100 * body.H
            turned = rot(0, number(o, "rx", 0, -360, 360)) @ rot(1, number(o, "ry", 0, -360, 360)) @ rot(2, number(o, "rz", 0, -360, 360))
            inner = len(into["nodes"])
            into["nodes"].append({"name": f"ornament{i}-pivot", "translation": [float(-v) for v in p["pivot"]], "children": top})
            into["nodes"].append({
                "name": f"ornament{i}", "children": [inner],
                "translation": [float(v) for v in base + back @ moved],
                "rotation": [float(v) for v in quat(back @ turned @ p["turn"])],
                "scale": [p["fit"] * size] * 3,
                "extras": {"psOrnament": {"i": i, "at": at, "bone": p["bone"], "p": [float(v) for v in base], "back": [float(v) for v in quat(back)],
                                          "turn": [float(v) for v in quat(p["turn"])], "h": body.H, "fit": p["fit"]}}})
            into["nodes"][bone_nodes[p["bone"]]].setdefault("children", []).append(len(into["nodes"]) - 1)
            said.append({"i": i, "on": True})
        except (ValueError, KeyError, IndexError, TypeError, OSError) as e:
            said.append({"i": i, "why": str(e)[:200]})
    return said
