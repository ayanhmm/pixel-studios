// 3D scenes: things people use (2026-12-26, owner: "a coin is a real object in the scene"). A scene's own props stand in the land and can be picked up, given to
// somebody and dropped. st3Carry works out who has what and when, from the plans alone; st3Things puts the models there and answers where each one is at a
// moment, so a preview and a render are the same picture. No link to the page: it also runs inside a scene being rendered. Names start with st3.
const ST3_REACH = 1.5;   // further away than this (times somebody's own height) and a hand can't be there

/** Who has what, when. people: [{id, name, plan}] (plan: st3Plan's), props: [{id, name}]. → {moves: Map a prop → [{t0, t1, by, hand, to?}] (to: "hand" (it goes to that hand) or
 *  "ground"), arms: Map a person → [{prop, hand, t0, t1 (it leaves the hand), reach: [[t0, t1]] (the arm is stretched out)}], wrong: [{who, step, text}]}. */
function st3Carry(people, props) {
  const moves = new Map(props.map((p) => [p.id, []])), arms = new Map(people.map((p) => [p.id, []])), has = new Map(), wrong = [], named = (id) => people.find((p) => p.id === id)?.name || "somebody";
  const all = people.flatMap((p, k) => p.plan.steps.map((s, step) => ({ ...s, who: p.id, step, k }))).filter((s) => ["hold", "give", "drop"].includes(s.do)).sort((a, b) => a.t0 - b.t0 || a.k - b.k || a.step - b.step);
  const free = (id) => { const busy = [...has.values()].filter((h) => h.by === id).map((h) => h.hand); return ["r", "l"].find((h) => !busy.includes(h)); };
  const take = (s, by, hand, reach) => { const arm = { prop: s.prop, hand, t0: s.t0, t1: Infinity, reach: [reach] }; arms.get(by).push(arm); moves.get(s.prop).push({ t0: s.t0, t1: s.t1, by, hand, to: "hand", who: s.who, step: s.step }); has.set(s.prop, { by, hand, arm }); };
  for (const s of all) {
    const p = props.find((x) => x.id === s.prop), had = p && has.get(p.id), say = (text) => wrong.push({ who: s.who, step: s.step, text }); if (!p) { say("No thing is chosen for this step."); continue; }
    if (s.do === "hold") {
      if (had?.by === s.who) continue; const hand = free(s.who); if (!hand) { say(`Both hands are full, so ${p.name} stays where it is.`); continue; }
      if (had) { had.arm.t1 = s.t1; had.arm.reach.push([s.t0, s.t1]); } take(s, s.who, hand, [s.t0, s.t1]); continue;
    }
    if (had?.by !== s.who) { say(`They don't have ${p.name} at that moment: let them pick it up first.`); continue; }
    if (s.do === "drop") { had.arm.t1 = s.t0; moves.get(p.id).push({ t0: s.t0, t1: s.t1, by: s.who, hand: had.hand, to: "ground" }); has.delete(p.id); continue; }
    const to = arms.has(s.to) && s.to !== s.who ? s.to : "", hand = to && free(to); if (!hand) { say(to ? `${named(to)} has both hands full.` : "Nobody is chosen to give it to."); continue; }
    had.arm.t1 = s.t1; had.arm.reach.push([s.t0, s.t1]); take(s, to, hand, [s.t0, s.t1]);
  }
  return { moves, arms, wrong };
}

