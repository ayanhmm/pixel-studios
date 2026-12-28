// 3D scenes: the cast (2026-12-26). When each step of a character happens (st3Plan), where it is and which way it faces at a moment, and how its
// body stands (st3Actor): the studio's own movement steps on its bones, as the 3D player plays them. All of it follows from the time alone, so a
// preview and a render are the same picture. No link to the page. Names start with st3.
const st3Smooth = (u) => { const c = Math.max(0, Math.min(1, u)); return c * c * (3 - 2 * c); };
const st3Toward = (a, b, k) => a + Math.atan2(Math.sin(b - a), Math.cos(b - a)) * k;   // from one direction to another, the short way round
const ST3_SIDES = { front: 0, right: Math.PI / 2, back: Math.PI, left: -Math.PI / 2 };

/** One walk along a way: where it is `secs` after it set off (it starts and stops gently). */
function st3Walk(ground, way, pace, secs) {
  const pts = way.pts, far = [0]; for (let i = 1; i < pts.length; i++) far.push(far[i - 1] + Math.hypot(pts[i][0] - pts[i - 1][0], pts[i][1] - pts[i - 1][1]));
  const len = far.at(-1), T = secs > 0 ? secs : Math.max(0.2, len / pace + 0.25), r = Math.min(0.25, T / 3), v = len / (T - r);
  const gone = (t) => t <= 0 ? 0 : t >= T ? len : t < r ? v * t * t / (2 * r) : t < T - r ? v * (t - r / 2) : len - v * (T - t) ** 2 / (2 * r);
  const spot = (d) => { let i = 1; while (i < pts.length - 1 && d > far[i]) i++; const k = Math.max(0, Math.min(1, (d - far[i - 1]) / Math.max(1e-6, far[i] - far[i - 1]))); return [pts[i - 1][0] + (pts[i][0] - pts[i - 1][0]) * k, pts[i - 1][1] + (pts[i][1] - pts[i - 1][1]) * k]; };
  return { secs: T, len, speed: v, pts, reached: way.reached, at: (t) => { const [x, z] = spot(gone(t)); return [x, ground.y(x, z), z]; },
    facing: (t) => { const d = Math.min(len, Math.max(0, gone(t))), a = spot(Math.max(0, d - 0.35)), b = spot(Math.min(len, d + 0.35)); return Math.hypot(b[0] - a[0], b[1] - a[1]) > 1e-4 ? Math.atan2(b[0] - a[0], b[1] - a[1]) : 0; } };
}
/** When things happen, one after the other: a step starts when the one before ends, with it (together), or at its own moment (at, a word said), which cuts what was
 *  still going on. lasts(step, start) says how long. → [{...step, t0, t1}] and the end. */
