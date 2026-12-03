"""A small .glb writer (2026-12-03): numpy + the standard library, nothing else. Used by the 3D player's test model and by
the 3D characters add-on's converter. Our own code (glTF 2.0 is an open format, spec at khronos.org).

    b = Glb()
    pos = b.accessor(positions, "VEC3", "f4", target=34962, bounds=True)
    ...build the gltf dict with accessor indices..., then  b.save(path, gltf)
"""
import json
import struct
import numpy as np

_CT = {"f4": 5126, "u2": 5123, "u4": 5125, "u1": 5121}
_N = {"SCALAR": 1, "VEC2": 2, "VEC3": 3, "VEC4": 4, "MAT4": 16}


class Glb:
    def __init__(self):
        self.blob = bytearray()
        self.views = []
        self.accessors = []

    def accessor(self, arr, atype, ctype, target=None, bounds=False):
        a = np.ascontiguousarray(np.asarray(arr, dtype=ctype))
        while len(self.blob) % 4:
            self.blob.append(0)
        view = {"buffer": 0, "byteOffset": len(self.blob), "byteLength": a.nbytes}
        if target:
            view["target"] = target
        self.blob += a.tobytes()
        self.views.append(view)
        acc = {"bufferView": len(self.views) - 1, "componentType": _CT[ctype], "count": int(a.shape[0]), "type": atype}
        if bounds:
            flat = a.reshape(a.shape[0], -1)
            acc["min"] = [float(x) for x in flat.min(axis=0)]
            acc["max"] = [float(x) for x in flat.max(axis=0)]
        self.accessors.append(acc)
        return len(self.accessors) - 1

    def sparse(self, arr):
        """A VEC3 accessor that is zero except where it isn't (a face shape moves a few hundred points of thousands)."""
        a = np.ascontiguousarray(np.asarray(arr, dtype="f4"))
        at = np.flatnonzero(np.abs(a).max(axis=1) > 1e-6)
        if len(at) == 0:
            at = np.array([0])
        views = []
        for data in (at.astype("u4"), a[at]):
            while len(self.blob) % 4:
                self.blob.append(0)
            self.views.append({"buffer": 0, "byteOffset": len(self.blob), "byteLength": data.nbytes})
            self.blob += np.ascontiguousarray(data).tobytes()
            views.append(len(self.views) - 1)
        self.accessors.append({"componentType": _CT["f4"], "count": int(len(a)), "type": "VEC3",
                               "min": [float(x) for x in a.min(axis=0)], "max": [float(x) for x in a.max(axis=0)],
                               "sparse": {"count": int(len(at)), "indices": {"bufferView": views[0], "componentType": _CT["u4"]}, "values": {"bufferView": views[1]}}})
        return len(self.accessors) - 1

    def image(self, png_bytes):
        while len(self.blob) % 4:
            self.blob.append(0)
        self.views.append({"buffer": 0, "byteOffset": len(self.blob), "byteLength": len(png_bytes)})
        self.blob += png_bytes
        return len(self.views) - 1

    def save(self, path, gltf):
        g = dict(gltf)
        g["asset"] = {"version": "2.0", "generator": "Pixel Studios 3D player tools"}
        g["buffers"] = [{"byteLength": len(self.blob)}]
        g["bufferViews"] = self.views
        g["accessors"] = self.accessors
        js = json.dumps(g, separators=(",", ":")).encode()
        js += b" " * (-len(js) % 4)
        blob = bytes(self.blob) + b"\0" * (-len(self.blob) % 4)
        total = 12 + 8 + len(js) + 8 + len(blob)
        with open(path, "wb") as f:
            f.write(struct.pack("<4sII", b"glTF", 2, total))
            f.write(struct.pack("<I4s", len(js), b"JSON") + js)
            f.write(struct.pack("<I4s", len(blob), b"BIN\0") + blob)
        return total


def translate(p):
    """A column-major 4x4 for glTF (inverse bind matrices): a move by p."""
    m = np.eye(4, dtype="f4")
    m[:3, 3] = p
    return m.T.copy()