/** Things that wobble (a prop's wobble: {how, at}) do it on the GPU, from the video's time (world-motion.js): their own copies of their materials are changed, nothing else. */
function st3Wobbles(S, list) {
  const shaking = list.filter((x) => x.p.wobble && typeof wdWobbly === "function"); if (!shaking.length) return;
  const clock = wdClock(), was = S.time; S.time = (t) => { was?.(t); clock.at(t); };
  for (const x of shaking) x.model.traverse((m) => { if (!m.isMesh || m.isSkinnedMesh) return; m.material = Array.isArray(m.material) ? m.material.map(wdClone) : wdClone(m.material); wdWobbly(S.THREE, m, x.p.wobble.how, x.p.wobble.at, x.big, clock); });
}
/** The props in the land. carry: st3Carry's; actors: the cast's bodies (st3Actor), by id. → {list: [{id, root, tall}], at(id, t) → [x, y, z], settle() (after somebody or something was put elsewhere), show(t)}. */
async function st3Things(S, ground, props, carry, actors, movers = new Map()) {
  const { THREE } = S, list = [], rests = new Map(), first = (id) => carry.moves.get(id)?.[0]?.t0 ?? Infinity;
  /** Where its own steps have it at a moment (they count until somebody picks it up). */
  const own = (p, t = first(p.id)) => { if (!p.steps?.length) movers.set(p.id, st3Mover(p, ground)); return movers.get(p.id).at(Math.min(t, first(p.id), 1e6)); }, start = (p) => own(p).pos;
  for (const p of props) try {
    const { root } = await wdAddCharacter(S, { name: p.name, model: p.glb }, { made: p.made }), box = new THREE.Box3().setFromObject(root, true), mid = box.getCenter(new THREE.Vector3()), hold = new THREE.Group(), lean = new THREE.Group();
    root.position.set(-mid.x, -box.min.y, -mid.z); hold.rotation.order = lean.rotation.order = "YXZ"; lean.add(root); hold.add(lean); S.scene.add(hold); list.push({ id: p.id, p, root: hold, lean, model: root, upright: box.max.y - box.min.y, high: box.max.y - box.min.y, big: Math.max(...box.getSize(new THREE.Vector3()).toArray()), get tall() { return this.high * p.scale; } });
  } catch (e) { console.warn("3D scene: a thing was left out:", e); }
  st3Wobbles(S, list);
  // where each one comes to rest after every drop: the hand it leaves, as it was at that moment, and the ground just in front
  const settle = () => { rests.clear();
    for (const x of list) { const tilt = x.p.tilt || 0, roll = x.p.roll || 0, by = tilt || roll ? wdTipped(THREE, x.model, tilt, roll, x.model.position) : { x: 0, y: 0, z: 0, tall: x.upright }; x.lean.rotation.x = tilt * Math.PI / 180; x.lean.rotation.z = -roll * Math.PI / 180; x.lean.position.set(by.x, by.y, by.z); x.high = by.tall; }   // tipped over as it was put, standing on what is under it
    for (const x of list) { let y = start(x.p)[1], floor = true; for (const m of carry.moves.get(x.id) || []) if (m.to !== "ground") {
      const a = actors.get(m.by), arm = carry.arms.get(m.by)?.find((k) => k.prop === x.id && k.t0 === m.t0); if (a && arm) arm.low = floor && y + x.tall / 2 - a.plan.place(m.t0)[1] < a.tall * 0.3; floor = false; } else floor = true, y = -Infinity; }   // (it lies low: they bend down for it)
    for (const x of list) for (const m of carry.moves.get(x.id) || []) if (m.to === "ground") {
      const a = actors.get(m.by); if (!a) continue; a.stand(m.t0); const h = a.palm(m.hand), f = a.plan.facing(m.t0), ahead = a.tall * 0.16, to = [h[0] + Math.sin(f) * ahead, h[2] + Math.cos(f) * ahead], [gx, gz] = ground.free(...to) ? to : [h[0], h[2]];
      rests.set(m, { from: [h[0], h[1] - x.tall / 2, h[2]], to: [gx, ground.y(gx, gz), gz], turn: f }); } };
  /** Where it is and which way it faces; the actors stand as they do at t. */
  const now = (x, t) => {
    const mine = own(x.p, t); let was = { pos: mine.pos, turn: mine.turn };
    const inHand = (m) => { const a = actors.get(m.by); if (!a) return null; const h = a.palm(m.hand); return { pos: [h[0], h[1] - x.tall / 2, h[2]], turn: a.plan.facing(t) }; };
    for (const m of carry.moves.get(x.id) || []) { if (t < m.t0) break;
      if (m.to === "hand") { const to = inHand(m); if (!to) continue; const k = t >= m.t1 ? 1 : st3Smooth((t - m.t0) / Math.max(0.05, m.t1 - m.t0) * 1.6 - 0.6), from = was.by ? inHand(was.by) : was; was = { pos: st3Mix(from.pos, to.pos, k), turn: st3Toward(from.turn, to.turn, k), by: m }; }
      else { const r = rests.get(m); if (!r) continue; const fall = Math.sqrt(2 * Math.max(0.01, r.from[1] - r.to[1]) / 18), s = t - m.t0, k = Math.min(1, s / fall), hop = fall * 0.5, up = s > fall && s < fall + hop * 2 ? (r.from[1] - r.to[1]) * 0.16 * (1 - ((s - fall - hop) / hop) ** 2) : 0;   // it falls, hops once and lies still
        was = { pos: [r.from[0] + (r.to[0] - r.from[0]) * k, r.to[1] + (r.from[1] - r.to[1]) * (1 - k * k) + up, r.from[2] + (r.to[2] - r.from[2]) * k], turn: r.turn }; }
    }
    return { ...was, tip: was.by ? 0 : mine.tip, size: mine.size };
  };
  /** Steps where the thing, or the one it goes to, is too far off: it would fly there. → as st3Carry's wrong. */
  const far = () => list.flatMap((x) => { let pos = start(x.p), by = ""; const out = [];
    for (const m of carry.moves.get(x.id) || []) { if (m.to === "ground") { pos = rests.get(m)?.to || pos; by = ""; continue; }
      const a = actors.get(m.who), b = m.by === m.who ? (by && actors.get(by)?.plan.place(m.t1)) || pos : actors.get(m.by)?.plan.place(m.t1), p = a?.plan.place(m.t1); by = m.by;
      if (p && b && Math.hypot(p[0] - b[0], p[2] - b[2]) > a.tall * ST3_REACH) out.push({ who: m.who, step: m.step, text: m.by === m.who ? `${x.p.name} is too far away to reach: let them walk to it first.` : "They stand too far apart to give it: let one walk to the other first." }); }
    return out; });
  settle();
  return { list, settle, far, show(t) { for (const x of list) { const { pos, turn, tip, size } = now(x, t); x.root.position.set(...pos); x.root.rotation.y = turn; x.root.rotation.x = tip; x.root.visible = size > 0.01; x.root.scale.setScalar(x.p.scale * Math.max(0.01, size)); x.at = pos; } },
    at: (id) => list.find((x) => x.id === id)?.at || null, held: (id, t) => t >= first(id) };
}