function st3Order(list, lasts) {
  const out = []; let end = 0, began = 0;
  for (const s of list) {
    const t0 = s.at != null ? s.at : s.together && out.length ? began : end;
    if (s.at != null) for (const o of out) if (o.t1 > t0 && !s.together) o.t1 = Math.max(o.t0, t0);
    const t1 = t0 + lasts(s, t0, out); out.push({ ...s, t0, t1 }); began = t0; end = s.together ? Math.max(end, t1) : t1;
  }
  return { list: out, end };
}
/** A cast member's whole plan: {steps, end, place(t) → [x, y, z], facing(t), short (walks that couldn't get there)}. eye(t): where the camera is; whereIs(id, t): another one's place; seats: st3Seats' (stage-rides.js). */
function st3Plan(c, ground, eye, whereIs, seats = null) {
  const [sx, sz] = ground.near(c.x, c.z), start = [sx, ground.y(sx, sz), sz], walks = [], rides = [], ways = [], riding = st3Riding(seats, ground); let up = null;   // up: the ride they are on by now
  const place = (t) => { let p = null; for (const w of ways) if (t >= w.t0) p = w; return p ? p.at(t) : start; };
  const { list, end } = st3Order(c.steps, (s, t0, before) => {
    if (!["walk", "ride", "off"].includes(s.do) || (s.do === "off" && !up)) return s.secs;
    for (const w of walks) w.step = before[w.i];   // (a walk cut short by a word stops where it was)
    const was = up, p = was && s.do !== "ride" ? riding.beside(was, t0) : place(t0); if (was) { was.until = t0; up = null; }
    if (s.do === "ride") { up = riding.on(s, t0, p); up.i = before.length; rides.push(up); ways.push(up); return s.secs; }
    if (s.do === "off") { ways.push({ t0, at: riding.off(was, t0, s.secs, () => p) }); return s.secs; }
    const walk = st3Walk(ground, ground.way([p[0], p[2]], [s.x, s.z]), s.pace, s.secs), w = { t0, walk, i: before.length }, on = (t) => walk.at(Math.min(t, w.step?.t1 ?? Infinity) - t0); w.at = was ? riding.off(was, t0, 0.5, on) : on; walks.push(w); ways.push(w); return walk.secs;
  });
  for (const w of walks) w.step = list[w.i];
  const turns = list.map((s, i) => ({ s, walk: walks.find((w) => w.i === i)?.walk, ride: rides.find((r) => r.i === i) })).filter((x) => (x.s.do === "turn" && !rides.some((r) => x.s.t0 >= r.t0 && x.s.t0 < r.until)) || x.walk || x.ride);   // (who rides faces where it goes)
  const target = ({ s, walk, ride }, t) => {
    if (ride) return seats?.at(s, ride.t0) ? seats.facing(s.on, Math.min(t, ride.until)) : null;
    if (walk) return walk.len > 0.05 ? walk.facing(Math.min(t, s.t1) - s.t0) : null;
    if (ST3_SIDES[s.to] != null) return ST3_SIDES[s.to];
    const me = place(s.t0), it = s.to === "camera" ? eye(s.t0 + 0.01) : whereIs(s.to, s.t0); return it ? Math.atan2(it[0] - me[0], it[2] - me[2]) : null;
  };
  const facing = (t) => { let h = c.turn * Math.PI / 180;
    for (let i = 0; i < turns.length && t >= turns[i].s.t0; i++) { const x = turns[i], till = Math.min(t, turns[i + 1]?.s.t0 ?? Infinity), to = target(x, till); if (to != null) h = st3Toward(h, to, st3Smooth((till - x.s.t0) / (x.walk ? 0.3 : Math.max(0.15, x.s.secs)))); }
    return h; };
  return { steps: list, end, place, facing, walks, rides, short: walks.filter((w) => !w.walk.reached).map((w) => w.i) };
}

