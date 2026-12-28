// Basic world: the shapes everything in a land is made of (2026-12-26). wbPen(THREE) collects simple shapes (boxes, cylinders, cones, balls, roofs) into
// a few big meshes, so a land with hundreds of trees is drawn in a handful of steps. A colour starting with "!" shines by itself (a lit window, a lamp,
// a fire). Every shape stands on its y (a ball is held at its middle). Plants drawn inside sway() can bend in the wind, things drawn inside floating() ride the
// waves (world-motion.js): their corners carry how much (sway) and where they float (ride). Names start with wb.

function wbPen(THREE) {
  const part = () => ({ pos: [], col: [], sway: [], ride: [] }), parts = { solid: part(), glow: part(), cloud: part(), ride: part() }, shapes = new Map(), colours = new Map();
  let frame = new THREE.Matrix4(), into = "solid", high = -Infinity, bend = null, floats = null;
  const rgb = (c) => { if (!colours.has(c)) { const k = new THREE.Color(c); colours.set(c, [k.r, k.g, k.b]); } return colours.get(c); };
  // each shape once, as plain triangles, one unit big
  const shape = (key, make) => { if (!shapes.has(key)) { let g = make(); if (g.index) g = g.toNonIndexed(); shapes.set(key, Float32Array.from(g.attributes.position.array)); g.dispose(); } return shapes.get(key); };
  const up = (g) => g.translate(0, 0.5, 0);
  const unit = {
    box: () => shape("box", () => up(new THREE.BoxGeometry(1, 1, 1))),
    cyl: (top, seg) => shape(`cyl${top}|${seg}`, () => up(new THREE.CylinderGeometry(top, 1, 1, seg))),
    ball: (d) => shape("ball" + d, () => new THREE.IcosahedronGeometry(1, d)),
    roof: () => shape("roof", () => { const g = new THREE.BufferGeometry(), a = [-0.5, 0, 0.5], b = [0.5, 0, 0.5], c = [0, 1, 0.5], d = [-0.5, 0, -0.5], e = [0.5, 0, -0.5], f = [0, 1, -0.5];
      g.setAttribute("position", new THREE.Float32BufferAttribute([a, b, c, e, d, f, b, e, f, b, f, c, d, a, c, d, c, f, a, d, e, a, e, b].flat(), 3)); return g; }),
  };
  const v = new THREE.Vector3(), m = new THREE.Matrix4(), q = new THREE.Quaternion(), eu = new THREE.Euler();
  function add(src, colour, x, y, z, sx, sy, sz, o = {}) {
    const shines = colour[0] === "!", P = parts[shines ? "glow" : into], [r, g, b] = rgb(shines ? colour.slice(1) : colour);
    m.compose(new THREE.Vector3(x, y, z), q.setFromEuler(eu.set(o.rx || 0, o.ry || 0, o.rz || 0, "YXZ")), new THREE.Vector3(sx, sy, sz)).premultiply(frame);
    for (let i = 0; i < src.length; i += 3) {
      v.set(src[i], src[i + 1], src[i + 2]);
      if (o.rough) { const k = 1 + (wdHash(Math.round(v.x * 50) + (o.seed || 0), Math.round(v.y * 50), Math.round(v.z * 50)) - 0.5) * o.rough; v.multiplyScalar(k); }   // (the same corner always moves the same way: no gaps)
      v.applyMatrix4(m); P.pos.push(v.x, v.y, v.z);
      P.sway.push(bend ? Math.min(1.3, Math.max(0, (v.y - bend[0]) / bend[1])) ** 2 * Math.min(bend[1], 6) / 4 : 0); P.ride.push(...(floats || [0, 0, 0]));
      if (into === "solid" && v.y > high) high = v.y;
      const shade = o.under ? 1 - o.under * Math.max(0, -src[i + 1]) : 1;   // (a crown is darker below)
      P.col.push(r * shade, g * shade, b * shade);
    }
  }
  const pen = {
    box: (c, x, y, z, sx, sy, sz, o) => add(unit.box(), c, x, y, z, sx, sy, sz, o),
    cyl: (c, x, y, z, r, h, o = {}) => add(unit.cyl(o.top ?? 1, o.seg || 10), c, x, y, z, r, h, o.rz2 || r, o),
    cone: (c, x, y, z, r, h, o = {}) => add(unit.cyl(0, o.seg || 9), c, x, y, z, r, h, r, o),
    ball: (c, x, y, z, r, o = {}) => add(unit.ball(o.detail ?? 1), c, x, y, z, r * (o.sx || 1), r * (o.sy || 1), r * (o.sz || 1), o),
    roof: (c, x, y, z, sx, sy, sz, o) => add(unit.roof(), c, x, y, z, sx, sy, sz, o),
    /** A four-sided roof that meets in a point. */
    tent: (c, x, y, z, sx, sy, sz, o = {}) => add(shape("tent", () => up(new THREE.CylinderGeometry(0, Math.SQRT1_2, 1, 4)).rotateY(Math.PI / 4)), c, x, y, z, sx, sy, sz, o),
    /** Draw something somewhere: fn draws around 0, 0, 0. */
    at(x, y, z, ry, s, fn) { const was = frame; frame = was.clone().multiply(new THREE.Matrix4().compose(new THREE.Vector3(x, y, z), new THREE.Quaternion().setFromEuler(new THREE.Euler(0, ry || 0, 0)), new THREE.Vector3(s, s, s))); fn(pen); frame = was; },
    /** The highest point drawn since the last call. */
    top() { const h = high; high = -Infinity; return h; },
    clouds(fn) { into = "cloud"; fn(pen); into = "solid"; },
    /** A plant h high (around 0, 0, 0): it bends in the wind, most at the top. */
    sway(h, fn) { const e = frame.elements, was = bend; bend = [e[13], Math.max(0.2, h * Math.hypot(e[4], e[5], e[6]))]; fn(pen); bend = was; },
    /** Something on the water (around 0, 0, 0): it rides the waves. */
    floating(fn) { const e = frame.elements, was = [into, floats]; into = "ride"; floats = [e[12], e[14], 1]; fn(pen); [into, floats] = was; },
    points: () => (parts.ride.pos.length ? parts.solid.pos.concat(parts.ride.pos) : parts.solid.pos),
    /** The meshes: flat-sided, coloured, the shining parts not lit by anything. Each is named by its part (solid, glow, cloud, ride); a mesh with plants that
     *  can bend has a "sway" for each corner, one of things on the water a "ride". */
    meshes() {
      const out = [];
      for (const [name, P] of Object.entries(parts)) {
        if (!P.pos.length) continue;
        const g = new THREE.BufferGeometry(); g.setAttribute("position", new THREE.Float32BufferAttribute(P.pos, 3)); g.setAttribute("color", new THREE.Float32BufferAttribute(P.col, 3)); g.computeVertexNormals();
        if (P.sway.some((k) => k > 0)) g.setAttribute("sway", new THREE.Float32BufferAttribute(P.sway, 1)); if (name === "ride") g.setAttribute("ride", new THREE.Float32BufferAttribute(P.ride, 3));
        const mat = name === "glow" ? new THREE.MeshBasicMaterial({ vertexColors: true }) : new THREE.MeshLambertMaterial({ vertexColors: true, side: THREE.DoubleSide });
        if (name === "cloud") { mat.emissive = new THREE.Color("#ffffff"); mat.emissiveIntensity = 0.3; }   // (else their undersides take the colour of the ground)
        const mesh = new THREE.Mesh(g, mat); mesh.castShadow = mesh.receiveShadow = name === "solid" || name === "ride"; mesh.frustumCulled = false; mesh.name = name; out.push(mesh);
      }
      return out;
    },
  };
  return pen;
}