/** How an arm stands while it carries: k 0..1 how far it is there, out 0..1 how far it is stretched, dip 0..1 how far they bend down. arms: st3Carry's for one person. */
function st3Holding(arms, hand, t) {
  let k = 0, out = 0, dip = 0;
  for (const a of arms) if (a.hand === hand && t >= a.t0 && t < a.t1 + 0.35) { if (a.low && t < a.t1) { const u = (t - a.t0) / 0.9; if (u < 1) dip = Math.max(dip, Math.sin(Math.PI * u)); } k = Math.max(k, Math.min(st3Smooth((t - a.t0) / 0.3), 1 - st3Smooth((t - a.t1) / 0.35)));
    for (const [r0, r1] of a.reach) if (t > r0 && t < r1 + 0.3) out = Math.max(out, Math.sin(Math.PI * Math.min(1, (t - r0) / (r1 - r0 + 0.3)))); }
  return { k, out, dip };
}
/** The arms of a body put where they carry something. joints: its bones by part; who: the body's own group; high: how tall it is made. → palm(hand): where the hand is, [x, y, z]. */
function st3Hands(THREE, who, joints, arms) {
  const at = (b) => b.getWorldPosition(new THREE.Vector3()), tip = (h) => { const f = joints[`forearm-${h}`], a = joints[`arm-${h}`]; if (!a) return at(who); const hand = joints[`hand-${h}`], elbow = f ? at(f) : at(a);
    if (hand) { const w = at(hand); return w.add(w.clone().sub(elbow).multiplyScalar(0.3)); }
    // no bone for the hand: the lower arm is as long as the upper one, along the way it hangs
    const along = f || a, down = new THREE.Vector3(0, -1, 0).applyQuaternion(along.getWorldQuaternion(new THREE.Quaternion())), len = f ? at(f).distanceTo(at(a)) : (joints.head ? at(a).distanceTo(at(joints.head)) * 2 : 0.6); return elbow.add(down.multiplyScalar(len * 0.92)); };
  const aim = (b, end, want, k) => { if (!b || k <= 0) return; const from = end.clone().sub(at(b)).normalize(), to = want.clone().applyQuaternion(who.getWorldQuaternion(new THREE.Quaternion())).normalize();
    const q = new THREE.Quaternion().slerp(new THREE.Quaternion().setFromUnitVectors(from, to), k), P = b.parent.getWorldQuaternion(new THREE.Quaternion()); b.quaternion.premultiply(P.clone().invert().multiply(q).multiply(P)); who.updateMatrixWorld(true); };
  return { palm: (h) => tip(h).toArray(),
    /** An arm stretched towards v (a place in the body's own space), k 0..1 of the way there. An arm that carries something isn't used. */
    point(h, v, k, t) { if (st3Holding(arms, h, t).k > 0.5) h = h === "r" ? "l" : "r"; const a = joints[`arm-${h}`], f = joints[`forearm-${h}`]; if (!a) return; who.updateMatrixWorld(true); const from = who.worldToLocal(at(a)), way = v.clone().sub(from).normalize(); aim(a, f ? at(f) : tip(h), way, k); if (f) aim(f, tip(h), way, k); },
    put(t) { who.updateMatrixWorld(true); const dip = Math.max(0, ...["r", "l"].map((h) => st3Holding(arms, h, t).dip)), S0 = joints.spine;
      if (dip && S0) { const P = S0.parent.getWorldQuaternion(new THREE.Quaternion()), axis = new THREE.Vector3(1, 0, 0).applyQuaternion(who.getWorldQuaternion(new THREE.Quaternion())); S0.quaternion.premultiply(P.clone().invert().multiply(new THREE.Quaternion().setFromAxisAngle(axis, dip * 1.15)).multiply(P)); who.updateMatrixWorld(true); }
      for (const h of ["r", "l"]) { const { k, out } = st3Holding(arms, h, t); if (!k) continue; const a = joints[`arm-${h}`], f = joints[`forearm-${h}`], side = h === "r" ? 1 : -1, mix = (p, q) => new THREE.Vector3(...st3Mix(st3Mix(p, q, out), [side * 0.05, -1, 0.25], dip));
        aim(a, f ? at(f) : tip(h), mix([side * 0.12, -1, 0.35], [side * 0.05, -0.35, 1]), k); if (f) aim(f, tip(h), mix([side * -0.12, 0.12, 1], [0, 0, 1]), k); } } };
}
