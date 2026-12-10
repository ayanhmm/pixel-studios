// Movement maker, part 1: a rigged clip fitted onto our MakeHuman joints (2026-12-09; the importer and the maker's own clips both use it).
// A .glb with a skeletal animation is retargeted onto a 3D character of the studio and saved as an ordinary 3D movement card
// (Catalog → Templates → Movements): keys on the character's own parts (leg-l, shin-l, arm-l, forearm-l, foot-l, spine, head and
// the body's bob), so it can be edited, duplicated, used by templates, and is rendered the same way as every other movement.
// The method (worked out in a three.js test): line the two bodies up from the hips and head; aim each limb the way the source
// limb points; a forearm follows the source bone's own long axis; a foot follows how far the source foot turned from rest;
// the pelvis' bob is scaled by leg length. The result is then written as keys by solving, for each part, the turn / swing /
// twist the player uses (see runtime/model.js: turn about Z by -deg, about X by swing, then twist about the bone's own Y).
// Everything here only READS the clip: nothing in a file is run. Names start with p3c.

// the rigs it knows: the source bones for each body role (sides are the BODY's own left and right). Keep every rig's names in this
// one table; another rig is one more entry.
const P3C_RIGS = {
  bonedry: { label: "BoneDry", bones: { pelvis: "pelvis", head: "head", thighL: "thigh_L", thighR: "thigh_R", shinL: "shin_L", shinR: "shin_R", footL: "foot_L", footR: "foot_R",
    armL: "upper_arm_L", armR: "upper_arm_R", forearmL: "forearm_L", forearmR: "forearm_R" } },
};
const P3C_MAX_BYTES = 8 * 1024 * 1024, P3C_MAX_SECONDS = 20, P3C_MAX_KEYS = 16;
// three.js drops dots and some other characters from bone names when it loads a file ("wrist.L" → "wristL"): the table's names are matched that way
const p3cClean = (n) => String(n).replace(/\s/g, "_").replace(/[\[\].:/]/g, "");

/** Which of the known rigs a file's skeleton is; the answer says what is missing when it is none. */
function p3cRigOf(scene) {
  let best = null;
  for (const [id, rig] of Object.entries(P3C_RIGS)) {
    const missing = Object.entries(rig.bones).filter(([, n]) => !scene.getObjectByName(p3cClean(n))).map(([, n]) => n);
    if (!missing.length) return { id, rig, bones: Object.fromEntries(Object.entries(rig.bones).map(([k, n]) => [k, scene.getObjectByName(p3cClean(n))])) };
    if (!best || missing.length < best.missing.length) best = { id, rig, missing };
  }
  return { error: best };
}

/** The unit rotation D = Rx(s) Rz(e) Ry_a(tw): s (swing), e (= -deg) and tw (twist), degrees; a is the axis the twist turns about. */
function p3cSolve(THREE, D, a) {
  const ex = new THREE.Vector3(1, 0, 0), u = ex.clone().applyQuaternion(D.clone().invert());
  const au = a.dot(u), A = u.z - a.z * au, B = new THREE.Vector3().crossVectors(a, u).z, C = a.z * au, R = Math.hypot(A, B);
  let tw = 0;
  if (R > 1e-9) {
    const phi = Math.atan2(B, A), d = Math.acos(Math.max(-1, Math.min(1, -C / R)));
    const wrap = (x) => Math.atan2(Math.sin(x), Math.cos(x));
    const c1 = wrap(phi + d), c2 = wrap(phi - d);
    tw = Math.abs(c1) <= Math.abs(c2) ? c1 : c2;
  }
  const Rm = D.clone().multiply(new THREE.Quaternion().setFromAxisAngle(a, -tw));
  const rz = new THREE.Vector3(0, 0, 1).applyQuaternion(Rm), s = Math.atan2(-rz.y, rz.z);
  const Mz = new THREE.Quaternion().setFromAxisAngle(ex, -s).multiply(Rm), vx = ex.clone().applyQuaternion(Mz), e = Math.atan2(vx.y, vx.x);
  const back = new THREE.Quaternion().setFromAxisAngle(ex, s).multiply(new THREE.Quaternion().setFromAxisAngle(new THREE.Vector3(0, 0, 1), e)).multiply(new THREE.Quaternion().setFromAxisAngle(a, tw));
  const err = 2 * Math.acos(Math.min(1, Math.abs(back.dot(D)))) * 180 / Math.PI;   // how far the three numbers are from the wanted turn (degrees)
  const deg = 180 / Math.PI;
  return { deg: -e * deg, swing: s * deg, twist: tw * deg, err };
}