/** A cast member's body in the land: {plan, tall, stand(t), palm(hand) (where that hand is, as it stands now)}. walk: the steps of the walk; said: the words of the scene (a talk follows them); arms: what it carries (st3Carry), or null; land: {plans, whereIs, tall, eye} (the others and the camera, for looks and pointing). */
async function st3Actor(S, c, plan, walk, said = [], arms = null, land = null) {
  const { THREE } = S, { faceShapes, SHOW, hash, keyAt, KINDS, LIP_OPEN } = PS3D.parts, { root } = await wdAddCharacter(S, { name: c.name, model: c.glb }, { made: c.made });
  const body = new THREE.Group(), who = new THREE.Group(); who.rotation.order = "YXZ"; S.scene.add(who); who.add(body); body.add(root); root.updateMatrixWorld(true);
  const bones = []; root.traverse((o) => { if (o.isBone) bones.push(o); });
  const joints = PS3D.mapSkeleton(bones), face = faceShapes(root), box = new THREE.Box3().setFromObject(root, true), high = Math.max(0.1, box.max.y - box.min.y);
  root.position.y -= box.min.y; root.updateMatrixWorld(true);
  const tilted = c.tilt || c.roll ? wdTipped(THREE, root, c.tilt || 0, c.roll || 0, root.position) : null;
  const moving = Object.values(joints), rest = new Map(moving.map((b) => [b, { q: b.quaternion.clone(), p: b.parent.getWorldQuaternion(new THREE.Quaternion()).invert() }]));
  const X = new THREE.Vector3(1, 0, 0), Y = new THREE.Vector3(0, 1, 0), Z = new THREE.Vector3(0, 0, 1);
  const turn = (b, axis, deg) => { if (b && deg) b.quaternion.premultiply(new THREE.Quaternion().setFromAxisAngle(axis.clone().applyQuaternion(rest.get(b).p), deg * Math.PI / 180)); };
  const shape = (list, v) => { for (const s of list || []) s.mesh.morphTargetInfluences[s.idx] = Math.max(s.mesh.morphTargetInfluences[s.idx], Math.max(0, Math.min(1, v))); };
  // everything it does, as the movement steps the player knows, each with its time
  const acts = plan.steps.flatMap((s) => {
    const own = s.do === "walk" ? walk : s.moves || [], pace = s.do === "walk" ? plan.walks.find((w) => w.t0 === s.t0 && plan.steps[w.i] === s).walk : null;
    if (pace && pace.len < 0.05) return [];
    return own.map((m) => ({ ...m, start: s.t0, end: s.t1, once: s.do === "wave" || s.do === "nod" || !!s.once || !!m.once, speed: Number(m.speed || 1) * (pace ? Math.max(0.5, Math.min(2.4, pace.speed / 2.4)) : 1) }));
  });
  const moods = plan.steps.filter((s) => s.do === "face").sort((a, b) => a.t0 - b.t0);
  const talks = plan.steps.filter((s) => s.do === "talk"), offbeat = hash(c.x * 7 + c.z);   // (two of them never blink and breathe together)
  const mouthAt = (t) => {
    const talk = talks.find((s) => t >= s.t0 && t < s.t1); if (!talk) return 0;
    const w = said.find((x) => t >= x.start && t <= x.end);
    if (w?.mouth) { const d = t - w.start; let k = 0; w.mouth.forEach((m, j) => { if ((Number(m.at) || 0) <= d) k = j; }); const a = LIP_OPEN[w.mouth[k - 1]?.shape] || 0, b = LIP_OPEN[w.mouth[k].shape] || 0; return a + (b - a) * Math.min(1, (d - (Number(w.mouth[k].at) || 0)) / 0.06); }
    if (said.some((x) => x.end > talk.t0 && x.start < talk.t1) && !w) return 0;   // between two words
    const beat = (t - talk.t0) * 6.5, n = Math.floor(beat); return (0.2 + 0.8 * hash(n + Math.round(talk.t0 * 100))) * Math.sin((beat % 1) * Math.PI);
  };
  const hands = st3Hands(THREE, who, joints, arms || []);   // (stage-props.js)
  /** Where somebody's face, a thing, the camera or a side is: what a look or a pointing arm goes to. */
  const aimAt = (to, t) => { if (!land) return null; if (to === "camera") return land.eye(t); const me = plan.place(t); if (ST3_SIDES[to] != null) return [me[0] + Math.sin(ST3_SIDES[to]) * 9, me[1] + high * c.scale * 0.85, me[2] + Math.cos(ST3_SIDES[to]) * 9]; const it = land.whereIs(to, t); return it && [it[0], it[1] + land.tall(to) * (land.plans.has(to) ? 0.88 : 0.5), it[2]]; };
  const own = st3Gestures({ THREE, c, plan, all: land?.plans || new Map(), joints, turn, who, high, limbs: hands, aimAt }); who.scale.setScalar(c.scale);   // (stage-gestures.js; measured before it gets its size)
  const stand = (t) => {
    for (const b of moving) b.quaternion.copy(rest.get(b).q);
    for (const m of face.all) m.morphTargetInfluences.fill(0);
    const breath = (t / 3.4 + offbeat) * 2 * Math.PI, wink = (t + offbeat * 3.4) % 3.4, open = mouthAt(t);
    turn(joints.spine, Z, 0.6 * Math.sin(breath)); turn(joints.head, Z, 1.6 * Math.sin(breath * 1.06));
    let up = 0, across = 0, big = 1, round = 0, tip = 0, lean = 0;
    for (const m of acts) {
      const a = Number(m.amount ?? 1) * (m.mirror ? -1 : 1);
      if (m.kind === "show") { if (t >= m.start && t < m.end) shape(String(m.part).startsWith("f-") ? face.units[m.part] : face[SHOW[m.position]], 1); continue; }
      const keyed = m.kind === "keys" && m.keys?.length, kind = KINDS[m.kind]; if ((!kind && !keyed) || PS3D.GROWN.test(String(m.part))) continue;
      const dur = (keyed ? Number(m.duration) || 1.2 : Number(m.duration) || kind(a, 0).dur) / m.speed;
      const at = (p) => keyed ? { deg: keyAt(m.keys, p, "deg", m.hold) * a, swing: keyAt(m.keys, p, "swing", m.hold) * a, twist: keyAt(m.keys, p, "twist", m.hold) * a, across: keyAt(m.keys, p, "x") * a, up: -keyAt(m.keys, p, "y") * Number(m.amount ?? 1) } : kind(a, p);
      const now = PS3D.blend(t, { start: m.start, delay: Number(m.delay) || 0, lag: ((Number(m.phase) || 0) % 1) * dur, dur, end: m.end, loop: !(m.once || m.hold), fresh: true }, at); if (!now) continue;
      const v = now.v, part = String(m.part || ""), spin = (v.deg || 0) + (v.spin || 0);
      if (part === "whole" || part === "body") { if (m.axis === "forward") tip += spin; else if (m.axis === "sideways") lean += spin; else round += spin; tip += v.swing || 0; lean += v.twist || 0; up += v.up || 0; across += v.across || 0; big *= v.scale || 1; continue; }
      if (part.startsWith("f-")) { shape(face.units[part], Math.abs(v.deg || 0) / 100); continue; }
      const b = joints[part]; if (!b) continue;
      turn(b, Z, -spin); turn(b, X, v.swing || 0); if (v.twist) b.quaternion.multiply(new THREE.Quaternion().setFromAxisAngle(Y, v.twist * Math.PI / 180));
    }
    const now = moods.findLastIndex((s) => t >= s.t0), ease = now < 0 ? 0 : st3Smooth((t - moods[now].t0) / 0.25);   // from the feeling before to this one
    if (now >= 0) { shape(face[moods[now].feel], ease); if (now && ease < 1 && moods[now - 1].feel !== moods[now].feel) shape(face[moods[now - 1].feel], 1 - ease); }
    if (wink > 3.2) shape(face.blink, Math.sin((wink - 3.2) / 0.2 * Math.PI));
    if (open) { shape(face.mouth, open); turn(joints.head, X, -2.2 * (0.5 - 0.5 * Math.cos(t * 9))); }
    const [x, y, z] = plan.place(t), g = own.pose(t); who.position.set(x, y, z); who.rotation.y = plan.facing(t); who.visible = g.shown > 0.01; who.scale.setScalar(c.scale * Math.max(0.01, g.shown)); tip += g.tip;
    if (tilted) { who.rotation.x = (c.tilt || 0) * Math.PI / 180; who.rotation.z = -(c.roll || 0) * Math.PI / 180; who.position.add(new THREE.Vector3(tilted.x, tilted.y, tilted.z).multiplyScalar(who.scale.x).applyAxisAngle(Y, who.rotation.y)); }   // tipped over as it was put
    body.position.set(across / 100 * high, (up / 100 + g.up) * high, 0); body.scale.setScalar(big); body.rotation.set(tip * Math.PI / 180, round * Math.PI / 180, -lean * Math.PI / 180, "YXZ");
    who.updateMatrixWorld(true); if (arms) hands.put(t); own.point(t);
  };
  return { id: c.id, plan, root: who, tall: high * c.scale, stand, low: (t) => own.pose(t, true).low * high * c.scale, rise: (t) => own.pose(t, true).up * high * c.scale, ...(arms ? { palm: hands.palm } : {}) };
}
