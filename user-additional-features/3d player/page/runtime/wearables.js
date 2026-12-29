// 3D runtime: what a movement puts on a model.
(function () {
  "use strict";
  const PS3D = window.PS3D;
  /** The things a movement puts on a model: a cigarette, a belt, a collar, a scarf. m: the stage's own parts. */
  PS3D.wearables = (m) => {
    const { THREE, scene, mover, root, bones, rest, joints, headRest, chains, ext, box0, mid, angle, pose } = m;
    // (2026-12-04) a cigarette, the one thing the player draws itself (part "cigarette", grown-ups only). A keys step whose
    // deg says where it is from that key on: 0 nowhere, 1 in the mouth, 2 between the fingers of the hand on the screen's
    // right, 3 thrown: it leaves the fingers from where they are then, tumbles to the screen's right and lies on the ground.
    let cig = null;
    const thrown = new Map();   // when it left → from where
    const cigarette = () => {
      if (cig) return cig;
      const h = ext.y, len = 0.058 * h, r = 0.0036 * h, g = new THREE.Group();
      const piece = (from, to, colour, glow) => { const m = new THREE.Mesh(new THREE.CylinderGeometry(r, r, (to - from) * len, 10), new THREE.MeshStandardMaterial({ color: colour, emissive: glow || 0x000000, roughness: 0.8 })); m.position.y = ((from + to) / 2 - 0.5) * len; g.add(m); };
      piece(0, 0.32, 0xd08a3e); piece(0.32, 0.93, 0xf4f1ea); piece(0.93, 1, 0x8a2a10, 0xc2410c);   // filter, paper, lit end
      g.userData.len = len; scene.add(g);
      return (cig = g);
    };
    const Y = new THREE.Vector3(0, 1, 0);
    const smoke = (t, s) => {
      const keys = [...s.st.keys].sort((a, b) => a.at - b.at), at = keys.filter((k) => k.at <= s.p + 1e-9).at(-1), where = PS3D.cigWhere(at);
      if (where < 1) return;
      const g = cigarette(), len = g.userData.len, place = (end, dir) => { g.quaternion.setFromUnitVectors(Y, dir.clone().normalize()); g.position.copy(end).addScaledVector(dir.clone().normalize(), len / 2); g.visible = true; };
      scene.updateMatrixWorld(true);
      const turned = mover.getWorldQuaternion(new THREE.Quaternion());
      if (where === 1 && joints.head) {
        const q = joints.head.getWorldQuaternion(new THREE.Quaternion()).multiply(headRest.clone().invert());
        place(joints.head.getWorldPosition(new THREE.Vector3()).add(new THREE.Vector3(0.004, -0.012, 0.071).multiplyScalar(ext.y).applyQuaternion(q)), new THREE.Vector3(0.45, -0.25, 1).applyQuaternion(q));
      } else if (where === 2) {
        const a = chains["index-r"]?.[1], b = chains["middle-r"]?.[1], hand = joints["hand-r"];
        if (!(a && b) && !hand) return;
        const p = a && b ? a.getWorldPosition(new THREE.Vector3()).lerp(b.getWorldPosition(new THREE.Vector3()), 0.5) : hand.getWorldPosition(new THREE.Vector3());
        const dir = new THREE.Vector3(-0.35, 0.15, 1).applyQuaternion(turned);
        place(p.addScaledVector(dir.clone().normalize(), -len * 0.35), dir);
      } else if (where >= 3) {
        const from = PS3D.cigThrown(keys).at, left = s.begin + from * s.dur, e = Math.max(0, s.st.once ? t - left : (s.p - from) * s.dur);
        if (!thrown.has(left)) {
          thrown.set(left, null);
          pose(left - 0.002); thrown.set(left, g.visible ? g.position.clone() : null); pose(t);
          return;
        }
        const o = thrown.get(left);
        if (!o) return;
        const h = ext.y, vx = 0.24 * h, vy = 0.42 * h, vz = 0.12 * h, fall = 2.6 * h, floor = box0.min.y + 0.006 * h;
        const down = (vy + Math.sqrt(vy * vy + 2 * fall * Math.max(0, o.y - floor))) / fall, u = Math.min(e, down);   // when it reaches the ground
        g.position.set(o.x + vx * u, o.y + vy * u - fall * u * u / 2, o.z + vz * u);
        g.rotation.set(0, 0, e < down ? Math.PI / 2 - 17 * u : Math.PI / 2); g.visible = true;
      }
    };

    // (2026-12-04) what the hands take hold of. "belt": a belt drawn round the waist (to the outline of what is worn there),
    // each side riding up and down with the hand on that side. "collar": the clothes' own collar, pulled towards each hand
    // that is near it. A keys step of the part with deg 1 turns it on.
    let belt = null, collar = null;
    const clothes = []; root.traverse((o) => { if (o.isSkinnedMesh) clothes.push(o); });
    const restWorld = () => clothes.map((m) => { const n = m.geometry.attributes.position.count, out = []; const v = new THREE.Vector3(); for (let i = 0; i < n; i++) { m.getVertexPosition(i, v); out.push(v.clone().applyMatrix4(m.matrixWorld)); } return out; });
    const backToRest = () => { for (const b of bones) { const r = rest.get(b); b.quaternion.copy(r.q); b.position.copy(r.p); b.scale.copy(r.s); } mover.position.set(mid.x, 0, mid.z); mover.rotation.set(0, 0, 0); mover.scale.set(1, 1, 1); angle(0); scene.updateMatrixWorld(true); };
    const pinch = (side) => { const b = chains[`thumb-${side}`]?.[1] || chains[`index-${side}`]?.[0] || joints[`hand-${side}`]; return b?.getWorldPosition(new THREE.Vector3()); };
    const makeBelt = () => {
      const waist = joints.hips || joints.spine; if (!waist) return null;
      const h = ext.y, c = (joints.spine || waist).getWorldPosition(new THREE.Vector3()), y = c.y + 0.02 * h, N = 48, radius = Array(N).fill(0);
      for (const pts of restWorld()) for (const p of pts) if (Math.abs(p.y - y) < 0.02 * h && Math.abs(p.x - mid.x) < 0.115 * h) { const a = Math.round((Math.atan2(p.x - mid.x, p.z - mid.z) / (2 * Math.PI) + 1) * N) % N; radius[a] = Math.max(radius[a], Math.hypot(p.x - mid.x, p.z - mid.z)); }
      if (radius.filter(Boolean).length < N / 3) return null;
      const near = (i) => { for (let d = 0; d < N; d++) { const r = radius[(i + d) % N] || radius[(i - d + N) % N]; if (r) return r; } return 0; };
      const round = radius.map((_, i) => (near((i + N - 1) % N) + 2 * near(i) + near((i + 1) % N)) / 4 + 0.007 * h), centre = new THREE.Vector3(mid.x, y, mid.z);
      const verts = [], tris = [];
      round.forEach((r, i) => { const a = (i / N) * 2 * Math.PI; for (const up of [-0.014, 0.014]) verts.push(r * Math.sin(a), up * h, r * Math.cos(a)); const j = (i + 1) % N; tris.push(2 * i, 2 * j, 2 * i + 1, 2 * j, 2 * j + 1, 2 * i + 1); });
      const geo = new THREE.BufferGeometry(); geo.setAttribute("position", new THREE.Float32BufferAttribute(verts, 3)); geo.setIndex(tris); geo.computeVertexNormals();
      const g = new THREE.Group(); g.position.copy(centre);
      g.add(new THREE.Mesh(geo, new THREE.MeshStandardMaterial({ color: 0x3a2416, roughness: 0.65, side: THREE.DoubleSide })));
      const buckle = (w, tall, colour, out) => { const m = new THREE.Mesh(new THREE.BoxGeometry(w * h, tall * h, 0.008 * h), new THREE.MeshStandardMaterial({ color: colour, roughness: 0.35, metalness: 0.5 })); m.position.set(0, 0, round[0] + out * h); g.add(m); };
      buckle(0.056, 0.04, 0xd9a520, 0.002); buckle(0.032, 0.02, 0x3a2416, 0.004);
      scene.add(g); scene.updateMatrixWorld(true); waist.attach(g);
      const up = waist.getWorldQuaternion(new THREE.Quaternion()), size = waist.getWorldScale(new THREE.Vector3()).y || 1;
      return { g, y, width: 0.17 * h, p: g.position.clone(), q: g.quaternion.clone(), up, size, waist, rest: waist.getWorldPosition(new THREE.Vector3()).y };
    };
    const makeCollar = () => {
      const chest = joints.neck || joints.head; if (!chest) return null;
      const h = ext.y, n = chest.getWorldPosition(new THREE.Vector3()), all = restWorld(), worn = clothes.map((m, i) => ({ m, pts: all[i] })).filter((x) => !/body|hair|brow|lash|eye|teeth|tongue/i.test(x.m.name));
      const sides = [];
      for (const [side, sx] of [["l", -1], ["r", 1]]) {
        const at = new THREE.Vector3(n.x + sx * 0.04 * h, n.y - 0.045 * h, -Infinity);
        for (const w of worn) for (const p of w.pts) if (Math.hypot(p.x - at.x, p.y - at.y) < 0.028 * h && p.z > at.z) at.z = p.z;
        if (!Number.isFinite(at.z)) continue;
        const held = [];
        for (const w of worn) w.pts.forEach((p, i) => { const d = p.distanceTo(at) / (0.085 * h); if (d < 1) held.push({ m: w.m, i, w: (1 - d * d) ** 2 }); });
        const bone = joints.spine || chest;
        sides.push({ side, held, bone, local: bone.worldToLocal(at.clone()) });
      }
      const was = new Map(clothes.map((m) => [m, m.geometry.attributes.position.array.slice()]));
      return { sides, was, moved: false };
    };
    const dress = (wear) => {
      if (collar?.moved) { for (const [m, a] of collar.was) { m.geometry.attributes.position.array.set(a); m.geometry.attributes.position.needsUpdate = true; } collar.moved = false; }
      if (belt) belt.g.visible = false;
      if (!wear.belt && !wear.collar) return;
      scene.updateMatrixWorld(true);
      const h = ext.y;
      if (wear.belt && belt) {
        const lift = (side) => { const p = pinch(side); return p ? Math.max(-0.022 * h, Math.min(0.045 * h, (p.y - belt.y - (belt.waist.getWorldPosition(new THREE.Vector3()).y - belt.rest)) * 0.75)) : 0; };
        const l = lift("l"), r = lift("r"), down = belt.up.clone().invert();
        belt.g.position.copy(belt.p).add(new THREE.Vector3(0, (l + r) / 2, 0).applyQuaternion(down).divideScalar(belt.size));
        belt.g.quaternion.copy(down).multiply(new THREE.Quaternion().setFromAxisAngle(new THREE.Vector3(0, 0, 1), Math.atan2(r - l, belt.width))).multiply(belt.up).multiply(belt.q);
        belt.g.visible = true;
      }
      if (wear.collar && collar) {
        const back = mover.getWorldQuaternion(new THREE.Quaternion()).invert();
        for (const s of collar.sides) {
          const p = pinch(s.side); if (!p) continue;
          const at = s.bone.localToWorld(s.local.clone()), pull = p.clone().sub(at), far = pull.length();
          const take = Math.max(0, Math.min(1, (0.16 * h - far) / (0.06 * h)));   // only a hand that has hold of it
          if (!take) continue;
          pull.setLength(Math.min(far, 0.075 * h) * take).applyQuaternion(back);
          for (const v of s.held) { const a = v.m.geometry.attributes.position, m = v.m.matrixWorld.elements, k = v.w / (Math.hypot(m[0], m[1], m[2]) || 1); a.setXYZ(v.i, a.getX(v.i) + pull.x * k, a.getY(v.i) + pull.y * k, a.getZ(v.i) + pull.z * k); a.needsUpdate = true; }
          collar.moved = true;
        }
      }
    };
    const ready = (part) => {   // made the first time a movement asks, from the model as it stands at rest
      if (part === "belt" ? belt !== null : collar !== null) return;
      backToRest();
      if (part === "belt") belt = makeBelt() || false; else collar = makeCollar() || false;
    };

    // (2026-12-04) a checked scarf (part "scarf"). A keys step whose deg says how it is worn from that key on: 1 round the neck,
    // ends hanging; 2 an end in each hand; 3 drawn across the face between the hands; 4 wound round the face and head, the ends
    // going back to the hands; 5 wound, the ends let fall.
    let scarf = null;
    const makeScarf = () => {
      const head = joints.head, neck = joints.neck || joints.head; if (!head) return null;
      const h = ext.y, H0 = head.getWorldPosition(new THREE.Vector3()), N0 = neck.getWorldPosition(new THREE.Vector3()), all = restWorld();
      const skin = all.filter((_, i) => !/hair|brow|lash|eye|teeth|tongue/i.test(clothes[i].name)).flat();
      const draw = document.createElement("canvas"); draw.width = draw.height = 64;
      const g2 = draw.getContext("2d"); g2.fillStyle = "#e9e4da"; g2.fillRect(0, 0, 64, 64); g2.fillStyle = "rgba(25,25,28,.85)";
      for (let i = 0; i < 64; i += 16) { g2.fillRect(i, 0, 6, 64); g2.fillRect(0, i, 64, 6); }
      const tex = new THREE.CanvasTexture(draw); tex.wrapS = tex.wrapT = THREE.RepeatWrapping; tex.colorSpace = THREE.SRGBColorSpace;
      const cloth = new THREE.MeshStandardMaterial({ map: tex, roughness: 0.95, side: THREE.DoubleSide });
      const strip = (rows, cols, at, uAcross, vDown) => {   // a sheet through the points at(row, col)
        const pos = [], uv = [], tris = [];
        for (let r = 0; r <= rows; r++) for (let c = 0; c <= cols; c++) { const p = at(r, c); pos.push(p.x, p.y, p.z); uv.push((c / cols) * uAcross, (r / rows) * vDown); }
        for (let r = 0; r < rows; r++) for (let c = 0; c < cols; c++) { const a = r * (cols + 1) + c, b = a + cols + 1; tris.push(a, b, a + 1, b, b + 1, a + 1); }
        const geo = new THREE.BufferGeometry(); geo.setAttribute("position", new THREE.Float32BufferAttribute(pos, 3)); geo.setAttribute("uv", new THREE.Float32BufferAttribute(uv, 2)); geo.setIndex(tris); geo.computeVertexNormals();
        return geo;
      };
      // the wound part: rows from under the eyes to the neck, each to the outline of the face and head there
      const N = 40, rows = 6, top = H0.y + 0.004 * h, bottom = H0.y - 0.052 * h, cz = H0.z;
      const outline = (y) => { const rad = Array(N).fill(0); for (const p of skin) if (Math.abs(p.y - y) < 0.008 * h && Math.abs(p.x - H0.x) < 0.075 * h) { const a = Math.round((Math.atan2(p.x - H0.x, p.z - cz) / (2 * Math.PI) + 1) * N) % N; rad[a] = Math.max(rad[a], Math.hypot(p.x - H0.x, p.z - cz)); }
        const near = (i) => { for (let d = 0; d < N; d++) { const r = rad[(i + d) % N] || rad[(i - d + N) % N]; if (r) return r; } return 0.04 * h; };
        return rad.map((_, i) => Math.max(near(i), (near((i + N - 1) % N) + near((i + 1) % N)) / 2) + 0.007 * h); };
      const rings = Array.from({ length: rows + 1 }, (_, r) => outline(top + (bottom - top) * r / rows));
      const centre = new THREE.Vector3(H0.x, (top + bottom) / 2, cz);
      const wound = new THREE.Mesh(strip(rows, N, (r, c) => { const a = (c / N) * 2 * Math.PI, rad = rings[r][c % N]; return new THREE.Vector3(rad * Math.sin(a), top + (bottom - top) * r / rows - centre.y, rad * Math.cos(a)); }, 10, 1.4), cloth);
      wound.position.copy(centre); scene.add(wound); scene.updateMatrixWorld(true); head.attach(wound);
      const front = (x, y) => { let z = N0.z; for (const p of skin) if (Math.hypot(p.x - x, p.y - y) < 0.025 * h && p.z > z) z = p.z; return new THREE.Vector3(x, y, z + 0.012 * h); };
      const stick = (bone, p) => { const local = bone.worldToLocal(p.clone()); return () => bone.localToWorld(local.clone()); };
      const mid3 = rings[3], chest = joints.spine || neck;
      const at = {
        mouth: stick(head, new THREE.Vector3(H0.x, centre.y, cz + mid3[0] + 0.006 * h)),
        sideL: stick(head, new THREE.Vector3(H0.x - mid3[30] - 0.008 * h, centre.y, cz)), sideR: stick(head, new THREE.Vector3(H0.x + mid3[10] + 0.008 * h, centre.y, cz)),
        back: stick(head, new THREE.Vector3(H0.x, centre.y, cz - mid3[20] - 0.01 * h)),
        neckL: stick(neck, new THREE.Vector3(N0.x - 0.042 * h, N0.y - 0.004 * h, N0.z + 0.012 * h)), neckR: stick(neck, new THREE.Vector3(N0.x + 0.042 * h, N0.y - 0.004 * h, N0.z + 0.012 * h)),
        nape: stick(neck, new THREE.Vector3(N0.x, N0.y + 0.006 * h, N0.z - 0.045 * h)),
        endL: stick(chest, front(N0.x - 0.04 * h, N0.y - 0.17 * h)), endR: stick(chest, front(N0.x + 0.04 * h, N0.y - 0.17 * h)),
        foldL: stick(chest, front(N0.x - 0.045 * h, N0.y - 0.055 * h)), foldR: stick(chest, front(N0.x + 0.045 * h, N0.y - 0.055 * h)),
      };
      const bands = [0, 1].map(() => { const m = new THREE.Mesh(new THREE.BufferGeometry(), cloth); m.frustumCulled = false; scene.add(m); return m; });
      const lay = (m, points) => {   // a band of cloth through these points
        if (!points) { m.visible = false; return; }
        const curve = new THREE.CatmullRomCurve3(points, false, "centripetal"), S = 40, pts = curve.getPoints(S), wide = 0.034 * h;
        const geo = strip(1, S, (r, c) => { const d = curve.getTangent(c / S), side = new THREE.Vector3(0, 1, 0).sub(d.clone().multiplyScalar(d.y)); if (side.lengthSq() < 0.05) side.set(1, 0, 0); return pts[c].clone().add(side.normalize().multiplyScalar((r - 0.5) * wide)); }, Math.max(4, curve.getLength() / (0.035 * h)), 1);
        m.geometry.dispose(); m.geometry = geo; m.visible = true;
      };
      return { wound, bands, lay, at };
    };
    const wrap = (s) => {
      if (scarf) { scarf.wound.visible = false; for (const m of scarf.bands) m.visible = false; }
      if (!s || !scarf) return;
      const keys = [...s.st.keys].sort((a, b) => a.at - b.at), how = Math.round(Number(keys.filter((k) => k.at <= s.p + 1e-9).at(-1)?.deg) || 0);
      if (how < 1) return;
      scene.updateMatrixWorld(true);
      const at = scarf.at, p = (n) => at[n](), l = pinch("l") || p("endL"), r = pinch("r") || p("endR"), drop = (v) => v.clone().add(new THREE.Vector3(0, -0.07 * ext.y, 0));
      scarf.wound.visible = how >= 4;
      const hanging = [p("endL"), p("foldL"), p("neckL"), p("nape"), p("neckR"), p("foldR"), p("endR")];
      if (how === 1 || how === 5) scarf.lay(scarf.bands[0], hanging);
      else if (how === 2) scarf.lay(scarf.bands[0], [drop(l), l, p("neckL"), p("nape"), p("neckR"), r, drop(r)]);
      else if (how === 3) { scarf.lay(scarf.bands[0], [drop(l), l, p("mouth"), r, drop(r)]); scarf.lay(scarf.bands[1], [p("neckL"), p("nape"), p("neckR")]); }
      else { scarf.lay(scarf.bands[0], [p("sideL"), l, drop(l)]); scarf.lay(scarf.bands[1], [p("sideR"), r, drop(r)]); }
    };

    // (2026-12-29, owner: "add some movable parts like leaves or something in characters") leaves (part "worn-leaves"): a crown round the
    // head and a few on each shoulder. A keys step whose deg says how they move: 1 stirring, 2 blown to the screen's right.
    let leaves = null;
    const makeLeaves = () => {
      const head = joints.head; if (!head) return null;
      const h = ext.y, H0 = head.getWorldPosition(new THREE.Vector3()), out = [], v = new THREE.Vector3(), top = box0.max.y;
      let rx = 0, rz = 0;   // how wide the head is, hair and all (a round head and a square one)
      root.traverse((o) => { if (!o.isMesh || !o.visible) return; const n = o.geometry.attributes.position?.count || 0;
        for (let i = 0; i < n; i++) { o.getVertexPosition(i, v); v.applyMatrix4(o.matrixWorld); if (v.y > H0.y && Math.abs(v.x - H0.x) < 0.2 * h) { rx = Math.max(rx, Math.abs(v.x - H0.x)); rz = Math.max(rz, Math.abs(v.z - H0.z)); } } });
      rx ||= 0.06 * h; rz ||= 0.06 * h;
      const long = Math.max(0.05 * h, rx * 0.75), wide = long * 0.3, shape = new THREE.Shape();
      shape.moveTo(0, 0); shape.quadraticCurveTo(-wide, long * 0.45, 0, long); shape.quadraticCurveTo(wide, long * 0.45, 0, 0);
      const geo = new THREE.ShapeGeometry(shape, 6), at = geo.attributes.position; for (let i = 0; i < at.count; i++) at.setZ(i, -0.35 * at.getY(i) ** 2 / long + Math.abs(at.getX(i)) * 0.35); geo.computeVertexNormals();   // bent over, folded along its middle
      const green = [0x4f9340, 0x62aa4c, 0x78c05c].map((c) => new THREE.MeshStandardMaterial({ color: c, roughness: 0.75, side: THREE.DoubleSide }));
      const add = (bone, p, outward, lean, i) => {   // a leaf standing at p, leaning outward by lean (0 up, 1 flat)
        const up = new THREE.Vector3(0, 1 - lean, 0).addScaledVector(outward, lean).normalize(), side = new THREE.Vector3().crossVectors(up, outward).normalize(), m = new THREE.Mesh(geo, green[i % 3]);
        m.quaternion.setFromRotationMatrix(new THREE.Matrix4().makeBasis(side, up, new THREE.Vector3().crossVectors(side, up))); m.position.copy(p); m.visible = false;
        scene.add(m); m.updateMatrixWorld(true); bone.attach(m); out.push({ m, bone, q: m.quaternion.clone(), i });
      };
      // where the model's skin is, coming from far off (a square head, a round one, a hat): the leaf grows there, not inside it
      const meshes = []; root.traverse((o) => { if (o.isMesh && o.visible) meshes.push(o); });
      const ray = new THREE.Raycaster(), skin = (from, to, or) => { ray.set(from, to.clone().sub(from).normalize()); return ray.intersectObjects(meshes, false)[0]?.point || or; };
      const y = H0.y + (top - H0.y) * 0.7;
      for (let i = 0; i < 11; i++) { const a = i / 11 * 2 * Math.PI, d = new THREE.Vector3(Math.sin(a), 0, Math.cos(a)); const mid = new THREE.Vector3(H0.x, y, H0.z); add(head, skin(mid.clone().addScaledVector(d, h), mid, new THREE.Vector3(H0.x + d.x * rx, y, H0.z + d.z * rz)), d, 0.5, i); }
      for (const [side, sx] of [["l", -1], ["r", 1]]) {
        const arm = joints[`arm-${side}`]; if (!arm) continue;
        const p = arm.getWorldPosition(new THREE.Vector3());
        [-1, 0, 1].forEach((z, i) => { const on = new THREE.Vector3(p.x + sx * 0.012 * h, p.y, p.z + z * 0.025 * h); add(arm, skin(on.clone().setY(p.y + 0.12 * h), on, on), new THREE.Vector3(sx, 0, z * 0.8).normalize(), 0.65, i); });
      }
      return out;
    };
    const blow = (s, t) => {
      if (!leaves) return;
      const keys = s ? [...s.st.keys].sort((a, b) => a.at - b.at) : [], how = s ? Math.round(Number(keys.filter((k) => k.at <= s.p + 1e-9).at(-1)?.deg) || 0) : 0, Z = new THREE.Vector3(0, 0, 1);
      if (how > 0) scene.updateMatrixWorld(true);
      for (const l of leaves) {
        l.m.visible = how > 0; if (!l.m.visible) continue;
        const w = 2 * Math.PI * t, k = l.i * 1.7, deg = how === 1 ? 4 + 5 * Math.sin(w / 2.2 + k) : 24 + 9 * Math.sin(w / 0.9 + k) + 5 * Math.sin(w / 0.37 + 2 * k);
        // leans to the screen's right, whichever way the bone has turned
        const turned = l.bone.getWorldQuaternion(new THREE.Quaternion());
        l.m.quaternion.copy(turned.clone().invert()).multiply(new THREE.Quaternion().setFromAxisAngle(Z, -deg * Math.PI / 180)).multiply(turned).multiply(l.q);
      }
    };

    return {
      /** Make, from the model at rest, whatever these moves need that isn't made yet. */
      prepare(moves) {
        for (const mv of moves) if (mv.part === "scarf" && scarf === null) { backToRest(); scarf = makeScarf() || false; }
        for (const mv of moves) if (mv.part === "worn-leaves" && leaves === null) { backToRest(); leaves = makeLeaves() || false; }
        for (const mv of moves) if (mv.part === "belt" || mv.part === "collar") ready(mv.part);
      },
      hideCigarette() { if (cig) cig.visible = false; },
      forget() { thrown.clear(); },
      dress, wrap, blow, smoke,
    };
  };
})();