/** Fewest keys (at most `max`) for a series of vectors by Ramer–Douglas–Peucker on a straight line between keys; returns indices. */
function p3cReduce(series, max, tol0) {
  const n = series.length, dist = (i, a, b) => { const t = (i - a) / Math.max(1, b - a); let m = 0; for (let c = 0; c < series[0].length; c++) m = Math.max(m, Math.abs(series[i][c] - (series[a][c] + (series[b][c] - series[a][c]) * t)) / (c === 3 ? 0.25 : 1)); return m; };
  for (let tol = tol0; ; tol *= 1.5) {
    const keep = new Set([0, n - 1]);
    const go = (a, b) => { let worst = -1, at = -1; for (let i = a + 1; i < b; i++) { const d = dist(i, a, b); if (d > worst) { worst = d; at = i; } } if (worst > tol) { keep.add(at); go(a, at); go(at, b); } };
    go(0, n - 1);
    if (keep.size <= max || tol > 1000) return [...keep].sort((x, y) => x - y).slice(0, max);
  }
}

/**
 * The clip in `buffer` retargeted onto the character on `dst` (a PS3D stage). Returns {steps, duration, loops, report} or throws an
 * Error whose message says in plain words what is wrong with the file.
 */
async function p3cRetarget(buffer, dst, opts = {}) {
  if (!(buffer?.byteLength > 0)) throw new Error("That file is empty.");
  if (buffer.byteLength > P3C_MAX_BYTES) throw new Error(`That clip is ${Math.round(buffer.byteLength / 1048576)} MB; a movement clip is at most ${P3C_MAX_BYTES / 1048576} MB.`);
  const { THREE, GLTFLoader } = await PS3D.lib(await PS3D.fetchSrcs());
  let gltf;
  try { gltf = await new Promise((ok, no) => new GLTFLoader().parse(buffer, "", ok, no)); }
  catch (e) { throw new Error("That file couldn't be read as a .glb: " + String(e?.message || e).slice(0, 120)); }
  const sScene = gltf.scene;
  sScene.updateMatrixWorld(true);
  const sBones = []; sScene.traverse((o) => { if (o.isBone) sBones.push(o); });
  if (!sBones.length) throw new Error("That file has no skeleton, so there is no body movement in it. A movement clip is a .glb with a rig and an animation (from BoneDry, for example).");
  const clip = gltf.animations?.[0];
  if (!clip || !(clip.duration > 0)) throw new Error("That file has a skeleton but no animation. Export the clip with its animation.");
  if (clip.duration > P3C_MAX_SECONDS) throw new Error(`That clip is ${clip.duration.toFixed(1)} seconds; a movement is at most ${P3C_MAX_SECONDS}.`);
  const found = p3cRigOf(sScene);
  if (found.error) {
    const e = found.error;
    throw new Error(`That clip's skeleton isn't one the importer knows (closest: ${e.rig.label}). Missing bones: ${e.missing.slice(0, 8).join(", ")}${e.missing.length > 8 ? "…" : ""}.`);
  }
  const S = found.bones;
  // ---- the character's own skeleton (its stage): joints by the screen's side, as the movements name them
  const J = dst.joints, need = ["leg-l", "leg-r", "shin-l", "shin-r", "foot-l", "foot-r", "arm-l", "arm-r", "forearm-l", "forearm-r", "head"].filter((k) => !J[k]);
  if (need.length) throw new Error("That character's skeleton lacks " + need.join(", ") + ", so a clip can't be put on it.");
  const dScene = dst.root;
  const dBones = []; dScene.traverse((o) => { if (o.isBone) dBones.push(o); });
  const restLocal = new Map(dBones.map((b) => [b, { q: b.quaternion.clone(), p: b.position.clone() }]));
  const restWorldParent = new Map(dBones.map((b) => { const q = new THREE.Quaternion(); if (b.parent) b.parent.getWorldQuaternion(q); return [b, q]; }));
  const restBack = () => { for (const [b, r] of restLocal) { b.quaternion.copy(r.q); b.position.copy(r.p); } dScene.updateMatrixWorld(true); };
  try {
    dScene.updateMatrixWorld(true);
    const wp = (o) => o.getWorldPosition(new THREE.Vector3()), wq = (o) => o.getWorldQuaternion(new THREE.Quaternion());
    const frame = (up, right) => { const u = up.clone().normalize(), r = right.clone().sub(u.clone().multiplyScalar(right.dot(u))).normalize(), f = new THREE.Vector3().crossVectors(r, u); return new THREE.Matrix4().makeBasis(r, u, f); };
    // body's left/right: the movements' "-l" is the screen's left = the body's own right
    const dThighBodyR = J["leg-l"], dThighBodyL = J["leg-r"];
    const hips = J.hips || dScene;
    const sRest = {}; for (const [k, b] of Object.entries(S)) sRest[k] = { q: wq(b), p: wp(b) };
    const Bs = frame(sRest.head.p.clone().sub(sRest.pelvis.p), sRest.thighR.p.clone().sub(sRest.thighL.p));
    const Bd = frame(wp(J.head).sub(wp(hips)), wp(dThighBodyR).sub(wp(dThighBodyL)));
    const Aq = new THREE.Quaternion().setFromRotationMatrix(new THREE.Matrix4().multiplyMatrices(Bd, Bs.clone().transpose()));
    const toD = (v) => v.clone().applyQuaternion(Aq);
    const legS = sRest.thighL.p.distanceTo(sRest.shinL.p) + sRest.shinL.p.distanceTo(sRest.footL.p);
    const legD = wp(J["leg-r"]).distanceTo(wp(J["shin-r"])) + wp(J["shin-r"]).distanceTo(wp(J["foot-r"]));
    const height = Number(dst.info?.height) || wp(J.head).y;
    const toe = (b) => b.children.find((c) => c.isBone) || null;
    // the source bone's own long axis, found from a parent → child pair at rest (a forearm points along it)
    const axisOf = (parent, child) => {
      const d = sRest[child].p.clone().sub(sRest[parent].p).normalize(); let best = null, bd = -2;
      for (const a of [[1, 0, 0], [-1, 0, 0], [0, 1, 0], [0, -1, 0], [0, 0, 1], [0, 0, -1]]) { const dot = new THREE.Vector3(...a).applyQuaternion(sRest[parent].q).dot(d); if (dot > bd) { bd = dot; best = new THREE.Vector3(...a); } }
      return best;
    };
    const SIDES = [["L", "r"], ["R", "l"]];   // body side → the movements' screen side
    const AXIS = {}, restDir = {};
    for (const [bs, ss] of SIDES) {
      AXIS["forearm" + bs] = axisOf("arm" + bs, "forearm" + bs);
      const t = toe(J["foot-" + ss]), h = J["hand-" + ss];
      restDir["foot" + bs] = t ? wp(t).sub(wp(J["foot-" + ss])).normalize() : null;
      restDir["hand" + bs] = h ? wp(h).sub(wp(J["forearm-" + ss])).normalize() : null;
    }
    const turn = (bone, from, to) => {
      const q = new THREE.Quaternion().setFromUnitVectors(from, to), w = wq(bone), pq = wq(bone.parent);
      bone.quaternion.copy(pq.invert().multiply(q.multiply(w))); bone.updateMatrixWorld(true);
    };
    const mixer = new THREE.AnimationMixer(sScene); mixer.clipAction(clip).play();
    const sPelvisRest = sRest.pelvis.p.clone();
    const torsoChild = J.neck || J.head;
    const headRestW = wq(J.head);
    // ---- the frames
    const fps = Math.max(4, Math.min(30, Number(opts.fps) || 15)), N = Math.max(4, Math.min(300, Math.round(clip.duration * fps)));
    const names = ["leg-l", "leg-r", "shin-l", "shin-r", "foot-l", "foot-r", "arm-l", "arm-r", "forearm-l", "forearm-r", "head"].concat(J.spine ? ["spine"] : []);
    const series = Object.fromEntries(names.map((n) => [n, []])), bob = [];
    let worst = 0;
    const getBone = (n) => J[n];
    for (let i = 0; i <= N; i++) {
      const t = clip.duration * i / N;
      mixer.setTime(t); sScene.updateMatrixWorld(true);
      for (const [b, r] of restLocal) { b.quaternion.copy(r.q); b.position.copy(r.p); }
      dScene.updateMatrixWorld(true);
      const up = toD(wp(S.pelvis).sub(sPelvisRest)).multiplyScalar(legD / legS).y;
      bob.push(up);
      const dir = (a, b) => toD(wp(S[b]).sub(wp(S[a])).normalize());
      const have = (b, c) => wp(c).sub(wp(b)).normalize();
      // torso: the spine bone leans the way the pelvis → head line leans
      if (J.spine && torsoChild) turn(J.spine, have(J.spine, torsoChild), dir("pelvis", "head"));
      for (const [bs, ss] of SIDES) {
        turn(J["leg-" + ss], have(J["leg-" + ss], J["shin-" + ss]), dir("thigh" + bs, "shin" + bs));
        turn(J["shin-" + ss], have(J["shin-" + ss], J["foot-" + ss]), dir("shin" + bs, "foot" + bs));
        turn(J["arm-" + ss], have(J["arm-" + ss], J["forearm-" + ss]), dir("arm" + bs, "forearm" + bs));
      }
      for (const [bs, ss] of SIDES) {
        const fa = J["forearm-" + ss], hand = J["hand-" + ss];
        if (hand) turn(fa, have(fa, hand), toD(AXIS["forearm" + bs].clone().applyQuaternion(wq(S["forearm" + bs]))).normalize());
        const foot = J["foot-" + ss], t = toe(foot);
        if (t && restDir["foot" + bs]) {
          const delta = wq(S["foot" + bs]).multiply(sRest["foot" + bs].q.clone().invert()), dA = Aq.clone().multiply(delta).multiply(Aq.clone().invert());
          turn(foot, have(foot, t), restDir["foot" + bs].clone().applyQuaternion(dA));
        }
      }
      { // the head: it turns as far as the source head turned from rest
        const delta = wq(S.head).multiply(sRest.head.q.clone().invert()), dA = Aq.clone().multiply(delta).multiply(Aq.clone().invert()), want = dA.multiply(headRestW);
        const pq = wq(J.head.parent); J.head.quaternion.copy(pq.invert().multiply(want)); J.head.updateMatrixWorld(true);
      }
      // each part's turn, swing and twist (what the player will do to it)
      for (const n of names) {
        const b = getBone(n), P = restWorldParent.get(b), qRest = restLocal.get(b).q;
        const D = P.clone().multiply(b.quaternion).multiply(qRest.clone().invert()).multiply(P.clone().invert());
        const a = new THREE.Vector3(0, 1, 0).applyQuaternion(P.clone().multiply(qRest));
        const r = p3cSolve(THREE, D, a);
        worst = Math.max(worst, r.err);
        series[n].push([r.deg, r.swing, r.twist]);
      }
    }
    // BoneDry's figure stands a little hunched at rest: the lean of the first frame is taken off the spine so it stands as the character does
    // (opts.keepLean: leave it as it is)
    if (series.spine && !opts.keepLean) { const lean = series.spine[0][1]; for (const v of series.spine) v[1] -= lean; }
    // the turns are written round the circle: a step from 179 to -179 is a small one; unwrap each series
    for (const n of names) for (let c = 0; c < 3; c++) for (let i = 1; i < series[n].length; i++) { let d = series[n][i][c] - series[n][i - 1][c]; while (d > 180) { series[n][i][c] -= 360; d -= 360; } while (d < -180) { series[n][i][c] += 360; d += 360; } }
    // a movement key holds -360 to 360: a turn that goes further (a tumble) is held at the limit, and the report says so
    let clamped = 0;
    for (const n of names) for (const v of series[n]) for (let c = 0; c < 3; c++) if (Math.abs(v[c]) > 360) { v[c] = Math.sign(v[c]) * 360; clamped++; }
    // does it come back to where it began? then it loops
    const gap = Math.max(...names.map((n) => Math.max(...[0, 1, 2].map((c) => Math.abs(series[n].at(-1)[c] - series[n][0][c])))), Math.abs(bob.at(-1) - bob[0]) / height * 100 * 4);
    const loops = opts.once === true ? false : opts.once === false ? true : gap < 8;
    if (loops) { for (const n of names) series[n][series[n].length - 1] = series[n][0].slice(); bob[bob.length - 1] = bob[0]; }
    // ---- the steps
    const steps = [], round = (v, k = 10) => Math.round(v * k) / k;
    const duration = Math.max(0.1, Math.round(clip.duration * 100) / 100);
    const base = bob[0];
    for (const n of names) {
      const s = series[n];
      const moved = s.some((v) => v.some((x, c) => Math.abs(x - s[0][c]) > 0.6)) || s.some((v) => v.some((x) => Math.abs(x) > 0.6));
      if (!moved) continue;
      const idx = p3cReduce(s, P3C_MAX_KEYS, 0.7);
      const keys = idx.map((i) => { const k = { at: Math.round(i / N * 10000) / 10000 }; ["deg", "swing", "twist"].forEach((f, c) => { const v = round(s[i][c]); if (v) k[f] = v; }); k.ease = "linear"; return k; });
      if (keys.length < 2) continue;
      const step = { part: n, kind: "keys", duration, keys };
      steps.push(step);
    }
    // the bob: the whole body rises and falls (y is a percent of its height, up is minus)
    const ys = bob.map((v) => -(v - base) / height * 100);
    if (ys.some((v) => Math.abs(v) > 0.25)) {
      const idx = p3cReduce(ys.map((v) => [v, 0, 0, 0]), P3C_MAX_KEYS, 0.25);
      const keys = idx.map((i) => ({ at: Math.round(i / N * 10000) / 10000, y: Math.max(-100, Math.min(100, round(ys[i], 100))), ease: "linear" }));
      if (keys.length >= 2) { steps.push({ part: "body", kind: "keys", duration, keys }); }
    }
    if (!steps.length) throw new Error("That clip doesn't move the body: nothing to import.");
    return { steps, duration, loops, report: { rig: found.rig.label, clip: clip.name || "clip", seconds: Math.round(clip.duration * 100) / 100, frames: N, parts: steps.length, keys: steps.reduce((a, s) => a + s.keys.length, 0), worstSolveDeg: Math.round(worst * 100) / 100, loops, clamped } };
  } finally { restBack(); }
}
